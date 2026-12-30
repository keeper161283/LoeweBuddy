package de.loewe.remote.data.network

import de.loewe.remote.data.soap.LoeweXmlSupport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Repräsentiert eine auf dem Loewe TV verfügbare Smart-TV-App (DIAL 2.1 oder SOAP ZapToApplication / Browser).
 */
data class LoeweTvApp(
    val id: String,
    val name: String,
    val shortBadge: String,
    val accentHex: Long,
    val dialAppName: String? = null,
    val dialInstalled: Boolean = false,
    val dialRunning: Boolean = false,
    val dialAllowStop: Boolean = false,
    val soapApplication: String = "browser",
    val defaultContentUri: String = "",
    val supportsSearchOrVideo: Boolean = false,
    val isDiscoveredFromTv: Boolean = false,
) {
    val isYouTube: Boolean get() = id == ID_YOUTUBE
    val isBrowser: Boolean get() = id == ID_BROWSER

    companion object {
        const val ID_YOUTUBE = "youtube"
        const val ID_ARD = "ard_mediathek"
        const val ID_ZDF = "zdf_mediathek"
        const val ID_ARTE = "arte"
        const val ID_TIDAL = "tidal"
        const val ID_BROWSER = "browser"
        const val ID_HBBTV = "hbbtv"

        /**
         * Kuratierte Basis-Apps für Loewe OS 4 / OS 5 (SL3xx / SL4xx / SL5xx).
         * Werden beim Abfragen mit den tatsächlich erkannten DIAL-Apps (Port 3333) angereichert.
         */
        fun defaultLoeweCatalog(): List<LoeweTvApp> = listOf(
            LoeweTvApp(
                id = ID_YOUTUBE,
                name = "YouTube",
                shortBadge = "YT",
                accentHex = 0xFFE53935L,
                dialAppName = "YouTube",
                soapApplication = "",
                defaultContentUri = "",
                supportsSearchOrVideo = true,
            ),
            LoeweTvApp(
                id = ID_ARD,
                name = "ARD Mediathek",
                shortBadge = "ARD",
                accentHex = 0xFF5FA8D3L,
                dialAppName = "ARD",
                soapApplication = "browser",
                defaultContentUri = "https://www.ardmediathek.de",
                supportsSearchOrVideo = true,
            ),
            LoeweTvApp(
                id = ID_ZDF,
                name = "ZDF Mediathek",
                shortBadge = "ZDF",
                accentHex = 0xFFFA7D19L,
                dialAppName = "ZDF",
                soapApplication = "browser",
                defaultContentUri = "https://www.zdf.de",
                supportsSearchOrVideo = true,
            ),
            LoeweTvApp(
                id = ID_ARTE,
                name = "ARTE",
                shortBadge = "ARTE",
                accentHex = 0xFFFA481CL,
                dialAppName = "Arte",
                soapApplication = "browser",
                defaultContentUri = "https://www.arte.tv/de/",
                supportsSearchOrVideo = false,
            ),
            LoeweTvApp(
                id = ID_TIDAL,
                name = "TIDAL",
                shortBadge = "TIDAL",
                accentHex = 0xFFECEFF1L,
                dialAppName = "TIDAL",
                soapApplication = "browser",
                defaultContentUri = "https://listen.tidal.com",
                supportsSearchOrVideo = false,
            ),
            LoeweTvApp(
                id = ID_BROWSER,
                name = "TV-Browser",
                shortBadge = "WEB",
                accentHex = 0xFF7CB7E6L,
                dialAppName = null,
                soapApplication = "browser",
                defaultContentUri = "",
                supportsSearchOrVideo = true,
            ),
            LoeweTvApp(
                id = ID_HBBTV,
                name = "HbbTV / Red Button",
                shortBadge = "HBB",
                accentHex = 0xFFD9383AL,
                dialAppName = null,
                soapApplication = "hbbtv",
                defaultContentUri = "",
                supportsSearchOrVideo = false,
            ),
        )
    }
}

data class YouTubeSearchItem(
    val videoId: String,
    val title: String,
    val channelName: String = "",
    val duration: String = "",
    val thumbnailUrl: String = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg",
)

data class YouTubePlayResult(
    val videoId: String,
    val usedExistingSession: Boolean,
    val viaLounge: Boolean,
    val queuedOnly: Boolean = false,
    val screenId: String? = null,
)

interface LoeweTvAppsGateway {
    suspend fun discoverTvApps(host: String): List<LoeweTvApp>
    suspend fun launchDialApp(host: String, dialAppName: String, postBody: String = ""): Result<Unit>
    suspend fun stopDialApp(host: String, dialAppName: String): Result<Unit>
    suspend fun searchYouTube(query: String, maxResults: Int = 8): List<YouTubeSearchItem>
    suspend fun ensureDialAppRunning(
        host: String,
        dialAppName: String,
        knownScreenId: String? = null,
    ): Result<Boolean> =
        launchDialApp(host, dialAppName, "").map { false }
    suspend fun isDialAppCurrentlyRunning(
        host: String,
        dialAppName: String,
        knownScreenId: String? = null,
    ): Boolean? = null
    suspend fun playYouTubeVideo(
        host: String,
        videoId: String,
        dialAppName: String = "YouTube",
        addToQueueOnly: Boolean = false,
        knownScreenId: String? = null,
        startTimeSeconds: Int = 0,
    ): Result<YouTubePlayResult> =
        launchDialApp(
            host,
            dialAppName,
            if (startTimeSeconds > 0) "v=$videoId&t=$startTimeSeconds" else "v=$videoId",
        ).map {
            YouTubePlayResult(
                videoId = videoId,
                usedExistingSession = false,
                viaLounge = false,
                queuedOnly = addToQueueOnly,
            )
        }
}

