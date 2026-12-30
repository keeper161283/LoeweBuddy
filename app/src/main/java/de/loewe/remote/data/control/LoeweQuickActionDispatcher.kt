package de.loewe.remote.data.control

import android.content.Context
import de.loewe.remote.data.network.DlnaTransportState
import de.loewe.remote.data.network.LoeweDlnaClient
import de.loewe.remote.data.network.LoeweLanTools
import de.loewe.remote.data.network.LoeweTvAppsClient
import de.loewe.remote.data.persistence.AudioOnlyMode
import de.loewe.remote.data.persistence.LoeweOfflineChannelStore
import de.loewe.remote.data.persistence.LoewePreferencesRepository
import de.loewe.remote.data.persistence.LoewePreferencesStore
import de.loewe.remote.data.persistence.LoeweStoredSettings
import de.loewe.remote.data.persistence.LoeweTvProfile
import de.loewe.remote.data.persistence.OfflineChannelTablesStore
import de.loewe.remote.data.soap.CurrentStatus
import de.loewe.remote.data.persistence.normalizeTvApiId
import de.loewe.remote.data.soap.ChannelItem
import de.loewe.remote.data.soap.LoeweRCKeys
import de.loewe.remote.data.soap.LoeweSoapClient
import de.loewe.remote.data.soap.RCKeyEvent
import de.loewe.remote.data.soap.RCKeyMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Gemeinsame, UI-unabhängige Aktionsschicht für:
 * 1. Android Homescreen-Widget (Jetpack Glance 1.2.0)
 * 2. Integrierter lokaler JSON REST-API-Webserver (Hausautomatisierung)
 * 3. Zukünftige Wear-OS-Kachel / Watch-App (Data Layer API → Handy-Service)
 */
enum class LoeweQuickAction(val wireId: String) {
    POWER_TOGGLE("power_toggle"),
    POWER_ON("power_on"),
    POWER_OFF("power_off"),
    MUTE_TOGGLE("mute_toggle"),
    VOLUME_UP("volume_up"),
    VOLUME_DOWN("volume_down"),
    CHANNEL_UP("channel_up"),
    CHANNEL_DOWN("channel_down"),
    AUDIO_ONLY("audio_only"),
    SCREEN_OFF("screen_off"),
    TV_MODE("tv_mode"),
    RADIO_MODE("radio_mode"),
    TV_EPG_MENU("tv_epg_menu"),
    TV_DR_ARCHIVE("tv_dr_archive"),
    TV_HOME_MENU("tv_home_menu"),
    TV_INFO("tv_info"),
    TV_PIP("tv_pip"),
    TV_HDMI_1("tv_hdmi_1"),
    TV_HDMI_2("tv_hdmi_2"),
    TV_OK("tv_ok"),
    TV_BACK("tv_back"),
    LAUNCH_YOUTUBE_TV("launch_youtube_tv"),
    TV_TIMER_MENU("tv_timer_menu"),
    TUNE_FAV_1("tune_fav_1"),
    TUNE_FAV_2("tune_fav_2"),
    REFRESH_STATUS("refresh_status"),
    ;

    companion object {
        fun fromWireId(raw: String?): LoeweQuickAction? {
            val clean = raw?.trim()?.substringAfterLast('/') ?: return null
            return entries.firstOrNull { it.wireId.equals(clean, ignoreCase = true) }
        }
    }
}

data class QuickFavoriteSlot(
    val label: String,
    val locator: String,
)

data class QuickActionSnapshot(
    val ok: Boolean,
    val tvId: String = "",
    val tvApiId: String = "",
    val tvName: String,
    val statusLine: String,
    val isPoweredOn: Boolean = false,
    val isMuted: Boolean = false,
    val volume: Int? = null,
    val channelName: String = "",
    val currentEventTitle: String = "",
    val isRecording: Boolean = false,
    val fav1: QuickFavoriteSlot? = null,
    val fav2: QuickFavoriteSlot? = null,
    val error: String? = null,
)

enum class ScreenOffPlaybackContext(val label: String, val downSteps: Int) {
    LIVE_TV("TV-Betrieb", 11),
    DR_PLUS("DR+-Wiedergabe", 9),
    DLNA("DLNA-Betrieb", 7),
    RADIO("Radiomodus", 7),
    INTERNET_RADIO("Internetradio", 7),
}

