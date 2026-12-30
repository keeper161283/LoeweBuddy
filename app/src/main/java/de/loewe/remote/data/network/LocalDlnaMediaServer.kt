package de.loewe.remote.data.network

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import de.loewe.remote.data.soap.LoeweXmlSupport
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lokale Smartphone-Datei (Video, Foto, Musik), die über den eingebauten
 * HTTP-/DLNA-Medienserver im Heimnetz bereitgestellt wird.
 */
data class LocalSharedMediaItem(
    val id: String,
    val contentUri: String,
    val title: String,
    val mimeType: String,
    val sizeBytes: Long,
    val httpUrl: String,
) {
    val upnpClass: String
        get() = when {
            mimeType.startsWith("audio/", ignoreCase = true) -> "object.item.audioItem.musicTrack"
            mimeType.startsWith("image/", ignoreCase = true) -> "object.item.imageItem.photo"
            else -> "object.item.videoItem"
        }

    val mediaBadge: String
        get() = when {
            mimeType.startsWith("audio/", ignoreCase = true) -> "AUDIO"
            mimeType.startsWith("image/", ignoreCase = true) -> "FOTO"
            else -> "VIDEO"
        }
}

/**
 * Abstraktion für den lokalen Handy-Medienserver (erleichtert Unit-Tests).
 */
interface LocalDlnaServerGateway {
    val isRunning: Boolean
    val serverBaseUrl: String?
    val serverDisplayName: String
    val sharedItems: List<LocalSharedMediaItem>

    fun startIfNeeded(): String?
    fun addLocalUris(uris: List<Uri>): List<LocalSharedMediaItem>
    fun addExternalStream(url: String, title: String, mimeType: String): LocalSharedMediaItem? = null
    fun removeItem(itemId: String): List<LocalSharedMediaItem>
    fun clearItems(): List<LocalSharedMediaItem>
    fun updateServerDisplayName(name: String): String = serverDisplayName
    fun announceSsdpNow()
    fun stop()
}

/**
 * Eingebauter, leichtgewichtiger HTTP-Range- & UPnP/DLNA-MediaServer (DMS-1.50) auf dem Smartphone:
 *
 * 1. **Direkt-Cast (DMR):** Stellt ausgewählte Handy-Videos, -Fotos und -Musik unter
 *    `http://<handy-wlan-ip>:<port>/media/<id>` inkl. HTTP `Range` (`206 Partial Content`)
 *    bereit, sodass SL320/SL420 (Reference 85, bild 7.55) sie sofort per `AVTransport` abspielen.
 * 2. **DLNA MediaServer (DMS + SSDP für MB180 & alle Loewe TVs):**
 *    Meldet sich per SSDP (`239.255.255.250:1900`) als `LoeweRemote-<Endgerät>` im Heimnetz an und liefert
 *    `/device.xml` + `ContentDirectory:1#Browse`, sodass auch reine DLNA-Player (DMP) wie das
 *    **Loewe MB180** unter *Media → MediaHome → LoeweRemote-<Endgerät>* direkt vom Handy streamen können!
 */
