package de.loewe.remote.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.loewe.remote.data.epg.LoeweEpgSource
import de.loewe.remote.data.persistence.AssistOledContent
import de.loewe.remote.data.persistence.AssistSeasonAnimation
import de.loewe.remote.data.persistence.AssistSkinMode
import de.loewe.remote.data.soap.LoeweHttpProtocol
import de.loewe.remote.data.soap.SoapExchangeLog
import de.loewe.remote.ui.components.Sl420SubTabRibbon
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.i18n.LoeweAppLanguage
import de.loewe.remote.ui.state.LoeweRemoteUiState
import de.loewe.remote.ui.theme.LoeweObsidian

enum class SettingsSubTab {
    CONNECTION,
    DIAGNOSTICS,
}

/**
 * SL420-Einstellungsreiter im geradlinigen Menüband-Design.
 * Blendet den Diagnose-Reiter automatisch aus, wenn `hideDiagnosticsUi` aktiviert ist.
 */
@Composable
fun SettingsScreen(
    selectedSubTab: SettingsSubTab,
    onSelectSubTab: (SettingsSubTab) -> Unit,
    uiState: LoeweRemoteUiState,
    diagnosticLogs: List<SoapExchangeLog>,
    onSendWakeOnLan: () -> Unit,
    onUpdateTvIp: (String) -> Unit,
    onUpdateDeviceName: (String) -> Unit,
    onProbeDevice: () -> Unit,
    onRequestPairing: () -> Unit,
    onResetPairing: () -> Unit,
    onRunQuickDiagnostics: () -> Unit,
    onRunFullStackDiagnostics: () -> Unit = {},
    onTestStatus: () -> Unit,
    onTestVolumes: () -> Unit,
    onTestInfoKey: () -> Unit,
    onSendTestRCKey: (Int, String) -> Unit,
    onUpdateProtocol: (LoeweHttpProtocol) -> Unit,
    onUpdateNamespace: (String) -> Unit,
    onToggleExperimentalTimers: (Boolean) -> Unit,
    onToggleHideDiagnostics: (Boolean) -> Unit,
    onToggleHideTvAppsSection: (Boolean) -> Unit = {},
    onToggleTvAppHidden: (appId: String, hidden: Boolean) -> Unit = { _, _ -> },
    onSaveMobileRecording: (email: String, pin: String) -> Unit,
    onSaveEpgCacheLimits: (maxChannels: Int, maxMb: Int, hours: Int) -> Unit,
    onSaveEpgSource: (LoeweEpgSource) -> Unit,
    onSaveUiScaleFactor: (Float) -> Unit,
    onSaveAppLanguage: (LoeweAppLanguage) -> Unit,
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
    onSaveDlnaDmsName: (String) -> Unit,
    onClearEpgCache: () -> Unit,
    onSaveCustomLogoUri: (channelName: String, uri: Uri) -> Unit,
    onSaveCustomLogoUrl: (channelName: String, imageUrl: String) -> Unit,
    onRemoveCustomLogo: (channelNameOrKey: String) -> Unit,
    onClearAllCustomLogos: () -> Unit,
    onSaveCustomDeviceImageUri: (modelName: String, uri: Uri) -> Unit = { _, _ -> },
    onSaveCustomDeviceImageUrl: (modelName: String, imageUrl: String) -> Unit = { _, _ -> },
    onRemoveCustomDeviceImage: (modelNameOrKey: String) -> Unit = {},
    onClearAllCustomDeviceImages: () -> Unit = {},
    onClearError: () -> Unit,
    onClearDiagnosticLogs: () -> Unit,
    onResetAppCompletely: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalLoeweStrings.current
    val hideDiagnostics = uiState.settings.hideDiagnosticsUi
    val effectiveTab = if (hideDiagnostics) SettingsSubTab.CONNECTION else selectedSubTab

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LoeweObsidian),
    ) {
        if (!hideDiagnostics) {
            Sl420SubTabRibbon(
                items = SettingsSubTab.entries.map { tab ->
                    val label = when (tab) {
                        SettingsSubTab.CONNECTION -> strings.subTabConnectionSetup
                        SettingsSubTab.DIAGNOSTICS -> if (diagnosticLogs.isNotEmpty()) {
                            "${strings.subTabDiagnostics} (${diagnosticLogs.size})"
                        } else {
                            strings.subTabDiagnostics
                        }
                    }
                    label to (effectiveTab == tab)
                },
                onSelectIndex = { idx -> onSelectSubTab(SettingsSubTab.entries[idx]) },
            )
        }

        when (effectiveTab) {
            SettingsSubTab.CONNECTION -> ConnectionAndTestScreen(
                uiState = uiState,
                onSendWakeOnLan = onSendWakeOnLan,
                onUpdateTvIp = onUpdateTvIp,
                onUpdateDeviceName = onUpdateDeviceName,
                onProbeDevice = onProbeDevice,
                onRequestPairing = onRequestPairing,
                onResetPairing = onResetPairing,
                onRunQuickDiagnostics = onRunQuickDiagnostics,
                onTestStatus = onTestStatus,
                onTestVolumes = onTestVolumes,
                onTestInfoKey = onTestInfoKey,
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
                onSaveLocalizationOverride = onSaveLocalizationOverride,
                onImportLocalizationOverrides = onImportLocalizationOverrides,
                onResetLocalizationOverrides = onResetLocalizationOverrides,
                onSaveAssistSkin = onSaveAssistSkin,
                onSaveAssistOledContent = onSaveAssistOledContent,
                onSaveAppAccentColor = onSaveAppAccentColor,
                onSaveAssistOledSlotConfig = onSaveAssistOledSlotConfig,
                onSaveAssistOledDisplayConfig = onSaveAssistOledDisplayConfig,
                onSaveAssistOledSeasonsEnabled = onSaveAssistOledSeasonsEnabled,
                onTriggerAssistSeasonTest = onTriggerAssistSeasonTest,
                onSaveUiVisualStyle = onSaveUiVisualStyle,
                onUnlockSecretOptions = onUnlockSecretOptions,
                onSetShowLoeweBrandWordmark = onSetShowLoeweBrandWordmark,
                onSaveAudioOnlyConfig = onSaveAudioOnlyConfig,
                onSaveWidgetConfig = onSaveWidgetConfig,
                onSaveRestApiConfig = onSaveRestApiConfig,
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
                onResetAppCompletely = onResetAppCompletely,
                onOpenDiagnostics = if (hideDiagnostics) null else {
                    { onSelectSubTab(SettingsSubTab.DIAGNOSTICS) }
                },
                modifier = Modifier.weight(1f),
            )

            SettingsSubTab.DIAGNOSTICS -> DiagnosticsScreen(
                logs = diagnosticLogs,
                canRunTests = uiState.settings.effectiveTvIp.isNotBlank(),
                canSendRCKeys = uiState.canControlTv,
                lastKeyFeedback = uiState.lastKeyInjectionMessage,
                fullStackReport = uiState.fullStackDiagnosticReport,
                isRunningFullStack = uiState.isRunningFullStackDiagnostics,
                onRunFullStackDiagnostics = onRunFullStackDiagnostics,
                onRunQuickDiagnostics = onRunQuickDiagnostics,
                onSendTestRCKey = onSendTestRCKey,
                onClearLogs = onClearDiagnosticLogs,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
