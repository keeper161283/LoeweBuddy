package de.loewe.remote.data.soap

/**
 * Fehlerhierarchie für Transport-, Timeout-, SOAP- und Parsing-Fehler.
 */
sealed class LoeweApiException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

class LoeweTimeoutException(
    message: String,
    cause: Throwable? = null,
) : LoeweApiException(message, cause)

class LoeweNetworkException(
    message: String,
    val httpStatusCode: Int? = null,
    cause: Throwable? = null,
) : LoeweApiException(message, cause)

class LoeweSoapFaultException(
    val fault: LoeweSoapFault,
) : LoeweApiException("SOAP Fault [${fault.faultCode}]: ${fault.faultString}")

class LoeweXmlParseException(
    message: String,
    cause: Throwable? = null,
) : LoeweApiException(message, cause)

class LoewePairingRequiredException(
    message: String = "Für diesen Aufruf ist eine gekoppelte ClientId erforderlich.",
) : LoeweApiException(message)

class ExperimentalFeatureDisabledException(
    val featureName: String,
) : LoeweApiException(
    "Experimentelle Funktion '$featureName' ist deaktiviert (nicht als Standardmethode in remote_api_1.0.47 spezifiziert).",
)

data class LoeweSoapFault(
    val faultCode: String,
    val faultString: String,
    val detail: String? = null,
)

/**
 * Ergebnis von `GetDeviceData` (funktioniert auch ohne ClientId zur Discovery).
 */
data class DeviceData(
    val fcid: Long? = null,
    val clientId: String? = null,
    val chassis: String = "",
    val swVersion: String = "",
    val macAddress: String = "",
    val macAddressWlan: String? = null,
    val deviceName: String? = null,
    val modelName: String? = null,
    val articleNumber: String? = null,
    val serialNumber: String? = null,
    val drPlusAvailable: Boolean? = null,
    val rawFields: Map<String, String> = emptyMap(),
) {
    val resolvedModelName: String
        get() = LoeweModelCatalog.resolveModelName(
            explicitModel = modelName,
            articleNumber = articleNumber,
            serialNumber = serialNumber,
            deviceName = deviceName,
            rawFields = rawFields,
        ) ?: modelName?.ifBlank { null }
            ?: deviceName?.ifBlank { null }
            ?: chassis.ifBlank { "Loewe TV" }
}

/**
 * AccessStatus aus `RequestAccess`.
 */
enum class AccessStatus {
    ACCEPTED,
    PENDING,
    DENIED,
    FULL,
    UNKNOWN;

    companion object {
        fun fromWire(value: String?): AccessStatus = when (value?.trim()?.lowercase()) {
            "accepted" -> ACCEPTED
            "pending" -> PENDING
            "denied" -> DENIED
            "full" -> FULL
            else -> UNKNOWN
        }
    }
}

data class RequestAccessResult(
    val fcid: Long? = null,
    val clientId: String,
    val accessStatus: AccessStatus,
    val rawAccessStatus: String = "",
)

/**
 * Ergebnis von `GetCurrentStatus` (inkl. Toleranz gegenüber vermischten
 * `GetCurrentPlayback` / `Itv.fcid`-Tags aus Kap. 9.11 sowie DR+-Wiedergabezustand).
 */
