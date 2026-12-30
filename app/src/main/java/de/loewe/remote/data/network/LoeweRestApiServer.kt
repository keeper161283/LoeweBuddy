package de.loewe.remote.data.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import de.loewe.remote.BuildConfig
import de.loewe.remote.MainActivity
import de.loewe.remote.data.control.LoeweQuickAction
import de.loewe.remote.data.control.LoeweQuickActionDispatcher
import de.loewe.remote.data.control.QuickActionSnapshot
import de.loewe.remote.data.diagnostics.LoeweDiagnosticCrashCollector
import de.loewe.remote.data.persistence.LoeweOfflineChannelStore
import de.loewe.remote.data.persistence.LoewePreferencesRepository
import de.loewe.remote.data.soap.ChannelItem
import de.loewe.remote.data.voice.LoeweVoiceCommand
import de.loewe.remote.data.voice.LoeweVoiceCommandParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean

data class RestHttpResponse(
    val statusCode: Int,
    val jsonBody: String,
    val contentType: String = "application/json; charset=utf-8",
)

/**
 * Schlanker, abhängigkeitsfreier lokaler HTTP/1.1 JSON REST-API-Webserver für Hausautomatisierung
 * (Home Assistant, ioBroker, Node-RED, openHAB, FHEM, Loxone etc.) inkl. bebilderter HTML-Dokumentation (`GET /`).
 *
 * Alle TVs sind eindeutig über ihre vom Nutzer frei editierbare `apiId` adressierbar
 * (z. B. `GET /api/v1/tvs/wohnzimmer/status`, `POST /api/v1/tvs/wohnzimmer/action/screen_off`).
 */
