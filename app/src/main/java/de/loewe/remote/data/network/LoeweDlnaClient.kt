package de.loewe.remote.data.network

import android.content.Context
import android.net.wifi.WifiManager
import de.loewe.remote.data.soap.LoeweSoapConfig
import de.loewe.remote.data.soap.LoeweXmlSupport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.Locale

/**
 * Erkanntes DLNA-/UPnP-Gerät im Heimnetz (MediaServer und/oder MediaRenderer —
 * z. B. Loewe MB180, Reference 85, bild 7.55, NAS, Fritz!Box).
 */
data class DlnaDevice(
    val udn: String,
    val ip: String,
    val friendlyName: String,
    val manufacturer: String = "",
    val modelName: String = "",
    val chassisHint: String = "",
    val descriptionUrl: String = "",
    val contentDirectoryControlUrl: String? = null,
    val avTransportControlUrl: String? = null,
    val renderingControlUrl: String? = null,
    val hasSoapPort905: Boolean = false,
    val isDmpClientOnly: Boolean = false,
) {
    val isMediaServer: Boolean
        get() = !contentDirectoryControlUrl.isNullOrBlank()

    val isMediaRenderer: Boolean
        get() = !avTransportControlUrl.isNullOrBlank() || !renderingControlUrl.isNullOrBlank()

    val isLoewe: Boolean
        get() = manufacturer.contains("loewe", ignoreCase = true) ||
            friendlyName.contains("loewe", ignoreCase = true) ||
            modelName.contains("loewe", ignoreCase = true) ||
            isMb180 ||
            isLegacyLoeweAudioVideo

    val isLegacyLoeweAudioVideo: Boolean
        get() {
            val combined = "$friendlyName $modelName $chassisHint".lowercase(Locale.ROOT)
            return combined.contains("soundvision") ||
                combined.contains("mediavision") ||
                combined.contains("mediacenter") ||
                combined.contains("airspeaker") ||
                combined.contains("klang")
        }

    val isMb180: Boolean
        get() = chassisHint.contains("MB180", ignoreCase = true) ||
            modelName.contains("MB180", ignoreCase = true) ||
            friendlyName.contains("MB180", ignoreCase = true)

    val roleLabel: String
        get() = when {
            isMediaServer && isMediaRenderer -> "Server & Renderer"
            isMediaServer -> "MediaServer (DMS)"
            isMediaRenderer -> "MediaRenderer (DMR)"
            isDmpClientOnly -> "DLNA-Player (DMP · MediaHome)"
            else -> "UPnP"
        }
}

/**
 * Eintrag beim Durchsuchen eines DLNA-ContentDirectory (Ordner oder abspielbares Medium).
 */
data class DlnaBrowseEntry(
    val objectId: String,
    val parentId: String = "0",
    val title: String,
    val isContainer: Boolean,
    val streamUrl: String? = null,
    val thumbnailUrl: String? = null,
    val mimeType: String = "",
    val duration: String = "",
    val mediaClass: String = "",
    val sizeBytes: Long? = null,
)

/**
 * DR+ Festplatten-Belegung (aus UPnP ContentDirectory `<res size="...">` & ggf. `<upnp:storageTotal/Free>`).
 */