data class CurrentStatus(
    val fcid: Long? = null,
    val clientId: String? = null,
    val power: String = "",
    val isPoweredOn: Boolean = false,
    val isStandby: Boolean = false,
    val locator: String? = null,
    val player: String? = null,
    val playbackMode: String = "",
    val hdrPlayerState: String = "",
    val hdrSpeed: String = "",
    val serviceName: String? = null,
    val currentEventTitle: String? = null,
    val currentEventExtendedInfo: String? = null,
    val currentEventDurationSeconds: Long? = null,
    val drPlusPositionSeconds: Long? = null,
    val drPlusPositionCapturedAtMs: Long = 0L,
    val drPlusTrackUri: String? = null,
    val volume: Int? = null,
    val isMuted: Boolean? = null,
    val systemLocked: Boolean? = null,
    val drPlusRecordingActive: Boolean? = null,
    val systemSettingsHash: String? = null,
    val channelListHash: String? = null,
    val timerListHash: String? = null,
    val drPlusArchiveHash: String? = null,
    val rawFields: Map<String, String> = emptyMap(),
) {
    /** True, sobald auf dem TV eine DR+-Aufnahme oder Timeshift-Wiedergabe aktiv ist. */
    val isDrPlusPlaybackActive: Boolean
        get() {
            val mode = playbackMode.trim().lowercase()
            val state = hdrPlayerState.trim().lowercase()
            val loc = locator.orEmpty().trim().lowercase()
            return mode == "drplus" ||
                state in setOf("playback", "timeshift_playback", "media_prepare", "playing") ||
                loc.startsWith("drplus://") ||
                loc.startsWith("hdr://")
        }

    val isTimeshiftPlayback: Boolean
        get() = hdrPlayerState.trim().equals("timeshift_playback", ignoreCase = true)

    /** True, sobald der TV im Radio- oder Internetradio-Betrieb läuft. */
    val isRadioMode: Boolean
        get() {
            val p = power.trim().lowercase()
            val m = playbackMode.trim().lowercase()
            val pl = player.orEmpty().trim().lowercase()
            val loc = locator.orEmpty().trim().lowercase()
            val svc = serviceName.orEmpty().trim().lowercase()
            val rawType = listOf("servicetype", "mediatype", "devicemode", "channeltype", "currentmode", "type", "mediaclass", "mimetype")
                .mapNotNull { rawFields[it]?.trim()?.lowercase() }
            val rawSaysRadio = rawType.any {
                it.contains("radio") || it.contains("vtuner") || it == "audio" || it.startsWith("audio/") || it == "2"
            }
            return p == "radio" ||
                p.contains("radio") ||
                m == "radio" ||
                m.contains("radio") ||
                m.contains("vtuner") ||
                pl.contains("radio") ||
                pl.contains("vtuner") ||
                loc.contains("dvb-radio") ||
                loc.contains("internetradio") ||
                loc.contains("webradio") ||
                loc.contains("vtuner") ||
                loc.contains("tunein") ||
                loc.startsWith("radio:") ||
                loc.contains(":radio:") ||
                svc.contains("internetradio") ||
                svc.contains("vtuner") ||
                rawSaysRadio
        }

    /** True, sobald der TV im Internetradio-/Webradio-Betrieb (MediaNet / vTuner) läuft. */
    val isInternetRadioMode: Boolean
        get() {
            val m = playbackMode.trim().lowercase()
            val pl = player.orEmpty().trim().lowercase()
            val loc = locator.orEmpty().trim().lowercase()
            val svc = serviceName.orEmpty().trim().lowercase()
            val evt = currentEventTitle.orEmpty().trim().lowercase()
            val allText = "$m $pl $loc $svc $evt"
            return allText.contains("internetradio") ||
                allText.contains("internet radio") ||
                allText.contains("webradio") ||
                allText.contains("vtuner") ||
                allText.contains("tunein") ||
                allText.contains("shoutcast") ||
                allText.contains("icecast") ||
                loc.endsWith(".pls") ||
                loc.endsWith(".m3u") ||
                loc.endsWith(".m3u8")
        }

    /** Lesbares Wiedergabe-Geschwindigkeitslabel (z. B. PLAY, PAUSE, ►►, ◄◄). */
    val drPlusSpeedLabel: String
        get() {
            val raw = hdrSpeed.trim().lowercase()
            return when {
                raw.isBlank() || raw == "play" || raw == "normal" -> "▶ PLAY"
                raw == "pause" || raw == "paused" -> "❚❚ PAUSE"
                raw.startsWith("forw") || raw.contains("fast_forward") || raw.startsWith("ff") -> "►► VORLAUF"
                raw.startsWith("back") || raw.contains("rewind") || raw.startsWith("rw") -> "◄◄ RÜCKLAUF"
                raw.contains("slow") -> "▶ ZEITLUPE"
                else -> raw.uppercase()
            }
        }
}

