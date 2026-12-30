package de.loewe.remote.data.network

import de.loewe.remote.data.soap.LoeweModelCatalog
import de.loewe.remote.data.soap.LoeweSoapClient
import de.loewe.remote.data.soap.LoeweSoapConfig
import de.loewe.remote.data.soap.LoeweXmlSupport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale

data class DiscoveredLoeweTv(
    val ip: String,
    val chassis: String = "",
    val swVersion: String = "",
    val macAddress: String = "",
    val macAddressWlan: String = "",
    val networkConnectionType: String = "",
    val modelName: String = "",
    val articleNumber: String = "",
    val serialNumber: String = "",
    val drPlusAvailable: Boolean? = null,
) {
    val suggestedName: String
        get() = modelName.ifBlank {
            chassis.takeIf { it.isNotBlank() }?.let { "Loewe ($it)" } ?: "Loewe ($ip)"
        }
}

/**
 * Gerätemetadaten aus der UPnP-Device-Description XML des Loewe TV
 * (enthält auf SL320/SL420 u. a. `friendlyName`, `modelName`, `modelNumber` und `serialNumber`).
 */
data class UpnpDeviceInfo(
    val friendlyName: String = "",
    val modelName: String = "",
    val modelNumber: String = "",
    val serialNumber: String = "",
    val manufacturer: String = "",
    val descriptionUrl: String = "",
) {
    val cleanFriendlyName: String
        get() = friendlyName.trim()
            .removePrefix("TV:")
            .removePrefix("tv:")
            .trim()

    val resolvedModelName: String?
        get() = LoeweModelCatalog.resolveModelName(
            explicitModel = modelName.ifBlank { null },
            articleNumber = modelNumber.ifBlank { null },
            serialNumber = serialNumber.ifBlank { null },
            deviceName = cleanFriendlyName.ifBlank { null },
        ) ?: cleanFriendlyName.ifBlank { null }
}

data class UpnpMediaEntry(
    val objectId: String,
    val title: String,
    val streamUrl: String?,
    val thumbnailUrl: String? = null,
    val isContainer: Boolean,
    val folderPath: String = "",
)

interface LoeweLanGateway {
    suspend fun discoverLoeweTvs(
        soapClient: LoeweSoapClient,
        knownIpHint: String? = null,
        port: Int = LoeweSoapConfig.DEFAULT_PORT,
    ): List<DiscoveredLoeweTv>

    suspend fun fetchUpnpDeviceInfo(tvIp: String): UpnpDeviceInfo?

    suspend fun sendWakeOnLan(macAddress: String): Result<Unit>

    suspend fun browseUpnpMediaItems(
        tvIp: String,
        isLiveTv: Boolean,
        maxItems: Int = 100,
    ): List<UpnpMediaEntry>

    suspend fun findUpnpStreamUrl(
        tvIp: String,
        targetTitle: String,
        isLiveTv: Boolean,
    ): String?

    /**
     * Prüft, ob [targetIp] im selben lokalen IPv4-WLAN-/LAN-Subnetz wie ein aktives
     * Nicht-Loopback-/Nicht-P2P-Interface des Endgeräts liegt (Plausibilitätsprüfung für Wake-on-LAN).
     */
    suspend fun isHostInLocalLanSubnet(targetIp: String): Boolean = true
}

/**
 * Lokale Heimnetz-Werkzeuge für Loewe TVs:
 * - Paralleles Port-905-Discovery (`GetDeviceData` + UPnP-Gerätebeschreibung für Modell & SN)
 * - Wake-on-LAN Magic Packet (UDP Port 9 & 7)
 * - UPnP/DLNA ContentDirectory Browse für Live-TV-Kanäle, DR+-Aufnahmen & Vorschaubilder
 */
