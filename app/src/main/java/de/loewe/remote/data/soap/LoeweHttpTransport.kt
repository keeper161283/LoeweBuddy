package de.loewe.remote.data.soap

import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class HttpTransportRequest(
    val host: String,
    val port: Int,
    val path: String,
    val soapAction: String,
    val bodyXml: String,
    val protocol: LoeweHttpProtocol = LoeweHttpProtocol.HTTP_1_0,
    val connectTimeoutMs: Int = LoeweSoapConfig.DEFAULT_CONNECT_TIMEOUT_MS,
    val readTimeoutMs: Int = LoeweSoapConfig.DEFAULT_READ_TIMEOUT_MS,
    val restrictToLocalNetwork: Boolean = true,
)

data class HttpTransportResponse(
    val statusCode: Int,
    val statusMessage: String,
    val headers: Map<String, String>,
    val body: String,
)

/**
 * Abstraktion der HTTP-Transportschicht für einfache Unit-Tests und Austauschbarkeit.
 */
interface LoeweHttpTransport {
    suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse
}

/**
 * Schlanker Socket-basierter HTTP/1.0- & HTTP/1.1-Transport.
 *
 * Warum direkter Socket statt OkHttp?
 * Die Loewe Remote API (Port 905, `/loewe_tablet_0001`) schreibt HTTP/1.0 vor
 * (HTTP/1.1 optional) und reagiert teils empfindlich auf HTTP/1.1 Keep-Alive
 * oder Chunked Request Bodies. Dieser Transport sendet deterministisch
 * `POST /loewe_tablet_0001 HTTP/1.0` mit `Content-Length` und `Connection: close`
 * und liest sowohl HTTP/1.0-EOF-Antworten als auch HTTP/1.1 Chunked-Antworten
 * zuverlässig aus.
 */