/**
 * Detail-Ergebnis von `GetCurrentEvent` (inkl. ExtendedInfo und Dauer aus `ScheduledTime`).
 */
data class CurrentEventDetails(
    val serviceName: String? = null,
    val title: String? = null,
    val extendedInfo: String? = null,
    val startTimeEpochSeconds: Long? = null,
    val durationSeconds: Long? = null,
)

/**
 * Tastenmodus für `InjectRCKey`.
 */
enum class RCKeyMode(val wireValue: String) {
    PRESS("press"),
    REPEAT("repeat"),
    DELAYED("delayed"),
    RELEASE("release"),
}

data class RCKeyEvent(
    val value: Int,
    val mode: RCKeyMode,
    val alphabet: String = LoeweSoapConfig.DEFAULT_RC_ALPHABET,
)

/**
 * Verifizierte RC-Tastencodes für das Loewe-Alphabet `l2700` (Chassis SL320/SL420).
 * Wichtig: DR+/Player-Tasten (Play, Pause, Stop, Rück-/Vorlauf, Record) verwenden ein eigenes
 * Alphabet (`l2700-hdr`, Kap. 9.4.1.2) -> siehe [LoeweHdrKeys].
 */
object LoeweRCKeys {
    const val DIGIT_0 = 0
    const val DIGIT_1 = 1
    const val DIGIT_2 = 2
    const val DIGIT_3 = 3
    const val DIGIT_4 = 4
    const val DIGIT_5 = 5
    const val DIGIT_6 = 6
    const val DIGIT_7 = 7
    const val DIGIT_8 = 8
    const val DIGIT_9 = 9
    /** Offizielle Assist-PIP-Taste für SL3xx/SL4xx (`PIP_HASH`, Spec S. 25 & RS232-Spec S. 36). */
    const val PIP = 88
    /** Legacy-PIP-Code (`l2700`, Spec S. 24). */
    const val PIP_LEGACY = 10
    const val MENU = 11
    const val POWER = 12
    const val MUTE = 13
    const val EPG = 15
    const val RIGHT = 16
    const val LEFT = 17
    const val VOLUME_DOWN = 20
    const val VOLUME_UP = 21
    const val POWER_ON = 22
    const val CHANNEL_DOWN = 23
    const val CHANNEL_UP = 24
    const val POWER_OFF = 25
    const val GREEN = 26
    const val RED = 27
    const val UP = 32
    const val DOWN = 33
    const val PIC = 35
    const val OK = 38
    const val BLUE = 40
    const val YELLOW = 43
    const val HOME = 49
    const val TEXT = 60
    const val BACK = 63
    const val SOUND = 64
    const val EXIT = 65
    const val TV_MODE = 72
    const val RADIO_MODE = 73
    const val INFO = 79
    const val ASPECT = 90
    /**
     * Physische `DR+`-Taste auf SL320/SL420 (Code `91`):
     * - **Kurz drücken** (`press` + `release`): öffnet das **DR+ Archiv**
     * - **Lang drücken** (`press` + `repeat` + `delayed` + `release`): öffnet die **Timer-Übersicht**
     */
    const val DR_PLUS = 91
    const val TIMER = 91
    const val DR_ARCHIVE_LEGACY = 92

    // Direkte Quellen-Tastencodes nach Loewe Remote API Spec Kap. 9.4.1.1 (S. 25)
    const val AV1 = 114
    const val AV2 = 115
    const val AV3 = 116
    const val AVS = 117
    const val VGA = 118
    const val HDMI1 = 119
    const val COMP = 120
    const val HDMI2 = 121
    const val HDMI3 = 122
    const val HDMI4 = 123
    const val VIDEO_IN = 124
    const val SPDIF_IN = 125