class LoeweQuickActionDispatcher(
    private val preferencesStore: LoewePreferencesStore,
    private val soapClient: LoeweSoapClient = LoeweSoapClient(),
    private val offlineChannelsStore: OfflineChannelTablesStore? = null,
    private val lanTools: LoeweLanTools = LoeweLanTools(),
    private val dlnaClient: LoeweDlnaClient = LoeweDlnaClient(),
) {

    /**
     * Sofortiges lokales Lesen (< 15 ms, KEIN Netzwerkaufruf!) – ideal für `GlanceAppWidget.provideGlance`,
     * damit Widgets auf dem Homescreen sofort ohne Timeout gerendert werden.
     */
    suspend fun loadLocalSnapshot(tvApiId: String? = null): QuickActionSnapshot {
        val settings = preferencesStore.settingsFlow.first()
        val target = resolveTargetTv(settings, tvApiId)
        val (fav1, fav2) = resolveFavorites(settings, target)
        val tvName = target?.displayName ?: settings.activeTv?.displayName ?: "Loewe TV"
        val paired = !(target?.clientId ?: settings.effectiveClientId).isNullOrBlank()
        return QuickActionSnapshot(
            ok = paired,
            tvId = target?.id.orEmpty(),
            tvApiId = target?.effectiveApiId.orEmpty(),
            tvName = tvName,
            statusLine = if (paired) "Bereit · ↻" else "In App koppeln",
            fav1 = fav1,
            fav2 = fav2,
        )
    }

    suspend fun loadCurrentSnapshot(tvApiId: String? = null): QuickActionSnapshot {
        val settings = preferencesStore.settingsFlow.first()
        val target = resolveTargetTv(settings, tvApiId)
        val (fav1, fav2) = resolveFavorites(settings, target)
        val tvName = target?.displayName ?: settings.activeTv?.displayName ?: "Loewe TV"
        val host = target?.ip?.ifBlank { null } ?: settings.effectiveTvIp
        val clientId = target?.clientId ?: settings.effectiveClientId
        if (host.isBlank() || clientId.isNullOrBlank()) {
            return QuickActionSnapshot(
                ok = false,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = "Nicht gekoppelt",
                fav1 = fav1,
                fav2 = fav2,
                error = "TV nicht gekoppelt",
            )
        }
        return runCatching {
            val status = soapClient.getCurrentStatus(host = host, clientId = clientId)
            val label = when {
                status.isStandby -> "Standby"
                !status.serviceName.isNullOrBlank() -> status.serviceName
                status.isRadioMode -> "Radio"
                else -> "TV EIN"
            }
            val volSuffix = status.volume?.let { v ->
                if (status.isMuted == true) " · MUTE" else " · $v%"
            }.orEmpty()
            QuickActionSnapshot(
                ok = true,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = "$label$volSuffix",
                isPoweredOn = status.isPoweredOn && !status.isStandby,
                isMuted = status.isMuted == true,
                volume = status.volume,
                channelName = status.serviceName.orEmpty(),
                currentEventTitle = status.currentEventTitle.orEmpty(),
                isRecording = status.drPlusRecordingActive == true,
                fav1 = fav1,
                fav2 = fav2,
            )
        }.getOrElse { err ->
            QuickActionSnapshot(
                ok = false,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = "Standby / Offline",
                fav1 = fav1,
                fav2 = fav2,
                error = err.message ?: "TV nicht erreichbar",
            )
        }
    }

    suspend fun dispatch(action: LoeweQuickAction, tvApiId: String? = null): QuickActionSnapshot {
        val settings = preferencesStore.settingsFlow.first()
        val target = resolveTargetTv(settings, tvApiId)
        val (fav1, fav2) = resolveFavorites(settings, target)
        val tvName = target?.displayName ?: settings.activeTv?.displayName ?: "Loewe TV"
        val host = target?.ip?.ifBlank { null } ?: settings.effectiveTvIp
        val clientId = target?.clientId ?: settings.effectiveClientId
        if (host.isBlank() || clientId.isNullOrBlank()) {
            return QuickActionSnapshot(
                ok = false,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = "Nicht gekoppelt",
                fav1 = fav1,
                fav2 = fav2,
                error = "TV nicht gekoppelt",
            )
        }

        if (action == LoeweQuickAction.REFRESH_STATUS) {
            return loadCurrentSnapshot(tvApiId)
        }

        return runCatching {
            when (action) {
                LoeweQuickAction.POWER_TOGGLE -> sendSingleKey(host, clientId, LoeweRCKeys.POWER)
                LoeweQuickAction.POWER_ON -> sendSingleKey(host, clientId, LoeweRCKeys.POWER_ON)
                LoeweQuickAction.POWER_OFF -> sendSingleKey(host, clientId, LoeweRCKeys.POWER_OFF)
                LoeweQuickAction.MUTE_TOGGLE -> sendSingleKey(host, clientId, LoeweRCKeys.MUTE)
                LoeweQuickAction.VOLUME_UP -> sendSingleKey(host, clientId, LoeweRCKeys.VOLUME_UP)
                LoeweQuickAction.VOLUME_DOWN -> sendSingleKey(host, clientId, LoeweRCKeys.VOLUME_DOWN)
                LoeweQuickAction.CHANNEL_UP -> sendSingleKey(host, clientId, LoeweRCKeys.CHANNEL_UP)
                LoeweQuickAction.CHANNEL_DOWN -> sendSingleKey(host, clientId, LoeweRCKeys.CHANNEL_DOWN)
                LoeweQuickAction.TV_MODE -> sendSingleKey(host, clientId, LoeweRCKeys.TV_MODE)
                LoeweQuickAction.RADIO_MODE -> sendSingleKey(host, clientId, LoeweRCKeys.RADIO_MODE)
                LoeweQuickAction.TV_EPG_MENU -> sendSingleKey(host, clientId, LoeweRCKeys.EPG)
                LoeweQuickAction.TV_DR_ARCHIVE -> sendSingleKey(host, clientId, LoeweRCKeys.DR_PLUS)
                LoeweQuickAction.TV_HOME_MENU -> sendSingleKey(host, clientId, LoeweRCKeys.HOME)
                LoeweQuickAction.TV_INFO -> sendSingleKey(host, clientId, LoeweRCKeys.INFO)
                LoeweQuickAction.TV_PIP -> sendSingleKey(host, clientId, LoeweRCKeys.PIP)
                LoeweQuickAction.TV_HDMI_1 -> sendSingleKey(host, clientId, LoeweRCKeys.HDMI1)
                LoeweQuickAction.TV_HDMI_2 -> sendSingleKey(host, clientId, LoeweRCKeys.HDMI2)
                LoeweQuickAction.TV_OK -> sendSingleKey(host, clientId, LoeweRCKeys.OK)
                LoeweQuickAction.TV_BACK -> sendSingleKey(host, clientId, LoeweRCKeys.BACK)
                LoeweQuickAction.LAUNCH_YOUTUBE_TV -> {
                    LoeweTvAppsClient().ensureDialAppRunning(
                        host = host,
                        dialAppName = "YouTube",
                        knownScreenId = target?.youtubeScreenId?.takeIf { it.isNotBlank() },
                    )
                }
                LoeweQuickAction.SCREEN_OFF -> sendLoeweScreenOffMenuSequence(host, clientId)
                LoeweQuickAction.TV_TIMER_MENU -> sendTvTimerMenuLongPress(host, clientId)
                LoeweQuickAction.AUDIO_ONLY -> {
                    when (settings.audioOnlyMode) {
                        AudioOnlyMode.TV_SCREEN_OFF_MENU -> sendLoeweScreenOffMenuSequence(host, clientId)
                        AudioOnlyMode.RADIO_DIRECT -> sendSingleKey(host, clientId, LoeweRCKeys.RADIO_MODE)
                        AudioOnlyMode.GREEN_SCREEN_OFF -> sendSingleKey(host, clientId, LoeweRCKeys.GREEN)
                        AudioOnlyMode.CUSTOM_RC_MACRO -> {
                            val liveStatus = runCatching { soapClient.getCurrentStatus(host = host, clientId = clientId) }.getOrNull()
                            val liveDlna = runCatching { dlnaClient.fetchTvActiveDlnaPlayback(host = host) }.getOrNull()
                            val isKnownRadio = isStatusInCachedRadioList(host = host, status = liveStatus)
                            val ctx = detectScreenOffContext(liveStatus, liveDlna, isKnownRadio)
                            if (shouldPrependLongPress63(AudioOnlyMode.CUSTOM_RC_MACRO, ctx)) {
                                sendCloseAllOverlaysLongPress(host, clientId)
                                delay(380L)
                            }
                            val keys = buildScreenOffKeySequence(
                                audioOnlyMode = AudioOnlyMode.CUSTOM_RC_MACRO,
                                customMacroCsv = settings.audioOnlyMacroCsv,
                                playbackContext = ctx,
                            )
                            sendKeySequenceWithDelays(host, clientId, keys)
                        }
                    }
                }
                LoeweQuickAction.TUNE_FAV_1 -> {
                    if (fav1 != null && fav1.locator.isNotBlank()) {
                        soapClient.zapToMedia(host = host, clientId = clientId, locator = fav1.locator)
                    } else {
                        sendSingleKey(host, clientId, LoeweRCKeys.DIGIT_1)
                    }
                }
                LoeweQuickAction.TUNE_FAV_2 -> {
                    if (fav2 != null && fav2.locator.isNotBlank()) {
                        soapClient.zapToMedia(host = host, clientId = clientId, locator = fav2.locator)
                    } else {
                        sendSingleKey(host, clientId, LoeweRCKeys.DIGIT_2)
                    }
                }
                LoeweQuickAction.REFRESH_STATUS -> Unit
            }

            val feedback = when (action) {
                LoeweQuickAction.POWER_TOGGLE -> "Power gesendet"
                LoeweQuickAction.POWER_ON -> "Eingeschaltet"
                LoeweQuickAction.POWER_OFF -> "Standby gesendet"
                LoeweQuickAction.MUTE_TOGGLE -> "Ton umgeschaltet"
                LoeweQuickAction.VOLUME_UP -> "Lauter (+)"
                LoeweQuickAction.VOLUME_DOWN -> "Leiser (−)"
                LoeweQuickAction.CHANNEL_UP -> "P+ Sender weiter"
                LoeweQuickAction.CHANNEL_DOWN -> "P− Sender zurück"
                LoeweQuickAction.AUDIO_ONLY, LoeweQuickAction.SCREEN_OFF -> "Bild aus / Audio"
                LoeweQuickAction.TV_MODE -> "TV-Modus"
                LoeweQuickAction.RADIO_MODE -> "Radiomodus"
                LoeweQuickAction.TV_EPG_MENU -> "TV-EPG geöffnet"
                LoeweQuickAction.TV_DR_ARCHIVE -> "TV-DR+ geöffnet"
                LoeweQuickAction.TV_HOME_MENU -> "TV-Home geöffnet"
                LoeweQuickAction.TV_INFO -> "TV-Info"
                LoeweQuickAction.TV_PIP -> "PIP umgeschaltet"
                LoeweQuickAction.TV_HDMI_1 -> "HDMI 1"
                LoeweQuickAction.TV_HDMI_2 -> "HDMI 2"
                LoeweQuickAction.TV_OK -> "OK"
                LoeweQuickAction.TV_BACK -> "Zurück"
                LoeweQuickAction.LAUNCH_YOUTUBE_TV -> "YouTube gestartet"
                LoeweQuickAction.TV_TIMER_MENU -> "TV-Timer geöffnet"
                LoeweQuickAction.TUNE_FAV_1 -> fav1?.label ?: "Sender 1"
                LoeweQuickAction.TUNE_FAV_2 -> fav2?.label ?: "Sender 2"
                LoeweQuickAction.REFRESH_STATUS -> "Aktualisiert"
            }

            val refreshed = runCatching {
                delay(250L)
                soapClient.getCurrentStatus(host = host, clientId = clientId)
            }.getOrNull()

            val line = if (refreshed != null) {
                val base = if (refreshed.isStandby) {
                    "Standby"
                } else {
                    refreshed.serviceName?.takeIf { it.isNotBlank() } ?: feedback
                }
                val volStr = refreshed.volume?.let { v ->
                    if (refreshed.isMuted == true) " · MUTE" else " · $v%"
                }.orEmpty()
                "$base$volStr"
            } else {
                feedback
            }

            QuickActionSnapshot(
                ok = true,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = line,
                isPoweredOn = refreshed?.let { it.isPoweredOn && !it.isStandby } ?: true,
                isMuted = refreshed?.isMuted == true,
                volume = refreshed?.volume,
                channelName = refreshed?.serviceName.orEmpty(),
                fav1 = fav1,
                fav2 = fav2,
            )
        }.getOrElse { err ->
            QuickActionSnapshot(
                ok = false,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = "TV nicht erreichbar",
                fav1 = fav1,
                fav2 = fav2,
                error = err.message ?: "TV nicht erreichbar",
            )
        }
    }

    suspend fun sendRawKeyCode(keyCode: Int, tvApiId: String? = null): QuickActionSnapshot {
        val settings = preferencesStore.settingsFlow.first()
        val target = resolveTargetTv(settings, tvApiId)
        val host = target?.ip?.ifBlank { null } ?: settings.effectiveTvIp
        val clientId = target?.clientId ?: settings.effectiveClientId
        val tvName = target?.displayName ?: "Loewe TV"
        if (host.isBlank() || clientId.isNullOrBlank()) {
            return QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Nicht gekoppelt", error = "TV nicht gekoppelt")
        }
        return runCatching {
            sendSingleKey(host, clientId, keyCode)
            QuickActionSnapshot(
                ok = true,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = "Taste $keyCode gesendet",
            )
        }.getOrElse { err ->
            QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Fehler", error = err.message)
        }
    }

    suspend fun setVolumePercent(volume: Int, tvApiId: String? = null): QuickActionSnapshot {
        val settings = preferencesStore.settingsFlow.first()
        val target = resolveTargetTv(settings, tvApiId)
        val host = target?.ip?.ifBlank { null } ?: settings.effectiveTvIp
        val clientId = target?.clientId ?: settings.effectiveClientId
        val tvName = target?.displayName ?: "Loewe TV"
        if (host.isBlank() || clientId.isNullOrBlank()) {
            return QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Nicht gekoppelt", error = "TV nicht gekoppelt")
        }
        val clamped = volume.coerceIn(0, 99)
        return runCatching {
            soapClient.setVolume(host = host, clientId = clientId, volume0to100 = clamped)
            QuickActionSnapshot(
                ok = true,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = "Lautstärke $clamped%",
                volume = clamped,
            )
        }.getOrElse { err ->
            QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Fehler", error = err.message)
        }
    }

    suspend fun sendWakeOnLan(tvApiId: String? = null): QuickActionSnapshot {
        val settings = preferencesStore.settingsFlow.first()
        val target = resolveTargetTv(settings, tvApiId)
        val tvName = target?.displayName ?: "Loewe TV"
        val mac = target?.macAddress?.ifBlank { null } ?: settings.effectiveMacAddress
        if (mac.isBlank()) {
            return QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Keine MAC", error = "Keine MAC-Adresse hinterlegt")
        }
        val res = lanTools.sendWakeOnLan(mac)
        return if (res.isSuccess) {
            QuickActionSnapshot(
                ok = true,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = "WOL an $mac gesendet",
            )
        } else {
            QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "WOL fehlgeschlagen", error = res.exceptionOrNull()?.message)
        }
    }

    suspend fun sendOsdMessage(text: String, tvApiId: String? = null): QuickActionSnapshot {
        val settings = preferencesStore.settingsFlow.first()
        val target = resolveTargetTv(settings, tvApiId)
        val host = target?.ip?.ifBlank { null } ?: settings.effectiveTvIp
        val clientId = target?.clientId ?: settings.effectiveClientId
        val tvName = target?.displayName ?: "Loewe TV"
        if (host.isBlank() || clientId.isNullOrBlank()) {
            return QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Nicht gekoppelt", error = "TV nicht gekoppelt")
        }
        return runCatching {
            val res = soapClient.setActionField(host = host, clientId = clientId, inputText = text, isTimeout = true)
            QuickActionSnapshot(
                ok = res.success,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = if (res.success) "OSD angezeigt" else "OSD abgelehnt",
            )
        }.getOrElse { err ->
            QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Fehler", error = err.message)
        }
    }

    suspend fun zapToLocator(locator: String, tvApiId: String? = null): QuickActionSnapshot {
        val settings = preferencesStore.settingsFlow.first()
        val target = resolveTargetTv(settings, tvApiId)
        val host = target?.ip?.ifBlank { null } ?: settings.effectiveTvIp
        val clientId = target?.clientId ?: settings.effectiveClientId
        val tvName = target?.displayName ?: "Loewe TV"
        if (host.isBlank() || clientId.isNullOrBlank()) {
            return QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Nicht gekoppelt", error = "TV nicht gekoppelt")
        }
        return runCatching {
            soapClient.zapToMedia(host = host, clientId = clientId, locator = locator)
            QuickActionSnapshot(
                ok = true,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = "Umgeschaltet",
            )
        }.getOrElse { err ->
            QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Fehler", error = err.message)
        }
    }

    suspend fun listProfiles(): List<LoeweTvProfile> =
        preferencesStore.settingsFlow.first().tvProfiles

    /**
     * Verifiziertes Loewe SL3xx/SL4xx `Bild aus`-Makro mit automatischer Live-Moduserkennung:
     * 1. Live-Status (`GetCurrentStatus`), aktiven DLNA-DMR (`Port 1545`) & Radio-Senderlisten prüfen.
     * 2. Langer Druck auf `63` (`PRESS → REPEAT → DELAYED → RELEASE`): schließt alle offenen
     *    Einblendungen zuverlässig, ohne im menüfreien Kontext ein Menü zu öffnen.
     * 3. Modusabhängige Tastenfolge:
     *    - Live-TV: `11 (MENU)` → **11×** `33 (DOWN)` → `38 (OK)`
     *    - DR+-Wiedergabe: `11 (MENU)` → **9×** `33 (DOWN)` → `38 (OK)`
     *    - DLNA-Betrieb: `11 (MENU)` → **7×** `33 (DOWN)` → `38 (OK)`
     *    - Radiomodus: `11 (MENU)` → **7×** `33 (DOWN)` → `38 (OK)`
     */
    private suspend fun sendLoeweScreenOffMenuSequence(
        host: String,
        clientId: String,
        contextOverride: ScreenOffPlaybackContext? = null,
    ) {
        val playbackContext = contextOverride ?: run {
            val liveStatus = runCatching { soapClient.getCurrentStatus(host = host, clientId = clientId) }.getOrNull()
            val liveDlna = runCatching { dlnaClient.fetchTvActiveDlnaPlayback(host = host) }.getOrNull()
            val isKnownRadio = isStatusInCachedRadioList(host = host, status = liveStatus)
            detectScreenOffContext(
                status = liveStatus,
                activeDlnaPlayback = liveDlna,
                isKnownRadioChannel = isKnownRadio,
            )
        }
        if (shouldPrependLongPress63(AudioOnlyMode.TV_SCREEN_OFF_MENU, playbackContext)) {
            sendCloseAllOverlaysLongPress(host, clientId)
            delay(380L)
        }
        val keys = buildScreenOffKeySequence(
            audioOnlyMode = AudioOnlyMode.TV_SCREEN_OFF_MENU,
            customMacroCsv = "",
            playbackContext = playbackContext,
        )
        sendKeySequenceWithDelays(host, clientId, keys)
    }

    private suspend fun isStatusInCachedRadioList(host: String, status: CurrentStatus?): Boolean {
        val store = offlineChannelsStore ?: return false
        val loc = status?.locator?.trim().orEmpty()
        val svc = status?.serviceName?.trim().orEmpty()
        if (loc.isBlank() && svc.isBlank()) return false
        val settings = runCatching { preferencesStore.settingsFlow.first() }.getOrNull() ?: return false
        val target = settings.tvProfiles.firstOrNull { it.ip.equals(host, ignoreCase = true) }
        val key = target?.id?.ifBlank { null } ?: host
        val snapshot = runCatching { store.load(key) }.getOrNull() ?: return false
        val radioViews = snapshot.channelLists
            .filter { list ->
                list.name.contains("radio", ignoreCase = true) ||
                    list.effectiveViewId.contains("radio", ignoreCase = true)
            }
            .map { it.effectiveViewId }
            .toSet()
        val radioChannels = snapshot.channelsByView
            .filterKeys { view -> view in radioViews || view.contains("radio", ignoreCase = true) }
            .values
            .flatten()
        if (radioChannels.isEmpty()) return false
        return radioChannels.any { ch ->
            (loc.isNotBlank() && ch.locator.equals(loc, ignoreCase = true)) ||
                (svc.isNotBlank() && ch.caption.equals(svc, ignoreCase = true))
        }
    }

    /**
     * Echtes TV-Sleep-Timer-Makro für Loewe SL3xx/SL4xx:
     * 1. `BACK (63)` → sichere Normalansicht
     * 2. Langer Druck auf `TIMER (91)` → öffnet das TV-Sleep-Timer-Menü
     * 3. `N × RIGHT (16)` → wählt Intervall (`15→1, 30→2, 45→3, 60→4, 90→5, 120→6`)
     * 4. `OK (38)` → übernimmt den TV-Sleep-Timer
     * 5. `BACK (63)` → schließt das Menü sauber wieder
     */
    suspend fun sendTvSleepTimerMacro(minutes: Int, tvApiId: String? = null): QuickActionSnapshot {
        val settings = preferencesStore.settingsFlow.first()
        val target = resolveTargetTv(settings, tvApiId)
        val host = target?.ip?.ifBlank { null } ?: settings.effectiveTvIp
        val clientId = target?.clientId ?: settings.effectiveClientId
        val tvName = target?.displayName ?: "Loewe TV"
        if (host.isBlank() || clientId.isNullOrBlank()) {
            return QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Nicht gekoppelt", error = "TV nicht gekoppelt")
        }
        val rightSteps = tvSleepTimerRightSteps(minutes)
        return runCatching {
            sendCloseAllOverlaysLongPress(host, clientId)
            delay(380L)
            sendTvTimerMenuLongPress(host, clientId)
            delay(650L)
            repeat(rightSteps) { step ->
                sendSingleKey(host, clientId, LoeweRCKeys.RIGHT)
                delay(if (step < rightSteps - 1) 240L else 320L)
            }
            sendSingleKey(host, clientId, LoeweRCKeys.OK)
            delay(350L)
            sendSingleKey(host, clientId, LoeweRCKeys.BACK)
            delay(350L)
            sendSingleKey(host, clientId, LoeweRCKeys.BACK)
            QuickActionSnapshot(
                ok = true,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = "TV-Sleep-Timer: $minutes Min.",
            )
        }.getOrElse { err ->
            QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Sleep-Timer Fehler", error = err.message)
        }
    }

    /**
     * Löscht einen gesetzten TV-Sleep-Timer per Makro:
     * Navigiert von der zuletzt gesetzten Stufe per `LEFT (17)` um `(steps + 1)` Schritte nach links
     * über 15 Min. hinaus auf „Aus“, bestätigt mit `OK (38)` und schließt mit 2× `BACK`.
     */
    suspend fun sendTvSleepTimerCancelMacro(lastSetMinutes: Int = 0, tvApiId: String? = null): QuickActionSnapshot {
        val settings = preferencesStore.settingsFlow.first()
        val target = resolveTargetTv(settings, tvApiId)
        val host = target?.ip?.ifBlank { null } ?: settings.effectiveTvIp
        val clientId = target?.clientId ?: settings.effectiveClientId
        val tvName = target?.displayName ?: "Loewe TV"
        if (host.isBlank() || clientId.isNullOrBlank()) {
            return QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Nicht gekoppelt", error = "TV nicht gekoppelt")
        }
        val leftSteps = tvSleepTimerCancelLeftSteps(lastSetMinutes)
        return runCatching {
            sendCloseAllOverlaysLongPress(host, clientId)
            delay(380L)
            sendTvTimerMenuLongPress(host, clientId)
            delay(650L)
            repeat(leftSteps) { step ->
                sendSingleKey(host, clientId, LoeweRCKeys.LEFT)
                delay(if (step < leftSteps - 1) 240L else 320L)
            }
            sendSingleKey(host, clientId, LoeweRCKeys.OK)
            delay(350L)
            sendSingleKey(host, clientId, LoeweRCKeys.BACK)
            delay(350L)
            sendSingleKey(host, clientId, LoeweRCKeys.BACK)
            QuickActionSnapshot(
                ok = true,
                tvId = target?.id.orEmpty(),
                tvApiId = target?.effectiveApiId.orEmpty(),
                tvName = tvName,
                statusLine = "TV-Sleep-Timer gelöscht",
            )
        }.getOrElse { err ->
            QuickActionSnapshot(ok = false, tvName = tvName, statusLine = "Sleep-Timer Fehler", error = err.message)
        }
    }

    /**
     * Langer Druck auf `63` (BACK/END): schließt auf Loewe SL3xx/SL4xx alle offenen Einblendungen,
     * ohne im menüfreien Kontext ein Menü zu öffnen (im Gegensatz zu einem kurzen Druck auf `63`).
     */
    private suspend fun sendCloseAllOverlaysLongPress(host: String, clientId: String) {
        soapClient.injectRCKey(
            host = host,
            clientId = clientId,
            events = listOf(
                RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.PRESS),
                RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.REPEAT),
                RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.DELAYED),
                RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.RELEASE),
            ),
        )
    }

    /** Öffnet die echte TV-Timer-Übersicht (nach langem `63`-Reset langer Druck auf `DR+ / TIMER`, Code 91). */
    private suspend fun sendTvTimerMenuLongPress(host: String, clientId: String) {
        soapClient.injectRCKey(
            host = host,
            clientId = clientId,
            events = listOf(
                RCKeyEvent(value = LoeweRCKeys.TIMER, mode = RCKeyMode.PRESS),
                RCKeyEvent(value = LoeweRCKeys.TIMER, mode = RCKeyMode.REPEAT),
                RCKeyEvent(value = LoeweRCKeys.TIMER, mode = RCKeyMode.DELAYED),
                RCKeyEvent(value = LoeweRCKeys.TIMER, mode = RCKeyMode.RELEASE),
            ),
        )
    }

    private suspend fun sendKeySequenceWithDelays(host: String, clientId: String, keys: List<Int>) {
        keys.forEachIndexed { idx, keyCode ->
            sendSingleKey(host, clientId, keyCode)
            if (idx < keys.lastIndex) {
                val pauseMs = when (keyCode) {
                    LoeweRCKeys.MENU, LoeweRCKeys.SOUND -> 550L
                    LoeweRCKeys.BACK, LoeweRCKeys.EXIT -> 320L
                    LoeweRCKeys.UP, LoeweRCKeys.DOWN, LoeweRCKeys.LEFT, LoeweRCKeys.RIGHT -> 180L
                    else -> 280L
                }
                delay(pauseMs)
            }
        }
    }

    private suspend fun sendSingleKey(host: String, clientId: String, keyCode: Int) {
        soapClient.injectRCKey(
            host = host,
            clientId = clientId,
            events = listOf(
                RCKeyEvent(value = keyCode, mode = RCKeyMode.PRESS),
                RCKeyEvent(value = keyCode, mode = RCKeyMode.RELEASE),
            ),
        )
    }

    internal fun resolveTargetTv(settings: LoeweStoredSettings, tvApiId: String?): LoeweTvProfile? {
        val raw = tvApiId?.trim().orEmpty()
        if (raw.isBlank() || raw.equals("active", ignoreCase = true) || raw.equals("default", ignoreCase = true)) {
            return settings.activeTv
        }
        val norm = normalizeTvApiId(raw)
        return settings.tvProfiles.firstOrNull {
            it.effectiveApiId.equals(norm, ignoreCase = true) ||
                it.apiId.equals(raw, ignoreCase = true) ||
                it.id.equals(raw, ignoreCase = true) ||
                it.ip.equals(raw, ignoreCase = true)
        }
    }

    internal suspend fun resolveFavorites(
        settings: LoeweStoredSettings,
        target: LoeweTvProfile? = settings.activeTv,
    ): Pair<QuickFavoriteSlot?, QuickFavoriteSlot?> {
        val explicit1 = settings.widgetFav1Name.takeIf { it.isNotBlank() }?.let {
            QuickFavoriteSlot(it, settings.widgetFav1Locator)
        }
        val explicit2 = settings.widgetFav2Name.takeIf { it.isNotBlank() }?.let {
            QuickFavoriteSlot(it, settings.widgetFav2Locator)
        }
        if (explicit1 != null && explicit2 != null) return explicit1 to explicit2

        val tvKey = target?.id?.ifBlank { null } ?: settings.effectiveTvIp
        val offlineItems: List<ChannelItem> = if (tvKey.isNotBlank() && offlineChannelsStore != null) {
            runCatching {
                offlineChannelsStore?.load(tvKey)
                    ?.channelsForView(target?.lastChannelListView.orEmpty().ifBlank { settings.effectiveLastChannelListView })
                    .orEmpty()
            }.getOrDefault(emptyList())
                .filter { !it.isExternalInput && it.caption.isNotBlank() }
        } else {
            emptyList()
        }
        val fallback1 = explicit1 ?: offlineItems.getOrNull(0)?.let {
            QuickFavoriteSlot(it.caption, it.locator)
        } ?: QuickFavoriteSlot("Prg 1", "")
        val fallback2 = explicit2 ?: offlineItems.getOrNull(1)?.let {
            QuickFavoriteSlot(it.caption, it.locator)
        } ?: QuickFavoriteSlot("Prg 2", "")
        return fallback1 to fallback2
    }

    companion object {
        /**
         * Berechnet die benötigte Anzahl an `RIGHT (16)`-Tastendrücken im Loewe TV-Sleep-Timer-Menü:
         * `15 min → 1`, `30 min → 2`, `45 min → 3`, `60 min → 4`, `90 min → 5`, `120 min → 6`.
         */
        fun tvSleepTimerRightSteps(minutes: Int): Int = when {
            minutes <= 15 -> 1
            minutes <= 30 -> 2
            minutes <= 45 -> 3
            minutes <= 60 -> 4
            minutes <= 90 -> 5
            else -> 6
        }

        /**
         * Berechnet die Anzahl an `LEFT (17)`-Tastendrücken zum Löschen des TV-Sleep-Timers:
         * Von der letzten Einstellung `steps + 1` nach links (über 15 Min. hinaus auf „Aus“);
         * ist keine letzte Einstellung bekannt (`<= 0`), sicher `7` Schritte (über 120→Aus).
         */
        fun tvSleepTimerCancelLeftSteps(lastSetMinutes: Int): Int =
            if (lastSetMinutes <= 0) 7 else tvSleepTimerRightSteps(lastSetMinutes) + 1

        val DEFAULT_SCREEN_OFF_KEYS_TV: List<Int> =
            listOf(LoeweRCKeys.MENU) + List(ScreenOffPlaybackContext.LIVE_TV.downSteps) { LoeweRCKeys.DOWN } + listOf(LoeweRCKeys.OK)

        val DEFAULT_SCREEN_OFF_KEYS_DR_PLUS: List<Int> =
            listOf(LoeweRCKeys.MENU) + List(ScreenOffPlaybackContext.DR_PLUS.downSteps) { LoeweRCKeys.DOWN } + listOf(LoeweRCKeys.OK)

        val DEFAULT_SCREEN_OFF_KEYS_DLNA: List<Int> =
            listOf(LoeweRCKeys.MENU) + List(ScreenOffPlaybackContext.DLNA.downSteps) { LoeweRCKeys.DOWN } + listOf(LoeweRCKeys.OK)

        val DEFAULT_SCREEN_OFF_KEYS_RADIO: List<Int> =
            listOf(LoeweRCKeys.MENU) + List(ScreenOffPlaybackContext.RADIO.downSteps) { LoeweRCKeys.DOWN } + listOf(LoeweRCKeys.OK)

        /**
         * Bestimmt, ob vor dem Bild-aus-Makro ein langer Druck auf `63` (alle Einblendungen schließen)
         * gesendet werden darf.
         * **Wichtig:** Im Radio- und Internetradio-Modus gilt der Player auf Loewe os4 als Overlay —
         * ein langer Druck auf `63` würde den Radioplayer sofort verlassen! Daher dort NIEMALS `63` senden!
         */
        fun shouldPrependLongPress63(
            audioOnlyMode: AudioOnlyMode,
            playbackContext: ScreenOffPlaybackContext,
        ): Boolean = when (audioOnlyMode) {
            AudioOnlyMode.TV_SCREEN_OFF_MENU,
            AudioOnlyMode.CUSTOM_RC_MACRO,
            -> playbackContext != ScreenOffPlaybackContext.RADIO &&
                playbackContext != ScreenOffPlaybackContext.INTERNET_RADIO
            AudioOnlyMode.RADIO_DIRECT,
            AudioOnlyMode.GREEN_SCREEN_OFF,
            -> false
        }

        /**
         * Ermittelt den aktuellen Loewe-Wiedergabemodus für das exakte Bild-aus-Makro:
         * - Internetradio (MediaNet / vTuner / `<Mode>UNKNOWN</Mode>` oder `<Mode>browser</Mode>` ohne DLNA, ohne YouTube & ohne TV-Locator): **7× `33` (OHNE `63`!)**
         * - DVB-Radio (`MediaType="2"`, `<Mode>radio</Mode>` oder Radio-Senderliste): **7× `33` (OHNE `63`!)**
         * - DR+-Wiedergabe: **9× `33`** (nach `63` lang)
         * - DLNA-Betrieb: **7× `33`** (nach `63` lang)
         * - Live-TV: **11× `33`** (nach `63` lang)
         */
        fun detectScreenOffContext(
            status: CurrentStatus?,
            activeDlnaPlayback: DlnaTransportState?,
            isKnownRadioChannel: Boolean = false,
            isYouTubeRunning: Boolean = false,
        ): ScreenOffPlaybackContext {
            val mode = status?.playbackMode?.trim().orEmpty()
            val loc = status?.locator?.trim().orEmpty()
            val svc = status?.serviceName?.trim().orEmpty()
            val hasTvChannelLocator = loc.startsWith("channel://", ignoreCase = true)
            val isUnknownOrOverlayAudioMode = (
                mode.equals("unknown", ignoreCase = true) ||
                    mode.equals("browser", ignoreCase = true) ||
                    mode.isBlank()
                ) && !hasTvChannelLocator && !isYouTubeRunning
            return when {
                status?.isInternetRadioMode == true -> ScreenOffPlaybackContext.INTERNET_RADIO
                status?.isRadioMode == true || isKnownRadioChannel -> ScreenOffPlaybackContext.RADIO
                status?.isDrPlusPlaybackActive == true ||
                    mode.equals("drplus", ignoreCase = true) ||
                    loc.startsWith("drplus:", ignoreCase = true) -> ScreenOffPlaybackContext.DR_PLUS
                activeDlnaPlayback?.isActivePlayback == true ||
                    mode.equals("dlna", ignoreCase = true) ||
                    mode.equals("media", ignoreCase = true) ||
                    svc.contains("dlna", ignoreCase = true) ||
                    loc.startsWith("http://", ignoreCase = true) ||
                    loc.startsWith("https://", ignoreCase = true) -> ScreenOffPlaybackContext.DLNA
                isUnknownOrOverlayAudioMode -> ScreenOffPlaybackContext.INTERNET_RADIO
                else -> ScreenOffPlaybackContext.LIVE_TV
            }
        }

        /**
         * Erstellt die Tastenfolge für „Bild aus / Audio-Only“:
         * - Live-TV: `11` → 11× `33` → `38`
         * - DR+-Wiedergabe: `11` → 9× `33` → `38`
         * - DLNA-Betrieb: `11` → 7× `33` → `38`
         * - Radiomodus & Internetradio: `11` → 7× `33` → `38` (ohne vorangestellte `63`!)
         */
        fun buildScreenOffKeySequence(
            audioOnlyMode: AudioOnlyMode,
            customMacroCsv: String,
            playbackContext: ScreenOffPlaybackContext = ScreenOffPlaybackContext.LIVE_TV,
        ): List<Int> = when (audioOnlyMode) {
            AudioOnlyMode.TV_SCREEN_OFF_MENU -> when (playbackContext) {
                ScreenOffPlaybackContext.RADIO,
                ScreenOffPlaybackContext.INTERNET_RADIO,
                -> DEFAULT_SCREEN_OFF_KEYS_RADIO
                ScreenOffPlaybackContext.DLNA -> DEFAULT_SCREEN_OFF_KEYS_DLNA
                ScreenOffPlaybackContext.DR_PLUS -> DEFAULT_SCREEN_OFF_KEYS_DR_PLUS
                ScreenOffPlaybackContext.LIVE_TV -> DEFAULT_SCREEN_OFF_KEYS_TV
            }
            AudioOnlyMode.RADIO_DIRECT -> listOf(LoeweRCKeys.RADIO_MODE)
            AudioOnlyMode.GREEN_SCREEN_OFF -> listOf(LoeweRCKeys.GREEN)
            AudioOnlyMode.CUSTOM_RC_MACRO -> AudioOnlyMode.parseMacroKeys(customMacroCsv)
                .ifEmpty { DEFAULT_SCREEN_OFF_KEYS_TV }
        }

        fun create(context: Context): LoeweQuickActionDispatcher {
            val appCtx = context.applicationContext
            return LoeweQuickActionDispatcher(
                preferencesStore = LoewePreferencesRepository(appCtx),
                soapClient = LoeweSoapClient(),
                offlineChannelsStore = LoeweOfflineChannelStore(appCtx),
                lanTools = LoeweLanTools(),
                dlnaClient = LoeweDlnaClient(context = appCtx),
            )
        }
    }
}
