package de.loewe.remote.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.network.LoeweTvApp
import de.loewe.remote.data.network.LoeweTvAppsClient
import de.loewe.remote.data.network.YouTubeSearchItem
import de.loewe.remote.data.persistence.AssistDeviceMode
import de.loewe.remote.data.persistence.AssistOledContent
import de.loewe.remote.data.persistence.AssistSkinMode
import de.loewe.remote.data.persistence.CustomWebApp
import de.loewe.remote.data.soap.LoeweHdrKeys
import de.loewe.remote.data.soap.LoeweKeyboardScancodes
import de.loewe.remote.data.soap.LoeweRCKeys
import de.loewe.remote.ui.components.LoeweBuddyLoadingBar
import de.loewe.remote.ui.components.LoeweMuteIcon
import de.loewe.remote.ui.components.RemoteSkinBrandWordmark
import de.loewe.remote.ui.components.Sl420Badge
import de.loewe.remote.ui.components.Sl420CheckboxRow
import de.loewe.remote.ui.components.Sl420ConnectionBars
import de.loewe.remote.ui.components.Sl420EpgArtworkImage
import de.loewe.remote.ui.components.Sl420ErrorBanner
import de.loewe.remote.ui.components.TvAppLogoIcon
import de.loewe.remote.ui.components.Sl420InfoIconButton
import de.loewe.remote.ui.components.Sl420KeyValueRow
import de.loewe.remote.ui.components.Sl420PrimaryButton
import de.loewe.remote.ui.components.Sl420RecordButton
import de.loewe.remote.ui.components.Sl420SecondaryButton
import de.loewe.remote.ui.components.Sl420Slider
import de.loewe.remote.ui.components.Sl420Tile
import de.loewe.remote.ui.components.Sl420WakeOnLanBanner
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.state.LoeweRemoteUiState
import de.loewe.remote.ui.state.TvOperatingMode
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweKeyBlue
import de.loewe.remote.ui.theme.LoeweKeyGreen
import de.loewe.remote.ui.theme.LoeweKeyRed
import de.loewe.remote.ui.theme.LoeweKeyYellow
import de.loewe.remote.ui.theme.LoeweMuted
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweSilver
import kotlin.math.roundToInt

// Farbpalette 1:1 nach Original-Referenzfoto der grauen Loewe Assist (schwarzer Kopf + graphitgrauer Korpus)
private val AssistHeadTop = Color(0xFF282A2E)
private val AssistHeadBottom = Color(0xFF1A1C1F)
private val AssistBodyTop = Color(0xFF8A8E94)
private val AssistBodyMid = Color(0xFF7B7F85)
private val AssistBodyBottom = Color(0xFF6B6F75)
private val AssistShellEdgeLight = Color(0xFFA2A7AE)
private val AssistShellEdgeDark = Color(0xFF3A3E44)
private val AssistBlackKeyTop = Color(0xFF2B2E33)
private val AssistBlackKeyBottom = Color(0xFF16181B)
private val AssistBlackKeyBorder = Color(0xFF454A52)
private val AssistPowerKeyTop = Color(0xFF464B52)
private val AssistPowerKeyBottom = Color(0xFF2E3238)
private val AssistNavIslandTop = Color(0xFF565B62)
private val AssistNavIslandBottom = Color(0xFF454950)
private val AssistNavRingGroove = Color(0xFF16181B)
private val AssistNavRingSurfaceTop = Color(0xFF5A5F67)
private val AssistNavRingSurfaceBottom = Color(0xFF464B52)
private val AssistPlayGreenTop = Color(0xFF1DB47D)
private val AssistPlayGreenBottom = Color(0xFF10855B)
private val AssistPauseRedTop = Color(0xFFEB4A3B)
private val AssistPauseRedBottom = Color(0xFFC4271B)
private val AssistKeyLabel = Color(0xFFF3F5F7)
private val AssistSubLabel = Color(0xFFD8DCE0)

/**
 * 1:1 Nachbildung der grauen Original **Loewe Reference Assist** Fernbedienung:
 * - Mattschwarzer Kopfbereich mit weißem „LOEWE.“-Logo, Mute & Power, 4 LED-Markierungen,
 *   Gerätetasten (TV · STB · VIDEO · AUDIO) sowie DR+ (POP-UP-M) · ★ (ZOOM) · AV-Quelle
 * - Metallisch-graphitgrauer Hauptkörper mit rundem Ziffernblock inkl. SMS-Buchstaben (1–9, 0),
 *   EPG · HOME · PIP und TEXT · MENU · BACK · INFO
 * - Quadratische dunkelgraue Wippen-Insel (+V / −V links, P+ / P− rechts) mit rundem
 *   4-Wege-Steuerkreuz-Ring & zentralem OK
 * - 4 Farbtasten (Rot, Grün, Gelb, Blau/MARKER)
 * - 2×3 Transportblock mit leuchtend grünem ▶ Play und leuchtend rotem ❚❚ Pause (l2700-hdr).
 */
