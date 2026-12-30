package de.loewe.remote.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.loewe.remote.data.network.LoeweDmsForegroundService
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.loewe.remote.data.network.DlnaBrowseEntry
import de.loewe.remote.data.network.DlnaDevice
import de.loewe.remote.data.network.DlnaTransportCommand
import de.loewe.remote.data.network.LocalSharedMediaItem
import de.loewe.remote.ui.components.AssistOledArtworkBox
import de.loewe.remote.ui.components.LoeweMediaCoverResolver
import de.loewe.remote.ui.components.LoeweMuteIcon
import de.loewe.remote.ui.components.LoeweBuddyLoadingBar
import de.loewe.remote.ui.components.OledMediaKind
import de.loewe.remote.ui.components.Sl420Badge
import de.loewe.remote.ui.components.Sl420Checkbox
import de.loewe.remote.ui.components.Sl420CheckboxRow
import de.loewe.remote.ui.components.Sl420CompactSearchField
import de.loewe.remote.ui.components.Sl420ErrorBanner
import de.loewe.remote.ui.components.Sl420HorizontalScrollableRow
import de.loewe.remote.ui.components.Sl420KeyValueRow
import de.loewe.remote.ui.components.Sl420PrimaryButton
import de.loewe.remote.ui.components.Sl420RecordButton
import de.loewe.remote.ui.components.Sl420RefreshIconButton
import de.loewe.remote.ui.components.Sl420VoiceMicIconButton
import de.loewe.remote.ui.components.Sl420RibbonChip
import de.loewe.remote.ui.components.Sl420SecondaryButton
import de.loewe.remote.ui.components.Sl420Slider
import de.loewe.remote.ui.components.Sl420SubTabRibbon
import de.loewe.remote.ui.components.Sl420Tile
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.state.LoeweRemoteUiState
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweAmberContainer
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweFocusWhite
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweIceBlueContainer
import de.loewe.remote.ui.theme.LoeweMuted
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweRibbonWhite
import de.loewe.remote.ui.theme.LoeweSilver
import kotlin.math.roundToInt

private enum class StreamingSubTab {
    DLNA,
    LOEWE_DR_PLUS,
}

/**
 * Eigener SL420-Reiter für Streaming im Heimnetz mit zwei klaren Untermenüs:
 * - **DLNA**: Lokale Medien/Diashow/Handy-DMS, DLNA-Server & MediaRenderer-Steuerung, Heimnetz-Suche
 * - **Loewe DR+**: DR+ Follow Me (Multiroom-Übergabe) & DR+ Share (freigegebene DR+-Archive im Heimnetz)
 */
