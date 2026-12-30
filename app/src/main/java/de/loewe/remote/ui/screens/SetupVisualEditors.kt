package de.loewe.remote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.persistence.AssistOledAccent
import de.loewe.remote.data.persistence.OledArtworkLayout
import de.loewe.remote.data.persistence.OledArtworkMode
import de.loewe.remote.data.persistence.OledBarMode
import de.loewe.remote.data.persistence.OledDisplaySize
import de.loewe.remote.data.persistence.OledSlotItem
import de.loewe.remote.data.persistence.WidgetLayoutMode
import de.loewe.remote.data.persistence.WidgetSlotFunction
import de.loewe.remote.ui.components.AssistOledArtworkBox
import de.loewe.remote.ui.components.OledMediaKind
import de.loewe.remote.ui.components.Sl420Badge
import de.loewe.remote.ui.components.Sl420ChannelLogoBox
import de.loewe.remote.ui.components.Sl420CheckboxRow
import de.loewe.remote.ui.components.Sl420HorizontalScrollableRow
import de.loewe.remote.ui.components.Sl420RibbonChip
import de.loewe.remote.ui.components.Sl420SecondaryButton
import de.loewe.remote.ui.state.LoeweRemoteUiState
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweRibbonWhite
import de.loewe.remote.ui.theme.LoeweSilver

private fun widgetAccentColor(accentKey: String): Color = when (accentKey) {
    "red" -> LoeweRed
    "blue" -> LoeweIceBlue
    "emerald" -> LoeweEmerald
    "amber" -> LoeweAmber
    else -> LoeweRibbonWhite
}

/**
 * Interaktiver Widget-Editor mit 1:1-Live-Vorschau für beide Loewe-Buddy-Homescreen-Widgets:
 * 1. **Fernbedienungs-Widget:** Tippen auf eine beliebige der 5 Haupttasten oder der 2 Slots
 *    öffnet direkt den kategorisierten Tasten-Auswahl-Dialog.
 * 2. **EPG & Live-Status-Widget:** 1:1-Vorschau des separaten EPG-Widgets im Android Widget-Picker.
 */