    // Kompatibilitäts-Aliase für Player-/Recorder-Codes (müssen mit alphabet="l2700-hdr" gesendet werden!)
    const val PAUSE = LoeweHdrKeys.PAUSE
    const val REWIND = LoeweHdrKeys.REWIND
    const val FAST_FORWARD = LoeweHdrKeys.FAST_FORWARD
    const val PLAY = LoeweHdrKeys.PLAY
    const val STOP = LoeweHdrKeys.STOP
    const val RECORD = LoeweHdrKeys.RECORD
}

/**
 * DR+-Recorder- und Player-Tasten im separaten Loewe-Alphabet `l2700-hdr` (Remote API Spec 9.4.1.2).
 * Auf SL320/SL420 funktionieren Play/Pause/Stop/Rewind/FastForward/Record ausschließlich über `l2700-hdr`!
 */
object LoeweHdrKeys {
    const val ALPHABET: String = LoeweSoapConfig.HDR_RC_ALPHABET
    const val PAUSE = 41
    const val REWIND = 50
    const val FAST_FORWARD = 52
    const val PLAY = 53
    const val STOP = 54
    const val RECORD = 55
}

/**
 * Sondertasten-Scancodes für `InjectKeyboardKey` mit `modifiers="scancode"` (Remote API Spec 9.4.2, S. 26).
 * Loewe SL320/SL420 nutzt Linux-evdev-Scancodes (deutsches Layout; z. B. `18` = E, `14` = Backspace, `28` = Enter).
 */
object LoeweKeyboardScancodes {
    const val ESCAPE = 1
    const val BACKSPACE = 14
    const val TAB = 15
    const val ENTER = 28
    const val DELETE = 111
}

data class KeyInjectionResult(
    val fcid: Long,
    val acknowledged: Boolean,
    val rawResponseEmpty: Boolean = false,
)

data class ChannelListSummary(
    val uuid: String = "",
    val view: String = "",
    val name: String = "",
    val mediaType: String = "",
    val itemCount: Int? = null,
) {
    val effectiveViewId: String
        get() = view.ifBlank { uuid }

    /** Nur vom Nutzer angelegte Favoritenlisten (`favlist...`) dürfen über SOAP bearbeitet werden. */
    val isEditableFavoriteList: Boolean
        get() = effectiveViewId.startsWith("favlist", ignoreCase = true)

    val isAvInputList: Boolean
        get() = effectiveViewId.startsWith("avlist", ignoreCase = true)
}

data class ListOfChannelListsResult(
    val fcid: Long? = null,
    val lists: List<ChannelListSummary> = emptyList(),
    val fromCache: Boolean = false,
)

data class ChannelItem(
    val uuid: String = "",
    val caption: String = "",
    val channelNumber: Int? = null,
    val locator: String = "",
    val streamingUrl: String? = null,
    val thumbnailUrl: String? = null,
    val mediaType: String = "",
    val attributes: Map<String, String> = emptyMap(),
) {
    /**
     * Erkennt HDMI-Ports und externe AV-/Audio-Schnittstellen (z. B. `channel://4:hdmi4:...`,
     * `channel://8:ANALOG:...`, `avlist*`, HDMI 1–4, AV, AVS, VGA, PC, Audio In).
     */
    val isExternalInput: Boolean
        get() = externalInputBadge != null

    val externalInputBadge: String?
        get() {
            val name = caption.trim().lowercase()
            val loc = locator.trim().lowercase()
            val type = mediaType.trim().lowercase()
            return when {
                name.contains("hdmi") || loc.contains(":hdmi") || loc.startsWith("hdmi:") || loc.contains("/hdmi") || type.contains("hdmi") -> "HDMI"
                name == "av" || name.startsWith("av ") || name.startsWith("av-") || name.startsWith("avs") ||
                    name == "video" || name.contains("scart") || name.contains("component") || name.contains("composite") ||
                    name.contains("s-video") || name.contains("svideo") || name.contains("cinch") ||
                    loc.contains(":analog") || loc.contains(":av") || loc.startsWith("av:") || loc.startsWith("scart:") ||
                    loc.startsWith("ext:") || type.contains("av") || type.contains("ext") -> "AV"
                name == "vga" || name.startsWith("vga ") || name == "pc" || name.startsWith("pc ") ||
                    name.contains("displayport") || loc.contains(":vga") || loc.startsWith("vga:") -> "PC / VGA"
                name.contains("audio in") || name.contains("spdif") || name.contains("optical") ||
                    name.contains("toslink") || name.contains("aux") || loc.contains(":audio") || loc.startsWith("audio:") -> "AUDIO IN"
                loc.startsWith("input:") || type == "input" || type == "external" -> "AV / EXT"
                else -> null
            }
        }
}