/**
 * Kommuniziert mit dem Loewe DIAL 2.1 Server (`LoeweDialServer/1.0` auf Port `3333`,
 * `Application-URL: http://<tv-ip>:3333/loeweapps`), fragt installierte DIAL-Apps wie YouTube ab,
 * verbindet sich per YouTube DIAL `pairingCode` + Lounge/MDX (`bc/bind` → `setPlaylist` / `addVideo`)
 * für sofortige Video-Übergabe **ohne App-Neustart**, und sucht YouTube-Videos direkt für den 1-Tap-Start.
 */
class LoeweTvAppsClient(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LoeweTvAppsGateway {

    private data class YouTubeLoungeSession(
        val screenId: String,
        val loungeToken: String,
        val sid: String? = null,
        val gsessionId: String? = null,
        val rid: Int = 1,
        val ofs: Int = 0,
        val isScreenOnline: Boolean = false,
        val lastVerifiedAtMs: Long = 0L,
        val tokenFetchedAtMs: Long = System.currentTimeMillis(),
    )

    private val dialBaseUrlByHost = ConcurrentHashMap<String, String>()
    private val loungeSessionByHost = ConcurrentHashMap<String, YouTubeLoungeSession>()

    override suspend fun discoverTvApps(host: String): List<LoeweTvApp> = withContext(ioDispatcher) {
        val cleanHost = host.trim()
        val catalog = LoeweTvApp.defaultLoeweCatalog().toMutableList()
        if (cleanHost.isBlank()) return@withContext catalog

        val appBaseUrl = resolveDialApplicationUrl(cleanHost)
            ?: return@withContext catalog

        val extraDialCandidates = listOf(
            "Netflix" to ("netflix" to ("Netflix" to 0xFFE50914L)),
            "Spotify" to ("spotify" to ("Spotify" to 0xFF1DB954L)),
            "Deezer" to ("deezer" to ("Deezer" to 0xFFA238FFL)),
            "Maxdome" to ("maxdome" to ("Maxdome" to 0xFFFFC107L)),
            "Plex" to ("plex" to ("Plex" to 0xFFE5A00DL)),
            "Vimeo" to ("vimeo" to ("Vimeo" to 0xFF1AB7EAL)),
            "DisneyPlus" to ("disney_plus" to ("Disney+" to 0xFF113CCFL)),
            "DAZN" to ("dazn" to ("DAZN" to 0xFFF8F8F8L)),
        )

        val dialNamesToProbe = buildList {
            catalog.mapNotNull { it.dialAppName }.forEach { add(it) }
            extraDialCandidates.forEach { add(it.first) }
        }.distinct()

        val probeResults = coroutineScope {
            dialNamesToProbe.map { dialName ->
                async { dialName to probeSingleDialApp(appBaseUrl, dialName) }
            }.awaitAll()
        }

        val probeByName = probeResults.mapNotNull { (name, status) ->
            status?.let { name to it }
        }.toMap()

        // 1. Katalog-Apps mit realem DIAL-Live-Status anreichern
        val updatedCatalog = catalog.map { app ->
            val matchedName = if (app.dialAppName != null && probeByName.containsKey(app.dialAppName)) {
                app.dialAppName
            } else {
                null
            }
            val live = matchedName?.let { probeByName[it] }
            if (live != null) {
                app.copy(
                    dialAppName = matchedName,
                    dialInstalled = true,
                    dialRunning = live.isRunning,
                    dialAllowStop = live.allowStop,
                    isDiscoveredFromTv = true,
                )
            } else {
                app
            }
        }.toMutableList()

        // 2. Zusätzlich auf dem TV entdeckte DIAL-Apps (z. B. Netflix, Spotify, Plex auf neueren SL-Modellen) anhängen
        val existingIds = updatedCatalog.map { it.id }.toMutableSet()
        extraDialCandidates.forEach { (dialName, meta) ->
            val live = probeByName[dialName] ?: return@forEach
            val (id, nameAndColor) = meta
            if (existingIds.add(id)) {
                updatedCatalog += LoeweTvApp(
                    id = id,
                    name = nameAndColor.first,
                    shortBadge = nameAndColor.first.take(5).uppercase(),
                    accentHex = nameAndColor.second,
                    dialAppName = dialName,
                    dialInstalled = true,
                    dialRunning = live.isRunning,
                    dialAllowStop = live.allowStop,
                    soapApplication = "browser",
                    defaultContentUri = "",
                    supportsSearchOrVideo = false,
                    isDiscoveredFromTv = true,
                )
            }
        }

        // Live-verifizierte DIAL-Apps zuerst sortieren
        updatedCatalog.sortedByDescending { it.dialInstalled }
    }

    override suspend fun launchDialApp(
        host: String,
        dialAppName: String,
        postBody: String,
    ): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val baseUrl = resolveDialApplicationUrl(host.trim())
                ?: "http://${host.trim()}:3333/loeweapps"
            val targetUrl = "${baseUrl.trimEnd('/')}/${dialAppName.trim()}"
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 2_500
                readTimeout = 4_000
                doOutput = true
                setRequestProperty("Content-Type", "text/plain; charset=UTF-8")
                setRequestProperty("Connection", "close")
            }
            try {
                val bytes = postBody.toByteArray(StandardCharsets.UTF_8)
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { out ->
                    if (bytes.isNotEmpty()) out.write(bytes)
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("DIAL HTTP $code für $dialAppName")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    override suspend fun stopDialApp(host: String, dialAppName: String): Result<Unit> = withContext(ioDispatcher) {
        val cleanHost = host.trim()
        runCatching {
            val baseUrl = resolveDialApplicationUrl(cleanHost)
                ?: "http://$cleanHost:3333/loeweapps"
            val targetUrl = "${baseUrl.trimEnd('/')}/${dialAppName.trim()}/run"
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = 2_500
                readTimeout = 3_000
                setRequestProperty("Connection", "close")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299 && code != 404) {
                    error("DIAL Stop HTTP $code für $dialAppName")
                }
                if (dialAppName.equals("YouTube", ignoreCase = true)) {
                    loungeSessionByHost[cleanHost]?.let { existing ->
                        loungeSessionByHost[cleanHost] = existing.copy(
                            sid = null,
                            gsessionId = null,
                            rid = 1,
                            ofs = 0,
                            isScreenOnline = false,
                            lastVerifiedAtMs = 0L,
                        )
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * Stellt sicher, dass die DIAL-App läuft, **ohne** sie unnötig neu zu starten, falls sie bereits aktiv ist.
     * Gibt `true` zurück, wenn die App bereits lief, oder `false`, wenn sie frisch gestartet wurde.
     *
     * Hinweis für Loewe SL420 (`LoeweDialServer/1.0`): Nach einem `pairingCode`-Start meldet DIAL teils
     * fälschlich `<state>stopped</state>`, obwohl YouTube bereits läuft — deshalb prüfen wir bei YouTube
     * vorrangig den echten **Lounge-Status (`LOUNGE_SCREEN`)**.
     */
    override suspend fun ensureDialAppRunning(
        host: String,
        dialAppName: String,
        knownScreenId: String?,
    ): Result<Boolean> = withContext(ioDispatcher) {
        val cleanHost = host.trim()
        val appBaseUrl = resolveDialApplicationUrl(cleanHost) ?: "http://$cleanHost:3333/loeweapps"

        if (dialAppName.equals("YouTube", ignoreCase = true)) {
            val existingSession = resolveOrBootstrapSession(cleanHost, knownScreenId, appBaseUrl, dialAppName)
            if (existingSession != null) {
                val checked = bindOrRefreshAndCheckOnline(cleanHost, existingSession)
                if (checked != null && checked.isScreenOnline) {
                    return@withContext Result.success(true)
                }
            }
        }

        val live = probeSingleDialApp(appBaseUrl, dialAppName)
        if (live?.isRunning == true) {
            if (dialAppName.equals("YouTube", ignoreCase = true) && !live.screenId.isNullOrBlank()) {
                val existing = loungeSessionByHost[cleanHost]
                if (existing == null || existing.screenId != live.screenId) {
                    refreshLoungeToken(live.screenId)?.let { freshToken ->
                        loungeSessionByHost[cleanHost] = YouTubeLoungeSession(
                            screenId = live.screenId,
                            loungeToken = freshToken,
                        )
                    }
                }
            }
            return@withContext Result.success(true)
        }

        if (dialAppName.equals("YouTube", ignoreCase = true)) {
            val pairingCode = UUID.randomUUID().toString()
            val postRes = launchDialApp(cleanHost, dialAppName, "pairingCode=$pairingCode&theme=cl")
            if (postRes.isFailure) return@withContext Result.failure(postRes.exceptionOrNull()!!)
            pollPairingCodeForLoungeSession(cleanHost, pairingCode, maxAttempts = 8, delayMs = 900L)
            return@withContext Result.success(false)
        }

        launchDialApp(cleanHost, dialAppName, "").map { false }
    }

    /**
     * Prüft ohne App-Start, ob eine DIAL-App (insb. YouTube via DIAL + Lounge `LOUNGE_SCREEN`)
     * aktuell tatsächlich noch auf dem TV läuft. Gibt `false` zurück, sobald der Benutzer die App
     * am TV verlassen hat, damit die Kachel in Loewe Buddy nicht dauerhaft als „aktiv“ hängen bleibt.
     */
    override suspend fun isDialAppCurrentlyRunning(
        host: String,
        dialAppName: String,
        knownScreenId: String?,
    ): Boolean = withContext(ioDispatcher) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) return@withContext false
        val appBaseUrl = resolveDialApplicationUrl(cleanHost) ?: "http://$cleanHost:3333/loeweapps"

        val live = probeSingleDialApp(appBaseUrl, dialAppName)
        if (live?.isRunning == true) return@withContext true

        if (dialAppName.equals("YouTube", ignoreCase = true)) {
            val existingSession = resolveOrBootstrapSession(cleanHost, knownScreenId, appBaseUrl, dialAppName)
            if (existingSession != null) {
                val checked = bindOrRefreshAndCheckOnline(cleanHost, existingSession)
                if (checked != null) {
                    return@withContext checked.isScreenOnline
                }
            }
            return@withContext false
        }

        false
    }

    /**
     * Spielt ein YouTube-Video (`setPlaylist`) oder fügt es der Warteschlange hinzu (`addVideo`)
     * direkt im Kontext der laufenden YouTube-TV-App via **YouTube DIAL 2.1 + Lounge/MDX API**.
     *
     * Verhindert das wiederholte Neustarten von YouTube auf Loewe SL3xx/SL4xx/SL5xx (inkl. Workaround
     * für den `LoeweDialServer/1.0`-Bug, bei dem DIAL nach `pairingCode`-Start weiter `stopped` meldet):
     * 1. Ist eine `screenId` bekannt (RAM-Cache oder persistiert im TV-Profil) → ZUERST direkt per
     *    YouTube Lounge `bc/bind` prüfen, ob `LOUNGE_SCREEN` online ist! Falls online → Video sofort
     *    über `setPlaylist`/`addVideo` wechseln (**0 DIAL-POSTs, KEIN App-Neustart**).
     * 2. Nur wenn `LOUNGE_SCREEN` wirklich offline ist (oder noch nie eine `screenId` gekoppelt wurde) →
     *    einmalig DIAL POST mit `pairingCode=<UUID>&theme=cl`, `screenId` cachen & an ViewModel zum
     *    Persistieren zurückgeben, dann `bc/bind` → `setPlaylist(videoId)`.
     */
    override suspend fun playYouTubeVideo(
        host: String,
        videoId: String,
        dialAppName: String,
        addToQueueOnly: Boolean,
        knownScreenId: String?,
        startTimeSeconds: Int,
    ): Result<YouTubePlayResult> = withContext(ioDispatcher) {
        val cleanHost = host.trim()
        val cleanVideoId = extractYouTubeVideoId(videoId) ?: videoId.trim()
        val safeStartSec = startTimeSeconds.coerceAtLeast(0)
        val command = if (addToQueueOnly) "addVideo" else "setPlaylist"

        runCatching {
            val appBaseUrl = resolveDialApplicationUrl(cleanHost) ?: "http://$cleanHost:3333/loeweapps"

            // 1. Schnellpfad über YouTube Lounge (UNABHÄNGIG vom fehlerhaften Loewe-DIAL-<state>!)
            val candidateSession = resolveOrBootstrapSession(cleanHost, knownScreenId, appBaseUrl, dialAppName)
            if (candidateSession != null) {
                val now = System.currentTimeMillis()
                // 1a. Frisch verifizierte aktive Session (< 30 s) -> direkt Kommando senden
                if (candidateSession.isScreenOnline &&
                    !candidateSession.sid.isNullOrBlank() &&
                    !candidateSession.gsessionId.isNullOrBlank() &&
                    (now - candidateSession.lastVerifiedAtMs) < 30_000L
                ) {
                    val afterFastCmd = sendLoungeCommand(candidateSession, command, cleanVideoId, safeStartSec)
                    if (afterFastCmd != null) {
                        loungeSessionByHost[cleanHost] = afterFastCmd.copy(
                            isScreenOnline = true,
                            lastVerifiedAtMs = System.currentTimeMillis(),
                        )
                        return@runCatching YouTubePlayResult(
                            videoId = cleanVideoId,
                            usedExistingSession = true,
                            viaLounge = true,
                            queuedOnly = addToQueueOnly,
                            screenId = afterFastCmd.screenId,
                        )
                    }
                }

                // 1b. Neu an bc/bind anmelden (Token ggf. per get_lounge_token_batch erneuern) und
                //     echten Online-Status (LOUNGE_SCREEN) ablesen — KEIN DIAL POST!
                val bound = bindOrRefreshAndCheckOnline(cleanHost, candidateSession)
                if (bound != null && bound.isScreenOnline) {
                    val afterCmd = sendLoungeCommand(bound, command, cleanVideoId, safeStartSec)
                    if (afterCmd != null) {
                        loungeSessionByHost[cleanHost] = afterCmd.copy(
                            isScreenOnline = true,
                            lastVerifiedAtMs = System.currentTimeMillis(),
                        )
                        return@runCatching YouTubePlayResult(
                            videoId = cleanVideoId,
                            usedExistingSession = true,
                            viaLounge = true,
                            queuedOnly = addToQueueOnly,
                            screenId = afterCmd.screenId,
                        )
                    }
                }
                // 1c. Wenn DIAL zusätzlich meldet, dass YouTube bereits läuft (z. B. YouTube-Startbildschirm),
                //     trotzdem direkt über die bestehende Lounge-Session senden statt die App neu zu starten!
                val liveNow = probeSingleDialApp(appBaseUrl, dialAppName)
                if (bound != null && liveNow?.isRunning == true) {
                    val afterDirect = sendLoungeCommand(bound, command, cleanVideoId, safeStartSec)
                    if (afterDirect != null) {
                        loungeSessionByHost[cleanHost] = afterDirect.copy(
                            isScreenOnline = true,
                            lastVerifiedAtMs = System.currentTimeMillis(),
                        )
                        return@runCatching YouTubePlayResult(
                            videoId = cleanVideoId,
                            usedExistingSession = true,
                            viaLounge = true,
                            queuedOnly = addToQueueOnly,
                            screenId = afterDirect.screenId,
                        )
                    }
                }
            }

            // 2. Prüfen ob DIAL bereits läuft UND eine screenId liefert (z. B. nach App-Neustart ohne persistedScreenId)
            val live = probeSingleDialApp(appBaseUrl, dialAppName)
            val liveScreenId = live?.screenId?.trim()?.takeIf { it.isNotBlank() }
            if (candidateSession == null && live?.isRunning == true && liveScreenId != null) {
                val freshToken = refreshLoungeToken(liveScreenId)
                if (freshToken != null) {
                    val freshSession = YouTubeLoungeSession(screenId = liveScreenId, loungeToken = freshToken)
                    val boundLive = bindOrRefreshAndCheckOnline(cleanHost, freshSession) ?: bindLoungeSession(freshSession)
                    if (boundLive != null) {
                        val afterLive = sendLoungeCommand(boundLive, command, cleanVideoId, safeStartSec)
                        if (afterLive != null) {
                            loungeSessionByHost[cleanHost] = afterLive.copy(
                                isScreenOnline = true,
                                lastVerifiedAtMs = System.currentTimeMillis(),
                            )
                            return@runCatching YouTubePlayResult(
                                videoId = cleanVideoId,
                                usedExistingSession = true,
                                viaLounge = true,
                                queuedOnly = addToQueueOnly,
                                screenId = afterLive.screenId,
                            )
                        }
                    }
                }
            }

            // 2b. YouTube ist wirklich nicht aktiv (oder noch nie gekoppelt & ohne screenId):
            //     Falls DIAL ohne bekannte screenId 'running' meldet, einmalig sauber stoppen damit pairingCode greift
            if (candidateSession == null && live?.isRunning == true && liveScreenId == null) {
                stopDialApp(cleanHost, dialAppName)
                delay(750L)
            }

            // 3. Erststart mit DIAL pairingCode -> YouTube TV registriert sich sofort beim Lounge-Server
            val pairingCode = UUID.randomUUID().toString()
            val timeParam = if (safeStartSec > 0 && !addToQueueOnly) "&t=$safeStartSec" else ""
            val dialStart = launchDialApp(
                host = cleanHost,
                dialAppName = dialAppName,
                postBody = "pairingCode=$pairingCode&theme=cl&v=$cleanVideoId$timeParam",
            )
            if (dialStart.isFailure) {
                // Reiner nativer DIAL-Fallback ohne pairingCode (niemals TV-Browser!)
                launchDialApp(
                    host = cleanHost,
                    dialAppName = dialAppName,
                    postBody = "v=$cleanVideoId$timeParam",
                ).getOrThrow()
                return@runCatching YouTubePlayResult(
                    videoId = cleanVideoId,
                    usedExistingSession = false,
                    viaLounge = false,
                    queuedOnly = addToQueueOnly,
                    screenId = loungeSessionByHost[cleanHost]?.screenId ?: knownScreenId?.takeIf { it.isNotBlank() },
                )
            }

            val pairedSession = pollPairingCodeForLoungeSession(
                host = cleanHost,
                pairingCode = pairingCode,
                maxAttempts = 14,
                delayMs = 900L,
            )

            if (pairedSession != null) {
                val bound = bindOrRefreshAndCheckOnline(cleanHost, pairedSession) ?: bindLoungeSession(pairedSession)
                if (bound != null) {
                    val afterCmd = sendLoungeCommand(bound, command, cleanVideoId, safeStartSec)
                    if (afterCmd != null) {
                        loungeSessionByHost[cleanHost] = afterCmd.copy(
                            isScreenOnline = true,
                            lastVerifiedAtMs = System.currentTimeMillis(),
                        )
                        return@runCatching YouTubePlayResult(
                            videoId = cleanVideoId,
                            usedExistingSession = false,
                            viaLounge = true,
                            queuedOnly = addToQueueOnly,
                            screenId = afterCmd.screenId,
                        )
                    }
                }
            }

            // Fallback: Falls bereits eine permanente screenId vorlag -> kurz warten bis LOUNGE_SCREEN online geht
            val fallbackSession = loungeSessionByHost[cleanHost] ?: candidateSession
            if (fallbackSession != null) {
                repeat(8) {
                    delay(1_000L)
                    val bound = bindOrRefreshAndCheckOnline(cleanHost, fallbackSession)
                    if (bound != null && bound.isScreenOnline) {
                        val afterCmd = sendLoungeCommand(bound, command, cleanVideoId, safeStartSec)
                        if (afterCmd != null) {
                            loungeSessionByHost[cleanHost] = afterCmd.copy(
                                isScreenOnline = true,
                                lastVerifiedAtMs = System.currentTimeMillis(),
                            )
                            return@runCatching YouTubePlayResult(
                                videoId = cleanVideoId,
                                usedExistingSession = false,
                                viaLounge = true,
                                queuedOnly = addToQueueOnly,
                                screenId = afterCmd.screenId,
                            )
                        }
                    }
                }
            }

            YouTubePlayResult(
                videoId = cleanVideoId,
                usedExistingSession = false,
                viaLounge = false,
                queuedOnly = addToQueueOnly,
                screenId = loungeSessionByHost[cleanHost]?.screenId ?: knownScreenId?.takeIf { it.isNotBlank() },
            )
        }
    }

    private fun resolveOrBootstrapSession(
        cleanHost: String,
        knownScreenId: String?,
        appBaseUrl: String,
        dialAppName: String,
    ): YouTubeLoungeSession? {
        loungeSessionByHost[cleanHost]?.let { return it }

        val candidateId = knownScreenId?.trim()?.takeIf { it.isNotBlank() }
            ?: probeSingleDialApp(appBaseUrl, dialAppName)?.screenId
            ?: return null

        val freshToken = refreshLoungeToken(candidateId) ?: return null
        val bootstrapped = YouTubeLoungeSession(
            screenId = candidateId,
            loungeToken = freshToken,
        )
        loungeSessionByHost[cleanHost] = bootstrapped
        return bootstrapped
    }

    private fun bindOrRefreshAndCheckOnline(
        cleanHost: String,
        initial: YouTubeLoungeSession,
    ): YouTubeLoungeSession? {
        var bound = bindLoungeSession(initial)
        if (bound == null) {
            val freshToken = refreshLoungeToken(initial.screenId) ?: return null
            val refreshed = initial.copy(
                loungeToken = freshToken,
                sid = null,
                gsessionId = null,
                rid = 1,
                ofs = 0,
                tokenFetchedAtMs = System.currentTimeMillis(),
            )
            bound = bindLoungeSession(refreshed) ?: return null
        }
        loungeSessionByHost[cleanHost] = bound
        return bound
    }

    private suspend fun pollPairingCodeForLoungeSession(
        host: String,
        pairingCode: String,
        maxAttempts: Int,
        delayMs: Long,
    ): YouTubeLoungeSession? {
        repeat(maxAttempts) {
            delay(delayMs)
            val pair = fetchLoungeScreenByPairingCode(pairingCode)
            if (pair != null) {
                val session = YouTubeLoungeSession(
                    screenId = pair.first,
                    loungeToken = pair.second,
                )
                loungeSessionByHost[host] = session
                return session
            }
        }
        return null
    }

    private fun fetchLoungeScreenByPairingCode(pairingCode: String): Pair<String, String>? = runCatching {
        val url = "https://www.youtube.com/api/lounge/pairing/get_screen?pairing_code=${URLEncoder.encode(pairingCode, StandardCharsets.UTF_8.name())}"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 3_000
            readTimeout = 4_000
            setRequestProperty("Connection", "close")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val body = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { it.readText() }
            parseLoungeScreenJson(body)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun refreshLoungeToken(screenId: String): String? = runCatching {
        val url = "https://www.youtube.com/api/lounge/pairing/get_lounge_token_batch"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 3_000
            readTimeout = 4_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("Connection", "close")
        }
        try {
            val payload = "screen_ids=${URLEncoder.encode(screenId, StandardCharsets.UTF_8.name())}"
            val bytes = payload.toByteArray(StandardCharsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            if (conn.responseCode !in 200..299) return@runCatching null
            val body = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { it.readText() }
            parseLoungeTokenBatchJson(body)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun bindLoungeSession(session: YouTubeLoungeSession): YouTubeLoungeSession? = runCatching {
        val encToken = URLEncoder.encode(session.loungeToken, StandardCharsets.UTF_8.name())
        val url = "https://www.youtube.com/api/lounge/bc/bind?" +
            "device=REMOTE_CONTROL&id=loewe-buddy-android&name=LoeweBuddy&mdx-version=3&" +
            "pairing_type=cast&app=android-phone-13.14.55&CVER=1&VER=8&v=2&RID=1&loungeIdToken=$encToken"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 3_500
            readTimeout = 5_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("Connection", "close")
        }
        try {
            val bytes = "count=0".toByteArray(StandardCharsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            if (conn.responseCode !in 200..299) return@runCatching null
            val body = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { it.readText() }
            val (sid, gsid) = parseLoungeBindResponse(body) ?: return@runCatching null
            val screenOnline = parseLoungeScreenOnline(body)
            session.copy(
                sid = sid,
                gsessionId = gsid,
                rid = 2,
                ofs = 0,
                isScreenOnline = screenOnline,
                lastVerifiedAtMs = System.currentTimeMillis(),
            )
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun sendLoungeCommand(
        session: YouTubeLoungeSession,
        command: String,
        videoId: String,
        startTimeSeconds: Int = 0,
    ): YouTubeLoungeSession? = runCatching {
        val sid = session.sid ?: return@runCatching null
        val gsid = session.gsessionId ?: return@runCatching null
        val encToken = URLEncoder.encode(session.loungeToken, StandardCharsets.UTF_8.name())
        val encSid = URLEncoder.encode(sid, StandardCharsets.UTF_8.name())
        val encGsid = URLEncoder.encode(gsid, StandardCharsets.UTF_8.name())
        val encVid = URLEncoder.encode(videoId, StandardCharsets.UTF_8.name())
        val safeStartSec = startTimeSeconds.coerceAtLeast(0)
        val url = "https://www.youtube.com/api/lounge/bc/bind?" +
            "device=REMOTE_CONTROL&id=loewe-buddy-android&name=LoeweBuddy&mdx-version=3&" +
            "pairing_type=cast&app=android-phone-13.14.55&CVER=1&VER=8&v=2&" +
            "RID=${session.rid}&SID=$encSid&gsessionid=$encGsid&loungeIdToken=$encToken"
        val formBody = if (command == "addVideo") {
            "count=1&ofs=${session.ofs}&req0__sc=addVideo&req0_videoId=$encVid"
        } else {
            "count=1&ofs=${session.ofs}&req0__sc=setPlaylist&req0_videoId=$encVid&req0_currentTime=$safeStartSec&req0_currentIndex=0&req0_videoIds=$encVid"
        }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 3_500
            readTimeout = 5_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("Connection", "close")
        }
        try {
            val bytes = formBody.toByteArray(StandardCharsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            if (conn.responseCode !in 200..299) return@runCatching null
            runCatching { conn.inputStream.use { it.readBytes() } }
            session.copy(rid = session.rid + 1, ofs = session.ofs + 1)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    override suspend fun searchYouTube(query: String, maxResults: Int): List<YouTubeSearchItem> = withContext(ioDispatcher) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        // Falls direkt ein YouTube-Link oder eine Video-ID eingegeben wurde -> sofort als Einzeltreffer zurückgeben
        extractYouTubeVideoId(clean)?.let { directId ->
            return@withContext listOf(
                YouTubeSearchItem(
                    videoId = directId,
                    title = "YouTube Video ($directId)",
                    channelName = "Direktlink",
                ),
            )
        }

        val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name())
        val url = "https://www.youtube.com/results?search_query=$encoded&hl=de&gl=DE"
        val html = runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 6_000
                instanceFollowRedirects = true
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
                )
                setRequestProperty("Accept-Language", "de-DE,de;q=0.9,en;q=0.8")
                setRequestProperty("Cookie", "CONSENT=YES+cb.20230531-04-p0.de+FX+908")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching ""
                BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault("")

        if (html.isBlank()) return@withContext emptyList()
        parseYouTubeSearchHtml(html, maxResults.coerceIn(1, 45))
    }

    private data class DialAppLiveStatus(
        val isRunning: Boolean,
        val allowStop: Boolean,
        val screenId: String? = null,
    )

    private fun resolveDialApplicationUrl(host: String): String? {
        dialBaseUrlByHost[host]?.let { return it }
        val descUrl = "http://$host:3333/dialdescription.xml"
        val resolved = runCatching {
            val conn = (URL(descUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1_500
                readTimeout = 2_000
                setRequestProperty("Connection", "close")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.getHeaderField("Application-URL")
                    ?.trim()
                    ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
        if (resolved != null) {
            dialBaseUrlByHost[host] = resolved
        }
        return resolved
    }

    private fun probeSingleDialApp(appBaseUrl: String, dialName: String): DialAppLiveStatus? = runCatching {
        val url = "${appBaseUrl.trimEnd('/')}/$dialName"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 1_200
            readTimeout = 1_800
            setRequestProperty("Connection", "close")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val xml = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { it.readText() }
            val root = LoeweXmlSupport.parseToNode(LoeweXmlSupport.sanitizeLoeweXml(xml)) ?: return@runCatching null
            val state = root.textOf("state").orEmpty().trim().lowercase()
            val optionsNode = root.findFirstDescendant("options")
            val allowStop = optionsNode?.attr("allowStop")?.equals("true", ignoreCase = true) == true
            DialAppLiveStatus(
                isRunning = state == "running",
                allowStop = allowStop,
                screenId = extractDialScreenId(xml),
            )
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    companion object {
        private val YT_VIDEO_URL_REGEX = Regex(
            """(?:youtube\.com/(?:watch\?(?:.*&)?v=|shorts/|embed/|live/)|youtu\.be/)([A-Za-z0-9_-]{11})""",
            RegexOption.IGNORE_CASE,
        )
        private val YT_START_TIME_REGEX = Regex(
            """[?&#](?:t|start)=((?:\d+h)?(?:\d+m)?(?:\d+s?))""",
            RegexOption.IGNORE_CASE,
        )
        private val YT_RAW_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
        private val YT_RENDERER_REGEX = Regex(
            """"videoRenderer":\{"videoId":"([A-Za-z0-9_-]{11})".*?"title":\{"runs":\[\{"text":"((?:\\.|[^"\\])+)"\}""",
        )
        private val YT_CHANNEL_REGEX = Regex(
            """"ownerText":\{"runs":\[\{"text":"((?:\\.|[^"\\])+)"""",
        )
        private val YT_DURATION_REGEX = Regex(
            """"lengthText":\{[^}]*"simpleText":"([^"]+)"""",
        )
        private val LOUNGE_SCREEN_ID_REGEX = Regex(""""screenId"\s*:\s*"([^"]+)"""")
        private val LOUNGE_TOKEN_REGEX = Regex(""""loungeToken"\s*:\s*"([^"]+)"""")
        private val LOUNGE_BIND_SID_REGEX = Regex("""\["c"\s*,\s*"([^"]+)"""")
        private val LOUNGE_BIND_GSID_REGEX = Regex("""\["S"\s*,\s*"([^"]+)"""")
        private val DIAL_SCREEN_ID_XML_REGEX = Regex("""<[^:>]*:?screenId[^>]*>([^<]+)<""", RegexOption.IGNORE_CASE)

        fun extractDialScreenId(xml: String): String? =
            DIAL_SCREEN_ID_XML_REGEX.find(xml)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }

        fun parseLoungeScreenJson(json: String): Pair<String, String>? {
            val sid = LOUNGE_SCREEN_ID_REGEX.find(json)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val tok = LOUNGE_TOKEN_REGEX.find(json)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (sid.isBlank() || tok.isBlank()) return null
            return sid to tok
        }

        fun parseLoungeTokenBatchJson(json: String): String? =
            LOUNGE_TOKEN_REGEX.find(json)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }

        fun parseLoungeBindResponse(body: String): Pair<String, String>? {
            val sid = LOUNGE_BIND_SID_REGEX.find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val gsid = LOUNGE_BIND_GSID_REGEX.find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (sid.isBlank() || gsid.isBlank()) return null
            return sid to gsid
        }

        /**
         * Prüft anhand der `bc/bind`-Antwort (`loungeStatus`), ob die YouTube-TV-App aktuell tatsächlich
         * läuft (`"type":"LOUNGE_SCREEN"`), unabhängig vom fehlerhaften Loewe-DIAL-Status.
         */
        fun parseLoungeScreenOnline(body: String): Boolean =
            body.contains("LOUNGE_SCREEN")

        /**
         * Extrahiert die 11-stellige YouTube-Video-ID aus einer beliebigen YouTube-URL oder Roh-ID.
         */
        fun extractYouTubeVideoId(input: String): String? {
            val trimmed = input.trim()
            if (trimmed.isBlank()) return null
            YT_VIDEO_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            if (YT_RAW_ID_REGEX.matches(trimmed) && !trimmed.contains(' ')) {
                // Nur als Roh-ID werten, wenn mindestens eine Ziffer oder _/- enthalten ist (vermeidet normale 11-Buchstaben-Suchwörter)
                if (trimmed.any { it.isDigit() || it == '_' || it == '-' }) return trimmed
            }
            return null
        }

        /**
         * Extrahiert optional die Startzeit in Sekunden aus einem geteilten YouTube-Link
         * (z. B. `?t=95`, `&t=1m35s`, `&t=1h2m3s`, `&start=120`).
         */
        fun extractYouTubeStartSeconds(input: String): Int {
            val raw = YT_START_TIME_REGEX.find(input)?.groupValues?.getOrNull(1)?.lowercase() ?: return 0
            raw.toIntOrNull()?.let { return it.coerceAtLeast(0) }
            val h = Regex("(\\d+)h").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val m = Regex("(\\d+)m").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val s = Regex("(\\d+)s").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            return (h * 3600 + m * 60 + s).coerceAtLeast(0)
        }

        /** Erzeugt eine kompakte YouTube-Share-URL inkl. optionalem Zeitstempel. */
        fun buildYouTubeShareUrl(videoId: String, startSeconds: Int = 0): String {
            val cleanId = videoId.trim()
            return if (startSeconds > 0) {
                "https://youtu.be/$cleanId?t=$startSeconds"
            } else {
                "https://youtu.be/$cleanId"
            }
        }

        /**
         * Erzeugt eine direkte YouTube-TV-Such-URL für den TV-Browser / `ZapToApplication`.
         */
        fun buildYouTubeSearchUri(query: String): String {
            val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
            return "https://www.youtube.com/tv#/search?q=$encoded"
        }

        /**
         * Erzeugt Such-URIs für ARD/ZDF Mediathek oder beliebige Browser-URLs.
         */
        fun buildAppSearchOrUrlUri(app: LoeweTvApp, input: String): String {
            val trimmed = input.trim()
            if (trimmed.isBlank()) return app.defaultContentUri
            if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                return trimmed
            }
            val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
            val encodedPath = encoded.replace("+", "%20")
            return when (app.id) {
                LoeweTvApp.ID_YOUTUBE -> buildYouTubeSearchUri(trimmed)
                LoeweTvApp.ID_ARD -> "https://www.ardmediathek.de/suche/$encodedPath"
                LoeweTvApp.ID_ZDF -> "https://www.zdf.de/suche?q=$encoded"
                LoeweTvApp.ID_BROWSER -> if (trimmed.contains('.') && !trimmed.contains(' ')) {
                    "https://$trimmed"
                } else {
                    "https://duckduckgo.com/?q=$encoded"
                }
                else -> app.defaultContentUri
            }
        }

        /**
         * Parst YouTube-Suchergebnisse aus der HTML-Antwort von `youtube.com/results`.
         */
        fun parseYouTubeSearchHtml(html: String, maxResults: Int = 8): List<YouTubeSearchItem> {
            val out = mutableListOf<YouTubeSearchItem>()
            val seenIds = LinkedHashSet<String>()
            val matches = YT_RENDERER_REGEX.findAll(html)
            for (m in matches) {
                val videoId = m.groupValues[1]
                if (!seenIds.add(videoId)) continue
                val title = unescapeJsonString(m.groupValues[2])
                val tailWindow = html.substring(
                    m.range.first,
                    (m.range.first + 2_200).coerceAtMost(html.length),
                )
                val channel = YT_CHANNEL_REGEX.find(tailWindow)?.groupValues?.getOrNull(1)
                    ?.let(::unescapeJsonString).orEmpty()
                val duration = YT_DURATION_REGEX.find(tailWindow)?.groupValues?.getOrNull(1).orEmpty()
                out += YouTubeSearchItem(
                    videoId = videoId,
                    title = title,
                    channelName = channel,
                    duration = duration,
                )
                if (out.size >= maxResults) break
            }
            return out
        }

        private fun unescapeJsonString(raw: String): String = raw
            .replace("\\u0026", "&")
            .replace("\\u003d", "=")
            .replace("\\u003c", "<")
            .replace("\\u003e", ">")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\/", "/")
    }
}