@Composable
fun InteractiveWidgetEditorSection(
    uiState: LoeweRemoteUiState,
    onSaveWidgetConfig: (WidgetLayoutMode, WidgetSlotFunction, WidgetSlotFunction, List<WidgetSlotFunction>) -> Unit,
) {
    val curLayout = uiState.settings.widgetLayoutMode
    val curMainKeys = uiState.settings.widgetMainKeys.takeIf { it.size == 5 } ?: WidgetSlotFunction.DEFAULT_MAIN_KEYS
    val curSlot1 = uiState.settings.widgetSlot1
    val curSlot2 = uiState.settings.widgetSlot2
    val sharp = RoundedCornerShape(0.dp)

    var previewTab by rememberSaveable { mutableStateOf(0) } // 0 = Fernbedienung, 1 = EPG & Status
    // null = kein Picker; 0..4 = Haupttaste 1..5; 10 = Slot 1; 11 = Slot 2
    var editingTargetIndex by remember { mutableStateOf<Int?>(null) }

    val tvName = uiState.effectiveDeviceInfo.modelName.ifBlank { "LOEWE REFERENCE 85" }
    val statusPreview = uiState.currentStatus?.let { st ->
        val ch = st.serviceName?.takeIf { it.isNotBlank() } ?: if (st.isRadioMode) "Radio" else "Das Erste HD"
        val vol = st.volume?.let { if (st.isMuted == true) " · MUTE" else " · $it%" } ?: " · 24%"
        "$ch$vol"
    } ?: "Das Erste HD · 24%"
    val nowEpgPreview = uiState.currentStatus?.currentEventTitle?.takeIf { it.isNotBlank() } ?: "Tagesschau"
    val favChannels = uiState.channels.items.filter { !it.isExternalInput && it.caption.isNotBlank() }
    val fav1Label = uiState.settings.widgetFav1Name.ifBlank { favChannels.getOrNull(0)?.caption ?: "Prg 1" }
    val fav2Label = uiState.settings.widgetFav2Name.ifBlank { favChannels.getOrNull(1)?.caption ?: "Prg 2" }

    fun displayLabel(fn: WidgetSlotFunction): String = when (fn) {
        WidgetSlotFunction.FAV_1 -> fav1Label
        WidgetSlotFunction.FAV_2 -> fav2Label
        WidgetSlotFunction.OPEN_TIMERS -> if (uiState.timers.items.isNotEmpty()) "TIMER (${uiState.timers.items.size})" else "TIMER"
        else -> fn.defaultButtonLabel
    }

    editingTargetIndex?.let { targetIdx ->
        val targetTitle = when (targetIdx) {
            in 0..4 -> "Haupttaste ${targetIdx + 1} belegen"
            10 -> "Schnellaktion links (Slot 1)"
            else -> "Schnellaktion rechts (Slot 2)"
        }
        val currentSelection = when (targetIdx) {
            in 0..4 -> curMainKeys[targetIdx]
            10 -> curSlot1
            else -> curSlot2
        }
        WidgetKeyPickerDialog(
            title = targetTitle,
            selected = currentSelection,
            onSelect = { chosen ->
                when (targetIdx) {
                    in 0..4 -> {
                        val updated = curMainKeys.toMutableList()
                        updated[targetIdx] = chosen
                        onSaveWidgetConfig(curLayout, curSlot1, curSlot2, updated)
                    }
                    10 -> onSaveWidgetConfig(curLayout, chosen, curSlot2, curMainKeys)
                    else -> onSaveWidgetConfig(curLayout, curSlot1, chosen, curMainKeys)
                }
                editingTargetIndex = null
            },
            onDismiss = { editingTargetIndex = null },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Widget-Typ-Umschalter (2 eigenständige Widgets im Android Widget-Picker)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Sl420SelectableChip(
                label = "Fernbedienung (4×2)",
                selected = previewTab == 0,
                onClick = { previewTab = 0 },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            Sl420SelectableChip(
                label = "EPG & Status (4×2)",
                selected = previewTab == 1,
                onClick = { previewTab = 1 },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }

        if (previewTab == 0) {
            Text(
                text = "INTERAKTIVE 1:1-VORSCHAU · TIPPE AUF EINE TASTE ZUM ANPASSEN",
                style = MaterialTheme.typography.labelSmall,
                color = LoeweIceBlue,
            )

            // 1:1 Nachbildung des echten RemoteViews-Widgets
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B0D10), sharp)
                    .border(1.5.dp, LoeweIceBlue.copy(alpha = 0.7f), sharp)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tvName.uppercase(),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = LoewePlatinum,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = statusPreview,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweIceBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 32.dp, height = 28.dp)
                            .background(Color(0xFF1E232B), sharp)
                            .border(1.dp, LoeweIceBlue, sharp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "↻", color = LoewePlatinum, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (curLayout == WidgetLayoutMode.EXTENDED) {
                    Text(
                        text = "EPG: $nowEpgPreview · ${uiState.timers.items.size} Timer",
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF151920), sharp)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }

                // 5 interaktiv antippenbare Haupttasten
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    curMainKeys.forEachIndexed { idx, fn ->
                        WidgetPreviewEditableKey(
                            label = displayLabel(fn),
                            accentColor = widgetAccentColor(fn.accentKey),
                            onClick = { editingTargetIndex = idx },
                            modifier = Modifier.weight(if (idx == 4) 1.15f else 1f),
                        )
                    }
                }

                // 2 interaktiv antippenbare Schnellaktions-Slots
                if (curLayout != WidgetLayoutMode.COMPACT) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        WidgetPreviewEditableKey(
                            label = displayLabel(curSlot1),
                            accentColor = widgetAccentColor(curSlot1.accentKey),
                            onClick = { editingTargetIndex = 10 },
                            heightDp = 34,
                            modifier = Modifier.weight(1f),
                        )
                        WidgetPreviewEditableKey(
                            label = displayLabel(curSlot2),
                            accentColor = widgetAccentColor(curSlot2.accentKey),
                            onClick = { editingTargetIndex = 11 },
                            heightDp = 34,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Layout-Modus
            Text(
                text = "WIDGET-GRÖSSE / LAYOUT",
                style = MaterialTheme.typography.labelSmall,
                color = LoeweSilver,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                WidgetLayoutMode.entries.forEach { mode ->
                    Sl420SelectableChip(
                        label = mode.label,
                        selected = curLayout == mode,
                        onClick = { onSaveWidgetConfig(mode, curSlot1, curSlot2, curMainKeys) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }

            // 1-Tipp-Vorlagen
            Text(
                text = "SCHNELL-VORLAGEN (1 TIPP)",
                style = MaterialTheme.typography.labelSmall,
                color = LoeweSilver,
            )
            Sl420HorizontalScrollableRow {
                Sl420RibbonChip(
                    label = "Standard",
                    selected = curMainKeys == WidgetSlotFunction.DEFAULT_MAIN_KEYS,
                    onClick = {
                        onSaveWidgetConfig(
                            WidgetLayoutMode.EXTENDED,
                            WidgetSlotFunction.FAV_1,
                            WidgetSlotFunction.TV_EPG,
                            WidgetSlotFunction.DEFAULT_MAIN_KEYS,
                        )
                    },
                )
                val zappingKeys = listOf(
                    WidgetSlotFunction.POWER_TOGGLE,
                    WidgetSlotFunction.CH_DOWN,
                    WidgetSlotFunction.CH_UP,
                    WidgetSlotFunction.VOLUME_DOWN,
                    WidgetSlotFunction.VOLUME_UP,
                )
                Sl420RibbonChip(
                    label = "TV-Zapping (P−/P+)",
                    selected = curMainKeys == zappingKeys,
                    onClick = {
                        onSaveWidgetConfig(
                            WidgetLayoutMode.EXTENDED,
                            WidgetSlotFunction.TV_EPG,
                            WidgetSlotFunction.TV_DR_PLUS,
                            zappingKeys,
                        )
                    },
                )
                val bedroomKeys = listOf(
                    WidgetSlotFunction.POWER_TOGGLE,
                    WidgetSlotFunction.MUTE_TOGGLE,
                    WidgetSlotFunction.AUDIO_ONLY,
                    WidgetSlotFunction.SLEEP_30,
                    WidgetSlotFunction.RADIO_MODE,
                )
                Sl420RibbonChip(
                    label = "Audio & Schlafzimmer",
                    selected = curMainKeys == bedroomKeys,
                    onClick = {
                        onSaveWidgetConfig(
                            WidgetLayoutMode.STANDARD,
                            WidgetSlotFunction.TV_YOUTUBE,
                            WidgetSlotFunction.VOICE_CMD,
                            bedroomKeys,
                        )
                    },
                )
            }
        } else {
            // 1:1 Vorschau des eigenständigen EPG- & Live-Status-Widgets
            Text(
                text = "EIGENSTÄNDIGES EPG-WIDGET (SEPARAT IM ANDROID WIDGET-PICKER)",
                style = MaterialTheme.typography.labelSmall,
                color = LoeweIceBlue,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B0D10), sharp)
                    .border(1.5.dp, LoeweEmerald.copy(alpha = 0.7f), sharp)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "EPG · ${tvName.uppercase()}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = LoewePlatinum,
                            maxLines = 1,
                        )
                        Text(
                            text = statusPreview,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweIceBlue,
                            maxLines = 1,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 32.dp, height = 28.dp)
                            .background(Color(0xFF1E232B), sharp)
                            .border(1.dp, LoeweIceBlue, sharp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "↻", color = LoewePlatinum, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF151920), sharp)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "JETZT: $nowEpgPreview",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LoewePlatinum,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (uiState.timers.items.isNotEmpty()) {
                            "${uiState.timers.items.size} aktive Timer programmiert"
                        } else {
                            "Tippe für EPG-Zeitleiste · Direkt-Tasten unten"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweSilver,
                        maxLines = 1,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    WidgetPreviewEditableKey("TV EPG", LoeweIceBlue, onClick = {}, heightDp = 32, modifier = Modifier.weight(1f))
                    WidgetPreviewEditableKey("TV DR+", LoeweRibbonWhite, onClick = {}, heightDp = 32, modifier = Modifier.weight(1f))
                    WidgetPreviewEditableKey("EPG APP", LoeweEmerald, onClick = {}, heightDp = 32, modifier = Modifier.weight(1f))
                    WidgetPreviewEditableKey("SPRACHE", LoeweAmber, onClick = {}, heightDp = 32, modifier = Modifier.weight(1f))
                }
            }
            Text(
                text = "Beide Widgets („Loewe Buddy Fernbedienung“ und „Loewe Buddy EPG & Live-Status“) lassen sich unabhängig voneinander auf deinem Homescreen platzieren. TV-Aktionen wie TV EPG, TV DR+ und YouTube werden direkt am TV ausgelöst; „SPRACHE“ startet sofort das Sprach-Mikrofon.",
                style = MaterialTheme.typography.bodySmall,
                color = LoeweSilver,
            )
        }
    }
}