data class ChannelListResult(
    val fcid: Long? = null,
    val channelListView: String = "",
    val sequenceNumber: Long? = null,
    val totalResults: Int? = null,
    val hash: String? = null,
    val items: List<ChannelItem> = emptyList(),
    val fromCache: Boolean = false,
)

data class MediaItemDetails(
    val fcid: Long? = null,
    val uuid: String = "",
    val title: String = "",
    val shortInfo: String = "",
    val channelName: String = "",
    val channelNumber: Int? = null,
    val locator: String = "",
    val streamingUrl: String? = null,
    val thumbnailUrl: String? = null,
    val mimeType: String? = null,
    val startTime: String = "",
    val durationSeconds: Long? = null,
    val resumePosMs: Long? = null,
    val description: String = "",
    val rawFields: Map<String, String> = emptyMap(),
)

data class EpgEventItem(
    val uuid: String = "",
    val title: String = "",
    val shortInfo: String = "",
    val description: String = "",
    val channelName: String = "",
    val channelUuid: String = "",
    val locator: String = "",
    val startTimeEpochSeconds: Long? = null,
    val endTimeEpochSeconds: Long? = null,
    val startTimeRaw: String = "",
    val endTimeRaw: String = "",
    val durationSeconds: Long? = null,
    val thumbnailUrl: String? = null,
    val isCurrent: Boolean = false,
    val source: String = "",
) {
    val isLiveNow: Boolean
        get() {
            if (isCurrent) return true
            val nowSec = System.currentTimeMillis() / 1000L
            val s = startTimeEpochSeconds ?: return false
            val e = endTimeEpochSeconds ?: return false
            return nowSec in s until e
        }

    val isFuture: Boolean
        get() {
            if (isLiveNow) return false
            val nowSec = System.currentTimeMillis() / 1000L
            return startTimeEpochSeconds?.let { it > nowSec - 60L } ?: true
        }
}

data class EpgResult(
    val fcid: Long? = null,
    val totalResults: Int? = null,
    val events: List<EpgEventItem> = emptyList(),
    val fromCache: Boolean = false,
)

data class ActiveStream(
    val title: String,
    val subtitle: String = "",
    val streamUrl: String,
    val fallbackUrls: List<String> = emptyList(),
    val isLive: Boolean,
    val sourceLocator: String = "",
) {
    val allCandidateUrls: List<String>
        get() = (listOf(streamUrl) + fallbackUrls)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
}

data class ZapToMediaResult(
    val fcid: Long? = null,
    val resultCode: String? = null,
    val success: Boolean = true,
)

data class VolumeChannel(
    val id: String = "master",
    val value: Int = 0,
    val min: Int = 0,
    val max: Int = 99,
    val muted: Boolean = false,
)

data class VolumesResult(
    val fcid: Long? = null,
    val masterVolume: Int? = null,
    val isMuted: Boolean? = null,
    val channels: List<VolumeChannel> = emptyList(),
)

