package de.loewe.remote.ai

import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import de.loewe.remote.data.control.LoeweQuickAction
import de.loewe.remote.data.control.LoeweQuickActionDispatcher
import de.loewe.remote.data.network.LoeweDlnaClient
import de.loewe.remote.data.network.LoeweTvAppsClient
import de.loewe.remote.data.persistence.LoeweOfflineChannelStore
import de.loewe.remote.data.persistence.LoewePreferencesRepository
import de.loewe.remote.data.soap.LoeweSoapClient
import de.loewe.remote.data.voice.LoeweVoiceCommand
import de.loewe.remote.data.voice.LoeweVoiceCommandParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Locale

/** Summary of a configured Loewe TV in Loewe Buddy. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class ConfiguredTvInfo(
    /** Stable user-editable TV identifier for addressing this TV in commands. */
    val tvId: String,
    /** Human-readable display name of the TV, such as Loewe Reference 85. */
    val name: String,
    /** Hardware chassis identifier if detected, such as SL420. */
    val chassis: String,
    /** Whether the TV is currently paired for remote control. */
    val isPaired: Boolean,
)

/** Live playback and power status of a Loewe TV. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class TvStatusResult(
    /** Stable identifier of the queried TV. */
    val tvId: String,
    /** Display name of the queried TV. */
    val tvName: String,
    /** Whether the TV is currently powered on (false if in standby or unreachable). */
    val isPoweredOn: Boolean,
    /** Current volume percentage from 0 to 99, or -1 if unavailable. */
    val volumePercent: Int,
    /** Whether TV audio is currently muted. */
    val isMuted: Boolean,
    /** Name of the currently playing channel or media source. */
    val currentChannel: String,
    /** Compact human-readable status summary. */
    val statusSummary: String,
)

/** Outcome of a remote-control action executed on a Loewe TV. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class TvActionResult(
    /** Whether the command was delivered successfully to the TV. */
    val success: Boolean,
    /** Stable identifier of the targeted TV. */
    val tvId: String,
    /** Display name of the targeted TV. */
    val tvName: String,
    /** Short confirmation or error explanation for the user. */
    val message: String,
)

/** Matching recording found in a Loewe TV's DR+ hard-disk archive. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class DrPlusSearchHit(
    /** Recording title in the DR+ archive. */
    val title: String,
    /** Originating TV channel name if available. */
    val channelName: String,
    /** Recording start timestamp or date string if available. */
    val startTime: String,
    /** Recording duration in minutes, or 0 if unknown. */
    val durationMinutes: Int,
    /** Folder name inside the DR+ archive, or empty for root. */
    val folder: String,
)

/** Matching media entry found on a DLNA media server in the local network. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class DlnaSearchHit(
    /** Display title of the matching media item or folder. */
    val title: String,
    /** Friendly name of the DLNA media server hosting this entry. */
    val serverName: String,
    /** Media type label such as video, audio, image, or folder. */
    val mediaType: String,
    /** HTTP streaming URL if the entry is directly playable. */
    val streamUrl: String,
)

/**
 * Native Android 16/17 Gemini AppFunctions service entry point for **Loewe Buddy**.
 * Delegates all remote-control actions directly to the shared [LoeweQuickActionDispatcher]
 * on [Dispatchers.IO] without duplicating SOAP or channel-lookup logic.
 */
@RequiresApi(36)
@AppFunctionServiceEntryPoint(
    serviceName = "LoeweBuddyAppFunctionService",
    appFunctionXmlFileName = "loewe_buddy_app_function_service",
)
abstract class BaseLoeweBuddyAppFunctionService : AppFunctionService() {

    private val dispatcher: LoeweQuickActionDispatcher by lazy {
        LoeweQuickActionDispatcher.create(applicationContext)
    }

    private val tvAppsClient: LoeweTvAppsClient by lazy {
        LoeweTvAppsClient()
    }

    private val dlnaClient: LoeweDlnaClient by lazy {
        LoeweDlnaClient(context = applicationContext)
    }