@Composable
private fun WidgetPreviewEditableKey(
    label: String,
    accentColor: Color,
    onClick: () -> Unit,
    heightDp: Int = 38,
    modifier: Modifier = Modifier,
) {
    val sharp = RoundedCornerShape(0.dp)
    Column(
        modifier = modifier
            .height(heightDp.dp)
            .background(Color(0xFF1E232B), sharp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                ),
                color = LoewePlatinum,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(accentColor),
        )
    }
}

@Composable
private fun WidgetKeyPickerDialog(
    title: String,
    selected: WidgetSlotFunction,
    onSelect: (WidgetSlotFunction) -> Unit,
    onDismiss: () -> Unit,
) {
    val sharp = RoundedCornerShape(0.dp)
    val categories = remember {
        WidgetSlotFunction.entries.groupBy { it.category }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = sharp,
        containerColor = LoeweAnthracite,
        title = {
            Column {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = LoewePlatinum,
                )
                Text(
                    text = "Wähle eine direkte TV-Taste oder App-Funktion",
                    style = MaterialTheme.typography.bodySmall,
                    color = LoeweSilver,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                categories.forEach { (catName, entries) ->
                    Text(
                        text = catName.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                        color = LoeweIceBlue,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        entries.forEach { fn ->
                            val isSel = fn == selected
                            val accent = widgetAccentColor(fn.accentKey)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSel) Color(0xFF1F2B38) else LoeweGraphite, sharp)
                                    .border(1.dp, if (isSel) LoeweIceBlue else LoeweHairline, sharp)
                                    .clickable { onSelect(fn) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fn.label,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = LoewePlatinum,
                                    )
                                    Text(
                                        text = fn.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LoeweSilver,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Sl420Badge(
                                    text = fn.defaultButtonLabel,
                                    accent = accent,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Sl420SecondaryButton(text = "Abbrechen", onClick = onDismiss)
        },
    )
}

/**
 * Interaktiver 1:1-Inhalts-Editor mit Live-Vorschau & Schnell-Vorlagen für das OLED-Display
 * der virtuellen **Loewe Assist Media** (analog zum Homescreen-Widget-Editor).
 * Jedes Element (Cover/EPG-Bild, 3 Inhaltszeilen, Fortschritts-/Lautstärkebalken, Fußzeile)
 * lässt sich direkt durch Antippen in der Vorschau austauschen.
 */
@Composable
fun AssistMediaOledEditorSection(
    uiState: LoeweRemoteUiState,
    onSaveAssistOledSlotConfig: (
        slots: List<OledSlotItem>,
        artworkMode: OledArtworkMode,
        artworkLayout: OledArtworkLayout,
        displaySize: OledDisplaySize,
        growCoverOnHiddenRows: Boolean,
        barMode: OledBarMode,
        showClockAndBattery: Boolean,
    ) -> Unit,
) {
    val s = uiState.settings
    val curSlots = remember(s.assistOledSlots) {
        List(8) { idx -> s.assistOledSlots.getOrElse(idx) { OledSlotItem.DEFAULT_SLOTS_EXTENDED[idx] } }
    }
    val curArtwork = s.assistOledArtworkMode
    val curArtworkLayout = s.assistOledArtworkLayout
    val curDisplaySize = s.assistOledDisplaySize
    val growCoverOnHiddenRows = s.assistOledGrowCoverOnHiddenRows
    val curBar = s.assistOledBarMode
    val showClockAndBattery = s.assistOledShowClockAndBattery

    val isOriginalSize = curDisplaySize == OledDisplaySize.ORIGINAL_ASSIST_MEDIA
    val isHeroCenter = curArtworkLayout == OledArtworkLayout.CENTER_HERO && curArtwork != OledArtworkMode.OFF
    val visibleSlotCount = when {
        isOriginalSize && isHeroCenter -> 6
        isOriginalSize -> 8
        isHeroCenter -> 2
        else -> 3
    }
    val hiddenSlotCount = curSlots.take(visibleSlotCount).count { it == OledSlotItem.NONE }
    val heroPreviewDp = when {
        isOriginalSize && growCoverOnHiddenRows -> (112 + hiddenSlotCount * 16).coerceAtMost(188).dp
        isOriginalSize -> 112.dp
        growCoverOnHiddenRows -> (62 + hiddenSlotCount * 14).coerceAtMost(84).dp
        else -> 62.dp
    }
    val leftPreviewDp = when {
        curArtwork == OledArtworkMode.OFF -> 42.dp
        isOriginalSize && growCoverOnHiddenRows -> (62 + hiddenSlotCount * 6).coerceAtMost(92).dp
        isOriginalSize -> 62.dp
        growCoverOnHiddenRows -> (54 + hiddenSlotCount * 8).coerceAtMost(72).dp
        else -> 54.dp
    }

    val curAccent = s.assistOledAccent
    val highlightColor = Color(curAccent.highlightArgb)
    val oledBg = Color(0xFF06111F)
    val oledText = Color(0xFFF1F6FC)
    val oledSub = Color(0xFFBACCE2)
    val screenShape = RoundedCornerShape(4.dp)
    val sharp = androidx.compose.ui.graphics.RectangleShape

    var editingRowIndex by remember { mutableStateOf<Int?>(null) }
    var editingArtwork by remember { mutableStateOf(false) }
    var editingBar by remember { mutableStateOf(false) }

    val tvName = uiState.activeTv?.displayName ?: uiState.effectiveDeviceInfo.modelName.ifBlank { "Reference 85" }
    val channelName = uiState.currentStatus?.serviceName?.takeIf { it.isNotBlank() } ?: "Das Erste HD"
    val eventTitle = uiState.currentStatus?.currentEventTitle?.trim()
        ?.takeIf { it.isNotBlank() && !it.equals(channelName, ignoreCase = true) }
        ?: uiState.epg.items.firstOrNull { it.isLiveNow && it.channelName.equals(channelName, ignoreCase = true) }?.title
        ?: "Tagesschau"
    val vol = uiState.currentStatus?.volume ?: 28
    val pingText = uiState.connectionQuality.latencyMs?.let { "LAN: $it ms" } ?: "LAN: 14 ms"
    val liveEpgThumb = remember(uiState.epg.items, channelName, eventTitle) {
        uiState.epg.items.firstOrNull { ev ->
            ev.thumbnailUrl?.isNotBlank() == true && (
                ev.isLiveNow ||
                    ev.title.equals(eventTitle, ignoreCase = true) ||
                    ev.channelName.equals(channelName, ignoreCase = true)
                )
        }?.thumbnailUrl
    }

    fun save(
        slots: List<OledSlotItem> = curSlots,
        artworkMode: OledArtworkMode = curArtwork,
        artworkLayout: OledArtworkLayout = curArtworkLayout,
        displaySize: OledDisplaySize = curDisplaySize,
        growCover: Boolean = growCoverOnHiddenRows,
        barMode: OledBarMode = curBar,
        clockBat: Boolean = showClockAndBattery,
    ) {
        onSaveAssistOledSlotConfig(slots, artworkMode, artworkLayout, displaySize, growCover, barMode, clockBat)
    }

    fun previewTextFor(slot: OledSlotItem): String = when (slot) {
        OledSlotItem.SOURCE_OR_CHANNEL -> channelName
        OledSlotItem.NOW_PLAYING_TITLE -> eventTitle
        OledSlotItem.NEXT_PROGRAM -> "Danach: Tatort · 20:15"
        OledSlotItem.VOLUME_AND_MUTE -> "Lautstärke: $vol%"
        OledSlotItem.PIP_AND_TIMERS -> uiState.activePipDisplayName?.let { "PIP: $it" }
            ?: if (uiState.timers.items.isNotEmpty()) "${uiState.timers.items.size} Timer aktiv" else "PIP aus · 0 Timer"
        OledSlotItem.DR_PLUS_STORAGE -> uiState.drPlusStorageInfo?.let {
            String.format(java.util.Locale.GERMAN, "DR+ %.0f GB frei", it.freeGb)
        } ?: "DR+ 536 GB frei"
        OledSlotItem.NETWORK_LATENCY -> pingText
        OledSlotItem.TV_MODEL_CHASSIS -> "${uiState.effectiveDeviceInfo.modelName.ifBlank { tvName }} · ${uiState.effectiveDeviceInfo.chassis.ifBlank { "SL420" }}"
        OledSlotItem.NONE -> "(ausgeblendet · tippen zum Belegen)"
    }

    @Composable
    fun EditableOledRow(idx: Int, centered: Boolean) {
        val slot = curSlots[idx]
        val isPrimary = idx == 0
        val isEmpty = slot == OledSlotItem.NONE
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    when {
                        isPrimary && !isEmpty -> highlightColor
                        isEmpty -> Color(0xFF0A1626)
                        else -> Color(0xFF0D1C2E)
                    },
                    sharp,
                )
                .border(
                    width = 1.dp,
                    color = if (isPrimary) Color.White.copy(alpha = 0.55f) else highlightColor.copy(alpha = 0.35f),
                    shape = sharp,
                )
                .clickable { editingRowIndex = idx }
                .padding(horizontal = 7.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = previewTextFor(slot),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (isPrimary && !isEmpty) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 10.5.sp,
                ),
                color = when {
                    isPrimary && !isEmpty -> Color.White
                    isEmpty -> LoeweSilver.copy(alpha = 0.65f)
                    else -> oledSub
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "✎",
                fontSize = 9.sp,
                color = if (isPrimary) Color.White.copy(alpha = 0.85f) else LoeweIceBlue,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }

    @Composable
    fun EditableArtworkPreviewBox(boxDp: androidx.compose.ui.unit.Dp) {
        Box(
            modifier = Modifier
                .size(boxDp)
                .background(Color(0xFF0E1D31), sharp)
                .border(
                    width = 1.dp,
                    color = if (curArtwork == OledArtworkMode.OFF) {
                        LoeweHairline
                    } else {
                        highlightColor.copy(alpha = 0.85f)
                    },
                    shape = sharp,
                )
                .clickable { editingArtwork = true },
            contentAlignment = Alignment.Center,
        ) {
            val innerSize = (boxDp - 4.dp).coerceAtLeast(32.dp)
            when (curArtwork) {
                OledArtworkMode.AUTO_COVER_OR_EPG -> AssistOledArtworkBox(
                    directImageUrl = liveEpgThumb,
                    radioSongQuery = null,
                    mediaKind = OledMediaKind.TV,
                    contentDescription = "EPG/Cover Vorschau",
                    modifier = Modifier.size(innerSize),
                    fallback = {
                        Sl420ChannelLogoBox(
                            caption = channelName,
                            channelNumber = null,
                            logoUrl = null,
                            modifier = Modifier.size((innerSize * 0.82f).coerceAtLeast(32.dp)),
                        )
                    },
                )
                OledArtworkMode.STATION_LOGO_ONLY -> Sl420ChannelLogoBox(
                    caption = channelName,
                    channelNumber = null,
                    logoUrl = null,
                    modifier = Modifier.size((innerSize * 0.82f).coerceAtLeast(32.dp)),
                )
                OledArtworkMode.OFF -> Text(
                    text = "BILD\nAUS",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 9.sp),
                    color = LoeweSilver,
                    textAlign = TextAlign.Center,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(Color(0xCC06111F))
                    .padding(horizontal = 3.dp),
            ) {
                Text(text = "✎", fontSize = 8.sp, color = LoeweIceBlue)
            }
        }
    }

    // Slot-Picker Dialog für alle anpinnbaren Inhaltszeilen (2 bis 8 je nach Modus)
    editingRowIndex?.let { rowIdx ->
        OledSlotPickerDialog(
            title = "OLED-Zeile ${rowIdx + 1} belegen",
            selected = curSlots[rowIdx],
            onSelect = { chosen ->
                val updated = curSlots.toMutableList().also { it[rowIdx] = chosen }
                save(slots = updated)
                editingRowIndex = null
            },
            onDismiss = { editingRowIndex = null },
        )
    }

    // Vorschaubild-/Cover-Picker Dialog
    if (editingArtwork) {
        OledOptionPickerDialog(
            title = "OLED-Vorschaubild & Cover",
            subtitle = "Wähle, was als Bild/Cover im Assist-Media-OLED angezeigt wird",
            options = OledArtworkMode.entries.map { Triple(it, it.label, it.description) },
            selected = curArtwork,
            onSelect = { chosen ->
                save(artworkMode = chosen)
                editingArtwork = false
            },
            onDismiss = { editingArtwork = false },
        )
    }

    // Balken-Picker Dialog
    if (editingBar) {
        OledOptionPickerDialog(
            title = "OLED-Balken (Fortschritt & Ton)",
            subtitle = "Steuert den unteren Live-Balken im Assist-Media-OLED",
            options = OledBarMode.entries.map { Triple(it, it.label, it.description) },
            selected = curBar,
            onSelect = { chosen ->
                save(barMode = chosen)
                editingBar = false
            },
            onDismiss = { editingBar = false },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "OLED-INHALTS-EDITOR · ELEMENTE DIREKT ANTIPPEN",
            style = MaterialTheme.typography.labelSmall,
            color = LoeweIceBlue,
        )
        Text(
            text = "Wähle Display-Größe (Kompakt oder Original mit bis zu 8 Zeilen) und Cover-Position. Ausgeblendete Zeilen vergrößern auf Wunsch automatisch das Cover.",
            style = MaterialTheme.typography.bodySmall,
            color = LoeweSilver,
        )

        // Display-Größe: Kompakt vs. Original Assist Media (2×+ Höhe, bis 8 Zeilen)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Sl420SelectableChip(
                label = "Kompakt (3 Zeilen)",
                selected = curDisplaySize == OledDisplaySize.COMPACT,
                onClick = { save(displaySize = OledDisplaySize.COMPACT) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            Sl420SelectableChip(
                label = "Original Assist Media (bis 8 Zeilen)",
                selected = curDisplaySize == OledDisplaySize.ORIGINAL_ASSIST_MEDIA,
                onClick = { save(displaySize = OledDisplaySize.ORIGINAL_ASSIST_MEDIA) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }

        // Cover-/Logo-Anordnung: Links kompakt vs. Groß zentriert (Original-Anleitung S. 3)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Sl420SelectableChip(
                label = "Cover links",
                selected = curArtworkLayout == OledArtworkLayout.LEFT_COMPACT,
                onClick = { save(artworkLayout = OledArtworkLayout.LEFT_COMPACT) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            Sl420SelectableChip(
                label = "Cover groß mittig",
                selected = curArtworkLayout == OledArtworkLayout.CENTER_HERO,
                onClick = {
                    save(
                        artworkLayout = OledArtworkLayout.CENTER_HERO,
                        artworkMode = if (curArtwork == OledArtworkMode.OFF) OledArtworkMode.AUTO_COVER_OR_EPG else curArtwork,
                    )
                },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }

        if (curArtwork != OledArtworkMode.OFF) {
            Sl420CheckboxRow(
                label = "Cover bei ausgeblendeten Zeilen automatisch vergrößern",
                subtitle = "Nutzt den freien Platz leerer Zeilen für ein deutlich größeres Cover/Sendungsbild.",
                checked = growCoverOnHiddenRows,
                onCheckedChange = { save(growCover = it) },
            )
        }

        // 1:1 Interaktive OLED-Live-Vorschau im originalen Assist-Media-Look
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(oledBg, screenShape)
                .border(1.5.dp, highlightColor.copy(alpha = 0.85f), screenShape)
                .padding(vertical = 8.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = if (isOriginalSize) "TV · ORIGINAL-OLED ($visibleSlotCount Slots)" else "TV",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = oledText,
            )

            if (isHeroCenter) {
                // Original Assist-Media-Handbuch S. 3: Zeile 1 oben -> Großes zentriertes Cover -> bis zu 5 weitere Zeilen unten
                EditableOledRow(idx = 0, centered = true)
                EditableArtworkPreviewBox(boxDp = heroPreviewDp)
                for (rowIdx in 1 until visibleSlotCount) {
                    EditableOledRow(idx = rowIdx, centered = true)
                }
            } else {
                // Links kompaktes Cover + rechts 3 Zeilen; bei Original-Höhe weitere 5 Zeilen darunter (8 gesamt)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditableArtworkPreviewBox(boxDp = leftPreviewDp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        for (rowIdx in 0 until 3) {
                            EditableOledRow(idx = rowIdx, centered = false)
                        }
                    }
                }
                if (isOriginalSize) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        for (rowIdx in 3 until 8) {
                            EditableOledRow(idx = rowIdx, centered = false)
                        }
                    }
                }
            }

            // Antippbarer Fortschritts- / Lautstärkebalken
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A1626), sharp)
                    .border(1.dp, highlightColor.copy(alpha = 0.35f), sharp)
                    .clickable { editingBar = true }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (curBar == OledBarMode.OFF) {
                    Text(
                        text = "Balken ausgeblendet · tippen zum Einschalten",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = LoeweSilver,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (curBar == OledBarMode.VOLUME_ONLY) "Lautstärke" else "▶ 42:15",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                color = oledSub,
                            )
                            Text(
                                text = if (curBar == OledBarMode.VOLUME_ONLY) "$vol%" else "−47:45 / 1:30:00",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                color = oledSub,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .background(Color(0xFF1A2A3D)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (curBar == OledBarMode.VOLUME_ONLY) (vol / 100f).coerceIn(0.18f, 1f) else 0.47f)
                                    .height(5.dp)
                                    .background(highlightColor),
                            )
                        }
                    }
                    Text(
                        text = when (curBar) {
                            OledBarMode.AUTO_PROGRESS_OR_VOLUME -> "Auto"
                            OledBarMode.VOLUME_ONLY -> "Ton"
                            OledBarMode.PROGRESS_ONLY -> "Zeit"
                            OledBarMode.OFF -> "Aus"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                        color = oledSub,
                    )
                }
                Text(text = "✎", fontSize = 9.sp, color = LoeweIceBlue)
            }

            // Antippbare Fußzeile (Uhrzeit, Raum & Akku)
            HorizontalDivider(color = highlightColor.copy(alpha = 0.5f), thickness = 0.8.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { save(clockBat = !showClockAndBattery) }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showClockAndBattery) {
                    Text(text = "20:15", style = MaterialTheme.typography.labelSmall, color = oledText)
                    Text(
                        text = tvName,
                        style = MaterialTheme.typography.labelSmall,
                        color = oledText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp),
                        textAlign = TextAlign.Center,
                    )
                    Text(text = "86% · ✎", style = MaterialTheme.typography.labelSmall, color = oledSub)
                } else {
                    Text(
                        text = "Fußzeile (Uhr · Raum · Akku) ausgeblendet · tippen zum Einschalten",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = LoeweSilver,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // 1-Tipp Schnell-Vorlagen (identisches Bedienkonzept wie im Widget-Editor!)
        Text(
            text = "SCHNELL-VORLAGEN (1 TIPP)",
            style = MaterialTheme.typography.labelSmall,
            color = LoeweSilver,
        )
        Sl420HorizontalScrollableRow {
            val presetOriginalHero = OledSlotItem.DEFAULT_SLOTS_EXTENDED
            Sl420RibbonChip(
                label = "Original Hero-Cover",
                selected = curDisplaySize == OledDisplaySize.ORIGINAL_ASSIST_MEDIA &&
                    curArtworkLayout == OledArtworkLayout.CENTER_HERO &&
                    curArtwork == OledArtworkMode.AUTO_COVER_OR_EPG &&
                    curSlots == presetOriginalHero,
                onClick = {
                    save(
                        slots = presetOriginalHero,
                        artworkMode = OledArtworkMode.AUTO_COVER_OR_EPG,
                        artworkLayout = OledArtworkLayout.CENTER_HERO,
                        displaySize = OledDisplaySize.ORIGINAL_ASSIST_MEDIA,
                        growCover = true,
                        barMode = OledBarMode.AUTO_PROGRESS_OR_VOLUME,
                        clockBat = true,
                    )
                },
            )
            val presetMaxiCover = listOf(
                OledSlotItem.SOURCE_OR_CHANNEL,
                OledSlotItem.NOW_PLAYING_TITLE,
                OledSlotItem.NONE,
                OledSlotItem.NONE,
                OledSlotItem.NONE,
                OledSlotItem.NONE,
                OledSlotItem.NONE,
                OledSlotItem.NONE,
            )
            Sl420RibbonChip(
                label = "Maxi-Cover (2 Zeilen)",
                selected = curDisplaySize == OledDisplaySize.ORIGINAL_ASSIST_MEDIA &&
                    curArtworkLayout == OledArtworkLayout.CENTER_HERO &&
                    curSlots == presetMaxiCover,
                onClick = {
                    save(
                        slots = presetMaxiCover,
                        artworkMode = OledArtworkMode.AUTO_COVER_OR_EPG,
                        artworkLayout = OledArtworkLayout.CENTER_HERO,
                        displaySize = OledDisplaySize.ORIGINAL_ASSIST_MEDIA,
                        growCover = true,
                        barMode = OledBarMode.AUTO_PROGRESS_OR_VOLUME,
                        clockBat = true,
                    )
                },
            )
            Sl420RibbonChip(
                label = "Original 8 Zeilen",
                selected = curDisplaySize == OledDisplaySize.ORIGINAL_ASSIST_MEDIA &&
                    curArtworkLayout == OledArtworkLayout.LEFT_COMPACT &&
                    curSlots == presetOriginalHero,
                onClick = {
                    save(
                        slots = presetOriginalHero,
                        artworkMode = OledArtworkMode.AUTO_COVER_OR_EPG,
                        artworkLayout = OledArtworkLayout.LEFT_COMPACT,
                        displaySize = OledDisplaySize.ORIGINAL_ASSIST_MEDIA,
                        growCover = true,
                        barMode = OledBarMode.AUTO_PROGRESS_OR_VOLUME,
                        clockBat = true,
                    )
                },
            )
            val presetCompactMedia = listOf(
                OledSlotItem.SOURCE_OR_CHANNEL,
                OledSlotItem.NOW_PLAYING_TITLE,
                OledSlotItem.VOLUME_AND_MUTE,
                OledSlotItem.NEXT_PROGRAM,
                OledSlotItem.PIP_AND_TIMERS,
                OledSlotItem.DR_PLUS_STORAGE,
                OledSlotItem.NETWORK_LATENCY,
                OledSlotItem.TV_MODEL_CHASSIS,
            )
            Sl420RibbonChip(
                label = "Kompakt Media & Cover",
                selected = curDisplaySize == OledDisplaySize.COMPACT &&
                    curArtworkLayout == OledArtworkLayout.LEFT_COMPACT &&
                    curArtwork == OledArtworkMode.AUTO_COVER_OR_EPG,
                onClick = {
                    save(
                        slots = presetCompactMedia,
                        artworkMode = OledArtworkMode.AUTO_COVER_OR_EPG,
                        artworkLayout = OledArtworkLayout.LEFT_COMPACT,
                        displaySize = OledDisplaySize.COMPACT,
                        growCover = true,
                        barMode = OledBarMode.AUTO_PROGRESS_OR_VOLUME,
                        clockBat = true,
                    )
                },
            )
            Sl420RibbonChip(
                label = "Minimal (nur Text)",
                selected = curArtwork == OledArtworkMode.OFF && curBar == OledBarMode.OFF,
                onClick = {
                    save(
                        slots = listOf(
                            OledSlotItem.SOURCE_OR_CHANNEL,
                            OledSlotItem.DR_PLUS_STORAGE,
                            OledSlotItem.NETWORK_LATENCY,
                            OledSlotItem.TV_MODEL_CHASSIS,
                            OledSlotItem.NONE,
                            OledSlotItem.NONE,
                            OledSlotItem.NONE,
                            OledSlotItem.NONE,
                        ),
                        artworkMode = OledArtworkMode.OFF,
                        artworkLayout = OledArtworkLayout.LEFT_COMPACT,
                        displaySize = OledDisplaySize.COMPACT,
                        growCover = true,
                        barMode = OledBarMode.OFF,
                        clockBat = true,
                    )
                },
            )
        }
    }
}

