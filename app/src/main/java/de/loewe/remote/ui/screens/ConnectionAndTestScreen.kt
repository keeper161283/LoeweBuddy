package de.loewe.remote.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import de.loewe.remote.BuildConfig
import de.loewe.remote.data.epg.LoeweEpgSource
import de.loewe.remote.data.persistence.AssistOledContent
import de.loewe.remote.data.persistence.AssistSeasonAnimation
import de.loewe.remote.data.persistence.AssistSkinMode
import de.loewe.remote.data.soap.AccessStatus
import de.loewe.remote.data.soap.LoeweHttpProtocol
import de.loewe.remote.data.soap.LoeweSoapConfig
import de.loewe.remote.ui.components.LoeweBuddyLoadingBar
import de.loewe.remote.ui.components.Sl420Badge
import de.loewe.remote.ui.components.Sl420ChannelLogoEditorDialog
import de.loewe.remote.ui.components.Sl420CheckboxRow
import de.loewe.remote.ui.components.Sl420DeviceModelEditorDialog
import de.loewe.remote.ui.components.Sl420HorizontalScrollableRow
import de.loewe.remote.ui.components.Sl420KeyValueRow
import de.loewe.remote.ui.components.Sl420LocalizationEditorDialog
import de.loewe.remote.ui.components.Sl420MenuRibbonRow
import de.loewe.remote.ui.components.Sl420PrimaryButton
import de.loewe.remote.ui.components.Sl420RibbonChip
import de.loewe.remote.ui.components.Sl420SecondaryButton
import de.loewe.remote.ui.components.Sl420Slider
import de.loewe.remote.ui.components.Sl420Tile
import de.loewe.remote.ui.components.Sl420WakeOnLanBanner
import de.loewe.remote.ui.components.TvAppLogoIcon
import de.loewe.remote.ui.components.pairingStatusColors
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.i18n.LoeweAppLanguage
import de.loewe.remote.ui.state.LoeweRemoteUiState
import de.loewe.remote.ui.state.QuickTestEntry
import de.loewe.remote.ui.state.QuickTestStatus
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweAmberContainer
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweElevated
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweEmeraldContainer
import de.loewe.remote.ui.theme.LoeweFocusWhite
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweIceBlueContainer
import de.loewe.remote.ui.theme.LoeweMuted
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweRedContainer
import de.loewe.remote.ui.theme.LoeweSilver

