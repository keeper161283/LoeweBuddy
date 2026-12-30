package de.loewe.remote.data.soap

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Coroutine-basierter SOAP-Client für Loewe TVs (Chassis SL320/SL420 & Derivate).
 *
 * Eigenschaften:
 * - Führt alle Netzwerkanfragen auf [ioDispatcher] (`Dispatchers.IO`) aus.
 * - Vergibt pro Request eine fortlaufende `fcid`.
 * - Unterstützt `GetDeviceData` auch ohne `ClientId` (Discovery).
 * - Nutzt aggressives In-Memory-Caching (TTL + Hash-/SequenceNumber-Abgleich)
 *   gegen träge TV-Antworten.
 * - Protokolliert Roh-XML-Requests/-Responses in einem konfigurierbaren Diagnose-Ringpuffer.
 */
class LoeweSoapClient(
    private val transport: LoeweHttpTransport = Http10SocketTransport(),
    private val parser: LoeweResponseParser = LoeweResponseParser(),
    initialConfig: LoeweSoapConfig = LoeweSoapConfig(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    @Volatile
    var config: LoeweSoapConfig = initialConfig
        private set

    private val fcidGenerator = AtomicLong(0L)
    private val logIdGenerator = AtomicLong(0L)
    private val soapMutex = Mutex()

    private val _diagnosticLogs = MutableStateFlow<List<SoapExchangeLog>>(emptyList())
    val diagnosticLogs: StateFlow<List<SoapExchangeLog>> = _diagnosticLogs.asStateFlow()

    private data class CacheEntry<T>(
        val value: T,
        val timestampMs: Long,
        val hash: String? = null,
        val sequenceNumber: Long? = null,
    )

    private val deviceDataCache = ConcurrentHashMap<String, CacheEntry<DeviceData>>()
    private val channelListsMetaCache = ConcurrentHashMap<String, CacheEntry<ListOfChannelListsResult>>()
    private val channelListCache = ConcurrentHashMap<String, CacheEntry<ChannelListResult>>()
    private val mediaItemCache = ConcurrentHashMap<String, CacheEntry<MediaItemDetails>>()
    private val radioUuidCache = ConcurrentHashMap<String, CacheEntry<Set<String>>>()
    private val epgCache = ConcurrentHashMap<String, CacheEntry<EpgResult>>()
    private val drPlusCache = ConcurrentHashMap<String, CacheEntry<DRPlusArchiveResult>>()
    private val timerListCache = ConcurrentHashMap<String, CacheEntry<TimerListResult>>()
    private val unsupportedActionsByHost = ConcurrentHashMap<String, MutableSet<String>>()
    /** Hosts, auf denen Plural-`GetVolumes` (Storage-API auf SL320/SL420) keine Audio-Lautstärke liefert. */
    private val hostsWithoutPluralAudioVolumes = ConcurrentHashMap.newKeySet<String>()

    fun updateConfig(transform: (LoeweSoapConfig) -> LoeweSoapConfig) {
        config = transform(config)
    }

    fun clearCache() {
        deviceDataCache.clear()
        channelListsMetaCache.clear()
        channelListCache.clear()
        mediaItemCache.clear()
        epgCache.clear()
        drPlusCache.clear()
        timerListCache.clear()
        unsupportedActionsByHost.clear()
        hostsWithoutPluralAudioVolumes.clear()
    }

    /** Leert gezielt nur den EPG-RAM-Cache (z. B. bei Senderlistenwechsel oder manuellem Cache-Reset). */
    fun clearEpgCache() {
        epgCache.clear()
    }

    /** Leert Senderlisten-, Favoritenlisten- & MediaItem-Caches komplett. */
    fun clearChannelCaches() {
        channelListsMetaCache.clear()
        channelListCache.clear()
        mediaItemCache.clear()
    }

    /**
     * Leert gezielt nur die Listen-Struktur-Caches nach Favoritenlisten-Änderungen,
     * behält jedoch `mediaItemCache` (Sender-Titel, Logos, Stream-URLs) für blitzschnelles
     * Neuladen großer Listen wie `Basis` (170+ Sender) ohne 170+ sequentielle `GetMediaItem`-Calls.
     */
    fun clearChannelListCachesOnly() {
        channelListsMetaCache.clear()
        channelListCache.clear()
    }

    fun clearDiagnosticLogs() {
        _diagnosticLogs.value = emptyList()
    }

    // -------------------------------------------------------------------------
    // Startmethoden: GetDeviceData, RequestAccess, GetCurrentStatus
    // -------------------------------------------------------------------------

    /**
     * Ruft Gerätedaten ab (`Chassis`, `SW-Version`, `MAC-Address`, ...).
     * Funktioniert laut Spezifikation auch ohne [clientId] zur Discovery.
     */
    suspend fun getDeviceData(
        host: String,
        clientId: String? = null,
        forceRefresh: Boolean = false,
    ): DeviceData {
        val cacheKey = host.trim()
        if (!forceRefresh) {
            deviceDataCache[cacheKey]?.takeIf { isCacheFresh(it.timestampMs) }?.let {
                return it.value
            }
        }

        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            if (!clientId.isNullOrBlank()) {
                append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            }
        }
        val response = executeSoap(host = host, action = "GetDeviceData", bodyTemplate = body)
        val parsed = parser.parseDeviceData(response.body)
        deviceDataCache[cacheKey] = CacheEntry(parsed, clockMs())
        return parsed
    }

    /**
     * Startet oder prüft das Pairing beim TV (`Accepted`, `Pending`, `Denied`, `Full`).
     */
    suspend fun requestAccess(
        host: String,
        deviceUuid: String,
        deviceName: String,
        existingClientId: String? = null,
        deviceType: String = "Android",
        requesterName: String = "Loewe Buddy Android",
    ): RequestAccessResult {
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            if (!existingClientId.isNullOrBlank()) {
                append(LoeweXmlSupport.xmlElement("ClientId", existingClientId))
            }
            append(LoeweXmlSupport.xmlElement("DeviceType", deviceType))
            append(LoeweXmlSupport.xmlElement("DeviceName", deviceName))
            append(LoeweXmlSupport.xmlElement("DeviceUUID", deviceUuid))
            append(LoeweXmlSupport.xmlElement("RequesterName", requesterName))
        }
        val response = executeSoap(host = host, action = "RequestAccess", bodyTemplate = body)
        return parser.parseRequestAccess(response.body)
    }

    /**
     * Liest den aktuellen Betriebszustand des TVs (`GetCurrentStatus`) und reichert
     * fehlende Playback-/Sendungsdetails bei Bedarf automatisch über `GetCurrentPlayback`
     * und `GetCurrentEvent` an (wichtig auf SL320/SL420-Firmwares).
     */
    suspend fun getCurrentStatus(
        host: String,
        clientId: String,
    ): CurrentStatus {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
        }
        val baseStatus = runCatching {
            val response = executeSoap(host = host, action = "GetCurrentStatus", bodyTemplate = body)
            parser.parseCurrentStatus(response.body)
        }.getOrElse { statusErr ->
            // Falls GetCurrentStatus von der Firmware nicht gefüllt/unterstützt wird, direkt GetCurrentPlayback versuchen
            val playback = runCatching { getCurrentPlayback(host, clientId) }.getOrNull()
                ?: throw statusErr
            playback
        }

        val shouldFetchPlayback = baseStatus.locator.isNullOrBlank() ||
            baseStatus.playbackMode.isBlank() ||
            baseStatus.isDrPlusPlaybackActive
        val withPlayback = if (shouldFetchPlayback) {
            val pb = runCatching { getCurrentPlayback(host, clientId) }.getOrNull()
            if (pb != null) {
                baseStatus.copy(
                    power = baseStatus.power.ifBlank { pb.power },
                    isPoweredOn = baseStatus.isPoweredOn || pb.isPoweredOn,
                    locator = baseStatus.locator ?: pb.locator,
                    player = baseStatus.player ?: pb.player,
                    playbackMode = baseStatus.playbackMode.ifBlank { pb.playbackMode },
                    hdrPlayerState = baseStatus.hdrPlayerState.ifBlank { pb.hdrPlayerState },
                    hdrSpeed = baseStatus.hdrSpeed.ifBlank { pb.hdrSpeed },
                    serviceName = baseStatus.serviceName ?: pb.serviceName,
                    currentEventTitle = baseStatus.currentEventTitle ?: pb.currentEventTitle,
                    rawFields = baseStatus.rawFields + pb.rawFields,
                )
            } else {
                baseStatus
            }
        } else {
            baseStatus
        }

        val currentLocator = withPlayback.locator.orEmpty()
        val isExternalInput = currentLocator.contains(":hdmi", ignoreCase = true) ||
            currentLocator.contains(":analog", ignoreCase = true) ||
            currentLocator.contains(":av", ignoreCase = true) ||
            currentLocator.contains(":vga", ignoreCase = true) ||
            currentLocator.startsWith("hdmi:", ignoreCase = true) ||
            currentLocator.startsWith("av:", ignoreCase = true)

        // Namen & Metadaten (u. a. Radio/TV-Medientyp!) der aktuellen Quelle über GetMediaItem auflösen (in RAM gecacht)
        // Null-Sentinel `chl0:00-00000000ffff00000000` (inaktiver Player/Standby) überspringen, da GetMediaItem dafür immer leer antwortet.
        val playbackUuid = withPlayback.rawFields["mediaitemuuid"].orEmpty()
        val withResolvedSource = if (
            playbackUuid.isNotBlank() &&
            !isInactiveMediaItemUuid(playbackUuid)
        ) {
            val details = runCatching {
                getMediaItem(host = host, clientId = clientId, mediaItemUuid = playbackUuid)
            }.getOrNull()
            val friendly = details?.title?.takeIf { it.isNotBlank() }
                ?: details?.shortInfo?.takeIf { it.isNotBlank() }
            if (details != null) {
                val mergedRaw = LinkedHashMap<String, String>(withPlayback.rawFields.size + details.rawFields.size + 1)
                mergedRaw.putAll(withPlayback.rawFields)
                details.rawFields.forEach { (k, v) -> if (v.isNotBlank()) mergedRaw.putIfAbsent(k, v) }
                if (!details.mimeType.isNullOrBlank()) mergedRaw.putIfAbsent("mimetype", details.mimeType)
                val isLiveBroadcastChannel = !withPlayback.isDrPlusPlaybackActive &&
                    (playbackUuid.startsWith("chl", ignoreCase = true) ||
                        currentLocator.startsWith("channel://", ignoreCase = true) ||
                        currentLocator.startsWith("rec://", ignoreCase = true).not())
                val resolvedService = withPlayback.serviceName
                    ?: details.channelName.takeIf { it.isNotBlank() }
                    ?: friendly
                // Bei Live-TV/Radio ist details.title der Sendername, NICHT die laufende EPG-Sendung!
                val resolvedEventFromMedia = if (isLiveBroadcastChannel && friendly.equals(resolvedService, ignoreCase = true)) {
                    null
                } else {
                    friendly
                }
                withPlayback.copy(
                    serviceName = resolvedService,
                    currentEventTitle = withPlayback.currentEventTitle?.takeIf {
                        !isLiveBroadcastChannel || !it.equals(resolvedService, ignoreCase = true)
                    } ?: resolvedEventFromMedia,
                    currentEventExtendedInfo = withPlayback.currentEventExtendedInfo
                        ?: details.description.takeIf { it.isNotBlank() }
                        ?: details.shortInfo.takeIf { it.isNotBlank() },
                    currentEventDurationSeconds = withPlayback.currentEventDurationSeconds ?: details.durationSeconds,
                    rawFields = mergedRaw,
                )
            } else {
                withPlayback
            }
        } else {
            withPlayback
        }

        // Auf HDMI/AV-Eingängen kein GetCurrentEvent abfragen (hängt auf SL420 12 Sekunden bis Timeout!)
        val eventDuplicatesChannel = !withResolvedSource.currentEventTitle.isNullOrBlank() &&
            !withResolvedSource.serviceName.isNullOrBlank() &&
            withResolvedSource.currentEventTitle.equals(withResolvedSource.serviceName, ignoreCase = true) &&
            !withResolvedSource.isDrPlusPlaybackActive
        val needEventDetails = withResolvedSource.currentEventTitle.isNullOrBlank() ||
            eventDuplicatesChannel ||
            withResolvedSource.serviceName.isNullOrBlank() ||
            (withResolvedSource.isDrPlusPlaybackActive &&
                (withResolvedSource.currentEventExtendedInfo.isNullOrBlank() ||
                    withResolvedSource.currentEventDurationSeconds == null))
        val withEvent = if (withResolvedSource.isPoweredOn && !isExternalInput && needEventDetails) {
            val ev = runCatching { getCurrentEventDetails(host, clientId) }.getOrNull()
            if (ev != null) {
                val mergedEventTitle = when {
                    !ev.title.isNullOrBlank() && (withResolvedSource.currentEventTitle.isNullOrBlank() || eventDuplicatesChannel) -> ev.title
                    else -> withResolvedSource.currentEventTitle ?: ev.title
                }
                withResolvedSource.copy(
                    serviceName = withResolvedSource.serviceName ?: ev.serviceName,
                    currentEventTitle = mergedEventTitle,
                    currentEventExtendedInfo = withResolvedSource.currentEventExtendedInfo ?: ev.extendedInfo,
                    currentEventDurationSeconds = withResolvedSource.currentEventDurationSeconds ?: ev.durationSeconds,
                )
            } else {
                withResolvedSource
            }
        } else {
            withResolvedSource
        }

        // SL420-Spezialität: Bei DVB-Radio liefert GetCurrentPlayback oft <Mode>tv</Mode> mit
        // `channel://<nr>:<chUuid>:<listUuid>`. Über gecachtes ExportServiceLists (MediaType="2")
        // erkennen wir DVB-Radio-Sender (z. B. SWR3) 100 % zuverlässig!
        if (!withEvent.isRadioMode && currentLocator.startsWith("channel://", ignoreCase = true) && !isExternalInput) {
            val isRadioSvc = runCatching { isLocatorRadioService(host, clientId, currentLocator) }.getOrDefault(false)
            if (isRadioSvc) {
                val enrichedFields = LinkedHashMap<String, String>(withEvent.rawFields.size + 1).apply {
                    putAll(withEvent.rawFields)
                    put("servicetype", "radio")
                }
                return withEvent.copy(
                    playbackMode = "radio",
                    rawFields = enrichedFields,
                )
            }
        }
        return withEvent
    }

    /**
     * Prüft anhand der RAM-gecachten `ExportServiceLists`-Sendertabelle (`MediaType="2"` = DVB-Radio),
     * ob ein `channel://<nr>:<chUuid>:<listUuid>`-Locator ein Radio-Sender ist.
     */
    suspend fun isLocatorRadioService(
        host: String,
        clientId: String,
        locator: String?,
    ): Boolean {
        val loc = locator?.trim().orEmpty()
        if (!loc.startsWith("channel://", ignoreCase = true)) return false
        val parts = loc.removePrefix("channel://").split(':')
        val chUuid = parts.getOrNull(1)?.trim()?.lowercase().orEmpty()
        val listUuid = parts.getOrNull(2)?.trim()?.lowercase().orEmpty()
        if (chUuid.isBlank() && listUuid.isBlank()) return false

        val cacheKey = host.trim()
        val cached = radioUuidCache[cacheKey]?.takeIf { (clockMs() - it.timestampMs) < 15 * 60_000L }
        val radioUuids = cached?.value ?: run {
            val rawXml = runCatching { exportServiceListsRaw(host = host, clientId = clientId) }.getOrNull().orEmpty()
            val parsed = if (rawXml.isNotBlank()) parseRadioUuidsFromExportXml(rawXml) else emptySet()
            if (rawXml.isNotBlank()) {
                radioUuidCache[cacheKey] = CacheEntry(value = parsed, timestampMs = clockMs())
            }
            parsed
        }
        return (chUuid.isNotBlank() && chUuid in radioUuids) ||
            (listUuid.isNotBlank() && listUuid in radioUuids)
    }

    suspend fun getCurrentPlayback(
        host: String,
        clientId: String,
        player: Int = 0,
    ): CurrentStatus {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("Player", player.toString()))
        }
        val response = executeSoap(host = host, action = "GetCurrentPlayback", bodyTemplate = body)
        return parser.parseCurrentStatus(response.body)
    }

    suspend fun getCurrentEventDetails(
        host: String,
        clientId: String,
        player: Int = 0,
    ): CurrentEventDetails {
        requireClientId(clientId)
        // Auf SL420 müssen die Kind-Elemente UNPRÄFIXIERT sein (<fcid>, <ClientId>, <Player>) –
        // mit <ltv:...>-Präfix liefert der TV ein leeres <m:GetCurrentEventResponse/> zurück!
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("Player", player.toString()))
        }
        val response = executeSoap(
            host = host,
            action = "GetCurrentEvent",
            bodyTemplate = body,
            readTimeoutMsOverride = EPG_PROBE_TIMEOUT_MS,
        )
        return parser.parseCurrentEventDetails(response.body)
    }

    suspend fun getCurrentEvent(
        host: String,
        clientId: String,
        player: Int = 0,
    ): Pair<String?, String?> {
        val details = getCurrentEventDetails(host = host, clientId = clientId, player = player)
        return details.serviceName to details.title
    }

    /**
     * Ruft Details (`Caption`/`ShortInfo`, `Locator`, `ThumbnailURL`, `StreamingUrl`, `UserChannelNumber`)
     * für ein Medien-Element (Sender-UUID `chl0:...` oder DR+-Aufnahme) ab (`GetMediaItem`).
     * Nutzt primär `<ltv:MediaItemReference mediaItemUuid="..."/>` (SL320/SL420 Spec-Format)
     * und fällt bei Bedarf auf unqualifiziertes `<MediaItemReference>` bzw. `<MediaItemUuid>` zurück.
     */
    suspend fun getMediaItem(
        host: String,
        clientId: String,
        mediaItemUuid: String,
        locator: String? = null,
        forceRefresh: Boolean = false,
    ): MediaItemDetails {
        requireClientId(clientId)
        val cacheKey = "${host.trim()}|$mediaItemUuid|${locator.orEmpty()}"
        if (!forceRefresh && mediaItemUuid.isNotBlank()) {
            mediaItemCache[cacheKey]?.takeIf { isCacheFresh(it.timestampMs) }?.let { return it.value }
        }

        suspend fun query(useReferenceTag: Boolean, qualified: Boolean): MediaItemDetails {
            val pfx = if (qualified) "ltv" else null
            val refTag = if (qualified) "ltv:MediaItemReference" else "MediaItemReference"
            val body = buildString {
                append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = pfx))
                append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = pfx))
                if (mediaItemUuid.isNotBlank()) {
                    if (useReferenceTag) {
                        append('<').append(refTag).append(" mediaItemUuid=\"")
                            .append(LoeweXmlSupport.escapeXml(mediaItemUuid)).append("\"/>")
                    } else {
                        append(LoeweXmlSupport.xmlElement("MediaItemUuid", mediaItemUuid, prefix = pfx))
                    }
                }
                if (!locator.isNullOrBlank()) {
                    append(LoeweXmlSupport.xmlElement("Locator", locator, prefix = pfx))
                }
            }
            val response = executeSoap(host = host, action = "GetMediaItem", bodyTemplate = body)
            return parser.parseMediaItem(response.body, baseHost = host)
        }

        fun hasUsefulData(item: MediaItemDetails): Boolean =
            item.title.isNotBlank() ||
                item.shortInfo.isNotBlank() ||
                item.locator.isNotBlank() ||
                !item.streamingUrl.isNullOrBlank() ||
                !item.thumbnailUrl.isNullOrBlank()

        var details = runCatching { query(useReferenceTag = true, qualified = true) }.getOrNull()
        if (details == null || !hasUsefulData(details)) {
            val fallbackRef = runCatching { query(useReferenceTag = true, qualified = false) }.getOrNull()
            if (fallbackRef != null && hasUsefulData(fallbackRef)) {
                details = fallbackRef
            }
        }
        if (details == null || !hasUsefulData(details)) {
            val legacy = runCatching { query(useReferenceTag = false, qualified = false) }.getOrNull()
            if (legacy != null && hasUsefulData(legacy)) {
                details = legacy
            }
        }
        val finalDetails = details ?: MediaItemDetails(uuid = mediaItemUuid, locator = locator.orEmpty())
        if (mediaItemUuid.isNotBlank() && hasUsefulData(finalDetails)) {
            mediaItemCache[cacheKey] = CacheEntry(value = finalDetails, timestampMs = clockMs())
        }
        return finalDetails
    }

    /**
     * Löst mehrere `mediaItemUuid`-Referenzen (z. B. `chl0:...` aus `GetChannelList`)
     * streng sequentiell (SL320/SL420 Port-905-schonend, ~14 ms pro Sender) mit Retry
     * und progressivem [onProgress]-Callback auf.
     */
    suspend fun getMediaItems(
        host: String,
        clientId: String,
        mediaItemUuids: List<String>,
        forceRefresh: Boolean = false,
        onProgress: ((Map<String, MediaItemDetails>) -> Unit)? = null,
    ): Map<String, MediaItemDetails> {
        requireClientId(clientId)
        val uniqueUuids = mediaItemUuids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (uniqueUuids.isEmpty()) return emptyMap()

        val resolved = LinkedHashMap<String, MediaItemDetails>()
        val missing = mutableListOf<String>()

        for (uuid in uniqueUuids) {
            val cacheKey = "${host.trim()}|$uuid|"
            val cached = if (!forceRefresh) {
                mediaItemCache[cacheKey]?.takeIf { isCacheFresh(it.timestampMs) }?.value
            } else {
                null
            }
            if (cached != null) {
                resolved[uuid] = cached
            } else {
                missing.add(uuid)
            }
        }
        if (resolved.isNotEmpty()) {
            onProgress?.invoke(resolved.toMap())
        }
        if (missing.isEmpty()) return resolved

        var newlyResolvedCount = 0
        for (uuid in missing) {
            val first = runCatching {
                getMediaItem(
                    host = host,
                    clientId = clientId,
                    mediaItemUuid = uuid,
                    forceRefresh = forceRefresh,
                )
            }.getOrNull()
            val item = if (first != null && (first.title.isNotBlank() || first.locator.isNotBlank())) {
                first
            } else {
                delay(120L)
                runCatching {
                    getMediaItem(
                        host = host,
                        clientId = clientId,
                        mediaItemUuid = uuid,
                        forceRefresh = true,
                    )
                }.getOrNull() ?: first
            }

            if (item != null && (item.title.isNotBlank() || item.locator.isNotBlank() || !item.streamingUrl.isNullOrBlank() || !item.thumbnailUrl.isNullOrBlank())) {
                resolved[uuid] = item
                newlyResolvedCount++
                if (newlyResolvedCount % 4 == 0) {
                    onProgress?.invoke(resolved.toMap())
                }
            }
        }
        if (newlyResolvedCount % 4 != 0) {
            onProgress?.invoke(resolved.toMap())
        }
        return resolved
    }

    /**
     * Ruft EPG-Programmdaten schnell und ohne lange Warteschleifen ab (kurzer 3,5 s Probe-Timeout
     * + Negativ-Cache für vom TV-Chassis nicht unterstützte Aktionen):
     * 1. `GetEventList` (falls vom TV unterstützt)
     * 2. `GetEpg` (falls vom TV unterstützt)
     * 3. `GetMediaEvent`-Auflösung falls nur Event-UUIDs zurückkommen
     * 4. `GetCurrentEvent` + `GetNextEvent` (übersprungen auf HDMI/AV-Eingängen!)
     */
    suspend fun getEpg(
        host: String,
        clientId: String,
        channelListView: String = "",
        channelUuid: String? = null,
        channelLocator: String? = null,
        startIndex: Int = 0,
        maxItems: Int = 40,
        forceRefresh: Boolean = false,
    ): EpgResult {
        requireClientId(clientId)
        val cleanHost = host.trim()
        val cacheKey = "$cleanHost|$channelListView|${channelUuid.orEmpty()}|${channelLocator.orEmpty()}|$startIndex|$maxItems"
        if (!forceRefresh) {
            epgCache[cacheKey]?.takeIf { isCacheFresh(it.timestampMs) }?.let {
                return it.value.copy(fromCache = true)
            }
        }

        val unsupported = unsupportedActionsByHost.getOrPut(cleanHost) {
            java.util.Collections.newSetFromMap(ConcurrentHashMap())
        }

        suspend fun queryListAction(action: String): EpgResult? {
            if (action in unsupported) return null
            val body = buildString {
                append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = "ltv"))
                append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = "ltv"))
                if (!channelUuid.isNullOrBlank()) {
                    append("<ltv:MediaItemReference mediaItemUuid=\"")
                        .append(LoeweXmlSupport.escapeXml(channelUuid)).append("\"/>")
                } else if (!channelLocator.isNullOrBlank()) {
                    append(LoeweXmlSupport.xmlElement("Locator", channelLocator, prefix = "ltv"))
                } else if (channelListView.isNotBlank()) {
                    append(LoeweXmlSupport.xmlElement("ChannelListView", channelListView, prefix = "ltv"))
                }
                append("<ltv:QueryParameters>")
                append("<ltv:Range startIndex=\"").append(startIndex)
                    .append("\" maxItems=\"").append(maxItems).append("\"/>")
                append("</ltv:QueryParameters>")
            }
            return try {
                val response = executeSoap(
                    host = host,
                    action = action,
                    bodyTemplate = body,
                    readTimeoutMsOverride = EPG_PROBE_TIMEOUT_MS,
                )
                parser.parseEpg(response.body, baseHost = host)
            } catch (e: LoeweTimeoutException) {
                unsupported.add(action)
                null
            } catch (e: LoeweSoapFaultException) {
                unsupported.add(action)
                null
            } catch (_: Exception) {
                null
            }
        }

        var result: EpgResult? = null
        for (action in listOf("GetEventList", "GetEpg")) {
            val attempt = queryListAction(action)
            if (attempt != null && attempt.events.isNotEmpty()) {
                result = attempt
                break
            }
        }

        var events = result?.events.orEmpty()

        // Falls nur Event-Referenzen (UUID ohne Titel/Zeiten) zurückkommen: sequentiell über GetMediaEvent auflösen
        if (events.isNotEmpty() && events.any { it.uuid.isNotBlank() && (it.title == it.uuid || it.startTimeRaw.isBlank()) }) {
            events = events.take(maxItems).map { ev ->
                if (ev.uuid.isBlank() || (ev.title != ev.uuid && ev.startTimeRaw.isNotBlank())) {
                    ev
                } else {
                    val resolved = runCatching {
                        getMediaEvent(host = host, clientId = clientId, mediaEventUuid = ev.uuid)
                    }.getOrNull()
                    if (resolved != null) {
                        ev.copy(
                            title = resolved.title.ifBlank { ev.title },
                            shortInfo = resolved.shortInfo.ifBlank { ev.shortInfo },
                            description = resolved.description.ifBlank { ev.description },
                            channelName = resolved.channelName.ifBlank { ev.channelName },
                            channelUuid = resolved.channelUuid.ifBlank { ev.channelUuid },
                            locator = resolved.locator.ifBlank { ev.locator },
                            startTimeEpochSeconds = resolved.startTimeEpochSeconds ?: ev.startTimeEpochSeconds,
                            endTimeEpochSeconds = resolved.endTimeEpochSeconds ?: ev.endTimeEpochSeconds,
                            startTimeRaw = resolved.startTimeRaw.ifBlank { ev.startTimeRaw },
                            endTimeRaw = resolved.endTimeRaw.ifBlank { ev.endTimeRaw },
                            durationSeconds = resolved.durationSeconds ?: ev.durationSeconds,
                            thumbnailUrl = resolved.thumbnailUrl ?: ev.thumbnailUrl,
                            isCurrent = resolved.isCurrent || ev.isCurrent,
                        )
                    } else {
                        ev
                    }
                }
            }
        }

        // Schneller Fallback: GetCurrentEvent + GetNextEvent für Player=0 (SL420 unterstützt nur <Player>0</Player>,
        // nicht beliebige fremde Sender-Locators; auf HDMI/AV-Eingängen überspringen, da GetCurrentEvent dort hängt).
        val isExternalRequested = isExternalInputLocator(channelLocator.orEmpty())

        if (events.isEmpty() && !isExternalRequested) {
            val activePlayback = runCatching { getCurrentPlayback(host, clientId, player = 0) }.getOrNull()
            val activeLocator = activePlayback?.locator.orEmpty()
            val isTvOnExternalInput = isExternalInputLocator(activeLocator)
            val requestingSpecificChannel = !channelUuid.isNullOrBlank() || !channelLocator.isNullOrBlank()

            // Wenn ein konkreter Sender angefragt wurde, darf Player=0 NUR verwendet werden, wenn der TV
            // tatsächlich auf genau diesem Sender steht (Vergleich über kanonische Sender-ID `ch...`!).
            val matchesRequestedChannel = !requestingSpecificChannel ||
                (!channelLocator.isNullOrBlank() && locatorsMatchSameChannel(activeLocator, channelLocator))

            if (!isTvOnExternalInput && matchesRequestedChannel) {
                val fallbackEvents = mutableListOf<EpgEventItem>()
                suspend fun fetchPlayerEvent(action: String, isCurrentFlag: Boolean) {
                    val body = buildString {
                        append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
                        append(LoeweXmlSupport.xmlElement("ClientId", clientId))
                        append(LoeweXmlSupport.xmlElement("Player", "0"))
                    }
                    val parsed = runCatching {
                        val resp = executeSoap(
                            host = host,
                            action = action,
                            bodyTemplate = body,
                            readTimeoutMsOverride = EPG_PROBE_TIMEOUT_MS,
                        )
                        parser.parseEpg(resp.body, baseHost = host).events
                    }.getOrNull()
                    parsed?.forEach { ev ->
                        // Zusätzlicher Sicherheits-Check: Falls GetCurrentEvent einen ItemLocator liefert,
                        // der zu einem ANDEREN Sender gehört als angefragt, niemals übernehmen!
                        if (requestingSpecificChannel &&
                            !channelLocator.isNullOrBlank() &&
                            ev.locator.isNotBlank() &&
                            !locatorsMatchSameChannel(ev.locator, channelLocator)
                        ) {
                            return@forEach
                        }
                        fallbackEvents.add(
                            ev.copy(
                                locator = ev.locator.ifBlank { activeLocator.ifBlank { channelLocator.orEmpty() } },
                                channelUuid = ev.channelUuid.ifBlank {
                                    if (requestingSpecificChannel) channelUuid.orEmpty() else ""
                                },
                                isCurrent = isCurrentFlag,
                            ),
                        )
                    }
                }
                fetchPlayerEvent("GetCurrentEvent", isCurrentFlag = true)
                fetchPlayerEvent("GetNextEvent", isCurrentFlag = false)
                events = fallbackEvents
            }
        }

        val finalResult = EpgResult(
            fcid = result?.fcid,
            totalResults = result?.totalResults ?: events.size,
            events = events,
        )
        if (events.isNotEmpty()) {
            epgCache[cacheKey] = CacheEntry(value = finalResult, timestampMs = clockMs())
        }
        return finalResult
    }

    suspend fun getMediaEvent(
        host: String,
        clientId: String,
        mediaEventUuid: String,
    ): EpgEventItem? {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = "ltv"))
            append("<ltv:MediaEventReference mediaEventUuid=\"")
                .append(LoeweXmlSupport.escapeXml(mediaEventUuid)).append("\"/>")
        }
        val response = executeSoap(host = host, action = "GetMediaEvent", bodyTemplate = body)
        return parser.parseEpg(response.body, baseHost = host).events.firstOrNull()
    }

    // -------------------------------------------------------------------------
    // Fernbedienung & Steuerung: InjectRCKey, InjectKeyboardKey, ZapToMedia, GetVolumes
    // -------------------------------------------------------------------------

    /**
     * Sendet eine Folge von Fernbedienungs-Events (`press`/`repeat`/`delayed`/`release`,
     * Standard-Alphabet `l2700`). Toleriert fehlende/minimale Quittungen.
     */
    suspend fun injectRCKey(
        host: String,
        clientId: String,
        events: List<RCKeyEvent>,
    ): KeyInjectionResult {
        requireClientId(clientId)
        require(events.isNotEmpty()) { "Mindestens ein RCKeyEvent ist erforderlich." }

        val sequenceXml = buildString {
            append("<InputEventSequence>")
            for (event in events) {
                append("<RCKeyEvent alphabet=\"")
                append(LoeweXmlSupport.escapeXml(event.alphabet))
                append("\" value=\"")
                append(event.value)
                append("\" mode=\"")
                append(LoeweXmlSupport.escapeXml(event.mode.wireValue))
                append("\"/>")
            }
            append("</InputEventSequence>")
        }

        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(sequenceXml)
        }
        val (fcid, response) = executeSoapWithFcid(host = host, action = "InjectRCKey", bodyTemplate = body)
        return parser.checkKeyInjectionResponse(response.body, fcid, response.statusCode)
    }

    /**
     * Komfort-Methode für einen vollständigen Tastendruck (`press` + `release`).
     */
    suspend fun sendRCKeyTap(
        host: String,
        clientId: String,
        keyCode: Int,
        alphabet: String = config.defaultRcAlphabet,
    ): KeyInjectionResult = injectRCKey(
        host = host,
        clientId = clientId,
        events = listOf(
            RCKeyEvent(value = keyCode, mode = RCKeyMode.PRESS, alphabet = alphabet),
            RCKeyEvent(value = keyCode, mode = RCKeyMode.RELEASE, alphabet = alphabet),
        ),
    )

    /**
     * Simuliert einen langen Tastendruck exakt nach Loewe Remote API Spec Kap. 9.4.1 (S. 24):
     * `press` → `repeat` → `delayed` → `release`.
     * Auf SL320/SL420 öffnet z. B. ein langer Druck auf `DR+` (`91`) direkt die Timer-Übersicht,
     * und ein langer Druck auf `0` das TV-AV-/Quellenmenü.
     */
    suspend fun sendRCKeyLongPress(
        host: String,
        clientId: String,
        keyCode: Int,
        alphabet: String = config.defaultRcAlphabet,
    ): KeyInjectionResult = injectRCKey(
        host = host,
        clientId = clientId,
        events = listOf(
            RCKeyEvent(value = keyCode, mode = RCKeyMode.PRESS, alphabet = alphabet),
            RCKeyEvent(value = keyCode, mode = RCKeyMode.REPEAT, alphabet = alphabet),
            RCKeyEvent(value = keyCode, mode = RCKeyMode.REPEAT, alphabet = alphabet),
            RCKeyEvent(value = keyCode, mode = RCKeyMode.DELAYED, alphabet = alphabet),
            RCKeyEvent(value = keyCode, mode = RCKeyMode.RELEASE, alphabet = alphabet),
        ),
    )

    /**
     * Startet eine Smart-TV-Applikation oder öffnet eine direkte URL im TV-Browser (`ZapToApplication`,
     * verifiziert gegen SL420 WSDL: `<Application>` + `<ContentURI>`).
     */
    suspend fun zapToApplication(
        host: String,
        clientId: String,
        application: String,
        contentUri: String = "",
    ): Boolean {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("Application", application.trim()))
            append(LoeweXmlSupport.xmlElement("ContentURI", contentUri.trim()))
        }
        val response = executeSoap(host = host, action = "ZapToApplication", bodyTemplate = body)
        val root = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(response.body))
        val resultCode = root?.textOf("Result")?.trim()
        return response.statusCode in 200..299 && (resultCode == null || resultCode == "0" || resultCode.equals("ok", ignoreCase = true))
    }

    // -------------------------------------------------------------------------
    // Sendertabellen- / Favoritenlisten-Editor (verifiziert gegen SL420 WSDL)
    // -------------------------------------------------------------------------

    private fun isSoapSuccessResult(response: HttpTransportResponse): Boolean {
        if (response.statusCode !in 200..299) return false
        val root = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(response.body)) ?: return false
        if (root.findFirstDescendant("Fault") != null) return false
        val resultCode = root.textOf("Result")?.trim()
        if (!resultCode.isNullOrBlank()) {
            return resultCode == "0" ||
                resultCode.equals("ok", ignoreCase = true) ||
                resultCode.equals("success", ignoreCase = true)
        }
        // SL420 liefert bei fehlenden Pflichtparametern / abgelaufener Session ein komplett leeres
        // <m:...Response/> ohne <fcid> und ohne <Result> -> niemals still als Erfolg werten!
        val echoedFcid = root.textOf("fcid")?.trim()
        return !echoedFcid.isNullOrBlank()
    }

    /**
     * Exportiert die komplette SQLite-Sendertabelle (`ExportServiceLists`, Kap. 9.7.10) als Roh-XML-Backup.
     */
    suspend fun exportServiceListsRaw(
        host: String,
        clientId: String,
    ): String? {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
        }
        val response = executeSoap(
            host = host,
            action = "ExportServiceLists",
            bodyTemplate = body,
            readTimeoutMsOverride = maxOf(config.readTimeoutMs, 15_000),
        )
        if (response.statusCode !in 200..299 || response.body.length < 500) return null
        val start = response.body.indexOf("<servicelist", ignoreCase = true)
        val end = response.body.lastIndexOf("</servicelist>", ignoreCase = true)
        return if (start >= 0 && end > start) {
            response.body.substring(start, end + "</servicelist>".length)
        } else {
            response.body
        }
    }

    /**
     * Spielt ein natives Loewe-Sendertabellen-XML-Backup per `ImportServiceLists` (Kap. 9.7.9)
     * direkt auf den TV zurück und leert anschließend die Sender-Caches.
     */
    suspend fun importServiceListsRaw(
        host: String,
        clientId: String,
        rawServiceListXml: String,
    ): Boolean {
        requireClientId(clientId)
        val trimmed = rawServiceListXml.trim()
        require(trimmed.isNotBlank()) { "Leere Sendertabellen-XML-Daten." }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append("<Data>")
            append(trimmed)
            append("</Data>")
        }
        val response = executeSoap(
            host = host,
            action = "ImportServiceLists",
            bodyTemplate = body,
            readTimeoutMsOverride = maxOf(config.readTimeoutMs, 20_000),
        )
        return isSoapSuccessResult(response).also { if (it) clearChannelCaches() }
    }

    /**
     * Ruft verfügbare virtuelle Magazin-Senderlisten ab (`GetListOfVirtualLists`, Kap. 9.7.11:
     * z. B. TV Digital, TV Direkt, Hörzu, TV Movie, TV Spielfilm).
     */
    suspend fun getListOfVirtualLists(
        host: String,
        clientId: String,
    ): List<LoeweVirtualListItem> {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = "ltv"))
            append("<ltv:QueryParameters><ltv:Range startIndex=\"0\" maxItems=\"50\"/></ltv:QueryParameters>")
        }
        val response = executeSoap(host = host, action = "GetListOfVirtualLists", bodyTemplate = body)
        return parser.parseVirtualLists(response.body)
    }

    /**
     * Legt persönliche Favoritenlisten aus virtuellen Magazin-Vorlagen an (`AddFavoriteListFromVirtual`, Kap. 9.7.12).
     */
    suspend fun addFavoriteListFromVirtual(
        host: String,
        clientId: String,
        viewNames: List<String>,
    ): Boolean {
        requireClientId(clientId)
        val cleanViews = viewNames.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        require(cleanViews.isNotEmpty()) { "Mindestens eine virtuelle Listen-ID erforderlich." }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append("<ViewNameSequence>")
            cleanViews.forEach { view ->
                append("<ViewName ViewName=\"").append(LoeweXmlSupport.escapeXml(view)).append("\"/>")
            }
            append("</ViewNameSequence>")
        }
        val response = executeSoap(host = host, action = "AddFavoriteListFromVirtual", bodyTemplate = body)
        return isSoapSuccessResult(response).also { if (it) clearChannelListCachesOnly() }
    }

    /**
     * Exportiert die komplette SQLite-Sendertabelle (`ExportServiceLists`) in einem einzigen
     * schnellen SOAP-Aufruf (~300 ms) und liefert alle Sender der gewünschten Empfangs- oder
     * Favoritenliste inkl. echten Namen, Programmplätzen und gültigen `channel://`-Locators.
     */
    suspend fun exportServiceListChannels(
        host: String,
        clientId: String,
        targetListViewId: String? = null,
    ): Pair<String, List<ChannelItem>>? {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
        }
        val response = executeSoap(
            host = host,
            action = "ExportServiceLists",
            bodyTemplate = body,
            readTimeoutMsOverride = maxOf(config.readTimeoutMs, 15_000),
        )
        if (response.statusCode !in 200..299 || response.body.length < 500) return null
        return parseExportServiceListsXml(response.body, targetListViewId)
    }

    /** Legt eine neue Favoritenliste direkt am Loewe TV an (`AddFavoriteList`). */
    suspend fun addFavoriteList(
        host: String,
        clientId: String,
        name: String,
        additionalAttributes: String = "",
    ): Boolean {
        requireClientId(clientId)
        val cleanName = name.trim()
        require(cleanName.isNotBlank()) { "Listenname darf nicht leer sein." }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("Name", cleanName))
            append(LoeweXmlSupport.xmlElement("AdditionalAttributes", additionalAttributes))
        }
        val response = executeSoap(host = host, action = "AddFavoriteList", bodyTemplate = body)
        return isSoapSuccessResult(response).also { if (it) clearChannelListCachesOnly() }
    }

    /** Benennt eine bestehende Favoritenliste am Loewe TV um (`RenameFavoriteList`). */
    suspend fun renameFavoriteList(
        host: String,
        clientId: String,
        listViewName: String,
        newName: String,
    ): Boolean {
        requireClientId(clientId)
        val cleanView = listViewName.trim()
        val cleanNew = newName.trim()
        require(cleanView.isNotBlank() && cleanNew.isNotBlank()) { "ViewName und neuer Name erforderlich." }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("ListViewName", cleanView))
            append(LoeweXmlSupport.xmlElement("NewName", cleanNew))
        }
        val response = executeSoap(host = host, action = "RenameFavoriteList", bodyTemplate = body)
        return isSoapSuccessResult(response).also { if (it) clearChannelListCachesOnly() }
    }

    /** Löscht eine komplette Favoritenliste am Loewe TV (`RemoveFavoriteList`). */
    suspend fun removeFavoriteList(
        host: String,
        clientId: String,
        viewName: String,
    ): Boolean {
        requireClientId(clientId)
        val cleanView = viewName.trim()
        require(cleanView.isNotBlank()) { "ViewName darf nicht leer sein." }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("ViewName", cleanView))
        }
        val response = executeSoap(host = host, action = "RemoveFavoriteList", bodyTemplate = body)
        return isSoapSuccessResult(response).also { if (it) clearChannelListCachesOnly() }
    }

    /** Fügt einen oder mehrere Sender per Locator in eine Favoritenliste ein (`AddServicesFavoriteList`). */
    suspend fun addServicesToFavoriteList(
        host: String,
        clientId: String,
        viewName: String,
        locators: List<String>,
    ): Boolean {
        requireClientId(clientId)
        val cleanView = viewName.trim()
        val cleanLocators = locators.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        require(cleanView.isNotBlank() && cleanLocators.isNotEmpty()) { "ViewName und mindestens ein Locator erforderlich." }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("ViewName", cleanView))
            append("<LocatorSequence>")
            cleanLocators.forEach { loc ->
                append("<Locator Locator=\"")
                append(LoeweXmlSupport.escapeXml(loc))
                append("\"/>")
            }
            append("</LocatorSequence>")
        }
        val response = executeSoap(host = host, action = "AddServicesFavoriteList", bodyTemplate = body)
        return isSoapSuccessResult(response).also { if (it) clearChannelListCachesOnly() }
    }

    /** Verschiebt Sender (Programmplatzbereich `[numBegin..numEnd]`) an `numNewPosition` (`MoveServicesFavoriteList`). */
    suspend fun moveServicesInFavoriteList(
        host: String,
        clientId: String,
        viewName: String,
        numBegin: Int,
        numEnd: Int,
        numNewPosition: Int,
    ): Boolean {
        requireClientId(clientId)
        val cleanView = viewName.trim()
        require(cleanView.isNotBlank() && numBegin >= 1 && numEnd >= numBegin && numNewPosition >= 1) {
            "Ungültige Positionsangaben für MoveServicesFavoriteList."
        }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("ViewName", cleanView))
            append(LoeweXmlSupport.xmlElement("NumBegin", numBegin.toString()))
            append(LoeweXmlSupport.xmlElement("NumEnd", numEnd.toString()))
            append(LoeweXmlSupport.xmlElement("NumNewPosition", numNewPosition.toString()))
        }
        val response = executeSoap(host = host, action = "MoveServicesFavoriteList", bodyTemplate = body)
        return isSoapSuccessResult(response).also { if (it) clearChannelListCachesOnly() }
    }

    /** Entfernt Sender (Programmplatzbereich `[numBegin..numEnd]`) aus einer Favoritenliste (`RemoveServicesFavoriteList`). */
    suspend fun removeServicesFromFavoriteList(
        host: String,
        clientId: String,
        viewName: String,
        numBegin: Int,
        numEnd: Int,
    ): Boolean {
        requireClientId(clientId)
        val cleanView = viewName.trim()
        require(cleanView.isNotBlank() && numBegin >= 1 && numEnd >= numBegin) {
            "Ungültige Positionsangaben für RemoveServicesFavoriteList."
        }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("ViewName", cleanView))
            append(LoeweXmlSupport.xmlElement("NumBegin", numBegin.toString()))
            append(LoeweXmlSupport.xmlElement("NumEnd", numEnd.toString()))
        }
        val response = executeSoap(host = host, action = "RemoveServicesFavoriteList", bodyTemplate = body)
        return isSoapSuccessResult(response).also { if (it) clearChannelListCachesOnly() }
    }

    /**
     * Sendet Tastatureingaben (`InjectKeyboardKey`) exakt nach Loewe Remote API Spec Kap. 9.4.2 (S. 26–27):
     * - Normale Zeichen als Unicode-Codepoint mit Pflicht-Attribut `modifiers=""` (`press` + `release`).
     * - Sondertasten (Backspace, Enter, Esc, Tab, Entf) mit `modifiers="scancode"` (Linux-evdev-Scancode).
     */
    suspend fun injectKeyboardKey(
        host: String,
        clientId: String,
        keyValue: String,
        keyCode: Int? = null,
        mode: RCKeyMode = RCKeyMode.PRESS,
        useScancode: Boolean = false,
    ): KeyInjectionResult {
        requireClientId(clientId)
        val sequenceXml = buildString {
            append("<InputEventSequence>")
            if (keyCode != null) {
                val (resolvedValue, resolvedModifiers) = resolveSpecialKeyboardCode(keyCode, useScancode)
                append("<KeyboardKeyEvent mode=\"")
                append(LoeweXmlSupport.escapeXml(mode.wireValue))
                append("\" modifiers=\"")
                append(resolvedModifiers)
                append("\" value=\"")
                append(resolvedValue)
                append("\"/>")
                if (mode == RCKeyMode.PRESS) {
                    append("<KeyboardKeyEvent mode=\"release\" modifiers=\"")
                    append(resolvedModifiers)
                    append("\" value=\"")
                    append(resolvedValue)
                    append("\"/>")
                }
            } else {
                val codePoints = keyValue.codePoints().toArray()
                for (cp in codePoints) {
                    val (resolvedValue, resolvedModifiers) = when (cp) {
                        8 -> LoeweKeyboardScancodes.BACKSPACE to "scancode"
                        9 -> LoeweKeyboardScancodes.TAB to "scancode"
                        10, 13 -> LoeweKeyboardScancodes.ENTER to "scancode"
                        27 -> LoeweKeyboardScancodes.ESCAPE to "scancode"
                        127 -> LoeweKeyboardScancodes.DELETE to "scancode"
                        else -> cp to ""
                    }
                    append("<KeyboardKeyEvent mode=\"press\" modifiers=\"")
                    append(resolvedModifiers)
                    append("\" value=\"")
                    append(resolvedValue)
                    append("\"/>")
                    append("<KeyboardKeyEvent mode=\"release\" modifiers=\"")
                    append(resolvedModifiers)
                    append("\" value=\"")
                    append(resolvedValue)
                    append("\"/>")
                }
            }
            append("</InputEventSequence>")
        }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(sequenceXml)
        }
        val (fcid, response) = executeSoapWithFcid(host = host, action = "InjectKeyboardKey", bodyTemplate = body)
        return parser.checkKeyInjectionResponse(response.body, fcid, response.statusCode)
    }

    private fun resolveSpecialKeyboardCode(keyCode: Int, explicitScancode: Boolean): Pair<Int, String> {
        if (explicitScancode) return keyCode to "scancode"
        return when (keyCode) {
            8 -> LoeweKeyboardScancodes.BACKSPACE to "scancode"
            9 -> LoeweKeyboardScancodes.TAB to "scancode"
            10, 13 -> LoeweKeyboardScancodes.ENTER to "scancode"
            27 -> LoeweKeyboardScancodes.ESCAPE to "scancode"
            127 -> LoeweKeyboardScancodes.DELETE to "scancode"
            else -> keyCode to ""
        }
    }

    /**
     * Schaltet direkt auf eine Media-Quelle / einen Sender (`Locator`).
     */
    suspend fun zapToMedia(
        host: String,
        clientId: String,
        locator: String,
        player: Int = 0,
    ): ZapToMediaResult {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("Player", player.toString()))
            append(LoeweXmlSupport.xmlElement("Locator", locator))
        }
        val response = executeSoap(host = host, action = "ZapToMedia", bodyTemplate = body)
        return parser.parseZapToMedia(response.body)
    }

    /**
     * Liest aktuelle Lautstärke- und Mute-Werte.
     * Nutzt `GetVolumes` und fällt auf SL320/SL420 automatisch auf `GetVolume` (Singular)
     * + `GetMute` zurück, falls `GetVolumes` keinen Lautstärkewert liefert.
     */
    suspend fun getVolumes(
        host: String,
        clientId: String,
    ): VolumesResult {
        requireClientId(clientId)
        val cleanHost = host.trim()
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
        }
        val pluralResult = if (cleanHost !in hostsWithoutPluralAudioVolumes) {
            runCatching {
                val response = executeSoap(host = host, action = "GetVolumes", bodyTemplate = body)
                parser.parseVolumes(response.body)
            }.getOrNull()
        } else {
            null
        }

        if (pluralResult?.masterVolume != null) {
            return if (pluralResult.isMuted == null) {
                val muteVal = runCatching { getMute(host, clientId) }.getOrNull()
                pluralResult.copy(isMuted = muteVal)
            } else {
                pluralResult
            }
        }

        // SL320/SL420 nutzen GetVolume (Singular) + GetMute (GetVolumes ist dort die Storage-API und antwortet leer)
        if (cleanHost.isNotBlank()) {
            hostsWithoutPluralAudioVolumes.add(cleanHost)
        }
        val singular = runCatching {
            val response = executeSoap(host = host, action = "GetVolume", bodyTemplate = body)
            parser.parseVolumes(response.body)
        }.getOrNull()

        val muteVal = runCatching { getMute(host, clientId) }.getOrNull()
        if (singular != null) {
            return singular.copy(isMuted = singular.isMuted ?: muteVal)
        }
        return pluralResult?.copy(isMuted = pluralResult.isMuted ?: muteVal)
            ?: VolumesResult(isMuted = muteVal)
    }

    suspend fun getMute(
        host: String,
        clientId: String,
    ): Boolean? {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
        }
        val response = executeSoap(host = host, action = "GetMute", bodyTemplate = body)
        return parser.parseMute(response.body)
    }

    suspend fun setMute(
        host: String,
        clientId: String,
        muted: Boolean,
    ): Boolean? {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("Value", if (muted) "1" else "0"))
        }
        val response = executeSoap(host = host, action = "SetMute", bodyTemplate = body)
        return parser.parseMute(response.body) ?: muted
    }

    /**
     * Setzt die TV-Lautstärke direkt über `SetVolume` (Skalierung 0..100 -> 0..1000000 wie bei `GetVolume`).
     */
    suspend fun setVolume(
        host: String,
        clientId: String,
        volume0to100: Int,
    ): Int {
        requireClientId(clientId)
        val clamped = volume0to100.coerceIn(0, 100)
        val scaled = clamped * 10_000
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("Value", scaled.toString()))
        }
        val response = executeSoap(host = host, action = "SetVolume", bodyTemplate = body)
        return parser.parseVolumes(response.body).masterVolume ?: clamped
    }

    // -------------------------------------------------------------------------
    // Listen & Archiv mit Paging (StartIndex/MaxItems/SequenceNumber) & Hash-Caching
    // -------------------------------------------------------------------------

    /**
     * Ruft alle verfügbaren Senderlisten (TV, Radio, Favoriten) inkl. `ChannelListView`-UUID ab.
     */
    suspend fun getListOfChannelLists(
        host: String,
        clientId: String,
        forceRefresh: Boolean = false,
    ): ListOfChannelListsResult {
        requireClientId(clientId)
        val cacheKey = host.trim()
        if (!forceRefresh) {
            channelListsMetaCache[cacheKey]?.takeIf { isCacheFresh(it.timestampMs) }?.let {
                return it.value.copy(fromCache = true)
            }
        }

        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = "ltv"))
            append("<ltv:QueryParameters>")
            append("<ltv:Range startIndex=\"0\" maxItems=\"100\"/>")
            append("<ltv:OrderField field=\"userChannelNumber\" type=\"ascending\"/>")
            append("</ltv:QueryParameters>")
        }
        val response = executeSoap(host = host, action = "GetListOfChannelLists", bodyTemplate = body)
        val parsed = parser.parseListOfChannelLists(response.body)
        channelListsMetaCache[cacheKey] = CacheEntry(value = parsed, timestampMs = clockMs())
        return parsed
    }

    /**
     * Ruft eine Seite der Senderliste ab (`GetChannelList`).
     * Verwendet den `ltv:`-Namespace-Präfix auf `ChannelListView` & `QueryParameters`
     * (wie auf SL320/SL420-Firmwares erwartet) und probiert bei leerer Antwort Fallbacks.
     */
    suspend fun getChannelList(
        host: String,
        clientId: String,
        channelListView: String = "",
        startIndex: Int = 0,
        maxItems: Int = 50,
        sequenceNumber: Long? = null,
        expectedHash: String? = null,
        forceRefresh: Boolean = false,
    ): ChannelListResult {
        requireClientId(clientId)
        val resolvedView = if (channelListView.isBlank() || channelListView.equals("default", ignoreCase = true)) {
            val lists = runCatching { getListOfChannelLists(host, clientId, forceRefresh) }.getOrNull()?.lists.orEmpty()
            val preferred = lists.firstOrNull { it.view.startsWith("favlist", ignoreCase = true) }
                ?: lists.firstOrNull { it.mediaType.equals("tv", ignoreCase = true) }
                ?: lists.firstOrNull { it.name.contains("tv", ignoreCase = true) || it.name.contains("persönlich", ignoreCase = true) }
                ?: lists.firstOrNull()
            preferred?.effectiveViewId?.ifBlank { "favlist0" } ?: "favlist0"
        } else {
            channelListView
        }

        val cacheKey = "${host.trim()}|$resolvedView|$startIndex|$maxItems"
        if (!forceRefresh) {
            channelListCache[cacheKey]?.let { cached ->
                val hashMatches = expectedHash == null || (cached.hash != null && cached.hash == expectedHash)
                if (hashMatches && isCacheFresh(cached.timestampMs)) {
                    return cached.value.copy(fromCache = true)
                }
            }
        }

        suspend fun fetchChannelListPage(viewId: String, includeOrderField: Boolean, qualified: Boolean): ChannelListResult {
            val pfx = if (qualified) "ltv" else null
            val openQp = if (qualified) "<ltv:QueryParameters>" else "<QueryParameters>"
            val closeQp = if (qualified) "</ltv:QueryParameters>" else "</QueryParameters>"
            val rangeTag = if (qualified) "ltv:Range" else "Range"
            val orderTag = if (qualified) "ltv:OrderField" else "OrderField"

            val body = buildString {
                append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = pfx))
                append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = pfx))
                append(LoeweXmlSupport.xmlElement("ChannelListView", viewId, prefix = pfx))
                append(openQp)
                append('<').append(rangeTag).append(" startIndex=\"").append(startIndex)
                    .append("\" maxItems=\"").append(maxItems).append("\"/>")
                if (includeOrderField) {
                    append('<').append(orderTag).append(" field=\"userChannelNumber\" type=\"ascending\"/>")
                }
                if (sequenceNumber != null) {
                    append(LoeweXmlSupport.xmlElement("SequenceNumber", sequenceNumber.toString(), prefix = pfx))
                }
                append(closeQp)
            }
            val response = executeSoap(host = host, action = "GetChannelList", bodyTemplate = body)
            return parser.parseChannelList(response.body, baseHost = host).copy(channelListView = viewId)
        }

        var parsed = fetchChannelListPage(resolvedView, includeOrderField = true, qualified = true)
        if (parsed.items.isEmpty()) {
            val withoutOrder = runCatching {
                fetchChannelListPage(resolvedView, includeOrderField = false, qualified = true)
            }.getOrNull()
            if (withoutOrder != null && withoutOrder.items.isNotEmpty()) {
                parsed = withoutOrder
            }
        }
        if (parsed.items.isEmpty()) {
            val unqualified = runCatching {
                fetchChannelListPage(resolvedView, includeOrderField = false, qualified = false)
            }.getOrNull()
            if (unqualified != null && unqualified.items.isNotEmpty()) {
                parsed = unqualified
            }
        }
        channelListCache[cacheKey] = CacheEntry(
            value = parsed,
            timestampMs = clockMs(),
            hash = parsed.hash ?: expectedHash,
            sequenceNumber = parsed.sequenceNumber,
        )
        return parsed
    }

    /**
     * Ruft Aufnahmen aus dem DR+-Archiv seitenweise ab (`GetDRPlusArchive`), optional für
     * einen konkreten Unterordner (`ancestorUuid`).
     */
    suspend fun getDRPlusArchive(
        host: String,
        clientId: String,
        startIndex: Int = 0,
        maxItems: Int = 50,
        sequenceNumber: Long? = null,
        expectedHash: String? = null,
        ancestorUuid: String? = null,
        volumeId: String? = null,
        forceRefresh: Boolean = false,
    ): DRPlusArchiveResult {
        requireClientId(clientId)
        val cacheKey = "${host.trim()}|${volumeId.orEmpty()}|${ancestorUuid.orEmpty()}|$startIndex|$maxItems"
        if (!forceRefresh) {
            drPlusCache[cacheKey]?.let { cached ->
                val hashMatches = expectedHash == null || (cached.hash != null && cached.hash == expectedHash)
                if (hashMatches && isCacheFresh(cached.timestampMs)) {
                    return cached.value.copy(fromCache = true)
                }
            }
        }

        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            if (!volumeId.isNullOrBlank()) {
                append(LoeweXmlSupport.xmlElement("VolumeId", volumeId))
            }
            if (!ancestorUuid.isNullOrBlank()) {
                append(LoeweXmlSupport.xmlElement("AncestorUuid", ancestorUuid))
            }
            append("<QueryParameters>")
            append("<Range startIndex=\"").append(startIndex).append("\" maxItems=\"").append(maxItems).append("\"/>")
            if (sequenceNumber != null) {
                append(LoeweXmlSupport.xmlElement("SequenceNumber", sequenceNumber.toString()))
            }
            append("</QueryParameters>")
        }
        val response = executeSoap(host = host, action = "GetDRPlusArchive", bodyTemplate = body)
        val parsed = parser.parseDRPlusArchive(response.body, baseHost = host)
        drPlusCache[cacheKey] = CacheEntry(
            value = parsed,
            timestampMs = clockMs(),
            hash = parsed.hash ?: expectedHash,
            sequenceNumber = parsed.sequenceNumber,
        )
        return parsed
    }

    /**
     * Lädt das vollständige DR+-Archiv über alle Seiten (`totalResults`) inkl. Unterordnern
     * (sowohl flache `<m:Folder>`-Pfade als auch rekursive Ordner-Container `object.container.*`).
     */
    suspend fun getFullDRPlusArchive(
        host: String,
        clientId: String,
        maxTotal: Int = 300,
        forceRefresh: Boolean = false,
    ): DRPlusArchiveResult {
        val collected = mutableListOf<DRPlusItem>()
        val visitedFolders = mutableSetOf<String>()
        var latestSeq: Long? = null
        var latestHash: String? = null
        var rootTotal: Int? = null
        var anyFresh = false

        suspend fun loadContainer(ancestorUuid: String?, folderPrefix: String, depth: Int) {
            if (depth > 3 || collected.size >= maxTotal) return
            val visitKey = ancestorUuid ?: "__root__"
            if (!visitedFolders.add(visitKey)) return

            var cursor = 0
            val pageSize = 50
            var containerTotal: Int? = null
            while (collected.size < maxTotal) {
                val page = getDRPlusArchive(
                    host = host,
                    clientId = clientId,
                    startIndex = cursor,
                    maxItems = pageSize,
                    ancestorUuid = ancestorUuid,
                    forceRefresh = forceRefresh,
                )
                if (ancestorUuid == null) {
                    if (page.totalResults != null) rootTotal = page.totalResults
                    if (page.sequenceNumber != null) latestSeq = page.sequenceNumber
                    if (page.hash != null) latestHash = page.hash
                }
                if (page.totalResults != null) containerTotal = page.totalResults
                if (!page.fromCache) anyFresh = true
                if (page.items.isEmpty()) break

                val subFoldersToWalk = mutableListOf<Pair<String, String>>()
                for (rawItem in page.items) {
                    if (rawItem.isFolder && rawItem.uuid.isNotBlank()) {
                        val subName = rawItem.caption.ifBlank { rawItem.folder }.ifBlank { "Ordner" }
                        val nextPath = if (folderPrefix.isBlank()) subName else "$folderPrefix / $subName"
                        subFoldersToWalk.add(rawItem.uuid to nextPath)
                    } else {
                        val effectiveFolder = when {
                            rawItem.folder.isNotBlank() && folderPrefix.isNotBlank() && !rawItem.folder.startsWith(folderPrefix) ->
                                "$folderPrefix / ${rawItem.folder}"
                            rawItem.folder.isNotBlank() -> rawItem.folder
                            else -> folderPrefix
                        }
                        val item = rawItem.copy(folder = effectiveFolder)
                        val exists = collected.any { existing ->
                            (item.uuid.isNotBlank() && existing.uuid == item.uuid) ||
                                (item.locator.isNotBlank() && existing.locator == item.locator)
                        }
                        if (!exists) collected.add(item)
                    }
                }

                for ((folderUuid, path) in subFoldersToWalk) {
                    runCatching { loadContainer(folderUuid, path, depth + 1) }
                }

                cursor += page.items.size
                if (containerTotal != null && cursor >= containerTotal) break
                if (page.items.size < pageSize) break
            }
        }

        loadContainer(ancestorUuid = null, folderPrefix = "", depth = 0)
        return DRPlusArchiveResult(
            sequenceNumber = latestSeq,
            totalResults = maxOf(rootTotal ?: collected.size, collected.size),
            hash = latestHash,
            items = collected,
            fromCache = !anyFresh,
        )
    }

    /**
     * Ruft geplante Aufnahmen ab (`GetTimerList`).
     */
    suspend fun getTimerList(
        host: String,
        clientId: String,
        startIndex: Int = 0,
        maxItems: Int = 50,
        sequenceNumber: Long? = null,
        expectedHash: String? = null,
        forceRefresh: Boolean = false,
    ): TimerListResult {
        requireClientId(clientId)
        val cacheKey = "${host.trim()}|$startIndex|$maxItems"
        if (!forceRefresh) {
            timerListCache[cacheKey]?.let { cached ->
                val hashMatches = expectedHash == null || (cached.hash != null && cached.hash == expectedHash)
                if (hashMatches && isCacheFresh(cached.timestampMs)) {
                    return cached.value.copy(fromCache = true)
                }
            }
        }

        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = "ltv"))
            append("<ltv:QueryParameters>")
            append("<ltv:Range startIndex=\"").append(startIndex).append("\" maxItems=\"").append(maxItems).append("\"/>")
            if (sequenceNumber != null) {
                append(LoeweXmlSupport.xmlElement("SequenceNumber", sequenceNumber.toString(), prefix = "ltv"))
            }
            append("</ltv:QueryParameters>")
        }
        val response = executeSoap(host = host, action = "GetTimerList", bodyTemplate = body)
        val parsed = parser.parseTimerList(response.body)
        timerListCache[cacheKey] = CacheEntry(
            value = parsed,
            timestampMs = clockMs(),
            hash = parsed.hash ?: expectedHash,
            sequenceNumber = parsed.sequenceNumber,
        )
        return parsed
    }

    /**
     * Liest das vollständige 7-Tage-EPG eines Senders direkt aus der internen SL320/SL420-EPG-Datenbank
     * (`CreateIterator` über Tabelle `de.loewe.sl2.epg`, Remote API Kap. 9.22.1).
     * Extrahiert das DVB-Triplet `(onid, tsid, sid)` aus der `mediaItemUuid` (`chl0:00-...`).
     */
    suspend fun getChannelGuideFromTvDb(
        host: String,
        clientId: String,
        channel: ChannelItem,
        maxItems: Int = 35,
        windowHours: Int = 24,
        forceRefresh: Boolean = false,
    ): EpgResult {
        requireClientId(clientId)
        val triplet = parseDvbTriplet(channel.uuid) ?: return EpgResult()
        val (onid, tsid, sid) = triplet
        val safeWindowHours = windowHours.coerceIn(6, 72)
        val cacheKey = "${host.trim()}|db|$onid|$tsid|$sid|${safeWindowHours}h"
        if (!forceRefresh) {
            epgCache[cacheKey]?.takeIf { clockMs() - it.timestampMs <= TV_GUIDE_CACHE_TTL_MS }?.let {
                return it.value.copy(fromCache = true)
            }
        }

        val nowSec = clockMs() / 1000L
        val seekThreshold = nowSec - 1_800L
        val maxStartSec = nowSec + safeWindowHours.toLong() * 3_600L

        fun selection(field: Int, condition: Int, value: Long): String =
            "<ltv:Selection><ltv:Field>$field</ltv:Field><ltv:Condition>$condition</ltv:Condition><ltv:Value>$value</ltv:Value></ltv:Selection>"

        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = "ltv"))
            append("<ltv:TableName>de.loewe.sl2.epg</ltv:TableName>")
            append("<ltv:Type>0</ltv:Type>")
            append("<ltv:Selections>")
            append(selection(2002, 1, onid.toLong()))
            append(selection(2000, 1, sid.toLong()))
            append(selection(2001, 1, tsid.toLong()))
            append("</ltv:Selections>")
            append("<ltv:Fields>")
            append("<ltv:Field>2003</ltv:Field>")
            append("<ltv:Field>2004</ltv:Field>")
            append("<ltv:Field>2005</ltv:Field>")
            append("<ltv:Field>2007</ltv:Field>")
            append("<ltv:Field>2008</ltv:Field>")
            append("</ltv:Fields>")
            append("<ltv:Orders><ltv:Order><ltv:Field>2007</ltv:Field><ltv:Direction>1</ltv:Direction></ltv:Order></ltv:Orders>")
            append("<ltv:NotifyUpdate>NO</ltv:NotifyUpdate>")
            append("<ltv:QueryParameters><ltv:Range startIndex=\"0\" maxItems=\"").append(maxItems).append("\"/></ltv:QueryParameters>")
            append("<ltv:SeekToContentParameters>")
            append("<ltv:Selections>").append(selection(2008, 5, seekThreshold)).append("</ltv:Selections>")
            append("<ltv:Which>0</ltv:Which><ltv:Offset>0</ltv:Offset><ltv:WindowSize>0</ltv:WindowSize>")
            append("</ltv:SeekToContentParameters>")
        }

        val response = executeSoap(
            host = host,
            action = "CreateIterator",
            bodyTemplate = body,
            readTimeoutMsOverride = 8_000,
        )
        val parsed = parser.parseEpgIteratorRows(
            rawXml = response.body,
            channelName = channel.caption.ifBlank { channel.uuid },
            channelUuid = channel.uuid,
            locator = channel.locator,
            nowEpochSec = nowSec,
        )
        val filtered = parsed.copy(
            events = parsed.events.filter { ev ->
                val endOk = (ev.endTimeEpochSeconds ?: Long.MAX_VALUE) > nowSec - 300L
                val startOk = (ev.startTimeEpochSeconds ?: nowSec) <= maxStartSec
                endOk && startOk
            },
        )
        if (filtered.events.isNotEmpty()) {
            epgCache[cacheKey] = CacheEntry(value = filtered, timestampMs = clockMs())
        }
        return filtered
    }

    /**
     * Programmiert einen neuen Aufnahme-Timer (`ProgramTimer`) im verifizierten SL320/SL420-Format:
     * `<Device>PVR</Device>`, `<RecordingType>default</RecordingType>`, `<Locator>`, `<Timer starttime duration repeatDays/>`.
     * Invalidiert anschließend den lokalen Timer-Cache.
     */
    suspend fun programTimer(
        host: String,
        clientId: String,
        request: ProgramTimerRequest,
    ): ProgramTimerResult {
        requireClientId(clientId)
        val durationSec = (request.endTimeEpochSeconds - request.startTimeEpochSeconds).coerceAtLeast(60L)
        val recType = request.recordingType.ifBlank { "default" }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("Device", "PVR", prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("RecordingType", recType, prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("Locator", request.locator, prefix = "ltv"))
            append("<ltv:Timer starttime=\"").append(request.startTimeEpochSeconds)
                .append("\" duration=\"").append(durationSec)
                .append("\" repeatDays=\"").append(request.repeatDays).append("\"/>")
        }
        val response = executeSoap(host = host, action = "ProgramTimer", bodyTemplate = body)
        timerListCache.clear()
        return parser.parseProgramTimer(response.body)
    }

    // -------------------------------------------------------------------------
    // Settings (Kap. 9.19), Volumes (9.20), OSD (9.17), Features (9.18), ParentalLock (9.21)
    // -------------------------------------------------------------------------

    suspend fun getSettings(
        host: String,
        clientId: String,
        settingIds: List<String> = emptyList(),
    ): SettingsResult {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            if (settingIds.isNotEmpty()) {
                append("<Settings>")
                for (id in settingIds) {
                    append("<Setting id=\"").append(LoeweXmlSupport.escapeXml(id)).append("\"/>")
                }
                append("</Settings>")
            }
        }
        val response = executeSoap(host = host, action = "GetSettings", bodyTemplate = body)
        return parser.parseSettings(response.body)
    }

    /**
     * Ändert eine TV-Systemeinstellung exakt nach Remote API Spec Kap. 9.19 (S. 63):
     * z. B. `WolEnable`, `WolInteractive`, `MultiroomActive`, `StreamingShareServer`,
     * `RendererState`, `TvServiceAudioIndex`, `TvServiceSubtitleIndex`.
     */
    suspend fun setSetting(
        host: String,
        clientId: String,
        name: String,
        value: String,
    ): Boolean {
        requireClientId(clientId)
        val cleanName = name.trim()
        require(cleanName.isNotBlank()) { "Einstellungsname darf nicht leer sein." }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("Name", cleanName, prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("Value", value, prefix = "ltv"))
        }
        val response = executeSoap(host = host, action = "SetSetting", bodyTemplate = body)
        return isSoapSuccessResult(response)
    }

    /**
     * Fragt dem TV bekannte Speicher-/DR+-Volumes ab (`GetVolumes`, Kap. 9.20, S. 64–65).
     * `hasPurpose = 0x200` (512) liefert gezielt DR+-Archiv-Volumes, `0` liefert alle Volumes.
     */
    suspend fun getStorageVolumes(
        host: String,
        clientId: String,
        hasPurpose: Int = 0x200,
    ): List<LoeweStorageVolume> {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = "ltv"))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = "ltv"))
            append("<ltv:QueryParameters><ltv:Range startIndex=\"0\" maxItems=\"100\"/></ltv:QueryParameters>")
            append("<ltv:AdditionalParameters><ltv:Properties hasPurpose=\"").append(hasPurpose).append("\"/></ltv:AdditionalParameters>")
        }
        val response = executeSoap(host = host, action = "GetVolumes", bodyTemplate = body)
        return parser.parseStorageVolumes(response.body)
    }

    /**
     * Zeigt eine benutzerdefinierte OSD-Nachricht auf dem Loewe TV-Bildschirm an (`SetActionField`, Kap. 9.17.1).
     */
    suspend fun setActionField(
        host: String,
        clientId: String,
        inputText: String,
        isTimeout: Boolean = true,
        selectors: List<String> = listOf("OK", "Escape"),
    ): LoeweOsdMessageResult {
        requireClientId(clientId)
        val cleanText = inputText.trim()
        require(cleanText.isNotBlank()) { "Nachrichtentext darf nicht leer sein." }
        val effectiveSelectors = selectors.map { it.trim() }.filter { it.isNotBlank() }.ifEmpty { listOf("OK", "Escape") }
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("InputText", cleanText))
            append(LoeweXmlSupport.xmlElement("IsTimeout", if (isTimeout) "1" else "0"))
            append("<Selectors>")
            effectiveSelectors.forEach { sel ->
                append(LoeweXmlSupport.xmlElement("Selector", sel))
            }
            append("</Selectors>")
        }
        val response = executeSoap(host = host, action = "SetActionField", bodyTemplate = body)
        return parser.parseSetActionField(response.body)
    }

    /**
     * Fragt den Bestätigungsstatus einer zuvor gesendeten OSD-Nachricht ab (`GetActionField`, Kap. 9.17.2).
     */
    suspend fun getActionField(
        host: String,
        clientId: String,
        requestId: String,
    ): LoeweOsdStatusResult {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("RequestId", requestId.trim()))
        }
        val response = executeSoap(host = host, action = "GetActionField", bodyTemplate = body)
        return parser.parseGetActionField(response.body)
    }

    /**
     * Fragt den Freischaltstatus eines Loewe Feature-Upgrades ab (`GetFeature`, Kap. 9.18).
     */
    suspend fun getFeature(
        host: String,
        clientId: String,
        featureName: String,
    ): LoeweFeatureStatus {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("Name", featureName.trim()))
        }
        val response = executeSoap(host = host, action = "GetFeature", bodyTemplate = body)
        return parser.parseFeatureStatus(response.body, featureName.trim())
    }

    /**
     * Fragt die wichtigsten bekannten Loewe Feature-Upgrades sequentiell ab (`GetFeature`).
     */
    suspend fun getKnownFeatures(
        host: String,
        clientId: String,
    ): List<LoeweFeatureStatus> {
        val featureNames = listOf(
            "remote-recording",
            "dual-recording",
            "BluetoothBase",
            "Multiroom-Syncplayback",
            "Multiroom-RemoteServicelists",
            "StationListMgmtForApps",
            "EpgKeywordSearch",
            "DrNetworkStorage",
            "ScreenCast",
            "FullCharacterKeyboard",
        )
        return featureNames.mapNotNull { name ->
            runCatching { getFeature(host, clientId, name) }.getOrNull()
        }
    }

    /**
     * Liest den aktuellen Kindersicherungs-Status aus (`GetParentalLock`, Kap. 9.21.2).
     */
    suspend fun getParentalLock(
        host: String,
        clientId: String,
    ): LoeweParentalLockStatus {
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
        }
        val response = executeSoap(host = host, action = "GetParentalLock", bodyTemplate = body)
        return parser.parseParentalLock(response.body)
    }

    /**
     * Versucht einen Aufnahme-Timer direkt per IP über seine Timer-ID (`EntryUuid`) zu löschen.
     * Probiert nacheinander die bekannten SOAP-Varianten (`DeleteTimer` mit `EntryUuid` / `TimerUuid`
     * sowie `RemoveTimer` mit `EntryUuid`), sodass unterstützte Firmware-Versionen den Timer direkt
     * entfernen können, während SL420-Firmwares ohne SOAP-Delete-Methode einen klaren Fault melden.
     */
    suspend fun deleteTimerById(
        host: String,
        clientId: String,
        timerUuid: String,
    ): ExperimentalTimerMutationResult {
        requireClientId(clientId)
        val cleanId = timerUuid.trim()
        require(cleanId.isNotBlank()) { "Timer-ID (EntryUuid) darf nicht leer sein." }

        val attempts: List<Pair<String, String>> = listOf(
            "DeleteTimer" to "EntryUuid",
            "DeleteTimer" to "TimerUuid",
            "RemoveTimer" to "EntryUuid",
        )
        var lastError: Throwable? = null
        for ((actionName, idTag) in attempts) {
            val body = buildString {
                append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder(), prefix = "ltv"))
                append(LoeweXmlSupport.xmlElement("ClientId", clientId, prefix = "ltv"))
                append(LoeweXmlSupport.xmlElement(idTag, cleanId, prefix = "ltv"))
            }
            try {
                val response = executeSoap(
                    host = host,
                    action = actionName,
                    bodyTemplate = body,
                    readTimeoutMsOverride = 4_000,
                )
                val parsed = parser.parseExperimentalTimerMutation(response.body, actionName)
                timerListCache.clear()
                return parsed
            } catch (e: LoeweSoapFaultException) {
                lastError = e
                // Weiter zur nächsten Variante nur bei unbekannter Aktion / fehlendem Parameter
            } catch (e: Exception) {
                lastError = e
                break
            }
        }
        throw (lastError ?: LoeweNetworkException("Timer-Löschung über IP fehlgeschlagen."))
    }

    /**
     * Experimentell gekapselte Timer-Löschung (im PDF 1.0.47 nicht als eigene Methode ausformuliert).
     * Nur ausführbar, wenn `config.experimentalTimerActionsEnabled == true`.
     */
    suspend fun deleteTimerExperimental(
        host: String,
        clientId: String,
        timerUuid: String,
        actionName: String = "DeleteTimer",
    ): ExperimentalTimerMutationResult {
        if (!config.experimentalTimerActionsEnabled) {
            throw ExperimentalFeatureDisabledException("deleteTimerExperimental")
        }
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("TimerUuid", timerUuid))
        }
        val response = executeSoap(host = host, action = actionName, bodyTemplate = body)
        timerListCache.clear()
        return parser.parseExperimentalTimerMutation(response.body, actionName)
    }

    /**
     * Experimentell gekapselte Timer-Bearbeitung (im PDF 1.0.47 nicht als eigene Methode ausformuliert).
     * Nur ausführbar, wenn `config.experimentalTimerActionsEnabled == true`.
     */
    suspend fun editTimerExperimental(
        host: String,
        clientId: String,
        timerUuid: String,
        request: ProgramTimerRequest,
        actionName: String = "ModifyTimer",
    ): ExperimentalTimerMutationResult {
        if (!config.experimentalTimerActionsEnabled) {
            throw ExperimentalFeatureDisabledException("editTimerExperimental")
        }
        requireClientId(clientId)
        val body = buildString {
            append(LoeweXmlSupport.xmlElement("fcid", nextFcidPlaceholder()))
            append(LoeweXmlSupport.xmlElement("ClientId", clientId))
            append(LoeweXmlSupport.xmlElement("TimerUuid", timerUuid))
            append(LoeweXmlSupport.xmlElement("Locator", request.locator))
            append(LoeweXmlSupport.xmlElement("Title", request.title))
            append(LoeweXmlSupport.xmlElement("Start", request.startTimeEpochSeconds.toString()))
            append(LoeweXmlSupport.xmlElement("End", request.endTimeEpochSeconds.toString()))
            append(LoeweXmlSupport.xmlElement("RecordingType", request.recordingType))
        }
        val response = executeSoap(host = host, action = actionName, bodyTemplate = body)
        timerListCache.clear()
        return parser.parseExperimentalTimerMutation(response.body, actionName)
    }

    // -------------------------------------------------------------------------
    // Interne SOAP-Ausführung & Diagnose-Protokollierung
    // -------------------------------------------------------------------------

    private suspend fun executeSoap(
        host: String,
        action: String,
        bodyTemplate: String,
        readTimeoutMsOverride: Int? = null,
    ): HttpTransportResponse = executeSoapWithFcid(host, action, bodyTemplate, readTimeoutMsOverride).second

    private suspend fun executeSoapWithFcid(
        host: String,
        action: String,
        bodyTemplate: String,
        readTimeoutMsOverride: Int? = null,
    ): Pair<Long, HttpTransportResponse> = withContext(ioDispatcher) {
        val snapshotConfig = config
        val fcid = fcidGenerator.incrementAndGet()
        val bodyXml = bodyTemplate.replace(FCID_PLACEHOLDER, fcid.toString())
        val envelopeXml = LoeweXmlSupport.buildSoapEnvelope(
            action = action,
            soapNamespace = snapshotConfig.soapNamespace,
            bodyContentXml = bodyXml,
        )
        val soapAction = "${snapshotConfig.soapNamespace}#$action"
        val endpointDesc = "http://${host.trim()}:${snapshotConfig.port}${snapshotConfig.endpointPath}"
        val startMs = clockMs()

        // Loewe SL2xx/SL3xx/SL4xx Port-905-Server verarbeitet SOAP-Anfragen strikt sequentiell;
        // parallele Sockets führen zu 12s-Timeouts -> Mutex verhindert Parallelkollisionen.
        soapMutex.withLock {
            try {
                val response = transport.postSoap(
                    HttpTransportRequest(
                        host = host,
                        port = snapshotConfig.port,
                        path = snapshotConfig.endpointPath,
                        soapAction = soapAction,
                        bodyXml = envelopeXml,
                        protocol = snapshotConfig.httpProtocol,
                        connectTimeoutMs = snapshotConfig.connectTimeoutMs,
                        readTimeoutMs = readTimeoutMsOverride ?: snapshotConfig.readTimeoutMs,
                        restrictToLocalNetwork = snapshotConfig.restrictToLocalNetwork,
                    ),
                )
                val durationMs = (clockMs() - startMs).coerceAtLeast(0L)
                val sanitized = LoeweXmlSupport.sanitizeLoeweXml(response.body)
                recordLog(
                    SoapExchangeLog(
                        id = logIdGenerator.incrementAndGet(),
                        timestampMs = startMs,
                        action = action,
                        fcid = fcid,
                        endpoint = endpointDesc,
                        requestXml = envelopeXml,
                        responseHttpCode = response.statusCode,
                        rawResponseXml = response.body,
                        sanitizedResponseXml = sanitized.takeIf { it != response.body },
                        durationMs = durationMs,
                    ),
                )

                // Bei HTTP 500 kann ein gültiger SOAP Fault im Body enthalten sein -> Parser prüft ihn.
                if (response.statusCode !in 200..299 && response.statusCode != 500) {
                    throw LoeweNetworkException(
                        message = "HTTP ${response.statusCode} ${response.statusMessage} bei $action",
                        httpStatusCode = response.statusCode,
                    )
                }
                fcid to response
            } catch (e: Exception) {
                val durationMs = (clockMs() - startMs).coerceAtLeast(0L)
                recordLog(
                    SoapExchangeLog(
                        id = logIdGenerator.incrementAndGet(),
                        timestampMs = startMs,
                        action = action,
                        fcid = fcid,
                        endpoint = endpointDesc,
                        requestXml = envelopeXml,
                        durationMs = durationMs,
                        errorMessage = e.message ?: e::class.java.simpleName,
                    ),
                )
                throw e
            }
        }
    }

    private fun recordLog(entry: SoapExchangeLog) {
        runCatching {
            val statusStr = entry.responseHttpCode?.let { "HTTP $it" } ?: "ERR"
            val reqPreview = entry.requestXml.take(800)
            val respPreview = (entry.rawResponseXml ?: entry.errorMessage ?: "").take(2500)
            android.util.Log.d(
                "LoeweSoap",
                "[${entry.action} fcid=${entry.fcid} $statusStr ${entry.durationMs}ms] REQ=$reqPreview | RESP=$respPreview",
            )
        }
        val maxEntries = config.maxDiagnosticLogs
        if (maxEntries <= 0) return
        _diagnosticLogs.update { current ->
            val updated = current + entry
            if (updated.size > maxEntries) updated.takeLast(maxEntries) else updated
        }
    }

    private fun requireClientId(clientId: String?) {
        if (clientId.isNullOrBlank()) {
            throw LoewePairingRequiredException()
        }
    }

    private fun isCacheFresh(timestampMs: Long): Boolean {
        val ttl = config.cacheTtlMs
        if (ttl <= 0L) return false
        return (clockMs() - timestampMs) < ttl
    }

    private fun nextFcidPlaceholder(): String = FCID_PLACEHOLDER

    private fun isExternalInputLocator(locator: String): Boolean {
        val lower = locator.trim().lowercase()
        if (lower.isBlank()) return false
        return lower.contains(":hdmi") ||
            lower.contains(":analog") ||
            lower.contains(":av") ||
            lower.startsWith("hdmi:") ||
            lower.startsWith("av:")
    }

    companion object {
        private const val FCID_PLACEHOLDER = "__LOEWE_FCID__"
        private const val EPG_PROBE_TIMEOUT_MS = 3_500
        private const val TV_GUIDE_CACHE_TTL_MS = 10L * 60L * 1000L

        /**
         * Extrahiert das DVB-Triplet `(onid, tsid, sid)` aus einer Loewe `mediaItemUuid`
         * (z. B. `chl0:00-00080001ffff03fb283d` -> `onid=0x0001`, `tsid=0x03fb`, `sid=0x283d`).
         */
        fun parseDvbTriplet(mediaItemUuid: String): Triple<Int, Int, Int>? {
            val clean = mediaItemUuid.trim()
            if (!clean.startsWith("chl", ignoreCase = true)) return null
            val digits = clean.substringAfterLast('-', "")
            if (digits.length < 16) return null
            return runCatching {
                val onid = digits.substring(digits.length - 16, digits.length - 12).toInt(16)
                val tsid = digits.substring(digits.length - 8, digits.length - 4).toInt(16)
                val sid = digits.substring(digits.length - 4).toInt(16)
                Triple(onid, tsid, sid)
            }.getOrNull()
        }

        /**
         * Erkennt den Loewe-SL3xx/SL4xx-Null-Sentinel für einen inaktiven Player/Tuner
         * (z. B. `chl0:00-00000000ffff00000000` mit DVB-Triplet `onid=0, tsid=0, sid=0`).
         *
         * Auf SL3xx/SL4xx liefert `GetCurrentPlayback(Player=1)` im geschlossenen PIP-Zustand
         * (und beim App-/TV-Neustart) weiterhin `<Mode>tv</Mode>` samt Standard-/Letzt-Locator
         * (häufig Programmplatz 1 / Das Erste), setzt `<MediaItemUuid>` aber auf das Null-Triplet.
         */
        fun isInactiveMediaItemUuid(mediaItemUuid: String?): Boolean {
            val clean = mediaItemUuid?.trim().orEmpty()
            if (clean.isBlank()) return false
            if (clean.equals("chl0:00-00000000ffff00000000", ignoreCase = true)) return true
            val triplet = parseDvbTriplet(clean)
            return triplet != null && triplet.first == 0 && triplet.second == 0 && triplet.third == 0
        }

        /**
         * Extrahiert die kanonische Sender-Kennung aus Loewe-Locators wie
         * `channel://2:ch00f1fbf0-5814-41d5-9ea6-3a39710982cb:sl06412e89-...` oder
         * `channel://2:ch00f1fbf0-5814-41d5-9ea6-3a39710982cb` oder `drplus://ch00f1fbf0-...`.
         */
        fun extractCanonicalChannelKey(locator: String): String {
            val clean = locator.trim().lowercase()
            if (clean.isBlank()) return ""
            val chMatch = Regex("(ch[0-9a-f-]{8,}|hdmi\\d+|analog\\d+)").find(clean)
            if (chMatch != null) return chMatch.value
            return clean
        }

        fun locatorsMatchSameChannel(locatorA: String, locatorB: String): Boolean {
            if (locatorA.isBlank() || locatorB.isBlank()) return false
            if (locatorA.equals(locatorB, ignoreCase = true)) return true
            val keyA = extractCanonicalChannelKey(locatorA)
            val keyB = extractCanonicalChannelKey(locatorB)
            return keyA.isNotBlank() && keyA == keyB
        }

        /**
         * Extrahiert die reine Listen-UUID (`sl...`) aus einem `ChannelListView`
         * (z. B. `favlistsl0641...` -> `sl0641...`, `fastscansl92d4...` -> `sl92d4...`).
         */
        fun extractListUuidFromView(channelListView: String?): String? {
            val clean = channelListView?.trim().orEmpty()
            if (clean.isBlank()) return null
            val match = Regex("(sl[0-9a-f-]{8,})", RegexOption.IGNORE_CASE).find(clean)
            return match?.value
        }

        /**
         * Korrigiert SL420-`channel://`-Locators nach `MoveServicesFavoriteList` oder in neuen
         * Favoritenlisten: `GetMediaItem` ignoriert auf SL420 den `ancestorUuid`-Parameter und
         * liefert teils gecachte alte Programmplatznummern oder falsche Listen-UUIDs zurück, was bei
         * `ZapToMedia` zu einem 12-Sekunden-Timeout führt.
         */
        fun rewriteChannelLocatorForList(
            locator: String,
            slotNumber: Int?,
            channelListView: String?,
        ): String {
            val clean = locator.trim()
            if (!clean.startsWith("channel://", ignoreCase = true)) return clean
            val payload = clean.substringAfter("://")
            val parts = payload.split(':')
            if (parts.size < 2) return clean
            val channelPart = parts[1].trim()
            // Externe Eingänge (hdmi/analog/av) niemals umschreiben
            if (channelPart.startsWith("hdmi", ignoreCase = true) ||
                channelPart.startsWith("analog", ignoreCase = true) ||
                channelPart.startsWith("av", ignoreCase = true) ||
                !channelPart.startsWith("ch", ignoreCase = true)
            ) {
                return clean
            }
            val effectiveSlot = slotNumber?.takeIf { it >= 1 }?.toString()
                ?: parts[0].trim().takeIf { it.isNotBlank() }
                ?: return clean
            val targetListUuid = extractListUuidFromView(channelListView)
                ?: parts.getOrNull(2)?.trim()?.takeIf { it.isNotBlank() }
            return if (!targetListUuid.isNullOrBlank()) {
                "channel://$effectiveSlot:$channelPart:$targetListUuid"
            } else {
                "channel://$effectiveSlot:$channelPart"
            }
        }

        /**
         * Parst die XML-Exportantwort von `ExportServiceLists` (`<service>`, `<favorite-list>`,
         * `<favorite-item>`) schnell (<20 ms auch bei 700 KB XML) in eine nach `ChannelNum`
         * sortierte Senderliste inkl. vollwertiger `channel://<ChannelNum>:<chUuid>:<listUuid>`-Locators.
         */
        fun parseExportServiceListsXml(
            rawXml: String,
            targetListViewId: String? = null,
        ): Pair<String, List<ChannelItem>>? {
            val favStart = rawXml.indexOf("<favorites", ignoreCase = true)
            val svcStart = rawXml.indexOf("<services", ignoreCase = true)
            if (favStart < 0 || svcStart < 0) return null

            val svcEnd = rawXml.indexOf("</services>", svcStart, ignoreCase = true)
                .takeIf { it > svcStart } ?: rawXml.length
            val favEnd = rawXml.indexOf("</favorites>", favStart, ignoreCase = true)
                .takeIf { it > favStart } ?: rawXml.length

            val hexRegex = Regex("&#x([0-9a-fA-F]+);")
            val decRegex = Regex("&#(\\d+);")
            fun unescapeXmlAttr(value: String): String {
                if (!value.contains('&') && !value.contains('\u00AD')) return value.trim()
                val hexDecoded = hexRegex.replace(value) { m ->
                    val cp = m.groupValues[1].toIntOrNull(16) ?: return@replace m.value
                    String(Character.toChars(cp))
                }
                val decDecoded = decRegex.replace(hexDecoded) { m ->
                    val cp = m.groupValues[1].toIntOrNull() ?: return@replace m.value
                    String(Character.toChars(cp))
                }
                return decDecoded
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&quot;", "\"")
                    .replace("&apos;", "'")
                    .replace("\u00AD", "")
                    .trim()
            }

            fun readAttr(src: String, tagStart: Int, tagEnd: Int, attrName: String): String {
                val needle = " $attrName=\""
                val idx = src.indexOf(needle, tagStart)
                if (idx < 0 || idx >= tagEnd) return ""
                val valStart = idx + needle.length
                val valEnd = src.indexOf('"', valStart)
                if (valEnd < 0 || valEnd > tagEnd) return ""
                return unescapeXmlAttr(src.substring(valStart, valEnd))
            }

            data class ExportedList(
                val pid: String,
                val name: String,
                val uuid: String,
                val creator: String,
                val maxChannelNumber: Int,
            )

            data class ExportedService(
                val name: String,
                val uuid: String,
                val mediaType: String = "1",
            )

            // 1) Alle <favorite-list .../> im <favorites>-Block scannen
            val lists = mutableListOf<ExportedList>()
            var pos = favStart
            while (pos < favEnd) {
                val tagStart = rawXml.indexOf("<favorite-list ", pos)
                if (tagStart < 0 || tagStart >= favEnd) break
                val tagEnd = rawXml.indexOf('>', tagStart)
                if (tagEnd < 0 || tagEnd >= favEnd) break
                val pid = readAttr(rawXml, tagStart, tagEnd, "Pid")
                val uuid = readAttr(rawXml, tagStart, tagEnd, "Uuid")
                if (pid.isNotBlank() && uuid.isNotBlank()) {
                    lists += ExportedList(
                        pid = pid,
                        name = readAttr(rawXml, tagStart, tagEnd, "Name"),
                        uuid = uuid,
                        creator = readAttr(rawXml, tagStart, tagEnd, "Creator"),
                        maxChannelNumber = readAttr(rawXml, tagStart, tagEnd, "MaxChannelNumber").toIntOrNull() ?: 0,
                    )
                }
                pos = tagEnd + 1
            }
            if (lists.isEmpty()) return null

            val requestedListUuid = extractListUuidFromView(targetListViewId)
            val chosenList = if (!requestedListUuid.isNullOrBlank()) {
                lists.firstOrNull { it.uuid.equals(requestedListUuid, ignoreCase = true) }
            } else {
                lists.filter {
                    !it.name.equals("\$all", ignoreCase = true) &&
                        !it.name.equals("\$av", ignoreCase = true) &&
                        !it.creator.startsWith("User.", ignoreCase = true) &&
                        !it.creator.endsWith("\$av", ignoreCase = true) &&
                        !it.creator.endsWith("\$all", ignoreCase = true)
                }.maxByOrNull { it.maxChannelNumber }
                    ?: lists.firstOrNull { !it.name.equals("\$av", ignoreCase = true) }
            } ?: return null

            // 2) Alle <service ...> im <services>-Block scannen
            val servicesByPid = HashMap<String, ExportedService>(1024)
            pos = svcStart
            while (pos < svcEnd) {
                val tagStart = rawXml.indexOf("<service ", pos)
                if (tagStart < 0 || tagStart >= svcEnd) break
                val tagEnd = rawXml.indexOf('>', tagStart)
                if (tagEnd < 0 || tagEnd >= svcEnd) break
                val pid = readAttr(rawXml, tagStart, tagEnd, "Pid")
                val uuid = readAttr(rawXml, tagStart, tagEnd, "Uuid")
                if (pid.isNotBlank() && uuid.isNotBlank()) {
                    servicesByPid[pid] = ExportedService(
                        name = readAttr(rawXml, tagStart, tagEnd, "Name"),
                        uuid = uuid,
                        mediaType = readAttr(rawXml, tagStart, tagEnd, "MediaType").ifBlank { "1" },
                    )
                }
                pos = tagEnd + 1
            }
            if (servicesByPid.isEmpty()) return null

            // 3) Alle <favorite-item ... FavoriteId="<chosenList.pid>" .../> scannen
            val favIdNeedle = " FavoriteId=\"${chosenList.pid}\""
            val items = mutableListOf<ChannelItem>()
            pos = favStart
            while (pos < favEnd) {
                val tagStart = rawXml.indexOf("<favorite-item ", pos)
                if (tagStart < 0 || tagStart >= favEnd) break
                val tagEnd = rawXml.indexOf('>', tagStart)
                if (tagEnd < 0 || tagEnd >= favEnd) break
                val favIdIdx = rawXml.indexOf(favIdNeedle, tagStart)
                if (favIdIdx in tagStart until tagEnd) {
                    val serviceId = readAttr(rawXml, tagStart, tagEnd, "ServiceId")
                    val channelNum = readAttr(rawXml, tagStart, tagEnd, "ChannelNum").toIntOrNull()
                    val svc = servicesByPid[serviceId]
                    if (channelNum != null && svc != null && svc.uuid.startsWith("ch", ignoreCase = true)) {
                        val overrideName = readAttr(rawXml, tagStart, tagEnd, "ServiceName")
                        val displayName = overrideName.ifBlank { svc.name }.ifBlank { svc.uuid }
                        items += ChannelItem(
                            uuid = svc.uuid,
                            caption = displayName,
                            channelNumber = channelNum,
                            locator = "channel://$channelNum:${svc.uuid}:${chosenList.uuid}",
                            mediaType = if (svc.mediaType == "2") "radio" else "tv",
                        )
                    }
                }
                pos = tagEnd + 1
            }

            if (items.isEmpty()) return null
            items.sortBy { it.channelNumber ?: Int.MAX_VALUE }
            return chosenList.name.ifBlank { chosenList.uuid } to items
        }

        /**
         * Extrahiert alle DVB-Radio-Service-UUIDs (`MediaType="2"` oder `Type="2"`) sowie
         * Radio-Favoritenlisten-UUIDs aus dem `ExportServiceLists`-XML (Kap. 9.7.10, S. 41).
         */
        fun parseRadioUuidsFromExportXml(rawXml: String): Set<String> {
            val result = HashSet<String>(128)
            fun readAttr(src: String, tagStart: Int, tagEnd: Int, attrName: String): String {
                val needle = " $attrName=\""
                val idx = src.indexOf(needle, tagStart)
                if (idx < 0 || idx >= tagEnd) return ""
                val valStart = idx + needle.length
                val valEnd = src.indexOf('"', valStart)
                if (valEnd < 0 || valEnd > tagEnd) return ""
                return src.substring(valStart, valEnd).trim()
            }

            // 1. Alle <service ... MediaType="2" ... Uuid="ch..."/>
            val svcStart = rawXml.indexOf("<services", ignoreCase = true)
            if (svcStart >= 0) {
                val svcEnd = rawXml.indexOf("</services>", svcStart, ignoreCase = true)
                    .takeIf { it > svcStart } ?: rawXml.length
                var pos = svcStart
                while (pos < svcEnd) {
                    val tagStart = rawXml.indexOf("<service ", pos)
                    if (tagStart < 0 || tagStart >= svcEnd) break
                    val tagEnd = rawXml.indexOf('>', tagStart)
                    if (tagEnd < 0 || tagEnd >= svcEnd) break
                    val mediaType = readAttr(rawXml, tagStart, tagEnd, "MediaType")
                    val type = readAttr(rawXml, tagStart, tagEnd, "Type")
                    if (mediaType == "2" || type == "2") {
                        val uuid = readAttr(rawXml, tagStart, tagEnd, "Uuid").lowercase()
                        if (uuid.isNotBlank()) result.add(uuid)
                    }
                    pos = tagEnd + 1
                }
            }

            // 2. Radio-Listen (<favorite-list .../> mit "radio" in Name/Creator oder MediaType="2")
            val favStart = rawXml.indexOf("<favorites", ignoreCase = true)
            if (favStart >= 0) {
                val favEnd = rawXml.indexOf("</favorites>", favStart, ignoreCase = true)
                    .takeIf { it > favStart } ?: rawXml.length
                var pos = favStart
                while (pos < favEnd) {
                    val tagStart = rawXml.indexOf("<favorite-list ", pos)
                    if (tagStart < 0 || tagStart >= favEnd) break
                    val tagEnd = rawXml.indexOf('>', tagStart)
                    if (tagEnd < 0 || tagEnd >= favEnd) break
                    val name = readAttr(rawXml, tagStart, tagEnd, "Name")
                    val creator = readAttr(rawXml, tagStart, tagEnd, "Creator")
                    val mediaType = readAttr(rawXml, tagStart, tagEnd, "MediaType")
                    if (
                        mediaType == "2" ||
                        name.contains("radio", ignoreCase = true) ||
                        creator.contains("radio", ignoreCase = true)
                    ) {
                        val uuid = readAttr(rawXml, tagStart, tagEnd, "Uuid").lowercase()
                        if (uuid.isNotBlank()) result.add(uuid)
                    }
                    pos = tagEnd + 1
                }
            }
            return result
        }
    }
}