class LoeweRestApiServer(
    private val dispatcher: LoeweQuickActionDispatcher,
    private val tokenProvider: () -> String = { "" },
    private val channelsProvider: (suspend (tvApiId: String) -> List<ChannelItem>)? = null,
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    @Volatile
    var boundPort: Int = 0
        private set

    val isRunning: Boolean
        get() = running.get()

    fun start(port: Int): Result<Int> = runCatching {
        stop()
        val socket = ServerSocket().apply {
            reuseAddress = true
            bind(java.net.InetSocketAddress(port.coerceIn(1024, 65535)))
        }
        serverSocket = socket
        boundPort = socket.localPort
        running.set(true)
        val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = serverScope
        serverScope.launch {
            while (running.get()) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                serverScope.launch {
                    runCatching { handleClient(client) }.onFailure { err ->
                        LoeweDiagnosticCrashCollector.recordException(
                            tag = "RestApi.handleClient",
                            throwable = err,
                        )
                    }
                }
            }
        }
        boundPort
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        boundPort = 0
        scope?.cancel()
        scope = null
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 6_000
            val input = BufferedInputStream(client.getInputStream())
            val rawHeaderBytes = ByteArrayOutputStream()
            var prev3 = 0
            var prev2 = 0
            var prev1 = 0
            while (rawHeaderBytes.size() < 16_384) {
                val b = input.read()
                if (b < 0) break
                rawHeaderBytes.write(b)
                if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) break
                prev3 = prev2
                prev2 = prev1
                prev1 = b
            }
            val headerText = rawHeaderBytes.toString(Charsets.UTF_8.name())
            val lines = headerText.split("\r\n").filter { it.isNotBlank() }
            if (lines.isEmpty()) return

            val requestLineParts = lines[0].split(" ")
            val method = requestLineParts.getOrNull(0)?.uppercase() ?: "GET"
            val fullTarget = requestLineParts.getOrNull(1) ?: "/"

            val headers = HashMap<String, String>()
            for (i in 1 until lines.size) {
                val colon = lines[i].indexOf(':')
                if (colon > 0) {
                    headers[lines[i].substring(0, colon).trim().lowercase()] = lines[i].substring(colon + 1).trim()
                }
            }

            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 32_768) ?: 0
            val bodyText = if (contentLength > 0) {
                val buf = ByteArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val r = input.read(buf, readTotal, contentLength - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
                String(buf, 0, readTotal, Charsets.UTF_8)
            } else {
                ""
            }

            val response = if (method == "OPTIONS") {
                RestHttpResponse(200, "{\"ok\":true}")
            } else {
                routeRequest(
                    method = method,
                    target = fullTarget,
                    authHeader = headers["authorization"].orEmpty(),
                    body = bodyText,
                )
            }

            val payload = response.jsonBody.toByteArray(Charsets.UTF_8)
            val statusReason = when (response.statusCode) {
                200 -> "OK"
                400 -> "Bad Request"
                401 -> "Unauthorized"
                404 -> "Not Found"
                else -> "Internal Server Error"
            }
            val httpResp = buildString {
                append("HTTP/1.1 ").append(response.statusCode).append(' ').append(statusReason).append("\r\n")
                append("Content-Type: ").append(response.contentType).append("\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
                append("Access-Control-Allow-Headers: Content-Type, Authorization\r\n")
                append("Content-Length: ").append(payload.size).append("\r\n")
                append("Connection: close\r\n\r\n")
            }
            val out = client.getOutputStream()
            out.write(httpResp.toByteArray(Charsets.US_ASCII))
            out.write(payload)
            out.flush()
        }
    }

    /**
     * Reiner, unit-testbarer REST-Router (JSON-Antworten für alle Endpunkte).
     */
    suspend fun routeRequest(
        method: String,
        target: String,
        authHeader: String = "",
        body: String = "",
    ): RestHttpResponse {
        val qIdx = target.indexOf('?')
        val path = (if (qIdx >= 0) target.substring(0, qIdx) else target).trimEnd('/').ifBlank { "/" }
        val query = if (qIdx >= 0) parseQuery(target.substring(qIdx + 1)) else emptyMap()

        // Optionaler API-Token-Schutz (Header `Authorization: Bearer <token>` oder `?token=<token>`)
        val requiredToken = tokenProvider().trim()
        val isPublicDocsPath = path == "/" || path == "/docs" || path == "/ui" || path == "/api/v1/health"
        if (requiredToken.isNotBlank() && !isPublicDocsPath) {
            val bearer = authHeader.removePrefix("Bearer ").removePrefix("bearer ").trim()
            val queryToken = query["token"].orEmpty().trim()
            if (bearer != requiredToken && queryToken != requiredToken) {
                return RestHttpResponse(401, "{\"ok\":false,\"error\":\"Unauthorized: API token required\"}")
            }
        }

        // Bebilderte, interaktive HTML-Dokumentation & Live-Testkonsole im Loewe-os4-Design
        if (path == "/" || path == "/docs" || path == "/ui") {
            val profiles = dispatcher.listProfiles()
            val ip = resolveLocalIpv4Address()
            val port = if (boundPort > 0) boundPort else 8095
            val html = LoeweRestApiHtmlDocs.buildHtml(
                baseUrl = "http://$ip:$port",
                profiles = profiles,
                requiresToken = requiredToken.isNotBlank(),
            )
            return RestHttpResponse(
                statusCode = 200,
                jsonBody = html,
                contentType = "text/html; charset=utf-8",
            )
        }

        if (path == "/api/v1/health") {
            val profiles = dispatcher.listProfiles()
            return RestHttpResponse(
                200,
                "{\"ok\":true,\"app\":\"Loewe Buddy\",\"version\":\"${esc(BuildConfig.VERSION_NAME)}\"," +
                    "\"port\":$boundPort,\"tvCount\":${profiles.size},\"htmlDocs\":\"/\",\"docs\":\"/api/v1/docs\"}",
            )
        }

        if (path == "/api/v1/rc-codes") {
            val json = buildString {
                append("{\"ok\":true,\"rcCodes\":[")
                LoeweRestApiHtmlDocs.COMMON_RC_CODES.forEachIndexed { idx, rc ->
                    if (idx > 0) append(",")
                    append("{\"code\":").append(rc.code)
                    append(",\"name\":\"").append(esc(rc.name)).append("\"")
                    append(",\"description\":\"").append(esc(rc.desc)).append("\"}")
                }
                append("]}")
            }
            return RestHttpResponse(200, json)
        }

        if (path == "/api/v1/docs") {
            return RestHttpResponse(
                200,
                "{\"ok\":true,\"htmlDocs\":\"/\",\"endpoints\":[" +
                    "\"GET / (Bebilderte HTML-Dokumentation & Live-Konsole)\"," +
                    "\"GET /api/v1/health\"," +
                    "\"GET /api/v1/rc-codes\"," +
                    "\"GET /api/v1/tvs\"," +
                    "\"GET /api/v1/tvs/{apiId}/status\"," +
                    "\"GET /api/v1/tvs/{apiId}/channels\"," +
                    "\"POST|GET /api/v1/tvs/{apiId}/channel/{numberOrName}\"," +
                    "\"POST|GET /api/v1/tvs/{apiId}/action/{power_toggle|power_on|power_off|mute_toggle|volume_up|volume_down|screen_off|audio_only|radio_mode|tv_timer_menu|tune_fav_1|tune_fav_2}\"," +
                    "\"POST|GET /api/v1/tvs/{apiId}/key/{rcKeyCode}\"," +
                    "\"POST|GET /api/v1/tvs/{apiId}/volume/{0..99}\"," +
                    "\"POST|GET /api/v1/tvs/{apiId}/sleep/{15|30|45|60|90|120|off}\"," +
                    "\"POST|GET /api/v1/tvs/{apiId}/wol\"," +
                    "\"POST|GET /api/v1/tvs/{apiId}/osd?text=Hallo\"," +
                    "\"POST|GET /api/v1/tvs/{apiId}/zap?locator=channel://...\"," +
                    "\"POST|GET /api/v1/tvs/{apiId}/voice?q=Schalte+auf+ZDF\"" +
                    "]}",
            )
        }

        if (path == "/api/v1/tvs") {
            val profiles = dispatcher.listProfiles()
            val json = buildString {
                append("{\"ok\":true,\"tvs\":[")
                profiles.forEachIndexed { idx, tv ->
                    if (idx > 0) append(",")
                    append("{")
                    append("\"apiId\":\"").append(esc(tv.effectiveApiId)).append("\",")
                    append("\"id\":\"").append(esc(tv.id)).append("\",")
                    append("\"name\":\"").append(esc(tv.displayName)).append("\",")
                    append("\"ip\":\"").append(esc(tv.ip)).append("\",")
                    append("\"mac\":\"").append(esc(tv.macAddress)).append("\",")
                    append("\"chassis\":\"").append(esc(tv.chassis)).append("\",")
                    append("\"paired\":").append(tv.isPaired)
                    append("}")
                }
                append("]}")
            }
            return RestHttpResponse(200, json)
        }

        // /api/v1/tvs/{tvApiId}/...
        val segs = path.trim('/').split('/')
        if (segs.size >= 4 && segs[0] == "api" && segs[1] == "v1" && segs[2] == "tvs") {
            val tvApiId = decodeUrl(segs[3])
            val cmd = segs.getOrNull(4)?.lowercase().orEmpty()
            val arg = segs.getOrNull(5)?.let { decodeUrl(it) }

            return when (cmd) {
                "status" -> snapToResponse(dispatcher.loadCurrentSnapshot(tvApiId))
                "action" -> {
                    val action = LoeweQuickAction.fromWireId(arg ?: query["name"])
                        ?: return RestHttpResponse(400, "{\"ok\":false,\"error\":\"Unknown action\"}")
                    snapToResponse(dispatcher.dispatch(action, tvApiId))
                }
                "key" -> {
                    val code = (arg ?: query["code"])?.toIntOrNull()
                        ?: return RestHttpResponse(400, "{\"ok\":false,\"error\":\"Missing integer rcKeyCode\"}")
                    snapToResponse(dispatcher.sendRawKeyCode(code, tvApiId))
                }
                "volume" -> {
                    val level = (arg ?: query["level"])?.toIntOrNull()
                        ?: return RestHttpResponse(400, "{\"ok\":false,\"error\":\"Missing integer volume (0..99)\"}")
                    snapToResponse(dispatcher.setVolumePercent(level, tvApiId))
                }
                "wol" -> snapToResponse(dispatcher.sendWakeOnLan(tvApiId))
                "osd" -> {
                    val text = query["text"]?.takeIf { it.isNotBlank() }
                        ?: extractJsonString(body, "text")?.takeIf { it.isNotBlank() }
                        ?: return RestHttpResponse(400, "{\"ok\":false,\"error\":\"Missing 'text' parameter\"}")
                    snapToResponse(dispatcher.sendOsdMessage(text, tvApiId))
                }
                "zap" -> {
                    val locator = query["locator"]?.takeIf { it.isNotBlank() }
                        ?: extractJsonString(body, "locator")?.takeIf { it.isNotBlank() }
                        ?: return RestHttpResponse(400, "{\"ok\":false,\"error\":\"Missing 'locator' parameter\"}")
                    snapToResponse(dispatcher.zapToLocator(locator, tvApiId))
                }
                "channels" -> {
                    val list = channelsProvider?.invoke(tvApiId).orEmpty().take(200)
                    val json = buildString {
                        append("{\"ok\":true,\"tvApiId\":\"").append(esc(tvApiId)).append("\",\"count\":").append(list.size).append(",\"channels\":[")
                        list.forEachIndexed { idx, ch ->
                            if (idx > 0) append(",")
                            append("{\"number\":").append(ch.channelNumber ?: "null")
                            append(",\"name\":\"").append(esc(ch.caption)).append("\"")
                            append(",\"locator\":\"").append(esc(ch.locator)).append("\"}")
                        }
                        append("]}")
                    }
                    RestHttpResponse(200, json)
                }
                "channel" -> {
                    val rawQ = (arg ?: query["q"] ?: extractJsonString(body, "q"))?.trim().orEmpty()
                    if (rawQ.isBlank()) {
                        return RestHttpResponse(400, "{\"ok\":false,\"error\":\"Missing channel number or name\"}")
                    }
                    tuneChannelByQuery(rawQ, tvApiId)
                }
                "sleep" -> {
                    val raw = (arg ?: query["minutes"] ?: extractJsonString(body, "minutes"))?.trim()?.lowercase().orEmpty()
                    if (raw.isBlank()) {
                        return RestHttpResponse(400, "{\"ok\":false,\"error\":\"Missing minutes (15..120) or 'off'\"}")
                    }
                    if (raw == "off" || raw == "aus" || raw == "0" || raw == "cancel") {
                        snapToResponse(dispatcher.sendTvSleepTimerCancelMacro(tvApiId = tvApiId))
                    } else {
                        val mins = raw.toIntOrNull()
                            ?: return RestHttpResponse(400, "{\"ok\":false,\"error\":\"Invalid sleep minutes: ${esc(raw)}\"}")
                        snapToResponse(dispatcher.sendTvSleepTimerMacro(minutes = mins.coerceIn(15, 120), tvApiId = tvApiId))
                    }
                }
                "voice" -> {
                    val spoken = (query["q"] ?: extractJsonString(body, "q") ?: arg)?.trim().orEmpty()
                    if (spoken.isBlank()) {
                        return RestHttpResponse(400, "{\"ok\":false,\"error\":\"Missing 'q' voice command\"}")
                    }
                    executeVoiceViaRest(spoken, tvApiId)
                }
                else -> RestHttpResponse(404, "{\"ok\":false,\"error\":\"Unknown TV endpoint: ${esc(cmd)}\"}")
            }
        }

        return RestHttpResponse(404, "{\"ok\":false,\"error\":\"Endpoint not found\",\"path\":\"${esc(path)}\"}")
    }

    private suspend fun tuneChannelByQuery(query: String, tvApiId: String): RestHttpResponse {
        val list = channelsProvider?.invoke(tvApiId).orEmpty()
        val num = query.toIntOrNull()
        val matched = if (num != null) {
            list.firstOrNull { it.channelNumber == num }
        } else {
            val lower = query.lowercase()
            list.firstOrNull { it.caption.equals(query, ignoreCase = true) }
                ?: list.firstOrNull { it.caption.lowercase().startsWith(lower) }
                ?: list.firstOrNull { it.caption.lowercase().contains(lower) }
        }
        if (matched != null && matched.locator.isNotBlank()) {
            return snapToResponse(dispatcher.zapToLocator(matched.locator, tvApiId))
        }
        if (num != null && num in 0..9) {
            return snapToResponse(dispatcher.sendRawKeyCode(num, tvApiId))
        }
        return RestHttpResponse(404, "{\"ok\":false,\"error\":\"Channel not found: ${esc(query)}\"}")
    }

    private suspend fun executeVoiceViaRest(spoken: String, tvApiId: String): RestHttpResponse {
        return when (val cmd = LoeweVoiceCommandParser.parse(spoken)) {
            LoeweVoiceCommand.PowerOn -> {
                dispatcher.sendWakeOnLan(tvApiId)
                snapToResponse(dispatcher.dispatch(LoeweQuickAction.POWER_ON, tvApiId))
            }
            LoeweVoiceCommand.PowerOff -> snapToResponse(dispatcher.dispatch(LoeweQuickAction.POWER_OFF, tvApiId))
            LoeweVoiceCommand.MuteToggle -> snapToResponse(dispatcher.dispatch(LoeweQuickAction.MUTE_TOGGLE, tvApiId))
            is LoeweVoiceCommand.SetVolume -> snapToResponse(dispatcher.setVolumePercent(cmd.percent, tvApiId))
            is LoeweVoiceCommand.VolumeDelta -> {
                val action = if (cmd.up) LoeweQuickAction.VOLUME_UP else LoeweQuickAction.VOLUME_DOWN
                var last = dispatcher.dispatch(action, tvApiId)
                repeat((cmd.steps - 1).coerceIn(0, 3)) { last = dispatcher.dispatch(action, tvApiId) }
                snapToResponse(last)
            }
            LoeweVoiceCommand.ScreenOff -> snapToResponse(dispatcher.dispatch(LoeweQuickAction.AUDIO_ONLY, tvApiId))
            LoeweVoiceCommand.RadioMode -> snapToResponse(dispatcher.dispatch(LoeweQuickAction.RADIO_MODE, tvApiId))
            is LoeweVoiceCommand.SleepTimer -> snapToResponse(dispatcher.sendTvSleepTimerMacro(cmd.minutes, tvApiId))
            LoeweVoiceCommand.SleepTimerOff -> snapToResponse(dispatcher.sendTvSleepTimerCancelMacro(tvApiId = tvApiId))
            is LoeweVoiceCommand.ChannelByNumber -> tuneChannelByQuery(cmd.channelNumber.toString(), tvApiId)
            is LoeweVoiceCommand.ChannelByName -> tuneChannelByQuery(cmd.query, tvApiId)
            LoeweVoiceCommand.QueryStatus -> snapToResponse(dispatcher.loadCurrentSnapshot(tvApiId))
            else -> RestHttpResponse(400, "{\"ok\":false,\"error\":\"Unsupported voice command via REST: ${esc(spoken)}\"}")
        }
    }

    private fun snapToResponse(snap: QuickActionSnapshot): RestHttpResponse {
        val code = if (snap.ok) 200 else 502
        val json = buildString {
            append("{")
            append("\"ok\":").append(snap.ok).append(",")
            append("\"tvApiId\":\"").append(esc(snap.tvApiId)).append("\",")
            append("\"tvName\":\"").append(esc(snap.tvName)).append("\",")
            append("\"status\":\"").append(esc(snap.statusLine)).append("\",")
            append("\"poweredOn\":").append(snap.isPoweredOn).append(",")
            append("\"muted\":").append(snap.isMuted).append(",")
            append("\"volume\":").append(snap.volume ?: "null").append(",")
            append("\"channel\":\"").append(esc(snap.channelName)).append("\"")
            if (!snap.error.isNullOrBlank()) {
                append(",\"error\":\"").append(esc(snap.error)).append("\"")
            }
            append("}")
        }
        return RestHttpResponse(code, json)
    }

    private fun parseQuery(qs: String): Map<String, String> =
        qs.split('&').mapNotNull { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) decodeUrl(pair.substring(0, eq)) to decodeUrl(pair.substring(eq + 1)) else null
        }.toMap()

    private fun decodeUrl(s: String): String =
        runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    private fun extractJsonString(json: String, key: String): String? {
        val marker = "\"$key\""
        val idx = json.indexOf(marker)
        if (idx < 0) return null
        val colon = json.indexOf(':', idx + marker.length)
        if (colon < 0) return null
        val q1 = json.indexOf('"', colon + 1)
        if (q1 < 0) return null
        val q2 = json.indexOf('"', q1 + 1)
        if (q2 < 0) return null
        return json.substring(q1 + 1, q2)
    }

    private fun esc(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")

    companion object {
        @Volatile
        private var sharedInstance: LoeweRestApiServer? = null

        @Volatile
        private var cachedToken: String = ""

        fun updateCachedToken(token: String) {
            cachedToken = token.trim()
        }

        fun getOrCreate(context: Context): LoeweRestApiServer {
            sharedInstance?.let { return it }
            val appCtx = context.applicationContext
            val repo = LoewePreferencesRepository(appCtx)
            val created = LoeweRestApiServer(
                dispatcher = LoeweQuickActionDispatcher.create(appCtx),
                tokenProvider = { cachedToken },
                channelsProvider = { tvApiId ->
                    val settings = runCatching { repo.settingsFlow.first() }.getOrNull()
                    if (settings == null) {
                        emptyList()
                    } else {
                        val target = LoeweQuickActionDispatcher.create(appCtx).resolveTargetTv(settings, tvApiId)
                        val key = target?.id?.ifBlank { null } ?: settings.effectiveTvIp
                        LoeweOfflineChannelStore(appCtx).load(key)
                            ?.channelsByView?.values?.flatten().orEmpty()
                            .distinctBy { it.locator.ifBlank { it.caption } }
                    }
                },
            )
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching {
                    cachedToken = repo.settingsFlow.first().restApiToken.trim()
                }
            }
            sharedInstance = created
            return created
        }

        fun resolveLocalIpv4Address(): String {
            return runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                    .filter { it.isUp && !it.isLoopback }
                    .flatMap { it.inetAddresses.toList() }
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                    ?.hostAddress
            }.getOrNull() ?: "127.0.0.1"
        }
    }
}

