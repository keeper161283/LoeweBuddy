package de.loewe.remote.data.soap

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets

class Http10SocketTransportTest {

    @Test
    fun postSoap_sendsHttp10WithConnectionCloseAndReadsEofBody() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        try {
            var capturedRequestLine = ""
            val capturedHeaders = mutableListOf<String>()

            val serverJob = async(Dispatchers.IO) {
                server.accept().use { client ->
                    val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII))
                    capturedRequestLine = reader.readLine().orEmpty()
                    var contentLength = 0
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        capturedHeaders.add(line)
                        if (line.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = line.substringAfter(':').trim().toInt()
                        }
                    }
                    val chars = CharArray(contentLength)
                    if (contentLength > 0) reader.read(chars)

                    val responseBody = "<env:Envelope><env:Body><ok/></env:Body></env:Envelope>"
                    val rawHttp = "HTTP/1.0 200 OK\r\nContent-Type: text/xml; charset=utf-8\r\n\r\n$responseBody"
                    client.getOutputStream().write(rawHttp.toByteArray(StandardCharsets.UTF_8))
                    client.getOutputStream().flush()
                }
            }

            val transport = Http10SocketTransport()
            val response = transport.postSoap(
                HttpTransportRequest(
                    host = "127.0.0.1",
                    port = server.localPort,
                    path = "/loewe_tablet_0001",
                    soapAction = "urn:loewe.de:RemoteTV:Tablet#GetDeviceData",
                    bodyXml = "<test/>",
                    protocol = LoeweHttpProtocol.HTTP_1_0,
                ),
            )
            serverJob.await()

            assertEquals("POST /loewe_tablet_0001 HTTP/1.0", capturedRequestLine)
            assertTrue(capturedHeaders.any { it.equals("Connection: close", ignoreCase = true) })
            assertEquals(200, response.statusCode)
            assertEquals("<env:Envelope><env:Body><ok/></env:Body></env:Envelope>", response.body)
        } finally {
            server.close()
        }
    }

    @Test
    fun postSoap_decodesHttp11ChunkedResponse() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        try {
            val serverJob = async(Dispatchers.IO) {
                server.accept().use { client ->
                    val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII))
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val chunked = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Transfer-Encoding: chunked\r\n")
                        append("Content-Type: text/xml; charset=utf-8\r\n\r\n")
                        append("5\r\n<tag>\r\n")
                        append("6\r\n</tag>\r\n")
                        append("0\r\n\r\n")
                    }
                    client.getOutputStream().write(chunked.toByteArray(StandardCharsets.UTF_8))
                    client.getOutputStream().flush()
                }
            }

            val transport = Http10SocketTransport()
            val response = transport.postSoap(
                HttpTransportRequest(
                    host = "127.0.0.1",
                    port = server.localPort,
                    path = "/loewe_tablet_0001",
                    soapAction = "urn:loewe.de:RemoteTV:Tablet#GetDeviceData",
                    bodyXml = "<test/>",
                ),
            )
            serverJob.await()

            assertEquals(200, response.statusCode)
            assertEquals("<tag></tag>", response.body)
        } finally {
            server.close()
        }
    }

    @Test
    fun postSoap_rejectsPublicHostWhenRestrictedToLocalNetwork() = runBlocking {
        val transport = Http10SocketTransport()
        try {
            transport.postSoap(
                HttpTransportRequest(
                    host = "8.8.8.8",
                    port = 905,
                    path = "/loewe_tablet_0001",
                    soapAction = "urn:loewe.de:RemoteTV:Tablet#GetDeviceData",
                    bodyXml = "<test/>",
                    restrictToLocalNetwork = true,
                ),
            )
            fail("Erwartete LoeweNetworkException für öffentliche IP")
        } catch (e: LoeweNetworkException) {
            assertTrue(e.message.orEmpty().contains("Heimnetz"))
        }
    }
}