class LoeweLanTools(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LoeweLanGateway {
    /**
     * Durchsucht das aktive lokale /24-Heimnetz nach Loewe TVs auf Port 905
     * und kombiniert `GetDeviceData` mit UPnP-Metadaten (Modellname + Seriennummer).
     */
    override suspend fun discoverLoeweTvs(
        soapClient: LoeweSoapClient,
        knownIpHint: String?,
        port: Int,
    ): List<DiscoveredLoeweTv> = withContext(ioDispatcher) {
        val prefixes = collectLocalIpv4Prefixes(knownIpHint)
        if (prefixes.isEmpty()) return@withContext emptyList()

        val candidates = prefixes.flatMap { prefix -> (1..254).map { "$prefix.$it" } }.distinct()
        val semaphore = Semaphore(32)

        val soapDiscovered = coroutineScope {
            candidates.map { ip ->
                async {
                    semaphore.withPermit {
                        if (isPortOpen(ip, port, timeoutMs = 380)) {
                            val data = runCatching {
                                soapClient.getDeviceData(host = ip, clientId = null, forceRefresh = true)
                            }.getOrNull()
                            val upnp = runCatching { fetchUpnpDeviceInfo(ip) }.getOrNull()

                            val resolvedArticle = data?.articleNumber?.ifBlank { null }
                                ?: upnp?.modelNumber?.ifBlank { null }
                                ?: ""
                            val resolvedSerial = data?.serialNumber?.takeIf { isValidLoeweSerial(it) }
                                ?: upnp?.serialNumber?.takeIf { isValidLoeweSerial(it) }
                                ?: ""
                            val resolvedModel = data?.resolvedModelName?.takeIf { it.isNotBlank() && !it.equals(data.chassis, ignoreCase = true) }
                                ?: upnp?.resolvedModelName?.takeIf { it.isNotBlank() }
                                ?: LoeweModelCatalog.resolveModelName(
                                    articleNumber = resolvedArticle.ifBlank { null },
                                    serialNumber = resolvedSerial.ifBlank { null },
                                )
                                ?: data?.resolvedModelName.orEmpty()

                            return@withPermit if (data != null || upnp != null) {
                                val detectedConn = LoeweNetworkConnectionDetector.detectConnectionType(
                                    macAddressLan = data?.macAddress,
                                    macAddressWlan = data?.macAddressWlan,
                                    activeIp = ip,
                                )
                                DiscoveredLoeweTv(
                                    ip = ip,
                                    chassis = data?.chassis.orEmpty(),
                                    swVersion = data?.swVersion.orEmpty(),
                                    macAddress = data?.macAddress?.ifBlank { data.macAddressWlan.orEmpty() }.orEmpty(),
                                    macAddressWlan = data?.macAddressWlan.orEmpty(),
                                    networkConnectionType = detectedConn.wireValue,
                                    modelName = resolvedModel,
                                    articleNumber = resolvedArticle,
                                    serialNumber = resolvedSerial,
                                    drPlusAvailable = data?.drPlusAvailable,
                                )
                            } else {
                                DiscoveredLoeweTv(ip = ip)
                            }
                        }

                        // Charakteristische Loewe MB180-Signatur (kein Port 905, aber Port 23 + Port 111 offen)
                        if (isPortOpen(ip, 111, timeoutMs = 220) && isPortOpen(ip, 23, timeoutMs = 220)) {
                            val upnp = runCatching { fetchUpnpDeviceInfo(ip) }.getOrNull()
                            return@withPermit DiscoveredLoeweTv(
                                ip = ip,
                                chassis = "MB180",
                                modelName = upnp?.resolvedModelName?.takeIf { it.isNotBlank() }
                                    ?: "Loewe MB180 (DLNA-Player)",
                                articleNumber = upnp?.modelNumber.orEmpty(),
                                serialNumber = upnp?.serialNumber?.takeIf { isValidLoeweSerial(it) }.orEmpty(),
                                drPlusAvailable = false,
                            )
                        }
                        null
                    }
                }
            }.awaitAll().filterNotNull()
        }

        // Zusätzlich per SSDP/DLNA erkannte Loewe- & MB180-Geräte aufnehmen (auch wenn Port 905 nicht offen ist!)
        val byIp = LinkedHashMap<String, DiscoveredLoeweTv>()
        soapDiscovered.forEach { byIp[it.ip] = it }

        val dlnaTvs = runCatching {
            LoeweDlnaClient( ioDispatcher).discoverDlnaDevices()
        }.getOrDefault(emptyList()).filter { it.isLoewe || it.isMb180 }

        for (dlna in dlnaTvs) {
            if (byIp.containsKey(dlna.ip)) continue
            val chassis = dlna.chassisHint.ifBlank { if (dlna.isMb180) "MB180" else "DLNA" }
            byIp[dlna.ip] = DiscoveredLoeweTv(
                ip = dlna.ip,
                chassis = chassis,
                modelName = dlna.friendlyName.ifBlank { dlna.modelName.ifBlank { "Loewe ($chassis)" } },
            )
        }

        byIp.values.sortedBy { it.ip }
    }

    /**
     * Ermittelt Modellname, Artikelnummer und echte Seriennummer des Loewe TV über alle
     * UPnP-Device-Descriptions (ignoriert synthetische Renderer-IDs wie `mr2`).
     */
    override suspend fun fetchUpnpDeviceInfo(tvIp: String): UpnpDeviceInfo? = withContext(ioDispatcher) {
        val locations = discoverUpnpLocationsForIp(tvIp)
        val parsed = locations.mapNotNull { location ->
            runCatching { parseUpnpDeviceDescription(location) }.getOrNull()
        }
        if (parsed.isEmpty()) return@withContext null

        val bestArticle = parsed.firstNotNullOfOrNull { info ->
            extractLoeweArticleNumber(info.modelNumber)
                ?: extractLoeweArticleNumber(info.modelName)
                ?: extractLoeweArticleNumber(info.friendlyName)
                ?: extractLoeweArticleNumber(info.serialNumber)
        }.orEmpty()

        val bestSerial = parsed.firstNotNullOfOrNull { info ->
            info.serialNumber.takeIf { isValidLoeweSerial(it) }
        }.orEmpty()

        val bestFriendly = parsed.firstNotNullOfOrNull { info ->
            info.cleanFriendlyName.takeIf {
                it.isNotBlank() &&
                    !it.contains("MediaRenderer", ignoreCase = true) &&
                    !it.contains("DR+ Server", ignoreCase = true)
            }
        } ?: parsed.firstNotNullOfOrNull { it.cleanFriendlyName.takeIf(String::isNotBlank) }.orEmpty()

        val bestModelName = parsed.firstNotNullOfOrNull { info ->
            info.modelName.takeIf {
                it.isNotBlank() &&
                    !it.equals("Loewe TV", ignoreCase = true) &&
                    !it.contains("DR+ Server", ignoreCase = true) &&
                    !it.contains("Multiroom", ignoreCase = true)
            }
        } ?: bestFriendly

        UpnpDeviceInfo(
            friendlyName = bestFriendly,
            modelName = bestModelName,
            modelNumber = bestArticle,
            serialNumber = bestSerial,
            manufacturer = parsed.firstNotNullOfOrNull { it.manufacturer.takeIf(String::isNotBlank) }.orEmpty(),
            descriptionUrl = parsed.first().descriptionUrl,
        )
    }

    /**
     * Sendet ein Wake-on-LAN Magic Packet (6× 0xFF + 16× MAC) an die Broadcast-Adressen im LAN.
     */
    override suspend fun sendWakeOnLan(macAddress: String): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val macBytes = parseMacAddress(macAddress)
            val packetBytes = ByteArray(6 + 16 * 6)
            for (i in 0 until 6) {
                packetBytes[i] = 0xFF.toByte()
            }
            for (rep in 0 until 16) {
                System.arraycopy(macBytes, 0, packetBytes, 6 + rep * 6, 6)
            }

            val broadcasts = collectBroadcastAddresses()
            DatagramSocket().use { socket ->
                socket.broadcast = true
                for (target in broadcasts) {
                    for (port in listOf(9, 7)) {
                        val packet = DatagramPacket(packetBytes, packetBytes.size, target, port)
                        runCatching { socket.send(packet) }
                    }
                }
            }
        }
    }

    /**
     * Listet Live-TV-Kanäle oder DR+-Aufnahmen direkt über den UPnP-ContentDirectory-Server
     * des Loewe TV auf (inkl. direkter HTTP-Stream-URLs und `upnp:albumArtURI`-Vorschaubildern).
     */
    override suspend fun browseUpnpMediaItems(
        tvIp: String,
        isLiveTv: Boolean,
        maxItems: Int,
    ): List<UpnpMediaEntry> = withContext(ioDispatcher) {
        val controlUrl = resolveContentDirectoryControlUrl(tvIp) ?: return@withContext emptyList()
        val rootEntries = browseUpnpContainer(controlUrl, "0", requestedCount = 50)
        val preferredKeywords = if (isLiveTv) {
            listOf("live", "tv", "channel", "sender", "dvb", "favorit", "persönlich")
        } else {
            listOf("dr+", "record", "aufnahme", "archiv", "video")
        }

        val matchingRootContainers = rootEntries
            .filter { it.isContainer }
            .sortedByDescending { c ->
                val lower = c.title.lowercase(Locale.ROOT)
                preferredKeywords.count { lower.contains(it) }
            }

        val collected = mutableListOf<UpnpMediaEntry>()
        val visitedContainers = mutableSetOf<String>()

        fun walkContainer(containerId: String, folderPath: String, depth: Int) {
            if (depth > 4 || collected.size >= maxItems || !visitedContainers.add(containerId)) return
            val children = browseUpnpContainer(controlUrl, containerId, requestedCount = maxItems)
            for (child in children) {
                if (collected.size >= maxItems) break
                if (child.isContainer) {
                    val subPath = if (folderPath.isBlank()) child.title else "$folderPath / ${child.title}"
                    walkContainer(child.objectId, subPath, depth + 1)
                } else if (!child.streamUrl.isNullOrBlank()) {
                    collected.add(
                        if (child.folderPath.isBlank()) child.copy(folderPath = folderPath) else child,
                    )
                }
            }
        }

        for (container in matchingRootContainers.take(6)) {
            val containerMatches = preferredKeywords.any { container.title.lowercase(Locale.ROOT).contains(it) }
            if (containerMatches || collected.isEmpty()) {
                walkContainer(container.objectId, folderPath = "", depth = 0)
                if (containerMatches && collected.isNotEmpty()) break
            }
        }
        collected.distinctBy { it.streamUrl ?: it.objectId }.take(maxItems)
    }

    /**
     * Sucht per UPnP-ContentDirectory nach einer HTTP-Stream-URL für einen bestimmten Sender oder eine DR+-Aufnahme.
     */
    override suspend fun findUpnpStreamUrl(
        tvIp: String,
        targetTitle: String,
        isLiveTv: Boolean,
    ): String? = withContext(ioDispatcher) {
        val entries = browseUpnpMediaItems(tvIp = tvIp, isLiveTv = isLiveTv, maxItems = 150)
        findBestStreamMatch(entries, targetTitle.trim().lowercase(Locale.ROOT))
    }

    private fun findBestStreamMatch(entries: List<UpnpMediaEntry>, normalizedTarget: String): String? {
        if (normalizedTarget.isBlank()) {
            return entries.firstOrNull { !it.isContainer && !it.streamUrl.isNullOrBlank() }?.streamUrl
        }
        entries.firstOrNull {
            !it.isContainer && !it.streamUrl.isNullOrBlank() &&
                it.title.trim().lowercase(Locale.ROOT) == normalizedTarget
        }?.streamUrl?.let { return it }

        return entries.firstOrNull {
            !it.isContainer && !it.streamUrl.isNullOrBlank() &&
                (it.title.lowercase(Locale.ROOT).contains(normalizedTarget) ||
                    normalizedTarget.contains(it.title.trim().lowercase(Locale.ROOT)))
        }?.streamUrl
    }

    private fun resolveContentDirectoryControlUrl(tvIp: String): String? {
        val locations = discoverUpnpLocationsForIp(tvIp)
        for (location in locations) {
            fetchContentDirectoryControlUrl(location)?.let { return it }
        }
        return null
    }

    private fun discoverUpnpLocationsForIp(tvIp: String): List<String> {
        val cleanIp = tvIp.trim()
        if (cleanIp.isEmpty()) return emptyList()
        val searchTargets = listOf(
            "urn:schemas-upnp-org:device:MediaServer:1",
            "urn:schemas-upnp-org:service:ContentDirectory:1",
            "upnp:rootdevice",
        )
        val found = LinkedHashSet<String>()
        runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = 900
                val group = InetAddress.getByName("239.255.255.250")
                for (st in searchTargets) {
                    val req = buildString {
                        append("M-SEARCH * HTTP/1.1\r\n")
                        append("HOST: 239.255.255.250:1900\r\n")
                        append("MAN: \"ssdp:discover\"\r\n")
                        append("MX: 1\r\n")
                        append("ST: ").append(st).append("\r\n\r\n")
                    }.toByteArray(StandardCharsets.US_ASCII)
                    socket.send(DatagramPacket(req, req.size, group, 1900))
                }

                val buf = ByteArray(4_096)
                val deadline = System.currentTimeMillis() + 1_400L
                while (System.currentTimeMillis() < deadline) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(packet)
                    } catch (_: Exception) {
                        break
                    }
                    val senderIp = packet.address.hostAddress.orEmpty()
                    val text = String(packet.data, 0, packet.length, StandardCharsets.UTF_8)
                    val location = text.lineSequence()
                        .firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
                        ?.substringAfter(':')
                        ?.trim()
                    if (!location.isNullOrBlank() && (senderIp == cleanIp || location.contains(cleanIp))) {
                        found.add(location)
                    }
                }
            }
        }
        // Direkte HTTP-Probes bekannter Loewe-UPnP/DIAL-Beschreibungen als zuverlässiger Fallback,
        // falls SSDP-Multicast im WLAN/Mesh-Router gefiltert wurde (liefert Art.-Nr. & Seriennummer!).
        val directCandidates = listOf(
            "http://$cleanIp:1543/happy/MediaServer.xml",
            "http://$cleanIp:1545/happy/MediaRenderer.xml",
            "http://$cleanIp:1543/description.xml",
            "http://$cleanIp:1545/description.xml",
            "http://$cleanIp:3333/dialdescription.xml",
        )
        for (url in directCandidates) {
            if (url !in found) {
                found.add(url)
            }
        }
        return found.toList()
    }

    private fun parseUpnpDeviceDescription(descriptionUrl: String): UpnpDeviceInfo? {
        val conn = (URL(descriptionUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2_500
            readTimeout = 3_500
            requestMethod = "GET"
        }
        val xml = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        conn.disconnect()
        runCatching {
            android.util.Log.d("LoeweUpnp", "DESC $descriptionUrl => ${xml.replace("\n", " ").take(2000)}")
        }

        val root = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(xml)) ?: return null
        val devices = root.findAllDescendants("device").ifEmpty { listOf(root) }

        val friendly = devices.firstNotNullOfOrNull { d ->
            d.textOf("friendlyName")
                ?.removePrefix("TV:")
                ?.removePrefix("tv:")
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.contains("Renderer", ignoreCase = true) }
        } ?: devices.firstNotNullOfOrNull {
            it.textOf("friendlyName")?.removePrefix("TV:")?.removePrefix("tv:")?.trim()?.takeIf(String::isNotBlank)
        }.orEmpty()

        val modelName = devices.firstNotNullOfOrNull { d ->
            d.textOf("modelName")?.takeIf {
                it.isNotBlank() &&
                    !isSyntheticSerial(it) &&
                    !it.equals("Loewe TV", ignoreCase = true) &&
                    !it.contains("DR+ Server", ignoreCase = true)
            }
        }.orEmpty()

        val modelNumber = devices.firstNotNullOfOrNull { d ->
            extractLoeweArticleNumber(d.textOf("modelNumber"))
                ?: extractLoeweArticleNumber(d.textOf("modelName"))
                ?: extractLoeweArticleNumber(d.textOf("modelDescription"))
        }.orEmpty()

        val serialNumber = devices.firstNotNullOfOrNull { d ->
            d.textOf("serialNumber")?.takeIf { isValidLoeweSerial(it) }
        }.orEmpty()

        val manufacturer = devices.firstNotNullOfOrNull { it.textOf("manufacturer")?.takeIf(String::isNotBlank) }.orEmpty()

        return UpnpDeviceInfo(
            friendlyName = friendly,
            modelName = modelName,
            modelNumber = modelNumber,
            serialNumber = serialNumber,
            manufacturer = manufacturer,
            descriptionUrl = descriptionUrl,
        )
    }

    private fun extractLoeweArticleNumber(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val upper = raw.uppercase(Locale.ROOT).replace(" ", "")
        LOEWE_ARTICLE_REGEX.find(upper)?.value?.let { return it }
        return LOEWE_ARTICLE_5DIGIT_REGEX.find(upper)?.value
    }

    private fun isValidLoeweSerial(raw: String?): Boolean {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank() || isSyntheticSerial(clean)) return false
        return clean.any { it.isDigit() } && clean.length >= 3
    }

    private fun isSyntheticSerial(raw: String): Boolean {
        val lower = raw.trim().lowercase(Locale.ROOT)
        return lower in setOf("mr1", "mr2", "mr3", "ms1", "ms2", "dmr", "dms", "dlna", "upnp", "0", "0000", "unknown", "n/a") ||
            lower.matches(Regex("^m[rs]\\d+$")) ||
            lower.matches(Regex("^0+\\d?$")) ||
            lower.matches(Regex("^\\d+\\.\\d+$"))
    }

    private fun fetchContentDirectoryControlUrl(descriptionUrl: String): String? = runCatching {
        val conn = (URL(descriptionUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2_500
            readTimeout = 3_500
            requestMethod = "GET"
        }
        val xml = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        conn.disconnect()

        val root = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(xml)) ?: return@runCatching null
        val services = root.findAllDescendants("service")
        val contentDir = services.firstOrNull { svc ->
            svc.textOf("serviceType")?.contains("ContentDirectory", ignoreCase = true) == true
        } ?: return@runCatching null

        val rawControlUrl = contentDir.textOf("controlURL") ?: return@runCatching null
        URI(descriptionUrl).resolve(rawControlUrl).toString()
    }.getOrNull()

    private fun browseUpnpContainer(
        controlUrl: String,
        objectId: String,
        requestedCount: Int = 100,
    ): List<UpnpMediaEntry> = runCatching {
        val body = buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
            append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" ")
            append("s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
            append("<s:Body>")
            append("<u:Browse xmlns:u=\"urn:schemas-upnp-org:service:ContentDirectory:1\">")
            append("<ObjectID>").append(LoeweXmlSupport.escapeXml(objectId)).append("</ObjectID>")
            append("<BrowseFlag>BrowseDirectChildren</BrowseFlag>")
            append("<Filter>*</Filter>")
            append("<StartingIndex>0</StartingIndex>")
            append("<RequestedCount>").append(requestedCount).append("</RequestedCount>")
            append("<SortCriteria></SortCriteria>")
            append("</u:Browse>")
            append("</s:Body>")
            append("</s:Envelope>")
        }
        val conn = (URL(controlUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2_500
            readTimeout = 4_500
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            setRequestProperty("SOAPAction", "\"urn:schemas-upnp-org:service:ContentDirectory:1#Browse\"")
        }
        conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
        val responseXml = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { it.readText() }
        conn.disconnect()

        val root = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(responseXml)) ?: return@runCatching emptyList()
        val didlRaw = root.textOf("Result") ?: return@runCatching emptyList()
        val didlRoot = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(didlRaw)) ?: return@runCatching emptyList()

        val entries = mutableListOf<UpnpMediaEntry>()
        didlRoot.findAllDescendants("container").forEach { c ->
            val id = c.attr("id").orEmpty()
            val title = c.textOf("title").orEmpty()
            if (id.isNotBlank()) {
                entries.add(UpnpMediaEntry(objectId = id, title = title, streamUrl = null, isContainer = true))
            }
        }
        didlRoot.findAllDescendants("item").forEach { item ->
            val id = item.attr("id").orEmpty()
            val title = item.textOf("title").orEmpty()
            val url = item.findAllDescendants("res")
                .map { it.text.trim() }
                .firstOrNull { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            val thumb = item.textOf("albumArtURI", "icon", "thumbnailUrl")
                ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            if (id.isNotBlank() || !url.isNullOrBlank()) {
                entries.add(
                    UpnpMediaEntry(
                        objectId = id,
                        title = title,
                        streamUrl = url,
                        thumbnailUrl = thumb,
                        isContainer = false,
                    ),
                )
            }
        }
        entries
    }.getOrDefault(emptyList())

    private fun isPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(ip, port), timeoutMs)
            true
        }
    } catch (_: Exception) {
        false
    }

    private fun collectLocalIpv4Prefixes(knownIpHint: String?): List<String> {
        val prefixes = LinkedHashSet<String>()
        knownIpHint?.trim()?.takeIf { it.count { ch -> ch == '.' } == 3 }?.let { ip ->
            prefixes.add(ip.substringBeforeLast('.'))
        }
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val hostAddr = addr.hostAddress.orEmpty()
                        if (hostAddr.count { it == '.' } == 3) {
                            prefixes.add(hostAddr.substringBeforeLast('.'))
                        }
                    }
                }
            }
        }
        return prefixes.toList()
    }

    private fun collectBroadcastAddresses(): List<InetAddress> {
        val targets = LinkedHashSet<InetAddress>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (ifaceAddr in iface.interfaceAddresses) {
                    val broadcast = ifaceAddr.broadcast
                    if (broadcast is Inet4Address) {
                        targets.add(broadcast)
                    }
                }
            }
        }
        runCatching { targets.add(InetAddress.getByName("255.255.255.255")) }
        return targets.toList()
    }

    override suspend fun isHostInLocalLanSubnet(targetIp: String): Boolean = withContext(ioDispatcher) {
        val cleanTarget = targetIp.trim()
        if (cleanTarget.count { it == '.' } != 3) return@withContext false
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isPointToPoint) continue
                val nameLower = iface.name.lowercase(Locale.ROOT)
                // Mobilfunk-/VPN-Tunnel-Interfaces (rmnet/pdp/tun/ppp) ausschließen:
                // klassisches Layer-2-WOL funktioniert nur im direkten lokalen WLAN/LAN.
                if (
                    nameLower.startsWith("rmnet") ||
                    nameLower.startsWith("ccmni") ||
                    nameLower.startsWith("pdp") ||
                    nameLower.startsWith("tun") ||
                    nameLower.startsWith("tap") ||
                    nameLower.startsWith("ppp") ||
                    nameLower.startsWith("wg")
                ) {
                    continue
                }
                for (ifaceAddr in iface.interfaceAddresses) {
                    val addr = ifaceAddr.address
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val localIp = addr.hostAddress.orEmpty()
                        val prefixLen = ifaceAddr.networkPrefixLength.toInt().takeIf { it in 8..30 } ?: 24
                        if (isIpv4InSameSubnet(cleanTarget, localIp, prefixLen)) {
                            return@withContext true
                        }
                    }
                }
            }
            false
        }.getOrDefault(false)
    }

    companion object {
        private val LOEWE_ARTICLE_REGEX = Regex("\\b\\d{5}[A-Z]\\d{2}\\b")
        private val LOEWE_ARTICLE_5DIGIT_REGEX = Regex("\\b(?:5[0-9]|6[0-9]|7[0-9])\\d{3}\\b")

        /**
         * Prüft per exakter IPv4-CIDR-Bitmaske, ob [targetIp] und [localIp] im selben Subnetz liegen.
         */
        fun isIpv4InSameSubnet(
            targetIp: String,
            localIp: String,
            prefixLength: Int = 24,
        ): Boolean {
            val t = parseIpv4ToInt(targetIp) ?: return false
            val l = parseIpv4ToInt(localIp) ?: return false
            val bits = prefixLength.coerceIn(1, 32)
            val mask = if (bits == 32) -1 else (-1 shl (32 - bits))
            return (t and mask) == (l and mask)
        }

        private fun parseIpv4ToInt(ip: String): Int? {
            val parts = ip.trim().split('.')
            if (parts.size != 4) return null
            var value = 0
            for (p in parts) {
                val octet = p.toIntOrNull() ?: return null
                if (octet !in 0..255) return null
                value = (value shl 8) or octet
            }
            return value
        }

        fun parseMacAddress(mac: String): ByteArray {
            val cleaned = mac.trim().replace("-", ":").replace(".", ":")
            val parts = cleaned.split(':')
            require(parts.size == 6) { "Ungültige MAC-Adresse: '$mac'" }
            return ByteArray(6) { i ->
                parts[i].toInt(16).toByte()
            }
        }
    }
}