/**
 * Crash-sicherer Foreground-Service für den optionalen REST-API-Webserver (Hausautomatisierung):
 * - Ruft `startForeground()` sofort vor jeglichem Socket-/Netzwerk-I/O auf (kein ANR, kein NetworkOnMainThread!).
 * - Bindet den `ServerSocket` ausschließlich auf `Dispatchers.IO`.
 * - Hält `PARTIAL_WAKE_LOCK` + `WifiLock`, damit Samsung One UI / Android den Webserver bei
 *   ausgeschaltetem Display nicht einfriert.
 */
class LoeweRestApiForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            serviceScope.launch {
                runCatching { LoeweRestApiServer.getOrCreate(applicationContext).stop() }
            }
            releaseLocks()
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        val port = intent?.getIntExtra(EXTRA_PORT, 8095)?.coerceIn(1024, 65535) ?: 8095
        val tokenExtra = intent?.getStringExtra(EXTRA_TOKEN)
        if (tokenExtra != null) {
            LoeweRestApiServer.updateCachedToken(tokenExtra)
        }

        // 1. Sofortige Foreground-Notification auf dem Main-Thread OHNE blockierendes Netzwerk-I/O!
        ensureNotificationChannel()
        val initialNotification = buildNotification("Port $port wird gestartet…")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, initialNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIFICATION_ID, initialNotification)
            }
        } catch (e: Exception) {
            LoeweDiagnosticCrashCollector.recordException(
                context = applicationContext,
                tag = "RestApiService.startForeground",
                throwable = e,
            )
            stopSelf()
            return START_NOT_STICKY
        }

        acquireLocks()

        // 2. Socket-Bindung & IPv4-Ermittlung sicher auf Dispatchers.IO (verhindert NetworkOnMainThreadException!)
        serviceScope.launch {
            runCatching {
                val repo = LoewePreferencesRepository(applicationContext)
                val settings = runCatching { repo.settingsFlow.first() }.getOrNull()
                if (tokenExtra == null && settings != null) {
                    LoeweRestApiServer.updateCachedToken(settings.restApiToken)
                }
                val server = LoeweRestApiServer.getOrCreate(applicationContext)
                val result = server.start(port)
                val boundPort = result.getOrElse { err ->
                    LoeweDiagnosticCrashCollector.recordException(
                        context = applicationContext,
                        tag = "RestApiService.startSocket",
                        throwable = err,
                    )
                    updateNotification("Fehler auf Port $port: ${err.message ?: "Port belegt"}")
                    return@launch
                }
                val localIp = LoeweRestApiServer.resolveLocalIpv4Address()
                updateNotification("http://$localIp:$boundPort/ (HTML-Doku & API)")
            }.onFailure { err ->
                LoeweDiagnosticCrashCollector.recordException(
                    context = applicationContext,
                    tag = "RestApiService.ioLaunch",
                    throwable = err,
                )
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { LoeweRestApiServer.getOrCreate(applicationContext).stop() }
        releaseLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun acquireLocks() {
        if (wakeLock?.isHeld != true) {
            runCatching {
                val pm = getSystemService(POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LoeweBuddy:RestApiWakeLock")?.apply {
                    setReferenceCounted(false)
                    acquire(12 * 60 * 60 * 1000L)
                }
            }
        }
        if (wifiLock?.isHeld != true) {
            runCatching {
                val wm = applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "LoeweBuddy:RestApiWifiLock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        wifiLock = null
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Loewe Buddy REST-API",
                NotificationManager.IMPORTANCE_LOW,
            )
            nm?.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(text: String) {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, buildNotification(text))
        }
    }

    private fun buildNotification(url: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LoeweRestApiForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("Loewe Buddy REST-API aktiv")
            .setContentText(url)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stoppen", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "loewe_rest_api_channel"
        private const val NOTIFICATION_ID = 4109
        private const val ACTION_START = "de.loewe.remote.action.START_REST_API"
        private const val ACTION_STOP = "de.loewe.remote.action.STOP_REST_API"
        private const val EXTRA_PORT = "extra_port"
        private const val EXTRA_TOKEN = "extra_token"

        fun start(context: Context, port: Int, token: String? = null) {
            val appCtx = context.applicationContext
            if (token != null) {
                LoeweRestApiServer.updateCachedToken(token)
            }
            val intent = Intent(appCtx, LoeweRestApiForegroundService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_PORT, port)
                .apply { if (token != null) putExtra(EXTRA_TOKEN, token) }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }.onFailure { err ->
                LoeweDiagnosticCrashCollector.recordException(
                    context = appCtx,
                    tag = "RestApiService.start",
                    throwable = err,
                )
                // Sicherer Fallback: Server trotzdem im Hintergrund auf IO-Thread starten
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    LoeweRestApiServer.getOrCreate(appCtx).start(port)
                }
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching { LoeweRestApiServer.getOrCreate(appCtx).stop() }
            }
            runCatching {
                appCtx.stopService(Intent(appCtx, LoeweRestApiForegroundService::class.java))
            }
        }
    }
}