data class DrPlusStorageInfo(
    val usedBytes: Long,
    val totalBytes: Long,
    val recordingCount: Int,
    val totalDurationSeconds: Long = 0L,
    val isExactHardwareQuota: Boolean = false,
) {
    val safeTotalBytes: Long get() = totalBytes.coerceAtLeast(usedBytes.coerceAtLeast(1L))
    val freeBytes: Long get() = (safeTotalBytes - usedBytes).coerceAtLeast(0L)
    val usedFraction: Float get() = (usedBytes.toDouble() / safeTotalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
    val usedPercent: Int get() = (usedFraction * 100f).toInt().coerceIn(0, 100)
    val usedGb: Double get() = usedBytes / 1_000_000_000.0
    val freeGb: Double get() = freeBytes / 1_000_000_000.0
    val totalGb: Double get() = safeTotalBytes / 1_000_000_000.0
}

enum class DlnaTransportCommand {
    PLAY,
    PAUSE,
    STOP,
}

data class DlnaTransportState(
    val transportState: String = "",
    val currentTrackTitle: String = "",
    val currentTrackUri: String = "",
    val relTime: String = "",
    val trackDuration: String = "",
    val volume: Int? = null,
    val muted: Boolean? = null,
) {
    val isActivePlayback: Boolean
        get() = transportState.equals("PLAYING", ignoreCase = true) ||
            transportState.equals("PAUSED_PLAYBACK", ignoreCase = true) ||
            transportState.equals("TRANSITIONING", ignoreCase = true)
}

/**
 * Abstraktion für DLNA-Discovery, ContentDirectory-Browsing & MediaRenderer-Steuerung (Unit-Testbar).
 */
interface DlnaGateway {
    suspend fun discoverDlnaDevices(knownIps: List<String> = emptyList()): List<DlnaDevice>

    suspend fun browseDirectory(
        server: DlnaDevice,
        objectId: String = "0",
        startIndex: Int = 0,
        requestedCount: Int = 100,
    ): List<DlnaBrowseEntry>

    /**
     * Durchsucht den aktuellen DLNA-Ordner inklusive beliebig tiefer Unterordner:
     * versucht zuerst serverseitiges UPnP `ContentDirectory:1#Search` (blitzschnell auf großen NAS)
     * und fällt bei Bedarf auf eine tiefe rekursive Ordner-Suche (`maxDepth = 8`, `maxVisitedFolders = 250`) zurück.
     */
    suspend fun searchDirectoryRecursive(
        server: DlnaDevice,
        rootObjectId: String = "0",
        query: String,
        maxDepth: Int = 8,
        maxVisitedFolders: Int = 250,
        maxResults: Int = 150,
    ): List<DlnaBrowseEntry> = emptyList()

    suspend fun castMediaToRenderer(
        renderer: DlnaDevice,
        mediaUrl: String,
        title: String,
        mimeType: String = "video/mpeg",
    ): Result<Unit>

    suspend fun sendRendererCommand(
        renderer: DlnaDevice,
        command: DlnaTransportCommand,
    ): Result<Unit>

    /** Springt auf einem DLNA MediaRenderer zu einer exakten Wiedergabeposition (z. B. DR+ Follow Me). */
    suspend fun seekRendererToSeconds(
        renderer: DlnaDevice,
        positionSeconds: Long,
    ): Result<Unit> = Result.success(Unit)

    suspend fun setRendererVolume(
        renderer: DlnaDevice,
        volume0to100: Int,
    ): Result<Unit>

    suspend fun setRendererMute(
        renderer: DlnaDevice,
        mute: Boolean,
    ): Result<Unit>

    suspend fun getRendererState(renderer: DlnaDevice): DlnaTransportState?

    /**
     * Liest die aktuelle DR+-Wiedergabeposition (`RelTime` / `TrackDuration` / `TrackURI`)
     * direkt über den Loewe SL3xx/SL4xx/SL5xx AVTransport-Endpunkt auf Port 1545 aus.
     */
    suspend fun fetchTvDrPlusPosition(host: String): TvDrPlusPositionInfo? = null

    /**
     * Prüft über den TV-AVTransport-Endpunkt (Port 1545), ob aktuell eine DLNA-Wiedergabe läuft
     * (Status PLAYING/PAUSED_PLAYBACK mit HTTP-/DLNA-TrackURI, kein internes DR+-Archiv).
     */
    suspend fun fetchTvActiveDlnaPlayback(host: String): DlnaTransportState? = null

    /**
     * Ermittelt die DR+-Festplattenbelegung direkt über den TV-UPnP-DMS (Port 1543):
     * summiert alle realen Aufnahmegrößen (`<res size="...">`) inkl. Unterordnern und prüft
     * `upnp:storageTotal`/`upnp:storageFree`, falls vom Gerät gemeldet.
     */
    suspend fun fetchTvDrPlusStorageInfo(
        host: String,
        defaultTotalBytes: Long = 1_000_000_000_000L,
    ): DrPlusStorageInfo? = null
}

data class TvDrPlusPositionInfo(
    val positionSeconds: Long,
    val durationSeconds: Long? = null,
    val trackUri: String = "",
)

/**
 * Vollständiger UPnP/DLNA-Client für Loewe MB180, SL320/SL420 und beliebige DLNA-Server/Renderer im LAN.
 */
class LoeweDlnaClient(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val context: Context? = null,
) : DlnaGateway {

    /**
     * Merkt sich bereits erfolgreich erkannte UPnP-Description-URLs innerhalb der App-Sitzung,
     * sodass Server (z. B. NAS / Medienserver), die ein einzelnes UDP-M-SEARCH-Paket im WLAN
     * verpassen, bei erneuter Suche trotzdem per direkter HTTP-Prüfung zuverlässig gefunden &
     * aktualisiert werden (und bei echtem Offline-Zustand sauber verschwinden).
     */
    private val lastKnownLocations: MutableSet<String> =
        Collections.synchronizedSet(LinkedHashSet())

    override suspend fun discoverDlnaDevices(knownIps: List<String>): List<DlnaDevice> = withContext(ioDispatcher) {
        val locations = LinkedHashSet<String>()
        synchronized(lastKnownLocations) {
            locations.addAll(lastKnownLocations)
        }

        val searchTargets = listOf(
            "ssdp:all",
            "urn:schemas-upnp-org:device:MediaServer:1",
            "urn:schemas-upnp-org:device:MediaServer:2",
            "urn:schemas-upnp-org:device:MediaRenderer:1",
            "urn:schemas-upnp-org:service:ContentDirectory:1",
            "urn:schemas-upnp-org:service:AVTransport:1",
            "upnp:rootdevice",
        )

        val multicastLock = runCatching {
            val wm = context?.applicationContext?.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wm?.createMulticastLock("LoeweRemoteDlnaDiscovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        try {
            runCatching {
                DatagramSocket().use { socket ->
                    socket.reuseAddress = true
                    socket.soTimeout = 420
                    val group = InetAddress.getByName("239.255.255.250")

                    fun sendSearchBurst() {
                        for (st in searchTargets) {
                            val req = buildString {
                                append("M-SEARCH * HTTP/1.1\r\n")
                                append("HOST: 239.255.255.250:1900\r\n")
                                append("MAN: \"ssdp:discover\"\r\n")
                                append("MX: 2\r\n")
                                append("ST: ").append(st).append("\r\n\r\n")
                            }.toByteArray(StandardCharsets.US_ASCII)
                            runCatching { socket.send(DatagramPacket(req, req.size, group, 1900)) }
                        }
                    }

                    sendSearchBurst()
                    var secondBurstSent = false
                    val startMs = System.currentTimeMillis()
                    val deadline = startMs + 2_700L
                    val buf = ByteArray(4_096)

                    while (System.currentTimeMillis() < deadline) {
                        if (!secondBurstSent && System.currentTimeMillis() - startMs >= 650L) {
                            secondBurstSent = true
                            sendSearchBurst()
                        }
                        val packet = DatagramPacket(buf, buf.size)
                        try {
                            socket.receive(packet)
                        } catch (_: SocketTimeoutException) {
                            // Bewusst NICHT abbrechen – langsame NAS-/DLNA-Server warten bis zu MX=2s!
                            continue
                        } catch (_: Exception) {
                            break
                        }
                        val text = String(packet.data, 0, packet.length, StandardCharsets.UTF_8)
                        val location = text.lineSequence()
                            .firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
                            ?.substringAfter(':')
                            ?.trim()
                        if (!location.isNullOrBlank() && location.startsWith("http", ignoreCase = true)) {
                            locations.add(location)
                        }
                    }
                }
            }
        } finally {
            runCatching {
                if (multicastLock?.isHeld == true) multicastLock.release()
            }
        }

        // Alle gefundenen Description-URLs parallel abrufen (kein Blockieren durch einzelne träge Geräte)
        val parsedPairs: List<Pair<String, List<DlnaDevice>>> = coroutineScope {
            locations.map { loc ->
                async {
                    loc to runCatching { parseDlnaDeviceDescriptions(loc) }.getOrDefault(emptyList())
                }
            }.awaitAll()
        }

        // Cache aktualisieren: nur aktuell erreichbare DLNA-Description-URLs behalten
        val aliveLocations = parsedPairs.filter { it.second.isNotEmpty() }.map { it.first }
        synchronized(lastKnownLocations) {
            lastKnownLocations.clear()
            lastKnownLocations.addAll(aliveLocations)
        }

        val parsed = parsedPairs.flatMap { it.second }

        // Geräte gleicher IP & gleichen Namens zusammenführen (z. B. Loewe TV mit separatem DMS + DMR)
        val mergedByKey = LinkedHashMap<String, DlnaDevice>()
        val soapOpenByIp = HashMap<String, Boolean>()

        for (dev in parsed) {
            if (!dev.isMediaServer && !dev.isMediaRenderer) continue
            val soapOpen = soapOpenByIp.getOrPut(dev.ip) {
                isPortOpen(dev.ip, LoeweSoapConfig.DEFAULT_PORT, timeoutMs = 260)
            }
            val enriched = dev.copy(hasSoapPort905 = soapOpen)
            val normalizedName = dev.friendlyName.lowercase(Locale.ROOT)
                .removeSuffix(" renderer")
                .removeSuffix(" server")
                .removeSuffix(" dmr")
                .removeSuffix(" dms")
                .trim()
            val mergeKey = "${dev.ip}|$normalizedName"
            val existing = mergedByKey[mergeKey]
            mergedByKey[mergeKey] = if (existing == null) {
                enriched
            } else {
                existing.copy(
                    friendlyName = chooseCleanerName(existing.friendlyName, enriched.friendlyName),
                    manufacturer = existing.manufacturer.ifBlank { enriched.manufacturer },
                    modelName = existing.modelName.ifBlank { enriched.modelName },
                    chassisHint = existing.chassisHint.ifBlank { enriched.chassisHint },
                    contentDirectoryControlUrl = existing.contentDirectoryControlUrl ?: enriched.contentDirectoryControlUrl,
                    avTransportControlUrl = existing.avTransportControlUrl ?: enriched.avTransportControlUrl,
                    renderingControlUrl = existing.renderingControlUrl ?: enriched.renderingControlUrl,
                    hasSoapPort905 = existing.hasSoapPort905 || enriched.hasSoapPort905,
                )
            }
        }

        // Bekannte TV-IPs ohne SSDP-Antwort zusätzlich auf MB180 (Port 23+111) prüfen,
        // damit auch reine DLNA-Player (DMP) im DLNA-Reiter erkannt & angezeigt werden!
        val knownSet = knownIps.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        val foundIps = mergedByKey.values.map { it.ip }.toSet()
        for (knownIp in knownSet) {
            if (knownIp in foundIps) continue
            if (isPortOpen(knownIp, 111, timeoutMs = 240) && isPortOpen(knownIp, 23, timeoutMs = 240)) {
                mergedByKey["mb180|$knownIp"] = DlnaDevice(
                    udn = "uuid:loewe-mb180-$knownIp",
                    ip = knownIp,
                    friendlyName = "Loewe MB180",
                    manufacturer = "Loewe",
                    modelName = "MB180",
                    chassisHint = "MB180",
                    hasSoapPort905 = isPortOpen(knownIp, LoeweSoapConfig.DEFAULT_PORT, timeoutMs = 200),
                    isDmpClientOnly = true,
                )
            }
        }

        // Loewe- & bekannte TV-IPs ganz oben sortieren
        mergedByKey.values.sortedWith(
            compareByDescending<DlnaDevice> { it.isLoewe }
                .thenByDescending { it.ip in knownSet }
                .thenBy { it.friendlyName.lowercase(Locale.ROOT) },
        )
    }

    override suspend fun browseDirectory(
        server: DlnaDevice,
        objectId: String,
        startIndex: Int,
        requestedCount: Int,
    ): List<DlnaBrowseEntry> = withContext(ioDispatcher) {
        val controlUrl = server.contentDirectoryControlUrl ?: return@withContext emptyList()
        val pageSize = requestedCount.coerceIn(50, 200)
        val maxTotalItems = 2_500
        val maxPages = 50

        val entries = mutableListOf<DlnaBrowseEntry>()
        val seenKeys = LinkedHashSet<String>()
        var currentOffset = startIndex.coerceAtLeast(0)
        var page = 0

        while (page < maxPages && entries.size < maxTotalItems) {
            page++
            val body = buildString {
                append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
                append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
                append("<s:Body>")
                append("<u:Browse xmlns:u=\"urn:schemas-upnp-org:service:ContentDirectory:1\">")
                append("<ObjectID>").append(LoeweXmlSupport.escapeXml(objectId)).append("</ObjectID>")
                append("<BrowseFlag>BrowseDirectChildren</BrowseFlag>")
                append("<Filter>*</Filter>")
                append("<StartingIndex>").append(currentOffset).append("</StartingIndex>")
                append("<RequestedCount>").append(pageSize).append("</RequestedCount>")
                append("<SortCriteria></SortCriteria>")
                append("</u:Browse>")
                append("</s:Body>")
                append("</s:Envelope>")
            }

            val responseXml = postUpnpSoap(
                controlUrl = controlUrl,
                soapAction = "urn:schemas-upnp-org:service:ContentDirectory:1#Browse",
                bodyXml = body,
            ).getOrNull() ?: break

            val root = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(responseXml)) ?: break
            val numberReturned = root.textOf("NumberReturned")?.trim()?.toIntOrNull() ?: 0
            val totalMatches = root.textOf("TotalMatches")?.trim()?.toIntOrNull() ?: 0
            val didlRaw = root.textOf("Result") ?: break
            val didlRoot = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(didlRaw)) ?: break

            var parsedOnPage = 0
            var newlyAddedOnPage = 0

            didlRoot.findAllDescendants("container").forEach { c ->
                val id = c.attr("id").orEmpty()
                val parentId = c.attr("parentID").orEmpty().ifBlank { objectId }
                val title = c.textOf("title").orEmpty().ifBlank { "Ordner" }
                if (id.isNotBlank()) {
                    parsedOnPage++
                    val dedupKey = "C:$id"
                    if (seenKeys.add(dedupKey)) {
                        newlyAddedOnPage++
                        entries += DlnaBrowseEntry(
                            objectId = id,
                            parentId = parentId,
                            title = title,
                            isContainer = true,
                            mediaClass = c.textOf("class").orEmpty(),
                        )
                    }
                }
            }
            didlRoot.findAllDescendants("item").forEach { item ->
                val id = item.attr("id").orEmpty()
                val parentId = item.attr("parentID").orEmpty().ifBlank { objectId }
                val title = item.textOf("title").orEmpty().ifBlank { "Medium" }
                val resNode = item.findAllDescendants("res")
                    .firstOrNull { node ->
                        val txt = node.text.trim()
                        txt.startsWith("http://", ignoreCase = true) || txt.startsWith("https://", ignoreCase = true)
                    }
                val url = resNode?.text?.trim()
                val protocolInfo = resNode?.attr("protocolInfo").orEmpty()
                val mimeType = protocolInfo.split(':').getOrNull(2).orEmpty()
                val duration = resNode?.attr("duration").orEmpty()
                val thumb = item.textOf("albumArtURI", "icon", "thumbnailUrl")
                    ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
                if (id.isNotBlank() || !url.isNullOrBlank()) {
                    parsedOnPage++
                    val resolvedId = id.ifBlank { url.orEmpty() }
                    val dedupKey = "I:$resolvedId"
                    if (seenKeys.add(dedupKey)) {
                        newlyAddedOnPage++
                        entries += DlnaBrowseEntry(
                            objectId = resolvedId,
                            parentId = parentId,
                            title = title,
                            isContainer = false,
                            streamUrl = url,
                            thumbnailUrl = thumb,
                            mimeType = mimeType,
                            duration = duration,
                            mediaClass = item.textOf("class").orEmpty(),
                        )
                    }
                }
            }

            // Abbruchbedingungen: leere Seite, keine neuen Elemente (Server ignoriert StartingIndex),
            // oder TotalMatches erreicht.
            val step = maxOf(numberReturned, parsedOnPage)
            if (step <= 0 || newlyAddedOnPage <= 0) break
            currentOffset += step
            if (totalMatches > 0 && currentOffset >= totalMatches) break
            // Manche Server melden TotalMatches=0, liefern aber weniger als pageSize auf der letzten Seite
            if (totalMatches == 0 && step < pageSize) break
        }
        entries
    }

    override suspend fun searchDirectoryRecursive(
        server: DlnaDevice,
        rootObjectId: String,
        query: String,
        maxDepth: Int,
        maxVisitedFolders: Int,
        maxResults: Int,
    ): List<DlnaBrowseEntry> = withContext(ioDispatcher) {
        val needle = query.trim()
        if (needle.isBlank()) return@withContext emptyList()

        // 1. Schnellpfad: Natives UPnP ContentDirectory:1#Search (durchsucht große NAS wie Synology/MiniDLNA/Plex über alle Ebenen!)
        val upnpSearchHits = runCatching {
            searchDirectoryViaUpnpSearch(
                server = server,
                rootObjectId = rootObjectId,
                query = needle,
                maxResults = maxResults,
            )
        }.getOrDefault(emptyList())
        if (upnpSearchHits.isNotEmpty()) {
            return@withContext upnpSearchHits
        }

        // 2. Fallback: Tiefes rekursives Browse mit Tiefen-Priorisierung (DFS-artig pro Teilbaum),
        //    damit viele Geschwister-Ordner auf Ebene 1 nicht verhindern, dass Ebene 2..8 durchsucht werden!
        val matches = mutableListOf<DlnaBrowseEntry>()
        val seenIds = HashSet<String>()
        val visitedFolders = HashSet<String>()
        val stack = ArrayDeque<Triple<String, String, Int>>() // (objectId, pathPrefix, depth)
        stack.addLast(Triple(rootObjectId, "", 0))
        visitedFolders.add(rootObjectId)

        while (stack.isNotEmpty() && visitedFolders.size <= maxVisitedFolders && matches.size < maxResults) {
            val (folderId, pathPrefix, depth) = stack.removeLast()
            val entries = runCatching {
                browseDirectory(
                    server = server,
                    objectId = folderId,
                    startIndex = 0,
                    requestedCount = 400,
                )
            }.getOrDefault(emptyList())

            val childFolders = mutableListOf<Triple<String, String, Int>>()
            for (entry in entries) {
                if (matches.size >= maxResults) break
                val matchTitle = entry.title.contains(needle, ignoreCase = true)
                if (matchTitle && seenIds.add("${entry.objectId}|${entry.title}")) {
                    val annotated = if (pathPrefix.isNotBlank() && !entry.isContainer) {
                        entry.copy(title = "${entry.title}  [$pathPrefix]")
                    } else {
                        entry
                    }
                    matches.add(annotated)
                }
                if (entry.isContainer && depth < maxDepth && visitedFolders.size < maxVisitedFolders) {
                    if (entry.objectId.isNotBlank() && visitedFolders.add(entry.objectId)) {
                        val nextPath = if (pathPrefix.isBlank()) entry.title else "$pathPrefix / ${entry.title}"
                        childFolders.add(Triple(entry.objectId, nextPath, depth + 1))
                    }
                }
            }
            // In umgekehrter Reihenfolge auf den Stack legen, damit Ordner alphabetisch/natürlich tief durchsucht werden
            for (i in childFolders.lastIndex downTo 0) {
                stack.addLast(childFolders[i])
            }
        }
        matches
    }

    private fun searchDirectoryViaUpnpSearch(
        server: DlnaDevice,
        rootObjectId: String,
        query: String,
        maxResults: Int,
    ): List<DlnaBrowseEntry> {
        val controlUrl = server.contentDirectoryControlUrl ?: return emptyList()
        val escapedCriteriaVal = query
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
        val criteria = "dc:title contains \"$escapedCriteriaVal\""
        val collected = mutableListOf<DlnaBrowseEntry>()
        val seenKeys = HashSet<String>()
        var startIndex = 0
        val pageSize = maxResults.coerceIn(25, 100)

        repeat(4) {
            if (collected.size >= maxResults) return@repeat
            val body = buildString {
                append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
                append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" ")
                append("s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
                append("<s:Body><u:Search xmlns:u=\"urn:schemas-upnp-org:service:ContentDirectory:1\">")
                append("<ContainerID>").append(LoeweXmlSupport.escapeXml(rootObjectId)).append("</ContainerID>")
                append("<SearchCriteria>").append(LoeweXmlSupport.escapeXml(criteria)).append("</SearchCriteria>")
                append("<Filter>*</Filter>")
                append("<StartingIndex>").append(startIndex).append("</StartingIndex>")
                append("<RequestedCount>").append(pageSize).append("</RequestedCount>")
                append("<SortCriteria></SortCriteria>")
                append("</u:Search></s:Body></s:Envelope>")
            }
            val respXml = postUpnpSoap(
                controlUrl = controlUrl,
                soapAction = "urn:schemas-upnp-org:service:ContentDirectory:1#Search",
                bodyXml = body,
            ).getOrNull() ?: return collected

            val root = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(respXml)) ?: return collected
            if (root.findFirstDescendant("Fault") != null) return collected
            val resultDidl = root.textOf("Result").orEmpty()
            if (resultDidl.isBlank()) return collected

            val pageEntries = parseDidlLite(resultDidl)
            if (pageEntries.isEmpty()) return collected
            for (entry in pageEntries) {
                if (collected.size >= maxResults) break
                if (seenKeys.add("${entry.objectId}|${entry.title}|${entry.isContainer}")) {
                    collected.add(entry)
                }
            }
            val returned = root.textOf("NumberReturned")?.toIntOrNull() ?: pageEntries.size
            val total = root.textOf("TotalMatches")?.toIntOrNull() ?: 0
            startIndex += returned.coerceAtLeast(pageEntries.size)
            if (returned <= 0 || (total > 0 && startIndex >= total)) return collected
        }
        return collected
    }

    override suspend fun castMediaToRenderer(
        renderer: DlnaDevice,
        mediaUrl: String,
        title: String,
        mimeType: String,
    ): Result<Unit> = withContext(ioDispatcher) {
        val avControl = renderer.avTransportControlUrl
            ?: return@withContext Result.failure(IllegalStateException("Gerät „${renderer.friendlyName}“ unterstützt kein DLNA AVTransport."))
        val cleanUrl = mediaUrl.trim()
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
        val safeMime = mimeType.ifBlank {
            when {
                cleanUrl.endsWith(".mp3", ignoreCase = true) -> "audio/mpeg"
                cleanUrl.endsWith(".flac", ignoreCase = true) -> "audio/flac"
                cleanUrl.endsWith(".wav", ignoreCase = true) -> "audio/wav"
                cleanUrl.endsWith(".m4a", ignoreCase = true) || cleanUrl.endsWith(".aac", ignoreCase = true) -> "audio/mp4"
                cleanUrl.endsWith(".mkv", ignoreCase = true) -> "video/x-matroska"
                cleanUrl.endsWith(".mp4", ignoreCase = true) || cleanUrl.endsWith(".m4v", ignoreCase = true) -> "video/mp4"
                cleanUrl.endsWith(".avi", ignoreCase = true) -> "video/x-msvideo"
                else -> "video/mpeg"
            }
        }
        val upnpClass = when {
            safeMime.startsWith("audio/", ignoreCase = true) -> "object.item.audioItem.musicTrack"
            safeMime.startsWith("image/", ignoreCase = true) -> "object.item.imageItem.photo"
            else -> "object.item.videoItem"
        }
        // Keine restriktiven DLNA.ORG_PN-Profile für Video setzen (SL420 lehnt HD/MKV/TS mit SD-Profil sonst mit Error 714 ab!)
        val dlnaFlags = when {
            safeMime.startsWith("image/", ignoreCase = true) ->
                "DLNA.ORG_PN=JPEG_LRG;DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=00D00000000000000000000000000000"
            else ->
                "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
        }
        val didl = buildString {
            append("<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" ")
            append("xmlns:dc=\"http://purl.org/dc/elements/1.1/\" ")
            append("xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">")
            append("<item id=\"0\" parentID=\"-1\" restricted=\"1\">")
            append("<dc:title>").append(LoeweXmlSupport.escapeXml(title.ifBlank { "Loewe Stream" })).append("</dc:title>")
            append("<upnp:class>").append(upnpClass).append("</upnp:class>")
            append("<res protocolInfo=\"http-get:*:").append(LoeweXmlSupport.escapeXml(safeMime)).append(":").append(dlnaFlags).append("\">")
            append(LoeweXmlSupport.escapeXml(cleanUrl))
            append("</res></item></DIDL-Lite>")
        }

        // Vorherige Wiedergabe defensiv stoppen (MB180/SL420 mögen kurzes Stop + Pause vor SetAVTransportURI)
        runCatching { sendRendererCommand(renderer, DlnaTransportCommand.STOP) }
        kotlinx.coroutines.delay(140L)

        fun buildSetUriBody(metaData: String): String = buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
            append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
            append("<s:Body>")
            append("<u:SetAVTransportURI xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">")
            append("<InstanceID>0</InstanceID>")
            append("<CurrentURI>").append(LoeweXmlSupport.escapeXml(cleanUrl)).append("</CurrentURI>")
            append("<CurrentURIMetaData>").append(LoeweXmlSupport.escapeXml(metaData)).append("</CurrentURIMetaData>")
            append("</u:SetAVTransportURI>")
            append("</s:Body>")
            append("</s:Envelope>")
        }

        var setRes = postUpnpSoap(
            controlUrl = avControl,
            soapAction = "urn:schemas-upnp-org:service:AVTransport:1#SetAVTransportURI",
            bodyXml = buildSetUriBody(didl),
        )
        // Falls der Renderer strikte DIDL-Metadaten ablehnt (z. B. UPnP 714 bei Cache-URLs), ohne Metadaten erneut senden
        if (setRes.isFailure) {
            setRes = postUpnpSoap(
                controlUrl = avControl,
                soapAction = "urn:schemas-upnp-org:service:AVTransport:1#SetAVTransportURI",
                bodyXml = buildSetUriBody(""),
            )
        }
        if (setRes.isFailure) return@withContext Result.failure(setRes.exceptionOrNull()!!)

        kotlinx.coroutines.delay(180L)
        sendRendererCommand(renderer, DlnaTransportCommand.PLAY)
    }

    override suspend fun sendRendererCommand(
        renderer: DlnaDevice,
        command: DlnaTransportCommand,
    ): Result<Unit> = withContext(ioDispatcher) {
        val avControl = renderer.avTransportControlUrl
            ?: return@withContext Result.failure(IllegalStateException("Kein AVTransport-Endpunkt für ${renderer.friendlyName}."))
        val (actionName, extraTag) = when (command) {
            DlnaTransportCommand.PLAY -> "Play" to "<Speed>1</Speed>"
            DlnaTransportCommand.PAUSE -> "Pause" to ""
            DlnaTransportCommand.STOP -> "Stop" to ""
        }
        val body = buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
            append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
            append("<s:Body>")
            append("<u:$actionName xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">")
            append("<InstanceID>0</InstanceID>")
            append(extraTag)
            append("</u:$actionName>")
            append("</s:Body>")
            append("</s:Envelope>")
        }
        postUpnpSoap(
            controlUrl = avControl,
            soapAction = "urn:schemas-upnp-org:service:AVTransport:1#$actionName",
            bodyXml = body,
        ).map { Unit }
    }

    override suspend fun seekRendererToSeconds(
        renderer: DlnaDevice,
        positionSeconds: Long,
    ): Result<Unit> = withContext(ioDispatcher) {
        val avControl = renderer.avTransportControlUrl
            ?: return@withContext Result.failure(IllegalStateException("Kein AVTransport-Endpunkt für ${renderer.friendlyName}."))
        val safeSec = positionSeconds.coerceAtLeast(0L)
        val hh = safeSec / 3600L
        val mm = (safeSec % 3600L) / 60L
        val ss = safeSec % 60L
        val relTime = String.format(Locale.ROOT, "%02d:%02d:%02d", hh, mm, ss)
        fun buildSeekBody(unit: String): String = buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
            append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
            append("<s:Body>")
            append("<u:Seek xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">")
            append("<InstanceID>0</InstanceID>")
            append("<Unit>").append(unit).append("</Unit>")
            append("<Target>").append(relTime).append("</Target>")
            append("</u:Seek>")
            append("</s:Body>")
            append("</s:Envelope>")
        }
        val relAttempt = postUpnpSoap(
            controlUrl = avControl,
            soapAction = "urn:schemas-upnp-org:service:AVTransport:1#Seek",
            bodyXml = buildSeekBody("REL_TIME"),
        )
        if (relAttempt.isSuccess) return@withContext Result.success(Unit)
        // Fallback auf ABS_TIME für manche Loewe-DMR-/DLNA-Video-Container
        postUpnpSoap(
            controlUrl = avControl,
            soapAction = "urn:schemas-upnp-org:service:AVTransport:1#Seek",
            bodyXml = buildSeekBody("ABS_TIME"),
        ).map { Unit }
    }

    override suspend fun setRendererVolume(
        renderer: DlnaDevice,
        volume0to100: Int,
    ): Result<Unit> = withContext(ioDispatcher) {
        val rcControl = renderer.renderingControlUrl
            ?: return@withContext Result.failure(IllegalStateException("Kein RenderingControl-Endpunkt für ${renderer.friendlyName}."))
        val clamped = volume0to100.coerceIn(0, 100)
        val body = buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
            append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
            append("<s:Body>")
            append("<u:SetVolume xmlns:u=\"urn:schemas-upnp-org:service:RenderingControl:1\">")
            append("<InstanceID>0</InstanceID>")
            append("<Channel>Master</Channel>")
            append("<DesiredVolume>$clamped</DesiredVolume>")
            append("</u:SetVolume>")
            append("</s:Body>")
            append("</s:Envelope>")
        }
        postUpnpSoap(
            controlUrl = rcControl,
            soapAction = "urn:schemas-upnp-org:service:RenderingControl:1#SetVolume",
            bodyXml = body,
        ).map { Unit }
    }

    override suspend fun setRendererMute(
        renderer: DlnaDevice,
        mute: Boolean,
    ): Result<Unit> = withContext(ioDispatcher) {
        val rcControl = renderer.renderingControlUrl
            ?: return@withContext Result.failure(IllegalStateException("Kein RenderingControl-Endpunkt für ${renderer.friendlyName}."))
        val flag = if (mute) "1" else "0"
        val body = buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
            append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
            append("<s:Body>")
            append("<u:SetMute xmlns:u=\"urn:schemas-upnp-org:service:RenderingControl:1\">")
            append("<InstanceID>0</InstanceID>")
            append("<Channel>Master</Channel>")
            append("<DesiredMute>$flag</DesiredMute>")
            append("</u:SetMute>")
            append("</s:Body>")
            append("</s:Envelope>")
        }
        postUpnpSoap(
            controlUrl = rcControl,
            soapAction = "urn:schemas-upnp-org:service:RenderingControl:1#SetMute",
            bodyXml = body,
        ).map { Unit }
    }

    override suspend fun getRendererState(renderer: DlnaDevice): DlnaTransportState? = withContext(ioDispatcher) {
        var transportState = ""
        var relTime = ""
        var duration = ""
        var trackUri = ""
        var trackTitle = ""
        var volume: Int? = null
        var muted: Boolean? = null

        renderer.avTransportControlUrl?.let { avUrl ->
            val transportXml = postUpnpSoap(
                controlUrl = avUrl,
                soapAction = "urn:schemas-upnp-org:service:AVTransport:1#GetTransportInfo",
                bodyXml = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:GetTransportInfo xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\"><InstanceID>0</InstanceID></u:GetTransportInfo></s:Body></s:Envelope>",
            ).getOrNull()
            if (transportXml != null) {
                LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(transportXml))?.let { node ->
                    transportState = node.textOf("CurrentTransportState").orEmpty()
                }
            }

            val posXml = postUpnpSoap(
                controlUrl = avUrl,
                soapAction = "urn:schemas-upnp-org:service:AVTransport:1#GetPositionInfo",
                bodyXml = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:GetPositionInfo xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\"><InstanceID>0</InstanceID></u:GetPositionInfo></s:Body></s:Envelope>",
            ).getOrNull()
            if (posXml != null) {
                LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(posXml))?.let { node ->
                    relTime = node.textOf("RelTime").orEmpty()
                    duration = node.textOf("TrackDuration").orEmpty()
                    trackUri = node.textOf("TrackURI").orEmpty()
                    val meta = node.textOf("TrackMetaData").orEmpty()
                    trackTitle = extractTrackTitleFromMetaOrUri(meta, trackUri)
                }
            }
        }

        renderer.renderingControlUrl?.let { rcUrl ->
            val volXml = postUpnpSoap(
                controlUrl = rcUrl,
                soapAction = "urn:schemas-upnp-org:service:RenderingControl:1#GetVolume",
                bodyXml = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:GetVolume xmlns:u=\"urn:schemas-upnp-org:service:RenderingControl:1\"><InstanceID>0</InstanceID><Channel>Master</Channel></u:GetVolume></s:Body></s:Envelope>",
            ).getOrNull()
            if (volXml != null) {
                LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(volXml))?.let { node ->
                    volume = node.textOf("CurrentVolume")?.toIntOrNull()
                }
            }

            val muteXml = postUpnpSoap(
                controlUrl = rcUrl,
                soapAction = "urn:schemas-upnp-org:service:RenderingControl:1#GetMute",
                bodyXml = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:GetMute xmlns:u=\"urn:schemas-upnp-org:service:RenderingControl:1\"><InstanceID>0</InstanceID><Channel>Master</Channel></u:GetMute></s:Body></s:Envelope>",
            ).getOrNull()
            if (muteXml != null) {
                LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(muteXml))?.let { node ->
                    muted = node.textOf("CurrentMute")?.let { it == "1" || it.equals("true", ignoreCase = true) }
                }
            }
        }

        if (transportState.isBlank() && volume == null && muted == null && trackUri.isBlank()) {
            return@withContext null
        }

        DlnaTransportState(
            transportState = transportState,
            currentTrackTitle = trackTitle,
            currentTrackUri = trackUri,
            relTime = relTime,
            trackDuration = duration,
            volume = volume,
            muted = muted,
        )
    }

    override suspend fun fetchTvActiveDlnaPlayback(host: String): DlnaTransportState? = withContext(ioDispatcher) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) return@withContext null
        val avUrl = "http://$cleanHost:1545/happy/MediaRenderer_AVTransport/control"
        val transportXml = postUpnpSoap(
            controlUrl = avUrl,
            soapAction = "urn:schemas-upnp-org:service:AVTransport:1#GetTransportInfo",
            bodyXml = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:GetTransportInfo xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\"><InstanceID>0</InstanceID></u:GetTransportInfo></s:Body></s:Envelope>",
        ).getOrNull() ?: return@withContext null

        val transportState = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(transportXml))
            ?.textOf("CurrentTransportState")
            ?.trim()
            .orEmpty()
        val isActive = transportState.equals("PLAYING", ignoreCase = true) ||
            transportState.equals("PAUSED_PLAYBACK", ignoreCase = true) ||
            transportState.equals("TRANSITIONING", ignoreCase = true)
        if (!isActive) return@withContext null

        val posXml = postUpnpSoap(
            controlUrl = avUrl,
            soapAction = "urn:schemas-upnp-org:service:AVTransport:1#GetPositionInfo",
            bodyXml = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:GetPositionInfo xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\"><InstanceID>0</InstanceID></u:GetPositionInfo></s:Body></s:Envelope>",
        ).getOrNull()
        val posNode = posXml?.let { LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(it)) }
        val trackUri = posNode?.textOf("TrackURI").orEmpty().trim()
        // Internes DR+-Archiv (drplus://) nicht als DLNA-Wiedergabe fehlklassifizieren
        if (trackUri.startsWith("drplus://", ignoreCase = true) || trackUri.startsWith("channel://", ignoreCase = true)) {
            return@withContext null
        }
        val relTime = posNode?.textOf("RelTime").orEmpty().trim()
        val duration = posNode?.textOf("TrackDuration").orEmpty().trim()
        val meta = posNode?.textOf("TrackMetaData").orEmpty()
        val title = extractTrackTitleFromMetaOrUri(meta, trackUri)
        DlnaTransportState(
            transportState = transportState,
            currentTrackTitle = title,
            currentTrackUri = trackUri,
            relTime = relTime,
            trackDuration = duration,
        )
    }

    private fun parseDidlLite(didlXml: String, defaultParentId: String = "0"): List<DlnaBrowseEntry> {
        val didlRoot = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(didlXml)) ?: return emptyList()
        val out = mutableListOf<DlnaBrowseEntry>()
        didlRoot.findAllDescendants("container").forEach { c ->
            val id = c.attr("id").orEmpty()
            val parentId = c.attr("parentID").orEmpty().ifBlank { defaultParentId }
            val title = c.textOf("title").orEmpty().ifBlank { id }
            if (id.isNotBlank()) {
                out += DlnaBrowseEntry(
                    objectId = id,
                    parentId = parentId,
                    title = title,
                    isContainer = true,
                    mediaClass = c.textOf("class").orEmpty(),
                )
            }
        }
        didlRoot.findAllDescendants("item").forEach { item ->
            val id = item.attr("id").orEmpty()
            val parentId = item.attr("parentID").orEmpty().ifBlank { defaultParentId }
            val title = item.textOf("title").orEmpty().ifBlank { "Medium" }
            val resNode = item.findAllDescendants("res")
                .firstOrNull { node ->
                    val txt = node.text.trim()
                    txt.startsWith("http://", ignoreCase = true) || txt.startsWith("https://", ignoreCase = true)
                }
            val url = resNode?.text?.trim()
            val protocolInfo = resNode?.attr("protocolInfo").orEmpty()
            val mimeType = protocolInfo.split(':').getOrNull(2).orEmpty()
            val duration = resNode?.attr("duration").orEmpty()
            val thumb = item.textOf("albumArtURI", "icon", "thumbnailUrl")
                ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            if (id.isNotBlank() || !url.isNullOrBlank()) {
                out += DlnaBrowseEntry(
                    objectId = id.ifBlank { url.orEmpty() },
                    parentId = parentId,
                    title = title,
                    isContainer = false,
                    streamUrl = url,
                    thumbnailUrl = thumb,
                    mimeType = mimeType,
                    duration = duration,
                    mediaClass = item.textOf("class").orEmpty(),
                )
            }
        }
        return out
    }

    private fun extractTrackTitleFromMetaOrUri(trackMetaData: String, trackUri: String): String {
        if (trackMetaData.isNotBlank() && !trackMetaData.equals("NOT_IMPLEMENTED", ignoreCase = true)) {
            val parsed = parseDidlLite(trackMetaData).firstOrNull()?.title?.trim().orEmpty()
            if (parsed.isNotBlank()) return parsed
            val regexTitle = Regex("<(?:dc:)?title[^>]*>([^<]+)</(?:dc:)?title>", RegexOption.IGNORE_CASE)
                .find(trackMetaData)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (regexTitle.isNotBlank()) return regexTitle
        }
        val cleanUri = trackUri.substringBefore('?').trim()
        if (cleanUri.startsWith("http://", ignoreCase = true) || cleanUri.startsWith("https://", ignoreCase = true)) {
            val segment = cleanUri.substringAfterLast('/').trim()
            if (segment.isNotBlank()) {
                return runCatching {
                    java.net.URLDecoder.decode(segment, "UTF-8")
                        .substringBeforeLast('.')
                        .replace('_', ' ')
                        .trim()
                }.getOrDefault(segment)
            }
        }
        return ""
    }

    override suspend fun fetchTvDrPlusPosition(host: String): TvDrPlusPositionInfo? = withContext(ioDispatcher) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) return@withContext null
        val controlUrl = "http://$cleanHost:1545/happy/MediaRenderer_AVTransport/control"
        val posXml = postUpnpSoap(
            controlUrl = controlUrl,
            soapAction = "urn:schemas-upnp-org:service:AVTransport:1#GetPositionInfo",
            bodyXml = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:GetPositionInfo xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\"><InstanceID>0</InstanceID></u:GetPositionInfo></s:Body></s:Envelope>",
        ).getOrNull() ?: return@withContext null

        val node = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(posXml)) ?: return@withContext null
        val relSec = parseUpnpTimeToSeconds(node.textOf("RelTime"))
            ?: parseUpnpTimeToSeconds(node.textOf("AbsTime"))
            ?: return@withContext null
        val durSec = parseUpnpTimeToSeconds(node.textOf("TrackDuration"))?.takeIf { it > 0L }
        val trackUri = node.textOf("TrackURI").orEmpty()
        TvDrPlusPositionInfo(
            positionSeconds = relSec,
            durationSeconds = durSec,
            trackUri = trackUri,
        )
    }

    override suspend fun fetchTvDrPlusStorageInfo(
        host: String,
        defaultTotalBytes: Long,
    ): DrPlusStorageInfo? = withContext(ioDispatcher) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) return@withContext null
        val controlUrl = "http://$cleanHost:1543/happy/MediaServer_ContentDirectory/control"

        var totalBytesReported: Long? = null
        var freeBytesReported: Long? = null
        var usedBytesSum = 0L
        var durationSumSec = 0L
        var recordingCount = 0
        val visited = HashSet<String>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.addLast("lt0/0/\$0" to 0)
        visited.add("lt0/0/\$0")

        var anySuccess = false
        while (queue.isNotEmpty() && visited.size <= 30) {
            val (folderId, depth) = queue.removeFirst()
            var offset = 0
            var page = 0
            while (page < 10) {
                page++
                val body = buildString {
                    append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
                    append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
                    append("<s:Body>")
                    append("<u:Browse xmlns:u=\"urn:schemas-upnp-org:service:ContentDirectory:1\">")
                    append("<ObjectID>").append(LoeweXmlSupport.escapeXml(folderId)).append("</ObjectID>")
                    append("<BrowseFlag>BrowseDirectChildren</BrowseFlag>")
                    append("<Filter>*</Filter>")
                    append("<StartingIndex>").append(offset).append("</StartingIndex>")
                    append("<RequestedCount>100</RequestedCount>")
                    append("<SortCriteria></SortCriteria>")
                    append("</u:Browse>")
                    append("</s:Body></s:Envelope>")
                }
                val xml = postUpnpSoap(
                    controlUrl = controlUrl,
                    soapAction = "urn:schemas-upnp-org:service:ContentDirectory:1#Browse",
                    bodyXml = body,
                ).getOrNull() ?: break
                anySuccess = true
                val root = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(xml)) ?: break
                val returned = root.textOf("NumberReturned")?.trim()?.toIntOrNull() ?: 0
                val totalMatches = root.textOf("TotalMatches")?.trim()?.toIntOrNull() ?: 0
                val didlRaw = root.textOf("Result") ?: break
                val didlRoot = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(didlRaw)) ?: break

                for (container in didlRoot.findAllDescendants("container")) {
                    val cid = container.attr("id").orEmpty()
                    container.textOf("storageTotal")?.toLongOrNull()?.takeIf { it > 0L }?.let { totalBytesReported = it }
                    container.textOf("storageFree")?.toLongOrNull()?.takeIf { it >= 0L }?.let { freeBytesReported = it }
                    if (cid.isNotBlank() && depth < 3 && visited.add(cid)) {
                        queue.addLast(cid to (depth + 1))
                    }
                }
                val items = didlRoot.findAllDescendants("item")
                for (item in items) {
                    val videoRes = item.findAllDescendants("res").firstOrNull { r ->
                        val proto = r.attr("protocolInfo").orEmpty()
                        !proto.contains("image/", ignoreCase = true) && !proto.contains("JPEG_TN", ignoreCase = true)
                    } ?: item.findAllDescendants("res").firstOrNull()
                    val sizeVal = videoRes?.attr("size")?.trim()?.toLongOrNull()?.takeIf { it > 0L }
                    val durVal = parseUpnpTimeToSeconds(videoRes?.attr("duration")) ?: 0L
                    if (sizeVal != null) {
                        usedBytesSum += sizeVal
                    } else if (durVal > 0L) {
                        // Konservative Schätzung (~5,5 Mbit/s HD-TS), falls ein Eintrag kein size-Attribut trägt
                        usedBytesSum += durVal * 700_000L
                    }
                    durationSumSec += durVal
                    recordingCount++
                }
                val step = returned.takeIf { it > 0 } ?: (items.size + didlRoot.findAllDescendants("container").size)
                if (step <= 0) break
                offset += step
                if (totalMatches > 0 && offset >= totalMatches) break
                if (totalMatches == 0 && step < 100) break
            }
        }

        if (!anySuccess) return@withContext null
        val reportedTotal = totalBytesReported
        val reportedFree = freeBytesReported
        val effectiveTotal = reportedTotal ?: defaultTotalBytes.coerceAtLeast(usedBytesSum)
        val effectiveUsed = if (reportedTotal != null && reportedFree != null) {
            (reportedTotal - reportedFree).coerceAtLeast(0L)
        } else {
            usedBytesSum
        }
        DrPlusStorageInfo(
            usedBytes = effectiveUsed,
            totalBytes = effectiveTotal,
            recordingCount = recordingCount,
            totalDurationSeconds = durationSumSec,
            isExactHardwareQuota = totalBytesReported != null && freeBytesReported != null,
        )
    }

    companion object {
        fun parseUpnpTimeToSeconds(raw: String?): Long? {
            val clean = raw?.trim().orEmpty()
            if (clean.isBlank() || clean.equals("NOT_IMPLEMENTED", ignoreCase = true)) return null
            val parts = clean.substringBefore('.').split(':')
            if (parts.size != 3) return null
            val h = parts[0].toLongOrNull() ?: return null
            val m = parts[1].toLongOrNull() ?: return null
            val s = parts[2].toLongOrNull() ?: return null
            if (h < 0 || m < 0 || s < 0) return null
            return h * 3600L + m * 60L + s
        }
    }

    private fun parseDlnaDeviceDescriptions(descriptionUrl: String): List<DlnaDevice> {
        val conn = (URL(descriptionUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2_000
            readTimeout = 3_000
            requestMethod = "GET"
            setRequestProperty("Connection", "close")
            setRequestProperty("Cache-Control", "no-cache")
        }
        val xml = try {
            if (conn.responseCode !in 200..299) return emptyList()
            conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }

        val root = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(xml)) ?: return emptyList()
        val urlBaseRaw = root.textOf("URLBase")?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
        val baseUri = runCatching { URI(urlBaseRaw ?: descriptionUrl) }.getOrNull()
            ?: runCatching { URI(descriptionUrl) }.getOrNull()
            ?: return emptyList()
        val ip = baseUri.host.orEmpty().ifBlank {
            runCatching { URI(descriptionUrl).host }.getOrNull().orEmpty()
        }
        if (ip.isBlank()) return emptyList()

        // Alle <device>-Knoten (inkl. verschachtelter <deviceList>-Sub-Devices bei NAS/Fritz!Box/Servern) auswerten
        val deviceNodes = root.findAllDescendants("device").ifEmpty { listOf(root) }
        val extracted = mutableListOf<DlnaDevice>()

        for (devNode in deviceNodes) {
            val directServiceList = devNode.children.firstOrNull { it.localName == "servicelist" }
            val services = directServiceList?.findAllDescendants("service").orEmpty()
            if (services.isEmpty()) continue

            fun resolveServiceControl(typeSubstring: String): String? {
                val svc = services.firstOrNull {
                    it.textOf("serviceType").orEmpty().contains(typeSubstring, ignoreCase = true)
                } ?: return null
                val rawControl = svc.textOf("controlURL")?.trim().orEmpty()
                if (rawControl.isBlank()) return null
                return runCatching {
                    if (rawControl.startsWith("http://", ignoreCase = true) ||
                        rawControl.startsWith("https://", ignoreCase = true)
                    ) {
                        rawControl
                    } else {
                        baseUri.resolve(rawControl).toString()
                    }
                }.getOrNull()
            }

            val contentDir = resolveServiceControl("ContentDirectory")
            val avTransport = resolveServiceControl("AVTransport")
            val renderingControl = resolveServiceControl("RenderingControl")
            if (contentDir == null && avTransport == null && renderingControl == null) continue

            val udn = devNode.textOf("UDN").orEmpty().ifBlank { "$descriptionUrl#${extracted.size}" }
            val friendlyName = devNode.textOf("friendlyName")
                ?.removePrefix("TV:")
                ?.removePrefix("tv:")
                ?.trim()
                .orEmpty()
                .ifBlank { "DLNA ($ip)" }
            val manufacturer = devNode.textOf("manufacturer").orEmpty()
            val modelName = devNode.textOf("modelName").orEmpty()
            val modelDesc = devNode.textOf("modelDescription").orEmpty()
            val combinedText = "$friendlyName $modelName $modelDesc $manufacturer"
            val chassisHint = Regex("\\b(MB180|SL\\d{3}[A-Z]?)\\b", RegexOption.IGNORE_CASE)
                .find(combinedText)?.value?.uppercase(Locale.ROOT).orEmpty()

            extracted += DlnaDevice(
                udn = udn,
                ip = ip,
                friendlyName = friendlyName,
                manufacturer = manufacturer,
                modelName = modelName,
                chassisHint = chassisHint,
                descriptionUrl = descriptionUrl,
                contentDirectoryControlUrl = contentDir,
                avTransportControlUrl = avTransport,
                renderingControlUrl = renderingControl,
            )
        }

        // Fallback falls Services direkt unterhalb von root ohne servicelist-Kind hängen
        if (extracted.isEmpty()) {
            val primary = deviceNodes.first()
            val allServices = root.findAllDescendants("service")
            fun resolveFallback(typeSubstring: String): String? {
                val svc = allServices.firstOrNull {
                    it.textOf("serviceType").orEmpty().contains(typeSubstring, ignoreCase = true)
                } ?: return null
                val rawControl = svc.textOf("controlURL")?.trim().orEmpty()
                if (rawControl.isBlank()) return null
                return runCatching { baseUri.resolve(rawControl).toString() }.getOrNull()
            }
            val contentDir = resolveFallback("ContentDirectory")
            val avTransport = resolveFallback("AVTransport")
            val renderingControl = resolveFallback("RenderingControl")
            if (contentDir != null || avTransport != null || renderingControl != null) {
                val udn = primary.textOf("UDN").orEmpty().ifBlank { descriptionUrl }
                val friendlyName = primary.textOf("friendlyName")
                    ?.removePrefix("TV:")
                    ?.removePrefix("tv:")
                    ?.trim()
                    .orEmpty()
                    .ifBlank { "DLNA ($ip)" }
                val manufacturer = primary.textOf("manufacturer").orEmpty()
                val modelName = primary.textOf("modelName").orEmpty()
                val modelDesc = primary.textOf("modelDescription").orEmpty()
                val combinedText = "$friendlyName $modelName $modelDesc $manufacturer"
                val chassisHint = Regex("\\b(MB180|SL\\d{3}[A-Z]?)\\b", RegexOption.IGNORE_CASE)
                    .find(combinedText)?.value?.uppercase(Locale.ROOT).orEmpty()
                extracted += DlnaDevice(
                    udn = udn,
                    ip = ip,
                    friendlyName = friendlyName,
                    manufacturer = manufacturer,
                    modelName = modelName,
                    chassisHint = chassisHint,
                    descriptionUrl = descriptionUrl,
                    contentDirectoryControlUrl = contentDir,
                    avTransportControlUrl = avTransport,
                    renderingControlUrl = renderingControl,
                )
            }
        }

        return extracted
    }

    private fun postUpnpSoap(
        controlUrl: String,
        soapAction: String,
        bodyXml: String,
    ): Result<String> = runCatching {
        val conn = (URL(controlUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2_500
            readTimeout = 4_500
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            setRequestProperty("SOAPAction", "\"$soapAction\"")
            setRequestProperty("Connection", "close")
        }
        try {
            conn.outputStream.use { it.write(bodyXml.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, StandardCharsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("UPnP HTTP $code bei $soapAction")
            }
            text
        } finally {
            conn.disconnect()
        }
    }

    private fun isPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(ip, port), timeoutMs)
            true
        }
    } catch (_: Exception) {
        false
    }

    private fun chooseCleanerName(a: String, b: String): String {
        val aGeneric = a.contains("DR+ Server", ignoreCase = true) || a.contains("Renderer", ignoreCase = true)
        val bGeneric = b.contains("DR+ Server", ignoreCase = true) || b.contains("Renderer", ignoreCase = true)
        return when {
            !aGeneric && bGeneric -> a
            aGeneric && !bGeneric -> b
            else -> a.ifBlank { b }
        }
    }
}
