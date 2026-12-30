package de.loewe.remote.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.loewe.remote.data.epg.MobileRecordingEmailHelper
import de.loewe.remote.data.soap.ChannelItem
import de.loewe.remote.data.soap.DRPlusItem
import de.loewe.remote.data.soap.EpgEventItem
import de.loewe.remote.data.soap.LoeweHdrKeys
import de.loewe.remote.data.soap.LoeweRCKeys
import de.loewe.remote.data.soap.LoeweSoapClient
import de.loewe.remote.data.soap.ProgramTimerRequest
import de.loewe.remote.data.soap.TimerItem
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.verticalScroll
import de.loewe.remote.ui.components.EpgTimelinePreparedData
import de.loewe.remote.ui.components.LoeweBuddyLoadingBar
import de.loewe.remote.ui.components.LoeweBuddySpinner
import de.loewe.remote.ui.components.Sl420Badge
import de.loewe.remote.ui.components.Sl420ChannelLogoBox
import de.loewe.remote.ui.components.Sl420Checkbox
import de.loewe.remote.ui.components.Sl420CheckboxRow
import de.loewe.remote.ui.components.Sl420CompactSearchField
import de.loewe.remote.ui.components.Sl420DRPlusPreviewBox
import de.loewe.remote.ui.components.Sl420DrPlusHddCapacityBar
import de.loewe.remote.ui.components.Sl420DrPlusProgressBar
import de.loewe.remote.ui.components.Sl420EpgEventDetailDialog
import de.loewe.remote.ui.components.Sl420EpgTimelineHeader
import de.loewe.remote.ui.components.Sl420EpgTimelineRow
import de.loewe.remote.ui.components.Sl420ErrorBanner
import de.loewe.remote.ui.components.Sl420InfoIconButton
import de.loewe.remote.ui.components.Sl420KeyValueRow
import de.loewe.remote.ui.components.formatEpgTimeWindow
import de.loewe.remote.ui.components.prepareEpgTimelineData
import de.loewe.remote.ui.components.Sl420HorizontalScrollableRow
import de.loewe.remote.ui.components.Sl420PrimaryButton
import de.loewe.remote.ui.components.Sl420RecordButton
import de.loewe.remote.ui.components.Sl420RefreshIconButton
import de.loewe.remote.ui.components.Sl420VoiceMicIconButton
import de.loewe.remote.ui.components.Sl420RibbonChip
import de.loewe.remote.ui.components.Sl420SecondaryButton
import de.loewe.remote.ui.components.Sl420SubTabRibbon
import de.loewe.remote.ui.components.Sl420Tile
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.state.ChannelEpgPreviewState
import de.loewe.remote.ui.state.DrPlusDetailState
import de.loewe.remote.ui.state.LoeweRemoteUiState
import de.loewe.remote.ui.theme.LoeweRibbonWhite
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

private enum class ChannelsSubTab(val label: String) {
    LIST("SENDERLISTE"),
    EPG("EPG"),
}

private enum class DRPlusSubTab(val label: String) {
    ARCHIVE("DR+ ARCHIV"),
    TIMERS("TIMER"),
}

/**
 * Eigener SL420-Reiter für Live-TV, Favoritenlisten, Sender-Kacheln inkl. Logo & Handy-Stream
 * sowie den integrierten EPG-Programmführer inkl. 1-Tap-Aufnahme.
 */
