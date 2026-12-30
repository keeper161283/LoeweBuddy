package de.loewe.remote.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.loewe.remote.data.epg.LoeweEpgSource
import de.loewe.remote.data.network.DiscoveredLoeweTv
import de.loewe.remote.data.network.DlnaBrowseEntry
import de.loewe.remote.data.network.DlnaDevice
import de.loewe.remote.data.network.DlnaTransportCommand
import de.loewe.remote.data.network.LoeweDmsForegroundService
import de.loewe.remote.data.network.LoeweTvApp
import de.loewe.remote.data.network.YouTubeSearchItem
import de.loewe.remote.data.network.LocalSharedMediaItem
import de.loewe.remote.data.persistence.AssistDeviceMode
import de.loewe.remote.data.persistence.AssistOledContent
import de.loewe.remote.data.persistence.AssistSeasonAnimation
import de.loewe.remote.data.persistence.AssistSkinMode
import de.loewe.remote.data.persistence.CustomWebApp
import de.loewe.remote.data.persistence.LoeweStoredSettings
import de.loewe.remote.data.persistence.LoeweTvProfile
import de.loewe.remote.data.soap.AccessStatus
import de.loewe.remote.data.soap.ChannelItem
import de.loewe.remote.data.soap.CurrentStatus
import de.loewe.remote.data.soap.DRPlusItem
import de.loewe.remote.data.soap.DeviceData
import de.loewe.remote.data.soap.EpgEventItem
import de.loewe.remote.data.soap.LoeweHttpProtocol
import de.loewe.remote.data.soap.LoeweRCKeys
import de.loewe.remote.data.soap.ProgramTimerRequest
import de.loewe.remote.data.soap.SoapExchangeLog
import de.loewe.remote.ui.components.LocalCustomChannelLogos
import de.loewe.remote.ui.components.LocalCustomDeviceImages
import de.loewe.remote.ui.components.LocalEpgChannelLogos
import de.loewe.remote.ui.components.LoeweMenuTab
import de.loewe.remote.ui.components.LoeweSl420Header
import de.loewe.remote.ui.components.LoeweSl420TabBar
import de.loewe.remote.ui.components.Sl420IndependenceDisclaimerDialog
import de.loewe.remote.ui.components.Sl420NotificationPopupHost
import de.loewe.remote.ui.components.Sl420TvStatusInfoDialog
import de.loewe.remote.ui.components.Sl420TvSwitcherDialog
import de.loewe.remote.ui.components.Sl420WolConfirmDialog
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.i18n.LocalizationCatalog
import de.loewe.remote.ui.i18n.LoeweAppLanguage
import de.loewe.remote.ui.i18n.LoeweLocalizationStore
import de.loewe.remote.ui.i18n.loeweStringsFor
import de.loewe.remote.ui.screens.ChannelsScreen
import de.loewe.remote.ui.screens.DRPlusAndTimersScreen
import de.loewe.remote.ui.screens.DlnaStreamingScreen
import de.loewe.remote.ui.screens.RemoteControlScreen
import de.loewe.remote.ui.screens.SettingsScreen
import de.loewe.remote.ui.screens.SettingsSubTab
import de.loewe.remote.ui.screens.StreamPlayerOverlay
import de.loewe.remote.ui.screens.TvSelectionScreen
import de.loewe.remote.ui.state.LoeweRemoteUiState
import de.loewe.remote.ui.state.LoeweRemoteViewModel
import de.loewe.remote.ui.state.PagedSectionState
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoeweRemoteTheme

