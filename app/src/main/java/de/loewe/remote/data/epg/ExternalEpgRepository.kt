package de.loewe.remote.data.epg

import android.content.Context
import de.loewe.remote.data.soap.ChannelItem
import de.loewe.remote.data.soap.EpgEventItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * Wählbare EPG-Quellen (lokale TV-Datenbank sowie freie, kompatible XMLTV-Feeds).
 */
enum class LoeweEpgSource(
    val id: String,
    val displayLabel: String,
    val shortBadge: String,
    val regionGroup: String,
    val feedUrls: List<String>,
) {
    AUTO(
        id = "auto",
        displayLabel = "Auto (TV-DB → Web-EPG)",
        shortBadge = "AUTO",
        regionGroup = "Standard",
        feedUrls = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_DE1.xml.gz",
            "https://www.open-epg.com/files/germany.xml.gz",
            "https://epg.pw/xmltv/epg_DE.xml.gz",
            "https://free-epg.de/api/epg/de.xml.gz",
        ),
    ),
    TV_ONLY(
        id = "tv_only",
        displayLabel = "Nur Loewe TV-EPG (Heimnetz)",
        shortBadge = "TV-DB",
        regionGroup = "Standard",
        feedUrls = emptyList(),
    ),
    EPGSHARE01_DE(
        id = "epgshare01_de",
        displayLabel = "epgshare01 (DE)",
        shortBadge = "DE",
        regionGroup = "DACH · DE / AT / CH",
        feedUrls = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_DE1.xml.gz",
            "https://www.open-epg.com/files/germany.xml.gz",
        ),
    ),
    EPGSHARE01_DACH(
        id = "epgshare01_dach",
        displayLabel = "epgshare01 (DE + AT + CH)",
        shortBadge = "DACH",
        regionGroup = "DACH · DE / AT / CH",
        feedUrls = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_DE1.xml.gz",
            "https://epgshare01.online/epgshare01/epg_ripper_AT1.xml.gz",
            "https://epgshare01.online/epgshare01/epg_ripper_CH1.xml.gz",
        ),
    ),
    OPEN_EPG_DE(
        id = "open_epg_de",
        displayLabel = "open-epg.com (DE)",
        shortBadge = "OPEN-DE",
        regionGroup = "DACH · DE / AT / CH",
        feedUrls = listOf(
            "https://www.open-epg.com/files/germany.xml.gz",
            "https://epgshare01.online/epgshare01/epg_ripper_DE1.xml.gz",
        ),
    ),
    EPG_PW_DE(
        id = "epg_pw_de",
        displayLabel = "epg.pw (DE)",
        shortBadge = "EPG.PW",
        regionGroup = "DACH · DE / AT / CH",
        feedUrls = listOf(
            "https://epg.pw/xmltv/epg_DE.xml.gz",
            "https://epgshare01.online/epgshare01/epg_ripper_DE1.xml.gz",
        ),
    ),
    FREE_EPG_DE(
        id = "free_epg_de",
        displayLabel = "free-epg.de (DE)",
        shortBadge = "FREE-DE",
        regionGroup = "DACH · DE / AT / CH",
        feedUrls = listOf(
            "https://free-epg.de/api/epg/de.xml.gz",
            "https://epgshare01.online/epgshare01/epg_ripper_DE1.xml.gz",
        ),
    ),
    EPGSHARE01_UK(
        id = "epgshare01_uk",
        displayLabel = "epgshare01 / open-epg (UK)",
        shortBadge = "UK",
        regionGroup = "UK / IE (English)",
        feedUrls = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_UK1.xml.gz",
            "https://www.open-epg.com/files/unitedkingdom.xml.gz",
        ),
    ),
    EPGSHARE01_FR(
        id = "epgshare01_fr",
        displayLabel = "epgshare01 / open-epg (FR)",
        shortBadge = "FR",
        regionGroup = "France (Français)",
        feedUrls = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_FR1.xml.gz",
            "https://www.open-epg.com/files/france.xml.gz",
        ),
    ),
    EPGSHARE01_ES(
        id = "epgshare01_es",
        displayLabel = "epgshare01 / open-epg (ES)",
        shortBadge = "ES",
        regionGroup = "España (Español)",
        feedUrls = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_ES1.xml.gz",
            "https://www.open-epg.com/files/spain.xml.gz",
        ),
    ),
    EPGSHARE01_IT(
        id = "epgshare01_it",
        displayLabel = "epgshare01 / open-epg (IT)",
        shortBadge = "IT",
        regionGroup = "Italia (Italiano)",
        feedUrls = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_IT1.xml.gz",
            "https://www.open-epg.com/files/italy.xml.gz",
        ),
    ),
    EPGSHARE01_NL(
        id = "epgshare01_nl",
        displayLabel = "epgshare01 / open-epg (NL)",
        shortBadge = "NL",
        regionGroup = "Nederland (NL)",
        feedUrls = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_NL1.xml.gz",
            "https://www.open-epg.com/files/netherlands1.xml.gz",
        ),
    ),
    OPEN_EPG_NL(
        id = "open_epg_nl",
        displayLabel = "open-epg.com (NL)",
        shortBadge = "OPEN-NL",
        regionGroup = "Nederland (NL)",
        feedUrls = listOf(
            "https://www.open-epg.com/files/netherlands1.xml.gz",
            "https://epgshare01.online/epgshare01/epg_ripper_NL1.xml.gz",
        ),
    ),
    EPGSHARE01_JP(
        id = "epgshare01_jp",
        displayLabel = "epgshare01 / open-epg (JP)",
        shortBadge = "JP",
        regionGroup = "日本 (Japan)",
        feedUrls = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_JP1.xml.gz",
            "https://www.open-epg.com/files/japan.xml.gz",
        ),
    ),
    ;

    val isWebOnly: Boolean
        get() = this != AUTO && this != TV_ONLY

    companion object {
        fun fromId(raw: String?): LoeweEpgSource =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) || it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: AUTO
    }
}