@Composable
private fun OledSlotPickerDialog(
    title: String,
    selected: OledSlotItem,
    onSelect: (OledSlotItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val sharp = androidx.compose.ui.graphics.RectangleShape
    val categories = remember { OledSlotItem.entries.groupBy { it.category } }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = sharp,
        containerColor = LoeweAnthracite,
        title = {
            Column {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = LoewePlatinum,
                )
                Text(
                    text = "Wähle die Live-Information für diese OLED-Zeile",
                    style = MaterialTheme.typography.bodySmall,
                    color = LoeweSilver,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                categories.forEach { (catName, entries) ->
                    Text(
                        text = catName.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                        color = LoeweIceBlue,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        entries.forEach { item ->
                            val isSel = item == selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSel) Color(0xFF1F2B38) else LoeweGraphite, sharp)
                                    .border(1.dp, if (isSel) LoeweIceBlue else LoeweHairline, sharp)
                                    .clickable { onSelect(item) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = LoewePlatinum,
                                    )
                                    Text(
                                        text = item.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LoeweSilver,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Sl420Badge(
                                    text = item.previewSample.take(14),
                                    accent = if (isSel) LoeweIceBlue else LoeweSilver,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Sl420SecondaryButton(text = "Abbrechen", onClick = onDismiss)
        },
    )
}

@Composable
private fun <T> OledOptionPickerDialog(
    title: String,
    subtitle: String,
    options: List<Triple<T, String, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val sharp = androidx.compose.ui.graphics.RectangleShape
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = sharp,
        containerColor = LoeweAnthracite,
        title = {
            Column {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = LoewePlatinum,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LoeweSilver,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (value, label, desc) ->
                    val isSel = value == selected
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSel) Color(0xFF1F2B38) else LoeweGraphite, sharp)
                            .border(1.dp, if (isSel) LoeweIceBlue else LoeweHairline, sharp)
                            .clickable { onSelect(value) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isSel) LoeweIceBlue else LoewePlatinum,
                        )
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweSilver,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Sl420SecondaryButton(text = "Abbrechen", onClick = onDismiss)
        },
    )
}