@Composable
fun DlnaStreamingScreen(
    uiState: LoeweRemoteUiState,
    onConsumeDlnaSearchQuery: () -> Unit = {},
    onDiscoverDlna: () -> Unit,
    onSelectServer: (DlnaDevice) -> Unit,
    onSelectRenderer: (DlnaDevice) -> Unit,
    onOpenContainer: (DlnaBrowseEntry) -> Unit,
    onNavigateBack: () -> Unit,
    onRefreshFolder: () -> Unit = {},
    onToggleSearchSubfolders: (Boolean) -> Unit = {},
    onSearchSubfolders: (String) -> Unit = {},
    onClearSubfolderSearch: () -> Unit = {},
    onPlayOnPhone: (DlnaBrowseEntry) -> Unit,
    onCastToRenderer: (DlnaBrowseEntry) -> Unit,
    onFollowMeToTargetTv: (target: DlnaDevice, pauseSource: Boolean) -> Unit = { _, _ -> },
    onOpenDrPlusShareServer: (DlnaDevice) -> Unit = {},
    onSendRendererCommand: (DlnaTransportCommand) -> Unit,
    onSetRendererVolume: (Int) -> Unit,
    onSeekRendererToSeconds: (Int) -> Unit = {},
    onResumeRecentDlna: (de.loewe.remote.data.persistence.RecentDlnaPlayback) -> Unit = {},
    onToggleRendererMute: () -> Unit,
    onRefreshRendererState: () -> Unit,
    onAddDlnaAsTv: (DlnaDevice) -> Unit,
    onTestSoapOnDevice: (host: String, label: String) -> Unit,
    onAddLocalMediaUris: (List<Uri>) -> Unit = {},
    onRemoveLocalSharedMedia: (String) -> Unit = {},
    onClearAllLocalSharedMedia: () -> Unit = {},
    onCastLocalMedia: (LocalSharedMediaItem) -> Unit = {},
    onPlayLocalMediaOnPhone: (LocalSharedMediaItem) -> Unit = {},
    onCastCustomStreamUrl: (url: String, title: String) -> Unit = { _, _ -> },
    onAnnounceLocalDlnaServer: () -> Unit = {},
    onStopLocalDlnaServer: () -> Unit = {},
    onSetSlideshowInterval: (Int) -> Unit = {},
    onSetSlideshowLoop: (Boolean) -> Unit = {},
    onStartSlideshow: (Set<String>) -> Unit = {},
    onToggleSlideshowPause: () -> Unit = {},
    onNextSlide: () -> Unit = {},
    onPreviousSlide: () -> Unit = {},
    onStopSlideshow: () -> Unit = {},
    onClearError: () -> Unit,
    onOpenDiagnostics: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalLoeweStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val hideDiagnostics = uiState.settings.hideDiagnosticsUi
    val dmsServiceRunning by LoeweDmsForegroundService.isRunningFlow.collectAsStateWithLifecycle()

    fun checkBatteryExempt(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    fun checkNotificationGranted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    var isBatteryOptimizationExempt by remember { mutableStateOf(checkBatteryExempt()) }
    var hasNotificationPermission by remember { mutableStateOf(checkNotificationGranted()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isBatteryOptimizationExempt = checkBatteryExempt()
        hasNotificationPermission = checkNotificationGranted()
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted || checkNotificationGranted()
    }

    fun requestBatteryExemption() {
        // Play-Store-konform & Samsung/One-UI-sicher: öffnet direkt die App-Info-Seite von Loewe Buddy,
        // weil Samsung in ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS nicht-befreite Apps ausblendet.
        // Dort direkt: Akku → „Nicht eingeschränkt“.
        val appDetailsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(appDetailsIntent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    fun ensureNotificationPermForDms() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var activeSubTab by rememberSaveable { mutableStateOf(StreamingSubTab.DLNA) }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(uiState.pendingDlnaSearchQuery) {
        val pending = uiState.pendingDlnaSearchQuery?.trim()
        if (!pending.isNullOrBlank()) {
            activeSubTab = StreamingSubTab.DLNA
            filterQuery = pending
            onConsumeDlnaSearchQuery()
        }
    }
    val dlnaVoiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!spoken.isNullOrBlank()) {
            filterQuery = spoken
            if (uiState.dlnaSearchSubfolders) {
                onSearchSubfolders(spoken)
            }
        }
    }
    val launchDlnaVoiceSearch: () -> Unit = {
        val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault())
            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "DLNA-Medienserver durchsuchen (Titel oder Ordner)")
        }
        runCatching { dlnaVoiceSearchLauncher.launch(intent) }
    }
    var customUrlInput by rememberSaveable { mutableStateOf("") }
    var pauseSourceOnFollowMe by rememberSaveable { mutableStateOf(true) }
    var autoScannedOnce by rememberSaveable { mutableStateOf(false) }
    var excludedSlideshowIds by remember { mutableStateOf(emptySet<String>()) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddLocalMediaUris(uris)
        }
    }

    LaunchedEffect(Unit) {
        if (!autoScannedOnce && uiState.dlnaDevices.isEmpty() && !uiState.isDiscoveringDlna) {
            autoScannedOnce = true
            onDiscoverDlna()
        }
    }

    val servers = remember(uiState.dlnaDevices) { uiState.dlnaDevices.filter { it.isMediaServer } }
    val renderers = remember(uiState.dlnaDevices) { uiState.dlnaDevices.filter { it.isMediaRenderer || it.isDmpClientOnly } }
    val selectedRenderer = uiState.selectedDlnaRenderer
    val selectedServer = uiState.selectedDlnaServer
    val slideshow = uiState.dlnaSlideshow
    val visualLocalMedia = remember(uiState.localSharedMedia) {
        uiState.localSharedMedia.filter {
            it.mimeType.startsWith("image/", ignoreCase = true) ||
                it.mimeType.startsWith("video/", ignoreCase = true)
        }
    }
    val selectedSlideshowIds = remember(visualLocalMedia, excludedSlideshowIds) {
        visualLocalMedia.map { it.id }.filterNot { it in excludedSlideshowIds }.toSet()
    }
    val sharp = RoundedCornerShape(0.dp)

    val loeweDrShareServers = remember(servers) { servers.filter { it.isLoewe } }
    val activeSourceIp = uiState.settings.effectiveTvIp.trim()
    val followMeTargets = remember(renderers, activeSourceIp) {
        renderers.filter { !it.ip.equals(activeSourceIp, ignoreCase = true) }
            .ifEmpty { renderers }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LoeweObsidian),
    ) {
        Sl420SubTabRibbon(
            items = listOf(
                "DLNA" to (activeSubTab == StreamingSubTab.DLNA),
                (if (loeweDrShareServers.isNotEmpty()) {
                    "Loewe DR+ (${loeweDrShareServers.size})"
                } else {
                    "Loewe DR+"
                }) to (activeSubTab == StreamingSubTab.LOEWE_DR_PLUS),
            ),
            onSelectIndex = { idx ->
                activeSubTab = StreamingSubTab.entries[idx]
            },
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .background(LoeweObsidian),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // =================================================================
            // UNTERMENÜ: LOEWE DR+ (Follow Me & DR+ Share Archive im Heimnetz)
            // =================================================================
            if (activeSubTab == StreamingSubTab.LOEWE_DR_PLUS) {
                item(key = "dlna_follow_me_and_dr_share") {
                    val curStatus = uiState.currentStatus
                    val playingLabel = curStatus?.currentEventTitle?.takeIf { it.isNotBlank() }
                        ?: curStatus?.serviceName?.takeIf { it.isNotBlank() }
                        ?: uiState.effectiveDeviceInfo.modelName
                    val appLang = uiState.settings.appLanguage
                    val followMeSubtitle = when (appLang) {
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.EN -> "Hand off current live TV or DR+ recording from \"${uiState.effectiveDeviceInfo.modelName}\" to another Loewe TV."
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.ES -> "Transfiere la emisión o grabación DR+ de «${uiState.effectiveDeviceInfo.modelName}» a otro televisor Loewe."
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.FR -> "Transférez l'émission ou l'enregistrement DR+ de « ${uiState.effectiveDeviceInfo.modelName} » vers un autre TV Loewe."
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.IT -> "Trasferisci il programma o la registrazione DR+ da «${uiState.effectiveDeviceInfo.modelName}» a un altro TV Loewe."
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.NL -> "Geef de lopende uitzending of DR+-opname van «${uiState.effectiveDeviceInfo.modelName}» door aan een andere Loewe-tv."
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.JA -> "「${uiState.effectiveDeviceInfo.modelName}」で再生中の番組やDR+録画を他のLoeweテレビへ引き継ぎます。"
                        else -> "Laufende Sendung / DR+-Aufnahme von „${uiState.effectiveDeviceInfo.modelName}“ nahtlos auf einen anderen Loewe TV übergeben."
                    }
                    val pauseSourceLabel = when (appLang) {
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.EN -> "Pause source TV on handoff (Follow Me)"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.ES -> "Pausar TV de origen al transferir (Follow Me)"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.FR -> "Mettre le TV source en pause (Follow Me)"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.IT -> "Metti in pausa il TV sorgente (Follow Me)"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.NL -> "Bron-tv pauzeren bij overdracht (Follow Me)"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.JA -> "引き継ぎ時に元テレビを一時停止 (Follow Me)"
                        else -> "Quell-TV bei Übergabe pausieren (Follow Me)"
                    }
                    val chooseTargetHeader = when (appLang) {
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.EN -> "SELECT FOLLOW ME TARGET"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.ES -> "ELEGIR DESTINO FOLLOW ME"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.FR -> "CHOISIR LA CIBLE FOLLOW ME"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.IT -> "SCEGLI DESTINAZIONE FOLLOW ME"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.NL -> "KIES FOLLOW ME-DOELAPPARAAT"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.JA -> "FOLLOW ME 引き継ぎ先を選択"
                        else -> "FOLLOW ME ZIELGERÄT WÄHLEN"
                    }
                    val drShareHeader = when (appLang) {
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.EN -> "DR+ SHARE ARCHIVES ON LAN (${loeweDrShareServers.size})"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.ES -> "ARCHIVOS DR+ SHARE EN RED (${loeweDrShareServers.size})"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.FR -> "ARCHIVES DR+ SHARE SUR LE RÉSEAU (${loeweDrShareServers.size})"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.IT -> "ARCHIVI DR+ SHARE IN RETE (${loeweDrShareServers.size})"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.NL -> "DR+ SHARE-ARCHIEVEN IN LAN (${loeweDrShareServers.size})"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.JA -> "ホームネットワーク内のDR+ SHARE (${loeweDrShareServers.size})"
                        else -> "DR+ SHARE ARCHIVE IM HEIMNETZ (${loeweDrShareServers.size})"
                    }
                    val currentSourceLabel = when (appLang) {
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.EN -> "Current source"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.ES -> "Fuente actual"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.FR -> "Source actuelle"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.IT -> "Sorgente attuale"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.NL -> "Huidige bron"
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.JA -> "現在の再生元"
                        else -> "Aktuelle Quelle"
                    }
                    val emptyDrHint = when (appLang) {
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.EN -> "No Follow Me targets or DR+ Share archives detected yet. Tap scan to search your home network."
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.ES -> "Aún no se detectaron destinos Follow Me ni archivos DR+ Share. Pulsa buscar en la red doméstica."
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.FR -> "Aucune cible Follow Me ni archive DR+ Share détectée. Lancez une recherche sur le réseau local."
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.IT -> "Nessuna destinazione Follow Me o archivio DR+ Share rilevato. Avvia la ricerca in rete locale."
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.NL -> "Nog geen Follow Me-doelen of DR+ Share-archieven gevonden. Tik op zoeken in je thuisnetwerk."
                        de.loewe.remote.ui.i18n.LoeweAppLanguage.JA -> "Follow Me 送信先や DR+ Share アーカイブがまだ見つかりません。ホームネットワークを検索してください。"
                        else -> "Noch keine Follow-Me-Ziele oder DR+-Share-Archive im Heimnetz erkannt. Starte eine Suche im WLAN."
                    }
                    Sl420Tile(
                        title = strings.helpFollowMeTitle,
                        subtitle = followMeSubtitle,
                        infoHelp = strings.helpFollowMeTitle to strings.helpFollowMeBody,
                        trailing = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Sl420Badge(
                                    text = if (curStatus?.isDrPlusPlaybackActive == true) "DR+ AKTIV" else "MULTIROOM",
                                    accent = LoeweIceBlue,
                                    container = LoeweIceBlueContainer,
                                )
                                Sl420RefreshIconButton(
                                    isLoading = uiState.isDiscoveringDlna,
                                    onClick = onDiscoverDlna,
                                )
                            }
                        },
                    ) {
                        if (uiState.isDiscoveringDlna) {
                            LoeweBuddyLoadingBar(compact = true)
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Sl420KeyValueRow(currentSourceLabel, playingLabel)
                        if (followMeTargets.isEmpty() && loeweDrShareServers.isEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = emptyDrHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = LoeweSilver,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Sl420PrimaryButton(
                                text = strings.dlnaScanLan,
                                onClick = onDiscoverDlna,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (followMeTargets.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Sl420CheckboxRow(
                                label = pauseSourceLabel,
                                checked = pauseSourceOnFollowMe,
                                onCheckedChange = { pauseSourceOnFollowMe = it },
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = chooseTargetHeader,
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweSilver,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                followMeTargets.forEach { target ->
                                    val tag = when {
                                        target.isMb180 -> "MB180 · MediaHome"
                                        target.isLegacyLoeweAudioVideo -> "Loewe Audio"
                                        else -> target.roleLabel
                                    }
                                    Sl420PrimaryButton(
                                        text = "▶ Follow Me → ${target.friendlyName} ($tag)",
                                        onClick = { onFollowMeToTargetTv(target, pauseSourceOnFollowMe) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        if (loeweDrShareServers.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = LoeweHairline)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = drShareHeader,
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweIceBlue,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Sl420HorizontalScrollableRow {
                                loeweDrShareServers.forEach { drSrv ->
                                    Sl420RibbonChip(
                                        label = "DR+ · ${drSrv.friendlyName}",
                                        selected = selectedServer?.udn == drSrv.udn && selectedServer.ip == drSrv.ip,
                                        onClick = { onOpenDrPlusShareServer(drSrv) },
                                    )
                                }
                            }
                        }
                    }
                }

                // Wenn ein Loewe DR+ Share Archiv geöffnet ist, Inhalte direkt im Loewe-DR+-Untermenü anzeigen
                if (selectedServer?.isLoewe == true) {
                    val drBreadcrumbParts = uiState.dlnaBreadcrumb.map { it.second.trim() }.filter { it.isNotBlank() }
                    val compactDrBreadcrumb = if (drBreadcrumbParts.size > 3) {
                        "… / ${drBreadcrumbParts.takeLast(2).joinToString(" / ")}"
                    } else {
                        drBreadcrumbParts.joinToString(" / ")
                    }
                    item(key = "dr_share_browser_header") {
                        Sl420Tile(
                            title = "DR+ Share · ${selectedServer.friendlyName}",
                            subtitle = compactDrBreadcrumb.takeIf { it.isNotBlank() },
                            trailing = {
                                if (uiState.dlnaEntries.isNotEmpty()) {
                                    Sl420Badge(
                                        text = "${uiState.dlnaEntries.size}",
                                        accent = LoeweRibbonWhite,
                                    )
                                }
                            },
                        ) {
                            if (uiState.isBrowsingDlna) {
                                LoeweBuddyLoadingBar(compact = true)
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (uiState.dlnaBreadcrumb.size > 1) {
                                    Sl420SecondaryButton(
                                        text = strings.dlnaBackFolder,
                                        onClick = onNavigateBack,
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                                Sl420RefreshIconButton(
                                    isLoading = uiState.isBrowsingDlna,
                                    onClick = onRefreshFolder,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Sl420CompactSearchField(
                                value = filterQuery,
                                onValueChange = { filterQuery = it },
                                placeholder = strings.drArchiveFilterHint,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    val drVisibleEntries = uiState.dlnaEntries.filter { entry ->
                        filterQuery.isBlank() || entry.title.contains(filterQuery, ignoreCase = true)
                    }
                    if (drVisibleEntries.isEmpty() && !uiState.isBrowsingDlna) {
                        item(key = "dr_share_empty_folder") {
                            Sl420Tile(
                                title = strings.dlnaEmptyFolderTitle,
                                subtitle = strings.dlnaEmptyFolderSubtitle,
                            ) {}
                        }
                    } else {
                        items(
                            items = drVisibleEntries,
                            key = { "drshare_${it.objectId}_${it.title}_${it.isContainer}" },
                        ) { entry ->
                            DlnaEntryRow(
                                entry = entry,
                                targetRendererName = selectedRenderer?.friendlyName,
                                playOnPhoneLabel = strings.dlnaPlayOnPhone,
                                castToTvLabel = strings.dlnaCastToTv,
                                onOpenFolder = { onOpenContainer(entry) },
                                onPlayOnPhone = { onPlayOnPhone(entry) },
                                onCastToRenderer = { onCastToRenderer(entry) },
                            )
                        }
                    }
                }
            }

            // =================================================================
            // UNTERMENÜ: DLNA (Lokale Dateien, DMS, Diashow, DLNA-Browser & Suche)
            // =================================================================
            if (activeSubTab == StreamingSubTab.DLNA) {

        // 1. Lokale Smartphone-Dateien (Video / Foto / Musik), Diashow & Stream-URL an TV übertragen
        item(key = "dlna_local_files_and_url") {
            val serverUrl = uiState.localMediaServerUrl
            Sl420Tile(
                title = strings.dlnaLocalMediaTitle,
                subtitle = if (serverUrl != null) {
                    "„${uiState.localMediaServerName}“ ($serverUrl)"
                } else {
                    strings.dlnaLocalMediaSubtitle
                },
                infoHelp = strings.helpDlnaLocalTitle to strings.helpDlnaLocalBody,
                trailing = {
                    if (dmsServiceRunning) {
                        Sl420Badge("HINTERGRUND AKTIV", LoeweEmerald)
                    } else if (serverUrl != null) {
                        Sl420Badge("DMS AKTIV", LoeweIceBlue)
                    }
                },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sl420PrimaryButton(
                        text = strings.ui.dlnaPickLocalFiles,
                        onClick = {
                            ensureNotificationPermForDms()
                            mediaPickerLauncher.launch(arrayOf("video/*", "audio/*", "image/*"))
                        },
                        modifier = Modifier.weight(1.25f),
                    )
                    Sl420SecondaryButton(
                        text = if (dmsServiceRunning) "↻ DMS" else "WLAN-DMS",
                        onClick = {
                            ensureNotificationPermForDms()
                            onAnnounceLocalDlnaServer()
                        },
                        accentColor = if (dmsServiceRunning || serverUrl != null) LoeweEmerald else LoeweIceBlue,
                        modifier = Modifier.weight(0.75f),
                    )
                    if (dmsServiceRunning || serverUrl != null) {
                        Sl420RecordButton(
                            text = "■",
                            onClick = onStopLocalDlnaServer,
                        )
                    }
                }

                // Samsung One UI / Android App-Freezer Schutz für Streaming bei ausgeschaltetem Display!
                if (!isBatteryOptimizationExempt) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LoeweAmberContainer, sharp)
                            .border(1.dp, LoeweAmber, sharp)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Akku-Optimierung ist aktiv: Öffnet direkt die App-Info → „Akku“ → „Nicht eingeschränkt“ wählen, damit DLNA-Server & REST-API bei ausgeschaltetem Display weiterlaufen.",
                            style = MaterialTheme.typography.labelSmall,
                            color = LoewePlatinum,
                        )
                        Sl420SecondaryButton(
                            text = "App-Info → Akku (Nicht eingeschränkt) öffnen",
                            accentColor = LoeweAmber,
                            onClick = {
                                ensureNotificationPermForDms()
                                requestBatteryExemption()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (uiState.localSharedMedia.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Sl420SecondaryButton(
                        text = "${strings.dlnaClearSharedList} (${uiState.localSharedMedia.size})",
                        accentColor = LoeweRed,
                        onClick = onClearAllLocalSharedMedia,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.localSharedMedia.forEach { item ->
                            val isVisual = item.mimeType.startsWith("image/", ignoreCase = true) ||
                                item.mimeType.startsWith("video/", ignoreCase = true)
                            val checkedForSlideshow = isVisual && item.id !in excludedSlideshowIds
                            val sizeLabel = if (item.sizeBytes > 0L) {
                                String.format(java.util.Locale.GERMANY, "%.1f MB", item.sizeBytes / (1024.0 * 1024.0))
                            } else {
                                ""
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(LoeweGraphite, sharp)
                                    .border(1.dp, LoeweHairline, sharp)
                                    .padding(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    if (isVisual) {
                                        Sl420Checkbox(
                                            checked = checkedForSlideshow,
                                            onCheckedChange = { include ->
                                                excludedSlideshowIds = if (include) {
                                                    excludedSlideshowIds - item.id
                                                } else {
                                                    excludedSlideshowIds + item.id
                                                }
                                            },
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = LoewePlatinum,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                item.mediaBadge,
                                                sizeLabel.takeIf { it.isNotBlank() },
                                                item.mimeType,
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LoeweSilver,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "✕",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LoeweMuted,
                                        modifier = Modifier
                                            .clickable { onRemoveLocalSharedMedia(item.id) }
                                            .padding(4.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Sl420SecondaryButton(
                                        text = strings.dlnaPlayOnPhone,
                                        onClick = { onPlayLocalMediaOnPhone(item) },
                                        modifier = Modifier.weight(0.8f),
                                    )
                                    Sl420PrimaryButton(
                                        text = when {
                                            selectedRenderer == null -> strings.dlnaCastToTv
                                            selectedRenderer.isDmpClientOnly -> "▶ Für ${selectedRenderer.friendlyName} freigeben"
                                            else -> "${strings.dlnaCastToTv} (${selectedRenderer.friendlyName})"
                                        },
                                        enabled = selectedRenderer != null,
                                        onClick = { onCastLocalMedia(item) },
                                        modifier = Modifier.weight(1.4f),
                                    )
                                }
                            }
                        }
                    }

                    // --- DLNA Diashow-Steuerung & Timing-Optionen (Bilder & Videos) ---
                    if (visualLocalMedia.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = LoeweGraphite)
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = strings.dlnaSlideshowTitle.uppercase(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LoewePlatinum,
                            )
                            Sl420Badge(
                                text = "${selectedSlideshowIds.size}/${visualLocalMedia.size}",
                                accent = if (slideshow.isRunning) LoeweEmerald else LoeweIceBlue,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "${strings.dlnaSlideshowIntervalLabel}: ${slideshow.intervalSeconds} s",
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweSilver,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Sl420HorizontalScrollableRow {
                            listOf(3, 5, 10, 15, 30, 60).forEach { sec ->
                                Sl420RibbonChip(
                                    label = "${sec} s",
                                    selected = slideshow.intervalSeconds == sec,
                                    onClick = { onSetSlideshowInterval(sec) },
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Sl420CheckboxRow(
                            label = strings.dlnaSlideshowLoopLabel,
                            checked = slideshow.loop,
                            onCheckedChange = onSetSlideshowLoop,
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        if (selectedRenderer?.isDmpClientOnly == true) {
                            Text(
                                text = strings.dlnaSlideshowMb180Hint,
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweAmber,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        if (slideshow.isRunning) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(LoeweGraphite, sharp)
                                    .border(1.dp, LoeweIceBlue, sharp)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${slideshow.currentIndex + 1}/${slideshow.totalCount} · ${slideshow.currentTitle}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = LoewePlatinum,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Sl420Badge(
                                        text = when {
                                            slideshow.isPaused -> "PAUSE"
                                            slideshow.currentIsVideo -> "VIDEO"
                                            else -> "${slideshow.remainingSeconds} s"
                                        },
                                        accent = if (slideshow.isPaused) LoeweAmber else LoeweIceBlue,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Sl420SecondaryButton(
                                        text = "⏮",
                                        enabled = slideshow.totalCount > 1,
                                        onClick = onPreviousSlide,
                                        modifier = Modifier.weight(0.7f),
                                    )
                                    Sl420PrimaryButton(
                                        text = if (slideshow.isPaused) strings.dlnaSlideshowResume else strings.dlnaSlideshowPause,
                                        onClick = onToggleSlideshowPause,
                                        modifier = Modifier.weight(1.2f),
                                    )
                                    Sl420SecondaryButton(
                                        text = "⏭",
                                        enabled = slideshow.totalCount > 1,
                                        onClick = onNextSlide,
                                        modifier = Modifier.weight(0.7f),
                                    )
                                    Sl420SecondaryButton(
                                        text = strings.dlnaSlideshowStop,
                                        accentColor = LoeweRed,
                                        onClick = onStopSlideshow,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        } else {
                            Sl420PrimaryButton(
                                text = "${strings.dlnaSlideshowStart} (${selectedSlideshowIds.size})",
                                enabled = selectedSlideshowIds.isNotEmpty() && selectedRenderer != null,
                                onClick = { onStartSlideshow(selectedSlideshowIds) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = LoeweGraphite)
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Sl420CompactSearchField(
                        value = customUrlInput,
                        onValueChange = { customUrlInput = it },
                        placeholder = strings.ui.dlnaStreamUrlPlaceholder,
                        modifier = Modifier.weight(1f),
                    )
                    Sl420PrimaryButton(
                        text = strings.assistKeyboardSend,
                        enabled = customUrlInput.isNotBlank() && selectedRenderer?.isMediaRenderer == true,
                        onClick = { onCastCustomStreamUrl(customUrlInput, "") },
                    )
                }
            }
        }

        // 2. Aktive DLNA-Renderer-Steuerung (DMR) bzw. DMP-Hinweis für MB180
        if (selectedRenderer != null && selectedRenderer.isDmpClientOnly) {
            item(key = "dlna_mb180_dmp_hint") {
                Sl420Tile(
                    title = "${selectedRenderer.friendlyName} · ${strings.dlnaDmpTitleSuffix}",
                    subtitle = "${strings.dlnaDmpSubtitle} (${uiState.localMediaServerName})",
                    trailing = { Sl420Badge("DMP", LoeweAmber) },
                ) {
                    Sl420PrimaryButton(
                        text = strings.ui.dlnaAnnounceMb180Button,
                        onClick = onAnnounceLocalDlnaServer,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else if (selectedRenderer != null) {
            item(key = "dlna_renderer_controls") {
                val rState = uiState.dlnaRendererState
                val isSameAsActiveTv = selectedRenderer.ip.equals(uiState.effectiveDeviceInfo.ip, ignoreCase = true)
                val tvSyncedVol = if (isSameAsActiveTv) {
                    uiState.currentStatus?.volume ?: uiState.volumes?.masterVolume
                } else {
                    null
                }
                val currentVol = tvSyncedVol ?: rState?.volume ?: 25
                val isMutedEffective = (if (isSameAsActiveTv) uiState.currentStatus?.isMuted else null) ?: (rState?.muted == true)
                var sliderVol by remember(selectedRenderer.udn) { mutableFloatStateOf(currentVol.toFloat()) }
                LaunchedEffect(currentVol) {
                    sliderVol = currentVol.toFloat()
                }

                // Zeitbalken & Position vom DLNA-Gerät automatisch alle 2 Sek. live abfragen & synchronisieren
                val transportUpper = rState?.transportState?.trim()?.uppercase().orEmpty()
                val isActivelyPlayingOrPaused = transportUpper == "PLAYING" ||
                    transportUpper == "PAUSED_PLAYBACK" ||
                    transportUpper == "TRANSITIONING"
                LaunchedEffect(selectedRenderer.udn, isActivelyPlayingOrPaused) {
                    if (isActivelyPlayingOrPaused) {
                        while (true) {
                            kotlinx.coroutines.delay(2_000L)
                            onRefreshRendererState()
                        }
                    }
                }

                fun parseHmsSec(raw: String?): Int {
                    val clean = raw?.trim().orEmpty()
                    if (clean.isBlank() || clean.equals("NOT_IMPLEMENTED", ignoreCase = true)) return 0
                    val parts = clean.split(':')
                    if (parts.size != 3) return 0
                    val h = parts[0].toIntOrNull() ?: 0
                    val m = parts[1].toIntOrNull() ?: 0
                    val s = parts[2].substringBefore('.').toIntOrNull() ?: 0
                    return (h * 3600 + m * 60 + s).coerceAtLeast(0)
                }

                fun fmtClock(sec: Int): String {
                    val safe = sec.coerceAtLeast(0)
                    val h = safe / 3600
                    val m = (safe % 3600) / 60
                    val s = safe % 60
                    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
                }

                val relSec = parseHmsSec(rState?.relTime)
                val durSec = parseHmsSec(rState?.trackDuration)
                var seekDraftSec by remember(selectedRenderer.udn) { mutableFloatStateOf(relSec.toFloat()) }
                LaunchedEffect(relSec) {
                    seekDraftSec = relSec.toFloat()
                }

                Sl420Tile(
                    title = "${strings.dlnaRendererControlTitle} · ${selectedRenderer.friendlyName}",
                    subtitle = buildString {
                        val rawState = rState?.transportState?.trim().orEmpty()
                        val stUpper = rawState.uppercase()
                        val noMediaActive = stUpper.isBlank() ||
                            stUpper == "NO_MEDIA_PRESENT" ||
                            stUpper == "STOPPED"
                        val displayState = when {
                            stUpper == "NO_MEDIA_PRESENT" || stUpper.isBlank() -> "BEREIT"
                            else -> rawState
                        }
                        append("Status: $displayState")
                        val rel = rState?.relTime?.trim().orEmpty()
                        val dur = rState?.trackDuration?.trim().orEmpty()
                        val hasValidRel = rel.isNotBlank() && rel != "NOT_IMPLEMENTED"
                        val hasValidDur = dur.isNotBlank() && dur != "NOT_IMPLEMENTED" && dur != "0:00:00" && dur != "00:00:00"
                        if (noMediaActive || (!hasValidDur && stUpper != "PLAYING" && stUpper != "PAUSED_PLAYBACK")) {
                            append(" · --:-- / --:--")
                        } else if (hasValidRel) {
                            append(" · $rel")
                            if (hasValidDur) {
                                append(" / $dur")
                            }
                        }
                    },
                    trailing = {
                        Sl420Badge(
                            text = if (isMutedEffective) "MUTE" else "${sliderVol.roundToInt()}%",
                            accent = if (isMutedEffective) LoeweAmber else LoeweIceBlue,
                        )
                    },
                ) {
                    val activeTrackTitle = rState?.currentTrackTitle?.takeIf { it.isNotBlank() }
                        ?: LoeweMediaCoverResolver.extractFileNameFromUri(rState?.currentTrackUri ?: uiState.activeDlnaCastUrl)
                    if (isActivelyPlayingOrPaused && !activeTrackTitle.isNullOrBlank()) {
                        val activeEntry = uiState.dlnaEntries.firstOrNull { e ->
                            (!rState?.currentTrackUri.isNullOrBlank() && e.streamUrl == rState?.currentTrackUri) ||
                                e.title.equals(activeTrackTitle, ignoreCase = true)
                        }
                        val activeRecent = uiState.recentDlnaPlaybacks.firstOrNull { rec ->
                            (!rState?.currentTrackUri.isNullOrBlank() && rec.url == rState?.currentTrackUri) ||
                                rec.title.equals(activeTrackTitle, ignoreCase = true)
                        }
                        val activeKind = LoeweMediaCoverResolver.detectMediaKind(
                            mimeType = activeEntry?.mimeType ?: activeRecent?.mimeType,
                            mediaClass = activeEntry?.mediaClass,
                            uriOrFileName = activeEntry?.streamUrl ?: rState?.currentTrackUri ?: activeTrackTitle,
                            isAudioHint = activeRecent?.isAudio == true,
                            isPhotoHint = activeRecent?.mimeType?.startsWith("image/", ignoreCase = true) == true,
                        )
                        val activeStreamUri = activeEntry?.streamUrl
                            ?: rState?.currentTrackUri?.takeIf { it.isNotBlank() }
                            ?: uiState.activeDlnaCastUrl
                        val activeDirectImg = activeEntry?.thumbnailUrl?.takeIf { it.isNotBlank() }
                            ?: LoeweMediaCoverResolver.deriveMediaServerArtworkUrl(activeStreamUri)
                            ?: if (activeKind == OledMediaKind.IMAGE) {
                                activeStreamUri?.takeIf { it.startsWith("http", ignoreCase = true) }
                            } else {
                                null
                            }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LoeweGraphite, RoundedCornerShape(0.dp))
                                .border(1.dp, LoeweHairline, RoundedCornerShape(0.dp))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .border(1.dp, LoeweIceBlue.copy(alpha = 0.6f), RoundedCornerShape(0.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                AssistOledArtworkBox(
                                    directImageUrl = activeDirectImg,
                                    radioSongQuery = null,
                                    mediaKind = activeKind,
                                    mediaLookupTitle = if (activeKind == OledMediaKind.IMAGE) null else activeTrackTitle,
                                    contentDescription = activeTrackTitle,
                                    modifier = Modifier.size(46.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when (activeKind) {
                                        OledMediaKind.AUDIO -> "AKTUELLE MUSIK-WIEDERGABE"
                                        OledMediaKind.IMAGE -> "AKTUELLE FOTO-WIEDERGABE"
                                        else -> "AKTUELLE VIDEO-WIEDERGABE"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LoeweIceBlue,
                                )
                                Text(
                                    text = activeTrackTitle,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LoewePlatinum,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        repeatDelayMillis = 2_400,
                                        initialDelayMillis = 1_400,
                                        velocity = 34.dp,
                                    ),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Sl420SecondaryButton(
                            text = "▶",
                            onClick = { onSendRendererCommand(DlnaTransportCommand.PLAY) },
                            accentColor = LoeweEmerald,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        Sl420SecondaryButton(
                            text = "❚❚",
                            onClick = { onSendRendererCommand(DlnaTransportCommand.PAUSE) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        Sl420SecondaryButton(
                            text = "■",
                            onClick = { onSendRendererCommand(DlnaTransportCommand.STOP) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        // Einheitliches Assist-Mute-Symbol (exakt gleiche Höhe wie die Nachbar-Buttons)
                        val isMuted = rState?.muted == true
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(LoeweGraphite, sharp)
                                .border(1.dp, LoeweHairline, sharp)
                                .clickable(onClick = onToggleRendererMute),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                LoeweMuteIcon(
                                    color = if (isMuted) LoeweAmber else LoeweFocusWhite,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(if (isMuted) LoeweAmber else LoeweRibbonWhite.copy(alpha = 0.85f)),
                            )
                        }
                        Sl420SecondaryButton(
                            text = "↻",
                            onClick = onRefreshRendererState,
                            modifier = Modifier
                                .weight(0.8f)
                                .fillMaxHeight(),
                        )
                    }

                    // Live-Zeitbalken (vom DLNA-Gerät synchronisiert & direkt verschiebbar per AVTransport:Seek)
                    if (durSec > 0 && isActivelyPlayingOrPaused) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = fmtClock(seekDraftSec.roundToInt()),
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweIceBlue,
                            )
                            Text(
                                text = fmtClock(durSec),
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweSilver,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Sl420Slider(
                            value = seekDraftSec.coerceIn(0f, durSec.toFloat()),
                            valueRange = 0f..durSec.toFloat(),
                            onValueChange = { seekDraftSec = it },
                            onValueChangeFinished = { onSeekRendererToSeconds(seekDraftSec.roundToInt()) },
                            activeColor = LoeweEmerald,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (!selectedRenderer.renderingControlUrl.isNullOrBlank() || isSameAsActiveTv) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (isSameAsActiveTv) "TV-Lautstärke (synchron)" else "Lautstärke",
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweSilver,
                            )
                            Text(
                                text = if (isMutedEffective) "MUTE" else "${sliderVol.roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweIceBlue,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Sl420Slider(
                            value = sliderVol.coerceIn(0f, 99f),
                            valueRange = 0f..99f,
                            onValueChange = { sliderVol = it },
                            onValueChangeFinished = { onSetRendererVolume(sliderVol.roundToInt()) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // 2b. Letzte 5 DLNA-Wiedergaben mit gemerktem Wiedergabezeitpunkt (1-Tipp-Fortsetzen)
        if (uiState.recentDlnaPlaybacks.isNotEmpty()) {
            item(key = "dlna_recent_history") {
                fun fmtTs(sec: Int): String {
                    val safe = sec.coerceAtLeast(0)
                    val h = safe / 3600
                    val m = (safe % 3600) / 60
                    val s = safe % 60
                    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
                }
                Sl420Tile(
                    title = "ZULETZT ABGESPIELT (DLNA)",
                    subtitle = "Letzte 5 DLNA-Wiedergaben inkl. gemerktem Zeitpunkt zum Fortsetzen",
                    infoHelp = "DLNA-Verlauf & Fortsetzen" to
                        "• Merkt sich automatisch die letzten 5 DLNA-Wiedergaben (Musik & Filme) inkl. aktueller Zeitmarke.\n" +
                        "• Mit „▶ Fortsetzen“ wird der Stream direkt an deinen aktiven Loewe TV (oder gewählten DLNA-Renderer) gesendet und springt nach dem Pufferstart automatisch an die gemerkte Position.\n" +
                        "• Funktioniert sofort nach dem App-Start auch ohne vorherigen DLNA-Scan über den aktiven Loewe TV.",
                    trailing = {
                        Sl420Badge(
                            text = "${uiState.recentDlnaPlaybacks.size}/5",
                            accent = LoeweIceBlue,
                        )
                    },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.recentDlnaPlaybacks.forEach { rec ->
                            val timeNote = when {
                                rec.positionSeconds > 0 && rec.durationSeconds > 0 ->
                                    "${fmtTs(rec.positionSeconds)} / ${fmtTs(rec.durationSeconds)}"
                                rec.positionSeconds > 0 -> "ab ${fmtTs(rec.positionSeconds)}"
                                else -> "von Beginn"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(LoeweGraphite, sharp)
                                    .border(1.dp, LoeweHairline, sharp)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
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
                                            if (rec.isAudio) "♪ Musik" else "▶ Media",
                                            rec.sourceName.takeIf { it.isNotBlank() },
                                            timeNote,
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LoeweIceBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Sl420PrimaryButton(
                                    text = if (rec.positionSeconds > 2) "▶ Fortsetzen" else "▶ Start",
                                    enabled = selectedRenderer?.isMediaRenderer == true || uiState.settings.effectiveTvIp.isNotBlank(),
                                    onClick = { onResumeRecentDlna(rec) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. DLNA MediaServer-Browser (Ordner & Streaming-Inhalte)
        if (servers.isNotEmpty()) {
            val breadcrumbParts = uiState.dlnaBreadcrumb.map { it.second.trim() }.filter { it.isNotBlank() }
            val fullBreadcrumb = breadcrumbParts.joinToString(" / ").ifBlank { "Root" }
            item(key = "dlna_server_browser") {
                Sl420Tile(
                    title = strings.dlnaServersLabel,
                    infoHelp = strings.helpDlnaBrowseTitle to strings.helpDlnaBrowseBody,
                ) {
                    // Vollständiger Ordnerpfad mit sanftem Marquee bei langen NAS-Pfaden
                    Text(
                        text = fullBreadcrumb,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweIceBlue,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                repeatDelayMillis = 2_400,
                                initialDelayMillis = 1_500,
                                velocity = 34.dp,
                            ),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Sl420HorizontalScrollableRow {
                        servers.forEach { srv ->
                            val isSelected = selectedServer?.udn == srv.udn && selectedServer.ip == srv.ip
                            Sl420RibbonChip(
                                label = srv.friendlyName,
                                selected = isSelected,
                                onClick = { onSelectServer(srv) },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (uiState.isBrowsingDlna || uiState.isDiscoveringDlna) {
                        LoeweBuddyLoadingBar(compact = true)
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // Eigene Navigationszeile oberhalb des Suchfelds, damit der Zurück-Button bei langen Pfaden
                    // niemals das Suchfeld verdrängt oder davor kippt
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (uiState.dlnaBreadcrumb.size > 1) {
                            Sl420SecondaryButton(
                                text = strings.dlnaBackFolder,
                                onClick = onNavigateBack,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        Sl420RefreshIconButton(
                            isLoading = uiState.isBrowsingDlna,
                            onClick = onRefreshFolder,
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Sl420CompactSearchField(
                            value = filterQuery,
                            onValueChange = {
                                filterQuery = it
                                if (it.isBlank()) onClearSubfolderSearch()
                            },
                            placeholder = strings.ui.dlnaFilterPlaceholder,
                            modifier = Modifier.weight(1f),
                        )
                        Sl420VoiceMicIconButton(
                            onClick = launchDlnaVoiceSearch,
                        )
                        if (uiState.dlnaSearchSubfolders) {
                            Sl420PrimaryButton(
                                text = if (uiState.isSearchingDlnaSubfolders) "…" else "SUCHEN",
                                enabled = filterQuery.isNotBlank() && !uiState.isSearchingDlnaSubfolders,
                                onClick = { onSearchSubfolders(filterQuery) },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Sl420CheckboxRow(
                        label = "Unterordner mit durchsuchen",
                        checked = uiState.dlnaSearchSubfolders,
                        onCheckedChange = { checked ->
                            onToggleSearchSubfolders(checked)
                            if (checked && filterQuery.isNotBlank()) {
                                onSearchSubfolders(filterQuery)
                            }
                        },
                    )
                }
            }

            val visibleEntries = if (uiState.dlnaSearchSubfolders && uiState.dlnaRecursiveSearchResults != null) {
                uiState.dlnaRecursiveSearchResults
            } else {
                uiState.dlnaEntries.filter { entry ->
                    filterQuery.isBlank() || entry.title.contains(filterQuery, ignoreCase = true)
                }
            }

            if (visibleEntries.isEmpty() && !uiState.isBrowsingDlna) {
                item(key = "dlna_empty_folder") {
                    Sl420Tile(
                        title = strings.dlnaEmptyFolderTitle,
                        subtitle = strings.dlnaEmptyFolderSubtitle,
                    ) {}
                }
            } else {
                items(
                    items = visibleEntries,
                    key = { "${it.objectId}_${it.title}_${it.isContainer}" },
                ) { entry ->
                    DlnaEntryRow(
                        entry = entry,
                        targetRendererName = selectedRenderer?.friendlyName,
                        playOnPhoneLabel = strings.dlnaPlayOnPhone,
                        castToTvLabel = strings.dlnaCastToTv,
                        onOpenFolder = { onOpenContainer(entry) },
                        onPlayOnPhone = { onPlayOnPhone(entry) },
                        onCastToRenderer = { onCastToRenderer(entry) },
                    )
                }
            }
        }

        // 4. DLNA · Heimnetz-Streaming (Gerätesuche & Abspielziel ganz unten)
        item(key = "dlna_header") {
            Sl420Tile(
                title = strings.dlnaTitle,
                subtitle = uiState.dlnaStatusMessage ?: strings.dlnaSubtitle,
                infoHelp = strings.helpDlnaStreamingTitle to strings.helpDlnaStreamingBody,
                trailing = {
                    if (uiState.dlnaDevices.isNotEmpty()) {
                        Sl420Badge(
                            text = "${uiState.dlnaDevices.size} DLNA",
                            accent = LoeweIceBlue,
                            container = LoeweIceBlueContainer,
                        )
                    }
                },
            ) {
                if (uiState.isDiscoveringDlna) {
                    LoeweBuddyLoadingBar(label = strings.dlnaScanning, compact = true)
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Sl420PrimaryButton(
                    text = if (uiState.isDiscoveringDlna) strings.dlnaScanning else strings.dlnaScanLan,
                    enabled = !uiState.isDiscoveringDlna,
                    onClick = onDiscoverDlna,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Abspielziele (DLNA MediaRenderer — z. B. Loewe MB180, Reference 85, bild 7.55)
                if (renderers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "${strings.dlnaRenderersLabel} (${renderers.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = LoeweSilver,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Sl420HorizontalScrollableRow {
                        renderers.forEach { dev ->
                            val isSelected = selectedRenderer?.udn == dev.udn && selectedRenderer.ip == dev.ip
                            val suffix = when {
                                dev.isDmpClientOnly -> " (MB180 · DMP)"
                                dev.chassisHint.isNotBlank() -> " (${dev.chassisHint})"
                                dev.isMb180 -> " (MB180)"
                                else -> ""
                            }
                            Sl420RibbonChip(
                                label = "${dev.friendlyName}$suffix",
                                selected = isSelected,
                                onClick = { onSelectRenderer(dev) },
                            )
                        }
                    }
                }

                // Aktionen für das gewählte Zielgerät (Testbereich nur sichtbar bei freigegebener Diagnose)
                if (selectedRenderer != null) {
                    val alreadySaved = uiState.settings.tvProfiles.any {
                        it.ip.equals(selectedRenderer.ip, ignoreCase = true)
                    }
                    if (!hideDiagnostics || !alreadySaved) {
                        Spacer(modifier = Modifier.height(10.dp))
                        if (!hideDiagnostics) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${selectedRenderer.ip} · ${selectedRenderer.roleLabel}" +
                                        if (selectedRenderer.hasSoapPort905) " · SOAP 905 ✓" else " · DLNA/UPnP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selectedRenderer.hasSoapPort905) LoeweEmerald else LoeweSilver,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!hideDiagnostics) {
                                Sl420SecondaryButton(
                                    text = strings.dlnaTestSoap,
                                    onClick = { onTestSoapOnDevice(selectedRenderer.ip, selectedRenderer.friendlyName) },
                                    accentColor = LoeweIceBlue,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (!alreadySaved) {
                                Sl420SecondaryButton(
                                    text = strings.dlnaSaveAsTv,
                                    onClick = { onAddDlnaAsTv(selectedRenderer) },
                                    accentColor = LoeweEmerald,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
            }
        }
    }
}

@Composable
private fun DlnaEntryRow(
    entry: DlnaBrowseEntry,
    targetRendererName: String?,
    playOnPhoneLabel: String,
    castToTvLabel: String,
    onOpenFolder: () -> Unit,
    onPlayOnPhone: () -> Unit,
    onCastToRenderer: () -> Unit,
) {
    val sharp = RoundedCornerShape(0.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LoeweAnthracite, sharp)
            .border(1.dp, LoeweHairline, sharp)
            .clickable(enabled = entry.isContainer, onClick = onOpenFolder)
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(LoeweGraphite, sharp)
                    .border(
                        width = 1.dp,
                        color = if (entry.isContainer) LoeweIceBlue.copy(alpha = 0.55f) else LoeweHairline,
                        shape = sharp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (entry.isContainer) {
                    Sl420DlnaEntryIcon(
                        isContainer = true,
                        mimeType = entry.mimeType,
                        color = LoeweIceBlue,
                    )
                } else {
                    val entryKind = remember(entry.mimeType, entry.mediaClass, entry.streamUrl, entry.title) {
                        LoeweMediaCoverResolver.detectMediaKind(
                            mimeType = entry.mimeType,
                            mediaClass = entry.mediaClass,
                            uriOrFileName = entry.streamUrl ?: entry.title,
                        )
                    }
                    val directThumb = entry.thumbnailUrl?.takeIf { it.isNotBlank() }
                        ?: LoeweMediaCoverResolver.deriveMediaServerArtworkUrl(entry.streamUrl)
                        ?: if (entryKind == OledMediaKind.IMAGE) entry.streamUrl else null
                    AssistOledArtworkBox(
                        directImageUrl = directThumb,
                        radioSongQuery = null,
                        mediaKind = entryKind,
                        mediaLookupTitle = if (entryKind == OledMediaKind.IMAGE) null else entry.title,
                        contentDescription = entry.title,
                        modifier = Modifier.size(42.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = LoewePlatinum,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(
                        iterations = Int.MAX_VALUE,
                        repeatDelayMillis = 2_600,
                        initialDelayMillis = 1_600,
                        velocity = 34.dp,
                    ),
                )
                val meta = listOfNotNull(
                    entry.duration.takeIf { it.isNotBlank() && it != "0:00:00" },
                    entry.mimeType.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweSilver,
                        maxLines = 1,
                    )
                }
            }

            if (entry.isContainer) {
                Text(
                    text = "▸",
                    style = MaterialTheme.typography.titleMedium,
                    color = LoeweIceBlue,
                )
            }
        }

        if (!entry.isContainer && !entry.streamUrl.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = LoeweGraphite)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Sl420SecondaryButton(
                    text = playOnPhoneLabel,
                    onClick = onPlayOnPhone,
                    modifier = Modifier.weight(1f),
                )
                Sl420PrimaryButton(
                    text = if (targetRendererName != null) "$castToTvLabel ($targetRendererName)" else castToTvLabel,
                    enabled = targetRendererName != null,
                    onClick = onCastToRenderer,
                    modifier = Modifier.weight(1.3f),
                )
            }
        }
    }
}

/**
 * Einheitliche, geradlinige Loewe-os4-Vektor-Symbole für DLNA-Ordner, Videos, Audio & Fotos
 * (ersetzt uneinheitliche System-Emojis wie 📁).
 */
@Composable
private fun Sl420DlnaEntryIcon(
    isContainer: Boolean,
    mimeType: String,
    color: Color,
) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Square, join = StrokeJoin.Miter)

        when {
            isContainer -> {
                // Scharfkantiges Loewe-Ordner-Symbol (Tab oben links + klarer Rahmen)
                val folderPath = Path().apply {
                    moveTo(w * 0.08f, h * 0.20f)
                    lineTo(w * 0.42f, h * 0.20f)
                    lineTo(w * 0.50f, h * 0.30f)
                    lineTo(w * 0.92f, h * 0.30f)
                    lineTo(w * 0.92f, h * 0.82f)
                    lineTo(w * 0.08f, h * 0.82f)
                    close()
                }
                drawPath(folderPath, color = color, style = stroke)
                drawLine(
                    color = color.copy(alpha = 0.7f),
                    start = Offset(w * 0.08f, h * 0.42f),
                    end = Offset(w * 0.92f, h * 0.42f),
                    strokeWidth = w * 0.065f,
                )
            }
            mimeType.startsWith("audio/", ignoreCase = true) -> {
                // Minimalistische 4-Balken-Audio-Grafik im SL420-Stil
                val barW = w * 0.11f
                val bars = listOf(
                    0.20f to 0.45f,
                    0.40f to 0.78f,
                    0.60f to 0.58f,
                    0.80f to 0.36f,
                )
                bars.forEach { (cx, frac) ->
                    val bh = h * frac
                    drawRect(
                        color = color,
                        topLeft = Offset(w * cx - barW / 2f, h * 0.84f - bh),
                        size = Size(barW, bh),
                    )
                }
            }
            mimeType.startsWith("image/", ignoreCase = true) -> {
                // Geradliniger Bildrahmen mit Bergkontur & Lichtpunkt
                drawRect(
                    color = color,
                    topLeft = Offset(w * 0.10f, h * 0.18f),
                    size = Size(w * 0.80f, h * 0.64f),
                    style = stroke,
                )
                val mountain = Path().apply {
                    moveTo(w * 0.16f, h * 0.74f)
                    lineTo(w * 0.42f, h * 0.46f)
                    lineTo(w * 0.60f, h * 0.64f)
                    lineTo(w * 0.72f, h * 0.52f)
                    lineTo(w * 0.84f, h * 0.74f)
                }
                drawPath(mountain, color = color, style = stroke)
                drawCircle(color = color, radius = w * 0.065f, center = Offset(w * 0.68f, h * 0.34f))
            }
            else -> {
                // Scharfkantiger 16:9-Video-Rahmen mit zentriertem Play-Dreieck
                drawRect(
                    color = color,
                    topLeft = Offset(w * 0.08f, h * 0.20f),
                    size = Size(w * 0.84f, h * 0.60f),
                    style = stroke,
                )
                val play = Path().apply {
                    moveTo(w * 0.42f, h * 0.36f)
                    lineTo(w * 0.66f, h * 0.50f)
                    lineTo(w * 0.42f, h * 0.64f)
                    close()
                }
                drawPath(play, color = color)
            }
        }
    }
}