/**
 * Externer DACH/EU-EPG-Puffer auf Basis freier, lizenzfreier XMLTV-Quellen
 * (`epgshare01`, `open-epg`, `epg.pw`, `free-epg.de`) mit lokalem Disk-Cache auf dem Gerät.
 *
 * Dient als nahtloser Fallback, wählbare Web-EPG-Quelle & Offline-Puffer unterwegs.
 */
class ExternalEpgRepository(
    private val cacheDir: File? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    constructor(context: Context) : this(cacheDir = context.applicationContext.cacheDir)

    private val mutex = Mutex()

    // Normalisierter Kanalname -> sortierte Sendungen
    private var memoryIndex: Map<String, List<CachedProgramme>> = emptyMap()
    // Normalisierter Kanalname -> Senderlogo-URL aus XMLTV <channel><icon src="..."/>
    private val stationLogoUrls = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val extendedChannelCache = HashMap<String, Pair<Long, List<CachedProgramme>>>()
    private var lastLoadedAtMs: Long = 0L
    private var lastLoadedSourceId: String = ""
    private var lastLoadedWindowHours: Int = 0
    @Volatile
    private var maxCacheBytes: Long = DEFAULT_MAX_CACHE_MB * 1024L * 1024L
    @Volatile
    private var windowHours: Int = DEFAULT_WINDOW_HOURS
    @Volatile
    private var activeSource: LoeweEpgSource = LoeweEpgSource.AUTO

    /**
     * Aktualisiert das konfigurierbare Disk-Limit (in MB), das Zeitfenster (in Stunden)
     * sowie die gewählte EPG-Quelle. Beschneidet einen zu großen Disk-Cache sofort.
     */
    fun updateLimits(
        maxCacheMb: Int,
        windowHours: Int,
        source: LoeweEpgSource = activeSource,
    ) {
        val clampedMb = maxCacheMb.coerceIn(1, 250)
        val clampedHours = windowHours.coerceIn(6, PROVIDER_MAX_WINDOW_HOURS)
        val newBytes = clampedMb * 1024L * 1024L
        val sourceChanged = this.activeSource != source
        val hoursExpanded = clampedHours > this.lastLoadedWindowHours && this.lastLoadedWindowHours > 0
        this.maxCacheBytes = newBytes
        this.windowHours = clampedHours
        this.activeSource = source
        if (sourceChanged) {
            extendedChannelCache.clear()
        }
        if (sourceChanged || hoursExpanded) {
            memoryIndex = emptyMap()
            lastLoadedAtMs = 0L
        }
        val file = cacheFile()
        if (file != null && file.exists() && file.length() > newBytes) {
            if (memoryIndex.isNotEmpty()) {
                writeDiskCache(memoryIndex, lastLoadedAtMs.takeIf { it > 0L } ?: clockMs())
            } else {
                runCatching { file.delete() }
            }
        }
    }

    /** Liefert die aktuelle Größe des EPG-Disk-Caches in Bytes. */
    fun currentCacheSizeBytes(): Long = cacheFile()?.takeIf { it.exists() }?.length() ?: 0L

    /** Liefert alle aus XMLTV-Quellen geladenen & lokal gecachten Senderlogo-URLs (normalisierter Sendername -> URL). */
    fun getCachedStationLogos(): Map<String, String> {
        if (stationLogoUrls.isEmpty()) {
            loadStationLogosDiskCache()
        }
        return stationLogoUrls.toMap()
    }

    /**
     * Lädt bei Bedarf blitzschnell nur den XMLTV-`<channel>`-Header (bricht sofort bei `<programme>` ab,
     * ca. 80–150 KB) von `open-epg.com`, um echte Senderlogo-URLs (`<icon src="..."/>`) auch dann
     * bereitzustellen, wenn `epgshare01` (ohne `<icon>`) als Text-EPG-Quelle aktiv ist.
     */
    suspend fun ensureStationLogosLoaded(
        source: LoeweEpgSource = activeSource,
        forceRefresh: Boolean = false,
    ): Map<String, String> = withContext(ioDispatcher) {
        if (!forceRefresh) {
            if (stationLogoUrls.isEmpty()) {
                loadStationLogosDiskCache()
            }
            val cacheFile = stationLogoCacheFile()
            val cacheAgeMs = if (cacheFile != null && cacheFile.exists()) {
                clockMs() - cacheFile.lastModified()
            } else {
                Long.MAX_VALUE
            }
            if (stationLogoUrls.size >= 40 && cacheAgeMs in 0L..STATION_LOGO_CACHE_TTL_MS) {
                return@withContext stationLogoUrls.toMap()
            }
        }
        val logoFeeds = stationLogoHeaderFeedUrlsFor(source)
        var addedAny = false
        for (feedUrl in logoFeeds) {
            val count = runCatching { fetchChannelLogoHeaderOnly(feedUrl) }.getOrDefault(0)
            if (count > 0) addedAny = true
        }
        if (addedAny) {
            writeStationLogosDiskCache()
        }
        stationLogoUrls.toMap()
    }

    private fun stationLogoHeaderFeedUrlsFor(source: LoeweEpgSource): List<String> = when (source) {
        LoeweEpgSource.EPGSHARE01_UK -> listOf(
            "https://www.open-epg.com/files/unitedkingdom.xml.gz",
            "https://www.open-epg.com/files/germany.xml.gz",
        )
        LoeweEpgSource.EPGSHARE01_FR -> listOf(
            "https://www.open-epg.com/files/france.xml.gz",
            "https://www.open-epg.com/files/germany.xml.gz",
        )
        LoeweEpgSource.EPGSHARE01_ES -> listOf(
            "https://www.open-epg.com/files/spain.xml.gz",
            "https://www.open-epg.com/files/germany.xml.gz",
        )
        LoeweEpgSource.EPGSHARE01_IT -> listOf(
            "https://www.open-epg.com/files/italy.xml.gz",
            "https://www.open-epg.com/files/germany.xml.gz",
        )
        LoeweEpgSource.EPGSHARE01_NL, LoeweEpgSource.OPEN_EPG_NL -> listOf(
            "https://www.open-epg.com/files/netherlands1.xml.gz",
            "https://www.open-epg.com/files/germany.xml.gz",
        )
        LoeweEpgSource.EPGSHARE01_JP -> listOf(
            "https://www.open-epg.com/files/japan.xml.gz",
        )
        else -> listOf(
            "https://www.open-epg.com/files/germany.xml.gz",
            "https://www.open-epg.com/files/austria.xml.gz",
            "https://www.open-epg.com/files/switzerland.xml.gz",
        )
    }

    private fun fetchChannelLogoHeaderOnly(feedUrl: String): Int {
        val conn = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "LoeweBuddy/1.5")
            setRequestProperty("Accept-Encoding", "identity")
        }
        var added = 0
        try {
            if (conn.responseCode !in 200..299) return 0
            val raw = BufferedInputStream(conn.inputStream, 32 * 1024)
            val stream = if (feedUrl.endsWith(".gz", ignoreCase = true)) GZIPInputStream(raw) else raw
            stream.use { input ->
                val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
                val parser = factory.newPullParser()
                parser.setInput(input, "UTF-8")

                var currentChannelId: String? = null
                var currentDisplayName: String? = null
                var eventType = parser.eventType
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            when (parser.name) {
                                "programme" -> return added // Nur den schnellen <channel>-Kopf lesen!
                                "channel" -> {
                                    currentChannelId = parser.getAttributeValue(null, "id")?.trim()
                                    currentDisplayName = null
                                }
                                "display-name" -> {
                                    if (currentChannelId != null && currentDisplayName.isNullOrBlank()) {
                                        currentDisplayName = runCatching { parser.nextText().trim() }.getOrNull()
                                    }
                                }
                                "icon" -> {
                                    val src = parser.getAttributeValue(null, "src")?.trim().orEmpty()
                                    if (currentChannelId != null && recordStationLogo(currentChannelId, currentDisplayName, src)) {
                                        added++
                                    }
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "channel") {
                                currentChannelId = null
                                currentDisplayName = null
                            }
                        }
                    }
                    eventType = parser.next()
                }
            }
        } finally {
            conn.disconnect()
        }
        return added
    }

    private fun recordStationLogo(channelId: String, displayName: String?, rawSrc: String): Boolean {
        val normalizedLogo = normalizeArtworkUrl(rawSrc)
        if (!isValidStationLogoUrl(normalizedLogo)) return false
        var stored = false
        val cleanId = stripCountrySuffix(channelId)
        val idKey = normalizeChannelKey(cleanId)
        if (idKey.isNotBlank()) {
            stationLogoUrls.putIfAbsent(idKey, normalizedLogo)
            stored = true
        }
        val cleanDisp = displayName?.let { stripCountrySuffix(it) }.orEmpty()
        val dispKey = normalizeChannelKey(cleanDisp)
        if (dispKey.isNotBlank()) {
            stationLogoUrls.putIfAbsent(dispKey, normalizedLogo)
            stored = true
        }
        return stored
    }

    /** Leert sowohl den RAM- als auch den Disk-EPG-Puffer vollständig. */
    fun clearCache() {
        memoryIndex = emptyMap()
        stationLogoUrls.clear()
        extendedChannelCache.clear()
        lastLoadedAtMs = 0L
        lastLoadedSourceId = ""
        lastLoadedWindowHours = 0
        runCatching { cacheFile()?.delete() }
        runCatching { stationLogoCacheFile()?.delete() }
    }

    data class CachedProgramme(
        val channelId: String,
        val channelDisplayName: String,
        val title: String,
        val description: String,
        val startEpochSec: Long,
        val endEpochSec: Long,
        val imageUrl: String = "",
    )

    /**
     * Liefert passende Sendungen (Jetzt + konfigurierter Vorausblick) für einen bestimmten Sender.
     */
    suspend fun getProgrammesForChannel(
        channel: ChannelItem,
        forceRefresh: Boolean = false,
        maxItems: Int = 15,
    ): List<EpgEventItem> {
        val index = ensureLoaded(forceRefresh = forceRefresh)
        if (index.isEmpty()) return emptyList()
        val nowSec = clockMs() / 1000L
        val maxEndSec = if (windowHours >= PROVIDER_MAX_WINDOW_HOURS) Long.MAX_VALUE else nowSec + windowHours.toLong() * 3_600L
        val matched = matchChannelProgrammes(index, channel.caption)
        return matched
            .filter { it.endEpochSec > nowSec - 120L && it.startEpochSec <= maxEndSec }
            .sortedBy { it.startEpochSec }
            .take(maxItems)
            .map { prog -> prog.toEpgEventItem(channel, nowSec) }
    }

    /**
     * Lädt für einen einzelnen Sender ALLE beim EPG-Anbieter verfügbaren künftigen Sendungen –
     * ausdrücklich **über das konfigurierte Pufferlimit (Stunden/MB) hinaus**, bis der Anbieter
     * keine weiteren Sendungen mehr liefert.
     */
    suspend fun getExtendedProgrammesForChannel(
        channel: ChannelItem,
        maxItems: Int = 200,
    ): List<EpgEventItem> {
        if (activeSource == LoeweEpgSource.TV_ONLY) return emptyList()
        val nowMs = clockMs()
        val nowSec = nowMs / 1000L
        val targetNorm = normalizeChannelKey(channel.caption)
        if (targetNorm.isBlank()) return emptyList()

        val candidateKeys = buildSet {
            add(targetNorm)
            CHANNEL_ALIASES[targetNorm]?.let { add(it) }
            CHANNEL_ALIASES.forEach { (k, v) -> if (v == targetNorm) add(k) }
        }

        val cached = mutex.withLock {
            extendedChannelCache[targetNorm]?.takeIf { nowMs - it.first < EXTENDED_CACHE_TTL_MS }?.second
        }
        val allForChannel = cached ?: run {
            val feedUrls = activeSource.feedUrls.ifEmpty { XMLTV_FEED_URLS }
            val mergeAllFeeds = activeSource == LoeweEpgSource.EPGSHARE01_DACH
            val fetched = withContext(ioDispatcher) {
                val collected = mutableListOf<CachedProgramme>()
                for (feedUrl in feedUrls) {
                    val part = runCatching {
                        downloadAndParseXmlTv(
                            feedUrl = feedUrl,
                            nowSec = nowSec,
                            unboundedFuture = true,
                            onlyForChannelKeys = candidateKeys,
                        )
                    }.getOrDefault(emptyMap())
                    val matched = matchChannelProgrammes(part, channel.caption)
                    if (matched.isNotEmpty()) {
                        collected.addAll(matched)
                        if (!mergeAllFeeds) break
                    }
                }
                collected
                    .filter { it.endEpochSec > nowSec - 120L }
                    .distinctBy { "${it.startEpochSec}|${it.title.lowercase(Locale.ROOT)}" }
                    .sortedBy { it.startEpochSec }
            }
            mutex.withLock {
                extendedChannelCache[targetNorm] = nowMs to fetched
            }
            fetched
        }

        return allForChannel
            .filter { it.endEpochSec > nowSec - 120L }
            .take(maxItems)
            .map { prog -> prog.toEpgEventItem(channel, nowSec) }
    }

    private fun CachedProgramme.toEpgEventItem(channel: ChannelItem, nowSec: Long): EpgEventItem =
        EpgEventItem(
            uuid = "ext_${channelId}_${startEpochSec}",
            title = title,
            shortInfo = description,
            description = description,
            channelName = channel.caption.ifBlank { channelDisplayName },
            channelUuid = channel.uuid,
            locator = channel.locator,
            startTimeEpochSeconds = startEpochSec,
            endTimeEpochSeconds = endEpochSec,
            startTimeRaw = startEpochSec.toString(),
            endTimeRaw = endEpochSec.toString(),
            durationSeconds = (endEpochSec - startEpochSec).coerceAtLeast(0L),
            thumbnailUrl = normalizeArtworkUrl(imageUrl).takeIf { it.isNotBlank() },
            isCurrent = nowSec in startEpochSec until endEpochSec,
            source = "WEB-EPG",
        )

    /**
     * Globale EPG-Volltextsuche über alle geladenen Sender hinweg (Titel, Beschreibung & Sendername).
     * Verwendet den bereits gecachten XMLTV-Index für sofortige Treffer ohne unnötige Netzlast.
     */
    suspend fun searchProgrammes(
        query: String,
        channels: List<ChannelItem>,
        onlyCurrentAndUpcoming: Boolean = true,
        maxResults: Int = 80,
    ): List<EpgEventItem> {
        val tokens = query.trim().lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.length >= 2 }
        if (tokens.isEmpty()) return emptyList()
        val index = ensureLoaded(forceRefresh = false)
        if (index.isEmpty()) return emptyList()
        val nowSec = clockMs() / 1000L
        return searchIndexProgrammes(
            index = index,
            channels = channels,
            tokens = tokens,
            nowSec = nowSec,
            onlyCurrentAndUpcoming = onlyCurrentAndUpcoming,
            maxResults = maxResults,
        )
    }

    internal fun searchIndexProgrammes(
        index: Map<String, List<CachedProgramme>>,
        channels: List<ChannelItem>,
        tokens: List<String>,
        nowSec: Long,
        onlyCurrentAndUpcoming: Boolean = true,
        maxResults: Int = 80,
    ): List<EpgEventItem> {
        if (tokens.isEmpty()) return emptyList()
        val hits = ArrayList<Pair<Int, EpgEventItem>>()
        val seenKeys = HashSet<String>()

        // Wenn Senderliste bekannt ist, bevorzugt über deren Sender suchen (liefert exakte TV-Locators)
        if (channels.isNotEmpty()) {
            for (ch in channels) {
                if (ch.isExternalInput) continue
                val matched = matchChannelProgrammes(index, ch.caption)
                for (prog in matched) {
                    if (onlyCurrentAndUpcoming && prog.endEpochSec <= nowSec - 120L) continue
                    val titleLow = prog.title.lowercase(Locale.ROOT)
                    val descLow = prog.description.lowercase(Locale.ROOT)
                    val chLow = ch.caption.lowercase(Locale.ROOT)
                    val haystack = "$titleLow $descLow $chLow"
                    if (tokens.all { haystack.contains(it) }) {
                        val dedupKey = "${normalizeChannelKey(ch.caption)}|${prog.startEpochSec}|$titleLow"
                        if (seenKeys.add(dedupKey)) {
                            val ev = prog.toEpgEventItem(ch, nowSec)
                            val titleBoost = if (tokens.all { titleLow.contains(it) }) 0 else 1
                            val liveBoost = if (ev.isCurrent) 0 else 1
                            val rank = liveBoost * 2 + titleBoost
                            hits.add(rank to ev)
                        }
                    }
                }
            }
        } else {
            for ((_, programmes) in index) {
                for (prog in programmes) {
                    if (onlyCurrentAndUpcoming && prog.endEpochSec <= nowSec - 120L) continue
                    val titleLow = prog.title.lowercase(Locale.ROOT)
                    val descLow = prog.description.lowercase(Locale.ROOT)
                    val chLow = prog.channelDisplayName.lowercase(Locale.ROOT)
                    val haystack = "$titleLow $descLow $chLow"
                    if (tokens.all { haystack.contains(it) }) {
                        val dedupKey = "${normalizeChannelKey(prog.channelDisplayName)}|${prog.startEpochSec}|$titleLow"
                        if (seenKeys.add(dedupKey)) {
                            val syntheticChannel = ChannelItem(
                                uuid = prog.channelId,
                                caption = prog.channelDisplayName.ifBlank { prog.channelId },
                                locator = "",
                            )
                            val ev = prog.toEpgEventItem(syntheticChannel, nowSec)
                            val titleBoost = if (tokens.all { titleLow.contains(it) }) 0 else 1
                            val liveBoost = if (ev.isCurrent) 0 else 1
                            hits.add((liveBoost * 2 + titleBoost) to ev)
                        }
                    }
                }
            }
        }

        return hits
            .sortedWith(compareBy<Pair<Int, EpgEventItem>>({ it.first }, { it.second.startTimeEpochSeconds ?: Long.MAX_VALUE }))
            .take(maxResults)
            .map { it.second }
    }

    /**
     * Reichert EPG-Events (insbesondere aus der internen TV-DB `de.loewe.sl2.epg`, die selbst keine
     * Sendungsbilder liefert) blitzschnell mit passenden Sendungsbildern (`<icon src="..."/>`) und
     * fehlenden Beschreibungen aus dem gecachten Web-EPG-Index an.
     */
    suspend fun enrichEventsWithArtwork(
        events: List<EpgEventItem>,
        allowNetworkLoad: Boolean = false,
    ): List<EpgEventItem> {
        if (events.isEmpty() || activeSource == LoeweEpgSource.TV_ONLY) return events
        val needsEnrichment = events.any { it.thumbnailUrl.isNullOrBlank() || it.description.isBlank() }
        if (!needsEnrichment) return events

        val index = if (allowNetworkLoad) {
            ensureLoaded(forceRefresh = false)
        } else {
            val existing = memoryIndex
            if (existing.isNotEmpty()) {
                existing
            } else {
                val fromDisk = readDiskCache(
                    nowMs = clockMs(),
                    expectedSourceId = activeSource.id,
                    minWindowHours = 0,
                )
                if (!fromDisk.isNullOrEmpty()) {
                    memoryIndex = fromDisk
                    fromDisk
                } else {
                    emptyMap()
                }
            }
        }
        if (index.isEmpty()) return events

        return events.map { ev ->
            if (!ev.thumbnailUrl.isNullOrBlank() && ev.description.isNotBlank()) return@map ev
            val candidates = matchChannelProgrammes(index, ev.channelName)
            if (candidates.isEmpty()) return@map ev
            val matched = findBestMatchingProgramme(candidates, ev.title, ev.startTimeEpochSeconds)
                ?: return@map ev
            val art = normalizeArtworkUrl(matched.imageUrl).takeIf { it.isNotBlank() }
            ev.copy(
                thumbnailUrl = ev.thumbnailUrl?.takeIf { it.isNotBlank() } ?: art,
                description = ev.description.ifBlank { matched.description },
                shortInfo = ev.shortInfo.ifBlank { matched.description },
            )
        }
    }

    /**
     * Sucht gezielt ein Sendungsbild für ein einzelnes EPG-Event (z. B. beim Öffnen des Detaildialogs).
     */
    suspend fun findArtworkForEvent(
        channelName: String,
        title: String,
        startEpochSec: Long?,
    ): String? {
        if (activeSource == LoeweEpgSource.TV_ONLY || channelName.isBlank()) return null
        val index = ensureLoaded(forceRefresh = false)
        if (index.isEmpty()) return null
        val candidates = matchChannelProgrammes(index, channelName)
        val matched = findBestMatchingProgramme(candidates, title, startEpochSec) ?: return null
        return normalizeArtworkUrl(matched.imageUrl).takeIf { it.isNotBlank() }
    }

    private fun findBestMatchingProgramme(
        candidates: List<CachedProgramme>,
        title: String,
        startEpochSec: Long?,
    ): CachedProgramme? {
        val normTitle = title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9äöüß]"), "")
        if (startEpochSec != null) {
            // 1. Zeitlich sehr nah (±20 Min.) + ähnlicher Titel
            val timeAndTitle = candidates.firstOrNull { prog ->
                kotlin.math.abs(prog.startEpochSec - startEpochSec) <= 1_200L &&
                    normTitle.length >= 3 &&
                    prog.title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9äöüß]"), "").let { pt ->
                        pt == normTitle || pt.contains(normTitle) || normTitle.contains(pt)
                    }
            }
            if (timeAndTitle != null) return timeAndTitle

            // 2. Exakter oder sehr naher Zeitmatch (±5 Min.) auf demselben Sender (oft identische Sendung trotz Kurz-/Langtitel)
            val exactTime = candidates
                .filter { kotlin.math.abs(it.startEpochSec - startEpochSec) <= 300L && it.imageUrl.isNotBlank() }
                .minByOrNull { kotlin.math.abs(it.startEpochSec - startEpochSec) }
            if (exactTime != null) return exactTime
        }
        if (normTitle.length >= 4) {
            return candidates.firstOrNull { prog ->
                prog.imageUrl.isNotBlank() &&
                    prog.title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9äöüß]"), "") == normTitle
            }
        }
        return null
    }

    /**
     * Liefert aktuelle & kommende Sendungen für eine ganze Senderliste.
     */
    suspend fun getProgrammesForChannels(
        channels: List<ChannelItem>,
        forceRefresh: Boolean = false,
        perChannelLimit: Int = 3,
    ): List<EpgEventItem> {
        val index = ensureLoaded(forceRefresh = forceRefresh)
        if (index.isEmpty()) return emptyList()
        val nowSec = clockMs() / 1000L
        val maxEndSec = if (windowHours >= PROVIDER_MAX_WINDOW_HOURS) Long.MAX_VALUE else nowSec + windowHours.toLong() * 3_600L
        val out = mutableListOf<EpgEventItem>()
        channels.filterNot { it.isExternalInput }.forEach { ch ->
            val matched = matchChannelProgrammes(index, ch.caption)
                .filter { it.endEpochSec > nowSec - 120L && it.startEpochSec <= maxEndSec }
                .sortedBy { it.startEpochSec }
                .take(perChannelLimit)
            matched.forEach { prog ->
                out += prog.toEpgEventItem(ch, nowSec)
            }
        }
        return out
    }

    private suspend fun ensureLoaded(forceRefresh: Boolean): Map<String, List<CachedProgramme>> = mutex.withLock {
        val nowMs = clockMs()
        val currentSource = activeSource
        val currentHours = windowHours
        if (currentSource == LoeweEpgSource.TV_ONLY) {
            return@withLock emptyMap()
        }
        val cacheMatchesConfig = lastLoadedSourceId == currentSource.id && lastLoadedWindowHours >= currentHours
        if (!forceRefresh && cacheMatchesConfig && memoryIndex.isNotEmpty() && nowMs - lastLoadedAtMs < CACHE_TTL_MS) {
            return@withLock memoryIndex
        }

        // 1. Lokalen Disk-Cache prüfen (nur verwenden, wenn Quelle & Vorausblick-Stunden passen)
        if (!forceRefresh) {
            val fromDisk = readDiskCache(nowMs, expectedSourceId = currentSource.id, minWindowHours = currentHours)
            if (fromDisk != null && fromDisk.isNotEmpty()) {
                memoryIndex = fromDisk
                lastLoadedAtMs = nowMs
                lastLoadedSourceId = currentSource.id
                lastLoadedWindowHours = currentHours
                return@withLock memoryIndex
            }
        }

        // 2. Konfigurierte freie XMLTV-Feeds streamen & exakt auf windowHours (bis 48h+) filtern
        val feedUrls = currentSource.feedUrls.ifEmpty { XMLTV_FEED_URLS }
        val mergeAllFeeds = currentSource == LoeweEpgSource.EPGSHARE01_DACH
        val downloaded = withContext(ioDispatcher) {
            if (mergeAllFeeds) {
                val merged = HashMap<String, MutableList<CachedProgramme>>(512)
                for (feedUrl in feedUrls) {
                    val part = runCatching { downloadAndParseXmlTv(feedUrl, nowMs / 1000L) }.getOrDefault(emptyMap())
                    part.forEach { (k, list) ->
                        merged.getOrPut(k) { mutableListOf() }.addAll(list)
                    }
                }
                merged
            } else {
                var parsed: Map<String, List<CachedProgramme>> = emptyMap()
                for (feedUrl in feedUrls) {
                    parsed = runCatching { downloadAndParseXmlTv(feedUrl, nowMs / 1000L) }.getOrDefault(emptyMap())
                    if (parsed.isNotEmpty()) break
                }
                parsed
            }
        }

        if (downloaded.isNotEmpty()) {
            memoryIndex = downloaded
            lastLoadedAtMs = nowMs
            lastLoadedSourceId = currentSource.id
            lastLoadedWindowHours = currentHours
            writeDiskCache(downloaded, nowMs)
        }
        return@withLock memoryIndex
    }

    private fun downloadAndParseXmlTv(
        feedUrl: String,
        nowSec: Long,
        unboundedFuture: Boolean = false,
        onlyForChannelKeys: Set<String>? = null,
    ): Map<String, List<CachedProgramme>> {
        val windowStart = nowSec - 1_800L
        val windowEnd = if (unboundedFuture || windowHours >= PROVIDER_MAX_WINDOW_HOURS) {
            Long.MAX_VALUE
        } else {
            nowSec + windowHours.toLong() * 3_600L
        }

        val conn = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "LoeweRemote/1.0")
            setRequestProperty("Connection", "close")
        }

        return try {
            if (conn.responseCode !in 200..299) return emptyMap()
            val stream = BufferedInputStream(GZIPInputStream(conn.inputStream), 32 * 1024)
            stream.use { input ->
                val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
                val parser = factory.newPullParser()
                parser.setInput(input, "UTF-8")

                val idToDisplay = HashMap<String, String>(512)
                val byNormKey = HashMap<String, MutableList<CachedProgramme>>(256)

                var eventType = parser.eventType
                var currentChannelId: String? = null
                var inProgramme = false
                var progChannelId = ""
                var progStart = 0L
                var progEnd = 0L
                var progTitle = ""
                var progDesc = ""
                var progImageUrl = ""

                while (eventType != XmlPullParser.END_DOCUMENT) {
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            when (parser.name) {
                                "channel" -> {
                                    currentChannelId = parser.getAttributeValue(null, "id")?.trim()
                                }
                                "display-name" -> {
                                    if (currentChannelId != null && !idToDisplay.containsKey(currentChannelId)) {
                                        val txt = runCatching { parser.nextText().trim() }.getOrDefault("")
                                        if (txt.isNotBlank()) idToDisplay[currentChannelId] = txt
                                    }
                                }
                                "programme" -> {
                                    val startStr = parser.getAttributeValue(null, "start").orEmpty()
                                    val stopStr = parser.getAttributeValue(null, "stop").orEmpty()
                                    val chId = parser.getAttributeValue(null, "channel")?.trim().orEmpty()
                                    val s = parseXmlTvTimestamp(startStr)
                                    val e = parseXmlTvTimestamp(stopStr)
                                    val channelMatchesFilter = if (onlyForChannelKeys == null) {
                                        true
                                    } else {
                                        val disp = idToDisplay[chId].orEmpty()
                                        val k1 = normalizeChannelKey(disp)
                                        val k2 = normalizeChannelKey(chId.substringBeforeLast('.'))
                                        k1 in onlyForChannelKeys || k2 in onlyForChannelKeys ||
                                            onlyForChannelKeys.any { t ->
                                                (k1.isNotBlank() && (k1.contains(t) || t.contains(k1))) ||
                                                    (k2.isNotBlank() && (k2.contains(t) || t.contains(k2)))
                                            }
                                    }
                                    if (channelMatchesFilter && s != null && e != null && e > windowStart && s < windowEnd && chId.isNotBlank()) {
                                        inProgramme = true
                                        progChannelId = chId
                                        progStart = s
                                        progEnd = e
                                        progTitle = ""
                                        progDesc = ""
                                        progImageUrl = ""
                                    } else {
                                        inProgramme = false
                                    }
                                }
                                "title" -> {
                                    if (inProgramme && progTitle.isBlank()) {
                                        progTitle = runCatching { parser.nextText().trim() }.getOrDefault("")
                                    }
                                }
                                "desc" -> {
                                    if (inProgramme && progDesc.isBlank()) {
                                        progDesc = runCatching { parser.nextText().trim() }.getOrDefault("")
                                            .replace("\\n", " ")
                                            .replace(Regex("\\s+"), " ")
                                            .take(400)
                                    }
                                }
                                "icon", "image", "poster" -> {
                                    val attrSrc = parser.getAttributeValue(null, "src")?.trim().orEmpty()
                                    if (!inProgramme && currentChannelId != null && parser.name == "icon") {
                                        recordStationLogo(
                                            channelId = currentChannelId,
                                            displayName = idToDisplay[currentChannelId],
                                            rawSrc = attrSrc,
                                        )
                                    } else if (inProgramme && progImageUrl.isBlank()) {
                                        val candidate = if (attrSrc.isNotBlank()) {
                                            attrSrc
                                        } else if (parser.name != "icon") {
                                            runCatching { parser.nextText().trim() }.getOrDefault("")
                                        } else {
                                            ""
                                        }
                                        val normalized = normalizeArtworkUrl(candidate)
                                        if (normalized.isNotBlank()) {
                                            progImageUrl = normalized
                                        }
                                    }
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            when (parser.name) {
                                "channel" -> currentChannelId = null
                                "programme" -> {
                                    if (inProgramme && progTitle.isNotBlank()) {
                                        val display = idToDisplay[progChannelId]
                                            ?: progChannelId.substringBeforeLast('.').replace('.', ' ')
                                        val normKey = normalizeChannelKey(display)
                                        val normIdKey = normalizeChannelKey(progChannelId.substringBeforeLast('.'))
                                        val entry = CachedProgramme(
                                            channelId = progChannelId,
                                            channelDisplayName = display,
                                            title = progTitle,
                                            description = progDesc,
                                            startEpochSec = progStart,
                                            endEpochSec = progEnd,
                                            imageUrl = progImageUrl,
                                        )
                                        if (normKey.isNotBlank()) {
                                            byNormKey.getOrPut(normKey) { mutableListOf() }.add(entry)
                                        }
                                        if (normIdKey.isNotBlank() && normIdKey != normKey) {
                                            byNormKey.getOrPut(normIdKey) { mutableListOf() }.add(entry)
                                        }
                                    }
                                    inProgramme = false
                                }
                            }
                        }
                    }
                    eventType = parser.next()
                }
                byNormKey
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun readDiskCache(
        nowMs: Long,
        expectedSourceId: String,
        minWindowHours: Int,
    ): Map<String, List<CachedProgramme>>? {
        val file = cacheFile() ?: return null
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val savedAt = root.optLong("savedAtMs", 0L)
            if (nowMs - savedAt > CACHE_TTL_MS) return null
            val savedSource = root.optString("sourceId", "")
            val savedHours = root.optInt("windowHours", 0)
            if (savedSource.isNotBlank() && savedSource != expectedSourceId) return null
            if (savedHours in 1 until minWindowHours) return null
            val channelsObj = root.optJSONObject("channels") ?: return null
            val result = HashMap<String, List<CachedProgramme>>(channelsObj.length())
            val keys = channelsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val arr = channelsObj.optJSONArray(key) ?: continue
                val list = ArrayList<CachedProgramme>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list += CachedProgramme(
                        channelId = o.optString("id"),
                        channelDisplayName = o.optString("ch"),
                        title = o.optString("t"),
                        description = o.optString("d"),
                        startEpochSec = o.optLong("s"),
                        endEpochSec = o.optLong("e"),
                        imageUrl = normalizeArtworkUrl(o.optString("img")),
                    )
                }
                if (list.isNotEmpty()) result[key] = list
            }
            result
        }.getOrNull()
    }

    private fun writeDiskCache(index: Map<String, List<CachedProgramme>>, nowMs: Long) {
        val file = cacheFile() ?: return
        val budgetBytes = maxCacheBytes.coerceAtLeast(256L * 1024L)
        val nowSec = nowMs / 1000L
        val maxEndSec = if (windowHours >= PROVIDER_MAX_WINDOW_HOURS) Long.MAX_VALUE else nowSec + windowHours.toLong() * 3_600L
        runCatching {
            val root = JSONObject()
            root.put("savedAtMs", nowMs)
            root.put("sourceId", activeSource.id)
            root.put("windowHours", windowHours)
            val channelsObj = JSONObject()
            var estimatedBytes = 96L
            val maxItemsPerChannel = if (windowHours >= PROVIDER_MAX_WINDOW_HOURS) 350 else (windowHours * 2).coerceIn(30, 180)
            for ((key, progs) in index) {
                if (estimatedBytes >= budgetBytes) break
                val arr = JSONArray()
                val filtered = progs
                    .filter { it.endEpochSec > nowSec - 120L && it.startEpochSec <= maxEndSec }
                    .sortedBy { it.startEpochSec }
                    .take(maxItemsPerChannel)
                if (filtered.isEmpty()) continue
                var channelBytes = key.length + 12L
                for (p in filtered) {
                    val obj = JSONObject()
                        .put("id", p.channelId)
                        .put("ch", p.channelDisplayName)
                        .put("t", p.title)
                        .put("d", p.description)
                        .put("s", p.startEpochSec)
                        .put("e", p.endEpochSec)
                    if (p.imageUrl.isNotBlank()) {
                        obj.put("img", p.imageUrl)
                    }
                    val entrySize = obj.toString().toByteArray(Charsets.UTF_8).size + 2L
                    if (estimatedBytes + channelBytes + entrySize > budgetBytes) break
                    arr.put(obj)
                    channelBytes += entrySize
                }
                if (arr.length() > 0) {
                    channelsObj.put(key, arr)
                    estimatedBytes += channelBytes
                }
            }
            root.put("channels", channelsObj)
            val bytes = root.toString().toByteArray(Charsets.UTF_8)
            if (bytes.size <= budgetBytes) {
                file.writeBytes(bytes)
            } else {
                // Sicherheitsnetz: falls Overhead knapp darüber liegt, nur sichere Teilmenge schreiben
                file.writeBytes(bytes.copyOf(0))
                file.delete()
            }
        }
        writeStationLogosDiskCache()
    }

    private fun stationLogoCacheFile(): File? = cacheDir?.let { dir ->
        // Veralteten v1-Logo-Cache (mit nologo.png / .de-Suffix-Fehlzuordnungen) bereinigen
        runCatching {
            val legacy = File(dir, "epg_station_logos_v1.json")
            if (legacy.exists()) legacy.delete()
        }
        File(dir, "epg_station_logos_v2.json")
    }

    private fun writeStationLogosDiskCache() {
        val f = stationLogoCacheFile() ?: return
        if (stationLogoUrls.isEmpty()) return
        runCatching {
            val obj = JSONObject()
            stationLogoUrls.entries.take(2_000).forEach { (k, v) ->
                if (isValidStationLogoUrl(v)) obj.put(k, v)
            }
            f.writeText(obj.toString(), Charsets.UTF_8)
        }
    }

    private fun loadStationLogosDiskCache() {
        val f = stationLogoCacheFile() ?: return
        if (!f.exists()) return
        runCatching {
            val obj = JSONObject(f.readText(Charsets.UTF_8))
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k).trim()
                if (k.isNotBlank() && isValidStationLogoUrl(v)) {
                    stationLogoUrls[k] = v
                }
            }
        }
    }

    private fun cacheFile(): File? = cacheDir?.let { dir ->
        // Veralteten v1-Cache ohne Sendungsbilder (img) automatisch bereinigen
        runCatching {
            val legacy = File(dir, "external_epg_cache_v1.json")
            if (legacy.exists()) legacy.delete()
        }
        File(dir, "external_epg_cache_v2.json")
    }

    private fun matchChannelProgrammes(
        index: Map<String, List<CachedProgramme>>,
        caption: String,
    ): List<CachedProgramme> {
        val target = normalizeChannelKey(caption)
        if (target.isBlank()) return emptyList()
        index[target]?.let { return it }

        // Bekannte deutsche Sender-Aliase
        val alias = CHANNEL_ALIASES[target]
        if (alias != null) {
            index[alias]?.let { return it }
        }

        // Prefix-/Teilmatch (z. B. "brfernsehensued" <-> "brfernsehen", "wdrkoeln" <-> "wdr")
        val bestKey = index.keys
            .filter { k -> k.length >= 2 && (k.startsWith(target) || target.startsWith(k)) }
            .minByOrNull { kotlin.math.abs(it.length - target.length) }
        return bestKey?.let { index[it] }.orEmpty()
    }

    companion object {
        private const val CACHE_TTL_MS = 4L * 60L * 60L * 1000L // 4 Stunden Puffer
        private const val STATION_LOGO_CACHE_TTL_MS = 24L * 60L * 60L * 1000L // 24 Stunden für Senderlogo-Index
        private const val EXTENDED_CACHE_TTL_MS = 15L * 60L * 1000L // 15 Min für Sender-Vollliste (+10 Nachladen)
        const val DEFAULT_MAX_CACHE_MB: Int = 15
        const val DEFAULT_WINDOW_HOURS: Int = 24
        const val PROVIDER_MAX_WINDOW_HOURS: Int = 336

        private val XMLTV_FEED_URLS = listOf(
            "https://epgshare01.online/epgshare01/epg_ripper_DE1.xml.gz",
            "https://www.open-epg.com/files/germany.xml.gz",
        )

        private val XMLTV_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z", Locale.ROOT)

        private val COUNTRY_SUFFIX_REGEX = Regex("\\.(de|at|ch|uk|ie|fr|es|it|jp|nl|be|pl|com|org|net)$", RegexOption.IGNORE_CASE)

        fun stripCountrySuffix(raw: String): String =
            raw.trim().replace(COUNTRY_SUFFIX_REGEX, "").trim()

        /**
         * Filtert bekannte Platzhalter-Icons von EPG-Anbietern heraus (`nologo.png`, generisches `1700.png`).
         */
        fun isValidStationLogoUrl(url: String?): Boolean {
            val clean = url?.trim().orEmpty()
            if (clean.isBlank()) return false
            if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
                return false
            }
            val lower = clean.lowercase(Locale.ROOT)
            if (lower.endsWith("/nologo.png") || lower.endsWith("nologo.png") || lower.contains("placeholder")) {
                return false
            }
            // Bekanntes generisches Platzhalter-Icon auf open-epg.com/germany.xml.gz für fremde AT/CH-Sender
            if (lower == "https://images.open-epg.com/1700.png" || lower == "http://images.open-epg.com/1700.png") {
                return false
            }
            return true
        }

        fun parseXmlTvTimestamp(raw: String): Long? {
            val clean = raw.trim()
            if (clean.length < 14) return null
            val normalized = if (clean.contains(' ')) clean else "${clean.take(14)} +0000"
            return runCatching { OffsetDateTime.parse(normalized, XMLTV_FORMATTER).toEpochSecond() }.getOrNull()
        }

        fun normalizeArtworkUrl(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isBlank()) return ""
            return when {
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.startsWith("http://img.tvspielfilm.de/", ignoreCase = true) ->
                    "https://" + trimmed.removePrefix("http://").removePrefix("HTTP://")
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed
                trimmed.startsWith("//") -> "https:$trimmed"
                else -> ""
            }
        }

        fun normalizeChannelKey(raw: String): String = raw
            .lowercase(Locale.ROOT)
            .replace("ä", "ae")
            .replace("ö", "oe")
            .replace("ü", "ue")
            .replace("ß", "ss")
            .replace(Regex("\\b(hd|uhd|4k|sd|tv|de|at|ch|austria|schweiz|sued|nord|fernsehen|koeln|hamburg|niedersachsen|berlin|brandenburg)\\b"), "")
            .replace(Regex("[^a-z0-9]"), "")

        private val CHANNEL_ALIASES = mapOf(
            "ard" to "daserste",
            "daserste" to "daserste",
            "rtl2" to "rtlzwei",
            "rtlzwei" to "rtlzwei",
            "kabel1" to "kabeleins",
            "kabeleins" to "kabeleins",
            "pro7" to "prosieben",
            "prosieben" to "prosieben",
            "sat1" to "sat1",
            "br" to "brfernsehen",
            "brsued" to "brfernsehen",
            "n24" to "welt",
            "ntv" to "ntv",
            "srtl" to "superrtl",
        )
    }
}