    /**
     * Lists all configured Loewe TVs saved in Loewe Buddy with their display names and IDs.
     *
     * @return All saved TVs and whether each TV is paired for remote control.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun listConfiguredTvs(): List<ConfiguredTvInfo> = withContext(Dispatchers.IO) {
        dispatcher.listProfiles().map { profile ->
            ConfiguredTvInfo(
                tvId = profile.effectiveApiId,
                name = profile.displayName,
                chassis = profile.chassis,
                isPaired = profile.isPaired,
            )
        }
    }

    /**
     * Reads the current power state, active channel, volume, and mute state of a Loewe TV.
     *
     * @param tvId Optional TV ID or room name; leave empty to target the active TV.
     * @return Live status snapshot of the TV.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun getTvStatus(
        tvId: String? = null,
    ): TvStatusResult = withContext(Dispatchers.IO) {
        val snap = dispatcher.loadCurrentSnapshot(tvApiId = tvId?.takeIf { it.isNotBlank() })
        TvStatusResult(
            tvId = snap.tvApiId,
            tvName = snap.tvName,
            isPoweredOn = snap.isPoweredOn,
            volumePercent = snap.volume ?: -1,
            isMuted = snap.isMuted,
            currentChannel = snap.channelName,
            statusSummary = snap.statusLine,
        )
    }

    /**
     * Powers a Loewe TV on (using Wake-on-LAN and Power On) or puts it into standby.
     *
     * @param turnOn True to switch the TV on, false to put the TV into standby.
     * @param tvId Optional TV ID or room name; leave empty to target the active TV.
     * @return Result of the power command.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun setTvPower(
        turnOn: Boolean,
        tvId: String? = null,
    ): TvActionResult = withContext(Dispatchers.IO) {
        val targetId = tvId?.takeIf { it.isNotBlank() }
        if (turnOn) {
            dispatcher.sendWakeOnLan(tvApiId = targetId)
        }
        val action = if (turnOn) LoeweQuickAction.POWER_ON else LoeweQuickAction.POWER_OFF
        val snap = dispatcher.dispatch(action, tvApiId = targetId)
        TvActionResult(
            success = snap.ok,
            tvId = snap.tvApiId,
            tvName = snap.tvName,
            message = snap.error ?: snap.statusLine,
        )
    }

    /**
     * Sets the audio volume of a Loewe TV to a specific percentage.
     *
     * @param volumePercent Target volume between 0 and 99.
     * @param tvId Optional TV ID or room name; leave empty to target the active TV.
     * @return Confirmation of the updated volume level.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun setTvVolume(
        volumePercent: Int,
        tvId: String? = null,
    ): TvActionResult = withContext(Dispatchers.IO) {
        if (volumePercent !in 0..99) {
            throw AppFunctionInvalidArgumentException("Volume must be between 0 and 99 percent.")
        }
        val snap = dispatcher.setVolumePercent(
            volume = volumePercent,
            tvApiId = tvId?.takeIf { it.isNotBlank() },
        )
        TvActionResult(
            success = snap.ok,
            tvId = snap.tvApiId,
            tvName = snap.tvName,
            message = snap.error ?: snap.statusLine,
        )
    }

    /**
     * Toggles audio mute on or off on a Loewe TV.
     *
     * @param tvId Optional TV ID or room name; leave empty to target the active TV.
     * @return Confirmation of the mute toggle.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun toggleTvMute(
        tvId: String? = null,
    ): TvActionResult = withContext(Dispatchers.IO) {
        val snap = dispatcher.dispatch(
            action = LoeweQuickAction.MUTE_TOGGLE,
            tvApiId = tvId?.takeIf { it.isNotBlank() },
        )
        TvActionResult(
            success = snap.ok,
            tvId = snap.tvApiId,
            tvName = snap.tvName,
            message = snap.error ?: snap.statusLine,
        )
    }

    /**
     * Turns off the TV display panel while keeping sound playing (Audio-Only / Bild aus mode).
     *
     * @param tvId Optional TV ID or room name; leave empty to target the active TV.
     * @return Confirmation that screen-off mode was triggered.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun setTvScreenOff(
        tvId: String? = null,
    ): TvActionResult = withContext(Dispatchers.IO) {
        val snap = dispatcher.dispatch(
            action = LoeweQuickAction.AUDIO_ONLY,
            tvApiId = tvId?.takeIf { it.isNotBlank() },
        )
        TvActionResult(
            success = snap.ok,
            tvId = snap.tvApiId,
            tvName = snap.tvName,
            message = snap.error ?: snap.statusLine,
        )
    }

    /**
     * Sets the built-in sleep timer on a Loewe TV (supported intervals: 15, 30, 45, 60, 90, or 120 minutes).
     *
     * @param minutes Sleep timer duration in minutes between 15 and 120.
     * @param tvId Optional TV ID or room name; leave empty to target the active TV.
     * @return Confirmation of the configured TV sleep timer.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun setTvSleepTimer(
        minutes: Int,
        tvId: String? = null,
    ): TvActionResult = withContext(Dispatchers.IO) {
        if (minutes !in 15..120) {
            throw AppFunctionInvalidArgumentException("Sleep timer must be between 15 and 120 minutes.")
        }
        val snap = dispatcher.sendTvSleepTimerMacro(
            minutes = minutes,
            tvApiId = tvId?.takeIf { it.isNotBlank() },
        )
        TvActionResult(
            success = snap.ok,
            tvId = snap.tvApiId,
            tvName = snap.tvName,
            message = snap.error ?: snap.statusLine,
        )
    }

    /**
     * Cancels an active sleep timer on a Loewe TV.
     *
     * @param tvId Optional TV ID or room name; leave empty to target the active TV.
     * @return Confirmation that the sleep timer was cancelled.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun cancelTvSleepTimer(
        tvId: String? = null,
    ): TvActionResult = withContext(Dispatchers.IO) {
        val snap = dispatcher.sendTvSleepTimerCancelMacro(
            tvApiId = tvId?.takeIf { it.isNotBlank() },
        )
        TvActionResult(
            success = snap.ok,
            tvId = snap.tvApiId,
            tvName = snap.tvName,
            message = snap.error ?: snap.statusLine,
        )
    }

    /**
     * Switches a Loewe TV to a channel matched by channel number or channel name.
     *
     * @param channelQuery Channel number (such as 1 or 4) or channel name (such as Das Erste or ZDF).
     * @param tvId Optional TV ID or room name; leave empty to target the active TV.
     * @return Confirmation of the channel switch.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun switchTvChannel(
        channelQuery: String,
        tvId: String? = null,
    ): TvActionResult = withContext(Dispatchers.IO) {
        val clean = channelQuery.trim()
        if (clean.isBlank()) {
            throw AppFunctionInvalidArgumentException("Channel query must not be empty.")
        }
        val targetId = tvId?.takeIf { it.isNotBlank() }
        val repo = LoewePreferencesRepository(applicationContext)
        val settings = repo.settingsFlow.first()
        val targetProfile = dispatcher.resolveTargetTv(settings, targetId)
        val tvKey = targetProfile?.id?.ifBlank { null } ?: settings.effectiveTvIp
        val offline = LoeweOfflineChannelStore(applicationContext).load(tvKey)
        val allChannels = offline?.channelsByView?.values?.flatten().orEmpty()
            .distinctBy { it.locator.ifBlank { it.caption } }

        val asNumber = clean.toIntOrNull()
        val matched = if (asNumber != null) {
            allChannels.firstOrNull { it.channelNumber == asNumber }
        } else {
            val lower = clean.lowercase(Locale.ROOT)
            allChannels.firstOrNull { it.caption.equals(clean, ignoreCase = true) }
                ?: allChannels.firstOrNull { it.caption.lowercase(Locale.ROOT).startsWith(lower) }
                ?: allChannels.firstOrNull { it.caption.lowercase(Locale.ROOT).contains(lower) }
        }

        if (matched != null && matched.locator.isNotBlank()) {
            val snap = dispatcher.zapToLocator(matched.locator, tvApiId = targetId)
            return@withContext TvActionResult(
                success = snap.ok,
                tvId = snap.tvApiId,
                tvName = snap.tvName,
                message = if (snap.ok) "Umgeschaltet auf ${matched.caption}" else (snap.error ?: snap.statusLine),
            )
        }
        if (asNumber != null && asNumber in 0..9) {
            val snap = dispatcher.sendRawKeyCode(asNumber, tvApiId = targetId)
            return@withContext TvActionResult(
                success = snap.ok,
                tvId = snap.tvApiId,
                tvName = snap.tvName,
                message = if (snap.ok) "Programmplatz $asNumber gewählt" else (snap.error ?: snap.statusLine),
            )
        }
        throw AppFunctionElementNotFoundException("Channel '$clean' was not found in the saved channel list.")
    }

    /**
     * Plays a YouTube video on a Loewe TV by search term, URL, or video ID without restarting an already open YouTube TV app.
     *
     * @param queryOrVideoId Search term, YouTube URL, or 11-character video ID; leave empty to open YouTube without restarting it.
     * @param tvId Optional TV ID or room name; leave empty to target the active TV.
     * @return Confirmation of the YouTube playback or app launch.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun playYouTubeOnTv(
        queryOrVideoId: String? = null,
        tvId: String? = null,
    ): TvActionResult = withContext(Dispatchers.IO) {
        val targetId = tvId?.takeIf { it.isNotBlank() }
        val repo = LoewePreferencesRepository(applicationContext)
        val settings = repo.settingsFlow.first()
        val profile = dispatcher.resolveTargetTv(settings, targetId)
        val host = profile?.ip?.ifBlank { null } ?: settings.effectiveTvIp
        val resolvedId = profile?.effectiveApiId ?: targetId.orEmpty()
        val resolvedName = profile?.displayName ?: "Loewe TV"
        if (host.isBlank()) {
            throw AppFunctionElementNotFoundException("No Loewe TV is configured.")
        }
        val persistedScreenId = profile?.youtubeScreenId?.takeIf { it.isNotBlank() }
        val clean = queryOrVideoId?.trim().orEmpty()
        if (clean.isBlank()) {
            val ensure = tvAppsClient.ensureDialAppRunning(
                host = host,
                dialAppName = "YouTube",
                knownScreenId = persistedScreenId,
            )
            return@withContext TvActionResult(
                success = ensure.isSuccess,
                tvId = resolvedId,
                tvName = resolvedName,
                message = when {
                    ensure.isFailure -> ensure.exceptionOrNull()?.message ?: "YouTube nicht erreichbar."
                    ensure.getOrDefault(false) -> "YouTube läuft bereits auf $resolvedName (kein Neustart)."
                    else -> "YouTube auf $resolvedName gestartet."
                },
            )
        }
        var videoId = LoeweTvAppsClient.extractYouTubeVideoId(clean)
        var title = clean
        if (videoId == null) {
            val hits = tvAppsClient.searchYouTube(clean, maxResults = 5)
            val top = hits.firstOrNull()
                ?: throw AppFunctionElementNotFoundException("No YouTube video found for '$clean'.")
            videoId = top.videoId
            title = top.title
        }
        val playRes = tvAppsClient.playYouTubeVideo(
            host = host,
            videoId = videoId,
            dialAppName = "YouTube",
            knownScreenId = persistedScreenId,
        )
        val result = playRes.getOrNull()
        val discoveredScreenId = result?.screenId?.trim().orEmpty()
        if (discoveredScreenId.isNotBlank() && discoveredScreenId != persistedScreenId) {
            runCatching { repo.saveYouTubeScreenId(discoveredScreenId) }
        }
        TvActionResult(
            success = playRes.isSuccess,
            tvId = resolvedId,
            tvName = resolvedName,
            message = if (playRes.isSuccess) {
                if (result?.usedExistingSession == true) "YouTube gewechselt (ohne Neustart): $title" else "YouTube gestartet: $title"
            } else {
                playRes.exceptionOrNull()?.message ?: "YouTube-Wiedergabe fehlgeschlagen."
            },
        )
    }

    /**
     * Searches recordings stored in the DR+ hard-disk archive of a Loewe TV.
     *
     * @param query Search keyword matched against recording title, channel name, or folder.
     * @param tvId Optional TV ID or room name; leave empty to target the active TV.
     * @return Matching DR+ recordings from the TV archive.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun searchDrPlusArchive(
        query: String,
        tvId: String? = null,
    ): List<DrPlusSearchHit> = withContext(Dispatchers.IO) {
        val needle = query.trim()
        if (needle.isBlank()) {
            throw AppFunctionInvalidArgumentException("DR+ search query must not be empty.")
        }
        val repo = LoewePreferencesRepository(applicationContext)
        val settings = repo.settingsFlow.first()
        val profile = dispatcher.resolveTargetTv(settings, tvId?.takeIf { it.isNotBlank() })
        val host = profile?.ip?.ifBlank { null } ?: settings.effectiveTvIp
        val clientId = profile?.clientId?.ifBlank { null } ?: settings.effectiveClientId.orEmpty()
        if (host.isBlank() || clientId.isBlank()) {
            throw AppFunctionElementNotFoundException("No paired Loewe TV is configured for DR+ archive access.")
        }
        val page = LoeweSoapClient().getDRPlusArchive(
            host = host,
            clientId = clientId,
            startIndex = 0,
            maxItems = 150,
            forceRefresh = false,
        )
        page.items.filter { item ->
            item.caption.contains(needle, ignoreCase = true) ||
                item.channelName.contains(needle, ignoreCase = true) ||
                item.folder.contains(needle, ignoreCase = true)
        }.take(20).map { item ->
            DrPlusSearchHit(
                title = item.caption,
                channelName = item.channelName,
                startTime = item.startTime,
                durationMinutes = ((item.durationSeconds ?: 0L) / 60L).toInt(),
                folder = item.folder,
            )
        }
    }

    /**
     * Searches files and folders across DLNA media servers on the local home network.
     *
     * @param query Search keyword matched against media file and folder titles.
     * @param serverName Optional DLNA server name filter; leave empty to search the primary discovered server.
     * @return Matching DLNA media entries.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun searchDlnaMedia(
        query: String,
        serverName: String? = null,
    ): List<DlnaSearchHit> = withContext(Dispatchers.IO) {
        val needle = query.trim()
        if (needle.isBlank()) {
            throw AppFunctionInvalidArgumentException("DLNA search query must not be empty.")
        }
        val repo = LoewePreferencesRepository(applicationContext)
        val settings = repo.settingsFlow.first()
        val knownIps = settings.tvProfiles.mapNotNull { it.ip.takeIf(String::isNotBlank) }
        val servers = dlnaClient.discoverDlnaDevices(knownIps = knownIps).filter { it.isMediaServer }
        val preferredServer = serverName?.trim()?.takeIf { it.isNotBlank() }?.let { filter ->
            servers.firstOrNull { it.friendlyName.contains(filter, ignoreCase = true) }
        } ?: settings.lastDlnaServerKey.takeIf { it.isNotBlank() }?.let { savedKey ->
            servers.firstOrNull { "${it.udn}|${it.ip}" == savedKey || it.udn == savedKey }
        } ?: servers.firstOrNull()
            ?: throw AppFunctionElementNotFoundException("No DLNA media server was discovered on the local network.")

        val hits = dlnaClient.searchDirectoryRecursive(
            server = preferredServer,
            rootObjectId = "0",
            query = needle,
            maxDepth = 5,
            maxVisitedFolders = 120,
            maxResults = 25,
        )
        hits.map { entry ->
            val type = when {
                entry.isContainer -> "folder"
                entry.mimeType.startsWith("audio/", ignoreCase = true) -> "audio"
                entry.mimeType.startsWith("image/", ignoreCase = true) -> "image"
                else -> "video"
            }
            DlnaSearchHit(
                title = entry.title,
                serverName = preferredServer.friendlyName,
                mediaType = type,
                streamUrl = entry.streamUrl.orEmpty(),
            )
        }
    }

    /**
     * Parses and executes a natural-language German or English Loewe TV voice command.
     *
     * @param spokenCommand Natural-language TV command, such as 'Lautstärke 25', 'Bild aus', 'Schalte auf ZDF', or 'YouTube Loewe Reference'.
     * @param tvId Optional TV ID or room name; leave empty to target the active TV.
     * @return Outcome of the interpreted TV command.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    internal suspend fun executeVoiceCommand(
        spokenCommand: String,
        tvId: String? = null,
    ): TvActionResult = withContext(Dispatchers.IO) {
        val targetId = tvId?.takeIf { it.isNotBlank() }
        when (val cmd = LoeweVoiceCommandParser.parse(spokenCommand)) {
            LoeweVoiceCommand.PowerOn -> setTvPower(turnOn = true, tvId = targetId)
            LoeweVoiceCommand.PowerOff -> setTvPower(turnOn = false, tvId = targetId)
            LoeweVoiceCommand.MuteToggle -> toggleTvMute(tvId = targetId)
            is LoeweVoiceCommand.SetVolume -> setTvVolume(cmd.percent, tvId = targetId)
            is LoeweVoiceCommand.VolumeDelta -> {
                val action = if (cmd.up) LoeweQuickAction.VOLUME_UP else LoeweQuickAction.VOLUME_DOWN
                var last = dispatcher.dispatch(action, tvApiId = targetId)
                repeat((cmd.steps - 1).coerceIn(0, 3)) {
                    last = dispatcher.dispatch(action, tvApiId = targetId)
                }
                TvActionResult(last.ok, last.tvApiId, last.tvName, last.error ?: last.statusLine)
            }
            LoeweVoiceCommand.ScreenOff -> setTvScreenOff(tvId = targetId)
            LoeweVoiceCommand.RadioMode -> {
                val snap = dispatcher.dispatch(LoeweQuickAction.RADIO_MODE, tvApiId = targetId)
                TvActionResult(snap.ok, snap.tvApiId, snap.tvName, snap.error ?: snap.statusLine)
            }
            is LoeweVoiceCommand.SleepTimer -> setTvSleepTimer(cmd.minutes, tvId = targetId)
            LoeweVoiceCommand.SleepTimerOff -> cancelTvSleepTimer(tvId = targetId)
            is LoeweVoiceCommand.ChannelByNumber -> switchTvChannel(cmd.channelNumber.toString(), tvId = targetId)
            is LoeweVoiceCommand.ChannelByName -> switchTvChannel(cmd.query, tvId = targetId)
            is LoeweVoiceCommand.YouTubeSearch -> playYouTubeOnTv(queryOrVideoId = cmd.query, tvId = targetId)
            is LoeweVoiceCommand.LaunchApp -> {
                if (cmd.appId == "youtube") {
                    playYouTubeOnTv(queryOrVideoId = "", tvId = targetId)
                } else {
                    throw AppFunctionInvalidArgumentException("App '${cmd.appId}' can only be launched inside Loewe Buddy.")
                }
            }
            is LoeweVoiceCommand.SearchDrPlus -> {
                val hits = searchDrPlusArchive(query = cmd.query, tvId = targetId)
                TvActionResult(
                    success = true,
                    tvId = targetId.orEmpty(),
                    tvName = "DR+ Archiv",
                    message = if (hits.isEmpty()) {
                        "Keine DR+-Aufnahmen zu „${cmd.query}“ gefunden."
                    } else {
                        "${hits.size} DR+-Treffer: ${hits.take(3).joinToString(", ") { it.title }}"
                    },
                )
            }
            is LoeweVoiceCommand.SearchDlna -> {
                val hits = searchDlnaMedia(query = cmd.query)
                TvActionResult(
                    success = true,
                    tvId = targetId.orEmpty(),
                    tvName = "DLNA",
                    message = if (hits.isEmpty()) {
                        "Keine DLNA-Dateien zu „${cmd.query}“ gefunden."
                    } else {
                        "${hits.size} DLNA-Treffer: ${hits.take(3).joinToString(", ") { it.title }}"
                    },
                )
            }
            LoeweVoiceCommand.QueryStatus -> {
                val st = getTvStatus(tvId = targetId)
                TvActionResult(true, st.tvId, st.tvName, st.statusSummary)
            }
            is LoeweVoiceCommand.Unknown ->
                throw AppFunctionInvalidArgumentException("Unsupported or unrecognized TV command: '$spokenCommand'.")
        }
    }
}