class LocalDlnaMediaServer(
    context: Context,
    initialDisplayName: String = "",
) : LocalDlnaServerGateway {

    private val appContext = context.applicationContext
    private val defaultDisplayName: String = buildDefaultDmsName(appContext)
    @Volatile
    private var currentDisplayName: String = initialDisplayName.trim().ifBlank { defaultDisplayName }
    override val serverDisplayName: String
        get() = currentDisplayName

    override fun updateServerDisplayName(name: String): String {
        val resolved = name.trim().ifBlank { defaultDisplayName }
        val changed = resolved != currentDisplayName
        currentDisplayName = resolved
        if (changed && running.get()) {
            announceSsdpNow()
        }
        return resolved
    }

    private val serverUuid = "uuid:${UUID.nameUUIDFromBytes("loewe-remote-dms-v1".toByteArray())}"

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var ssdpSocket: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var executor: ExecutorService? = null

    @Volatile
    private var boundIp: String? = null

    @Volatile
    private var boundPort: Int = 0

    private val itemsMap = ConcurrentHashMap<String, LocalSharedMediaItem>()
    private val itemsOrder = CopyOnWriteArrayList<String>()

    override val isRunning: Boolean
        get() = running.get()

    override val serverBaseUrl: String?
        get() {
            val ip = boundIp ?: findLocalWifiIpv4() ?: return null
            val port = boundPort
            return if (running.get() && port > 0) "http://$ip:$port" else null
        }

    override val sharedItems: List<LocalSharedMediaItem>
        get() = itemsOrder.mapNotNull { itemsMap[it] }

    override fun startIfNeeded(): String? {
        val baseUrl = if (running.get() && boundPort > 0) {
            serverBaseUrl
        } else {
            startSocketsOnly()
        }
        if (baseUrl != null) {
            // Immer sicherstellen, dass der Foreground Service aktiv läuft (verhindert App-Freezer bei Display-Aus!)
            LoeweDmsForegroundService.onStopRequested = { stopInternalOnly() }
            LoeweDmsForegroundService.start(appContext, currentDisplayName, itemsOrder.size)
        }
        return baseUrl
    }

    internal fun startSocketsOnly(): String? {
        if (running.get() && boundPort > 0) {
            return serverBaseUrl
        }
        val wifiIp = findLocalWifiIpv4() ?: return null
        return runCatching {
            val ss = ServerSocket(0)
            ss.reuseAddress = true
            boundIp = wifiIp
            boundPort = ss.localPort
            serverSocket = ss
            running.set(true)

            val pool = Executors.newCachedThreadPool()
            executor = pool

            runCatching {
                val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                multicastLock = wm?.createMulticastLock("LoeweRemoteDlnaSsdp")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }

            // HTTP-Accept-Loop
            pool.execute { acceptHttpLoop(ss) }

            // SSDP-Responder + periodisches ssdp:alive NOTIFY alle 15s (hält Handy dauerhaft im MB180 & TV sichtbar!)
            pool.execute { runSsdpResponderLoop() }
            pool.execute { sendSsdpAliveBurst() }
            pool.execute { runSsdpHeartbeatLoop() }

            "http://$wifiIp:${ss.localPort}"
        }.getOrNull()
    }

    override fun addLocalUris(uris: List<Uri>): List<LocalSharedMediaItem> {
        val baseUrl = startIfNeeded() ?: return sharedItems
        val resolver = appContext.contentResolver
        for (uri in uris) {
            // Dauerhafte Leseberechtigung sichern, damit der Hintergrund-DMS die Datei auch bei gesperrtem Display lesen kann!
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val uriStr = uri.toString()
            val already = sharedItems.firstOrNull { it.contentUri == uriStr }
            if (already != null) continue

            val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: guessMimeFromUri(uriStr)
            var displayName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "Medium"
            var sizeBytes = -1L

            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) {
                                cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                            }
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                sizeBytes = cursor.getLong(sizeIdx)
                            }
                        }
                    }
            }

            if (sizeBytes < 0L) {
                runCatching {
                    resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        if (afd.length >= 0L) sizeBytes = afd.length
                    }
                }
            }

            val id = UUID.randomUUID().toString().replace("-", "").take(12)
            val ext = extensionForMime(mime)
            val httpUrl = "$baseUrl/media/$id$ext"
            val item = LocalSharedMediaItem(
                id = id,
                contentUri = uriStr,
                title = displayName,
                mimeType = mime,
                sizeBytes = sizeBytes.coerceAtLeast(0L),
                httpUrl = httpUrl,
            )
            itemsMap[id] = item
            itemsOrder.add(0, id)
        }
        announceSsdpNow()
        if (running.get()) {
            LoeweDmsForegroundService.start(appContext, currentDisplayName, itemsOrder.size)
        }
        return sharedItems
    }

    override fun addExternalStream(url: String, title: String, mimeType: String): LocalSharedMediaItem? {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            return null
        }
        startIfNeeded() ?: return null
        val existing = sharedItems.firstOrNull { it.httpUrl == cleanUrl }
        if (existing != null) {
            announceSsdpNow()
            return existing
        }
        val id = "ext_" + UUID.randomUUID().toString().replace("-", "").take(10)
        val item = LocalSharedMediaItem(
            id = id,
            contentUri = "",
            title = title.trim().ifBlank { "Loewe Stream" },
            mimeType = mimeType.ifBlank { "video/mpeg" },
            sizeBytes = 0L,
            httpUrl = cleanUrl,
        )
        itemsMap[id] = item
        itemsOrder.add(0, id)
        announceSsdpNow()
        if (running.get()) {
            LoeweDmsForegroundService.start(appContext, currentDisplayName, itemsOrder.size)
        }
        return item
    }

    override fun removeItem(itemId: String): List<LocalSharedMediaItem> {
        itemsOrder.remove(itemId)
        itemsMap.remove(itemId)
        return sharedItems
    }

    override fun clearItems(): List<LocalSharedMediaItem> {
        itemsOrder.clear()
        itemsMap.clear()
        return emptyList()
    }

    override fun announceSsdpNow() {
        if (!running.get()) return
        executor?.execute { sendSsdpAliveBurst() }
    }

    override fun stop() {
        LoeweDmsForegroundService.stop(appContext)
        stopInternalOnly()
    }

    internal fun stopInternalOnly() {
        if (!running.getAndSet(false)) return
        sendSsdpByebyeBurst()
        runCatching { serverSocket?.close() }
        runCatching { ssdpSocket?.close() }
        runCatching { multicastLock?.takeIf { it.isHeld }?.release() }
        serverSocket = null
        ssdpSocket = null
        multicastLock = null
        boundPort = 0
        runCatching { executor?.shutdownNow() }
        executor = null
    }

    // -------------------------------------------------------------------------
    // HTTP + UPnP Request Handling (Range Streaming + ContentDirectory:1)
    // -------------------------------------------------------------------------

    private fun acceptHttpLoop(ss: ServerSocket) {
        while (running.get() && !ss.isClosed) {
            val client = try {
                ss.accept()
            } catch (_: Exception) {
                break
            }
            executor?.execute { handleHttpClient(client) }
        }
    }

    private fun handleHttpClient(socket: Socket) {
        socket.use { sock ->
            runCatching {
                sock.soTimeout = 15_000
                val rawIn = BufferedInputStream(sock.getInputStream())
                val out = sock.getOutputStream()

                // Request-Zeile & Header lesen (Byte-genau, damit Body bei POST intakt bleibt)
                val headerBlock = readHttpHeaderBlock(rawIn) ?: return@runCatching
                val lines = headerBlock.split("\r\n")
                val reqLine = lines.firstOrNull()?.split(' ') ?: return@runCatching
                if (reqLine.size < 2) return@runCatching
                val method = reqLine[0].uppercase()
                val path = reqLine[1].substringBefore('?')

                val headers = HashMap<String, String>()
                lines.drop(1).forEach { line ->
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                }

                when {
                    path == "/device.xml" -> serveXml(out, buildDeviceDescriptionXml())
                    path == "/cds_scpd.xml" -> serveXml(out, CDS_SCPD_XML)
                    path == "/cm_scpd.xml" -> serveXml(out, CM_SCPD_XML)
                    path == "/cds_control" && method == "POST" -> {
                        val contentLen = headers["content-length"]?.toIntOrNull() ?: 0
                        val bodyBytes = if (contentLen in 1..1_000_000) readExactBytes(rawIn, contentLen) else ByteArray(0)
                        val bodyStr = String(bodyBytes, StandardCharsets.UTF_8)
                        val soapAction = headers["soapaction"].orEmpty()
                        handleContentDirectorySoap(out, soapAction, bodyStr)
                    }
                    path == "/cm_control" && method == "POST" -> {
                        handleConnectionManagerSoap(out, headers["soapaction"].orEmpty())
                    }
                    path.startsWith("/media/") -> {
                        val rawId = path.removePrefix("/media/").substringBefore('.')
                        val item = itemsMap[rawId]
                        if (item == null) {
                            writeSimpleResponse(out, "404 Not Found", "text/plain", "Media not found")
                        } else {
                            serveMediaItem(out, item, method, headers["range"])
                        }
                    }
                    else -> writeSimpleResponse(out, "404 Not Found", "text/plain", "Not Found")
                }
            }
        }
    }

    private fun serveMediaItem(
        out: OutputStream,
        item: LocalSharedMediaItem,
        method: String,
        rangeHeader: String?,
    ) {
        val uri = Uri.parse(item.contentUri)
        val resolver = appContext.contentResolver
        val totalSize = item.sizeBytes.takeIf { it > 0L } ?: runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)

        var startByte = 0L
        var endByte = if (totalSize > 0L) totalSize - 1L else -1L
        var isPartial = false

        if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=", ignoreCase = true) && totalSize > 0L) {
            val rangeSpec = rangeHeader.substringAfter('=').substringBefore(',').trim()
            val parts = rangeSpec.split('-')
            val reqStart = parts.getOrNull(0)?.toLongOrNull()
            val reqEnd = parts.getOrNull(1)?.toLongOrNull()
            if (reqStart != null) {
                startByte = reqStart.coerceIn(0L, totalSize - 1L)
                endByte = (reqEnd ?: (totalSize - 1L)).coerceIn(startByte, totalSize - 1L)
                isPartial = true
            }
        }

        val contentLength = if (totalSize > 0L && endByte >= startByte) (endByte - startByte + 1L) else -1L
        val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
        val dlnaTransferMode = if (item.mimeType.startsWith("image/", ignoreCase = true)) "Interactive" else "Streaming"

        val headerStr = buildString {
            append(statusLine).append("\r\n")
            append("Content-Type: ").append(item.mimeType).append("\r\n")
            if (contentLength >= 0L) {
                append("Content-Length: ").append(contentLength).append("\r\n")
            }
            if (totalSize > 0L) {
                append("Accept-Ranges: bytes\r\n")
            }
            if (isPartial && totalSize > 0L) {
                append("Content-Range: bytes ").append(startByte).append('-').append(endByte).append('/').append(totalSize).append("\r\n")
            }
            append("transferMode.dlna.org: ").append(dlnaTransferMode).append("\r\n")
            append("contentFeatures.dlna.org: ").append(buildDlnaContentFeatures(item.mimeType)).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headerStr.toByteArray(StandardCharsets.US_ASCII))
        out.flush()

        if (method == "HEAD") return

        resolver.openInputStream(uri)?.use { input ->
            if (startByte > 0L) {
                var remainingSkip = startByte
                while (remainingSkip > 0L) {
                    val skipped = input.skip(remainingSkip)
                    if (skipped <= 0L) break
                    remainingSkip -= skipped
                }
            }
            val buf = ByteArray(64 * 1024)
            var remaining = if (contentLength >= 0L) contentLength else Long.MAX_VALUE
            while (remaining > 0L && running.get()) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val read = input.read(buf, 0, toRead)
                if (read <= 0) break
                out.write(buf, 0, read)
                if (contentLength >= 0L) remaining -= read
            }
            out.flush()
        }
    }

    private fun handleContentDirectorySoap(
        out: OutputStream,
        soapAction: String,
        bodyXml: String,
    ) {
        when {
            soapAction.contains("GetSystemUpdateID", ignoreCase = true) -> {
                val resp = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
<s:Body><u:GetSystemUpdateIDResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><Id>${itemsOrder.size + 1}</Id></u:GetSystemUpdateIDResponse></s:Body></s:Envelope>"""
                serveXml(out, resp)
            }
            soapAction.contains("GetSearchCapabilities", ignoreCase = true) -> {
                val resp = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
<s:Body><u:GetSearchCapabilitiesResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><SearchCaps></SearchCaps></u:GetSearchCapabilitiesResponse></s:Body></s:Envelope>"""
                serveXml(out, resp)
            }
            soapAction.contains("GetSortCapabilities", ignoreCase = true) -> {
                val resp = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
<s:Body><u:GetSortCapabilitiesResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><SortCaps></SortCaps></u:GetSortCapabilitiesResponse></s:Body></s:Envelope>"""
                serveXml(out, resp)
            }
            else -> {
                // ContentDirectory:1#Browse (MB180 MediaHome-kompatibel mit Kategorien, BrowseMetadata & Paginierung!)
                val objectId = Regex("<ObjectID>([^<]*)</ObjectID>", RegexOption.IGNORE_CASE)
                    .find(bodyXml)?.groupValues?.get(1)?.trim().orEmpty().ifBlank { "0" }
                val browseFlag = Regex("<BrowseFlag>([^<]*)</BrowseFlag>", RegexOption.IGNORE_CASE)
                    .find(bodyXml)?.groupValues?.get(1)?.trim().orEmpty()
                val startIndex = Regex("<StartingIndex>(\\d+)</StartingIndex>", RegexOption.IGNORE_CASE)
                    .find(bodyXml)?.groupValues?.get(1)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                val requestedCount = Regex("<RequestedCount>(\\d+)</RequestedCount>", RegexOption.IGNORE_CASE)
                    .find(bodyXml)?.groupValues?.get(1)?.toIntOrNull()?.coerceAtLeast(0) ?: 0

                val allItems = sharedItems
                val videoItems = allItems.filter { it.mimeType.startsWith("video/", ignoreCase = true) }
                val photoItems = allItems.filter { it.mimeType.startsWith("image/", ignoreCase = true) }
                val musicItems = allItems.filter { it.mimeType.startsWith("audio/", ignoreCase = true) }

                data class VirtualFolder(val id: String, val title: String, val items: List<LocalSharedMediaItem>)
                val folders = buildList {
                    if (videoItems.isNotEmpty()) add(VirtualFolder("videos", "Videos", videoItems))
                    if (photoItems.isNotEmpty()) add(VirtualFolder("photos", "Fotos", photoItems))
                    if (musicItems.isNotEmpty()) add(VirtualFolder("music", "Musik", musicItems))
                    add(VirtualFolder("all", "Alle Medien", allItems))
                }

                fun appendItemXml(sb: StringBuilder, item: LocalSharedMediaItem, parentId: String) {
                    val protoInfo = buildDlnaProtocolInfo(item.mimeType)
                    sb.append("<item id=\"").append(LoeweXmlSupport.escapeXml(item.id))
                        .append("\" parentID=\"").append(LoeweXmlSupport.escapeXml(parentId))
                        .append("\" restricted=\"1\">")
                    sb.append("<dc:title>").append(LoeweXmlSupport.escapeXml(item.title)).append("</dc:title>")
                    sb.append("<upnp:class>").append(item.upnpClass).append("</upnp:class>")
                    sb.append("<res protocolInfo=\"").append(LoeweXmlSupport.escapeXml(protoInfo)).append("\"")
                    if (item.sizeBytes > 0L) sb.append(" size=\"").append(item.sizeBytes).append("\"")
                    sb.append(">").append(LoeweXmlSupport.escapeXml(item.httpUrl)).append("</res>")
                    sb.append("</item>")
                }

                fun appendFolderXml(sb: StringBuilder, folder: VirtualFolder) {
                    sb.append("<container id=\"").append(folder.id)
                        .append("\" parentID=\"0\" restricted=\"1\" searchable=\"0\" childCount=\"")
                        .append(folder.items.size).append("\">")
                    sb.append("<dc:title>").append(LoeweXmlSupport.escapeXml(folder.title)).append("</dc:title>")
                    sb.append("<upnp:class>object.container.storageFolder</upnp:class>")
                    sb.append("</container>")
                }

                val isMetadata = browseFlag.equals("BrowseMetadata", ignoreCase = true)
                var numberReturned = 0
                var totalMatches = 0

                val didl = buildString {
                    append("<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" ")
                    append("xmlns:dc=\"http://purl.org/dc/elements/1.1/\" ")
                    append("xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">")

                    if (isMetadata) {
                        when (objectId) {
                            "0" -> {
                                append("<container id=\"0\" parentID=\"-1\" restricted=\"1\" childCount=\"")
                                    .append(folders.size).append("\"><dc:title>")
                                    .append(LoeweXmlSupport.escapeXml(serverDisplayName))
                                    .append("</dc:title><upnp:class>object.container.storageFolder</upnp:class></container>")
                                numberReturned = 1
                                totalMatches = 1
                            }
                            else -> {
                                val folder = folders.firstOrNull { it.id == objectId }
                                val item = itemsMap[objectId]
                                when {
                                    folder != null -> {
                                        appendFolderXml(this, folder)
                                        numberReturned = 1
                                        totalMatches = 1
                                    }
                                    item != null -> {
                                        appendItemXml(this, item, "all")
                                        numberReturned = 1
                                        totalMatches = 1
                                    }
                                }
                            }
                        }
                    } else if (objectId == "0") {
                        totalMatches = folders.size
                        val slice = slicePage(folders, startIndex, requestedCount)
                        numberReturned = slice.size
                        slice.forEach { appendFolderXml(this, it) }
                    } else {
                        val targetList = when (objectId) {
                            "videos" -> videoItems
                            "photos" -> photoItems
                            "music" -> musicItems
                            else -> allItems
                        }
                        totalMatches = targetList.size
                        val slice = slicePage(targetList, startIndex, requestedCount)
                        numberReturned = slice.size
                        slice.forEach { appendItemXml(this, it, objectId) }
                    }

                    append("</DIDL-Lite>")
                }

                val resp = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
<s:Body><u:BrowseResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">
<Result>${LoeweXmlSupport.escapeXml(didl)}</Result>
<NumberReturned>$numberReturned</NumberReturned>
<TotalMatches>$totalMatches</TotalMatches>
<UpdateID>${allItems.size + 1}</UpdateID>
</u:BrowseResponse></s:Body></s:Envelope>"""
                serveXml(out, resp)
            }
        }
    }

    private fun handleConnectionManagerSoap(out: OutputStream, soapAction: String) {
        val resp = if (soapAction.contains("GetProtocolInfo", ignoreCase = true)) {
            """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
<s:Body><u:GetProtocolInfoResponse xmlns:u="urn:schemas-upnp-org:service:ConnectionManager:1">
<Source>http-get:*:video/mp4:*,http-get:*:video/mpeg:*,http-get:*:video/x-matroska:*,http-get:*:audio/mpeg:*,http-get:*:audio/flac:*,http-get:*:image/jpeg:*,http-get:*:image/png:*</Source>
<Sink></Sink>
</u:GetProtocolInfoResponse></s:Body></s:Envelope>"""
        } else {
            """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
<s:Body><u:GetCurrentConnectionIDsResponse xmlns:u="urn:schemas-upnp-org:service:ConnectionManager:1"><ConnectionIDs>0</ConnectionIDs></u:GetCurrentConnectionIDsResponse></s:Body></s:Envelope>"""
        }
        serveXml(out, resp)
    }

    private fun buildDeviceDescriptionXml(): String {
        val safeName = LoeweXmlSupport.escapeXml(serverDisplayName)
        return """<?xml version="1.0" encoding="utf-8"?>
<root xmlns="urn:schemas-upnp-org:device-1-0" xmlns:dlna="urn:schemas-dlna-org:device-1-0">
  <specVersion><major>1</major><minor>0</minor></specVersion>
  <device>
    <deviceType>urn:schemas-upnp-org:device:MediaServer:1</deviceType>
    <dlna:X_DLNADOC xmlns:dlna="urn:schemas-dlna-org:device-1-0">DMS-1.50</dlna:X_DLNADOC>
    <friendlyName>$safeName</friendlyName>
    <manufacturer>Loewe Buddy</manufacturer>
    <modelDescription>Loewe Buddy Android DLNA MediaServer</modelDescription>
    <modelName>Loewe Buddy DMS</modelName>
    <modelNumber>1.0</modelNumber>
    <UDN>$serverUuid</UDN>
    <serviceList>
      <service>
        <serviceType>urn:schemas-upnp-org:service:ContentDirectory:1</serviceType>
        <serviceId>urn:upnp-org:serviceId:ContentDirectory</serviceId>
        <SCPDURL>/cds_scpd.xml</SCPDURL>
        <controlURL>/cds_control</controlURL>
        <eventSubURL>/cds_event</eventSubURL>
      </service>
      <service>
        <serviceType>urn:schemas-upnp-org:service:ConnectionManager:1</serviceType>
        <serviceId>urn:upnp-org:serviceId:ConnectionManager</serviceId>
        <SCPDURL>/cm_scpd.xml</SCPDURL>
        <controlURL>/cm_control</controlURL>
        <eventSubURL>/cm_event</eventSubURL>
      </service>
    </serviceList>
  </device>
</root>"""
    }

    // -------------------------------------------------------------------------
    // SSDP Multicast Responder & Alive Announcements (macht Handy im MB180 sichtbar!)
    // -------------------------------------------------------------------------

    private fun runSsdpResponderLoop() {
        runCatching {
            val group = InetAddress.getByName("239.255.255.250")
            val wifiIface = findWifiNetworkInterface()
            val ms = MulticastSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(1900))
                if (wifiIface != null) {
                    runCatching { networkInterface = wifiIface }
                    runCatching { joinGroup(InetSocketAddress(group, 1900), wifiIface) }
                        .onFailure { joinGroup(group) }
                } else {
                    joinGroup(group)
                }
                soTimeout = 3_000
            }
            ssdpSocket = ms
            val buf = ByteArray(2_048)
            while (running.get() && !ms.isClosed) {
                val pkt = DatagramPacket(buf, buf.size)
                try {
                    ms.receive(pkt)
                } catch (_: Exception) {
                    continue
                }
                val text = String(pkt.data, 0, pkt.length, StandardCharsets.UTF_8)
                if (!text.startsWith("M-SEARCH", ignoreCase = true)) continue
                val stLine = text.lineSequence()
                    .firstOrNull { it.startsWith("ST:", ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.trim()
                    .orEmpty()
                if (stLine.equals("ssdp:all", ignoreCase = true)) {
                    // UPnP 1.0 Spec: bei ssdp:all alle 5 Targets beantworten (MB180 erwartet rootdevice + MediaServer + ContentDirectory)
                    listOf(
                        "upnp:rootdevice",
                        serverUuid,
                        "urn:schemas-upnp-org:device:MediaServer:1",
                        "urn:schemas-upnp-org:service:ContentDirectory:1",
                        "urn:schemas-upnp-org:service:ConnectionManager:1",
                    ).forEach { target ->
                        sendSsdpSearchReply(pkt.address, pkt.port, target)
                    }
                } else if (
                    stLine.equals("upnp:rootdevice", ignoreCase = true) ||
                    stLine.equals(serverUuid, ignoreCase = true) ||
                    stLine.contains("MediaServer:1", ignoreCase = true) ||
                    stLine.contains("ContentDirectory:1", ignoreCase = true) ||
                    stLine.contains("ConnectionManager:1", ignoreCase = true)
                ) {
                    sendSsdpSearchReply(pkt.address, pkt.port, stLine)
                }
            }
        }
    }

    private fun runSsdpHeartbeatLoop() {
        while (running.get()) {
            try {
                Thread.sleep(15_000L)
            } catch (_: InterruptedException) {
                break
            }
            if (running.get()) {
                sendSsdpAliveBurst()
            }
        }
    }

    private fun sendSsdpByebyeBurst() {
        val targets = listOf(
            "upnp:rootdevice",
            serverUuid,
            "urn:schemas-upnp-org:device:MediaServer:1",
            "urn:schemas-upnp-org:service:ContentDirectory:1",
            "urn:schemas-upnp-org:service:ConnectionManager:1",
        )
        runCatching {
            val group = InetAddress.getByName("239.255.255.250")
            DatagramSocket().use { sock ->
                for (nt in targets) {
                    val usn = if (nt == serverUuid) serverUuid else "$serverUuid::$nt"
                    val msg = buildString {
                        append("NOTIFY * HTTP/1.1\r\n")
                        append("HOST: 239.255.255.250:1900\r\n")
                        append("NT: ").append(nt).append("\r\n")
                        append("NTS: ssdp:byebye\r\n")
                        append("USN: ").append(usn).append("\r\n\r\n")
                    }.toByteArray(StandardCharsets.US_ASCII)
                    sock.send(DatagramPacket(msg, msg.size, group, 1900))
                }
            }
        }
    }

    private fun <T> slicePage(list: List<T>, startIndex: Int, requestedCount: Int): List<T> {
        if (startIndex >= list.size) return emptyList()
        val end = if (requestedCount <= 0) list.size else minOf(list.size, startIndex + requestedCount)
        return list.subList(startIndex, end)
    }

    private fun findWifiNetworkInterface(): NetworkInterface? = runCatching {
        val ifaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        ifaces.firstOrNull { iface ->
            iface.isUp && !iface.isLoopback && iface.supportsMulticast() &&
                iface.inetAddresses.toList().any { it is Inet4Address && !it.isLoopbackAddress } &&
                (iface.name.startsWith("wlan", ignoreCase = true) || iface.name.startsWith("eth", ignoreCase = true))
        } ?: ifaces.firstOrNull { iface ->
            iface.isUp && !iface.isLoopback && iface.supportsMulticast() &&
                iface.inetAddresses.toList().any { it is Inet4Address && !it.isLoopbackAddress }
        }
    }.getOrNull()

    private fun sendSsdpSearchReply(address: InetAddress, port: Int, st: String) {
        val base = serverBaseUrl ?: return
        val usn = if (st == serverUuid) serverUuid else "$serverUuid::$st"
        val reply = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("CACHE-CONTROL: max-age=1800\r\n")
            append("EXT:\r\n")
            append("LOCATION: ").append(base).append("/device.xml\r\n")
            append("SERVER: Linux/3.10 UPnP/1.0 DLNADOC/1.50 LoeweBuddy/1.2\r\n")
            append("ST: ").append(st).append("\r\n")
            append("USN: ").append(usn).append("\r\n\r\n")
        }.toByteArray(StandardCharsets.US_ASCII)
        runCatching {
            DatagramSocket().use { s ->
                s.send(DatagramPacket(reply, reply.size, address, port))
            }
        }
    }

    private fun sendSsdpAliveBurst() {
        val base = serverBaseUrl ?: return
        val targets = listOf(
            "upnp:rootdevice",
            serverUuid,
            "urn:schemas-upnp-org:device:MediaServer:1",
            "urn:schemas-upnp-org:service:ContentDirectory:1",
            "urn:schemas-upnp-org:service:ConnectionManager:1",
        )
        runCatching {
            val group = InetAddress.getByName("239.255.255.250")
            DatagramSocket().use { sock ->
                for (nt in targets) {
                    val usn = if (nt == serverUuid) serverUuid else "$serverUuid::$nt"
                    val msg = buildString {
                        append("NOTIFY * HTTP/1.1\r\n")
                        append("HOST: 239.255.255.250:1900\r\n")
                        append("CACHE-CONTROL: max-age=1800\r\n")
                        append("LOCATION: ").append(base).append("/device.xml\r\n")
                        append("NT: ").append(nt).append("\r\n")
                        append("NTS: ssdp:alive\r\n")
                        append("SERVER: Linux/3.10 UPnP/1.0 DLNADOC/1.50 LoeweBuddy/1.2\r\n")
                        append("USN: ").append(usn).append("\r\n\r\n")
                    }.toByteArray(StandardCharsets.US_ASCII)
                    sock.send(DatagramPacket(msg, msg.size, group, 1900))
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Hilfsfunktionen (inkl. strikter DLNA 1.50 Header für Loewe MB180 MediaHome)
    // -------------------------------------------------------------------------

    private fun buildDlnaContentFeatures(mimeType: String): String = Companion.buildDlnaContentFeatures(mimeType)

    private fun buildDlnaProtocolInfo(mimeType: String): String = Companion.buildDlnaProtocolInfo(mimeType)

    private fun serveXml(out: OutputStream, xml: String) {
        val bytes = xml.toByteArray(StandardCharsets.UTF_8)
        val hdr = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/xml; charset=\"utf-8\"\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(hdr.toByteArray(StandardCharsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun writeSimpleResponse(out: OutputStream, status: String, contentType: String, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val hdr = "HTTP/1.1 $status\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(hdr.toByteArray(StandardCharsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun readHttpHeaderBlock(input: BufferedInputStream): String? {
        val out = ByteArray(16 * 1024)
        var pos = 0
        while (pos < out.size) {
            val b = input.read()
            if (b == -1) break
            out[pos++] = b.toByte()
            if (pos >= 4 &&
                out[pos - 4] == '\r'.code.toByte() &&
                out[pos - 3] == '\n'.code.toByte() &&
                out[pos - 2] == '\r'.code.toByte() &&
                out[pos - 1] == '\n'.code.toByte()
            ) {
                return String(out, 0, pos - 4, StandardCharsets.ISO_8859_1)
            }
        }
        return if (pos > 0) String(out, 0, pos, StandardCharsets.ISO_8859_1) else null
    }

    private fun readExactBytes(input: BufferedInputStream, length: Int): ByteArray {
        val buf = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buf, offset, length - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == length) buf else buf.copyOf(offset)
    }

    private fun findLocalWifiIpv4(): String? = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        var fallback: String? = null
        for (iface in interfaces) {
            if (!iface.isUp || iface.isLoopback) continue
            val isWifi = iface.name.startsWith("wlan", ignoreCase = true) || iface.name.startsWith("eth", ignoreCase = true)
            for (addr in iface.inetAddresses.toList()) {
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    val ip = addr.hostAddress ?: continue
                    if (isWifi) return ip
                    if (fallback == null) fallback = ip
                }
            }
        }
        fallback
    }.getOrNull()

    private fun guessMimeFromUri(uri: String): String {
        val lower = uri.lowercase()
        return when {
            lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "video/mp4"
            lower.endsWith(".mkv") -> "video/x-matroska"
            lower.endsWith(".ts") || lower.endsWith(".mpg") || lower.endsWith(".mpeg") -> "video/mpeg"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".flac") -> "audio/flac"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".png") -> "image/png"
            else -> "video/mp4"
        }
    }

    private fun extensionForMime(mime: String): String = when (mime.lowercase()) {
        "video/mp4" -> ".mp4"
        "video/mpeg" -> ".mpg"
        "video/x-matroska" -> ".mkv"
        "audio/mpeg" -> ".mp3"
        "audio/flac" -> ".flac"
        "audio/wav" -> ".wav"
        "image/jpeg" -> ".jpg"
        "image/png" -> ".png"
        else -> ".bin"
    }

    companion object {
        @Volatile
        private var singletonInstance: LocalDlnaMediaServer? = null

        fun getInstance(context: Context): LocalDlnaMediaServer =
            singletonInstance ?: synchronized(this) {
                singletonInstance ?: LocalDlnaMediaServer(context.applicationContext).also {
                    singletonInstance = it
                }
            }

        fun getInstanceIfCreated(): LocalDlnaMediaServer? = singletonInstance

        /**
         * Erzeugt strikte DLNA-1.50-`contentFeatures.dlna.org`-Header (u. a. für Loewe MB180 MediaHome).
         */
        fun buildDlnaContentFeatures(mimeType: String): String = when (mimeType.trim().lowercase()) {
            "image/jpeg", "image/jpg" ->
                "DLNA.ORG_PN=JPEG_LRG;DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=00D00000000000000000000000000000"
            "image/png" ->
                "DLNA.ORG_PN=PNG_LRG;DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=00D00000000000000000000000000000"
            "audio/mpeg", "audio/mp3" ->
                "DLNA.ORG_PN=MP3;DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
            "video/mp4" ->
                "DLNA.ORG_PN=AVC_MP4_MP_SD_AAC_MULT5;DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
            "video/mpeg" ->
                "DLNA.ORG_PN=MPEG_PS_PAL;DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
            else ->
                if (mimeType.startsWith("image/", ignoreCase = true)) {
                    "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=00D00000000000000000000000000000"
                } else {
                    "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
                }
        }

        /**
         * Erzeugt den kompletten UPnP-DIDL-Lite-`protocolInfo`-String inkl. DLNA-1.50-Profilen.
         */
        fun buildDlnaProtocolInfo(mimeType: String): String {
            val safeMime = mimeType.trim().ifBlank { "video/mpeg" }
            return "http-get:*:$safeMime:${buildDlnaContentFeatures(safeMime)}"
        }

        fun buildDefaultDmsName(context: Context): String {
            val userDeviceName = runCatching {
                Settings.Global.getString(context.contentResolver, "device_name")
            }.getOrNull()?.trim().orEmpty()
            val model = Build.MODEL?.trim().orEmpty()
            val suffix = userDeviceName.ifBlank { model }.ifBlank { "Android" }
            return if (suffix.startsWith("LoeweBuddy-", ignoreCase = true) ||
                suffix.startsWith("LoeweRemote-", ignoreCase = true)
            ) {
                suffix
            } else {
                "LoeweBuddy-$suffix"
            }
        }

        private const val CDS_SCPD_XML = """<?xml version="1.0" encoding="utf-8"?>
<scpd xmlns="urn:schemas-upnp-org:service-1-0"><specVersion><major>1</major><minor>0</minor></specVersion>
<actionList><action><name>Browse</name></action><action><name>GetSystemUpdateID</name></action><action><name>GetSearchCapabilities</name></action><action><name>GetSortCapabilities</name></action></actionList>
<serviceStateTable><stateVariable sendEvents="yes"><name>SystemUpdateID</name><dataType>ui4</dataType></stateVariable></serviceStateTable></scpd>"""

        private const val CM_SCPD_XML = """<?xml version="1.0" encoding="utf-8"?>
<scpd xmlns="urn:schemas-upnp-org:service-1-0"><specVersion><major>1</major><minor>0</minor></specVersion>
<actionList><action><name>GetProtocolInfo</name></action><action><name>GetCurrentConnectionIDs</name></action></actionList>
<serviceStateTable><stateVariable sendEvents="yes"><name>SourceProtocolInfo</name><dataType>string</dataType></stateVariable></serviceStateTable></scpd>"""
    }
}