@Composable
fun RemoteControlScreen(
    uiState: LoeweRemoteUiState,
    onRefreshStatus: () -> Unit,
    onRefreshVolumes: () -> Unit,
    onSetVolume: (Int) -> Unit = {},
    onTogglePolling: (Boolean) -> Unit,
    onSendRCKey: (Int) -> Unit,
    onSendRCKeyLongPress: (Int) -> Unit = onSendRCKey,
    onSendHdrKey: (Int) -> Unit = {},
    onZapToMedia: (locator: String, label: String?) -> Unit = { _, _ -> },
    onInstantRecord: () -> Unit = { onSendHdrKey(LoeweHdrKeys.RECORD) },
    onSendKeyboardText: (String) -> Unit,
    onSendKeyboardSpecialKey: (Int) -> Unit = {},
    onSendWakeOnLan: () -> Unit,
    onRefreshTvApps: () -> Unit = {},
    onLaunchTvApp: (LoeweTvApp, String) -> Unit = { _, _ -> },
    onPlayYouTubeVideo: (YouTubeSearchItem) -> Unit = {},
    onPlayYouTubeAtPosition: (YouTubeSearchItem, Int) -> Unit = { video, _ -> onPlayYouTubeVideo(video) },
    onQueueYouTubeVideo: (YouTubeSearchItem) -> Unit = {},
    onShowYouTubeInAssistOled: (YouTubeSearchItem) -> Unit = {},
    onHandoffOledYouTubeToTv: (YouTubeSearchItem, Int) -> Unit = { video, _ -> onPlayYouTubeVideo(video) },
    onCloseAssistOledYouTube: () -> Unit = {},
    onStopDialTvApp: (LoeweTvApp) -> Unit = {},
    onSearchYouTube: (String) -> Unit = {},
    onLoadMoreYouTube: () -> Unit = {},
    onClearYouTubeSearch: () -> Unit = {},
    onSelectAssistDeviceMode: (AssistDeviceMode) -> Unit = {},
    onSaveCecInputMapping: (AssistDeviceMode, Int) -> Unit = { _, _ -> },
    onCycleAssistOledContent: () -> Unit = {},
    onConsumeSeasonTest: () -> Unit = {},
    onSelectTv: (String) -> Unit = {},
    onAddCustomWebApp: (String, String) -> Unit = { _, _ -> },
    onRemoveCustomWebApp: (String) -> Unit = {},
    onLaunchCustomWebApp: (CustomWebApp) -> Unit = {},
    onProbeKeyboardFeature: () -> Unit = {},
    onTriggerAudioOnly: () -> Unit = {},
    onOpenTvTimerMenu: () -> Unit = {},
    onStartSleepTimer: (Int) -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onWakeToHeadlessStreaming: () -> Unit = {},
    onExecuteVoiceCommand: (String) -> Unit = {},
    onConsumeVoiceRecognitionTrigger: () -> Unit = {},
    onClearError: () -> Unit,
    onOpenConnection: () -> Unit,
    onOpenDiagnostics: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalLoeweStrings.current
    var keyboardInput by rememberSaveable { mutableStateOf("") }
    var showExtras by rememberSaveable { mutableStateOf(false) }
    var showSourcePicker by rememberSaveable { mutableStateOf(false) }
    var showAddWebAppDialog by rememberSaveable { mutableStateOf(false) }
    var showSleepTimerPresets by rememberSaveable { mutableStateOf(false) }
    var selectedTvAppForDialog by remember { mutableStateOf<LoeweTvApp?>(null) }
    val enabled = uiState.canControlTv
    val hideDiagnostics = uiState.settings.hideDiagnosticsUi
    val haptics = LocalHapticFeedback.current

    if (showAddWebAppDialog) {
        AddCustomWebAppDialog(
            onConfirm = { name, url ->
                onAddCustomWebApp(name, url)
                showAddWebAppDialog = false
            },
            onDismiss = { showAddWebAppDialog = false },
        )
    }

    val speechLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!spoken.isNullOrBlank()) {
            onExecuteVoiceCommand(spoken)
        }
    }
    val launchVoiceRecognition: () -> Unit = {
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault())
            putExtra(
                android.speech.RecognizerIntent.EXTRA_PROMPT,
                "Loewe Sprachbefehl (z. B. „Lautstärke 25“, „Schalte auf ZDF“, „Bild aus“)",
            )
        }
        runCatching { speechLauncher.launch(intent) }
    }

    LaunchedEffect(uiState.pendingVoiceRecognitionTrigger) {
        if (uiState.pendingVoiceRecognitionTrigger > 0L) {
            onConsumeVoiceRecognitionTrigger()
            launchVoiceRecognition()
        }
    }

    selectedTvAppForDialog?.let { pickedApp ->
        val liveApp = uiState.tvApps.firstOrNull { it.id == pickedApp.id } ?: pickedApp
        TvAppLaunchAndSearchDialog(
            app = liveApp,
            enabled = enabled || liveApp.dialInstalled,
            youtubeResults = uiState.youtubeSearchResults,
            recentYouTubePlaybacks = uiState.recentYouTubePlaybacks,
            canLoadMoreYouTube = uiState.youtubeCanLoadMore,
            isSearchingYouTube = uiState.isSearchingYouTube,
            isLaunchingTvApp = uiState.isLaunchingTvApp,
            activeYouTubeVideoId = uiState.activeYouTubeVideoId,
            actionStatus = uiState.tvAppActionStatus,
            onLaunchDirect = {
                onLaunchTvApp(liveApp, "")
                if (!liveApp.isYouTube && !liveApp.supportsSearchOrVideo) {
                    selectedTvAppForDialog = null
                    onClearYouTubeSearch()
                }
            },
            onLaunchWithQueryOrUrl = { q ->
                onLaunchTvApp(liveApp, q)
                if (!liveApp.isYouTube && !liveApp.supportsSearchOrVideo) {
                    selectedTvAppForDialog = null
                    onClearYouTubeSearch()
                }
            },
            onSearchYouTube = onSearchYouTube,
            onLoadMoreYouTube = onLoadMoreYouTube,
            onPlayYouTubeVideo = { video ->
                // Dialog offen lassen, damit weitere Treffer sofort ohne App-Neustart gewählt werden können
                onPlayYouTubeVideo(video)
            },
            onPlayYouTubeAtPosition = { video, posSec ->
                onPlayYouTubeAtPosition(video, posSec)
            },
            onQueueYouTubeVideo = { video ->
                onQueueYouTubeVideo(video)
            },
            showAssistMediaOledButton = uiState.settings.assistSkin == AssistSkinMode.ASSIST_MEDIA,
            onShowYouTubeInOled = { video ->
                onShowYouTubeInAssistOled(video)
                selectedTvAppForDialog = null
            },
            onStopDialApp = {
                onStopDialTvApp(liveApp)
                selectedTvAppForDialog = null
                onClearYouTubeSearch()
            },
            onSendRcKey = { rc -> onSendRCKey(rc) },
            onSendBrowserKey = { code -> onSendKeyboardSpecialKey(code) },
            onTypeTextInBrowser = { text ->
                onSendKeyboardText(text)
                onSendKeyboardSpecialKey(LoeweKeyboardScancodes.ENTER)
            },
            onDismiss = {
                selectedTvAppForDialog = null
                onClearYouTubeSearch()
            },
        )
    }

    fun triggerKey(code: Int) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSendRCKey(code)
    }

    fun triggerLongKey(code: Int) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onSendRCKeyLongPress(code)
    }

    fun triggerHdrKey(code: Int) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSendHdrKey(code)
    }

    if (showSourcePicker) {
        val detectedExternalInputs = remember(uiState.channels.items) {
            uiState.channels.items.filter { it.isExternalInput }
        }
        val sharp = RoundedCornerShape(0.dp)
        AlertDialog(
            onDismissRequest = { showSourcePicker = false },
            containerColor = LoeweAnthracite,
            titleContentColor = LoewePlatinum,
            textContentColor = LoeweSilver,
            shape = sharp,
            title = {
                Text(
                    text = strings.sourcePickerTitle,
                    style = MaterialTheme.typography.titleMedium,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = strings.sourcePickerTvRadio,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweIceBlue,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Sl420PrimaryButton(
                            text = "TV",
                            enabled = enabled,
                            onClick = {
                                showSourcePicker = false
                                triggerKey(LoeweRCKeys.TV_MODE)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Sl420SecondaryButton(
                            text = "RADIO",
                            enabled = enabled,
                            onClick = {
                                showSourcePicker = false
                                triggerKey(LoeweRCKeys.RADIO_MODE)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text(
                        text = strings.sourcePickerDirectInputs,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweIceBlue,
                    )
                    val directInputs = listOf(
                        "HDMI 1" to LoeweRCKeys.HDMI1,
                        "HDMI 2" to LoeweRCKeys.HDMI2,
                        "HDMI 3" to LoeweRCKeys.HDMI3,
                        "HDMI 4" to LoeweRCKeys.HDMI4,
                        "AV 1" to LoeweRCKeys.AV1,
                        "AVS" to LoeweRCKeys.AVS,
                        "VGA / PC" to LoeweRCKeys.VGA,
                        "AUDIO / SPDIF" to LoeweRCKeys.SPDIF_IN,
                    )
                    directInputs.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            pair.forEach { (label, code) ->
                                Sl420SecondaryButton(
                                    text = label,
                                    enabled = enabled,
                                    onClick = {
                                        showSourcePicker = false
                                        triggerKey(code)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    if (detectedExternalInputs.isNotEmpty()) {
                        HorizontalDivider(color = LoeweGraphite)
                        Text(
                            text = strings.sourcePickerDetectedInputs,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweIceBlue,
                        )
                        detectedExternalInputs.forEach { input ->
                            Sl420SecondaryButton(
                                text = input.caption.ifBlank { input.locator },
                                accentColor = LoeweAmber,
                                enabled = enabled,
                                onClick = {
                                    showSourcePicker = false
                                    onZapToMedia(input.locator, input.caption)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    HorizontalDivider(color = LoeweGraphite)
                    Sl420SecondaryButton(
                        text = strings.sourcePickerOpenAvMenu,
                        accentColor = LoeweIceBlue,
                        enabled = enabled,
                        onClick = {
                            showSourcePicker = false
                            triggerLongKey(LoeweRCKeys.DIGIT_0)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Sl420PrimaryButton(
                    text = strings.close,
                    onClick = { showSourcePicker = false },
                )
            },
        )
    }

    val listState = rememberLazyListState()
    val isMb180Tv = uiState.effectiveDeviceInfo.chassis.equals("MB180", ignoreCase = true) ||
        uiState.activeTv?.isMb180 == true
    LaunchedEffect(uiState.oledYouTubeVideo?.videoId) {
        if (uiState.oledYouTubeVideo != null) {
            listState.animateScrollToItem(0)
        }
    }

    // movableContentOf erhält den lebenden Assist-Media-OLED-YouTube-WebView-Zustand
    // nahtlos beim Wechsel zwischen Hochformat (1 Spalte) und Querformat (2 Spalten)!
    val movableRemoteShell = remember {
        movableContentOf<LoeweRemoteUiState, Boolean> { uiState, enabled ->
            when (uiState.settings.assistSkin) {
                AssistSkinMode.ASSIST_MEDIA -> {
                    AssistMediaRemoteShell(
                        uiState = uiState,
                        enabled = enabled,
                        onTriggerKey = { code -> triggerKey(code) },
                        onTriggerLongKey = { code -> triggerLongKey(code) },
                        onTriggerHdrKey = { code -> triggerHdrKey(code) },
                        onInstantRecord = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onInstantRecord()
                        },
                        onSelectAssistDeviceMode = onSelectAssistDeviceMode,
                        onSaveCecInputMapping = onSaveCecInputMapping,
                        onCycleAssistOledContent = onCycleAssistOledContent,
                        onRefreshStatus = onRefreshStatus,
                        onSelectTv = onSelectTv,
                        onOpenSourcePicker = { showSourcePicker = true },
                        onConsumeSeasonTest = onConsumeSeasonTest,
                        onPlayOledYouTubeOnTv = onHandoffOledYouTubeToTv,
                        onCloseOledYouTube = onCloseAssistOledYouTube,
                    )
                }
                AssistSkinMode.ASSIST_EASY -> {
                    AssistEasyRemoteShell(
                        uiState = uiState,
                        enabled = enabled,
                        onTriggerKey = { code -> triggerKey(code) },
                        onTriggerLongKey = { code -> triggerLongKey(code) },
                        onTriggerHdrKey = { code -> triggerHdrKey(code) },
                        onInstantRecord = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onInstantRecord()
                        },
                        onSelectAssistDeviceMode = onSelectAssistDeviceMode,
                        onOpenSourcePicker = { showSourcePicker = true },
                    )
                }
                AssistSkinMode.LOEWE_REMOTE_SL7 -> {
                    LoeweRemoteSl7Shell(
                        uiState = uiState,
                        enabled = enabled,
                        onTriggerKey = { code -> triggerKey(code) },
                        onTriggerLongKey = { code -> triggerLongKey(code) },
                        onTriggerHdrKey = { code -> triggerHdrKey(code) },
                        onOpenSourcePicker = { showSourcePicker = true },
                        onLaunchStreamingApp = { app -> onLaunchTvApp(app, "") },
                    )
                }
                AssistSkinMode.CLASSIC_ASSIST -> {
            val status = uiState.currentStatus
            val activeMode = uiState.activeAssistMode
            val activeLed = when {
                uiState.isDrPlusRecordingActive -> LoeweRed
                status?.isPoweredOn == true -> LoeweEmerald
                status?.isStandby == true -> LoeweAmber
                enabled -> Color(0xFFB5BCC4)
                else -> Color(0xFF4D5157)
            }
            val offLed = Color(0xFF4D5157)
            val tvLedColor = if (activeMode == AssistDeviceMode.TV) activeLed else offLed
            val stbLedColor = if (activeMode == AssistDeviceMode.STB) LoeweIceBlue else offLed
            val videoLedColor = if (activeMode == AssistDeviceMode.VIDEO) LoeweIceBlue else offLed
            val audioLedColor = if (activeMode == AssistDeviceMode.AUDIO) LoeweEmerald else offLed
            val shellShape = RoundedCornerShape(
                topStart = 12.dp,
                topEnd = 12.dp,
                bottomStart = 20.dp,
                bottomEnd = 20.dp,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 352.dp)
                    .shadow(14.dp, shellShape, ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(shellShape)
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(listOf(AssistShellEdgeLight, AssistShellEdgeDark)),
                        shape = shellShape,
                    ),
            ) {
                // -------------------------------------------------------------
                // TEIL 1: MATTSCHWARZER KOPFBEREICH (EXAKT NACH FOTO)
                // -------------------------------------------------------------
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(AssistHeadTop, AssistHeadBottom)))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Weißes Marken-Logo ganz oben zentriert (über RemoteBrandingConfig umschaltbar)
                    RemoteSkinBrandWordmark(
                        skin = AssistSkinMode.CLASSIC_ASSIST,
                        color = Color.White,
                        fontSizeSp = 18f,
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Mute (links) & Standby/Power (rechts) mit originalgetreuen Vektor-Symbolen
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val isTvMuted = (status?.isMuted ?: uiState.volumes?.isMuted) == true
                        AssistRoundIconKey(
                            enabled = enabled,
                            diameter = 38.dp,
                            topColor = AssistBlackKeyTop,
                            bottomColor = AssistBlackKeyBottom,
                            borderColor = if (isTvMuted) LoeweAmber else AssistBlackKeyBorder,
                            onClick = { triggerKey(LoeweRCKeys.MUTE) },
                        ) { iconColor ->
                            LoeweMuteIcon(color = iconColor)
                        }
                        AssistRoundIconKey(
                            enabled = enabled,
                            diameter = 38.dp,
                            topColor = AssistPowerKeyTop,
                            bottomColor = AssistPowerKeyBottom,
                            borderColor = Color(0xFF6B717A),
                            onClick = { triggerKey(LoeweRCKeys.POWER) },
                        ) { iconColor ->
                            AssistPowerSymbol(color = iconColor)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 4 Gerätetasten mit LED-Markierungen: TV · STB (HDMI-CEC) · VIDEO (HDMI-CEC) · AUDIO
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AssistTopModeKey(
                            label = "TV",
                            ledColor = tvLedColor,
                            enabled = enabled,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectAssistDeviceMode(AssistDeviceMode.TV)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        AssistTopModeKey(
                            label = "STB",
                            ledColor = stbLedColor,
                            enabled = enabled,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectAssistDeviceMode(AssistDeviceMode.STB)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        AssistTopModeKey(
                            label = "VIDEO",
                            ledColor = videoLedColor,
                            enabled = enabled,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectAssistDeviceMode(AssistDeviceMode.VIDEO)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        AssistTopModeKey(
                            label = "AUDIO",
                            ledColor = audioLedColor,
                            enabled = enabled,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectAssistDeviceMode(AssistDeviceMode.AUDIO)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Kompakte HDMI-CEC-Eingangswahl, sobald STB oder VIDEO aktiv ist
                    if (activeMode == AssistDeviceMode.STB || activeMode == AssistDeviceMode.VIDEO) {
                        val currentMappedKey = if (activeMode == AssistDeviceMode.STB) {
                            uiState.settings.cecStbInputKey
                        } else {
                            uiState.settings.cecVideoInputKey
                        }
                        val hdmiOptions = listOf(
                            "HDMI 1" to LoeweRCKeys.HDMI1,
                            "HDMI 2" to LoeweRCKeys.HDMI2,
                            "HDMI 3" to LoeweRCKeys.HDMI3,
                            "HDMI 4" to LoeweRCKeys.HDMI4,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF101318), RoundedCornerShape(4.dp))
                                .border(0.75.dp, LoeweIceBlue.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "CEC",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                ),
                                color = LoeweIceBlue,
                            )
                            hdmiOptions.forEach { (label, keyCode) ->
                                val selected = currentMappedKey == keyCode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (selected) LoeweIceBlue.copy(alpha = 0.28f) else Color(0xFF1E2229))
                                        .border(
                                            width = 0.75.dp,
                                            color = if (selected) LoeweIceBlue else Color(0xFF3A404A),
                                            shape = RoundedCornerShape(3.dp),
                                        )
                                        .clickable(enabled = enabled) {
                                            onSaveCecInputMapping(activeMode, keyCode)
                                        }
                                        .padding(vertical = 3.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label.replace("HDMI ", "H"),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) Color.White else LoeweSilver,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 3 Funktionstasten im schwarzen Kopf: DR+ (POP-UP-M) · ★ (ZOOM) · [→] (AV)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AssistLabeledPillKey(
                            topCaption = "POP-UP-M",
                            label = "DR+",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.DR_PLUS) },
                            onLongPress = { triggerLongKey(LoeweRCKeys.DR_PLUS) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistLabeledPillKey(
                            topCaption = "ZOOM",
                            label = "★",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.PIC) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistLabeledIconPillKey(
                            enabled = enabled,
                            onClick = { showSourcePicker = true },
                            modifier = Modifier.weight(1f),
                        ) { iconColor ->
                            AssistSourceAvSymbol(color = iconColor)
                        }
                    }
                }

                // Feine horizontale Trennfuge zwischen schwarzem Kopf und grauem Metallkörper
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.5.dp)
                        .background(Color(0xFF101214)),
                )

                // -------------------------------------------------------------
                // TEIL 2: METALLISCH-GRAUER HAUPTKÖRPER (EXAKT NACH FOTO)
                // -------------------------------------------------------------
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(AssistBodyTop, AssistBodyMid, AssistBodyBottom)),
                        )
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // --- Harmonisch proportionierter Ziffernblock (3 gleichmäßige Spalten + zentrierte 0) ---
                    val digitRows = remember {
                        listOf(
                            listOf(Triple("1", "", LoeweRCKeys.DIGIT_1), Triple("2", "abc", LoeweRCKeys.DIGIT_2), Triple("3", "def", LoeweRCKeys.DIGIT_3)),
                            listOf(Triple("4", "ghi", LoeweRCKeys.DIGIT_4), Triple("5", "jkl", LoeweRCKeys.DIGIT_5), Triple("6", "mno", LoeweRCKeys.DIGIT_6)),
                            listOf(Triple("7", "pqrs", LoeweRCKeys.DIGIT_7), Triple("8", "tuv", LoeweRCKeys.DIGIT_8), Triple("9", "wxyz", LoeweRCKeys.DIGIT_9)),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(13.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        digitRows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                row.forEach { (digit, sub, code) ->
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        AssistRoundDigitKey(
                                            digit = digit,
                                            letters = sub,
                                            enabled = enabled,
                                            onClick = { triggerKey(code) },
                                        )
                                    }
                                }
                            }
                        }
                        // Einzelne zentrierte 0-Taste exakt unter 2 · 5 · 8
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(modifier = Modifier.weight(1f))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                AssistRoundDigitKey(
                                    digit = "0",
                                    letters = "",
                                    enabled = enabled,
                                    onClick = { triggerKey(LoeweRCKeys.DIGIT_0) },
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // --- 3er-Reihe unter 0: EPG (↩) · HOME · PIP (▢) ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AssistLabeledPillKey(
                            topCaption = "↩",
                            label = "EPG",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.EPG) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistLabeledPillKey(
                            topCaption = "",
                            label = "HOME",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.HOME) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistLabeledPillKey(
                            topCaption = "▢",
                            label = "PIP",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.PIP) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // --- 4er-Reihe: TEXT (DISC-M) · MENU · BACK (END) · INFO ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AssistLabeledPillKey(
                            topCaption = "DISC-M",
                            label = "TEXT",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.TEXT) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistLabeledPillKey(
                            topCaption = "",
                            label = "MENU",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.MENU) },
                            onLongPress = { triggerLongKey(LoeweRCKeys.MENU) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistLabeledPillKey(
                            topCaption = "END",
                            label = "BACK",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.BACK) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistLabeledPillKey(
                            topCaption = "",
                            label = "INFO",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.INFO) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // --- QUADRATISCHE DUNKELGRAUE WIPPEN-INSEL (+V/−V, P+/P−) + RUNDER RING & OK ---
                    AssistSquareRockerAndRingCluster(
                        enabled = enabled,
                        onVolUp = { triggerKey(LoeweRCKeys.VOLUME_UP) },
                        onVolDown = { triggerKey(LoeweRCKeys.VOLUME_DOWN) },
                        onChUp = { triggerKey(LoeweRCKeys.CHANNEL_UP) },
                        onChDown = { triggerKey(LoeweRCKeys.CHANNEL_DOWN) },
                        onUp = { triggerKey(LoeweRCKeys.UP) },
                        onDown = { triggerKey(LoeweRCKeys.DOWN) },
                        onLeft = { triggerKey(LoeweRCKeys.LEFT) },
                        onRight = { triggerKey(LoeweRCKeys.RIGHT) },
                        onOk = { triggerKey(LoeweRCKeys.OK) },
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // --- 4 Farbtasten (schwarze Pillen mit Farbquadrat, MARKER unter Blau) ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AssistPhotoColorKey(
                            swatch = LoeweKeyRed,
                            bottomCaption = "",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.RED) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistPhotoColorKey(
                            swatch = LoeweKeyGreen,
                            bottomCaption = "",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.GREEN) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistPhotoColorKey(
                            swatch = LoeweKeyYellow,
                            bottomCaption = "",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.YELLOW) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistPhotoColorKey(
                            swatch = LoeweKeyBlue,
                            bottomCaption = "MARKER",
                            enabled = enabled,
                            onClick = { triggerKey(LoeweRCKeys.BLUE) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // --- Transport-Reihe 1: ◄◄ (schwarz) · ▶ (GRÜN!) · ►► (schwarz) ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AssistPhotoTransportKey(
                            symbol = "◄◄",
                            topColor = AssistBlackKeyTop,
                            bottomColor = AssistBlackKeyBottom,
                            borderColor = AssistBlackKeyBorder,
                            enabled = enabled,
                            onClick = { triggerHdrKey(LoeweHdrKeys.REWIND) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistPhotoTransportKey(
                            symbol = "▶",
                            topColor = AssistPlayGreenTop,
                            bottomColor = AssistPlayGreenBottom,
                            borderColor = Color(0xFF39D29A),
                            enabled = enabled,
                            onClick = { triggerHdrKey(LoeweHdrKeys.PLAY) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistPhotoTransportKey(
                            symbol = "►►",
                            topColor = AssistBlackKeyTop,
                            bottomColor = AssistBlackKeyBottom,
                            borderColor = AssistBlackKeyBorder,
                            enabled = enabled,
                            onClick = { triggerHdrKey(LoeweHdrKeys.FAST_FORWARD) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // --- Transport-Reihe 2: ● REC (schwarz + roter Punkt) · ❚❚ (ROT!) · ■ (schwarz) ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AssistPhotoTransportKey(
                            symbol = "●",
                            symbolColor = Color(0xFFE6392E),
                            topColor = AssistBlackKeyTop,
                            bottomColor = AssistBlackKeyBottom,
                            borderColor = AssistBlackKeyBorder,
                            enabled = enabled,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onInstantRecord()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        AssistPhotoTransportKey(
                            symbol = "❚❚",
                            topColor = AssistPauseRedTop,
                            bottomColor = AssistPauseRedBottom,
                            borderColor = Color(0xFFFF7A6E),
                            enabled = enabled,
                            onClick = { triggerHdrKey(LoeweHdrKeys.PAUSE) },
                            modifier = Modifier.weight(1f),
                        )
                        AssistPhotoTransportKey(
                            symbol = "■",
                            topColor = AssistBlackKeyTop,
                            bottomColor = AssistBlackKeyBottom,
                            borderColor = AssistBlackKeyBorder,
                            enabled = enabled,
                            onClick = { triggerHdrKey(LoeweHdrKeys.STOP) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Ruhiger, charakteristischer grauer Metall-Auslauf unten (wie im Foto)
                    Spacer(modifier = Modifier.height(34.dp))
                }
            }
                }
            }
        }
    }

    @Composable
    fun RenderAssistPairingOrMb180() {
        if (isMb180Tv) {
            Sl420Tile(
                title = "MB180 · DLNA / MediaHome-Modus",
                subtitle = "Steuerung über Port 905 wird vom Chassis MB180 nicht unterstützt.",
                highlighted = true,
            ) {
                Text(
                    text = "Nutze für dein MB180 den DLNA-Reiter (MediaHome) zum Abspielen von Fotos, Videos & Musik – oder wähle oben einen SL-Loewe-TV für die Assist-Fernbedienung.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoeweSilver,
                )
            }
        } else {
            Sl420Tile(title = strings.pairingRequiredTitle, highlighted = true) {
                Text(
                    text = strings.ui.remotePairingHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoeweSilver,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Sl420PrimaryButton(
                    text = strings.openSetup,
                    onClick = onOpenConnection,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    val visibleApps = uiState.visibleTvApps
    val customWebApps = uiState.settings.customWebApps

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(LoeweObsidian),
    ) {
        val isTwoColumnLandscape = maxWidth >= 600.dp

        if (isTwoColumnLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier
                        .width(334.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    movableRemoteShell(uiState, enabled)
                    Spacer(modifier = Modifier.height(12.dp))
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!enabled) {
                        item(key = "assist_not_paired_land") { RenderAssistPairingOrMb180() }
                    }
                    if (uiState.showWakeOnLanHint) {
                        item(key = "assist_wol_land") {
                            Sl420WakeOnLanBanner(
                                macAddress = uiState.deviceData?.macAddress?.ifBlank { uiState.settings.effectiveMacAddress }
                                    ?: uiState.settings.effectiveMacAddress,
                                onSendWakeOnLan = onSendWakeOnLan,
                            )
                        }
                    }
                    if (!uiState.settings.hideTvAppsSection && (visibleApps.isNotEmpty() || customWebApps.isNotEmpty())) {
                        item(key = "assist_tv_apps_land") {
                            Sl420Tile(
                                title = strings.ui.tvAppsSectionTitle,
                                infoHelp = strings.ui.helpTvAppsTitle to strings.ui.helpTvAppsBody,
                                trailing = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Sl420SecondaryButton(
                                            text = "+ Web",
                                            enabled = enabled,
                                            onClick = { showAddWebAppDialog = true },
                                            accentColor = LoeweIceBlue,
                                        )
                                        Sl420SecondaryButton(
                                            text = "↻",
                                            onClick = onRefreshTvApps,
                                            accentColor = LoeweIceBlue,
                                        )
                                    }
                                },
                            ) {
                                if (uiState.isLoadingTvApps) {
                                    LoeweBuddyLoadingBar(compact = true)
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    visibleApps.chunked(2).forEach { rowApps ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowApps.forEach { app ->
                                                TvAppGridCard(
                                                    app = app,
                                                    enabled = enabled || app.dialInstalled,
                                                    runningLabel = strings.ui.tvAppsRunningBadge,
                                                    onClick = { selectedTvAppForDialog = app },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            if (rowApps.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                    if (customWebApps.isNotEmpty()) {
                                        HorizontalDivider(color = LoeweHairline)
                                        customWebApps.forEach { webApp ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(LoeweGraphite, RoundedCornerShape(0.dp))
                                                    .border(1.dp, LoeweHairline, RoundedCornerShape(0.dp))
                                                    .clickable(enabled = enabled) { onLaunchCustomWebApp(webApp) }
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = webApp.name,
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = LoewePlatinum,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = webApp.url,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = LoeweSilver,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Sl420SecondaryButton(
                                                    text = "✕",
                                                    onClick = { onRemoveCustomWebApp(webApp.id) },
                                                    accentColor = LoeweRed,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "assist_volume_and_extras_land") {
                        val status = uiState.currentStatus
                        val currentVol = status?.volume ?: uiState.volumes?.masterVolume ?: 25
                        var sliderVol by remember { mutableFloatStateOf(currentVol.toFloat()) }
                        LaunchedEffect(currentVol) { sliderVol = currentVol.toFloat() }
                        Sl420Tile(
                            title = "${strings.assistVolumeLabel} & ${strings.assistKeyboardTitle}",
                            subtitle = status?.serviceName?.takeIf { it.isNotBlank() } ?: strings.assistSubtitleLive,
                            trailing = {
                                val isVolMuted = (status?.isMuted ?: uiState.volumes?.isMuted) == true
                                Sl420Badge(
                                    text = if (isVolMuted) "MUTE" else "${sliderVol.roundToInt()}%",
                                    accent = if (isVolMuted) LoeweAmber else LoeweIceBlue,
                                )
                            },
                        ) {
                            Sl420Slider(
                                value = sliderVol,
                                valueRange = 0f..100f,
                                enabled = enabled,
                                onValueChange = { sliderVol = it },
                                onValueChangeFinished = { onSetVolume(sliderVol.roundToInt()) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            val tfColors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = LoeweIceBlue,
                                unfocusedBorderColor = LoeweHairline,
                                focusedTextColor = LoewePlatinum,
                                unfocusedTextColor = LoewePlatinum,
                                focusedContainerColor = LoeweGraphite,
                                unfocusedContainerColor = LoeweGraphite,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = keyboardInput,
                                    onValueChange = { keyboardInput = it },
                                    placeholder = { Text(strings.assistKeyboardHint, color = LoeweMuted) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(0.dp),
                                    colors = tfColors,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(
                                        onSend = {
                                            if (enabled && keyboardInput.isNotBlank()) {
                                                onSendKeyboardText(keyboardInput)
                                                keyboardInput = ""
                                            }
                                        },
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                                Sl420PrimaryButton(
                                    text = strings.assistKeyboardSend,
                                    enabled = enabled && keyboardInput.isNotBlank(),
                                    onClick = {
                                        onSendKeyboardText(keyboardInput)
                                        keyboardInput = ""
                                    },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!enabled) {
                    item(key = "assist_not_paired") { RenderAssistPairingOrMb180() }
                }

                if (uiState.showWakeOnLanHint) {
                    item(key = "assist_wol") {
                        Sl420WakeOnLanBanner(
                            macAddress = uiState.deviceData?.macAddress?.ifBlank { uiState.settings.effectiveMacAddress }
                                ?: uiState.settings.effectiveMacAddress,
                            onSendWakeOnLan = onSendWakeOnLan,
                        )
                    }
                }

                item(key = "loewe_reference_assist_shell") {
                    movableRemoteShell(uiState, enabled)
                }

                // =====================================================================
                // v1.6.0 1.-EBENE-KOMFORTLEISTE: AUDIO-ONLY / TV-SLEEP-TIMER / STREAMING-MODUS
                // =====================================================================
                item(key = "assist_quick_comfort_bar") {
                    val lastSleepMins = uiState.sleepTimerTotalMinutes.takeIf { it > 0 }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "KOMFORT & SPRACHE",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.0.sp),
                                color = LoeweSilver,
                            )
                            Sl420InfoIconButton(
                                helpTitle = "Komfortleiste & Sprachsteuerung (Gemini)",
                                helpBody = "• Bild aus: Schaltet das TV-Display bei laufendem Ton automatisch modusabhängig ab (TV: 11× 33 · DR+: 9× 33 · DLNA & Radio: 7× 33 nach langem 63-Reset; anpassbar unter Setup → Komfort → Bild aus / Audio-Only).\n\n" +
                                    "• Sleep-Timer: Öffnet das TV-Timer-Menü oder setzt direkt 15–120 Min (bzw. löscht den aktiven Timer am TV).\n\n" +
                                    "• Sprache & System-Gemini: Tippe auf „Sprache“ oder nutze Android-Shortcuts / Gemini AppFunctions:\n" +
                                    "  – „Fernseher einschalten / ausschalten“\n" +
                                    "  – „Lautstärke 25“ · „Lauter“ · „Ton aus“\n" +
                                    "  – „Schalte auf ZDF“ · „Sender 1“\n" +
                                    "  – „Bild aus“ · „Radio“ · „Sleep Timer 30 Minuten“ · „Sleep Timer aus“\n" +
                                    "  – „YouTube Loewe Reference“ (wechselt ohne App-Neustart!)\n" +
                                    "  – „DR+ Suche Tatort“ · „DLNA Suche Musik“",
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Sl420SecondaryButton(
                                text = "Bild aus",
                                enabled = enabled,
                                accentColor = LoeweEmerald,
                                leadingIcon = {
                                    de.loewe.remote.ui.components.LoeweScreenOffIcon(
                                        color = if (enabled) LoeweEmerald else LoeweSilver,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                onClick = onTriggerAudioOnly,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                            Sl420SecondaryButton(
                                text = if (lastSleepMins != null) "Sleep ${lastSleepMins}m" else "Sleep",
                                enabled = enabled,
                                accentColor = if (showSleepTimerPresets) LoeweAmber else LoeweIceBlue,
                                leadingIcon = {
                                    de.loewe.remote.ui.components.LoeweSleepMoonIcon(
                                        color = if (showSleepTimerPresets) LoeweAmber else LoeweIceBlue,
                                        modifier = Modifier.size(15.dp),
                                    )
                                },
                                onClick = {
                                    showSleepTimerPresets = !showSleepTimerPresets
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                            Sl420SecondaryButton(
                                text = "Sprache",
                                enabled = enabled || uiState.showWakeOnLanHint,
                                accentColor = LoewePlatinum,
                                leadingIcon = {
                                    de.loewe.remote.ui.components.LoeweMicIcon(
                                        color = LoewePlatinum,
                                        modifier = Modifier.size(15.dp),
                                    )
                                },
                                onClick = launchVoiceRecognition,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        if (showSleepTimerPresets) {
                            Sl420PrimaryButton(
                                text = "TV-Timer-Menü öffnen",
                                enabled = enabled,
                                leadingIcon = {
                                    de.loewe.remote.ui.components.LoeweClockIcon(
                                        color = LoewePlatinum,
                                        modifier = Modifier.size(15.dp),
                                    )
                                },
                                onClick = {
                                    onOpenTvTimerMenu()
                                    showSleepTimerPresets = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "TV-Sleep-Timer direkt setzen (BACK → Timer → Rechts → OK → 2× BACK):",
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweSilver,
                            )
                            de.loewe.remote.ui.components.Sl420HorizontalScrollableRow {
                                listOf(15, 30, 45, 60, 90, 120).forEach { mins ->
                                    de.loewe.remote.ui.components.Sl420RibbonChip(
                                        label = "$mins min",
                                        selected = uiState.sleepTimerTotalMinutes == mins,
                                        onClick = {
                                            onStartSleepTimer(mins)
                                            showSleepTimerPresets = false
                                        },
                                    )
                                }
                            }
                            Sl420SecondaryButton(
                                text = "TV-Sleep-Timer löschen (Aus)",
                                enabled = enabled,
                                accentColor = LoeweRed,
                                onClick = {
                                    onCancelSleepTimer()
                                    showSleepTimerPresets = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (uiState.showWakeOnLanHint || uiState.headlessStreamingPending) {
                            Sl420PrimaryButton(
                                text = if (uiState.headlessStreamingPending) {
                                    "Streaming-Modus weckt TV (Panel aus)…"
                                } else {
                                    "Streaming-Modus (Panel aus → Handy)"
                                },
                                enabled = !uiState.headlessStreamingPending,
                                leadingIcon = {
                                    de.loewe.remote.ui.components.LoeweDlnaStreamIcon(
                                        color = LoewePlatinum,
                                        modifier = Modifier.size(width = 18.dp, height = 14.dp),
                                    )
                                },
                                onClick = onWakeToHeadlessStreaming,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                // =====================================================================
                // TV-APPS & EIGENE WEB-APPS UNTER DER ASSIST-FERNBEDIENUNG
                // Ausblendbar im Setup-Menü (komplett oder pro App)
                // =====================================================================
                if (!uiState.settings.hideTvAppsSection && (visibleApps.isNotEmpty() || customWebApps.isNotEmpty())) {
            item(key = "assist_tv_apps") {
                Sl420Tile(
                    title = strings.ui.tvAppsSectionTitle,
                    infoHelp = strings.ui.helpTvAppsTitle to strings.ui.helpTvAppsBody,
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Sl420SecondaryButton(
                                text = "+ Web",
                                enabled = enabled,
                                onClick = { showAddWebAppDialog = true },
                                accentColor = LoeweIceBlue,
                            )
                            Sl420SecondaryButton(
                                text = "↻",
                                onClick = onRefreshTvApps,
                                accentColor = LoeweIceBlue,
                            )
                        }
                    },
                ) {
                    if (uiState.isLoadingTvApps) {
                        LoeweBuddyLoadingBar(compact = true)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        visibleApps.chunked(2).forEach { rowApps ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowApps.forEach { app ->
                                    TvAppGridCard(
                                        app = app,
                                        enabled = enabled || app.dialInstalled,
                                        runningLabel = strings.ui.tvAppsRunningBadge,
                                        onClick = {
                                            if (app.supportsSearchOrVideo || (app.dialInstalled && app.dialRunning)) {
                                                onClearYouTubeSearch()
                                                selectedTvAppForDialog = app
                                            } else {
                                                onLaunchTvApp(app, "")
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowApps.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        if (customWebApps.isNotEmpty()) {
                            HorizontalDivider(color = LoeweHairline)
                            Text(
                                text = "EIGENE WEB-APPS",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                color = LoeweSilver,
                            )
                            customWebApps.forEach { webApp ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(LoeweGraphite, RoundedCornerShape(0.dp))
                                        .border(1.dp, LoeweHairline, RoundedCornerShape(0.dp))
                                        .clickable(enabled = enabled) { onLaunchCustomWebApp(webApp) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = webApp.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = if (enabled) LoewePlatinum else LoeweMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = webApp.url,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LoeweSilver,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Sl420SecondaryButton(
                                        text = "✕",
                                        onClick = { onRemoveCustomWebApp(webApp.id) },
                                        accentColor = LoeweRed,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // =====================================================================
        // KOMPAKTER DIREKT-LAUTSTÄRKEREGLER + AUFKLAPPBARER STATUS & TASTATUR
        // =====================================================================
        item(key = "assist_volume_and_extras") {
            val status = uiState.currentStatus
            val currentVol = status?.volume ?: uiState.volumes?.masterVolume ?: 25
            var sliderVol by remember { mutableFloatStateOf(currentVol.toFloat()) }
            LaunchedEffect(currentVol) {
                sliderVol = currentVol.toFloat()
            }

            Sl420Tile(
                title = "${strings.assistVolumeLabel} & ${strings.assistStatusToggle}",
                subtitle = status?.serviceName?.takeIf { it.isNotBlank() }?.let { svc ->
                    buildString {
                        append(svc)
                        status.currentEventTitle?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                    }
                } ?: strings.assistSubtitleLive,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val isVolMuted = (status?.isMuted ?: uiState.volumes?.isMuted) == true
                        Sl420Badge(
                            text = if (isVolMuted) "MUTE" else "${sliderVol.roundToInt()}%",
                            accent = if (isVolMuted) LoeweAmber else LoeweIceBlue,
                        )
                        Text(
                            text = if (showExtras) "▲" else "▼",
                            style = MaterialTheme.typography.labelMedium,
                            color = LoeweSilver,
                            modifier = Modifier
                                .clickable { showExtras = !showExtras }
                                .padding(4.dp),
                        )
                    }
                },
            ) {
                Sl420Slider(
                    value = sliderVol,
                    valueRange = 0f..100f,
                    enabled = enabled,
                    onValueChange = { sliderVol = it },
                    onValueChangeFinished = { onSetVolume(sliderVol.roundToInt()) },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (showExtras) {
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = LoeweGraphite)
                    Spacer(modifier = Modifier.height(10.dp))

                    Sl420KeyValueRow(
                        "Sender",
                        status?.serviceName?.ifBlank { null } ?: "—",
                    )
                    val evTitle = status?.currentEventTitle.orEmpty()
                    if (evTitle.isNotBlank()) {
                        Sl420KeyValueRow("Sendung", evTitle)
                    }
                    Sl420KeyValueRow(
                        strings.statusPopupDrRecording,
                        if (uiState.isDrPlusRecordingActive) strings.statusPopupActive else strings.statusPopupInactive,
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Sl420CheckboxRow(
                        label = strings.assistLivePollLabel,
                        checked = uiState.isPollingActive,
                        onCheckedChange = onTogglePolling,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Sl420SecondaryButton(
                        text = strings.refresh,
                        enabled = enabled,
                        onClick = {
                            onRefreshStatus()
                            onRefreshVolumes()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = LoeweGraphite)
                    Spacer(modifier = Modifier.height(10.dp))

                    LaunchedEffect(enabled) {
                        if (enabled && uiState.isFullCharacterKeyboardSupported == null) {
                            onProbeKeyboardFeature()
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = strings.assistKeyboardTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = LoewePlatinum,
                            )
                            val kbSupport = uiState.isFullCharacterKeyboardSupported
                            if (kbSupport != null) {
                                Sl420Badge(
                                    text = if (kbSupport) "UNICODE" else "ASCII",
                                    accent = if (kbSupport) LoeweEmerald else LoeweAmber,
                                )
                            }
                        }
                        Sl420InfoIconButton(
                            helpTitle = strings.helpKeyboardTitle,
                            helpBody = strings.helpKeyboardBody,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val tfColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LoeweIceBlue,
                        unfocusedBorderColor = LoeweHairline,
                        focusedTextColor = LoewePlatinum,
                        unfocusedTextColor = LoewePlatinum,
                        focusedContainerColor = LoeweGraphite,
                        unfocusedContainerColor = LoeweGraphite,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = keyboardInput,
                            onValueChange = { keyboardInput = it },
                            placeholder = { Text(strings.assistKeyboardHint, color = LoeweMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(0.dp),
                            colors = tfColors,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (enabled && keyboardInput.isNotBlank()) {
                                        onSendKeyboardText(keyboardInput)
                                        keyboardInput = ""
                                    }
                                },
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Sl420PrimaryButton(
                            text = strings.assistKeyboardSend,
                            enabled = enabled && keyboardInput.isNotBlank(),
                            onClick = {
                                onSendKeyboardText(keyboardInput)
                                keyboardInput = ""
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Sl420SecondaryButton(
                            text = "⌫",
                            enabled = enabled,
                            onClick = { onSendKeyboardSpecialKey(LoeweKeyboardScancodes.BACKSPACE) },
                            modifier = Modifier.weight(1f),
                        )
                        Sl420SecondaryButton(
                            text = "⇥ Tab",
                            enabled = enabled,
                            onClick = { onSendKeyboardSpecialKey(LoeweKeyboardScancodes.TAB) },
                            modifier = Modifier.weight(1f),
                        )
                        Sl420SecondaryButton(
                            text = "⎋ Esc",
                            enabled = enabled,
                            onClick = { onSendKeyboardSpecialKey(LoeweKeyboardScancodes.ESCAPE) },
                            modifier = Modifier.weight(1f),
                        )
                        Sl420SecondaryButton(
                            text = "↵ Enter",
                            enabled = enabled,
                            accentColor = LoeweIceBlue,
                            onClick = { onSendKeyboardSpecialKey(LoeweKeyboardScancodes.ENTER) },
                            modifier = Modifier.weight(1.2f),
                        )
                    }

                    if (!hideDiagnostics && !uiState.lastKeyInjectionMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.lastKeyInjectionMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweSilver,
                        )
                    }
                }
            }
        }
            }
        }
    }
}

// =============================================================================
// BAUSTEINE 1:1 NACH REFERENZFOTO DER GRAUEN LOEWE ASSIST
// =============================================================================

@Composable
private fun AssistRoundIconKey(
    enabled: Boolean,
    diameter: Dp,
    topColor: Color,
    bottomColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val alpha = if (enabled) 1f else 0.5f
    Box(
        modifier = Modifier
            .size(diameter)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(topColor.copy(alpha = alpha), bottomColor.copy(alpha = alpha))))
            .border(1.dp, borderColor.copy(alpha = 0.75f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        icon(AssistKeyLabel.copy(alpha = alpha))
    }
}

/**
 * Originalgetreues IEC-5009 Standby/Power-Symbol (offener Kreisbogen + vertikale Linie oben).
 */
@Composable
private fun AssistPowerSymbol(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(16.dp)) {
        val strokePx = 1.7.dp.toPx()
        val inset = strokePx
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        drawArc(
            color = color,
            startAngle = -54f,
            sweepAngle = 288f,
            useCenter = false,
            topLeft = Offset(inset, inset + size.height * 0.04f),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.5f, size.height * 0.08f),
            end = Offset(size.width * 0.5f, size.height * 0.48f),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Originalgetreues Loewe-Assist Quellen-/AV-Symbol: TV-Rahmen mit nach innen weisendem Pfeil.
 */
@Composable
private fun AssistSourceAvSymbol(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(width = 18.dp, height = 13.dp)) {
        val w = size.width
        val h = size.height
        val strokePx = 1.4.dp.toPx()
        // Bildschirm-Rechteck (leicht nach rechts versetzt, links offen für den Pfeil)
        val rectLeft = w * 0.28f
        val rectRight = w * 0.94f
        val rectTop = h * 0.12f
        val rectBottom = h * 0.88f
        drawRoundRect(
            color = color,
            topLeft = Offset(rectLeft, rectTop),
            size = Size(rectRight - rectLeft, rectBottom - rectTop),
            cornerRadius = CornerRadius(1.8.dp.toPx(), 1.8.dp.toPx()),
            style = Stroke(width = strokePx),
        )
        // Pfeil von links in den Rahmen hinein
        val midY = h * 0.5f
        drawLine(
            color = color,
            start = Offset(w * 0.04f, midY),
            end = Offset(w * 0.68f, midY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
        val arrowHead = Path().apply {
            moveTo(w * 0.50f, h * 0.28f)
            lineTo(w * 0.70f, midY)
            lineTo(w * 0.50f, h * 0.72f)
        }
        drawPath(
            path = arrowHead,
            color = color,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun AssistTopModeKey(
    label: String,
    ledColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    val alpha = if (enabled) 1f else 0.5f
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(10.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ledColor),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(AssistBlackKeyTop.copy(alpha = alpha), AssistBlackKeyBottom.copy(alpha = alpha))))
                .border(0.8.dp, AssistBlackKeyBorder, shape)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                ),
                color = AssistKeyLabel.copy(alpha = alpha),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AssistLabeledPillKey(
    topCaption: String,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    longPressThresholdMs: Long = 1_000L,
) {
    val shape = RoundedCornerShape(13.dp)
    val alpha = if (enabled) 1f else 0.5f
    var isHolding by remember { mutableStateOf(false) }

    val interactionModifier = if (onLongPress != null) {
        Modifier.pointerInput(enabled, onClick, onLongPress, longPressThresholdMs) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                isHolding = true
                try {
                    val outcome: Boolean? = withTimeoutOrNull(longPressThresholdMs) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: return@withTimeoutOrNull false
                            if (change.isConsumed) return@withTimeoutOrNull false
                            if (!change.pressed) {
                                change.consume()
                                return@withTimeoutOrNull true
                            }
                        }
                        @Suppress("UNREACHABLE_CODE")
                        false
                    }
                    when (outcome) {
                        true -> onClick() // Kurzes Tippen (< 1 Sek.) → z. B. Seitenmenü
                        null -> {
                            // Langer Druck (>= 1 Sek.) → z. B. Hauptmenü (press → repeat → delayed → release)
                            onLongPress()
                            // Auf Loslassen warten, ohne ein zweites Event auszulösen
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) break
                                change.consume()
                            }
                        }
                        false -> Unit // Durch Scrollen / Geste abgebrochen
                    }
                } finally {
                    isHolding = false
                }
            }
        }
    } else {
        Modifier.clickable(enabled = enabled, onClick = onClick)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = topCaption.ifBlank { " " },
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.3.sp,
            ),
            color = AssistSubLabel.copy(alpha = if (topCaption.isBlank()) 0f else 0.9f),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .shadow(2.dp, shape)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(AssistBlackKeyTop.copy(alpha = alpha), AssistBlackKeyBottom.copy(alpha = alpha))))
                .border(
                    width = if (isHolding) 1.3.dp else 0.8.dp,
                    color = if (isHolding) LoeweIceBlue else AssistBlackKeyBorder,
                    shape = shape,
                )
                .then(interactionModifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                ),
                color = if (isHolding) Color.White else AssistKeyLabel.copy(alpha = alpha),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AssistLabeledIconPillKey(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    topCaption: String = "",
    icon: @Composable (Color) -> Unit,
) {
    val shape = RoundedCornerShape(13.dp)
    val alpha = if (enabled) 1f else 0.5f
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = topCaption.ifBlank { " " },
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.3.sp,
            ),
            color = AssistSubLabel.copy(alpha = if (topCaption.isBlank()) 0f else 0.9f),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .shadow(2.dp, shape)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(AssistBlackKeyTop.copy(alpha = alpha), AssistBlackKeyBottom.copy(alpha = alpha))))
                .border(0.8.dp, AssistBlackKeyBorder, shape)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            icon(AssistKeyLabel.copy(alpha = alpha))
        }
    }
}

@Composable
private fun AssistRoundDigitKey(
    digit: String,
    letters: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val alpha = if (enabled) 1f else 0.5f
    Box(
        modifier = Modifier
            .size(48.dp)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(AssistBlackKeyTop.copy(alpha = alpha), AssistBlackKeyBottom.copy(alpha = alpha))))
            .border(1.dp, AssistBlackKeyBorder, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = digit,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 16.sp,
                ),
                color = AssistKeyLabel.copy(alpha = alpha),
            )
            if (letters.isNotBlank()) {
                Text(
                    text = letters,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        lineHeight = 9.sp,
                        letterSpacing = 0.3.sp,
                    ),
                    color = AssistSubLabel.copy(alpha = alpha * 0.85f),
                )
            }
        }
    }
}

/**
 * Das charakteristische Quadrat der grauen Loewe Assist aus dem Referenzfoto:
 * - Äußeres dunkelgraues Quadrat mit +V / −V links und P+ / P− rechts
 * - Mittig eingelassener runder schwarzer Graben mit 4-Wege-Ring (▲ ▼ ◄ ►) und zentralem OK.
 */
@Composable
private fun AssistSquareRockerAndRingCluster(
    enabled: Boolean,
    onVolUp: () -> Unit,
    onVolDown: () -> Unit,
    onChUp: () -> Unit,
    onChDown: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onOk: () -> Unit,
) {
    val alpha = if (enabled) 1f else 0.52f
    val islandShape = RoundedCornerShape(14.dp)

    Box(
        modifier = Modifier
            .size(236.dp)
            .shadow(6.dp, islandShape)
            .clip(islandShape)
            .background(Brush.verticalGradient(listOf(AssistNavIslandTop.copy(alpha = alpha), AssistNavIslandBottom.copy(alpha = alpha))))
            .border(1.5.dp, Color(0xFF26292E), islandShape),
        contentAlignment = Alignment.Center,
    ) {
        // 4 äußere Quadranten: +V (OL), P+ (OR), −V (UL), P− (UR)
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(enabled = enabled, onClick = onVolUp)
                        .padding(start = 14.dp, top = 12.dp),
                    contentAlignment = Alignment.TopStart,
                ) {
                    Text(
                        text = "+ V",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = AssistKeyLabel.copy(alpha = alpha),
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(44.dp)
                        .background(Color(0xFF23262A)),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(enabled = enabled, onClick = onChUp)
                        .padding(end = 14.dp, top = 12.dp),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Text(
                        text = "P +",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = AssistKeyLabel.copy(alpha = alpha),
                    )
                }
            }
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(enabled = enabled, onClick = onVolDown)
                        .padding(start = 14.dp, bottom = 12.dp),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Text(
                        text = "− V",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = AssistKeyLabel.copy(alpha = alpha),
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(44.dp)
                        .align(Alignment.Bottom)
                        .background(Color(0xFF23262A)),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(enabled = enabled, onClick = onChDown)
                        .padding(end = 14.dp, bottom = 12.dp),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    Text(
                        text = "P −",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = AssistKeyLabel.copy(alpha = alpha),
                    )
                }
            }
        }

        // Zentraler runder Steuerkreuz-Ring im schwarzen Graben (exakt wie auf dem Foto)
        Box(
            modifier = Modifier
                .size(154.dp)
                .clip(CircleShape)
                .background(AssistNavRingGroove)
                .padding(3.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(AssistNavRingSurfaceTop.copy(alpha = alpha), AssistNavRingSurfaceBottom.copy(alpha = alpha)),
                    ),
                )
                .border(1.dp, Color(0xFF6B7078), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Oben
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(74.dp)
                    .height(44.dp)
                    .clickable(enabled = enabled, onClick = onUp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "▴",
                    style = MaterialTheme.typography.labelMedium,
                    color = AssistSubLabel.copy(alpha = alpha * 0.85f),
                )
            }
            // Unten
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(74.dp)
                    .height(44.dp)
                    .clickable(enabled = enabled, onClick = onDown),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "▾",
                    style = MaterialTheme.typography.labelMedium,
                    color = AssistSubLabel.copy(alpha = alpha * 0.85f),
                )
            }
            // Links
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(44.dp)
                    .height(74.dp)
                    .clickable(enabled = enabled, onClick = onLeft),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "◂",
                    style = MaterialTheme.typography.labelMedium,
                    color = AssistSubLabel.copy(alpha = alpha * 0.85f),
                )
            }
            // Rechts
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(44.dp)
                    .height(74.dp)
                    .clickable(enabled = enabled, onClick = onRight),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "▸",
                    style = MaterialTheme.typography.labelMedium,
                    color = AssistSubLabel.copy(alpha = alpha * 0.85f),
                )
            }

            // Zentrale OK-Taste mit tiefem schwarzen Ring-Trenner
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(AssistNavRingGroove)
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF5D626A).copy(alpha = alpha), Color(0xFF474C53).copy(alpha = alpha)),
                        ),
                    )
                    .border(0.8.dp, Color(0xFF727880), CircleShape)
                    .clickable(enabled = enabled, onClick = onOk),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "OK",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = AssistKeyLabel.copy(alpha = alpha),
                )
            }
        }
    }
}

@Composable
private fun AssistPhotoColorKey(
    swatch: Color,
    bottomCaption: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    val alpha = if (enabled) 1f else 0.5f
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .shadow(2.dp, shape)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(AssistBlackKeyTop.copy(alpha = alpha), AssistBlackKeyBottom.copy(alpha = alpha))))
                .border(0.8.dp, AssistBlackKeyBorder, shape)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(16.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(swatch.copy(alpha = alpha)),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = bottomCaption.ifBlank { " " },
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.3.sp,
            ),
            color = AssistSubLabel.copy(alpha = if (bottomCaption.isBlank()) 0f else 0.9f),
            maxLines = 1,
        )
    }
}

@Composable
private fun AssistPhotoTransportKey(
    symbol: String,
    topColor: Color,
    bottomColor: Color,
    borderColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    symbolColor: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val alpha = if (enabled) 1f else 0.5f
    Box(
        modifier = modifier
            .height(30.dp)
            .shadow(2.dp, shape)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topColor.copy(alpha = alpha), bottomColor.copy(alpha = alpha))))
            .border(0.9.dp, borderColor.copy(alpha = 0.8f), shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = symbolColor.copy(alpha = alpha),
            maxLines = 1,
        )
    }
}

@Composable
private fun TvAppGridCard(
    app: LoeweTvApp,
    enabled: Boolean,
    runningLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sharp = RoundedCornerShape(0.dp)
    val accent = Color(app.accentHex)
    Column(
        modifier = modifier
            .background(LoeweGraphite, sharp)
            .border(1.dp, if (app.dialRunning) LoeweEmerald else LoeweHairline, sharp)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvAppLogoIcon(
                app = app,
                size = 32.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = app.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (enabled) LoewePlatinum else LoeweMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (app.dialRunning) {
                    Sl420Badge(text = runningLabel, accent = LoeweEmerald)
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (app.dialRunning) 3.dp else 2.dp)
                .background(if (enabled) accent else LoeweHairline),
        )
    }
}

@Composable
private fun TvAppLaunchAndSearchDialog(
    app: LoeweTvApp,
    enabled: Boolean,
    youtubeResults: List<YouTubeSearchItem>,
    recentYouTubePlaybacks: List<de.loewe.remote.data.persistence.RecentYouTubePlayback> = emptyList(),
    canLoadMoreYouTube: Boolean = false,
    isSearchingYouTube: Boolean,
    isLaunchingTvApp: Boolean,
    activeYouTubeVideoId: String?,
    actionStatus: String?,
    onLaunchDirect: () -> Unit,
    onLaunchWithQueryOrUrl: (String) -> Unit,
    onSearchYouTube: (String) -> Unit,
    onLoadMoreYouTube: () -> Unit = {},
    onPlayYouTubeVideo: (YouTubeSearchItem) -> Unit,
    onPlayYouTubeAtPosition: (YouTubeSearchItem, Int) -> Unit = { v, _ -> onPlayYouTubeVideo(v) },
    onQueueYouTubeVideo: (YouTubeSearchItem) -> Unit,
    showAssistMediaOledButton: Boolean = false,
    onShowYouTubeInOled: (YouTubeSearchItem) -> Unit = {},
    onStopDialApp: () -> Unit,
    onSendRcKey: (Int) -> Unit = {},
    onSendBrowserKey: (Int) -> Unit = {},
    onTypeTextInBrowser: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val shareYouTubeLink: (String, String, Int) -> Unit = { videoId, title, startSec ->
        val shareUrl = LoeweTvAppsClient.buildYouTubeShareUrl(videoId, startSec)
        val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, title)
            putExtra(android.content.Intent.EXTRA_TEXT, "$title\n$shareUrl")
        }
        runCatching {
            context.startActivity(android.content.Intent.createChooser(shareIntent, "YouTube-Link teilen"))
        }
    }
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    var queryInput by rememberSaveable(app.id) { mutableStateOf("") }
    var searchTriggered by rememberSaveable(app.id) { mutableStateOf(false) }
    val detectedYtId = remember(queryInput, app.id) {
        if (app.isYouTube) LoeweTvAppsClient.extractYouTubeVideoId(queryInput) else null
    }
    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LoeweIceBlue,
        unfocusedBorderColor = LoeweHairline,
        focusedTextColor = LoewePlatinum,
        unfocusedTextColor = LoewePlatinum,
        focusedContainerColor = LoeweGraphite,
        unfocusedContainerColor = LoeweGraphite,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = sharp,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvAppLogoIcon(app = app, size = 28.dp)
                Text(
                    text = app.name.uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (app.dialRunning) {
                    Sl420Badge(
                        text = strings.ui.tvAppsRunningBadge,
                        accent = LoeweEmerald,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isLaunchingTvApp) {
                    LoeweBuddyLoadingBar(compact = true)
                }
                if (!actionStatus.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LoeweGraphite, sharp)
                            .border(1.dp, LoeweIceBlue.copy(alpha = 0.6f), sharp)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = actionStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweIceBlue,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sl420PrimaryButton(
                        text = if (app.isBrowser) "TV-Browser (mit Cursor)" else strings.ui.tvAppsLaunchDirect,
                        enabled = enabled && !isLaunchingTvApp,
                        onClick = onLaunchDirect,
                        modifier = Modifier.weight(1f),
                    )
                    if (app.dialInstalled && app.dialAllowStop && app.dialRunning) {
                        Sl420RecordButton(
                            text = "■ Stop",
                            enabled = enabled && !isLaunchingTvApp,
                            onClick = onStopDialApp,
                            modifier = Modifier.weight(0.65f),
                        )
                    }
                }

                if (app.supportsSearchOrVideo) {
                    HorizontalDivider(color = LoeweHairline)
                    val placeholder = when {
                        app.isYouTube -> strings.ui.tvAppsSearchPlaceholderYoutube
                        else -> strings.ui.tvAppsSearchPlaceholderGeneric
                    }
                    OutlinedTextField(
                        value = queryInput,
                        onValueChange = { queryInput = it },
                        placeholder = { Text(placeholder, color = LoeweMuted) },
                        singleLine = true,
                        shape = sharp,
                        colors = tfColors,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (app.isYouTube && detectedYtId == null && queryInput.isNotBlank()) {
                                    searchTriggered = true
                                    onSearchYouTube(queryInput)
                                } else if (queryInput.isNotBlank()) {
                                    onLaunchWithQueryOrUrl(queryInput)
                                }
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (app.isYouTube) {
                        if (detectedYtId != null) {
                            Sl420PrimaryButton(
                                text = strings.ui.tvAppsPlayVideoDirectButton,
                                enabled = enabled && !isLaunchingTvApp,
                                onClick = { onLaunchWithQueryOrUrl(detectedYtId) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (showAssistMediaOledButton) {
                                Sl420SecondaryButton(
                                    text = "▶ Im Assist-OLED abspielen",
                                    onClick = {
                                        onShowYouTubeInOled(
                                            YouTubeSearchItem(
                                                videoId = detectedYtId,
                                                title = "YouTube ($detectedYtId)",
                                                channelName = "YouTube",
                                            ),
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Sl420PrimaryButton(
                                    text = strings.ui.tvAppsSearchVideosButton,
                                    enabled = queryInput.isNotBlank() && !isSearchingYouTube,
                                    onClick = {
                                        searchTriggered = true
                                        onSearchYouTube(queryInput)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                Sl420SecondaryButton(
                                    text = "▶ Top-Treffer",
                                    enabled = enabled && !isLaunchingTvApp && queryInput.isNotBlank(),
                                    onClick = { onLaunchWithQueryOrUrl(queryInput) },
                                    modifier = Modifier.weight(0.85f),
                                )
                            }
                        }

                        if (!isSearchingYouTube && youtubeResults.isEmpty() && recentYouTubePlaybacks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "ZULETZT AUF YOUTUBE (${recentYouTubePlaybacks.size}/5)",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp),
                                color = LoeweIceBlue,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                recentYouTubePlaybacks.forEach { rec ->
                                    val asItem = YouTubeSearchItem(
                                        videoId = rec.videoId,
                                        title = rec.title,
                                        channelName = rec.channelTitle.ifBlank { "YouTube" },
                                        duration = rec.durationText,
                                        thumbnailUrl = rec.thumbnailUrl,
                                    )
                                    val posLabel = if (rec.positionSeconds > 0) {
                                        val m = rec.positionSeconds / 60
                                        val s = rec.positionSeconds % 60
                                        "ab %02d:%02d".format(m, s)
                                    } else {
                                        rec.durationText.ifBlank { "Start" }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(LoeweGraphite, sharp)
                                            .border(1.dp, LoeweHairline, sharp)
                                            .padding(8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = rec.title,
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                                color = LoewePlatinum,
                                                maxLines = 1,
                                                modifier = Modifier.basicMarquee(
                                                    iterations = Int.MAX_VALUE,
                                                    repeatDelayMillis = 2_400,
                                                    initialDelayMillis = 1_500,
                                                    velocity = 34.dp,
                                                ),
                                            )
                                            Text(
                                                text = listOfNotNull(
                                                    rec.channelTitle.takeIf { it.isNotBlank() },
                                                    posLabel,
                                                ).joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = LoeweSilver,
                                                maxLines = 1,
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .background(LoeweAnthracite, sharp)
                                                    .border(1.dp, LoeweHairline, sharp)
                                                    .clickable {
                                                        shareYouTubeLink(rec.videoId, rec.title, rec.positionSeconds)
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                de.loewe.remote.ui.components.LoeweShareLinkIcon(
                                                    color = LoeweSilver,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                            Sl420PrimaryButton(
                                                text = "TV",
                                                enabled = enabled && !isLaunchingTvApp,
                                                onClick = { onPlayYouTubeAtPosition(asItem, rec.positionSeconds) },
                                            )
                                            if (showAssistMediaOledButton) {
                                                Sl420SecondaryButton(
                                                    text = "OLED",
                                                    onClick = { onShowYouTubeInOled(asItem) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isSearchingYouTube) {
                            LoeweBuddyLoadingBar(compact = true)
                        } else if (youtubeResults.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                youtubeResults.forEach { video ->
                                    val isCurrent = video.videoId == activeYouTubeVideoId
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(LoeweGraphite, sharp)
                                            .border(1.dp, if (isCurrent) LoeweEmerald else LoeweHairline, sharp)
                                            .clickable(enabled = enabled && !isLaunchingTvApp) {
                                                onPlayYouTubeVideo(video)
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(7.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(74.dp)
                                                    .background(LoeweObsidian),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Sl420EpgArtworkImage(
                                                    imageUrl = video.thumbnailUrl,
                                                    title = video.title,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = if (isCurrent) "▶ ${video.title}" else video.title,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                                    color = if (isCurrent) LoeweEmerald else LoewePlatinum,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                val meta = listOfNotNull(
                                                    video.channelName.takeIf { it.isNotBlank() },
                                                    video.duration.takeIf { it.isNotBlank() },
                                                ).joinToString(" · ")
                                                if (meta.isNotBlank()) {
                                                    Text(
                                                        text = meta,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = LoeweSilver,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (showAssistMediaOledButton) {
                                                    Box(
                                                        modifier = Modifier
                                                            .background(LoeweAnthracite, sharp)
                                                            .border(1.dp, LoeweIceBlue, sharp)
                                                            .clickable { onShowYouTubeInOled(video) }
                                                            .padding(horizontal = 6.dp, vertical = 5.dp),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = "OLED",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = LoeweIceBlue,
                                                        )
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .background(LoeweAnthracite, sharp)
                                                        .border(1.dp, LoeweHairline, sharp)
                                                        .clickable {
                                                            shareYouTubeLink(video.videoId, video.title, 0)
                                                        }
                                                        .padding(horizontal = 6.dp, vertical = 5.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    de.loewe.remote.ui.components.LoeweShareLinkIcon(
                                                        color = LoeweSilver,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .background(LoeweAnthracite, sharp)
                                                        .border(1.dp, LoeweHairline, sharp)
                                                        .clickable(enabled = enabled && !isLaunchingTvApp) {
                                                            onQueueYouTubeVideo(video)
                                                        }
                                                        .padding(horizontal = 6.dp, vertical = 5.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = "+Q",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = LoeweIceBlue,
                                                    )
                                                }
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(2.dp)
                                                .background(if (isCurrent) LoeweEmerald else Color(0xFFE53935L)),
                                        )
                                    }
                                }
                                if (canLoadMoreYouTube) {
                                    Sl420SecondaryButton(
                                        text = "Weitere Suchergebnisse laden",
                                        accentColor = LoeweIceBlue,
                                        enabled = !isSearchingYouTube,
                                        onClick = onLoadMoreYouTube,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        } else if (searchTriggered && queryInput.isNotBlank()) {
                            Text(
                                text = strings.ui.tvAppsNoSearchResults,
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweSilver,
                            )
                        }
                    } else {
                        Sl420PrimaryButton(
                            text = strings.ui.tvAppsOpenSearchOnTvButton,
                            enabled = enabled && !isLaunchingTvApp && queryInput.isNotBlank(),
                            onClick = { onLaunchWithQueryOrUrl(queryInput) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (app.isBrowser) {
                    HorizontalDivider(color = LoeweHairline)
                    Text(
                        text = "Cursor-Steuerung",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = LoewePlatinum,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Sl420SecondaryButton(
                            text = "◄",
                            enabled = enabled,
                            onClick = { onSendRcKey(LoeweRCKeys.LEFT) },
                            modifier = Modifier.weight(1f),
                        )
                        Sl420SecondaryButton(
                            text = "▲",
                            enabled = enabled,
                            onClick = { onSendRcKey(LoeweRCKeys.UP) },
                            modifier = Modifier.weight(1f),
                        )
                        Sl420PrimaryButton(
                            text = "OK",
                            enabled = enabled,
                            onClick = { onSendRcKey(LoeweRCKeys.OK) },
                            modifier = Modifier.weight(1.1f),
                        )
                        Sl420SecondaryButton(
                            text = "▼",
                            enabled = enabled,
                            onClick = { onSendRcKey(LoeweRCKeys.DOWN) },
                            modifier = Modifier.weight(1f),
                        )
                        Sl420SecondaryButton(
                            text = "►",
                            enabled = enabled,
                            onClick = { onSendRcKey(LoeweRCKeys.RIGHT) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Sl420SecondaryButton(
                            text = "INFO · Leiste",
                            accentColor = LoeweIceBlue,
                            enabled = enabled,
                            onClick = { onSendRcKey(LoeweRCKeys.INFO) },
                            modifier = Modifier.weight(1.25f),
                        )
                        Sl420SecondaryButton(
                            text = "Enter",
                            enabled = enabled,
                            onClick = { onSendBrowserKey(LoeweKeyboardScancodes.ENTER) },
                            modifier = Modifier.weight(0.9f),
                        )
                        Sl420SecondaryButton(
                            text = "Back",
                            enabled = enabled,
                            onClick = { onSendRcKey(LoeweRCKeys.BACK) },
                            modifier = Modifier.weight(0.85f),
                        )
                    }
                    val urlToType = if (queryInput.isNotBlank()) {
                        LoeweTvAppsClient.buildAppSearchOrUrlUri(app, queryInput)
                    } else {
                        ""
                    }
                    if (urlToType.isNotBlank()) {
                        Sl420PrimaryButton(
                            text = "Adresse in Browser-Zeile senden",
                            enabled = enabled,
                            onClick = { onTypeTextInBrowser(urlToType) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Sl420SecondaryButton(
                text = strings.close,
                onClick = onDismiss,
            )
        },
    )
}

/**
 * Authentisches OLED-Display im Kopf der **Loewe Assist Media** (nach Handbuch Assist Media):
 * Tiefschwarze Glasblende mit feiner Aluminium-Fassung und kontraststarker weiß/hellblauer
 * Anzeige von Betriebsmodus, aktuellem Sender/Programm, Lautstärke, Aufnahme-Indikator und Signal.
 * Antippen wechselt den OLED-Anzeigemodus und aktualisiert den Live-Status.
 */
@Composable
private fun AssistMediaOledDisplay(
    uiState: LoeweRemoteUiState,
    onTapOled: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val oledShape = RoundedCornerShape(6.dp)
    val status = uiState.currentStatus
    val opMode = uiState.operatingMode
    val oledContent = uiState.settings.assistOledContent
    val vol = status?.volume ?: uiState.volumes?.masterVolume
    val muted = status?.isMuted == true
    val isRec = uiState.isDrPlusRecordingActive

    val modeText = when (opMode) {
        TvOperatingMode.DR_RECORDING -> "● REC"
        TvOperatingMode.DR_TIMESHIFT -> "TIMESHIFT"
        TvOperatingMode.DR_PLAYBACK -> "▶ DR+"
        TvOperatingMode.DLNA_PLAYBACK -> "▶ DLNA"
        TvOperatingMode.RADIO -> "RADIO"
        TvOperatingMode.TV_LIVE -> uiState.activeAssistMode.label
        TvOperatingMode.DLNA_READY -> "DLNA"
        TvOperatingMode.STANDBY -> "STANDBY"
        TvOperatingMode.WAKING -> "WOL…"
        TvOperatingMode.UNREACHABLE -> "OFFLINE"
        TvOperatingMode.UNKNOWN -> uiState.activeAssistMode.label
    }
    val modeColor = when (opMode) {
        TvOperatingMode.DR_RECORDING, TvOperatingMode.UNREACHABLE -> LoeweRed
        TvOperatingMode.STANDBY -> LoeweAmber
        TvOperatingMode.RADIO -> LoeweEmerald
        else -> LoeweIceBlue
    }
    val pipLabel = uiState.activePipDisplayName
    val livePlaybackTitle = uiState.currentPlaybackDisplayTitle
    val primaryLine = when (oledContent) {
        AssistOledContent.TV_STATUS -> livePlaybackTitle
            ?: uiState.effectiveDeviceInfo.modelName
        AssistOledContent.NOW_PLAYING_EPG -> when (opMode) {
            TvOperatingMode.DLNA_PLAYBACK -> livePlaybackTitle ?: "DLNA-Wiedergabe"
            else -> status?.currentEventTitle?.takeIf { it.isNotBlank() }
                ?: livePlaybackTitle
                ?: uiState.effectiveDeviceInfo.modelName
        }
        AssistOledContent.VOLUME_AND_SIGNAL -> if (muted) {
            "TON AUS (MUTE)"
        } else {
            "LAUTSTÄRKE ${vol ?: "—"}%"
        }
        AssistOledContent.COMPACT_ALL -> listOfNotNull(
            livePlaybackTitle,
            pipLabel?.let { "PIP $it" },
            vol?.let { if (muted) "MUTE" else "VOL $it" },
        ).joinToString(" · ").ifBlank { uiState.effectiveDeviceInfo.modelName }
    }
    val secondaryLine = when (oledContent) {
        AssistOledContent.TV_STATUS -> listOfNotNull(
            if (opMode == TvOperatingMode.DLNA_PLAYBACK) "DLNA-Wiedergabe" else status?.currentEventTitle?.takeIf { it.isNotBlank() },
            pipLabel?.let { "PIP: $it" },
        ).joinToString(" · ").ifBlank {
            uiState.effectiveDeviceInfo.chassis.takeIf { it.isNotBlank() }?.let { "Chassis $it" }
                ?: uiState.effectiveDeviceInfo.ip
        }
        AssistOledContent.NOW_PLAYING_EPG -> listOfNotNull(
            livePlaybackTitle,
            pipLabel?.let { "PIP: $it" },
        ).joinToString(" · ").ifBlank { modeText }
        AssistOledContent.VOLUME_AND_SIGNAL -> uiState.connectionQuality.latencyMs?.let { "LAN ${it} ms" }
            ?: uiState.effectiveDeviceInfo.ip
        AssistOledContent.COMPACT_ALL -> status?.currentEventTitle?.takeIf { it.isNotBlank() }
            ?: uiState.connectionQuality.latencyMs?.let { "LAN ${it} ms" }
            ?: modeText
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(oledShape)
            .background(Color(0xFF04070B))
            .border(1.dp, Color(0xFF4F5660), oledShape)
            .clickable(onClick = onTapOled)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isRec) LoeweRed else modeColor),
                )
                Text(
                    text = modeText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.0.sp,
                    ),
                    color = modeColor,
                    maxLines = 1,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (vol != null) {
                    Text(
                        text = if (muted) "MUTE" else "VOL $vol",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            letterSpacing = 0.6.sp,
                        ),
                        color = if (muted) LoeweAmber else Color(0xFFAAD4F5),
                    )
                }
                Sl420ConnectionBars(
                    level = uiState.connectionQuality.level,
                    modifier = Modifier.size(width = 14.dp, height = 11.dp),
                )
            }
        }
        Text(
            text = primaryLine,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
            ),
            color = Color(0xFFF3F8FF),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = secondaryLine,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = Color(0xFF8FB8D9),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // Feine OLED-Lautstärkeleiste am unteren Rand
        if (vol != null) {
            val frac = (vol / 100f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color(0xFF1A2430)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(frac)
                        .height(2.dp)
                        .background(if (muted) LoeweAmber else LoeweIceBlue),
                )
            }
        }
    }
}

@Composable
private fun AddCustomWebAppDialog(
    onConfirm: (name: String, url: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("https://") }
    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LoeweIceBlue,
        unfocusedBorderColor = LoeweHairline,
        focusedTextColor = LoewePlatinum,
        unfocusedTextColor = LoewePlatinum,
        focusedContainerColor = LoeweGraphite,
        unfocusedContainerColor = LoeweGraphite,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = sharp,
        title = {
            Text(
                text = "EIGENE WEB-APP HINZUFÜGEN",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Startet jede beliebige Web-App (z. B. Home Assistant, Dashboard, Web-Portal) direkt im TV-Browser.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LoeweSilver,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("z. B. Home Assistant") },
                    singleLine = true,
                    shape = sharp,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL") },
                    placeholder = { Text("https://… oder http://192.168.178.x:8123") },
                    singleLine = true,
                    shape = sharp,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Sl420PrimaryButton(
                text = strings.save,
                enabled = name.isNotBlank() && url.trim().length > 8,
                onClick = { onConfirm(name.trim(), url.trim()) },
            )
        },
        dismissButton = {
            Sl420SecondaryButton(
                text = strings.cancel,
                onClick = onDismiss,
            )
        },
    )
}