@Composable
fun LoeweRemoteApp(
    viewModel: LoeweRemoteViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()

    val requiresLocalNetworkPermission = Build.VERSION.SDK_INT >= 37
    fun checkLocalNetworkGranted(): Boolean =
        !requiresLocalNetworkPermission ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_LOCAL_NETWORK,
            ) == PackageManager.PERMISSION_GRANTED

    var hasLocalNetworkPermission by remember { mutableStateOf(checkLocalNetworkGranted()) }
    var lastPermissionRequestMs by remember { mutableLongStateOf(0L) }
    var pendingNetworkAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val openAppSettings: () -> Unit = {
        val detailsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(detailsIntent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val nowGranted = granted || checkLocalNetworkGranted()
        hasLocalNetworkPermission = nowGranted
        val elapsedMs = System.currentTimeMillis() - lastPermissionRequestMs
        if (nowGranted) {
            val actionToRun = pendingNetworkAction
            pendingNetworkAction = null
            actionToRun?.invoke()
        } else if (lastPermissionRequestMs > 0L && elapsedMs < 400L) {
            pendingNetworkAction = null
            openAppSettings()
        } else {
            pendingNetworkAction = null
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (requiresLocalNetworkPermission) {
            hasLocalNetworkPermission = checkLocalNetworkGranted()
        }
        if (hasLocalNetworkPermission) {
            viewModel.onAppResumed()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppBackgrounded()
    }

    LaunchedEffect(requiresLocalNetworkPermission) {
        if (requiresLocalNetworkPermission && !hasLocalNetworkPermission) {
            lastPermissionRequestMs = 0L
            permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }

    val requestLocalNetworkPermission: () -> Unit = {
        if (requiresLocalNetworkPermission) {
            val alreadyGranted = checkLocalNetworkGranted()
            hasLocalNetworkPermission = alreadyGranted
            if (!alreadyGranted) {
                lastPermissionRequestMs = System.currentTimeMillis()
                permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            }
        }
    }

    fun guardLocalNetwork(action: () -> Unit) {
        val grantedNow = checkLocalNetworkGranted()
        hasLocalNetworkPermission = grantedNow
        if (!grantedNow && requiresLocalNetworkPermission) {
            pendingNetworkAction = action
            lastPermissionRequestMs = System.currentTimeMillis()
            permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else {
            action()
        }
    }

    LoeweRemoteAppContent(
        uiState = uiState,
        diagnosticLogs = diagnosticLogs,
        showLocalNetworkPermissionBanner = requiresLocalNetworkPermission && !hasLocalNetworkPermission,
        onRequestLocalNetworkPermission = requestLocalNetworkPermission,
        onOpenAppSettings = openAppSettings,
        onSelectTv = viewModel::selectTvProfile,
        onSaveTvProfile = { name, ip, existingId, article, serial, mac, chassis, email, pin, apiId ->
            viewModel.addOrUpdateTvProfile(
                name = name,
                ip = ip,
                existingId = existingId,
                articleNumber = article,
                serialNumber = serial,
                macAddress = mac,
                chassis = chassis,
                mobileRecordingEmail = email,
                mobileRecordingPin = pin,
                apiId = apiId,
            )
        },
        onDeleteTv = viewModel::deleteTvProfile,
        onDiscoverTvs = { guardLocalNetwork { viewModel.discoverTvsOnLan() } },
        onAddDiscoveredTv = viewModel::addDiscoveredTv,
        onSendWakeOnLan = { powerOnAfterWake ->
            guardLocalNetwork { viewModel.sendWakeOnLan(powerOnAfterWake = powerOnAfterWake) }
        },
        onWakeTv = { tvId, powerOnAfterWake ->
            guardLocalNetwork { viewModel.sendWakeOnLan(profileId = tvId, powerOnAfterWake = powerOnAfterWake) }
        },
        onUpdateTvIp = viewModel::updateTvIp,
        onUpdateDeviceName = viewModel::updateDeviceName,
        onProbeDevice = { guardLocalNetwork { viewModel.probeDevice(forceRefresh = true) } },
        onRequestPairing = { guardLocalNetwork { viewModel.requestPairing() } },
        onResetPairing = viewModel::resetPairing,
        onRunQuickDiagnostics = { guardLocalNetwork { viewModel.runQuickDiagnostics() } },
        onRunFullStackDiagnostics = { guardLocalNetwork { viewModel.runFullStackDiagnostics() } },
        onRefreshStatus = { guardLocalNetwork { viewModel.refreshStatus() } },
        onRefreshVolumes = { guardLocalNetwork { viewModel.refreshVolumes() } },
        onSetVolume = { vol -> guardLocalNetwork { viewModel.setVolumeDirect(vol) } },
        onTogglePolling = { active ->
            if (active) {
                guardLocalNetwork { viewModel.startStatusPolling() }
            } else {
                viewModel.stopStatusPolling()
            }
        },
        onSendRCKey = { key -> guardLocalNetwork { viewModel.sendRCKeyTap(key) } },
        onSendRCKeyLongPress = { key -> guardLocalNetwork { viewModel.sendRCKeyLongPress(key) } },
        onSendHdrKey = { key -> guardLocalNetwork { viewModel.sendHdrKeyTap(key) } },
        onInstantRecord = { guardLocalNetwork { viewModel.triggerInstantRecord() } },
        onSendTestRCKey = { key, alphabet ->
            guardLocalNetwork { viewModel.sendRCKeyTap(keyCode = key, alphabet = alphabet) }
        },
        onSendKeyboardText = { text -> guardLocalNetwork { viewModel.sendKeyboardKey(keyValue = text) } },
        onSendKeyboardSpecialKey = { code ->
            guardLocalNetwork {
                viewModel.sendKeyboardKey(keyValue = "", keyCode = code, useScancode = true)
            }
        },
        onSelectChannelList = { viewId -> guardLocalNetwork { viewModel.selectChannelList(viewId) } },
        onLoadChannels = { startIndex, force ->
            guardLocalNetwork { viewModel.loadChannelList(startIndex = startIndex, forceRefresh = force) }
        },
        onToggleHideExternalInputs = viewModel::toggleHideExternalInputs,
        onZapToChannel = { channel -> guardLocalNetwork { viewModel.zapToChannel(channel) } },
        onZapToChannelPip = { channel -> guardLocalNetwork { viewModel.zapToChannelPip(channel) } },
        onClosePip = { guardLocalNetwork { viewModel.closePip() } },
        onZapToChannelAndLoadEpg = { channel -> guardLocalNetwork { viewModel.zapToChannelAndLoadEpg(channel) } },
        onZapToMedia = { locator, label -> guardLocalNetwork { viewModel.zapToMedia(locator, label) } },
        onStreamChannel = { channel -> guardLocalNetwork { viewModel.streamChannelOnPhone(channel) } },
        onOpenChannelEpg = { channel -> guardLocalNetwork { viewModel.openChannelEpgInfo(channel) } },
        onLoadMoreChannelEpg = { guardLocalNetwork { viewModel.loadMoreChannelEpgPreview(step = 10) } },
        onDismissChannelEpg = viewModel::dismissChannelEpgInfo,
        onLoadEpg = { channelUuid, channelLocator, force ->
            guardLocalNetwork {
                viewModel.loadEpg(
                    channelUuid = channelUuid,
                    channelLocator = channelLocator,
                    forceRefresh = force,
                )
            }
        },
        onProgramTimerFromEpg = { ev -> guardLocalNetwork { viewModel.programTimerFromEpg(ev) } },
        onLoadDRPlus = { startIndex, force ->
            guardLocalNetwork { viewModel.loadDRPlusArchive(startIndex = startIndex, forceRefresh = force) }
        },
        onStreamDRPlus = { item -> guardLocalNetwork { viewModel.streamDRPlusOnPhone(item) } },
        onOpenDrPlusDetail = { item -> guardLocalNetwork { viewModel.openDrPlusDetail(item) } },
        onDismissDrPlusDetail = viewModel::dismissDrPlusDetail,
        onCloseStream = viewModel::closeStream,
        onLoadTimers = { startIndex, force ->
            guardLocalNetwork { viewModel.loadTimerList(startIndex = startIndex, forceRefresh = force) }
        },
        onProgramTimer = { req -> guardLocalNetwork { viewModel.programTimer(req) } },
        onDeleteTimerById = { uuid -> guardLocalNetwork { viewModel.deleteTimerById(uuid) } },
        onDeleteTimerExperimental = { uuid -> guardLocalNetwork { viewModel.deleteTimerExperimental(uuid) } },
        onOpenTvTimerListForDeletion = { idx -> guardLocalNetwork { viewModel.openTvTimerListForDeletion(idx) } },
        onDeleteTimerViaTvOsd = { idx, title -> guardLocalNetwork { viewModel.deleteTimerViaTvOsd(idx, title) } },
        onDeleteTimersViaTvOsd = { indices, labels -> guardLocalNetwork { viewModel.deleteTimersViaTvOsd(indices, labels) } },
        onStopActiveRecordingViaTvOsd = { idx, title -> guardLocalNetwork { viewModel.stopActiveRecordingViaTvOsd(idx, title) } },
        onDeleteDrPlusItemsViaTvOsd = { indices, titles -> guardLocalNetwork { viewModel.deleteDrPlusItemsViaTvOsd(indices, titles) } },
        onDeleteHighlightedDrPlusOnTv = { guardLocalNetwork { viewModel.deleteHighlightedDrPlusOnTv() } },
        onCloseDrPlusArchiveOnTvAndRefresh = { guardLocalNetwork { viewModel.closeDrPlusArchiveOnTvAndRefresh() } },
        onUpdateProtocol = viewModel::updateHttpProtocol,
        onUpdateNamespace = viewModel::updateSoapNamespace,
        onToggleExperimentalTimers = viewModel::setExperimentalTimerActionsEnabled,
        onToggleHideDiagnostics = viewModel::setHideDiagnosticsUi,
        onToggleHideTvAppsSection = viewModel::setHideTvAppsSection,
        onToggleTvAppHidden = viewModel::toggleTvAppHidden,
        onRefreshTvApps = { guardLocalNetwork { viewModel.refreshTvApps() } },
        onLaunchTvApp = { app, query -> guardLocalNetwork { viewModel.launchTvApp(app, query) } },
        onPlayYouTubeVideo = { video -> guardLocalNetwork { viewModel.playYouTubeVideoOnTv(video) } },
        onPlayYouTubeAtPosition = { video, posSec ->
            guardLocalNetwork { viewModel.playYouTubeVideoOnTv(video, addToQueueOnly = false, startTimeSeconds = posSec) }
        },
        onQueueYouTubeVideo = { video -> guardLocalNetwork { viewModel.playYouTubeVideoOnTv(video, addToQueueOnly = true) } },
        onShowYouTubeInAssistOled = viewModel::showYouTubeVideoInAssistOled,
        onHandoffOledYouTubeToTv = { video, startSec ->
            guardLocalNetwork { viewModel.handoffOledYouTubeToTv(video, startSec) }
        },
        onCloseAssistOledYouTube = viewModel::closeYouTubeVideoInAssistOled,
        onStopDialTvApp = { app -> guardLocalNetwork { viewModel.stopDialTvApp(app) } },
        onSearchYouTube = viewModel::searchYouTubeVideos,
        onLoadMoreYouTube = viewModel::loadMoreYouTubeResults,
        onClearYouTubeSearch = viewModel::clearYouTubeSearch,
        onExecuteVoiceCommand = { text -> guardLocalNetwork { viewModel.executeVoiceCommand(text) } },
        onSaveTvSingleSatTuner = viewModel::saveTvSingleSatTuner,
        onConfirmPendingWlanWol = viewModel::confirmPendingWlanWol,
        onDismissPendingWlanWol = viewModel::dismissPendingWlanWol,
        onDismissSatPipWarning = viewModel::dismissSatPipWarning,
        onDismissPendingSharedYouTube = viewModel::dismissPendingSharedYouTube,
        onSelectAssistDeviceMode = { mode -> guardLocalNetwork { viewModel.selectAssistDeviceMode(mode) } },
        onSaveCecInputMapping = { mode, key -> guardLocalNetwork { viewModel.saveCecInputMapping(mode, key) } },
        onSaveAssistSkin = viewModel::saveAssistSkin,
        onSaveAssistOledContent = viewModel::saveAssistOledContent,
        onSaveAppAccentColor = viewModel::saveAppAccentColor,
        onSaveAssistOledSlotConfig = viewModel::saveAssistOledSlotConfig,
        onSaveAssistOledDisplayConfig = viewModel::saveAssistOledDisplayConfig,
        onSaveAssistOledSeasonsEnabled = viewModel::saveAssistOledSeasonsEnabled,
        onTriggerAssistSeasonTest = viewModel::triggerAssistSeasonTest,
        onClearAssistSeasonTest = viewModel::clearAssistSeasonTest,
        onAcceptIndependenceDisclaimer = viewModel::acceptIndependenceDisclaimer,
        onResetAppCompletely = { cleanup -> viewModel.resetAppCompletely(cleanup) },
        onAddCustomWebApp = viewModel::addCustomWebApp,
        onRemoveCustomWebApp = viewModel::removeCustomWebApp,
        onLaunchCustomWebApp = { app -> guardLocalNetwork { viewModel.launchCustomWebApp(app) } },
        onCreateFavoriteList = { name -> guardLocalNetwork { viewModel.createFavoriteList(name) } },
        onRenameFavoriteList = { view, newName -> guardLocalNetwork { viewModel.renameFavoriteList(view, newName) } },
        onDeleteFavoriteList = { view, label -> guardLocalNetwork { viewModel.deleteFavoriteList(view, label) } },
        onMoveChannelInFavoriteList = { ch, pos -> guardLocalNetwork { viewModel.moveChannelInFavoriteList(ch, pos) } },
        onApplyFavoriteListReorder = { view, list -> guardLocalNetwork { viewModel.applyFavoriteListReorder(view, list) } },
        onRemoveChannelFromFavoriteList = { ch -> guardLocalNetwork { viewModel.removeChannelFromFavoriteList(ch) } },
        onLoadSourceChannelsForEditor = { guardLocalNetwork { viewModel.loadSourceChannelsForFavoriteEditor() } },
        onAddChannelsToFavoriteList = { view, list -> guardLocalNetwork { viewModel.addChannelsToFavoriteList(view, list) } },
        onLoadVirtualChannelLists = { guardLocalNetwork { viewModel.loadVirtualChannelLists() } },
        onImportVirtualChannelList = { item -> guardLocalNetwork { viewModel.importVirtualChannelList(item) } },
        onLoadTvApiExtras = { guardLocalNetwork { viewModel.loadTvApiExtras() } },
        onUpdateTvSystemSetting = { name, value, label ->
            guardLocalNetwork { viewModel.updateTvSystemSetting(name, value, label) }
        },
        onCycleTvAudioTrack = { delta -> guardLocalNetwork { viewModel.cycleTvAudioTrack(delta) } },
        onToggleTvSubtitleTrack = { guardLocalNetwork { viewModel.toggleTvSubtitleTrack() } },
        onSyncMobileRecordingFromTv = viewModel::syncMobileRecordingFromTv,
        onSendTvOsdMessage = { text, isTimeout, selectors ->
            guardLocalNetwork { viewModel.sendTvOsdMessage(text, isTimeout, selectors) }
        },
        onBackupCurrentChannelList = viewModel::backupCurrentChannelList,
        onRestoreChannelListBackup = { id, name -> guardLocalNetwork { viewModel.restoreChannelListBackupToTv(id, name) } },
        onDeleteChannelListBackup = viewModel::deleteChannelListBackup,
        onImportChannelListBackupJson = viewModel::importChannelListBackupJson,
        onImportChannelListBackupBytes = viewModel::importChannelListBackupBytes,
        onMirrorChannelBackupToTv = { backupId, targetTvId, targetName ->
            guardLocalNetwork { viewModel.mirrorChannelBackupToTargetTv(backupId, targetTvId, targetName) }
        },
        onSearchGlobalEpg = viewModel::searchGlobalEpg,
        onClearEpgSearch = viewModel::clearEpgSearch,
        onProbeKeyboardFeature = { guardLocalNetwork { viewModel.probeFullCharacterKeyboardFeature() } },
        onWakeToHeadlessStreaming = { tvId ->
            guardLocalNetwork { viewModel.wakeToHeadlessStreamingMode(profileId = tvId) }
        },
        onTriggerAudioOnly = { guardLocalNetwork { viewModel.triggerAudioOnlyMode() } },
        onOpenTvTimerMenu = { guardLocalNetwork { viewModel.openTvTimerMenu() } },
        onSaveAudioOnlyConfig = viewModel::saveAudioOnlyConfig,
        onSaveWidgetConfig = viewModel::saveWidgetConfig,
        onSaveRestApiConfig = viewModel::saveRestApiConfig,
        onConsumeWidgetLaunchTarget = viewModel::consumeWidgetLaunchTarget,
        onTriggerDirectVoiceRecognition = viewModel::triggerDirectVoiceRecognition,
        onConsumeVoiceRecognitionTrigger = viewModel::consumeVoiceRecognitionTrigger,
        onConsumeDrPlusSearchQuery = viewModel::consumePendingDrPlusSearchQuery,
        onConsumeDlnaSearchQuery = viewModel::consumePendingDlnaSearchQuery,
        onSaveUiVisualStyle = viewModel::saveUiVisualStyle,
        onUnlockSecretOptions = viewModel::unlockSecretOptions,
        onSetShowLoeweBrandWordmark = viewModel::setShowLoeweBrandWordmark,
        onStartSleepTimer = { mins -> guardLocalNetwork { viewModel.startSleepTimer(mins) } },
        onCancelSleepTimer = viewModel::cancelSleepTimer,
        onSaveMobileRecording = viewModel::saveMobileRecordingConfig,
        onSaveEpgCacheLimits = viewModel::saveEpgCacheLimits,
        onSaveEpgSource = viewModel::saveEpgSource,
        onSaveUiScaleFactor = viewModel::saveUiScaleFactor,
        onSaveAppLanguage = viewModel::saveAppLanguage,
        onSaveDlnaDmsName = viewModel::saveDlnaDmsName,
        onClearEpgCache = viewModel::clearEpgCache,
        onDiscoverDlna = { guardLocalNetwork { viewModel.discoverDlnaDevices() } },
        onSelectDlnaServer = viewModel::selectDlnaServer,
        onSelectDlnaRenderer = viewModel::selectDlnaRenderer,
        onOpenDlnaContainer = viewModel::openDlnaContainer,
        onNavigateDlnaBack = viewModel::navigateDlnaBack,
        onRefreshDlnaFolder = { guardLocalNetwork { viewModel.refreshCurrentDlnaFolder() } },
        onToggleDlnaSearchSubfolders = viewModel::setDlnaSearchSubfolders,
        onSearchDlnaSubfolders = { q -> guardLocalNetwork { viewModel.searchDlnaSubfolders(q) } },
        onClearDlnaSubfolderSearch = viewModel::clearDlnaSubfolderSearch,
        onPlayDlnaOnPhone = viewModel::playDlnaEntryOnPhone,
        onCastDlnaToRenderer = { entry -> guardLocalNetwork { viewModel.castDlnaEntryToRenderer(entry) } },
        onFollowMeToTargetTv = { target, pause -> guardLocalNetwork { viewModel.followMeToTargetTv(target, pause) } },
        onOpenDrPlusShareServer = viewModel::openDrPlusShareServer,
        onSendDlnaCommand = { cmd -> guardLocalNetwork { viewModel.sendDlnaRendererCommand(cmd) } },
        onSetDlnaVolume = { vol -> guardLocalNetwork { viewModel.setDlnaRendererVolume(vol) } },
        onSeekDlnaToSeconds = { sec -> guardLocalNetwork { viewModel.seekDlnaRendererToSeconds(sec) } },
        onResumeRecentDlna = { entry -> guardLocalNetwork { viewModel.resumeRecentDlnaPlayback(entry) } },
        onToggleDlnaMute = { guardLocalNetwork { viewModel.toggleDlnaRendererMute() } },
        onRefreshDlnaState = { guardLocalNetwork { viewModel.refreshDlnaRendererState() } },
        onAddDlnaAsTv = viewModel::addDlnaDeviceAsTvProfile,
        onTestSoapOnDevice = { host, label -> guardLocalNetwork { viewModel.testDeviceSoapCompatibility(host, label) } },
        onAddLocalMediaUris = { uris -> guardLocalNetwork { viewModel.addLocalMediaUris(uris) } },
        onRemoveLocalSharedMedia = viewModel::removeLocalSharedMedia,
        onClearAllLocalSharedMedia = viewModel::clearAllLocalSharedMedia,
        onCastLocalMedia = { item -> guardLocalNetwork { viewModel.castLocalMediaToRenderer(item) } },
        onPlayLocalMediaOnPhone = viewModel::playLocalMediaOnPhone,
        onCastCustomStreamUrl = { url, title -> guardLocalNetwork { viewModel.castCustomStreamUrl(url, title) } },
        onAnnounceLocalDlnaServer = { guardLocalNetwork { viewModel.announceLocalDlnaServer() } },
        onStopLocalDlnaServer = viewModel::stopLocalDlnaServer,
        onSetDlnaSlideshowInterval = viewModel::setDlnaSlideshowInterval,
        onSetDlnaSlideshowLoop = viewModel::setDlnaSlideshowLoop,
        onStartDlnaSlideshow = { ids -> guardLocalNetwork { viewModel.startDlnaSlideshow(ids) } },
        onToggleDlnaSlideshowPause = viewModel::toggleDlnaSlideshowPause,
        onNextDlnaSlide = viewModel::nextDlnaSlide,
        onPreviousDlnaSlide = viewModel::previousDlnaSlide,
        onStopDlnaSlideshow = viewModel::stopDlnaSlideshow,
        onMeasureConnectionQuality = { guardLocalNetwork { viewModel.measureConnectionQualityAndRefresh() } },
        onSaveCustomLogoUri = viewModel::saveCustomChannelLogoFromUri,
        onSaveCustomLogoUrl = viewModel::saveCustomChannelLogoFromUrl,
        onRemoveCustomLogo = viewModel::removeCustomChannelLogo,
        onClearAllCustomLogos = viewModel::clearAllCustomChannelLogos,
        onSaveCustomDeviceImageUri = viewModel::saveCustomDeviceImageFromUri,
        onSaveCustomDeviceImageUrl = viewModel::saveCustomDeviceImageFromUrl,
        onRemoveCustomDeviceImage = viewModel::removeCustomDeviceImage,
        onClearAllCustomDeviceImages = viewModel::clearAllCustomDeviceImages,
        onClearError = viewModel::clearError,
        onClearInfoBanner = viewModel::clearInfoBanner,
        onClearDiagnosticLogs = viewModel::clearDiagnosticLogs,
        modifier = modifier,
    )
}

@Composable
fun LoeweRemoteAppContent(
    uiState: LoeweRemoteUiState,
    diagnosticLogs: List<SoapExchangeLog>,
    onSelectTv: (String) -> Unit,
    onSaveTvProfile: (String, String, String?, String, String, String, String, String, String, String) -> Unit,
    onDeleteTv: (String) -> Unit,
    onDiscoverTvs: () -> Unit,
    onAddDiscoveredTv: (DiscoveredLoeweTv) -> Unit,
    onSendWakeOnLan: (Boolean) -> Unit,
    onWakeTv: (String, Boolean) -> Unit = { _, powerOn -> onSendWakeOnLan(powerOn) },
    onUpdateTvIp: (String) -> Unit,
    onUpdateDeviceName: (String) -> Unit,
    onProbeDevice: () -> Unit,
    onRequestPairing: () -> Unit,
    onResetPairing: () -> Unit,
    onRunQuickDiagnostics: () -> Unit,
    onRunFullStackDiagnostics: () -> Unit = {},
    onRefreshStatus: () -> Unit,
    onRefreshVolumes: () -> Unit,
    onSetVolume: (Int) -> Unit = {},
    onTogglePolling: (Boolean) -> Unit,
    onSendRCKey: (Int) -> Unit,
    onSendRCKeyLongPress: (Int) -> Unit = onSendRCKey,
    onSendHdrKey: (Int) -> Unit = {},
    onInstantRecord: () -> Unit = {},
    onSendTestRCKey: (Int, String) -> Unit = { _, _ -> },
    onSendKeyboardText: (String) -> Unit,
    onSendKeyboardSpecialKey: (Int) -> Unit = {},
    onSelectChannelList: (String) -> Unit,
    onLoadChannels: (Int, Boolean) -> Unit,
    onToggleHideExternalInputs: () -> Unit = {},
    onZapToChannel: (ChannelItem) -> Unit = {},
    onZapToChannelAndLoadEpg: (ChannelItem) -> Unit = {},
    onZapToMedia: (String, String?) -> Unit,
    onStreamChannel: (ChannelItem) -> Unit,
    onOpenChannelEpg: (ChannelItem) -> Unit = {},
    onLoadMoreChannelEpg: () -> Unit = {},
    onDismissChannelEpg: () -> Unit = {},
    onLoadEpg: (String?, String?, Boolean) -> Unit = { _, _, _ -> },
    onProgramTimerFromEpg: (EpgEventItem) -> Unit = {},
    onLoadDRPlus: (Int, Boolean) -> Unit,
    onStreamDRPlus: (DRPlusItem) -> Unit,
    onOpenDrPlusDetail: (DRPlusItem) -> Unit = {},
    onDismissDrPlusDetail: () -> Unit = {},
    onCloseStream: () -> Unit,
    onLoadTimers: (Int, Boolean) -> Unit,
    onProgramTimer: (ProgramTimerRequest) -> Unit,
    onDeleteTimerById: (String) -> Unit = {},
    onDeleteTimerExperimental: (String) -> Unit,
    onOpenTvTimerListForDeletion: (Int) -> Unit = {},
    onDeleteTimerViaTvOsd: (Int, String) -> Unit = { idx, _ -> onOpenTvTimerListForDeletion(idx) },
    onDeleteTimersViaTvOsd: (List<Int>, List<String>) -> Unit = { indices, labels ->
        indices.firstOrNull()?.let { onDeleteTimerViaTvOsd(it, labels.firstOrNull().orEmpty()) }
    },
    onStopActiveRecordingViaTvOsd: (Int, String) -> Unit = { _, _ -> },
    onDeleteDrPlusItemsViaTvOsd: (List<Int>, List<String>) -> Unit = { _, _ -> },
    onDeleteHighlightedDrPlusOnTv: () -> Unit = {},
    onCloseDrPlusArchiveOnTvAndRefresh: () -> Unit = {},
    onUpdateProtocol: (LoeweHttpProtocol) -> Unit,
    onUpdateNamespace: (String) -> Unit,
    onToggleExperimentalTimers: (Boolean) -> Unit,
    onToggleHideDiagnostics: (Boolean) -> Unit = {},
    onToggleHideTvAppsSection: (Boolean) -> Unit = {},
    onToggleTvAppHidden: (String, Boolean) -> Unit = { _, _ -> },
    onRefreshTvApps: () -> Unit = {},
    onLaunchTvApp: (LoeweTvApp, String) -> Unit = { _, _ -> },
    onPlayYouTubeVideo: (YouTubeSearchItem) -> Unit = {},
    onPlayYouTubeAtPosition: (YouTubeSearchItem, Int) -> Unit = { v, _ -> onPlayYouTubeVideo(v) },
    onQueueYouTubeVideo: (YouTubeSearchItem) -> Unit = {},
    onShowYouTubeInAssistOled: (YouTubeSearchItem) -> Unit = {},
    onHandoffOledYouTubeToTv: (YouTubeSearchItem, Int) -> Unit = { _, _ -> },
    onCloseAssistOledYouTube: () -> Unit = {},
    onStopDialTvApp: (LoeweTvApp) -> Unit = {},
    onSearchYouTube: (String) -> Unit = {},
    onLoadMoreYouTube: () -> Unit = {},
    onClearYouTubeSearch: () -> Unit = {},
    onExecuteVoiceCommand: (String) -> Unit = {},
    onSaveTvSingleSatTuner: (String, Boolean?) -> Unit = { _, _ -> },
    onConfirmPendingWlanWol: () -> Unit = {},
    onDismissPendingWlanWol: () -> Unit = {},
    onDismissSatPipWarning: () -> Unit = {},
    onDismissPendingSharedYouTube: () -> Unit = {},
    onSelectAssistDeviceMode: (AssistDeviceMode) -> Unit = {},
    onSaveCecInputMapping: (AssistDeviceMode, Int) -> Unit = { _, _ -> },
    onSaveAssistSkin: (AssistSkinMode) -> Unit = {},
    onSaveAssistOledContent: (AssistOledContent) -> Unit = {},
    onSaveAppAccentColor: (de.loewe.remote.data.persistence.AssistOledAccent) -> Unit = {},
    onSaveAssistOledSlotConfig: (List<de.loewe.remote.data.persistence.OledSlotItem>, de.loewe.remote.data.persistence.OledArtworkMode, de.loewe.remote.data.persistence.OledArtworkLayout, de.loewe.remote.data.persistence.OledDisplaySize, Boolean, de.loewe.remote.data.persistence.OledBarMode, Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onSaveAssistOledDisplayConfig: (AssistOledContent, de.loewe.remote.data.persistence.AssistOledAccent, Boolean, Boolean, Boolean, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    onSaveAssistOledSeasonsEnabled: (Boolean) -> Unit = {},
    onTriggerAssistSeasonTest: (AssistSeasonAnimation) -> Unit = {},
    onClearAssistSeasonTest: () -> Unit = {},
    onAcceptIndependenceDisclaimer: () -> Unit = {},
    onResetAppCompletely: ((() -> Unit)?) -> Unit = {},
    onAddCustomWebApp: (String, String) -> Unit = { _, _ -> },
    onRemoveCustomWebApp: (String) -> Unit = {},
    onLaunchCustomWebApp: (CustomWebApp) -> Unit = {},
    onCreateFavoriteList: (String) -> Unit = {},
    onRenameFavoriteList: (String, String) -> Unit = { _, _ -> },
    onDeleteFavoriteList: (String, String) -> Unit = { _, _ -> },
    onMoveChannelInFavoriteList: (ChannelItem, Int) -> Unit = { _, _ -> },
    onApplyFavoriteListReorder: (String, List<ChannelItem>) -> Unit = { _, _ -> },
    onRemoveChannelFromFavoriteList: (ChannelItem) -> Unit = {},
    onLoadSourceChannelsForEditor: () -> Unit = {},
    onAddChannelsToFavoriteList: (String, List<ChannelItem>) -> Unit = { _, _ -> },
    onLoadVirtualChannelLists: () -> Unit = {},
    onImportVirtualChannelList: (de.loewe.remote.data.soap.LoeweVirtualListItem) -> Unit = {},
    onZapToChannelPip: (ChannelItem) -> Unit = {},
    onClosePip: () -> Unit = {},
    onLoadTvApiExtras: () -> Unit = {},
    onUpdateTvSystemSetting: (String, String, String?) -> Unit = { _, _, _ -> },
    onCycleTvAudioTrack: (Int) -> Unit = {},
    onToggleTvSubtitleTrack: () -> Unit = {},
    onSyncMobileRecordingFromTv: () -> Unit = {},
    onSendTvOsdMessage: (String, Boolean, List<String>) -> Unit = { _, _, _ -> },
    onBackupCurrentChannelList: () -> Unit = {},
    onRestoreChannelListBackup: (String, String?) -> Unit = { _, _ -> },
    onDeleteChannelListBackup: (String) -> Unit = {},
    onImportChannelListBackupJson: (String) -> Unit = {},
    onImportChannelListBackupBytes: (ByteArray) -> Unit = {},
    onMirrorChannelBackupToTv: (String, String, String?) -> Unit = { _, _, _ -> },
    onSearchGlobalEpg: (String) -> Unit = {},
    onClearEpgSearch: () -> Unit = {},
    onProbeKeyboardFeature: () -> Unit = {},
    onWakeToHeadlessStreaming: (String?) -> Unit = {},
    onTriggerAudioOnly: () -> Unit = {},
    onOpenTvTimerMenu: () -> Unit = {},
    onSaveAudioOnlyConfig: (de.loewe.remote.data.persistence.AudioOnlyMode, String) -> Unit = { _, _ -> },
    onSaveWidgetConfig: (de.loewe.remote.data.persistence.WidgetLayoutMode, de.loewe.remote.data.persistence.WidgetSlotFunction, de.loewe.remote.data.persistence.WidgetSlotFunction, List<de.loewe.remote.data.persistence.WidgetSlotFunction>) -> Unit = { _, _, _, _ -> },
    onSaveRestApiConfig: (Boolean, Int, String) -> Unit = { _, _, _ -> },
    onConsumeWidgetLaunchTarget: () -> Unit = {},
    onTriggerDirectVoiceRecognition: () -> Unit = {},
    onConsumeVoiceRecognitionTrigger: () -> Unit = {},
    onConsumeDrPlusSearchQuery: () -> Unit = {},
    onConsumeDlnaSearchQuery: () -> Unit = {},
    onSaveUiVisualStyle: (de.loewe.remote.data.persistence.UiVisualStyle) -> Unit = {},
    onUnlockSecretOptions: () -> Unit = {},
    onSetShowLoeweBrandWordmark: (Boolean) -> Unit = {},
    onStartSleepTimer: (Int) -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onSaveMobileRecording: (String, String) -> Unit = { _, _ -> },
    onSaveEpgCacheLimits: (Int, Int, Int) -> Unit = { _, _, _ -> },
    onSaveEpgSource: (LoeweEpgSource) -> Unit = {},
    onSaveUiScaleFactor: (Float) -> Unit = {},
    onSaveAppLanguage: (LoeweAppLanguage) -> Unit = {},
    onSaveDlnaDmsName: (String) -> Unit = {},
    onClearEpgCache: () -> Unit = {},
    onDiscoverDlna: () -> Unit = {},
    onSelectDlnaServer: (DlnaDevice) -> Unit = {},
    onSelectDlnaRenderer: (DlnaDevice) -> Unit = {},
    onOpenDlnaContainer: (DlnaBrowseEntry) -> Unit = {},
    onNavigateDlnaBack: () -> Unit = {},
    onRefreshDlnaFolder: () -> Unit = {},
    onToggleDlnaSearchSubfolders: (Boolean) -> Unit = {},
    onSearchDlnaSubfolders: (String) -> Unit = {},
    onClearDlnaSubfolderSearch: () -> Unit = {},
    onPlayDlnaOnPhone: (DlnaBrowseEntry) -> Unit = {},
    onCastDlnaToRenderer: (DlnaBrowseEntry) -> Unit = {},
    onFollowMeToTargetTv: (DlnaDevice, Boolean) -> Unit = { _, _ -> },
    onOpenDrPlusShareServer: (DlnaDevice) -> Unit = {},
    onSendDlnaCommand: (DlnaTransportCommand) -> Unit = {},
    onSetDlnaVolume: (Int) -> Unit = {},
    onSeekDlnaToSeconds: (Int) -> Unit = {},
    onResumeRecentDlna: (de.loewe.remote.data.persistence.RecentDlnaPlayback) -> Unit = {},
    onToggleDlnaMute: () -> Unit = {},
    onRefreshDlnaState: () -> Unit = {},
    onAddDlnaAsTv: (DlnaDevice) -> Unit = {},
    onTestSoapOnDevice: (String, String) -> Unit = { _, _ -> },
    onAddLocalMediaUris: (List<Uri>) -> Unit = {},
    onRemoveLocalSharedMedia: (String) -> Unit = {},
    onClearAllLocalSharedMedia: () -> Unit = {},
    onCastLocalMedia: (LocalSharedMediaItem) -> Unit = {},
    onPlayLocalMediaOnPhone: (LocalSharedMediaItem) -> Unit = {},
    onCastCustomStreamUrl: (String, String) -> Unit = { _, _ -> },
    onAnnounceLocalDlnaServer: () -> Unit = {},
    onStopLocalDlnaServer: () -> Unit = {},
    onSetDlnaSlideshowInterval: (Int) -> Unit = {},
    onSetDlnaSlideshowLoop: (Boolean) -> Unit = {},
    onStartDlnaSlideshow: (Set<String>) -> Unit = {},
    onToggleDlnaSlideshowPause: () -> Unit = {},
    onNextDlnaSlide: () -> Unit = {},
    onPreviousDlnaSlide: () -> Unit = {},
    onStopDlnaSlideshow: () -> Unit = {},
    onMeasureConnectionQuality: () -> Unit = {},
    onSaveCustomLogoUri: (String, Uri) -> Unit = { _, _ -> },
    onSaveCustomLogoUrl: (String, String) -> Unit = { _, _ -> },
    onRemoveCustomLogo: (String) -> Unit = {},
    onClearAllCustomLogos: () -> Unit = {},
    onSaveCustomDeviceImageUri: (String, Uri) -> Unit = { _, _ -> },
    onSaveCustomDeviceImageUrl: (String, String) -> Unit = { _, _ -> },
    onRemoveCustomDeviceImage: (String) -> Unit = {},
    onClearAllCustomDeviceImages: () -> Unit = {},
    onClearError: () -> Unit,
    onClearInfoBanner: () -> Unit,
    onClearDiagnosticLogs: () -> Unit,
    modifier: Modifier = Modifier,
    initialTab: LoeweMenuTab = LoeweMenuTab.REMOTE,
    showLocalNetworkPermissionBanner: Boolean = false,
    onRequestLocalNetworkPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
) {
    val baseDensity = LocalDensity.current
    val uiScale = uiState.settings.uiScaleFactor.coerceIn(0.80f, 1.35f)
    val scaledDensity = remember(baseDensity, uiScale) {
        Density(
            density = baseDensity.density * uiScale,
            fontScale = baseDensity.fontScale,
        )
    }
    val appContext = LocalContext.current
    val localizationStore = remember(appContext) { LoeweLocalizationStore(appContext) }
    var localizationOverrides by remember(uiState.settings.appLanguage) {
        mutableStateOf(localizationStore.loadOverrides(uiState.settings.appLanguage))
    }
    val localizedStrings = remember(uiState.settings.appLanguage, localizationOverrides) {
        LocalizationCatalog.applyOverrides(
            base = loeweStringsFor(uiState.settings.appLanguage),
            overrides = localizationOverrides,
        )
    }

    val tabs = LoeweMenuTab.entries
    val pagerState = rememberPagerState(
        initialPage = initialTab.ordinal,
        pageCount = { tabs.size },
    )
    val coroutineScope = rememberCoroutineScope()
    val selectedTab = tabs[pagerState.currentPage]
    var settingsSubTab by rememberSaveable { mutableStateOf(SettingsSubTab.CONNECTION) }
    var showTvSwitcher by rememberSaveable { mutableStateOf(false) }
    var showStatusInfo by rememberSaveable { mutableStateOf(false) }
    var pendingWolTarget by remember { mutableStateOf<Pair<String?, String>?>(null) }
    var openActiveTvEditorTrigger by rememberSaveable { mutableStateOf(0) }
    var openEpgTimelineTrigger by rememberSaveable { mutableStateOf(0) }
    val hideDiagnostics = uiState.settings.hideDiagnosticsUi

    val requestActiveTvWol: () -> Unit = {
        val activeName = uiState.activeTv?.displayName ?: uiState.effectiveDeviceInfo.modelName
        pendingWolTarget = null to activeName
    }
    val requestSpecificTvWol: (String) -> Unit = { tvId ->
        val tvName = uiState.settings.tvProfiles.firstOrNull { it.id == tvId }?.displayName
            ?: uiState.effectiveDeviceInfo.modelName
        pendingWolTarget = tvId to tvName
    }

    fun navigateToTab(tab: LoeweMenuTab) {
        coroutineScope.launch {
            pagerState.animateScrollToPage(tab.ordinal)
        }
    }

    fun openActiveTvEmailEditor() {
        navigateToTab(LoeweMenuTab.TVS)
        openActiveTvEditorTrigger++
    }

    fun openEpgTimeline() {
        openEpgTimelineTrigger++
        navigateToTab(LoeweMenuTab.CHANNELS)
    }

    LaunchedEffect(uiState.pendingWidgetLaunchTarget) {
        val target = uiState.pendingWidgetLaunchTarget ?: return@LaunchedEffect
        when (target) {
            "EPG" -> openEpgTimeline()
            "TIMERS", "DR_PLUS_SEARCH" -> navigateToTab(LoeweMenuTab.DR_PLUS)
            "DLNA_SEARCH" -> navigateToTab(LoeweMenuTab.DLNA)
            "VOICE_DIRECT" -> {
                navigateToTab(LoeweMenuTab.REMOTE)
                onTriggerDirectVoiceRecognition()
            }
            "YOUTUBE", "VOICE" -> navigateToTab(LoeweMenuTab.REMOTE)
        }
        onConsumeWidgetLaunchTarget()
    }

    val activeAccent = uiState.settings.assistOledAccent
    de.loewe.remote.ui.components.LoeweMediaCoverDiagnostics.enabled = !uiState.settings.hideDiagnosticsUi
    de.loewe.remote.ui.theme.LoeweAccentThemeState.apply(
        accent = androidx.compose.ui.graphics.Color(activeAccent.appAccentArgb),
        container = androidx.compose.ui.graphics.Color(activeAccent.appContainerArgb),
    )

    de.loewe.remote.ui.theme.LoeweRemoteTheme(
        accentColor = androidx.compose.ui.graphics.Color(activeAccent.appAccentArgb),
        accentContainerColor = androidx.compose.ui.graphics.Color(activeAccent.appContainerArgb),
    ) {
    CompositionLocalProvider(
        LocalLoeweStrings provides localizedStrings,
        LocalCustomChannelLogos provides uiState.customChannelLogos,
        LocalEpgChannelLogos provides uiState.epgStationLogos,
        LocalCustomDeviceImages provides uiState.customDeviceImages,
        de.loewe.remote.ui.components.LocalUiVisualStyle provides uiState.settings.uiVisualStyle,
        de.loewe.remote.ui.components.LocalShowLoeweBrandWordmark provides uiState.settings.showLoeweBrandWordmark,
    ) {
        if (uiState.isInitialized && !uiState.settings.disclaimerAccepted) {
            Sl420IndependenceDisclaimerDialog(
                language = uiState.settings.appLanguage,
                onAccept = onAcceptIndependenceDisclaimer,
            )
        }

        // Makro-Aktiv-Hinweis (Sleep-Timer, Bild aus): verhindert versehentliche parallele TV-Bedienung!
        uiState.activeMacroNotice?.let { noticeText ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = {},
                containerColor = de.loewe.remote.ui.theme.LoeweAnthracite,
                titleContentColor = de.loewe.remote.ui.theme.LoeweAmber,
                textContentColor = de.loewe.remote.ui.theme.LoewePlatinum,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
                title = {
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                    ) {
                        de.loewe.remote.ui.components.LoeweBuddyNotificationAvatar(
                            mood = de.loewe.remote.ui.components.LoeweBuddyMood.WORKING,
                            size = 38.dp,
                        )
                        androidx.compose.material3.Text(
                            text = "TV-MAKRO AKTIV – BITTE WARTEN",
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                            color = de.loewe.remote.ui.theme.LoeweAmber,
                        )
                    }
                },
                text = {
                    androidx.compose.material3.Text(
                        text = noticeText,
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        color = de.loewe.remote.ui.theme.LoewePlatinum,
                    )
                },
                confirmButton = {},
            )
        }

        // Eingehend geteilter YouTube-Link („Teilen → Loewe Buddy“)
        uiState.pendingSharedYouTube?.let { shared ->
            val asItem = YouTubeSearchItem(
                videoId = shared.videoId,
                title = shared.title,
                channelName = "Geteilter Link",
            )
            androidx.compose.material3.AlertDialog(
                onDismissRequest = onDismissPendingSharedYouTube,
                containerColor = de.loewe.remote.ui.theme.LoeweAnthracite,
                titleContentColor = de.loewe.remote.ui.theme.LoewePlatinum,
                textContentColor = de.loewe.remote.ui.theme.LoeweSilver,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
                title = {
                    androidx.compose.material3.Text(
                        text = "YOUTUBE-LINK EMPFANGEN",
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    )
                },
                text = {
                    androidx.compose.foundation.layout.Column(
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        androidx.compose.material3.Text(
                            text = shared.title,
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            color = de.loewe.remote.ui.theme.LoewePlatinum,
                        )
                        androidx.compose.material3.Text(
                            text = if (shared.startSeconds > 0) {
                                "${shared.rawUrl} (Start ab ${shared.startSeconds / 60}:%02d)".format(shared.startSeconds % 60)
                            } else {
                                shared.rawUrl
                            },
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            color = de.loewe.remote.ui.theme.LoeweIceBlue,
                        )
                        de.loewe.remote.ui.components.Sl420PrimaryButton(
                            text = "Auf Loewe TV abspielen",
                            enabled = uiState.canControlTv,
                            onClick = {
                                onPlayYouTubeAtPosition(asItem, shared.startSeconds)
                                onDismissPendingSharedYouTube()
                            },
                            modifier = Modifier.fillMaxSize(0f).let { Modifier },
                        )
                        de.loewe.remote.ui.components.Sl420SecondaryButton(
                            text = "In TV-Warteschlange (+Q)",
                            enabled = uiState.canControlTv,
                            onClick = {
                                onQueueYouTubeVideo(asItem)
                                onDismissPendingSharedYouTube()
                            },
                        )
                        if (uiState.settings.assistSkin == de.loewe.remote.data.persistence.AssistSkinMode.ASSIST_MEDIA) {
                            de.loewe.remote.ui.components.Sl420SecondaryButton(
                                text = "Im Assist-Media-OLED öffnen",
                                accentColor = de.loewe.remote.ui.theme.LoeweIceBlue,
                                onClick = {
                                    onShowYouTubeInAssistOled(asItem)
                                    navigateToTab(LoeweMenuTab.REMOTE)
                                    onDismissPendingSharedYouTube()
                                },
                            )
                        }
                    }
                },
                confirmButton = {
                    de.loewe.remote.ui.components.Sl420SecondaryButton(
                        text = "Schließen",
                        onClick = onDismissPendingSharedYouTube,
                    )
                },
            )
        }

        // Hinweis-Popup bei Wake-on-LAN über WLAN (WoWLAN-Übertragungsfehler)
        uiState.pendingWlanWolWarning?.let { wolWarn ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = onDismissPendingWlanWol,
                containerColor = de.loewe.remote.ui.theme.LoeweAnthracite,
                titleContentColor = de.loewe.remote.ui.theme.LoewePlatinum,
                textContentColor = de.loewe.remote.ui.theme.LoeweSilver,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
                title = {
                    androidx.compose.material3.Text(
                        text = "HINWEIS: WAKE-ON-LAN ÜBER WLAN",
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    )
                },
                text = {
                    androidx.compose.material3.Text(
                        text = "„${wolWarn.tvName}“ wurde anhand der MAC-Adresse (${wolWarn.macAddress}) als WLAN-Gerät erkannt. " +
                            "Wake-on-LAN über WLAN (WoWLAN) ist störanfälliger als Kabel-LAN: Router-Stromsparmodi oder Paketverlust " +
                            "im Standby können das Aufwachen verzögern oder verhindern. Für höchste Zuverlässigkeit empfiehlt sich " +
                            "eine LAN-Verbindung oder aktivierter Schnellstart-Modus am TV.",
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    )
                },
                confirmButton = {
                    de.loewe.remote.ui.components.Sl420PrimaryButton(
                        text = "Trotzdem WOL senden",
                        onClick = onConfirmPendingWlanWol,
                    )
                },
                dismissButton = {
                    de.loewe.remote.ui.components.Sl420SecondaryButton(
                        text = "Abbrechen",
                        onClick = onDismissPendingWlanWol,
                    )
                },
            )
        }

        // Schutz-Warnung bei Sat-PIP mit nur einem Sat-Tuner / einer Sat-Leitung
        uiState.pendingSatPipWarning?.let { satWarn ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = onDismissSatPipWarning,
                containerColor = de.loewe.remote.ui.theme.LoeweAnthracite,
                titleContentColor = de.loewe.remote.ui.theme.LoewePlatinum,
                textContentColor = de.loewe.remote.ui.theme.LoeweSilver,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
                title = {
                    androidx.compose.material3.Text(
                        text = satWarn.title.uppercase(),
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    )
                },
                text = {
                    androidx.compose.material3.Text(
                        text = satWarn.message,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    )
                },
                confirmButton = {
                    de.loewe.remote.ui.components.Sl420PrimaryButton(
                        text = "Verstanden",
                        onClick = onDismissSatPipWarning,
                    )
                },
            )
        }

        if (showTvSwitcher) {
            Sl420TvSwitcherDialog(
                profiles = uiState.settings.tvProfiles,
                activeTvId = uiState.settings.activeTvId,
                onSelectTv = onSelectTv,
                onAddTv = { name, ip -> onSaveTvProfile(name, ip, null, "", "", "", "", "", "", "") },
                onDiscoverTvs = {
                    navigateToTab(LoeweMenuTab.TVS)
                    onDiscoverTvs()
                },
                onDismiss = { showTvSwitcher = false },
            )
        }

        if (showStatusInfo) {
            Sl420TvStatusInfoDialog(
                uiState = uiState,
                onMeasureNow = onMeasureConnectionQuality,
                onLoadTvExtras = onLoadTvApiExtras,
                onUpdateTvSetting = onUpdateTvSystemSetting,
                onCycleAudioTrack = onCycleTvAudioTrack,
                onToggleSubtitleTrack = onToggleTvSubtitleTrack,
                onSyncMobileRecordingFromTv = onSyncMobileRecordingFromTv,
                onSendOsdMessage = onSendTvOsdMessage,
                onClosePip = onClosePip,
                onTriggerAudioOnly = onTriggerAudioOnly,
                onOpenTvTimerMenu = onOpenTvTimerMenu,
                onStartSleepTimer = onStartSleepTimer,
                onCancelSleepTimer = onCancelSleepTimer,
                onFollowMeToTarget = { target -> onFollowMeToTargetTv(target, true) },
                onDismiss = { showStatusInfo = false },
            )
        }

        pendingWolTarget?.let { (targetTvId, targetTvName) ->
            Sl420WolConfirmDialog(
                tvName = targetTvName,
                onConfirmPowerOn = {
                    pendingWolTarget = null
                    if (targetTvId == null) onSendWakeOnLan(true) else onWakeTv(targetTvId, true)
                },
                onConfirmStandbyOnly = {
                    pendingWolTarget = null
                    if (targetTvId == null) onSendWakeOnLan(false) else onWakeTv(targetTvId, false)
                },
                onConfirmHeadlessStreaming = {
                    pendingWolTarget = null
                    onWakeToHeadlessStreaming(targetTvId)
                },
                onDismiss = { pendingWolTarget = null },
            )
        }

        uiState.activeStream?.let { stream ->
            StreamPlayerOverlay(
                stream = stream,
                onDismiss = onCloseStream,
            )
        }

        fun openSettings(subTab: SettingsSubTab) {
            settingsSubTab = if (hideDiagnostics) SettingsSubTab.CONNECTION else subTab
            navigateToTab(LoeweMenuTab.SETTINGS)
        }

        val openDiagnosticsAction: (() -> Unit)? = if (hideDiagnostics) null else {
            { openSettings(SettingsSubTab.DIAGNOSTICS) }
        }

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(LoeweObsidian)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            CompositionLocalProvider(LocalDensity provides scaledDensity) {
                LoeweSl420Header(
                    uiState = uiState,
                    onOpenTvSwitcher = { showTvSwitcher = true },
                    onOpenStatusInfo = {
                        showStatusInfo = true
                        onMeasureConnectionQuality()
                    },
                )
                LoeweSl420TabBar(
                    selectedTab = selectedTab,
                    onSelectTab = { navigateToTab(it) },
                    isRecordingActive = uiState.isDrPlusRecordingActive,
                )

                Sl420NotificationPopupHost(
                    infoMessage = uiState.infoBanner,
                    onDismissInfo = onClearInfoBanner,
                    error = uiState.error,
                    onDismissError = onClearError,
                    onOpenDiagnostics = if (hideDiagnostics) {
                        null
                    } else {
                        {
                            settingsSubTab = SettingsSubTab.DIAGNOSTICS
                            navigateToTab(LoeweMenuTab.SETTINGS)
                        }
                    },
                    onSendWakeOnLan = if (
                        uiState.showWakeOnLanHint &&
                        (
                            uiState.error?.kind == de.loewe.remote.ui.state.LoeweErrorKind.TIMEOUT ||
                                uiState.error?.kind == de.loewe.remote.ui.state.LoeweErrorKind.NETWORK
                            )
                    ) {
                        {
                            onClearError()
                            requestActiveTvWol()
                        }
                    } else {
                        null
                    },
                    showLocalNetworkPermissionBanner = showLocalNetworkPermissionBanner,
                    onRequestLocalNetworkPermission = onRequestLocalNetworkPermission,
                    onOpenAppSettings = onOpenAppSettings,
                )

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.weight(1f),
                ) { page ->
                    when (tabs[page]) {
                        LoeweMenuTab.REMOTE -> RemoteControlScreen(
                            uiState = uiState,
                            onRefreshStatus = onRefreshStatus,
                            onRefreshVolumes = onRefreshVolumes,
                            onSetVolume = onSetVolume,
                            onTogglePolling = onTogglePolling,
                            onSendRCKey = onSendRCKey,
                            onSendRCKeyLongPress = onSendRCKeyLongPress,
                            onSendHdrKey = onSendHdrKey,
                            onZapToMedia = onZapToMedia,
                            onInstantRecord = onInstantRecord,
                            onSendKeyboardText = onSendKeyboardText,
                            onSendKeyboardSpecialKey = onSendKeyboardSpecialKey,
                            onSendWakeOnLan = requestActiveTvWol,
                            onRefreshTvApps = onRefreshTvApps,
                            onLaunchTvApp = onLaunchTvApp,
                            onPlayYouTubeVideo = onPlayYouTubeVideo,
                            onPlayYouTubeAtPosition = onPlayYouTubeAtPosition,
                            onQueueYouTubeVideo = onQueueYouTubeVideo,
                            onShowYouTubeInAssistOled = onShowYouTubeInAssistOled,
                            onHandoffOledYouTubeToTv = onHandoffOledYouTubeToTv,
                            onCloseAssistOledYouTube = onCloseAssistOledYouTube,
                            onStopDialTvApp = onStopDialTvApp,
                            onSearchYouTube = onSearchYouTube,
                            onLoadMoreYouTube = onLoadMoreYouTube,
                            onClearYouTubeSearch = onClearYouTubeSearch,
                            onSelectAssistDeviceMode = onSelectAssistDeviceMode,
                            onSaveCecInputMapping = onSaveCecInputMapping,
                            onCycleAssistOledContent = {
                                val all = AssistOledContent.entries
                                val nextIdx = (all.indexOf(uiState.settings.assistOledContent) + 1) % all.size
                                onSaveAssistOledContent(all[nextIdx])
                            },
                            onConsumeSeasonTest = onClearAssistSeasonTest,
                            onSelectTv = onSelectTv,
                            onAddCustomWebApp = onAddCustomWebApp,
                            onRemoveCustomWebApp = onRemoveCustomWebApp,
                            onLaunchCustomWebApp = onLaunchCustomWebApp,
                            onProbeKeyboardFeature = onProbeKeyboardFeature,
                            onTriggerAudioOnly = onTriggerAudioOnly,
                            onOpenTvTimerMenu = onOpenTvTimerMenu,
                            onStartSleepTimer = onStartSleepTimer,
                            onCancelSleepTimer = onCancelSleepTimer,
                            onWakeToHeadlessStreaming = { onWakeToHeadlessStreaming(null) },
                            onExecuteVoiceCommand = onExecuteVoiceCommand,
                            onConsumeVoiceRecognitionTrigger = onConsumeVoiceRecognitionTrigger,
                            onClearError = onClearError,
                            onOpenConnection = { openSettings(SettingsSubTab.CONNECTION) },
                            onOpenDiagnostics = openDiagnosticsAction,
                            modifier = Modifier.fillMaxSize(),
                        )

                        LoeweMenuTab.CHANNELS -> ChannelsScreen(
                            uiState = uiState,
                            onSelectChannelList = onSelectChannelList,
                            onLoadChannels = onLoadChannels,
                            onToggleHideExternalInputs = onToggleHideExternalInputs,
                            onZapToChannel = onZapToChannel,
                            onZapToChannelPip = onZapToChannelPip,
                            onZapToChannelAndLoadEpg = onZapToChannelAndLoadEpg,
                            onZapToMedia = onZapToMedia,
                            onStreamChannel = onStreamChannel,
                            onOpenChannelEpg = onOpenChannelEpg,
                            onLoadMoreChannelEpg = onLoadMoreChannelEpg,
                            onDismissChannelEpg = onDismissChannelEpg,
                            onLoadEpg = onLoadEpg,
                            onProgramTimerFromEpg = onProgramTimerFromEpg,
                            onOpenTvEpgKey = { onSendRCKey(LoeweRCKeys.EPG) },
                            onCreateFavoriteList = onCreateFavoriteList,
                            onRenameFavoriteList = onRenameFavoriteList,
                            onDeleteFavoriteList = onDeleteFavoriteList,
                            onMoveChannelInFavoriteList = onMoveChannelInFavoriteList,
                            onApplyFavoriteListReorder = onApplyFavoriteListReorder,
                            onRemoveChannelFromFavoriteList = onRemoveChannelFromFavoriteList,
                            onLoadSourceChannelsForEditor = onLoadSourceChannelsForEditor,
                            onAddChannelsToFavoriteList = onAddChannelsToFavoriteList,
                            onLoadVirtualChannelLists = onLoadVirtualChannelLists,
                            onImportVirtualChannelList = onImportVirtualChannelList,
                            onBackupCurrentChannelList = onBackupCurrentChannelList,
                            onRestoreChannelListBackup = onRestoreChannelListBackup,
                            onDeleteChannelListBackup = onDeleteChannelListBackup,
                            onImportChannelListBackupJson = onImportChannelListBackupJson,
                            onImportChannelListBackupBytes = onImportChannelListBackupBytes,
                            onMirrorChannelBackupToTv = onMirrorChannelBackupToTv,
                            onSearchGlobalEpg = onSearchGlobalEpg,
                            onClearEpgSearch = onClearEpgSearch,
                            onClearError = onClearError,
                            onOpenConnection = { openSettings(SettingsSubTab.CONNECTION) },
                            onOpenDiagnostics = openDiagnosticsAction,
                            onOpenEmailSetup = { openActiveTvEmailEditor() },
                            openEpgTimelineTrigger = openEpgTimelineTrigger,
                            modifier = Modifier.fillMaxSize(),
                        )

                        LoeweMenuTab.DR_PLUS -> DRPlusAndTimersScreen(
                            uiState = uiState,
                            onConsumeDrPlusSearchQuery = onConsumeDrPlusSearchQuery,
                            onZapToMedia = onZapToMedia,
                            onLoadDRPlus = onLoadDRPlus,
                            onStreamDRPlus = onStreamDRPlus,
                            onOpenDrPlusDetail = onOpenDrPlusDetail,
                            onDismissDrPlusDetail = onDismissDrPlusDetail,
                            onLoadTimers = onLoadTimers,
                            onProgramTimer = onProgramTimer,
                            onDeleteTimerById = onDeleteTimerById,
                            onDeleteTimerExperimental = onDeleteTimerExperimental,
                            onOpenTvTimerListForDeletion = onOpenTvTimerListForDeletion,
                            onDeleteTimerViaTvOsd = onDeleteTimerViaTvOsd,
                            onDeleteTimersViaTvOsd = onDeleteTimersViaTvOsd,
                            onStopActiveRecordingViaTvOsd = onStopActiveRecordingViaTvOsd,
                            onDeleteDrPlusItemsViaTvOsd = onDeleteDrPlusItemsViaTvOsd,
                            onDeleteHighlightedDrPlusOnTv = onDeleteHighlightedDrPlusOnTv,
                            onCloseDrPlusArchiveOnTvAndRefresh = onCloseDrPlusArchiveOnTvAndRefresh,
                            onSendRCKey = onSendRCKey,
                            onSendHdrKey = onSendHdrKey,
                            onRefreshStatus = onRefreshStatus,
                            onOpenEmailSetup = { openActiveTvEmailEditor() },
                            onOpenEpgTimeline = { openEpgTimeline() },
                            onClearError = onClearError,
                            onOpenConnection = { openSettings(SettingsSubTab.CONNECTION) },
                            onOpenDiagnostics = openDiagnosticsAction,
                            modifier = Modifier.fillMaxSize(),
                        )

                        LoeweMenuTab.DLNA -> DlnaStreamingScreen(
                            uiState = uiState,
                            onConsumeDlnaSearchQuery = onConsumeDlnaSearchQuery,
                            onDiscoverDlna = onDiscoverDlna,
                            onSelectServer = onSelectDlnaServer,
                            onSelectRenderer = onSelectDlnaRenderer,
                            onOpenContainer = onOpenDlnaContainer,
                            onNavigateBack = onNavigateDlnaBack,
                            onRefreshFolder = onRefreshDlnaFolder,
                            onToggleSearchSubfolders = onToggleDlnaSearchSubfolders,
                            onSearchSubfolders = onSearchDlnaSubfolders,
                            onClearSubfolderSearch = onClearDlnaSubfolderSearch,
                            onPlayOnPhone = onPlayDlnaOnPhone,
                            onCastToRenderer = onCastDlnaToRenderer,
                            onFollowMeToTargetTv = onFollowMeToTargetTv,
                            onOpenDrPlusShareServer = onOpenDrPlusShareServer,
                            onSendRendererCommand = onSendDlnaCommand,
                            onSetRendererVolume = onSetDlnaVolume,
                            onSeekRendererToSeconds = onSeekDlnaToSeconds,
                            onResumeRecentDlna = onResumeRecentDlna,
                            onToggleRendererMute = onToggleDlnaMute,
                            onRefreshRendererState = onRefreshDlnaState,
                            onAddDlnaAsTv = onAddDlnaAsTv,
                            onTestSoapOnDevice = onTestSoapOnDevice,
                            onAddLocalMediaUris = onAddLocalMediaUris,
                            onRemoveLocalSharedMedia = onRemoveLocalSharedMedia,
                            onClearAllLocalSharedMedia = onClearAllLocalSharedMedia,
                            onCastLocalMedia = onCastLocalMedia,
                            onPlayLocalMediaOnPhone = onPlayLocalMediaOnPhone,
                            onCastCustomStreamUrl = onCastCustomStreamUrl,
                            onAnnounceLocalDlnaServer = onAnnounceLocalDlnaServer,
                            onStopLocalDlnaServer = onStopLocalDlnaServer,
                            onSetSlideshowInterval = onSetDlnaSlideshowInterval,
                            onSetSlideshowLoop = onSetDlnaSlideshowLoop,
                            onStartSlideshow = onStartDlnaSlideshow,
                            onToggleSlideshowPause = onToggleDlnaSlideshowPause,
                            onNextSlide = onNextDlnaSlide,
                            onPreviousSlide = onPreviousDlnaSlide,
                            onStopSlideshow = onStopDlnaSlideshow,
                            onClearError = onClearError,
                            onOpenDiagnostics = openDiagnosticsAction,
                            modifier = Modifier.fillMaxSize(),
                        )

                        LoeweMenuTab.TVS -> TvSelectionScreen(
                            uiState = uiState,
                            onSelectTv = onSelectTv,
                            onSaveTvProfile = onSaveTvProfile,
                            onSaveSingleSatTuner = onSaveTvSingleSatTuner,
                            onDeleteTv = onDeleteTv,
                            onDiscoverTvs = onDiscoverTvs,
                            onAddDiscoveredTv = onAddDiscoveredTv,
                            onSendWakeOnLan = requestActiveTvWol,
                            onWakeTv = requestSpecificTvWol,
                            onRefreshStatus = onRefreshStatus,
                            onOpenRemote = { navigateToTab(LoeweMenuTab.REMOTE) },
                            onOpenChannels = { navigateToTab(LoeweMenuTab.CHANNELS) },
                            onOpenDRPlus = { navigateToTab(LoeweMenuTab.DR_PLUS) },
                            onOpenSettingsConnection = { openSettings(SettingsSubTab.CONNECTION) },
                            onOpenDiagnostics = openDiagnosticsAction,
                            onClearError = onClearError,
                            openActiveTvEditorTrigger = openActiveTvEditorTrigger,
                            modifier = Modifier.fillMaxSize(),
                        )

                        LoeweMenuTab.SETTINGS -> SettingsScreen(
                            selectedSubTab = settingsSubTab,
                            onSelectSubTab = { settingsSubTab = it },
                            uiState = uiState,
                            diagnosticLogs = diagnosticLogs,
                            onSendWakeOnLan = requestActiveTvWol,
                            onUpdateTvIp = onUpdateTvIp,
                            onUpdateDeviceName = onUpdateDeviceName,
                            onProbeDevice = onProbeDevice,
                            onRequestPairing = onRequestPairing,
                            onResetPairing = onResetPairing,
                            onRunQuickDiagnostics = onRunQuickDiagnostics,
                            onRunFullStackDiagnostics = onRunFullStackDiagnostics,
                            onTestStatus = onRefreshStatus,
                            onTestVolumes = onRefreshVolumes,
                            onTestInfoKey = { onSendRCKey(LoeweRCKeys.INFO) },
                            onSendTestRCKey = onSendTestRCKey,
                            onUpdateProtocol = onUpdateProtocol,
                            onUpdateNamespace = onUpdateNamespace,
                            onToggleExperimentalTimers = onToggleExperimentalTimers,
                            onToggleHideDiagnostics = onToggleHideDiagnostics,
                            onToggleHideTvAppsSection = onToggleHideTvAppsSection,
                            onToggleTvAppHidden = onToggleTvAppHidden,
                            onSaveMobileRecording = onSaveMobileRecording,
                            onSaveEpgCacheLimits = onSaveEpgCacheLimits,
                            onSaveEpgSource = onSaveEpgSource,
                            onSaveUiScaleFactor = onSaveUiScaleFactor,
                            onSaveAppLanguage = onSaveAppLanguage,
                            localizationOverrides = localizationOverrides,
                            onSaveLocalizationOverride = { key, value ->
                                localizationOverrides = localizationStore.saveOverride(
                                    uiState.settings.appLanguage,
                                    key,
                                    value,
                                )
                            },
                            onImportLocalizationOverrides = { imported ->
                                localizationOverrides = localizationStore.saveAllOverrides(
                                    uiState.settings.appLanguage,
                                    imported,
                                )
                            },
                            onResetLocalizationOverrides = {
                                localizationStore.clearOverrides(uiState.settings.appLanguage)
                                localizationOverrides = emptyMap()
                            },
                            onSaveAssistSkin = onSaveAssistSkin,
                            onSaveAssistOledContent = onSaveAssistOledContent,
                            onSaveAppAccentColor = onSaveAppAccentColor,
                            onSaveAssistOledSlotConfig = onSaveAssistOledSlotConfig,
                            onSaveAssistOledDisplayConfig = onSaveAssistOledDisplayConfig,
                            onSaveAssistOledSeasonsEnabled = onSaveAssistOledSeasonsEnabled,
                            onTriggerAssistSeasonTest = { season ->
                                onTriggerAssistSeasonTest(season)
                                navigateToTab(LoeweMenuTab.REMOTE)
                            },
                            onSaveAudioOnlyConfig = onSaveAudioOnlyConfig,
                            onSaveWidgetConfig = onSaveWidgetConfig,
                            onSaveRestApiConfig = onSaveRestApiConfig,
                            onSaveUiVisualStyle = onSaveUiVisualStyle,
                            onUnlockSecretOptions = onUnlockSecretOptions,
                            onSetShowLoeweBrandWordmark = onSetShowLoeweBrandWordmark,
                            onSaveDlnaDmsName = onSaveDlnaDmsName,
                            onClearEpgCache = onClearEpgCache,
                            onSaveCustomLogoUri = onSaveCustomLogoUri,
                            onSaveCustomLogoUrl = onSaveCustomLogoUrl,
                            onRemoveCustomLogo = onRemoveCustomLogo,
                            onClearAllCustomLogos = onClearAllCustomLogos,
                            onSaveCustomDeviceImageUri = onSaveCustomDeviceImageUri,
                            onSaveCustomDeviceImageUrl = onSaveCustomDeviceImageUrl,
                            onRemoveCustomDeviceImage = onRemoveCustomDeviceImage,
                            onClearAllCustomDeviceImages = onClearAllCustomDeviceImages,
                            onClearError = onClearError,
                            onClearDiagnosticLogs = onClearDiagnosticLogs,
                            onResetAppCompletely = {
                                onResetAppCompletely {
                                    localizationStore.clearAllOverrides()
                                    localizationOverrides = emptyMap()
                                    LoeweDmsForegroundService.stop(appContext)
                                }
                                settingsSubTab = SettingsSubTab.CONNECTION
                                navigateToTab(LoeweMenuTab.REMOTE)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
    }
}

private fun sampleSl420State(): LoeweRemoteUiState {
    val ref85 = LoeweTvProfile(
        id = "tv-1",
        name = "Loewe Reference 85",
        ip = "192.168.178.121",
        clientId = "LRemoteClient-1-1798320263",
        chassis = "SL420",
        swVersion = "V5.4.6.0",
        macAddress = "00:09:82:11:22:33",
        modelName = "Loewe Reference 85",
        articleNumber = "54433B47",
        serialNumber = "1483",
    )
    val bild7 = LoeweTvProfile(
        id = "tv-2",
        name = "Loewe bild 7.55",
        ip = "192.168.178.122",
        chassis = "SL420",
        modelName = "Loewe bild 7.55",
    )
    return LoeweRemoteUiState(
        settings = LoeweStoredSettings(
            tvProfiles = listOf(ref85, bild7),
            activeTvId = ref85.id,
            tvIp = ref85.ip,
            clientId = ref85.clientId,
            deviceUuid = "a4e8c910-5b22-4f7c-8c1a-77a91c002344",
            deviceName = "LoeweRemote Android",
            lastChassis = "SL420",
            lastMacAddress = "00:09:82:11:22:33",
            disclaimerAccepted = true,
        ),
        isInitialized = true,
        pairingStatus = AccessStatus.ACCEPTED,
        deviceData = DeviceData(
            chassis = "SL420",
            swVersion = "V5.4.6.0",
            macAddress = "00:09:82:11:22:33",
            modelName = "Loewe Reference 85",
            articleNumber = "54433B47",
            serialNumber = "1483",
            drPlusAvailable = true,
        ),
        currentStatus = CurrentStatus(
            power = "tv",
            isPoweredOn = true,
            serviceName = "Das Erste HD",
            currentEventTitle = "Tagesschau",
            volume = 28,
            isMuted = false,
            drPlusRecordingActive = true,
        ),
        drPlusArchive = PagedSectionState(
            items = listOf(
                DRPlusItem(uuid = "d1", caption = "Tatort: Borowski", channelName = "Das Erste HD", locator = "drplus://1", durationSeconds = 5400, startTime = "26.12. 20:15"),
                DRPlusItem(uuid = "d2", caption = "Terra X: Unsere Erde", channelName = "ZDF HD", locator = "drplus://2", durationSeconds = 2700, startTime = "25.12. 19:30"),
            ),
        ),
    )
}

@Preview(name = "SL420 TV-Auswahl vorne", widthDp = 412, heightDp = 892)
@Composable
fun Sl420TvsPreview() {
    LoeweRemoteTheme {
        LoeweRemoteAppContent(
            uiState = sampleSl420State(),
            diagnosticLogs = emptyList(),
            onSelectTv = {},
            onSaveTvProfile = { _, _, _, _, _, _, _, _, _, _ -> },
            onDeleteTv = {},
            onDiscoverTvs = {},
            onAddDiscoveredTv = {},
            onSendWakeOnLan = { _ -> },
            onUpdateTvIp = {},
            onUpdateDeviceName = {},
            onProbeDevice = {},
            onRequestPairing = {},
            onResetPairing = {},
            onRunQuickDiagnostics = {},
            onRefreshStatus = {},
            onRefreshVolumes = {},
            onTogglePolling = {},
            onSendRCKey = {},
            onSendKeyboardText = {},
            onSelectChannelList = {},
            onLoadChannels = { _, _ -> },
            onZapToMedia = { _, _ -> },
            onStreamChannel = {},
            onLoadDRPlus = { _, _ -> },
            onStreamDRPlus = {},
            onCloseStream = {},
            onLoadTimers = { _, _ -> },
            onProgramTimer = {},
            onDeleteTimerExperimental = {},
            onUpdateProtocol = {},
            onUpdateNamespace = {},
            onToggleExperimentalTimers = {},
            onClearError = {},
            onClearInfoBanner = {},
            onClearDiagnosticLogs = {},
            initialTab = LoeweMenuTab.TVS,
        )
    }
}

@Preview(name = "SL420 DR+ Kachelansicht", widthDp = 412, heightDp = 892)
@Composable
fun Sl420MediaGridPreview() {
    LoeweRemoteTheme {
        LoeweRemoteAppContent(
            uiState = sampleSl420State(),
            diagnosticLogs = emptyList(),
            onSelectTv = {},
            onSaveTvProfile = { _, _, _, _, _, _, _, _, _, _ -> },
            onDeleteTv = {},
            onDiscoverTvs = {},
            onAddDiscoveredTv = {},
            onSendWakeOnLan = { _ -> },
            onUpdateTvIp = {},
            onUpdateDeviceName = {},
            onProbeDevice = {},
            onRequestPairing = {},
            onResetPairing = {},
            onRunQuickDiagnostics = {},
            onRefreshStatus = {},
            onRefreshVolumes = {},
            onTogglePolling = {},
            onSendRCKey = {},
            onSendKeyboardText = {},
            onSelectChannelList = {},
            onLoadChannels = { _, _ -> },
            onZapToMedia = { _, _ -> },
            onStreamChannel = {},
            onLoadDRPlus = { _, _ -> },
            onStreamDRPlus = {},
            onCloseStream = {},
            onLoadTimers = { _, _ -> },
            onProgramTimer = {},
            onDeleteTimerExperimental = {},
            onUpdateProtocol = {},
            onUpdateNamespace = {},
            onToggleExperimentalTimers = {},
            onClearError = {},
            onClearInfoBanner = {},
            onClearDiagnosticLogs = {},
            initialTab = LoeweMenuTab.DR_PLUS,
        )
    }
}