@Composable
fun ConnectionAndTestScreen(
    uiState: LoeweRemoteUiState,
    onSendWakeOnLan: () -> Unit,
    onUpdateTvIp: (String) -> Unit,
    onUpdateDeviceName: (String) -> Unit,
    onProbeDevice: () -> Unit,
    onRequestPairing: () -> Unit,
    onResetPairing: () -> Unit,
    onRunQuickDiagnostics: () -> Unit,
    onTestStatus: () -> Unit,
    onTestVolumes: () -> Unit,
    onTestInfoKey: () -> Unit,
    onUpdateProtocol: (LoeweHttpProtocol) -> Unit,
    onUpdateNamespace: (String) -> Unit,
    onToggleExperimentalTimers: (Boolean) -> Unit,
    onToggleHideDiagnostics: (Boolean) -> Unit = {},
    onToggleHideTvAppsSection: (Boolean) -> Unit = {},
    onToggleTvAppHidden: (appId: String, hidden: Boolean) -> Unit = { _, _ -> },
    onSaveMobileRecording: (email: String, pin: String) -> Unit = { _, _ -> },
    onSaveEpgCacheLimits: (maxChannels: Int, maxMb: Int, hours: Int) -> Unit = { _, _, _ -> },
    onSaveEpgSource: (LoeweEpgSource) -> Unit = {},
    onSaveUiScaleFactor: (Float) -> Unit = {},
    onSaveAppLanguage: (LoeweAppLanguage) -> Unit = {},
    localizationOverrides: Map<String, String> = emptyMap(),
    onSaveLocalizationOverride: (key: String, value: String) -> Unit = { _, _ -> },
    onImportLocalizationOverrides: (Map<String, String>) -> Unit = {},
    onResetLocalizationOverrides: () -> Unit = {},
    onSaveAssistSkin: (AssistSkinMode) -> Unit = {},
    onSaveAssistOledContent: (AssistOledContent) -> Unit = {},
    onSaveAppAccentColor: (de.loewe.remote.data.persistence.AssistOledAccent) -> Unit = {},
    onSaveAssistOledSlotConfig: (List<de.loewe.remote.data.persistence.OledSlotItem>, de.loewe.remote.data.persistence.OledArtworkMode, de.loewe.remote.data.persistence.OledArtworkLayout, de.loewe.remote.data.persistence.OledDisplaySize, Boolean, de.loewe.remote.data.persistence.OledBarMode, Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onSaveAssistOledDisplayConfig: (AssistOledContent, de.loewe.remote.data.persistence.AssistOledAccent, Boolean, Boolean, Boolean, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    onSaveAssistOledSeasonsEnabled: (Boolean) -> Unit = {},
    onTriggerAssistSeasonTest: (AssistSeasonAnimation) -> Unit = {},
    onSaveUiVisualStyle: (de.loewe.remote.data.persistence.UiVisualStyle) -> Unit = {},
    onUnlockSecretOptions: () -> Unit = {},
    onSetShowLoeweBrandWordmark: (Boolean) -> Unit = {},
    onSaveAudioOnlyConfig: (de.loewe.remote.data.persistence.AudioOnlyMode, String) -> Unit = { _, _ -> },
    onSaveWidgetConfig: (de.loewe.remote.data.persistence.WidgetLayoutMode, de.loewe.remote.data.persistence.WidgetSlotFunction, de.loewe.remote.data.persistence.WidgetSlotFunction, List<de.loewe.remote.data.persistence.WidgetSlotFunction>) -> Unit = { _, _, _, _ -> },
    onSaveRestApiConfig: (Boolean, Int, String) -> Unit = { _, _, _ -> },
    onSaveDlnaDmsName: (String) -> Unit = {},
    onClearEpgCache: () -> Unit = {},
    onSaveCustomLogoUri: (channelName: String, uri: Uri) -> Unit = { _, _ -> },
    onSaveCustomLogoUrl: (channelName: String, imageUrl: String) -> Unit = { _, _ -> },
    onRemoveCustomLogo: (channelNameOrKey: String) -> Unit = {},
    onClearAllCustomLogos: () -> Unit = {},
    onSaveCustomDeviceImageUri: (modelName: String, uri: Uri) -> Unit = { _, _ -> },
    onSaveCustomDeviceImageUrl: (modelName: String, imageUrl: String) -> Unit = { _, _ -> },
    onRemoveCustomDeviceImage: (modelNameOrKey: String) -> Unit = {},
    onClearAllCustomDeviceImages: () -> Unit = {},
    onClearError: () -> Unit,
    onResetAppCompletely: () -> Unit = {},
    onOpenDiagnostics: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalLoeweStrings.current
    var ipInput by rememberSaveable { mutableStateOf(uiState.settings.effectiveTvIp) }
    var deviceNameInput by rememberSaveable { mutableStateOf(uiState.settings.deviceName) }
    var dmsNameInput by rememberSaveable { mutableStateOf(uiState.settings.dlnaDmsName.ifBlank { uiState.localMediaServerName }) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var showLogoEditor by rememberSaveable { mutableStateOf(false) }
    var showDeviceEditor by rememberSaveable { mutableStateOf(false) }
    var showLocalizationEditor by rememberSaveable { mutableStateOf(false) }
    var showImpressumDialog by rememberSaveable { mutableStateOf(false) }
    var showAppResetConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var previewSeasonDialog by remember { mutableStateOf<AssistSeasonAnimation?>(null) }
    val hideDiagnostics = uiState.settings.hideDiagnosticsUi

    if (showAppResetConfirmDialog) {
        LoeweAppResetConfirmDialog(
            language = uiState.settings.appLanguage,
            onConfirm = {
                showAppResetConfirmDialog = false
                onResetAppCompletely()
            },
            onDismiss = { showAppResetConfirmDialog = false },
        )
    }

    previewSeasonDialog?.let { pickedSeason ->
        AssistSeasonPreviewDialog(
            season = pickedSeason,
            onPlayOnAssistMedia = onTriggerAssistSeasonTest,
            onDismiss = { previewSeasonDialog = null },
        )
    }

    if (showImpressumDialog) {
        LoeweInfoAndImpressumDialog(
            onDismiss = { showImpressumDialog = false },
        )
    }

    if (showLocalizationEditor) {
        Sl420LocalizationEditorDialog(
            language = uiState.settings.appLanguage,
            overrides = localizationOverrides,
            onSaveOverride = onSaveLocalizationOverride,
            onImportOverrides = onImportLocalizationOverrides,
            onResetAll = onResetLocalizationOverrides,
            onDismiss = { showLocalizationEditor = false },
        )
    }

    if (showLogoEditor) {
        Sl420ChannelLogoEditorDialog(
            channels = uiState.channels.items,
            customLogos = uiState.customChannelLogos,
            onPickLocalImage = onSaveCustomLogoUri,
            onSaveImageUrl = onSaveCustomLogoUrl,
            onRemoveCustomLogo = onRemoveCustomLogo,
            onClearAllCustomLogos = onClearAllCustomLogos,
            onDismiss = { showLogoEditor = false },
        )
    }

    if (showDeviceEditor) {
        Sl420DeviceModelEditorDialog(
            savedProfiles = uiState.settings.tvProfiles,
            customImages = uiState.customDeviceImages,
            onPickLocalImage = onSaveCustomDeviceImageUri,
            onSaveImageUrl = onSaveCustomDeviceImageUrl,
            onRemoveCustomImage = onRemoveCustomDeviceImage,
            onClearAllCustomImages = onClearAllCustomDeviceImages,
            onDismiss = { showDeviceEditor = false },
        )
    }

    LaunchedEffect(uiState.settings.activeTvId, uiState.isInitialized) {
        if (uiState.settings.effectiveTvIp.isNotBlank() || uiState.settings.activeTvId != null) {
            ipInput = uiState.settings.effectiveTvIp
        }
    }
    LaunchedEffect(uiState.isInitialized, uiState.settings.deviceName, uiState.settings.dlnaDmsName, uiState.localMediaServerName) {
        if (uiState.isInitialized) {
            if (uiState.settings.deviceName.isNotBlank()) {
                deviceNameInput = uiState.settings.deviceName
            }
            val effectiveDms = uiState.settings.dlnaDmsName.ifBlank { uiState.localMediaServerName }
            if (effectiveDms.isNotBlank()) {
                dmsNameInput = effectiveDms
            }
        }
    }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LoeweFocusWhite,
        unfocusedBorderColor = LoeweHairline,
        focusedLabelColor = LoeweFocusWhite,
        unfocusedLabelColor = LoeweSilver,
        focusedTextColor = LoewePlatinum,
        unfocusedTextColor = LoewePlatinum,
        cursorColor = LoeweFocusWhite,
        focusedContainerColor = LoeweGraphite,
        unfocusedContainerColor = LoeweGraphite,
    )

    var selectedCategory by rememberSaveable { mutableStateOf(SetupSectionCategory.UI) }
    val showUiSection = selectedCategory == SetupSectionCategory.UI
    val showComfortSection = selectedCategory == SetupSectionCategory.COMFORT
    val showMediaSection = selectedCategory == SetupSectionCategory.MEDIA
    val showDiagSection = selectedCategory == SetupSectionCategory.DIAGNOSTICS
    val showInfoSection = selectedCategory == SetupSectionCategory.INFO

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LoeweObsidian),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (uiState.isBusy || uiState.isRunningQuickTests) {
            item(key = "progress") {
                LoeweBuddyLoadingBar(compact = true)
            }
        }

        if (uiState.showWakeOnLanHint) {
            item(key = "wol") {
                Sl420WakeOnLanBanner(
                    macAddress = uiState.deviceData?.macAddress?.ifBlank { uiState.settings.effectiveMacAddress }
                        ?: uiState.settings.effectiveMacAddress,
                    onSendWakeOnLan = onSendWakeOnLan,
                )
            }
        }

        // Thematischer Schnellfilter für das Setup-Menü (lokalisiert in allen 6 Sprachen)
        val appLang = uiState.settings.appLanguage
        item(key = "setup_category_bar") {
            Sl420HorizontalScrollableRow {
                SetupSectionCategory.entries.forEach { cat ->
                    Sl420RibbonChip(
                        label = cat.localizedLabel(appLang),
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                    )
                }
            }
        }

        // =====================================================================
        // 1. OBERFLÄCHE & BEDIENUNG (ALLE UI-THEMEN ZUSAMMEN)
        // =====================================================================
        if (showUiSection) {
            item(key = "section_header_ui") {
                val (hdrTitle, hdrSub) = setupSectionText(SetupSectionCategory.UI, appLang)
                SetupSectionHeader(title = hdrTitle, subtitle = hdrSub)
            }

            // 1a. Mehrsprachigkeit (DE, EN, ES, FR, IT, JA) + Lokalisierungseditor & Export
            item(key = "app_language_settings") {
                val currentLang = uiState.settings.appLanguage
                Sl420Tile(
                    title = strings.setupLanguageTitle,
                    subtitle = strings.setupLanguageSubtitle,
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (localizationOverrides.isNotEmpty()) {
                                Sl420Badge(
                                    text = "${localizationOverrides.size} EIGEN",
                                    accent = LoeweEmerald,
                                    container = LoeweEmeraldContainer,
                                )
                            }
                            Sl420Badge(
                                text = currentLang.code.uppercase(),
                                accent = LoeweIceBlue,
                                container = LoeweIceBlueContainer,
                            )
                        }
                    },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LoeweAppLanguage.entries.chunked(3).forEach { rowLangs ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                rowLangs.forEach { lang ->
                                    Sl420SelectableChip(
                                        label = lang.nativeLabel,
                                        selected = currentLang == lang,
                                        onClick = { onSaveAppLanguage(lang) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(3 - rowLangs.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Sl420SecondaryButton(
                        text = "Lokalisierungs-Editor & JSON-Export",
                        accentColor = LoeweIceBlue,
                        onClick = { showLocalizationEditor = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 1b. Größe der Bedienelemente (UI-Skalierung — flüssiges Ziehen, Speichern beim Loslassen)
            item(key = "ui_scale_settings") {
                val savedScale = uiState.settings.uiScaleFactor.coerceIn(0.80f, 1.35f)
                var pendingScale by remember { androidx.compose.runtime.mutableFloatStateOf(savedScale) }
                LaunchedEffect(savedScale) {
                    pendingScale = savedScale
                }
                val pct = (pendingScale * 100f).toInt()
                Sl420Tile(
                    title = strings.setupScaleTitle,
                    subtitle = strings.setupScaleSubtitle,
                    trailing = {
                        Sl420Badge(
                            text = "$pct %",
                            accent = LoeweIceBlue,
                            container = LoeweIceBlueContainer,
                        )
                    },
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                    ) {
                        val presets = listOf(
                            0.85f to strings.setupScaleCompact,
                            1.00f to strings.setupScaleStandard,
                            1.15f to strings.setupScaleLarge,
                            1.30f to strings.setupScaleExtraLarge,
                        )
                        presets.forEach { (factor, label) ->
                            val isSelected = kotlin.math.abs(pendingScale - factor) < 0.03f
                            Sl420SelectableChip(
                                label = label,
                                selected = isSelected,
                                onClick = {
                                    pendingScale = factor
                                    onSaveUiScaleFactor(factor)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Sl420Slider(
                        value = pendingScale,
                        valueRange = 0.80f..1.35f,
                        onValueChange = { raw ->
                            pendingScale = raw.coerceIn(0.80f, 1.35f)
                        },
                        onValueChangeFinished = {
                            val snapped = (kotlin.math.round(pendingScale * 20f) / 20f).coerceIn(0.80f, 1.35f)
                            pendingScale = snapped
                            onSaveUiScaleFactor(snapped)
                        },
                        activeColor = LoeweIceBlue,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 1b-2. App-weite Akzentfarbe (gilt für alle Menüs, Kacheln, Tabs, Regler & das Assist-Media-OLED)
            item(key = "app_accent_color_settings") {
                val activeAccent = uiState.settings.assistOledAccent
                Sl420Tile(
                    title = when (appLang) {
                        LoeweAppLanguage.DE -> "App-Akzentfarbe (Design)"
                        LoeweAppLanguage.EN -> "App Accent Color (Theme)"
                        LoeweAppLanguage.ES -> "Color de acento de la app"
                        LoeweAppLanguage.FR -> "Couleur d’accent de l’app"
                        LoeweAppLanguage.IT -> "Colore di accento dell’app"
                        LoeweAppLanguage.NL -> "App-accentkleur (thema)"
                        LoeweAppLanguage.JA -> "アプリのアクセントカラー"
                    },
                    subtitle = when (appLang) {
                        LoeweAppLanguage.DE -> "Gilt einheitlich für die gesamte App: Menübänder, Kachel-Markierungen, Schieberegler, Badges und das Assist-Media-OLED."
                        LoeweAppLanguage.EN -> "Applies across the entire app: ribbons, active tiles, sliders, badges, and the Assist Media OLED."
                        LoeweAppLanguage.ES -> "Se aplica a toda la app: pestañas, botones activos, controles y la pantalla OLED Assist Media."
                        LoeweAppLanguage.FR -> "S’applique à toute l’application : onglets, boutons actifs, curseurs et écran OLED Assist Media."
                        LoeweAppLanguage.IT -> "Si applica a tutta l’app: schede, pulsanti attivi, cursori e display OLED Assist Media."
                        LoeweAppLanguage.NL -> "Geldt voor de hele app: tabbladen, actieve knoppen, schuifregelaars en het Assist Media OLED."
                        LoeweAppLanguage.JA -> "タブ、ボタン、スライダー、Assist Media OLED などアプリ全体に適用されます。"
                    },
                    infoHelp = "App-Akzentfarbe (Loewe-os4 Design)" to (
                        "• Die gewählte Akzentfarbe steuert sofort das gesamte Erscheinungsbild von Loewe Buddy (aktive Tabs, Markierungsbalken, Schieberegler, Status-Badges und das Assist-Media-OLED).\n\n" +
                            "• Die dunkle Loewe-os4-Obsidian-Grundfläche und der hohe Kontrast bleiben in allen 6 Farbwelten erhalten.\n\n" +
                            "• Standard ist Eisblau (Loewe-os4 Original-Akzent)."
                        ),
                    trailing = {
                        Sl420Badge(
                            text = activeAccent.label.uppercase(),
                            accent = androidx.compose.ui.graphics.Color(activeAccent.appAccentArgb),
                            container = androidx.compose.ui.graphics.Color(activeAccent.appContainerArgb),
                        )
                    },
                ) {
                    de.loewe.remote.data.persistence.AssistOledAccent.entries.chunked(2).forEach { rowAccents ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                        ) {
                            rowAccents.forEach { accent ->
                                val isSelected = activeAccent == accent
                                val swatchColor = androidx.compose.ui.graphics.Color(accent.appAccentArgb)
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(
                                            if (isSelected) androidx.compose.ui.graphics.Color(accent.appContainerArgb) else LoeweGraphite,
                                            androidx.compose.ui.graphics.RectangleShape,
                                        )
                                        .border(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) swatchColor else LoeweHairline,
                                            shape = androidx.compose.ui.graphics.RectangleShape,
                                        )
                                        .clickable { onSaveAppAccentColor(accent) }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .background(swatchColor, androidx.compose.ui.graphics.RectangleShape)
                                            .border(
                                                1.dp,
                                                LoewePlatinum.copy(alpha = 0.65f),
                                                androidx.compose.ui.graphics.RectangleShape,
                                            ),
                                    )
                                    Text(
                                        text = accent.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) LoewePlatinum else LoeweSilver,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }

            // 1c. Assist-Design (4 originalgetreue Loewe Skins inkl. Assist Media OLED, Assist Easy & Loewe Remote SL7)
            item(key = "assist_skin_settings") {
                val currentSkin = uiState.settings.assistSkin
                val currentOled = uiState.settings.assistOledContent
                val skinBadge = when (currentSkin) {
                    AssistSkinMode.CLASSIC_ASSIST -> "CLASSIC"
                    AssistSkinMode.ASSIST_MEDIA -> "OLED"
                    AssistSkinMode.ASSIST_EASY -> "EASY"
                    AssistSkinMode.LOEWE_REMOTE_SL7 -> "SL7"
                }
                Sl420Tile(
                    title = when (appLang) {
                        LoeweAppLanguage.DE -> "Assist-Design & Fernbedienungs-Skin"
                        LoeweAppLanguage.EN -> "Assist Design & Remote Skin"
                        LoeweAppLanguage.ES -> "Diseño Assist y skin de mando"
                        LoeweAppLanguage.FR -> "Design Assist & skin télécommande"
                        LoeweAppLanguage.IT -> "Design Assist e skin telecomando"
                        LoeweAppLanguage.NL -> "Assist-design & afstandsbediening"
                        LoeweAppLanguage.JA -> "Assist デザイン・リモコンスキン"
                    },
                    subtitle = when (appLang) {
                        LoeweAppLanguage.DE -> "Wähle zwischen Classic Assist, Assist Media (OLED), Assist Easy und Loewe Remote (SL7)."
                        LoeweAppLanguage.EN -> "Choose between Classic Assist, Assist Media (OLED), Assist Easy, and Loewe Remote (SL7)."
                        LoeweAppLanguage.ES -> "Elige entre Classic Assist, Assist Media (OLED), Assist Easy y Loewe Remote (SL7)."
                        LoeweAppLanguage.FR -> "Choisis entre Classic Assist, Assist Media (OLED), Assist Easy et Loewe Remote (SL7)."
                        LoeweAppLanguage.IT -> "Scegli tra Classic Assist, Assist Media (OLED), Assist Easy e Loewe Remote (SL7)."
                        LoeweAppLanguage.NL -> "Kies tussen Classic Assist, Assist Media (OLED), Assist Easy en Loewe Remote (SL7)."
                        LoeweAppLanguage.JA -> "Classic Assist・Assist Media (OLED)・Assist Easy・Loewe Remote (SL7) から選択します。"
                    },
                    trailing = {
                        Sl420Badge(
                            text = skinBadge,
                            accent = LoeweIceBlue,
                            container = LoeweIceBlueContainer,
                        )
                    },
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Sl420SelectableChip(
                            label = "Classic Assist",
                            selected = currentSkin == AssistSkinMode.CLASSIC_ASSIST,
                            onClick = { onSaveAssistSkin(AssistSkinMode.CLASSIC_ASSIST) },
                            modifier = Modifier.weight(1f),
                        )
                        Sl420SelectableChip(
                            label = "Assist Media (OLED)",
                            selected = currentSkin == AssistSkinMode.ASSIST_MEDIA,
                            onClick = { onSaveAssistSkin(AssistSkinMode.ASSIST_MEDIA) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Sl420SelectableChip(
                            label = "Assist Easy",
                            selected = currentSkin == AssistSkinMode.ASSIST_EASY,
                            onClick = { onSaveAssistSkin(AssistSkinMode.ASSIST_EASY) },
                            modifier = Modifier.weight(1f),
                        )
                        Sl420SelectableChip(
                            label = "Loewe Remote (SL7)",
                            selected = currentSkin == AssistSkinMode.LOEWE_REMOTE_SL7,
                            onClick = { onSaveAssistSkin(AssistSkinMode.LOEWE_REMOTE_SL7) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (currentSkin == AssistSkinMode.ASSIST_MEDIA) {
                        Spacer(modifier = Modifier.height(10.dp))
                        AssistMediaOledEditorSection(
                            uiState = uiState,
                            onSaveAssistOledSlotConfig = onSaveAssistOledSlotConfig,
                        )

                        if (uiState.settings.secretOptionsUnlocked) {
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider(color = LoeweHairline)
                            Spacer(modifier = Modifier.height(8.dp))

                            val autoDetectedSeason = remember { AssistSeasonAnimation.detectForDate() }
                            Sl420CheckboxRow(
                                label = "Saison-Animationen im OLED aktivieren (Secret)",
                                subtitle = "Kurze Animationen & 10 Display-Interaktionen je Saison (aktuell: ${autoDetectedSeason.label})",
                                checked = uiState.settings.assistOledSeasonsEnabled,
                                onCheckedChange = onSaveAssistOledSeasonsEnabled,
                            )

                            // Direkte Testoptionen für Saison- & Fest-Animationen nur bei aktiver Secret- & Diagnoseansicht
                            if (!uiState.settings.hideDiagnosticsUi) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "JAHRESZEITEN TESTEN (SECRET · DIAGNOSE)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LoeweIceBlue,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val fourSeasons = remember { AssistSeasonAnimation.entries.filterNot { it.isGlobalFestival } }
                                fourSeasons.chunked(2).forEach { rowSeasons ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                                    ) {
                                        rowSeasons.forEach { season ->
                                            Sl420SelectableChip(
                                                label = season.label,
                                                selected = season == autoDetectedSeason && uiState.settings.assistOledSeasonsEnabled,
                                                onClick = { previewSeasonDialog = season },
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "WELTWEITE FESTE & EREIGNISSE TESTEN (SECRET · DIAGNOSE)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LoeweIceBlue,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val globalFestivals = remember { AssistSeasonAnimation.entries.filter { it.isGlobalFestival } }
                                globalFestivals.chunked(2).forEach { rowFestivals ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                                    ) {
                                        rowFestivals.forEach { season ->
                                            Sl420SelectableChip(
                                                label = season.label,
                                                selected = season == autoDetectedSeason && uiState.settings.assistOledSeasonsEnabled,
                                                onClick = { previewSeasonDialog = season },
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                            )
                                        }
                                        if (rowFestivals.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }
                        }
                    }
                }
            }

            // 1c-1. Hinweis-Icons & Animationen (eigenständiges UI-Tile, getrennt von den Skin-Einstellungen)
            item(key = "ui_visual_style_settings") {
                Sl420Tile(
                    title = "Hinweis-Icons & Animationen",
                    subtitle = "Wähle zwischen dem animierten Loewe-Buddy-Maskottchen und schlichten Loewe-os4-Geometrie-Animationen.",
                    infoHelp = "Hinweis-Icons & Stil-Modus" to (
                        "• Loewe Buddy: Zeigt kontextuelle animierte Buddy-Figuren in Ladebalken, Benachrichtigungen und Popups (schraubend bei Arbeit, Daumen hoch bei OK, Hinweiszeichen bei Warnungen, traurig bei Fehlern).\n\n" +
                            "• Schlicht (Loewe-os4): Ersetzt das Maskottchen durch minimalistische, scharfkantige Loewe-os4-Geometrie-Indikatoren – ideal für einen puristischen Look im Wohnzimmer.\n\n" +
                            "• Die Auswahl wirkt sofort appweit auf alle Status-Popups, Meldungen und Ladeanzeigen."
                        ),
                    trailing = {
                        Sl420Badge(
                            text = if (uiState.settings.uiVisualStyle == de.loewe.remote.data.persistence.UiVisualStyle.LOEWE_MINIMAL) {
                                "LOEWE-OS4"
                            } else {
                                "BUDDY"
                            },
                            accent = LoeweIceBlue,
                            container = LoeweIceBlueContainer,
                        )
                    },
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                    ) {
                        Sl420SelectableChip(
                            label = "Loewe Buddy",
                            selected = uiState.settings.uiVisualStyle == de.loewe.remote.data.persistence.UiVisualStyle.BUDDY,
                            onClick = { onSaveUiVisualStyle(de.loewe.remote.data.persistence.UiVisualStyle.BUDDY) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        Sl420SelectableChip(
                            label = "Schlicht (Loewe-os4)",
                            selected = uiState.settings.uiVisualStyle == de.loewe.remote.data.persistence.UiVisualStyle.LOEWE_MINIMAL,
                            onClick = { onSaveUiVisualStyle(de.loewe.remote.data.persistence.UiVisualStyle.LOEWE_MINIMAL) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(
                            de.loewe.remote.ui.components.LoeweBuddyMood.WORKING to "Arbeit",
                            de.loewe.remote.ui.components.LoeweBuddyMood.SUCCESS to "OK",
                            de.loewe.remote.ui.components.LoeweBuddyMood.WARNING to "Hinweis",
                            de.loewe.remote.ui.components.LoeweBuddyMood.ERROR to "Fehler",
                        ).forEach { (mood, caption) ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                de.loewe.remote.ui.components.LoeweBuddyNotificationAvatar(
                                    mood = mood,
                                    size = 34.dp,
                                )
                                Text(
                                    text = caption,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LoeweSilver,
                                )
                            }
                        }
                    }
                }
            }
        }

        // =====================================================================
        // 1B. KOMFORT, WIDGET & HAUSAUTOMATISIERUNG (REST-API IMMER SICHTBAR)
        // =====================================================================
        if (showComfortSection) {
            item(key = "section_header_comfort") {
                val (hdrTitle, hdrSub) = setupSectionText(SetupSectionCategory.COMFORT, appLang)
                SetupSectionHeader(title = hdrTitle, subtitle = hdrSub)
            }

            // 1c-2. Audio-Only / Bild aus Makro-Konfiguration
            item(key = "audio_only_macro_settings") {
                val curMode = uiState.settings.audioOnlyMode
                var macroDraft by rememberSaveable(uiState.settings.audioOnlyMacroCsv) {
                    mutableStateOf(uiState.settings.audioOnlyMacroCsv)
                }
                Sl420Tile(
                    title = "Bild aus / Audio-Only",
                    subtitle = "Automatisch modusabhängig nach 63 lang: TV (11× 33), DR+ (9× 33), DLNA & Radio (7× 33) – alternativ eigenes RC-Makro.",
                    infoHelp = "Bild aus / Audio-Only & Loewe RC-Code-Tabelle" to (
                        "Schaltet das TV-Display ab, während der Ton weiterläuft (z. B. Musik, Radio oder DLNA). Vor der Sequenz sendet die App einen langen Druck auf 63 (BACK/END) – dadurch werden alle offenen Einblendungen zuverlässig geschlossen, ohne im menüfreien Kontext ein Menü zu öffnen.\n\n" +
                            "MODI:\n" +
                            "• Menü-Makro (automatisch nach Wiedergabeart):\n" +
                            "  – TV-Betrieb: 63 lang → 11 (MENU) → 11× 33 (RUNTER) → 38 (OK)\n" +
                            "  – DR+-Wiedergabe: 63 lang → 11 (MENU) → 9× 33 (RUNTER) → 38 (OK)\n" +
                            "  – DLNA-Betrieb: 63 lang → 11 (MENU) → 7× 33 (RUNTER) → 38 (OK)\n" +
                            "  – Radio & Internetradio: direkt 11 (MENU) → 7× 33 (RUNTER) → 38 (OK) (ohne 63, damit der Radioplayer aktiv bleibt)\n" +
                            "• Radio (RC 73): Wechselt direkt in den Radiomodus.\n" +
                            "• Grün (RC 26): Löst bei manchen Chassis/Firmware-Ständen direkt Bild-Aus aus.\n" +
                            "• Eigenes RC-Makro: Beliebige Komma-getrennte RC-Codes bis 24 Schritte (z. B. 11,33,33,33,33,33,33,33,33,33,38).\n\n" +
                            "LOEWE RC-CODE-TABELLE (SL3xx / SL4xx / SL5xx):\n" +
                            "11 = MENU  ·  12 = POWER  ·  13 = MUTE\n" +
                            "15 = EPG   ·  16 = RECHTS ·  17 = LINKS\n" +
                            "20 = VOL-  ·  21 = VOL+   ·  22 = TV EIN\n" +
                            "23 = CH-   ·  24 = CH+    ·  25 = TV AUS\n" +
                            "26 = GRÜN  ·  27 = ROT    ·  32 = HOCH\n" +
                            "33 = RUNTER·  35 = BILD   ·  38 = OK\n" +
                            "40 = BLAU  ·  43 = GELB   ·  49 = HOME\n" +
                            "63 = END   ·  64 = TON    ·  65 = BACK\n" +
                            "72 = TV    ·  73 = RADIO  ·  79 = INFO\n" +
                            "88 = PIP   ·  91 = TIMER/DR+\n" +
                            "119–122 = HDMI 1–4\n\n" +
                            "Tipp: Display am TV durch beliebige Navigationstaste (z. B. OK oder BACK) wieder einschalten; V+/V- lässt das Bild dunkel."
                        ),
                    trailing = {
                        Sl420Badge(
                            text = when (curMode) {
                                de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU -> "BILD AUS"
                                de.loewe.remote.data.persistence.AudioOnlyMode.RADIO_DIRECT -> "RADIO"
                                de.loewe.remote.data.persistence.AudioOnlyMode.GREEN_SCREEN_OFF -> "GRÜN"
                                de.loewe.remote.data.persistence.AudioOnlyMode.CUSTOM_RC_MACRO -> "MAKRO"
                            },
                            accent = LoeweEmerald,
                        )
                    },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Sl420SelectableChip(
                                label = "Menü-Makro",
                                selected = curMode == de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
                                onClick = {
                                    onSaveAudioOnlyConfig(
                                        de.loewe.remote.data.persistence.AudioOnlyMode.TV_SCREEN_OFF_MENU,
                                        macroDraft,
                                    )
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                            Sl420SelectableChip(
                                label = "Radio (RC 73)",
                                selected = curMode == de.loewe.remote.data.persistence.AudioOnlyMode.RADIO_DIRECT,
                                onClick = {
                                    onSaveAudioOnlyConfig(
                                        de.loewe.remote.data.persistence.AudioOnlyMode.RADIO_DIRECT,
                                        macroDraft,
                                    )
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Sl420SelectableChip(
                                label = "Grün (RC 26)",
                                selected = curMode == de.loewe.remote.data.persistence.AudioOnlyMode.GREEN_SCREEN_OFF,
                                onClick = {
                                    onSaveAudioOnlyConfig(
                                        de.loewe.remote.data.persistence.AudioOnlyMode.GREEN_SCREEN_OFF,
                                        macroDraft,
                                    )
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                            Sl420SelectableChip(
                                label = "Eigenes Makro",
                                selected = curMode == de.loewe.remote.data.persistence.AudioOnlyMode.CUSTOM_RC_MACRO,
                                onClick = {
                                    onSaveAudioOnlyConfig(
                                        de.loewe.remote.data.persistence.AudioOnlyMode.CUSTOM_RC_MACRO,
                                        macroDraft,
                                    )
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        if (curMode == de.loewe.remote.data.persistence.AudioOnlyMode.CUSTOM_RC_MACRO) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                de.loewe.remote.ui.components.Sl420CompactSearchField(
                                    value = macroDraft,
                                    onValueChange = { macroDraft = it },
                                    placeholder = "RC-Codes CSV (z. B. 11,33,33,33,33,33,33,33,33,33,38)",
                                    modifier = Modifier.weight(1f),
                                )
                                Sl420PrimaryButton(
                                    text = strings.save,
                                    onClick = {
                                        onSaveAudioOnlyConfig(
                                            de.loewe.remote.data.persistence.AudioOnlyMode.CUSTOM_RC_MACRO,
                                            macroDraft,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // 1c-3. Interaktiver Homescreen-Widget-Editor mit 1:1-Live-Vorschau (Fernbedienung & EPG)
            item(key = "widget_config_settings") {
                val curLayout = uiState.settings.widgetLayoutMode
                Sl420Tile(
                    title = "Homescreen-Widgets (Editor & Vorschau)",
                    subtitle = "Belege alle 5 Haupt-Fernbedienungstasten & 2 Schnellaktions-Slots direkt in der 1:1-Vorschau. Zusätzlich gibt es ein eigenes EPG-Widget.",
                    infoHelp = "Android Homescreen-Widgets (Fernbedienung & EPG)" to (
                        "• Zwei eigenständige Widgets im Android Widget-Picker:\n" +
                            "  1. „Loewe Buddy Fernbedienung“: Kopfzeile mit Live-Status + 5 frei belegbare Fernbedienungstasten + 2 Schnellaktions-Slots.\n" +
                            "  2. „Loewe Buddy EPG & Live-Status“: Aktuelle & nächste Sendung, Timer-Status sowie Direkt-Buttons (TV EPG, TV DR+, EPG APP, SPRACHE).\n\n" +
                            "• Direkte Ausführung: Fernbedienungstasten (Power, Mute, V−/+, P−/+, Bild aus, TV EPG, TV DR+, YouTube am TV, HDMI 1/2, Radio, Sleep 30m) werden direkt im Hintergrund am TV ausgelöst. „SPRACHE“ startet sofort das Sprach-Mikrofon.\n\n" +
                            "• Anpassen: Tippe einfach direkt auf eine beliebige Taste in der 1:1-Vorschau unten – jede Änderung aktualisiert deine platzierten Widgets sofort."
                        ),
                    trailing = {
                        Sl420Badge(
                            text = curLayout.label.substringBefore(' ').uppercase(),
                            accent = LoeweIceBlue,
                            container = LoeweIceBlueContainer,
                        )
                    },
                ) {
                    InteractiveWidgetEditorSection(
                        uiState = uiState,
                        onSaveWidgetConfig = onSaveWidgetConfig,
                    )
                }
            }

            // 1c-4. Lokaler REST-API-Webserver (Hausautomatisierung – immer in Komfort sichtbar, NICHT hinter Diagnose!)
            item(key = "rest_api_server_settings") {
                val context = androidx.compose.ui.platform.LocalContext.current
                val restEnabled = uiState.settings.restApiEnabled
                var portInput by rememberSaveable(uiState.settings.restApiPort) {
                    mutableStateOf(uiState.settings.restApiPort.toString())
                }
                var tokenInput by rememberSaveable(uiState.settings.restApiToken) {
                    mutableStateOf(uiState.settings.restApiToken)
                }
                val activeUrl = uiState.restApiServerUrl
                val localIp = remember(restEnabled, activeUrl) {
                    de.loewe.remote.data.network.LoeweRestApiServer.resolveLocalIpv4Address()
                }
                val previewPort = portInput.toIntOrNull()?.coerceIn(1024, 65535) ?: uiState.settings.restApiPort
                val baseUrl = activeUrl ?: "http://$localIp:$previewPort"
                val htmlDocsUrl = "$baseUrl/"
                val docsUrl = if (tokenInput.isNotBlank()) {
                    "$baseUrl/api/v1/docs?token=${java.net.URLEncoder.encode(tokenInput.trim(), "UTF-8")}"
                } else {
                    "$baseUrl/api/v1/docs"
                }
                val openUrlInBrowser: (String) -> Unit = { targetUrl ->
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                Uri.parse(targetUrl),
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }

                Sl420Tile(
                    title = "REST-API-Webserver (Hausautomatisierung)",
                    subtitle = "Steuert alle Loewe TVs per HTTP/JSON inkl. bebilderter HTML-Doku & Live-Konsole auf Port $previewPort.",
                    infoHelp = "REST-API Dauerbetrieb, HTML-Doku & Endpunkte" to (
                        "• Bebilderte HTML-Seite: Öffne $htmlDocsUrl direkt im Browser (PC, Tablet oder Handy) für das SVG-Architekturdiagramm, die klickbare SVG-Fernbedienung, Live-Testbuttons sowie fertige cURL-, Home-Assistant-, ioBroker- und Node-RED-Beispiele.\n\n" +
                            "• Dauerbetrieb & Stromversorgung: Betreibe das Android-Gerät im 24/7-Betrieb am Netzteil, deaktiviere in den Android-App-Einstellungen die Akku-Optimierung (Doze) und reserviere eine feste DHCP-IP im Router.\n\n" +
                            "• Eindeutige TV-IDs: Unter „TVs → Bearbeiten“ erhält jeder Fernseher eine URL-sichere, eindeutige REST-API-ID (z. B. wohnzimmer, kueche).\n\n" +
                            "• Endpunkte (JSON): GET / (HTML-Doku) · GET /api/v1/health · GET /api/v1/rc-codes · GET /api/v1/tvs · GET /api/v1/tvs/{apiId}/status · GET /api/v1/tvs/{apiId}/channels · POST /api/v1/tvs/{apiId}/channel/{nrOderName} · POST /api/v1/tvs/{apiId}/action/{...} · POST /api/v1/tvs/{apiId}/volume/{0..99} · POST /api/v1/tvs/{apiId}/sleep/{15..120|off} · POST /api/v1/tvs/{apiId}/key/{rcCode} · POST /api/v1/tvs/{apiId}/wol · POST /api/v1/tvs/{apiId}/osd?text=Hallo · POST /api/v1/tvs/{apiId}/voice?q=..."
                        ),
                    trailing = {
                        Sl420Badge(
                            text = if (restEnabled && activeUrl != null) "AKTIV" else "AUS",
                            accent = if (restEnabled && activeUrl != null) LoeweEmerald else LoeweMuted,
                        )
                    },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LoeweGraphite, RoundedCornerShape(0.dp))
                                .border(1.dp, LoeweAmber, RoundedCornerShape(0.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "HINWEIS ZU DAUERBETRIEB & NETZVERSORGUNG",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = LoeweAmber,
                            )
                            Text(
                                text = "Für stabilen 24/7-Webserver-Betrieb: Gerät an dauerhafte Netzversorgung anschließen, Android-Akku-Optimierung für Loewe Buddy deaktivieren und eine feste LAN-/WLAN-IP im Router vergeben.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LoewePlatinum,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            de.loewe.remote.ui.components.Sl420CompactSearchField(
                                value = portInput,
                                onValueChange = { portInput = it.filter { c -> c.isDigit() }.take(5) },
                                placeholder = "Port (8095)",
                                modifier = Modifier.weight(0.6f),
                            )
                            de.loewe.remote.ui.components.Sl420CompactSearchField(
                                value = tokenInput,
                                onValueChange = { tokenInput = it },
                                placeholder = "API-Token (optional)",
                                modifier = Modifier.weight(1.4f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Sl420PrimaryButton(
                                text = if (restEnabled) "Neustarten / Speichern" else "REST-API starten",
                                onClick = {
                                    onSaveRestApiConfig(true, previewPort, tokenInput)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (restEnabled) {
                                Sl420SecondaryButton(
                                    text = "Stoppen",
                                    accentColor = LoeweRed,
                                    onClick = { onSaveRestApiConfig(false, previewPort, tokenInput) },
                                    modifier = Modifier.weight(0.65f),
                                )
                            }
                        }

                        // Direkt per Antippen im Browser aufrufbare REST-API-URLs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LoeweGraphite, RoundedCornerShape(0.dp))
                                .border(1.dp, LoeweIceBlue.copy(alpha = 0.7f), RoundedCornerShape(0.dp))
                                .clickable { openUrlInBrowser(htmlDocsUrl) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "BEBILDE. HTML-DOKU & LIVE-KONSOLE (ANTIPPEN)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LoeweIceBlue,
                                )
                                Text(
                                    text = htmlDocsUrl,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = LoewePlatinum,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        repeatDelayMillis = 2_400,
                                        initialDelayMillis = 1_500,
                                        velocity = 34.dp,
                                    ),
                                )
                            }
                            Text(
                                text = "↗",
                                style = MaterialTheme.typography.titleSmall,
                                color = LoeweIceBlue,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LoeweGraphite, RoundedCornerShape(0.dp))
                                .border(1.dp, LoeweHairline, RoundedCornerShape(0.dp))
                                .clickable { openUrlInBrowser(docsUrl) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "JSON-ENDPUNKT-SCHEMA (ANTIPPEN ZUM AUFRUFEN)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LoeweSilver,
                                )
                                Text(
                                    text = "$baseUrl/api/v1/docs",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = LoeweIceBlue,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        repeatDelayMillis = 2_400,
                                        initialDelayMillis = 1_500,
                                        velocity = 34.dp,
                                    ),
                                )
                            }
                            Text(
                                text = "↗",
                                style = MaterialTheme.typography.titleSmall,
                                color = LoeweIceBlue,
                            )
                        }

                        if (uiState.settings.tvProfiles.isNotEmpty()) {
                            val idsSummary = uiState.settings.tvProfiles.joinToString(" · ") {
                                "${it.effectiveApiId} (${it.displayName})"
                            }
                            Text(
                                text = "TV-IDs: $idsSummary",
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweSilver,
                            )
                        }
                    }
                }
            }

            // 1d. TV-Apps auf der Assist-Seite ein- oder ausblenden
            item(key = "tv_apps_visibility_settings") {
                val allApps = uiState.tvApps
                val hiddenIds = uiState.settings.hiddenTvAppIds
                val hideAll = uiState.settings.hideTvAppsSection
                Sl420Tile(
                    title = strings.ui.setupTvAppsTitle,
                    subtitle = strings.ui.setupTvAppsSubtitle,
                    infoHelp = strings.ui.helpTvAppsTitle to strings.ui.helpTvAppsBody,
                    trailing = {
                        val visibleCount = if (hideAll) 0 else allApps.count { it.id !in hiddenIds }
                        Sl420Badge(
                            text = "$visibleCount/${allApps.size}",
                            accent = if (visibleCount > 0) LoeweIceBlue else LoeweMuted,
                        )
                    },
                ) {
                    Sl420CheckboxRow(
                        label = strings.ui.setupHideAllTvAppsLabel,
                        subtitle = strings.ui.setupHideAllTvAppsDesc,
                        checked = hideAll,
                        onCheckedChange = onToggleHideTvAppsSection,
                    )
                    if (!hideAll && allApps.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = LoeweGraphite)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.ui.setupIndividualAppsHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweSilver,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            allApps.forEach { app ->
                                val isVisible = app.id !in hiddenIds
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TvAppLogoIcon(app = app, size = 24.dp)
                                    Sl420CheckboxRow(
                                        label = if (app.dialInstalled) "${app.name} (DIAL)" else app.name,
                                        checked = isVisible,
                                        onCheckedChange = { checked ->
                                            onToggleTvAppHidden(app.id, !checked)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1e. Senderlogo-Editor & Geräte-Editor gehören zu UI & Darstellung
        }
        if (showUiSection) {
            item(key = "channel_logo_editor_tile") {
                val customCount = uiState.customChannelLogos.size
                Sl420Tile(
                    title = strings.setupLogoEditorTitle,
                    subtitle = strings.setupLogoEditorSubtitle,
                    infoHelp = strings.helpLogoEditorTitle to strings.helpLogoEditorBody,
                    trailing = {
                        if (customCount > 0) {
                            Sl420Badge(
                                text = "$customCount ${strings.logoEditorCustomBadge}",
                                accent = LoeweIceBlue,
                                container = LoeweIceBlueContainer,
                            )
                        }
                    },
                ) {
                    Sl420PrimaryButton(
                        text = strings.setupLogoEditorOpen,
                        onClick = { showLogoEditor = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 1f. Geräte- & Modell-Editor
            item(key = "device_model_editor_tile") {
                val customDevCount = uiState.customDeviceImages.size
                Sl420Tile(
                    title = strings.setupDeviceEditorTitle,
                    subtitle = strings.setupDeviceEditorSubtitle,
                    infoHelp = strings.helpDeviceEditorTitle to strings.helpDeviceEditorBody,
                    trailing = {
                        if (customDevCount > 0) {
                            Sl420Badge(
                                text = "$customDevCount ${strings.logoEditorCustomBadge}",
                                accent = LoeweIceBlue,
                                container = LoeweIceBlueContainer,
                            )
                        }
                    },
                ) {
                    Sl420PrimaryButton(
                        text = strings.setupDeviceEditorOpen,
                        onClick = { showDeviceEditor = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // =====================================================================
        // 2. MEDIEN, EPG & HEIMNETZ
        // =====================================================================
        if (showMediaSection) {
            item(key = "section_header_media") {
                val (hdrTitle, hdrSub) = setupSectionText(SetupSectionCategory.MEDIA, appLang)
                SetupSectionHeader(title = hdrTitle, subtitle = hdrSub)
            }

            // 2a. EPG-Puffer, Quelle & Cache-Limit
            item(key = "epg_cache_limits") {
                val currentMaxChannels = uiState.settings.epgCacheMaxChannels
                val currentMaxMb = uiState.settings.epgCacheMaxMb
                val currentHours = uiState.settings.epgCacheHours
                val currentSource = uiState.settings.epgSource
                val usedMb = uiState.epgCacheSizeBytes / (1024.0 * 1024.0)
                val usedLabel = String.format(java.util.Locale.GERMANY, "%.2f MB", usedMb)

                Sl420Tile(
                    title = strings.setupEpgCacheTitle,
                    subtitle = strings.setupEpgCacheSubtitle,
                    infoHelp = strings.helpEpgSetupTitle to strings.helpEpgSetupBody,
                    trailing = {
                        Sl420Badge(
                            text = "$usedLabel / $currentMaxMb MB",
                            accent = LoeweIceBlue,
                            container = LoeweIceBlueContainer,
                        )
                    },
                ) {
                    Text(
                        text = "${strings.setupEpgSourceLabel}: ${currentSource.displayLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = LoeweSilver,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val groupedSources = remember { LoeweEpgSource.entries.groupBy { it.regionGroup } }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        groupedSources.forEach { (regionTitle, regionSources) ->
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    text = regionTitle.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LoeweIceBlue,
                                )
                                regionSources.chunked(2).forEach { rowSources ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        rowSources.forEach { src ->
                                            Sl420SelectableChip(
                                                label = src.displayLabel,
                                                selected = currentSource == src,
                                                onClick = { onSaveEpgSource(src) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (rowSources.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "${strings.setupEpgMaxChannelsLabel} (${if (currentMaxChannels >= 1000) "1000 · Max" else "$currentMaxChannels"})",
                        style = MaterialTheme.typography.labelMedium,
                        color = LoeweSilver,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            listOf(15, 30, 50, 100).forEach { chLimit ->
                                Sl420SelectableChip(
                                    label = "$chLimit",
                                    selected = currentMaxChannels == chLimit,
                                    onClick = { onSaveEpgCacheLimits(chLimit, currentMaxMb, currentHours) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            listOf(250 to "250", 500 to "500", 1000 to "1000 (Max)").forEach { (chLimit, lbl) ->
                                Sl420SelectableChip(
                                    label = lbl,
                                    selected = currentMaxChannels == chLimit,
                                    onClick = { onSaveEpgCacheLimits(chLimit, currentMaxMb, currentHours) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "${strings.setupEpgMaxMbLabel} ($currentMaxMb MB)",
                        style = MaterialTheme.typography.labelMedium,
                        color = LoeweSilver,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            listOf(5, 15, 25).forEach { mbLimit ->
                                Sl420SelectableChip(
                                    label = "$mbLimit MB",
                                    selected = currentMaxMb == mbLimit,
                                    onClick = { onSaveEpgCacheLimits(currentMaxChannels, mbLimit, currentHours) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            listOf(50, 100, 200).forEach { mbLimit ->
                                Sl420SelectableChip(
                                    label = "$mbLimit MB",
                                    selected = currentMaxMb == mbLimit,
                                    onClick = { onSaveEpgCacheLimits(currentMaxChannels, mbLimit, currentHours) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    val hoursDisplay = when {
                        currentHours >= de.loewe.remote.data.persistence.LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX ->
                            strings.ui.epgForecastProviderMax
                        currentHours >= 168 -> "${currentHours / 24}d ($currentHours h)"
                        else -> "$currentHours h"
                    }
                    Text(
                        text = "${strings.setupEpgHoursLabel} ($hoursDisplay)",
                        style = MaterialTheme.typography.labelMedium,
                        color = LoeweSilver,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            listOf(12 to "12 h", 24 to "24 h", 48 to "48 h").forEach { (hLimit, lbl) ->
                                Sl420SelectableChip(
                                    label = lbl,
                                    selected = currentHours == hLimit,
                                    onClick = { onSaveEpgCacheLimits(currentMaxChannels, currentMaxMb, hLimit) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            listOf(
                                72 to "72 h",
                                168 to "7d",
                                de.loewe.remote.data.persistence.LoeweStoredSettings.EPG_HOURS_PROVIDER_MAX to strings.ui.epgForecastProviderMaxShort,
                            ).forEach { (hLimit, lbl) ->
                                Sl420SelectableChip(
                                    label = lbl,
                                    selected = currentHours == hLimit,
                                    onClick = { onSaveEpgCacheLimits(currentMaxChannels, currentMaxMb, hLimit) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Sl420SecondaryButton(
                        text = "${strings.setupEpgClearCache} ($usedLabel)",
                        onClick = onClearEpgCache,
                        accentColor = LoeweAmber,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 2b. DLNA MediaServer (DMS) Name
            item(key = "dlna_dms_name_tile") {
                Sl420Tile(
                    title = strings.setupDmsNameTitle,
                    subtitle = strings.setupDmsNameSubtitle,
                    infoHelp = strings.helpDmsNameTitle to strings.helpDmsNameBody,
                ) {
                    OutlinedTextField(
                        value = dmsNameInput,
                        onValueChange = { dmsNameInput = it },
                        label = { Text(strings.setupDmsNameHint) },
                        placeholder = { Text(uiState.localMediaServerName, color = LoeweMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(0.dp),
                        colors = textFieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Sl420PrimaryButton(
                            text = strings.setupDmsNameSave,
                            onClick = { onSaveDlnaDmsName(dmsNameInput) },
                            modifier = Modifier.weight(1.4f),
                        )
                        Sl420SecondaryButton(
                            text = strings.setupDmsNameReset,
                            onClick = { onSaveDlnaDmsName("") },
                            modifier = Modifier.weight(0.8f),
                        )
                    }
                }
            }
        }

        // =====================================================================
        // 3. VERBINDUNG & DIAGNOSE
        // =====================================================================
        if (showDiagSection) {
            item(key = "section_header_diag") {
                val (hdrTitle, hdrSub) = setupSectionText(SetupSectionCategory.DIAGNOSTICS, appLang)
                SetupSectionHeader(title = hdrTitle, subtitle = hdrSub)
            }

            // 3a. App-Darstellung & Diagnoseinformationen
            item(key = "app_display_settings") {
                Sl420Tile(
                    title = strings.setupDisplayDiagTitle,
                    subtitle = strings.setupDisplayDiagSubtitle,
                ) {
                    Sl420CheckboxRow(
                        label = strings.setupHideDiagLabel,
                        subtitle = strings.setupHideDiagDesc,
                        checked = hideDiagnostics,
                        onCheckedChange = onToggleHideDiagnostics,
                    )
                }
            }

            if (!hideDiagnostics) {
                // 3b. Verbindung & Pairing für aktiven TV
                item(key = "connection_tile") {
                    val (badgeAccent, badgeContainer) = pairingStatusColors(uiState.pairingStatus)
                    val pairingLabel = when (uiState.pairingStatus) {
                        AccessStatus.ACCEPTED -> "ACCEPTED"
                        AccessStatus.PENDING -> "PENDING · TV BESTÄTIGEN"
                        AccessStatus.DENIED -> "DENIED"
                        AccessStatus.FULL -> "FULL"
                        AccessStatus.UNKNOWN -> "UNBEKANNT"
                        null -> "NICHT GEKOPPELT"
                    }

                    Sl420Tile(
                        title = strings.setupConnectionTitle,
                        subtitle = strings.setupConnectionSubtitle,
                        highlighted = !uiState.canControlTv,
                        trailing = {
                            Sl420Badge(
                                text = pairingLabel,
                                accent = badgeAccent,
                                container = badgeContainer,
                            )
                        },
                    ) {
                        OutlinedTextField(
                            value = ipInput,
                            onValueChange = { ipInput = it },
                            label = { Text(strings.ui.connIpFieldLabel) },
                            placeholder = { Text(strings.ui.connIpPlaceholder, color = LoeweMuted) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            colors = textFieldColors,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = deviceNameInput,
                            onValueChange = {
                                deviceNameInput = it
                                onUpdateDeviceName(it)
                            },
                            label = { Text(strings.ui.connDeviceNameLabel) },
                            singleLine = true,
                            colors = textFieldColors,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Sl420SecondaryButton(
                                text = strings.probeDevice,
                                onClick = {
                                    onUpdateTvIp(ipInput)
                                    onProbeDevice()
                                },
                                enabled = ipInput.isNotBlank() && !uiState.isBusy,
                                modifier = Modifier.weight(1f),
                            )
                            Sl420PrimaryButton(
                                text = if (uiState.pairingStatus == AccessStatus.PENDING) {
                                    strings.refresh
                                } else {
                                    strings.pair
                                },
                                onClick = {
                                    onUpdateTvIp(ipInput)
                                    onRequestPairing()
                                },
                                enabled = ipInput.isNotBlank() && !uiState.isBusy,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (uiState.pairingStatus == AccessStatus.PENDING) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(LoeweGraphite, RoundedCornerShape(0.dp))
                                    .border(1.dp, LoeweHairline, RoundedCornerShape(0.dp)),
                            ) {
                                Text(
                                    text = strings.ui.connPendingHint,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LoewePlatinum,
                                    modifier = Modifier.padding(10.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .background(LoeweAmber),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = LoeweGraphite)
                        Spacer(modifier = Modifier.height(8.dp))

                        Sl420KeyValueRow(
                            label = "ClientId",
                            value = uiState.settings.effectiveClientId ?: "—",
                        )
                        Sl420KeyValueRow(
                            label = "DeviceUUID",
                            value = uiState.settings.deviceUuid.ifBlank { "…" },
                        )

                        if (uiState.settings.effectiveMacAddress.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Sl420SecondaryButton(
                                text = strings.wakeOnLan,
                                onClick = onSendWakeOnLan,
                                accentColor = LoeweAmber,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        if (uiState.settings.isPaired) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Sl420SecondaryButton(
                                text = strings.ui.connResetPairing,
                                onClick = onResetPairing,
                                accentColor = LoeweRed,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                // 3c. Einheitliche TV-Systemdaten
                item(key = "device_info") {
                    val info = uiState.effectiveDeviceInfo
                    val hasAnyData = info.chassis.isNotBlank() || info.swVersion.isNotBlank() ||
                        info.macAddress.isNotBlank() || info.articleNumber.isNotBlank() || info.serialNumber.isNotBlank()
                    Sl420Tile(
                        title = strings.setupDeviceInfoTitle,
                        subtitle = strings.setupDeviceInfoSubtitle,
                        trailing = {
                            if (info.isLiveVerified) {
                                Sl420Badge("LIVE", LoeweEmerald, LoeweEmeraldContainer)
                            } else if (hasAnyData) {
                                Sl420Badge("SAVED", LoeweIceBlue, LoeweIceBlueContainer)
                            }
                        },
                    ) {
                        if (!hasAnyData) {
                            Text(
                                text = strings.ui.connProbeHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LoeweSilver,
                            )
                        } else {
                            Sl420KeyValueRow("Modell", info.modelName)
                            Sl420KeyValueRow("Chassis", info.chassis.ifBlank { "—" })
                            if (info.capabilities.featureSummaryChips.isNotEmpty()) {
                                Sl420KeyValueRow("Funktionsumfang", info.capabilities.featureSummaryChips.joinToString(" · "))
                            }
                            Sl420KeyValueRow("Software-Version", info.swVersion.ifBlank { "—" })
                            if (info.articleNumber.isNotBlank()) {
                                Sl420KeyValueRow("Artikelnummer", info.articleNumber)
                            }
                            if (info.serialNumber.isNotBlank()) {
                                Sl420KeyValueRow("Seriennummer", info.serialNumber)
                            }
                            Sl420KeyValueRow("MAC-Adresse (LAN)", info.macAddress.ifBlank { "—" })
                            if (info.macAddressWlan.isNotBlank()) {
                                Sl420KeyValueRow("MAC-Adresse (WLAN)", info.macAddressWlan)
                            }
                            Sl420KeyValueRow(
                                "DR+ Archiv",
                                when (info.drPlusAvailable) {
                                    true -> "Verfügbar"
                                    false -> "Nicht vorhanden"
                                    null -> if (info.capabilities.supportsDrPlusArchive) "Unterstützt" else "Unbekannt"
                                },
                            )
                        }
                    }
                }

                // 3d. Verbindungstests
                item(key = "quick_tests") {
                    Sl420Tile(
                        title = strings.setupTestsTitle,
                        subtitle = strings.setupTestsSubtitle,
                    ) {
                        Sl420PrimaryButton(
                            text = if (uiState.isRunningQuickTests) "Tests laufen..." else "Alle Ersttests ausführen",
                            onClick = {
                                onUpdateTvIp(ipInput)
                                onRunQuickDiagnostics()
                            },
                            enabled = ipInput.isNotBlank() && !uiState.isRunningQuickTests,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Sl420SecondaryButton(
                                text = "Status",
                                onClick = onTestStatus,
                                enabled = uiState.canControlTv,
                                modifier = Modifier.weight(1f),
                            )
                            Sl420SecondaryButton(
                                text = strings.assistVolumeLabel,
                                onClick = onTestVolumes,
                                enabled = uiState.canControlTv,
                                modifier = Modifier.weight(1f),
                            )
                            Sl420SecondaryButton(
                                text = "INFO",
                                onClick = onTestInfoKey,
                                enabled = uiState.canControlTv,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (uiState.quickTestResults.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = LoeweGraphite)
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                uiState.quickTestResults.forEach { entry ->
                                    QuickTestResultRow(entry = entry)
                                }
                            }
                            if (onOpenDiagnostics != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Sl420SecondaryButton(
                                    text = strings.ui.connCheckRawXml,
                                    onClick = onOpenDiagnostics,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                // 3e. Protokoll & Experten-Optionen
                item(key = "advanced_settings") {
                    Sl420Tile(
                        title = strings.setupProtocolTitle,
                        subtitle = strings.setupProtocolSubtitle,
                        trailing = {
                            Text(
                                text = if (showAdvanced) "EINKLAPPEN" else "AUFKLAPPEN",
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweSilver,
                                modifier = Modifier
                                    .clickable { showAdvanced = !showAdvanced }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        },
                    ) {
                        if (!showAdvanced) {
                            Text(
                                text = "${uiState.httpProtocol.wireValue} · ${uiState.soapNamespace}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                color = LoeweSilver,
                            )
                        } else {
                            Text(
                                text = "HTTP-Protokoll (Spec: HTTP/1.0 verpflichtend, HTTP/1.1 optional)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LoeweSilver,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LoeweHttpProtocol.entries.forEach { proto ->
                                    Sl420SelectableChip(
                                        label = proto.wireValue,
                                        selected = uiState.httpProtocol == proto,
                                        onClick = { onUpdateProtocol(proto) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "SOAP-Namespace",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LoeweSilver,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val nsOptions = remember {
                                listOf(
                                    "Standard (SL420)" to LoeweSoapConfig.DEFAULT_SOAP_NAMESPACE,
                                    "Spec-Variante (Leerzeichen)" to "urn:loewe.de:Remote TV:Tablet",
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                nsOptions.forEach { (title, ns) ->
                                    Sl420SelectableChip(
                                        label = "$title: $ns",
                                        selected = uiState.soapNamespace == ns,
                                        onClick = { onUpdateNamespace(ns) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = LoeweGraphite)
                            Spacer(modifier = Modifier.height(10.dp))

                            Sl420CheckboxRow(
                                label = "Experimental Timer API",
                                subtitle = strings.ui.connExperimentalTimersSubtitle,
                                checked = uiState.settings.experimentalTimerActionsEnabled,
                                onCheckedChange = onToggleExperimentalTimers,
                            )
                        }
                    }
                }
            }
        }

        // =====================================================================
        // 4. SYSTEM & INFO
        // =====================================================================
        if (showInfoSection) {
            item(key = "section_header_info") {
                val (hdrTitle, hdrSub) = setupSectionText(SetupSectionCategory.INFO, appLang)
                SetupSectionHeader(title = hdrTitle, subtitle = hdrSub)
            }

            item(key = "app_info_and_impressum") {
                var versionTapCount by remember { mutableStateOf(0) }
                var lastVersionTapMs by remember { mutableStateOf(0L) }
                Sl420Tile(
                    title = "Info & Impressum",
                    subtitle = "Loewe Buddy v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    trailing = {
                        Box(
                            modifier = Modifier.clickable {
                                val now = System.currentTimeMillis()
                                val nextCount = if (now - lastVersionTapMs <= 3_000L) versionTapCount + 1 else 1
                                lastVersionTapMs = now
                                if (nextCount >= 10) {
                                    versionTapCount = 0
                                    onUnlockSecretOptions()
                                } else {
                                    versionTapCount = nextCount
                                }
                            },
                        ) {
                            Sl420Badge(
                                text = "v${BuildConfig.VERSION_NAME}",
                                accent = if (uiState.settings.secretOptionsUnlocked) LoeweEmerald else LoeweIceBlue,
                                container = if (uiState.settings.secretOptionsUnlocked) LoeweEmeraldContainer else LoeweIceBlueContainer,
                            )
                        }
                    },
                ) {
                    Sl420KeyValueRow("App-Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_CHANNEL})")
                    Sl420KeyValueRow("Build-Nummer", BuildConfig.VERSION_CODE.toString())
                    Sl420KeyValueRow("Paketname", BuildConfig.APPLICATION_ID)
                    Sl420KeyValueRow("System", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    if (uiState.settings.secretOptionsUnlocked) {
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = LoeweHairline)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "SECRET OPTIONS (DAUERHAFT FREIGESCHALTET)",
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweEmerald,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Sl420CheckboxRow(
                            label = "Klassisches LOEWE.-Logo auf Assist anzeigen",
                            subtitle = "Blendet den klassischen Marken-Schriftzug auf allen Assist-Skins ein.",
                            checked = uiState.settings.showLoeweBrandWordmark,
                            onCheckedChange = onSetShowLoeweBrandWordmark,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Sl420SecondaryButton(
                        text = "Impressum, Datenschutz & Changelog",
                        accentColor = LoeweIceBlue,
                        onClick = { showImpressumDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "app_factory_reset") {
                val resetTitle = when (appLang) {
                    LoeweAppLanguage.DE -> "App komplett zurücksetzen"
                    LoeweAppLanguage.EN -> "Reset App Completely"
                    LoeweAppLanguage.ES -> "Restablecer app por completo"
                    LoeweAppLanguage.FR -> "Réinitialiser complètement l'app"
                    LoeweAppLanguage.IT -> "Ripristina completamente l'app"
                    LoeweAppLanguage.NL -> "App volledig resetten"
                    LoeweAppLanguage.JA -> "アプリを完全にリセット"
                }
                val resetSubtitle = when (appLang) {
                    LoeweAppLanguage.DE -> "Löscht alle gespeicherten TVs, Einstellungen, EPG-Caches, Sendertabellen-Backups, eigenen Logos/Gerätebilder und Sprach-Anpassungen unwiderruflich."
                    LoeweAppLanguage.EN -> "Permanently deletes all saved TVs, settings, EPG caches, channel backups, custom logos/device images, and localization overrides."
                    LoeweAppLanguage.ES -> "Elimina permanentemente todos los TVs guardados, ajustes, cachés EPG, copias de canales, logos/imágenes personalizadas y traducciones."
                    LoeweAppLanguage.FR -> "Supprime définitivement tous les TV enregistrés, réglages, caches EPG, sauvegardes de chaînes, logos/images et traductions personnalisées."
                    LoeweAppLanguage.IT -> "Elimina definitivamente tutti i TV salvati, impostazioni, cache EPG, backup canali, loghi/immagini personalizzate e traduzioni."
                    LoeweAppLanguage.NL -> "Verwijdert definitief alle opgeslagen tv's, instellingen, EPG-caches, zenderback-ups, eigen logo's/apparaatfoto's en taalaanpassingen."
                    LoeweAppLanguage.JA -> "保存済みTV、設定、EPGキャッシュ、チャンネルバックアップ、カスタムロゴ・機器画像、言語設定をすべて完全に削除します。"
                }
                val resetBtn = when (appLang) {
                    LoeweAppLanguage.DE -> "App auf Werkseinstellungen zurücksetzen"
                    LoeweAppLanguage.EN -> "Factory Reset App"
                    LoeweAppLanguage.ES -> "Restablecer ajustes de fábrica"
                    LoeweAppLanguage.FR -> "Réinitialisation d'usine"
                    LoeweAppLanguage.IT -> "Ripristina impostazioni di fabbrica"
                    LoeweAppLanguage.NL -> "Fabrieksinstellingen herstellen"
                    LoeweAppLanguage.JA -> "工場出荷状態にリセット"
                }
                Sl420Tile(
                    title = resetTitle,
                    subtitle = resetSubtitle,
                    trailing = {
                        Sl420Badge(
                            text = "RESET",
                            accent = LoeweRed,
                            container = LoeweRedContainer,
                        )
                    },
                ) {
                    Sl420SecondaryButton(
                        text = resetBtn,
                        accentColor = LoeweRed,
                        onClick = { showAppResetConfirmDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private enum class SetupSectionCategory {
    UI,
    COMFORT,
    MEDIA,
    DIAGNOSTICS,
    INFO;

    fun localizedLabel(lang: LoeweAppLanguage): String = when (this) {
        UI -> when (lang) {
            LoeweAppLanguage.DE -> "Oberfläche & UI"
            LoeweAppLanguage.EN -> "Interface & UI"
            LoeweAppLanguage.ES -> "Interfaz y UI"
            LoeweAppLanguage.FR -> "Interface & UI"
            LoeweAppLanguage.IT -> "Interfaccia & UI"
            LoeweAppLanguage.NL -> "Weergave & UI"
            LoeweAppLanguage.JA -> "表示・UI"
        }
        COMFORT -> when (lang) {
            LoeweAppLanguage.DE -> "Komfort"
            LoeweAppLanguage.EN -> "Comfort"
            LoeweAppLanguage.ES -> "Confort"
            LoeweAppLanguage.FR -> "Confort"
            LoeweAppLanguage.IT -> "Comfort"
            LoeweAppLanguage.NL -> "Comfort"
            LoeweAppLanguage.JA -> "便利機能"
        }
        MEDIA -> when (lang) {
            LoeweAppLanguage.DE -> "Medien & EPG"
            LoeweAppLanguage.EN -> "Media & EPG"
            LoeweAppLanguage.ES -> "Medios y EPG"
            LoeweAppLanguage.FR -> "Médias & EPG"
            LoeweAppLanguage.IT -> "Media & EPG"
            LoeweAppLanguage.NL -> "Media & EPG"
            LoeweAppLanguage.JA -> "メディア・EPG"
        }
        DIAGNOSTICS -> when (lang) {
            LoeweAppLanguage.DE -> "Verbindung & Diagnose"
            LoeweAppLanguage.EN -> "Connection & Diagnostics"
            LoeweAppLanguage.ES -> "Conexión y diagnóstico"
            LoeweAppLanguage.FR -> "Connexion & Diagnostic"
            LoeweAppLanguage.IT -> "Connessione & Diagnostica"
            LoeweAppLanguage.NL -> "Verbinding & Diagnose"
            LoeweAppLanguage.JA -> "接続・診断"
        }
        INFO -> when (lang) {
            LoeweAppLanguage.DE -> "Info"
            LoeweAppLanguage.EN -> "About"
            LoeweAppLanguage.ES -> "Info"
            LoeweAppLanguage.FR -> "Infos"
            LoeweAppLanguage.IT -> "Info"
            LoeweAppLanguage.NL -> "Info"
            LoeweAppLanguage.JA -> "情報"
        }
    }
}

private fun setupSectionText(category: SetupSectionCategory, lang: LoeweAppLanguage): Pair<String, String> =
    when (category) {
        SetupSectionCategory.UI -> when (lang) {
            LoeweAppLanguage.DE -> "OBERFLÄCHE & DARSTELLUNG" to "Sprache, Skalierung, Akzentfarbe, Hinweis-Icons, Assist-Design & Logos"
            LoeweAppLanguage.EN -> "INTERFACE & APPEARANCE" to "Language, scaling, accent color, notification icons, Assist skin & logos"
            LoeweAppLanguage.ES -> "INTERFAZ Y APARIENCIA" to "Idioma, escala, color de acento, iconos, diseño Assist y logos"
            LoeweAppLanguage.FR -> "INTERFACE & APPARENCE" to "Langue, taille, couleur d’accent, icônes, design Assist & logos"
            LoeweAppLanguage.IT -> "INTERFACCIA E ASPETTO" to "Lingua, scala, colore di accento, icone, design Assist e loghi"
            LoeweAppLanguage.NL -> "WEERGAVE & UITERLIJK" to "Taal, schaal, accentkleur, meldingsiconen, Assist-design & logo's"
            LoeweAppLanguage.JA -> "画面表示・デザイン" to "言語・文字サイズ・アクセントカラー・通知アイコン・Assistデザイン・ロゴ"
        }
        SetupSectionCategory.COMFORT -> when (lang) {
            LoeweAppLanguage.DE -> "KOMFORT & AUTOMATISIERUNG" to "Bild aus, Homescreen-Widget, REST-API Webserver & TV-Apps"
            LoeweAppLanguage.EN -> "COMFORT & AUTOMATION" to "Screen-off, homescreen widget, REST API server & TV apps"
            LoeweAppLanguage.ES -> "CONFORT Y AUTOMATIZACIÓN" to "Pantalla apagada, widget, servidor REST API y apps TV"
            LoeweAppLanguage.FR -> "CONFORT & AUTOMATISATION" to "Écran éteint, widget, serveur REST API & apps TV"
            LoeweAppLanguage.IT -> "COMFORT E AUTOMAZIONE" to "Schermo spento, widget, server REST API e app TV"
            LoeweAppLanguage.NL -> "COMFORT & AUTOMATISERING" to "Scherm uit, homescreen-widget, REST-API & tv-apps"
            LoeweAppLanguage.JA -> "便利機能・自動化" to "画面オフ・ウィジェット・REST APIサーバー・TVアプリ"
        }
        SetupSectionCategory.MEDIA -> when (lang) {
            LoeweAppLanguage.DE -> "MEDIEN, EPG & HEIMNETZ" to "Programmführer-Quellen, Cache-Grenzen & lokaler DLNA-Server"
            LoeweAppLanguage.EN -> "MEDIA, EPG & HOME NETWORK" to "Programme guide sources, cache limits & local DLNA server"
            LoeweAppLanguage.ES -> "MEDIOS, EPG Y RED LOCAL" to "Fuentes de guía TV, caché y servidor DLNA local"
            LoeweAppLanguage.FR -> "MÉDIAS, EPG & RÉSEAU LOCAL" to "Sources EPG, limites de cache & serveur DLNA local"
            LoeweAppLanguage.IT -> "MEDIA, EPG E RETE LOCALE" to "Fonti EPG, limiti cache e server DLNA locale"
            LoeweAppLanguage.NL -> "MEDIA, EPG & THUISNETWERK" to "TV-gidsbronnen, cachelimieten & lokale DLNA-server"
            LoeweAppLanguage.JA -> "メディア・EPG・ホームネットワーク" to "番組表ソース・キャッシュ上限・ローカルDLNAサーバー"
        }
        SetupSectionCategory.DIAGNOSTICS -> when (lang) {
            LoeweAppLanguage.DE -> "VERBINDUNG & DIAGNOSE" to "Diagnose-Ansicht, TV-Kopplung, Systemdaten & SOAP-Protokoll"
            LoeweAppLanguage.EN -> "CONNECTION & DIAGNOSTICS" to "Diagnostics toggle, TV pairing, system info & SOAP protocol"
            LoeweAppLanguage.ES -> "CONEXIÓN Y DIAGNÓSTICO" to "Diagnóstico, vinculación TV, datos del sistema y SOAP"
            LoeweAppLanguage.FR -> "CONNEXION & DIAGNOSTIC" to "Diagnostic, appairage TV, infos système & protocole SOAP"
            LoeweAppLanguage.IT -> "CONNESSIONE E DIAGNOSTICA" to "Diagnostica, abbinamento TV, dati sistema e protocollo SOAP"
            LoeweAppLanguage.NL -> "VERBINDING & DIAGNOSE" to "Diagnoseweergave, tv-koppeling, systeeminfo & SOAP-protocol"
            LoeweAppLanguage.JA -> "接続・診断設定" to "診断表示・TVペアリング・システム情報・SOAPプロトコル"
        }
        else -> when (lang) {
            LoeweAppLanguage.DE -> "SYSTEM & INFO" to "App-Version, Changelog, Datenschutz & Impressum"
            LoeweAppLanguage.EN -> "SYSTEM & ABOUT" to "App version, changelog, privacy & legal notice"
            LoeweAppLanguage.ES -> "SISTEMA E INFORMACIÓN" to "Versión, historial de cambios, privacidad y aviso legal"
            LoeweAppLanguage.FR -> "SYSTÈME & À PROPOS" to "Version, nouveautés, confidentialité & mentions légales"
            LoeweAppLanguage.IT -> "SISTEMA E INFORMAZIONI" to "Versione, changelog, privacy e note legali"
            LoeweAppLanguage.NL -> "SYSTEEM & INFO" to "App-versie, changelog, privacy & colofon"
            LoeweAppLanguage.JA -> "システム・アプリ情報" to "バージョン・更新履歴・プライバシー・運営者情報"
        }
    }

@Composable
private fun SetupSectionHeader(
    title: String,
    subtitle: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .background(LoeweIceBlue),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = LoewePlatinum,
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = LoeweSilver,
            modifier = Modifier.padding(start = 11.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        HorizontalDivider(color = LoeweHairline)
    }
}

@Composable
private fun LoeweInfoAndImpressumDialog(
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = sharp,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "INFO & IMPRESSUM",
                    style = MaterialTheme.typography.titleMedium,
                )
                Sl420Badge(
                    text = "v${BuildConfig.VERSION_NAME}",
                    accent = LoeweIceBlue,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "IMPRESSUM (ANGABEN GEMÄSS § 5 DDG)",
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweIceBlue,
                )
                Text(
                    text = "Loewe Buddy – Unabhängige Companion-App für Loewe TV & Audio-Geräte\n" +
                        "Version: ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE} · ${BuildConfig.BUILD_CHANNEL})\n" +
                        "Verantwortlich: Michael Loth\n" +
                        "Anschrift: Baarblickstrasse 8, 78073 Öfingen, Baden-Württemberg, Deutschland\n" +
                        "Kontakt & Support: keeper161283@gmail.com",
                    style = MaterialTheme.typography.bodySmall,
                    color = LoewePlatinum,
                )

                HorizontalDivider(color = LoeweHairline)
                Text(
                    text = "MARKEN- & UNABHÄNGIGKEITSHINWEIS",
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweIceBlue,
                )
                Text(
                    text = "Loewe Buddy ist ein unabhängiges Community-Projekt und steht in keiner geschäftlichen, vertraglichen oder offiziellen Verbindung zur Loewe Technology GmbH. Alle genannten Produkt-, Modell- und Markennamen (z. B. Loewe, Assist, Assist Media, DR+, MediaVision, SoundVision) sind Eigentum der jeweiligen Rechteinhaber.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LoeweSilver,
                )

                HorizontalDivider(color = LoeweHairline)
                Text(
                    text = "DATENSCHUTZ & HEIMNETZ",
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweIceBlue,
                )
                Text(
                    text = "Die App arbeitet vollständig lokal in deinem Heimnetz (WLAN). Es werden keine Benutzerkonten, keine Werbung, keine Analyse-Tracker und keine Cloud-Dienste des Entwicklers verwendet. Externe Verbindungen erfolgen ausschließlich auf deinen ausdrücklichen Wunsch (z. B. gewählte öffentliche XMLTV-EPG-Quellen oder YouTube-Suche).",
                    style = MaterialTheme.typography.bodySmall,
                    color = LoeweSilver,
                )

                HorizontalDivider(color = LoeweHairline)
                Text(
                    text = "VERSIONSVERLAUF (AUSZUG)",
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweIceBlue,
                )
                Text(
                    text = "• v1.8.12 (Build 10812): Erweiterte dynamische Neujahrs-OLED-Animationen: Rakete zündet zwischendurch mehrfarbige Feuerwerks-Explosionen (Display & Balken) + aufploppende Sektflasche mit fliegendem Korken & sprudelnder Bläschenfontäne.\n" +
                        "• v1.8.11 (Build 10811): Spielzeitinformationen direkt am Assist-Media-OLED-Wiedergabebalken (Live-Sekundenticker, vergangene Zeit, Rest- & Gesamtlaufzeit für DLNA, DR+ & Live-TV-EPG) inkl. automatischer Jellyfin-/Emby-Gesamtlaufzeit (`RunTimeTicks`) bei MKV-Streams.\n" +
                        "• v1.8.10 (Build 10810): Cover-Match Diagnose-Trace im Diagnose-Reiter & Full-Stack-Report (gekoppelt an Setup → Diagnose, inkl. Cover-Cache leeren), direkte Jellyfin-/Emby-LAN-Poster-Erkennung sowie massiv verbesserte Online-Cover-Trefferquote für deutsche Filmtitel via Wikipedia DE→EN Langlink + `pilicense=any`.\n" +
                        "• v1.8.9 (Build 10809): Original Assist-Media-OLED um 2 weitere Zeilen erhöht (356 dp, bis zu 8 anpinnbare Slots), optionale automatische Cover-Vergrößerung bei ausgeblendeten Zeilen (inkl. „Maxi-Cover“-Vorlage) sowie Bugfix für „Aktuelle Sendung“ (EPG-Titel via GetCurrentEvent statt doppeltem Sendernamen).\n" +
                        "• v1.8.8 (Build 10808): DLNA Multi-Datenbank Online-Cover-Matching (Deezer, iTunes DE/US, TVMaze, MusicBrainz/Cover Art Archive & Wikipedia) mit persistentem Disk-Cache & URI-Dateiname-Fallback im DLNA-Browser, DLNA-Player und Assist-Media-OLED, bevor generische Loewe-os4 Medien-Icons ausgeliefert werden.\n" +
                        "• v1.8.7 (Build 10807): Original Assist-Media-OLED-Größe (2× Höhe / 312 dp nach Original-Handbuch), bis zu 6 anpinnbare Live-Zeilen, großes zentriertes Cover-/Sendungslogo-Layout, 5 Schnell-Vorlagen sowie automatische DLNA Film-/Serien-/Musik-Cover-Erkennung inkl. puristischer Loewe-os4 Video-/Musik-/Bild-Icons als Fallback.\n" +
                        "• v1.8.6 (Build 10806): App-weite Akzentfarbe (6 Loewe-os4 Farbwelten unter Setup → Oberfläche & Darstellung für alle Menüs, Kacheln, Regler & OLED), interaktiver 1:1 OLED-Inhalts-Editor mit direkt antippbaren Zeilen/Cover/Balken & 4 Schnell-Vorlagen, Live-EPG-Sendungsbilder & Radio-Album-Cover im Assist-Media-OLED sowie erweiterte OLED-Module (Folgesendung, DR+ Speicher, PIP/Timer, TV-Modell).\n" +
                        "• v1.8.5 (Build 10805): Visueller 1:1 Widget-Editor (alle 5 Haupt-Fernbedienungstasten & 2 Slots frei aus 26 Aktionen belegbar) + eigenständiges EPG- & Live-Status-Widget mit eigenen Picker-Symbolen & direkter TV-/Sprach-Ausführung, Assist-Media OLED-Editor mit 1:1-Live-Vorschau & 4 Akzentfarben, Makro-Aktiv-Hinweis bei Bild-aus & Sleep-Timer, DVB-Radio (`MediaType=2`) & Internetradio-Erkennung (ohne `63`), gezielte Marquee-Scrolltexte & saubere Sleep-Beschriftung.\n" +
                        "• v1.8.4 (Build 10804): System-Gemini App Actions (`shortcuts.xml`, `loewebuddy://`) + 13 native Android-16/17-AppFunctions (inkl. YouTube ohne Neustart, DR+- & DLNA-Suche), Sprachsuche direkt im DR+-Archiv & DLNA-Browser, ausgebaute REST-API (`/channels`, `/channel`, `/sleep`, `/voice`, `/rc-codes`) inkl. bebilderter interaktiver Loewe-os4 HTML-Dokumentation & SVG-Fernbedienung (`GET /`), vollständige Hinweis-Popups inkl. Loewe RC-Code-Tabelle bei „Bild aus“, Bugfixes für DLNA-Wiedergabe aus dem Verlauf/Favoriten & YouTube-Sprachaufruf ohne Neustart.\n" +
                        "• v1.8.3 (Build 10803): Anpassbares Homescreen-Widget (Kompakt/Standard/Erweitert, 2 Slots, Live-Kopfzeile), Setup-Kategorie „Komfort“, klickbare REST-API-URLs, URL-sichere/eindeutige TV-API-IDs, DLNA-Film-Fortsetzen-Fix, Bild-aus-/Sleep-Timer-Makro-Korrekturen, Secret-Gating für Season & Testfeatures & synchrone Buildnummer.\n" +
                        "• v1.8.0: Crash-freier REST-API Foreground-Service, native Gemini AppFunctions, In-App-Sprachsteuerung, YouTube-Links teilen & „Weitere Suchergebnisse“, MAC-LAN/WLAN-Erkennung mit WOL-Warnung, SAT-PIP-Single-Tuner-Schutz & automatische Artikel-/Seriennummern-Erkennung.\n" +
                        "• v1.7.0 / v1.6.x: Lokaler REST-API-Webserver, 5er-Wiedergabe-Cache (DLNA & YouTube), DLNA-Lautstärke- & Zeitbalken-Sync, schlichter Loewe-os4-Stil, Secret-Options (10× Versionsbanner), Homescreen-Widget-Basis, globale EPG-Volltextsuche, Headless-Streaming-Modus, echte Senderlogos & Play-Store-Release.\n" +
                        "• v1.5.0: Loewe Art (SL3xx/SL4xx) & Werks-Artikelnummern, 2-Tab-Status-Popup, exklusiver PIP-Toggle + DLNA-Schutz & 4 kontextuelle animierte Meldungs-Buddys.\n" +
                        "• v1.4.0: Streaming-Untermenüs (DLNA & Loewe DR+), DLNA-Wiedergabestatus, tiefe NAS-Suche (UPnP Search), automatische TV-Kopplung inkl. MAC-Adresse, Offline-Backoff & YouTube-Status-Sync.\n" +
                        "• v1.3.0: 2 neue 1:1 Fernbedienungs-Skins (Assist Easy & Loewe Remote SL7), DR+ HDD-Kapazität, Erststart-Unabhängigkeitshinweis, App-Komplett-Reset & Querformat-2-Spalten-Layout.\n" +
                        "• v1.2.0: Assist Media Skin (OLED), DR+ Follow Me & DR+ Share, MB180 DLNA-Fix, ältere Loewe-Geräte (MediaVision 3D / SoundVision / MediaCenter), 6 Sprachen + Lokalisierungseditor & Full-Stack-Diagnose.\n" +
                        "• v1.1.0 / v1.0.0: Multi-TV-Verwaltung, Sendertabellen-Editor am TV, EPG-Zeitleiste, E-Mail-Timer, TV-Apps, SOAP-Client, SL420-Oberfläche & DR+-Archiv.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LoeweSilver,
                )

                HorizontalDivider(color = LoeweHairline)
                Text(
                    text = "OPEN-SOURCE-KOMPONENTEN",
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweIceBlue,
                )
                Text(
                    text = "Jetpack Compose, AndroidX Media3 (ExoPlayer), AndroidX DataStore, Kotlin Coroutines (Apache License 2.0).",
                    style = MaterialTheme.typography.bodySmall,
                    color = LoeweSilver,
                )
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

@Composable
private fun LoeweAppResetConfirmDialog(
    language: LoeweAppLanguage,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val title = when (language) {
        LoeweAppLanguage.DE -> "APP KOMPLETT ZURÜCKSETZEN?"
        LoeweAppLanguage.EN -> "RESET APP COMPLETELY?"
        LoeweAppLanguage.ES -> "¿RESTABLECER APP POR COMPLETO?"
        LoeweAppLanguage.FR -> "RÉINITIALISER L'APP ?"
        LoeweAppLanguage.IT -> "RIPRISTINARE COMPLETAMENTE L'APP?"
        LoeweAppLanguage.NL -> "APP VOLLEDIG RESETTEN?"
        LoeweAppLanguage.JA -> "アプリを完全にリセットしますか？"
    }
    val body = when (language) {
        LoeweAppLanguage.DE -> "Alle gespeicherten TV-Geräte, Kopplungen, Einstellungen, EPG-Puffer, Sendertabellen-Backups, benutzerdefinierten Logos/Gerätebilder sowie eigene Übersetzungen werden vollständig gelöscht. Danach startet Loewe Buddy im Auslieferungszustand."
        LoeweAppLanguage.EN -> "All saved TVs, pairings, settings, EPG caches, channel backups, custom logos/device images, and localization overrides will be permanently erased. Loewe Buddy will return to factory defaults."
        LoeweAppLanguage.ES -> "Se eliminarán todos los TVs guardados, emparejamientos, ajustes, cachés EPG, copias de canales, logos/imágenes personalizadas y traducciones. Loewe Buddy volverá a su estado inicial."
        LoeweAppLanguage.FR -> "Tous les TV enregistrés, appairages, réglages, caches EPG, sauvegardes de chaînes, logos/images et traductions personnalisées seront supprimés. Loewe Buddy reviendra aux réglages d'usine."
        LoeweAppLanguage.IT -> "Tutti i TV salvati, abbinamenti, impostazioni, cache EPG, backup canali, loghi/immagini personalizzate e traduzioni verranno cancellati. Loewe Buddy tornerà alle impostazioni di fabbrica."
        LoeweAppLanguage.NL -> "Alle opgeslagen tv's, koppelingen, instellingen, EPG-caches, zenderback-ups, eigen logo's/apparaatfoto's en taalaanpassingen worden definitief gewist. Loewe Buddy keert terug naar de fabrieksinstellingen."
        LoeweAppLanguage.JA -> "保存済みのTV、ペアリング、設定、EPGキャッシュ、チャンネルバックアップ、カスタムロゴ・機器画像、言語設定がすべて削除され、初期状態に戻ります。"
    }
    val confirmLabel = when (language) {
        LoeweAppLanguage.DE -> "Ja, komplett zurücksetzen"
        LoeweAppLanguage.EN -> "Yes, reset everything"
        LoeweAppLanguage.ES -> "Sí, restablecer todo"
        LoeweAppLanguage.FR -> "Oui, tout réinitialiser"
        LoeweAppLanguage.IT -> "Sì, ripristina tutto"
        LoeweAppLanguage.NL -> "Ja, alles resetten"
        LoeweAppLanguage.JA -> "はい、完全にリセット"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    de.loewe.remote.ui.components.LoeweBuddyNotificationAvatar(
                        mood = de.loewe.remote.ui.components.LoeweBuddyMood.WARNING,
                        size = 44.dp,
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = LoeweRed,
                        modifier = Modifier.weight(1f),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(LoeweRed),
                )
            }
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = LoewePlatinum,
            )
        },
        confirmButton = {
            Sl420SecondaryButton(
                text = confirmLabel,
                accentColor = LoeweRed,
                onClick = onConfirm,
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

@Composable
private fun QuickTestResultRow(entry: QuickTestEntry) {
    val (accent, container, statusLabel) = when (entry.status) {
        QuickTestStatus.PASSED -> Triple(LoeweEmerald, LoeweEmeraldContainer, "OK")
        QuickTestStatus.FAILED -> Triple(LoeweRed, LoeweRedContainer, "FEHLER")
        QuickTestStatus.RUNNING -> Triple(LoeweIceBlue, LoeweElevated, "LÄUFT")
        QuickTestStatus.SKIPPED -> Triple(LoeweAmber, LoeweAmberContainer, "ÜBERSPR.")
    }
    Sl420MenuRibbonRow(
        title = entry.title,
        subtitle = entry.detail,
        selected = entry.status == QuickTestStatus.RUNNING,
        isRecording = entry.status == QuickTestStatus.FAILED,
        trailing = {
            Sl420Badge(
                text = entry.durationMs?.let { "$statusLabel · ${it}ms" } ?: statusLabel,
                accent = accent,
                container = container,
            )
        },
    )
}

@Composable
internal fun Sl420SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Sl420RibbonChip(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
    )
}