@Composable
fun ChannelsScreen(
    uiState: LoeweRemoteUiState,
    onSelectChannelList: (String) -> Unit,
    onLoadChannels: (startIndex: Int, forceRefresh: Boolean) -> Unit,
    onToggleHideExternalInputs: () -> Unit,
    onZapToChannel: (ChannelItem) -> Unit,
    onZapToChannelPip: (ChannelItem) -> Unit = {},
    onZapToChannelAndLoadEpg: (ChannelItem) -> Unit = onZapToChannel,
    onZapToMedia: (locator: String, label: String?) -> Unit,
    onStreamChannel: (ChannelItem) -> Unit,
    onOpenChannelEpg: (ChannelItem) -> Unit,
    onLoadMoreChannelEpg: () -> Unit = {},
    onDismissChannelEpg: () -> Unit,
    onLoadEpg: (channelUuid: String?, channelLocator: String?, forceRefresh: Boolean) -> Unit,
    onProgramTimerFromEpg: (EpgEventItem) -> Unit,
    onOpenTvEpgKey: () -> Unit,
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
    onBackupCurrentChannelList: () -> Unit = {},
    onRestoreChannelListBackup: (backupId: String, targetName: String?) -> Unit = { _, _ -> },
    onDeleteChannelListBackup: (backupId: String) -> Unit = {},
    onImportChannelListBackupJson: (String) -> Unit = {},
    onImportChannelListBackupBytes: (ByteArray) -> Unit = {},
    onMirrorChannelBackupToTv: (backupId: String, targetTvId: String, targetName: String?) -> Unit = { _, _, _ -> },
    onSearchGlobalEpg: (String) -> Unit = {},
    onClearEpgSearch: () -> Unit = {},
    onClearError: () -> Unit,
    onOpenConnection: () -> Unit,
    onOpenDiagnostics: (() -> Unit)? = null,
    onOpenEmailSetup: () -> Unit = {},
    openEpgTimelineTrigger: Int = 0,
    modifier: Modifier = Modifier,
) {
    var activeSubTab by rememberSaveable { mutableStateOf(ChannelsSubTab.LIST) }
    var epgTimelineMode by rememberSaveable { mutableStateOf(true) }
    var selectedEpgChannelUuid by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedEpgChannelLocator by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var detailEvent by remember { mutableStateOf<EpgEventItem?>(null) }
    var editChannelListMode by rememberSaveable { mutableStateOf(false) }
    var showCreateListDialog by remember { mutableStateOf(false) }
    var showRenameListDialog by remember { mutableStateOf(false) }
    var showDeleteListDialog by remember { mutableStateOf(false) }
    var showAddChannelsDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var channelPendingDelete by remember { mutableStateOf<ChannelItem?>(null) }
    var channelPendingMove by remember { mutableStateOf<ChannelItem?>(null) }
    LaunchedEffect(openEpgTimelineTrigger) {
        if (openEpgTimelineTrigger > 0) {
            activeSubTab = ChannelsSubTab.EPG
            epgTimelineMode = true
            selectedEpgChannelUuid = null
            selectedEpgChannelLocator = null
            if (uiState.epg.items.isEmpty() && !uiState.epg.isLoading) {
                onLoadEpg(null, null, false)
            }
        }
    }
    val strings = LocalLoeweStrings.current
    val enabled = uiState.canControlTv
    val canBrowseEpg = uiState.canBrowseOfflineEpg
    val hideDiagnostics = uiState.settings.hideDiagnosticsUi

    if (showBackupDialog) {
        val otherPairedTvs = uiState.settings.tvProfiles.filter {
            it.id != uiState.settings.activeTvId && it.ip.isNotBlank() && !it.clientId.isNullOrBlank()
        }
        ChannelListBackupDialog(
            backups = uiState.channelBackups,
            currentListName = uiState.channelLists
                .firstOrNull { it.effectiveViewId == uiState.selectedChannelListView }?.name
                ?.takeIf { it.isNotBlank() } ?: uiState.selectedChannelListView.ifBlank { "Aktuelle Liste" },
            currentChannelCount = uiState.channels.items.count { !it.isExternalInput },
            canWriteToTv = enabled && !uiState.isEditingChannelList && !uiState.isMirroringChannelList,
            otherPairedTvs = otherPairedTvs,
            onBackupCurrent = onBackupCurrentChannelList,
            onRestoreToTv = { id, name ->
                onRestoreChannelListBackup(id, name)
                showBackupDialog = false
            },
            onMirrorToTv = { backupId, targetTvId ->
                onMirrorChannelBackupToTv(backupId, targetTvId, null)
                showBackupDialog = false
            },
            onDeleteBackup = onDeleteChannelListBackup,
            onImportJson = onImportChannelListBackupJson,
            onImportBytes = onImportChannelListBackupBytes,
            onDismiss = { showBackupDialog = false },
        )
    }
    val savedAtLabel = remember(uiState.offlineChannelsSavedAtMs) {
        uiState.offlineChannelsSavedAtMs?.let { ts ->
            runCatching {
                Instant.ofEpochMilli(ts)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("dd.MM. HH:mm", Locale.GERMAN))
            }.getOrNull()
        }
    }

    detailEvent?.let { ev ->
        Sl420EpgEventDetailDialog(
            event = ev,
            enabled = enabled,
            mobileRecordingEmail = uiState.settings.effectiveMobileRecordingEmail,
            mobileRecordingPin = uiState.settings.effectiveMobileRecordingPin,
            hideDiagnostics = hideDiagnostics,
            tvDisplayName = uiState.effectiveDeviceInfo.modelName,
            isTvOffline = uiState.isTvLikelyAwayOrOffline,
            onZapTv = {
                if (ev.locator.isNotBlank()) {
                    onZapToMedia(ev.locator, ev.channelName.ifBlank { ev.title })
                }
            },
            onRecord = { onProgramTimerFromEpg(ev) },
            onOpenEmailSetup = onOpenEmailSetup,
            onDismiss = { detailEvent = null },
        )
    }

    val channelEpgScrollState = rememberScrollState()
    val previewChannelId = uiState.channelEpgPreview?.channel?.uuid
    LaunchedEffect(previewChannelId) {
        if (previewChannelId != null) {
            channelEpgScrollState.scrollTo(0)
        }
    }

    if (detailEvent == null) {
        uiState.channelEpgPreview?.let { preview ->
            ChannelEpgPreviewDialog(
                preview = preview,
                scrollState = channelEpgScrollState,
                enabled = enabled,
                onDismiss = onDismissChannelEpg,
                onLoadMore = onLoadMoreChannelEpg,
                onSelectEventDetail = { ev ->
                    // Sender-EPG-Popup & geladene Liste NICHT verwerfen, damit beim Schließen
                    // der Sendungsdetails exakt wieder hierher zurückgekehrt wird!
                    detailEvent = ev
                },
                onZapTv = {
                    if (preview.events.isEmpty()) {
                        onZapToChannelAndLoadEpg(preview.channel)
                    } else {
                        onDismissChannelEpg()
                        onZapToChannel(preview.channel)
                    }
                },
                onRecordEvent = { ev ->
                    onProgramTimerFromEpg(ev)
                },
                onOpenFullEpg = {
                    onDismissChannelEpg()
                    selectedEpgChannelUuid = preview.channel.uuid.takeIf { it.isNotBlank() }
                    selectedEpgChannelLocator = preview.channel.locator.takeIf { it.isNotBlank() }
                    activeSubTab = ChannelsSubTab.EPG
                    onLoadEpg(selectedEpgChannelUuid, selectedEpgChannelLocator, true)
                },
            )
        }
    }

    val activeListSummary = remember(uiState.channelLists, uiState.selectedChannelListView) {
        uiState.channelLists.firstOrNull { it.effectiveViewId == uiState.selectedChannelListView }
    }
    val canEditActiveList = activeListSummary?.isEditableFavoriteList == true

    // Lokaler Draft für butterweiches 0-ms-Umsortieren (▲/▼, Ziehen, Zielplatz) -> 1-Tap „Am TV speichern“
    // Bei Listenwechsel / Server-Order-Änderung zurücksetzen; bei progressiver GetMediaItem-Auflösung
    // (gleiche UUIDs, frisch aufgelöste Namen/Logos) die Draft-Reihenfolge beibehalten und Metadaten nachziehen!
    var draftChannels by remember { mutableStateOf<List<ChannelItem>>(emptyList()) }
    var lastDraftSyncedOrderSig by remember { mutableStateOf("") }
    val serverOrderSignature = remember(uiState.selectedChannelListView, uiState.channels.items) {
        uiState.selectedChannelListView + "|" + uiState.channels.items.joinToString(",") {
            it.uuid.ifBlank { it.locator }.ifBlank { it.caption }
        }
    }
    LaunchedEffect(editChannelListMode, canEditActiveList, uiState.selectedChannelListView, uiState.channels.items) {
        if (editChannelListMode && canEditActiveList) {
            if (draftChannels.isEmpty() || lastDraftSyncedOrderSig != serverOrderSignature) {
                draftChannels = uiState.channels.items
                lastDraftSyncedOrderSig = serverOrderSignature
            } else {
                // Gleiche Server-Order, aber ggf. frisch aufgelöste Namen/Logos/Locators nach GetMediaItem ->
                // Draft-Reihenfolge behalten, Metadaten aktualisieren (verhindert hängenbleibende chl0:-Einträge!)
                val byUuid = uiState.channels.items
                    .filter { it.uuid.isNotBlank() }
                    .associateBy { it.uuid }
                draftChannels = draftChannels.map { existing ->
                    val fresh = existing.uuid.takeIf { it.isNotBlank() }?.let { byUuid[it] }
                    if (fresh != null) {
                        existing.copy(
                            caption = fresh.caption,
                            locator = fresh.locator.ifBlank { existing.locator },
                            thumbnailUrl = fresh.thumbnailUrl ?: existing.thumbnailUrl,
                            streamingUrl = fresh.streamingUrl ?: existing.streamingUrl,
                        )
                    } else {
                        existing
                    }
                }
            }
        } else if (!editChannelListMode) {
            draftChannels = emptyList()
            lastDraftSyncedOrderSig = ""
        }
    }
    val pendingMoveCount = remember(editChannelListMode, canEditActiveList, draftChannels, uiState.channels.items) {
        if (!editChannelListMode || !canEditActiveList || draftChannels.size != uiState.channels.items.size) {
            0
        } else {
            val curKeys = uiState.channels.items.map { it.uuid.ifBlank { it.locator }.ifBlank { it.caption } }
            val dstKeys = draftChannels.map { it.uuid.ifBlank { it.locator }.ifBlank { it.caption } }
            de.loewe.remote.ui.state.LoeweRemoteViewModel.computeMinimalFavoriteListMoves(curKeys, dstKeys).size
        }
    }
    val hasPendingReorder = pendingMoveCount > 0

    fun moveDraftItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in draftChannels.indices) return
        val clampedTo = toIndex.coerceIn(0, draftChannels.lastIndex)
        if (fromIndex == clampedTo) return
        val copy = draftChannels.toMutableList()
        val item = copy.removeAt(fromIndex)
        copy.add(clampedTo, item)
        draftChannels = copy
    }

    if (showCreateListDialog) {
        FavoriteListNameDialog(
            title = strings.ui.chEditorCreateListTitle,
            label = strings.ui.chEditorListNameLabel,
            initialName = "",
            confirmLabel = strings.save,
            onConfirm = { newName ->
                showCreateListDialog = false
                onCreateFavoriteList(newName)
            },
            onDismiss = { showCreateListDialog = false },
        )
    }

    if (showRenameListDialog && activeListSummary != null && canEditActiveList) {
        FavoriteListNameDialog(
            title = strings.ui.chEditorRenameListTitle,
            label = strings.ui.chEditorListNameLabel,
            initialName = activeListSummary.name,
            confirmLabel = strings.save,
            onConfirm = { newName ->
                showRenameListDialog = false
                onRenameFavoriteList(activeListSummary.effectiveViewId, newName)
            },
            onDismiss = { showRenameListDialog = false },
        )
    }

    if (showDeleteListDialog && activeListSummary != null && canEditActiveList) {
        AlertDialog(
            onDismissRequest = { showDeleteListDialog = false },
            containerColor = LoeweAnthracite,
            titleContentColor = LoewePlatinum,
            textContentColor = LoeweSilver,
            shape = RoundedCornerShape(0.dp),
            title = { Text(strings.ui.chEditorDeleteListTitle) },
            text = {
                Text(
                    String.format(
                        Locale.ROOT,
                        strings.ui.chEditorDeleteListQuestionFmt,
                        activeListSummary.name.ifBlank { activeListSummary.effectiveViewId },
                    ),
                )
            },
            confirmButton = {
                Sl420RecordButton(
                    text = strings.delete,
                    onClick = {
                        showDeleteListDialog = false
                        onDeleteFavoriteList(
                            activeListSummary.effectiveViewId,
                            activeListSummary.name.ifBlank { activeListSummary.effectiveViewId },
                        )
                    },
                )
            },
            dismissButton = {
                Sl420SecondaryButton(
                    text = strings.cancel,
                    onClick = { showDeleteListDialog = false },
                )
            },
        )
    }

    channelPendingDelete?.let { ch ->
        val slot = ch.channelNumber ?: (uiState.channels.items.indexOfFirst { it.uuid == ch.uuid && it.locator == ch.locator } + 1)
        AlertDialog(
            onDismissRequest = { channelPendingDelete = null },
            containerColor = LoeweAnthracite,
            titleContentColor = LoewePlatinum,
            textContentColor = LoeweSilver,
            shape = RoundedCornerShape(0.dp),
            title = { Text(strings.ui.chEditorRemoveChannelTitle) },
            text = {
                Text(
                    String.format(
                        Locale.ROOT,
                        strings.ui.chEditorRemoveChannelQuestionFmt,
                        ch.caption,
                        slot.coerceAtLeast(1),
                    ),
                )
            },
            confirmButton = {
                Sl420RecordButton(
                    text = strings.delete,
                    onClick = {
                        channelPendingDelete = null
                        onRemoveChannelFromFavoriteList(ch)
                    },
                )
            },
            dismissButton = {
                Sl420SecondaryButton(
                    text = strings.cancel,
                    onClick = { channelPendingDelete = null },
                )
            },
        )
    }

    channelPendingMove?.let { ch ->
        val listForMove = if (editChannelListMode && canEditActiveList && draftChannels.isNotEmpty()) {
            draftChannels
        } else {
            uiState.channels.items
        }
        val totalSlots = maxOf(listForMove.size, 1)
        val curIdx = listForMove.indexOfFirst { it.uuid == ch.uuid && it.locator == ch.locator }
        val curSlot = if (curIdx >= 0) curIdx + 1 else (ch.channelNumber ?: 1)
        MoveChannelToSlotDialog(
            channelName = ch.caption,
            currentSlot = curSlot.coerceAtLeast(1),
            maxSlot = totalSlots,
            onConfirm = { targetSlot ->
                channelPendingMove = null
                if (editChannelListMode && canEditActiveList && curIdx >= 0) {
                    moveDraftItem(curIdx, targetSlot - 1)
                } else {
                    onMoveChannelInFavoriteList(ch, targetSlot)
                }
            },
            onDismiss = { channelPendingMove = null },
        )
    }

    if (showAddChannelsDialog && activeListSummary != null && canEditActiveList) {
        AddChannelsToFavoriteDialog(
            targetListName = activeListSummary.name.ifBlank { activeListSummary.effectiveViewId },
            sourceListName = uiState.sourceCatalogListName,
            sourceChannels = uiState.sourceCatalogChannels,
            existingLocators = remember(uiState.channels.items) {
                uiState.channels.items.mapNotNull { ch ->
                    LoeweSoapClient.extractCanonicalChannelKey(ch.locator.ifBlank { ch.uuid })
                        .takeIf { it.isNotBlank() }
                }.toSet()
            },
            isLoading = uiState.isLoadingSourceCatalog,
            onReloadSource = onLoadSourceChannelsForEditor,
            onConfirmAdd = { selected ->
                showAddChannelsDialog = false
                onAddChannelsToFavoriteList(activeListSummary.effectiveViewId, selected)
            },
            onDismiss = { showAddChannelsDialog = false },
        )
    }

    val searchColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LoeweFocusWhite,
        unfocusedBorderColor = LoeweHairline,
        focusedTextColor = LoewePlatinum,
        unfocusedTextColor = LoewePlatinum,
        focusedContainerColor = LoeweGraphite,
        unfocusedContainerColor = LoeweGraphite,
    )

    val tvChannelsForEpg = remember(uiState.channels.items) {
        uiState.channels.items.filterNot { it.isExternalInput }
    }
    val epgTimelineScrollState = rememberScrollState()

    // Live-Sendungen einmalig in O(N) indizieren (verhindert O(C*N)-Ruckler in der Senderliste)
    val liveEventIndex = remember(uiState.epg.items) {
        val byKey = HashMap<String, EpgEventItem>()
        val byName = HashMap<String, EpgEventItem>()
        for (ev in uiState.epg.items) {
            if (!ev.isLiveNow) continue
            val key = LoeweSoapClient.extractCanonicalChannelKey(ev.locator.ifBlank { ev.channelUuid })
            if (key.isNotBlank() && key !in byKey) byKey[key] = ev
            val name = ev.channelName.lowercase(Locale.ROOT).trim()
            if (name.isNotBlank() && name !in byName) byName[name] = ev
        }
        byKey to byName
    }

    // Stabile Signaturen verhindern, dass 12s-Hintergrund-Timer-Polls die EPG-Timeline-Aufbereitung
    // und damit die Lade-Buddy-Animation unnötig immer wieder neu anstoßen.
    val channelsSignature = remember(tvChannelsForEpg) {
        "${tvChannelsForEpg.size}:${tvChannelsForEpg.firstOrNull()?.uuid}:${tvChannelsForEpg.lastOrNull()?.uuid}"
    }
    val timersSignature = remember(uiState.timers.items) {
        uiState.timers.items.joinToString("|") { "${it.uuid}:${it.startTimeEpochSeconds}:${it.isRecordingNow}" }
    }
    val epgSignature = remember(uiState.epg.items) {
        "${uiState.epg.items.size}:${uiState.epg.items.firstOrNull()?.uuid}:${uiState.epg.items.lastOrNull()?.uuid}"
    }

    // EPG-Timeline-Aufbereitung asynchron auf Dispatchers.Default (kein UI-Freeze auch bei bis zu 1.000 Sendern!)
    val preparedTimelineState = produceState<Pair<Boolean, EpgTimelinePreparedData?>>(
        initialValue = false to null,
        activeSubTab,
        epgTimelineMode,
        channelsSignature,
        epgSignature,
        timersSignature,
        uiState.settings.epgCacheHours,
    ) {
        if (activeSubTab != ChannelsSubTab.EPG || !epgTimelineMode || uiState.epg.items.isEmpty()) {
            value = false to null
            return@produceState
        }
        // Lade-Indikator nur bei echter Erstaufbereitung einblenden (nicht bei stillen Hintergrund-Updates!)
        if (value.second == null) {
            value = true to null
        }
        val computed = withContext(Dispatchers.Default) {
            prepareEpgTimelineData(
                channels = tvChannelsForEpg,
                events = uiState.epg.items,
                timers = uiState.timers.items,
                forecastHours = uiState.settings.epgCacheHours,
            )
        }
        value = false to computed
    }
    val isPreparingTimeline = preparedTimelineState.value.first
    val preparedTimeline = preparedTimelineState.value.second

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LoeweObsidian),
    ) {
        if (uiState.isResolvingStream) {
            LoeweBuddyLoadingBar(compact = true)
        }

        // SL420 Sub-Tab Menüband: SENDERLISTE | EPG (inkl. Ladeanimation direkt im EPG-Button!)
        Sl420SubTabRibbon(
            items = ChannelsSubTab.entries.map { tab ->
                val lbl = if (tab == ChannelsSubTab.LIST) strings.subTabChannelList else strings.subTabEpg
                lbl to (tab == activeSubTab)
            },
            onSelectIndex = { idx ->
                val tab = ChannelsSubTab.entries[idx]
                activeSubTab = tab
                if (tab == ChannelsSubTab.EPG && uiState.epg.items.isEmpty() && !uiState.epg.isLoading && canBrowseEpg) {
                    onLoadEpg(selectedEpgChannelUuid, selectedEpgChannelLocator, false)
                }
            },
            loadingIndices = buildSet {
                if (uiState.channels.isLoading) add(ChannelsSubTab.LIST.ordinal)
                if (uiState.epg.isLoading || isPreparingTimeline) add(ChannelsSubTab.EPG.ordinal)
            },
        )

        // Fixierte (sticky) Editor-Aktionsleiste im Bearbeitungsmodus:
        // „Am TV speichern“, „Verwerfen“, „Am TV aktivieren“ und „Fertig“ bleiben beim Scrollen
        // durch die Sendertabelle permanent sichtbar und sofort erreichbar.
        if (activeSubTab == ChannelsSubTab.LIST && editChannelListMode && canEditActiveList && activeListSummary != null) {
            val activeListTitle = activeListSummary.name.ifBlank { activeListSummary.effectiveViewId }
            val firstEditableChannel = uiState.channels.items.firstOrNull {
                !it.isExternalInput && it.locator.isNotBlank()
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LoeweAnthracite)
                    .border(1.dp, if (hasPendingReorder) LoeweIceBlue else LoeweHairline)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "✎ $activeListTitle",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LoewePlatinum,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (hasPendingReorder) {
                                "$pendingMoveCount Verschiebung(en) offen · „Speichern“ schreibt direkt auf den TV"
                            } else {
                                "Synchron mit TV · ☰ ziehen, ▲/▼ oder Platznummer tippen"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasPendingReorder) LoeweIceBlue else LoeweSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Sl420SecondaryButton(
                        text = strings.ui.chEditorButtonDone,
                        enabled = !uiState.isEditingChannelList,
                        onClick = {
                            if (hasPendingReorder) {
                                onApplyFavoriteListReorder(activeListSummary.effectiveViewId, draftChannels)
                            }
                            editChannelListMode = false
                        },
                    )
                }

                if (uiState.isEditingChannelList) {
                    LoeweBuddyLoadingBar(compact = true)
                }

                if (hasPendingReorder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Sl420PrimaryButton(
                            text = "✓ Am TV speichern ($pendingMoveCount)",
                            enabled = enabled && !uiState.isEditingChannelList,
                            onClick = {
                                onApplyFavoriteListReorder(activeListSummary.effectiveViewId, draftChannels)
                            },
                            modifier = Modifier.weight(1.45f),
                        )
                        Sl420SecondaryButton(
                            text = "↺ Verwerfen",
                            enabled = !uiState.isEditingChannelList,
                            onClick = { draftChannels = uiState.channels.items },
                            modifier = Modifier.weight(0.95f),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (firstEditableChannel != null) {
                            Sl420PrimaryButton(
                                text = "▶ Am TV aktivieren",
                                enabled = enabled && !uiState.isEditingChannelList,
                                onClick = { onZapToChannel(firstEditableChannel) },
                                modifier = Modifier.weight(1.25f),
                            )
                        }
                        Sl420SecondaryButton(
                            text = "+ Sender",
                            enabled = enabled && !uiState.isEditingChannelList,
                            onClick = {
                                val needsReload = uiState.sourceCatalogChannels.isEmpty() ||
                                    uiState.sourceCatalogChannels.any { it.locator.isBlank() }
                                if (needsReload && !uiState.isLoadingSourceCatalog) {
                                    onLoadSourceChannelsForEditor()
                                }
                                showAddChannelsDialog = true
                            },
                            modifier = Modifier.weight(0.95f),
                        )
                    }
                }
            }
        }

        val isMb180Tv = uiState.effectiveDeviceInfo.chassis.equals("MB180", ignoreCase = true) ||
            uiState.activeTv?.isMb180 == true
        val memoFilteredChannels = remember(uiState.channels.items, uiState.hideExternalInputs, searchQuery) {
            uiState.channels.items.filter { ch ->
                val passExternal = !uiState.hideExternalInputs || !ch.isExternalInput
                val passSearch = searchQuery.isBlank() ||
                    ch.caption.contains(searchQuery, ignoreCase = true) ||
                    ch.externalInputBadge?.contains(searchQuery, ignoreCase = true) == true ||
                    ch.channelNumber?.toString()?.contains(searchQuery) == true
                passExternal && passSearch
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!enabled) {
                item(key = "not_paired_channels") {
                    if (isMb180Tv) {
                        Sl420Tile(
                            title = "MB180 · DLNA / MediaHome-Modus",
                            subtitle = "Dieses Chassis nutzt DLNA/UPnP statt SOAP Port 905.",
                            highlighted = true,
                        ) {
                            Text(
                                text = "Senderlisten-Steuerung über Port 905 wird ab Chassis SL2xx/SL3xx/SL4xx unterstützt. Nutze für dein MB180 den DLNA-Reiter (MediaHome) oder wechsle oben auf einen SL-TV.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LoeweSilver,
                            )
                        }
                    } else {
                        Sl420Tile(title = strings.pairingRequiredTitle, highlighted = true) {
                            Text(
                                text = strings.ui.channelsPairingHint,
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
            }

            if (activeSubTab == ChannelsSubTab.LIST) {
                val externalCount = uiState.channels.items.count { it.isExternalInput }

                item(key = "ch_controls") {
                    Sl420Tile(
                        title = strings.channelsTitle,
                        subtitle = when {
                            uiState.isUsingOfflineChannels && uiState.channels.items.isNotEmpty() ->
                                "${uiState.channels.items.size} gespeicherte Sender" +
                                    (savedAtLabel?.let { " (Stand $it)" }.orEmpty()) +
                                    " · Offline-EPG & E-Mail-Timer bereit"
                            uiState.channels.items.isNotEmpty() ->
                                "${uiState.channels.items.size} Einträge geladen · TV-Start, Stream & laufendes EPG"
                            else ->
                                "Favoritenliste wählen, am TV umschalten oder direkt auf dem Handy streamen"
                        },
                        trailing = {
                            if (uiState.isUsingOfflineChannels) {
                                Sl420Badge("OFFLINE-TABELLE", LoeweAmber, LoeweAmberContainer)
                            } else if (uiState.channels.fromCache && !hideDiagnostics) {
                                Sl420Badge("CACHE", LoeweIceBlue, LoeweIceBlueContainer)
                            }
                        },
                    ) {
                        if (uiState.channels.isLoading) {
                            LoeweBuddyLoadingBar(compact = true)
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        if (uiState.channelLists.isNotEmpty()) {
                            Sl420HorizontalScrollableRow {
                                uiState.channelLists.forEach { listMeta ->
                                    val active = uiState.selectedChannelListView == listMeta.effectiveViewId
                                    Sl420RibbonChip(
                                        label = listMeta.name.ifBlank { listMeta.effectiveViewId },
                                        selected = active,
                                        onClick = { onSelectChannelList(listMeta.effectiveViewId) },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        if (!editChannelListMode || !canEditActiveList) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(strings.channelsFilterPlaceholder, color = LoeweMuted) },
                                singleLine = true,
                                colors = searchColors,
                                shape = RoundedCornerShape(0.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Sl420RefreshIconButton(
                                    enabled = enabled && !uiState.isEditingChannelList,
                                    isLoading = uiState.channels.isLoading,
                                    onClick = { onLoadChannels(0, true) },
                                )
                                Sl420SecondaryButton(
                                    text = if (editChannelListMode) strings.ui.chEditorButtonDone else strings.ui.chEditorButtonEdit,
                                    enabled = enabled && !uiState.isUsingOfflineChannels && !uiState.isEditingChannelList,
                                    onClick = {
                                        if (editChannelListMode && hasPendingReorder && activeListSummary != null) {
                                            onApplyFavoriteListReorder(activeListSummary.effectiveViewId, draftChannels)
                                        }
                                        editChannelListMode = !editChannelListMode
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                Sl420SecondaryButton(
                                    text = "Backups (${uiState.channelBackups.size})",
                                    onClick = { showBackupDialog = true },
                                    modifier = Modifier.weight(0.85f),
                                )
                                Sl420InfoIconButton(
                                    helpTitle = strings.ui.chEditorHelpTitle,
                                    helpBody = strings.ui.chEditorHelpBody,
                                )
                            }
                        }

                        if (editChannelListMode) {
                            if (canEditActiveList) {
                                // Kompakte Listen-Verwaltung (Speichern/Aktivieren/Sender+ liegen oben in der fixierten Leiste)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Sl420SecondaryButton(
                                        text = strings.ui.chEditorNewListButton,
                                        enabled = enabled && !uiState.isEditingChannelList,
                                        onClick = { showCreateListDialog = true },
                                        modifier = Modifier.weight(1f),
                                    )
                                    Sl420SecondaryButton(
                                        text = "✎ Name",
                                        enabled = enabled && !uiState.isEditingChannelList,
                                        onClick = { showRenameListDialog = true },
                                        modifier = Modifier.weight(0.95f),
                                    )
                                    Sl420RecordButton(
                                        text = strings.delete,
                                        enabled = enabled && !uiState.isEditingChannelList,
                                        onClick = { showDeleteListDialog = true },
                                        modifier = Modifier.weight(0.85f),
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(color = LoeweHairline)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = strings.ui.chEditorReadOnlyHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LoeweSilver,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                val favLists = uiState.channelLists.filter { it.isEditableFavoriteList }
                                if (favLists.isNotEmpty()) {
                                    Sl420HorizontalScrollableRow {
                                        favLists.forEach { fav ->
                                            Sl420RibbonChip(
                                                label = "✎ ${fav.name.ifBlank { fav.effectiveViewId }}",
                                                selected = false,
                                                onClick = { onSelectChannelList(fav.effectiveViewId) },
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                                Sl420PrimaryButton(
                                    text = strings.ui.chEditorNewListButton,
                                    enabled = enabled && !uiState.isEditingChannelList,
                                    onClick = { showCreateListDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                val filteredChannels = memoFilteredChannels

                if (editChannelListMode && canEditActiveList) {
                    val activeDraft = draftChannels.ifEmpty { uiState.channels.items }
                    val filteredDraft = activeDraft.filter { ch ->
                        val passExternal = !uiState.hideExternalInputs || !ch.isExternalInput
                        val passSearch = searchQuery.isBlank() ||
                            ch.caption.contains(searchQuery, ignoreCase = true) ||
                            ch.externalInputBadge?.contains(searchQuery, ignoreCase = true) == true ||
                            ch.channelNumber?.toString()?.contains(searchQuery) == true
                        passExternal && passSearch
                    }
                    items(
                        filteredDraft,
                        key = { ch -> "edit_${ch.uuid}_${ch.locator}_${ch.caption}" },
                    ) { ch ->
                        val idxInDraft = activeDraft.indexOfFirst { it.uuid == ch.uuid && it.locator == ch.locator }
                        val slotNum = (idxInDraft + 1).coerceAtLeast(1)
                        EditableFavoriteChannelRow(
                            channel = ch,
                            slotNumber = slotNum,
                            canMoveUp = idxInDraft > 0,
                            canMoveDown = idxInDraft in 0 until activeDraft.lastIndex,
                            enabled = enabled && !uiState.isEditingChannelList,
                            onMoveUp = { moveDraftItem(idxInDraft, idxInDraft - 1) },
                            onMoveDown = { moveDraftItem(idxInDraft, idxInDraft + 1) },
                            onDragStep = { deltaSteps ->
                                val freshIdx = draftChannels.indexOfFirst { it.uuid == ch.uuid && it.locator == ch.locator }
                                if (freshIdx >= 0) {
                                    moveDraftItem(freshIdx, freshIdx + deltaSteps)
                                }
                            },
                            onMoveToSlot = { channelPendingMove = ch },
                            onRemove = { channelPendingDelete = ch },
                        )
                    }
                } else {
                    items(
                        filteredChannels.chunked(2),
                        key = { row -> row.joinToString("|") { "${it.uuid}_${it.locator}_${it.caption}" } },
                    ) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowItems.forEach { ch ->
                                val chKey = LoeweSoapClient.extractCanonicalChannelKey(ch.locator.ifBlank { ch.uuid })
                                val liveEventForChannel = liveEventIndex.first[chKey]
                                    ?: liveEventIndex.second[ch.caption.lowercase(Locale.ROOT).trim()]
                                ChannelGridTile(
                                    channel = ch,
                                    liveEvent = liveEventForChannel,
                                    enabled = enabled && !uiState.isResolvingStream,
                                    isPipActive = uiState.isChannelActiveInPip(ch),
                                    pipEnabled = enabled && !uiState.isResolvingStream && !uiState.isPipBlockedByDlna,
                                    onZapTv = { onZapToChannel(ch) },
                                    onZapPip = { onZapToChannelPip(ch) },
                                    onStreamPhone = { onStreamChannel(ch) },
                                    onOpenEpg = { onOpenChannelEpg(ch) },
                                    onOpenLiveEventDetail = { ev -> detailEvent = ev },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                if (uiState.channels.items.isNotEmpty() &&
                    (uiState.channels.totalResults == null || uiState.channels.items.size < uiState.channels.totalResults)
                ) {
                    item(key = "ch_more") {
                        Sl420SecondaryButton(
                            text = String.format(
                                Locale.ROOT,
                                strings.ui.channelsLoadMoreFmt,
                                uiState.channels.items.size,
                                uiState.channels.totalResults?.toString() ?: "?",
                            ),
                            enabled = enabled && !uiState.channels.isLoading,
                            onClick = { onLoadChannels(uiState.channels.items.size, false) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                // EPG · Elektronischer Programmführer
                item(key = "epg_controls") {
                    Sl420Tile(
                        title = strings.epgTitle,
                        subtitle = if (uiState.isUsingOfflineChannels) {
                            "Gespeicherte TV-Sendertabelle aktiv" +
                                (savedAtLabel?.let { " (Stand $it)" }.orEmpty()) +
                                " · Web-EPG & Mobile Recording"
                        } else {
                            strings.epgSubtitle
                        },
                        infoHelp = strings.helpEpgGuideTitle to strings.helpEpgGuideBody,
                        trailing = {
                            if (uiState.isUsingOfflineChannels) {
                                Sl420Badge("OFFLINE-EPG", LoeweAmber, LoeweAmberContainer)
                            } else if (uiState.epg.fromCache && !hideDiagnostics) {
                                Sl420Badge("CACHE", LoeweIceBlue, LoeweIceBlueContainer)
                            }
                        },
                    ) {
                        if (uiState.epg.isLoading) {
                            LoeweBuddyLoadingBar(compact = true)
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        if (uiState.channelLists.isNotEmpty()) {
                            Sl420HorizontalScrollableRow {
                                uiState.channelLists.forEach { listMeta ->
                                    val active = uiState.selectedChannelListView == listMeta.effectiveViewId
                                    Sl420RibbonChip(
                                        label = listMeta.name.ifBlank { listMeta.effectiveViewId },
                                        selected = active,
                                        onClick = {
                                            selectedEpgChannelUuid = null
                                            selectedEpgChannelLocator = null
                                            onSelectChannelList(listMeta.effectiveViewId)
                                        },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        // Globale EPG-Volltextsuche über alle geladenen Sender (v1.6.0)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Sl420CompactSearchField(
                                value = uiState.epgSearchQuery,
                                onValueChange = { q ->
                                    if (q.isEmpty()) onClearEpgSearch() else onSearchGlobalEpg(q)
                                },
                                placeholder = "EPG global suchen (Titel, Sendung, Sender)…",
                                modifier = Modifier.weight(1f),
                            )
                            if (uiState.isSearchingEpg) {
                                LoeweBuddySpinner(size = 24.dp)
                            } else if (uiState.epgSearchQuery.trim().length >= 2) {
                                Sl420Badge(
                                    text = "${uiState.epgSearchResults.size}",
                                    accent = LoeweIceBlue,
                                    container = LoeweIceBlueContainer,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        // Umschaltung zwischen Original-TV-Zeitbalken und Listenansicht
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Sl420RibbonChip(
                                label = strings.epgTimelineTab,
                                selected = epgTimelineMode,
                                onClick = {
                                    epgTimelineMode = true
                                    if (selectedEpgChannelUuid != null) {
                                        selectedEpgChannelUuid = null
                                        selectedEpgChannelLocator = null
                                        if (canBrowseEpg) onLoadEpg(null, null, false)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Sl420RibbonChip(
                                label = strings.epgListTab,
                                selected = !epgTimelineMode,
                                onClick = { epgTimelineMode = false },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        if (!epgTimelineMode && tvChannelsForEpg.isNotEmpty()) {
                            Sl420HorizontalScrollableRow {
                                Sl420RibbonChip(
                                    label = strings.epgAllChannels,
                                    selected = selectedEpgChannelUuid == null,
                                    onClick = {
                                        selectedEpgChannelUuid = null
                                        selectedEpgChannelLocator = null
                                        if (canBrowseEpg) onLoadEpg(null, null, true)
                                    },
                                )
                                tvChannelsForEpg.take(25).forEach { ch ->
                                    val active = selectedEpgChannelUuid == ch.uuid && ch.uuid.isNotBlank()
                                    Sl420RibbonChip(
                                        label = ch.caption,
                                        selected = active,
                                        onClick = {
                                            selectedEpgChannelUuid = ch.uuid.takeIf { it.isNotBlank() }
                                            selectedEpgChannelLocator = ch.locator.takeIf { it.isNotBlank() }
                                            if (canBrowseEpg) {
                                                onLoadEpg(
                                                    selectedEpgChannelUuid,
                                                    selectedEpgChannelLocator,
                                                    true,
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Sl420PrimaryButton(
                                text = if (uiState.isUsingOfflineChannels) strings.refreshWebEpg else strings.refresh,
                                enabled = canBrowseEpg,
                                onClick = { onLoadEpg(selectedEpgChannelUuid, selectedEpgChannelLocator, true) },
                                modifier = Modifier.weight(1f),
                            )
                            Sl420SecondaryButton(
                                text = strings.epgTvKey,
                                enabled = enabled,
                                onClick = onOpenTvEpgKey,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                val isGlobalSearchActive = uiState.epgSearchQuery.trim().length >= 2
                if (isGlobalSearchActive) {
                    if (uiState.isSearchingEpg && uiState.epgSearchResults.isEmpty()) {
                        item(key = "epg_search_loading") {
                            Sl420Tile(title = "EPG-VOLLTEXTSUCHE", highlighted = true) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    LoeweBuddySpinner(size = 30.dp)
                                    Text(
                                        text = "Durchsuche alle geladenen Sender nach „${uiState.epgSearchQuery.trim()}“…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LoewePlatinum,
                                    )
                                }
                            }
                        }
                    } else if (uiState.epgSearchResults.isEmpty()) {
                        item(key = "epg_search_empty") {
                            Sl420Tile(
                                title = "KEINE EPG-TREFFER",
                                subtitle = "Keine Sendung zu „${uiState.epgSearchQuery.trim()}“ in den geladenen Sendern gefunden.",
                            ) {
                                Sl420SecondaryButton(
                                    text = "Suche zurücksetzen",
                                    onClick = onClearEpgSearch,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    } else {
                        items(
                            uiState.epgSearchResults,
                            key = { "search_${it.uuid}_${it.title}_${it.startTimeRaw}_${it.channelName}" },
                        ) { ev ->
                            EpgEventCard(
                                event = ev,
                                enabled = enabled,
                                hideDiagnostics = hideDiagnostics,
                                onOpenDetail = { detailEvent = ev },
                                onZapTv = {
                                    if (ev.locator.isNotBlank()) {
                                        onZapToMedia(ev.locator, ev.channelName.ifBlank { ev.title })
                                    }
                                },
                                onRecord = { onProgramTimerFromEpg(ev) },
                            )
                        }
                    }
                } else if (uiState.epg.items.isEmpty() && !uiState.epg.isLoading) {
                    item(key = "epg_empty") {
                        Sl420Tile(
                            title = if (uiState.epgInfoMessage != null) {
                                strings.epgNoDataTitle
                            } else {
                                strings.epgEmptyTitle
                            },
                            subtitle = uiState.epgInfoMessage ?: strings.epgEmptySubtitle,
                        ) {
                            if (uiState.epgInfoMessage != null && enabled) {
                                Sl420SecondaryButton(
                                    text = strings.epgTvKey,
                                    onClick = onOpenTvEpgKey,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                } else if (epgTimelineMode) {
                    if (preparedTimeline == null) {
                        item(key = "epg_timeline_loading") {
                            Sl420Tile(title = strings.epgTitle, highlighted = true) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    LoeweBuddySpinner(size = 34.dp)
                                    Text(
                                        text = strings.epgLoadingTimeline,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LoewePlatinum,
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "epg_timeline_header") {
                            Sl420EpgTimelineHeader(
                                prepared = preparedTimeline,
                                scrollState = epgTimelineScrollState,
                            )
                        }
                        items(
                            items = preparedTimeline.rows,
                            key = { it.rowKey },
                        ) { row ->
                            Sl420EpgTimelineRow(
                                row = row,
                                prepared = preparedTimeline,
                                scrollState = epgTimelineScrollState,
                                onSelectEvent = { ev -> detailEvent = ev },
                            )
                        }
                    }
                    if (!hideDiagnostics && uiState.epgInfoMessage != null) {
                        item(key = "epg_scope_note") {
                            Text(
                                text = uiState.epgInfoMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweSilver,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            )
                        }
                    }
                } else {
                    items(
                        uiState.epg.items,
                        key = { "${it.uuid}_${it.title}_${it.startTimeRaw}_${it.channelName}" },
                    ) { ev ->
                        EpgEventCard(
                            event = ev,
                            enabled = enabled,
                            hideDiagnostics = hideDiagnostics,
                            onOpenDetail = { detailEvent = ev },
                            onZapTv = {
                                if (ev.locator.isNotBlank()) {
                                    onZapToMedia(ev.locator, ev.channelName.ifBlank { ev.title })
                                }
                            },
                            onRecord = { onProgramTimerFromEpg(ev) },
                        )
                    }
                    if (!hideDiagnostics && uiState.epgInfoMessage != null) {
                        item(key = "epg_scope_note") {
                            Text(
                                text = uiState.epgInfoMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweSilver,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelEpgPreviewDialog(
    preview: ChannelEpgPreviewState,
    scrollState: androidx.compose.foundation.ScrollState,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onLoadMore: () -> Unit = {},
    onSelectEventDetail: (EpgEventItem) -> Unit,
    onZapTv: () -> Unit,
    onRecordEvent: (EpgEventItem) -> Unit,
    onOpenFullEpg: () -> Unit,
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
            Column {
                Text(
                    text = preview.channel.caption.uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = LoewePlatinum,
                )
                Text(
                    text = strings.ui.channelEpgTapHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (preview.isLoading) {
                    LoeweBuddyLoadingBar(compact = true)
                }
                if (preview.events.isNotEmpty()) {
                    val displayedEvents = preview.events.take(preview.visibleCount.coerceAtLeast(10))
                    displayedEvents.forEach { ev ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LoeweGraphite, sharp)
                                .border(1.dp, LoeweHairline, sharp)
                                .clickable { onSelectEventDetail(ev) },
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = formatEpgTimeWindow(ev).ifBlank { if (ev.isLiveNow) "Läuft jetzt" else "Danach" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LoeweSilver,
                                    )
                                    Sl420Badge(
                                        text = if (ev.isLiveNow) "JETZT" else "DANACH",
                                        accent = if (ev.isLiveNow) LoeweIceBlue else LoeweRibbonWhite,
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = ev.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = LoewePlatinum,
                                )
                                val desc = ev.description.ifBlank { ev.shortInfo }
                                if (desc.isNotBlank() && !desc.equals(ev.title, ignoreCase = true)) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LoeweSilver,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Sl420RecordButton(
                                    text = if (ev.isLiveNow) "● Jetzt aufnehmen (DR+)" else "● Aufnahme-Timer planen",
                                    enabled = enabled,
                                    onClick = { onRecordEvent(ev) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(if (ev.isLiveNow) LoeweIceBlue else LoeweRibbonWhite.copy(alpha = 0.6f)),
                            )
                        }
                    }

                    // Nachladen (+10 Sendungen) am Ende der Liste – auch über das Pufferlimit hinaus
                    if (preview.isLoadingMore) {
                        LoeweBuddyLoadingBar(compact = true)
                    } else if (preview.hasMoreOnProvider) {
                        Sl420SecondaryButton(
                            text = strings.epgLoadMore10,
                            accentColor = LoeweIceBlue,
                            onClick = onLoadMore,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(
                            text = strings.epgNoMoreAvailable,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweMuted,
                        )
                    }
                } else if (!preview.isLoading) {
                    Text(
                        text = preview.infoNote ?: "Keine EPG-Daten verfügbar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoeweSilver,
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Sl420SecondaryButton(
                    text = strings.ui.epgTimelineButton,
                    onClick = onOpenFullEpg,
                )
                Sl420PrimaryButton(
                    text = if (preview.events.isEmpty()) "Auf TV & EPG" else "TV",
                    enabled = enabled,
                    onClick = onZapTv,
                )
            }
        },
        dismissButton = {
            Sl420SecondaryButton(
                text = strings.close,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun EditableFavoriteChannelRow(
    channel: ChannelItem,
    slotNumber: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    enabled: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDragStep: (Int) -> Unit,
    onMoveToSlot: () -> Unit,
    onRemove: () -> Unit,
) {
    val sharp = RoundedCornerShape(0.dp)
    val haptics = LocalHapticFeedback.current
    val stepPx = with(LocalDensity.current) { 46.dp.toPx() }
    var isDragging by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isDragging) LoeweElevated else LoeweAnthracite, sharp)
            .border(1.dp, if (isDragging) LoeweIceBlue else LoeweHairline, sharp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Drag-and-Drop Griff (☰) zum flüssigen Ziehen ohne Wartezeit
            Box(
                modifier = Modifier
                    .size(width = 28.dp, height = 34.dp)
                    .background(LoeweGraphite, sharp)
                    .border(1.dp, if (isDragging) LoeweIceBlue else LoeweHairline, sharp)
                    .pointerInput(enabled, channel.uuid, channel.locator) {
                        if (!enabled) return@pointerInput
                        var accY = 0f
                        detectVerticalDragGestures(
                            onDragStart = {
                                isDragging = true
                                accY = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragEnd = {
                                isDragging = false
                                accY = 0f
                            },
                            onDragCancel = {
                                isDragging = false
                                accY = 0f
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                accY += dragAmount
                                if (accY >= stepPx) {
                                    val steps = (accY / stepPx).toInt()
                                    accY -= steps * stepPx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDragStep(steps)
                                } else if (accY <= -stepPx) {
                                    val steps = (accY / stepPx).toInt()
                                    accY -= steps * stepPx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDragStep(steps)
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "☰",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isDragging) LoeweIceBlue else LoeweSilver,
                )
            }
            // Antippbare Programmplatznummer für Direktsprung auf beliebigen Zielplatz
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(34.dp)
                    .background(LoeweGraphite, sharp)
                    .border(1.dp, LoeweIceBlue.copy(alpha = 0.7f), sharp)
                    .clickable(enabled = enabled, onClick = onMoveToSlot),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = slotNumber.toString(),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = LoeweIceBlue,
                    maxLines = 1,
                )
            }
            Sl420ChannelLogoBox(
                caption = channel.caption.ifBlank { channel.locator },
                channelNumber = null,
                logoUrl = channel.thumbnailUrl,
                externalInputBadge = channel.externalInputBadge,
                modifier = Modifier.size(width = 42.dp, height = 28.dp),
            )
            Text(
                text = channel.caption.ifBlank { channel.uuid },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = LoewePlatinum,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // Hoch
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(LoeweGraphite, sharp)
                    .border(1.dp, LoeweHairline, sharp)
                    .clickable(enabled = enabled && canMoveUp) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMoveUp()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "▲",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (enabled && canMoveUp) LoewePlatinum else LoeweMuted,
                )
            }
            // Runter
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(LoeweGraphite, sharp)
                    .border(1.dp, LoeweHairline, sharp)
                    .clickable(enabled = enabled && canMoveDown) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMoveDown()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "▼",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (enabled && canMoveDown) LoewePlatinum else LoeweMuted,
                )
            }
            // Entfernen
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(LoeweGraphite, sharp)
                    .border(1.dp, LoeweRed.copy(alpha = 0.65f), sharp)
                    .clickable(enabled = enabled, onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "✕",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (enabled) LoeweRed else LoeweMuted,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (isDragging) LoeweIceBlue else LoeweIceBlue.copy(alpha = 0.55f)),
        )
    }
}

@Composable
private fun FavoriteListNameDialog(
    title: String,
    label: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    var nameInput by remember(initialName) { mutableStateOf(initialName) }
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
        shape = RoundedCornerShape(0.dp),
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text(label) },
                singleLine = true,
                shape = RoundedCornerShape(0.dp),
                colors = tfColors,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Sl420PrimaryButton(
                text = confirmLabel,
                enabled = nameInput.trim().isNotBlank(),
                onClick = { onConfirm(nameInput.trim()) },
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
private fun MoveChannelToSlotDialog(
    channelName: String,
    currentSlot: Int,
    maxSlot: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    var slotInput by remember(currentSlot) { mutableStateOf(currentSlot.toString()) }
    val parsed = slotInput.trim().toIntOrNull()
    val valid = parsed != null && parsed in 1..maxSlot && parsed != currentSlot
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
        shape = RoundedCornerShape(0.dp),
        title = { Text(strings.ui.chEditorMoveToPosTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$channelName (#$currentSlot)",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = LoewePlatinum,
                )
                OutlinedTextField(
                    value = slotInput,
                    onValueChange = { slotInput = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text(String.format(Locale.ROOT, strings.ui.chEditorMoveToPosLabelFmt, maxSlot)) },
                    singleLine = true,
                    shape = RoundedCornerShape(0.dp),
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Sl420PrimaryButton(
                text = strings.save,
                enabled = valid,
                onClick = { parsed?.let(onConfirm) },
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
private fun AddChannelsToFavoriteDialog(
    targetListName: String,
    sourceListName: String,
    sourceChannels: List<ChannelItem>,
    existingLocators: Set<String>,
    isLoading: Boolean,
    onReloadSource: () -> Unit,
    onConfirmAdd: (List<ChannelItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    var filter by remember { mutableStateOf("") }
    var selectedLocators by remember { mutableStateOf(setOf<String>()) }
    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LoeweIceBlue,
        unfocusedBorderColor = LoeweHairline,
        focusedTextColor = LoewePlatinum,
        unfocusedTextColor = LoewePlatinum,
        focusedContainerColor = LoeweGraphite,
        unfocusedContainerColor = LoeweGraphite,
    )

    val filtered = remember(sourceChannels, filter) {
        val q = filter.trim()
        val list = if (q.isBlank()) {
            sourceChannels
        } else {
            sourceChannels.filter { ch ->
                ch.caption.contains(q, ignoreCase = true) ||
                    ch.channelNumber?.toString()?.contains(q) == true
            }
        }
        list.take(120)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = sharp,
        title = {
            Column {
                Text(strings.ui.chEditorAddDialogTitle, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = listOfNotNull(
                        targetListName.takeIf { it.isNotBlank() }?.let { "→ $it" },
                        sourceListName.takeIf { it.isNotBlank() }?.let { "Quelle: $it (${sourceChannels.size})" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        placeholder = { Text(strings.ui.chEditorAddDialogSearchHint, color = LoeweMuted) },
                        singleLine = true,
                        shape = sharp,
                        colors = tfColors,
                        modifier = Modifier.weight(1f),
                    )
                    Sl420SecondaryButton(
                        text = "↻",
                        enabled = !isLoading,
                        onClick = onReloadSource,
                    )
                }

                if (isLoading) {
                    LoeweBuddyLoadingBar(compact = true)
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(
                        filtered,
                        key = { ch -> "add_${ch.locator}_${ch.uuid}" },
                    ) { ch ->
                        val canonicalKey = LoeweSoapClient.extractCanonicalChannelKey(ch.locator.ifBlank { ch.uuid })
                        val alreadyInList = ch.locator in existingLocators ||
                            (canonicalKey.isNotBlank() && canonicalKey in existingLocators)
                        val isChecked = ch.locator in selectedLocators
                        val numLabel = ch.channelNumber?.let { "$it · " }.orEmpty()
                        Sl420CheckboxRow(
                            label = "$numLabel${ch.caption}" + if (alreadyInList) " ✓" else "",
                            checked = isChecked || alreadyInList,
                            onCheckedChange = { checked ->
                                if (!alreadyInList && ch.locator.isNotBlank()) {
                                    selectedLocators = if (checked) {
                                        selectedLocators + ch.locator
                                    } else {
                                        selectedLocators - ch.locator
                                    }
                                }
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Sl420PrimaryButton(
                text = String.format(Locale.ROOT, strings.ui.chEditorAddDialogConfirmFmt, selectedLocators.size),
                enabled = selectedLocators.isNotEmpty(),
                onClick = {
                    val chosen = sourceChannels.filter { it.locator in selectedLocators }
                    onConfirmAdd(chosen)
                },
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
private fun EpgEventCard(
    event: EpgEventItem,
    enabled: Boolean,
    hideDiagnostics: Boolean = false,
    onOpenDetail: () -> Unit = {},
    onZapTv: () -> Unit,
    onRecord: () -> Unit,
) {
    val timeText = formatEpgTimeWindow(event)
    val isLiveNow = event.isLiveNow
    val isUpcoming = event.isFuture
    val sharp = RoundedCornerShape(0.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LoeweAnthracite, sharp)
            .border(1.dp, LoeweHairline, sharp)
            .clickable(onClick = onOpenDetail),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = listOfNotNull(
                        event.channelName.takeIf { it.isNotBlank() },
                        timeText.takeIf { it.isNotBlank() },
                        event.source.takeIf { it.isNotBlank() && !hideDiagnostics },
                    ).joinToString(" · ").ifBlank { "EPG" },
                    style = MaterialTheme.typography.labelMedium,
                    color = LoeweSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isLiveNow) {
                    Sl420Badge("LÄUFT JETZT", LoeweIceBlue)
                } else if (isUpcoming) {
                    Sl420Badge("VORSCHAU", LoeweRibbonWhite)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = LoewePlatinum,
            )
            val desc = event.description.ifBlank { event.shortInfo }
            if (desc.isNotBlank() && !desc.equals(event.title, ignoreCase = true)) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoeweSilver,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isLiveNow && event.locator.isNotBlank()) {
                    Sl420PrimaryButton(
                        text = "▶ Auf TV",
                        enabled = enabled,
                        onClick = onZapTv,
                        modifier = Modifier.weight(1f),
                    )
                    Sl420RecordButton(
                        text = "● Aufnehmen",
                        enabled = enabled,
                        onClick = onRecord,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Sl420RecordButton(
                        text = "● Timer planen",
                        enabled = enabled,
                        onClick = onRecord,
                        modifier = Modifier.weight(1f),
                    )
                    if (event.locator.isNotBlank()) {
                        Sl420SecondaryButton(
                            text = "Auf TV",
                            enabled = enabled,
                            onClick = onZapTv,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (isLiveNow) LoeweIceBlue else LoeweRibbonWhite.copy(alpha = 0.65f)),
        )
    }
}

/**
 * Eigener SL420-Reiter für DR+-Aufnahmen (mit erstem Video-Frame / Thumbnail) und Aufnahme-Timer.
 */
@Composable
fun DRPlusAndTimersScreen(
    uiState: LoeweRemoteUiState,
    onConsumeDrPlusSearchQuery: () -> Unit = {},
    onZapToMedia: (locator: String, label: String?) -> Unit,
    onLoadDRPlus: (startIndex: Int, forceRefresh: Boolean) -> Unit,
    onStreamDRPlus: (DRPlusItem) -> Unit,
    onOpenDrPlusDetail: (DRPlusItem) -> Unit = {},
    onDismissDrPlusDetail: () -> Unit = {},
    onLoadTimers: (startIndex: Int, forceRefresh: Boolean) -> Unit,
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
    onSendRCKey: (Int) -> Unit = {},
    onSendHdrKey: (Int) -> Unit = {},
    onRefreshStatus: () -> Unit = {},
    onOpenEmailSetup: () -> Unit = {},
    onOpenEpgTimeline: () -> Unit = {},
    onClearError: () -> Unit,
    onOpenConnection: () -> Unit,
    onOpenDiagnostics: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var activeSubTab by rememberSaveable { mutableStateOf(DRPlusSubTab.ARCHIVE) }
    var selectedFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var drSortField by rememberSaveable { mutableStateOf("default") } // default | name | date | duration
    var drSortDescending by rememberSaveable { mutableStateOf(false) }
    var showDrSortOptions by rememberSaveable { mutableStateOf(false) }
    var showProgramTimerDialog by rememberSaveable { mutableStateOf(false) }
    var selectedTimerForDelete by remember { mutableStateOf<Pair<Int, TimerItem>?>(null) }
    var pendingBatchDelete by remember { mutableStateOf<Pair<List<Int>, List<String>>?>(null) }
    var timerMultiSelectMode by rememberSaveable { mutableStateOf(false) }
    var selectedTimerIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var drMultiSelectMode by rememberSaveable { mutableStateOf(false) }
    var selectedDrIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var pendingDrSingleDelete by remember { mutableStateOf<Pair<Int, DRPlusItem>?>(null) }
    var pendingDrBatchDelete by remember { mutableStateOf<Pair<List<Int>, List<String>>?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(uiState.pendingDrPlusSearchQuery) {
        val pending = uiState.pendingDrPlusSearchQuery?.trim()
        if (!pending.isNullOrBlank()) {
            activeSubTab = DRPlusSubTab.ARCHIVE
            searchQuery = pending
            onConsumeDrPlusSearchQuery()
        }
    }
    val drVoiceSearchLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!spoken.isNullOrBlank()) {
            searchQuery = spoken
        }
    }
    val launchDrVoiceSearch: () -> Unit = {
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault())
            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "DR+ Archiv durchsuchen (Titel, Sender oder Ordner)")
        }
        runCatching { drVoiceSearchLauncher.launch(intent) }
    }
    val strings = LocalLoeweStrings.current
    val enabled = uiState.canControlTv
    val hideDiagnostics = uiState.settings.hideDiagnosticsUi
    val caps = uiState.chassisCapabilities
    val tvIsOffOrStandby = uiState.currentStatus == null ||
        (uiState.currentStatus.isStandby && !uiState.currentStatus.isPoweredOn) ||
        uiState.consecutiveTimeouts > 0
    val canRunOsdAction = enabled ||
        (uiState.settings.effectiveTvIp.isNotBlank() && uiState.effectiveDeviceInfo.macAddress.isNotBlank())

    uiState.drPlusDetail?.let { detail ->
        val itemIdx = uiState.drPlusArchive.items.indexOfFirst {
            (detail.item.uuid.isNotBlank() && it.uuid == detail.item.uuid) ||
                (it.locator.isNotBlank() && it.locator == detail.item.locator) ||
                (it.caption == detail.item.caption && it.startTime == detail.item.startTime)
        }.coerceAtLeast(0)
        DRPlusDetailDialog(
            detail = detail,
            enabled = enabled && !uiState.isResolvingStream,
            canDelete = canRunOsdAction,
            allowPhoneStreaming = caps.supportsDrPlusStreaming,
            onPlayOnTv = {
                onDismissDrPlusDetail()
                onZapToMedia(detail.item.locator, detail.item.caption)
            },
            onPlayOnPhone = {
                onDismissDrPlusDetail()
                onStreamDRPlus(detail.item)
            },
            onRequestDelete = {
                onDismissDrPlusDetail()
                pendingDrSingleDelete = itemIdx to detail.item
            },
            onDismiss = onDismissDrPlusDetail,
        )
    }

    pendingDrSingleDelete?.let { (_, rec) ->
        DrPlusDeleteConfirmDialog(
            item = rec,
            enabled = enabled,
            onOpenArchiveOnTv = { onSendRCKey(LoeweRCKeys.DR_PLUS) },
            onSendNavKey = onSendRCKey,
            onDeleteHighlighted = onDeleteHighlightedDrPlusOnTv,
            onDoneAndRefresh = {
                onCloseDrPlusArchiveOnTvAndRefresh()
                pendingDrSingleDelete = null
            },
            onDismiss = { pendingDrSingleDelete = null },
        )
    }

    pendingDrBatchDelete?.let { (indices, titles) ->
        DrPlusBatchDeleteConfirmDialog(
            titles = titles,
            count = indices.size,
            enabled = enabled,
            onOpenArchiveOnTv = { onSendRCKey(LoeweRCKeys.DR_PLUS) },
            onSendNavKey = onSendRCKey,
            onDeleteHighlighted = onDeleteHighlightedDrPlusOnTv,
            onDoneAndRefresh = {
                onCloseDrPlusArchiveOnTvAndRefresh()
                pendingDrBatchDelete = null
                drMultiSelectMode = false
                selectedDrIndices = emptySet()
            },
            onDismiss = { pendingDrBatchDelete = null },
        )
    }

    if (showProgramTimerDialog) {
        ProgramTimerDialog(
            channels = uiState.channels.items.filterNot { it.isExternalInput },
            defaultLocator = uiState.currentStatus?.locator
                ?: uiState.channels.items.firstOrNull { !it.isExternalInput }?.locator.orEmpty(),
            mobileRecordingEmail = uiState.settings.effectiveMobileRecordingEmail,
            mobileRecordingPin = uiState.settings.effectiveMobileRecordingPin,
            onOpenEmailSetup = {
                showProgramTimerDialog = false
                onOpenEmailSetup()
            },
            onDismiss = { showProgramTimerDialog = false },
            onSubmit = { req ->
                showProgramTimerDialog = false
                onProgramTimer(req)
            },
        )
    }

    selectedTimerForDelete?.let { (timerIdx, timer) ->
        TimerDeleteDialog(
            timer = timer,
            enabled = canRunOsdAction,
            tvIsOffOrStandby = tvIsOffOrStandby,
            onDeleteViaTvOsd = {
                onDeleteTimersViaTvOsd(listOf(timerIdx), listOf(timer.title))
                selectedTimerForDelete = null
            },
            onStopActiveRecordingViaTvOsd = {
                onStopActiveRecordingViaTvOsd(timerIdx, timer.title)
                selectedTimerForDelete = null
            },
            onOpenOnTv = {
                onOpenTvTimerListForDeletion(timerIdx)
                selectedTimerForDelete = null
            },
            onDismiss = { selectedTimerForDelete = null },
        )
    }

    pendingBatchDelete?.let { (indices, labels) ->
        BatchTimerDeleteConfirmDialog(
            labels = labels,
            count = indices.size,
            tvIsOffOrStandby = tvIsOffOrStandby,
            onConfirm = {
                onDeleteTimersViaTvOsd(indices, labels)
                pendingBatchDelete = null
                timerMultiSelectMode = false
                selectedTimerIndices = emptySet()
            },
            onDismiss = { pendingBatchDelete = null },
        )
    }

    val searchColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LoeweFocusWhite,
        unfocusedBorderColor = LoeweHairline,
        focusedTextColor = LoewePlatinum,
        unfocusedTextColor = LoewePlatinum,
        focusedContainerColor = LoeweGraphite,
        unfocusedContainerColor = LoeweGraphite,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LoeweObsidian),
    ) {
        // SL420 Sub-Tab Menüband: DR+ ARCHIV | TIMER (rotes Band für Timer/Aufnahmen)
        Sl420SubTabRibbon(
            items = DRPlusSubTab.entries.map { tab ->
                val lbl = if (tab == DRPlusSubTab.ARCHIVE) strings.subTabDrArchive else strings.subTabTimers
                lbl to (activeSubTab == tab)
            },
            onSelectIndex = { idx ->
                val target = DRPlusSubTab.entries[idx]
                activeSubTab = target
                if (target == DRPlusSubTab.TIMERS && enabled) {
                    onLoadTimers(0, true)
                }
            },
            recordingIndices = setOf(1),
            loadingIndices = buildSet {
                if (uiState.drPlusArchive.isLoading) add(DRPlusSubTab.ARCHIVE.ordinal)
                if (uiState.timers.isLoading) add(DRPlusSubTab.TIMERS.ordinal)
            },
        )

        if (uiState.isResolvingStream) {
            LoeweBuddyLoadingBar(compact = true)
        }

        val isMb180Tv = uiState.effectiveDeviceInfo.chassis.equals("MB180", ignoreCase = true) ||
            uiState.activeTv?.isMb180 == true
        val memoFilteredDr = remember(uiState.drPlusArchive.items, selectedFolder, searchQuery, drSortField, drSortDescending) {
            val indexedAll = uiState.drPlusArchive.items.mapIndexed { idx, rec -> idx to rec }
            val filteredUnsorted = indexedAll.filter { (_, rec) ->
                val passFolder = when (selectedFolder) {
                    null -> true
                    "" -> rec.folder.isBlank()
                    else -> rec.folder.trim().equals(selectedFolder, ignoreCase = true)
                }
                val passSearch = searchQuery.isBlank() ||
                    rec.caption.contains(searchQuery, ignoreCase = true) ||
                    rec.channelName.contains(searchQuery, ignoreCase = true) ||
                    rec.folder.contains(searchQuery, ignoreCase = true)
                passFolder && passSearch
            }
            when (drSortField) {
                "name" -> if (drSortDescending) {
                    filteredUnsorted.sortedByDescending { (_, r) -> r.caption.lowercase(Locale.ROOT) }
                } else {
                    filteredUnsorted.sortedBy { (_, r) -> r.caption.lowercase(Locale.ROOT) }
                }
                "date" -> if (drSortDescending) {
                    filteredUnsorted.sortedByDescending { (_, r) ->
                        r.startTime.trim().toLongOrNull()?.let { String.format(Locale.ROOT, "%016d", it) }
                            ?: r.startTime.trim()
                    }
                } else {
                    filteredUnsorted.sortedBy { (_, r) ->
                        r.startTime.trim().toLongOrNull()?.let { String.format(Locale.ROOT, "%016d", it) }
                            ?: r.startTime.trim().ifBlank { "9999999999999999" }
                    }
                }
                "duration" -> if (drSortDescending) {
                    filteredUnsorted.sortedByDescending { (_, r) -> r.durationSeconds ?: 0L }
                } else {
                    filteredUnsorted.sortedBy { (_, r) -> r.durationSeconds ?: Long.MAX_VALUE }
                }
                else -> if (drSortDescending) filteredUnsorted.reversed() else filteredUnsorted
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!enabled) {
                item(key = "not_paired_dr") {
                    if (isMb180Tv) {
                        Sl420Tile(
                            title = "MB180 · Kein internes DR+-Archiv",
                            subtitle = "Dieses Chassis arbeitet im DLNA-/MediaHome-Modus.",
                            highlighted = true,
                        ) {
                            Text(
                                text = "MB180-Geräte bieten kein SOAP-DR+-Archiv über Port 905. Im DLNA-Reiter kannst du lokale Medien über MediaHome abspielen oder DR+ Share Archive anderer Loewe TVs im Heimnetz nutzen.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LoeweSilver,
                            )
                        }
                    } else {
                        Sl420Tile(title = strings.pairingRequiredTitle, highlighted = true) {
                            Text(
                                text = strings.ui.drPlusPairingHint,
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
            }

            // Live-Info-Banner ausschließlich im DR+-Archiv (nicht im Timer-Reiter)
            val activeDrStatus = uiState.currentStatus
            if (activeSubTab == DRPlusSubTab.ARCHIVE && activeDrStatus?.isDrPlusPlaybackActive == true) {
                item(key = "dr_active_playback") {
                    val trackUri = activeDrStatus.drPlusTrackUri.orEmpty()
                    val matchedArchive = uiState.drPlusArchive.items.firstOrNull { rec ->
                        (trackUri.isNotBlank() && rec.uuid.isNotBlank() && trackUri.contains(rec.uuid, ignoreCase = true)) ||
                            (!activeDrStatus.locator.isNullOrBlank() &&
                                rec.locator.equals(activeDrStatus.locator, ignoreCase = true)) ||
                            (!activeDrStatus.currentEventTitle.isNullOrBlank() &&
                                rec.caption.equals(activeDrStatus.currentEventTitle, ignoreCase = true))
                    }
                    val playingTitle = activeDrStatus.currentEventTitle?.takeIf { it.isNotBlank() }
                        ?: matchedArchive?.caption?.takeIf { it.isNotBlank() }
                        ?: activeDrStatus.serviceName?.takeIf { it.isNotBlank() }
                        ?: strings.statusDrPlaybackActive
                    val durationSec = activeDrStatus.currentEventDurationSeconds ?: matchedArchive?.durationSeconds
                    val durationLabel = durationSec
                        ?.takeIf { it > 0L }
                        ?.let { sec ->
                            val h = sec / 3600L
                            val m = (sec % 3600L) / 60L
                            if (h > 0L) "${h}h ${m}m" else "${m} min"
                        }
                    val metaLine = listOfNotNull(
                        matchedArchive?.channelName?.takeIf { it.isNotBlank() }
                            ?: activeDrStatus.serviceName?.takeIf {
                                it.isNotBlank() && !it.equals(playingTitle, ignoreCase = true)
                            },
                        matchedArchive?.folder?.takeIf { it.isNotBlank() },
                        durationLabel,
                    ).joinToString(" · ")
                    val descSnippet = activeDrStatus.currentEventExtendedInfo?.takeIf { it.isNotBlank() }
                        ?: matchedArchive?.description?.takeIf { it.isNotBlank() }
                        ?: matchedArchive?.subtitle?.takeIf { it.isNotBlank() }
                    val isPlayingSpeed = activeDrStatus.hdrSpeed.trim().lowercase().let {
                        it.isBlank() || it == "play" || it == "normal"
                    }

                    Sl420Tile(
                        title = if (activeDrStatus.isTimeshiftPlayback) {
                            strings.drTimeshiftActive
                        } else {
                            strings.drNowPlayingTitle
                        },
                        subtitle = metaLine.takeIf { it.isNotBlank() },
                        highlighted = true,
                        infoHelp = strings.helpDrPlaybackTitle to strings.helpDrPlaybackBody,
                        trailing = {
                            Sl420Badge(activeDrStatus.drPlusSpeedLabel, LoeweIceBlue)
                        },
                    ) {
                        Text(
                            text = playingTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                            color = LoewePlatinum,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Sl420DrPlusProgressBar(
                            positionSeconds = activeDrStatus.drPlusPositionSeconds,
                            positionCapturedAtMs = activeDrStatus.drPlusPositionCapturedAtMs,
                            durationSeconds = durationSec,
                            isPlaying = isPlayingSpeed,
                        )
                        if (!descSnippet.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = descSnippet,
                                style = MaterialTheme.typography.bodySmall,
                                color = LoeweSilver,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            TileActionChip("◄◄", LoeweRibbonWhite, enabled, { onSendHdrKey(LoeweHdrKeys.REWIND) }, Modifier.weight(1f))
                            TileActionChip("▶", LoeweIceBlue, enabled, { onSendHdrKey(LoeweHdrKeys.PLAY) }, Modifier.weight(1f))
                            TileActionChip("❚❚", LoeweIceBlue, enabled, { onSendHdrKey(LoeweHdrKeys.PAUSE) }, Modifier.weight(1f))
                            TileActionChip("►►", LoeweRibbonWhite, enabled, { onSendHdrKey(LoeweHdrKeys.FAST_FORWARD) }, Modifier.weight(1f))
                            TileActionChip("■", LoeweRed, enabled, { onSendHdrKey(LoeweHdrKeys.STOP) }, Modifier.weight(1f))
                            TileActionChip("↻", LoeweRibbonWhite, enabled, onRefreshStatus, Modifier.weight(0.9f))
                        }
                    }
                }
            }

            when (activeSubTab) {
                DRPlusSubTab.ARCHIVE -> {
                    val allItems = uiState.drPlusArchive.items
                    val distinctFolders = allItems.map { it.folder.trim() }.filter { it.isNotBlank() }.distinct().sorted()
                    val hasRootItems = allItems.any { it.folder.isBlank() }

                    item(key = "dr_controls") {
                        val activeSortLabel = when (drSortField) {
                            "name" -> "Name"
                            "date" -> "Datum"
                            "duration" -> "Dauer"
                            else -> "TV"
                        } + if (drSortDescending) " ↓" else " ↑"

                        Sl420Tile(
                            title = "${strings.drArchiveTitle} (${allItems.size})",
                            infoHelp = strings.helpDrArchiveTitle to strings.helpDrArchiveBody,
                            trailing = {
                                if (uiState.drPlusArchive.fromCache && !hideDiagnostics) {
                                    Sl420Badge("CACHE", LoeweIceBlue, LoeweIceBlueContainer)
                                }
                            },
                        ) {
                            if (!caps.supportsDrPlusStreaming && caps.compatibilityNote != null) {
                                Text(
                                    text = caps.compatibilityNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LoeweAmber,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            if (uiState.drPlusArchive.isLoading) {
                                LoeweBuddyLoadingBar(compact = true)
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            uiState.drPlusStorageInfo?.let { hdd ->
                                Sl420DrPlusHddCapacityBar(storage = hdd, compact = true)
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            if (distinctFolders.isNotEmpty()) {
                                Sl420HorizontalScrollableRow {
                                    Sl420RibbonChip(
                                        label = "${strings.deviceEditorFilterAll} (${allItems.size})",
                                        selected = selectedFolder == null,
                                        onClick = { selectedFolder = null },
                                    )
                                    if (hasRootItems) {
                                        val rootCount = allItems.count { it.folder.isBlank() }
                                        Sl420RibbonChip(
                                            label = "${strings.ui.drRootFolderLabel} ($rootCount)",
                                            selected = selectedFolder == "",
                                            onClick = { selectedFolder = "" },
                                        )
                                    }
                                    distinctFolders.forEach { folderName ->
                                        val count = allItems.count { it.folder.trim() == folderName }
                                        Sl420RibbonChip(
                                            label = "$folderName ($count)",
                                            selected = selectedFolder == folderName,
                                            onClick = { selectedFolder = folderName },
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            // Kompakte Such-, Sprach- & Refresh-Leiste (bündig 40 dp hoch)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Sl420CompactSearchField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = strings.drArchiveFilterHint,
                                    modifier = Modifier.weight(1f),
                                )
                                Sl420VoiceMicIconButton(
                                    onClick = launchDrVoiceSearch,
                                )
                                Sl420RefreshIconButton(
                                    enabled = enabled,
                                    isLoading = uiState.drPlusArchive.isLoading,
                                    onClick = { onLoadDRPlus(0, true) },
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Kompakte Aktions-Chips in einer Zeile: Sortierung (aufklappbar) & Mehrfachauswahl
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Sl420RibbonChip(
                                    label = "↕ $activeSortLabel",
                                    selected = showDrSortOptions || drSortField != "default" || drSortDescending,
                                    onClick = { showDrSortOptions = !showDrSortOptions },
                                )
                                if (allItems.size > 1) {
                                    Sl420RibbonChip(
                                        label = if (drMultiSelectMode) {
                                            strings.drArchiveMultiSelectEnd
                                        } else {
                                            strings.drArchiveMultiSelectStart
                                        },
                                        selected = drMultiSelectMode,
                                        onClick = {
                                            drMultiSelectMode = !drMultiSelectMode
                                            if (!drMultiSelectMode) selectedDrIndices = emptySet()
                                        },
                                    )
                                }
                            }

                            // Sortier-Optionen nur bei Bedarf aufgeklappt
                            if (showDrSortOptions) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Sl420HorizontalScrollableRow {
                                    val sortOptions = listOf(
                                        "default" to "TV-Reihenfolge",
                                        "name" to "Name",
                                        "date" to "Datum",
                                        "duration" to "Dauer",
                                    )
                                    sortOptions.forEach { (key, label) ->
                                        val isSel = drSortField == key
                                        val arrow = if (isSel) (if (drSortDescending) " ↓" else " ↑") else ""
                                        Sl420RibbonChip(
                                            label = "$label$arrow",
                                            selected = isSel,
                                            onClick = {
                                                if (drSortField == key) {
                                                    drSortDescending = !drSortDescending
                                                } else {
                                                    drSortField = key
                                                    drSortDescending = (key == "date" || key == "duration")
                                                }
                                            },
                                        )
                                    }
                                }
                            }

                            // Lösch-Button nur sichtbar, wenn Einträge zur Mehrfachlöschung markiert sind
                            if (drMultiSelectMode && selectedDrIndices.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                val sortedSel = selectedDrIndices.sorted()
                                val selTitles = sortedSel.mapNotNull { idx ->
                                    allItems.getOrNull(idx)?.caption?.takeIf { it.isNotBlank() }
                                }
                                Sl420RecordButton(
                                    text = String.format(Locale.ROOT, strings.timersDeleteCountFmt, sortedSel.size),
                                    enabled = canRunOsdAction,
                                    onClick = {
                                        pendingDrBatchDelete = sortedSel to selTitles
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    val filteredDr = memoFilteredDr

                    items(
                        filteredDr.chunked(2),
                        key = { row -> row.joinToString("|") { (idx, it) -> "${idx}_${it.uuid}_${it.folder}_${it.caption}" } },
                    ) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { (origIdx, rec) ->
                                val isChecked = origIdx in selectedDrIndices
                                DRPlusGridTile(
                                    item = rec,
                                    enabled = enabled && !uiState.isResolvingStream,
                                    allowPhoneStreaming = caps.supportsDrPlusStreaming,
                                    multiSelectMode = drMultiSelectMode,
                                    selectedForDelete = isChecked,
                                    onToggleSelect = { checked ->
                                        selectedDrIndices = if (checked) {
                                            selectedDrIndices + origIdx
                                        } else {
                                            selectedDrIndices - origIdx
                                        }
                                    },
                                    onOpenDetail = {
                                        if (drMultiSelectMode) {
                                            selectedDrIndices = if (isChecked) {
                                                selectedDrIndices - origIdx
                                            } else {
                                                selectedDrIndices + origIdx
                                            }
                                        } else {
                                            onOpenDrPlusDetail(rec)
                                        }
                                    },
                                    onPlayOnTv = { onZapToMedia(rec.locator, rec.caption) },
                                    onPlayOnPhone = { onStreamDRPlus(rec) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                DRPlusSubTab.TIMERS -> {
                    // Chronologisch sortiert (früheste geplante Aufnahme zuerst, deckungsgleich mit TV-Timerliste)
                    val chronologicalTimers = uiState.timers.items.sortedBy {
                        it.startTimeEpochSeconds ?: Long.MAX_VALUE
                    }

                    if (uiState.timers.isLoading) {
                        item(key = "timers_loading") {
                            LoeweBuddyLoadingBar(compact = true)
                        }
                    }

                    if (chronologicalTimers.isEmpty() && !uiState.timers.isLoading) {
                        item(key = "timers_empty") {
                            Sl420Tile(
                                title = strings.timersEmptyTitle,
                                subtitle = strings.timersEmptySubtitle,
                            ) {}
                        }
                    }

                    // 1. Geplante Timer chronologisch zuerst in der Liste
                    items(
                        chronologicalTimers.mapIndexed { idx, t -> idx to t },
                        key = { (idx, t) -> "${idx}_${t.uuid}_${t.title}_${t.startTimeRaw}" },
                    ) { (timerIdx, timer) ->
                        val isSelectedForBatch = !timer.isRecordingNow && timerIdx in selectedTimerIndices
                        Sl420Tile(
                            modifier = Modifier.clickable {
                                if (timerMultiSelectMode && !timer.isRecordingNow) {
                                    selectedTimerIndices = if (isSelectedForBatch) {
                                        selectedTimerIndices - timerIdx
                                    } else {
                                        selectedTimerIndices + timerIdx
                                    }
                                } else {
                                    selectedTimerForDelete = timerIdx to timer
                                }
                            },
                            isRecording = timer.isRecordingNow || timer.hasConflict || isSelectedForBatch,
                            highlighted = !timer.isRecordingNow && !timer.hasConflict && !isSelectedForBatch,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (timerMultiSelectMode && !timer.isRecordingNow) {
                                    Sl420Checkbox(
                                        checked = isSelectedForBatch,
                                        onCheckedChange = { checked ->
                                            selectedTimerIndices = if (checked) {
                                                selectedTimerIndices + timerIdx
                                            } else {
                                                selectedTimerIndices - timerIdx
                                            }
                                        },
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = timer.title.ifBlank { "DR+ Aufnahme" },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                    color = LoewePlatinum,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                when {
                                    timer.isRecordingNow -> Sl420Badge("● NIMMT AUF", LoeweRed)
                                    timer.hasConflict -> Sl420Badge("KONFLIKT", LoeweRed)
                                    timer.isSeriesEpisode -> Sl420Badge("SERIE", LoeweIceBlue)
                                    timer.recordingType.isNotBlank() -> Sl420Badge(timer.recordingType, LoeweIceBlue)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            val channelLabel = listOfNotNull(
                                timer.channelName.takeIf { it.isNotBlank() },
                                timer.channelNumber.takeIf { it.isNotBlank() }?.let { "Programm $it" },
                            ).joinToString(" · ")
                            val timeWindow = formatTimerWindow(timer.startTimeEpochSeconds, timer.endTimeEpochSeconds, timer.startTimeRaw, timer.endTimeRaw)
                            if (channelLabel.isNotBlank()) {
                                Text(
                                    text = channelLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LoewePlatinum,
                                )
                            }
                            if (timeWindow.isNotBlank()) {
                                Text(
                                    text = timeWindow,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LoeweSilver,
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (timer.uuid.isNotBlank()) {
                                    Sl420Badge(
                                        text = "${strings.timerIdLabel}: ${timer.uuid}",
                                        accent = LoeweRibbonWhite,
                                    )
                                }
                                Text(
                                    text = if (timer.isRecordingNow) {
                                        strings.timersTapHintStopRecording
                                    } else {
                                        strings.timersTapHint
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (timer.isRecordingNow) LoeweRed else LoeweMuted,
                                )
                            }
                        }
                    }

                    // 2. Fußbereich ganz am Ende: Mehrfach-Auswahl, Diagnose-Status (optional), „Zum EPG“ & „+ Neuer Timer“
                    val deletableScheduledCount = chronologicalTimers.count { !it.isRecordingNow }
                    item(key = "timer_footer_actions") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (deletableScheduledCount > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Sl420SecondaryButton(
                                        text = if (timerMultiSelectMode) {
                                            strings.timersMultiSelectEnd
                                        } else {
                                            strings.timersMultiSelectStart
                                        },
                                        accentColor = if (timerMultiSelectMode) LoeweIceBlue else LoeweRibbonWhite,
                                        onClick = {
                                            timerMultiSelectMode = !timerMultiSelectMode
                                            if (!timerMultiSelectMode) selectedTimerIndices = emptySet()
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (timerMultiSelectMode && selectedTimerIndices.isNotEmpty()) {
                                        val sortedSel = selectedTimerIndices.sorted()
                                        val selLabels = sortedSel.mapNotNull { idx ->
                                            chronologicalTimers.getOrNull(idx)?.title
                                        }
                                        Sl420RecordButton(
                                            text = String.format(Locale.ROOT, strings.timersDeleteCountFmt, sortedSel.size),
                                            enabled = enabled || uiState.effectiveDeviceInfo.macAddress.isNotBlank(),
                                            onClick = {
                                                pendingBatchDelete = sortedSel to selLabels
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }

                            if (!hideDiagnostics) {
                                uiState.lastProgramTimerResult?.let { res ->
                                    val band = when {
                                        res.hasConflict || !res.acknowledged -> LoeweRed
                                        else -> LoeweIceBlue
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(LoeweGraphite, RoundedCornerShape(0.dp))
                                            .border(1.dp, LoeweHairline, RoundedCornerShape(0.dp)),
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(
                                                text = when {
                                                    res.hasConflict -> "PROGRAMTIMER · KONFLIKT ERKANNT"
                                                    !res.acknowledged -> "PROGRAMTIMER · VOM TV NICHT BESTÄTIGT"
                                                    else -> "PROGRAMTIMER BESTÄTIGT (RESULT=${res.status.ifBlank { "0" }})"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = LoewePlatinum,
                                            )
                                            if (!res.conflictMessage.isNullOrBlank()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = res.conflictMessage,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = LoeweSilver,
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .background(band),
                                        )
                                    }
                                }
                            }

                            // Sprung direkt zur EPG-Zeitleiste (über dem „+ Neuer Timer“-Button)
                            Sl420PrimaryButton(
                                text = strings.timersOpenEpgButton,
                                onClick = onOpenEpgTimeline,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Sl420RecordButton(
                                    text = strings.timersNewButton,
                                    enabled = true,
                                    onClick = { showProgramTimerDialog = true },
                                    modifier = Modifier.weight(1f),
                                )
                                Sl420InfoIconButton(
                                    helpTitle = strings.helpTimerSafetyTitle,
                                    helpBody = strings.helpTimerSafetyBody,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelGridTile(
    channel: ChannelItem,
    liveEvent: EpgEventItem? = null,
    enabled: Boolean,
    isPipActive: Boolean = false,
    pipEnabled: Boolean = enabled,
    onZapTv: () -> Unit,
    onZapPip: () -> Unit = {},
    onStreamPhone: () -> Unit,
    onOpenEpg: () -> Unit,
    onOpenLiveEventDetail: (EpgEventItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isExternal = channel.isExternalInput
    val sharp = RoundedCornerShape(0.dp)
    Column(
        modifier = modifier
            .background(LoeweAnthracite, sharp)
            .border(1.dp, LoeweHairline, sharp),
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Sl420ChannelLogoBox(
                caption = channel.caption.ifBlank { channel.locator },
                channelNumber = channel.channelNumber,
                logoUrl = channel.thumbnailUrl,
                externalInputBadge = channel.externalInputBadge,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = channel.caption.ifBlank { channel.locator },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = LoewePlatinum,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isExternal) {
                Text(
                    text = "Externer Eingang (${channel.externalInputBadge})",
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else if (liveEvent != null) {
                Text(
                    text = "▶ ${liveEvent.title}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenLiveEventDetail(liveEvent) }
                        .padding(top = 2.dp),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (isExternal) {
                val tileStrings = LocalLoeweStrings.current
                TileActionChip(
                    label = tileStrings.ui.channelsSelectOnTv,
                    bandColor = LoeweAmber,
                    enabled = enabled,
                    onClick = onZapTv,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    TileActionChip(
                        label = "TV",
                        bandColor = LoeweRibbonWhite,
                        enabled = enabled,
                        onClick = onZapTv,
                        modifier = Modifier.weight(1f),
                    )
                    TileActionChip(
                        label = "▶ HANDY",
                        bandColor = LoeweIceBlue,
                        enabled = enabled,
                        onClick = onStreamPhone,
                        modifier = Modifier.weight(1.25f),
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    TileActionChip(
                        label = "EPG · INFO",
                        bandColor = LoeweRibbonWhite.copy(alpha = 0.72f),
                        enabled = enabled,
                        onClick = onOpenEpg,
                        modifier = Modifier.weight(1.35f),
                    )
                    TileActionChip(
                        label = if (isPipActive) "PIP ●" else "PIP",
                        bandColor = if (isPipActive) LoeweAmber else LoeweAmber.copy(alpha = 0.75f),
                        enabled = pipEnabled,
                        highlighted = isPipActive,
                        onClick = onZapPip,
                        modifier = Modifier.weight(0.68f),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (isExternal) LoeweAmber else LoeweRibbonWhite.copy(alpha = 0.35f)),
        )
    }
}

@Composable
private fun DRPlusGridTile(
    item: DRPlusItem,
    enabled: Boolean,
    allowPhoneStreaming: Boolean = true,
    multiSelectMode: Boolean = false,
    selectedForDelete: Boolean = false,
    onToggleSelect: (Boolean) -> Unit = {},
    onOpenDetail: () -> Unit = {},
    onPlayOnTv: () -> Unit,
    onPlayOnPhone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sharp = RoundedCornerShape(0.dp)
    Column(
        modifier = modifier
            .background(LoeweAnthracite, sharp)
            .border(1.dp, if (selectedForDelete) LoeweRed else LoeweHairline, sharp),
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDetail),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Sl420DRPlusPreviewBox(
                        caption = item.caption.ifBlank { "Aufnahme" },
                        channelName = item.channelName,
                        durationSeconds = item.durationSeconds,
                        previewUrl = item.thumbnailUrl,
                        streamUrlForFrame = item.streamingUrl,
                    )
                    if (multiSelectMode) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                                .background(LoeweObsidian.copy(alpha = 0.85f), sharp),
                        ) {
                            Sl420Checkbox(
                                checked = selectedForDelete,
                                onCheckedChange = onToggleSelect,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (item.folder.isNotBlank()) {
                    Text(
                        text = "/ ${item.folder}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweIceBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                Text(
                    text = item.caption.ifBlank { "Aufnahme" },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = LoewePlatinum,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(36.dp),
                )
                if (item.startTime.isNotBlank()) {
                    Text(
                        text = item.startTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!multiSelectMode) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (item.locator.isNotBlank()) {
                        TileActionChip(
                            label = "TV",
                            bandColor = LoeweRibbonWhite,
                            enabled = enabled,
                            onClick = onPlayOnTv,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (allowPhoneStreaming) {
                        TileActionChip(
                            label = "▶ HANDY",
                            bandColor = LoeweIceBlue,
                            enabled = enabled,
                            onClick = onPlayOnPhone,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (selectedForDelete) 3.dp else 2.dp)
                .background(if (selectedForDelete) LoeweRed else LoeweRibbonWhite.copy(alpha = 0.35f)),
        )
    }
}

/**
 * SL420 Detailpopup beim Antippen eines DR+-Aufnahmeframes:
 * Zeigt Vorschau, Sender, Aufnahmedatum, Dauer, vollständige EPG-/Sendungsinformationen
 * sowie alle drei Aktionen (TV-Wiedergabe, Handy-Wiedergabe & Löschen mit Rückfrage).
 */
@Composable
private fun DRPlusDetailDialog(
    detail: DrPlusDetailState,
    enabled: Boolean,
    canDelete: Boolean = enabled,
    allowPhoneStreaming: Boolean,
    onPlayOnTv: () -> Unit,
    onPlayOnPhone: () -> Unit,
    onRequestDelete: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    val item = detail.item
    val channelLabel = detail.resolvedChannelName.ifBlank { item.channelName }
    val durationMin = (detail.resolvedDurationSeconds ?: item.durationSeconds)?.takeIf { it > 0L }?.let { sec ->
        val mins = (sec / 60L).coerceAtLeast(1L)
        if (mins >= 60L) "${mins / 60} h ${mins % 60} min" else "$mins min"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = sharp,
        title = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = item.caption.ifBlank { "DR+ Aufnahme" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = LoewePlatinum,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (channelLabel.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Sl420Badge(text = channelLabel, accent = LoeweIceBlue)
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = strings.drDetailTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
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
                Sl420DRPlusPreviewBox(
                    caption = item.caption.ifBlank { "Aufnahme" },
                    channelName = channelLabel,
                    durationSeconds = detail.resolvedDurationSeconds ?: item.durationSeconds,
                    previewUrl = item.thumbnailUrl,
                    streamUrlForFrame = item.streamingUrl,
                )

                if (detail.isLoadingDetails) {
                    LoeweBuddyLoadingBar(compact = true)
                }

                // Metadaten-Leiste (Datum, Dauer, Ordner)
                val metaParts = listOfNotNull(
                    item.startTime.takeIf { it.isNotBlank() }?.let { "${strings.drDetailRecordedLabel}: $it" },
                    durationMin?.let { "${strings.drDetailDurationLabel}: $it" },
                    item.folder.takeIf { it.isNotBlank() }?.let { "${strings.drDetailFolderLabel}: $it" },
                )
                if (metaParts.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LoeweGraphite, sharp)
                            .border(1.dp, LoeweHairline, sharp)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        metaParts.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall,
                                color = LoewePlatinum,
                            )
                        }
                    }
                }

                // EPG-/Sendungsinformationen
                val shortInfo = detail.resolvedShortInfo.takeIf {
                    it.isNotBlank() && !it.equals(item.caption, ignoreCase = true)
                }
                if (shortInfo != null) {
                    Text(
                        text = shortInfo,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = LoewePlatinum,
                    )
                }

                val description = detail.resolvedDescription.takeIf { it.isNotBlank() }
                if (description != null) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoeweSilver,
                    )
                } else if (!detail.isLoadingDetails) {
                    Text(
                        text = strings.drDetailNoDescription,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoeweMuted,
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Alle 3 Aktionen direkt im Popup: TV-Wiedergabe, Handy-Wiedergabe & Löschen (mit Rückfrage)
                if (item.locator.isNotBlank()) {
                    Sl420PrimaryButton(
                        text = strings.drDetailPlayOnTv,
                        enabled = enabled,
                        onClick = onPlayOnTv,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (allowPhoneStreaming) {
                    Sl420SecondaryButton(
                        text = strings.drDetailPlayOnPhone,
                        accentColor = LoeweIceBlue,
                        enabled = enabled,
                        onClick = onPlayOnPhone,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Sl420RecordButton(
                    text = strings.drDetailDeleteButton,
                    enabled = canDelete,
                    onClick = onRequestDelete,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Sl420SecondaryButton(
                text = strings.close,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun TileActionChip(
    label: String,
    bandColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val sharp = RoundedCornerShape(0.dp)
    val bandHeight = if (highlighted || bandColor == LoeweIceBlue || bandColor == LoeweRed || bandColor == LoeweAmber) 3.dp else 2.dp
    val bgColor = when {
        !enabled -> LoeweAnthracite
        highlighted -> LoeweAmberContainer
        else -> LoeweGraphite
    }
    val borderColor = when {
        !enabled -> LoeweGraphite
        highlighted -> LoeweAmber
        else -> LoeweHairline
    }
    Column(
        modifier = modifier
            .background(bgColor, sharp)
            .border(1.dp, borderColor, sharp)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp, horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                ),
                color = when {
                    !enabled -> LoeweMuted
                    highlighted -> LoeweFocusWhite
                    else -> LoewePlatinum
                },
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(bandHeight)
                .background(if (enabled) bandColor else LoeweGraphite),
        )
    }
}

private val TIMER_TIME_FMT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN)
private val TIMER_DATE_TIME_FMT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EE dd.MM. · HH:mm", Locale.GERMAN)
private val DAY_CHIP_FMT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EE dd.MM.", Locale.GERMAN)

private fun formatTimerWindow(
    startEpoch: Long?,
    endEpoch: Long?,
    startRaw: String,
    endRaw: String,
): String {
    val zone = ZoneId.systemDefault()
    if (startEpoch != null && endEpoch != null && endEpoch > startEpoch) {
        val startDt = Instant.ofEpochSecond(startEpoch).atZone(zone)
        val endDt = Instant.ofEpochSecond(endEpoch).atZone(zone)
        val durMin = ((endEpoch - startEpoch) / 60L).coerceAtLeast(1L)
        return "${startDt.format(TIMER_DATE_TIME_FMT)} – ${endDt.format(TIMER_TIME_FMT)} ($durMin Min.)"
    }
    return listOf(startRaw, endRaw).filter { it.isNotBlank() }.joinToString(" – ")
}

@Composable
private fun ProgramTimerDialog(
    channels: List<ChannelItem>,
    defaultLocator: String,
    mobileRecordingEmail: String,
    mobileRecordingPin: String,
    onOpenEmailSetup: () -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (ProgramTimerRequest) -> Unit,
) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val nowDt = ZonedDateTime.now(zone)
    // Auf nächste 5-Minuten-Marke (+5 Min Puffer) aufrunden
    val roundedMinute = (((nowDt.minute + 5) / 5) * 5)
    val initialDt = nowDt.withSecond(0).withNano(0)
        .plusMinutes((roundedMinute - nowDt.minute).toLong())

    val defaultChannel = channels.firstOrNull { ch ->
        defaultLocator.isNotBlank() && ch.locator.equals(defaultLocator, ignoreCase = true)
    } ?: channels.firstOrNull()

    var selectedLocator by rememberSaveable {
        mutableStateOf(defaultChannel?.locator ?: defaultLocator)
    }
    var selectedChannelName by rememberSaveable {
        mutableStateOf(defaultChannel?.caption ?: "")
    }
    var dayOffset by rememberSaveable { mutableStateOf(0) }
    var startHour by rememberSaveable { mutableStateOf(initialDt.hour) }
    var startMinute by rememberSaveable { mutableStateOf(initialDt.minute) }
    var durationMinutes by rememberSaveable { mutableStateOf(60) }
    var repeatDays by rememberSaveable { mutableStateOf(0) } // 0=Einmalig, 0x3E=Mo-Fr, 0x7F=Täglich

    val targetDate = LocalDate.now(zone).plusDays(dayOffset.toLong())
    val startZdt = ZonedDateTime.of(targetDate, LocalTime.of(startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59)), zone)
    val endZdt = startZdt.plusMinutes(durationMinutes.toLong())

    fun shiftStartMinutes(delta: Int) {
        val shifted = startZdt.plusMinutes(delta.toLong())
        val today = LocalDate.now(zone)
        val newOffset = (shifted.toLocalDate().toEpochDay() - today.toEpochDay()).toInt().coerceIn(0, 6)
        dayOffset = newOffset
        startHour = shifted.hour
        startMinute = shifted.minute
    }

    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = sharp,
        title = {
            Text(
                text = strings.ui.programTimerTitle,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 1. Sender wählen
                Text(
                    text = strings.ui.programTimerChannelSection,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
                if (channels.isNotEmpty()) {
                    Sl420HorizontalScrollableRow {
                        channels.take(30).forEach { ch ->
                            val selected = ch.locator == selectedLocator
                            Sl420RibbonChip(
                                label = ch.caption.ifBlank { "#${ch.channelNumber ?: ""}" },
                                selected = selected,
                                onClick = {
                                    selectedLocator = ch.locator
                                    selectedChannelName = ch.caption
                                },
                            )
                        }
                    }
                } else {
                    Text(
                        text = strings.ui.programTimerNoChannels,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoeweAmber,
                    )
                }

                // 2. Tag wählen
                Text(
                    text = strings.ui.programTimerDateSection,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
                Sl420HorizontalScrollableRow {
                    val today = LocalDate.now(zone)
                    (0..4).forEach { offset ->
                        val label = when (offset) {
                            0 -> strings.ui.programTimerToday
                            1 -> strings.ui.programTimerTomorrow
                            else -> today.plusDays(offset.toLong()).format(DAY_CHIP_FMT)
                        }
                        Sl420RibbonChip(
                            label = label,
                            selected = dayOffset == offset,
                            onClick = { dayOffset = offset },
                        )
                    }
                }

                // 3. Startzeit mit Komfort-Steppern
                Text(
                    text = strings.ui.programTimerStartSection,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, sharp)
                        .border(1.dp, LoeweHairline, sharp)
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "${startZdt.format(TIMER_DATE_TIME_FMT)} – ${endZdt.format(TIMER_TIME_FMT)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = LoewePlatinum,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TileActionChip("−15m", LoeweRibbonWhite, true, { shiftStartMinutes(-15) }, Modifier.weight(1f))
                        TileActionChip("−5m", LoeweRibbonWhite, true, { shiftStartMinutes(-5) }, Modifier.weight(1f))
                        TileActionChip("+5m", LoeweRibbonWhite, true, { shiftStartMinutes(5) }, Modifier.weight(1f))
                        TileActionChip("+15m", LoeweIceBlue, true, { shiftStartMinutes(15) }, Modifier.weight(1f))
                    }
                }

                // 4. Dauer-Schnellwahl
                Text(
                    text = strings.ui.programTimerDurationSection,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
                Sl420HorizontalScrollableRow {
                    listOf(15, 30, 60, 90, 120, 180).forEach { mins ->
                        Sl420RibbonChip(
                            label = "$mins min",
                            selected = durationMinutes == mins,
                            onClick = { durationMinutes = mins },
                        )
                    }
                }

                // 5. Wiederholung (SL420-kompatible Modi: 0, 0x3E, 0x7F)
                Text(
                    text = strings.ui.programTimerRepeatSection,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
                Sl420HorizontalScrollableRow {
                    Sl420RibbonChip(strings.ui.programTimerRepeatOnce, repeatDays == 0, { repeatDays = 0 })
                    Sl420RibbonChip(strings.ui.programTimerRepeatWeekdays, repeatDays == 0x3E, { repeatDays = 0x3E })
                    Sl420RibbonChip(strings.ui.programTimerRepeatDaily, repeatDays == 0x7F, { repeatDays = 0x7F })
                }

                // 6. E-Mail-Timer (Mobile Recording – auch außerhalb des Heimnetzes!)
                Sl420SecondaryButton(
                    text = if (mobileRecordingEmail.isNotBlank()) {
                        strings.ui.programTimerSendEmail
                    } else {
                        strings.ui.programTimerSetupEmail
                    },
                    onClick = {
                        if (mobileRecordingEmail.isBlank()) {
                            onOpenEmailSetup()
                        } else {
                            MobileRecordingEmailHelper.launchEmailComposer(
                                context = context,
                                recipientEmail = mobileRecordingEmail,
                                pin = mobileRecordingPin,
                                title = selectedChannelName.ifBlank { "DR+" },
                                channelName = selectedChannelName.ifBlank { "TV" },
                                startEpochSeconds = startZdt.toEpochSecond(),
                                endEpochSeconds = endZdt.toEpochSecond(),
                            )
                            onDismiss()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Sl420RecordButton(
                text = strings.ui.programTimerSubmit,
                enabled = selectedLocator.isNotBlank(),
                onClick = {
                    val startEpoch = startZdt.toEpochSecond()
                    val endEpoch = endZdt.toEpochSecond()
                    onSubmit(
                        ProgramTimerRequest(
                            locator = selectedLocator.trim(),
                            title = selectedChannelName.ifBlank { "DR+" },
                            startTimeEpochSeconds = startEpoch,
                            endTimeEpochSeconds = endEpoch,
                            recordingType = "default",
                            repeatDays = repeatDays,
                        ),
                    )
                },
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

/**
 * Aufgeräumter Dialog beim Antippen eines geplanten Timers:
 * Bietet bei eingeschaltetem TV das direkte Löschen über das TV-Menü
 * (`DR+ lang` → Eintrag ansteuern → `Stopp` → `OK` → Liste aktualisieren)
 * sowie optional das reine Öffnen in der TV-Timerliste.
 */
@Composable
private fun TimerDeleteDialog(
    timer: TimerItem,
    enabled: Boolean,
    tvIsOffOrStandby: Boolean,
    onDeleteViaTvOsd: () -> Unit,
    onStopActiveRecordingViaTvOsd: () -> Unit,
    onOpenOnTv: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    val isActiveRecording = timer.isRecordingNow
    val timeWindow = formatTimerWindow(
        timer.startTimeEpochSeconds,
        timer.endTimeEpochSeconds,
        timer.startTimeRaw,
        timer.endTimeRaw,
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isActiveRecording) strings.timerStopRecordingTitle else strings.timerDeleteTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isActiveRecording) LoeweRed else LoewePlatinum,
                    modifier = Modifier.weight(1f),
                )
                Sl420InfoIconButton(
                    helpTitle = if (isActiveRecording) {
                        strings.helpTimerStopRecordingTitle
                    } else {
                        strings.helpTimerDeleteSingleTitle
                    },
                    helpBody = if (isActiveRecording) {
                        strings.helpTimerStopRecordingBody
                    } else {
                        strings.helpTimerSafetyBody
                    },
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = timer.title.ifBlank { "DR+" },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = LoewePlatinum,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, sharp)
                        .border(1.dp, if (isActiveRecording) LoeweRed else LoeweHairline, sharp)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Sl420KeyValueRow(
                        label = strings.timerIdLabel,
                        value = timer.uuid.ifBlank { "—" },
                    )
                    if (timer.channelName.isNotBlank()) {
                        Sl420KeyValueRow(
                            label = strings.statusPopupChannel,
                            value = timer.channelName,
                        )
                    }
                    if (timeWindow.isNotBlank()) {
                        Sl420KeyValueRow(
                            label = strings.timerDeletePeriodLabel,
                            value = timeWindow,
                        )
                    }
                }

                if (isActiveRecording) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LoeweRedContainer, sharp)
                            .border(1.dp, LoeweRed, sharp)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = strings.timerStopRecordingExplain,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweFocusWhite,
                        )
                    }
                }

                // Deutlicher Warnhinweis bzgl. paralleler Fernbedienungs- / App-Nutzung
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, sharp)
                        .border(1.dp, LoeweAmber.copy(alpha = 0.7f), sharp)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = strings.timerDeleteWarningInline,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweAmber,
                    )
                }

                if (tvIsOffOrStandby) {
                    Text(
                        text = strings.timerDeleteWolNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweIceBlue,
                    )
                }

                Sl420RecordButton(
                    text = when {
                        isActiveRecording && tvIsOffOrStandby -> strings.timerStopRecordingButtonWol
                        isActiveRecording -> strings.timerStopRecordingButtonDirect
                        tvIsOffOrStandby -> strings.timerDeleteButtonWol
                        else -> strings.timerDeleteButtonDirect
                    },
                    enabled = enabled,
                    onClick = if (isActiveRecording) onStopActiveRecordingViaTvOsd else onDeleteViaTvOsd,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!tvIsOffOrStandby) {
                    Sl420SecondaryButton(
                        text = strings.timerOpenOnTvOnlyButton,
                        accentColor = LoeweRibbonWhite,
                        enabled = enabled,
                        onClick = onOpenOnTv,
                        modifier = Modifier.fillMaxWidth(),
                    )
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

@Composable
private fun BatchTimerDeleteConfirmDialog(
    labels: List<String>,
    count: Int,
    tvIsOffOrStandby: Boolean,
    onConfirm: () -> Unit,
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
                    text = String.format(Locale.ROOT, strings.timerDeleteBatchTitleFmt, count),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Sl420InfoIconButton(
                    helpTitle = strings.helpTimerDeleteBatchTitle,
                    helpBody = strings.helpTimerSafetyBody,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = labels.joinToString("\n") { "• $it" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoewePlatinum,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, sharp)
                        .border(1.dp, LoeweAmber.copy(alpha = 0.7f), sharp)
                        .padding(8.dp),
                ) {
                    Text(
                        text = strings.timerDeleteBatchWarningInline,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweAmber,
                    )
                }
                if (tvIsOffOrStandby) {
                    Text(
                        text = strings.timerDeleteBatchWolNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweIceBlue,
                    )
                }
            }
        },
        confirmButton = {
            Sl420RecordButton(
                text = String.format(Locale.ROOT, strings.timerDeleteBatchConfirmFmt, count),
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
private fun DrPlusTvDeleteControlPad(
    enabled: Boolean,
    onOpenArchiveOnTv: () -> Unit,
    onSendNavKey: (Int) -> Unit,
    onDeleteHighlighted: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LoeweGraphite, sharp)
            .border(1.dp, LoeweHairline, sharp)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = strings.ui.drDeleteApiNote,
            style = MaterialTheme.typography.labelSmall,
            color = LoeweAmber,
        )
        Sl420PrimaryButton(
            text = strings.ui.drDeleteOpenArchiveOnTv,
            enabled = enabled,
            onClick = onOpenArchiveOnTv,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = strings.ui.drDeleteNavigateHint,
            style = MaterialTheme.typography.labelSmall,
            color = LoeweSilver,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            TileActionChip("◄", LoeweRibbonWhite, enabled, { onSendNavKey(LoeweRCKeys.LEFT) }, Modifier.weight(1f))
            TileActionChip("▲", LoeweRibbonWhite, enabled, { onSendNavKey(LoeweRCKeys.UP) }, Modifier.weight(1f))
            TileActionChip("▼", LoeweRibbonWhite, enabled, { onSendNavKey(LoeweRCKeys.DOWN) }, Modifier.weight(1f))
            TileActionChip("►", LoeweRibbonWhite, enabled, { onSendNavKey(LoeweRCKeys.RIGHT) }, Modifier.weight(1f))
            TileActionChip("OK", LoeweIceBlue, enabled, { onSendNavKey(LoeweRCKeys.OK) }, Modifier.weight(1f))
        }
        Sl420RecordButton(
            text = strings.ui.drDeleteHighlightedButton,
            enabled = enabled,
            onClick = onDeleteHighlighted,
            modifier = Modifier.fillMaxWidth(),
        )
        Sl420SecondaryButton(
            text = strings.ui.drDeleteMenuOption,
            accentColor = LoeweRibbonWhite,
            enabled = enabled,
            onClick = { onSendNavKey(LoeweRCKeys.MENU) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DrPlusDeleteConfirmDialog(
    item: DRPlusItem,
    enabled: Boolean,
    onOpenArchiveOnTv: () -> Unit,
    onSendNavKey: (Int) -> Unit,
    onDeleteHighlighted: () -> Unit,
    onDoneAndRefresh: () -> Unit,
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
                    text = strings.drDeleteSingleTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = LoeweRed,
                    modifier = Modifier.weight(1f),
                )
                Sl420InfoIconButton(
                    helpTitle = strings.helpDrDeleteTitle,
                    helpBody = strings.helpDrDeleteBody,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = strings.drDeleteSingleQuestion,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoewePlatinum,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, sharp)
                        .border(1.dp, LoeweHairline, sharp)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = item.caption.ifBlank { "DR+" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = LoewePlatinum,
                    )
                    if (item.channelName.isNotBlank()) {
                        Sl420KeyValueRow(label = strings.statusPopupChannel, value = item.channelName)
                    }
                    if (item.startTime.isNotBlank()) {
                        Sl420KeyValueRow(label = strings.drDetailRecordedLabel, value = item.startTime)
                    }
                }
                DrPlusTvDeleteControlPad(
                    enabled = enabled,
                    onOpenArchiveOnTv = onOpenArchiveOnTv,
                    onSendNavKey = onSendNavKey,
                    onDeleteHighlighted = onDeleteHighlighted,
                )
            }
        },
        confirmButton = {
            Sl420PrimaryButton(
                text = strings.ui.drDeleteDoneAndRefresh,
                enabled = enabled,
                onClick = onDoneAndRefresh,
            )
        },
        dismissButton = {
            Sl420SecondaryButton(
                text = strings.close,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun DrPlusBatchDeleteConfirmDialog(
    titles: List<String>,
    count: Int,
    enabled: Boolean,
    onOpenArchiveOnTv: () -> Unit,
    onSendNavKey: (Int) -> Unit,
    onDeleteHighlighted: () -> Unit,
    onDoneAndRefresh: () -> Unit,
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
                    text = String.format(Locale.ROOT, strings.drDeleteBatchTitleFmt, count),
                    style = MaterialTheme.typography.titleMedium,
                    color = LoeweRed,
                    modifier = Modifier.weight(1f),
                )
                Sl420InfoIconButton(
                    helpTitle = strings.helpDrDeleteTitle,
                    helpBody = strings.helpDrDeleteBody,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = String.format(Locale.ROOT, strings.drDeleteBatchQuestionFmt, count),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoewePlatinum,
                )
                Text(
                    text = titles.joinToString("\n") { "• $it" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoeweSilver,
                )
                DrPlusTvDeleteControlPad(
                    enabled = enabled,
                    onOpenArchiveOnTv = onOpenArchiveOnTv,
                    onSendNavKey = onSendNavKey,
                    onDeleteHighlighted = onDeleteHighlighted,
                )
            }
        },
        confirmButton = {
            Sl420PrimaryButton(
                text = strings.ui.drDeleteDoneAndRefresh,
                enabled = enabled,
                onClick = onDoneAndRefresh,
            )
        },
        dismissButton = {
            Sl420SecondaryButton(
                text = strings.close,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun ChannelListBackupDialog(
    backups: List<de.loewe.remote.data.persistence.ChannelListBackupSnapshot>,
    currentListName: String,
    currentChannelCount: Int,
    canWriteToTv: Boolean,
    otherPairedTvs: List<de.loewe.remote.data.persistence.LoeweTvProfile> = emptyList(),
    onBackupCurrent: () -> Unit,
    onRestoreToTv: (backupId: String, targetName: String?) -> Unit,
    onMirrorToTv: (backupId: String, targetTvId: String) -> Unit = { _, _ -> },
    onDeleteBackup: (backupId: String) -> Unit,
    onImportJson: (String) -> Unit,
    onImportBytes: (ByteArray) -> Unit = { raw -> onImportJson(raw.toString(Charsets.UTF_8)) },
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val sharp = RoundedCornerShape(0.dp)
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm") }

    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()?.let { bytes ->
                if (bytes.isNotEmpty()) onImportBytes(bytes)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = sharp,
        title = {
            Text(
                text = "SENDERTABELLEN SICHERN & SPIEGELN",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Sichere die aktuelle Sendertabelle lokal als JSON oder ZIP, schreibe sie auf diesen TV zurück oder spiegle sie intelligent auf einen anderen Loewe TV im Heimnetz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LoeweSilver,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sl420PrimaryButton(
                        text = "Jetzt sichern ($currentChannelCount)",
                        enabled = currentChannelCount > 0,
                        onClick = onBackupCurrent,
                        modifier = Modifier.weight(1f),
                    )
                    Sl420SecondaryButton(
                        text = "JSON / ZIP importieren",
                        onClick = {
                            importLauncher.launch(
                                arrayOf("application/zip", "application/json", "text/plain", "*/*"),
                            )
                        },
                        modifier = Modifier.weight(0.95f),
                    )
                }
                Text(
                    text = "Aktive Liste: $currentListName ($currentChannelCount Sender)",
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweIceBlue,
                )
                HorizontalDivider(color = LoeweHairline)
                if (backups.isEmpty()) {
                    Text(
                        text = "Noch keine lokalen Sendertabellen-Sicherungen vorhanden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LoeweMuted,
                    )
                } else {
                    backups.forEach { snap ->
                        val ts = runCatching {
                            Instant.ofEpochMilli(snap.savedAtMs).atZone(ZoneId.systemDefault()).format(dateFmt)
                        }.getOrDefault("")
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LoeweGraphite, sharp)
                                .border(1.dp, LoeweHairline, sharp)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "${snap.listName} (${snap.channels.size} Sender)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = LoewePlatinum,
                            )
                            Text(
                                text = listOfNotNull(snap.tvName.takeIf { it.isNotBlank() }, ts.takeIf { it.isNotBlank() })
                                    .joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweSilver,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Sl420PrimaryButton(
                                    text = "Auf TV schreiben",
                                    enabled = canWriteToTv,
                                    onClick = { onRestoreToTv(snap.id, null) },
                                    modifier = Modifier.weight(1.1f),
                                )
                                Sl420SecondaryButton(
                                    text = "JSON",
                                    onClick = {
                                        runCatching {
                                            val store = de.loewe.remote.data.persistence.LoeweChannelBackupStore(context)
                                            val file = store.exportSnapshotToFile(context, snap)
                                            val uri = androidx.core.content.FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                file,
                                            )
                                            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                type = "application/json"
                                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                                putExtra(android.content.Intent.EXTRA_SUBJECT, "Loewe Buddy Sendertabelle: ${snap.listName}")
                                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(
                                                android.content.Intent.createChooser(shareIntent, "Sendertabelle als JSON exportieren"),
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(0.55f),
                                )
                                Sl420SecondaryButton(
                                    text = "ZIP",
                                    accentColor = LoeweIceBlue,
                                    onClick = {
                                        runCatching {
                                            val store = de.loewe.remote.data.persistence.LoeweChannelBackupStore(context)
                                            val file = store.exportSnapshotToZipFile(context, snap)
                                            val uri = androidx.core.content.FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                file,
                                            )
                                            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                type = "application/zip"
                                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                                putExtra(android.content.Intent.EXTRA_SUBJECT, "Loewe Buddy Sendertabelle (ZIP): ${snap.listName}")
                                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(
                                                android.content.Intent.createChooser(shareIntent, "Sendertabelle als ZIP exportieren"),
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(0.5f),
                                )
                                Sl420RecordButton(
                                    text = "✕",
                                    onClick = { onDeleteBackup(snap.id) },
                                )
                            }
                            if (otherPairedTvs.isNotEmpty()) {
                                Text(
                                    text = "AUF ANDEREN TV IM HEIMNETZ SPIEGELN:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LoeweIceBlue,
                                )
                                Sl420HorizontalScrollableRow {
                                    otherPairedTvs.forEach { targetTv ->
                                        Sl420RibbonChip(
                                            label = "⇄ ${targetTv.displayName}",
                                            selected = false,
                                            onClick = { onMirrorToTv(snap.id, targetTv.id) },
                                        )
                                    }
                                }
                            }
                        }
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
