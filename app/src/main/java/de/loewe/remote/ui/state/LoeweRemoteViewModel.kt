package de.loewe.remote.ui.state

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.loewe.remote.data.epg.ExternalEpgRepository
import de.loewe.remote.data.epg.LoeweEpgSource
import de.loewe.remote.data.network.DiscoveredLoeweTv
import de.loewe.remote.data.network.DlnaBrowseEntry
import de.loewe.remote.data.network.DlnaDevice
import de.loewe.remote.data.network.DlnaGateway
import de.loewe.remote.data.network.DlnaTransportCommand
import de.loewe.remote.data.network.DlnaTransportState
import de.loewe.remote.data.network.DrPlusStorageInfo
import de.loewe.remote.data.network.LocalDlnaMediaServer
import de.loewe.remote.data.network.LocalDlnaServerGateway
import de.loewe.remote.data.network.LocalSharedMediaItem
import de.loewe.remote.data.network.LoeweDmsForegroundService
import de.loewe.remote.data.network.LoeweDlnaClient
import de.loewe.remote.data.network.LoeweLanGateway
import de.loewe.remote.data.network.LoeweLanTools
import de.loewe.remote.data.network.LoeweRestApiForegroundService
import de.loewe.remote.data.network.LoeweRestApiServer
import de.loewe.remote.data.network.LoeweTvApp
import de.loewe.remote.data.network.LoeweTvAppsClient
import de.loewe.remote.data.network.LoeweTvAppsGateway
import de.loewe.remote.data.network.YouTubeSearchItem
import de.loewe.remote.data.persistence.AssistDeviceMode
import de.loewe.remote.data.persistence.AssistOledContent
import de.loewe.remote.data.persistence.AssistSeasonAnimation
import de.loewe.remote.data.persistence.AssistSkinMode
import de.loewe.remote.data.persistence.AudioOnlyMode
import de.loewe.remote.data.persistence.ChannelBackupJsonCodec
import de.loewe.remote.data.persistence.ChannelBackupStore
import de.loewe.remote.data.persistence.ChannelBackupZipCodec
import de.loewe.remote.data.persistence.ChannelListBackupSnapshot
import de.loewe.remote.data.persistence.LoewePlaybackHistoryStore
import de.loewe.remote.data.persistence.MultiTvChannelMirrorMatcher
import de.loewe.remote.data.persistence.PlaybackHistoryStore
import de.loewe.remote.data.persistence.RecentDlnaPlayback
import de.loewe.remote.data.persistence.RecentYouTubePlayback
import de.loewe.remote.data.persistence.normalizeTvApiId
import de.loewe.remote.data.persistence.CustomChannelLogoEntry
import de.loewe.remote.data.persistence.CustomChannelLogoStore
import de.loewe.remote.data.persistence.CustomDeviceImageEntry
import de.loewe.remote.data.persistence.CustomDeviceImageStore
import de.loewe.remote.data.persistence.CustomWebApp
import de.loewe.remote.data.persistence.LoeweChannelBackupStore
import de.loewe.remote.data.persistence.LoeweCustomDeviceImageStore
import de.loewe.remote.data.persistence.LoeweCustomLogoStore
import de.loewe.remote.data.persistence.LoeweOfflineChannelStore
import de.loewe.remote.data.persistence.LoewePreferencesRepository
import de.loewe.remote.data.persistence.LoewePreferencesStore
import de.loewe.remote.data.persistence.LoeweStoredSettings
import de.loewe.remote.data.persistence.LoeweTvProfile
import de.loewe.remote.data.persistence.OfflineChannelTablesStore
import de.loewe.remote.data.persistence.isSyntheticUpnpSerial
import de.loewe.remote.data.soap.AccessStatus
import de.loewe.remote.data.soap.ActiveStream
import de.loewe.remote.data.soap.ChannelItem
import de.loewe.remote.data.soap.ChannelListSummary
import de.loewe.remote.data.soap.CurrentStatus
import de.loewe.remote.data.soap.DRPlusItem
import de.loewe.remote.data.soap.DeviceData
import de.loewe.remote.data.soap.EpgEventItem
import de.loewe.remote.data.soap.ExperimentalFeatureDisabledException
import de.loewe.remote.data.soap.KeyInjectionResult
import de.loewe.remote.data.soap.LoeweChassisCapabilities
import de.loewe.remote.data.soap.LoeweFeatureStatus
import de.loewe.remote.data.soap.LoeweHdrKeys
import de.loewe.remote.data.soap.LoeweHttpProtocol
import de.loewe.remote.data.soap.LoeweNetworkException
import de.loewe.remote.data.soap.LoewePairingRequiredException
import de.loewe.remote.data.soap.LoeweParentalLockStatus
import de.loewe.remote.data.soap.LoeweRCKeys
import de.loewe.remote.data.soap.LoeweStorageVolume
import de.loewe.remote.data.soap.LoeweVirtualListItem
import de.loewe.remote.data.soap.SettingsResult
import de.loewe.remote.data.soap.LoeweSoapClient
import de.loewe.remote.data.soap.LoeweSoapConfig
import de.loewe.remote.data.soap.LoeweSoapFaultException
import de.loewe.remote.data.soap.LoeweTimeoutException
import de.loewe.remote.data.soap.LoeweXmlParseException
import de.loewe.remote.data.soap.ProgramTimerRequest
import de.loewe.remote.data.soap.ProgramTimerResult
import de.loewe.remote.data.soap.RCKeyEvent
import de.loewe.remote.data.soap.RCKeyMode
import de.loewe.remote.data.soap.SoapExchangeLog
import de.loewe.remote.data.soap.TimerItem
import de.loewe.remote.data.soap.VolumesResult
import de.loewe.remote.ui.i18n.LoeweAppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class LoeweErrorKind {
    TIMEOUT,
    NETWORK,
    PAIRING_REQUIRED,
    SOAP_FAULT,
    PARSE_ERROR,
    EXPERIMENTAL_DISABLED,
    VALIDATION,
    UNKNOWN,
}

data class LoeweUiError(
    val kind: LoeweErrorKind,
    val message: String,
    val hint: String? = null,
    val actionName: String? = null,
)

data class PagedSectionState<T>(
    val items: List<T> = emptyList(),
    val isLoading: Boolean = false,
    val totalResults: Int? = null,
    val sequenceNumber: Long? = null,
    val hash: String? = null,
    val fromCache: Boolean = false,
)

enum class QuickTestStatus {
    RUNNING,
    PASSED,
    FAILED,
    SKIPPED,
}

data class QuickTestEntry(
    val id: String,
    val title: String,
    val status: QuickTestStatus,
    val detail: String,
    val durationMs: Long? = null,
)

data class ChannelEpgPreviewState(
    val channel: ChannelItem,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val events: List<EpgEventItem> = emptyList(),
    val visibleCount: Int = 10,
    val hasMoreOnProvider: Boolean = true,
    val infoNote: String? = null,
)

data class DrPlusDetailState(
    val item: DRPlusItem,
    val isLoadingDetails: Boolean = false,
    val resolvedDescription: String = "",
    val resolvedShortInfo: String = "",
    val resolvedChannelName: String = "",
    val resolvedDurationSeconds: Long? = null,
)

enum class TvReachabilityState {
    UNKNOWN,
    WAKING,
    ONLINE,
    STANDBY,
    UNREACHABLE,
}

/**
 * Eindeutiger, fein abgestufter Live-Betriebszustand des aktiven TVs für Header-Anzeige & Status-Popup.
 */
enum class TvOperatingMode {
    DR_RECORDING,
    DR_TIMESHIFT,
    DR_PLAYBACK,
    DLNA_PLAYBACK,
    RADIO,
    TV_LIVE,
    DLNA_READY,
    STANDBY,
    WAKING,
    UNREACHABLE,
    UNKNOWN,
}

data class TvReachabilityInfo(
    val state: TvReachabilityState = TvReachabilityState.UNKNOWN,
    val label: String = "",
    val detail: String = "",
    val updatedAtMs: Long = 0L,
    val wolAttempt: Int = 0,
    val wolMaxAttempts: Int = 0,
    val isDlnaStandbyReady: Boolean = false,
)

enum class ConnectionQualityLevel {
    EXCELLENT,
    GOOD,
    FAIR,
    POOR,
    OFFLINE,
    UNKNOWN,
}

data class ConnectionQualityInfo(
    val level: ConnectionQualityLevel = ConnectionQualityLevel.UNKNOWN,
    val latencyMs: Long? = null,
    val lastCheckedAtMs: Long = 0L,
    val isMeasuring: Boolean = false,
)

data class DlnaSlideshowState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentTitle: String = "",
    val currentIsVideo: Boolean = false,
    val intervalSeconds: Int = 5,
    val loop: Boolean = true,
    val remainingSeconds: Int = 0,
    val targetRendererName: String = "",
)

fun evaluateConnectionQuality(
    latencyMs: Long?,
    consecutiveTimeouts: Int,
    reachabilityState: TvReachabilityState? = null,
    hasHost: Boolean = true,
): ConnectionQualityLevel {
    if (!hasHost) return ConnectionQualityLevel.OFFLINE
    if (reachabilityState == TvReachabilityState.UNREACHABLE || consecutiveTimeouts >= 2) {
        return ConnectionQualityLevel.OFFLINE
    }
    if (consecutiveTimeouts == 1) return ConnectionQualityLevel.POOR
    val ms = latencyMs ?: return if (reachabilityState == TvReachabilityState.ONLINE || reachabilityState == TvReachabilityState.STANDBY) {
        ConnectionQualityLevel.GOOD
    } else {
        ConnectionQualityLevel.UNKNOWN
    }
    return when {
        ms < 120L -> ConnectionQualityLevel.EXCELLENT
        ms < 350L -> ConnectionQualityLevel.GOOD
        ms < 900L -> ConnectionQualityLevel.FAIR
        else -> ConnectionQualityLevel.POOR
    }
}

/**
 * Einheitliche, app-weit konsistente Geräteinformationen: kombiniert Live-Daten aus `GetDeviceData`
 * mit den dauerhaft in DataStore gespeicherten Profildaten des aktiven TVs.
 */
data class EffectiveDeviceInfo(
    val modelName: String,
    val chassis: String,
    val swVersion: String,
    val articleNumber: String,
    val serialNumber: String,
    val ip: String,
    val macAddress: String,
    val macAddressWlan: String,
    val networkConnectionType: de.loewe.remote.data.network.TvNetworkConnectionType = de.loewe.remote.data.network.TvNetworkConnectionType.UNKNOWN,
    val drPlusAvailable: Boolean?,
    val isLiveVerified: Boolean,
    val capabilities: LoeweChassisCapabilities,
) {
    val compactSummary: String
        get() = listOfNotNull(
            modelName.takeIf { it.isNotBlank() },
            chassis.takeIf { it.isNotBlank() },
            swVersion.takeIf { it.isNotBlank() }?.let { "SW $it" },
            networkConnectionType.takeIf { it != de.loewe.remote.data.network.TvNetworkConnectionType.UNKNOWN }?.badgeLabel,
            articleNumber.takeIf { it.isNotBlank() }?.let { "Art. $it" },
            serialNumber.takeIf { it.isNotBlank() }?.let { "SN $it" },
        ).joinToString(" · ")
}

/** Eingehend geteilter YouTube-Link (z. B. über „Teilen → Loewe Buddy“ aus der YouTube-App). */
data class PendingSharedYouTube(
    val videoId: String,
    val title: String,
    val startSeconds: Int = 0,
    val rawUrl: String = "",
)

/** Wartende Wake-on-LAN-Anfrage über WLAN (zeigt vorab Hinweis-Popup zu möglichen WLAN-Übertragungsfehlern). */
data class PendingWlanWolRequest(
    val profileId: String?,
    val tvName: String,
    val macAddress: String,
    val powerOnAfterWake: Boolean,
    val headlessStreamAfterWake: Boolean,
    val preferredStreamChannel: ChannelItem?,
)

/** Schutz-Warnung bei Sat-PIP mit nur einem verfügbaren Sat-Tuner / einer Sat-Leitung. */
data class SatPipWarningDialogState(
    val title: String,
    val message: String,
)

data class LoeweRemoteUiState(
    val settings: LoeweStoredSettings = LoeweStoredSettings(),
    val isInitialized: Boolean = false,
    val isBusy: Boolean = false,
    val isRunningQuickTests: Boolean = false,
    val isDiscoveringTvs: Boolean = false,
    val isResolvingStream: Boolean = false,
    val isPollingActive: Boolean = false,
    val consecutiveTimeouts: Int = 0,
    val httpProtocol: LoeweHttpProtocol = LoeweHttpProtocol.HTTP_1_0,
    val soapNamespace: String = LoeweSoapConfig.DEFAULT_SOAP_NAMESPACE,
    val pairingStatus: AccessStatus? = null,
    val deviceData: DeviceData? = null,
    val currentStatus: CurrentStatus? = null,
    val pipStatus: CurrentStatus? = null,
    val volumes: VolumesResult? = null,
    val tvSystemSettings: SettingsResult? = null,
    val tvStorageVolumes: List<LoeweStorageVolume> = emptyList(),
    val tvFeatures: List<LoeweFeatureStatus> = emptyList(),
    val tvParentalLock: LoeweParentalLockStatus? = null,
    val isLoadingTvExtras: Boolean = false,
    val lastOsdMessageStatus: String? = null,
    val virtualChannelLists: List<LoeweVirtualListItem> = emptyList(),
    val channelLists: List<ChannelListSummary> = emptyList(),
    val selectedChannelListView: String = "",
    val hideExternalInputs: Boolean = false,
    val channels: PagedSectionState<ChannelItem> = PagedSectionState(),
    val isUsingOfflineChannels: Boolean = false,
    val offlineChannelsSavedAtMs: Long? = null,
    val epg: PagedSectionState<EpgEventItem> = PagedSectionState(),
    val epgSearchQuery: String = "",
    val epgSearchResults: List<EpgEventItem> = emptyList(),
    val isSearchingEpg: Boolean = false,
    val epgInfoMessage: String? = null,
    val epgCacheSizeBytes: Long = 0L,
    val sleepTimerRemainingSec: Int? = null,
    val sleepTimerTotalMinutes: Int = 0,
    val headlessStreamingPending: Boolean = false,
    val headlessStreamingStatus: String? = null,
    val isMirroringChannelList: Boolean = false,
    val channelEpgPreview: ChannelEpgPreviewState? = null,
    val drPlusDetail: DrPlusDetailState? = null,
    val drPlusArchive: PagedSectionState<DRPlusItem> = PagedSectionState(),
    val timers: PagedSectionState<TimerItem> = PagedSectionState(),
    val discoveredTvs: List<DiscoveredLoeweTv> = emptyList(),
    val tvReachabilityById: Map<String, TvReachabilityInfo> = emptyMap(),
    val connectionQuality: ConnectionQualityInfo = ConnectionQualityInfo(),
    val customChannelLogos: Map<String, CustomChannelLogoEntry> = emptyMap(),
    val epgStationLogos: Map<String, String> = emptyMap(),
    val customDeviceImages: Map<String, CustomDeviceImageEntry> = emptyMap(),
    val dlnaDevices: List<DlnaDevice> = emptyList(),
    val isDiscoveringDlna: Boolean = false,
    val selectedDlnaServer: DlnaDevice? = null,
    val selectedDlnaRenderer: DlnaDevice? = null,
    val dlnaBreadcrumb: List<Pair<String, String>> = listOf("0" to "Root"),
    val dlnaEntries: List<DlnaBrowseEntry> = emptyList(),
    val isBrowsingDlna: Boolean = false,
    val dlnaSearchSubfolders: Boolean = false,
    val dlnaRecursiveSearchResults: List<DlnaBrowseEntry>? = null,
    val isSearchingDlnaSubfolders: Boolean = false,
    val dlnaRendererState: DlnaTransportState? = null,
    val activeDlnaCastUrl: String? = null,
    val recentDlnaPlaybacks: List<RecentDlnaPlayback> = emptyList(),
    val recentYouTubePlaybacks: List<RecentYouTubePlayback> = emptyList(),
    val restApiServerUrl: String? = null,
    val drPlusStorageInfo: DrPlusStorageInfo? = null,
    val channelBackups: List<ChannelListBackupSnapshot> = emptyList(),
    val dlnaStatusMessage: String? = null,
    val localMediaServerUrl: String? = null,
    val localMediaServerName: String = "Loewe Buddy",
    val localSharedMedia: List<LocalSharedMediaItem> = emptyList(),
    val dlnaSlideshow: DlnaSlideshowState = DlnaSlideshowState(),
    val activeStream: ActiveStream? = null,
    val tvApps: List<LoeweTvApp> = LoeweTvApp.defaultLoeweCatalog(),
    val activeAssistMode: AssistDeviceMode = AssistDeviceMode.TV,
    val assistSeasonTestRequest: Pair<AssistSeasonAnimation, Long>? = null,
    val isLoadingTvApps: Boolean = false,
    val isLaunchingTvApp: Boolean = false,
    val activeYouTubeVideoId: String? = null,
    val oledYouTubeVideo: YouTubeSearchItem? = null,
    val activeTvDlnaPlayback: DlnaTransportState? = null,
    val tvAppActionStatus: String? = null,
    val youtubeSearchResults: List<YouTubeSearchItem> = emptyList(),
    val youtubeSearchQuery: String = "",
    val youtubeSearchLimit: Int = 8,
    val youtubeCanLoadMore: Boolean = false,
    val isSearchingYouTube: Boolean = false,
    val pendingSharedYouTube: PendingSharedYouTube? = null,
    val pendingWlanWolWarning: PendingWlanWolRequest? = null,
    val pendingSatPipWarning: SatPipWarningDialogState? = null,
    val pendingWidgetLaunchTarget: String? = null,
    val pendingVoiceRecognitionTrigger: Long = 0L,
    val activeMacroNotice: String? = null,
    val pendingDrPlusSearchQuery: String? = null,
    val pendingDlnaSearchQuery: String? = null,
    val isEditingChannelList: Boolean = false,
    val sourceCatalogChannels: List<ChannelItem> = emptyList(),
    val sourceCatalogListName: String = "",
    val isLoadingSourceCatalog: Boolean = false,
    val quickTestResults: List<QuickTestEntry> = emptyList(),
    val isRunningFullStackDiagnostics: Boolean = false,
    val fullStackDiagnosticReport: String? = null,
    val lastProgramTimerResult: ProgramTimerResult? = null,
    val lastKeyInjectionMessage: String? = null,
    val infoBanner: String? = null,
    val error: LoeweUiError? = null,
    val isActiveTvInLocalWifiSubnet: Boolean = true,
) {
    val visibleTvApps: List<LoeweTvApp>
        get() = if (settings.hideTvAppsSection) {
            emptyList()
        } else {
            tvApps.filterNot { it.id in settings.hiddenTvAppIds }
        }
    val activeTv: LoeweTvProfile?
        get() = settings.activeTv

    val chassisCapabilities: LoeweChassisCapabilities
        get() = LoeweChassisCapabilities.forChassis(
            chassisRaw = deviceData?.chassis?.ifBlank { null } ?: settings.effectiveChassis,
            drPlusAvailable = deviceData?.drPlusAvailable,
        )

    val effectiveDeviceInfo: EffectiveDeviceInfo
        get() {
            val active = activeTv
            val live = deviceData
            val caps = chassisCapabilities
            val model = active?.displayName?.takeIf { it.isNotBlank() && it != "Loewe TV" }
                ?: live?.resolvedModelName?.takeIf { it.isNotBlank() && it != "Loewe TV" }
                ?: active?.displayName
                ?: "Loewe TV"
            val chassis = live?.chassis?.ifBlank { null } ?: active?.chassis?.ifBlank { null } ?: settings.effectiveChassis
            val sw = live?.swVersion?.ifBlank { null } ?: active?.swVersion.orEmpty()
            val article = live?.articleNumber?.ifBlank { null } ?: active?.articleNumber.orEmpty()
            val serial = live?.serialNumber?.ifBlank { null } ?: active?.serialNumber.orEmpty()
            val mac = live?.macAddress?.ifBlank { null } ?: settings.effectiveMacAddress
            val macWlan = live?.macAddressWlan?.ifBlank { null } ?: active?.macAddressWlan.orEmpty()
            val detectedConn = de.loewe.remote.data.network.LoeweNetworkConnectionDetector.detectConnectionType(
                macAddressLan = mac,
                macAddressWlan = macWlan,
                activeIp = settings.effectiveTvIp,
            ).takeIf { it != de.loewe.remote.data.network.TvNetworkConnectionType.UNKNOWN }
                ?: de.loewe.remote.data.network.TvNetworkConnectionType.fromWire(active?.networkConnectionType)
            return EffectiveDeviceInfo(
                modelName = model,
                chassis = chassis,
                swVersion = sw,
                articleNumber = article,
                serialNumber = serial,
                ip = settings.effectiveTvIp,
                macAddress = mac,
                macAddressWlan = macWlan,
                networkConnectionType = detectedConn,
                drPlusAvailable = live?.drPlusAvailable,
                isLiveVerified = live != null,
                capabilities = caps,
            )
        }

    val canControlTv: Boolean
        get() = settings.effectiveTvIp.isNotBlank() && !settings.effectiveClientId.isNullOrBlank()

    val canBrowseOfflineEpg: Boolean
        get() = canControlTv || channels.items.isNotEmpty()

    val isTvLikelyAwayOrOffline: Boolean
        get() = isUsingOfflineChannels || consecutiveTimeouts > 0 || (currentStatus == null && channels.items.isNotEmpty())

    val showWakeOnLanHint: Boolean
        get() {
            val hasMac = deviceData?.macAddress?.isNotBlank() == true || settings.effectiveMacAddress.isNotBlank()
            if (!hasMac || !isActiveTvInLocalWifiSubnet) return false
            val activeId = activeTv?.id?.ifBlank { null } ?: settings.activeTvId ?: settings.effectiveTvIp
            val activeReach = reachabilityFor(activeId)?.state
            return currentStatus?.isStandby == true ||
                consecutiveTimeouts > 0 ||
                activeReach == TvReachabilityState.UNREACHABLE ||
                error?.kind == LoeweErrorKind.TIMEOUT ||
                error?.kind == LoeweErrorKind.NETWORK
        }

    val activeRecordingTimers: List<TimerItem>
        get() = timers.items.filter { it.isRecordingNow }

    val isDrPlusRecordingActive: Boolean
        get() = currentStatus?.drPlusRecordingActive == true || activeRecordingTimers.isNotEmpty()

    /** `true` wenn das Chassis `FullCharacterKeyboard` unterstützt, `false` wenn explizit inaktiv, `null` wenn noch nicht geprüft. */
    val isFullCharacterKeyboardSupported: Boolean?
        get() = tvFeatures
            .firstOrNull { it.name.equals("FullCharacterKeyboard", ignoreCase = true) }
            ?.isEnabled

    /** Kanonischer Schlüssel des aktuell im PIP (Player=1) laufenden Senders oder `null`, wenn PIP aus ist. */
    val activePipChannelKey: String?
        get() {
            val rawLoc = pipStatus?.locator?.trim().orEmpty()
            if (rawLoc.isBlank() || rawLoc == "channel://0::" || rawLoc.startsWith("channel://0:")) return null
            val key = LoeweSoapClient.extractCanonicalChannelKey(rawLoc)
            return key.takeIf { it.isNotBlank() && it != "channel://0::" }
        }

    /** Lesbarer Name des aktuell im PIP (Bild-in-Bild) laufenden Senders oder `null`, wenn PIP aus ist. */
    val activePipDisplayName: String?
        get() {
            val key = activePipChannelKey ?: return null
            val explicit = pipStatus?.serviceName?.trim().orEmpty()
            if (explicit.isNotBlank() && !explicit.startsWith("channel://", ignoreCase = true)) {
                return explicit
            }
            val matched = channels.items.firstOrNull { ch ->
                val chKey = LoeweSoapClient.extractCanonicalChannelKey(ch.locator.ifBlank { ch.uuid })
                chKey.isNotBlank() && chKey == key
            }?.caption?.trim()
            if (!matched.isNullOrBlank()) return matched
            return resolveFriendlyLocatorFallback(pipStatus?.locator.orEmpty()) ?: "PIP"
        }

    /**
     * Loewe SL3xx/SL4xx Firmware-Schutz: Während einer aktiven DLNA-Wiedergabe blockiert der TV
     * das Starten/Schließen von PIP (bei TV-Live und DR+-Wiedergabe funktioniert PIP regulär).
     */
    val isPipBlockedByDlna: Boolean
        get() = effectiveDlnaPlayback != null

    fun isChannelActiveInPip(channel: ChannelItem): Boolean {
        val activeKey = activePipChannelKey ?: return false
        val chKey = LoeweSoapClient.extractCanonicalChannelKey(channel.locator.ifBlank { channel.uuid })
        return chKey.isNotBlank() && chKey == activeKey
    }

    /**
     * Einheitliche, auf allen Seiten (Header, Status-Popup, Assist Media OLED, Remote) verwendbare
     * Kurzbezeichnung der aktuellen Wiedergabe (DR+, DLNA, Radio, Sender/HDMI, Standby).
     */
    val currentPlaybackDisplayTitle: String?
        get() {
            val st = currentStatus
            return when (operatingMode) {
                TvOperatingMode.DR_PLAYBACK, TvOperatingMode.DR_TIMESHIFT ->
                    st?.currentEventTitle?.takeIf { it.isNotBlank() }
                        ?: st?.serviceName?.takeIf { it.isNotBlank() }
                TvOperatingMode.DLNA_PLAYBACK ->
                    effectiveDlnaPlayback?.currentTrackTitle?.takeIf { it.isNotBlank() } ?: "DLNA"
                TvOperatingMode.RADIO, TvOperatingMode.TV_LIVE, TvOperatingMode.DR_RECORDING ->
                    st?.serviceName?.takeIf { it.isNotBlank() }
                        ?: resolveFriendlyLocatorFallback(st?.locator.orEmpty())
                else -> null
            }
        }

    private fun resolveFriendlyLocatorFallback(locator: String): String? {
        val lower = locator.trim().lowercase(java.util.Locale.ROOT)
        if (lower.isBlank()) return null
        val hdmiMatch = Regex("hdmi(\\d+)").find(lower)
        if (hdmiMatch != null) return "HDMI ${hdmiMatch.groupValues[1]}"
        if (lower.contains(":analog") || lower.contains(":av1") || lower.startsWith("av:")) return "AV"
        if (lower.contains(":vga")) return "PC / VGA"
        return null
    }

    /**
     * Aktive DLNA-Wiedergabe auf dem aktuell ausgewählten TV – erkannt entweder direkt über den
     * TV-AVTransport-Endpunkt (`activeTvDlnaPlayback`, Port 1545) oder über die DLNA-Renderer-Steuerung,
     * falls derselbe TV als aktives DLNA-Ziel gewählt ist.
     */
    val effectiveDlnaPlayback: DlnaTransportState?
        get() {
            val direct = activeTvDlnaPlayback?.takeIf { it.isActivePlayback }
            if (direct != null) return direct
            val renderer = selectedDlnaRenderer
            val rendererState = dlnaRendererState?.takeIf { it.isActivePlayback }
            val activeIp = settings.effectiveTvIp.trim()
            if (renderer != null && rendererState != null &&
                activeIp.isNotBlank() && renderer.ip.equals(activeIp, ignoreCase = true) &&
                !rendererState.currentTrackUri.startsWith("drplus://", ignoreCase = true) &&
                !rendererState.currentTrackUri.startsWith("channel://", ignoreCase = true)
            ) {
                return rendererState
            }
            return null
        }

    /**
     * Einheitlicher Live-Betriebszustand für die Kopfzeile oben rechts und das Status-Popup:
     * unterscheidet DR+-Aufnahme, DR+-Timeshift, DR+-Wiedergabe, DLNA-Wiedergabe, Radio,
     * TV-Betrieb (aktueller Sender), DLNA-Bereitschaft (WOL/MB180), Standby (Ping OK ohne SOAP-Status)
     * und Nicht erreichbar (kein Ping).
     */
    val operatingMode: TvOperatingMode
        get() {
            val activeId = activeTv?.id?.ifBlank { null } ?: settings.activeTvId ?: settings.effectiveTvIp
            val reach = reachabilityFor(activeId)
            val st = currentStatus
            val isMb180 = effectiveDeviceInfo.chassis.equals("MB180", ignoreCase = true)

            return when {
                isDrPlusRecordingActive -> TvOperatingMode.DR_RECORDING
                reach?.state == TvReachabilityState.WAKING -> TvOperatingMode.WAKING
                st?.isTimeshiftPlayback == true -> TvOperatingMode.DR_TIMESHIFT
                st?.isDrPlusPlaybackActive == true -> TvOperatingMode.DR_PLAYBACK
                effectiveDlnaPlayback != null -> TvOperatingMode.DLNA_PLAYBACK
                st?.isPoweredOn == true && !st.isStandby && st.isRadioMode -> TvOperatingMode.RADIO
                st?.isPoweredOn == true && !st.isStandby -> TvOperatingMode.TV_LIVE
                reach?.state == TvReachabilityState.UNREACHABLE -> TvOperatingMode.UNREACHABLE
                reach?.isDlnaStandbyReady == true -> TvOperatingMode.DLNA_READY
                isMb180 && reach?.state == TvReachabilityState.ONLINE -> TvOperatingMode.DLNA_READY
                isMb180 && settings.effectiveTvIp.isNotBlank() && reach == null -> TvOperatingMode.DLNA_READY
                st?.isStandby == true || reach?.state == TvReachabilityState.STANDBY -> TvOperatingMode.STANDBY
                reach?.state == TvReachabilityState.ONLINE -> TvOperatingMode.TV_LIVE
                consecutiveTimeouts >= 2 -> TvOperatingMode.UNREACHABLE
                else -> TvOperatingMode.UNKNOWN
            }
        }

    fun reachabilityFor(profileId: String): TvReachabilityInfo? = tvReachabilityById[profileId]
}

/**
 * StateFlow-basiertes ViewModel für Multi-TV-Verwaltung, LAN-Discovery, Pairing,
 * Status-Polling, Fernbedienung, Senderlisten, DR+-Archiv, Live-TV/DR+-Streaming,
 * Wake-on-LAN, Timer und Roh-XML-Diagnose.
 */
class LoeweRemoteViewModel(
    private val preferencesStore: LoewePreferencesStore,
    private val soapClient: LoeweSoapClient = LoeweSoapClient(),
    private val lanTools: LoeweLanGateway = LoeweLanTools(),
    private val autoPreloadOnStartup: Boolean = true,
    private val externalEpgRepository: ExternalEpgRepository? = null,
    private val offlineChannelTablesStore: OfflineChannelTablesStore? = null,
    private val dlnaClient: DlnaGateway = LoeweDlnaClient(),
    private val localDlnaServer: LocalDlnaServerGateway? = null,
    private val wolPollIntervalMs: Long = DEFAULT_WOL_POLL_INTERVAL_MS,
    private val wolPowerOnDelayMs: Long = DEFAULT_WOL_POWER_ON_DELAY_MS,
    private val dlnaPollIntervalMs: Long = DEFAULT_DLNA_POLL_INTERVAL_MS,
    private val customLogoStore: CustomChannelLogoStore? = null,
    private val customDeviceImageStore: CustomDeviceImageStore? = null,
    private val channelBackupStore: ChannelBackupStore? = null,
    private val playbackHistoryStore: PlaybackHistoryStore? = null,
    private val appContextForServices: Context? = null,
    private val tvAppsClient: LoeweTvAppsGateway = LoeweTvAppsClient(),
    private val autoStartHeaderStatusMonitor: Boolean = false,
    private val autoDiscoverTvAppsOnStartup: Boolean = false,
    private val tcpPortProber: (suspend (host: String, ports: List<Int>, timeoutMs: Int) -> Boolean)? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoeweRemoteUiState())
    val uiState: StateFlow<LoeweRemoteUiState> = _uiState.asStateFlow()

    val diagnosticLogs: StateFlow<List<SoapExchangeLog>> = soapClient.diagnosticLogs

    private var pollingJob: Job? = null
    private var headerStatusMonitorJob: Job? = null
    private var postKeyStatusRefreshJob: Job? = null
    private var pendingPairingJob: Job? = null
    private var autoPreloadJob: Job? = null
    private var channelListSwitchJob: Job? = null
    private var slideshowJob: Job? = null
    private var dlnaBackgroundPollJob: Job? = null
    private var slideshowStepOverride: Int? = null
    private val wolPollingJobsByTvId = mutableMapOf<String, Job>()
    private val unreachableStreakByTvId = mutableMapOf<String, Int>()
    private val nextAllowedProbeAtMsByTvId = mutableMapOf<String, Long>()
    private var lastObservedTvId: String? = null

    private fun clearReachabilityBackoff(tvId: String? = null) {
        if (tvId.isNullOrBlank()) {
            unreachableStreakByTvId.clear()
            nextAllowedProbeAtMsByTvId.clear()
        } else {
            unreachableStreakByTvId.remove(tvId)
            nextAllowedProbeAtMsByTvId.remove(tvId)
        }
    }

    private fun recordTvReachable(tvId: String) {
        if (tvId.isBlank()) return
        unreachableStreakByTvId.remove(tvId)
        nextAllowedProbeAtMsByTvId.remove(tvId)
    }

    /**
     * Erhöht das Backoff für nicht erreichbare TVs (z. B. aus anderen Netzwerken oder stromlos),
     * damit das Hintergrund-Polling weder Akku verbraucht noch das Diagnose-Log mit Timeouts flutet:
     * - Inaktive Hintergrund-TVs: nach 1. Fehlschlag 60 s Pause, ab 2. Fehlschlag pausiert bis
     *   App-Resume, TV-Auswahl, WOL oder manuellem Refresh.
     * - Aktiver TV: exponentielles Backoff 30 s → 60 s → 120 s → 300 s (5 min).
     */
    private fun recordTvUnreachable(tvId: String, isActiveTv: Boolean, nowMs: Long = System.currentTimeMillis()) {
        if (tvId.isBlank()) return
        val streak = (unreachableStreakByTvId[tvId] ?: 0) + 1
        unreachableStreakByTvId[tvId] = streak
        nextAllowedProbeAtMsByTvId[tvId] = if (!isActiveTv) {
            if (streak >= 2) Long.MAX_VALUE else nowMs + 60_000L
        } else {
            val backoffMs = when (streak) {
                1 -> 30_000L
                2 -> 60_000L
                3 -> 120_000L
                else -> 300_000L
            }
            nowMs + backoffMs
        }
    }

    private fun isProbeAllowedNow(tvId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (tvId.isBlank()) return true
        val nextAllowed = nextAllowedProbeAtMsByTvId[tvId] ?: 0L
        return nowMs >= nextAllowed
    }
    private val autoProbedTvIds = mutableSetOf<String>()
    private val autoPreloadedTvIds = mutableSetOf<String>()
    private val liveEpgCacheByChannelKey = linkedMapOf<String, List<EpgEventItem>>()
    private val recentLightweightLatencies = ArrayDeque<Long>(3)
    private var lastPassiveQualityUpdateMs: Long = 0L
    private var lastRecordingTimerCheckMs: Long = 0L
    /**
     * Kanonische Sender-ID des zuletzt per `PIP aus` geschlossenen PIP-Kanals:
     * SL3xx/SL4xx behalten auf Tuner 2 (`GetCurrentPlayback(Player=1)`) den zuletzt getunten
     * Sender im Hintergrund gepuffert, auch wenn das PIP-Fenster geschlossen wurde.
     */
    @Volatile
    private var lastClosedPipKey: String? = null
    private var epgLoadJob: Job? = null
    private var epgSearchJob: Job? = null
    private var sleepTimerJob: Job? = null
    @Volatile
    private var activeEpgLoadSeq: Long = 0L
    @Volatile
    private var activeEpgLoadTargetKey: String? = null
    private var lastHardwareVolumeEventMs: Long = 0L
    private var lastTvAppLaunchAtMs: Long = 0L

    private fun clearRunningTvAppsState() {
        _uiState.update { cur ->
            val hadRunning = cur.tvApps.any { it.dialRunning } || cur.activeYouTubeVideoId != null
            if (!hadRunning) return@update cur
            cur.copy(
                activeYouTubeVideoId = null,
                tvApps = cur.tvApps.map { if (it.dialRunning) it.copy(dialRunning = false) else it },
            )
        }
    }

    /**
     * Prüft nur dann, wenn mindestens eine TV-App aktuell als „läuft“ markiert ist,
     * ob sie auf dem TV wirklich noch aktiv ist (DIAL + YouTube Lounge).
     * Verlässt der Nutzer die App am TV (z. B. mit TV-/Exit-/Back-Taste), wird der Aktiv-Status
     * sofort wieder zurückgesetzt.
     */
    private suspend fun syncRunningTvAppsSilently(force: Boolean = false) {
        val state = _uiState.value
        val runningApps = state.tvApps.filter { it.dialRunning }
        if (runningApps.isEmpty()) return
        val host = state.settings.effectiveTvIp.trim()
        if (host.isBlank()) {
            clearRunningTvAppsState()
            return
        }
        val now = System.currentTimeMillis()
        // Nach frischem App-Start kurz Zeit lassen, bis YouTube am TV vollständig hochgefahren ist
        if (!force && (now - lastTvAppLaunchAtMs) < TV_APP_STARTUP_GRACE_MS) return

        val persistedScreenId = state.activeTv?.youtubeScreenId?.takeIf { it.isNotBlank() }
        val stoppedIds = mutableSetOf<String>()
        for (app in runningApps) {
            val dialName = app.dialAppName?.takeIf { it.isNotBlank() } ?: continue
            val stillRunning = runCatching {
                tvAppsClient.isDialAppCurrentlyRunning(
                    host = host,
                    dialAppName = dialName,
                    knownScreenId = if (app.isYouTube) persistedScreenId else null,
                )
            }.getOrNull()
            if (stillRunning == false) {
                stoppedIds += app.id
            }
        }
        if (stoppedIds.isNotEmpty()) {
            _uiState.update { cur ->
                val ytStopped = LoeweTvApp.ID_YOUTUBE in stoppedIds
                cur.copy(
                    activeYouTubeVideoId = if (ytStopped) null else cur.activeYouTubeVideoId,
                    tvAppActionStatus = if (ytStopped) null else cur.tvAppActionStatus,
                    tvApps = cur.tvApps.map { item ->
                        if (item.id in stoppedIds) item.copy(dialRunning = false) else item
                    },
                )
            }
        }
    }

    private fun recordSmoothedLatency(sampleMs: Long): Long {
        val clamped = sampleMs.coerceAtLeast(1L)
        if (recentLightweightLatencies.size >= 3) {
            recentLightweightLatencies.removeFirst()
        }
        recentLightweightLatencies.addLast(clamped)
        val sorted = recentLightweightLatencies.sorted()
        return sorted[sorted.size / 2]
    }

    init {
        // Falls der Hintergrund-DMS-Service bereits läuft (z. B. nach Display-Aus/App-Neueröffnung),
        // Zustand sofort in die UI übernehmen!
        if (localDlnaServer?.isRunning == true) {
            _uiState.update {
                it.copy(
                    localMediaServerUrl = localDlnaServer.serverBaseUrl,
                    localMediaServerName = localDlnaServer.serverDisplayName,
                    localSharedMedia = localDlnaServer.sharedItems,
                )
            }
        }
        // Benutzerdefinierte Senderlogos & Gerätebilder sofort laden
        if (customLogoStore != null) {
            viewModelScope.launch {
                val loadedLogos = runCatching { customLogoStore.loadAll() }.getOrDefault(emptyMap())
                if (loadedLogos.isNotEmpty()) {
                    _uiState.update { it.copy(customChannelLogos = loadedLogos) }
                }
            }
        }
        if (channelBackupStore != null) {
            viewModelScope.launch {
                val backups = runCatching { channelBackupStore.loadAll() }.getOrDefault(emptyList())
                if (backups.isNotEmpty()) {
                    _uiState.update { it.copy(channelBackups = backups) }
                }
            }
        }
        if (playbackHistoryStore != null) {
            viewModelScope.launch {
                val hist = runCatching { playbackHistoryStore.load() }.getOrNull()
                if (hist != null) {
                    _uiState.update {
                        it.copy(
                            recentDlnaPlaybacks = hist.recentDlna,
                            recentYouTubePlaybacks = hist.recentYouTube,
                        )
                    }
                }
            }
        }
        appContextForServices?.let { ctx ->
            viewModelScope.launch {
                val server = LoeweRestApiServer.getOrCreate(ctx)
                if (server.isRunning) {
                    val ip = LoeweRestApiServer.resolveLocalIpv4Address()
                    _uiState.update { it.copy(restApiServerUrl = "http://$ip:${server.boundPort}") }
                }
                pushGlanceWidgetSync()
            }
        }
        if (externalEpgRepository != null) {
            viewModelScope.launch {
                val cachedLogos = runCatching { externalEpgRepository.getCachedStationLogos() }.getOrDefault(emptyMap())
                if (cachedLogos.isNotEmpty()) {
                    _uiState.update { it.copy(epgStationLogos = cachedLogos) }
                }
                // Offizielle EPG-Senderlogo-URLs (nur kompakter XMLTV-<channel>-Header) beim App-Start im Hintergrund nachladen
                if (autoPreloadOnStartup) {
                    val freshLogos = runCatching {
                        externalEpgRepository.ensureStationLogosLoaded(
                            source = _uiState.value.settings.epgSource,
                        )
                    }.getOrDefault(emptyMap())
                    if (freshLogos.isNotEmpty()) {
                        _uiState.update { it.copy(epgStationLogos = freshLogos) }
                    }
                }
            }
        }
        if (customDeviceImageStore != null) {
            viewModelScope.launch {
                val loadedImages = runCatching { customDeviceImageStore.loadAll() }.getOrDefault(emptyMap())
                if (loadedImages.isNotEmpty()) {
                    _uiState.update { it.copy(customDeviceImages = loadedImages) }
                }
            }
        }

        // DLNA-Gerätesuche automatisch beim App-Start im Hintergrund anstoßen & regelmäßig pollen
        if (autoPreloadOnStartup) {
            startBackgroundDlnaPolling()
        }

        // Verbindungsqualität geglättet aus leichtgewichtigen Status-/Ping-Aufrufen ableiten
        // (Bulk-Preloads wie GetChannelList/GetMediaItem/GetDRPlusArchive werden ignoriert,
        // damit der Ping direkt nach App-Start nicht hektisch springt).
        viewModelScope.launch {
            soapClient.diagnosticLogs.collect { logs ->
                val latest = logs.firstOrNull() ?: return@collect
                val activeIp = _uiState.value.settings.effectiveTvIp
                if (activeIp.isBlank() || !latest.endpoint.contains(activeIp, ignoreCase = true)) return@collect

                val failed = latest.errorMessage != null
                val isLightweightPing = latest.action in LIGHTWEIGHT_PING_ACTIONS
                if (!isLightweightPing && !failed) return@collect

                val curQuality = _uiState.value.connectionQuality
                val nowMs = latest.timestampMs
                val stateChanged = failed != (curQuality.level == ConnectionQualityLevel.OFFLINE)
                if (!stateChanged &&
                    curQuality.latencyMs != null &&
                    (nowMs - lastPassiveQualityUpdateMs) < PASSIVE_PING_THROTTLE_MS
                ) {
                    if (!failed) recordSmoothedLatency(latest.durationMs)
                    return@collect
                }
                lastPassiveQualityUpdateMs = nowMs

                val smoothedLatency = if (failed) {
                    curQuality.latencyMs
                } else {
                    recordSmoothedLatency(latest.durationMs)
                }

                _uiState.update { state ->
                    val activeId = currentProfileStorageKey(state.settings)
                    val reachState = activeId.takeIf { it.isNotBlank() }?.let { state.tvReachabilityById[it]?.state }
                    val level = if (failed) {
                        evaluateConnectionQuality(
                            latencyMs = null,
                            consecutiveTimeouts = (state.consecutiveTimeouts + 1).coerceAtLeast(1),
                            reachabilityState = TvReachabilityState.UNREACHABLE,
                            hasHost = true,
                        )
                    } else {
                        evaluateConnectionQuality(
                            latencyMs = smoothedLatency,
                            consecutiveTimeouts = 0,
                            reachabilityState = reachState,
                            hasHost = true,
                        )
                    }
                    state.copy(
                        connectionQuality = state.connectionQuality.copy(
                            level = level,
                            latencyMs = smoothedLatency,
                            lastCheckedAtMs = nowMs,
                        ),
                    )
                }
            }
        }

        viewModelScope.launch {
            preferencesStore.ensureDeviceUuid()
            preferencesStore.settingsFlow.collect { stored ->
                val active = stored.activeTv
                val protocol = active?.httpProtocol ?: _uiState.value.httpProtocol
                val namespace = active?.soapNamespace ?: _uiState.value.soapNamespace

                soapClient.updateConfig { cfg ->
                    cfg.copy(
                        httpProtocol = protocol,
                        soapNamespace = namespace,
                        experimentalTimerActionsEnabled = stored.experimentalTimerActionsEnabled,
                    )
                }

                // Konfigurierte EPG-Cache-Grenzen (MB, Stunden, Senderanzahl, Quelle) synchron halten
                externalEpgRepository?.updateLimits(
                    maxCacheMb = stored.epgCacheMaxMb,
                    windowHours = stored.epgCacheHours,
                    source = stored.epgSource,
                )
                val resolvedDmsName = localDlnaServer?.updateServerDisplayName(stored.dlnaDmsName)
                    ?: stored.dlnaDmsName.ifBlank { "Loewe Buddy" }
                trimLiveEpgCache(stored.epgCacheMaxChannels)
                val currentDiskCacheBytes = externalEpgRepository?.currentCacheSizeBytes() ?: 0L

                val tvSwitched = lastObservedTvId != null && lastObservedTvId != stored.activeTvId
                val isFirstEmission = lastObservedTvId == null
                lastObservedTvId = stored.activeTvId
                if ((isFirstEmission && autoPreloadOnStartup) || tvSwitched) {
                    refreshActiveTvSubnetPlausibility(stored.effectiveTvIp)
                }

                val profileKey = currentProfileStorageKey(stored)
                if (tvSwitched) {
                    stopStatusPolling()
                    pendingPairingJob?.cancel()
                    autoPreloadJob?.cancel()
                    channelListSwitchJob?.cancel()
                    liveEpgCacheByChannelKey.clear()
                    soapClient.clearCache()
                    if (profileKey.isNotBlank()) {
                        autoProbedTvIds.remove(profileKey)
                        autoPreloadedTvIds.remove(profileKey)
                    }
                }

                // Gespeicherte Sendertabellen dieses TVs sofort vom Gerät wiederherstellen (TV-Wechsel / unterwegs)
                val restoredTables = if ((tvSwitched || isFirstEmission) && profileKey.isNotBlank()) {
                    runCatching { offlineChannelTablesStore?.load(profileKey) }.getOrNull()
                } else {
                    null
                }
                val restoredView = restoredTables?.resolveView(stored.effectiveLastChannelListView).orEmpty()
                val restoredChannels = restoredTables?.channelsForView(restoredView).orEmpty()

                // Selbstheilung fehlender oder verunreinigter Profildaten (z. B. "DR+ Server") bei gekoppeltem TV
                val needsSilentRefresh = stored.isPaired &&
                    stored.effectiveTvIp.isNotBlank() &&
                    profileKey.isNotBlank() &&
                    profileKey !in autoProbedTvIds &&
                    (active == null ||
                        active.chassis.isBlank() ||
                        active.swVersion.isBlank() ||
                        active.macAddress.isBlank() ||
                        active.name.contains("DR+ Server", ignoreCase = true) ||
                        active.modelName.contains("DR+ Server", ignoreCase = true))
                if (needsSilentRefresh) {
                    autoProbedTvIds.add(profileKey)
                    val targetHost = stored.effectiveTvIp
                    val targetClientId = stored.effectiveClientId
                    viewModelScope.launch {
                        fetchAndPersistDeviceMetadata(
                            host = targetHost,
                            clientId = targetClientId,
                            forceRefresh = false,
                        )
                    }
                }

                if (tvSwitched) {
                    recentLightweightLatencies.clear()
                    lastPassiveQualityUpdateMs = 0L
                    lastRecordingTimerCheckMs = 0L
                    lastTvAppLaunchAtMs = 0L
                    clearReachabilityBackoff(profileKey)
                    clearRunningTvAppsState()
                }
                _uiState.update { state ->
                    val base = if (tvSwitched) {
                        state.copy(
                            deviceData = null,
                            currentStatus = null,
                            activeTvDlnaPlayback = null,
                            volumes = null,
                            connectionQuality = ConnectionQualityInfo(),
                            channelLists = restoredTables?.channelLists.orEmpty(),
                            selectedChannelListView = restoredView,
                            channels = if (restoredChannels.isNotEmpty()) {
                                PagedSectionState(
                                    items = restoredChannels,
                                    isLoading = false,
                                    totalResults = restoredChannels.size,
                                    fromCache = true,
                                )
                            } else {
                                PagedSectionState()
                            },
                            isUsingOfflineChannels = restoredChannels.isNotEmpty(),
                            offlineChannelsSavedAtMs = restoredTables?.savedAtMs?.takeIf { it > 0L },
                            epg = PagedSectionState(),
                            epgInfoMessage = null,
                            channelEpgPreview = null,
                            drPlusArchive = PagedSectionState(),
                            drPlusStorageInfo = null,
                            timers = PagedSectionState(),
                            quickTestResults = emptyList(),
                            consecutiveTimeouts = 0,
                            pairingStatus = when {
                                stored.isPaired -> AccessStatus.ACCEPTED
                                state.pairingStatus == AccessStatus.PENDING &&
                                    state.settings.effectiveTvIp.equals(stored.effectiveTvIp, ignoreCase = true) -> AccessStatus.PENDING
                                else -> null
                            },
                            error = null,
                        )
                    } else if (isFirstEmission && restoredTables != null && state.channels.items.isEmpty()) {
                        state.copy(
                            channelLists = restoredTables.channelLists.ifEmpty { state.channelLists },
                            selectedChannelListView = restoredView.ifBlank { state.selectedChannelListView },
                            channels = if (restoredChannels.isNotEmpty()) {
                                PagedSectionState(
                                    items = restoredChannels,
                                    isLoading = false,
                                    totalResults = restoredChannels.size,
                                    fromCache = true,
                                )
                            } else {
                                state.channels
                            },
                            isUsingOfflineChannels = restoredChannels.isNotEmpty(),
                            offlineChannelsSavedAtMs = restoredTables.savedAtMs.takeIf { it > 0L },
                        )
                    } else {
                        state
                    }

                    // Bereits bekannte TVs auch reaktiv aus vorhandenen Suchergebnissen entfernen
                    val filteredDiscovered = base.discoveredTvs.filterNot { tv ->
                        isAlreadyKnownTv(tv, stored.tvProfiles)
                    }

                    base.copy(
                        settings = stored,
                        isInitialized = true,
                        httpProtocol = protocol,
                        soapNamespace = namespace,
                        epgCacheSizeBytes = currentDiskCacheBytes,
                        localMediaServerName = resolvedDmsName,
                        discoveredTvs = filteredDiscovered,
                        selectedChannelListView = if (tvSwitched || base.selectedChannelListView.isBlank()) {
                            restoredView.ifBlank { stored.effectiveLastChannelListView }
                        } else {
                            base.selectedChannelListView
                        },
                        pairingStatus = when {
                            stored.isPaired && base.pairingStatus == null -> AccessStatus.ACCEPTED
                            !stored.isPaired && base.pairingStatus == AccessStatus.ACCEPTED -> null
                            else -> base.pairingStatus
                        },
                    )
                }

                // Beim Öffnen der App / TV-Wechsel Status, Senderliste, EPG, DR+-Archiv & Timer sequentiell neu einlesen
                // Falls der TV unterwegs nicht erreichbar ist, bleibt die gespeicherte Sendertabelle aktiv und Web-EPG wird aktualisiert!
                val preloadClientId = stored.effectiveClientId?.takeIf { it.isNotBlank() }
                if (autoPreloadOnStartup &&
                    profileKey.isNotBlank() &&
                    (tvSwitched || profileKey !in autoPreloadedTvIds) &&
                    ((stored.isPaired && stored.effectiveTvIp.isNotBlank() && preloadClientId != null) || restoredChannels.isNotEmpty())
                ) {
                    autoPreloadedTvIds.add(profileKey)
                    startSilentBackgroundPreload(
                        host = stored.effectiveTvIp,
                        clientId = preloadClientId.orEmpty(),
                        forceRefresh = tvSwitched,
                    )
                }

                // Automatischer 5-Sekunden-Header-Status-Monitor (Ping / Standby / DLNA / Live-Sender / Radio / DR+)
                if (autoStartHeaderStatusMonitor && stored.effectiveTvIp.isNotBlank()) {
                    startAutomaticHeaderStatusMonitor()
                }
            }
        }
    }

    /**
     * Lädt beim App-Start oder TV-Wechsel still und strikt sequentiell Live-Status,
     * die aktive Senderliste, das zugehörige EPG, das DR+-Archiv und die Timerliste.
     * Ist der TV außerhalb des Heimnetzes nicht erreichbar, bleiben gespeicherte Sendertabellen
     * erhalten und das EPG wird automatisch über den Web-EPG-Puffer aktualisiert.
     */
    private fun startSilentBackgroundPreload(
        host: String,
        clientId: String,
        forceRefresh: Boolean = false,
    ) {
        autoPreloadJob?.cancel()
        autoPreloadJob = viewModelScope.launch {
            val statusOk = if (host.isNotBlank() && clientId.isNotBlank()) {
                runCatching {
                    fetchStatusInternal(host, clientId)
                    _uiState.value.consecutiveTimeouts == 0
                }.getOrDefault(false)
            } else {
                false
            }

            if (_uiState.value.settings.effectiveTvIp != host) return@launch

            // Falls der TV unterwegs/Standby nicht erreichbar ist: gespeicherte Sendertabelle behalten & Web-EPG laden!
            if (!statusOk) {
                if (_uiState.value.channels.items.isNotEmpty()) {
                    _uiState.update { it.copy(isUsingOfflineChannels = true) }
                    runCatching {
                        loadEpgInternal(
                            host = host,
                            clientId = clientId,
                            channelListView = _uiState.value.selectedChannelListView,
                            channelUuid = null,
                            channelLocator = null,
                            forceRefresh = false,
                            preferOfflineWebOnly = true,
                        )
                    }
                }
                return@launch
            }

            val activeClientId = _uiState.value.settings.effectiveClientId?.takeIf { it.isNotBlank() } ?: clientId

            // 2. Zuletzt gewählte Senderliste vollständig laden & auf dem Gerät persistieren
            val savedView = _uiState.value.settings.effectiveLastChannelListView
            val resolvedView = if (forceRefresh || _uiState.value.channels.items.isEmpty() || _uiState.value.isUsingOfflineChannels) {
                runCatching {
                    loadChannelListInternal(
                        host = host,
                        clientId = activeClientId,
                        channelListView = savedView,
                        startIndex = 0,
                        maxItems = 50,
                        forceRefresh = forceRefresh,
                    )
                }.getOrDefault(_uiState.value.selectedChannelListView.ifBlank { savedView })
            } else {
                _uiState.value.selectedChannelListView.ifBlank { savedView }
            }

            if (_uiState.value.settings.effectiveTvIp != host) return@launch

            // 3. EPG synchron zur geladenen Senderliste laden
            if (forceRefresh || _uiState.value.epg.items.isEmpty()) {
                runCatching {
                    loadEpgInternal(
                        host = host,
                        clientId = activeClientId,
                        channelListView = resolvedView,
                        channelUuid = null,
                        channelLocator = null,
                        forceRefresh = forceRefresh,
                    )
                }
            }

            if (_uiState.value.settings.effectiveTvIp != host) return@launch

            // 4. DR+-Archiv und Timerliste für den aktuellen TV einlesen
            if (forceRefresh || _uiState.value.drPlusArchive.items.isEmpty()) {
                runCatching {
                    loadDRPlusArchiveInternal(
                        host = host,
                        clientId = activeClientId,
                        startIndex = 0,
                        maxItems = 50,
                        forceRefresh = forceRefresh,
                    )
                }
            }

            if (_uiState.value.settings.effectiveTvIp != host) return@launch

            if (forceRefresh || _uiState.value.timers.items.isEmpty()) {
                runCatching {
                    loadTimerListInternal(
                        host = host,
                        clientId = activeClientId,
                        startIndex = 0,
                        maxItems = 50,
                        forceRefresh = forceRefresh,
                    )
                }
            }

            // 5. Installierte TV-Apps (DIAL 2.1 auf Port 3333) im Hintergrund abfragen
            if (autoDiscoverTvAppsOnStartup && host.isNotBlank() && !_uiState.value.settings.hideTvAppsSection) {
                runCatching {
                    val discoveredApps = tvAppsClient.discoverTvApps(host)
                    if (_uiState.value.settings.effectiveTvIp == host) {
                        _uiState.update { it.copy(tvApps = discoveredApps) }
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Multi-TV-Verwaltung & LAN-Discovery
    // -------------------------------------------------------------------------

    fun addOrUpdateTvProfile(
        name: String,
        ip: String,
        existingId: String? = null,
        articleNumber: String = "",
        serialNumber: String = "",
        macAddress: String = "",
        chassis: String = "",
        mobileRecordingEmail: String? = null,
        mobileRecordingPin: String? = null,
        apiId: String? = null,
    ) {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Bitte eine gültige TV-IP-Adresse eintragen.",
                        actionName = "TV-Profil",
                    ),
                )
            }
            return
        }
        viewModelScope.launch {
            val allProfiles = _uiState.value.settings.tvProfiles
            val existing = existingId?.let { id ->
                allProfiles.firstOrNull { it.id == id }
            }
            val cleanArticle = articleNumber.trim().uppercase()
            val cleanSerial = serialNumber.trim().takeUnless { isSyntheticUpnpSerial(it) }.orEmpty()
            val cleanMac = macAddress.trim().uppercase().replace('-', ':')
            val cleanChassis = chassis.trim().uppercase()
            val resolvedEmail = mobileRecordingEmail?.trim() ?: existing?.mobileRecordingEmail.orEmpty()
            val resolvedPin = mobileRecordingPin?.trim() ?: existing?.mobileRecordingPin.orEmpty()
            val requestedApiId = apiId?.let { normalizeTvApiId(it) }
                ?: existing?.apiId.orEmpty()
            if (requestedApiId.isNotBlank()) {
                val conflict = allProfiles.firstOrNull {
                    it.id != existing?.id && it.effectiveApiId.equals(requestedApiId, ignoreCase = true)
                }
                if (conflict != null) {
                    _uiState.update {
                        it.copy(
                            error = LoeweUiError(
                                kind = LoeweErrorKind.VALIDATION,
                                message = "Die REST-API-ID „$requestedApiId“ ist bereits an „${conflict.displayName}“ vergeben.",
                                hint = "Wähle eine eindeutige ID (z. B. wohnzimmer, schlafzimmer, reference85).",
                                actionName = "TV-Profil",
                            ),
                        )
                    }
                    return@launch
                }
            }
            val profile = existing?.copy(
                name = name.trim().ifBlank { existing.displayName },
                ip = cleanIp,
                chassis = cleanChassis.ifBlank { existing.chassis },
                macAddress = cleanMac.ifBlank { existing.macAddress },
                articleNumber = cleanArticle.ifBlank { existing.articleNumber },
                serialNumber = cleanSerial.ifBlank { existing.serialNumber.takeUnless { isSyntheticUpnpSerial(it) }.orEmpty() },
                mobileRecordingEmail = resolvedEmail,
                mobileRecordingPin = resolvedPin,
                apiId = requestedApiId,
            ) ?: LoeweTvProfile(
                name = name.trim().ifBlank { "Loewe ($cleanIp)" },
                ip = cleanIp,
                chassis = cleanChassis,
                macAddress = cleanMac,
                articleNumber = cleanArticle,
                serialNumber = cleanSerial,
                mobileRecordingEmail = resolvedEmail,
                mobileRecordingPin = resolvedPin,
                apiId = requestedApiId,
            )
            preferencesStore.upsertTvProfile(profile, setActive = true)
            val isNewlyAdded = existing == null
            val supportsSoap = !profile.isMb180 &&
                LoeweChassisCapabilities.forChassis(profile.chassis).supportsLegacySoapApi
            if (isNewlyAdded && supportsSoap && profile.clientId.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        infoBanner = "TV „${profile.displayName}“ ($cleanIp) gespeichert – Kopplung wird automatisch gestartet…",
                        error = null,
                    )
                }
                autoPairNewlyAddedTv(profile)
            } else {
                _uiState.update {
                    it.copy(
                        infoBanner = "TV „${profile.displayName}“ ($cleanIp) gespeichert.",
                        error = null,
                    )
                }
            }
        }
    }

    fun selectTvProfile(profileId: String) {
        viewModelScope.launch {
            preferencesStore.selectActiveTv(profileId)
        }
    }

    fun deleteTvProfile(profileId: String) {
        viewModelScope.launch {
            preferencesStore.deleteTvProfile(profileId)
            runCatching { offlineChannelTablesStore?.delete(profileId) }
            _uiState.update { it.copy(infoBanner = "TV-Profil entfernt.") }
        }
    }

    fun discoverTvsOnLan() {
        if (_uiState.value.isDiscoveringTvs) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDiscoveringTvs = true,
                    discoveredTvs = emptyList(),
                    error = null,
                )
            }
            try {
                val found = lanTools.discoverLoeweTvs(
                    soapClient = soapClient,
                    knownIpHint = _uiState.value.settings.effectiveTvIp,
                )
                val existingProfiles = _uiState.value.settings.tvProfiles
                val unknownOnly = found.filterNot { tv -> isAlreadyKnownTv(tv, existingProfiles) }
                val hiddenCount = found.size - unknownOnly.size
                _uiState.update {
                    it.copy(
                        discoveredTvs = unknownOnly,
                        infoBanner = when {
                            found.isEmpty() -> "Keine Loewe TVs auf Port 905 im lokalen Netz gefunden."
                            unknownOnly.isEmpty() -> "Alle ${found.size} gefundenen Loewe TV(s) sind bereits gespeichert."
                            hiddenCount > 0 -> "${unknownOnly.size} neuer Loewe TV gefunden ($hiddenCount bereits bekannte ausgeblendet)."
                            else -> "${unknownOnly.size} Loewe TV(s) im Heimnetz gefunden."
                        },
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                handleError("LAN-Discovery", e)
            } finally {
                _uiState.update { it.copy(isDiscoveringTvs = false) }
            }
        }
    }

    fun addDiscoveredTv(discovered: DiscoveredLoeweTv) {
        viewModelScope.launch {
            val detectedConn = discovered.networkConnectionType.ifBlank {
                de.loewe.remote.data.network.LoeweNetworkConnectionDetector.detectConnectionType(
                    macAddressLan = discovered.macAddress,
                    macAddressWlan = discovered.macAddressWlan,
                    activeIp = discovered.ip,
                ).wireValue
            }
            val profile = LoeweTvProfile(
                name = discovered.suggestedName,
                ip = discovered.ip,
                chassis = discovered.chassis,
                swVersion = discovered.swVersion,
                macAddress = discovered.macAddress,
                macAddressWlan = discovered.macAddressWlan,
                networkConnectionType = detectedConn,
                modelName = discovered.modelName,
                articleNumber = discovered.articleNumber,
                serialNumber = discovered.serialNumber,
            )
            preferencesStore.upsertTvProfile(profile, setActive = true)
            val supportsSoap = !profile.isMb180 &&
                LoeweChassisCapabilities.forChassis(profile.chassis).supportsLegacySoapApi
            _uiState.update { state ->
                state.copy(
                    discoveredTvs = state.discoveredTvs.filterNot {
                        it.ip.equals(discovered.ip, ignoreCase = true)
                    },
                    infoBanner = if (supportsSoap) {
                        "${profile.displayName} (${profile.ip}) hinzugefügt – Kopplung wird automatisch gestartet…"
                    } else {
                        "${profile.displayName} (${profile.ip}) hinzugefügt und bereit (DLNA)."
                    },
                    error = null,
                )
            }
            if (supportsSoap) {
                autoPairNewlyAddedTv(profile)
            }
        }
    }

    /**
     * Liest Gerätedaten (`GetDeviceData` + UPnP-Anreicherung) inkl. LAN-/WLAN-MAC-Adresse,
     * Verbindungsart, Artikelnummer & Seriennummer ein und speichert sie konsistent im aktiven TV-Profil.
     */
    private suspend fun fetchAndPersistDeviceMetadata(
        host: String,
        clientId: String?,
        forceRefresh: Boolean = true,
    ): DeviceData? {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) return null
        return runCatching {
            val raw = soapClient.getDeviceData(host = cleanHost, clientId = clientId, forceRefresh = forceRefresh)
            val enriched = enrichDeviceDataWithUpnp(cleanHost, raw)
            val effectiveMac = enriched.macAddress.ifBlank { enriched.macAddressWlan.orEmpty() }.trim()
            val detectedConn = de.loewe.remote.data.network.LoeweNetworkConnectionDetector.detectConnectionType(
                macAddressLan = enriched.macAddress,
                macAddressWlan = enriched.macAddressWlan,
                activeIp = cleanHost,
            )
            val normalizedData = if (effectiveMac.isNotBlank() && enriched.macAddress.isBlank()) {
                enriched.copy(macAddress = effectiveMac)
            } else {
                enriched
            }
            val currentStored = runCatching { preferencesStore.settingsFlow.first() }.getOrNull()
                ?: _uiState.value.settings
            if (currentStored.effectiveTvIp.equals(cleanHost, ignoreCase = true) &&
                (normalizedData.chassis.isNotBlank() ||
                    effectiveMac.isNotBlank() ||
                    !normalizedData.modelName.isNullOrBlank() ||
                    !normalizedData.articleNumber.isNullOrBlank() ||
                    !normalizedData.serialNumber.isNullOrBlank())
            ) {
                preferencesStore.saveLastDeviceMetadata(
                    chassis = normalizedData.chassis,
                    macAddress = effectiveMac,
                    swVersion = normalizedData.swVersion,
                    modelName = normalizedData.resolvedModelName,
                    articleNumber = normalizedData.articleNumber.orEmpty(),
                    serialNumber = normalizedData.serialNumber.orEmpty(),
                    macAddressWlan = normalizedData.macAddressWlan.orEmpty(),
                    networkConnectionType = detectedConn.wireValue,
                )
                _uiState.update { it.copy(deviceData = normalizedData) }
            }
            normalizedData
        }.getOrNull()
    }

    /**
     * Koppelt einen neu hinzugefügten SOAP-fähigen Loewe TV sofort automatisch (`GetDeviceData` + `RequestAccess`),
     * ohne Race-Condition mit der asynchronen `settingsFlow`-Emission und ohne dass der Benutzer noch
     * manuell „Überprüfen“ oder „Koppeln“ antippen muss.
     */
    private fun autoPairNewlyAddedTv(profile: LoeweTvProfile) {
        val host = profile.ip.trim()
        if (host.isBlank()) return
        viewModelScope.launch {
            val latest = runCatching { preferencesStore.settingsFlow.first() }.getOrNull()
                ?: _uiState.value.settings
            if (latest.effectiveTvIp.equals(host, ignoreCase = true) && !latest.isPaired) {
                // Streng sequentiell: erst RequestAccess (ohne konkurrierenden Port-905-Request),
                // direkt nach Accepted holt completeAcceptedPairing() garantiert GetDeviceData(clientId) inkl. MAC!
                requestPairing(overrideHost = host)
            } else if (latest.effectiveTvIp.equals(host, ignoreCase = true)) {
                fetchAndPersistDeviceMetadata(
                    host = host,
                    clientId = latest.effectiveClientId,
                    forceRefresh = true,
                )
            }
        }
    }

    /**
     * Schließt eine bestätigte TV-Kopplung (`AccessStatus.ACCEPTED`) vollständig ab:
     * liest sofort `GetDeviceData` MIT der gültigen `clientId` ein (liefert MAC-Adresse,
     * Chassis, SW-Version, Modell, Artikel- & Seriennummer auch bei strengen SL4xx/SL5xx-Firmwares),
     * holt den Live-Status und stößt bei Bedarf das Hintergrund-Preloading an.
     */
    private suspend fun completeAcceptedPairing(host: String, acceptedClientId: String) {
        fetchAndPersistDeviceMetadata(
            host = host,
            clientId = acceptedClientId,
            forceRefresh = true,
        )
        runCatching { fetchStatusInternal(host, acceptedClientId) }
        val latest = runCatching { preferencesStore.settingsFlow.first() }.getOrNull()
            ?: _uiState.value.settings
        val profileKey = latest.activeTv?.id ?: latest.effectiveTvIp
        if (autoPreloadOnStartup && profileKey.isNotBlank() && latest.effectiveTvIp.equals(host, ignoreCase = true)) {
            autoPreloadedTvIds.add(profileKey)
            startSilentBackgroundPreload(
                host = host,
                clientId = acceptedClientId,
                forceRefresh = true,
            )
        }
    }

    /**
     * Sendet ein Wake-on-LAN Magic Packet an das gewünschte TV-Profil (oder den aktiven TV)
     * und startet anschließend ein automatisches 10-Sekunden-Erreichbarkeits-Polling.
     *
     * @param powerOnAfterWake Wenn `true`, wird nach erkannter Erreichbarkeit noch 10 Sekunden
     * gewartet und anschließend automatisch der Einschaltbefehl (`TV_ON`, Code 22) ausgelöst.
     * Bei `false` verbleibt der TV nach dem Aufwachen im Bereitschaftsmodus (Netzwerk-Standby).
     */
    fun sendWakeOnLan(
        profileId: String? = null,
        powerOnAfterWake: Boolean = false,
        skipWlanWarning: Boolean = false,
    ) {
        if (!skipWlanWarning && maybePromptWlanWolWarning(profileId, powerOnAfterWake, false, null)) {
            return
        }
        sendWakeOnLanInternal(
            profileId = profileId,
            powerOnAfterWake = powerOnAfterWake,
            headlessStreamAfterWake = false,
            preferredStreamChannel = null,
        )
    }

    private fun maybePromptWlanWolWarning(
        profileId: String?,
        powerOnAfterWake: Boolean,
        headlessStreamAfterWake: Boolean,
        preferredStreamChannel: ChannelItem?,
    ): Boolean {
        val state = _uiState.value
        val target = profileId?.let { id -> state.settings.tvProfiles.firstOrNull { it.id == id } } ?: state.activeTv
        val mac = target?.macAddress?.ifBlank { null } ?: state.effectiveDeviceInfo.macAddress
        val macWlan = target?.macAddressWlan?.ifBlank { null } ?: state.effectiveDeviceInfo.macAddressWlan
        val detected = de.loewe.remote.data.network.LoeweNetworkConnectionDetector.detectConnectionType(
            macAddressLan = mac,
            macAddressWlan = macWlan,
            activeIp = target?.ip ?: state.settings.effectiveTvIp,
        ).takeIf { it != de.loewe.remote.data.network.TvNetworkConnectionType.UNKNOWN }
            ?: de.loewe.remote.data.network.TvNetworkConnectionType.fromWire(target?.networkConnectionType)
        if (detected != de.loewe.remote.data.network.TvNetworkConnectionType.WLAN) return false
        _uiState.update {
            it.copy(
                pendingWlanWolWarning = PendingWlanWolRequest(
                    profileId = profileId,
                    tvName = target?.displayName ?: state.effectiveDeviceInfo.modelName,
                    macAddress = macWlan.ifBlank { mac },
                    powerOnAfterWake = powerOnAfterWake,
                    headlessStreamAfterWake = headlessStreamAfterWake,
                    preferredStreamChannel = preferredStreamChannel,
                ),
            )
        }
        return true
    }

    fun confirmPendingWlanWol() {
        val req = _uiState.value.pendingWlanWolWarning ?: return
        _uiState.update { it.copy(pendingWlanWolWarning = null) }
        sendWakeOnLanInternal(
            profileId = req.profileId,
            powerOnAfterWake = req.powerOnAfterWake,
            headlessStreamAfterWake = req.headlessStreamAfterWake,
            preferredStreamChannel = req.preferredStreamChannel,
        )
    }

    fun dismissPendingWlanWol() {
        _uiState.update { it.copy(pendingWlanWolWarning = null) }
    }

    fun dismissSatPipWarning() {
        _uiState.update { it.copy(pendingSatPipWarning = null) }
    }

    fun saveTvSingleSatTuner(profileId: String, singleSatTunerOnly: Boolean?) {
        viewModelScope.launch {
            preferencesStore.saveTvSingleSatTuner(profileId, singleSatTunerOnly)
            val label = when (singleSatTunerOnly) {
                true -> "Single-Sat-Tuner (Sat-PIP gesperrt)"
                false -> "Dual-Sat-Tuner (Sat-PIP erlaubt)"
                null -> "Automatisch (nach Chassis/DR+)"
            }
            _uiState.update { it.copy(infoBanner = "✓ Sat-Tuner-Modus gespeichert: $label") }
        }
    }

    /**
     * v1.6.0 „Streaming-Modus“ (Headless Wake-up):
     * Weckt den Loewe TV ausschließlich in den Netzwerk-/DLNA-Bereitschaftsmodus (Panel bleibt AUS!),
     * wartet das saubere WOL-/Standby-Timing ab und zieht anschließend direkt den gewählten Live-TV-
     * oder ersten verfügbaren DR+-Stream aufs Smartphone.
     */
    fun wakeToHeadlessStreamingMode(
        profileId: String? = null,
        preferredChannel: ChannelItem? = null,
    ) {
        val state = _uiState.value
        val targetChannel = preferredChannel
            ?: state.channels.items.firstOrNull { !it.isExternalInput && it.locator.isNotBlank() }
        val targetProfile = profileId?.let { id -> state.settings.tvProfiles.firstOrNull { it.id == id } } ?: state.activeTv
        val targetId = targetProfile?.id?.ifBlank { null } ?: state.settings.activeTvId ?: state.settings.effectiveTvIp
        val reach = reachabilityFor(targetId)
        val alreadyReady = (reach?.state == TvReachabilityState.ONLINE || reach?.isDlnaStandbyReady == true) &&
            state.currentStatus != null &&
            state.consecutiveTimeouts == 0

        if (alreadyReady && targetChannel != null) {
            _uiState.update {
                it.copy(
                    headlessStreamingPending = false,
                    headlessStreamingStatus = null,
                    infoBanner = "▶ Streaming-Modus: Ziehe „${targetChannel.caption}“ direkt aufs Smartphone…",
                )
            }
            streamChannelOnPhone(targetChannel)
            return
        }

        sendWakeOnLanInternal(
            profileId = profileId,
            powerOnAfterWake = false,
            headlessStreamAfterWake = true,
            preferredStreamChannel = targetChannel,
        )
    }

    private fun reachabilityFor(tvId: String): TvReachabilityInfo? =
        _uiState.value.tvReachabilityById[tvId]

    private fun sendWakeOnLanInternal(
        profileId: String?,
        powerOnAfterWake: Boolean,
        headlessStreamAfterWake: Boolean,
        preferredStreamChannel: ChannelItem?,
    ) {
        val targetProfile = profileId?.let { id ->
            _uiState.value.settings.tvProfiles.firstOrNull { it.id == id }
        } ?: _uiState.value.activeTv
        val targetId = targetProfile?.id?.ifBlank { null }
            ?: _uiState.value.settings.activeTvId
            ?: _uiState.value.settings.effectiveTvIp
        clearReachabilityBackoff(targetId)
        val targetIp = targetProfile?.ip?.ifBlank { null } ?: _uiState.value.settings.effectiveTvIp
        val targetName = targetProfile?.displayName ?: _uiState.value.effectiveDeviceInfo.modelName
        val targetClientId = targetProfile?.clientId ?: _uiState.value.settings.effectiveClientId
        val mac = targetProfile?.macAddress?.ifBlank { null }
            ?: if (targetProfile == null || targetProfile.id == _uiState.value.settings.activeTvId) {
                _uiState.value.deviceData?.macAddress?.ifBlank { null } ?: _uiState.value.settings.effectiveMacAddress
            } else {
                ""
            }

        if (mac.isBlank()) {
            _uiState.update {
                it.copy(
                    headlessStreamingPending = false,
                    headlessStreamingStatus = null,
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Keine MAC-Adresse für „$targetName“ hinterlegt.",
                        hint = "Über „Bearbeiten“ die MAC-Adresse eintragen (z. B. 00:09:82:E0:73:77) oder bei eingeschaltetem TV „Gerät prüfen“ ausführen.",
                        actionName = "Wake-on-LAN",
                    ),
                )
            }
            return
        }

        viewModelScope.launch {
            if (headlessStreamAfterWake) {
                _uiState.update {
                    it.copy(
                        headlessStreamingPending = true,
                        headlessStreamingStatus = "Wecke $targetName im Streaming-Modus (Panel bleibt aus)…",
                    )
                }
            }
            lanTools.sendWakeOnLan(mac)
                .onSuccess {
                    if (targetId.isNotBlank()) {
                        updateTvReachability(
                            tvId = targetId,
                            info = TvReachabilityInfo(
                                state = TvReachabilityState.WAKING,
                                label = if (headlessStreamAfterWake) "STREAM-MODUS…" else "WECKT… (0s)",
                                detail = when {
                                    headlessStreamAfterWake -> "WOL gesendet – Panel bleibt aus, startet Handy-Stream sobald bereit"
                                    powerOnAfterWake -> "WOL gesendet – schaltet nach Erreichbarkeit +10s ein"
                                    else -> "WOL gesendet – Bereitschaftsmodus ($mac)"
                                },
                                updatedAtMs = System.currentTimeMillis(),
                                wolAttempt = 0,
                                wolMaxAttempts = WOL_MAX_POLL_ATTEMPTS,
                            ),
                        )
                    }
                    _uiState.update {
                        it.copy(
                            infoBanner = when {
                                headlessStreamAfterWake -> "Streaming-Modus: WOL an $targetName ($mac) gesendet – Panel bleibt aus, Stream startet automatisch."
                                powerOnAfterWake -> "Wake-on-LAN an $targetName ($mac) gesendet – schaltet 10 Sek. nach Erreichbarkeit automatisch ein."
                                else -> "Wake-on-LAN an $targetName ($mac) gesendet – TV bleibt nach Aufwachen im Bereitschaftsmodus."
                            },
                            error = null,
                        )
                    }
                    if (targetId.isNotBlank() && targetIp.isNotBlank()) {
                        startWolReachabilityPolling(
                            tvId = targetId,
                            host = targetIp,
                            tvName = targetName,
                            clientId = targetClientId,
                            powerOnAfterWake = powerOnAfterWake,
                            headlessStreamAfterWake = headlessStreamAfterWake,
                            preferredStreamChannel = preferredStreamChannel,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            headlessStreamingPending = false,
                            headlessStreamingStatus = null,
                        )
                    }
                    handleError("Wake-on-LAN", err)
                }
        }
    }

    private fun startWolReachabilityPolling(
        tvId: String,
        host: String,
        tvName: String,
        clientId: String?,
        powerOnAfterWake: Boolean,
        headlessStreamAfterWake: Boolean = false,
        preferredStreamChannel: ChannelItem? = null,
    ) {
        wolPollingJobsByTvId[tvId]?.cancel()
        wolPollingJobsByTvId[tvId] = viewModelScope.launch {
            try {
                for (attempt in 1..WOL_MAX_POLL_ATTEMPTS) {
                    delay(wolPollIntervalMs)
                    val elapsedSec = ((attempt * wolPollIntervalMs) / 1_000L).toInt()
                    updateTvReachability(
                        tvId = tvId,
                        info = TvReachabilityInfo(
                            state = TvReachabilityState.WAKING,
                            label = "WECKT… (${elapsedSec}s)",
                            detail = "Prüfe Erreichbarkeit ($attempt/$WOL_MAX_POLL_ATTEMPTS)…",
                            updatedAtMs = System.currentTimeMillis(),
                            wolAttempt = attempt,
                            wolMaxAttempts = WOL_MAX_POLL_ATTEMPTS,
                        ),
                    )

                    val currentCid = resolveLatestClientId(host = host, fallbackClientId = clientId)
                    val probe = probeTvReachabilityOnce(
                        host = host,
                        clientId = currentCid,
                        allowSessionRefresh = true,
                        requireVerifiedPowerStatus = true,
                    )
                    if (probe != null && probe.state == TvReachabilityState.ONLINE) {
                        val activeCid = resolveLatestClientId(host = host, fallbackClientId = currentCid)
                        updateTvReachability(tvId = tvId, info = probe)
                        _uiState.update {
                            it.copy(
                                infoBanner = "✓ $tvName ist jetzt erreichbar (${probe.label}).",
                                error = null,
                            )
                        }
                        if (_uiState.value.settings.effectiveTvIp.equals(host, ignoreCase = true) && !activeCid.isNullOrBlank()) {
                            runCatching { fetchStatusInternal(host, activeCid) }
                        }
                        if (headlessStreamAfterWake) {
                            launchHeadlessStreamAfterWake(tvName = tvName, preferredChannel = preferredStreamChannel)
                        }
                        return@launch
                    } else if (probe != null && probe.state == TvReachabilityState.STANDBY) {
                        if (!powerOnAfterWake) {
                            // Benutzer hat "Nein" oder „Streaming-Modus“ gewählt -> TV ist per WOL in Bereitschaft (DLNA/Netzwerk aktiv)
                            val activeCid = resolveLatestClientId(host = host, fallbackClientId = currentCid)
                            updateTvReachability(
                                tvId = tvId,
                                info = probe.copy(
                                    label = if (headlessStreamAfterWake) "STREAMING" else "DLNA",
                                    detail = if (headlessStreamAfterWake) {
                                        "Headless Streaming-Modus aktiv (Panel aus)"
                                    } else {
                                        "Per WOL in Bereitschaft / DLNA aktiv"
                                    },
                                    updatedAtMs = System.currentTimeMillis(),
                                    wolAttempt = attempt,
                                    wolMaxAttempts = WOL_MAX_POLL_ATTEMPTS,
                                    isDlnaStandbyReady = true,
                                ),
                            )
                            _uiState.update {
                                it.copy(
                                    infoBanner = if (headlessStreamAfterWake) {
                                        "✓ $tvName im Streaming-Modus bereit (Panel aus) – starte Stream…"
                                    } else {
                                        "✓ $tvName ist im Bereitschaftsmodus (DLNA) erreichbar."
                                    },
                                    error = null,
                                )
                            }
                            if (_uiState.value.settings.effectiveTvIp.equals(host, ignoreCase = true) && !activeCid.isNullOrBlank()) {
                                runCatching { fetchStatusInternal(host, activeCid) }
                            }
                            if (headlessStreamAfterWake) {
                                // Kurze DLNA/DMS-Initialisierungspause (2 s) nach Netzwerk-Standby, dann Stream starten
                                delay(minOf(2_000L, wolPowerOnDelayMs.coerceAtLeast(100L)))
                                launchHeadlessStreamAfterWake(tvName = tvName, preferredChannel = preferredStreamChannel)
                            }
                            return@launch
                        } else {
                            // Benutzer hat "Ja" gewählt -> nach Erreichbarkeit noch 10 Sekunden warten und Einschaltbefehl auslösen
                            val totalDelayMs = wolPowerOnDelayMs.coerceAtLeast(0L)
                            if (totalDelayMs >= 1_000L) {
                                val totalSeconds = ((totalDelayMs + 999L) / 1_000L).toInt()
                                for (remaining in totalSeconds downTo 1) {
                                    updateTvReachability(
                                        tvId = tvId,
                                        info = TvReachabilityInfo(
                                            state = TvReachabilityState.WAKING,
                                            label = "EIN IN ${remaining}s",
                                            detail = "Erreichbar – Einschaltbefehl in ${remaining} Sek.…",
                                            updatedAtMs = System.currentTimeMillis(),
                                            wolAttempt = attempt,
                                            wolMaxAttempts = WOL_MAX_POLL_ATTEMPTS,
                                        ),
                                    )
                                    delay(1_000L)
                                }
                            } else if (totalDelayMs > 0L) {
                                delay(totalDelayMs)
                            }

                            // Vor dem ersten Tastendruck immer frische, gültige ClientId & echten Power-Status prüfen
                            // (nach WOL aus Deep-Standby ist die alte ClientId abgelaufen -> stille Re-Auth per RequestAccess)
                            var (activeCid, lastLiveStatus) = queryLiveStatusWithSessionRefresh(
                                host = host,
                                initialClientId = resolveLatestClientId(host = host, fallbackClientId = currentCid),
                            )

                            val maxPowerOnAttempts = 3 // 1. Versuch + bis zu 2 Wiederholungen falls TV im Standby bleibt
                            var verifiedOnline = lastLiveStatus != null &&
                                lastLiveStatus.isPoweredOn &&
                                !lastLiveStatus.isStandby
                            var lastVerifiedProbe: TvReachabilityInfo? = lastLiveStatus?.takeIf { verifiedOnline }?.let { st ->
                                TvReachabilityInfo(
                                    state = TvReachabilityState.ONLINE,
                                    label = st.serviceName?.takeIf { it.isNotBlank() } ?: "TV EIN",
                                    detail = "Nach WOL aktiv (SOAP)",
                                    updatedAtMs = System.currentTimeMillis(),
                                )
                            }
                            var anyPowerSent = false

                            if (!verifiedOnline) {
                                val verifyChecksPerAttempt = if (totalDelayMs >= 1_000L) 4 else 1
                                val verifyStepMs = if (totalDelayMs >= 1_000L) 1_500L else totalDelayMs

                                for (powerAttempt in 1..maxPowerOnAttempts) {
                                    updateTvReachability(
                                        tvId = tvId,
                                        info = TvReachabilityInfo(
                                            state = TvReachabilityState.WAKING,
                                            label = if (powerAttempt == 1) "EINSCHALTEN…" else "EINSCHALTEN $powerAttempt/$maxPowerOnAttempts",
                                            detail = "Sende Power-On-Befehl ($powerAttempt/$maxPowerOnAttempts) und prüfe TV-Status…",
                                            updatedAtMs = System.currentTimeMillis(),
                                            wolAttempt = powerAttempt,
                                            wolMaxAttempts = maxPowerOnAttempts,
                                        ),
                                    )
                                    // Versuch 1 & 2: diskreter Loewe-Code TV_ON (22, Spec Kap. 9.4.3).
                                    // Versuch 3: falls TV nach 2 quittierten TV_ON-Versuchen explizit Power=idle meldet,
                                    // sicherer Fallback auf POWER (12) — niemals blind ohne bestätigten Standby-Status!
                                    val keyCode = if (
                                        powerAttempt == maxPowerOnAttempts &&
                                        lastLiveStatus?.isStandby == true &&
                                        lastLiveStatus.isPoweredOn == false
                                    ) {
                                        LoeweRCKeys.POWER
                                    } else {
                                        LoeweRCKeys.POWER_ON
                                    }

                                    val (updatedCid, sentThisAttempt) = sendVerifiedPowerKey(
                                        host = host,
                                        initialClientId = activeCid,
                                        keyCode = keyCode,
                                    )
                                    activeCid = updatedCid
                                    if (sentThisAttempt) {
                                        anyPowerSent = true
                                    }

                                    // Echten SOAP Power-Status direkt pollen (nicht auf GetDeviceData/DLNA zurückfallen!)
                                    for (check in 1..verifyChecksPerAttempt) {
                                        if (verifyStepMs > 0L) {
                                            delay(verifyStepMs)
                                        }
                                        val (polledCid, polledStatus) = queryLiveStatusWithSessionRefresh(
                                            host = host,
                                            initialClientId = activeCid,
                                        )
                                        if (!polledCid.isNullOrBlank()) {
                                            activeCid = polledCid
                                        }
                                        if (polledStatus != null) {
                                            lastLiveStatus = polledStatus
                                            if (polledStatus.isPoweredOn && !polledStatus.isStandby) {
                                                verifiedOnline = true
                                                lastVerifiedProbe = TvReachabilityInfo(
                                                    state = TvReachabilityState.ONLINE,
                                                    label = polledStatus.serviceName?.takeIf { it.isNotBlank() } ?: "TV EIN",
                                                    detail = "Nach WOL eingeschaltet & verifiziert",
                                                    updatedAtMs = System.currentTimeMillis(),
                                                )
                                                break
                                            }
                                        }
                                    }
                                    if (verifiedOnline) {
                                        break
                                    }
                                }
                            }

                            if (verifiedOnline) {
                                val resolvedProbe = lastVerifiedProbe ?: TvReachabilityInfo(
                                    state = TvReachabilityState.ONLINE,
                                    label = "TV EIN",
                                    detail = "Nach WOL eingeschaltet & verifiziert",
                                    updatedAtMs = System.currentTimeMillis(),
                                )
                                updateTvReachability(tvId = tvId, info = resolvedProbe)
                                _uiState.update {
                                    it.copy(
                                        infoBanner = "✓ $tvName wurde nach Wake-on-LAN erfolgreich eingeschaltet (${resolvedProbe.label}).",
                                        error = null,
                                    )
                                }
                                if (_uiState.value.settings.effectiveTvIp.equals(host, ignoreCase = true) && !activeCid.isNullOrBlank()) {
                                    runCatching { fetchStatusInternal(host, activeCid) }
                                }
                            } else if (anyPowerSent) {
                                updateTvReachability(
                                    tvId = tvId,
                                    info = (lastVerifiedProbe ?: probe).copy(
                                        state = TvReachabilityState.STANDBY,
                                        label = "DLNA",
                                        detail = "Nach $maxPowerOnAttempts Einschaltversuchen weiterhin im Standby",
                                        updatedAtMs = System.currentTimeMillis(),
                                        isDlnaStandbyReady = true,
                                    ),
                                )
                                _uiState.update {
                                    it.copy(
                                        infoBanner = "⚠ $tvName ist erreichbar (Standby/DLNA), blieb jedoch nach $maxPowerOnAttempts Einschaltversuchen im Standby.",
                                    )
                                }
                            } else {
                                updateTvReachability(
                                    tvId = tvId,
                                    info = probe.copy(
                                        label = "STANDBY",
                                        detail = "Erreichbar, Einschaltbefehl ohne Pairing nicht möglich",
                                        updatedAtMs = System.currentTimeMillis(),
                                    ),
                                )
                                _uiState.update {
                                    it.copy(
                                        infoBanner = "$tvName ist erreichbar (Standby) – Einschaltbefehl konnte ohne gekoppelte Session nicht gesendet werden.",
                                    )
                                }
                            }
                            return@launch
                        }
                    }
                }

                updateTvReachability(
                    tvId = tvId,
                    info = TvReachabilityInfo(
                        state = TvReachabilityState.UNREACHABLE,
                        label = "NICHT ERREICHBAR",
                        detail = "Keine Antwort nach ${WOL_MAX_POLL_ATTEMPTS} Versuchen",
                        updatedAtMs = System.currentTimeMillis(),
                        wolAttempt = WOL_MAX_POLL_ATTEMPTS,
                        wolMaxAttempts = WOL_MAX_POLL_ATTEMPTS,
                    ),
                )
                _uiState.update {
                    it.copy(infoBanner = "$tvName hat nach WOL nicht geantwortet.")
                }
            } finally {
                wolPollingJobsByTvId.remove(tvId)
            }
        }
    }

    /**
     * Liefert die aktuellste bekannte `ClientId` für [host] aus den Profilen/Settings,
     * damit ein während WOL still erneuerter Session-Token sofort genutzt wird.
     */
    private fun resolveLatestClientId(host: String, fallbackClientId: String?): String? {
        val settings = _uiState.value.settings
        val profileCid = settings.tvProfiles
            .firstOrNull { it.ip.equals(host, ignoreCase = true) }
            ?.clientId
            ?.takeIf { it.isNotBlank() }
        if (profileCid != null) return profileCid
        if (settings.effectiveTvIp.equals(host, ignoreCase = true)) {
            settings.effectiveClientId?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return fallbackClientId?.takeIf { it.isNotBlank() }
    }

    private fun isMeaningfulCurrentStatus(status: CurrentStatus?): Boolean =
        status != null && (status.power.isNotBlank() || !status.serviceName.isNullOrBlank() || status.fcid != null)

    /**
     * Fragt `GetCurrentStatus` ab und erneuert bei leerer Antwort (abgelaufene `ClientId` nach WOL/Standby)
     * automatisch die Session per `RequestAccess`, bevor erneut abgefragt wird.
     */
    private suspend fun queryLiveStatusWithSessionRefresh(
        host: String,
        initialClientId: String?,
    ): Pair<String?, CurrentStatus?> {
        var cid = resolveLatestClientId(host = host, fallbackClientId = initialClientId)
        if (!cid.isNullOrBlank()) {
            val first = runCatching {
                soapClient.getCurrentStatus(host = host, clientId = cid)
            }.getOrNull()
            if (isMeaningfulCurrentStatus(first)) {
                return cid to first
            }
        }
        val refreshed = refreshSessionSilently(host)
        if (!refreshed.isNullOrBlank()) {
            cid = refreshed
            val second = runCatching {
                soapClient.getCurrentStatus(host = host, clientId = refreshed)
            }.getOrNull()
            if (isMeaningfulCurrentStatus(second)) {
                return cid to second
            }
        }
        return cid to null
    }

    /**
     * Sendet eine Einschalt-Taste (`TV_ON = 22` oder Fallback `POWER = 12`) und prüft explizit
     * `KeyInjectionResult.acknowledged` (SL3xx/SL4xx liefert bei abgelaufener `ClientId` HTTP 200 mit
     * leerem `<InjectRCKeyResponse/>` ohne Exception!). Bei fehlender Quittung wird die Session still
     * erneuert und der Befehl direkt wiederholt.
     */
    private suspend fun sendVerifiedPowerKey(
        host: String,
        initialClientId: String?,
        keyCode: Int,
    ): Pair<String?, Boolean> {
        var cid = resolveLatestClientId(host = host, fallbackClientId = initialClientId)
            ?: refreshSessionSilently(host)
        if (cid.isNullOrBlank()) return null to false

        val firstAck = runCatching {
            soapClient.sendRCKeyTap(host = host, clientId = cid, keyCode = keyCode).acknowledged
        }.getOrDefault(false)
        if (firstAck) return cid to true

        val refreshed = refreshSessionSilently(host)
        if (!refreshed.isNullOrBlank()) {
            cid = refreshed
            val retryAck = runCatching {
                soapClient.sendRCKeyTap(host = host, clientId = refreshed, keyCode = keyCode).acknowledged
            }.getOrDefault(false)
            return cid to retryAck
        }
        return cid to false
    }

    private suspend fun probeTvReachabilityOnce(
        host: String,
        clientId: String?,
        allowSessionRefresh: Boolean = false,
        requireVerifiedPowerStatus: Boolean = false,
    ): TvReachabilityInfo? {
        val now = System.currentTimeMillis()
        val effectiveCid = resolveLatestClientId(host = host, fallbackClientId = clientId)
        val isPairedSoapTv = !effectiveCid.isNullOrBlank()

        // 1. Gekoppelter SL320/SL420 SOAP-Statuscheck
        if (isPairedSoapTv) {
            var status = runCatching {
                soapClient.getCurrentStatus(host = host, clientId = effectiveCid!!)
            }.getOrNull()
            // Nach WOL aus Deep-Standby antwortet SL3xx/SL4xx auf die alte ClientId mit HTTP 200 und
            // leerem <GetCurrentStatusResponse/>. Statt fälschlich auf GetDeviceData/DLNA ("ONLINE")
            // zurückzufallen, erneuern wir bei allowSessionRefresh direkt die Session.
            if (allowSessionRefresh && status != null && !isMeaningfulCurrentStatus(status)) {
                val refreshed = refreshSessionSilently(host)
                if (!refreshed.isNullOrBlank()) {
                    status = runCatching {
                        soapClient.getCurrentStatus(host = host, clientId = refreshed)
                    }.getOrNull()
                }
            }
            if (isMeaningfulCurrentStatus(status)) {
                val validStatus = status!!
                return if (validStatus.isStandby && !validStatus.isPoweredOn) {
                    TvReachabilityInfo(
                        state = TvReachabilityState.STANDBY,
                        label = "STANDBY",
                        detail = "SOAP erreichbar (Standby)",
                        updatedAtMs = now,
                    )
                } else {
                    TvReachabilityInfo(
                        state = TvReachabilityState.ONLINE,
                        label = validStatus.serviceName?.takeIf { it.isNotBlank() } ?: "TV EIN",
                        detail = "Online (SOAP)",
                        updatedAtMs = now,
                    )
                }
            }
        }

        // 2. Ungekoppelter SOAP GetDeviceData-Check
        val device = runCatching {
            soapClient.getDeviceData(host = host, clientId = null, forceRefresh = true)
        }.getOrNull()
        if (device != null && (device.chassis.isNotBlank() || !device.modelName.isNullOrBlank() || device.macAddress.isNotBlank())) {
            // Bei gekoppeltem SL3xx/SL4xx während WOL belegt GetDeviceData lediglich Netzwerk-/Standby-Erreichbarkeit,
            // NICHT dass der TV bereits eingeschaltet ist (Power=tv)!
            if (requireVerifiedPowerStatus && isPairedSoapTv) {
                return TvReachabilityInfo(
                    state = TvReachabilityState.STANDBY,
                    label = "BEREITSCHAFT",
                    detail = "SOAP Port 905 aktiv (Standby/Boot)",
                    updatedAtMs = now,
                )
            }
            return TvReachabilityInfo(
                state = TvReachabilityState.ONLINE,
                label = "ONLINE",
                detail = "SOAP Port 905 aktiv",
                updatedAtMs = now,
            )
        }

        // 3. DLNA / UPnP Erreichbarkeit (für MB180 & DLNA-TVs)
        val dlnaMatch = runCatching {
            dlnaClient.discoverDlnaDevices(knownIps = listOf(host)).firstOrNull {
                it.ip.equals(host, ignoreCase = true)
            }
        }.getOrNull()
        if (dlnaMatch != null) {
            if (requireVerifiedPowerStatus && isPairedSoapTv) {
                return TvReachabilityInfo(
                    state = TvReachabilityState.STANDBY,
                    label = "BEREITSCHAFT",
                    detail = "DLNA erreichbar – prüfe TV-Status",
                    updatedAtMs = now,
                )
            }
            return TvReachabilityInfo(
                state = TvReachabilityState.ONLINE,
                label = "DLNA ONLINE",
                detail = dlnaMatch.roleLabel,
                updatedAtMs = now,
            )
        }

        val upnp = runCatching { lanTools.fetchUpnpDeviceInfo(host) }.getOrNull()
        if (upnp != null) {
            if (requireVerifiedPowerStatus && isPairedSoapTv) {
                return TvReachabilityInfo(
                    state = TvReachabilityState.STANDBY,
                    label = "BEREITSCHAFT",
                    detail = "UPnP erreichbar – prüfe TV-Status",
                    updatedAtMs = now,
                )
            }
            return TvReachabilityInfo(
                state = TvReachabilityState.ONLINE,
                label = "UPnP ONLINE",
                detail = upnp.cleanFriendlyName,
                updatedAtMs = now,
            )
        }

        return null
    }

    private fun updateTvReachability(tvId: String, info: TvReachabilityInfo) {
        if (tvId.isBlank()) return
        _uiState.update { state ->
            state.copy(tvReachabilityById = state.tvReachabilityById + (tvId to info))
        }
    }

    // -------------------------------------------------------------------------
    // Basis-Einstellungen
    // -------------------------------------------------------------------------

    fun updateTvIp(ip: String) {
        val cleaned = ip.trim()
        if (cleaned != _uiState.value.settings.effectiveTvIp) {
            soapClient.clearCache()
        }
        // Synchron im UiState aktualisieren, damit direkt nachfolgende Aufrufe
        // (probeDevice / requestPairing / runQuickDiagnostics) sofort die neue IP nutzen.
        _uiState.update { state ->
            val currentProfiles = state.settings.tvProfiles
            val updatedProfiles = if (currentProfiles.isEmpty() && cleaned.isNotEmpty()) {
                listOf(LoeweTvProfile(id = state.settings.activeTvId ?: "pending-tv", name = "Loewe TV", ip = cleaned))
            } else {
                currentProfiles.map { p ->
                    if (p.id == state.settings.activeTvId) p.copy(ip = cleaned) else p
                }
            }
            state.copy(
                settings = state.settings.copy(
                    tvProfiles = updatedProfiles,
                    tvIp = cleaned,
                ),
                error = null,
            )
        }
        viewModelScope.launch {
            preferencesStore.saveTvIp(cleaned)
        }
    }

    fun updateDeviceName(name: String) {
        viewModelScope.launch {
            preferencesStore.saveDeviceName(name)
        }
    }

    fun setExperimentalTimerActionsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setExperimentalTimerActionsEnabled(enabled)
        }
    }

    fun updateHttpProtocol(protocol: LoeweHttpProtocol) {
        val ns = _uiState.value.soapNamespace
        soapClient.updateConfig { it.copy(httpProtocol = protocol) }
        _uiState.update { it.copy(httpProtocol = protocol) }
        viewModelScope.launch {
            preferencesStore.updateActiveTransport(protocol, ns)
        }
    }

    fun updateSoapNamespace(namespace: String) {
        val clean = namespace.trim().ifBlank { LoeweSoapConfig.DEFAULT_SOAP_NAMESPACE }
        val proto = _uiState.value.httpProtocol
        soapClient.updateConfig { it.copy(soapNamespace = clean) }
        _uiState.update { it.copy(soapNamespace = clean) }
        viewModelScope.launch {
            preferencesStore.updateActiveTransport(proto, clean)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun clearInfoBanner() {
        _uiState.update { it.copy(infoBanner = null) }
    }

    /**
     * Führt eine vollständige Full-Stack-Diagnose über alle Subsysteme (LAN/Ports, SOAP, UPnP/DLNA,
     * DIAL, lokalen DMS, EPG-Cache, Sendertabellen & letzte SOAP-Logs) aus und erstellt einen
     * direkt per E-Mail versendbaren Text-Report.
     */
    fun runFullStackDiagnostics() {
        val snap = _uiState.value
        val host = snap.settings.effectiveTvIp.trim()
        val clientId = snap.settings.effectiveClientId?.trim().orEmpty()
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningFullStackDiagnostics = true) }
            try {
                val startedAt = java.time.Instant.now().toString()
                val report = StringBuilder()
                report.appendLine("====================================================")
                report.appendLine("LOEWE BUDDY v${de.loewe.remote.BuildConfig.VERSION_NAME} (Build ${de.loewe.remote.BuildConfig.VERSION_CODE}) – FULL-STACK DIAGNOSE-REPORT")
                report.appendLine("Zeitpunkt (UTC): $startedAt")
                report.appendLine("====================================================")
                report.appendLine()

                // 1. App-, System- & Profil-Kontext
                val dev = snap.effectiveDeviceInfo
                val ctx = appContextForServices
                val rt = Runtime.getRuntime()
                val usedHeapMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
                val maxHeapMb = rt.maxMemory() / (1024 * 1024)
                val batteryExempt = ctx?.let { c ->
                    runCatching {
                        val pm = c.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                        pm?.isIgnoringBatteryOptimizations(c.packageName)
                    }.getOrNull()
                }
                val widgetCount = ctx?.let { de.loewe.remote.widget.LoeweBuddyWidgetReceiver.getActiveWidgetIds(it).size } ?: 0
                val localIpv4 = de.loewe.remote.data.network.LoeweRestApiServer.resolveLocalIpv4Address()

                report.appendLine("[1] APP, GERÄT & AKTIVER TV")
                report.appendLine("  Endgerät: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} | Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
                report.appendLine("  Heap-Speicher: ${usedHeapMb} MB / ${maxHeapMb} MB | Lokale IPv4: $localIpv4")
                report.appendLine("  Akku-Optimierung befreit: ${batteryExempt?.let { if (it) "JA (Nicht eingeschränkt)" else "NEIN (eingeschränkt!)" } ?: "unbekannt"} | Aktive Widgets: $widgetCount")
                report.appendLine("  Sprache: ${snap.settings.appLanguage.code} (${snap.settings.appLanguage.nativeLabel}) | UI-Stil: ${snap.settings.uiVisualStyle.id}")
                report.appendLine("  UI-Skalierung: ${(snap.settings.uiScaleFactor * 100).toInt()}% | Assist-Skin: ${snap.settings.assistSkin.id} | Secret-Options: ${snap.settings.secretOptionsUnlocked}")
                report.appendLine("  Aktiver TV: ${dev.modelName} | Chassis: ${dev.chassis.ifBlank { "—" }} | SW: ${dev.swVersion.ifBlank { "—" }}")
                report.appendLine("  IP: ${host.ifBlank { "—" }} | MAC: ${dev.macAddress.ifBlank { "—" }} | Art.: ${dev.articleNumber.ifBlank { "—" }} | SN: ${dev.serialNumber.ifBlank { "—" }}")
                report.appendLine("  Gekoppelt: ${snap.canControlTv} (Status=${snap.pairingStatus ?: "—"}) | Transport: ${snap.httpProtocol.wireValue}")
                report.appendLine("  Gespeicherte TV-Profile: ${snap.settings.tvProfiles.size}")
                snap.settings.tvProfiles.forEach { p ->
                    val reach = snap.reachabilityFor(p.id)
                    report.appendLine("    - ${p.displayName} [apiId=${p.effectiveApiId}] (${p.ip}, ${p.chassis.ifBlank { "?" }}, paired=${p.isPaired}, status=${reach?.label ?: "—"})")
                }
                report.appendLine()

                // 2. Netzwerk & Port-Probes
                report.appendLine("[2] NETZWERK & PORTS")
                if (host.isBlank()) {
                    report.appendLine("  Kein TV-Host konfiguriert.")
                } else {
                    val ports = listOf(
                        905 to "Loewe SOAP API",
                        1543 to "UPnP DMS (DR+ / Live-TV)",
                        1545 to "UPnP DMR (AVTransport / RenderingControl)",
                        3333 to "DIAL 2.1 Server (YouTube / Smart-Apps)",
                    )
                    for ((port, desc) in ports) {
                        val t0 = System.currentTimeMillis()
                        val open = isAnyTcpPortOpen(host, listOf(port), timeoutMs = 1_000)
                        val dt = System.currentTimeMillis() - t0
                        report.appendLine("  Port $port ($desc): ${if (open) "OFFEN (${dt}ms)" else "GESCHLOSSEN / TIMEOUT (${dt}ms)"}")
                    }
                }
                report.appendLine()

                // 3. SOAP-Endpunkt-Prüfung
                report.appendLine("[3] SOAP-API PRÜFUNG")
                if (host.isBlank()) {
                    report.appendLine("  Übersprungen (keine IP).")
                } else {
                    val devCheck = runCatching { soapClient.getDeviceData(host, clientId.ifBlank { null }, forceRefresh = true) }
                    report.appendLine("  GetDeviceData: ${devCheck.fold({ "OK (Chassis=${it.chassis}, SW=${it.swVersion}, MAC=${it.macAddress})" }, { "FEHLER (${it.message})" })}")
                    if (clientId.isNotBlank()) {
                        val stCheck = runCatching { soapClient.getCurrentStatus(host, clientId) }
                        report.appendLine("  GetCurrentStatus: ${stCheck.fold({ "OK (Power=${it.power}, Mode=${it.playbackMode}, Vol=${it.volume}, Mute=${it.isMuted}, Service=${it.serviceName ?: "—"})" }, { "FEHLER (${it.message})" })}")
                        val volCheck = runCatching { soapClient.getVolumes(host, clientId) }
                        report.appendLine("  GetVolumes: ${volCheck.fold({ "OK (Master=${it.masterVolume}, Mute=${it.isMuted})" }, { "FEHLER (${it.message})" })}")
                        val setCheck = runCatching { soapClient.getSettings(host, clientId) }
                        report.appendLine("  GetSettings: ${setCheck.fold({ s -> "OK (WOL=${s.wolEnable}, WolInt=${s.wolInteractive}, Multiroom=${s.multiroomActive}, AudioIdx=${s.tvServiceAudioIndex}, SubIdx=${s.tvServiceSubtitleIndex})" }, { "FEHLER (${it.message})" })}")
                        val kbdCheck = runCatching { soapClient.getFeature(host, clientId, "FullCharacterKeyboard") }
                        report.appendLine("  GetFeature(FullCharacterKeyboard): ${kbdCheck.fold({ if (it.isEnabled) "AKTIV" else "NICHT AKTIV" }, { "FEHLER (${it.message})" })}")
                        val listsCheck = runCatching { soapClient.getListOfChannelLists(host, clientId, forceRefresh = true) }
                        report.appendLine("  GetListOfChannelLists: ${listsCheck.fold({ r -> "OK (${r.lists.size} Listen: ${r.lists.joinToString { l -> "${l.name}[${l.effectiveViewId}]" }})" }, { "FEHLER (${it.message})" })}")
                        val timerCheck = runCatching { soapClient.getTimerList(host, clientId, forceRefresh = true) }
                        report.appendLine("  GetTimerList: ${timerCheck.fold({ "OK (${it.items.size} Timer)" }, { "FEHLER (${it.message})" })}")
                    } else {
                        report.appendLine("  Authentifizierte SOAP-Calls übersprungen (nicht gekoppelt).")
                    }
                }
                report.appendLine()

                // 4. DLNA, DMS, REST-API & TV-Apps
                report.appendLine("[4] DLNA / DMS / REST-API / TV-APPS")
                val dlnaDevs = snap.dlnaDevices
                report.appendLine("  Erkannte DLNA-Geräte: ${dlnaDevs.size} (Server=${dlnaDevs.count { it.isMediaServer }}, Renderer=${dlnaDevs.count { it.isMediaRenderer }})")
                dlnaDevs.forEach { d ->
                    report.appendLine("    - ${d.friendlyName} (${d.ip}, DMS=${d.isMediaServer}, DMR=${d.isMediaRenderer}, MB180=${d.isMb180})")
                }
                val activeDlna = snap.activeTvDlnaPlayback ?: snap.dlnaRendererState?.takeIf { it.isActivePlayback }
                report.appendLine("  Aktive TV-DLNA-Wiedergabe: ${activeDlna?.let { "${it.transportState} · ${it.currentTrackTitle ?: "—"} (${it.relTime}/${it.trackDuration})" } ?: "keine"}")
                report.appendLine("  Wiedergabe-Cache: ${snap.recentDlnaPlaybacks.size} DLNA · ${snap.recentYouTubePlaybacks.size} YouTube")
                report.appendLine("  Lokaler Handy-DMS: ${snap.localMediaServerName} | URL=${snap.localMediaServerUrl ?: "inaktiv"} | Freigaben=${snap.localSharedMedia.size}")
                report.appendLine("  REST-API Webserver: enabled=${snap.settings.restApiEnabled} | Port=${snap.settings.restApiPort} | URL=${snap.restApiServerUrl ?: "inaktiv"} | Token=${if (snap.settings.restApiToken.isNotBlank()) "gesetzt" else "keiner"}")
                val dialApps = snap.tvApps.filter { it.dialInstalled }
                report.appendLine("  DIAL-Apps erkannt: ${dialApps.size} (${dialApps.joinToString { "${it.name}${if (it.dialRunning) "[AKTIV]" else ""}" }})")
                report.appendLine("  Eigene Web-Apps: ${snap.settings.customWebApps.size}")
                report.appendLine()

                // 5. EPG & Lokale Speicher
                report.appendLine("[5] EPG, LOGOS & SENDERTABELLEN-BACKUPS")
                report.appendLine("  EPG-Quelle: ${snap.settings.epgSource.id} (${snap.settings.epgSource.regionGroup})")
                report.appendLine("  EPG-Limits: max ${snap.settings.epgCacheMaxChannels} Sender · ${snap.settings.epgCacheMaxMb} MB · ${snap.settings.epgCacheHours} h")
                report.appendLine("  EPG-Disk-Cache: ${snap.epgCacheSizeBytes / 1024} KB | Gecachte EPG-Senderlogos: ${snap.epgStationLogos.size}")
                report.appendLine("  Eigene Senderlogos: ${snap.customChannelLogos.size} | Eigene Gerätebilder: ${snap.customDeviceImages.size}")
                report.appendLine("  Lokale Sendertabellen-Backups: ${snap.channelBackups.size}")
                report.appendLine()

                // 6. Letzte SOAP-Aufrufe
                val recentLogs = soapClient.diagnosticLogs.value.takeLast(15)
                report.appendLine("[6] LETZTE ${recentLogs.size} SOAP-ANFRAGEN")
                recentLogs.forEach { log ->
                    report.appendLine("  - #${log.fcid} ${log.action} | HTTP ${log.responseHttpCode ?: "ERR"} | ${log.durationMs}ms | ${log.errorMessage ?: "OK"}")
                }
                report.appendLine()

                // 7. Gesammelte Exceptions & Stacktraces (inkl. letzter Abstürze)
                val traces = de.loewe.remote.data.diagnostics.LoeweDiagnosticCrashCollector.getRecentTraces(ctx)
                report.appendLine("[7] EXCEPTIONS & STACKTRACES (${traces.size} Einträge)")
                if (traces.isEmpty()) {
                    report.appendLine("  Keine gespeicherten Ausnahmen oder Abstürze.")
                } else {
                    traces.takeLast(10).forEach { trace ->
                        report.appendLine("  $trace")
                    }
                }
                report.appendLine()

                // 8. Cover-Match Diagnose-Trace (DLNA / Radio / DR+)
                val coverTraceCount = de.loewe.remote.ui.components.LoeweMediaCoverDiagnostics.entries.size
                report.appendLine("[8] COVER-MATCH DIAGNOSE-TRACE ($coverTraceCount Einträge)")
                report.appendLine(de.loewe.remote.ui.components.LoeweMediaCoverDiagnostics.formatForReport(15))

                val finalReport = report.toString()
                _uiState.update {
                    it.copy(
                        fullStackDiagnosticReport = finalReport,
                        infoBanner = "✓ Full-Stack-Diagnose abgeschlossen (${finalReport.lines().size} Zeilen, ${traces.size} Stacktraces) – bereit für E-Mail-Versand.",
                        error = null,
                    )
                }
            } finally {
                _uiState.update { it.copy(isRunningFullStackDiagnostics = false) }
            }
        }
    }

    fun clearDiagnosticLogs() {
        soapClient.clearDiagnosticLogs()
    }

    // -------------------------------------------------------------------------
    // Discovery, Pairing & Ersttest-Suite
    // -------------------------------------------------------------------------

    fun probeDevice(forceRefresh: Boolean = true) {
        val host = requireHost("GetDeviceData") ?: return
        val clientId = _uiState.value.settings.effectiveClientId
        launchGuarded("GetDeviceData") {
            val rawData = soapClient.getDeviceData(
                host = host,
                clientId = clientId,
                forceRefresh = forceRefresh,
            )
            val data = enrichDeviceDataWithUpnp(host, rawData)
            if (data.chassis.isNotBlank() || data.macAddress.isNotBlank() || !data.macAddressWlan.isNullOrBlank() || !data.modelName.isNullOrBlank() || !data.articleNumber.isNullOrBlank() || !data.serialNumber.isNullOrBlank()) {
                val detectedConn = de.loewe.remote.data.network.LoeweNetworkConnectionDetector.detectConnectionType(
                    macAddressLan = data.macAddress,
                    macAddressWlan = data.macAddressWlan,
                    activeIp = host,
                )
                preferencesStore.saveLastDeviceMetadata(
                    chassis = data.chassis,
                    macAddress = data.macAddress.ifBlank { data.macAddressWlan.orEmpty() },
                    swVersion = data.swVersion,
                    modelName = data.resolvedModelName,
                    articleNumber = data.articleNumber.orEmpty(),
                    serialNumber = data.serialNumber.orEmpty(),
                    macAddressWlan = data.macAddressWlan.orEmpty(),
                    networkConnectionType = detectedConn.wireValue,
                )
            }
            _uiState.update {
                it.copy(
                    deviceData = data,
                    consecutiveTimeouts = 0,
                    error = null,
                )
            }
        }
    }

    fun requestPairing(overrideHost: String? = null) {
        val host = overrideHost?.trim()?.takeIf { it.isNotBlank() } ?: requireHost("RequestAccess") ?: return
        pendingPairingJob?.cancel()
        launchGuarded("RequestAccess") {
            val deviceUuid = preferencesStore.ensureDeviceUuid()
            val settings = runCatching { preferencesStore.settingsFlow.first() }.getOrNull()
                ?: _uiState.value.settings
            // Falls bereits auf Pending, mit derselben ClientId nachfragen statt immer neue Slots anzulegen
            val existingForCall = if (_uiState.value.pairingStatus == AccessStatus.PENDING) {
                settings.effectiveClientId
            } else {
                null
            }
            val result = soapClient.requestAccess(
                host = host,
                deviceUuid = deviceUuid,
                deviceName = settings.deviceName,
                existingClientId = existingForCall,
            )
            if (result.clientId.isNotBlank()) {
                preferencesStore.saveClientId(result.clientId)
            }
            val pairingError = when (result.accessStatus) {
                AccessStatus.DENIED -> LoeweUiError(
                    kind = LoeweErrorKind.PAIRING_REQUIRED,
                    message = "Zugriff vom Loewe TV abgelehnt (Denied).",
                    hint = "Bitte Pairing am TV erneut zulassen.",
                    actionName = "RequestAccess",
                )

                AccessStatus.FULL -> LoeweUiError(
                    kind = LoeweErrorKind.PAIRING_REQUIRED,
                    message = "Maximale Anzahl gekoppelter Clients erreicht (Full).",
                    hint = "Alte Mobilgeräte im TV-Menü (Netzwerk / Mobile Apps) entfernen.",
                    actionName = "RequestAccess",
                )

                else -> null
            }
            _uiState.update {
                it.copy(
                    pairingStatus = result.accessStatus,
                    infoBanner = if (result.accessStatus == AccessStatus.PENDING) {
                        "Warte auf Bestätigung am Loewe TV (Status wird automatisch geprüft)…"
                    } else if (result.accessStatus == AccessStatus.ACCEPTED) {
                        "Verbindung mit dem Loewe TV bestätigt (Accepted)."
                    } else {
                        it.infoBanner
                    },
                    consecutiveTimeouts = 0,
                    error = pairingError,
                )
            }

            if (result.accessStatus == AccessStatus.ACCEPTED && result.clientId.isNotBlank()) {
                completeAcceptedPairing(host = host, acceptedClientId = result.clientId)
            } else if (result.accessStatus == AccessStatus.PENDING && result.clientId.isNotBlank()) {
                // SL420 liefert beim 1. RequestAccess fast immer kurz "Pending" – automatisch nachfragen!
                startPendingPairingPoll(
                    host = host,
                    deviceUuid = deviceUuid,
                    deviceName = settings.deviceName,
                    pendingClientId = result.clientId,
                )
            }
        }
    }

    private fun startPendingPairingPoll(
        host: String,
        deviceUuid: String,
        deviceName: String,
        pendingClientId: String,
    ) {
        pendingPairingJob?.cancel()
        pendingPairingJob = viewModelScope.launch {
            var currentCid = pendingClientId
            repeat(30) {
                delay(1_200L)
                val poll = runCatching {
                    soapClient.requestAccess(
                        host = host,
                        deviceUuid = deviceUuid,
                        deviceName = deviceName,
                        existingClientId = currentCid,
                    )
                }.getOrNull() ?: return@repeat
                if (poll.clientId.isNotBlank()) {
                    currentCid = poll.clientId
                    preferencesStore.saveClientId(currentCid)
                }
                if (poll.accessStatus == AccessStatus.ACCEPTED) {
                    _uiState.update {
                        it.copy(
                            pairingStatus = AccessStatus.ACCEPTED,
                            infoBanner = "Loewe TV hat die Verbindung bestätigt (Accepted).",
                            error = null,
                        )
                    }
                    completeAcceptedPairing(host = host, acceptedClientId = currentCid)
                    return@launch
                } else if (poll.accessStatus == AccessStatus.DENIED || poll.accessStatus == AccessStatus.FULL) {
                    _uiState.update {
                        it.copy(
                            pairingStatus = poll.accessStatus,
                            error = LoeweUiError(
                                kind = LoeweErrorKind.PAIRING_REQUIRED,
                                message = "TV-Kopplung beendet: ${poll.accessStatus.name}",
                                actionName = "RequestAccess",
                            ),
                        )
                    }
                    return@launch
                }
            }
        }
    }

    fun resetPairing() {
        stopStatusPolling()
        pendingPairingJob?.cancel()
        liveEpgCacheByChannelKey.clear()
        soapClient.clearCache()
        viewModelScope.launch {
            preferencesStore.clearPairing()
            _uiState.update {
                it.copy(
                    pairingStatus = null,
                    currentStatus = null,
                    volumes = null,
                    channelLists = emptyList(),
                    selectedChannelListView = "",
                    channels = PagedSectionState(),
                    drPlusArchive = PagedSectionState(),
                    drPlusStorageInfo = null,
                    timers = PagedSectionState(),
                    error = null,
                )
            }
        }
    }

    fun runQuickDiagnostics() {
        val host = requireHost("Schnelltest") ?: return
        if (_uiState.value.isRunningQuickTests) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRunningQuickTests = true,
                    quickTestResults = emptyList(),
                    error = null,
                )
            }
            try {
                val results = mutableListOf<QuickTestEntry>()

                suspend fun runStep(
                    id: String,
                    title: String,
                    block: suspend () -> String,
                ) {
                    val runningIndex = results.size
                    results.add(QuickTestEntry(id, title, QuickTestStatus.RUNNING, "Läuft..."))
                    _uiState.update { it.copy(quickTestResults = results.toList()) }
                    val started = System.currentTimeMillis()
                    try {
                        val summary = block()
                        val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
                        results[runningIndex] = QuickTestEntry(
                            id = id,
                            title = title,
                            status = QuickTestStatus.PASSED,
                            detail = summary,
                            durationMs = elapsed,
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
                        results[runningIndex] = QuickTestEntry(
                            id = id,
                            title = title,
                            status = QuickTestStatus.FAILED,
                            detail = e.message ?: e::class.java.simpleName,
                            durationMs = elapsed,
                        )
                    }
                    _uiState.update { it.copy(quickTestResults = results.toList()) }
                }

                val currentClientId = _uiState.value.settings.effectiveClientId

                runStep("device_data", "GetDeviceData & UPnP Modell-Info") {
                    val rawData = soapClient.getDeviceData(host = host, clientId = currentClientId, forceRefresh = true)
                    val data = enrichDeviceDataWithUpnp(host, rawData)
                    if (data.chassis.isNotBlank() || data.macAddress.isNotBlank() || !data.modelName.isNullOrBlank() || !data.articleNumber.isNullOrBlank() || !data.serialNumber.isNullOrBlank()) {
                        preferencesStore.saveLastDeviceMetadata(
                            chassis = data.chassis,
                            macAddress = data.macAddress,
                            swVersion = data.swVersion,
                            modelName = data.resolvedModelName,
                            articleNumber = data.articleNumber.orEmpty(),
                            serialNumber = data.serialNumber.orEmpty(),
                        )
                    }
                    _uiState.update { it.copy(deviceData = data, consecutiveTimeouts = 0) }
                    "Modell=${data.resolvedModelName} · Art.=${data.articleNumber ?: "—"} · SN=${data.serialNumber ?: "—"}"
                }

                if (currentClientId.isNullOrBlank()) {
                    results.add(
                        QuickTestEntry(
                            id = "pairing_hint",
                            title = "Status / Lautstärke / Listen",
                            status = QuickTestStatus.SKIPPED,
                            detail = "Bitte zuerst über RequestAccess koppeln (ClientId fehlt).",
                        ),
                    )
                    _uiState.update { it.copy(quickTestResults = results.toList()) }
                    return@launch
                }

                runStep("current_status", "GetCurrentStatus / Playback") {
                    val status = soapClient.getCurrentStatus(host = host, clientId = currentClientId)
                    _uiState.update { it.copy(currentStatus = status, consecutiveTimeouts = 0) }
                    "Power=${status.power.ifBlank { if (status.isPoweredOn) "ON" else "STANDBY" }} · Sender=${status.serviceName ?: status.locator ?: "—"}"
                }

                runStep("volumes", "GetVolumes") {
                    val volumes = soapClient.getVolumes(host = host, clientId = currentClientId)
                    _uiState.update { it.copy(volumes = volumes) }
                    "Master=${volumes.masterVolume?.toString() ?: "—"} · Mute=${volumes.isMuted?.toString() ?: "—"}"
                }

                runStep("channels", "GetListOfChannelLists & GetChannelList") {
                    val lists = runCatching {
                        soapClient.getListOfChannelLists(host, currentClientId, forceRefresh = true)
                    }.getOrNull()?.lists.orEmpty()
                    val preferredView = lists.firstOrNull { it.view.startsWith("favlist", ignoreCase = true) }?.effectiveViewId
                        ?: lists.firstOrNull { !it.view.startsWith("avlist", ignoreCase = true) }?.effectiveViewId
                        ?: lists.firstOrNull()?.effectiveViewId.orEmpty()
                    val ch = soapClient.getChannelList(
                        host = host,
                        clientId = currentClientId,
                        channelListView = preferredView,
                        startIndex = 0,
                        maxItems = 10,
                        forceRefresh = true,
                    )
                    _uiState.update { state ->
                        state.copy(
                            channelLists = lists,
                            selectedChannelListView = ch.channelListView,
                            channels = PagedSectionState(
                                items = ch.items,
                                totalResults = ch.totalResults,
                                sequenceNumber = ch.sequenceNumber,
                                hash = ch.hash,
                                fromCache = false,
                            ),
                        )
                    }
                    "${lists.size} Listen · ${ch.items.size} Sender geladen (Gesamt: ${ch.totalResults?.toString() ?: "?"})"
                }

                runStep("timers", "GetTimerList (Top 5)") {
                    val tm = soapClient.getTimerList(
                        host = host,
                        clientId = currentClientId,
                        startIndex = 0,
                        maxItems = 5,
                        forceRefresh = true,
                    )
                    _uiState.update { state ->
                        state.copy(
                            timers = PagedSectionState(
                                items = tm.items,
                                totalResults = tm.totalResults,
                                sequenceNumber = tm.sequenceNumber,
                                hash = tm.hash,
                                fromCache = false,
                            ),
                        )
                    }
                    "${tm.items.size} Timer geladen"
                }

                runStep("drplus", "GetDRPlusArchive (Top 5)") {
                    val dr = soapClient.getDRPlusArchive(
                        host = host,
                        clientId = currentClientId,
                        startIndex = 0,
                        maxItems = 5,
                        forceRefresh = true,
                    )
                    _uiState.update { state ->
                        state.copy(
                            drPlusArchive = PagedSectionState(
                                items = dr.items,
                                totalResults = dr.totalResults,
                                sequenceNumber = dr.sequenceNumber,
                                hash = dr.hash,
                                fromCache = false,
                            ),
                        )
                    }
                    "${dr.items.size} Aufnahmen geladen"
                }
            } finally {
                _uiState.update { it.copy(isRunningQuickTests = false) }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Status, Polling & Fernbedienung
    // -------------------------------------------------------------------------

    fun refreshStatus() {
        val (host, clientId) = requirePairedCredentials("GetCurrentStatus") ?: return
        val activeId = currentProfileStorageKey(_uiState.value.settings)
        clearReachabilityBackoff(activeId)
        launchGuarded("GetCurrentStatus", showGlobalBusy = false) {
            fetchStatusInternal(host, clientId)
            recordTvReachable(activeId)
        }
    }

    fun startStatusPolling(intervalMs: Long = DEFAULT_POLL_INTERVAL_MS) {
        val safeIntervalMs = intervalMs.coerceAtLeast(MIN_POLL_INTERVAL_MS)
        if (pollingJob?.isActive == true) return
        _uiState.update { it.copy(isPollingActive = true) }

        // Falls der automatische 5-Sek.-Header-Monitor bereits im gleichen Intervall läuft,
        // kein doppeltes Parallel-Polling starten, sondern nur sofort einmal aktualisieren.
        if (headerStatusMonitorJob?.isActive == true && safeIntervalMs >= DEFAULT_POLL_INTERVAL_MS) {
            pollingJob = viewModelScope.launch {
                val state = _uiState.value
                val host = state.settings.effectiveTvIp.trim()
                val clientId = state.settings.effectiveClientId
                if (host.isNotBlank() && !clientId.isNullOrBlank()) {
                    runCatching { fetchStatusInternal(host, clientId) }
                }
            }
            return
        }

        pollingJob = viewModelScope.launch {
            try {
                while (isActive) {
                    val state = _uiState.value
                    val host = state.settings.effectiveTvIp.trim()
                    val clientId = state.settings.effectiveClientId
                    if (host.isNotBlank() && !clientId.isNullOrBlank()) {
                        try {
                            fetchStatusInternal(host, clientId)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            handleError("GetCurrentStatus", e)
                        }
                    }
                    val backoffMultiplier = (_uiState.value.consecutiveTimeouts + 1).coerceAtMost(MAX_POLL_BACKOFF_FACTOR)
                    if (_uiState.value.consecutiveTimeouts >= 3) {
                        val activeId = currentProfileStorageKey(_uiState.value.settings)
                        recordTvUnreachable(activeId, isActiveTv = true)
                        break
                    }
                    delay(safeIntervalMs * backoffMultiplier)
                }
            } finally {
                _uiState.update { it.copy(isPollingActive = false) }
            }
        }
    }

    fun stopStatusPolling() {
        pollingJob?.cancel()
        pollingJob = null
        _uiState.update { it.copy(isPollingActive = false) }
    }

    fun sendRCKeyTap(keyCode: Int, alphabet: String = soapClient.config.defaultRcAlphabet) {
        val (host, clientId) = requirePairedCredentials("InjectRCKey") ?: return
        val isMuteKey = keyCode == LoeweRCKeys.MUTE
        val isVolKey = keyCode == LoeweRCKeys.VOLUME_UP || keyCode == LoeweRCKeys.VOLUME_DOWN
        val prevMuted = (_uiState.value.currentStatus?.isMuted ?: _uiState.value.volumes?.isMuted) == true
        val prevVolume = _uiState.value.currentStatus?.volume ?: _uiState.value.volumes?.masterVolume
        val optimisticMuted: Boolean? = when {
            isMuteKey -> !prevMuted
            isVolKey -> false
            else -> null
        }

        if (keyCode == LoeweRCKeys.PIP) {
            if (_uiState.value.isPipBlockedByDlna) {
                _uiState.update {
                    it.copy(
                        infoBanner = "PIP ist während einer laufenden DLNA-Wiedergabe vom TV gesperrt. Bitte zuerst DLNA beenden.",
                    )
                }
                return
            }
            val activePip = _uiState.value.activePipChannelKey
            if (!activePip.isNullOrBlank()) {
                lastClosedPipKey = activePip
                _uiState.update { it.copy(pipStatus = null) }
            } else {
                lastClosedPipKey = null
            }
        }
        if (optimisticMuted != null) {
            _uiState.update { cur ->
                cur.copy(
                    currentStatus = cur.currentStatus?.copy(isMuted = optimisticMuted),
                    volumes = (cur.volumes ?: VolumesResult(masterVolume = prevVolume)).copy(isMuted = optimisticMuted),
                )
            }
        }

        launchGuarded("InjectRCKey", showGlobalBusy = false) {
            val result = soapClient.sendRCKeyTap(
                host = host,
                clientId = clientId,
                keyCode = keyCode,
                alphabet = alphabet,
            )
            _uiState.update {
                it.copy(
                    consecutiveTimeouts = 0,
                    lastKeyInjectionMessage = "Taste $keyCode ($alphabet) gesendet (fcid=${result.fcid})",
                    error = null,
                )
            }
            if (isMuteKey || isVolKey) {
                verifyVolumeAndMuteAgainstTv(
                    host = host,
                    clientId = clientId,
                    previousVolume = prevVolume,
                    expectedUnmuted = optimisticMuted == false,
                    wasMuteToggle = isMuteKey,
                )
            } else if (autoPreloadOnStartup && keyCode in STATUS_CHANGING_RC_KEYS) {
                scheduleQuickStatusRefresh()
            }
        }
    }

    /**
     * Prüft nach Mute/Demute oder Lautstärke-Tasten die reale TV-Lautstärke und den Mute-Status
     * direkt gegen den Fernseher (`GetVolume` + `GetMute`, bei Bedarf inkl. `SetMute(false)`-Abgleich),
     * damit die gelbe Mute-Markierung beim Demuten sofort zuverlässig verschwindet.
     */
    private fun verifyVolumeAndMuteAgainstTv(
        host: String,
        clientId: String,
        previousVolume: Int?,
        expectedUnmuted: Boolean,
        wasMuteToggle: Boolean,
    ) {
        postKeyStatusRefreshJob?.cancel()
        postKeyStatusRefreshJob = viewModelScope.launch {
            suspend fun syncOnce(allowSetMuteFallback: Boolean): Boolean {
                val volumes = runCatching { soapClient.getVolumes(host = host, clientId = clientId) }.getOrNull()
                    ?: return false
                var resolvedMute = volumes.isMuted
                val liveVol = volumes.masterVolume

                // Falls der Nutzer ausdrücklich entstummt hat (Demute oder Vol+/Vol-),
                // manche SL420-Firmwares GetMute aber noch auf 1 halten: per SetMute(0) sauber abgleichen!
                if (allowSetMuteFallback && expectedUnmuted && resolvedMute == true) {
                    val volChanged = previousVolume != null && liveVol != null && liveVol != previousVolume && liveVol > 0
                    if (wasMuteToggle || volChanged) {
                        runCatching { soapClient.setMute(host = host, clientId = clientId, muted = false) }
                        delay(200L)
                        val recheck = runCatching { soapClient.getVolumes(host = host, clientId = clientId) }.getOrNull()
                        if (recheck != null) {
                            resolvedMute = recheck.isMuted ?: false
                        }
                    }
                }

                // Plausibilitätsprüfung gegen TV-Lautstärke: wenn Lautstärke aktiv verändert wurde (>0)
                // und TV keinen eindeutigen Mute meldet -> nicht stummgeschaltet.
                val effectiveMuted = when {
                    resolvedMute != null -> resolvedMute
                    expectedUnmuted && (liveVol ?: 0) > 0 -> false
                    else -> _uiState.value.currentStatus?.isMuted
                }

                _uiState.update { cur ->
                    val mergedVolumes = volumes.copy(
                        masterVolume = liveVol ?: cur.volumes?.masterVolume,
                        isMuted = effectiveMuted,
                    )
                    cur.copy(
                        volumes = mergedVolumes,
                        currentStatus = cur.currentStatus?.copy(
                            volume = liveVol ?: cur.currentStatus.volume,
                            isMuted = effectiveMuted,
                        ),
                    )
                }
                return true
            }

            delay(380L)
            syncOnce(allowSetMuteFallback = true)
            delay(900L)
            syncOnce(allowSetMuteFallback = false)
        }
    }

    private fun scheduleQuickStatusRefresh(delayMs: Long = 1_400L) {
        postKeyStatusRefreshJob?.cancel()
        postKeyStatusRefreshJob = viewModelScope.launch {
            delay(delayMs)
            refreshHeaderStatusSilently()
            syncRunningTvAppsSilently(force = true)
        }
    }

    /**
     * Hält das Status-Symbol oben rechts fortlaufend aktuell (alle 5 Sekunden):
     * unterscheidet automatisch zwischen Nicht erreichbar (kein Ping), Standby (Ping OK, kein SOAP-Status),
     * DLNA-Bereitschaft (WOL/MB180/Port 1543/1545), TV-Betrieb (aktueller Sender), Radio und beiden DR+-Modi.
     * Aktualisiert zusätzlich alle ~20 Sekunden auch die Statusfelder der übrigen gespeicherten TVs
     * und prüft alle ~10 Sekunden laufende DIAL-/YouTube-Apps auf Beendigung am TV.
     */
    private fun startAutomaticHeaderStatusMonitor() {
        if (headerStatusMonitorJob?.isActive == true) return
        headerStatusMonitorJob = viewModelScope.launch {
            delay(1_200L)
            var tick = 0
            while (isActive) {
                refreshHeaderStatusSilently()
                if (tick % 2 == 0) {
                    syncRunningTvAppsSilently()
                    refreshActiveTvDlnaPlaybackSilently()
                }
                if (tick % 4 == 0) {
                    refreshOtherTvProfilesReachabilitySilently()
                }
                tick++
                delay(DEFAULT_POLL_INTERVAL_MS)
            }
        }
    }

    /**
     * Wird beim Zurückkehren in den Vordergrund (`ON_RESUME`) aufgerufen, damit Status-Symbol,
     * TV-Übersicht und DLNA-Quellen ohne Wartezeit sofort aktuell sind.
     */
    fun onAppResumed() {
        // Bei Rückkehr in die App (z. B. nach WLAN-Wechsel) Backoff zurücksetzen, damit erreichbare TVs sofort erkannt werden
        clearReachabilityBackoff()
        if (autoPreloadOnStartup) {
            startAutomaticHeaderStatusMonitor()
        }
        viewModelScope.launch {
            refreshHeaderStatusSilently(force = true)
            syncRunningTvAppsSilently(force = true)
            refreshActiveTvDlnaPlaybackSilently()
            refreshOtherTvProfilesReachabilitySilently(force = true)
        }
        viewModelScope.launch {
            runCatching {
                discoverDlnaDevicesInternal(silent = true, preserveBreadcrumb = true)
            }
        }
        // Falls bereits ein DLNA-Zielgerät aktiv ist, auch dessen Wiedergabestatus im Hintergrund mitziehen
        if (_uiState.value.selectedDlnaRenderer != null) {
            refreshDlnaRendererState()
        }
    }

    /**
     * Pausiert das 5-Sekunden-Status-Polling, sobald die App in den Hintergrund wechselt (`ON_STOP`),
     * um Akku & WLAN-Last zu sparen (der aktive DMS-Foreground-Service läuft unabhängig weiter).
     */
    fun onAppBackgrounded() {
        headerStatusMonitorJob?.cancel()
        headerStatusMonitorJob = null
        pollingJob?.cancel()
        pollingJob = null
        _uiState.update { it.copy(isPollingActive = false) }
    }

    /**
     * Prüft asynchron über den TV-AVTransport-Endpunkt (Port 1545), ob der aktive TV
     * aktuell einen DLNA-Inhalt (z. B. von „SchwarzesLoch“ oder Smartphone-DMS) wiedergibt,
     * ohne das SOAP-Status-Polling zu blockieren.
     */
    private suspend fun refreshActiveTvDlnaPlaybackSilently() {
        val state = _uiState.value
        val host = state.settings.effectiveTvIp.trim()
        if (host.isBlank()) return
        val activeId = currentProfileStorageKey(state.settings)
        val reach = state.reachabilityFor(activeId)
        if (reach?.state == TvReachabilityState.UNREACHABLE || reach?.state == TvReachabilityState.WAKING) {
            if (state.activeTvDlnaPlayback != null) {
                _uiState.update { it.copy(activeTvDlnaPlayback = null) }
            }
            return
        }
        if (state.currentStatus?.isStandby == true || state.currentStatus?.isDrPlusPlaybackActive == true) {
            if (state.activeTvDlnaPlayback != null) {
                _uiState.update { it.copy(activeTvDlnaPlayback = null) }
            }
            return
        }
        val port1545Open = isAnyTcpPortOpen(host, listOf(1545), timeoutMs = 450)
        if (!port1545Open) {
            if (state.activeTvDlnaPlayback != null) {
                _uiState.update { it.copy(activeTvDlnaPlayback = null) }
            }
            return
        }
        val playback = runCatching { dlnaClient.fetchTvActiveDlnaPlayback(host) }.getOrNull()
        if (_uiState.value.settings.effectiveTvIp.trim() == host) {
            val curState = _uiState.value
            if (playback != null && playback.isActivePlayback) {
                // Live-Lautstärke & Stummschaltung direkt vom SOAP-Status synchronisieren
                val syncedVolume = curState.currentStatus?.volume
                    ?: curState.volumes?.masterVolume
                    ?: curState.dlnaRendererState?.volume
                    ?: playback.volume
                val syncedMuted = curState.currentStatus?.isMuted
                    ?: curState.volumes?.isMuted
                    ?: curState.dlnaRendererState?.muted
                    ?: playback.muted
                val syncedPlayback = playback.copy(
                    volume = syncedVolume,
                    muted = syncedMuted,
                )

                // Nach App-Neustart ggf. aktiven TV-DMR automatisch auswählen (auch ohne vorherigen SSDP-Scan)
                val targetRenderer = curState.selectedDlnaRenderer
                    ?: curState.dlnaDevices.firstOrNull {
                        it.isMediaRenderer && it.ip.equals(host, ignoreCase = true)
                    }
                    ?: DlnaDevice(
                        udn = "uuid:loewe-dmr-$host",
                        ip = host,
                        friendlyName = curState.effectiveDeviceInfo.modelName.ifBlank { "Loewe TV ($host)" },
                        manufacturer = "Loewe",
                        modelName = curState.effectiveDeviceInfo.modelName,
                        chassisHint = curState.effectiveDeviceInfo.chassis,
                        avTransportControlUrl = "http://$host:1545/happy/MediaRenderer_AVTransport/control",
                        renderingControlUrl = "http://$host:1545/happy/MediaRenderer_RenderingControl/control",
                        hasSoapPort905 = true,
                    )

                // Laufende DLNA-Wiedergabe auch nach Neustart automatisch in den 5er-Cache & Zeitstempel übernehmen
                val trackUri = syncedPlayback.currentTrackUri?.trim().orEmpty()
                val posSec = parseHmsToSeconds(syncedPlayback.relTime)
                val durSec = parseHmsToSeconds(syncedPlayback.trackDuration)
                var updatedHistory = curState.recentDlnaPlaybacks
                if (trackUri.startsWith("http://", ignoreCase = true) || trackUri.startsWith("https://", ignoreCase = true)) {
                    val alreadyCached = updatedHistory.any { it.url == trackUri }
                    val cleanTitle = syncedPlayback.currentTrackTitle
                        ?.takeIf { it.isNotBlank() }
                        ?: trackUri.substringAfterLast('/').substringBefore('?').ifBlank { "DLNA-Stream" }
                    val isAudioHint = trackUri.endsWith(".mp3", ignoreCase = true) ||
                        trackUri.endsWith(".flac", ignoreCase = true) ||
                        trackUri.endsWith(".wav", ignoreCase = true) ||
                        trackUri.endsWith(".aac", ignoreCase = true) ||
                        trackUri.endsWith(".m4a", ignoreCase = true) ||
                        trackUri.endsWith(".ogg", ignoreCase = true)
                    updatedHistory = if (!alreadyCached) {
                        playbackHistoryStore?.recordDlna(
                            RecentDlnaPlayback(
                                url = trackUri,
                                title = cleanTitle,
                                mimeType = if (isAudioHint) "audio/mpeg" else "video/mp4",
                                sourceName = curState.selectedDlnaServer?.friendlyName ?: "TV-DLNA",
                                positionSeconds = posSec,
                                durationSeconds = durSec,
                                isAudio = isAudioHint,
                            ),
                        )?.recentDlna ?: updatedHistory
                    } else if (posSec > 0 || durSec > 0) {
                        playbackHistoryStore?.updateDlnaPosition(trackUri, posSec, durSec)?.recentDlna
                            ?: updatedHistory
                    } else {
                        updatedHistory
                    }
                }

                _uiState.update { st ->
                    val shouldSyncRendererState = st.selectedDlnaRenderer == null ||
                        st.selectedDlnaRenderer.ip.equals(host, ignoreCase = true)
                    st.copy(
                        activeTvDlnaPlayback = syncedPlayback,
                        selectedDlnaRenderer = st.selectedDlnaRenderer ?: targetRenderer,
                        dlnaRendererState = if (shouldSyncRendererState) syncedPlayback else st.dlnaRendererState,
                        activeDlnaCastUrl = if (trackUri.startsWith("http", ignoreCase = true)) trackUri else st.activeDlnaCastUrl,
                        recentDlnaPlaybacks = updatedHistory,
                    )
                }
            } else {
                _uiState.update { it.copy(activeTvDlnaPlayback = playback) }
            }
        }
    }

    /** Ermittelt die DR+-Festplattenbelegung im Hintergrund über Port 1543 (UPnP DMS). */
    fun refreshDrPlusStorageSilently(hostOverride: String? = null) {
        val host = (hostOverride ?: _uiState.value.settings.effectiveTvIp).trim()
        if (host.isBlank()) return
        if (_uiState.value.effectiveDeviceInfo.chassis.equals("MB180", ignoreCase = true)) return
        viewModelScope.launch {
            val info = runCatching { dlnaClient.fetchTvDrPlusStorageInfo(host = host) }.getOrNull()
            if (info != null && _uiState.value.settings.effectiveTvIp.trim() == host) {
                _uiState.update { it.copy(drPlusStorageInfo = info) }
            }
        }
    }

    private suspend fun refreshOtherTvProfilesReachabilitySilently(force: Boolean = false) {
        val state = _uiState.value
        val activeId = currentProfileStorageKey(state.settings)
        val others = state.settings.tvProfiles.filter { it.id != activeId && it.ip.isNotBlank() }
        for (tv in others) {
            val existing = _uiState.value.reachabilityFor(tv.id)
            if (existing?.state == TvReachabilityState.WAKING) continue
            if (!force && !isProbeAllowedNow(tv.id)) continue

            val probe = runCatching {
                if (tv.isMb180) {
                    probeLanPingAndDlnaState(
                        host = tv.ip,
                        isMb180 = true,
                        wasWolDlnaReady = existing?.isDlnaStandbyReady == true,
                    ).reachability
                } else {
                    // Schneller, lautloser TCP-Check auf Port 905 vor jedem SOAP-Call:
                    // verhindert Diagnose-Log-Spam durch unerreichbare TVs (z. B. anderes Netzwerk / stromlos).
                    val soapPortOpen = isAnyTcpPortOpen(tv.ip, listOf(905), timeoutMs = 450)
                    if (soapPortOpen) {
                        probeTvReachabilityOnce(host = tv.ip, clientId = tv.clientId)
                            ?: probeLanPingAndDlnaState(
                                host = tv.ip,
                                isMb180 = false,
                                wasWolDlnaReady = existing?.isDlnaStandbyReady == true,
                            ).reachability
                    } else {
                        probeLanPingAndDlnaState(
                            host = tv.ip,
                            isMb180 = false,
                            wasWolDlnaReady = existing?.isDlnaStandbyReady == true,
                        ).reachability
                    }
                }
            }.getOrNull()
            if (probe != null) {
                if (probe.state == TvReachabilityState.UNREACHABLE) {
                    recordTvUnreachable(tv.id, isActiveTv = false)
                } else {
                    recordTvReachable(tv.id)
                }
                updateTvReachability(tvId = tv.id, info = probe)
            }
        }
    }

    private suspend fun refreshHeaderStatusSilently(force: Boolean = false) {
        val state = _uiState.value
        val host = state.settings.effectiveTvIp.trim()
        if (host.isBlank()) return
        val activeId = currentProfileStorageKey(state.settings)
        val existingReach = state.reachabilityFor(activeId)
        if (existingReach?.state == TvReachabilityState.WAKING) return
        if (!force && activeId.isNotBlank() && !isProbeAllowedNow(activeId)) return

        val isMb180 = state.effectiveDeviceInfo.chassis.equals("MB180", ignoreCase = true)
        val clientId = state.settings.effectiveClientId?.takeIf { it.isNotBlank() }

        // 1. Gekoppelter SOAP-TV: Live-Status nur abrufen, wenn Port 905 nicht bereits als unerreichbar bekannt ist
        //    (bei vorherigem UNREACHABLE/Timeout erst schneller lautloser TCP-Check ohne SOAP-Diagnose-Log-Spam!)
        if (!isMb180 && clientId != null) {
            val needsSilentPortPrecheck = existingReach?.state == TvReachabilityState.UNREACHABLE ||
                state.consecutiveTimeouts >= 1
            val canTrySoap = if (needsSilentPortPrecheck) {
                isAnyTcpPortOpen(host, listOf(905), timeoutMs = 450)
            } else {
                true
            }
            if (canTrySoap) {
                val soapOk = runCatching {
                    fetchStatusInternal(host, clientId)
                    true
                }.getOrDefault(false)
                if (soapOk) {
                    recordTvReachable(activeId)
                    // Falls der TV im SOAP-Standby meldet, prüfen ob DLNA-Standby (Port 1543/1545 oder vorher per WOL) aktiv ist
                    val curSt = _uiState.value.currentStatus
                    if (curSt != null && curSt.isStandby && !curSt.isPoweredOn && !_uiState.value.isDrPlusRecordingActive) {
                        val dlnaOpen = isAnyTcpPortOpen(host, listOf(1543, 1545), timeoutMs = 450)
                        val keepDlnaReady = dlnaOpen || existingReach?.isDlnaStandbyReady == true
                        if (activeId.isNotBlank()) {
                            updateTvReachability(
                                tvId = activeId,
                                info = TvReachabilityInfo(
                                    state = TvReachabilityState.STANDBY,
                                    label = if (keepDlnaReady) "DLNA" else "STANDBY",
                                    detail = if (keepDlnaReady) "DLNA / Netzwerk-Bereitschaft" else "Standby",
                                    updatedAtMs = System.currentTimeMillis(),
                                    isDlnaStandbyReady = keepDlnaReady,
                                ),
                            )
                        }
                    }
                    return
                }
            }
        }

        // 2. Kein SOAP-Status (Standby ohne SOAP, MB180, ungekoppelter TV oder offline): Ping + Port-Probe
        val probe = probeLanPingAndDlnaState(
            host = host,
            isMb180 = isMb180,
            wasWolDlnaReady = existingReach?.isDlnaStandbyReady == true,
        )
        if (probe.reachability.state == TvReachabilityState.UNREACHABLE) {
            recordTvUnreachable(activeId, isActiveTv = true)
        } else {
            recordTvReachable(activeId)
        }
        val now = System.currentTimeMillis()
        val level = evaluateConnectionQuality(
            latencyMs = probe.latencyMs,
            consecutiveTimeouts = if (probe.reachability.state == TvReachabilityState.UNREACHABLE) 2 else 0,
            reachabilityState = probe.reachability.state,
            hasHost = true,
        )
        _uiState.update { cur ->
            val nextReach = if (activeId.isNotBlank()) {
                cur.tvReachabilityById + (activeId to probe.reachability)
            } else {
                cur.tvReachabilityById
            }
            // Veralteten Live-Status leeren, sobald der TV nicht mehr erreichbar oder im reinen Ping-Standby ist
            val clearedStatus = if (probe.reachability.state == TvReachabilityState.UNREACHABLE ||
                probe.reachability.state == TvReachabilityState.STANDBY
            ) {
                null
            } else {
                cur.currentStatus
            }
            val resetRunningApps = probe.reachability.state == TvReachabilityState.UNREACHABLE ||
                probe.reachability.state == TvReachabilityState.STANDBY
            cur.copy(
                currentStatus = clearedStatus,
                activeTvDlnaPlayback = if (resetRunningApps) null else cur.activeTvDlnaPlayback,
                activeYouTubeVideoId = if (resetRunningApps) null else cur.activeYouTubeVideoId,
                tvApps = if (resetRunningApps) {
                    cur.tvApps.map { if (it.dialRunning) it.copy(dialRunning = false) else it }
                } else {
                    cur.tvApps
                },
                tvReachabilityById = nextReach,
                connectionQuality = cur.connectionQuality.copy(
                    level = level,
                    latencyMs = probe.latencyMs ?: cur.connectionQuality.latencyMs,
                    lastCheckedAtMs = now,
                ),
            )
        }
    }

    private data class LanProbeResult(
        val reachability: TvReachabilityInfo,
        val latencyMs: Long?,
    )

    private suspend fun isAnyTcpPortOpen(host: String, ports: List<Int>, timeoutMs: Int = 700): Boolean {
        tcpPortProber?.let { return it(host, ports, timeoutMs) }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ports.any { port ->
                runCatching {
                    java.net.Socket().use { sock ->
                        sock.connect(java.net.InetSocketAddress(host, port), timeoutMs)
                        true
                    }
                }.getOrDefault(false)
            }
        }
    }

    private suspend fun probeLanPingAndDlnaState(
        host: String,
        isMb180: Boolean,
        wasWolDlnaReady: Boolean,
    ): LanProbeResult {
        val startMs = System.currentTimeMillis()
        val now = startMs
        val dlnaOpen = isAnyTcpPortOpen(host, listOf(1543, 1545), timeoutMs = 550)
        if (dlnaOpen) {
            val ms = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            return LanProbeResult(
                reachability = TvReachabilityInfo(
                    state = TvReachabilityState.STANDBY,
                    label = "DLNA",
                    detail = "Ping OK · DLNA-Dienste aktiv",
                    updatedAtMs = now,
                    isDlnaStandbyReady = true,
                ),
                latencyMs = ms,
            )
        }

        val otherPortOpen = isAnyTcpPortOpen(
            host,
            if (isMb180) listOf(80, 23, 111, 2869, 49152) else listOf(905, 80, 23),
            timeoutMs = 600,
        )
        val icmpPingOk = otherPortOpen || (tcpPortProber == null && kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                java.net.InetAddress.getByName(host).isReachable(850)
            }.getOrDefault(false)
        })

        return if (icmpPingOk) {
            val ms = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val isDlna = isMb180 || wasWolDlnaReady
            LanProbeResult(
                reachability = TvReachabilityInfo(
                    state = if (isMb180) TvReachabilityState.ONLINE else TvReachabilityState.STANDBY,
                    label = if (isDlna) "DLNA" else "STANDBY",
                    detail = if (isDlna) "Ping OK · DLNA-Bereitschaft" else "Ping OK · Kein SOAP-Status (Standby)",
                    updatedAtMs = now,
                    isDlnaStandbyReady = isDlna,
                ),
                latencyMs = ms,
            )
        } else {
            LanProbeResult(
                reachability = TvReachabilityInfo(
                    state = TvReachabilityState.UNREACHABLE,
                    label = "NICHT ERREICHBAR",
                    detail = "Kein Ping erfolgreich",
                    updatedAtMs = now,
                    isDlnaStandbyReady = false,
                ),
                latencyMs = null,
            )
        }
    }

    /**
     * Sendet DR+-Recorder- / Player-Tasten (`Play`, `Pause`, `Stop`, `Rewind`, `FastForward`, `Record`)
     * über das dafür verpflichtende Loewe-Alphabet `l2700-hdr` (Remote API Spec 9.4.1.2).
     */
    /**
     * Verarbeitet Hardware-Lautstärketasten des Smartphones (Volume Up / Down),
     * solange die App geöffnet ist und kein lokaler Handy-Stream läuft.
     * Gedrosselt auf 120 ms pro Schritt, damit langes Gedrückthalten sauber regelt.
     */
    fun handleHardwareVolumeKey(isUp: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastHardwareVolumeEventMs < 120L) return
        lastHardwareVolumeEventMs = now

        val state = _uiState.value
        if (state.canControlTv) {
            sendRCKeyTap(if (isUp) LoeweRCKeys.VOLUME_UP else LoeweRCKeys.VOLUME_DOWN)
        } else if (state.selectedDlnaRenderer != null) {
            val currentVol = state.dlnaRendererState?.volume ?: 25
            val step = if (isUp) 3 else -3
            setDlnaRendererVolume((currentVol + step).coerceIn(0, 100))
        }
    }

    fun sendHdrKeyTap(keyCode: Int) {
        sendRCKeyTap(keyCode = keyCode, alphabet = LoeweHdrKeys.ALPHABET)
    }

    /**
     * Startet eine echte DR+-Sofortaufnahme auf dem aktuell eingeschalteten Sender:
     * Sendet `REC` (`l2700-hdr #55`) und bestätigt den SL420-Aufnahme-Dialog anschließend mit `OK` (`l2700 #38`).
     */
    fun triggerInstantRecord() {
        val (host, clientId) = requirePairedCredentials("Sofortaufnahme") ?: return
        launchGuarded("Sofortaufnahme", showGlobalBusy = false) {
            soapClient.sendRCKeyTap(
                host = host,
                clientId = clientId,
                keyCode = LoeweHdrKeys.RECORD,
                alphabet = LoeweHdrKeys.ALPHABET,
            )
            delay(550L)
            soapClient.sendRCKeyTap(
                host = host,
                clientId = clientId,
                keyCode = LoeweRCKeys.OK,
                alphabet = LoeweSoapConfig.DEFAULT_RC_ALPHABET,
            )
            _uiState.update {
                it.copy(
                    consecutiveTimeouts = 0,
                    lastKeyInjectionMessage = "● DR+ Sofortaufnahme gestartet (REC + OK)",
                    infoBanner = "● DR+ Sofortaufnahme am TV gestartet",
                    error = null,
                )
            }
            delay(900L)
            runCatching { fetchStatusInternal(host, clientId) }
            runCatching { loadTimerList(startIndex = 0, forceRefresh = true) }
        }
    }

    /**
     * Öffnet die Timer-Liste direkt am TV (`TIMER #91`), damit der Nutzer Einträge auf dem SL420
     * (der kein SOAP-DeleteTimer unterstützt) direkt am Bildschirm entfernen kann.
     */
    /**
     * Sendet einen langen Tastendruck (press → repeat → delayed → release) an den TV.
     */
    fun sendRCKeyLongPress(keyCode: Int, alphabet: String = soapClient.config.defaultRcAlphabet) {
        val (host, clientId) = requirePairedCredentials("InjectRCKey") ?: return
        launchGuarded("InjectRCKey", showGlobalBusy = false) {
            soapClient.sendRCKeyLongPress(
                host = host,
                clientId = clientId,
                keyCode = keyCode,
                alphabet = alphabet,
            )
            val keyName = when (keyCode) {
                LoeweRCKeys.MENU -> "MENU (>1s · Hauptmenü)"
                LoeweRCKeys.DR_PLUS -> "DR+ (>1s · Timerliste)"
                LoeweRCKeys.DIGIT_0 -> "0 (>1s · AV-Menü)"
                else -> "Key #$keyCode (lang)"
            }
            _uiState.update {
                it.copy(
                    consecutiveTimeouts = 0,
                    lastKeyInjectionMessage = "$keyName gesendet",
                    error = null,
                )
            }
        }
    }

    /**
     * Öffnet auf SL320/SL420 direkt die TV-Timerliste über langen Tastendruck auf `DR+` (`91` ->
     * press/repeat/delayed/release nach Spec Kap. 9.4.1; kurzes Drücken öffnet das DR+-Archiv)
     * und markiert bei Bedarf direkt den gewählten Eintrag.
     */
    fun openTvTimerListForDeletion(timerIndex: Int = 0) {
        val (host, clientId) = requirePairedCredentials("Timer-Menü") ?: return
        launchGuarded("Timer-Menü", showGlobalBusy = false) {
            soapClient.sendRCKeyLongPress(
                host = host,
                clientId = clientId,
                keyCode = LoeweRCKeys.DR_PLUS,
            )
            if (timerIndex > 0) {
                delay(750L)
                repeat(timerIndex.coerceAtMost(15)) {
                    soapClient.sendRCKeyTap(host = host, clientId = clientId, keyCode = LoeweRCKeys.DOWN)
                    delay(200L)
                }
            }
            _uiState.update {
                it.copy(
                    consecutiveTimeouts = 0,
                    infoBanner = "TV-Timerliste geöffnet (DR+ lang) – Eintrag am TV verwalten und hier aktualisieren.",
                    error = null,
                )
            }
        }
    }

    /**
     * Löscht einen einzelnen Timer über das SL320/SL420 TV-OSD (inkl. automatischem WOL/Ein-/Ausschalten,
     * falls der TV aus ist, sowie sauberem Schließen des Menüs mit `BACK`).
     */
    fun deleteTimerViaTvOsd(timerIndex: Int, timerTitle: String = "") {
        deleteTimersViaTvOsd(
            timerIndices = listOf(timerIndex),
            timerLabels = if (timerTitle.isNotBlank()) listOf(timerTitle) else emptyList(),
        )
    }

    /**
     * Löscht einen oder mehrere geplante Timer in einer einzigen TV-Menü-Sitzung:
     * - Ist der TV aus oder im Standby: startet automatisch per **WOL**, schaltet mit **`POWER_ON` (`22`)** ein,
     *   wartet auf Betriebsbereitschaft, führt die komplette Löschsequenz aus und schaltet den TV
     *   danach mit **`POWER_OFF` (`25`)** wieder in Standby.
     * - Im TV-Timer-Menü: `DR+` (`91`) lang → je gewähltem Timer relativ mit `DOWN` (`33`) zur
     *   Zeile navigieren (aufsteigend inkl. Zeilenverschiebung nach Löschung) → `HDR STOP` (`54` / `l2700-hdr`) →
     *   `OK` (`38`) → am Ende sauber mit **`BACK` (`63`)** zurück ins Live-Bild!
     */
    fun deleteTimersViaTvOsd(
        timerIndices: List<Int>,
        timerLabels: List<String> = emptyList(),
    ) {
        val sortedIndices = timerIndices.filter { it >= 0 }.distinct().sorted()
        if (sortedIndices.isEmpty()) return

        val state = _uiState.value
        val host = state.settings.effectiveTvIp.trim()
        var activeClientId = state.settings.effectiveClientId?.trim().orEmpty()
        val mac = state.deviceData?.macAddress?.ifBlank { null }
            ?: state.settings.effectiveMacAddress.trim()
        val tvId = currentProfileStorageKey(state.settings)
        val tvName = state.activeTv?.displayName ?: state.effectiveDeviceInfo.modelName

        if (host.isBlank()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Kein Loewe TV ausgewählt.",
                        actionName = "Timer löschen",
                    ),
                )
            }
            return
        }

        val countLabel = if (sortedIndices.size == 1) {
            timerLabels.firstOrNull()?.takeIf { it.isNotBlank() }?.let { "„$it“" }
                ?: "Timer #${sortedIndices.first() + 1}"
        } else {
            "${sortedIndices.size} Timer"
        }

        launchGuarded("Timer löschen", showGlobalBusy = false) {
            // 1. Aktuellen Betriebszustand prüfen
            var liveStatus = if (activeClientId.isNotBlank()) {
                runCatching { soapClient.getCurrentStatus(host = host, clientId = activeClientId) }.getOrNull()
            } else {
                null
            }
            val tvAlreadyOn = liveStatus != null && liveStatus.isPoweredOn && !liveStatus.isStandby
            val tvUnreachable = liveStatus == null || (!liveStatus.isPoweredOn && !liveStatus.isStandby && liveStatus.power.isBlank())
            val needsWakeOrPowerOn = !tvAlreadyOn
            var poweredOnByMacro = false

            if (needsWakeOrPowerOn) {
                poweredOnByMacro = true

                // 1a. Falls TV komplett unerreichbar (tiefes Standby): zuerst WOL senden & auf Erreichbarkeit warten
                if (tvUnreachable) {
                    if (mac.isBlank()) {
                        _uiState.update {
                            it.copy(
                                error = LoeweUiError(
                                    kind = LoeweErrorKind.VALIDATION,
                                    message = "TV ($tvName) ist nicht erreichbar und hat keine MAC-Adresse für Wake-on-LAN.",
                                    hint = "Bitte MAC-Adresse unter „TV → Bearbeiten“ hinterlegen oder TV manuell einschalten.",
                                    actionName = "Timer löschen",
                                ),
                            )
                        }
                        return@launchGuarded
                    }
                    _uiState.update {
                        it.copy(
                            infoBanner = "$tvName ist aus – sende Wake-on-LAN für Timer-Löschung…",
                            error = null,
                        )
                    }
                    lanTools.sendWakeOnLan(mac).getOrThrow()

                    var reachedState: TvReachabilityState? = null
                    for (attempt in 1..WOL_MAX_POLL_ATTEMPTS) {
                        delay(wolPollIntervalMs)
                        val probe = probeTvReachabilityOnce(
                            host = host,
                            clientId = activeClientId.ifBlank { null },
                            allowSessionRefresh = true,
                            requireVerifiedPowerStatus = true,
                        )
                        if (probe != null && (probe.state == TvReachabilityState.ONLINE || probe.state == TvReachabilityState.STANDBY)) {
                            reachedState = probe.state
                            break
                        }
                    }
                    if (reachedState == null) {
                        _uiState.update {
                            it.copy(
                                error = LoeweUiError(
                                    kind = LoeweErrorKind.TIMEOUT,
                                    message = "$tvName hat nach Wake-on-LAN nicht geantwortet – Timer-Löschung abgebrochen.",
                                    actionName = "Timer löschen",
                                ),
                            )
                        }
                        return@launchGuarded
                    }
                    if (reachedState == TvReachabilityState.STANDBY && wolPowerOnDelayMs > 0L) {
                        _uiState.update {
                            it.copy(infoBanner = "$tvName erreichbar – warte vor dem Einschalten…")
                        }
                        delay(wolPowerOnDelayMs)
                    }
                }

                // 1b. Session & echten Power-Status verifizieren (stille Re-Auth falls ClientId nach WOL abgelaufen)
                val (verifiedCid, verifiedStatus) = queryLiveStatusWithSessionRefresh(
                    host = host,
                    initialClientId = activeClientId.ifBlank { null },
                )
                activeClientId = verifiedCid.orEmpty()
                liveStatus = verifiedStatus
                if (activeClientId.isBlank()) {
                    _uiState.update {
                        it.copy(
                            error = LoeweUiError(
                                kind = LoeweErrorKind.PAIRING_REQUIRED,
                                message = "Keine gekoppelte Session für $tvName verfügbar.",
                                actionName = "Timer löschen",
                            ),
                        )
                    }
                    return@launchGuarded
                }

                // 1c. TV mit POWER_ON (22) einschalten, falls noch im Standby
                if (liveStatus == null || !liveStatus.isPoweredOn || liveStatus.isStandby) {
                    _uiState.update {
                        it.copy(infoBanner = "Schalte $tvName zum Löschen von $countLabel ein…")
                    }
                    val (updatedCid, _) = sendVerifiedPowerKey(
                        host = host,
                        initialClientId = activeClientId,
                        keyCode = LoeweRCKeys.POWER_ON,
                    )
                    if (!updatedCid.isNullOrBlank()) {
                        activeClientId = updatedCid
                    }

                    // Warten bis der TV eingeschaltet meldet (max. 10 Prüfungen)
                    val bootPollStep = minOf(2_000L, wolPowerOnDelayMs.coerceAtLeast(10L))
                    for (bootCheck in 1..10) {
                        delay(bootPollStep)
                        val (polledCid, st) = queryLiveStatusWithSessionRefresh(
                            host = host,
                            initialClientId = activeClientId,
                        )
                        if (!polledCid.isNullOrBlank()) activeClientId = polledCid
                        if (st != null && st.isPoweredOn && !st.isStandby) {
                            break
                        }
                    }
                    // Kurze Beruhigungszeit bis OSD-Eingaben zuverlässig angenommen werden
                    delay(minOf(3_000L, wolPowerOnDelayMs.coerceAtLeast(10L)))
                }
            }

            if (activeClientId.isBlank()) {
                activeClientId = refreshSessionSilently(host).orEmpty()
            }
            if (activeClientId.isBlank()) {
                _uiState.update {
                    it.copy(
                        error = LoeweUiError(
                            kind = LoeweErrorKind.PAIRING_REQUIRED,
                            message = "Für das Löschen wird eine gekoppelte ClientId benötigt.",
                            actionName = "Timer löschen",
                        ),
                    )
                }
                return@launchGuarded
            }

            _uiState.update {
                it.copy(
                    infoBanner = "Lösche $countLabel am TV (Timerliste → Stopp → OK → Back)…",
                    error = null,
                )
            }

            // 2. TV-Timerliste einmalig öffnen (DR+ lang)
            soapClient.sendRCKeyLongPress(
                host = host,
                clientId = activeClientId,
                keyCode = LoeweRCKeys.DR_PLUS,
            )
            delay(950L)

            // 3. Alle ausgewählten Timer in derselben Menü-Sitzung aufsteigend löschen
            var deletedSoFar = 0
            var cursorRow = 0
            for (origIdx in sortedIndices) {
                val effectiveRow = (origIdx - deletedSoFar).coerceAtLeast(0)
                val stepsDown = (effectiveRow - cursorRow).coerceAtLeast(0)
                if (stepsDown > 0) {
                    repeat(stepsDown.coerceAtMost(25)) {
                        soapClient.sendRCKeyTap(
                            host = host,
                            clientId = activeClientId,
                            keyCode = LoeweRCKeys.DOWN,
                        )
                        delay(250L)
                    }
                    delay(200L)
                }
                cursorRow = effectiveRow

                // Stopp-Taste (l2700-hdr, Code 54) -> Löschdialog am TV
                soapClient.sendRCKeyTap(
                    host = host,
                    clientId = activeClientId,
                    keyCode = LoeweHdrKeys.STOP,
                    alphabet = LoeweHdrKeys.ALPHABET,
                )
                delay(700L)

                // Mit OK (l2700, Code 38) bestätigen
                soapClient.sendRCKeyTap(
                    host = host,
                    clientId = activeClientId,
                    keyCode = LoeweRCKeys.OK,
                )
                delay(750L)
                deletedSoFar++
            }

            // 4. Timer-Menü am Ende sauber mit BACK (63) schließen
            soapClient.sendRCKeyTap(
                host = host,
                clientId = activeClientId,
                keyCode = LoeweRCKeys.BACK,
            )
            delay(800L)

            // 5. Timerliste frisch vom TV einlesen
            runCatching { loadTimerList(startIndex = 0, forceRefresh = true) }

            // 6. Falls der TV für diese Löschaktion extra geweckt/eingeschaltet wurde -> wieder ausschalten
            if (poweredOnByMacro) {
                delay(800L)
                runCatching {
                    soapClient.sendRCKeyTap(
                        host = host,
                        clientId = activeClientId,
                        keyCode = LoeweRCKeys.POWER_OFF,
                    )
                }
                if (tvId.isNotBlank()) {
                    updateTvReachability(
                        tvId = tvId,
                        info = TvReachabilityInfo(
                            state = TvReachabilityState.STANDBY,
                            label = "STANDBY",
                            detail = "Nach Timer-Löschung wieder ausgeschaltet",
                            updatedAtMs = System.currentTimeMillis(),
                        ),
                    )
                }
                _uiState.update {
                    it.copy(
                        consecutiveTimeouts = 0,
                        infoBanner = "✓ $countLabel gelöscht, Menü geschlossen und $tvName wieder ausgeschaltet.",
                        error = null,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        consecutiveTimeouts = 0,
                        infoBanner = "✓ $countLabel am TV gelöscht und Menü mit Back geschlossen.",
                        error = null,
                    )
                }
            }
        }
    }

    /**
     * Beendet eine aktuell laufende DR+-Aufnahme direkt am TV mit der sauberen Kombination
     * **`HDR STOP (54 / l2700-hdr)` → `OK (38)`** (ohne Umweg über das Timer-Menü).
     * Eine laufende Aufnahme kann nicht als geplanter Timer gelöscht, sondern nur beendet werden;
     * der bisher aufgezeichnete Teil bleibt im DR+-Archiv erhalten.
     * Falls der TV im Standby-Aufnahmebetrieb ist, weckt/schaltet das Makro ihn automatisch ein und wieder aus.
     */
    fun stopActiveRecordingViaTvOsd(
        @Suppress("UNUSED_PARAMETER") timerIndex: Int = 0,
        timerTitle: String = "",
    ) {
        val state = _uiState.value
        val host = state.settings.effectiveTvIp.trim()
        var activeClientId = state.settings.effectiveClientId?.trim().orEmpty()
        val mac = state.deviceData?.macAddress?.ifBlank { null }
            ?: state.settings.effectiveMacAddress.trim()
        val tvId = currentProfileStorageKey(state.settings)
        val tvName = state.activeTv?.displayName ?: state.effectiveDeviceInfo.modelName
        if (host.isBlank()) return

        val label = timerTitle.takeIf { it.isNotBlank() }?.let { "„$it“" } ?: "DR+-Aufnahme"

        launchGuarded("Aufnahme beenden", showGlobalBusy = false) {
            val awake = ensureTvAwakeForOsdMacro(
                host = host,
                initialClientId = activeClientId,
                mac = mac,
                tvName = tvName,
                actionName = "Aufnahme beenden",
                wolBanner = "$tvName ist im Standby – wecke TV per Wake-on-LAN zum Beenden von $label…",
            ) ?: return@launchGuarded
            activeClientId = awake.clientId

            _uiState.update {
                it.copy(
                    infoBanner = "Beende laufende Aufnahme $label am TV (Stopp → OK)…",
                    error = null,
                )
            }

            // Direktes Stopp (l2700-hdr, Code 54) -> TV-Rückfrage „Laufende Aufnahme beenden?“ -> OK (38)
            soapClient.sendRCKeyTap(
                host = host,
                clientId = activeClientId,
                keyCode = LoeweHdrKeys.STOP,
                alphabet = LoeweHdrKeys.ALPHABET,
            )
            // Ausreichend Wartezeit (1,5 s), bis der SL420-Bestätigungsdialog vollständig fokussiert ist
            delay(1_500L)
            soapClient.sendRCKeyTap(
                host = host,
                clientId = activeClientId,
                keyCode = LoeweRCKeys.OK,
            )
            delay(1_200L)

            // Verifizieren, ob die Aufnahme wirklich beendet wurde – falls der TV-Dialog verzögert erschien,
            // genau einmal sauber mit OK nachbestätigen
            val verifyTimers = runCatching {
                soapClient.getTimerList(
                    host = host,
                    clientId = activeClientId,
                    startIndex = 0,
                    maxItems = 50,
                    forceRefresh = true,
                )
            }.getOrNull()
            if (verifyTimers?.items?.any { it.isRecordingNow } == true) {
                soapClient.sendRCKeyTap(
                    host = host,
                    clientId = activeClientId,
                    keyCode = LoeweRCKeys.OK,
                )
                delay(1_000L)
            }

            // Timerliste, TV-Status (roter Aufnahme-Indikator) & DR+-Archiv aktualisieren
            lastRecordingTimerCheckMs = 0L
            runCatching { loadTimerList(startIndex = 0, forceRefresh = true) }
            runCatching { fetchStatusInternal(host, activeClientId) }
            runCatching { loadDRPlusArchive(startIndex = 0, forceRefresh = true) }

            if (awake.poweredOnByMacro) {
                delay(800L)
                runCatching {
                    soapClient.sendRCKeyTap(
                        host = host,
                        clientId = activeClientId,
                        keyCode = LoeweRCKeys.POWER_OFF,
                    )
                }
                if (tvId.isNotBlank()) {
                    updateTvReachability(
                        tvId = tvId,
                        info = TvReachabilityInfo(
                            state = TvReachabilityState.STANDBY,
                            label = "STANDBY",
                            detail = "Nach Beenden der Aufnahme wieder ausgeschaltet",
                            updatedAtMs = System.currentTimeMillis(),
                        ),
                    )
                }
                _uiState.update {
                    it.copy(
                        consecutiveTimeouts = 0,
                        infoBanner = "■ Aufnahme $label beendet, im DR+-Archiv gesichert und $tvName wieder ausgeschaltet.",
                        error = null,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        consecutiveTimeouts = 0,
                        infoBanner = "■ Aufnahme $label beendet – bisherige Aufzeichnung bleibt im DR+-Archiv erhalten.",
                        error = null,
                    )
                }
            }
        }
    }

    /**
     * Löscht die aktuell am TV im DR+-Archiv markierte Aufnahme sicher per `HDR STOP (54)` → `OK (38)`.
     * Da die Loewe SL3xx/SL4xx/SL5xx SOAP- und UPnP-Schnittstellen (`GetDRPlusArchive`, `ContentDirectory`)
     * rein lesend sind und das TV-DR+-Archiv Kachel-/Ordneransichten mit eigener Sortierung nutzt,
     * wird so garantiert exakt der am Bildschirm markierte Eintrag gelöscht.
     */
    fun deleteHighlightedDrPlusOnTv() {
        val (host, clientId) = requirePairedCredentials("DR+ löschen") ?: return
        launchGuarded("DR+ löschen", showGlobalBusy = false) {
            soapClient.sendRCKeyTap(
                host = host,
                clientId = clientId,
                keyCode = LoeweHdrKeys.STOP,
                alphabet = LoeweHdrKeys.ALPHABET,
            )
            delay(750L)
            soapClient.sendRCKeyTap(
                host = host,
                clientId = clientId,
                keyCode = LoeweRCKeys.OK,
            )
            delay(650L)
            _uiState.update {
                it.copy(
                    consecutiveTimeouts = 0,
                    infoBanner = "✓ Löschbefehl (Stopp + OK) an markierte DR+-Aufnahme gesendet.",
                    error = null,
                )
            }
        }
    }

    /**
     * Schließt das DR+-Archiv am TV mit `BACK (63)` und lädt die DR+-Liste frisch nach.
     */
    fun closeDrPlusArchiveOnTvAndRefresh() {
        val (host, clientId) = requirePairedCredentials("DR+ schließen") ?: return
        launchGuarded("DR+ schließen", showGlobalBusy = false) {
            soapClient.sendRCKeyTap(
                host = host,
                clientId = clientId,
                keyCode = LoeweRCKeys.BACK,
            )
            delay(750L)
            runCatching { loadDRPlusArchive(startIndex = 0, forceRefresh = true) }
        }
    }

    /**
     * Löscht eine einzelne DR+-Archiv-Aufnahme über das TV-OSD (`DR+ kurz` → Eintrag ansteuern →
     * `HDR STOP (54)` → `OK (38)` → `BACK (63)`), inkl. automatischem WOL/Ein-/Ausschalten.
     */
    fun deleteDrPlusItemViaTvOsd(archiveIndex: Int, archiveTitle: String = "") {
        deleteDrPlusItemsViaTvOsd(
            archiveIndices = listOf(archiveIndex),
            archiveTitles = if (archiveTitle.isNotBlank()) listOf(archiveTitle) else emptyList(),
        )
    }

    /**
     * Löscht eine oder mehrere DR+-Archiv-Aufnahmen in einer einzigen TV-Menü-Sitzung:
     * `DR+` (`91`) kurz → aufsteigend zu jeder gewählten Aufnahme mit `DOWN` (`33`) navigieren
     * (inkl. Zeilenverschiebung nach jeder Löschung) → `HDR STOP` (`54` / `l2700-hdr`) →
     * `OK` (`38`) → am Ende sauber mit **`BACK` (`63`)** schließen → `GetDRPlusArchive` aktualisieren.
     * Ist der TV aus oder im Standby: automatisch WOL → `POWER_ON (22)` → löschen → `POWER_OFF (25)`.
     */
    fun deleteDrPlusItemsViaTvOsd(
        archiveIndices: List<Int>,
        archiveTitles: List<String> = emptyList(),
    ) {
        val sortedIndices = archiveIndices.filter { it >= 0 }.distinct().sorted()
        if (sortedIndices.isEmpty()) return

        val state = _uiState.value
        val host = state.settings.effectiveTvIp.trim()
        var activeClientId = state.settings.effectiveClientId?.trim().orEmpty()
        val mac = state.deviceData?.macAddress?.ifBlank { null }
            ?: state.settings.effectiveMacAddress.trim()
        val tvId = currentProfileStorageKey(state.settings)
        val tvName = state.activeTv?.displayName ?: state.effectiveDeviceInfo.modelName
        if (host.isBlank()) return

        val countLabel = if (sortedIndices.size == 1) {
            archiveTitles.firstOrNull()?.takeIf { it.isNotBlank() }?.let { "„$it“" }
                ?: "Aufnahme #${sortedIndices.first() + 1}"
        } else {
            "${sortedIndices.size} DR+-Aufnahmen"
        }

        launchGuarded("DR+ löschen", showGlobalBusy = false) {
            val awake = ensureTvAwakeForOsdMacro(
                host = host,
                initialClientId = activeClientId,
                mac = mac,
                tvName = tvName,
                actionName = "DR+ löschen",
                wolBanner = "$tvName ist aus – sende Wake-on-LAN für DR+-Archiv-Löschung…",
            ) ?: return@launchGuarded
            activeClientId = awake.clientId

            _uiState.update {
                it.copy(
                    infoBanner = "Lösche $countLabel im DR+-Archiv am TV (DR+ → Stopp → OK → Back)…",
                    error = null,
                )
            }

            // 1. DR+-Archiv am TV öffnen (DR+ kurz)
            soapClient.sendRCKeyTap(
                host = host,
                clientId = activeClientId,
                keyCode = LoeweRCKeys.DR_PLUS,
            )
            delay(1_000L)

            // 2. Alle gewählten Aufnahmen in derselben Sitzung aufsteigend löschen
            var deletedSoFar = 0
            var cursorRow = 0
            for (origIdx in sortedIndices) {
                val effectiveRow = (origIdx - deletedSoFar).coerceAtLeast(0)
                val stepsDown = (effectiveRow - cursorRow).coerceAtLeast(0)
                if (stepsDown > 0) {
                    repeat(stepsDown.coerceAtMost(35)) {
                        soapClient.sendRCKeyTap(
                            host = host,
                            clientId = activeClientId,
                            keyCode = LoeweRCKeys.DOWN,
                        )
                        delay(250L)
                    }
                    delay(200L)
                }
                cursorRow = effectiveRow

                // Stopp-Taste (l2700-hdr, Code 54) -> Lösch-Rückfrage am TV
                soapClient.sendRCKeyTap(
                    host = host,
                    clientId = activeClientId,
                    keyCode = LoeweHdrKeys.STOP,
                    alphabet = LoeweHdrKeys.ALPHABET,
                )
                delay(750L)

                // Mit OK (l2700, Code 38) bestätigen
                soapClient.sendRCKeyTap(
                    host = host,
                    clientId = activeClientId,
                    keyCode = LoeweRCKeys.OK,
                )
                delay(850L)
                deletedSoFar++
            }

            // 3. DR+-Archiv sauber mit BACK (63) schließen
            soapClient.sendRCKeyTap(
                host = host,
                clientId = activeClientId,
                keyCode = LoeweRCKeys.BACK,
            )
            delay(850L)

            // 4. DR+-Archiv frisch vom TV einlesen
            runCatching { loadDRPlusArchive(startIndex = 0, forceRefresh = true) }

            // 5. Falls TV für die Löschung extra eingeschaltet wurde -> wieder in Standby schalten
            if (awake.poweredOnByMacro) {
                delay(800L)
                runCatching {
                    soapClient.sendRCKeyTap(
                        host = host,
                        clientId = activeClientId,
                        keyCode = LoeweRCKeys.POWER_OFF,
                    )
                }
                if (tvId.isNotBlank()) {
                    updateTvReachability(
                        tvId = tvId,
                        info = TvReachabilityInfo(
                            state = TvReachabilityState.STANDBY,
                            label = "STANDBY",
                            detail = "Nach DR+-Löschung wieder ausgeschaltet",
                            updatedAtMs = System.currentTimeMillis(),
                        ),
                    )
                }
                _uiState.update {
                    it.copy(
                        consecutiveTimeouts = 0,
                        infoBanner = "✓ $countLabel gelöscht, DR+-Archiv geschlossen und $tvName wieder ausgeschaltet.",
                        error = null,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        consecutiveTimeouts = 0,
                        infoBanner = "✓ $countLabel im DR+-Archiv gelöscht und Menü mit Back geschlossen.",
                        error = null,
                    )
                }
            }
        }
    }

    private data class AwakeMacroSession(
        val clientId: String,
        val poweredOnByMacro: Boolean,
    )

    private suspend fun ensureTvAwakeForOsdMacro(
        host: String,
        initialClientId: String,
        mac: String,
        tvName: String,
        actionName: String,
        wolBanner: String,
    ): AwakeMacroSession? {
        var activeClientId = initialClientId
        val liveStatus = if (activeClientId.isNotBlank()) {
            runCatching { soapClient.getCurrentStatus(host = host, clientId = activeClientId) }.getOrNull()
        } else {
            null
        }
        val tvAlreadyOn = liveStatus != null && liveStatus.isPoweredOn && !liveStatus.isStandby
        val tvUnreachable = liveStatus == null || (!liveStatus.isPoweredOn && !liveStatus.isStandby && liveStatus.power.isBlank())
        var poweredOnByMacro = false

        if (!tvAlreadyOn) {
            poweredOnByMacro = true
            if (tvUnreachable) {
                if (mac.isBlank()) {
                    _uiState.update {
                        it.copy(
                            error = LoeweUiError(
                                kind = LoeweErrorKind.VALIDATION,
                                message = "TV ($tvName) ist nicht erreichbar und hat keine MAC-Adresse für Wake-on-LAN.",
                                hint = "Bitte MAC-Adresse unter „TV → Bearbeiten“ hinterlegen oder TV manuell einschalten.",
                                actionName = actionName,
                            ),
                        )
                    }
                    return null
                }
                _uiState.update { it.copy(infoBanner = wolBanner, error = null) }
                lanTools.sendWakeOnLan(mac).getOrThrow()

                var reached = false
                for (attempt in 1..WOL_MAX_POLL_ATTEMPTS) {
                    delay(wolPollIntervalMs)
                    val probe = probeTvReachabilityOnce(
                        host = host,
                        clientId = activeClientId.ifBlank { null },
                        allowSessionRefresh = true,
                        requireVerifiedPowerStatus = true,
                    )
                    if (probe != null && (probe.state == TvReachabilityState.ONLINE || probe.state == TvReachabilityState.STANDBY)) {
                        reached = true
                        break
                    }
                }
                if (!reached) {
                    _uiState.update {
                        it.copy(
                            error = LoeweUiError(
                                kind = LoeweErrorKind.TIMEOUT,
                                message = "$tvName hat nach Wake-on-LAN nicht rechtzeitig geantwortet.",
                                actionName = actionName,
                            ),
                        )
                    }
                    return null
                }
                delay(wolPowerOnDelayMs)
            }

            val (verifiedCid, verifiedStatus) = queryLiveStatusWithSessionRefresh(
                host = host,
                initialClientId = activeClientId.ifBlank { null },
            )
            activeClientId = verifiedCid.orEmpty()
            if (activeClientId.isNotBlank() && (verifiedStatus == null || !verifiedStatus.isPoweredOn || verifiedStatus.isStandby)) {
                val (updatedCid, _) = sendVerifiedPowerKey(
                    host = host,
                    initialClientId = activeClientId,
                    keyCode = LoeweRCKeys.POWER_ON,
                )
                if (!updatedCid.isNullOrBlank()) {
                    activeClientId = updatedCid
                }
                val bootPollStep = minOf(2_000L, wolPowerOnDelayMs.coerceAtLeast(10L))
                for (bootCheck in 1..10) {
                    delay(bootPollStep)
                    val (polledCid, st) = queryLiveStatusWithSessionRefresh(
                        host = host,
                        initialClientId = activeClientId,
                    )
                    if (!polledCid.isNullOrBlank()) activeClientId = polledCid
                    if (st != null && st.isPoweredOn && !st.isStandby) break
                }
                delay(minOf(3_000L, wolPowerOnDelayMs.coerceAtLeast(10L)))
            }
        }

        if (activeClientId.isBlank()) {
            activeClientId = refreshSessionSilently(host).orEmpty()
        }
        if (activeClientId.isBlank()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.PAIRING_REQUIRED,
                        message = "Für diese Aktion wird eine gekoppelte ClientId benötigt.",
                        actionName = actionName,
                    ),
                )
            }
            return null
        }
        return AwakeMacroSession(clientId = activeClientId, poweredOnByMacro = poweredOnByMacro)
    }

    fun sendRCKeySequence(events: List<RCKeyEvent>) {
        val (host, clientId) = requirePairedCredentials("InjectRCKey") ?: return
        launchGuarded("InjectRCKey", showGlobalBusy = false) {
            val result = soapClient.injectRCKey(host = host, clientId = clientId, events = events)
            _uiState.update {
                it.copy(
                    consecutiveTimeouts = 0,
                    lastKeyInjectionMessage = "${events.size} RC-Events gesendet (fcid=${result.fcid})",
                    error = null,
                )
            }
        }
    }

    fun sendKeyboardKey(
        keyValue: String,
        keyCode: Int? = null,
        mode: RCKeyMode = RCKeyMode.PRESS,
        useScancode: Boolean = false,
    ) {
        val (host, initialClientId) = requirePairedCredentials("InjectKeyboardKey") ?: return
        launchGuarded("InjectKeyboardKey", showGlobalBusy = false) {
            var activeClientId = initialClientId
            var lastResult: KeyInjectionResult

            suspend fun sendSingle(singleValue: String, singleCode: Int?): KeyInjectionResult {
                var res = soapClient.injectKeyboardKey(
                    host = host,
                    clientId = activeClientId,
                    keyValue = singleValue,
                    keyCode = singleCode,
                    mode = mode,
                    useScancode = useScancode,
                )
                if (res.rawResponseEmpty) {
                    val refreshed = refreshSessionSilently(host)
                    if (!refreshed.isNullOrBlank()) {
                        activeClientId = refreshed
                        res = soapClient.injectKeyboardKey(
                            host = host,
                            clientId = activeClientId,
                            keyValue = singleValue,
                            keyCode = singleCode,
                            mode = mode,
                            useScancode = useScancode,
                        )
                    }
                }
                return res
            }

            if (keyCode != null || keyValue.length <= 1) {
                lastResult = sendSingle(keyValue, keyCode)
            } else {
                // Wenn das Chassis kein `FullCharacterKeyboard` unterstützt, Umlaute/Diakritika sauber
                // auf ASCII abbilden, damit ältere SL-Chassis keine Zeichen verschlucken.
                val effectiveText = if (_uiState.value.isFullCharacterKeyboardSupported == false) {
                    normalizeForAsciiKeyboardFallback(keyValue)
                } else {
                    keyValue
                }
                // Zeichenweise mit kurzer Pause senden, damit SL320/SL420-Such- und Textfelder
                // jedes Unicode-Zeichen sauber verarbeiten und keine Bursts verschlucken.
                val codePoints = effectiveText.codePoints().toArray()
                lastResult = KeyInjectionResult(fcid = 0L, acknowledged = true)
                codePoints.forEachIndexed { idx, cp ->
                    val charStr = String(Character.toChars(cp))
                    lastResult = sendSingle(charStr, null)
                    if (idx < codePoints.lastIndex) {
                        delay(35L)
                    }
                }
            }

            _uiState.update {
                it.copy(
                    consecutiveTimeouts = 0,
                    lastKeyInjectionMessage = "Tastatureingabe gesendet (fcid=${lastResult.fcid})",
                    error = null,
                )
            }
        }
    }

    fun refreshVolumes() {
        val (host, clientId) = requirePairedCredentials("GetVolumes") ?: return
        launchGuarded("GetVolumes", showGlobalBusy = false) {
            val volumes = soapClient.getVolumes(host = host, clientId = clientId)
            _uiState.update {
                it.copy(
                    volumes = volumes,
                    currentStatus = it.currentStatus?.copy(
                        volume = volumes.masterVolume ?: it.currentStatus.volume,
                        isMuted = volumes.isMuted ?: it.currentStatus.isMuted,
                    ),
                    consecutiveTimeouts = 0,
                    error = null,
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // Senderlisten, DR+, Live-TV/DR+ Streaming & Timer
    // -------------------------------------------------------------------------

    fun toggleHideExternalInputs() {
        _uiState.update { it.copy(hideExternalInputs = !it.hideExternalInputs) }
    }

    fun setHideDiagnosticsUi(hidden: Boolean) {
        viewModelScope.launch {
            preferencesStore.setHideDiagnosticsUi(hidden)
        }
    }

    fun saveMobileRecordingConfig(email: String, pin: String) {
        val activeName = _uiState.value.activeTv?.displayName ?: "Loewe TV"
        viewModelScope.launch {
            preferencesStore.saveMobileRecordingConfig(email = email, pin = pin)
            _uiState.update {
                it.copy(infoBanner = "E-Mail-Timer für $activeName gespeichert.")
            }
        }
    }

    fun saveEpgCacheLimits(maxChannels: Int, maxMb: Int, hours: Int) {
        val safeChannels = maxChannels.coerceIn(5, LoeweStoredSettings.MAX_EPG_CHANNELS)
        val safeMb = maxMb.coerceIn(1, LoeweStoredSettings.MAX_EPG_CACHE_MB)
        val safeHours = hours.coerceIn(6, LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX)
        val hoursLabel = when {
            safeHours >= LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX -> "Max. Anbieter"
            safeHours >= 168 -> "${safeHours / 24} Tage"
            else -> "$safeHours h"
        }
        viewModelScope.launch {
            preferencesStore.saveEpgCacheLimits(
                maxChannels = safeChannels,
                maxMb = safeMb,
                hours = safeHours,
            )
            externalEpgRepository?.updateLimits(
                maxCacheMb = safeMb,
                windowHours = safeHours,
                source = _uiState.value.settings.epgSource,
            )
            trimLiveEpgCache(safeChannels)
            val currentSize = externalEpgRepository?.currentCacheSizeBytes() ?: 0L
            _uiState.update {
                it.copy(
                    epgCacheSizeBytes = currentSize,
                    infoBanner = "EPG-Cache-Limit gespeichert: max. $safeChannels Sender · $safeMb MB · $hoursLabel.",
                )
            }
        }
    }

    fun saveEpgSource(source: LoeweEpgSource) {
        viewModelScope.launch {
            preferencesStore.saveEpgSource(source)
            liveEpgCacheByChannelKey.clear()
            soapClient.clearEpgCache()
            externalEpgRepository?.updateLimits(
                maxCacheMb = _uiState.value.settings.epgCacheMaxMb,
                windowHours = _uiState.value.settings.epgCacheHours,
                source = source,
            )
            _uiState.update {
                it.copy(
                    epg = PagedSectionState(),
                    epgInfoMessage = null,
                    infoBanner = "EPG-Quelle gewechselt: ${source.displayLabel}",
                )
            }
        }
    }

    fun saveUiScaleFactor(scale: Float) {
        val safeScale = scale.coerceIn(0.80f, 1.35f)
        viewModelScope.launch {
            preferencesStore.saveUiScaleFactor(safeScale)
        }
    }

    fun saveAppLanguage(language: LoeweAppLanguage) {
        viewModelScope.launch {
            preferencesStore.saveAppLanguage(language)
        }
    }

    fun clearEpgCache() {
        liveEpgCacheByChannelKey.clear()
        soapClient.clearEpgCache()
        externalEpgRepository?.clearCache()
        _uiState.update {
            it.copy(
                epg = PagedSectionState(),
                epgInfoMessage = "EPG-Cache wurde geleert.",
                epgCacheSizeBytes = 0L,
                infoBanner = "EPG-Cache geleert.",
            )
        }
    }

    fun selectChannelList(viewId: String) {
        val settings = _uiState.value.settings
        val host = settings.effectiveTvIp.trim()
        val clientId = settings.effectiveClientId.orEmpty()
        val storageKey = currentProfileStorageKey(settings)

        channelListSwitchJob?.cancel()
        liveEpgCacheByChannelKey.clear()
        soapClient.clearEpgCache()
        _uiState.update {
            it.copy(
                selectedChannelListView = viewId,
                epg = PagedSectionState(isLoading = true),
                epgInfoMessage = null,
                channelEpgPreview = null,
            )
        }
        channelListSwitchJob = viewModelScope.launch {
            preferencesStore.saveLastChannelListView(viewId)
            if (storageKey.isNotBlank()) {
                runCatching { offlineChannelTablesStore?.updateActiveView(storageKey, viewId) }
            }

            // Sofort gespeicherte Offline-Sender dieser Liste anzeigen (auch unterwegs sofort nutzbar)
            val cachedTables = if (storageKey.isNotBlank()) {
                runCatching { offlineChannelTablesStore?.load(storageKey) }.getOrNull()
            } else {
                null
            }
            val cachedForView = cachedTables?.channelsByView?.get(viewId).orEmpty()
            if (cachedForView.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        channels = PagedSectionState(
                            items = cachedForView,
                            isLoading = false,
                            totalResults = cachedForView.size,
                            fromCache = true,
                        ),
                        isUsingOfflineChannels = true,
                        offlineChannelsSavedAtMs = cachedTables?.savedAtMs?.takeIf { it > 0L },
                    )
                }
            }

            var usedOfflineFallback = false
            var resolvedView = viewId
            try {
                if (host.isNotBlank() && clientId.isNotBlank()) {
                    resolvedView = loadChannelListInternal(
                        host = host,
                        clientId = clientId,
                        channelListView = viewId,
                        startIndex = 0,
                        maxItems = 50,
                        forceRefresh = true,
                    )
                } else {
                    usedOfflineFallback = true
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val isReachabilityIssue = e is LoeweTimeoutException || e is LoeweNetworkException
                if (isReachabilityIssue && cachedForView.isNotEmpty()) {
                    usedOfflineFallback = true
                    _uiState.update {
                        it.copy(
                            isUsingOfflineChannels = true,
                            infoBanner = "TV nicht im Heimnetz – gespeicherte Sendertabelle aktiv, EPG wird über Web-EPG aktualisiert.",
                            error = null,
                        )
                    }
                } else {
                    handleError("GetChannelList", e)
                    if (cachedForView.isEmpty()) return@launch
                    usedOfflineFallback = true
                }
            } finally {
                _uiState.update { it.copy(channels = it.channels.copy(isLoading = false)) }
            }

            if (_uiState.value.settings.effectiveTvIp != host) return@launch
            try {
                loadEpgInternal(
                    host = host,
                    clientId = clientId,
                    channelListView = resolvedView,
                    channelUuid = null,
                    channelLocator = null,
                    forceRefresh = true,
                    preferOfflineWebOnly = usedOfflineFallback,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                handleError("GetEpg", e)
            } finally {
                _uiState.update { it.copy(epg = it.epg.copy(isLoading = false)) }
            }
        }
    }

    fun loadChannelList(
        channelListView: String = _uiState.value.selectedChannelListView,
        startIndex: Int = 0,
        maxItems: Int = 50,
        forceRefresh: Boolean = false,
    ) {
        val (host, clientId) = requirePairedCredentials("GetChannelList") ?: return
        viewModelScope.launch {
            try {
                loadChannelListInternal(
                    host = host,
                    clientId = clientId,
                    channelListView = channelListView,
                    startIndex = startIndex,
                    maxItems = maxItems,
                    forceRefresh = forceRefresh,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val isReachability = e is LoeweTimeoutException || e is LoeweNetworkException
                if (isReachability && _uiState.value.channels.items.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            isUsingOfflineChannels = true,
                            consecutiveTimeouts = if (e is LoeweTimeoutException) it.consecutiveTimeouts + 1 else it.consecutiveTimeouts,
                            infoBanner = "TV nicht im Heimnetz erreichbar – gespeicherte Sendertabelle bleibt aktiv.",
                            error = null,
                        )
                    }
                } else {
                    handleError("GetChannelList", e)
                }
            } finally {
                _uiState.update { it.copy(channels = it.channels.copy(isLoading = false)) }
            }
        }
    }

    private suspend fun loadChannelListInternal(
        host: String,
        clientId: String,
        channelListView: String,
        startIndex: Int,
        maxItems: Int,
        forceRefresh: Boolean,
    ): String {
        val expectedHash = _uiState.value.currentStatus?.channelListHash
        val seq = _uiState.value.channels.sequenceNumber
        _uiState.update { it.copy(channels = it.channels.copy(isLoading = true)) }
        try {
            val lists = if (startIndex == 0) {
                runCatching {
                    soapClient.getListOfChannelLists(host, clientId, forceRefresh)
                }.getOrNull()?.lists.orEmpty().ifEmpty { _uiState.value.channelLists }
            } else {
                _uiState.value.channelLists
            }

            val targetView = channelListView.ifBlank {
                lists.firstOrNull { it.view.startsWith("favlist", ignoreCase = true) }?.effectiveViewId
                    ?: lists.firstOrNull { !it.view.startsWith("avlist", ignoreCase = true) && it.mediaType != "av" }?.effectiveViewId
                    ?: lists.firstOrNull()?.effectiveViewId
                    ?: ""
            }
            val isAvListView = targetView.startsWith("avlist", ignoreCase = true)
            val isFavoriteListView = targetView.startsWith("favlist", ignoreCase = true)

            // Alle Seiten ab startIndex zuverlässig sequentiell einsammeln (bis 150 Einträge pro Aufruf)
            val rawCollected = mutableListOf<ChannelItem>()
            var resolvedView = targetView
            var lastTotal: Int? = null
            var lastSeq: Long? = seq
            var lastHash: String? = expectedHash
            var anyFresh = false

            var cursor = startIndex
            val pageSize = maxItems.coerceIn(20, 60)
            val maxTotalToFetch = if (startIndex == 0) 400 else pageSize

            while (rawCollected.size < maxTotalToFetch) {
                val page = soapClient.getChannelList(
                    host = host,
                    clientId = clientId,
                    channelListView = resolvedView,
                    startIndex = cursor,
                    maxItems = pageSize,
                    sequenceNumber = lastSeq,
                    expectedHash = lastHash,
                    forceRefresh = forceRefresh,
                )
                if (page.channelListView.isNotBlank()) resolvedView = page.channelListView
                if (page.totalResults != null) lastTotal = page.totalResults
                if (page.sequenceNumber != null) lastSeq = page.sequenceNumber
                if (page.hash != null) lastHash = page.hash
                if (!page.fromCache) anyFresh = true

                if (page.items.isEmpty()) break
                val beforeSize = rawCollected.size
                page.items.forEach { raw ->
                    val item = if (isAvListView && raw.mediaType.isBlank()) raw.copy(mediaType = "av") else raw
                    val alreadyIn = rawCollected.any { existing ->
                        (item.uuid.isNotBlank() && existing.uuid == item.uuid && item.locator == existing.locator)
                    }
                    if (!alreadyIn) rawCollected.add(item)
                }
                if (rawCollected.size == beforeSize) break
                cursor += page.items.size
                if (lastTotal != null && cursor >= lastTotal) break
                if (page.items.size < pageSize) break
            }

            fun mergeDetails(
                baseItems: List<ChannelItem>,
                details: Map<String, de.loewe.remote.data.soap.MediaItemDetails>,
            ): List<ChannelItem> = baseItems.mapIndexed { idx, ch ->
                val detail = details[ch.uuid]
                val listOrderSlot = startIndex + idx + 1
                // Bei Favoritenlisten (favlist...) entspricht die Reihenfolge aus GetChannelList exakt der
                // TV-ChannelNum (1..N), während GetMediaItem auf SL420 gecachte alte Nummern & falsche
                // Listen-UUIDs liefert (was bei ZapToMedia zum 12s-Timeout führt!).
                val resolvedSlot = if (isFavoriteListView) {
                    listOrderSlot
                } else {
                    detail?.channelNumber ?: ch.channelNumber ?: listOrderSlot
                }
                if (detail != null) {
                    val cleanName = detail.title.takeIf { it.isNotBlank() && !isRawChannelUuid(it) && it.toIntOrNull() == null }
                        ?: detail.shortInfo.takeIf { it.isNotBlank() && !isRawChannelUuid(it) }
                        ?: detail.channelName.takeIf { it.isNotBlank() && !isRawChannelUuid(it) }
                        ?: detail.title.takeIf { it.isNotBlank() && !isRawChannelUuid(it) }
                        ?: ch.caption
                    val rawLocator = detail.locator.ifBlank { ch.locator }
                    val fixedLocator = LoeweSoapClient.rewriteChannelLocatorForList(
                        locator = rawLocator,
                        slotNumber = resolvedSlot,
                        channelListView = resolvedView,
                    )
                    ch.copy(
                        caption = cleanName,
                        channelNumber = resolvedSlot,
                        locator = fixedLocator,
                        streamingUrl = detail.streamingUrl ?: ch.streamingUrl,
                        thumbnailUrl = detail.thumbnailUrl ?: ch.thumbnailUrl,
                        mediaType = if (isAvListView) "av" else ch.mediaType,
                    )
                } else {
                    val fixedLocator = LoeweSoapClient.rewriteChannelLocatorForList(
                        locator = ch.locator,
                        slotNumber = resolvedSlot,
                        channelListView = resolvedView,
                    )
                    ch.copy(
                        channelNumber = resolvedSlot,
                        locator = fixedLocator,
                        mediaType = if (isAvListView) "av" else ch.mediaType,
                    )
                }
            }

            // Sofortige Erst-Anzeige, damit die UI beim Auflösen langer Listen direkt sichtbar bleibt
            if (rawCollected.isNotEmpty() && _uiState.value.settings.effectiveTvIp == host) {
                _uiState.update { state ->
                    val baseMerged = if (startIndex == 0) rawCollected else state.channels.items + rawCollected
                    state.copy(
                        channelLists = lists.ifEmpty { state.channelLists },
                        selectedChannelListView = resolvedView,
                        channels = state.channels.copy(
                            items = baseMerged,
                            isLoading = true,
                            totalResults = lastTotal ?: baseMerged.size,
                            sequenceNumber = lastSeq,
                            hash = lastHash,
                        ),
                        consecutiveTimeouts = 0,
                        error = null,
                    )
                }
            }

            // Alle unaufgelösten ResultItemReference (chl0:...) progressiv über GetMediaItem auflösen
            val unresolvedUuids = rawCollected
                .filter { ch ->
                    ch.uuid.isNotBlank() && (
                        isRawChannelUuid(ch.caption) ||
                            ch.locator.isBlank() ||
                            ch.thumbnailUrl.isNullOrBlank()
                        )
                }
                .map { it.uuid }

            // Bei großen Listen (>40 unaufgelöste Sender, z. B. "Basis" mit 173 Sendern) zuerst
            // einen einzigen schnellen ExportServiceLists-Aufruf (~300ms) nutzen statt 170+ GetMediaItem-Calls!
            val exportedMap: Map<String, de.loewe.remote.data.soap.MediaItemDetails> =
                if (unresolvedUuids.size > 40 && resolvedView.isNotBlank()) {
                    runCatching {
                        soapClient.exportServiceListChannels(
                            host = host,
                            clientId = clientId,
                            targetListViewId = resolvedView,
                        )?.second.orEmpty().associate { ch ->
                            ch.uuid to de.loewe.remote.data.soap.MediaItemDetails(
                                uuid = ch.uuid,
                                title = ch.caption,
                                channelName = ch.caption,
                                channelNumber = ch.channelNumber,
                                locator = ch.locator,
                                streamingUrl = ch.streamingUrl,
                                thumbnailUrl = ch.thumbnailUrl,
                            )
                        }
                    }.getOrDefault(emptyMap())
                } else {
                    emptyMap()
                }
            val remainingUuids = unresolvedUuids.filterNot { it in exportedMap }

            val resolvedDetails = if (remainingUuids.isNotEmpty()) {
                exportedMap + runCatching {
                    soapClient.getMediaItems(
                        host = host,
                        clientId = clientId,
                        mediaItemUuids = remainingUuids,
                        forceRefresh = forceRefresh,
                        onProgress = { partial ->
                            if (_uiState.value.settings.effectiveTvIp != host) return@getMediaItems
                            val partialItems = mergeDetails(rawCollected, exportedMap + partial)
                            _uiState.update { state ->
                                val mergedPartial = if (startIndex == 0) {
                                    partialItems
                                } else {
                                    state.channels.items.dropLast(rawCollected.size) + partialItems
                                }
                                state.copy(
                                    channels = state.channels.copy(items = mergedPartial),
                                )
                            }
                        },
                    )
                }.getOrDefault(emptyMap())
            } else {
                exportedMap
            }

            val soapResolvedItems = mergeDetails(rawCollected, resolvedDetails)

            // UPnP Live-TV einbinden für fehlende Stream-URLs / Logos oder als Komplett-Fallback
            val upnpLive = if (startIndex == 0 && (soapResolvedItems.isEmpty() || soapResolvedItems.any { !it.isExternalInput && (it.streamingUrl.isNullOrBlank() || it.thumbnailUrl.isNullOrBlank()) })) {
                runCatching { lanTools.browseUpnpMediaItems(tvIp = host, isLiveTv = true, maxItems = 150) }
                    .getOrDefault(emptyList())
            } else {
                emptyList()
            }

            val enrichedItems = when {
                soapResolvedItems.isNotEmpty() && upnpLive.isNotEmpty() -> soapResolvedItems.mapIndexed { idx, ch ->
                    if (ch.isExternalInput) return@mapIndexed ch
                    val matchByName = if (!isRawChannelUuid(ch.caption)) {
                        upnpLive.firstOrNull { entry ->
                            entry.title.equals(ch.caption, ignoreCase = true) ||
                                entry.title.contains(ch.caption, ignoreCase = true) ||
                                ch.caption.contains(entry.title, ignoreCase = true)
                        }
                    } else {
                        null
                    }
                    val match = matchByName ?: if (isRawChannelUuid(ch.caption)) upnpLive.getOrNull(idx) else null
                    ch.copy(
                        caption = if (isRawChannelUuid(ch.caption) && match != null) match.title else ch.caption,
                        streamingUrl = ch.streamingUrl ?: match?.streamUrl,
                        thumbnailUrl = ch.thumbnailUrl ?: match?.thumbnailUrl,
                    )
                }

                soapResolvedItems.isEmpty() && upnpLive.isNotEmpty() -> upnpLive.mapIndexed { idx, entry ->
                    ChannelItem(
                        uuid = entry.objectId,
                        caption = entry.title,
                        channelNumber = idx + 1,
                        locator = "",
                        streamingUrl = entry.streamUrl,
                        thumbnailUrl = entry.thumbnailUrl,
                        mediaType = "tv",
                    )
                }

                else -> soapResolvedItems
            }

            if (_uiState.value.settings.effectiveTvIp == host) {
                val mergedForPersist = if (startIndex == 0) {
                    enrichedItems
                } else {
                    (_uiState.value.channels.items.dropLast(rawCollected.size) + enrichedItems)
                }
                val finalLists = lists.ifEmpty { _uiState.value.channelLists }
                val storageKey = currentProfileStorageKey(_uiState.value.settings)
                val persistedTables = if (storageKey.isNotBlank() && mergedForPersist.isNotEmpty()) {
                    runCatching {
                        offlineChannelTablesStore?.save(
                            tvId = storageKey,
                            activeChannelListView = resolvedView,
                            channelLists = finalLists,
                            viewId = resolvedView,
                            channels = mergedForPersist,
                        )
                    }.getOrNull()
                } else {
                    null
                }

                _uiState.update { state ->
                    state.copy(
                        channelLists = finalLists,
                        selectedChannelListView = resolvedView,
                        channels = PagedSectionState(
                            items = mergedForPersist,
                            isLoading = false,
                            totalResults = lastTotal ?: mergedForPersist.size,
                            sequenceNumber = lastSeq,
                            hash = lastHash,
                            fromCache = !anyFresh && upnpLive.isEmpty() && resolvedDetails.isEmpty(),
                        ),
                        isUsingOfflineChannels = false,
                        offlineChannelsSavedAtMs = persistedTables?.savedAtMs ?: state.offlineChannelsSavedAtMs,
                        consecutiveTimeouts = 0,
                        error = null,
                    )
                }
            }
            return resolvedView
        } finally {
            _uiState.update { it.copy(channels = it.channels.copy(isLoading = false)) }
        }
    }

    /**
     * Schaltet den TV auf einen Sender um:
     * 1. Löst fehlende Locators live über `GetMediaItem` auf.
     * 2. Prüft `ZapToMedia`-Quittung: bei leerer Antwort (abgelaufene ClientId nach TV-Neustart)
     *    wird die Session still über `RequestAccess` erneuert und `ZapToMedia` sofort wiederholt.
     * 3. Probiert bei Bedarf den Kurz-Locator (`channel://<nr>:<chUuid>`) und fällt als letzte Stufe
     *    auf Programmplatz-Ziffern (`InjectRCKey`) zurück.
     */
    fun zapToChannel(channel: ChannelItem) {
        val (host, clientId) = requirePairedCredentials("ZapToMedia") ?: return
        clearRunningTvAppsState()
        launchGuarded("ZapToMedia", showGlobalBusy = false) {
            val activeClientId = executeChannelZapInternal(host, clientId, channel)
            if (activeClientId != null) {
                delay(350L)
                runCatching { fetchStatusInternal(host, activeClientId) }
            }
        }
    }

    /**
     * Schaltet den TV auf den gewünschten Sender um und lädt anschließend direkt das Live-Now/Next-EPG
     * dieses Senders in der Sender-EPG-Vorschau.
     */
    fun zapToChannelAndLoadEpg(channel: ChannelItem) {
        val (host, clientId) = requirePairedCredentials("ZapToMedia") ?: return
        _uiState.update {
            it.copy(
                channelEpgPreview = ChannelEpgPreviewState(
                    channel = channel,
                    isLoading = true,
                    events = emptyList(),
                ),
            )
        }
        viewModelScope.launch {
            val activeClientId = runCatching {
                executeChannelZapInternal(host, clientId, channel)
            }.getOrNull()
            if (activeClientId != null) {
                // Dem TV-Tuner kurz Zeit geben, den EIT-Now/Next-Stream des neuen Senders einzulesen
                delay(1_600L)
                runCatching { fetchStatusInternal(host, activeClientId) }
                openChannelEpgInfo(channel)
            } else {
                _uiState.update {
                    it.copy(
                        channelEpgPreview = ChannelEpgPreviewState(
                            channel = channel,
                            isLoading = false,
                            events = emptyList(),
                            infoNote = "Umschalten auf „${channel.caption}“ wurde vom TV nicht bestätigt.",
                        ),
                    )
                }
            }
        }
    }

    private suspend fun executeChannelZapInternal(
        host: String,
        initialClientId: String,
        channel: ChannelItem,
    ): String? {
        var activeClientId = initialClientId
        val activeView = _uiState.value.selectedChannelListView.trim()
        var targetLocator = channel.locator
            .takeIf { it.isNotBlank() && !isRawChannelUuid(it) }
            ?.let { raw ->
                LoeweSoapClient.rewriteChannelLocatorForList(
                    locator = raw,
                    slotNumber = channel.channelNumber,
                    channelListView = activeView,
                )
            }
        if (targetLocator == null && channel.uuid.isNotBlank()) {
            val detail = runCatching {
                soapClient.getMediaItem(
                    host = host,
                    clientId = activeClientId,
                    mediaItemUuid = channel.uuid,
                )
            }.getOrNull()
            if (detail != null && detail.locator.isNotBlank()) {
                val fixedLocator = LoeweSoapClient.rewriteChannelLocatorForList(
                    locator = detail.locator,
                    slotNumber = channel.channelNumber,
                    channelListView = activeView,
                )
                targetLocator = fixedLocator
                _uiState.update { state ->
                    state.copy(
                        channels = state.channels.copy(
                            items = state.channels.items.map { item ->
                                if (item.uuid == channel.uuid) {
                                    item.copy(
                                        caption = detail.title.takeIf { it.isNotBlank() && !isRawChannelUuid(it) } ?: item.caption,
                                        locator = fixedLocator,
                                        streamingUrl = detail.streamingUrl ?: item.streamingUrl,
                                        thumbnailUrl = detail.thumbnailUrl ?: item.thumbnailUrl,
                                    )
                                } else {
                                    item
                                }
                            },
                        ),
                    )
                }
            }
        }

        if (!targetLocator.isNullOrBlank()) {
            var zapResult = runCatching {
                soapClient.zapToMedia(host = host, clientId = activeClientId, locator = targetLocator, player = 0)
            }.getOrNull()

            // Leere Antwort auf SL420 bedeutet meist abgelaufene ClientId nach TV-Standby/Neustart -> still erneuern!
            if (zapResult == null || !zapResult.success) {
                val refreshed = refreshSessionSilently(host)
                if (!refreshed.isNullOrBlank()) {
                    activeClientId = refreshed
                    zapResult = runCatching {
                        soapClient.zapToMedia(host = host, clientId = activeClientId, locator = targetLocator, player = 0)
                    }.getOrNull()
                }
            }

            // Fallback: Kurz-Locator ohne `:sl...`-Anhang probieren
            if (zapResult == null || !zapResult.success) {
                val shortLocator = buildShortChannelLocator(targetLocator)
                if (shortLocator != null && shortLocator != targetLocator) {
                    zapResult = runCatching {
                        soapClient.zapToMedia(host = host, clientId = activeClientId, locator = shortLocator, player = 0)
                    }.getOrNull()
                }
            }

            if (zapResult != null && zapResult.success) {
                _uiState.update {
                    it.copy(
                        consecutiveTimeouts = 0,
                        infoBanner = "Am TV umgeschaltet auf: ${channel.caption}",
                        error = null,
                    )
                }
                return activeClientId
            }
        }

        // Letzter Fallback: direkte Programmplatz-Ziffern per InjectRCKey
        if (channel.channelNumber != null && channel.channelNumber > 0) {
            val digits = channel.channelNumber.toString()
            for (ch in digits) {
                val code = digitToRcKey(ch) ?: continue
                soapClient.sendRCKeyTap(host = host, clientId = activeClientId, keyCode = code)
            }
            soapClient.sendRCKeyTap(host = host, clientId = activeClientId, keyCode = LoeweRCKeys.OK)
            _uiState.update {
                it.copy(
                    consecutiveTimeouts = 0,
                    infoBanner = "Programmplatz ${channel.channelNumber} (${channel.caption}) an TV gesendet.",
                    error = null,
                )
            }
            return activeClientId
        }

        _uiState.update {
            it.copy(
                error = LoeweUiError(
                    kind = LoeweErrorKind.VALIDATION,
                    message = "TV hat das Umschalten auf „${channel.caption}“ nicht quittiert.",
                    hint = "Bitte unter Setup → Verbindung kurz auf „Koppeln“ tippen oder Roh-XML in Diagnose prüfen.",
                    actionName = "ZapToMedia",
                ),
            )
        }
        return null
    }

    fun openChannelEpgInfo(channel: ChannelItem) {
        val settings = _uiState.value.settings
        val host = settings.effectiveTvIp.trim()
        val clientId = settings.effectiveClientId.orEmpty()
        val hasLocalFallback = externalEpgRepository != null
        if ((host.isBlank() || clientId.isBlank()) && !hasLocalFallback) {
            requirePairedCredentials("GetEpg")
            return
        }
        _uiState.update {
            it.copy(
                channelEpgPreview = ChannelEpgPreviewState(
                    channel = channel,
                    isLoading = true,
                    events = emptyList(),
                ),
            )
        }
        viewModelScope.launch {
            try {
                var activeClientId = clientId
                val epgSource = _uiState.value.settings.epgSource
                val windowHours = _uiState.value.settings.epgCacheHours.coerceIn(6, LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX)
                val perChannelMax = if (windowHours >= LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX) 350 else (windowHours * 2).coerceIn(20, 180)
                val caps = _uiState.value.chassisCapabilities
                val skipTvDb = epgSource.isWebOnly || !caps.supportsEpgDbIterator ||
                    host.isBlank() || activeClientId.isBlank() ||
                    _uiState.value.isUsingOfflineChannels || _uiState.value.consecutiveTimeouts > 0
                var tvUnreachable = skipTvDb || !caps.supportsLegacySoapApi
                var dbEvents: List<EpgEventItem> = emptyList()

                if (!skipTvDb) {
                    // 1. Direktabfrage der internen SL420-EPG-Datenbank (`de.loewe.sl2.epg` per CreateIterator)
                    try {
                        dbEvents = soapClient.getChannelGuideFromTvDb(
                            host = host,
                            clientId = activeClientId,
                            channel = channel,
                            maxItems = perChannelMax,
                            windowHours = windowHours,
                            forceRefresh = false,
                        ).events
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        if (e is LoeweTimeoutException || e is LoeweNetworkException) {
                            tvUnreachable = true
                        }
                    }

                    // Bei leerer Antwort nach TV-Neustart ggf. Session still erneuern und erneut versuchen
                    if (!tvUnreachable && dbEvents.isEmpty() && LoeweSoapClient.parseDvbTriplet(channel.uuid) != null) {
                        val refreshed = refreshSessionSilently(host)
                        if (!refreshed.isNullOrBlank()) {
                            activeClientId = refreshed
                            dbEvents = runCatching {
                                soapClient.getChannelGuideFromTvDb(
                                    host = host,
                                    clientId = activeClientId,
                                    channel = channel,
                                    maxItems = perChannelMax,
                                    windowHours = windowHours,
                                    forceRefresh = true,
                                ).events
                            }.getOrDefault(emptyList())
                        }
                    }
                }

                // 2. Fallback (oder direkt bei Web-EPG-Quelle / unterwegs): freier XMLTV-Puffer
                var events = dbEvents
                if (events.isEmpty() && epgSource != LoeweEpgSource.TV_ONLY) {
                    events = runCatching {
                        externalEpgRepository?.getProgrammesForChannel(
                            channel = channel,
                            maxItems = perChannelMax,
                        ).orEmpty()
                    }.getOrDefault(emptyList())
                }

                // 3. Letzter Fallback: Live-Now/Next nur wenn TV erreichbar ist
                if (events.isEmpty() && !tvUnreachable && host.isNotBlank() && activeClientId.isNotBlank()) {
                    events = runCatching {
                        soapClient.getEpg(
                            host = host,
                            clientId = activeClientId,
                            channelListView = _uiState.value.selectedChannelListView,
                            channelUuid = channel.uuid.takeIf { it.isNotBlank() },
                            channelLocator = channel.locator.takeIf { it.isNotBlank() },
                            maxItems = 10,
                            forceRefresh = true,
                        ).events
                    }.getOrDefault(emptyList())
                        .filter { ev ->
                            ev.locator.isBlank() || channel.locator.isBlank() ||
                                LoeweSoapClient.locatorsMatchSameChannel(ev.locator, channel.locator)
                        }
                }

                val baseEnriched = events.map { ev ->
                    ev.copy(
                        channelName = ev.channelName.ifBlank { channel.caption },
                        channelUuid = ev.channelUuid.ifBlank { channel.uuid },
                        locator = ev.locator.ifBlank { channel.locator },
                    )
                }
                // TV-DB liefert keine Sendungsbilder -> automatisch aus dem Web-EPG-Index anreichern
                val enriched = if (epgSource != LoeweEpgSource.TV_ONLY && externalEpgRepository != null) {
                    runCatching {
                        externalEpgRepository.enrichEventsWithArtwork(
                            events = baseEnriched,
                            allowNetworkLoad = true,
                        )
                    }.getOrDefault(baseEnriched)
                } else {
                    baseEnriched
                }

                val chKey = LoeweSoapClient.extractCanonicalChannelKey(channel.locator.ifBlank { channel.uuid })
                if (enriched.isNotEmpty() && chKey.isNotBlank()) {
                    cacheLiveEpgEvents(chKey, enriched)
                }
                val finalEvents = enriched.ifEmpty {
                    if (chKey.isNotBlank()) getValidCachedEpgForChannel(chKey) else emptyList()
                }

                val infoNote = when {
                    finalEvents.isNotEmpty() -> {
                        val src = finalEvents.first().source.ifBlank { "EPG" }
                        "$src · ${finalEvents.size} Sendungen für ${channel.caption}"
                    }
                    else -> "Für „${channel.caption}“ sind aktuell weder in der TV-Datenbank (de.loewe.sl2.epg) noch im Web-EPG-Puffer Daten verfügbar."
                }
                val canLoadMoreFromProvider = (externalEpgRepository != null && epgSource != LoeweEpgSource.TV_ONLY) ||
                    (!tvUnreachable && host.isNotBlank() && activeClientId.isNotBlank())

                _uiState.update { state ->
                    state.copy(
                        channelEpgPreview = ChannelEpgPreviewState(
                            channel = channel,
                            isLoading = false,
                            isLoadingMore = false,
                            events = finalEvents,
                            visibleCount = minOf(10, finalEvents.size.coerceAtLeast(10)),
                            hasMoreOnProvider = canLoadMoreFromProvider,
                            infoNote = infoNote,
                        ),
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        channelEpgPreview = ChannelEpgPreviewState(
                            channel = channel,
                            isLoading = false,
                            isLoadingMore = false,
                            events = emptyList(),
                            hasMoreOnProvider = false,
                            infoNote = e.message ?: "EPG-Abruf fehlgeschlagen.",
                        ),
                    )
                }
            }
        }
    }

    /**
     * Lädt im EPG-Info-Popup der Senderliste jeweils 10 weitere Sendungen nach –
     * ausdrücklich auch **über das eingestellte Pufferlimit (Stunden/MB) hinaus**,
     * bis beim EPG-Anbieter keine weiteren Daten mehr verfügbar sind.
     */
    fun loadMoreChannelEpgPreview(step: Int = 10) {
        val current = _uiState.value.channelEpgPreview ?: return
        if (current.isLoading || current.isLoadingMore || !current.hasMoreOnProvider) return

        val nextVisible = current.visibleCount + step
        // Falls bereits genügend Sendungen im Speicher liegen, sofort die nächsten 10 einblenden
        if (current.events.size >= nextVisible) {
            _uiState.update { state ->
                val cur = state.channelEpgPreview ?: return@update state
                state.copy(channelEpgPreview = cur.copy(visibleCount = nextVisible))
            }
            return
        }

        val channel = current.channel
        val settings = _uiState.value.settings
        val host = settings.effectiveTvIp.trim()
        val clientId = settings.effectiveClientId.orEmpty()
        val epgSource = settings.epgSource

        _uiState.update { state ->
            val cur = state.channelEpgPreview ?: return@update state
            state.copy(channelEpgPreview = cur.copy(isLoadingMore = true))
        }

        viewModelScope.launch {
            try {
                val requestLimit = nextVisible + 30
                val collected = mutableListOf<EpgEventItem>()
                collected.addAll(current.events)

                // 1. TV-EPG-Datenbank mit erweitertem Zeitfenster (bis 14 Tage) abfragen
                if (epgSource != LoeweEpgSource.EPGSHARE01_DACH &&
                    epgSource != LoeweEpgSource.OPEN_EPG_DE &&
                    host.isNotBlank() &&
                    clientId.isNotBlank() &&
                    !_uiState.value.isTvLikelyAwayOrOffline
                ) {
                    val tvExtended = runCatching {
                        soapClient.getChannelGuideFromTvDb(
                            host = host,
                            clientId = clientId,
                            channel = channel,
                            maxItems = requestLimit,
                            windowHours = 336,
                            forceRefresh = true,
                        ).events
                    }.getOrDefault(emptyList())
                    collected.addAll(tvExtended)
                }

                // 2. Externen EPG-Anbieter OHNE Pufferlimit-Beschränkung für diesen Sender abfragen
                if (epgSource != LoeweEpgSource.TV_ONLY && externalEpgRepository != null) {
                    val webExtended = runCatching {
                        externalEpgRepository.getExtendedProgrammesForChannel(
                            channel = channel,
                            maxItems = requestLimit + 40,
                        )
                    }.getOrDefault(emptyList())
                    collected.addAll(webExtended)
                }

                val merged = collected
                    .map { ev ->
                        ev.copy(
                            channelName = ev.channelName.ifBlank { channel.caption },
                            channelUuid = ev.channelUuid.ifBlank { channel.uuid },
                            locator = ev.locator.ifBlank { channel.locator },
                        )
                    }
                    .distinctBy { ev ->
                        "${ev.startTimeEpochSeconds ?: ev.startTimeRaw}|${ev.title.lowercase().trim()}"
                    }
                    .sortedBy { it.startTimeEpochSeconds ?: Long.MAX_VALUE }

                val grew = merged.size > current.events.size
                val targetVisible = minOf(nextVisible, merged.size)
                val stillHasMore = merged.size > targetVisible || (grew && merged.size >= nextVisible)

                _uiState.update { state ->
                    val cur = state.channelEpgPreview ?: return@update state
                    if (cur.channel.uuid != channel.uuid && cur.channel.caption != channel.caption) return@update state
                    state.copy(
                        channelEpgPreview = cur.copy(
                            isLoadingMore = false,
                            events = merged,
                            visibleCount = targetVisible.coerceAtLeast(cur.visibleCount),
                            hasMoreOnProvider = stillHasMore,
                            infoNote = "${merged.size} Sendungen geladen für ${channel.caption}",
                        ),
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                _uiState.update { state ->
                    val cur = state.channelEpgPreview ?: return@update state
                    state.copy(
                        channelEpgPreview = cur.copy(
                            isLoadingMore = false,
                            hasMoreOnProvider = false,
                        ),
                    )
                }
            }
        }
    }

    fun dismissChannelEpgInfo() {
        _uiState.update { it.copy(channelEpgPreview = null) }
    }

    fun loadEpg(
        channelListView: String = _uiState.value.selectedChannelListView,
        channelUuid: String? = null,
        channelLocator: String? = null,
        forceRefresh: Boolean = false,
    ) {
        val settings = _uiState.value.settings
        val host = settings.effectiveTvIp.trim()
        val clientId = settings.effectiveClientId.orEmpty()
        val canUseOfflineWeb = _uiState.value.channels.items.isNotEmpty() && externalEpgRepository != null
        if ((host.isBlank() || clientId.isBlank()) && !canUseOfflineWeb) {
            requirePairedCredentials("GetEpg")
            return
        }
        val targetKey = "$host|$channelListView|${channelUuid.orEmpty()}|${channelLocator.orEmpty()}"
        // Single-Flight-Entprellung: läuft bereits ein identischer EPG-Aufbau (z. B. Erstinitialisierung),
        // keinen zweiten parallelen Job anstoßen, der die Lade-Buddy-Animation ständig neu triggert.
        if (!forceRefresh && _uiState.value.epg.isLoading && activeEpgLoadTargetKey == targetKey) {
            return
        }
        epgLoadJob?.cancel()
        epgLoadJob = viewModelScope.launch {
            try {
                loadEpgInternal(
                    host = host,
                    clientId = clientId,
                    channelListView = channelListView,
                    channelUuid = channelUuid,
                    channelLocator = channelLocator,
                    forceRefresh = forceRefresh,
                    preferOfflineWebOnly = host.isBlank() || clientId.isBlank(),
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                handleError("GetEpg", t)
            }
        }
    }

    private suspend fun loadEpgInternal(
        host: String,
        clientId: String,
        channelListView: String,
        channelUuid: String?,
        channelLocator: String?,
        forceRefresh: Boolean,
        preferOfflineWebOnly: Boolean = false,
    ) {
        val targetKey = "$host|$channelListView|${channelUuid.orEmpty()}|${channelLocator.orEmpty()}"
        if (!forceRefresh && _uiState.value.epg.isLoading && activeEpgLoadTargetKey == targetKey) {
            return
        }
        val mySeq = ++activeEpgLoadSeq
        activeEpgLoadTargetKey = targetKey
        _uiState.update { it.copy(epg = it.epg.copy(isLoading = true)) }
        try {
            val settings = _uiState.value.settings
            val maxChannels = settings.epgCacheMaxChannels.coerceIn(5, LoeweStoredSettings.MAX_EPG_CHANNELS)
            val windowHours = settings.epgCacheHours.coerceIn(6, LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX)
            val epgSource = settings.epgSource
            // Genügend Sendungen pro Sender abrufen, um volle Zeitvorschau (12h bis Max. Anbieter) abzudecken
            val perChannelEvents = if (windowHours >= LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX) {
                350
            } else {
                (windowHours * 2).coerceIn(18, 180)
            }
            externalEpgRepository?.updateLimits(
                maxCacheMb = settings.epgCacheMaxMb,
                windowHours = windowHours,
                source = epgSource,
            )

            var activeClientId = clientId
            val knownChannels = _uiState.value.channels.items.filterNot { it.isExternalInput }

            val matchedChannel = knownChannels.firstOrNull { ch ->
                (!channelUuid.isNullOrBlank() && ch.uuid == channelUuid) ||
                    (!channelLocator.isNullOrBlank() && LoeweSoapClient.locatorsMatchSameChannel(ch.locator, channelLocator))
            }

            val collected = mutableListOf<EpgEventItem>()
            var usedTvDb = false
            var usedWebEpg = false
            val caps = _uiState.value.chassisCapabilities
            var tvDbUnreachable = preferOfflineWebOnly || epgSource.isWebOnly || !caps.supportsEpgDbIterator ||
                host.isBlank() || activeClientId.isBlank() ||
                (_uiState.value.isUsingOfflineChannels && _uiState.value.consecutiveTimeouts > 0)

            if (matchedChannel != null) {
                // Einzelner Sender: TV-Datenbank (de.loewe.sl2.epg) -> bei Timeout oder Web-Quelle sofort Web-EPG-Puffer
                var tvGuide: List<EpgEventItem> = emptyList()
                if (!tvDbUnreachable) {
                    try {
                        tvGuide = soapClient.getChannelGuideFromTvDb(
                            host = host,
                            clientId = activeClientId,
                            channel = matchedChannel,
                            maxItems = perChannelEvents,
                            windowHours = windowHours,
                            forceRefresh = forceRefresh,
                        ).events
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        if (e is LoeweTimeoutException || e is LoeweNetworkException) {
                            tvDbUnreachable = true
                        }
                    }

                    if (!tvDbUnreachable && tvGuide.isEmpty() && LoeweSoapClient.parseDvbTriplet(matchedChannel.uuid) != null) {
                        refreshSessionSilently(host)?.let { fresh ->
                            activeClientId = fresh
                            tvGuide = runCatching {
                                soapClient.getChannelGuideFromTvDb(
                                    host = host,
                                    clientId = activeClientId,
                                    channel = matchedChannel,
                                    maxItems = perChannelEvents,
                                    windowHours = windowHours,
                                    forceRefresh = true,
                                ).events
                            }.getOrDefault(emptyList())
                        }
                    }
                }

                if (tvGuide.isNotEmpty()) {
                    usedTvDb = true
                    collected.addAll(tvGuide)
                } else if (epgSource != LoeweEpgSource.TV_ONLY) {
                    val ext = runCatching {
                        externalEpgRepository?.getProgrammesForChannel(
                            channel = matchedChannel,
                            forceRefresh = forceRefresh,
                            maxItems = perChannelEvents,
                        ).orEmpty()
                    }.getOrDefault(emptyList())
                    if (ext.isNotEmpty()) {
                        usedWebEpg = true
                        collected.addAll(ext)
                    }
                }
            } else {
                // Alle Sender der aktiven Senderliste (begrenzt durch epgCacheMaxChannels bis 250)
                val targetChannels = knownChannels.take(maxChannels)
                val missingChannels = mutableListOf<ChannelItem>()
                var triedSessionRefresh = false

                if (tvDbUnreachable) {
                    missingChannels.addAll(targetChannels)
                } else {
                    for ((index, ch) in targetChannels.withIndex()) {
                        if (_uiState.value.settings.effectiveTvIp != host) return
                        if (LoeweSoapClient.parseDvbTriplet(ch.uuid) == null) {
                            missingChannels.add(ch)
                            continue
                        }
                        var guide: List<EpgEventItem> = emptyList()
                        try {
                            guide = soapClient.getChannelGuideFromTvDb(
                                host = host,
                                clientId = activeClientId,
                                channel = ch,
                                maxItems = perChannelEvents,
                                windowHours = windowHours,
                                forceRefresh = forceRefresh,
                            ).events
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            // TV unterwegs/Standby nicht erreichbar -> Schleife sofort abbrechen und Rest über Web-EPG laden!
                            if (e is LoeweTimeoutException || e is LoeweNetworkException) {
                                tvDbUnreachable = true
                                missingChannels.addAll(targetChannels.drop(index))
                                break
                            }
                        }

                        if (guide.isEmpty() && !triedSessionRefresh && collected.isEmpty()) {
                            triedSessionRefresh = true
                            refreshSessionSilently(host)?.let { fresh ->
                                activeClientId = fresh
                                guide = runCatching {
                                    soapClient.getChannelGuideFromTvDb(
                                        host = host,
                                        clientId = activeClientId,
                                        channel = ch,
                                        maxItems = perChannelEvents,
                                        windowHours = windowHours,
                                        forceRefresh = true,
                                    ).events
                                }.getOrDefault(emptyList())
                            }
                        }

                        if (guide.isNotEmpty()) {
                            usedTvDb = true
                            // Alle Sendungen innerhalb des gewählten Zeitfensters (12h / 24h / 48h) übernehmen!
                            collected.addAll(guide)
                            val chKey = LoeweSoapClient.extractCanonicalChannelKey(ch.locator.ifBlank { ch.uuid })
                            if (chKey.isNotBlank()) cacheLiveEpgEvents(chKey, guide)
                        } else {
                            missingChannels.add(ch)
                        }
                    }
                }

                // Fehlende Sender (oder komplett bei Web-Quelle / unterwegs) nahtlos aus dem gewählten Web-EPG laden
                if (epgSource != LoeweEpgSource.TV_ONLY && (missingChannels.isNotEmpty() || collected.isEmpty())) {
                    val webChannels = if (missingChannels.isNotEmpty()) missingChannels else targetChannels
                    val webEvents = runCatching {
                        externalEpgRepository?.getProgrammesForChannels(
                            channels = webChannels,
                            forceRefresh = forceRefresh,
                            perChannelLimit = perChannelEvents,
                        ).orEmpty()
                    }.getOrDefault(emptyList())
                    if (webEvents.isNotEmpty()) {
                        usedWebEpg = true
                        collected.addAll(webEvents)
                    }
                }
            }

            // Fallback auf Legacy GetEpg / GetCurrentEvent nur wenn TV erreichbar ist
            if (collected.isEmpty() && !tvDbUnreachable && host.isNotBlank() && activeClientId.isNotBlank()) {
                val legacy = runCatching {
                    soapClient.getEpg(
                        host = host,
                        clientId = activeClientId,
                        channelListView = channelListView.ifBlank { "favlist0" },
                        channelUuid = channelUuid,
                        channelLocator = channelLocator,
                        forceRefresh = forceRefresh,
                    ).events
                }.getOrDefault(emptyList()).map { ev ->
                    val ch = knownChannels.firstOrNull {
                        (ev.channelUuid.isNotBlank() && it.uuid == ev.channelUuid) ||
                            (ev.locator.isNotBlank() && LoeweSoapClient.locatorsMatchSameChannel(it.locator, ev.locator)) ||
                            (ev.channelName.isNotBlank() && it.caption.equals(ev.channelName, ignoreCase = true))
                    } ?: matchedChannel
                    ev.copy(
                        channelName = ev.channelName.ifBlank { ch?.caption.orEmpty() },
                        channelUuid = ev.channelUuid.ifBlank { ch?.uuid.orEmpty() },
                        locator = ev.locator.ifBlank { ch?.locator.orEmpty() },
                        thumbnailUrl = ev.thumbnailUrl ?: ch?.thumbnailUrl,
                    )
                }
                collected.addAll(legacy)
            }

            // Letzter Fallback: aktuelle Sendung aus GetCurrentStatus
            if (collected.isEmpty() && channelUuid.isNullOrBlank() && !tvDbUnreachable && host.isNotBlank() && activeClientId.isNotBlank()) {
                val status = runCatching { soapClient.getCurrentStatus(host, activeClientId) }.getOrNull()
                    ?: _uiState.value.currentStatus
                if (status != null && !status.currentEventTitle.isNullOrBlank()) {
                    collected.add(
                        EpgEventItem(
                            uuid = "current-status-event",
                            title = status.currentEventTitle,
                            channelName = status.serviceName.orEmpty(),
                            locator = status.locator.orEmpty(),
                            isCurrent = true,
                            source = "TV-STATUS",
                        ),
                    )
                }
            }

            val dedupedList = collected
                .distinctBy { "${LoeweSoapClient.extractCanonicalChannelKey(it.locator.ifBlank { it.channelUuid })}|${it.title}|${it.startTimeEpochSeconds}" }
                .sortedWith(
                    compareByDescending<EpgEventItem> { it.isLiveNow }
                        .thenBy { it.startTimeEpochSeconds ?: Long.MAX_VALUE },
                )
            // Sendungsbilder (XMLTV <icon src="..."/>) auch für TV-DB-Einträge zuverlässig anreichern
            val finalList = if (epgSource != LoeweEpgSource.TV_ONLY && externalEpgRepository != null && dedupedList.any { it.thumbnailUrl.isNullOrBlank() }) {
                runCatching {
                    externalEpgRepository?.enrichEventsWithArtwork(
                        events = dedupedList,
                        allowNetworkLoad = true,
                    ) ?: dedupedList
                }.getOrDefault(dedupedList)
            } else {
                dedupedList
            }

            val sourceSummary = when {
                usedTvDb && usedWebEpg -> "TV-EPG-Datenbank + ${epgSource.displayLabel}"
                usedTvDb -> "TV-EPG-Datenbank (de.loewe.sl2.epg · gepuffert)"
                usedWebEpg && epgSource.isWebOnly -> epgSource.displayLabel
                usedWebEpg && tvDbUnreachable -> "${epgSource.displayLabel} (unterwegs · gespeicherte TV-Sendertabelle)"
                usedWebEpg -> "${epgSource.displayLabel} (lokal gepuffert)"
                else -> "Live-TV-Status"
            }
            val listLabel = _uiState.value.channelLists
                .firstOrNull { it.effectiveViewId == channelListView }
                ?.name?.takeIf { it.isNotBlank() }
            val hoursSummary = if (windowHours >= LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX) {
                "Max. Anbieter"
            } else {
                "${windowHours}h"
            }
            val infoMessage = if (finalList.isEmpty()) {
                "Keine EPG-Daten gefunden. Bitte einmal im Heimnetz die Senderliste einlesen und erneut aktualisieren."
            } else {
                buildString {
                    if (listLabel != null) append("$listLabel · ")
                    append("$sourceSummary · ${finalList.size} Sendungen (Limit: $maxChannels Sender / $hoursSummary)")
                }
            }
            val diskSize = externalEpgRepository?.currentCacheSizeBytes() ?: 0L

            if (_uiState.value.settings.effectiveTvIp == host && activeEpgLoadSeq == mySeq) {
                _uiState.update { state ->
                    val loadedLogos = externalEpgRepository?.getCachedStationLogos().orEmpty()
                    state.copy(
                        epg = PagedSectionState(
                            items = finalList,
                            isLoading = false,
                            totalResults = finalList.size,
                            fromCache = !forceRefresh,
                        ),
                        isUsingOfflineChannels = state.isUsingOfflineChannels || (tvDbUnreachable && state.channels.items.isNotEmpty()),
                        epgInfoMessage = infoMessage,
                        epgCacheSizeBytes = diskSize,
                        epgStationLogos = if (loadedLogos.isNotEmpty()) loadedLogos else state.epgStationLogos,
                        consecutiveTimeouts = if (tvDbUnreachable) state.consecutiveTimeouts else 0,
                        error = null,
                    )
                }
            }
        } finally {
            if (activeEpgLoadSeq == mySeq) {
                activeEpgLoadTargetKey = null
                _uiState.update { it.copy(epg = it.epg.copy(isLoading = false)) }
            }
        }
    }

    fun programTimerFromEpg(event: EpgEventItem) {
        val (host, clientId) = requirePairedCredentials("ProgramTimer") ?: return
        val now = System.currentTimeMillis() / 1000L
        val targetLocator = event.locator.ifBlank {
            _uiState.value.channels.items.firstOrNull { ch ->
                (event.channelUuid.isNotBlank() && ch.uuid == event.channelUuid) ||
                    (event.channelName.isNotBlank() && ch.caption.equals(event.channelName, ignoreCase = true))
            }?.locator.orEmpty()
        }.ifBlank {
            _uiState.value.currentStatus?.locator.orEmpty()
        }

        // Wenn kein Locator vorhanden ist, bei laufender Sendung direkt die l2700-hdr REC-Taste (55) senden
        if (targetLocator.isBlank()) {
            if (event.isLiveNow) {
                launchGuarded("Sofortaufnahme", showGlobalBusy = false) {
                    soapClient.sendRCKeyTap(
                        host = host,
                        clientId = clientId,
                        keyCode = LoeweHdrKeys.RECORD,
                        alphabet = LoeweHdrKeys.ALPHABET,
                    )
                    _uiState.update {
                        it.copy(
                            consecutiveTimeouts = 0,
                            infoBanner = "● Sofortaufnahme (l2700-hdr REC) an TV gesendet: ${event.title}",
                            error = null,
                        )
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        error = LoeweUiError(
                            kind = LoeweErrorKind.VALIDATION,
                            message = "Für „${event.title}“ fehlt der Sender-Locator zum Programmieren.",
                            hint = "Bitte zuerst die Senderliste aktualisieren.",
                            actionName = "ProgramTimer",
                        ),
                    )
                }
            }
            return
        }

        val start = if (event.isLiveNow) {
            now
        } else {
            maxOf(event.startTimeEpochSeconds ?: (now + 60L), now + 30L)
        }
        val end = (event.endTimeEpochSeconds ?: (start + (event.durationSeconds ?: 3600L)))
            .coerceAtLeast(start + 120L)

        programTimer(
            ProgramTimerRequest(
                locator = targetLocator,
                title = event.title.ifBlank { event.channelName.ifBlank { "EPG-Aufnahme" } },
                startTimeEpochSeconds = start,
                endTimeEpochSeconds = end,
                recordingType = "default",
                repeatDays = 0,
                sourceUuid = event.channelUuid.takeIf { it.isNotBlank() } ?: event.uuid.takeIf { it.isNotBlank() },
            ),
        )
    }

    fun setVolumeDirect(volume0to100: Int) {
        val (host, clientId) = requirePairedCredentials("SetVolume") ?: return
        val clamped = volume0to100.coerceIn(0, 100)
        // Optimistische UI-Aktualisierung für flüssigen SL420-Schieberegler
        _uiState.update { state ->
            state.copy(
                currentStatus = state.currentStatus?.copy(volume = clamped, isMuted = false),
                volumes = (state.volumes ?: VolumesResult()).copy(masterVolume = clamped, isMuted = false),
            )
        }
        launchGuarded("SetVolume", showGlobalBusy = false) {
            var activeClientId = clientId
            val applied = runCatching {
                soapClient.setVolume(host = host, clientId = activeClientId, volume0to100 = clamped)
            }.getOrNull()
            if (applied == null) {
                refreshSessionSilently(host)?.let { fresh ->
                    activeClientId = fresh
                    soapClient.setVolume(host = host, clientId = activeClientId, volume0to100 = clamped)
                }
            }
        }
    }

    fun zapToMedia(locator: String, label: String? = null, player: Int = 0) {
        val (host, clientId) = requirePairedCredentials("ZapToMedia") ?: return
        if (locator.isBlank()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Locator darf zum Umschalten nicht leer sein.",
                        actionName = "ZapToMedia",
                    ),
                )
            }
            return
        }
        launchGuarded("ZapToMedia", showGlobalBusy = false) {
            clearRunningTvAppsState()
            var activeClientId = clientId
            var result = soapClient.zapToMedia(host = host, clientId = activeClientId, locator = locator, player = player)
            if (!result.success) {
                val refreshed = refreshSessionSilently(host)
                if (!refreshed.isNullOrBlank()) {
                    activeClientId = refreshed
                    result = soapClient.zapToMedia(host = host, clientId = activeClientId, locator = locator, player = player)
                }
            }
            if (!result.success) {
                val shortLocator = buildShortChannelLocator(locator)
                if (shortLocator != null && shortLocator != locator) {
                    result = soapClient.zapToMedia(host = host, clientId = activeClientId, locator = shortLocator, player = player)
                }
            }
            if (result.success) {
                val isDrPlus = locator.startsWith("drplus://", ignoreCase = true)
                _uiState.update {
                    it.copy(
                        consecutiveTimeouts = 0,
                        infoBanner = "Am TV gestartet: ${label?.ifBlank { locator } ?: locator}",
                        error = null,
                    )
                }
                delay(if (isDrPlus) 900L else 350L)
                runCatching { fetchStatusInternal(host, activeClientId) }
            } else {
                _uiState.update {
                    it.copy(
                        error = LoeweUiError(
                            kind = LoeweErrorKind.SOAP_FAULT,
                            message = "TV hat den Umschaltbefehl (${label ?: locator}) nicht bestätigt.",
                            hint = "Falls der TV neu gestartet wurde, bitte unter Setup → Verbindung kurz „Koppeln“ antippen.",
                            actionName = "ZapToMedia",
                        ),
                    )
                }
            }
        }
    }

    /**
     * Löst die Live-TV-Stream-URL (über Direct-URL → `GetMediaItem` → UPnP/DLNA ContentDirectory)
     * auf und öffnet den In-App Media3 ExoPlayer.
     */
    fun streamChannelOnPhone(channel: ChannelItem) {
        resolveAndOpenStream(
            title = channel.caption.ifBlank { "Live TV" },
            subtitle = channel.channelNumber?.let { "Programm $it" }.orEmpty(),
            uuid = channel.uuid,
            locator = channel.locator,
            directUrl = channel.streamingUrl,
            isLive = true,
        )
    }

    /**
     * Löst die DR+-Aufnahme-Stream-URL (über Direct-URL → `GetMediaItem` → UPnP/DLNA ContentDirectory)
     * auf und öffnet den In-App Media3 ExoPlayer.
     */
    fun streamDRPlusOnPhone(item: DRPlusItem) {
        val subtitle = listOfNotNull(
            item.channelName.takeIf { it.isNotBlank() },
            item.startTime.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        resolveAndOpenStream(
            title = item.caption.ifBlank { "DR+ Aufnahme" },
            subtitle = subtitle,
            uuid = item.uuid,
            locator = item.locator,
            directUrl = item.streamingUrl,
            isLive = false,
        )
    }

    fun closeStream() {
        _uiState.update { it.copy(activeStream = null) }
    }

    private fun resolveAndOpenStream(
        title: String,
        subtitle: String,
        uuid: String,
        locator: String,
        directUrl: String?,
        isLive: Boolean,
    ) {
        val (host, clientId) = requirePairedCredentials("Stream") ?: return
        if (_uiState.value.isResolvingStream) return

        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingStream = true, error = null) }
            try {
                val candidateUrls = LinkedHashSet<String>()

                fun addIfHttp(raw: String?) {
                    val clean = raw?.trim().orEmpty()
                    if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
                        candidateUrls.add(clean)
                    }
                }

                // 1. Direkte HTTP-URL am Item (z. B. aus GetDRPlusArchive / GetMediaItem)
                addIfHttp(directUrl)

                // 2. SOAP GetMediaItem (<StreamingUrl> & <OriginalStreamingUrl>)
                if (uuid.isNotBlank() || locator.isNotBlank()) {
                    val details = runCatching {
                        soapClient.getMediaItem(
                            host = host,
                            clientId = clientId,
                            mediaItemUuid = uuid,
                            locator = locator,
                        )
                    }.getOrNull()
                    addIfHttp(details?.streamingUrl)
                    addIfHttp(details?.rawFields?.get("originalstreamingurl"))
                }

                // 3. UPnP / DLNA ContentDirectory (<res> URL) IMMER als bewährten Kandidaten/Fallback mit einsammeln!
                val upnpUrl = runCatching {
                    lanTools.findUpnpStreamUrl(
                        tvIp = host,
                        targetTitle = title,
                        isLiveTv = isLive,
                    )
                }.getOrNull()

                // Falls UPnP eine bewährte DLNA-<res>-URL liefert, diese für DR+ und Live-TV als primär oder Fallback aufnehmen
                val orderedUrls = buildList {
                    if (!upnpUrl.isNullOrBlank()) add(upnpUrl)
                    candidateUrls.forEach { if (it !in this) add(it) }
                }

                if (orderedUrls.isNotEmpty()) {
                    val primaryUrl = orderedUrls.first()
                    val fallbacks = orderedUrls.drop(1)
                    _uiState.update { state ->
                        val updatedDrPlus = if (!isLive && (uuid.isNotBlank() || locator.isNotBlank())) {
                            state.drPlusArchive.copy(
                                items = state.drPlusArchive.items.map { rec ->
                                    if ((uuid.isNotBlank() && rec.uuid == uuid) || (locator.isNotBlank() && rec.locator == locator)) {
                                        rec.copy(streamingUrl = rec.streamingUrl ?: primaryUrl)
                                    } else {
                                        rec
                                    }
                                },
                            )
                        } else {
                            state.drPlusArchive
                        }
                        state.copy(
                            drPlusArchive = updatedDrPlus,
                            activeStream = ActiveStream(
                                title = title,
                                subtitle = subtitle,
                                streamUrl = primaryUrl,
                                fallbackUrls = fallbacks,
                                isLive = isLive,
                                sourceLocator = locator,
                            ),
                            error = null,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            error = LoeweUiError(
                                kind = LoeweErrorKind.NETWORK,
                                message = "Keine HTTP-Stream-URL für „$title“ gefunden.",
                                hint = "Bitte im Loewe TV unter System-Einstellungen → Bedienung → DR+ → „DR+ Streaming“ / „Archiv freigeben“ aktivieren und ggf. Roh-XML im Diagnose-Tab prüfen.",
                                actionName = "Stream",
                            ),
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                handleError("Stream", e)
            } finally {
                _uiState.update { it.copy(isResolvingStream = false) }
            }
        }
    }

    fun loadDRPlusArchive(
        startIndex: Int = 0,
        maxItems: Int = 50,
        forceRefresh: Boolean = false,
    ) {
        val (host, clientId) = requirePairedCredentials("GetDRPlusArchive") ?: return
        launchGuarded(
            actionName = "GetDRPlusArchive",
            showGlobalBusy = false,
            onFinally = {
                _uiState.update { it.copy(drPlusArchive = it.drPlusArchive.copy(isLoading = false)) }
            },
        ) {
            loadDRPlusArchiveInternal(
                host = host,
                clientId = clientId,
                startIndex = startIndex,
                maxItems = maxItems,
                forceRefresh = forceRefresh,
            )
        }
    }

    private suspend fun loadDRPlusArchiveInternal(
        host: String,
        clientId: String,
        startIndex: Int,
        maxItems: Int,
        forceRefresh: Boolean,
    ) {
        val expectedHash = _uiState.value.currentStatus?.drPlusArchiveHash
        val seq = _uiState.value.drPlusArchive.sequenceNumber
        _uiState.update { it.copy(drPlusArchive = it.drPlusArchive.copy(isLoading = true)) }
        try {
            val result = if (startIndex == 0) {
                soapClient.getFullDRPlusArchive(
                    host = host,
                    clientId = clientId,
                    maxTotal = 300,
                    forceRefresh = forceRefresh,
                )
            } else {
                soapClient.getDRPlusArchive(
                    host = host,
                    clientId = clientId,
                    startIndex = startIndex,
                    maxItems = maxItems,
                    sequenceNumber = seq,
                    expectedHash = expectedHash,
                    forceRefresh = forceRefresh,
                )
            }
            if (_uiState.value.settings.effectiveTvIp != host) return
            refreshDrPlusStorageSilently(host)
            _uiState.update { state ->
                val merged = if (startIndex == 0) result.items else state.drPlusArchive.items + result.items
                state.copy(
                    drPlusArchive = PagedSectionState(
                        items = merged,
                        isLoading = false,
                        totalResults = result.totalResults,
                        sequenceNumber = result.sequenceNumber,
                        hash = result.hash ?: expectedHash,
                        fromCache = result.fromCache,
                    ),
                    consecutiveTimeouts = 0,
                    error = null,
                )
            }

            // Hintergrund-Anreicherung mit UPnP-Unterordnern (falls dort weitere Ordner/Aufnahmen oder Thumbnails liegen)
            viewModelScope.launch {
                val upnpDr = runCatching {
                    lanTools.browseUpnpMediaItems(tvIp = host, isLiveTv = false, maxItems = 300)
                }.getOrDefault(emptyList())
                if (upnpDr.isNotEmpty() && _uiState.value.settings.effectiveTvIp == host) {
                    _uiState.update { state ->
                        val existing = state.drPlusArchive.items.toMutableList()
                        val enrichedExisting = existing.map { rec ->
                            val match = upnpDr.firstOrNull { entry ->
                                (!rec.streamingUrl.isNullOrBlank() && entry.streamUrl == rec.streamingUrl) ||
                                    entry.title.equals(rec.caption, ignoreCase = true) ||
                                    entry.title.contains(rec.caption, ignoreCase = true) ||
                                    rec.caption.contains(entry.title, ignoreCase = true)
                            }
                            if (match != null) {
                                rec.copy(
                                    folder = rec.folder.ifBlank { match.folderPath },
                                    thumbnailUrl = rec.thumbnailUrl ?: match.thumbnailUrl,
                                    streamingUrl = rec.streamingUrl ?: match.streamUrl,
                                )
                            } else {
                                rec
                            }
                        }.toMutableList()

                        // Zusätzliche Aufnahmen aus UPnP-Unterordnern anhängen, falls im SOAP-Root nicht enthalten
                        for (entry in upnpDr) {
                            if (entry.isContainer || entry.streamUrl.isNullOrBlank()) continue
                            val alreadyPresent = enrichedExisting.any { rec ->
                                rec.streamingUrl == entry.streamUrl ||
                                    rec.caption.equals(entry.title, ignoreCase = true)
                            }
                            if (!alreadyPresent) {
                                enrichedExisting.add(
                                    DRPlusItem(
                                        uuid = entry.objectId,
                                        folder = entry.folderPath,
                                        caption = entry.title,
                                        locator = "",
                                        streamingUrl = entry.streamUrl,
                                        thumbnailUrl = entry.thumbnailUrl,
                                    ),
                                )
                            }
                        }

                        state.copy(
                            drPlusArchive = state.drPlusArchive.copy(
                                items = enrichedExisting,
                                totalResults = maxOf(state.drPlusArchive.totalResults ?: 0, enrichedExisting.size),
                            ),
                        )
                    }
                }
            }
        } finally {
            _uiState.update { it.copy(drPlusArchive = it.drPlusArchive.copy(isLoading = false)) }
        }
    }

    fun loadTimerList(
        startIndex: Int = 0,
        maxItems: Int = 50,
        forceRefresh: Boolean = false,
    ) {
        val (host, clientId) = requirePairedCredentials("GetTimerList") ?: return
        launchGuarded(
            actionName = "GetTimerList",
            showGlobalBusy = false,
            onFinally = {
                _uiState.update { it.copy(timers = it.timers.copy(isLoading = false)) }
            },
        ) {
            loadTimerListInternal(
                host = host,
                clientId = clientId,
                startIndex = startIndex,
                maxItems = maxItems,
                forceRefresh = forceRefresh,
            )
        }
    }

    private suspend fun loadTimerListInternal(
        host: String,
        clientId: String,
        startIndex: Int,
        maxItems: Int,
        forceRefresh: Boolean,
    ) {
        val expectedHash = _uiState.value.currentStatus?.timerListHash
        val seq = _uiState.value.timers.sequenceNumber
        _uiState.update { it.copy(timers = it.timers.copy(isLoading = true)) }
        try {
            val result = soapClient.getTimerList(
                host = host,
                clientId = clientId,
                startIndex = startIndex,
                maxItems = maxItems,
                sequenceNumber = seq,
                expectedHash = expectedHash,
                forceRefresh = forceRefresh,
            )
            if (_uiState.value.settings.effectiveTvIp != host) return
            _uiState.update { state ->
                val merged = if (startIndex == 0) result.items else state.timers.items + result.items
                state.copy(
                    timers = PagedSectionState(
                        items = merged,
                        isLoading = false,
                        totalResults = result.totalResults,
                        sequenceNumber = result.sequenceNumber,
                        hash = result.hash ?: expectedHash,
                        fromCache = result.fromCache,
                    ),
                    consecutiveTimeouts = 0,
                    error = null,
                )
            }
        } finally {
            _uiState.update { it.copy(timers = it.timers.copy(isLoading = false)) }
        }
    }

    fun programTimer(request: ProgramTimerRequest) {
        val (host, clientId) = requirePairedCredentials("ProgramTimer") ?: return
        launchGuarded("ProgramTimer") {
            var activeClientId = clientId
            var result = soapClient.programTimer(host = host, clientId = activeClientId, request = request)
            if (!result.acknowledged) {
                val refreshed = refreshSessionSilently(host)
                if (!refreshed.isNullOrBlank()) {
                    activeClientId = refreshed
                    result = soapClient.programTimer(host = host, clientId = activeClientId, request = request)
                }
            }
            _uiState.update {
                it.copy(
                    lastProgramTimerResult = result,
                    infoBanner = if (result.acknowledged && !result.hasConflict) {
                        "● Aufnahme-Timer am TV programmiert: ${request.title}"
                    } else {
                        it.infoBanner
                    },
                    consecutiveTimeouts = 0,
                    error = if (!result.acknowledged) {
                        LoeweUiError(
                            kind = LoeweErrorKind.SOAP_FAULT,
                            message = "TV hat ProgramTimer für „${request.title}“ nicht quittiert.",
                            hint = "Bitte prüfen, ob der Sender-Locator gültig ist und der Zeitraum in der Zukunft liegt.",
                            actionName = "ProgramTimer",
                        )
                    } else {
                        null
                    },
                )
            }
            // Timerliste kurz darauf automatisch neu einlesen, damit der neue Timer sofort sichtbar wird
            if (result.acknowledged) {
                delay(800L)
                loadTimerList(startIndex = 0, forceRefresh = true)
            }
        }
    }

    /**
     * Löscht einen Aufnahme-Timer über IP anhand seiner Timer-ID (`EntryUuid`).
     * Gibt bei SL320/SL420-Firmwares ohne SOAP-Delete-Methode einen klaren Hinweis aus,
     * sodass direkt die TV-Timerliste im selben Dialog als Alternative genutzt werden kann.
     */
    fun deleteTimerById(timerUuid: String) {
        val cleanId = timerUuid.trim()
        if (cleanId.isBlank()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Dieser Timer hat keine Timer-ID (EntryUuid).",
                        actionName = "DeleteTimer",
                    ),
                )
            }
            return
        }
        val (host, clientId) = requirePairedCredentials("DeleteTimer") ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(error = null) }
            try {
                var activeCid = clientId
                val res = try {
                    soapClient.deleteTimerById(
                        host = host,
                        clientId = activeCid,
                        timerUuid = cleanId,
                    )
                } catch (firstErr: Exception) {
                    val refreshed = refreshSessionSilently(host)
                    if (!refreshed.isNullOrBlank() && refreshed != activeCid) {
                        activeCid = refreshed
                        soapClient.deleteTimerById(
                            host = host,
                            clientId = activeCid,
                            timerUuid = cleanId,
                        )
                    } else {
                        throw firstErr
                    }
                }
                _uiState.update {
                    it.copy(
                        consecutiveTimeouts = 0,
                        infoBanner = if (res.acceptedByServer) {
                            "✓ Timer (ID $cleanId) per IP gelöscht."
                        } else {
                            "Timer-Löschung (ID $cleanId) vom TV quittiert (${res.rawStatus ?: "ohne Status"})."
                        },
                        error = null,
                    )
                }
                delay(500L)
                loadTimerList(startIndex = 0, forceRefresh = true)
            } catch (fault: LoeweSoapFaultException) {
                val model = _uiState.value.effectiveDeviceInfo.modelName
                _uiState.update {
                    it.copy(
                        infoBanner = "TV ($model) unterstützt kein SOAP-Löschen per Timer-ID ($cleanId): ${fault.fault.faultString.ifBlank { "Aktion nicht im TV-WSDL" }}. Bitte „TV-Timerliste öffnen“ nutzen.",
                        error = null,
                    )
                }
            } catch (err: Exception) {
                handleError("DeleteTimer", err)
            }
        }
    }

    fun deleteTimerExperimental(timerUuid: String) {
        val (host, clientId) = requirePairedCredentials("DeleteTimer") ?: return
        launchGuarded("DeleteTimer") {
            soapClient.deleteTimerExperimental(
                host = host,
                clientId = clientId,
                timerUuid = timerUuid,
            )
            _uiState.update { it.copy(consecutiveTimeouts = 0, error = null) }
            loadTimerList(forceRefresh = true)
        }
    }

    // -------------------------------------------------------------------------
    // DR+ Aufnahme-Detailpopup (EPG-/Sendungsinformationen + TV-/Handy-Wiedergabe)
    // -------------------------------------------------------------------------

    fun openDrPlusDetail(item: DRPlusItem) {
        val rawDesc = item.description.ifBlank {
            item.rawFields.entries.firstOrNull { (k, v) ->
                v.isNotBlank() && (
                    k.contains("description", ignoreCase = true) ||
                        k.contains("longinfo", ignoreCase = true) ||
                        k.contains("shortinfo", ignoreCase = true) ||
                        k.contains("synopsis", ignoreCase = true)
                    )
            }?.value.orEmpty()
        }
        val state = _uiState.value
        val host = state.settings.effectiveTvIp
        val clientId = state.settings.effectiveClientId
        val canEnrich = host.isNotBlank() && !clientId.isNullOrBlank() && item.uuid.isNotBlank()

        _uiState.update {
            it.copy(
                drPlusDetail = DrPlusDetailState(
                    item = item,
                    isLoadingDetails = canEnrich,
                    resolvedDescription = rawDesc,
                    resolvedShortInfo = item.subtitle,
                    resolvedChannelName = item.channelName,
                    resolvedDurationSeconds = item.durationSeconds,
                ),
            )
        }

        if (canEnrich && clientId != null) {
            viewModelScope.launch {
                val details = runCatching {
                    soapClient.getMediaItem(
                        host = host,
                        clientId = clientId,
                        mediaItemUuid = item.uuid,
                    )
                }.getOrNull()
                _uiState.update { cur ->
                    val currentDetail = cur.drPlusDetail
                    if (currentDetail == null || currentDetail.item.uuid != item.uuid) return@update cur
                    val enrichedDesc = details?.description?.takeIf { it.isNotBlank() }
                        ?: details?.shortInfo?.takeIf { it.isNotBlank() && !it.equals(item.caption, ignoreCase = true) }
                        ?: currentDetail.resolvedDescription
                    val enrichedShort = details?.shortInfo?.takeIf { it.isNotBlank() && !it.equals(enrichedDesc, ignoreCase = true) }
                        ?: currentDetail.resolvedShortInfo
                    val enrichedChannel = details?.channelName?.takeIf { it.isNotBlank() }
                        ?: currentDetail.resolvedChannelName
                    val enrichedDuration = details?.durationSeconds?.takeIf { it > 0L }
                        ?: currentDetail.resolvedDurationSeconds
                    cur.copy(
                        drPlusDetail = currentDetail.copy(
                            isLoadingDetails = false,
                            resolvedDescription = enrichedDesc,
                            resolvedShortInfo = enrichedShort,
                            resolvedChannelName = enrichedChannel,
                            resolvedDurationSeconds = enrichedDuration,
                        ),
                    )
                }
            }
        }
    }

    fun dismissDrPlusDetail() {
        _uiState.update { it.copy(drPlusDetail = null) }
    }

    // -------------------------------------------------------------------------
    // DLNA-Streaming, Medien-Browser & MB180-Steuerung (DMS / DMR / SOAP-Test)
    // -------------------------------------------------------------------------

    private fun startBackgroundDlnaPolling() {
        dlnaBackgroundPollJob?.cancel()
        dlnaBackgroundPollJob = viewModelScope.launch {
            delay(1_200L)
            var dlnaTick = 0
            while (isActive) {
                val snap = _uiState.value
                // 1. Alle ~30s (bzw. beim Start) DLNA-Quellen & Zielgeräte im Hintergrund auffrischen
                if (dlnaTick % 2 == 0 && !snap.isDiscoveringDlna) {
                    runCatching {
                        discoverDlnaDevicesInternal(
                            silent = true,
                            preserveBreadcrumb = true,
                        )
                    }
                }
                // 2. Laufenden Renderer-Status (Play/Pause/Lautstärke/Position) kontinuierlich im Hintergrund mitziehen
                val activeRenderer = _uiState.value.selectedDlnaRenderer
                if (activeRenderer != null && !activeRenderer.isDmpClientOnly) {
                    runCatching {
                        val st = dlnaClient.getRendererState(activeRenderer)
                        if (st != null) {
                            _uiState.update { it.copy(dlnaRendererState = st) }
                        }
                    }
                }
                dlnaTick++
                delay((dlnaPollIntervalMs / 2L).coerceAtLeast(8_000L))
            }
        }
    }

    fun setDlnaSearchSubfolders(enabled: Boolean) {
        _uiState.update {
            it.copy(
                dlnaSearchSubfolders = enabled,
                dlnaRecursiveSearchResults = if (!enabled) null else it.dlnaRecursiveSearchResults,
            )
        }
    }

    fun searchDlnaSubfolders(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) {
            clearDlnaSubfolderSearch()
            return
        }
        val server = _uiState.value.selectedDlnaServer ?: return
        val currentFolderId = _uiState.value.dlnaBreadcrumb.lastOrNull()?.first ?: "0"
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingDlnaSubfolders = true) }
            try {
                val hits = dlnaClient.searchDirectoryRecursive(
                    server = server,
                    rootObjectId = currentFolderId,
                    query = clean,
                )
                _uiState.update {
                    it.copy(
                        dlnaRecursiveSearchResults = hits,
                        dlnaStatusMessage = "${hits.size} Treffer für „$clean“ inkl. Unterordnern.",
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                handleError("DLNA Unterordner-Suche", e)
            } finally {
                _uiState.update { it.copy(isSearchingDlnaSubfolders = false) }
            }
        }
    }

    fun clearDlnaSubfolderSearch() {
        _uiState.update { it.copy(dlnaRecursiveSearchResults = null, isSearchingDlnaSubfolders = false) }
    }

    fun discoverDlnaDevices(
        silent: Boolean = false,
        preserveBreadcrumb: Boolean = false,
    ) {
        if (_uiState.value.isDiscoveringDlna) return
        viewModelScope.launch {
            discoverDlnaDevicesInternal(
                silent = silent,
                preserveBreadcrumb = preserveBreadcrumb,
            )
        }
    }

    private suspend fun discoverDlnaDevicesInternal(
        silent: Boolean,
        preserveBreadcrumb: Boolean,
    ) {
        if (_uiState.value.isDiscoveringDlna) return
        _uiState.update {
            it.copy(
                isDiscoveringDlna = true,
                dlnaStatusMessage = if (silent) it.dlnaStatusMessage else null,
                error = if (silent) it.error else null,
            )
        }
        try {
            val prevState = _uiState.value
            val knownIps = prevState.settings.tvProfiles.map { it.ip }
            val found = dlnaClient.discoverDlnaDevices(knownIps = knownIps)
            val servers = found.filter { it.isMediaServer }
            val renderers = found.filter { it.isMediaRenderer || it.isDmpClientOnly }
            val activeIp = prevState.settings.effectiveTvIp

            val prevServer = prevState.selectedDlnaServer
            val rememberedKey = prevState.settings.lastDlnaServerKey.trim()
            val rememberedServer = if (prevServer == null && rememberedKey.isNotBlank()) {
                servers.firstOrNull {
                    it.udn.equals(rememberedKey, ignoreCase = true) ||
                        it.ip.equals(rememberedKey, ignoreCase = true) ||
                        it.friendlyName.equals(rememberedKey, ignoreCase = true)
                }
            } else {
                null
            }
            val rememberedMissing = prevServer == null && rememberedKey.isNotBlank() && rememberedServer == null && servers.isNotEmpty()
            val chosenServer = prevServer?.let { prev ->
                servers.firstOrNull {
                    it.udn == prev.udn ||
                        (it.ip == prev.ip && it.friendlyName.equals(prev.friendlyName, ignoreCase = true))
                } ?: servers.firstOrNull { it.ip == prev.ip }
            } ?: rememberedServer
                ?: servers.firstOrNull { it.isLoewe }
                ?: servers.firstOrNull()

            val chosenRenderer = prevState.selectedDlnaRenderer?.let { prev ->
                renderers.firstOrNull {
                    it.udn == prev.udn ||
                        (it.ip == prev.ip && it.friendlyName.equals(prev.friendlyName, ignoreCase = true))
                } ?: renderers.firstOrNull { it.ip == prev.ip }
            } ?: renderers.firstOrNull { it.ip == activeIp }
                ?: renderers.firstOrNull { it.isMediaRenderer && it.isLoewe }
                ?: renderers.firstOrNull { it.isMb180 }
                ?: renderers.firstOrNull()

            val sameServerKept = prevServer != null && chosenServer != null &&
                (prevServer.udn == chosenServer.udn || prevServer.ip == chosenServer.ip)
            val targetBreadcrumb = if (preserveBreadcrumb && sameServerKept && prevState.dlnaBreadcrumb.isNotEmpty()) {
                prevState.dlnaBreadcrumb
            } else if (chosenServer != null) {
                listOf("0" to chosenServer.friendlyName)
            } else {
                listOf("0" to "Root")
            }

            _uiState.update {
                it.copy(
                    dlnaDevices = found,
                    selectedDlnaServer = chosenServer,
                    selectedDlnaRenderer = chosenRenderer,
                    dlnaStatusMessage = if (silent && found.isEmpty()) {
                        it.dlnaStatusMessage
                    } else if (found.isEmpty()) {
                        "Keine DLNA-Geräte (MediaServer / MediaRenderer / MB180) im WLAN gefunden."
                    } else if (rememberedMissing && chosenServer != null) {
                        "Zuletzt genutzte DLNA-Quelle nicht verfügbar – Fallback auf „${chosenServer.friendlyName}“."
                    } else {
                        "${found.size} DLNA-Gerät(e) gefunden (${servers.size} Server · ${renderers.size} Zielgeräte)."
                    },
                )
            }

            if (chosenServer != null && (!silent || prevState.dlnaEntries.isEmpty() || !sameServerKept)) {
                browseDlnaInternal(
                    server = chosenServer,
                    objectId = targetBreadcrumb.last().first,
                    breadcrumb = targetBreadcrumb,
                )
            }
            if (chosenRenderer != null && chosenRenderer.isMediaRenderer && (!silent || prevState.dlnaRendererState == null)) {
                val state = runCatching { dlnaClient.getRendererState(chosenRenderer) }.getOrNull()
                _uiState.update { it.copy(dlnaRendererState = state) }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (!silent) {
                handleError("DLNA-Suche", e)
            }
        } finally {
            _uiState.update { it.copy(isDiscoveringDlna = false) }
        }
    }

    fun selectDlnaServer(server: DlnaDevice) {
        viewModelScope.launch {
            preferencesStore.saveLastDlnaServerKey(server.udn.ifBlank { server.ip })
            _uiState.update {
                it.copy(
                    selectedDlnaServer = server,
                    dlnaEntries = emptyList(),
                    dlnaBreadcrumb = listOf("0" to server.friendlyName),
                )
            }
            browseDlnaInternal(server, objectId = "0", breadcrumb = listOf("0" to server.friendlyName))
        }
    }

    fun openDlnaContainer(entry: DlnaBrowseEntry) {
        val server = _uiState.value.selectedDlnaServer ?: return
        if (!entry.isContainer) return
        val nextCrumb = _uiState.value.dlnaBreadcrumb + (entry.objectId to entry.title)
        viewModelScope.launch {
            browseDlnaInternal(server, objectId = entry.objectId, breadcrumb = nextCrumb)
        }
    }

    fun navigateDlnaBack() {
        val server = _uiState.value.selectedDlnaServer ?: return
        val crumbs = _uiState.value.dlnaBreadcrumb
        if (crumbs.size <= 1) return
        val parentCrumbs = crumbs.dropLast(1)
        val targetId = parentCrumbs.last().first
        viewModelScope.launch {
            browseDlnaInternal(server, objectId = targetId, breadcrumb = parentCrumbs)
        }
    }

    /**
     * Aktualisiert sowohl alle verfügbaren DLNA-Quellen/Server im Heimnetz als auch den
     * aktuell geöffneten Ordner des gewählten MediaServers.
     */
    fun refreshCurrentDlnaFolder() {
        discoverDlnaDevices(silent = false, preserveBreadcrumb = true)
    }

    fun selectDlnaRenderer(renderer: DlnaDevice) {
        _uiState.update { it.copy(selectedDlnaRenderer = renderer, dlnaRendererState = null) }
        if (!renderer.isMediaRenderer) return
        viewModelScope.launch {
            val state = runCatching { dlnaClient.getRendererState(renderer) }.getOrNull()
            _uiState.update { it.copy(dlnaRendererState = state) }
        }
    }

    fun playDlnaEntryOnPhone(entry: DlnaBrowseEntry) {
        val url = entry.streamUrl?.takeIf { it.isNotBlank() } ?: return
        _uiState.update {
            it.copy(
                activeStream = ActiveStream(
                    title = entry.title.ifBlank { "DLNA Stream" },
                    subtitle = _uiState.value.selectedDlnaServer?.friendlyName.orEmpty(),
                    streamUrl = url,
                    isLive = false,
                    sourceLocator = url,
                ),
                error = null,
            )
        }
    }

    fun castDlnaEntryToRenderer(entry: DlnaBrowseEntry) {
        val renderer = _uiState.value.selectedDlnaRenderer
        val url = entry.streamUrl?.takeIf { it.isNotBlank() }
        if (renderer == null || url == null) {
            _uiState.update {
                it.copy(
                    dlnaStatusMessage = "Bitte zuerst einen DLNA-Renderer (z. B. MB180 oder Loewe TV) auswählen.",
                )
            }
            return
        }
        // MB180 / reine DLNA-Player (DMP) haben keinen AVTransport-Push-Endpunkt:
        // Stream direkt im lokalen DMS bereitstellen & per SSDP bekanntmachen!
        if (renderer.isDmpClientOnly || !renderer.isMediaRenderer) {
            val mime = entry.mimeType.ifBlank { "video/mpeg" }
            val published = localDlnaServer?.addExternalStream(url, entry.title, mime)
            val baseUrl = localDlnaServer?.serverBaseUrl
            val serverName = _uiState.value.localMediaServerName
            val msg = if (published != null) {
                "✓ Für ${renderer.friendlyName} bereitgestellt: Öffne am TV „Media → MediaHome → $serverName → ${entry.title}“."
            } else {
                "${renderer.friendlyName} (DMP): Öffne am TV „Media → MediaHome → $serverName“."
            }
            _uiState.update {
                it.copy(
                    localMediaServerUrl = baseUrl ?: it.localMediaServerUrl,
                    localSharedMedia = localDlnaServer?.sharedItems ?: it.localSharedMedia,
                    dlnaStatusMessage = msg,
                    infoBanner = msg,
                    error = null,
                )
            }
            return
        }
        viewModelScope.launch {
            dlnaClient.castMediaToRenderer(
                renderer = renderer,
                mediaUrl = url,
                title = entry.title,
                mimeType = entry.mimeType.ifBlank { "video/mpeg" },
            ).onSuccess {
                val cleanMime = entry.mimeType.ifBlank { "video/mpeg" }
                val rec = RecentDlnaPlayback(
                    url = url,
                    title = entry.title,
                    mimeType = cleanMime,
                    sourceName = _uiState.value.selectedDlnaServer?.friendlyName ?: renderer.friendlyName,
                    isAudio = cleanMime.startsWith("audio/", ignoreCase = true) ||
                        entry.mediaClass.contains("audio", ignoreCase = true),
                )
                val updatedHistory = playbackHistoryStore?.recordDlna(rec)?.recentDlna
                    ?: de.loewe.remote.data.persistence.PlaybackHistoryJsonCodec.upsertDlna(_uiState.value.recentDlnaPlaybacks, rec)
                _uiState.update {
                    it.copy(
                        activeDlnaCastUrl = url,
                        recentDlnaPlaybacks = updatedHistory,
                        dlnaStatusMessage = "▶ „${entry.title}“ wird auf ${renderer.friendlyName} gestreamt.",
                        infoBanner = "DLNA-Stream gestartet auf ${renderer.friendlyName}: ${entry.title}",
                        error = null,
                    )
                }
                delay(500L)
                refreshDlnaRendererState()
            }.onFailure { err ->
                handleError("DLNA-Cast", err)
            }
        }
    }

    /**
     * **DR+ Follow Me:** Übergibt die aktuell auf dem aktiven Loewe TV laufende DR+-Aufnahme
     * oder den Live-TV-Sender inkl. exakter Wiedergabeposition direkt an ein anderes Zielgerät
     * im Heimnetz (z. B. Reference 85 → bild 7.55 oder MB180 MediaHome).
     */
    fun followMeToTargetTv(targetRenderer: DlnaDevice, pauseSourceTv: Boolean = true) {
        val snap = _uiState.value
        val sourceHost = snap.settings.effectiveTvIp.trim()
        val sourceClientId = snap.settings.effectiveClientId?.trim().orEmpty()
        val status = snap.currentStatus
        if (sourceHost.isBlank()) {
            _uiState.update { it.copy(infoBanner = "Kein aktiver Quell-TV konfiguriert.") }
            return
        }
        viewModelScope.launch {
            try {
                // 1. Aktuelle Stream-URL, Titel & Position (Sekunden) auf dem Quell-TV ermitteln
                var streamUrl: String? = null
                var title = status?.currentEventTitle?.takeIf { it.isNotBlank() }
                    ?: status?.serviceName?.takeIf { it.isNotBlank() }
                    ?: "Loewe TV Stream"
                var resumePosSec = 0L

                if (status?.isDrPlusPlaybackActive == true) {
                    val livePos = runCatching { dlnaClient.fetchTvDrPlusPosition(sourceHost) }.getOrNull()
                    resumePosSec = livePos?.positionSeconds ?: status.drPlusPositionSeconds ?: 0L
                    val trackUri = livePos?.trackUri?.takeIf { it.isNotBlank() } ?: status.drPlusTrackUri.orEmpty()
                    val matchedRec = snap.drPlusArchive.items.firstOrNull { rec ->
                        (trackUri.isNotBlank() && rec.uuid.isNotBlank() && trackUri.contains(rec.uuid, ignoreCase = true)) ||
                            (!status.locator.isNullOrBlank() && rec.locator.equals(status.locator, ignoreCase = true)) ||
                            (!status.currentEventTitle.isNullOrBlank() && rec.caption.equals(status.currentEventTitle, ignoreCase = true))
                    }
                    streamUrl = matchedRec?.streamingUrl?.takeIf { it.isNotBlank() }
                        ?: trackUri.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
                    if (!matchedRec?.caption.isNullOrBlank()) title = matchedRec!!.caption
                } else {
                    val currentSvc = status?.serviceName?.trim().orEmpty()
                    val matchedCh = snap.channels.items.firstOrNull { ch ->
                        (!status?.locator.isNullOrBlank() && ch.locator.equals(status?.locator, ignoreCase = true)) ||
                            (currentSvc.isNotBlank() && ch.caption.equals(currentSvc, ignoreCase = true))
                    }
                    streamUrl = matchedCh?.streamingUrl?.takeIf { it.isNotBlank() }
                    if (streamUrl.isNullOrBlank() && currentSvc.isNotBlank()) {
                        val upnpLive = runCatching {
                            lanTools.browseUpnpMediaItems(tvIp = sourceHost, isLiveTv = true, maxItems = 120)
                        }.getOrDefault(emptyList())
                        streamUrl = upnpLive.firstOrNull {
                            it.title.equals(currentSvc, ignoreCase = true) ||
                                it.title.contains(currentSvc, ignoreCase = true)
                        }?.streamUrl
                    }
                    if (currentSvc.isNotBlank()) title = currentSvc
                }

                if (streamUrl.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            dlnaStatusMessage = "Keine aktive Stream-URL für „$title“ verfügbar (bitte Senderliste/DR+-Archiv laden).",
                            infoBanner = "Follow Me: Für „$title“ konnte keine UPnP-Stream-URL ermittelt werden.",
                        )
                    }
                    return@launch
                }

                // 2. Quell-TV bei Wunsch pausieren (klassisches Loewe DR+ Follow Me)
                if (pauseSourceTv && sourceClientId.isNotBlank()) {
                    runCatching {
                        soapClient.sendRCKeyTap(
                            host = sourceHost,
                            clientId = sourceClientId,
                            keyCode = LoeweHdrKeys.PAUSE,
                            alphabet = LoeweHdrKeys.ALPHABET,
                        )
                    }
                }

                // 3. Zielgerät starten (DMR direkt + Seek auf exakte Position, oder MB180 via lokalem DMS)
                if (targetRenderer.isDmpClientOnly || !targetRenderer.isMediaRenderer) {
                    val published = localDlnaServer?.addExternalStream(streamUrl, "Follow Me: $title", "video/mpeg")
                    val serverName = _uiState.value.localMediaServerName
                    val msg = "✓ Follow Me für ${targetRenderer.friendlyName} bereit: Öffne MediaHome → $serverName → Follow Me: $title"
                    _uiState.update {
                        it.copy(
                            selectedDlnaRenderer = targetRenderer,
                            localMediaServerUrl = localDlnaServer?.serverBaseUrl ?: it.localMediaServerUrl,
                            localSharedMedia = localDlnaServer?.sharedItems ?: it.localSharedMedia,
                            dlnaStatusMessage = msg,
                            infoBanner = if (published != null) msg else "Follow Me: DMS nicht aktiv.",
                            error = null,
                        )
                    }
                    return@launch
                }

                dlnaClient.castMediaToRenderer(
                    renderer = targetRenderer,
                    mediaUrl = streamUrl,
                    title = title,
                    mimeType = "video/mpeg",
                ).onSuccess {
                    if (resumePosSec > 5L) {
                        delay(1_200L)
                        runCatching { dlnaClient.seekRendererToSeconds(targetRenderer, resumePosSec) }
                    }
                    val posLabel = if (resumePosSec > 5L) {
                        val m = resumePosSec / 60L
                        val s = resumePosSec % 60L
                        " ab %02d:%02d".format(m, s)
                    } else {
                        ""
                    }
                    val msg = "✓ DR+ Follow Me: „$title“ läuft auf ${targetRenderer.friendlyName}$posLabel."
                    _uiState.update {
                        it.copy(
                            selectedDlnaRenderer = targetRenderer,
                            dlnaStatusMessage = msg,
                            infoBanner = msg,
                            error = null,
                        )
                    }
                    delay(500L)
                    val st = runCatching { dlnaClient.getRendererState(targetRenderer) }.getOrNull()
                    _uiState.update { it.copy(dlnaRendererState = st) }
                }.onFailure { err ->
                    handleError("DR+ Follow Me", err)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                handleError("DR+ Follow Me", e)
            }
        }
    }

    /** Öffnet einen Loewe DR+ Share Server (z. B. anderen TV im Haus) per 1-Tap im DLNA-Browser. */
    fun openDrPlusShareServer(server: DlnaDevice) {
        selectDlnaServer(server)
        _uiState.update {
            it.copy(infoBanner = "DR+ Share geöffnet: ${server.friendlyName}")
        }
    }

    fun sendDlnaRendererCommand(command: DlnaTransportCommand) {
        val renderer = _uiState.value.selectedDlnaRenderer ?: return
        viewModelScope.launch {
            dlnaClient.sendRendererCommand(renderer, command)
                .onSuccess {
                    val state = runCatching { dlnaClient.getRendererState(renderer) }.getOrNull()
                    _uiState.update {
                        it.copy(
                            dlnaRendererState = state,
                            dlnaStatusMessage = "DLNA ${command.name} an ${renderer.friendlyName} gesendet.",
                            error = null,
                        )
                    }
                }
                .onFailure { err -> handleError("DLNA-${command.name}", err) }
        }
    }

    fun setDlnaRendererVolume(volume0to100: Int) {
        val renderer = _uiState.value.selectedDlnaRenderer ?: return
        val clamped = volume0to100.coerceIn(0, 99)
        val stateSnap = _uiState.value
        val isActiveLoeweTv = renderer.ip.equals(stateSnap.settings.effectiveTvIp, ignoreCase = true) &&
            !stateSnap.settings.effectiveClientId.isNullOrBlank()
        _uiState.update {
            it.copy(
                dlnaRendererState = (it.dlnaRendererState ?: DlnaTransportState()).copy(volume = clamped, muted = false),
                currentStatus = if (isActiveLoeweTv) it.currentStatus?.copy(volume = clamped, isMuted = false) else it.currentStatus,
                volumes = if (isActiveLoeweTv) it.volumes?.copy(masterVolume = clamped, isMuted = false) else it.volumes,
            )
        }
        viewModelScope.launch {
            if (isActiveLoeweTv) {
                val host = stateSnap.settings.effectiveTvIp
                val cid = stateSnap.settings.effectiveClientId!!
                runCatching { soapClient.setVolume(host = host, clientId = cid, volume0to100 = clamped) }
            }
            dlnaClient.setRendererVolume(renderer, clamped)
                .onFailure { err -> if (!isActiveLoeweTv) handleError("DLNA-Volume", err) }
        }
    }

    fun seekDlnaRendererToSeconds(targetSeconds: Int) {
        val renderer = _uiState.value.selectedDlnaRenderer ?: return
        val safeSec = targetSeconds.coerceAtLeast(0)
        viewModelScope.launch {
            dlnaClient.seekRendererToSeconds(renderer, safeSec.toLong())
                .onSuccess {
                    val activeUrl = _uiState.value.activeDlnaCastUrl
                    val durSec = parseHmsToSeconds(_uiState.value.dlnaRendererState?.trackDuration)
                    if (!activeUrl.isNullOrBlank()) {
                        val updated = playbackHistoryStore?.updateDlnaPosition(activeUrl, safeSec, durSec)?.recentDlna
                        if (updated != null) _uiState.update { it.copy(recentDlnaPlaybacks = updated) }
                    }
                    delay(350L)
                    refreshDlnaRendererState()
                }
                .onFailure { err -> handleError("DLNA-Seek", err) }
        }
    }

    /**
     * Nimmt eine der letzten 5 gecachten DLNA-Wiedergaben exakt an der gemerkten Zeitmarke wieder auf.
     * Falls nach dem App-Start noch kein DLNA-Renderer per SSDP ausgewählt wurde, wird automatisch der
     * aktive Loewe TV (DMR Port 1545) als Ziel-Renderer synthetisiert.
     */
    fun resumeRecentDlnaPlayback(entry: RecentDlnaPlayback) {
        val stateSnap = _uiState.value
        val activeHost = stateSnap.settings.effectiveTvIp.trim()
        val renderer = stateSnap.selectedDlnaRenderer?.takeIf { it.isMediaRenderer }
            ?: stateSnap.dlnaDevices.firstOrNull { it.isMediaRenderer && it.ip.equals(activeHost, ignoreCase = true) }
            ?: stateSnap.dlnaDevices.firstOrNull { it.isMediaRenderer }
            ?: activeHost.takeIf { it.isNotBlank() }?.let { host ->
                DlnaDevice(
                    udn = "uuid:loewe-dmr-$host",
                    ip = host,
                    friendlyName = stateSnap.effectiveDeviceInfo.modelName.ifBlank { "Loewe TV ($host)" },
                    manufacturer = "Loewe",
                    modelName = stateSnap.effectiveDeviceInfo.modelName,
                    chassisHint = stateSnap.effectiveDeviceInfo.chassis,
                    avTransportControlUrl = "http://$host:1545/happy/MediaRenderer_AVTransport/control",
                    renderingControlUrl = "http://$host:1545/happy/MediaRenderer_RenderingControl/control",
                    hasSoapPort905 = true,
                )
            }
        if (renderer == null || !renderer.isMediaRenderer) {
            _uiState.update {
                it.copy(infoBanner = "Bitte zuerst einen DLNA-Renderer (z. B. deinen Loewe TV) auswählen.")
            }
            return
        }
        val cleanUrl = entry.url.trim().replace("&amp;", "&")
        val resolvedMime = entry.mimeType.trim().ifBlank {
            when {
                entry.isAudio || cleanUrl.endsWith(".mp3", ignoreCase = true) -> "audio/mpeg"
                cleanUrl.endsWith(".flac", ignoreCase = true) -> "audio/flac"
                cleanUrl.endsWith(".wav", ignoreCase = true) -> "audio/wav"
                cleanUrl.endsWith(".m4a", ignoreCase = true) || cleanUrl.endsWith(".aac", ignoreCase = true) -> "audio/mp4"
                cleanUrl.endsWith(".mkv", ignoreCase = true) -> "video/x-matroska"
                cleanUrl.endsWith(".mp4", ignoreCase = true) || cleanUrl.endsWith(".m4v", ignoreCase = true) -> "video/mp4"
                cleanUrl.endsWith(".avi", ignoreCase = true) -> "video/x-msvideo"
                else -> "video/mpeg"
            }
        }
        val normalizedEntry = entry.copy(url = cleanUrl, mimeType = resolvedMime)
        if (stateSnap.selectedDlnaRenderer == null) {
            _uiState.update { it.copy(selectedDlnaRenderer = renderer) }
        }
        viewModelScope.launch {
            dlnaClient.castMediaToRenderer(
                renderer = renderer,
                mediaUrl = cleanUrl,
                title = entry.title,
                mimeType = resolvedMime,
            ).onSuccess {
                val updatedHistory = playbackHistoryStore?.recordDlna(normalizedEntry)?.recentDlna
                    ?: de.loewe.remote.data.persistence.PlaybackHistoryJsonCodec.upsertDlna(_uiState.value.recentDlnaPlaybacks, normalizedEntry)
                _uiState.update {
                    it.copy(
                        selectedDlnaRenderer = it.selectedDlnaRenderer ?: renderer,
                        activeDlnaCastUrl = cleanUrl,
                        recentDlnaPlaybacks = updatedHistory,
                        dlnaStatusMessage = if (entry.positionSeconds > 2) {
                            "▶ Setze „${entry.title}“ ab ${formatSecondsClock(entry.positionSeconds)} fort…"
                        } else {
                            "▶ Starte „${entry.title}“ auf ${renderer.friendlyName}…"
                        },
                        infoBanner = if (entry.positionSeconds > 2) {
                            "▶ Setze „${entry.title}“ ab ${formatSecondsClock(entry.positionSeconds)} fort"
                        } else {
                            "▶ „${entry.title}“ auf ${renderer.friendlyName} gestartet"
                        },
                    )
                }
                if (entry.positionSeconds > 2) {
                    val targetSec = entry.positionSeconds.toLong()
                    // Auf echten PLAYING-Zustand warten (Filme auf SL420 bleiben oft 2–6 Sek. in TRANSITIONING!)
                    var isPlayingNow = false
                    for (attempt in 0 until 18) {
                        delay(500L)
                        val st = runCatching { dlnaClient.getRendererState(renderer) }.getOrNull()
                        if (st != null && st.transportState.equals("PLAYING", ignoreCase = true)) {
                            isPlayingNow = true
                            break
                        }
                    }
                    if (isPlayingNow) {
                        delay(450L)
                    }
                    var seekResult = dlnaClient.seekRendererToSeconds(renderer, targetSec)
                    delay(900L)
                    // Verifizieren, ob der TV-Renderer wirklich gesprungen ist – sonst 2. Versuch
                    val afterFirst = runCatching { dlnaClient.getRendererState(renderer) }.getOrNull()
                    val posAfterFirst = parseHmsToSeconds(afterFirst?.relTime)
                    if (seekResult.isFailure || kotlin.math.abs(posAfterFirst - entry.positionSeconds) > 15) {
                        delay(800L)
                        seekResult = dlnaClient.seekRendererToSeconds(renderer, targetSec)
                        delay(600L)
                    }
                    val finalState = runCatching { dlnaClient.getRendererState(renderer) }.getOrNull()
                    val finalPos = parseHmsToSeconds(finalState?.relTime)
                    val jumped = kotlin.math.abs(finalPos - entry.positionSeconds) <= 20
                    _uiState.update {
                        it.copy(
                            dlnaRendererState = finalState ?: it.dlnaRendererState,
                            dlnaStatusMessage = if (jumped) {
                                "✓ „${entry.title}“ ab ${formatSecondsClock(entry.positionSeconds)} fortgesetzt."
                            } else {
                                "▶ „${entry.title}“ gestartet (DLNA-Server/Container unterstützt Zeitsprung ggf. nicht)."
                            },
                            infoBanner = if (jumped) {
                                "✓ „${entry.title}“ ab ${formatSecondsClock(entry.positionSeconds)} fortgesetzt."
                            } else {
                                "▶ „${entry.title}“ gestartet – Zeitsprung auf ${formatSecondsClock(entry.positionSeconds)} vom TV/Server nicht bestätigt."
                            },
                        )
                    }
                }
                delay(300L)
                refreshDlnaRendererState()
            }.onFailure { err ->
                handleError("DLNA-Fortsetzen", err)
            }
        }
    }

    fun toggleDlnaRendererMute() {
        val renderer = _uiState.value.selectedDlnaRenderer ?: return
        val nextMute = !(_uiState.value.dlnaRendererState?.muted ?: false)
        viewModelScope.launch {
            dlnaClient.setRendererMute(renderer, nextMute)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            dlnaRendererState = (it.dlnaRendererState ?: DlnaTransportState()).copy(muted = nextMute),
                            dlnaStatusMessage = if (nextMute) "${renderer.friendlyName} stummgeschaltet." else "${renderer.friendlyName} Ton aktiviert.",
                        )
                    }
                    delay(400L)
                    refreshDlnaRendererState()
                }
                .onFailure { err -> handleError("DLNA-Mute", err) }
        }
    }

    fun refreshDlnaRendererState() {
        val renderer = _uiState.value.selectedDlnaRenderer ?: return
        viewModelScope.launch {
            val rawState = runCatching { dlnaClient.getRendererState(renderer) }.getOrNull()
            val curUi = _uiState.value
            val isActiveLoeweTv = renderer.ip.equals(curUi.settings.effectiveTvIp, ignoreCase = true) &&
                !curUi.settings.effectiveClientId.isNullOrBlank()
            val liveTvStatus = if (isActiveLoeweTv) {
                runCatching {
                    soapClient.getCurrentStatus(
                        host = curUi.settings.effectiveTvIp,
                        clientId = curUi.settings.effectiveClientId!!,
                    )
                }.getOrNull()
            } else {
                null
            }
            val syncedVolume = liveTvStatus?.volume
                ?: (if (isActiveLoeweTv) curUi.currentStatus?.volume ?: curUi.volumes?.masterVolume else null)
                ?: rawState?.volume
            val syncedMuted = liveTvStatus?.isMuted ?: rawState?.muted ?: false
            val mergedState = (rawState ?: DlnaTransportState()).copy(
                volume = syncedVolume,
                muted = syncedMuted,
            )

            // Aktuellen Wiedergabezeitpunkt für die 5er-DLNA-Historie automatisch mitschreiben
            val posSec = parseHmsToSeconds(mergedState.relTime)
            val durSec = parseHmsToSeconds(mergedState.trackDuration)
            val activeUrl = curUi.activeDlnaCastUrl ?: mergedState.currentTrackUri?.takeIf { it.startsWith("http") }
            var updatedHistory = curUi.recentDlnaPlaybacks
            if (!activeUrl.isNullOrBlank() && posSec > 0 && mergedState.transportState.equals("PLAYING", ignoreCase = true)) {
                updatedHistory = playbackHistoryStore?.updateDlnaPosition(activeUrl, posSec, durSec)?.recentDlna
                    ?: updatedHistory
            }

            _uiState.update {
                it.copy(
                    dlnaRendererState = mergedState,
                    currentStatus = liveTvStatus ?: it.currentStatus,
                    recentDlnaPlaybacks = updatedHistory,
                )
            }
            pushGlanceWidgetSync()
        }
    }

    fun addDlnaDeviceAsTvProfile(device: DlnaDevice) {
        viewModelScope.launch {
            val existing = _uiState.value.settings.tvProfiles.firstOrNull {
                it.ip.equals(device.ip, ignoreCase = true)
            }
            val resolvedChassis = device.chassisHint.ifBlank {
                if (device.isMb180) "MB180" else existing?.chassis.orEmpty().ifBlank { "DLNA" }
            }
            val profile = existing?.copy(
                chassis = existing.chassis.ifBlank { resolvedChassis },
                modelName = existing.modelName.ifBlank { device.friendlyName },
            ) ?: LoeweTvProfile(
                name = device.friendlyName,
                ip = device.ip,
                chassis = resolvedChassis,
                modelName = device.modelName.ifBlank { device.friendlyName },
            )
            preferencesStore.upsertTvProfile(profile, setActive = true)
            val isNewlyAdded = existing == null
            val supportsSoap = !profile.isMb180 &&
                LoeweChassisCapabilities.forChassis(profile.chassis).supportsLegacySoapApi
            _uiState.update {
                it.copy(
                    infoBanner = if (isNewlyAdded && supportsSoap) {
                        "TV „${profile.displayName}“ ($resolvedChassis · ${device.ip}) gespeichert – Kopplung wird gestartet…"
                    } else {
                        "TV „${profile.displayName}“ ($resolvedChassis · ${device.ip}) gespeichert."
                    },
                    dlnaStatusMessage = "Als TV-Profil gespeichert: ${profile.displayName} ($resolvedChassis).",
                )
            }
            if (isNewlyAdded && supportsSoap && profile.clientId.isNullOrBlank()) {
                autoPairNewlyAddedTv(profile)
            }
        }
    }

    /**
     * Testet gezielt, ob ein MB180 / DLNA-TV auf Loewe SOAP-Befehle (Port 905) reagiert
     * (`GetDeviceData` + optional `RequestAccess`) und meldet ein klares Diagnose-Ergebnis.
     */
    fun testDeviceSoapCompatibility(host: String, deviceLabel: String = host) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    dlnaStatusMessage = "Teste SOAP Port 905 auf $deviceLabel ($cleanHost)…",
                    error = null,
                )
            }
            val deviceDataResult = runCatching {
                soapClient.getDeviceData(host = cleanHost, clientId = null, forceRefresh = true)
            }
            val deviceUuid = preferencesStore.ensureDeviceUuid()
            val accessResult = runCatching {
                soapClient.requestAccess(
                    host = cleanHost,
                    deviceUuid = deviceUuid,
                    deviceName = _uiState.value.settings.deviceName,
                    existingClientId = null,
                )
            }
            val msg = when {
                deviceDataResult.isSuccess || accessResult.isSuccess -> {
                    val data = deviceDataResult.getOrNull()
                    val access = accessResult.getOrNull()
                    "✓ SOAP Port 905 antwortet auf $deviceLabel! " +
                        "Chassis=${data?.chassis?.ifBlank { "—" } ?: "—"}, " +
                        "Access=${access?.accessStatus?.name ?: "—"}, " +
                        "ClientId=${access?.clientId?.ifBlank { "—" } ?: "—"}"
                }
                else -> {
                    val reason = deviceDataResult.exceptionOrNull()?.message
                        ?: accessResult.exceptionOrNull()?.message
                        ?: "keine Antwort"
                    "✗ Kein SOAP-Dienst auf Port 905 bei $deviceLabel ($reason) – Steuerung läuft über DLNA/UPnP (AVTransport & RenderingControl)."
                }
            }
            _uiState.update {
                it.copy(
                    dlnaStatusMessage = msg,
                    infoBanner = msg,
                )
            }
        }
    }

    private suspend fun browseDlnaInternal(
        server: DlnaDevice,
        objectId: String,
        breadcrumb: List<Pair<String, String>>,
    ) {
        _uiState.update { it.copy(isBrowsingDlna = true, dlnaBreadcrumb = breadcrumb) }
        try {
            val items = dlnaClient.browseDirectory(server = server, objectId = objectId, requestedCount = 120)
            _uiState.update {
                it.copy(
                    dlnaEntries = items,
                    isBrowsingDlna = false,
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _uiState.update { it.copy(isBrowsingDlna = false) }
            handleError("DLNA-Browse", e)
        }
    }

    fun addLocalMediaUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val server = localDlnaServer
        if (server == null) {
            _uiState.update {
                it.copy(dlnaStatusMessage = "Lokaler Medienserver ist nicht verfügbar.")
            }
            return
        }
        viewModelScope.launch {
            val updated = server.addLocalUris(uris)
            val baseUrl = server.serverBaseUrl
            _uiState.update {
                it.copy(
                    localSharedMedia = updated,
                    localMediaServerUrl = baseUrl,
                    localMediaServerName = server.serverDisplayName,
                    dlnaStatusMessage = if (baseUrl != null) {
                        "${uris.size} lokale Datei(en) freigegeben · Handy-DLNA-Server aktiv (${server.serverDisplayName})."
                    } else {
                        "Bitte mit dem Heimnetz-WLAN verbinden, um lokale Dateien an den TV zu streamen."
                    },
                    infoBanner = if (baseUrl != null) {
                        "${uris.size} Datei(en) bereit – direkt an SL420 senden oder am MB180 unter MediaHome → ${server.serverDisplayName} abspielen."
                    } else {
                        "Keine lokale WLAN-IP gefunden."
                    },
                )
            }
        }
    }

    fun removeLocalSharedMedia(itemId: String) {
        val server = localDlnaServer ?: return
        val updated = server.removeItem(itemId)
        _uiState.update { it.copy(localSharedMedia = updated) }
    }

    fun clearAllLocalSharedMedia() {
        if (_uiState.value.dlnaSlideshow.isRunning) {
            stopDlnaSlideshow()
        }
        val updated = localDlnaServer?.clearItems().orEmpty()
        _uiState.update {
            it.copy(
                localSharedMedia = updated,
                dlnaStatusMessage = "DMS-Freigabeliste geleert.",
                infoBanner = "Alle lokal freigegebenen Dateien entfernt.",
            )
        }
    }

    fun saveDlnaDmsName(rawName: String) {
        viewModelScope.launch {
            val clean = rawName.trim()
            preferencesStore.saveDlnaDmsName(clean)
            val effective = localDlnaServer?.updateServerDisplayName(clean)
                ?: clean.ifBlank { "Loewe Buddy" }
            _uiState.update {
                it.copy(
                    localMediaServerName = effective,
                    infoBanner = "DLNA MediaServer-Name gespeichert: „$effective“.",
                )
            }
        }
    }

    fun stopLocalDlnaServer() {
        if (_uiState.value.dlnaSlideshow.isRunning) {
            stopDlnaSlideshow()
        }
        localDlnaServer?.stop()
        _uiState.update {
            it.copy(
                localMediaServerUrl = null,
                dlnaStatusMessage = "Lokaler DLNA-Medienserver (DMS) wurde beendet.",
                infoBanner = "DLNA-Medienserver gestoppt.",
            )
        }
    }

    fun announceLocalDlnaServer() {
        val server = localDlnaServer ?: return
        viewModelScope.launch {
            val baseUrl = server.startIfNeeded()
            server.announceSsdpNow()
            _uiState.update {
                it.copy(
                    localMediaServerUrl = baseUrl,
                    localMediaServerName = server.serverDisplayName,
                    infoBanner = if (baseUrl != null) {
                        "Handy-DLNA-Server „${server.serverDisplayName}“ im WLAN angekündigt ($baseUrl)."
                    } else {
                        "Handy-DLNA-Server konnte nicht gestartet werden (WLAN prüfen)."
                    },
                )
            }
        }
    }

    fun playLocalMediaOnPhone(item: LocalSharedMediaItem) {
        _uiState.update {
            it.copy(
                activeStream = ActiveStream(
                    title = item.title,
                    subtitle = "Lokal · ${item.mediaBadge}",
                    streamUrl = item.httpUrl,
                    isLive = false,
                    sourceLocator = item.httpUrl,
                ),
                error = null,
            )
        }
    }

    fun castLocalMediaToRenderer(item: LocalSharedMediaItem) {
        val renderer = _uiState.value.selectedDlnaRenderer
        if (renderer == null) {
            _uiState.update {
                it.copy(infoBanner = "Bitte zuerst ein DLNA-Zielgerät auswählen.")
            }
            return
        }
        if (renderer.isDmpClientOnly || !renderer.isMediaRenderer) {
            localDlnaServer?.announceSsdpNow()
            val serverName = _uiState.value.localMediaServerName
            val msg = "${renderer.friendlyName} ist ein DLNA-Player (DMP): Am TV „Media → MediaHome → $serverName“ öffnen und „${item.title}“ starten."
            _uiState.update { it.copy(dlnaStatusMessage = msg, infoBanner = msg) }
            return
        }
        castDlnaEntryToRenderer(
            DlnaBrowseEntry(
                objectId = item.id,
                title = item.title,
                isContainer = false,
                streamUrl = item.httpUrl,
                mimeType = item.mimeType,
                mediaClass = item.upnpClass,
            ),
        )
    }

    fun castCustomStreamUrl(rawUrl: String, title: String = "") {
        val cleanUrl = rawUrl.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Bitte eine gültige http:// oder https:// Stream-URL eingeben.",
                        actionName = "DLNA-Stream",
                    ),
                )
            }
            return
        }
        val renderer = _uiState.value.selectedDlnaRenderer
        if (renderer == null) {
            _uiState.update {
                it.copy(infoBanner = "Bitte zuerst ein DLNA-Zielgerät (z. B. Reference 85, bild 7.55 oder MB180) auswählen.")
            }
            return
        }
        val mime = when {
            cleanUrl.endsWith(".mp3", ignoreCase = true) -> "audio/mpeg"
            cleanUrl.endsWith(".mp4", ignoreCase = true) -> "video/mp4"
            cleanUrl.endsWith(".jpg", ignoreCase = true) || cleanUrl.endsWith(".jpeg", ignoreCase = true) -> "image/jpeg"
            else -> "video/mpeg"
        }
        castDlnaEntryToRenderer(
            DlnaBrowseEntry(
                objectId = "custom-url",
                title = title.trim().ifBlank { cleanUrl.substringAfterLast('/').ifBlank { "Netzwerk-Stream" } },
                isContainer = false,
                streamUrl = cleanUrl,
                mimeType = mime,
            ),
        )
    }

    fun setDlnaSlideshowInterval(seconds: Int) {
        val clamped = seconds.coerceIn(2, 120)
        _uiState.update { state ->
            state.copy(
                dlnaSlideshow = state.dlnaSlideshow.copy(
                    intervalSeconds = clamped,
                    remainingSeconds = if (state.dlnaSlideshow.isRunning) {
                        state.dlnaSlideshow.remainingSeconds.coerceAtMost(clamped)
                    } else {
                        0
                    },
                ),
            )
        }
    }

    fun setDlnaSlideshowLoop(loop: Boolean) {
        _uiState.update { state ->
            state.copy(dlnaSlideshow = state.dlnaSlideshow.copy(loop = loop))
        }
    }

    /**
     * Startet eine DLNA-Diashow aus den gewählten lokalen Fotos und Videos auf dem aktiven DLNA-Renderer.
     * Fotos werden für `intervalSeconds` angezeigt; Videos werden bis zum Abschluss (bzw. Fallback-Intervall) abgespielt.
     */
    fun startDlnaSlideshow(selectedItemIds: Set<String>? = null) {
        val state = _uiState.value
        val allVisual = state.localSharedMedia.filter {
            it.mimeType.startsWith("image/", ignoreCase = true) ||
                it.mimeType.startsWith("video/", ignoreCase = true)
        }
        val playlist = if (selectedItemIds.isNullOrEmpty()) {
            allVisual
        } else {
            allVisual.filter { it.id in selectedItemIds }
        }
        if (playlist.isEmpty()) {
            _uiState.update {
                it.copy(dlnaStatusMessage = "Bitte zuerst Fotos oder Videos vom Gerät für die Diashow auswählen.")
            }
            return
        }
        val renderer = state.selectedDlnaRenderer
        if (renderer == null) {
            _uiState.update {
                it.copy(dlnaStatusMessage = "Bitte zuerst ein DLNA-Zielgerät (z. B. Loewe TV) auswählen.")
            }
            return
        }
        val server = localDlnaServer
        if (server == null) {
            _uiState.update { it.copy(dlnaStatusMessage = "Lokaler Handy-Medienserver ist nicht verfügbar.") }
            return
        }

        // MB180 (DMP): Dateien per MediaServer bereitstellen und SSDP-Ankündigung senden
        if (renderer.isDmpClientOnly) {
            viewModelScope.launch {
                val baseUrl = server.startIfNeeded()
                server.announceSsdpNow()
                _uiState.update { cur ->
                    cur.copy(
                        localMediaServerUrl = baseUrl,
                        dlnaStatusMessage = "${playlist.size} Dateien für ${renderer.friendlyName} (MediaHome → ${server.serverDisplayName}) als Diashow freigegeben.",
                        infoBanner = "${playlist.size} Fotos/Videos im MB180 MediaHome verfügbar.",
                    )
                }
            }
            return
        }

        slideshowJob?.cancel()
        slideshowStepOverride = null
        slideshowJob = viewModelScope.launch {
            val baseUrl = server.startIfNeeded()
            if (baseUrl == null) {
                _uiState.update {
                    it.copy(dlnaStatusMessage = "Lokaler DLNA-Server konnte nicht gestartet werden (WLAN prüfen).")
                }
                return@launch
            }
            _uiState.update { cur ->
                cur.copy(
                    localMediaServerUrl = baseUrl,
                    dlnaSlideshow = cur.dlnaSlideshow.copy(
                        isRunning = true,
                        isPaused = false,
                        currentIndex = 0,
                        totalCount = playlist.size,
                        targetRendererName = renderer.friendlyName,
                    ),
                )
            }

            var index = 0
            try {
                while (index in playlist.indices) {
                    val item = playlist[index]
                    val mediaUrl = item.httpUrl.takeIf { it.isNotBlank() }
                    if (mediaUrl == null) {
                        index++
                        continue
                    }
                    val isVideo = item.mimeType.startsWith("video/", ignoreCase = true)
                    val intervalSec = _uiState.value.dlnaSlideshow.intervalSeconds.coerceAtLeast(2)

                    _uiState.update { cur ->
                        cur.copy(
                            dlnaSlideshow = cur.dlnaSlideshow.copy(
                                isRunning = true,
                                currentIndex = index,
                                totalCount = playlist.size,
                                currentTitle = item.title,
                                currentIsVideo = isVideo,
                                remainingSeconds = if (isVideo) 0 else intervalSec,
                                targetRendererName = renderer.friendlyName,
                            ),
                            dlnaStatusMessage = "Diashow (${index + 1}/${playlist.size}): ${item.title} → ${renderer.friendlyName}",
                        )
                    }

                    dlnaClient.castMediaToRenderer(
                        renderer = renderer,
                        mediaUrl = mediaUrl,
                        title = item.title,
                        mimeType = item.mimeType,
                    )

                    if (isVideo) {
                        // Video abspielen lassen und Transport-Status abfragen, bis es endet (oder weitergeklickt wird)
                        var elapsedSec = 0
                        var sawPlaying = false
                        val maxVideoSec = 4 * 3600
                        while (elapsedSec < maxVideoSec) {
                            if (slideshowStepOverride != null) break
                            delay(1_000L)
                            if (_uiState.value.dlnaSlideshow.isPaused) continue
                            elapsedSec++
                            if (elapsedSec >= 3 && elapsedSec % 2 == 1) {
                                val transport = runCatching { dlnaClient.getRendererState(renderer) }
                                    .getOrNull()?.transportState?.uppercase().orEmpty()
                                if (transport == "PLAYING" || transport == "TRANSITIONING" || transport == "PAUSED_PLAYBACK") {
                                    sawPlaying = true
                                } else if (sawPlaying && (transport == "STOPPED" || transport == "NO_MEDIA_PRESENT")) {
                                    break
                                } else if (!sawPlaying && elapsedSec >= intervalSec.coerceAtLeast(10)) {
                                    // Renderer meldet keinen Transport-Status -> nach Mindestdauer weiter
                                    break
                                }
                            }
                        }
                    } else {
                        var remaining = _uiState.value.dlnaSlideshow.intervalSeconds.coerceAtLeast(2)
                        while (remaining > 0) {
                            if (slideshowStepOverride != null) break
                            _uiState.update { cur ->
                                cur.copy(dlnaSlideshow = cur.dlnaSlideshow.copy(remainingSeconds = remaining))
                            }
                            delay(1_000L)
                            if (!_uiState.value.dlnaSlideshow.isPaused) {
                                remaining--
                            }
                        }
                    }

                    val manualTarget = slideshowStepOverride
                    slideshowStepOverride = null
                    if (manualTarget != null) {
                        index = ((manualTarget % playlist.size) + playlist.size) % playlist.size
                    } else {
                        index++
                        if (index >= playlist.size && _uiState.value.dlnaSlideshow.loop) {
                            index = 0
                        }
                    }
                }
            } finally {
                _uiState.update { cur ->
                    cur.copy(
                        dlnaSlideshow = cur.dlnaSlideshow.copy(
                            isRunning = false,
                            isPaused = false,
                            remainingSeconds = 0,
                        ),
                    )
                }
            }
        }
    }

    fun toggleDlnaSlideshowPause() {
        val current = _uiState.value.dlnaSlideshow
        if (!current.isRunning) return
        val nextPaused = !current.isPaused
        _uiState.update { it.copy(dlnaSlideshow = it.dlnaSlideshow.copy(isPaused = nextPaused)) }
        if (current.currentIsVideo) {
            sendDlnaRendererCommand(if (nextPaused) DlnaTransportCommand.PAUSE else DlnaTransportCommand.PLAY)
        }
    }

    fun nextDlnaSlide() {
        val current = _uiState.value.dlnaSlideshow
        if (!current.isRunning || current.totalCount <= 1) return
        slideshowStepOverride = current.currentIndex + 1
    }

    fun previousDlnaSlide() {
        val current = _uiState.value.dlnaSlideshow
        if (!current.isRunning || current.totalCount <= 1) return
        slideshowStepOverride = current.currentIndex - 1
    }

    fun stopDlnaSlideshow() {
        slideshowStepOverride = null
        slideshowJob?.cancel()
        slideshowJob = null
        val renderer = _uiState.value.selectedDlnaRenderer
        _uiState.update { cur ->
            cur.copy(
                dlnaSlideshow = cur.dlnaSlideshow.copy(
                    isRunning = false,
                    isPaused = false,
                    remainingSeconds = 0,
                ),
                dlnaStatusMessage = "Diashow beendet.",
            )
        }
        if (renderer != null && renderer.isMediaRenderer) {
            viewModelScope.launch {
                runCatching { dlnaClient.sendRendererCommand(renderer, DlnaTransportCommand.STOP) }
            }
        }
    }

    override fun onCleared() {
        stopStatusPolling()
        headerStatusMonitorJob?.cancel()
        postKeyStatusRefreshJob?.cancel()
        pendingPairingJob?.cancel()
        autoPreloadJob?.cancel()
        channelListSwitchJob?.cancel()
        slideshowJob?.cancel()
        dlnaBackgroundPollJob?.cancel()
        wolPollingJobsByTvId.values.forEach { it.cancel() }
        wolPollingJobsByTvId.clear()
        // Aktiven Hintergrund-DMS NICHT abbrechen, solange der Foreground Service im Hintergrund streamt!
        if (!LoeweDmsForegroundService.isRunningFlow.value) {
            localDlnaServer?.stop()
        }
        super.onCleared()
    }

    // -------------------------------------------------------------------------
    // Interne Hilfsmethoden
    // -------------------------------------------------------------------------

    private suspend fun fetchStatusInternal(host: String, clientId: String) {
        val statusStartMs = System.currentTimeMillis()
        var activeClientId = clientId
        var status = soapClient.getCurrentStatus(host = host, clientId = activeClientId)
        // Auf SL420 liefert eine nach TV-Neustart abgelaufene ClientId ein leeres GetCurrentStatusResponse
        if (status.power.isBlank() && status.locator.isNullOrBlank() && status.fcid == null) {
            val refreshed = refreshSessionSilently(host)
            if (!refreshed.isNullOrBlank()) {
                activeClientId = refreshed
                status = soapClient.getCurrentStatus(host = host, clientId = activeClientId)
            }
        }
        val statusLatencyMs = (System.currentTimeMillis() - statusStartMs).coerceAtLeast(1L)
        // Lautstärke & Mute aktiv über GetVolume/GetVolumes mit abrufen, da GetCurrentStatus diese oft nicht liefert
        val volumes = runCatching { soapClient.getVolumes(host = host, clientId = activeClientId) }.getOrNull()
        // Aktiven PIP-Zustand (Player=1) mit abfragen, sobald der TV eingeschaltet ist
        val rawPip = if (status.isPoweredOn && !status.isStandby) {
            runCatching { soapClient.getCurrentPlayback(host = host, clientId = activeClientId, player = 1) }.getOrNull()
        } else {
            null
        }
        val effectivePip = resolveActivePipStatus(rawPip)
        if (status.isStandby && !status.isPoweredOn) {
            lastClosedPipKey = null
        }
        // Bei aktiver DR+-Wiedergabe exakte Position (RelTime & TrackURI) über Port 1545 AVTransport abfragen
        val drPos = if (status.isDrPlusPlaybackActive) {
            runCatching { dlnaClient.fetchTvDrPlusPosition(host) }.getOrNull()
        } else {
            null
        }
        // Auf SL3xx/SL4xx/SL5xx liefert GetCurrentStatus kein DRPlusRecording-Flag –
        // laufende DR+-Aufnahmen werden zuverlässig über GetTimerList (Attributes Bit 0x80) erkannt.
        val nowMs = System.currentTimeMillis()
        val refreshedTimers = if (nowMs - lastRecordingTimerCheckMs >= 12_000L) {
            lastRecordingTimerCheckMs = nowMs
            runCatching {
                soapClient.getTimerList(
                    host = host,
                    clientId = activeClientId,
                    startIndex = 0,
                    maxItems = 50,
                    forceRefresh = true,
                )
            }.getOrNull()
        } else {
            null
        }
        val capturedAtMs = System.currentTimeMillis()
        _uiState.update { state ->
            val effectiveTimers = refreshedTimers?.items ?: state.timers.items
            val activeRecTimers = effectiveTimers.filter { it.isRecordingNow }
            val isRecordingNow = status.drPlusRecordingActive == true || activeRecTimers.isNotEmpty()
            val activeId = currentProfileStorageKey(state.settings)
            val resolvedServiceName = status.serviceName?.takeIf { it.isNotBlank() }
                ?: run {
                    val key = LoeweSoapClient.extractCanonicalChannelKey(status.locator.orEmpty())
                    state.channels.items.firstOrNull { ch ->
                        val chKey = LoeweSoapClient.extractCanonicalChannelKey(ch.locator.ifBlank { ch.uuid })
                        key.isNotBlank() && chKey == key
                    }?.caption?.takeIf { it.isNotBlank() }
                }
                ?: run {
                    val locLow = status.locator.orEmpty().lowercase(java.util.Locale.ROOT)
                    val hdmi = Regex("hdmi(\\d+)").find(locLow)
                    when {
                        hdmi != null -> "HDMI ${hdmi.groupValues[1]}"
                        locLow.contains(":analog") || locLow.startsWith("av:") -> "AV"
                        locLow.contains(":vga") -> "PC / VGA"
                        else -> null
                    }
                }
            val resolvedPip = effectivePip?.let { p ->
                val pipKey = LoeweSoapClient.extractCanonicalChannelKey(p.locator.orEmpty())
                val pipName = p.serviceName?.takeIf { it.isNotBlank() }
                    ?: state.channels.items.firstOrNull { ch ->
                        val chKey = LoeweSoapClient.extractCanonicalChannelKey(ch.locator.ifBlank { ch.uuid })
                        pipKey.isNotBlank() && chKey == pipKey
                    }?.caption?.takeIf { it.isNotBlank() }
                    ?: state.pipStatus?.takeIf {
                        LoeweSoapClient.extractCanonicalChannelKey(it.locator.orEmpty()) == pipKey
                    }?.serviceName
                p.copy(serviceName = pipName)
            }
            val effectiveStatus = status.copy(serviceName = resolvedServiceName)
            val reachInfo = when {
                isRecordingNow -> TvReachabilityInfo(
                    state = TvReachabilityState.ONLINE,
                    label = "● AUFNAHME",
                    detail = activeRecTimers.firstOrNull()?.title?.takeIf { it.isNotBlank() }
                        ?: effectiveStatus.serviceName.orEmpty(),
                    updatedAtMs = capturedAtMs,
                )
                effectiveStatus.isDrPlusPlaybackActive -> TvReachabilityInfo(
                    state = TvReachabilityState.ONLINE,
                    label = "▶ DR+",
                    detail = effectiveStatus.currentEventTitle ?: effectiveStatus.serviceName.orEmpty(),
                    updatedAtMs = capturedAtMs,
                )
                state.activeTvDlnaPlayback?.isActivePlayback == true -> TvReachabilityInfo(
                    state = TvReachabilityState.ONLINE,
                    label = "▶ DLNA",
                    detail = state.activeTvDlnaPlayback.currentTrackTitle.ifBlank { "DLNA-Wiedergabe" },
                    updatedAtMs = capturedAtMs,
                )
                effectiveStatus.isStandby && !effectiveStatus.isPoweredOn -> TvReachabilityInfo(
                    state = TvReachabilityState.STANDBY,
                    label = "STANDBY",
                    updatedAtMs = capturedAtMs,
                )
                effectiveStatus.isRadioMode -> TvReachabilityInfo(
                    state = TvReachabilityState.ONLINE,
                    label = effectiveStatus.serviceName?.takeIf { it.isNotBlank() }?.let { "RADIO · $it" } ?: "RADIO",
                    detail = effectiveStatus.currentEventTitle.orEmpty(),
                    updatedAtMs = capturedAtMs,
                )
                else -> TvReachabilityInfo(
                    state = TvReachabilityState.ONLINE,
                    label = effectiveStatus.serviceName?.takeIf { it.isNotBlank() } ?: "TV EIN",
                    detail = effectiveStatus.currentEventTitle.orEmpty(),
                    updatedAtMs = capturedAtMs,
                )
            }
            val smoothedLatency = state.connectionQuality.latencyMs?.let { prev ->
                ((prev * 3L) + statusLatencyMs) / 4L
            } ?: statusLatencyMs
            val nextQualityLevel = evaluateConnectionQuality(
                latencyMs = smoothedLatency,
                consecutiveTimeouts = 0,
                reachabilityState = reachInfo.state,
                hasHost = true,
            )
            state.copy(
                currentStatus = effectiveStatus.copy(
                    volume = volumes?.masterVolume ?: effectiveStatus.volume,
                    isMuted = volumes?.isMuted ?: effectiveStatus.isMuted,
                    drPlusRecordingActive = isRecordingNow,
                    currentEventDurationSeconds = effectiveStatus.currentEventDurationSeconds ?: drPos?.durationSeconds,
                    drPlusPositionSeconds = drPos?.positionSeconds ?: effectiveStatus.drPlusPositionSeconds,
                    drPlusPositionCapturedAtMs = if (drPos != null) capturedAtMs else effectiveStatus.drPlusPositionCapturedAtMs,
                    drPlusTrackUri = drPos?.trackUri?.takeIf { it.isNotBlank() } ?: effectiveStatus.drPlusTrackUri,
                ),
                pipStatus = if (rawPip != null || effectiveStatus.isStandby) resolvedPip else state.pipStatus,
                volumes = volumes ?: state.volumes,
                activeTvDlnaPlayback = if (status.isStandby || status.isDrPlusPlaybackActive) null else state.activeTvDlnaPlayback,
                timers = if (refreshedTimers != null) {
                    state.timers.copy(
                        items = refreshedTimers.items,
                        totalResults = refreshedTimers.totalResults ?: refreshedTimers.items.size,
                        sequenceNumber = refreshedTimers.sequenceNumber,
                        hash = refreshedTimers.hash,
                        fromCache = refreshedTimers.fromCache,
                    )
                } else {
                    state.timers
                },
                tvReachabilityById = if (activeId.isNotBlank()) {
                    state.tvReachabilityById + (activeId to reachInfo)
                } else {
                    state.tvReachabilityById
                },
                connectionQuality = state.connectionQuality.copy(
                    level = nextQualityLevel,
                    latencyMs = smoothedLatency,
                    lastCheckedAtMs = capturedAtMs,
                ),
                consecutiveTimeouts = 0,
                error = null,
            )
        }
    }

    /**
     * Erneuert eine nach TV-Standby oder Neustart abgelaufene SL420-Session (`ClientId`) still über
     * `RequestAccess` mit der bereits gekoppelten `DeviceUUID` (ohne erneutes Popup am TV).
     */
    private suspend fun refreshSessionSilently(host: String): String? = runCatching {
        val deviceUuid = preferencesStore.ensureDeviceUuid()
        val deviceName = _uiState.value.settings.deviceName
        var result = soapClient.requestAccess(
            host = host,
            deviceUuid = deviceUuid,
            deviceName = deviceName,
            existingClientId = null,
        )
        if (result.clientId.isBlank()) return@runCatching null
        // SL420 meldet beim 1. Re-Handshake kurz "Pending" und schaltet nach ~500-1200ms auf "Accepted" um
        if (result.accessStatus == AccessStatus.PENDING) {
            for (waitMs in listOf(600L, 1_100L, 1_400L)) {
                delay(waitMs)
                val confirm = runCatching {
                    soapClient.requestAccess(
                        host = host,
                        deviceUuid = deviceUuid,
                        deviceName = deviceName,
                        existingClientId = result.clientId,
                    )
                }.getOrNull()
                if (confirm != null && confirm.clientId.isNotBlank()) {
                    result = confirm
                    if (result.accessStatus != AccessStatus.PENDING) break
                }
            }
        }
        if (result.accessStatus == AccessStatus.DENIED || result.accessStatus == AccessStatus.FULL) {
            return@runCatching null
        }
        val currentSettings = _uiState.value.settings
        val isActiveHost = currentSettings.effectiveTvIp.equals(host, ignoreCase = true) ||
            currentSettings.tvProfiles.isEmpty()
        val matchingProfile = currentSettings.tvProfiles.firstOrNull { it.ip.equals(host, ignoreCase = true) }
        if (isActiveHost) {
            preferencesStore.saveClientId(result.clientId)
        } else if (matchingProfile != null) {
            preferencesStore.upsertTvProfile(
                profile = matchingProfile.copy(clientId = result.clientId),
                setActive = false,
            )
        }
        _uiState.update { state ->
            val updatedProfiles = state.settings.tvProfiles.map { p ->
                if (p.ip.equals(host, ignoreCase = true)) p.copy(clientId = result.clientId) else p
            }
            state.copy(
                // Bestehenden Accepted-Status nicht unnötig auf Pending zurückstufen, falls ClientId bereits arbeitet
                pairingStatus = if (isActiveHost && (result.accessStatus == AccessStatus.ACCEPTED || state.pairingStatus == null)) {
                    result.accessStatus
                } else {
                    state.pairingStatus
                },
                settings = state.settings.copy(
                    clientId = if (isActiveHost) result.clientId else state.settings.clientId,
                    tvProfiles = updatedProfiles,
                ),
            )
        }
        result.clientId
    }.getOrNull()

    private fun buildShortChannelLocator(locator: String): String? {
        val parts = locator.split(':')
        // Format: channel://2:ch00f1fbf0-...:sl06412e89-... -> channel://2:ch00f1fbf0-...
        return if (parts.size >= 4 && locator.startsWith("channel://", ignoreCase = true)) {
            parts.take(3).joinToString(":")
        } else {
            null
        }
    }

    private fun cacheLiveEpgEvents(channelKey: String, events: List<EpgEventItem>) {
        if (channelKey.isBlank() || events.isEmpty()) return
        liveEpgCacheByChannelKey.remove(channelKey)
        liveEpgCacheByChannelKey[channelKey] = events
        trimLiveEpgCache(_uiState.value.settings.epgCacheMaxChannels)
    }

    private fun trimLiveEpgCache(maxChannels: Int) {
        val limit = maxChannels.coerceIn(5, 250)
        while (liveEpgCacheByChannelKey.size > limit) {
            val oldest = liveEpgCacheByChannelKey.keys.firstOrNull() ?: break
            liveEpgCacheByChannelKey.remove(oldest)
        }
    }

    private fun currentProfileStorageKey(stored: LoeweStoredSettings): String =
        stored.activeTv?.id?.takeIf { it.isNotBlank() } ?: stored.effectiveTvIp.trim()

    private fun isAlreadyKnownTv(
        tv: DiscoveredLoeweTv,
        profiles: List<LoeweTvProfile>,
    ): Boolean {
        val tvIp = tv.ip.trim()
        val tvMac = tv.macAddress.uppercase().replace(Regex("[^0-9A-F]"), "")
        val tvSerial = tv.serialNumber.trim().takeUnless { isSyntheticUpnpSerial(it) }.orEmpty()
        return profiles.any { profile ->
            val ipMatch = tvIp.isNotBlank() && profile.ip.trim().equals(tvIp, ignoreCase = true)
            val profileMac = profile.macAddress.uppercase().replace(Regex("[^0-9A-F]"), "")
            val macMatch = tvMac.length == 12 && profileMac.length == 12 && tvMac == profileMac
            val profileSerial = profile.serialNumber.trim().takeUnless { isSyntheticUpnpSerial(it) }.orEmpty()
            val serialMatch = tvSerial.isNotBlank() && profileSerial.isNotBlank() &&
                tvSerial.equals(profileSerial, ignoreCase = true)
            ipMatch || macMatch || serialMatch
        }
    }

    private fun getValidCachedEpgForChannel(channelKey: String): List<EpgEventItem> {
        val now = System.currentTimeMillis() / 1000L
        val entries = liveEpgCacheByChannelKey[channelKey].orEmpty()
        return entries.filter { ev ->
            ev.endTimeEpochSeconds == null || ev.endTimeEpochSeconds > now
        }
    }

    private fun getAllValidCachedEpg(): List<EpgEventItem> {
        val now = System.currentTimeMillis() / 1000L
        return liveEpgCacheByChannelKey.values.flatten().filter { ev ->
            ev.endTimeEpochSeconds == null || ev.endTimeEpochSeconds > now
        }
    }

    private suspend fun enrichDeviceDataWithUpnp(host: String, base: DeviceData): DeviceData {
        val cleanBaseSerial = base.serialNumber?.takeUnless { isSyntheticUpnpSerial(it) }
        val needsModel = base.modelName.isNullOrBlank() || base.modelName.equals(base.chassis, ignoreCase = true)
        val needsArticle = base.articleNumber.isNullOrBlank()
        val needsSerial = cleanBaseSerial.isNullOrBlank()
        if (!needsModel && !needsArticle && !needsSerial) return base.copy(serialNumber = cleanBaseSerial)

        val upnp = runCatching { lanTools.fetchUpnpDeviceInfo(host) }.getOrNull()
            ?: return base.copy(serialNumber = cleanBaseSerial)
        val serial = cleanBaseSerial
            ?: upnp.serialNumber.takeIf { it.isNotBlank() && !isSyntheticUpnpSerial(it) }
        val article = base.articleNumber?.ifBlank { null }
            ?: upnp.modelNumber.ifBlank { null }
        val model = base.modelName?.takeIf {
            it.isNotBlank() && !it.equals(base.chassis, ignoreCase = true) && !it.equals("Loewe TV", ignoreCase = true)
        } ?: upnp.resolvedModelName
            ?: base.modelName?.ifBlank { null }
        return base.copy(
            modelName = model,
            articleNumber = article,
            serialNumber = serial,
            deviceName = base.deviceName ?: upnp.friendlyName.ifBlank { null },
        )
    }

    private fun isRawChannelUuid(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return true
        val lower = trimmed.lowercase()
        // Gültige Loewe-URI-Locators (`channel://...`, `dvb://...`, `drplus://...`, `hdmi://...`, `av://...`)
        // sind NIEMALS rohe UUIDs!
        if (lower.contains("://")) return false
        return lower.startsWith("chl0:") ||
            lower.startsWith("chl1:") ||
            lower.startsWith("uuid_") ||
            lower.startsWith("favlist") ||
            (trimmed.length >= 16 && trimmed.contains(':') && !trimmed.contains(' '))
    }

    private fun digitToRcKey(digit: Char): Int? = when (digit) {
        '0' -> LoeweRCKeys.DIGIT_0
        '1' -> LoeweRCKeys.DIGIT_1
        '2' -> LoeweRCKeys.DIGIT_2
        '3' -> LoeweRCKeys.DIGIT_3
        '4' -> LoeweRCKeys.DIGIT_4
        '5' -> LoeweRCKeys.DIGIT_5
        '6' -> LoeweRCKeys.DIGIT_6
        '7' -> LoeweRCKeys.DIGIT_7
        '8' -> LoeweRCKeys.DIGIT_8
        '9' -> LoeweRCKeys.DIGIT_9
        else -> null
    }

    private fun requireHost(actionName: String): String? {
        val host = _uiState.value.settings.effectiveTvIp.trim()
        if (host.isEmpty()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Bitte zuerst einen Loewe TV hinzufügen oder eine IP-Adresse eintragen.",
                        actionName = actionName,
                    ),
                )
            }
            return null
        }
        return host
    }

    private fun requirePairedCredentials(actionName: String): Pair<String, String>? {
        val host = requireHost(actionName) ?: return null
        val clientId = _uiState.value.settings.effectiveClientId
        if (clientId.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.PAIRING_REQUIRED,
                        message = "TV ist noch nicht gekoppelt (ClientId fehlt).",
                        hint = "Bitte zuerst im Tab „Verbindung“ über Koppeln (RequestAccess) autorisieren.",
                        actionName = actionName,
                    ),
                )
            }
            return null
        }
        return host to clientId
    }

    private fun launchGuarded(
        actionName: String,
        showGlobalBusy: Boolean = true,
        onFinally: (() -> Unit)? = null,
        block: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            if (showGlobalBusy) {
                _uiState.update { it.copy(isBusy = true) }
            }
            try {
                block()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                handleError(actionName, e)
            } finally {
                if (showGlobalBusy) {
                    _uiState.update { it.copy(isBusy = false) }
                }
                onFinally?.invoke()
            }
        }
    }

    private var subnetPlausibilityJob: Job? = null

    private fun refreshActiveTvSubnetPlausibility(host: String) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) {
            _uiState.update { it.copy(isActiveTvInLocalWifiSubnet = false) }
            return
        }
        if (!autoPreloadOnStartup && lanTools is LoeweLanTools) return
        subnetPlausibilityJob?.cancel()
        subnetPlausibilityJob = viewModelScope.launch {
            val sameSubnet = runCatching { lanTools.isHostInLocalLanSubnet(cleanHost) }.getOrDefault(false)
            if (_uiState.value.settings.effectiveTvIp.trim().equals(cleanHost, ignoreCase = true)) {
                _uiState.update { it.copy(isActiveTvInLocalWifiSubnet = sameSubnet) }
            }
        }
    }

    private fun handleError(actionName: String, throwable: Throwable) {
        de.loewe.remote.data.diagnostics.LoeweDiagnosticCrashCollector.recordException(
            context = appContextForServices,
            tag = "ViewModel.$actionName",
            throwable = throwable,
        )
        val isTimeout = throwable is LoeweTimeoutException
        val isConnectionFailure = isTimeout || throwable is LoeweNetworkException
        val uiError = when (throwable) {
            is LoeweTimeoutException -> LoeweUiError(
                kind = LoeweErrorKind.TIMEOUT,
                message = "Zeitüberschreitung bei $actionName.",
                hint = "Ist der TV im Standby oder Netzwerk-Standby (Wake-on-LAN) deaktiviert?",
                actionName = actionName,
            )

            is LoewePairingRequiredException -> LoeweUiError(
                kind = LoeweErrorKind.PAIRING_REQUIRED,
                message = throwable.message ?: "Pairing erforderlich.",
                hint = "Bitte RequestAccess ausführen.",
                actionName = actionName,
            )

            is LoeweSoapFaultException -> LoeweUiError(
                kind = LoeweErrorKind.SOAP_FAULT,
                message = throwable.message ?: "SOAP-Fehler vom TV.",
                hint = "Details sind im Roh-XML-Diagnose-Log einsehbar.",
                actionName = actionName,
            )

            is LoeweXmlParseException -> LoeweUiError(
                kind = LoeweErrorKind.PARSE_ERROR,
                message = "Unerwartetes XML-Format von der TV-Firmware (${throwable.message}).",
                hint = "Roh-XML im Diagnose-Log prüfen.",
                actionName = actionName,
            )

            is ExperimentalFeatureDisabledException -> LoeweUiError(
                kind = LoeweErrorKind.EXPERIMENTAL_DISABLED,
                message = throwable.message ?: "Experimentelle Funktion ist deaktiviert.",
                actionName = actionName,
            )

            is LoeweNetworkException -> LoeweUiError(
                kind = LoeweErrorKind.NETWORK,
                message = throwable.message ?: "Netzwerkfehler zum TV.",
                hint = "IP-Adresse, Port 905 und WLAN-Verbindung prüfen.",
                actionName = actionName,
            )

            else -> LoeweUiError(
                kind = LoeweErrorKind.UNKNOWN,
                message = throwable.message ?: "Unbekannter Fehler bei $actionName.",
                actionName = actionName,
            )
        }

        _uiState.update { state ->
            val activeId = currentProfileStorageKey(state.settings)
            val updatedReach = if (isConnectionFailure && activeId.isNotBlank() && state.tvReachabilityById[activeId]?.state != TvReachabilityState.WAKING) {
                state.tvReachabilityById + (
                    activeId to TvReachabilityInfo(
                        state = TvReachabilityState.UNREACHABLE,
                        label = "NICHT ERREICHBAR",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    )
            } else {
                state.tvReachabilityById
            }
            state.copy(
                consecutiveTimeouts = if (isConnectionFailure) state.consecutiveTimeouts + 1 else state.consecutiveTimeouts,
                tvReachabilityById = updatedReach,
                error = uiError,
            )
        }
        if (isConnectionFailure) {
            refreshActiveTvSubnetPlausibility(_uiState.value.settings.effectiveTvIp)
        }
    }

    // -------------------------------------------------------------------------
    // Verbindungsqualitäts-Messung (Status-Popup) & Senderlogo-Editor
    // -------------------------------------------------------------------------

    fun measureConnectionQualityAndRefresh() {
        val state = _uiState.value
        val host = state.settings.effectiveTvIp.trim()
        val activeId = currentProfileStorageKey(state.settings)
        if (host.isBlank()) {
            _uiState.update {
                it.copy(
                    connectionQuality = ConnectionQualityInfo(
                        level = ConnectionQualityLevel.OFFLINE,
                        latencyMs = null,
                        lastCheckedAtMs = System.currentTimeMillis(),
                        isMeasuring = false,
                    ),
                )
            }
            return
        }

        viewModelScope.launch {
            clearReachabilityBackoff(activeId)
            if (_uiState.value.drPlusStorageInfo == null) {
                refreshDrPlusStorageSilently(host)
            }
            _uiState.update { it.copy(connectionQuality = it.connectionQuality.copy(isMeasuring = true)) }
            val startedMs = System.currentTimeMillis()
            val isMb180 = state.effectiveDeviceInfo.chassis.equals("MB180", ignoreCase = true)
            val clientId = state.settings.effectiveClientId

            var measuredMs: Long? = null
            var reachable = false
            var isStandby = false
            var isRecording = false

            if (!isMb180) {
                val deviceResult = runCatching {
                    soapClient.getDeviceData(host = host, clientId = clientId, forceRefresh = true)
                }.getOrNull()
                if (deviceResult != null) {
                    reachable = true
                    measuredMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
                    val enriched = enrichDeviceDataWithUpnp(host, deviceResult)
                    _uiState.update { it.copy(deviceData = enriched, consecutiveTimeouts = 0) }
                    if (!clientId.isNullOrBlank()) {
                        val statusRes = runCatching {
                            val st = soapClient.getCurrentStatus(host = host, clientId = clientId)
                            val vol = runCatching { soapClient.getVolumes(host = host, clientId = clientId) }.getOrNull()
                            val drPos = if (st.isDrPlusPlaybackActive) {
                                runCatching { dlnaClient.fetchTvDrPlusPosition(host) }.getOrNull()
                            } else {
                                null
                            }
                            val timerRes = runCatching {
                                soapClient.getTimerList(
                                    host = host,
                                    clientId = clientId,
                                    startIndex = 0,
                                    maxItems = 50,
                                    forceRefresh = true,
                                )
                            }.getOrNull()
                            if (timerRes != null) {
                                lastRecordingTimerCheckMs = System.currentTimeMillis()
                            }
                            Pair(Triple(st, vol, drPos), timerRes)
                        }.getOrNull()
                        if (statusRes != null) {
                            val (triple, timerRes) = statusRes
                            val (st, vol, drPos) = triple
                            val posCapturedMs = System.currentTimeMillis()
                            val hasActiveRecTimer = (timerRes?.items ?: _uiState.value.timers.items).any { it.isRecordingNow }
                            isStandby = st.isStandby
                            isRecording = st.drPlusRecordingActive == true || hasActiveRecTimer
                            _uiState.update { cur ->
                                cur.copy(
                                    currentStatus = st.copy(
                                        volume = vol?.masterVolume ?: st.volume,
                                        isMuted = vol?.isMuted ?: st.isMuted,
                                        drPlusRecordingActive = isRecording,
                                        currentEventDurationSeconds = st.currentEventDurationSeconds ?: drPos?.durationSeconds,
                                        drPlusPositionSeconds = drPos?.positionSeconds ?: st.drPlusPositionSeconds,
                                        drPlusPositionCapturedAtMs = if (drPos != null) posCapturedMs else st.drPlusPositionCapturedAtMs,
                                        drPlusTrackUri = drPos?.trackUri?.takeIf { it.isNotBlank() } ?: st.drPlusTrackUri,
                                    ),
                                    volumes = vol ?: cur.volumes,
                                    timers = if (timerRes != null) {
                                        cur.timers.copy(
                                            items = timerRes.items,
                                            totalResults = timerRes.totalResults ?: timerRes.items.size,
                                            sequenceNumber = timerRes.sequenceNumber,
                                            hash = timerRes.hash,
                                            fromCache = timerRes.fromCache,
                                        )
                                    } else {
                                        cur.timers
                                    },
                                    consecutiveTimeouts = 0,
                                )
                            }
                        }
                    }
                }
            }

            // Fallback / MB180: direkte TCP-Erreichbarkeits- & Latenzprüfung im Heimnetz
            if (!reachable) {
                val tcpStart = System.currentTimeMillis()
                val tcpOk = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val ports = if (isMb180) listOf(23, 111, 80, 905) else listOf(905, 1543, 80)
                    ports.any { port ->
                        runCatching {
                            java.net.Socket().use { sock ->
                                sock.connect(java.net.InetSocketAddress(host, port), 1_500)
                                true
                            }
                        }.getOrDefault(false)
                    }
                }
                if (tcpOk) {
                    reachable = true
                    measuredMs = (System.currentTimeMillis() - tcpStart).coerceAtLeast(1L)
                }
            }

            val now = System.currentTimeMillis()
            val smoothedMs = measuredMs?.let { recordSmoothedLatency(it) }
            lastPassiveQualityUpdateMs = now
            val reachState = when {
                !reachable -> TvReachabilityState.UNREACHABLE
                isStandby -> TvReachabilityState.STANDBY
                else -> TvReachabilityState.ONLINE
            }
            val reachLabel = when {
                !reachable -> "NICHT ERREICHBAR"
                isRecording -> "● AUFNAHME"
                _uiState.value.currentStatus?.isDrPlusPlaybackActive == true -> "▶ DR+"
                isStandby -> "STANDBY"
                else -> "ONLINE"
            }
            val qualityLevel = evaluateConnectionQuality(
                latencyMs = smoothedMs,
                consecutiveTimeouts = if (reachable) 0 else 2,
                reachabilityState = reachState,
                hasHost = true,
            )

            _uiState.update { cur ->
                val nextReachMap = if (activeId.isNotBlank()) {
                    cur.tvReachabilityById + (
                        activeId to TvReachabilityInfo(
                            state = reachState,
                            label = reachLabel,
                            updatedAtMs = now,
                        )
                        )
                } else {
                    cur.tvReachabilityById
                }
                cur.copy(
                    consecutiveTimeouts = if (reachable) 0 else cur.consecutiveTimeouts.coerceAtLeast(1),
                    tvReachabilityById = nextReachMap,
                    connectionQuality = ConnectionQualityInfo(
                        level = qualityLevel,
                        latencyMs = smoothedMs,
                        lastCheckedAtMs = now,
                        isMeasuring = false,
                    ),
                )
            }
        }
    }

    fun saveCustomChannelLogoFromUri(channelName: String, uri: Uri) {
        val store = customLogoStore ?: return
        viewModelScope.launch {
            runCatching {
                store.saveFromUri(channelName = channelName, uri = uri)
                store.loadAll()
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        customChannelLogos = updated,
                        infoBanner = "Eigenes Logo für „${channelName.trim()}“ gespeichert.",
                        error = null,
                    )
                }
            }.onFailure { err ->
                handleError("Senderlogo speichern", err)
            }
        }
    }

    fun saveCustomChannelLogoFromUrl(channelName: String, imageUrl: String) {
        val store = customLogoStore ?: return
        viewModelScope.launch {
            runCatching {
                store.saveFromUrl(channelName = channelName, imageUrl = imageUrl)
                store.loadAll()
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        customChannelLogos = updated,
                        infoBanner = "Eigenes Logo-Bild für „${channelName.trim()}“ hinterlegt.",
                        error = null,
                    )
                }
            }.onFailure { err ->
                handleError("Senderlogo-URL", err)
            }
        }
    }

    fun removeCustomChannelLogo(channelNameOrKey: String) {
        val store = customLogoStore ?: return
        viewModelScope.launch {
            runCatching {
                store.remove(channelNameOrKey)
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        customChannelLogos = updated,
                        infoBanner = "Standard-Logo für „${channelNameOrKey.trim()}“ wiederhergestellt.",
                        error = null,
                    )
                }
            }
        }
    }

    fun clearAllCustomChannelLogos() {
        val store = customLogoStore ?: return
        viewModelScope.launch {
            runCatching {
                store.clearAll()
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        customChannelLogos = updated,
                        infoBanner = "Alle eigenen Senderlogos zurückgesetzt.",
                        error = null,
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Geräte- & Modellbild-Editor (Setup)
    // -------------------------------------------------------------------------

    fun saveCustomDeviceImageFromUri(modelName: String, uri: Uri) {
        val store = customDeviceImageStore ?: return
        viewModelScope.launch {
            runCatching {
                store.saveFromUri(modelName = modelName, uri = uri)
                store.loadAll()
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        customDeviceImages = updated,
                        infoBanner = "Eigenes Gerätebild für „${modelName.trim()}“ gespeichert.",
                        error = null,
                    )
                }
            }.onFailure { err ->
                handleError("Gerätebild speichern", err)
            }
        }
    }

    fun saveCustomDeviceImageFromUrl(modelName: String, imageUrl: String) {
        val store = customDeviceImageStore ?: return
        viewModelScope.launch {
            runCatching {
                store.saveFromUrl(modelName = modelName, imageUrl = imageUrl)
                store.loadAll()
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        customDeviceImages = updated,
                        infoBanner = "Eigenes Gerätebild (URL) für „${modelName.trim()}“ hinterlegt.",
                        error = null,
                    )
                }
            }.onFailure { err ->
                handleError("Gerätebild-URL", err)
            }
        }
    }

    fun removeCustomDeviceImage(modelNameOrKey: String) {
        val store = customDeviceImageStore ?: return
        viewModelScope.launch {
            runCatching {
                store.remove(modelNameOrKey)
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        customDeviceImages = updated,
                        infoBanner = "Standard-Ansicht für „${modelNameOrKey.trim()}“ wiederhergestellt.",
                        error = null,
                    )
                }
            }
        }
    }

    fun clearAllCustomDeviceImages() {
        val store = customDeviceImageStore ?: return
        viewModelScope.launch {
            runCatching {
                store.clearAll()
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        customDeviceImages = updated,
                        infoBanner = "Alle eigenen Gerätebilder zurückgesetzt.",
                        error = null,
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // TV-Apps (DIAL 2.1 auf Port 3333 + SOAP ZapToApplication) & YouTube-Suche
    // -------------------------------------------------------------------------

    fun refreshTvApps() {
        val host = _uiState.value.settings.effectiveTvIp.trim()
        if (host.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingTvApps = true) }
            try {
                val discovered = tvAppsClient.discoverTvApps(host)
                _uiState.update {
                    it.copy(
                        tvApps = discovered,
                        isLoadingTvApps = false,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingTvApps = false) }
            }
        }
    }

    fun searchYouTubeVideos(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) {
            _uiState.update {
                it.copy(
                    youtubeSearchResults = emptyList(),
                    youtubeSearchQuery = "",
                    youtubeSearchLimit = 8,
                    youtubeCanLoadMore = false,
                    isSearchingYouTube = false,
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearchingYouTube = true,
                    youtubeSearchQuery = clean,
                    youtubeSearchLimit = 8,
                )
            }
            try {
                val results = tvAppsClient.searchYouTube(clean, maxResults = 8)
                _uiState.update {
                    it.copy(
                        youtubeSearchResults = results,
                        youtubeCanLoadMore = results.size >= 8 && LoeweTvAppsClient.extractYouTubeVideoId(clean) == null,
                        isSearchingYouTube = false,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                _uiState.update { it.copy(isSearchingYouTube = false) }
            }
        }
    }

    /** Lädt weitere YouTube-Suchergebnisse zur aktiven Suchanfrage nach (+8 Treffer bis max. 40). */
    fun loadMoreYouTubeResults() {
        val snap = _uiState.value
        val query = snap.youtubeSearchQuery.trim()
        if (query.isBlank() || snap.isSearchingYouTube) return
        val nextLimit = (snap.youtubeSearchLimit + 8).coerceAtMost(40)
        val prevCount = snap.youtubeSearchResults.size
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingYouTube = true) }
            try {
                val results = tvAppsClient.searchYouTube(query, maxResults = nextLimit)
                _uiState.update {
                    it.copy(
                        youtubeSearchResults = results,
                        youtubeSearchLimit = nextLimit,
                        youtubeCanLoadMore = results.size > prevCount && nextLimit < 40,
                        isSearchingYouTube = false,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                _uiState.update { it.copy(isSearchingYouTube = false) }
            }
        }
    }

    /** Verarbeitet einen per Android „Teilen → Loewe Buddy“ empfangenen YouTube-Link. */
    fun handleIncomingSharedText(sharedText: String?, sharedSubject: String? = null) {
        val raw = sharedText?.trim().orEmpty()
        if (raw.isBlank()) return
        val videoId = LoeweTvAppsClient.extractYouTubeVideoId(raw) ?: return
        val startSec = LoeweTvAppsClient.extractYouTubeStartSeconds(raw)
        val cleanTitle = sharedSubject?.trim()
            ?.takeIf { it.isNotBlank() && !it.startsWith("http", ignoreCase = true) }
            ?: "Geteiltes YouTube-Video ($videoId)"
        _uiState.update {
            it.copy(
                pendingSharedYouTube = PendingSharedYouTube(
                    videoId = videoId,
                    title = cleanTitle,
                    startSeconds = startSec,
                    rawUrl = LoeweTvAppsClient.buildYouTubeShareUrl(videoId, startSec),
                ),
            )
        }
    }

    fun dismissPendingSharedYouTube() {
        _uiState.update { it.copy(pendingSharedYouTube = null) }
    }

    /** Führt einen natürlichen deutschen/englischen Sprachbefehl (Mikrofon / Gemini) direkt auf dem aktiven TV aus. */
    fun executeVoiceCommand(spokenText: String) {
        val clean = spokenText.trim()
        if (clean.isBlank()) return
        when (val cmd = de.loewe.remote.data.voice.LoeweVoiceCommandParser.parse(clean)) {
            de.loewe.remote.data.voice.LoeweVoiceCommand.PowerOn -> {
                if (_uiState.value.canControlTv && _uiState.value.consecutiveTimeouts == 0) {
                    sendRCKeyTap(LoeweRCKeys.POWER_ON)
                } else {
                    sendWakeOnLan(powerOnAfterWake = true)
                }
            }
            de.loewe.remote.data.voice.LoeweVoiceCommand.PowerOff -> sendRCKeyTap(LoeweRCKeys.POWER_OFF)
            de.loewe.remote.data.voice.LoeweVoiceCommand.MuteToggle -> sendRCKeyTap(LoeweRCKeys.MUTE)
            is de.loewe.remote.data.voice.LoeweVoiceCommand.SetVolume -> setVolumeDirect(cmd.percent)
            is de.loewe.remote.data.voice.LoeweVoiceCommand.VolumeDelta -> {
                val cur = _uiState.value.currentStatus?.volume ?: _uiState.value.volumes?.masterVolume
                if (cur != null) {
                    val delta = if (cmd.up) cmd.steps * 3 else -cmd.steps * 3
                    setVolumeDirect((cur + delta).coerceIn(0, 99))
                } else {
                    sendRCKeyTap(if (cmd.up) LoeweRCKeys.VOLUME_UP else LoeweRCKeys.VOLUME_DOWN)
                }
            }
            de.loewe.remote.data.voice.LoeweVoiceCommand.ScreenOff -> triggerAudioOnlyMode()
            de.loewe.remote.data.voice.LoeweVoiceCommand.RadioMode -> sendRCKeyTap(LoeweRCKeys.RADIO_MODE)
            is de.loewe.remote.data.voice.LoeweVoiceCommand.SleepTimer -> startSleepTimer(cmd.minutes)
            de.loewe.remote.data.voice.LoeweVoiceCommand.SleepTimerOff -> cancelSleepTimer()
            is de.loewe.remote.data.voice.LoeweVoiceCommand.SearchDrPlus -> {
                _uiState.update {
                    it.copy(
                        pendingDrPlusSearchQuery = cmd.query,
                        pendingWidgetLaunchTarget = "DR_PLUS_SEARCH",
                        infoBanner = "DR+-Suche nach „${cmd.query}“",
                    )
                }
                if (_uiState.value.drPlusArchive.items.isEmpty() && _uiState.value.canControlTv) {
                    loadDRPlusArchive(startIndex = 0, forceRefresh = false)
                }
            }
            is de.loewe.remote.data.voice.LoeweVoiceCommand.SearchDlna -> {
                _uiState.update {
                    it.copy(
                        pendingDlnaSearchQuery = cmd.query,
                        dlnaSearchSubfolders = true,
                        pendingWidgetLaunchTarget = "DLNA_SEARCH",
                        infoBanner = "DLNA-Suche nach „${cmd.query}“",
                    )
                }
                if (_uiState.value.selectedDlnaServer != null) {
                    searchDlnaSubfolders(cmd.query)
                } else {
                    discoverDlnaDevices()
                }
            }
            is de.loewe.remote.data.voice.LoeweVoiceCommand.ChannelByNumber -> {
                val match = _uiState.value.channels.items.firstOrNull { it.channelNumber == cmd.channelNumber }
                if (match != null) {
                    zapToChannel(match)
                } else {
                    val digitEvents = cmd.channelNumber.toString().mapNotNull { ch ->
                        digitToRcKey(ch)?.let { rc ->
                            listOf(
                                RCKeyEvent(value = rc, mode = RCKeyMode.PRESS),
                                RCKeyEvent(value = rc, mode = RCKeyMode.RELEASE),
                            )
                        }
                    }.flatten()
                    if (digitEvents.isNotEmpty()) {
                        sendRCKeySequence(digitEvents)
                    }
                }
            }
            is de.loewe.remote.data.voice.LoeweVoiceCommand.ChannelByName -> {
                val lower = cmd.query.lowercase()
                val match = _uiState.value.channels.items.firstOrNull { it.caption.equals(cmd.query, ignoreCase = true) }
                    ?: _uiState.value.channels.items.firstOrNull { it.caption.lowercase().startsWith(lower) }
                    ?: _uiState.value.channels.items.firstOrNull { it.caption.lowercase().contains(lower) }
                if (match != null) {
                    zapToChannel(match)
                } else {
                    _uiState.update { it.copy(infoBanner = "Sender „${cmd.query}“ nicht in der aktuellen Senderliste gefunden.") }
                }
            }
            is de.loewe.remote.data.voice.LoeweVoiceCommand.YouTubeSearch -> {
                val ytApp = _uiState.value.tvApps.firstOrNull { it.id == LoeweTvApp.ID_YOUTUBE }
                    ?: LoeweTvApp.defaultLoeweCatalog().first { it.id == LoeweTvApp.ID_YOUTUBE }
                launchTvApp(app = ytApp, queryOrUrl = cmd.query)
            }
            is de.loewe.remote.data.voice.LoeweVoiceCommand.LaunchApp -> {
                val app = _uiState.value.tvApps.firstOrNull { it.id == cmd.appId }
                    ?: LoeweTvApp.defaultLoeweCatalog().firstOrNull { it.id == cmd.appId }
                if (app != null) {
                    launchTvApp(app)
                }
            }
            de.loewe.remote.data.voice.LoeweVoiceCommand.QueryStatus -> {
                refreshStatus()
                val st = _uiState.value.currentStatus
                val summary = when {
                    st == null -> "TV-Status wird aktualisiert…"
                    st.isStandby -> "TV befindet sich im Standby."
                    else -> "Aktuell läuft: ${st.serviceName ?: "TV"} · Lautstärke ${st.volume ?: "—"}%"
                }
                _uiState.update { it.copy(infoBanner = summary) }
            }
            is de.loewe.remote.data.voice.LoeweVoiceCommand.Unknown -> {
                _uiState.update {
                    it.copy(
                        infoBanner = "Sprachbefehl „${cmd.rawText}“ nicht erkannt. Beispiele: „Lautstärke 25“, „Schalte auf ZDF“, „Bild aus“, „Sleep Timer 30 Minuten“.",
                    )
                }
            }
        }
    }

    fun clearYouTubeSearch() {
        _uiState.update {
            it.copy(
                youtubeSearchResults = emptyList(),
                youtubeSearchQuery = "",
                youtubeSearchLimit = 8,
                youtubeCanLoadMore = false,
                isSearchingYouTube = false,
                tvAppActionStatus = null,
            )
        }
    }

    fun playYouTubeVideoOnTv(
        video: YouTubeSearchItem,
        addToQueueOnly: Boolean = false,
        startTimeSeconds: Int = 0,
    ) {
        recordYouTubeHistoryEntry(video, startTimeSeconds)
        val ytApp = _uiState.value.tvApps.firstOrNull { it.id == LoeweTvApp.ID_YOUTUBE }
            ?: LoeweTvApp.defaultLoeweCatalog().first { it.id == LoeweTvApp.ID_YOUTUBE }
        launchTvApp(
            app = ytApp,
            queryOrUrl = video.videoId,
            displayTitle = video.title,
            addToQueueOnly = addToQueueOnly,
            startTimeSeconds = startTimeSeconds.coerceAtLeast(0),
        )
    }

    /** Zeigt ein YouTube-Video aus der Suche direkt im OLED-Display der Assist Media an. */
    fun showYouTubeVideoInAssistOled(video: YouTubeSearchItem) {
        recordYouTubeHistoryEntry(video, 0)
        _uiState.update {
            it.copy(
                oledYouTubeVideo = video,
                infoBanner = "▶ YouTube im Assist-Media-OLED: ${video.title}",
            )
        }
    }

    /**
     * Übergibt das aktuell im Assist-Media-OLED laufende YouTube-Video an den Loewe TV:
     * stoppt sofort die Handy-Wiedergabe (`oledYouTubeVideo = null`) und startet das Video am TV
     * exakt an der übergebenen Zeitmarke (`startTimeSeconds`).
     */
    fun handoffOledYouTubeToTv(
        video: YouTubeSearchItem,
        startTimeSeconds: Int,
    ) {
        val safeStart = startTimeSeconds.coerceAtLeast(0)
        recordYouTubeHistoryEntry(video, safeStart)
        _uiState.update { it.copy(oledYouTubeVideo = null) }
        playYouTubeVideoOnTv(
            video = video,
            addToQueueOnly = false,
            startTimeSeconds = safeStart,
        )
    }

    private fun recordYouTubeHistoryEntry(video: YouTubeSearchItem, positionSeconds: Int) {
        val entry = RecentYouTubePlayback(
            videoId = video.videoId,
            title = video.title,
            channelTitle = video.channelName,
            durationText = video.duration,
            thumbnailUrl = video.thumbnailUrl,
            positionSeconds = positionSeconds.coerceAtLeast(0),
        )
        val updated = playbackHistoryStore?.recordYouTube(entry)?.recentYouTube
            ?: de.loewe.remote.data.persistence.PlaybackHistoryJsonCodec.upsertYouTube(_uiState.value.recentYouTubePlaybacks, entry)
        _uiState.update { it.copy(recentYouTubePlaybacks = updated) }
    }

    /** Schließt die YouTube-Wiedergabe im Assist-Media-OLED und kehrt zur Statusanzeige zurück. */
    fun closeYouTubeVideoInAssistOled() {
        _uiState.update { it.copy(oledYouTubeVideo = null) }
    }

    fun launchTvApp(
        app: LoeweTvApp,
        queryOrUrl: String = "",
        displayTitle: String? = null,
        addToQueueOnly: Boolean = false,
        startTimeSeconds: Int = 0,
    ) {
        val state = _uiState.value
        val host = state.settings.effectiveTvIp.trim()
        val clientId = state.settings.effectiveClientId?.trim().orEmpty()
        if (host.isBlank()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Kein Loewe TV konfiguriert.",
                        actionName = app.name,
                    ),
                )
            }
            return
        }

        // Sonderfall HbbTV (Red Button)
        if (app.id == LoeweTvApp.ID_HBBTV) {
            sendRCKeyTap(LoeweRCKeys.RED)
            _uiState.update { it.copy(infoBanner = "HbbTV (Red Button) am TV ausgelöst.") }
            return
        }

        val cleanQuery = queryOrUrl.trim()
        launchGuarded(app.name, showGlobalBusy = false) {
            _uiState.update {
                it.copy(
                    isLaunchingTvApp = true,
                    tvAppActionStatus = if (app.isYouTube && cleanQuery.isNotBlank()) {
                        "Übergebe an YouTube am TV…"
                    } else {
                        "Starte ${app.name}…"
                    },
                )
            }
            try {
                // 1. YouTube: Direktstart & Video-Übergabe per YouTube DIAL 2.1 + Lounge/MDX (OHNE Neustart!)
                if (app.isYouTube) {
                    val dialName = app.dialAppName ?: "YouTube"
                    val persistedScreenId = state.activeTv?.youtubeScreenId?.takeIf { it.isNotBlank() }
                    var videoId = LoeweTvAppsClient.extractYouTubeVideoId(cleanQuery)
                    var resolvedTitle = displayTitle?.takeIf { it.isNotBlank() }

                    // Falls ein Suchbegriff direkt abgesendet wurde -> Top-Treffer ermitteln & direkt in YouTube abspielen
                    if (videoId == null && cleanQuery.isNotBlank()) {
                        val existingMatches = if (cleanQuery.equals(_uiState.value.youtubeSearchQuery, ignoreCase = true)) {
                            _uiState.value.youtubeSearchResults
                        } else {
                            emptyList()
                        }
                        val matches = existingMatches.ifEmpty {
                            tvAppsClient.searchYouTube(cleanQuery, maxResults = 8).also { found ->
                                _uiState.update {
                                    it.copy(
                                        youtubeSearchQuery = cleanQuery,
                                        youtubeSearchResults = found,
                                    )
                                }
                            }
                        }
                        val firstMatch = matches.firstOrNull()
                        if (firstMatch != null) {
                            videoId = firstMatch.videoId
                            resolvedTitle = firstMatch.title
                            recordYouTubeHistoryEntry(firstMatch, startTimeSeconds.coerceAtLeast(0))
                        }
                    }

                    if (videoId != null) {
                        val safeStartSec = startTimeSeconds.coerceAtLeast(0)
                        val playRes = tvAppsClient.playYouTubeVideo(
                            host = host,
                            videoId = videoId,
                            dialAppName = dialName,
                            addToQueueOnly = addToQueueOnly,
                            knownScreenId = persistedScreenId,
                            startTimeSeconds = safeStartSec,
                        )
                        if (playRes.isSuccess) {
                            val result = playRes.getOrThrow()
                            val discoveredScreenId = result.screenId?.trim().orEmpty()
                            if (discoveredScreenId.isNotBlank() && discoveredScreenId != persistedScreenId) {
                                runCatching { preferencesStore.saveYouTubeScreenId(discoveredScreenId) }
                            }
                            val label = resolvedTitle ?: videoId
                            val timeSuffix = if (safeStartSec >= 2 && !result.queuedOnly) {
                                val h = safeStartSec / 3600
                                val m = (safeStartSec % 3600) / 60
                                val s = safeStartSec % 60
                                val formatted = if (h > 0) {
                                    String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, s)
                                } else {
                                    String.format(java.util.Locale.ROOT, "%02d:%02d", m, s)
                                }
                                " (ab $formatted)"
                            } else {
                                ""
                            }
                            val msg = when {
                                result.queuedOnly && result.viaLounge ->
                                    "+ Zur YouTube-Warteschlange hinzugefügt: $label"
                                result.viaLounge && result.usedExistingSession ->
                                    "▶ YouTube-Video direkt gewechselt$timeSuffix: $label"
                                result.viaLounge ->
                                    "▶ YouTube verbunden & gestartet$timeSuffix: $label"
                                else ->
                                    "▶ YouTube am TV gestartet$timeSuffix: $label"
                            }
                            lastTvAppLaunchAtMs = System.currentTimeMillis()
                            _uiState.update { cur ->
                                cur.copy(
                                    activeYouTubeVideoId = if (result.queuedOnly) cur.activeYouTubeVideoId else videoId,
                                    tvAppActionStatus = msg,
                                    infoBanner = msg,
                                    tvApps = cur.tvApps.map { item ->
                                        if (item.isYouTube) item.copy(dialInstalled = true, dialRunning = true) else item
                                    },
                                    error = null,
                                )
                            }
                            return@launchGuarded
                        }
                        // Reiner nativer DIAL-Fallback (niemals über den TV-Browser öffnen!)
                        val timeParam = if (safeStartSec > 0 && !addToQueueOnly) "&t=$safeStartSec" else ""
                        val directDialRes = tvAppsClient.launchDialApp(
                            host = host,
                            dialAppName = dialName,
                            postBody = "v=$videoId$timeParam",
                        )
                        if (directDialRes.isSuccess) {
                            lastTvAppLaunchAtMs = System.currentTimeMillis()
                            val label = resolvedTitle ?: videoId
                            val msg = "▶ YouTube-App am TV gestartet: $label"
                            _uiState.update { cur ->
                                cur.copy(
                                    activeYouTubeVideoId = if (addToQueueOnly) cur.activeYouTubeVideoId else videoId,
                                    tvAppActionStatus = msg,
                                    infoBanner = msg,
                                    tvApps = cur.tvApps.map { item ->
                                        if (item.isYouTube) item.copy(dialInstalled = true, dialRunning = true) else item
                                    },
                                    error = null,
                                )
                            }
                            return@launchGuarded
                        }
                        val errMsg = "YouTube-App (DIAL Port 3333) am TV nicht erreichbar – bitte prüfen, ob der TV eingeschaltet ist."
                        _uiState.update {
                            it.copy(
                                tvAppActionStatus = errMsg,
                                error = LoeweUiError(
                                    kind = LoeweErrorKind.NETWORK,
                                    message = errMsg,
                                    hint = "YouTube wird ausschließlich nativ über die TV-App (DIAL) gestartet, nicht über den TV-Browser.",
                                    actionName = "YouTube",
                                ),
                            )
                        }
                        return@launchGuarded
                    }

                    if (cleanQuery.isBlank()) {
                        // Prüfen, ob YouTube bereits läuft (per Lounge/DIAL oder aktivem Status) — niemals blind neu starten!
                        val alreadyMarkedRunning = state.tvApps.firstOrNull { it.isYouTube }?.dialRunning == true
                        val liveRunning = tvAppsClient.isDialAppCurrentlyRunning(
                            host = host,
                            dialAppName = dialName,
                            knownScreenId = persistedScreenId,
                        ) == true
                        if (liveRunning) {
                            val msg = "YouTube läuft bereits am TV (kein Neustart)."
                            _uiState.update { cur ->
                                cur.copy(
                                    tvAppActionStatus = msg,
                                    infoBanner = msg,
                                    tvApps = cur.tvApps.map { item ->
                                        if (item.isYouTube) item.copy(dialInstalled = true, dialRunning = true) else item
                                    },
                                    error = null,
                                )
                            }
                            return@launchGuarded
                        }
                        val ensureRes = tvAppsClient.ensureDialAppRunning(
                            host = host,
                            dialAppName = dialName,
                            knownScreenId = persistedScreenId,
                        )
                        val directOk = ensureRes.isSuccess ||
                            (!alreadyMarkedRunning && tvAppsClient.launchDialApp(host = host, dialAppName = dialName, postBody = "").isSuccess)
                        if (directOk) {
                            lastTvAppLaunchAtMs = System.currentTimeMillis()
                            val alreadyRunning = ensureRes.getOrDefault(false)
                            val msg = if (alreadyRunning) {
                                "YouTube läuft bereits am TV (kein Neustart)."
                            } else {
                                "▶ YouTube-App am TV gestartet."
                            }
                            _uiState.update { cur ->
                                cur.copy(
                                    tvAppActionStatus = msg,
                                    infoBanner = msg,
                                    tvApps = cur.tvApps.map { item ->
                                        if (item.isYouTube) item.copy(dialInstalled = true, dialRunning = true) else item
                                    },
                                    error = null,
                                )
                            }
                            return@launchGuarded
                        }
                        val errMsg = "YouTube-App (DIAL Port 3333) am TV nicht erreichbar – bitte prüfen, ob der TV eingeschaltet ist."
                        _uiState.update {
                            it.copy(
                                tvAppActionStatus = errMsg,
                                error = LoeweUiError(
                                    kind = LoeweErrorKind.NETWORK,
                                    message = errMsg,
                                    hint = "YouTube wird ausschließlich nativ über die TV-App (DIAL) gestartet, nicht über den TV-Browser.",
                                    actionName = "YouTube",
                                ),
                            )
                        }
                        return@launchGuarded
                    } else {
                        val notFoundMsg = "Keine YouTube-Videos für „$cleanQuery“ gefunden."
                        _uiState.update { it.copy(tvAppActionStatus = notFoundMsg, infoBanner = notFoundMsg, error = null) }
                        return@launchGuarded
                    }
                }

                // 2. Andere Live-DIAL-Apps (ohne Suchbegriff) starten, ohne bereits laufende Apps neu zu starten
                if (app.dialInstalled && !app.dialAppName.isNullOrBlank() && cleanQuery.isBlank()) {
                    val ensureRes = tvAppsClient.ensureDialAppRunning(host, app.dialAppName)
                    if (ensureRes.isSuccess) {
                        val alreadyRunning = ensureRes.getOrDefault(false)
                        val msg = if (alreadyRunning) {
                            "${app.name} läuft bereits am TV."
                        } else {
                            "▶ ${app.name} am TV gestartet."
                        }
                        _uiState.update { it.copy(tvAppActionStatus = msg, infoBanner = msg, error = null) }
                        refreshTvApps()
                        return@launchGuarded
                    }
                }

                // 3. SOAP ZapToApplication (Mediatheken, TV-Browser)
                if (clientId.isBlank()) {
                    _uiState.update {
                        it.copy(
                            error = LoeweUiError(
                                kind = LoeweErrorKind.PAIRING_REQUIRED,
                                message = "Für den Start von ${app.name} über SOAP muss der TV gekoppelt sein.",
                                actionName = app.name,
                            ),
                        )
                    }
                    return@launchGuarded
                }

                val targetUri = LoeweTvAppsClient.buildAppSearchOrUrlUri(app, cleanQuery)
                soapClient.zapToApplication(
                    host = host,
                    clientId = clientId,
                    application = app.soapApplication.ifBlank { "browser" },
                    contentUri = targetUri,
                )
                val msg = if (cleanQuery.isNotBlank()) {
                    "▶ ${app.name} mit „$cleanQuery“ am TV geöffnet."
                } else {
                    "▶ ${app.name} am TV gestartet."
                }
                _uiState.update { it.copy(tvAppActionStatus = msg, infoBanner = msg, error = null) }
            } finally {
                _uiState.update { it.copy(isLaunchingTvApp = false) }
            }
        }
    }

    fun stopDialTvApp(app: LoeweTvApp) {
        val host = _uiState.value.settings.effectiveTvIp.trim()
        val dialName = app.dialAppName?.takeIf { it.isNotBlank() } ?: return
        if (host.isBlank()) return
        launchGuarded("${app.name} stoppen", showGlobalBusy = false) {
            tvAppsClient.stopDialApp(host, dialName).getOrThrow()
            _uiState.update { cur ->
                cur.copy(
                    activeYouTubeVideoId = if (app.isYouTube) null else cur.activeYouTubeVideoId,
                    tvAppActionStatus = "■ ${app.name} am TV beendet.",
                    infoBanner = "■ ${app.name} am TV beendet.",
                    error = null,
                )
            }
            refreshTvApps()
        }
    }

    fun setHideTvAppsSection(hidden: Boolean) {
        viewModelScope.launch {
            preferencesStore.setHideTvAppsSection(hidden)
        }
    }

    fun toggleTvAppHidden(appId: String, hidden: Boolean) {
        val current = _uiState.value.settings.hiddenTvAppIds
        val updated = if (hidden) current + appId else current - appId
        viewModelScope.launch {
            preferencesStore.setHiddenTvAppIds(updated)
        }
    }

    /**
     * Wechselt die Geräteebene auf der Assist (`TV`, `STB`, `VIDEO`, `AUDIO`).
     * Für `STB` und `VIDEO` wird der zugeordnete HDMI-Eingang (HDMI-CEC / Loewe Digital Link HD)
     * am TV aktiviert, sodass Steuerbefehle direkt an das verbundene CEC-Gerät weitergereicht werden.
     */
    fun selectAssistDeviceMode(mode: AssistDeviceMode, switchInputOnTv: Boolean = true) {
        _uiState.update { it.copy(activeAssistMode = mode) }
        if (!switchInputOnTv) return
        val settings = _uiState.value.settings
        val keyToSend = when (mode) {
            AssistDeviceMode.TV -> LoeweRCKeys.TV_MODE
            AssistDeviceMode.AUDIO -> LoeweRCKeys.RADIO_MODE
            AssistDeviceMode.STB -> settings.cecStbInputKey
            AssistDeviceMode.VIDEO -> settings.cecVideoInputKey
        }
        sendRCKeyTap(keyToSend)
        if (mode == AssistDeviceMode.STB || mode == AssistDeviceMode.VIDEO) {
            val hdmiLabel = hdmiKeyLabel(keyToSend)
            _uiState.update {
                it.copy(infoBanner = "${mode.label} aktiv (HDMI-CEC · $hdmiLabel) – D-Pad/OK/Player steuern das HDMI-Gerät.")
            }
        }
    }

    fun saveCecInputMapping(mode: AssistDeviceMode, hdmiKeyCode: Int) {
        val cur = _uiState.value.settings
        val newStb = if (mode == AssistDeviceMode.STB) hdmiKeyCode else cur.cecStbInputKey
        val newVideo = if (mode == AssistDeviceMode.VIDEO) hdmiKeyCode else cur.cecVideoInputKey
        viewModelScope.launch {
            preferencesStore.saveCecInputMapping(newStb, newVideo)
        }
        if (_uiState.value.activeAssistMode == mode && _uiState.value.canControlTv) {
            sendRCKeyTap(hdmiKeyCode)
        }
        _uiState.update {
            it.copy(infoBanner = "${mode.label} auf ${hdmiKeyLabel(hdmiKeyCode)} (HDMI-CEC) eingestellt.")
        }
    }

    fun saveAssistSkin(skin: AssistSkinMode) {
        viewModelScope.launch {
            preferencesStore.saveAssistSkin(skin)
        }
    }

    fun saveAssistOledContent(content: AssistOledContent) {
        viewModelScope.launch {
            preferencesStore.saveAssistOledContent(content)
        }
    }

    fun saveAssistOledSeasonsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.saveAssistOledSeasonsEnabled(enabled)
        }
    }

    fun triggerAssistSeasonTest(season: AssistSeasonAnimation) {
        viewModelScope.launch {
            if (_uiState.value.settings.assistSkin != AssistSkinMode.ASSIST_MEDIA) {
                preferencesStore.saveAssistSkin(AssistSkinMode.ASSIST_MEDIA)
            }
            if (!_uiState.value.settings.assistOledSeasonsEnabled) {
                preferencesStore.saveAssistOledSeasonsEnabled(true)
            }
            _uiState.update {
                it.copy(assistSeasonTestRequest = season to System.currentTimeMillis())
            }
        }
    }

    fun clearAssistSeasonTest() {
        _uiState.update { it.copy(assistSeasonTestRequest = null) }
    }

    /**
     * Bestätigt den einmaligen Erststart-Unabhängigkeitshinweis („Habe ich verstanden“).
     */
    fun acceptIndependenceDisclaimer() {
        _uiState.update {
            it.copy(settings = it.settings.copy(disclaimerAccepted = true))
        }
        viewModelScope.launch {
            preferencesStore.setDisclaimerAccepted(true)
        }
    }

    /**
     * Setzt die gesamte App vollständig auf Werkseinstellungen zurück:
     * beendet Polling/DMS/Slideshow, löscht TV-Profile, Einstellungen, EPG-Cache,
     * Sendertabellen-Backups, Offline-Senderlisten, eigene Logos/Gerätebilder und
     * Sprach-Überschreibungen, sodass beim nächsten Zustand auch der Erststart-Hinweis
     * wieder erscheint.
     */
    fun resetAppCompletely(onAdditionalCleanup: (() -> Unit)? = null) {
        viewModelScope.launch {
            // Laufende Hintergrund-Jobs sauber stoppen
            pollingJob?.cancel()
            pollingJob = null
            headerStatusMonitorJob?.cancel()
            headerStatusMonitorJob = null
            postKeyStatusRefreshJob?.cancel()
            postKeyStatusRefreshJob = null
            pendingPairingJob?.cancel()
            pendingPairingJob = null
            autoPreloadJob?.cancel()
            autoPreloadJob = null
            channelListSwitchJob?.cancel()
            channelListSwitchJob = null
            slideshowJob?.cancel()
            slideshowJob = null
            wolPollingJobsByTvId.values.forEach { it.cancel() }
            wolPollingJobsByTvId.clear()

            // Lokalen DLNA-Medienserver stoppen & Freigabeliste leeren
            runCatching {
                localDlnaServer?.clearItems()
                localDlnaServer?.stop()
            }

            // Alle Caches & persistierten Dateien löschen
            runCatching { soapClient.clearDiagnosticLogs() }
            runCatching { soapClient.clearCache() }
            runCatching { externalEpgRepository?.clearCache() }
            runCatching { offlineChannelTablesStore?.clearAll() }
            runCatching { channelBackupStore?.clearAll() }
            runCatching { customLogoStore?.clearAll() }
            runCatching { customDeviceImageStore?.clearAll() }
            runCatching { onAdditionalCleanup?.invoke() }

            // DataStore vollständig leeren & neue Geräte-UUID erzeugen
            runCatching { preferencesStore.resetAllSettings() }
            val freshUuid = runCatching { preferencesStore.ensureDeviceUuid() }.getOrDefault("")

            // In-Memory-Caches im ViewModel leeren
            lastObservedTvId = null
            autoProbedTvIds.clear()
            autoPreloadedTvIds.clear()
            liveEpgCacheByChannelKey.clear()
            recentLightweightLatencies.clear()
            clearReachabilityBackoff()
            lastPassiveQualityUpdateMs = 0L
            lastRecordingTimerCheckMs = 0L

            _uiState.value = LoeweRemoteUiState(
                settings = LoeweStoredSettings(
                    deviceUuid = freshUuid,
                    disclaimerAccepted = false,
                ),
                isInitialized = true,
                infoBanner = "✓ App vollständig auf Werkseinstellungen zurückgesetzt.",
            )
        }
    }

    fun addCustomWebApp(name: String, url: String) {
        val cleanName = name.trim()
        val rawUrl = url.trim()
        if (cleanName.isBlank() || rawUrl.isBlank()) return
        val normalizedUrl = if (rawUrl.startsWith("http://", ignoreCase = true) ||
            rawUrl.startsWith("https://", ignoreCase = true)
        ) {
            rawUrl
        } else {
            "https://$rawUrl"
        }
        val updated = _uiState.value.settings.customWebApps + CustomWebApp(name = cleanName, url = normalizedUrl)
        viewModelScope.launch {
            preferencesStore.saveCustomWebApps(updated)
            _uiState.update { it.copy(infoBanner = "✓ Web-App „$cleanName“ gespeichert.") }
        }
    }

    fun removeCustomWebApp(appId: String) {
        val updated = _uiState.value.settings.customWebApps.filterNot { it.id == appId }
        viewModelScope.launch {
            preferencesStore.saveCustomWebApps(updated)
        }
    }

    fun launchCustomWebApp(app: CustomWebApp) {
        val (host, clientId) = requirePairedCredentials("ZapToApplication") ?: return
        launchGuarded(app.name, showGlobalBusy = false) {
            _uiState.update { it.copy(isLaunchingTvApp = true, tvAppActionStatus = "Öffne ${app.name}…") }
            try {
                soapClient.zapToApplication(
                    host = host,
                    clientId = clientId,
                    application = "browser",
                    contentUri = app.url,
                )
                val msg = "▶ Web-App „${app.name}“ am TV gestartet."
                _uiState.update { it.copy(tvAppActionStatus = msg, infoBanner = msg, error = null) }
            } finally {
                _uiState.update { it.copy(isLaunchingTvApp = false) }
            }
        }
    }

    private fun hdmiKeyLabel(keyCode: Int): String = when (keyCode) {
        LoeweRCKeys.HDMI1 -> "HDMI 1"
        LoeweRCKeys.HDMI2 -> "HDMI 2"
        LoeweRCKeys.HDMI3 -> "HDMI 3"
        LoeweRCKeys.HDMI4 -> "HDMI 4"
        else -> "HDMI"
    }

    // -------------------------------------------------------------------------
    // Sendertabellen- / Favoritenlisten-Editor am TV (SOAP)
    // -------------------------------------------------------------------------

    fun createFavoriteList(name: String) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val (host, clientId) = requirePairedCredentials("AddFavoriteList") ?: return
        launchGuarded("Favoritenliste anlegen", showGlobalBusy = false) {
            _uiState.update { it.copy(isEditingChannelList = true) }
            try {
                val ok = soapClient.addFavoriteList(host = host, clientId = clientId, name = cleanName)
                if (!ok) {
                    error("Der TV hat das Anlegen der Favoritenliste „$cleanName“ abgelehnt.")
                }
                val refreshedLists = soapClient.getListOfChannelLists(host, clientId, forceRefresh = true).lists
                val created = refreshedLists.firstOrNull {
                    it.isEditableFavoriteList && it.name.equals(cleanName, ignoreCase = true)
                } ?: refreshedLists.lastOrNull { it.isEditableFavoriteList }
                val targetView = created?.effectiveViewId ?: _uiState.value.selectedChannelListView
                _uiState.update {
                    it.copy(
                        channelLists = refreshedLists,
                        selectedChannelListView = targetView,
                        infoBanner = "✓ Favoritenliste „$cleanName“ direkt am TV angelegt.",
                        error = null,
                    )
                }
                if (targetView.isNotBlank()) {
                    preferencesStore.saveLastChannelListView(targetView)
                    loadChannelListInternal(
                        host = host,
                        clientId = clientId,
                        channelListView = targetView,
                        startIndex = 0,
                        maxItems = 50,
                        forceRefresh = true,
                    )
                }
            } finally {
                _uiState.update { it.copy(isEditingChannelList = false) }
            }
        }
    }


    fun renameFavoriteList(viewName: String, newName: String) {
        val cleanView = viewName.trim()
        val cleanNew = newName.trim()
        if (cleanView.isBlank() || cleanNew.isBlank()) return
        val (host, clientId) = requirePairedCredentials("RenameFavoriteList") ?: return
        launchGuarded("Liste umbenennen", showGlobalBusy = false) {
            _uiState.update { it.copy(isEditingChannelList = true) }
            try {
                val ok = soapClient.renameFavoriteList(
                    host = host,
                    clientId = clientId,
                    listViewName = cleanView,
                    newName = cleanNew,
                )
                if (!ok) {
                    error("Der TV konnte die Favoritenliste nicht in „$cleanNew“ umbenennen.")
                }
                val refreshedLists = soapClient.getListOfChannelLists(host, clientId, forceRefresh = true).lists
                _uiState.update {
                    it.copy(
                        channelLists = refreshedLists,
                        infoBanner = "✓ Favoritenliste am TV umbenannt in „$cleanNew“.",
                        error = null,
                    )
                }
            } finally {
                _uiState.update { it.copy(isEditingChannelList = false) }
            }
        }
    }


    fun deleteFavoriteList(viewName: String, displayName: String) {
        val cleanView = viewName.trim()
        if (cleanView.isBlank()) return
        val (host, clientId) = requirePairedCredentials("RemoveFavoriteList") ?: return
        launchGuarded("Liste löschen", showGlobalBusy = false) {
            _uiState.update { it.copy(isEditingChannelList = true) }
            try {
                val ok = soapClient.removeFavoriteList(
                    host = host,
                    clientId = clientId,
                    viewName = cleanView,
                )
                if (!ok) {
                    error("Der TV konnte die Favoritenliste „$displayName“ nicht löschen.")
                }
                val refreshedLists = soapClient.getListOfChannelLists(host, clientId, forceRefresh = true).lists
                val fallbackView = refreshedLists.firstOrNull { it.isEditableFavoriteList }?.effectiveViewId
                    ?: refreshedLists.firstOrNull { !it.isAvInputList }?.effectiveViewId
                    ?: refreshedLists.firstOrNull()?.effectiveViewId
                    ?: "default"
                _uiState.update {
                    it.copy(
                        channelLists = refreshedLists,
                        selectedChannelListView = fallbackView,
                        infoBanner = "✓ Favoritenliste „$displayName“ am TV gelöscht.",
                        error = null,
                    )
                }
                preferencesStore.saveLastChannelListView(fallbackView)
                loadChannelListInternal(
                    host = host,
                    clientId = clientId,
                    channelListView = fallbackView,
                    startIndex = 0,
                    maxItems = 50,
                    forceRefresh = true,
                )
            } finally {
                _uiState.update { it.copy(isEditingChannelList = false) }
            }
        }
    }


    fun moveChannelInFavoriteList(channel: ChannelItem, targetPosition: Int) {
        val state = _uiState.value
        val activeView = state.selectedChannelListView.trim()
        val idxInList = state.channels.items.indexOfFirst { it.uuid == channel.uuid && it.locator == channel.locator }
        val currentNum = if (idxInList >= 0) idxInList + 1 else (channel.channelNumber ?: 0)
        val total = maxOf(state.channels.items.size, state.channels.totalResults ?: 0, 1)
        val clampedTarget = targetPosition.coerceIn(1, total)
        if (activeView.isBlank() || currentNum < 1 || currentNum == clampedTarget) return

        val (host, clientId) = requirePairedCredentials("MoveServicesFavoriteList") ?: return
        launchGuarded("Sender umsortieren", showGlobalBusy = false) {
            _uiState.update { it.copy(isEditingChannelList = true) }
            try {
                val ok = soapClient.moveServicesInFavoriteList(
                    host = host,
                    clientId = clientId,
                    viewName = activeView,
                    numBegin = currentNum,
                    numEnd = currentNum,
                    numNewPosition = clampedTarget,
                )
                if (!ok) {
                    error("Der TV hat das Verschieben von „${channel.caption}“ auf Platz $clampedTarget abgelehnt.")
                }
                val reloadCount = maxOf(50, state.channels.items.size)
                loadChannelListInternal(
                    host = host,
                    clientId = clientId,
                    channelListView = activeView,
                    startIndex = 0,
                    maxItems = reloadCount,
                    forceRefresh = true,
                )
                _uiState.update {
                    it.copy(
                        infoBanner = "✓ „${channel.caption}“ am TV auf Platz $clampedTarget verschoben.",
                        error = null,
                    )
                }
            } finally {
                _uiState.update { it.copy(isEditingChannelList = false) }
            }
        }
    }


    /**
     * Überträgt eine lokal flüssig umsortierte Favoritenliste per minimaler Sequenz aus
     * `MoveServicesFavoriteList`-SOAP-Aufrufen direkt und dauerhaft auf den Loewe TV.
     */
    fun applyFavoriteListReorder(targetViewName: String, reorderedChannels: List<ChannelItem>) {
        val state = _uiState.value
        val cleanView = targetViewName.trim().ifBlank { state.selectedChannelListView.trim() }
        if (cleanView.isBlank() || reorderedChannels.isEmpty()) return

        fun channelIdentity(ch: ChannelItem): String =
            ch.uuid.ifBlank { ch.locator }.ifBlank { ch.caption }

        val currentKeys = state.channels.items.map(::channelIdentity)
        val desiredKeys = reorderedChannels.map(::channelIdentity)
        val moves = computeMinimalFavoriteListMoves(currentKeys, desiredKeys)
        if (moves.isEmpty()) {
            _uiState.update { it.copy(infoBanner = "Reihenfolge entspricht bereits dem TV.") }
            return
        }

        val (host, initialClientId) = requirePairedCredentials("MoveServicesFavoriteList") ?: return
        launchGuarded("Sendertabelle am TV speichern", showGlobalBusy = false) {
            _uiState.update { it.copy(isEditingChannelList = true) }
            try {
                var activeClientId = initialClientId
                moves.forEach { (fromPos, toPos) ->
                    var ok = soapClient.moveServicesInFavoriteList(
                        host = host,
                        clientId = activeClientId,
                        viewName = cleanView,
                        numBegin = fromPos,
                        numEnd = fromPos,
                        numNewPosition = toPos,
                    )
                    if (!ok) {
                        val refreshed = refreshSessionSilently(host)
                        if (!refreshed.isNullOrBlank()) {
                            activeClientId = refreshed
                            ok = soapClient.moveServicesInFavoriteList(
                                host = host,
                                clientId = activeClientId,
                                viewName = cleanView,
                                numBegin = fromPos,
                                numEnd = fromPos,
                                numNewPosition = toPos,
                            )
                        }
                    }
                    if (!ok) {
                        error("Der TV hat die Verschiebung ($fromPos → $toPos) abgelehnt.")
                    }
                }
                val reloadCount = maxOf(50, state.channels.items.size, reorderedChannels.size)
                loadChannelListInternal(
                    host = host,
                    clientId = activeClientId,
                    channelListView = cleanView,
                    startIndex = 0,
                    maxItems = reloadCount,
                    forceRefresh = true,
                )
                // Gegenprüfung direkt mit dem frisch vom TV zurückgelesenen Stand (verhindert App<>TV-Inkonsistenz!)
                val actualKeys = _uiState.value.channels.items.take(desiredKeys.size).map(::channelIdentity)
                val verifiedOnTv = actualKeys == desiredKeys
                val stepLabel = if (moves.size == 1) "1 Verschiebung" else "${moves.size} Verschiebungen"
                val listTitle = _uiState.value.channelLists
                    .firstOrNull { it.effectiveViewId == cleanView }?.name
                    ?.takeIf { it.isNotBlank() } ?: cleanView
                val editedListUuid = LoeweSoapClient.extractListUuidFromView(cleanView)
                val tvPlaysEditedList = !editedListUuid.isNullOrBlank() &&
                    _uiState.value.currentStatus?.locator?.contains(editedListUuid, ignoreCase = true) == true
                if (verifiedOnTv) {
                    val hint = if (tvPlaysEditedList) {
                        "Sofort am TV aktiv (kein Neustart nötig)."
                    } else {
                        "Kein TV-Neustart nötig · mit „▶ Am TV aktivieren“ direkt auf diese Liste umschalten."
                    }
                    _uiState.update {
                        it.copy(
                            infoBanner = "✓ „$listTitle“ am TV gespeichert & verifiziert ($stepLabel). $hint",
                            error = null,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            infoBanner = "⚠ TV-Stand für „$listTitle“ weicht ab und wurde neu synchronisiert (Liste ggf. schreibgeschützt).",
                            error = null,
                        )
                    }
                }
            } finally {
                _uiState.update { it.copy(isEditingChannelList = false) }
            }
        }
    }


    /**
     * Schaltet den TV direkt auf Platz 1 der aktuell bearbeiteten Favoritenliste,
     * sodass diese Liste auch am TV-Bildschirm sofort aktiv ist.
     */
    fun activateFavoriteListOnTv() {
        val firstChannel = _uiState.value.channels.items.firstOrNull { !it.isExternalInput && it.locator.isNotBlank() }
            ?: return
        zapToChannel(firstChannel)
    }

    // -------------------------------------------------------------------------
    // Sendertabellen lokal sichern, exportieren & zurück auf den TV schreiben
    // -------------------------------------------------------------------------

    fun backupCurrentChannelList() {
        val state = _uiState.value
        val store = channelBackupStore
        val channels = state.channels.items.filter { !it.isExternalInput }
        if (channels.isEmpty()) {
            _uiState.update { it.copy(infoBanner = "Keine Sender geladen – bitte zuerst eine Senderliste öffnen.") }
            return
        }
        val activeView = state.selectedChannelListView.ifBlank { "default" }
        val listName = state.channelLists.firstOrNull { it.effectiveViewId == activeView }?.name
            ?.takeIf { it.isNotBlank() } ?: activeView
        val snapshot = ChannelListBackupSnapshot(
            tvId = currentProfileStorageKey(state.settings),
            tvName = state.effectiveDeviceInfo.modelName,
            listName = listName,
            listViewId = activeView,
            savedAtMs = System.currentTimeMillis(),
            channels = channels,
        )
        viewModelScope.launch {
            val updated = store?.save(snapshot) ?: (listOf(snapshot) + state.channelBackups)
            _uiState.update {
                it.copy(
                    channelBackups = updated,
                    infoBanner = "✓ Sicherung „$listName“ (${channels.size} Sender) lokal gespeichert.",
                    error = null,
                )
            }
        }
    }

    fun deleteChannelListBackup(backupId: String) {
        viewModelScope.launch {
            val updated = channelBackupStore?.delete(backupId)
                ?: _uiState.value.channelBackups.filterNot { it.id == backupId }
            _uiState.update {
                it.copy(
                    channelBackups = updated,
                    infoBanner = "Sendertabellen-Sicherung gelöscht.",
                )
            }
        }
    }

    fun importChannelListBackupJson(json: String) {
        val parsed = ChannelBackupJsonCodec.decodeList(json)
        if (parsed.isEmpty()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Die importierte Datei enthält keine gültige Sendertabelle.",
                        actionName = "Import",
                    ),
                )
            }
            return
        }
        viewModelScope.launch {
            var latest = _uiState.value.channelBackups
            parsed.forEach { snap ->
                latest = channelBackupStore?.save(snap) ?: (listOf(snap) + latest)
            }
            _uiState.update {
                it.copy(
                    channelBackups = latest,
                    infoBanner = "✓ ${parsed.size} Sendertabellen-Sicherung(en) importiert.",
                    error = null,
                )
            }
        }
    }

    /**
     * Schreibt eine lokal gesicherte Sendertabelle als neue Favoritenliste (oder unter Wunschname)
     * in exakt gespeicherter Reihenfolge über `AddFavoriteList` + `AddServicesFavoriteList` auf den Loewe TV zurück.
     */
    fun restoreChannelListBackupToTv(backupId: String, customTargetName: String? = null) {
        val backup = _uiState.value.channelBackups.firstOrNull { it.id == backupId } ?: return
        val locators = backup.channels.mapNotNull { ch ->
            ch.locator.trim().takeIf { it.isNotBlank() }
        }.distinct()
        if (locators.isEmpty()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Sicherung „${backup.listName}“ enthält keine gültigen TV-Locators.",
                        actionName = "Wiederherstellen",
                    ),
                )
            }
            return
        }
        val (host, initialClientId) = requirePairedCredentials("AddFavoriteList") ?: return
        val targetName = customTargetName?.trim().takeIf { !it.isNullOrBlank() }
            ?: "${backup.listName} Restore"
        launchGuarded("Sendertabelle zurückschreiben", showGlobalBusy = false) {
            _uiState.update { it.copy(isEditingChannelList = true) }
            try {
                var activeClientId = initialClientId
                var createdOk = soapClient.addFavoriteList(
                    host = host,
                    clientId = activeClientId,
                    name = targetName,
                )
                if (!createdOk) {
                    val refreshed = refreshSessionSilently(host)
                    if (!refreshed.isNullOrBlank()) {
                        activeClientId = refreshed
                        createdOk = soapClient.addFavoriteList(
                            host = host,
                            clientId = activeClientId,
                            name = targetName,
                        )
                    }
                }
                if (!createdOk) {
                    error("Der TV konnte die Ziel-Favoritenliste „$targetName“ nicht anlegen.")
                }
                val refreshedLists = soapClient.getListOfChannelLists(host, activeClientId, forceRefresh = true).lists
                val targetList = refreshedLists.lastOrNull {
                    it.isEditableFavoriteList && it.name.equals(targetName, ignoreCase = true)
                } ?: refreshedLists.lastOrNull { it.isEditableFavoriteList }
                    ?: error("Neu angelegte Liste „$targetName“ wurde vom TV nicht zurückgemeldet.")

                // In sicheren 40er-Paketen in exakter Reihenfolge auf den TV übertragen
                locators.chunked(40).forEach { chunk ->
                    val chunkOk = soapClient.addServicesToFavoriteList(
                        host = host,
                        clientId = activeClientId,
                        viewName = targetList.effectiveViewId,
                        locators = chunk,
                    )
                    if (!chunkOk) {
                        error("Fehler beim Zurückschreiben der Sender in „$targetName“.")
                    }
                }

                _uiState.update {
                    it.copy(
                        channelLists = refreshedLists,
                        selectedChannelListView = targetList.effectiveViewId,
                        infoBanner = "✓ „$targetName“ (${locators.size} Sender) erfolgreich auf den TV zurückgeschrieben.",
                        error = null,
                    )
                }
                preferencesStore.saveLastChannelListView(targetList.effectiveViewId)
                loadChannelListInternal(
                    host = host,
                    clientId = activeClientId,
                    channelListView = targetList.effectiveViewId,
                    startIndex = 0,
                    maxItems = maxOf(50, locators.size),
                    forceRefresh = true,
                )
            } finally {
                _uiState.update { it.copy(isEditingChannelList = false) }
            }
        }
    }


    // -------------------------------------------------------------------------
    // v1.6.0 & v1.7.0 Community-Features:
    // - Globale EPG-Volltextsuche über alle geladenen Sender (#4)
    // - FullCharacterKeyboard-Probing & ASCII-Fallback (#4)
    // - Headless Streaming-Modus nach WOL (#1)
    // - Audio-Only / Bild-aus-Makro & 1.-Ebene-Sleep-Timer (#5)
    // - ZIP/JSON-Import & Multi-TV-Sender-Spiegelung (#2)
    // -------------------------------------------------------------------------

    fun searchGlobalEpg(query: String) {
        val trimmed = query.trim()
        _uiState.update { it.copy(epgSearchQuery = query) }
        epgSearchJob?.cancel()
        if (trimmed.length < 2) {
            _uiState.update { it.copy(epgSearchResults = emptyList(), isSearchingEpg = false) }
            return
        }
        epgSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearchingEpg = true) }
            try {
                delay(180L)
                val state = _uiState.value
                val tokens = trimmed.lowercase(java.util.Locale.ROOT).split(Regex("\\s+")).filter { it.length >= 2 }
                val allChannels = state.channels.items
                val localLoadedHits = state.epg.items.filter { ev ->
                    val hay = "${ev.title} ${ev.shortInfo} ${ev.description} ${ev.channelName}".lowercase(java.util.Locale.ROOT)
                    tokens.all { hay.contains(it) }
                }
                val externalHits = runCatching {
                    externalEpgRepository?.searchProgrammes(
                        query = trimmed,
                        channels = allChannels,
                        onlyCurrentAndUpcoming = true,
                        maxResults = 80,
                    ).orEmpty()
                }.getOrDefault(emptyList())

                val merged = (localLoadedHits + externalHits)
                    .distinctBy { ev ->
                        "${ExternalEpgRepository.normalizeChannelKey(ev.channelName)}|${ev.startTimeEpochSeconds ?: ev.startTimeRaw}|${ev.title.lowercase(java.util.Locale.ROOT)}"
                    }
                    .sortedWith(
                        compareBy<EpgEventItem>(
                            { if (it.isCurrent) 0 else 1 },
                            { it.startTimeEpochSeconds ?: Long.MAX_VALUE },
                        ),
                    )
                    .take(100)

                _uiState.update {
                    it.copy(
                        epgSearchResults = merged,
                        isSearchingEpg = false,
                    )
                }
            } finally {
                _uiState.update { it.copy(isSearchingEpg = false) }
            }
        }
    }

    fun clearEpgSearch() {
        epgSearchJob?.cancel()
        _uiState.update {
            it.copy(
                epgSearchQuery = "",
                epgSearchResults = emptyList(),
                isSearchingEpg = false,
            )
        }
    }

    fun probeFullCharacterKeyboardFeature() {
        val state = _uiState.value
        if (state.isFullCharacterKeyboardSupported != null) return
        val host = state.settings.effectiveTvIp
        val clientId = state.settings.effectiveClientId
        if (host.isBlank() || clientId.isNullOrBlank() || !state.chassisCapabilities.supportsLegacySoapApi) return

        viewModelScope.launch {
            val probed = runCatching {
                soapClient.getFeature(host = host, clientId = clientId, featureName = "FullCharacterKeyboard")
            }.getOrNull() ?: return@launch
            _uiState.update { current ->
                val filtered = current.tvFeatures.filterNot { it.name.equals("FullCharacterKeyboard", ignoreCase = true) }
                current.copy(tvFeatures = filtered + probed)
            }
        }
    }

    private fun launchHeadlessStreamAfterWake(
        tvName: String,
        preferredChannel: ChannelItem?,
    ) {
        val state = _uiState.value
        val candidateChannel = preferredChannel
            ?: state.channels.items.firstOrNull { !it.isExternalInput && it.locator.isNotBlank() }
        val candidateDr = state.drPlusArchive.items.firstOrNull {
            it.locator.isNotBlank() || !it.streamingUrl.isNullOrBlank()
        }

        _uiState.update {
            it.copy(
                headlessStreamingPending = false,
                headlessStreamingStatus = null,
            )
        }
        when {
            candidateChannel != null -> {
                _uiState.update {
                    it.copy(infoBanner = "▶ Streaming-Modus ($tvName): Starte „${candidateChannel.caption}“ auf dem Smartphone…")
                }
                streamChannelOnPhone(candidateChannel)
            }
            candidateDr != null -> {
                _uiState.update {
                    it.copy(infoBanner = "▶ Streaming-Modus ($tvName): Starte DR+ „${candidateDr.caption}“ auf dem Smartphone…")
                }
                streamDRPlusOnPhone(candidateDr)
            }
            else -> {
                _uiState.update {
                    it.copy(infoBanner = "✓ $tvName ist im Streaming-Modus bereit (Panel aus). Wähle einen Sender oder eine DR+-Aufnahme für die Handy-Wiedergabe.")
                }
            }
        }
    }

    /**
     * Langer Druck auf `63` (BACK/END): schließt auf Loewe SL3xx/SL4xx alle offenen Einblendungen
     * zuverlässig, ohne im menüfreien Kontext ein Menü zu öffnen (im Gegensatz zu kurzem `63`).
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

    /**
     * „Audio-Only / Bild aus“:
     * Prüft live den aktuellen TV-Wiedergabemodus (`GetCurrentStatus` + DLNA Port 1545),
     * sendet vorab einen langen Druck auf `63` (schließt alle offenen Einblendungen ohne Menü-Aufruf)
     * und führt danach die exakte modusabhängige Sequenz aus:
     * - Live-TV-Betrieb: `11` → **11×** `33` → `38`
     * - DR+-Wiedergabe: `11` → **9×** `33` → `38`
     * - DLNA-Betrieb: `11` → **7×** `33` → `38`
     * - Radiomodus: `GREEN (26)`
     * Alternativ Radiomodus (`RC 73`), Grüne Taste (`RC 26`) oder eigenes RC-Makro.
     */
    fun triggerAudioOnlyMode() {
        val snap = _uiState.value
        val settings = snap.settings
        val (host, clientId) = requirePairedCredentials("Bild aus / Audio-Only") ?: return
        launchGuarded("Bild aus / Audio-Only", showGlobalBusy = false) {
            val needsLiveContext = settings.audioOnlyMode == AudioOnlyMode.TV_SCREEN_OFF_MENU ||
                settings.audioOnlyMode == AudioOnlyMode.CUSTOM_RC_MACRO
            val liveStatus = if (needsLiveContext) {
                runCatching { soapClient.getCurrentStatus(host = host, clientId = clientId) }.getOrNull()
                    ?: snap.currentStatus
            } else {
                snap.currentStatus
            }
            val liveDlna = if (needsLiveContext) {
                runCatching { dlnaClient.fetchTvActiveDlnaPlayback(host = host) }.getOrNull()
                    ?: snap.activeTvDlnaPlayback
            } else {
                snap.activeTvDlnaPlayback
            }
            val isKnownRadio = if (needsLiveContext) {
                val loc = liveStatus?.locator?.trim().orEmpty()
                val svc = liveStatus?.serviceName?.trim().orEmpty()
                val radioKey = snap.activeTv?.id?.ifBlank { null } ?: host
                val offlineSnap = runCatching { offlineChannelTablesStore?.load(radioKey) }.getOrNull()
                val radioViews = buildSet {
                    snap.channelLists
                        .filter { it.name.contains("radio", ignoreCase = true) || it.effectiveViewId.contains("radio", ignoreCase = true) }
                        .forEach { add(it.effectiveViewId) }
                    offlineSnap?.channelLists
                        ?.filter { it.name.contains("radio", ignoreCase = true) || it.effectiveViewId.contains("radio", ignoreCase = true) }
                        ?.forEach { add(it.effectiveViewId) }
                }
                val radioChannels = offlineSnap?.channelsByView
                    ?.filterKeys { view -> view in radioViews || view.contains("radio", ignoreCase = true) }
                    ?.values
                    ?.flatten()
                    .orEmpty()
                val matchedInOffline = (loc.isNotBlank() || svc.isNotBlank()) && radioChannels.any { ch ->
                    (loc.isNotBlank() && ch.locator.equals(loc, ignoreCase = true)) ||
                        (svc.isNotBlank() && ch.caption.equals(svc, ignoreCase = true))
                }
                val activeListIsRadio = snap.selectedChannelListView.contains("radio", ignoreCase = true) &&
                    snap.channels.items.any { ch ->
                        (loc.isNotBlank() && ch.locator.equals(loc, ignoreCase = true)) ||
                            (svc.isNotBlank() && ch.caption.equals(svc, ignoreCase = true))
                    }
                matchedInOffline || activeListIsRadio
            } else {
                false
            }
            val isYouTubeRunning = snap.tvApps.firstOrNull { it.isYouTube }?.dialRunning == true
            val playbackContext = de.loewe.remote.data.control.LoeweQuickActionDispatcher.detectScreenOffContext(
                status = liveStatus,
                activeDlnaPlayback = liveDlna,
                isKnownRadioChannel = isKnownRadio,
                isYouTubeRunning = isYouTubeRunning,
            )
            val sendLong63 = de.loewe.remote.data.control.LoeweQuickActionDispatcher.shouldPrependLongPress63(
                audioOnlyMode = settings.audioOnlyMode,
                playbackContext = playbackContext,
            )
            val keys = de.loewe.remote.data.control.LoeweQuickActionDispatcher.buildScreenOffKeySequence(
                audioOnlyMode = settings.audioOnlyMode,
                customMacroCsv = settings.audioOnlyMacroCsv,
                playbackContext = playbackContext,
            )
            val prefixLabel = if (sendLong63) "63 lang → " else ""
            val modeLabel = when (settings.audioOnlyMode) {
                AudioOnlyMode.TV_SCREEN_OFF_MENU ->
                    "Bild aus (${playbackContext.label}: ${prefixLabel}11 → ${playbackContext.downSteps}× 33 → 38)"
                AudioOnlyMode.RADIO_DIRECT -> "Radiomodus (Audio-Only)"
                AudioOnlyMode.GREEN_SCREEN_OFF -> "Bild aus (Grüne Taste)"
                AudioOnlyMode.CUSTOM_RC_MACRO -> "Bild-aus-Makro (${prefixLabel}${keys.joinToString(",")})"
            }
            android.util.Log.d(
                "LoeweScreenOff",
                "context=$playbackContext sendLong63=$sendLong63 power=${liveStatus?.power} mode=${liveStatus?.playbackMode} loc=${liveStatus?.locator} svc=${liveStatus?.serviceName} dlna=${liveDlna?.transportState} knownRadio=$isKnownRadio",
            )
            _uiState.update {
                it.copy(
                    activeMacroNotice = "Bild aus (${playbackContext.label}) wird am TV ausgeführt…\nBitte während dieses Makros keine Tasten auf der Fernbedienung oder in der App drücken – parallele Bedienung kann das Ergebnis beeinträchtigen.",
                )
            }
            try {
                if (sendLong63) {
                    sendCloseAllOverlaysLongPress(host, clientId)
                    delay(380L)
                }
                keys.forEachIndexed { idx, keyCode ->
                    soapClient.injectRCKey(
                        host = host,
                        clientId = clientId,
                        events = listOf(
                            RCKeyEvent(value = keyCode, mode = RCKeyMode.PRESS),
                            RCKeyEvent(value = keyCode, mode = RCKeyMode.RELEASE),
                        ),
                    )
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
            } finally {
                _uiState.update { it.copy(activeMacroNotice = null) }
            }
            _uiState.update {
                it.copy(
                    infoBanner = "✓ $modeLabel am TV ausgelöst.",
                    error = null,
                )
            }
        }
    }

    /**
     * Öffnet direkt das echte TV-Timer- / Sleep-Timer-Menü am Loewe TV:
     * zuerst `BACK (63)` in die Normalansicht, dann langer Druck auf `DR+ / TIMER` (Code 91).
     */
    fun openTvTimerMenu() {
        val (host, clientId) = requirePairedCredentials("TV-Timer-Menü") ?: return
        launchGuarded("TV-Timer-Menü", showGlobalBusy = false) {
            sendCloseAllOverlaysLongPress(host, clientId)
            delay(380L)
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
            _uiState.update {
                it.copy(
                    infoBanner = "✓ Echtes TV-Timer-/Sleep-Timer-Menü am TV geöffnet.",
                    error = null,
                )
            }
        }
    }

    fun saveRestApiConfig(enabled: Boolean, port: Int, token: String) {
        val clampedPort = port.coerceIn(1024, 65535)
        viewModelScope.launch {
            preferencesStore.saveRestApiConfig(enabled, clampedPort, token)
            val ctx = appContextForServices
            if (ctx != null) {
                if (enabled) {
                    LoeweRestApiForegroundService.start(ctx, clampedPort, token)
                    val ip = LoeweRestApiServer.resolveLocalIpv4Address()
                    _uiState.update {
                        it.copy(
                            restApiServerUrl = "http://$ip:$clampedPort",
                            infoBanner = "✓ REST-API gestartet: http://$ip:$clampedPort/api/v1/health",
                        )
                    }
                } else {
                    LoeweRestApiForegroundService.stop(ctx)
                    _uiState.update {
                        it.copy(
                            restApiServerUrl = null,
                            infoBanner = "REST-API-Webserver gestoppt.",
                        )
                    }
                }
            }
        }
    }

    fun requestWidgetLaunchTarget(target: String) {
        _uiState.update { it.copy(pendingWidgetLaunchTarget = target.trim().uppercase()) }
    }

    fun consumeWidgetLaunchTarget() {
        _uiState.update { it.copy(pendingWidgetLaunchTarget = null) }
    }

    fun triggerDirectVoiceRecognition() {
        _uiState.update { it.copy(pendingVoiceRecognitionTrigger = System.currentTimeMillis()) }
    }

    fun consumeVoiceRecognitionTrigger() {
        _uiState.update { it.copy(pendingVoiceRecognitionTrigger = 0L) }
    }

    fun saveAppAccentColor(accent: de.loewe.remote.data.persistence.AssistOledAccent) {
        viewModelScope.launch {
            preferencesStore.saveAppAccentColor(accent)
            _uiState.update {
                it.copy(infoBanner = "✓ App-Akzentfarbe umgestellt: ${accent.label}.")
            }
        }
    }

    fun saveAssistOledSlotConfig(
        slots: List<de.loewe.remote.data.persistence.OledSlotItem>,
        artworkMode: de.loewe.remote.data.persistence.OledArtworkMode,
        artworkLayout: de.loewe.remote.data.persistence.OledArtworkLayout,
        displaySize: de.loewe.remote.data.persistence.OledDisplaySize,
        growCoverOnHiddenRows: Boolean,
        barMode: de.loewe.remote.data.persistence.OledBarMode,
        showClockAndBattery: Boolean,
    ) {
        viewModelScope.launch {
            preferencesStore.saveAssistOledSlotConfig(
                slots = slots,
                artworkMode = artworkMode,
                artworkLayout = artworkLayout,
                displaySize = displaySize,
                growCoverOnHiddenRows = growCoverOnHiddenRows,
                barMode = barMode,
                showClockAndBattery = showClockAndBattery,
            )
            _uiState.update {
                it.copy(infoBanner = "✓ Assist-Media-OLED aktualisiert (${displaySize.label}).")
            }
        }
    }

    fun saveAssistOledDisplayConfig(
        content: de.loewe.remote.data.persistence.AssistOledContent,
        accent: de.loewe.remote.data.persistence.AssistOledAccent,
        showEpg: Boolean,
        showVolumeBar: Boolean,
        showClockAndBattery: Boolean,
        showNetworkInfo: Boolean,
    ) {
        viewModelScope.launch {
            preferencesStore.saveAssistOledDisplayConfig(
                content = content,
                accent = accent,
                showEpg = showEpg,
                showVolumeBar = showVolumeBar,
                showClockAndBattery = showClockAndBattery,
                showNetworkInfo = showNetworkInfo,
            )
            _uiState.update {
                it.copy(infoBanner = "✓ Assist-Media-OLED aktualisiert (${accent.label}).")
            }
        }
    }

    fun consumePendingDrPlusSearchQuery() {
        _uiState.update { it.copy(pendingDrPlusSearchQuery = null) }
    }

    fun consumePendingDlnaSearchQuery() {
        _uiState.update { it.copy(pendingDlnaSearchQuery = null) }
    }

    fun saveWidgetConfig(
        layoutMode: de.loewe.remote.data.persistence.WidgetLayoutMode,
        slot1: de.loewe.remote.data.persistence.WidgetSlotFunction,
        slot2: de.loewe.remote.data.persistence.WidgetSlotFunction,
        mainKeys: List<de.loewe.remote.data.persistence.WidgetSlotFunction> = _uiState.value.settings.widgetMainKeys,
    ) {
        viewModelScope.launch {
            preferencesStore.saveWidgetConfig(layoutMode, slot1, slot2, mainKeys)
            _uiState.update {
                it.copy(infoBanner = "✓ Widget-Tasten & Layout (${layoutMode.label}) aktualisiert.")
            }
            delay(80L)
            pushGlanceWidgetSync()
        }
    }

    private fun pushGlanceWidgetSync() {
        val ctx = appContextForServices ?: return
        val snap = _uiState.value
        val tvName = snap.effectiveDeviceInfo.modelName
        val st = snap.currentStatus
        val recBadge = if (snap.isDrPlusRecordingActive) " · ● REC" else ""
        val dlnaActive = snap.activeTvDlnaPlayback?.takeIf { it.isActivePlayback }
        val statusText = when {
            st == null -> "Bereit · ↻"
            st.isStandby -> "Standby$recBadge"
            dlnaActive != null -> {
                val vol = st.volume?.let { v -> if (st.isMuted == true) " · MUTE" else " · $v%" }.orEmpty()
                "DLNA: ${dlnaActive.currentTrackTitle?.take(22) ?: "Stream"}$vol"
            }
            else -> {
                val base = st.serviceName?.takeIf { it.isNotBlank() } ?: "TV EIN"
                val vol = st.volume?.let { v -> if (st.isMuted == true) " · MUTE" else " · $v%" }.orEmpty()
                "$base$vol$recBadge"
            }
        }
        val activeTimers = snap.timers.items.size
        val epgTitle = st?.currentEventTitle?.takeIf { it.isNotBlank() }
        val infoParts = buildList {
            if (!epgTitle.isNullOrBlank()) add("EPG: $epgTitle")
            if (snap.isDrPlusRecordingActive) add("● Aufnahme aktiv")
            if (activeTimers > 0) add("$activeTimers Timer")
        }
        val infoStrip = infoParts.joinToString(" · ")
            .ifBlank { if (st?.isStandby == true) "TV im Standby · ↻ zum Prüfen" else "EPG & Timer synchronisiert" }

        val favChannels = snap.channels.items.filter { !it.isExternalInput && it.caption.isNotBlank() }
        val f1 = favChannels.getOrNull(0)?.caption
        val f2 = favChannels.getOrNull(1)?.caption
        val nowTitleText = epgTitle?.let { "JETZT: $it" } ?: st?.serviceName?.let { "LIVE: $it" }
        val nextLineText = buildList {
            if (snap.isDrPlusRecordingActive) add("● DR+ Aufnahme aktiv")
            if (activeTimers > 0) add("$activeTimers Timer programmiert")
        }.joinToString(" · ").takeIf { it.isNotBlank() }
        viewModelScope.launch {
            de.loewe.remote.widget.LoeweBuddyGlanceWidget.syncFromApp(
                context = ctx,
                tvName = tvName,
                statusLine = statusText,
                fav1Label = f1,
                fav2Label = f2,
                infoStrip = infoStrip,
                nowTitle = nowTitleText,
                nextLine = nextLineText,
                activeTimerCount = activeTimers,
                layoutMode = snap.settings.widgetLayoutMode,
                mainKeys = snap.settings.widgetMainKeys,
                slot1 = snap.settings.widgetSlot1,
                slot2 = snap.settings.widgetSlot2,
            )
        }
    }

    private fun parseHmsToSeconds(raw: String?): Int {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank() || clean.equals("NOT_IMPLEMENTED", ignoreCase = true)) return 0
        val parts = clean.split(':')
        if (parts.size != 3) return 0
        val h = parts[0].toIntOrNull() ?: return 0
        val m = parts[1].toIntOrNull() ?: return 0
        val s = parts[2].substringBefore('.').toIntOrNull() ?: return 0
        return (h * 3600 + m * 60 + s).coerceAtLeast(0)
    }

    private fun formatSecondsClock(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    fun saveAudioOnlyConfig(mode: AudioOnlyMode, macroCsv: String) {
        viewModelScope.launch {
            preferencesStore.saveAudioOnlyConfig(mode, macroCsv)
            _uiState.update {
                it.copy(infoBanner = "✓ Audio-Only-Aktion gespeichert.")
            }
        }
    }

    fun saveUiVisualStyle(style: de.loewe.remote.data.persistence.UiVisualStyle) {
        viewModelScope.launch {
            preferencesStore.saveUiVisualStyle(style)
            val label = when (style) {
                de.loewe.remote.data.persistence.UiVisualStyle.BUDDY -> "Loewe Buddy"
                de.loewe.remote.data.persistence.UiVisualStyle.LOEWE_MINIMAL -> "Schlicht (Loewe-os4)"
            }
            _uiState.update {
                it.copy(infoBanner = "✓ Hinweis- & Animationsstil auf „$label“ umgestellt.")
            }
        }
    }

    fun unlockSecretOptions() {
        viewModelScope.launch {
            preferencesStore.saveSecretOptions(unlocked = true, showLoeweBrandWordmark = true)
            _uiState.update {
                it.copy(
                    infoBanner = "✓ Secret Options dauerhaft freigeschaltet – klassisches LOEWE.-Logo auf der Assist aktiviert.",
                    error = null,
                )
            }
        }
    }

    fun setShowLoeweBrandWordmark(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.saveSecretOptions(unlocked = true, showLoeweBrandWordmark = enabled)
            _uiState.update {
                it.copy(
                    infoBanner = if (enabled) {
                        "✓ Klassisches LOEWE.-Logo auf der Assist eingeblendet."
                    } else {
                        "✓ LOEWE.-Logo auf der Assist ausgeblendet."
                    },
                )
            }
        }
    }

    /**
     * Echtes TV-Sleep-Timer-Makro für Loewe SL3xx/SL4xx:
     * 1. `BACK (63)` → sichere Normalansicht
     * 2. Langer Druck auf `TIMER (91)` → öffnet TV-Sleep-Timer
     * 3. `N × RIGHT (16)` → wählt Intervall (`15→1, 30→2, 45→3, 60→4, 90→5, 120→6`)
     * 4. `OK (38)` → übernimmt den TV-Sleep-Timer
     * 5. `BACK (63)` → schließt das Menü wieder
     */
    fun startSleepTimer(minutes: Int) {
        val (host, clientId) = requirePairedCredentials("TV-Sleep-Timer") ?: return
        val rightSteps = de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerRightSteps(minutes)
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        launchGuarded("TV-Sleep-Timer", showGlobalBusy = false) {
            _uiState.update {
                it.copy(
                    activeMacroNotice = "TV-Sleep-Timer ($minutes Min.) wird per Makro eingestellt…\nBitte während dieses Makros keine Tasten auf der Fernbedienung oder in der App drücken – parallele Bedienung kann das Ergebnis beeinträchtigen.",
                )
            }
            try {
                // 1. Mit langem Druck auf 63 alle offenen Einblendungen schließen (ohne Menü-Aufruf)
                sendCloseAllOverlaysLongPress(host, clientId)
                delay(380L)
                // 2. Echtes TV-Timer-/Sleep-Timer-Menü per langem Druck auf TIMER (91) öffnen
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
                delay(650L)
                // 3. Intervall über N× RECHTS wählen (15, 30, 45, 60, 90, 120 Min.)
                repeat(rightSteps) { step ->
                    soapClient.injectRCKey(
                        host = host,
                        clientId = clientId,
                        events = listOf(
                            RCKeyEvent(value = LoeweRCKeys.RIGHT, mode = RCKeyMode.PRESS),
                            RCKeyEvent(value = LoeweRCKeys.RIGHT, mode = RCKeyMode.RELEASE),
                        ),
                    )
                    delay(if (step < rightSteps - 1) 240L else 320L)
                }
                // 4. Mit OK bestätigen
                soapClient.injectRCKey(
                    host = host,
                    clientId = clientId,
                    events = listOf(
                        RCKeyEvent(value = LoeweRCKeys.OK, mode = RCKeyMode.PRESS),
                        RCKeyEvent(value = LoeweRCKeys.OK, mode = RCKeyMode.RELEASE),
                    ),
                )
                delay(350L)
                // 5. Menü mit 2× BACK vollständig schließen
                soapClient.injectRCKey(
                    host = host,
                    clientId = clientId,
                    events = listOf(
                        RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.PRESS),
                        RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.RELEASE),
                    ),
                )
                delay(350L)
                soapClient.injectRCKey(
                    host = host,
                    clientId = clientId,
                    events = listOf(
                        RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.PRESS),
                        RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.RELEASE),
                    ),
                )
            } finally {
                _uiState.update { it.copy(activeMacroNotice = null) }
            }
            _uiState.update {
                it.copy(
                    sleepTimerTotalMinutes = minutes,
                    sleepTimerRemainingSec = null,
                    infoBanner = "✓ TV-Sleep-Timer auf $minutes Min. gestellt ($rightSteps× Rechts → OK → 2× BACK).",
                    error = null,
                )
            }
        }
    }

    /**
     * Löscht den aktiven TV-Sleep-Timer per Makro:
     * Navigiert von der zuletzt gesetzten Einstellung um `(steps + 1)` nach links (über 15 Min. hinaus auf „Aus“),
     * bestätigt mit `OK (38)` und schließt mit 2× `BACK`.
     */
    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val lastMins = _uiState.value.sleepTimerTotalMinutes
        val creds = requirePairedCredentials("TV-Sleep-Timer löschen")
        if (creds == null) {
            _uiState.update {
                it.copy(
                    sleepTimerRemainingSec = null,
                    sleepTimerTotalMinutes = 0,
                )
            }
            return
        }
        val (host, clientId) = creds
        val leftSteps = de.loewe.remote.data.control.LoeweQuickActionDispatcher.tvSleepTimerCancelLeftSteps(lastMins)
        launchGuarded("TV-Sleep-Timer löschen", showGlobalBusy = false) {
            _uiState.update {
                it.copy(
                    activeMacroNotice = "TV-Sleep-Timer wird per Makro gelöscht…\nBitte während dieses Makros keine Tasten auf der Fernbedienung oder in der App drücken – parallele Bedienung kann das Ergebnis beeinträchtigen.",
                )
            }
            try {
                sendCloseAllOverlaysLongPress(host, clientId)
                delay(380L)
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
                delay(650L)
                repeat(leftSteps) { step ->
                    soapClient.injectRCKey(
                        host = host,
                        clientId = clientId,
                        events = listOf(
                            RCKeyEvent(value = LoeweRCKeys.LEFT, mode = RCKeyMode.PRESS),
                            RCKeyEvent(value = LoeweRCKeys.LEFT, mode = RCKeyMode.RELEASE),
                        ),
                    )
                    delay(if (step < leftSteps - 1) 240L else 320L)
                }
                soapClient.injectRCKey(
                    host = host,
                    clientId = clientId,
                    events = listOf(
                        RCKeyEvent(value = LoeweRCKeys.OK, mode = RCKeyMode.PRESS),
                        RCKeyEvent(value = LoeweRCKeys.OK, mode = RCKeyMode.RELEASE),
                    ),
                )
                delay(350L)
                soapClient.injectRCKey(
                    host = host,
                    clientId = clientId,
                    events = listOf(
                        RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.PRESS),
                        RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.RELEASE),
                    ),
                )
                delay(350L)
                soapClient.injectRCKey(
                    host = host,
                    clientId = clientId,
                    events = listOf(
                        RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.PRESS),
                        RCKeyEvent(value = LoeweRCKeys.BACK, mode = RCKeyMode.RELEASE),
                    ),
                )
            } finally {
                _uiState.update { it.copy(activeMacroNotice = null) }
            }
            _uiState.update {
                it.copy(
                    sleepTimerRemainingSec = null,
                    sleepTimerTotalMinutes = 0,
                    infoBanner = "✓ TV-Sleep-Timer gelöscht ($leftSteps× Links → OK → 2× BACK).",
                    error = null,
                )
            }
        }
    }

    /**
     * v1.7.0 Importiert Sendertabellen-Backups transparent aus `.zip`-Archiven ODER `.json`-Dateien.
     */
    fun importChannelListBackupBytes(raw: ByteArray) {
        val parsed = runCatching { ChannelBackupZipCodec.decodeAnyBytes(raw) }.getOrDefault(emptyList())
        if (parsed.isEmpty()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Die importierte JSON/ZIP-Datei enthält keine gültige Sendertabelle.",
                        actionName = "Import",
                    ),
                )
            }
            return
        }
        viewModelScope.launch {
            var latest = _uiState.value.channelBackups
            parsed.forEach { snap ->
                latest = channelBackupStore?.save(snap) ?: (listOf(snap) + latest)
            }
            _uiState.update {
                it.copy(
                    channelBackups = latest,
                    infoBanner = "✓ ${parsed.size} Sendertabellen-Sicherung(en) importiert.",
                    error = null,
                )
            }
        }
    }

    /**
     * v1.7.0 Multi-TV-Sender-Spiegelung:
     * Liest den Senderkatalog des Ziel-TVs (TV B), ordnet die Sender des Backups (von TV A) per
     * [MultiTvChannelMirrorMatcher] (Locator → exakter Name → Basisname/HD) zu und schreibt die
     * neue Favoritenliste direkt auf TV B.
     */
    fun mirrorChannelBackupToTargetTv(
        backupId: String,
        targetTvId: String,
        customTargetName: String? = null,
    ) {
        val state = _uiState.value
        val backup = state.channelBackups.firstOrNull { it.id == backupId } ?: return
        val targetTv = state.settings.tvProfiles.firstOrNull { it.id == targetTvId }
        val initialTargetCid = targetTv?.clientId
        if (targetTv == null || targetTv.ip.isBlank() || initialTargetCid.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    error = LoeweUiError(
                        kind = LoeweErrorKind.VALIDATION,
                        message = "Ziel-TV ist nicht gekoppelt oder hat keine IP-Adresse.",
                        hint = "Wähle den Ziel-TV zuerst einmal aus und kopple ihn im Setup.",
                        actionName = "Multi-TV-Spiegelung",
                    ),
                )
            }
            return
        }

        val targetHost = targetTv.ip
        val targetName = customTargetName?.trim().takeIf { !it.isNullOrBlank() } ?: "${backup.listName} (Spiegel)"
        launchGuarded("Multi-TV-Spiegelung (${targetTv.displayName})", showGlobalBusy = false) {
            _uiState.update { it.copy(isMirroringChannelList = true) }
            try {
                var activeCid: String = initialTargetCid
                val targetLists = runCatching {
                    soapClient.getListOfChannelLists(targetHost, activeCid, forceRefresh = true).lists
                }.getOrElse {
                    val refreshed = refreshSessionSilently(targetHost)
                    if (!refreshed.isNullOrBlank()) activeCid = refreshed
                    soapClient.getListOfChannelLists(targetHost, activeCid, forceRefresh = true).lists
                }

                // Größte Empfangsliste (z. B. ASTRA / Alle Sender) auf dem Ziel-TV laden
                val catalogView = targetLists
                    .filterNot { it.isEditableFavoriteList }
                    .maxByOrNull { it.itemCount ?: 0 }
                    ?: targetLists.firstOrNull()
                    ?: error("Auf „${targetTv.displayName}“ wurden keine Senderlisten gefunden.")

                val targetCatalog = soapClient.getChannelList(
                    host = targetHost,
                    clientId = activeCid,
                    channelListView = catalogView.effectiveViewId,
                    startIndex = 0,
                    maxItems = maxOf(500, catalogView.itemCount ?: 500),
                    forceRefresh = true,
                ).items

                val plan = MultiTvChannelMirrorMatcher.buildMirrorPlan(
                    sourceChannels = backup.channels,
                    targetCatalog = targetCatalog,
                )
                val locators = plan.matchedChannels.mapNotNull { it.locator.trim().takeIf { l -> l.isNotBlank() } }.distinct()
                if (locators.isEmpty()) {
                    error("Auf „${targetTv.displayName}“ konnte kein Sender aus „${backup.listName}“ zugeordnet werden.")
                }

                val created = soapClient.addFavoriteList(host = targetHost, clientId = activeCid, name = targetName)
                if (!created) {
                    error("„${targetTv.displayName}“ konnte die Liste „$targetName“ nicht anlegen.")
                }
                val afterLists = soapClient.getListOfChannelLists(targetHost, activeCid, forceRefresh = true).lists
                val newFav = afterLists.lastOrNull {
                    it.isEditableFavoriteList && it.name.equals(targetName, ignoreCase = true)
                } ?: afterLists.lastOrNull { it.isEditableFavoriteList }
                    ?: error("Neu angelegte Liste „$targetName“ auf „${targetTv.displayName}“ nicht gefunden.")

                locators.chunked(40).forEach { chunk ->
                    val ok = soapClient.addServicesToFavoriteList(
                        host = targetHost,
                        clientId = activeCid,
                        viewName = newFav.effectiveViewId,
                        locators = chunk,
                    )
                    if (!ok) error("Fehler beim Übertragen der Sender auf „${targetTv.displayName}“.")
                }

                val unmatchedSuffix = if (plan.unmatchedNames.isNotEmpty()) {
                    " (${plan.unmatchedNames.size} auf Ziel-TV nicht empfangen)"
                } else {
                    ""
                }
                _uiState.update {
                    it.copy(
                        infoBanner = "✓ „$targetName“ auf ${targetTv.displayName} gespiegelt: ${locators.size} Sender zugeordnet$unmatchedSuffix.",
                        error = null,
                    )
                }
            } finally {
                _uiState.update { it.copy(isMirroringChannelList = false) }
            }
        }
    }

    internal fun normalizeForAsciiKeyboardFallback(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                'ä' -> append("ae")
                'ö' -> append("oe")
                'ü' -> append("ue")
                'Ä' -> append("Ae")
                'Ö' -> append("Oe")
                'Ü' -> append("Ue")
                'ß' -> append("ss")
                'é', 'è', 'ê' -> append('e')
                'á', 'à', 'â' -> append('a')
                'ó', 'ò', 'ô' -> append('o')
                'ú', 'ù', 'û' -> append('u')
                'ñ' -> append('n')
                'ç' -> append('c')
                else -> append(ch)
            }
        }
    }

    fun removeChannelFromFavoriteList(channel: ChannelItem) {
        val state = _uiState.value
        val activeView = state.selectedChannelListView.trim()
        val idxInList = state.channels.items.indexOfFirst { it.uuid == channel.uuid && it.locator == channel.locator }
        val currentNum = if (idxInList >= 0) idxInList + 1 else (channel.channelNumber ?: 0)
        if (activeView.isBlank() || currentNum < 1) return

        val (host, clientId) = requirePairedCredentials("RemoveServicesFavoriteList") ?: return
        launchGuarded("Sender löschen", showGlobalBusy = false) {
            _uiState.update { it.copy(isEditingChannelList = true) }
            try {
                val ok = soapClient.removeServicesFromFavoriteList(
                    host = host,
                    clientId = clientId,
                    viewName = activeView,
                    numBegin = currentNum,
                    numEnd = currentNum,
                )
                if (!ok) {
                    error("Der TV hat das Entfernen von „${channel.caption}“ abgelehnt.")
                }
                val reloadCount = maxOf(50, state.channels.items.size)
                loadChannelListInternal(
                    host = host,
                    clientId = clientId,
                    channelListView = activeView,
                    startIndex = 0,
                    maxItems = reloadCount,
                    forceRefresh = true,
                )
                _uiState.update {
                    it.copy(
                        infoBanner = "✓ „${channel.caption}“ aus der Favoritenliste entfernt.",
                        error = null,
                    )
                }
            } finally {
                _uiState.update { it.copy(isEditingChannelList = false) }
            }
        }
    }


    /**
     * Lädt Sender aus der Hauptempfangsliste (z. B. ASTRA1 19,2°E / Kabel) als durchsuchbare Quelle
     * zum Hinzufügen neuer Sender in eine Favoritenliste.
     */
    fun loadSourceChannelsForFavoriteEditor(preferredSourceView: String? = null) {
        val (host, clientId) = requirePairedCredentials("GetChannelList") ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSourceCatalog = true) }
            try {
                val lists = _uiState.value.channelLists.ifEmpty {
                    runCatching { soapClient.getListOfChannelLists(host, clientId, forceRefresh = false).lists }
                        .getOrDefault(emptyList())
                }
                val sourceList = preferredSourceView?.takeIf { it.isNotBlank() }?.let { pref ->
                    lists.firstOrNull { it.effectiveViewId == pref }
                } ?: lists
                    .filter { !it.isEditableFavoriteList && !it.isAvInputList }
                    .maxByOrNull { it.itemCount ?: 0 }
                    ?: lists.firstOrNull { !it.isAvInputList }
                    ?: lists.firstOrNull()

                val sourceView = sourceList?.effectiveViewId ?: return@launch

                // Schnellpfad (~300 ms): ExportServiceLists liefert alle ~500 Empfangssender in
                // einem einzigen Aufruf mit echten Namen, Programmplätzen & gültigen channel://-Locators.
                val exported = runCatching {
                    soapClient.exportServiceListChannels(
                        host = host,
                        clientId = clientId,
                        targetListViewId = sourceView,
                    )
                }.getOrNull()
                if (exported != null && exported.second.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            sourceCatalogChannels = exported.second,
                            sourceCatalogListName = exported.first.ifBlank { sourceList.name.ifBlank { sourceView } },
                            isLoadingSourceCatalog = false,
                        )
                    }
                    return@launch
                }

                // Fallback für ältere Chassis ohne ExportServiceLists: GetChannelList + GetMediaItem
                val collected = mutableListOf<ChannelItem>()
                val seenKeys = LinkedHashSet<String>()
                var start = 0
                val pageSize = 100
                val hardLimit = 300
                while (start < hardLimit) {
                    val page = soapClient.getChannelList(
                        host = host,
                        clientId = clientId,
                        channelListView = sourceView,
                        startIndex = start,
                        maxItems = pageSize,
                        forceRefresh = false,
                    )
                    if (page.items.isEmpty()) break
                    var addedInPage = 0
                    page.items.forEach { item ->
                        if (item.isExternalInput) return@forEach
                        val key = item.locator.ifBlank { item.uuid }
                        if (key.isNotBlank() && seenKeys.add(key)) {
                            collected += item
                            addedInPage++
                        }
                    }
                    start += page.items.size
                    val total = page.totalResults
                    if (addedInPage == 0 || page.items.size < pageSize || (total != null && start >= total)) {
                        break
                    }
                }
                val unresolvedUuids = collected
                    .filter { it.uuid.isNotBlank() && (isRawChannelUuid(it.caption) || it.locator.isBlank()) }
                    .take(120)
                    .map { it.uuid }
                val details = if (unresolvedUuids.isNotEmpty()) {
                    runCatching {
                        soapClient.getMediaItems(
                            host = host,
                            clientId = clientId,
                            mediaItemUuids = unresolvedUuids,
                            forceRefresh = false,
                        )
                    }.getOrDefault(emptyMap())
                } else {
                    emptyMap()
                }
                val resolvedCatalog = collected.mapIndexed { idx, ch ->
                    val d = details[ch.uuid]
                    val slot = d?.channelNumber ?: ch.channelNumber ?: (idx + 1)
                    val name = d?.title?.takeIf { it.isNotBlank() && !isRawChannelUuid(it) && it.toIntOrNull() == null }
                        ?: d?.shortInfo?.takeIf { it.isNotBlank() && !isRawChannelUuid(it) }
                        ?: ch.caption
                    val loc = LoeweSoapClient.rewriteChannelLocatorForList(
                        locator = d?.locator?.ifBlank { ch.locator }.orEmpty(),
                        slotNumber = slot,
                        channelListView = sourceView,
                    )
                    ch.copy(caption = name, channelNumber = slot, locator = loc)
                }.filter { it.locator.isNotBlank() }

                _uiState.update {
                    it.copy(
                        sourceCatalogChannels = resolvedCatalog.ifEmpty { collected },
                        sourceCatalogListName = sourceList.name.ifBlank { sourceView },
                        isLoadingSourceCatalog = false,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoadingSourceCatalog = false) }
                handleError("Quellsenderliste laden", e)
            }
        }
    }

    fun addChannelsToFavoriteList(targetViewName: String, channels: List<ChannelItem>) {
        val cleanView = targetViewName.trim()
        val locators = channels.mapNotNull { ch -> ch.locator.trim().takeIf { it.isNotBlank() } }.distinct()
        if (cleanView.isBlank() || locators.isEmpty()) return

        val (host, clientId) = requirePairedCredentials("AddServicesFavoriteList") ?: return
        launchGuarded("Sender hinzufügen", showGlobalBusy = false) {
            _uiState.update { it.copy(isEditingChannelList = true) }
            try {
                val ok = soapClient.addServicesToFavoriteList(
                    host = host,
                    clientId = clientId,
                    viewName = cleanView,
                    locators = locators,
                )
                if (!ok) {
                    error("Der TV konnte die ausgewählten Sender nicht zur Favoritenliste hinzufügen.")
                }
                val reloadCount = maxOf(50, _uiState.value.channels.items.size + locators.size)
                loadChannelListInternal(
                    host = host,
                    clientId = clientId,
                    channelListView = cleanView,
                    startIndex = 0,
                    maxItems = reloadCount,
                    forceRefresh = true,
                )
                _uiState.update {
                    it.copy(
                        infoBanner = if (locators.size == 1) {
                            "✓ „${channels.first().caption}“ zur Favoritenliste hinzugefügt."
                        } else {
                            "✓ ${locators.size} Sender zur Favoritenliste hinzugefügt."
                        },
                        error = null,
                    )
                }
            } finally {
                _uiState.update { it.copy(isEditingChannelList = false) }
            }
        }
    }


    // -------------------------------------------------------------------------
    // Offizielle Remote API v1.0.47 Erweiterungen:
    // PIP, OSD-Nachricht (SetActionField), Live-TV-Settings (SetSetting),
    // Feature-Upgrades (GetFeature), Kindersicherung (GetParentalLock),
    // Storage-Volumes (GetVolumes) & Virtuelle Magazin-Senderlisten
    // -------------------------------------------------------------------------

    fun loadTvApiExtras() {
        val (host, clientId) = requirePairedCredentials("GetSettings") ?: return
        if (!_uiState.value.chassisCapabilities.supportsLegacySoapApi) return

        launchGuarded("TV-API-Details", showGlobalBusy = false) {
            _uiState.update { it.copy(isLoadingTvExtras = true) }
            try {
                val settingsRes = runCatching { soapClient.getSettings(host, clientId) }.getOrNull()
                val pipRes = runCatching { soapClient.getCurrentPlayback(host, clientId, player = 1) }.getOrNull()
                val activePipRes = resolveActivePipStatus(pipRes)
                val parentalRes = runCatching { soapClient.getParentalLock(host, clientId) }.getOrNull()
                val pvrVolumes = runCatching { soapClient.getStorageVolumes(host, clientId, hasPurpose = 0x200) }
                    .getOrDefault(emptyList())
                val allVolumes = if (pvrVolumes.isEmpty()) {
                    runCatching { soapClient.getStorageVolumes(host, clientId, hasPurpose = 0) }
                        .getOrDefault(emptyList())
                        .filter { it.isPvrArchive || it.isExternal || it.isTimeshift }
                } else {
                    pvrVolumes
                }
                val featuresRes = runCatching { soapClient.getKnownFeatures(host, clientId) }.getOrDefault(emptyList())
                _uiState.update {
                    it.copy(
                        tvSystemSettings = settingsRes ?: it.tvSystemSettings,
                        pipStatus = if (pipRes != null) activePipRes else it.pipStatus,
                        tvParentalLock = parentalRes ?: it.tvParentalLock,
                        tvStorageVolumes = if (allVolumes.isNotEmpty()) allVolumes else it.tvStorageVolumes,
                        tvFeatures = if (featuresRes.isNotEmpty()) featuresRes else it.tvFeatures,
                    )
                }
            } finally {
                _uiState.update { it.copy(isLoadingTvExtras = false) }
            }
        }
    }

    fun updateTvSystemSetting(name: String, value: String, label: String? = null) {
        val (host, clientId) = requirePairedCredentials("SetSetting") ?: return
        launchGuarded("TV-Einstellung ($name)", showGlobalBusy = false) {
            val ok = soapClient.setSetting(host, clientId, name = name, value = value)
            if (!ok) {
                error("TV hat Einstellung „${label ?: name}“ abgelehnt.")
            }
            val refreshed = runCatching { soapClient.getSettings(host, clientId) }.getOrNull()
            _uiState.update {
                it.copy(
                    tvSystemSettings = refreshed ?: it.tvSystemSettings,
                    infoBanner = "✓ ${label ?: name} am TV gespeichert.",
                    error = null,
                )
            }
        }
    }

    fun cycleTvAudioTrack(delta: Int = 1) {
        val (host, clientId) = requirePairedCredentials("Tonspur wechseln") ?: return
        launchGuarded("Tonspur wechseln", showGlobalBusy = false) {
            val currentSettings = _uiState.value.tvSystemSettings
                ?: runCatching { soapClient.getSettings(host, clientId) }.getOrNull()
            val current = currentSettings?.tvServiceAudioIndex ?: 0
            val candidate = (current + delta).coerceAtLeast(0)

            var ok = runCatching {
                soapClient.setSetting(
                    host = host,
                    clientId = clientId,
                    name = "TvServiceAudioIndex",
                    value = candidate.toString(),
                )
            }.getOrDefault(false)
            delay(280L)
            var refreshed = runCatching { soapClient.getSettings(host, clientId) }.getOrNull()
            var actual = refreshed?.tvServiceAudioIndex

            // Wenn der TV den nächsten Index ignoriert oder ablehnt (Ende der Tonspuren erreicht),
            // sauber auf Tonspur #0 zurückspringen!
            if ((!ok || actual == current) && current > 0 && delta > 0) {
                ok = runCatching {
                    soapClient.setSetting(
                        host = host,
                        clientId = clientId,
                        name = "TvServiceAudioIndex",
                        value = "0",
                    )
                }.getOrDefault(false)
                delay(280L)
                refreshed = runCatching { soapClient.getSettings(host, clientId) }.getOrNull()
                actual = refreshed?.tvServiceAudioIndex
            }

            val finalIndex = actual ?: candidate
            val changed = actual != null && actual != current
            val banner = when {
                changed -> "✓ Tonspur auf #$finalIndex gewechselt."
                ok && actual == null -> "✓ Tonspur #$candidate an TV gesendet."
                else -> "Aktiver Sender bietet nur eine Tonspur (aktiv: #$finalIndex)."
            }
            _uiState.update {
                it.copy(
                    tvSystemSettings = refreshed ?: it.tvSystemSettings,
                    infoBanner = banner,
                    error = null,
                )
            }
        }
    }

    fun toggleTvSubtitleTrack() {
        val (host, clientId) = requirePairedCredentials("Untertitel wechseln") ?: return
        launchGuarded("Untertitel wechseln", showGlobalBusy = false) {
            val currentSettings = _uiState.value.tvSystemSettings
                ?: runCatching { soapClient.getSettings(host, clientId) }.getOrNull()
            val current = currentSettings?.tvServiceSubtitleIndex ?: -1
            val next = if (current < 0) 0 else -1
            val ok = runCatching {
                soapClient.setSetting(
                    host = host,
                    clientId = clientId,
                    name = "TvServiceSubtitleIndex",
                    value = next.toString(),
                )
            }.getOrDefault(false)
            delay(280L)
            val refreshed = runCatching { soapClient.getSettings(host, clientId) }.getOrNull()
            val actual = refreshed?.tvServiceSubtitleIndex
            val banner = when {
                actual != null && actual >= 0 -> "✓ Untertitel eingeschaltet (#$actual)."
                actual != null && actual < 0 && next < 0 -> "✓ Untertitel ausgeschaltet."
                actual != null && actual < 0 && next >= 0 -> "Aktiver Sender sendet aktuell keine Untertitelspur."
                ok -> if (next >= 0) "✓ Untertitel Ein (#$next) gesendet." else "✓ Untertitel Aus gesendet."
                else -> "TV hat Untertitel-Umschaltung abgelehnt."
            }
            _uiState.update {
                it.copy(
                    tvSystemSettings = refreshed ?: it.tvSystemSettings,
                    infoBanner = banner,
                    error = null,
                )
            }
        }
    }

    fun syncMobileRecordingFromTv() {
        val tvSettings = _uiState.value.tvSystemSettings
        val email = tvSettings?.remoteRecEmail.orEmpty().trim()
        val pin = tvSettings?.remoteRecPin.orEmpty().trim()
        if (email.isBlank() && pin.isBlank()) {
            _uiState.update {
                it.copy(infoBanner = "Am TV ist aktuell keine Mobile-Recording-E-Mail hinterlegt.")
            }
            return
        }
        saveMobileRecordingConfig(email = email, pin = pin)
    }

    fun sendTvOsdMessage(
        text: String,
        isTimeout: Boolean = true,
        selectors: List<String> = listOf("OK", "Escape"),
    ) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val (host, clientId) = requirePairedCredentials("SetActionField") ?: return
        launchGuarded("OSD-Nachricht", showGlobalBusy = false) {
            val res = soapClient.setActionField(
                host = host,
                clientId = clientId,
                inputText = clean,
                isTimeout = isTimeout,
                selectors = selectors,
            )
            if (!res.success) {
                error("TV konnte die OSD-Nachricht nicht anzeigen (${res.result}).")
            }
            _uiState.update {
                it.copy(
                    lastOsdMessageStatus = "Gesendet (ID ${res.requestId ?: "—"})",
                    infoBanner = "✓ OSD-Nachricht am TV eingeblendet.",
                    error = null,
                )
            }
            val reqId = res.requestId
            if (!reqId.isNullOrBlank()) {
                viewModelScope.launch {
                    repeat(8) {
                        delay(2_000L)
                        val poll = runCatching { soapClient.getActionField(host, clientId, reqId) }.getOrNull()
                        val st = poll?.status.orEmpty()
                        if (st.isNotBlank() && !st.equals("Unconfirmed", ignoreCase = true)) {
                            val friendly = when (st) {
                                "ConsumedPositive" -> "TV-Antwort: OK / Ja"
                                "ConsumedNegative" -> "TV-Antwort: Abbrechen / Nein"
                                "ConsumedEscape" -> "TV-Antwort: Mit BACK geschlossen"
                                "Timeout" -> "TV-Nachricht automatisch ausgeblendet"
                                else -> "TV-Status: $st"
                            }
                            _uiState.update {
                                it.copy(
                                    lastOsdMessageStatus = friendly,
                                    infoBanner = friendly,
                                )
                            }
                            return@launch
                        }
                    }
                }
            }
        }
    }

    /**
     * Schaltet PIP (Bild-in-Bild) gezielt für [channel]:
     * - Ist genau dieser Sender bereits im PIP aktiv → PIP wird sauber beendet ([closePip]).
     * - Ist kein PIP oder ein anderer Sender im PIP aktiv → der vorherige PIP-Status wird sofort
     *   freigegeben und der neue Sender direkt auf `Player = 1` gestartet.
     */
    fun zapToChannelPip(channel: ChannelItem) {
        if (_uiState.value.isChannelActiveInPip(channel)) {
            closePip()
            return
        }
        if (_uiState.value.isPipBlockedByDlna) {
            _uiState.update {
                it.copy(
                    infoBanner = "PIP ist während einer laufenden DLNA-Wiedergabe vom TV gesperrt (Firmware-Einschränkung). Bitte zuerst DLNA beenden.",
                )
            }
            return
        }
        val rawLocator = channel.locator.trim()
        if (rawLocator.isBlank()) return
        val effectiveLocator = LoeweSoapClient.rewriteChannelLocatorForList(
            locator = rawLocator,
            slotNumber = channel.channelNumber,
            channelListView = _uiState.value.selectedChannelListView,
        )
        val snapForPip = _uiState.value
        val activeListName = snapForPip.channelLists
            .firstOrNull { it.effectiveViewId == snapForPip.selectedChannelListView }
            ?.name
        val satDecision = de.loewe.remote.data.soap.LoeweSatPipGuard.evaluateSatPipRequest(
            mainLocator = snapForPip.currentStatus?.locator,
            pipLocator = effectiveLocator,
            channelListName = activeListName,
            chassis = snapForPip.effectiveDeviceInfo.chassis,
            drPlusAvailable = snapForPip.effectiveDeviceInfo.drPlusAvailable,
            singleSatTunerOverride = snapForPip.activeTv?.singleSatTunerOnly,
        )
        if (satDecision is de.loewe.remote.data.soap.SatPipDecision.BlockSingleTuner) {
            _uiState.update {
                it.copy(
                    pendingSatPipWarning = SatPipWarningDialogState(
                        title = satDecision.title,
                        message = satDecision.message,
                    ),
                    infoBanner = "Sat-PIP blockiert: Nur 1 Sat-Tuner / 1 Sat-Leitung verfügbar.",
                )
            }
            return
        }
        val friendlyName = channel.caption.ifBlank { effectiveLocator }
        lastClosedPipKey = null
        // Optimistisch sofort umschalten: vorheriger PIP-Button wird sofort freigegeben
        _uiState.update {
            it.copy(
                pipStatus = CurrentStatus(
                    isPoweredOn = true,
                    locator = effectiveLocator,
                    player = "1",
                    playbackMode = "tv",
                    serviceName = friendlyName,
                ),
            )
        }
        zapToMedia(
            locator = effectiveLocator,
            label = "PIP · $friendlyName",
            player = 1,
        )
        viewModelScope.launch {
            delay(450L)
            val (host, clientId) = requirePairedCredentials("GetCurrentPlayback") ?: return@launch
            val pip = runCatching { soapClient.getCurrentPlayback(host, clientId, player = 1) }.getOrNull()
            if (pip != null && lastClosedPipKey == null) {
                val activePip = resolveActivePipStatus(pip)
                val bothSat = de.loewe.remote.data.soap.LoeweSatPipGuard.isSatelliteChannel(
                    snapForPip.currentStatus?.locator,
                    activeListName,
                ) && de.loewe.remote.data.soap.LoeweSatPipGuard.isSatelliteChannel(effectiveLocator, activeListName)
                _uiState.update {
                    it.copy(
                        pipStatus = activePip?.copy(
                            serviceName = activePip.serviceName?.takeIf { s -> s.isNotBlank() } ?: friendlyName,
                        ),
                        pendingSatPipWarning = if (activePip == null && bothSat) {
                            SatPipWarningDialogState(
                                title = "Sat-PIP konnte nicht gestartet werden",
                                message = "Der TV hat keinen zweiten Sat-Tuner / kein zweites Sat-Signal für „$friendlyName“ freigegeben. Falls am TV nur 1 Sat-Antennenkabel angeschlossen ist, aktiviere unter TVs → Bearbeiten den Single-Sat-Tuner-Schutz.",
                            )
                        } else {
                            it.pendingSatPipWarning
                        },
                    )
                }
            }
        }
    }

    /**
     * Bewertet eine `GetCurrentPlayback(Player=1)`-Antwort darauf, ob am TV wirklich ein PIP aktiv ist.
     * Auf SL3xx/SL4xx behält `Player=1` im geschlossenen Zustand (auch beim Neustart) `<Mode>tv</Mode>`
     * und den Standard-/Letzt-Locator (oft Programmplatz 1 / Das Erste), meldet dabei jedoch den
     * Null-Sentinel `<MediaItemUuid>chl0:00-00000000ffff00000000</MediaItemUuid>`.
     */
    private fun resolveActivePipStatus(rawPip: CurrentStatus?): CurrentStatus? {
        if (rawPip == null) return null
        val loc = rawPip.locator?.trim().orEmpty()
        val mediaUuid = rawPip.rawFields["mediaitemuuid"].orEmpty()
        if (
            loc.isBlank() ||
            loc == "channel://0::" ||
            loc.startsWith("channel://0:") ||
            LoeweSoapClient.isInactiveMediaItemUuid(mediaUuid)
        ) {
            lastClosedPipKey = null
            return null
        }
        val key = LoeweSoapClient.extractCanonicalChannelKey(loc)
        val closedKey = lastClosedPipKey
        return if (!closedKey.isNullOrBlank() && key == closedKey) {
            null
        } else {
            if (!closedKey.isNullOrBlank() && key != closedKey) {
                lastClosedPipKey = null
            }
            rawPip
        }
    }

    /**
     * Beendet ein aktives Bild-in-Bild-Fenster (PIP) am TV sauber über einen einzelnen Impuls
     * der offiziellen SL3xx/SL4xx Assist-PIP-Taste (`LoeweRCKeys.PIP` = Code `88` / `PIP_HASH`).
     *
     * Wichtig: Kein zweiter blinder Toggle-Impuls! Auf SL3xx/SL4xx behält `GetCurrentPlayback(Player=1)`
     * den zuletzt auf Tuner 2 getunten Sender auch nach dem Schließen des PIP-Fensters im Hintergrund,
     * sodass ein zweiter PIP-Impuls das Fenster sofort wieder öffnen würde.
     */
    fun closePip() {
        val (host, clientId) = requirePairedCredentials("InjectRCKey") ?: return
        if (_uiState.value.isPipBlockedByDlna) {
            _uiState.update {
                it.copy(
                    infoBanner = "PIP kann vom TV erst nach dem Beenden der DLNA-Wiedergabe geschlossen werden.",
                )
            }
            return
        }
        val closingKey = _uiState.value.activePipChannelKey
        if (!closingKey.isNullOrBlank()) {
            lastClosedPipKey = closingKey
        }
        _uiState.update { it.copy(pipStatus = null) }
        launchGuarded("PIP schließen", showGlobalBusy = false) {
            soapClient.sendRCKeyTap(host, clientId, LoeweRCKeys.PIP)
            _uiState.update {
                it.copy(
                    pipStatus = null,
                    infoBanner = "✓ PIP (Bild-in-Bild) beendet.",
                    error = null,
                )
            }
        }
    }

    fun loadVirtualChannelLists() {
        val (host, clientId) = requirePairedCredentials("GetListOfVirtualLists") ?: return
        launchGuarded("Magazin-Senderlisten", showGlobalBusy = false) {
            val lists = soapClient.getListOfVirtualLists(host, clientId)
            _uiState.update {
                it.copy(
                    virtualChannelLists = lists,
                    infoBanner = if (lists.isEmpty()) "Keine virtuellen Magazin-Listen am TV gefunden." else null,
                )
            }
        }
    }

    fun importVirtualChannelList(item: LoeweVirtualListItem) {
        val (host, clientId) = requirePairedCredentials("AddFavoriteListFromVirtual") ?: return
        launchGuarded("Magazin-Liste übernehmen", showGlobalBusy = false) {
            val ok = soapClient.addFavoriteListFromVirtual(host, clientId, listOf(item.view))
            if (!ok) {
                error("Magazin-Liste „${item.name}“ konnte nicht angelegt werden.")
            }
            val refreshedLists = runCatching {
                soapClient.getListOfChannelLists(host, clientId, forceRefresh = true)
            }.getOrNull()
            _uiState.update {
                it.copy(
                    channelLists = refreshedLists?.lists ?: it.channelLists,
                    infoBanner = "✓ Magazin-Liste „${item.name}“ als Favoritenliste angelegt.",
                    error = null,
                )
            }
        }
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MS: Long = 5_000L
        const val DEFAULT_WOL_POLL_INTERVAL_MS: Long = 10_000L
        const val DEFAULT_WOL_POWER_ON_DELAY_MS: Long = 10_000L
        const val DEFAULT_DLNA_POLL_INTERVAL_MS: Long = 45_000L
        private const val PASSIVE_PING_THROTTLE_MS: Long = 2_000L
        private const val TV_APP_STARTUP_GRACE_MS: Long = 12_000L

        private val STATUS_CHANGING_RC_KEYS: Set<Int> = setOf(
            LoeweRCKeys.MUTE,
            LoeweRCKeys.VOLUME_UP,
            LoeweRCKeys.VOLUME_DOWN,
            LoeweRCKeys.CHANNEL_UP,
            LoeweRCKeys.CHANNEL_DOWN,
            LoeweRCKeys.TV_MODE,
            LoeweRCKeys.RADIO_MODE,
            LoeweRCKeys.HOME,
            LoeweRCKeys.EXIT,
            LoeweRCKeys.BACK,
            LoeweRCKeys.DR_PLUS,
            LoeweRCKeys.POWER_ON,
            LoeweRCKeys.POWER_OFF,
            LoeweRCKeys.POWER,
            LoeweRCKeys.HDMI1,
            LoeweRCKeys.HDMI2,
            LoeweRCKeys.HDMI3,
            LoeweRCKeys.HDMI4,
            LoeweRCKeys.AV1,
            LoeweRCKeys.DIGIT_0,
            LoeweRCKeys.DIGIT_1,
            LoeweRCKeys.DIGIT_2,
            LoeweRCKeys.DIGIT_3,
            LoeweRCKeys.DIGIT_4,
            LoeweRCKeys.DIGIT_5,
            LoeweRCKeys.DIGIT_6,
            LoeweRCKeys.DIGIT_7,
            LoeweRCKeys.DIGIT_8,
            LoeweRCKeys.DIGIT_9,
        )
        private val LIGHTWEIGHT_PING_ACTIONS: Set<String> = setOf(
            "GetDeviceData",
            "GetCurrentStatus",
            "GetCurrentPlayback",
            "GetVolumes",
            "GetVolume",
            "GetMute",
        )
        private const val WOL_MAX_POLL_ATTEMPTS: Int = 12
        private const val MIN_POLL_INTERVAL_MS: Long = 1_500L
        private const val MAX_POLL_BACKOFF_FACTOR: Int = 6

        /**
         * Berechnet die mathematisch minimale Folge von 1-basierten `MoveServicesFavoriteList(from -> to)`-Zügen
         * (verifiziert auf SL420 als `removeAt(from-1); add(to-1, item)`), um [currentKeys] exakt in
         * [desiredKeys] zu überführen (Longest-Increasing-Subsequence-Verfahren: 1 verschobener Sender = 1 SOAP-Call).
         */
        fun computeMinimalFavoriteListMoves(
            currentKeys: List<String>,
            desiredKeys: List<String>,
        ): List<Pair<Int, Int>> {
            if (currentKeys.size != desiredKeys.size || currentKeys.size < 2) return emptyList()
            if (currentKeys == desiredKeys) return emptyList()

            val targetPosByKey = HashMap<String, Int>(desiredKeys.size)
            desiredKeys.forEachIndexed { idx, key -> targetPosByKey[key] = idx }
            if (currentKeys.any { it !in targetPosByKey }) return emptyList()

            val n = currentKeys.size
            val seq = IntArray(n) { targetPosByKey.getValue(currentKeys[it]) }

            // Longest Increasing Subsequence (LIS) über die Zielpositionen finden
            val dp = IntArray(n) { 1 }
            val prev = IntArray(n) { -1 }
            var bestLen = 1
            var bestEnd = 0
            for (i in 0 until n) {
                for (j in 0 until i) {
                    if (seq[j] < seq[i] && dp[j] + 1 > dp[i]) {
                        dp[i] = dp[j] + 1
                        prev[i] = j
                    }
                }
                if (dp[i] > bestLen) {
                    bestLen = dp[i]
                    bestEnd = i
                }
            }

            val placed = HashSet<String>(n)
            var idx = bestEnd
            while (idx != -1) {
                placed += currentKeys[idx]
                idx = prev[idx]
            }

            val working = currentKeys.toMutableList()
            val moves = mutableListOf<Pair<Int, Int>>()
            val toMove = desiredKeys.filterNot { it in placed }

            for (key in toMove) {
                val curIdx = working.indexOf(key)
                if (curIdx < 0) continue
                val keyTarget = targetPosByKey.getValue(key)
                working.removeAt(curIdx)
                val insertIdx = working.indexOfFirst { elem ->
                    elem in placed && targetPosByKey.getValue(elem) > keyTarget
                }.let { found -> if (found >= 0) found else working.size }
                working.add(insertIdx, key)
                placed += key
                if (curIdx != insertIdx) {
                    moves += (curIdx + 1) to (insertIdx + 1)
                }
            }
            return moves
        }
    }
}

class LoeweRemoteViewModelFactory(
    private val context: Context,
    private val soapClient: LoeweSoapClient = LoeweSoapClient(),
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LoeweRemoteViewModel::class.java)) {
            val appCtx = context.applicationContext
            return LoeweRemoteViewModel(
                preferencesStore = LoewePreferencesRepository(appCtx),
                soapClient = soapClient,
                externalEpgRepository = ExternalEpgRepository(appCtx),
                offlineChannelTablesStore = LoeweOfflineChannelStore(appCtx),
                dlnaClient = LoeweDlnaClient(context = appCtx),
                localDlnaServer = LocalDlnaMediaServer.getInstance(appCtx),
                customLogoStore = LoeweCustomLogoStore(appCtx),
                customDeviceImageStore = LoeweCustomDeviceImageStore(appCtx),
                channelBackupStore = LoeweChannelBackupStore(appCtx),
                playbackHistoryStore = LoewePlaybackHistoryStore(appCtx),
                appContextForServices = appCtx,
                autoStartHeaderStatusMonitor = true,
                autoDiscoverTvAppsOnStartup = true,
            ) as T
        }
        throw IllegalArgumentException("Unbekannte ViewModel-Klasse: ${modelClass.name}")
    }
}