class Http10SocketTransport(
    private val localNetworkValidator: (String) -> Boolean = ::isPrivateOrLocalHost,
) : LoeweHttpTransport {

    override suspend fun postSoap(request: HttpTransportRequest): HttpTransportResponse {
        val cleanHost = request.host.trim()
        if (cleanHost.isEmpty()) {
            throw LoeweNetworkException("TV-Host/IP darf nicht leer sein.")
        }
        if (request.restrictToLocalNetwork && !localNetworkValidator(cleanHost)) {
            throw LoeweNetworkException(
                "Ziel '$cleanHost' liegt nicht im lokalen Heimnetz (RFC-1918 / Link-Local / .local). " +
                    "Cleartext-HTTP ist standardmäßig auf das lokale Netz beschränkt.",
            )
        }

        val socket = Socket()
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation {
                runCatching { socket.close() }
            }
            try {
                val response = executeBlocking(socket, request, cleanHost)
                if (continuation.isActive) {
                    continuation.resume(response)
                }
            } catch (e: SocketTimeoutException) {
                if (continuation.isActive) {
                    continuation.resumeWithException(
                        LoeweTimeoutException(
                            "Zeitüberschreitung bei Verbindung zu $cleanHost:${request.port} (${e.message})",
                            e,
                        ),
                    )
                }
            } catch (e: LoeweApiException) {
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            } catch (e: IOException) {
                if (continuation.isActive) {
                    continuation.resumeWithException(
                        LoeweNetworkException(
                            "Netzwerkfehler bei $cleanHost:${request.port}: ${e.message}",
                            cause = e,
                        ),
                    )
                }
            } finally {
                runCatching { socket.close() }
            }
        }
    }

    private fun executeBlocking(
        socket: Socket,
        request: HttpTransportRequest,
        cleanHost: String,
    ): HttpTransportResponse {
        val bodyBytes = request.bodyXml.toByteArray(StandardCharsets.UTF_8)
        val normalizedPath = if (request.path.startsWith("/")) request.path else "/${request.path}"
        val hostHeader = if (cleanHost.contains(":") && !cleanHost.startsWith("[")) {
            "[$cleanHost]:${request.port}"
        } else {
            "$cleanHost:${request.port}"
        }

        socket.connect(InetSocketAddress(cleanHost, request.port), request.connectTimeoutMs)
        socket.soTimeout = request.readTimeoutMs

        val headerBlock = buildString {
            append("POST ").append(normalizedPath).append(' ').append(request.protocol.wireValue).append("\r\n")
            append("Host: ").append(hostHeader).append("\r\n")
            append("Content-Type: text/xml; charset=utf-8\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("SOAPAction: \"").append(request.soapAction).append("\"\r\n")
            append("Connection: close\r\n")
            append("User-Agent: LoeweRemoteAndroid/1.0\r\n")
            append("\r\n")
        }

        val out = socket.getOutputStream()
        out.write(headerBlock.toByteArray(StandardCharsets.US_ASCII))
        out.write(bodyBytes)
        out.flush()

        val input = BufferedInputStream(socket.getInputStream())
        val statusLine = readAsciiLine(input)
            ?: throw LoeweNetworkException("Leere HTTP-Antwort von $cleanHost:${request.port}")

        val (statusCode, statusMessage) = parseStatusLine(statusLine)

        val headers = LinkedHashMap<String, String>()
        while (true) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            val colonIdx = line.indexOf(':')
            if (colonIdx > 0) {
                val key = line.substring(0, colonIdx).trim().lowercase(Locale.ROOT)
                val value = line.substring(colonIdx + 1).trim()
                headers[key] = value
            }
        }

        val transferEncoding = headers["transfer-encoding"]?.lowercase(Locale.ROOT)
        val contentLength = headers["content-length"]?.toLongOrNull()

        val rawBodyBytes = when {
            transferEncoding?.contains("chunked") == true -> readChunkedBody(input)
            contentLength != null && contentLength >= 0L -> readFixedLengthBody(input, contentLength)
            else -> readUntilEof(input)
        }

        val charset = resolveCharset(headers["content-type"])
        val bodyString = String(rawBodyBytes, charset)

        return HttpTransportResponse(
            statusCode = statusCode,
            statusMessage = statusMessage,
            headers = headers,
            body = bodyString,
        )
    }

    private fun parseStatusLine(statusLine: String): Pair<Int, String> {
        val parts = statusLine.trim().split(' ', limit = 3)
        val code = parts.getOrNull(1)?.toIntOrNull()
            ?: throw LoeweNetworkException("Ungültige HTTP-Statuszeile: '$statusLine'")
        val message = parts.getOrNull(2).orEmpty()
        return code to message
    }

    private fun readAsciiLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream(128)
        var readAny = false
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (readAny) buffer.toString(StandardCharsets.ISO_8859_1.name()) else null
            }
            readAny = true
            if (b == '\n'.code) {
                break
            }
            if (b != '\r'.code) {
                buffer.write(b)
            }
        }
        return buffer.toString(StandardCharsets.ISO_8859_1.name())
    }

    private fun readFixedLengthBody(input: InputStream, length: Long): ByteArray {
        if (length == 0L) return ByteArray(0)
        val target = length.coerceAtMost(MAX_RESPONSE_BYTES.toLong()).toInt()
        val out = ByteArrayOutputStream(target.coerceAtMost(65_536))
        val buf = ByteArray(8_192)
        var remaining = target
        while (remaining > 0) {
            val read = input.read(buf, 0, minOf(buf.size, remaining))
            if (read == -1) break
            out.write(buf, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    private fun readUntilEof(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream(4_096)
        val buf = ByteArray(8_192)
        var total = 0
        while (total < MAX_RESPONSE_BYTES) {
            val read = input.read(buf, 0, minOf(buf.size, MAX_RESPONSE_BYTES - total))
            if (read == -1) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun readChunkedBody(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream(4_096)
        var total = 0
        while (total < MAX_RESPONSE_BYTES) {
            val sizeLine = readAsciiLine(input) ?: break
            val sizeHex = sizeLine.substringBefore(';').trim()
            if (sizeHex.isEmpty()) continue
            val chunkSize = sizeHex.toIntOrNull(16) ?: break
            if (chunkSize == 0) {
                // Optionale Trailer-Header verwerfen
                while (true) {
                    val trailer = readAsciiLine(input)
                    if (trailer.isNullOrEmpty()) break
                }
                break
            }
            var remaining = chunkSize
            val buf = ByteArray(minOf(chunkSize, 8_192))
            while (remaining > 0) {
                val read = input.read(buf, 0, minOf(buf.size, remaining))
                if (read == -1) break
                val toWrite = minOf(read, MAX_RESPONSE_BYTES - total)
                if (toWrite > 0) {
                    out.write(buf, 0, toWrite)
                    total += toWrite
                }
                remaining -= read
            }
            // Abschließendes CRLF nach jedem Chunk konsumieren
            readAsciiLine(input)
        }
        return out.toByteArray()
    }

    private fun resolveCharset(contentType: String?): Charset {
        if (contentType.isNullOrBlank()) return StandardCharsets.UTF_8
        val charsetPart = contentType.split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("charset=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim('"', '\'', ' ')
        return runCatching {
            if (charsetPart.isNullOrBlank()) StandardCharsets.UTF_8 else Charset.forName(charsetPart)
        }.getOrDefault(StandardCharsets.UTF_8)
    }

    companion object {
        private const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024 // 4 MB Schutzgrenze

        /**
         * Prüft, ob ein Host/IP im lokalen Heimnetz liegt (RFC-1918, Link-Local, Loopback,
         * mDNS `.local` oder unqualifizierter LAN-Hostname).
         */
        fun isPrivateOrLocalHost(host: String): Boolean {
            val trimmed = host.trim().lowercase(Locale.ROOT).trim('[', ']')
            if (trimmed.isEmpty()) return false
            if (trimmed == "localhost" || trimmed.endsWith(".local") || trimmed.endsWith(".lan") || trimmed.endsWith(".fritz.box")) {
                return true
            }
            // Einfacher LAN-Hostname ohne Punkt (z. B. "loewe-tv")
            if (!trimmed.contains('.') && !trimmed.contains(':')) {
                return true
            }
            val ipv4Match = IPV4_REGEX.matchEntire(trimmed)
            if (ipv4Match != null) {
                val o1 = ipv4Match.groupValues[1].toIntOrNull() ?: return false
                val o2 = ipv4Match.groupValues[2].toIntOrNull() ?: return false
                val o3 = ipv4Match.groupValues[3].toIntOrNull() ?: return false
                val o4 = ipv4Match.groupValues[4].toIntOrNull() ?: return false
                if (o1 !in 0..255 || o2 !in 0..255 || o3 !in 0..255 || o4 !in 0..255) return false
                return o1 == 10 ||
                    o1 == 127 ||
                    (o1 == 172 && o2 in 16..31) ||
                    (o1 == 192 && o2 == 168) ||
                    (o1 == 169 && o2 == 254)
            }
            if (trimmed.contains(':')) {
                return runCatching {
                    val addr = InetAddress.getByName(trimmed)
                    addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isLoopbackAddress ||
                        (addr.address.size == 16 && (addr.address[0].toInt() and 0xFE) == 0xFC)
                }.getOrDefault(false)
            }
            return false
        }

        private val IPV4_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    }
}