data class DRPlusItem(
    val uuid: String = "",
    val ancestorUuid: String = "",
    val folder: String = "",
    val isFolder: Boolean = false,
    val caption: String = "",
    val subtitle: String = "",
    val channelName: String = "",
    val locator: String = "",
    val streamingUrl: String? = null,
    val thumbnailUrl: String? = null,
    val startTime: String = "",
    val durationSeconds: Long? = null,
    val resumePosMs: Long? = null,
    val description: String = "",
    val isProtected: Boolean = false,
    val isSeen: Boolean = false,
    val rawFields: Map<String, String> = emptyMap(),
)

data class DRPlusArchiveResult(
    val fcid: Long? = null,
    val sequenceNumber: Long? = null,
    val totalResults: Int? = null,
    val hash: String? = null,
    val items: List<DRPlusItem> = emptyList(),
    val fromCache: Boolean = false,
)

data class TimerItem(
    val uuid: String = "",
    val sourceAncestorUuid: String = "",
    val title: String = "",
    val channelName: String = "",
    val channelNumber: String = "",
    val locator: String = "",
    val startTimeEpochSeconds: Long? = null,
    val endTimeEpochSeconds: Long? = null,
    val startTimeRaw: String = "",
    val endTimeRaw: String = "",
    val recordingType: String = "",
    val attributes: Int = 0,
    val state: String = "",
    val rawFields: Map<String, String> = emptyMap(),
) {
    val isRecordingNow: Boolean
        get() = (attributes and 0x80) != 0 || state.contains("rec", ignoreCase = true)

    val hasConflict: Boolean
        get() = (attributes and 0x20) != 0

    val isSeriesEpisode: Boolean
        get() = (attributes and 0x2000) != 0
}

data class TimerListResult(
    val fcid: Long? = null,
    val sequenceNumber: Long? = null,
    val totalResults: Int? = null,
    val hash: String? = null,
    val items: List<TimerItem> = emptyList(),
    val fromCache: Boolean = false,
)

data class ProgramTimerRequest(
    val locator: String,
    val title: String,
    val startTimeEpochSeconds: Long,
    val endTimeEpochSeconds: Long,
    val recordingType: String = "default",
    val repeatDays: Int = 0,
    val sourceUuid: String? = null,
    val sourceAncestorUuid: String? = null,
    val destinationVolumeId: String? = null,
    val descrambling: String? = null,
)

data class ProgramTimerResult(
    val fcid: Long? = null,
    val timerUuid: String? = null,
    val status: String = "",
    val acknowledged: Boolean = true,
    val hasConflict: Boolean = false,
    val conflictMessage: String? = null,
    val delayedNote: Boolean = true,
)

/**
 * Ergebnis von `GetSettings` / `SetSetting` (Kap. 9.19 inkl. Flag-Quirk `10 (disabled)`).
 */
data class LoeweSetting(
    val id: String,
    val value: String,
    val enabledFlag: Boolean? = null,
    val rawFlag: String? = null,
)

data class SettingsResult(
    val fcid: Long? = null,
    val settings: List<LoeweSetting> = emptyList(),
) {
    fun valueOf(id: String): String? =
        settings.firstOrNull { it.id.equals(id, ignoreCase = true) }?.value

    fun boolOf(id: String): Boolean? {
        val setting = settings.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: return null
        return setting.enabledFlag ?: LoeweResponseParser.parseLoeweSettingFlag(setting.value)
    }

    val multiroomActive: Boolean? get() = boolOf("MultiroomActive")
    val wolEnable: Boolean? get() = boolOf("WolEnable")
    val wolInteractive: Boolean? get() = boolOf("WolInteractive")
    val remoteRecEnabled: Boolean? get() = boolOf("RemoterecEnabled")
    val remoteRecEmail: String? get() = valueOf("RemoterecEmailAddress")?.takeIf { it.isNotBlank() }
    val remoteRecPin: String? get() = valueOf("RemoterecEmailSecurePin")?.takeIf { it.isNotBlank() }
    val streamingShareServer: Boolean? get() = boolOf("StreamingShareServer")
    val rendererState: Boolean? get() = boolOf("RendererState")
    val networkHostName: String? get() = valueOf("NetworkHostName")?.takeIf { it.isNotBlank() }
    val tvServiceAudioIndex: Int? get() = valueOf("TvServiceAudioIndex")?.toIntOrNull()
    val tvServiceSubtitleIndex: Int? get() = valueOf("TvServiceSubtitleIndex")?.toIntOrNull()
}

/**
 * Speicher-/Medien-Volume aus `GetVolumes` (Remote API Spec Kap. 9.20, S. 64–65).
 */
data class LoeweStorageVolume(
    val id: String,
    val rawName: String,
    val purposeMask: Long,
) {
    val isInternal: Boolean get() = (purposeMask and 0x00000001L) != 0L || (purposeMask and 0x00000002L) != 0L
    val isExternal: Boolean get() = (purposeMask and 0x00000004L) != 0L
    val isNetwork: Boolean get() = (purposeMask and 0x00000010L) != 0L
    val isPvrArchive: Boolean get() = (purposeMask and 0x00000200L) != 0L
    val isTimeshift: Boolean get() = (purposeMask and 0x00000400L) != 0L

    val displayName: String
        get() = when {
            rawName == "#3063" || rawName == "#3058" -> "DR+ Archiv (Intern)"
            rawName.startsWith("#") && isPvrArchive -> "DR+ Archiv"
            rawName.isNotBlank() -> rawName.removePrefix("TV:").trim()
            else -> id
        }
}

/**
 * Ergebnis einer Feature-Upgrade-Abfrage (`GetFeature`, Remote API Spec Kap. 9.18).
 */
data class LoeweFeatureStatus(
    val name: String,
    val status: String,
) {
    val isEnabled: Boolean get() = status.equals("Enabled", ignoreCase = true)
}

/**
 * Kindersicherungs-Status aus `GetParentalLock` (Remote API Spec Kap. 9.21.2).
 */
data class LoeweParentalLockStatus(
    val fcid: Long? = null,
    val lockAll: Boolean = false,
    val lockAllDaily: Boolean = false,
    val lockAllDailyStartSeconds: Int = 0,
    val lockAllDailyEndSeconds: Int = 0,
    val lockAgeRelated: Boolean = false,
    val lockAge: Int = 18,
)

/**
 * Ergebnis von `SetActionField` / `GetActionField` (OSD-Nachricht am TV, Kap. 9.17).
 */
data class LoeweOsdMessageResult(
    val fcid: Long? = null,
    val result: String = "",
    val requestId: String? = null,
    val success: Boolean = false,
)

data class LoeweOsdStatusResult(
    val fcid: Long? = null,
    val status: String = "",
)

/**
 * Virtuelle Magazin-Senderliste aus `GetListOfVirtualLists` (Kap. 9.7.11, z. B. TV Digital, Hörzu).
 */
data class LoeweVirtualListItem(
    val view: String,
    val name: String,
    val totalResults: Int = 0,
)

/**
 * Experimentelles Modell für Timer-Bearbeitung/-Löschung (im PDF nicht als eigene Methode ausformuliert).
 */
data class ExperimentalTimerMutationResult(
    val fcid: Long? = null,
    val action: String,
    val acceptedByServer: Boolean,
    val rawStatus: String? = null,
)

/**
 * Roh-XML-Diagnose-Eintrag (Vorbereitung für Schritt 5: Diagnose-Log).
 */
data class SoapExchangeLog(
    val id: Long,
    val timestampMs: Long,
    val action: String,
    val fcid: Long,
    val endpoint: String,
    val requestXml: String,
    val responseHttpCode: Int? = null,
    val rawResponseXml: String? = null,
    val sanitizedResponseXml: String? = null,
    val durationMs: Long = 0L,
    val errorMessage: String? = null,
)
