package de.loewe.remote.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import de.loewe.remote.data.network.DrPlusStorageInfo
import de.loewe.remote.data.persistence.LoeweTvProfile
import de.loewe.remote.data.soap.AccessStatus
import de.loewe.remote.data.soap.LoeweSoapConfig
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.i18n.LoeweAppLanguage
import de.loewe.remote.ui.i18n.LoeweStrings
import de.loewe.remote.ui.state.ConnectionQualityLevel
import de.loewe.remote.ui.state.LoeweRemoteUiState
import de.loewe.remote.ui.state.LoeweUiError
import de.loewe.remote.ui.state.TvOperatingMode
import de.loewe.remote.ui.state.TvReachabilityState
import de.loewe.remote.ui.theme.LoeweAmber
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
import de.loewe.remote.ui.theme.LoeweRedContainer
import de.loewe.remote.ui.theme.LoeweRibbonWhite
import de.loewe.remote.ui.theme.LoeweSilver
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SharpShape = RoundedCornerShape(0.dp)

/**
 * Zeichnet den charakteristischen horizontalen Reference-85 / SL420 Akzentbalken
 * exakt entlang der Unterkante, ohne die Breitenmessung (wrap-content vs. fillMaxWidth)
 * zu beeinflussen.
 */
private fun Modifier.sl420BottomBar(color: Color, height: Dp = 2.dp): Modifier =
    drawWithContent {
        drawContent()
        val barPx = height.toPx()
        drawRect(
            color = color,
            topLeft = Offset(0f, size.height - barPx),
            size = Size(size.width, barPx),
        )
    }

enum class LoeweMenuTab(val label: String) {
    REMOTE("ASSIST"),
    CHANNELS("SENDER"),
    DR_PLUS("DR+"),
    DLNA("DLNA"),
    TVS("TV"),
    SETTINGS("SETUP"),
    ;

    fun localizedLabel(strings: LoeweStrings): String = when (this) {
        REMOTE -> strings.tabAssist
        CHANNELS -> strings.tabChannels
        DR_PLUS -> strings.tabDrPlus
        DLNA -> strings.tabDlna
        TVS -> strings.tabTv
        SETTINGS -> strings.tabSetup
    }
}

/**
 * Charakteristische SL420 / Reference-85 OSD-Kopfzeile:
 * Neutrale dunkle Flächen, klare weiße Schrift, Akzentfarbe ausschließlich auf dem unteren Balken.
 */
@Composable
fun LoeweSl420Header(
    uiState: LoeweRemoteUiState,
    onOpenTvSwitcher: () -> Unit,
    onOpenStatusInfo: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalLoeweStrings.current
    val devInfo = uiState.effectiveDeviceInfo
    val tvLabel = if (devInfo.chassis.isNotBlank() && !devInfo.modelName.contains(devInfo.chassis, ignoreCase = true)) {
        "${devInfo.modelName} · ${devInfo.chassis}"
    } else {
        devInfo.modelName
    }

    val isRecording = uiState.isDrPlusRecordingActive
    val opMode = uiState.operatingMode
    val activeProfileId = uiState.settings.activeTvId ?: devInfo.ip
    val activeReach = uiState.reachabilityFor(activeProfileId)
    val pipSuffix = uiState.activePipDisplayName?.let { " · PIP $it" }.orEmpty()
    val playbackTitle = uiState.currentPlaybackDisplayTitle
    val (barColor, statusText) = when (opMode) {
        TvOperatingMode.DR_RECORDING -> LoeweRed to strings.statusRecording
        TvOperatingMode.DR_TIMESHIFT -> LoeweIceBlue to strings.ui.statusTimeshift
        TvOperatingMode.DR_PLAYBACK -> LoeweIceBlue to (
            playbackTitle?.let { "▶ $it" }
                ?: strings.statusDrPlaybackActive
            )
        TvOperatingMode.DLNA_PLAYBACK -> LoeweIceBlue to (
            playbackTitle?.let { "▶ DLNA · $it" }
                ?: "▶ DLNA"
            )
        TvOperatingMode.RADIO -> LoeweEmerald to (
            playbackTitle?.let { "♪ $it" }
                ?: strings.ui.statusRadio
            )
        TvOperatingMode.TV_LIVE -> LoeweIceBlue to (
            (playbackTitle ?: strings.statusTvOn) + pipSuffix
            )
        TvOperatingMode.DLNA_READY -> LoeweIceBlue to strings.ui.statusDlnaReady
        TvOperatingMode.STANDBY -> LoeweAmber to strings.statusStandby
        TvOperatingMode.WAKING -> LoeweIceBlue to (activeReach?.label?.ifBlank { null } ?: "WOL…")
        TvOperatingMode.UNREACHABLE -> LoeweRed to strings.ui.statusUnreachable
        TvOperatingMode.UNKNOWN -> when {
            uiState.pairingStatus == AccessStatus.PENDING -> LoeweAmber to strings.statusPending
            uiState.pairingStatus == AccessStatus.ACCEPTED -> LoeweIceBlue to strings.statusPaired
            uiState.settings.effectiveTvIp.isNotBlank() -> LoeweRibbonWhite to strings.statusPaired
            else -> LoeweMuted to strings.statusUnpaired
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweObsidian),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // TV-Auswahl nutzt jetzt direkt die volle linke Kopfzeilenbreite (ohne LOEWE-Logo-Ecke)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .background(LoeweAnthracite, SharpShape)
                    .border(1.dp, LoeweHairline, SharpShape)
                    .sl420BottomBar(LoeweRibbonWhite, 2.dp)
                    .clickable(onClick = onOpenTvSwitcher)
                    .padding(start = 9.dp, end = 9.dp, top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    LoeweTvIcon(
                        color = LoeweSilver,
                        modifier = Modifier.size(width = 16.dp, height = 13.dp),
                    )
                    Text(
                        text = tvLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.5.sp,
                        ),
                        color = LoewePlatinum,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "▾",
                    style = MaterialTheme.typography.labelMedium,
                    color = LoeweSilver,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Klickbares Live-Statusfeld oben rechts – bei aktiver DR+-Aufnahme deutlich ROT hervorgehoben
            Row(
                modifier = Modifier
                    .widthIn(min = 78.dp, max = 148.dp)
                    .background(if (isRecording) LoeweRedContainer else LoeweAnthracite, SharpShape)
                    .border(1.dp, if (isRecording) LoeweRed else LoeweHairline, SharpShape)
                    .sl420BottomBar(barColor, if (isRecording) 3.dp else 2.dp)
                    .clickable(onClick = onOpenStatusInfo)
                    .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isRecording) {
                    Canvas(modifier = Modifier.size(7.dp)) {
                        drawCircle(color = LoeweRed)
                    }
                } else {
                    Sl420ConnectionBars(
                        level = uiState.connectionQuality.level,
                        modifier = Modifier.size(width = 14.dp, height = 11.dp),
                    )
                }
                Text(
                    text = if (isRecording) {
                        statusText.removePrefix("●").trim().uppercase()
                    } else {
                        statusText.uppercase()
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isRecording) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.6.sp,
                    ),
                    color = if (isRecording) LoeweFocusWhite else LoewePlatinum,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        HorizontalDivider(color = LoeweHairline, thickness = 1.dp)
    }
}

/**
 * Originalgetreues Reference-85 / SL420 Haupt-Menüband mit einheitlicher Loewe-OS-Icon-Formensprache:
 * - Assist (Fernbedienungs-Icon), Sender (Funkturm-Icon), DR+ / (Uhrsymbol), DLNA (Streaming-Icon),
 *   TV (TV-Icon), Setup (Zahnrad-Icon)
 * - Akzentfarbe liegt ausschließlich auf dem unteren Balken:
 *   weiß (Standard), hellblau (ausgewählt), rot (aktive DR+-Aufnahme).
 */
@Composable
fun LoeweSl420TabBar(
    selectedTab: LoeweMenuTab,
    onSelectTab: (LoeweMenuTab) -> Unit,
    isRecordingActive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val strings = LocalLoeweStrings.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweObsidian),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LoeweMenuTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val isRecTab = tab == LoeweMenuTab.DR_PLUS && isRecordingActive
                val barColor = when {
                    isRecTab -> LoeweRed
                    selected -> LoeweIceBlue
                    else -> LoeweRibbonWhite.copy(alpha = 0.85f)
                }
                val iconColor = if (selected) LoeweFocusWhite else LoeweSilver
                val tabLabel = tab.localizedLabel(strings)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(LoeweAnthracite, SharpShape)
                        .border(1.dp, LoeweHairline, SharpShape)
                        .clickable { onSelectTab(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (tab) {
                            LoeweMenuTab.REMOTE -> LoeweAssistRemoteIcon(
                                color = iconColor,
                                modifier = Modifier.size(width = 12.dp, height = 21.dp),
                            )
                            LoeweMenuTab.CHANNELS -> LoeweChannelLogoTabIcon(
                                color = iconColor,
                                modifier = Modifier.size(width = 21.dp, height = 16.dp),
                            )
                            LoeweMenuTab.DR_PLUS -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                if (isRecTab) {
                                    Canvas(modifier = Modifier.size(4.5.dp)) {
                                        drawCircle(color = LoeweRed)
                                    }
                                    Spacer(modifier = Modifier.width(2.dp))
                                }
                                Text(
                                    text = "$tabLabel /",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        letterSpacing = 0.2.sp,
                                    ),
                                    color = iconColor,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                LoeweClockIcon(
                                    color = iconColor,
                                    modifier = Modifier.size(11.5.dp),
                                )
                            }
                            LoeweMenuTab.DLNA -> LoeweDlnaStreamIcon(
                                color = iconColor,
                                modifier = Modifier.size(width = 21.dp, height = 16.dp),
                            )
                            LoeweMenuTab.TVS -> LoeweTvIcon(
                                color = iconColor,
                                modifier = Modifier.size(width = 21.dp, height = 16.dp),
                            )
                            LoeweMenuTab.SETTINGS -> LoeweGearIcon(
                                color = iconColor,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (selected || isRecTab) 3.dp else 2.dp)
                            .background(barColor),
                    )
                }
            }
        }
        HorizontalDivider(color = LoeweHairline, thickness = 1.dp)
    }
}

/**
 * Geradliniges Unter-Menüband im Reference-85 OSD-Stil:
 * Neutrale dunkle Fläche, weißer Balken unten (inaktiv), hellblauer Balken unten (gewählt),
 * optional roter Balken unten (Aufnahme/Timer).
 */
@Composable
fun Sl420SubTabRibbon(
    items: List<Pair<String, Boolean>>,
    onSelectIndex: (Int) -> Unit,
    recordingIndices: Set<Int> = emptySet(),
    loadingIndices: Set<Int> = emptySet(),
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweObsidian)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEachIndexed { index, (label, selected) ->
            val isRec = index in recordingIndices
            val isLoading = index in loadingIndices
            val barColor = when {
                selected && isRec -> LoeweRed
                selected -> LoeweIceBlue
                isRec -> LoeweRed.copy(alpha = 0.8f)
                isLoading -> LoeweIceBlue.copy(alpha = 0.8f)
                else -> LoeweRibbonWhite.copy(alpha = 0.85f)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .background(LoeweAnthracite, SharpShape)
                    .border(1.dp, LoeweHairline, SharpShape)
                    .clickable { onSelectIndex(index) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (isLoading) {
                        LoeweBuddySpinner(size = 18.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = label.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            letterSpacing = 0.7.sp,
                            lineHeight = 13.sp,
                        ),
                        color = if (selected || isLoading) LoeweFocusWhite else LoeweSilver,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (selected) 3.dp else 2.dp)
                        .background(barColor),
                )
            }
        }
    }
}

/**
 * Geradliniger SL420-Menüpunkt mit horizontalem Balken unten:
 * Neutrale dunkle Fläche, weiße Schrift – ausschließlich der untere Balken trägt die Akzentfarbe
 * (weiß = Standard, hellblau = ausgewählt, rot = Aufnahme/Fehler).
 */
@Composable
fun Sl420MenuRibbonRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean = false,
    isRecording: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val barColor = when {
        isRecording -> LoeweRed
        selected -> LoeweIceBlue
        else -> LoeweRibbonWhite.copy(alpha = 0.85f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweGraphite, SharpShape)
            .border(1.dp, LoeweHairline, SharpShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = if (selected) LoeweFocusWhite else LoewePlatinum,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoeweSilver,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(10.dp))
                trailing()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (selected || isRecording) 3.dp else 2.dp)
                .background(barColor),
        )
    }
}

/**
 * Geradliniges Filter- / Auswahlband im Reference-85 OSD-Stil:
 * Neutrale Fläche, unterer Balken weiß (inaktiv) -> hellblau (gewählt) -> rot (Aufnahme).
 */
@Composable
fun Sl420RibbonChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    isRecording: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val barColor = when {
        isRecording -> LoeweRed
        selected -> LoeweIceBlue
        else -> LoeweRibbonWhite.copy(alpha = 0.85f)
    }
    val barHeight = if (selected) 3.dp else 2.dp
    Box(
        modifier = modifier
            .background(LoeweGraphite, SharpShape)
            .border(1.dp, LoeweHairline, SharpShape)
            .sl420BottomBar(barColor, barHeight)
            .clickable(onClick = onClick)
            .padding(start = 11.dp, end = 11.dp, top = 7.dp, bottom = 7.dp + barHeight),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                letterSpacing = 0.5.sp,
                lineHeight = 13.sp,
            ),
            color = if (selected) LoeweFocusWhite else LoeweSilver,
            textAlign = TextAlign.Center,
            maxLines = 2,
            softWrap = true,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Originalgetreue Loewe OS 4 Checkbox (Reference / Connect Anleitung):
 * Scharfkantiges Quadrat (`0dp`) mit weißem Rahmen und klarem weißen Haken (`✓`) bei Aktivierung.
 */
@Composable
fun Sl420Checkbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") accentColor: Color = LoeweFocusWhite,
    modifier: Modifier = Modifier,
) {
    val borderColor = when {
        !enabled -> LoeweMuted
        checked -> LoeweFocusWhite
        else -> LoeweRibbonWhite.copy(alpha = 0.85f)
    }
    val checkColor = if (enabled) LoeweFocusWhite else LoeweMuted
    Box(
        modifier = modifier
            .size(20.dp)
            .background(LoeweObsidian, SharpShape)
            .border(1.5.dp, borderColor, SharpShape)
            .then(
                if (onCheckedChange != null && enabled) {
                    Modifier.clickable { onCheckedChange(!checked) }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Canvas(modifier = Modifier.size(13.dp)) {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    moveTo(w * 0.12f, h * 0.54f)
                    lineTo(w * 0.40f, h * 0.82f)
                    lineTo(w * 0.90f, h * 0.20f)
                }
                drawPath(
                    path = path,
                    color = checkColor,
                    style = Stroke(
                        width = 2.1.dp.toPx(),
                        cap = StrokeCap.Square,
                        join = StrokeJoin.Miter,
                    ),
                )
            }
        }
    }
}

/**
 * SL420-Optionszeile mit eckiger Checkbox rechts und unterem Balken (weiß -> hellblau bei Aktivierung).
 * Neutrale dunkle Fläche – Akzentfarbe bleibt ausschließlich auf Balken und Checkbox-Füllung.
 */
@Composable
fun Sl420CheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
    accentColor: Color = LoeweIceBlue,
    modifier: Modifier = Modifier,
) {
    val barColor = when {
        !enabled -> LoeweMuted
        checked -> accentColor
        else -> LoeweRibbonWhite.copy(alpha = 0.85f)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweGraphite, SharpShape)
            .border(1.dp, LoeweHairline, SharpShape)
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = if (enabled) LoewePlatinum else LoeweMuted,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweSilver,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Sl420Checkbox(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                accentColor = accentColor,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (checked && enabled) 3.dp else 2.dp)
                .background(barColor),
        )
    }
}

/**
 * Authentischer **Loewe OS 4 (Connect 55)** Schieberegler:
 * Eingelassene dunkle Schiene mit feinem Rahmen, 5-Punkt-Rasterung, satter hellblauer/weißer
 * Fortschrittsbalken und scharfkantiger Loewe-Vertikalmarker. Nutzt internen flüssigen Drag-State,
 * damit auch aufwendige Live-Einstellungen (wie UI-Skalierung) völlig ruckelfrei gleiten.
 */
@Composable
fun Sl420Slider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..100f,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    label: String? = null,
    valueText: String? = null,
    enabled: Boolean = true,
    activeColor: Color = LoeweIceBlue,
    modifier: Modifier = Modifier,
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    var isDragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(value) }
    LaunchedEffect(value, isDragging) {
        if (!isDragging) {
            dragValue = value
        }
    }
    val displayValue = if (isDragging) dragValue else value
    val fraction = ((displayValue - valueRange.start) / span).coerceIn(0f, 1f)
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val currentOnValueChange = androidx.compose.runtime.rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished = androidx.compose.runtime.rememberUpdatedState(onValueChangeFinished)

    fun mapOffsetToValue(xPx: Float): Float {
        val ratio = (xPx / trackWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        return valueRange.start + ratio * span
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (label != null || valueText != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (label != null) {
                    Text(
                        text = label.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                        color = if (enabled) LoeweSilver else LoeweMuted,
                    )
                }
                if (valueText != null) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.8.sp,
                        ),
                        color = if (enabled) LoewePlatinum else LoeweMuted,
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .then(
                    if (enabled) {
                        Modifier
                            .pointerInput(valueRange) {
                                detectTapGestures { offset ->
                                    val next = mapOffsetToValue(offset.x)
                                    dragValue = next
                                    currentOnValueChange.value(next)
                                    currentOnValueChangeFinished.value?.invoke()
                                }
                            }
                            .pointerInput(valueRange) {
                                detectHorizontalDragGestures(
                                    onDragStart = { startOffset ->
                                        isDragging = true
                                        val next = mapOffsetToValue(startOffset.x)
                                        dragValue = next
                                        currentOnValueChange.value(next)
                                    },
                                    onDragEnd = {
                                        isDragging = false
                                        currentOnValueChangeFinished.value?.invoke()
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                        currentOnValueChangeFinished.value?.invoke()
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        val next = mapOffsetToValue(change.position.x)
                                        dragValue = next
                                        currentOnValueChange.value(next)
                                    },
                                )
                            }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerY = size.height / 2f
                val railH = 8.dp.toPx()
                val railTop = centerY - railH / 2f
                val thumbW = 6.dp.toPx()
                val thumbH = 22.dp.toPx()
                val fillX = (size.width * fraction).coerceIn(0f, size.width)

                // Eingelassene dunkle Loewe-OS4-Schiene mit feiner Außenlinie (Connect 55 Standard)
                drawRect(
                    color = LoeweObsidian,
                    topLeft = Offset(0f, railTop),
                    size = Size(size.width, railH),
                )
                drawRect(
                    color = LoeweHairline,
                    topLeft = Offset(0f, railTop),
                    size = Size(size.width, railH),
                    style = Stroke(width = 1.dp.toPx()),
                )
                // Aktiver Fortschrittsbalken sauber in der Schiene
                if (fillX > 1f) {
                    drawRect(
                        color = if (enabled) activeColor else LoeweMuted,
                        topLeft = Offset(1.dp.toPx(), railTop + 1.dp.toPx()),
                        size = Size((fillX - 1.dp.toPx()).coerceAtLeast(0f), (railH - 2.dp.toPx()).coerceAtLeast(2f)),
                    )
                }
                // Feine Loewe OS4 Skalenkerben (25%, 50%, 75%)
                for (tick in listOf(0.25f, 0.5f, 0.75f)) {
                    val tx = size.width * tick
                    drawLine(
                        color = LoeweAnthracite.copy(alpha = 0.85f),
                        start = Offset(tx, railTop),
                        end = Offset(tx, railTop + railH),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                // Präziser, scharfkantiger weißer Loewe-OS4-Vertikalmarker (hervorgehoben beim Ziehen)
                val thumbLeft = (fillX - thumbW / 2f).coerceIn(0f, size.width - thumbW)
                drawRect(
                    color = if (enabled) LoeweFocusWhite else LoeweMuted,
                    topLeft = Offset(thumbLeft, centerY - thumbH / 2f),
                    size = Size(thumbW, thumbH),
                )
                if (isDragging && enabled) {
                    drawRect(
                        color = activeColor,
                        topLeft = Offset(thumbLeft - 1.dp.toPx(), centerY - thumbH / 2f - 1.dp.toPx()),
                        size = Size(thumbW + 2.dp.toPx(), thumbH + 2.dp.toPx()),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                }
            }
        }
    }
}

/**
 * Kompakter app-weiter Aktualisierungs-Button (`↻`) im SL420-Design:
 * ersetzt lange „Aktualisieren“- / „Jetzt messen“-Textbuttons für aufgeräumte Bedienleisten.
 */
@Composable
fun Sl420RefreshIconButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    accentColor: Color = LoeweIceBlue,
    modifier: Modifier = Modifier,
) {
    if (isLoading) {
        Box(
            modifier = modifier
                .widthIn(min = 44.dp)
                .background(LoeweGraphite, SharpShape)
                .border(1.dp, accentColor.copy(alpha = 0.7f), SharpShape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            LoeweBuddySpinner(size = 20.dp)
        }
    } else {
        Sl420SecondaryButton(
            text = "↻",
            enabled = enabled,
            onClick = onClick,
            accentColor = accentColor,
            modifier = modifier.widthIn(min = 44.dp),
        )
    }
}

/**
 * Kompakter, 40 dp hoher SL420-Spracheingabe-Button (bündig mit [Sl420CompactSearchField] &
 * [Sl420RefreshIconButton]) mit geometrischem [LoeweMicIcon] für DR+- und DLNA-Sprachsuche.
 */
@Composable
fun Sl420VoiceMicIconButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    accentColor: Color = LoeweIceBlue,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .height(40.dp)
            .widthIn(min = 44.dp)
            .background(LoeweGraphite, SharpShape)
            .border(1.dp, if (enabled) LoeweHairline else LoeweHairline.copy(alpha = 0.4f), SharpShape)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            LoeweMicIcon(
                color = if (enabled) LoeweFocusWhite else LoeweMuted,
                modifier = Modifier.size(18.dp),
            )
        }
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(2.dp)
                .background(if (enabled) accentColor else LoeweMuted.copy(alpha = 0.4f)),
        )
    }
}

/**
 * Schlankes, 40 dp hohes SL420-Such- und Filterfeld (bündig mit [Sl420RefreshIconButton]),
 * ersetzt hohe Material-3-OutlinedTextFields in kompakten Werkzeugleisten wie dem DR+-Archiv.
 */
@Composable
fun Sl420CompactSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val borderColor = if (focused || value.isNotEmpty()) LoeweFocusWhite else LoeweHairline

    Row(
        modifier = modifier
            .height(40.dp)
            .background(LoeweGraphite, SharpShape)
            .border(1.dp, borderColor, SharpShape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodySmall,
                    color = LoeweMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = LoewePlatinum),
                cursorBrush = SolidColor(LoeweIceBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        if (value.isNotEmpty()) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "✕",
                style = MaterialTheme.typography.labelMedium,
                color = LoeweSilver,
                modifier = Modifier
                    .clickable { onValueChange("") }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * Architektonische SL420-Kachel im Reference-85 OSD-Stil:
 * Neutrale dunkle Fläche, feine Haarlinie, geradliniger Balken unten (weiß / hellblau / rot).
 */
@Composable
fun Sl420Tile(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    isRecording: Boolean = false,
    title: String? = null,
    subtitle: String? = null,
    infoHelp: Pair<String, String>? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val barColor = when {
        isRecording -> LoeweRed
        highlighted -> LoeweIceBlue
        else -> LoeweRibbonWhite.copy(alpha = 0.75f)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = LoeweAnthracite,
        shape = SharpShape,
        border = BorderStroke(1.dp, LoeweHairline),
    ) {
        Column {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
                if (title != null || trailing != null || infoHelp != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (title != null) {
                                Text(
                                    text = title.uppercase(),
                                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.1.sp),
                                    color = LoewePlatinum,
                                )
                            }
                            if (subtitle != null) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LoeweSilver,
                                )
                            }
                        }
                        if (trailing != null || infoHelp != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                trailing?.invoke()
                                if (infoHelp != null) {
                                    Sl420InfoIconButton(
                                        helpTitle = infoHelp.first,
                                        helpBody = infoHelp.second,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = LoeweGraphite, thickness = 1.dp)
                    Spacer(modifier = Modifier.height(12.dp))
                }
                content()
            }
            // Einheitlicher geradliniger Akzentbalken unten
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (highlighted || isRecording) 3.dp else 2.dp)
                    .background(barColor),
            )
        }
    }
}

/**
 * Geradliniges OSD-Badge: neutrale dunkle Fläche, weiße Schrift, Akzent ausschließlich am unteren Balken.
 */
@Composable
fun Sl420Badge(
    text: String,
    accent: Color,
    @Suppress("UNUSED_PARAMETER") container: Color = LoeweGraphite,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(LoeweGraphite, SharpShape)
            .border(1.dp, LoeweHairline, SharpShape)
            .sl420BottomBar(accent, 2.dp)
            .padding(start = 8.dp, end = 8.dp, top = 3.dp, bottom = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp),
            color = LoewePlatinum,
            maxLines = 1,
        )
    }
}

/**
 * Reference-85 OSD-Primärbutton:
 * Neutrale dunkle Fläche, weiße Schrift, hellblauer Balken ausschließlich unten.
 */
@Composable
fun Sl420PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    Sl420BottomBarButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        barColor = LoeweIceBlue,
        barHeightDp = 3,
        leadingIcon = leadingIcon,
        modifier = modifier,
    )
}

/**
 * Reference-85 OSD-Standardbutton:
 * Neutrale dunkle Fläche, weiße Schrift, weißer Balken (bzw. Akzentfarbe) ausschließlich unten.
 */
@Composable
fun Sl420SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = LoeweRibbonWhite,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    Sl420BottomBarButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        barColor = accentColor,
        barHeightDp = if (accentColor == LoeweRed || accentColor == LoeweIceBlue) 3 else 2,
        leadingIcon = leadingIcon,
        modifier = modifier,
    )
}

/**
 * Reference-85 OSD-Aufnahmebutton:
 * Neutrale dunkle Fläche, weiße Schrift, roter Aufnahme-Balken ausschließlich unten.
 */
@Composable
fun Sl420RecordButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    Sl420BottomBarButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        barColor = LoeweRed,
        barHeightDp = 3,
        leadingIcon = leadingIcon,
        modifier = modifier,
    )
}

@Composable
private fun Sl420BottomBarButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    barColor: Color,
    barHeightDp: Int,
    leadingIcon: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val activeBar = if (enabled) barColor else LoeweMuted.copy(alpha = 0.45f)
    Box(
        modifier = modifier
            .heightIn(min = 42.dp)
            .background(if (enabled) LoeweGraphite else LoeweAnthracite, SharpShape)
            .border(1.dp, LoeweHairline, SharpShape)
            .sl420BottomBar(activeBar, barHeightDp.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = (7 + barHeightDp).dp),
        contentAlignment = Alignment.Center,
    ) {
        if (leadingIcon != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                leadingIcon()
                Text(
                    text = text.uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        letterSpacing = 0.55.sp,
                        lineHeight = 14.sp,
                    ),
                    color = if (enabled) LoewePlatinum else LoeweMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = text.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    letterSpacing = 0.55.sp,
                    lineHeight = 14.sp,
                ),
                color = if (enabled) LoewePlatinum else LoeweMuted,
                textAlign = TextAlign.Center,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun Sl420KeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = LoeweSilver,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = LoewePlatinum,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(color = LoeweGraphite.copy(alpha = 0.7f), thickness = 0.5.dp)
    }
}

@Composable
fun Sl420ErrorBanner(
    error: LoeweUiError,
    onDismiss: () -> Unit,
    onOpenDiagnostics: (() -> Unit)? = null,
    onSendWakeOnLan: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalLoeweStrings.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweAnthracite, SharpShape)
            .border(1.dp, LoeweHairline, SharpShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            LoeweBuddyNotificationAvatar(
                mood = LoeweBuddyMood.ERROR,
                size = 50.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = error.actionName?.let { "${strings.ui.errorBannerPrefix} · $it" } ?: strings.ui.errorBannerPrefix,
                        style = MaterialTheme.typography.labelMedium,
                        color = LoewePlatinum,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = strings.close.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweSilver,
                        modifier = Modifier
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = error.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoewePlatinum,
                )
                if (!error.hint.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = error.hint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoeweSilver,
                    )
                }
                if (onSendWakeOnLan != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Sl420SecondaryButton(
                        text = strings.wakeOnLan,
                        onClick = onSendWakeOnLan,
                        accentColor = LoeweAmber,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (onOpenDiagnostics != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.ui.errorInspectRawXml,
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweFocusWhite,
                        modifier = Modifier
                            .clickable(onClick = onOpenDiagnostics)
                            .padding(vertical = 2.dp),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(LoeweRed),
        )
    }
}

@Composable
fun Sl420WakeOnLanBanner(
    macAddress: String,
    onSendWakeOnLan: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalLoeweStrings.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweAnthracite, SharpShape)
            .border(1.dp, LoeweHairline, SharpShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            LoeweBuddyNotificationAvatar(
                mood = LoeweBuddyMood.WARNING,
                size = 48.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.ui.wolBannerTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = LoewePlatinum,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.ui.wolBannerBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoeweSilver,
                )
                if (macAddress.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${strings.ui.wolBannerMacPrefix}: $macAddress",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoewePlatinum,
                    )
                    if (onSendWakeOnLan != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Sl420SecondaryButton(
                            text = strings.wakeOnLan,
                            onClick = onSendWakeOnLan,
                            accentColor = LoeweAmber,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(LoeweAmber),
        )
    }
}

@Composable
fun Sl420InfoBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    autoDismissMs: Long = 10_000L,
    moodOverride: LoeweBuddyMood? = null,
) {
    val mood = moodOverride ?: remember(message) { classifyLoeweBuddyMood(message) }
    val isRecordNotice = message.startsWith("●") || message.contains("Aufnahme", ignoreCase = true)
    val barColor = when {
        mood == LoeweBuddyMood.ERROR -> LoeweRed
        mood == LoeweBuddyMood.WARNING -> LoeweAmber
        isRecordNotice && mood != LoeweBuddyMood.SUCCESS -> LoeweRed
        mood == LoeweBuddyMood.WORKING -> LoeweIceBlue
        else -> LoeweEmerald
    }
    val categoryLabel = when (mood) {
        LoeweBuddyMood.ERROR -> "FEHLER"
        LoeweBuddyMood.WARNING -> "HINWEIS"
        LoeweBuddyMood.WORKING -> "IN ARBEIT"
        LoeweBuddyMood.SUCCESS -> "OK"
    }
    val progress = remember(message) { Animatable(0f) }

    LaunchedEffect(message, autoDismissMs) {
        if (autoDismissMs > 0L) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = autoDismissMs.toInt().coerceAtLeast(500),
                    easing = LinearEasing,
                ),
            )
            onDismiss()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweAnthracite, SharpShape)
            .border(1.dp, LoeweHairline, SharpShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LoeweBuddyNotificationAvatar(
                mood = mood,
                size = 48.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = categoryLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = barColor,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoewePlatinum,
                )
            }
            Text(
                text = "OK",
                style = MaterialTheme.typography.labelSmall,
                color = LoewePlatinum,
                modifier = Modifier
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        // Aufsteigender 10-Sekunden-Quittierungsbalken entlang der Unterkante
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(LoeweGraphite),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                    .height(3.dp)
                    .background(barColor),
            )
        }
    }
}

/**
 * Schwebendes Benachrichtigungs-**Popup** über der gesamten App (inkl. offener Dialoge):
 * zeigt Info-, Fehler- und Netzwerk-Hinweise mit animiertem **Loewe Buddy** an, passt sich
 * per `statusBarsPadding()` sauber an Skalierung/Querformat an und lässt sich per Wischgeste
 * (links/rechts wegwischen) oder Tipp auf OK schließen.
 */
@Composable
fun Sl420NotificationPopupHost(
    infoMessage: String?,
    onDismissInfo: () -> Unit,
    error: LoeweUiError? = null,
    onDismissError: () -> Unit = {},
    onOpenDiagnostics: (() -> Unit)? = null,
    onSendWakeOnLan: (() -> Unit)? = null,
    showLocalNetworkPermissionBanner: Boolean = false,
    onRequestLocalNetworkPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
) {
    val hasContent = !infoMessage.isNullOrBlank() || error != null || showLocalNetworkPermissionBanner
    if (!hasContent) return

    Popup(
        alignment = Alignment.TopCenter,
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            clippingEnabled = true,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 56.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showLocalNetworkPermissionBanner) {
                Box(modifier = Modifier.shadow(12.dp, SharpShape)) {
                    Sl420LocalNetworkPermissionBanner(
                        onRequestPermission = onRequestLocalNetworkPermission,
                        onOpenSettings = onOpenAppSettings,
                    )
                }
            }
            if (error != null) {
                SwipeDismissNotificationBox(
                    key = error.message,
                    onDismiss = onDismissError,
                ) {
                    Sl420ErrorBanner(
                        error = error,
                        onDismiss = onDismissError,
                        onOpenDiagnostics = onOpenDiagnostics,
                        onSendWakeOnLan = onSendWakeOnLan,
                    )
                }
            }
            if (!infoMessage.isNullOrBlank()) {
                SwipeDismissNotificationBox(
                    key = infoMessage,
                    onDismiss = onDismissInfo,
                ) {
                    Sl420InfoBanner(
                        message = infoMessage,
                        onDismiss = onDismissInfo,
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipeDismissNotificationBox(
    key: Any,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    var dragOffsetPx by remember(key) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 88.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(dragOffsetPx.toInt(), 0) }
            .shadow(12.dp, SharpShape)
            .pointerInput(key) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (kotlin.math.abs(dragOffsetPx) >= dismissThresholdPx) {
                            onDismiss()
                        } else {
                            dragOffsetPx = 0f
                        }
                    },
                    onDragCancel = { dragOffsetPx = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        dragOffsetPx += dragAmount
                    },
                )
            },
    ) {
        content()
    }
}

/**
 * Kompakte SL420-Speicherkapazitätsanzeige für die interne **DR+-Festplatte**
 * (Belegt / Frei in GB, Prozentbalken, Anzahl Aufnahmen & Gesamtlaufzeit).
 */
@Composable
fun Sl420DrPlusHddCapacityBar(
    storage: DrPlusStorageInfo,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    nestedInCard: Boolean = false,
) {
    val barColor = when {
        storage.usedFraction >= 0.90f -> LoeweRed
        storage.usedFraction >= 0.75f -> LoeweAmber
        else -> LoeweIceBlue
    }
    val usedText = String.format(java.util.Locale.GERMANY, "%.1f GB", storage.usedGb)
    val freeText = String.format(java.util.Locale.GERMANY, "%.0f GB", storage.freeGb)
    val totalText = if (storage.totalGb >= 1000.0) {
        String.format(java.util.Locale.GERMANY, "%.1f TB", storage.totalGb / 1000.0)
    } else {
        String.format(java.util.Locale.GERMANY, "%.0f GB", storage.totalGb)
    }
    val hoursText = if (storage.totalDurationSeconds > 0L) {
        val h = storage.totalDurationSeconds / 3600L
        val m = (storage.totalDurationSeconds % 3600L) / 60L
        if (h > 0L) "${h}h ${m}m" else "${m} min"
    } else {
        null
    }

    val containerBg = if (nestedInCard) LoeweObsidian.copy(alpha = 0.65f) else LoeweGraphite
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(containerBg, SharpShape)
            .then(
                if (nestedInCard) Modifier else Modifier.border(1.dp, LoeweHairline, SharpShape),
            )
            .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (compact) "DR+ HDD" else "DR+ FESTPLATTE",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.7.sp,
                ),
                color = LoewePlatinum,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${storage.usedPercent}%",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = barColor,
            )
        }
        Text(
            text = "$usedText / $totalText · $freeText frei",
            style = MaterialTheme.typography.labelSmall,
            color = LoewePlatinum.copy(alpha = 0.92f),
            maxLines = 2,
            softWrap = true,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 3.dp else 4.dp)
                .background(LoeweObsidian),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(storage.usedFraction.coerceIn(0.02f, 1f))
                    .height(if (compact) 3.dp else 4.dp)
                    .background(barColor),
            )
        }
        if (!compact) {
            val metaLine = buildList {
                add("${storage.recordingCount} Aufnahmen")
                if (hoursText != null) add("Gesamtdauer $hoursText")
                if (!storage.isExactHardwareQuota) add("Basis: 1 TB DR+ HDD")
            }.joinToString(" · ")
            Text(
                text = metaLine,
                style = MaterialTheme.typography.labelSmall,
                color = LoeweSilver,
            )
        }
    }
}

@Composable
fun Sl420TvSwitcherDialog(
    profiles: List<LoeweTvProfile>,
    activeTvId: String?,
    onSelectTv: (String) -> Unit,
    onAddTv: (name: String, ip: String) -> Unit,
    onDiscoverTvs: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showAddForm by rememberSaveable { mutableStateOf(profiles.isEmpty()) }
    var newName by rememberSaveable { mutableStateOf("") }
    var newIp by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = SharpShape,
        title = {
            val strings = LocalLoeweStrings.current
            Text(
                text = if (showAddForm) strings.tvsAddDialogTitle else strings.ui.tvSwitcherTitle,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            val strings = LocalLoeweStrings.current
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!showAddForm) {
                    profiles.forEach { profile ->
                        val isSelected = profile.id == activeTvId
                        Sl420MenuRibbonRow(
                            title = profile.displayName,
                            subtitle = listOfNotNull(
                                profile.ip.takeIf { it.isNotBlank() },
                                profile.serialNumber.takeIf { it.isNotBlank() }?.let { "SN $it" },
                            ).joinToString(" · "),
                            selected = isSelected,
                            onClick = {
                                onSelectTv(profile.id)
                                onDismiss()
                            },
                            trailing = {
                                Sl420Checkbox(checked = isSelected)
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Sl420SecondaryButton(
                            text = strings.ui.tvSwitcherAddNew,
                            onClick = { showAddForm = true },
                            modifier = Modifier.weight(1f),
                        )
                        Sl420SecondaryButton(
                            text = strings.ui.tvSwitcherLanScan,
                            onClick = {
                                onDismiss()
                                onDiscoverTvs()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    val colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LoeweIceBlue,
                        unfocusedBorderColor = LoeweHairline,
                        focusedTextColor = LoewePlatinum,
                        unfocusedTextColor = LoewePlatinum,
                        focusedContainerColor = LoeweGraphite,
                        unfocusedContainerColor = LoeweGraphite,
                    )
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(strings.ui.tvFieldModelRoomLabel) },
                        singleLine = true,
                        shape = SharpShape,
                        colors = colors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newIp,
                        onValueChange = { newIp = it },
                        label = { Text(strings.ui.tvFieldIpExampleLabel) },
                        singleLine = true,
                        shape = SharpShape,
                        colors = colors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            val strings = LocalLoeweStrings.current
            if (showAddForm) {
                Sl420PrimaryButton(
                    text = strings.save,
                    enabled = newIp.isNotBlank(),
                    onClick = {
                        onAddTv(newName, newIp)
                        onDismiss()
                    },
                )
            }
        },
        dismissButton = {
            val strings = LocalLoeweStrings.current
            Sl420SecondaryButton(
                text = strings.close,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
fun Sl420LocalNetworkPermissionBanner(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalLoeweStrings.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweAnthracite, SharpShape)
            .border(1.dp, LoeweHairline, SharpShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            LoeweBuddyNotificationAvatar(
                mood = LoeweBuddyMood.WARNING,
                size = 48.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ANDROID 17 · ${strings.ui.localNetPermTitle}",
                    style = MaterialTheme.typography.labelMedium,
                    color = LoewePlatinum,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.ui.localNetPermBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoeweSilver,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sl420PrimaryButton(
                        text = strings.ui.localNetPermGrant,
                        onClick = onRequestPermission,
                        modifier = Modifier.weight(1f),
                    )
                    Sl420SecondaryButton(
                        text = strings.ui.localNetPermAppSettings,
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(LoeweAmber),
        )
    }
}

@Composable
fun pairingStatusColors(status: AccessStatus?): Pair<Color, Color> = when (status) {
    AccessStatus.ACCEPTED -> LoeweIceBlue to LoeweGraphite
    AccessStatus.PENDING -> LoeweAmber to LoeweGraphite
    AccessStatus.DENIED, AccessStatus.FULL -> LoeweRed to LoeweGraphite
    AccessStatus.UNKNOWN, null -> LoeweRibbonWhite to LoeweGraphite
}

/**
 * Minimalistisches Loewe-OS-Icon einer Assist-Fernbedienung (gleiche Strich-Formensprache wie das Zahnrad).
 */
@Composable
fun LoeweAssistRemoteIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokePx = 1.35.dp.toPx()
        // Schlankes Gehäuse der Loewe Assist
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.08f, h * 0.04f),
            size = Size(w * 0.84f, h * 0.92f),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
            style = Stroke(width = strokePx),
        )
        // Power-Punkt oben rechts
        drawCircle(
            color = color,
            radius = (w * 0.09f).coerceAtLeast(1.dp.toPx()),
            center = Offset(w * 0.66f, h * 0.17f),
        )
        // Ziffernblock-Linien
        drawLine(
            color = color.copy(alpha = 0.85f),
            start = Offset(w * 0.28f, h * 0.31f),
            end = Offset(w * 0.72f, h * 0.31f),
            strokeWidth = 1.1.dp.toPx(),
        )
        drawLine(
            color = color.copy(alpha = 0.85f),
            start = Offset(w * 0.28f, h * 0.42f),
            end = Offset(w * 0.72f, h * 0.42f),
            strokeWidth = 1.1.dp.toPx(),
        )
        // Zentrale runde Assist-Navigationswippe
        drawCircle(
            color = color,
            radius = w * 0.25f,
            center = Offset(w * 0.50f, h * 0.63f),
            style = Stroke(width = 1.2.dp.toPx()),
        )
        drawCircle(
            color = color,
            radius = (w * 0.07f).coerceAtLeast(0.9.dp.toPx()),
            center = Offset(w * 0.50f, h * 0.63f),
        )
        // Player-Zeile unten
        drawLine(
            color = color.copy(alpha = 0.8f),
            start = Offset(w * 0.28f, h * 0.83f),
            end = Offset(w * 0.72f, h * 0.83f),
            strokeWidth = 1.1.dp.toPx(),
        )
    }
}

/**
 * Minimalistisches Loewe-OS-Funkturm-Icon (Sendemast + symmetrische Funkwellen)
 * im identischen Linien-Stil für den Sender-Reiter.
 */
@Composable
fun LoeweChannelLogoTabIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.50f
        val tipY = h * 0.24f
        val strokePx = 1.35.dp.toPx()
        val waveStrokePx = 1.15.dp.toPx()

        // Sendespitze (Punkt)
        drawCircle(
            color = color,
            radius = 1.5.dp.toPx(),
            center = Offset(cx, tipY),
        )

        // Schlanker Gittermast (A-Form)
        drawLine(
            color = color,
            start = Offset(cx, tipY + 1.2.dp.toPx()),
            end = Offset(w * 0.34f, h * 0.94f),
            strokeWidth = strokePx,
            cap = StrokeCap.Square,
        )
        drawLine(
            color = color,
            start = Offset(cx, tipY + 1.2.dp.toPx()),
            end = Offset(w * 0.66f, h * 0.94f),
            strokeWidth = strokePx,
            cap = StrokeCap.Square,
        )
        // Querverstrebungen im Mast
        drawLine(
            color = color.copy(alpha = 0.85f),
            start = Offset(w * 0.42f, h * 0.58f),
            end = Offset(w * 0.58f, h * 0.58f),
            strokeWidth = 1.1.dp.toPx(),
        )
        drawLine(
            color = color.copy(alpha = 0.85f),
            start = Offset(w * 0.37f, h * 0.78f),
            end = Offset(w * 0.63f, h * 0.78f),
            strokeWidth = 1.1.dp.toPx(),
        )

        // Innere Funkwellen links & rechts
        val innerR = minOf(w, h) * 0.26f
        drawArc(
            color = color,
            startAngle = 145f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(cx - innerR, tipY - innerR),
            size = Size(innerR * 2f, innerR * 2f),
            style = Stroke(width = waveStrokePx, cap = StrokeCap.Round),
        )
        drawArc(
            color = color,
            startAngle = -35f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(cx - innerR, tipY - innerR),
            size = Size(innerR * 2f, innerR * 2f),
            style = Stroke(width = waveStrokePx, cap = StrokeCap.Round),
        )

        // Äußere Funkwellen links & rechts
        val outerR = minOf(w, h) * 0.44f
        drawArc(
            color = color.copy(alpha = 0.78f),
            startAngle = 148f,
            sweepAngle = 64f,
            useCenter = false,
            topLeft = Offset(cx - outerR, tipY - outerR),
            size = Size(outerR * 2f, outerR * 2f),
            style = Stroke(width = waveStrokePx, cap = StrokeCap.Round),
        )
        drawArc(
            color = color.copy(alpha = 0.78f),
            startAngle = -32f,
            sweepAngle = 64f,
            useCenter = false,
            topLeft = Offset(cx - outerR, tipY - outerR),
            size = Size(outerR * 2f, outerR * 2f),
            style = Stroke(width = waveStrokePx, cap = StrokeCap.Round),
        )
    }
}

/**
 * SL420 DR+-Wiedergabebalken mit exakter aktueller Position (live fortgeschrieben während PLAY),
 * Restzeit und Gesamtdauer.
 */
@Composable
fun Sl420DrPlusProgressBar(
    positionSeconds: Long?,
    positionCapturedAtMs: Long,
    durationSeconds: Long?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    if (positionSeconds == null && (durationSeconds == null || durationSeconds <= 0L)) return

    var elapsedSinceCaptureSec by remember(positionSeconds, positionCapturedAtMs, isPlaying) {
        mutableStateOf(
            if (isPlaying && positionCapturedAtMs > 0L) {
                ((System.currentTimeMillis() - positionCapturedAtMs) / 1_000L).coerceAtLeast(0L)
            } else {
                0L
            },
        )
    }

    LaunchedEffect(positionSeconds, positionCapturedAtMs, isPlaying) {
        if (!isPlaying || positionSeconds == null) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(1_000L)
            if (positionCapturedAtMs > 0L) {
                elapsedSinceCaptureSec = ((System.currentTimeMillis() - positionCapturedAtMs) / 1_000L).coerceAtLeast(0L)
            } else {
                elapsedSinceCaptureSec += 1L
            }
        }
    }

    val safeDuration = durationSeconds?.takeIf { it > 0L }
    val livePos = positionSeconds?.let { base ->
        val raw = (base + elapsedSinceCaptureSec).coerceAtLeast(0L)
        if (safeDuration != null) raw.coerceAtMost(safeDuration) else raw
    }
    val fraction = if (livePos != null && safeDuration != null && safeDuration > 0L) {
        (livePos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (fraction != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(LoeweObsidian, SharpShape)
                    .border(1.dp, LoeweHairline, SharpShape),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(5.dp)
                        .background(LoeweIceBlue),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = livePos?.let { formatDrPlaybackTimestamp(it) } ?: "—",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = LoewePlatinum,
            )
            if (livePos != null && safeDuration != null && safeDuration >= livePos) {
                Text(
                    text = "-${formatDrPlaybackTimestamp(safeDuration - livePos)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                )
            }
            Text(
                text = safeDuration?.let { formatDrPlaybackTimestamp(it) } ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = LoeweSilver,
            )
        }
    }
}

fun formatDrPlaybackTimestamp(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return if (h > 0L) {
        String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", m, s)
    }
}

/**
 * Minimalistisches Loewe-OS-TV-Icon (geradliniges Display, Loewe-Auge und feiner Tischfuß).
 */
@Composable
fun LoeweTvIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokePx = 1.35.dp.toPx()
        // Geradliniges TV-Panel
        drawRect(
            color = color,
            topLeft = Offset(w * 0.06f, h * 0.08f),
            size = Size(w * 0.88f, h * 0.64f),
            style = Stroke(width = strokePx),
        )
        // Feines zentrales Loewe-Auge unter dem Display
        drawCircle(
            color = color,
            radius = (h * 0.065f).coerceAtLeast(1.dp.toPx()),
            center = Offset(w * 0.50f, h * 0.72f),
        )
        // Zentraler Hals & Tischfuß
        drawLine(
            color = color,
            start = Offset(w * 0.50f, h * 0.72f),
            end = Offset(w * 0.50f, h * 0.92f),
            strokeWidth = strokePx,
        )
        drawLine(
            color = color,
            start = Offset(w * 0.28f, h * 0.92f),
            end = Offset(w * 0.72f, h * 0.92f),
            strokeWidth = strokePx,
            cap = StrokeCap.Square,
        )
    }
}

/**
 * Minimalistisches Loewe-OS-Uhr-/Timer-Symbol im einheitlichen Linien-Stil für den Reiter „DR+ / 🕒“.
 */
@Composable
fun LoeweClockIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = minOf(size.width, size.height) * 0.44f
        val strokePx = 1.2.dp.toPx()
        // Rundes Zifferblatt
        drawCircle(
            color = color,
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = strokePx),
        )
        // Minutenzeiger (12 Uhr)
        drawLine(
            color = color,
            start = Offset(cx, cy),
            end = Offset(cx, cy - r * 0.58f),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
        // Stundenzeiger (~3:30 Uhr)
        drawLine(
            color = color,
            start = Offset(cx, cy),
            end = Offset(cx + r * 0.45f, cy + r * 0.16f),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
        // Zentrale Zeigerachse
        drawCircle(
            color = color,
            radius = 0.85.dp.toPx(),
            center = Offset(cx, cy),
        )
    }
}

/**
 * Minimalistisches Loewe-os4 „Bild aus“-Symbol (scharfkantiger TV-Rahmen mit diagonalem Trennstrich).
 */
@Composable
fun LoeweScreenOffIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokePx = 1.35.dp.toPx()
        // Scharfkantiger TV-Bildschirmrahmen
        drawRect(
            color = color,
            topLeft = Offset(w * 0.08f, h * 0.14f),
            size = Size(w * 0.84f, h * 0.58f),
            style = Stroke(width = strokePx),
        )
        // Minimalistischer Standfuß
        drawLine(
            color = color,
            start = Offset(w * 0.32f, h * 0.86f),
            end = Offset(w * 0.68f, h * 0.86f),
            strokeWidth = strokePx,
            cap = StrokeCap.Square,
        )
        // Diagonaler „Bild aus“-Schnitt
        drawLine(
            color = color,
            start = Offset(w * 0.12f, h * 0.82f),
            end = Offset(w * 0.88f, h * 0.08f),
            strokeWidth = strokePx * 1.15f,
            cap = StrokeCap.Square,
        )
    }
}

/**
 * Minimalistisches Loewe-os4 Sleep-Timer-Symbol (geometrische Sichel + Zeiger-Akzent in Haarlinie).
 */
@Composable
fun LoeweSleepMoonIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokePx = 1.35.dp.toPx()
        // Präziser äußerer Dreiviertel-Bogen (Sleep-/Timer-Bogen)
        drawArc(
            color = color,
            startAngle = 28f,
            sweepAngle = 250f,
            useCenter = false,
            topLeft = Offset(w * 0.12f, h * 0.12f),
            size = Size(w * 0.76f, h * 0.76f),
            style = Stroke(width = strokePx, cap = StrokeCap.Square),
        )
        // Innerer Gegenschwung (geometrische Mondsichel)
        drawArc(
            color = color,
            startAngle = 115f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.34f, h * 0.16f),
            size = Size(w * 0.54f, h * 0.54f),
            style = Stroke(width = strokePx * 0.9f, cap = StrokeCap.Square),
        )
        // Kleines präzises Zeit-Kreuz oben rechts
        drawLine(
            color = color,
            start = Offset(w * 0.74f, h * 0.14f),
            end = Offset(w * 0.74f, h * 0.30f),
            strokeWidth = strokePx * 0.85f,
        )
        drawLine(
            color = color,
            start = Offset(w * 0.66f, h * 0.22f),
            end = Offset(w * 0.82f, h * 0.22f),
            strokeWidth = strokePx * 0.85f,
        )
    }
}

/**
 * Minimalistisches Loewe-os4 Mikrofon-Symbol für Sprachbefehle (Gemini / Android-Spracherkennung).
 */
@Composable
fun LoeweMicIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokePx = 1.35.dp.toPx()
        // Mikrofon-Kapsel (schmale geometrische Kapsel)
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.34f, h * 0.10f),
            size = Size(w * 0.32f, h * 0.44f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.16f, w * 0.16f),
            style = Stroke(width = strokePx),
        )
        // Haltebogen unten
        drawArc(
            color = color,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.20f, h * 0.28f),
            size = Size(w * 0.60f, h * 0.42f),
            style = Stroke(width = strokePx, cap = StrokeCap.Square),
        )
        // Standfuß
        drawLine(
            color = color,
            start = Offset(w * 0.50f, h * 0.70f),
            end = Offset(w * 0.50f, h * 0.88f),
            strokeWidth = strokePx,
        )
        drawLine(
            color = color,
            start = Offset(w * 0.30f, h * 0.88f),
            end = Offset(w * 0.70f, h * 0.88f),
            strokeWidth = strokePx,
            cap = StrokeCap.Square,
        )
    }
}

/**
 * Minimalistisches Loewe-os4 Teilen-Symbol (3 Knoten mit feinen Verbindungslinien).
 */
@Composable
fun LoeweShareLinkIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokePx = 1.25.dp.toPx()
        val r = minOf(w, h) * 0.12f
        val left = Offset(w * 0.24f, h * 0.50f)
        val topRight = Offset(w * 0.76f, h * 0.22f)
        val botRight = Offset(w * 0.76f, h * 0.78f)
        drawLine(color = color, start = left, end = topRight, strokeWidth = strokePx)
        drawLine(color = color, start = left, end = botRight, strokeWidth = strokePx)
        drawCircle(color = color, radius = r, center = left)
        drawCircle(color = color, radius = r, center = topRight)
        drawCircle(color = color, radius = r, center = botRight)
    }
}

/**
 * Ikonisches Loewe-OS-Streaming-/DLNA-Symbol (geradliniges Display-Fenster mit Ausstrahlungs-Wellen
 * unten links und dezentem Play-Dreieck) in identischer Formensprache wie die übrigen Tab-Icons.
 */
@Composable
fun LoeweDlnaStreamIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokePx = 1.35.dp.toPx()
        val waveStrokePx = 1.15.dp.toPx()

        // Geradliniger Streaming-Rahmen (unten links offen für die Funk-/Stream-Wellen)
        val framePath = Path().apply {
            moveTo(w * 0.06f, h * 0.36f)
            lineTo(w * 0.06f, h * 0.08f)
            lineTo(w * 0.94f, h * 0.08f)
            lineTo(w * 0.94f, h * 0.90f)
            lineTo(w * 0.54f, h * 0.90f)
        }
        drawPath(
            path = framePath,
            color = color,
            style = Stroke(
                width = strokePx,
                cap = StrokeCap.Square,
                join = StrokeJoin.Miter,
            ),
        )

        // Streaming-Wellen unten links (Ursprungspunkt + zwei konzentrische Bögen)
        val originX = w * 0.06f
        val originY = h * 0.90f
        drawCircle(
            color = color,
            radius = 1.35.dp.toPx(),
            center = Offset(originX + 1.35.dp.toPx(), originY - 1.35.dp.toPx()),
        )
        val innerR = h * 0.28f
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(originX - innerR, originY - innerR),
            size = Size(innerR * 2f, innerR * 2f),
            style = Stroke(width = waveStrokePx, cap = StrokeCap.Round),
        )
        val outerR = h * 0.50f
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(originX - outerR, originY - outerR),
            size = Size(outerR * 2f, outerR * 2f),
            style = Stroke(width = waveStrokePx, cap = StrokeCap.Round),
        )

        // Feines Play-Symbol im Display-Bereich rechts
        val playPath = Path().apply {
            moveTo(w * 0.56f, h * 0.31f)
            lineTo(w * 0.56f, h * 0.65f)
            lineTo(w * 0.78f, h * 0.48f)
            close()
        }
        drawPath(
            path = playPath,
            color = color,
        )
    }
}

/**
 * Kleiner, dezenter (i)-Hilfe-Button im Loewe-OS-Stil, der ein kompaktes Anleitungs-Popup öffnet.
 */
@Composable
fun Sl420InfoIconButton(
    helpTitle: String,
    helpBody: String,
    modifier: Modifier = Modifier,
) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    val strings = LocalLoeweStrings.current

    Box(
        modifier = modifier
            .size(26.dp)
            .clickable { showDialog = true },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val r = minOf(size.width, size.height) * 0.46f
            val strokePx = 1.2.dp.toPx()
            drawCircle(
                color = LoeweIceBlue,
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = strokePx),
            )
            // i-Punkt
            drawCircle(
                color = LoeweFocusWhite,
                radius = 1.05.dp.toPx(),
                center = Offset(cx, size.height * 0.30f),
            )
            // i-Stamm
            drawLine(
                color = LoeweFocusWhite,
                start = Offset(cx, size.height * 0.46f),
                end = Offset(cx, size.height * 0.74f),
                strokeWidth = 1.35.dp.toPx(),
                cap = StrokeCap.Square,
            )
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            containerColor = LoeweAnthracite,
            titleContentColor = LoewePlatinum,
            textContentColor = LoeweSilver,
            shape = SharpShape,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LoeweBuddyNotificationAvatar(
                            mood = LoeweBuddyMood.WARNING,
                            size = 42.dp,
                        )
                        Text(
                            text = helpTitle.uppercase(),
                            style = MaterialTheme.typography.titleSmall.copy(letterSpacing = 0.8.sp),
                            color = LoewePlatinum,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(LoeweAmber),
                    )
                }
            },
            text = {
                Text(
                    text = helpBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoeweSilver,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Sl420PrimaryButton(
                    text = strings.close,
                    onClick = { showDialog = false },
                )
            },
        )
    }
}

/**
 * Horizontal scrollbare Auswahlzeile mit klar sichtbarem Überlauf-Indikator (`‹` / `›` + Kantenverlauf),
 * damit bei vielen Einträgen (z. B. DLNA-Quellen/Renderer) sofort erkennbar ist, dass rechts weitere
 * Elemente verfügbar sind.
 */
@Composable
fun Sl420HorizontalScrollableRow(
    scrollState: ScrollState = rememberScrollState(),
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val canLeft = scrollState.canScrollBackward
    val canRight = scrollState.canScrollForward

    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(
                    start = if (canLeft) 24.dp else 0.dp,
                    end = if (canRight) 32.dp else 8.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )

        if (canLeft) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(26.dp)
                    .height(34.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(LoeweAnthracite, LoeweAnthracite.copy(alpha = 0.88f), Color.Transparent),
                        ),
                    )
                    .clickable {
                        scope.launch {
                            scrollState.animateScrollTo((scrollState.value - 240).coerceAtLeast(0))
                        }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "‹",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LoeweIceBlue,
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
        }

        if (canRight) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(30.dp)
                    .height(34.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, LoeweAnthracite.copy(alpha = 0.90f), LoeweAnthracite),
                        ),
                    )
                    .clickable {
                        scope.launch {
                            scrollState.animateScrollTo((scrollState.value + 240).coerceAtMost(scrollState.maxValue))
                        }
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = "›",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LoeweIceBlue,
                    modifier = Modifier.padding(end = 3.dp),
                )
            }
        }
    }
}

/**
 * Minimalistisches Loewe-OS-Zahnrad-Symbol (8 Zähne + Innenring) für den kompakten Setup-Tab.
 */
@Composable
fun LoeweGearIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val radius = minOf(size.width, size.height) * 0.5f
        val outerR = radius * 0.94f
        val baseR = radius * 0.66f
        val innerHoleR = radius * 0.30f
        val strokePx = (radius * 0.22f).coerceAtLeast(1.4.dp.toPx())

        // 8 präzise Zähne rund um den Ring
        for (i in 0 until 8) {
            val angleRad = Math.toRadians(i * 45.0)
            val cosA = kotlin.math.cos(angleRad).toFloat()
            val sinA = kotlin.math.sin(angleRad).toFloat()
            drawLine(
                color = color,
                start = Offset(cx + cosA * baseR, cy + sinA * baseR),
                end = Offset(cx + cosA * outerR, cy + sinA * outerR),
                strokeWidth = strokePx,
                cap = StrokeCap.Butt,
            )
        }
        // Zahnrad-Ring
        drawCircle(
            color = color,
            radius = radius * 0.58f,
            center = Offset(cx, cy),
            style = Stroke(width = (radius * 0.24f).coerceAtLeast(1.5.dp.toPx())),
        )
        // Zentrale Bohrung (durch Aussparung des Rings sichtbar, feiner Innenkontrast)
        drawCircle(
            color = LoeweAnthracite,
            radius = innerHoleR,
            center = Offset(cx, cy),
        )
    }
}

/**
 * Einheitliches Loewe-Assist Stumm-Symbol (weißer Lautsprecher + schräger Durchstrich),
 * konsistent verwendet auf der Assist-Seite und in der DLNA-Steuerung.
 */
@Composable
fun LoeweMuteIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val speakerPath = Path().apply {
            moveTo(w * 0.14f, h * 0.36f)
            lineTo(w * 0.38f, h * 0.36f)
            lineTo(w * 0.66f, h * 0.16f)
            lineTo(w * 0.66f, h * 0.84f)
            lineTo(w * 0.38f, h * 0.64f)
            lineTo(w * 0.14f, h * 0.64f)
            close()
        }
        drawPath(path = speakerPath, color = color)
        drawLine(
            color = color,
            start = Offset(w * 0.18f, h * 0.14f),
            end = Offset(w * 0.86f, h * 0.86f),
            strokeWidth = 1.8.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/**
 * 4-stufige Signal-/Verbindungsqualitätsbalken im schlichten Loewe SL420-OSD-Design.
 */
@Composable
fun Sl420ConnectionBars(
    level: ConnectionQualityLevel,
    modifier: Modifier = Modifier,
) {
    val activeBars = when (level) {
        ConnectionQualityLevel.EXCELLENT -> 4
        ConnectionQualityLevel.GOOD -> 3
        ConnectionQualityLevel.FAIR -> 2
        ConnectionQualityLevel.POOR -> 1
        ConnectionQualityLevel.OFFLINE, ConnectionQualityLevel.UNKNOWN -> 0
    }
    val activeColor = when (level) {
        ConnectionQualityLevel.EXCELLENT -> LoeweEmerald
        ConnectionQualityLevel.GOOD -> LoeweIceBlue
        ConnectionQualityLevel.FAIR -> LoeweAmber
        ConnectionQualityLevel.POOR -> LoeweRed
        ConnectionQualityLevel.OFFLINE -> LoeweRed
        ConnectionQualityLevel.UNKNOWN -> LoeweSilver
    }
    Canvas(modifier = modifier) {
        val bars = 4
        val gap = size.width * 0.10f
        val barW = (size.width - gap * (bars - 1)) / bars
        for (i in 0 until bars) {
            val hFrac = (i + 1) / bars.toFloat()
            val barH = size.height * (0.28f + 0.72f * hFrac)
            val left = i * (barW + gap)
            val top = size.height - barH
            drawRect(
                color = if (i < activeBars) activeColor else LoeweHairline,
                topLeft = Offset(left, top),
                size = Size(barW, barH),
            )
        }
    }
}

private val STATUS_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.GERMAN)

/**
 * Kompaktes Loewe OS 4 / SL420 Info-Popup beim Antippen des Statusfelds oben rechts:
 * Zeigt Verbindungsqualität (Latenz, Signalbalken, Protokoll, Timeouts) sowie den aktuellen
 * Betriebszustand des ausgewählten TVs inkl. Direktmessung.
 */
@Composable
fun Sl420TvStatusInfoDialog(
    uiState: LoeweRemoteUiState,
    onMeasureNow: () -> Unit,
    onLoadTvExtras: () -> Unit = {},
    onUpdateTvSetting: (name: String, value: String, label: String?) -> Unit = { _, _, _ -> },
    onCycleAudioTrack: (Int) -> Unit = {},
    onToggleSubtitleTrack: () -> Unit = {},
    onSyncMobileRecordingFromTv: () -> Unit = {},
    onSendOsdMessage: (text: String, isTimeout: Boolean, selectors: List<String>) -> Unit = { _, _, _ -> },
    onClosePip: () -> Unit = {},
    onTriggerAudioOnly: (() -> Unit)? = null,
    onOpenTvTimerMenu: (() -> Unit)? = null,
    onStartSleepTimer: ((Int) -> Unit)? = null,
    onCancelSleepTimer: (() -> Unit)? = null,
    onFollowMeToTarget: ((de.loewe.remote.data.network.DlnaDevice) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val devInfo = uiState.effectiveDeviceInfo
    val status = uiState.currentStatus
    val quality = uiState.connectionQuality
    val activeProfileId = uiState.settings.activeTvId ?: devInfo.ip
    val reachability = uiState.reachabilityFor(activeProfileId)
    val supportsSoapExtras = uiState.canControlTv &&
        !devInfo.chassis.equals("MB180", ignoreCase = true) &&
        uiState.chassisCapabilities.supportsLegacySoapApi
    var selectedPopupTab by rememberSaveable { mutableStateOf(0) } // 0 = Status, 1 = Steuerung & OSD
    var osdDraftText by rememberSaveable { mutableStateOf("") }
    var osdWithTimeout by rememberSaveable { mutableStateOf(true) }
    var osdYesNoMode by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(supportsSoapExtras, devInfo.ip) {
        if (supportsSoapExtras) {
            onLoadTvExtras()
        }
    }

    val (qualityLabel, qualityColor) = when (quality.level) {
        ConnectionQualityLevel.EXCELLENT -> strings.statusPopupQualityExcellent to LoeweEmerald
        ConnectionQualityLevel.GOOD -> strings.statusPopupQualityGood to LoeweIceBlue
        ConnectionQualityLevel.FAIR -> strings.statusPopupQualityFair to LoeweAmber
        ConnectionQualityLevel.POOR -> strings.statusPopupQualityPoor to LoeweRed
        ConnectionQualityLevel.OFFLINE -> strings.statusPopupQualityOffline to LoeweRed
        ConnectionQualityLevel.UNKNOWN -> strings.statusPopupQualityUnknown to LoeweSilver
    }

    val isRecording = uiState.isDrPlusRecordingActive
    val activeRecTimers = uiState.activeRecordingTimers
    val opMode = uiState.operatingMode

    val playbackTitle = uiState.currentPlaybackDisplayTitle
    val tvOperatingLabel = when (opMode) {
        TvOperatingMode.DR_RECORDING -> strings.statusRecording
        TvOperatingMode.DR_TIMESHIFT -> strings.drTimeshiftActive
        TvOperatingMode.DR_PLAYBACK -> playbackTitle?.let { "▶ $it" } ?: strings.statusDrPlaybackActive
        TvOperatingMode.DLNA_PLAYBACK -> playbackTitle?.let { "▶ DLNA · $it" } ?: "▶ DLNA"
        TvOperatingMode.RADIO -> playbackTitle?.let { "♪ $it" } ?: strings.ui.statusRadio
        TvOperatingMode.TV_LIVE -> playbackTitle ?: strings.statusTvOn
        TvOperatingMode.DLNA_READY -> "${strings.ui.statusDlnaReady} · ${strings.tvStatusReady}"
        TvOperatingMode.STANDBY -> strings.statusStandby
        TvOperatingMode.WAKING -> reachability?.label?.ifBlank { null } ?: "WOL…"
        TvOperatingMode.UNREACHABLE -> strings.ui.statusUnreachable
        TvOperatingMode.UNKNOWN -> strings.statusPopupQualityUnknown
    }
    val opBadgeAccent = when (opMode) {
        TvOperatingMode.DR_RECORDING, TvOperatingMode.UNREACHABLE -> LoeweRed
        TvOperatingMode.STANDBY -> LoeweAmber
        TvOperatingMode.RADIO -> LoeweEmerald
        TvOperatingMode.DLNA_READY, TvOperatingMode.DLNA_PLAYBACK, TvOperatingMode.TV_LIVE, TvOperatingMode.DR_PLAYBACK,
        TvOperatingMode.DR_TIMESHIFT, TvOperatingMode.WAKING -> LoeweIceBlue
        TvOperatingMode.UNKNOWN -> qualityColor
    }

    val pairingLabel = when {
        devInfo.chassis.equals("MB180", ignoreCase = true) -> "DLNA / MediaHome (MB180)"
        uiState.pairingStatus == AccessStatus.ACCEPTED -> strings.statusPaired
        uiState.pairingStatus == AccessStatus.PENDING -> strings.statusPending
        uiState.pairingStatus == AccessStatus.DENIED -> "DENIED"
        uiState.pairingStatus == AccessStatus.FULL -> "FULL"
        uiState.canControlTv -> strings.statusPaired
        else -> strings.statusUnpaired
    }

    val lastCheckedText = remember(quality.lastCheckedAtMs) {
        if (quality.lastCheckedAtMs > 0L) {
            runCatching {
                Instant.ofEpochMilli(quality.lastCheckedAtMs)
                    .atZone(ZoneId.systemDefault())
                    .format(STATUS_TIME_FMT)
            }.getOrNull() ?: "—"
        } else {
            "—"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = SharpShape,
        title = {
            val statusBuddyMood = when {
                opMode == TvOperatingMode.UNREACHABLE || quality.level == ConnectionQualityLevel.OFFLINE -> LoeweBuddyMood.ERROR
                quality.isMeasuring || opMode == TvOperatingMode.WAKING || isRecording -> LoeweBuddyMood.WORKING
                opMode == TvOperatingMode.STANDBY || opMode == TvOperatingMode.UNKNOWN -> LoeweBuddyMood.WARNING
                else -> LoeweBuddyMood.SUCCESS
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LoeweBuddyNotificationAvatar(
                        mood = statusBuddyMood,
                        size = 38.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = devInfo.modelName.uppercase(),
                            style = MaterialTheme.typography.titleMedium.copy(lineHeight = 19.sp),
                            color = LoewePlatinum,
                            maxLines = 2,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = strings.statusPopupTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = LoeweSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Sl420Badge(
                                text = tvOperatingLabel,
                                accent = opBadgeAccent,
                                container = if (isRecording) LoeweRedContainer else LoeweGraphite,
                            )
                        }
                    }
                }
                if (supportsSoapExtras) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Sl420RibbonChip(
                            label = strings.ui.statusTabOverview,
                            selected = selectedPopupTab == 0,
                            onClick = { selectedPopupTab = 0 },
                            modifier = Modifier.weight(1f),
                        )
                        Sl420RibbonChip(
                            label = strings.ui.statusTabControlOsd,
                            selected = selectedPopupTab == 1,
                            onClick = {
                                selectedPopupTab = 1
                                if (uiState.tvSystemSettings == null) onLoadTvExtras()
                            },
                            modifier = Modifier.weight(1.35f),
                        )
                    }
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
                if (quality.isMeasuring || uiState.isLoadingTvExtras) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = if (isRecording) LoeweRed else LoeweIceBlue,
                        trackColor = LoeweGraphite,
                    )
                }

                if (selectedPopupTab == 0 || !supportsSoapExtras) {

                // 0. Prominente rote DR+-Aufnahme-Karte, sobald eine Aufnahme auf dem TV läuft
                if (isRecording) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LoeweRedContainer, SharpShape)
                            .border(1.dp, LoeweRed, SharpShape),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Canvas(modifier = Modifier.size(8.dp)) {
                                        drawCircle(color = LoeweRed)
                                    }
                                    Text(
                                        text = strings.statusPopupRecordingBannerTitle,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp,
                                        ),
                                        color = LoeweFocusWhite,
                                    )
                                }
                                Sl420Badge("● REC", LoeweRed, LoeweAnthracite)
                            }
                            HorizontalDivider(color = LoeweRed.copy(alpha = 0.5f))
                            if (activeRecTimers.isNotEmpty()) {
                                activeRecTimers.forEach { recTimer ->
                                    val recTitle = recTimer.title.ifBlank { "DR+" }
                                    val recChannel = recTimer.channelName.takeIf { it.isNotBlank() }
                                    val recTime = formatRecordingTimerSpan(
                                        recTimer.startTimeEpochSeconds,
                                        recTimer.endTimeEpochSeconds,
                                    )
                                    Text(
                                        text = recTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                        color = LoeweFocusWhite,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = listOfNotNull(recChannel, recTime).joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LoewePlatinum,
                                        )
                                    }
                                }
                            } else {
                                val fallbackTitle = listOfNotNull(
                                    status?.serviceName?.takeIf { it.isNotBlank() },
                                    status?.currentEventTitle?.takeIf { it.isNotBlank() },
                                ).joinToString(" · ")
                                Text(
                                    text = fallbackTitle.ifBlank { strings.statusPopupRecordingFallbackSubtitle },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LoeweFocusWhite,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(LoeweRed),
                        )
                    }
                }

                // 1. Verbindungsqualität-Karte
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, SharpShape)
                        .border(1.dp, LoeweHairline, SharpShape),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = strings.statusPopupConnectionQuality.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                color = LoeweSilver,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Sl420ConnectionBars(
                                    level = quality.level,
                                    modifier = Modifier.size(width = 18.dp, height = 14.dp),
                                )
                                Text(
                                    text = qualityLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LoewePlatinum,
                                )
                            }
                        }
                        HorizontalDivider(color = LoeweHairline)
                        Sl420KeyValueRow(
                            label = strings.statusPopupLatency,
                            value = quality.latencyMs?.let { "$it ms" } ?: "—",
                        )
                        Sl420KeyValueRow(
                            label = "IP / Port",
                            value = if (devInfo.ip.isNotBlank()) {
                                if (devInfo.chassis.equals("MB180", ignoreCase = true)) {
                                    "${devInfo.ip} (LAN/DLNA)"
                                } else {
                                    "${devInfo.ip}:${LoeweSoapConfig.DEFAULT_PORT} (${uiState.httpProtocol.wireValue})"
                                }
                            } else {
                                "—"
                            },
                        )
                        Sl420KeyValueRow(
                            label = strings.statusPopupTimeouts,
                            value = uiState.consecutiveTimeouts.toString(),
                        )
                        Sl420KeyValueRow(
                            label = strings.statusPopupLastChecked,
                            value = lastCheckedText,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(qualityColor),
                    )
                }

                // 1b. Aktive DR+-Wiedergabe-Karte (wenn gerade eine DR+-Aufnahme läuft)
                if (status?.isDrPlusPlaybackActive == true) {
                    val trackUri = status.drPlusTrackUri.orEmpty()
                    val matchedArchive = uiState.drPlusArchive.items.firstOrNull { rec ->
                        (trackUri.isNotBlank() && rec.uuid.isNotBlank() && trackUri.contains(rec.uuid, ignoreCase = true)) ||
                            (!status.locator.isNullOrBlank() && rec.locator.equals(status.locator, ignoreCase = true)) ||
                            (!status.currentEventTitle.isNullOrBlank() && rec.caption.equals(status.currentEventTitle, ignoreCase = true))
                    }
                    val drTitle = status.currentEventTitle?.takeIf { it.isNotBlank() }
                        ?: matchedArchive?.caption?.takeIf { it.isNotBlank() }
                        ?: status.serviceName?.takeIf { it.isNotBlank() }
                        ?: strings.statusDrPlaybackActive
                    val drDurationSec = status.currentEventDurationSeconds ?: matchedArchive?.durationSeconds
                    val drDurationLabel = drDurationSec?.takeIf { it > 0L }?.let { sec ->
                        val h = sec / 3600L
                        val m = (sec % 3600L) / 60L
                        if (h > 0L) "${h}h ${m}m" else "${m} min"
                    }
                    val drChannel = matchedArchive?.channelName?.takeIf { it.isNotBlank() }
                        ?: status.serviceName?.takeIf { it.isNotBlank() && !it.equals(drTitle, ignoreCase = true) }
                    val drInfo = status.currentEventExtendedInfo?.takeIf { it.isNotBlank() }
                        ?: matchedArchive?.description?.takeIf { it.isNotBlank() }
                        ?: matchedArchive?.subtitle?.takeIf { it.isNotBlank() }
                    val isPlayingSpeed = status.hdrSpeed.trim().lowercase().let { it.isBlank() || it == "play" || it == "normal" }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LoeweGraphite, SharpShape)
                            .border(1.dp, LoeweIceBlue.copy(alpha = 0.65f), SharpShape),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (status.isTimeshiftPlayback) strings.drTimeshiftActive else strings.drNowPlayingTitle,
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                    color = LoeweIceBlue,
                                )
                                Sl420Badge(text = status.drPlusSpeedLabel, accent = LoeweIceBlue)
                            }
                            HorizontalDivider(color = LoeweHairline)
                            Text(
                                text = drTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = LoewePlatinum,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = listOfNotNull(
                                drChannel,
                                matchedArchive?.folder?.takeIf { it.isNotBlank() },
                                drDurationLabel,
                            ).joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LoeweSilver,
                                )
                            }
                            Sl420DrPlusProgressBar(
                                positionSeconds = status.drPlusPositionSeconds,
                                positionCapturedAtMs = status.drPlusPositionCapturedAtMs,
                                durationSeconds = drDurationSec,
                                isPlaying = isPlayingSpeed,
                            )
                            if (!drInfo.isNullOrBlank()) {
                                Text(
                                    text = drInfo,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LoeweSilver,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(LoeweIceBlue),
                        )
                    }
                }

                // 2. Aktueller TV-Status-Karte
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, SharpShape)
                        .border(1.dp, LoeweHairline, SharpShape),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = strings.statusPopupTvStatus.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                            color = LoeweSilver,
                        )
                        HorizontalDivider(color = LoeweHairline)
                        val serviceName = uiState.currentPlaybackDisplayTitle
                            ?: status?.serviceName?.takeIf { it.isNotBlank() }
                        val statusModeText = if (
                            serviceName != null &&
                            tvOperatingLabel.equals(serviceName, ignoreCase = true)
                        ) {
                            when (opMode) {
                                TvOperatingMode.RADIO -> strings.ui.statusRadio
                                TvOperatingMode.DR_PLAYBACK -> strings.statusDrPlaybackActive
                                TvOperatingMode.DLNA_PLAYBACK -> strings.ui.statusDlnaReady
                                TvOperatingMode.DR_TIMESHIFT -> strings.ui.statusTimeshift
                                else -> strings.statusTvOn
                            }
                        } else {
                            tvOperatingLabel
                        }
                        Sl420KeyValueRow(label = "Status", value = statusModeText)
                        Sl420KeyValueRow(label = "Pairing", value = pairingLabel)
                        if (serviceName != null && !serviceName.equals(statusModeText, ignoreCase = true)) {
                            Sl420KeyValueRow(label = strings.statusPopupChannel, value = serviceName)
                        }
                        val eventTitle = status?.currentEventTitle?.takeIf { it.isNotBlank() }
                        if (eventTitle != null) {
                            Sl420KeyValueRow(label = strings.statusPopupProgram, value = eventTitle)
                        }
                        val volValue = status?.volume ?: uiState.volumes?.masterVolume
                        val muted = status?.isMuted ?: uiState.volumes?.isMuted
                        if (volValue != null || muted != null) {
                            val volLabel = buildString {
                                if (volValue != null) append("$volValue%")
                                if (muted == true) {
                                    if (isNotEmpty()) append(" · ")
                                    append("MUTE")
                                }
                            }
                            Sl420KeyValueRow(label = strings.statusPopupVolume, value = volLabel)
                        }
                        Sl420KeyValueRow(
                            label = strings.statusPopupDrRecording,
                            value = if (isRecording) {
                                strings.statusPopupActive
                            } else {
                                strings.statusPopupInactive
                            },
                        )
                        val dlnaPlay = uiState.effectiveDlnaPlayback
                        if (dlnaPlay != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(LoeweObsidian, SharpShape)
                                    .border(1.dp, LoeweIceBlue.copy(alpha = 0.7f), SharpShape)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "▶ DLNA-WIEDERGABE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                    ),
                                    color = LoeweIceBlue,
                                )
                                if (dlnaPlay.currentTrackTitle.isNotBlank()) {
                                    Text(
                                        text = dlnaPlay.currentTrackTitle,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = LoewePlatinum,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                val timeMeta = listOfNotNull(
                                    dlnaPlay.transportState.takeIf { it.isNotBlank() },
                                    listOf(dlnaPlay.relTime, dlnaPlay.trackDuration)
                                        .filter { it.isNotBlank() && it != "0:00:00" && it != "00:00:00" }
                                        .joinToString(" / ")
                                        .takeIf { it.isNotBlank() },
                                ).joinToString(" · ")
                                if (timeMeta.isNotBlank()) {
                                    Text(
                                        text = timeMeta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LoeweSilver,
                                    )
                                }
                            }
                        }

                        uiState.drPlusStorageInfo?.let { hdd ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Sl420DrPlusHddCapacityBar(storage = hdd, nestedInCard = true)
                        }
                        if (devInfo.chassis.isNotBlank()) {
                            Sl420KeyValueRow(
                                label = "Chassis / SW",
                                value = listOfNotNull(
                                    devInfo.chassis.takeIf { it.isNotBlank() },
                                    devInfo.swVersion.takeIf { it.isNotBlank() },
                                ).joinToString(" · "),
                            )
                        }
                        if (devInfo.macAddress.isNotBlank()) {
                            Sl420KeyValueRow(label = "MAC", value = devInfo.macAddress)
                        }
                        if (status?.systemLocked == true) {
                            Sl420KeyValueRow(label = "Kindersicherung", value = "Gesperrt (SystemLocked)")
                        }
                        uiState.activePipDisplayName?.let { pipLabel ->
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(LoeweObsidian, SharpShape)
                                    .border(1.dp, LoeweAmber.copy(alpha = 0.75f), SharpShape)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "PIP (BILD-IN-BILD)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LoeweAmber,
                                    )
                                    Text(
                                        text = pipLabel,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = LoewePlatinum,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (uiState.isPipBlockedByDlna) {
                                        Text(
                                            text = "Erst nach Ende der DLNA-Wiedergabe schließbar",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LoeweAmber,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Sl420SecondaryButton(
                                    text = "PIP aus",
                                    accentColor = LoeweAmber,
                                    enabled = !uiState.isPipBlockedByDlna,
                                    onClick = onClosePip,
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(if (isRecording) LoeweRed else LoeweIceBlue),
                    )
                }
                } else {
                // Tab 1: TV-STEUERUNG, OSD & FEATURES (Remote API v1.0.47 – sofort oben sichtbar, ruhiger Rahmen)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LoeweGraphite, SharpShape),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                                // 3a. Testfeature: OSD-Nachricht direkt an den TV senden (nur nach Secret-Options-Freigabe)
                                if (uiState.settings.secretOptionsUnlocked) {
                                    Text(
                                        text = "${strings.ui.statusOsdSectionTitle} (TESTFEATURE)",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                                        color = LoeweSilver,
                                    )
                                    Sl420CompactSearchField(
                                        value = osdDraftText,
                                        onValueChange = { osdDraftText = it },
                                        placeholder = strings.ui.statusOsdPlaceholder,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    // Entschlackt: Checkbox "Auto-Ausblenden" sauber auf eigener Zeile ohne redundantes "Ja / Nein" daneben
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { osdWithTimeout = !osdWithTimeout }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = strings.ui.statusOsdAutoHide,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LoewePlatinum,
                                        )
                                        Sl420Checkbox(checked = osdWithTimeout)
                                    }
                                    // TV-Bestätigungstasten separat und eindeutig als Auswahlchips (OK vs. Ja / Nein)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Sl420RibbonChip(
                                            label = "OK",
                                            selected = !osdYesNoMode,
                                            onClick = { osdYesNoMode = false },
                                            modifier = Modifier.weight(1f),
                                        )
                                        Sl420RibbonChip(
                                            label = strings.ui.statusOsdYesNo,
                                            selected = osdYesNoMode,
                                            onClick = { osdYesNoMode = true },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    Sl420PrimaryButton(
                                        text = strings.ui.statusOsdSendButton,
                                        enabled = osdDraftText.isNotBlank(),
                                        onClick = {
                                            val selectors = if (osdYesNoMode) listOf("Yes", "No", "Escape") else listOf("OK", "Escape")
                                            onSendOsdMessage(osdDraftText.trim(), osdWithTimeout, selectors)
                                            osdDraftText = ""
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    uiState.lastOsdMessageStatus?.let { osdStatus ->
                                        Text(
                                            text = osdStatus,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LoeweIceBlue,
                                        )
                                    }
                                }

                                // 3b. Live-TV-Einstellungen (GetSettings / SetSetting)
                                val tvSet = uiState.tvSystemSettings
                                if (tvSet != null) {
                                    HorizontalDivider(color = LoeweHairline)
                                    Text(
                                        text = strings.ui.statusLiveSettingsTitle,
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                                        color = LoeweSilver,
                                    )
                                    val toggleItems = listOfNotNull(
                                        tvSet.wolEnable?.let { Triple("WolEnable", "Wake-on-LAN am TV", it) },
                                        tvSet.wolInteractive?.let { Triple("WolInteractive", "WOL direkt einschalten (TV an)", it) },
                                        tvSet.streamingShareServer?.let { Triple("StreamingShareServer", "DR+ Streaming-Server", it) },
                                        tvSet.rendererState?.let { Triple("RendererState", "DLNA / UPnP Renderer", it) },
                                        tvSet.multiroomActive?.let { Triple("MultiroomActive", "Multiroom", it) },
                                    )
                                    toggleItems.forEach { (key, label, currentVal) ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onUpdateTvSetting(key, if (currentVal) "0" else "1", label)
                                                }
                                                .padding(vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = LoewePlatinum,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Sl420Checkbox(checked = currentVal)
                                        }
                                    }

                                    // Ton- & Untertitelspur direkt umschalten
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        val audioIdx = tvSet.tvServiceAudioIndex ?: 0
                                        val subIdx = tvSet.tvServiceSubtitleIndex ?: -1
                                        Sl420SecondaryButton(
                                            text = "Tonspur #$audioIdx ▸",
                                            onClick = { onCycleAudioTrack(1) },
                                            modifier = Modifier.weight(1f),
                                        )
                                        Sl420SecondaryButton(
                                            text = if (subIdx >= 0) "UT: Ein (#$subIdx)" else "UT: Aus",
                                            onClick = onToggleSubtitleTrack,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }

                                    // Mobile Recording E-Mail/PIN aus TV übernehmen (präziser Button + lesbare Zeile)
                                    if (!tvSet.remoteRecEmail.isNullOrBlank() || !tvSet.remoteRecPin.isNullOrBlank()) {
                                        Sl420KeyValueRow(
                                            label = "Mobile Recording (TV)",
                                            value = tvSet.remoteRecEmail?.takeIf { it.isNotBlank() } ?: "PIN hinterlegt",
                                        )
                                        Sl420SecondaryButton(
                                            text = "Mobile Recording übernehmen",
                                            onClick = onSyncMobileRecordingFromTv,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }

                                // 3c. Speicher-Volumes & Kindersicherung
                                if (uiState.tvStorageVolumes.isNotEmpty()) {
                                    HorizontalDivider(color = LoeweHairline)
                                    Text(
                                        text = "${strings.ui.statusStorageVolumesTitle} (${uiState.tvStorageVolumes.size})",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                                        color = LoeweSilver,
                                    )
                                    uiState.tvStorageVolumes.take(6).forEach { vol ->
                                        val tag = when {
                                            vol.isPvrArchive && vol.isExternal -> "USB DR+"
                                            vol.isPvrArchive -> "DR+ PVR"
                                            vol.isNetwork -> "Netzwerk"
                                            vol.isExternal -> "USB"
                                            else -> "System"
                                        }
                                        Sl420KeyValueRow(label = vol.displayName, value = tag)
                                    }
                                }

                                uiState.tvParentalLock?.let { pl ->
                                    HorizontalDivider(color = LoeweHairline)
                                    val lockSummary = when {
                                        pl.lockAll -> "Komplett gesperrt"
                                        pl.lockAllDaily -> "Tägliche Sperre aktiv"
                                        pl.lockAgeRelated -> "FSK ab ${pl.lockAge}"
                                        else -> "Aus (FSK ${pl.lockAge})"
                                    }
                                    Sl420KeyValueRow(label = strings.ui.statusParentalLockLabel, value = lockSummary)
                                }

                                // 3d. Freigeschaltete Loewe Feature-Upgrades (GetFeature)
                                val enabledFeatures = uiState.tvFeatures.filter { it.isEnabled }
                                if (enabledFeatures.isNotEmpty()) {
                                    HorizontalDivider(color = LoeweHairline)
                                    Text(
                                        text = "${strings.ui.statusActiveFeaturesTitle} (${enabledFeatures.size})",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                                        color = LoeweSilver,
                                    )
                                    Text(
                                        text = enabledFeatures.joinToString(" · ") { it.name },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LoewePlatinum,
                                    )
                                }

                                // 3e. v1.6.0 Audio-Only & echtes TV-Sleep-Timer-Makro
                                if (onTriggerAudioOnly != null || onStartSleepTimer != null) {
                                    HorizontalDivider(color = LoeweHairline)
                                    Text(
                                        text = "AUDIO-ONLY & TV-SLEEP-TIMER",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                                        color = LoeweSilver,
                                    )
                                    if (onTriggerAudioOnly != null) {
                                        Sl420SecondaryButton(
                                            text = "Bild aus / Audio-Only",
                                            accentColor = LoeweEmerald,
                                            leadingIcon = {
                                                LoeweScreenOffIcon(
                                                    color = LoeweEmerald,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            },
                                            onClick = onTriggerAudioOnly,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    if (onOpenTvTimerMenu != null) {
                                        Sl420SecondaryButton(
                                            text = "TV-Timer-Menü öffnen",
                                            accentColor = LoeweIceBlue,
                                            leadingIcon = {
                                                LoeweClockIcon(
                                                    color = LoeweIceBlue,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            },
                                            onClick = {
                                                onOpenTvTimerMenu()
                                                onDismiss()
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    if (onStartSleepTimer != null) {
                                        Text(
                                            text = "TV-Sleep-Timer direkt setzen (Makro):",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LoeweSilver,
                                        )
                                        Sl420HorizontalScrollableRow {
                                            listOf(15, 30, 45, 60, 90, 120).forEach { m ->
                                                Sl420RibbonChip(
                                                    label = "${m} min",
                                                    selected = uiState.sleepTimerTotalMinutes == m,
                                                    onClick = { onStartSleepTimer(m) },
                                                )
                                            }
                                        }
                                        if (onCancelSleepTimer != null) {
                                            Sl420SecondaryButton(
                                                text = "TV-Sleep-Timer löschen (Aus)",
                                                accentColor = LoeweRed,
                                                onClick = onCancelSleepTimer,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }
                                }

                                // 3f. v1.7.0 Follow-Me 1-Tap Schnellübergabe (Multiroom)
                                val followMeTargets = uiState.dlnaDevices.filter {
                                    it.isMediaRenderer && !it.ip.equals(devInfo.ip, ignoreCase = true)
                                }
                                if (onFollowMeToTarget != null && followMeTargets.isNotEmpty()) {
                                    HorizontalDivider(color = LoeweHairline)
                                    Text(
                                        text = "FOLLOW ME · SCHNELLÜBERGABE (${followMeTargets.size})",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                                        color = LoeweIceBlue,
                                    )
                                    Sl420HorizontalScrollableRow {
                                        followMeTargets.forEach { target ->
                                            Sl420RibbonChip(
                                                label = "▶ ${target.friendlyName}",
                                                selected = false,
                                                onClick = {
                                                    onFollowMeToTarget(target)
                                                    onDismiss()
                                                },
                                            )
                                        }
                                    }
                                }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(LoeweIceBlue),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Sl420RefreshIconButton(
                enabled = devInfo.ip.isNotBlank(),
                isLoading = quality.isMeasuring || uiState.isLoadingTvExtras,
                onClick = {
                    onMeasureNow()
                    if (supportsSoapExtras) onLoadTvExtras()
                },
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

/**
 * SL420-Bestätigungsdialog für Wake-on-LAN:
 * Fragt ab, ob der TV nach erkannter Erreichbarkeit (+10 Sek. Wartezeit) direkt eingeschaltet werden soll
 * oder im Netzwerk-Bereitschaftsmodus (Standby) verbleiben soll.
 */
@Composable
fun Sl420WolConfirmDialog(
    tvName: String,
    onConfirmPowerOn: () -> Unit,
    onConfirmStandbyOnly: () -> Unit,
    onConfirmHeadlessStreaming: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = SharpShape,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LoeweBuddyNotificationAvatar(
                    mood = LoeweBuddyMood.WARNING,
                    size = 42.dp,
                )
                Text(
                    text = "${strings.wolConfirmTitle} · ${tvName.uppercase()}",
                    style = MaterialTheme.typography.titleMedium,
                    color = LoewePlatinum,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.wolConfirmQuestion,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = LoewePlatinum,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, SharpShape)
                        .border(1.dp, LoeweHairline, SharpShape)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "• ${strings.wolConfirmHintYes}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweIceBlue,
                    )
                    Text(
                        text = "• ${strings.wolConfirmHintNo}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweSilver,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sl420PrimaryButton(
                        text = strings.wolConfirmYesPowerOn,
                        onClick = onConfirmPowerOn,
                        modifier = Modifier.weight(1f),
                    )
                    Sl420SecondaryButton(
                        text = strings.wolConfirmNoStandby,
                        accentColor = LoeweRibbonWhite,
                        onClick = onConfirmStandbyOnly,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (onConfirmHeadlessStreaming != null) {
                    Sl420SecondaryButton(
                        text = "▶ Streaming-Modus (Bild aus → Handy)",
                        accentColor = LoeweEmerald,
                        onClick = onConfirmHeadlessStreaming,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Sl420SecondaryButton(
                text = strings.cancel,
                onClick = onDismiss,
            )
        },
    )
}

private val RECORDING_SPAN_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Verbindliches Erststart-Popup zur Unabhängigkeit von Loewe Buddy gegenüber der
 * Loewe Technology GmbH. Kann weder über Zurück noch durch Antippen außerhalb geschlossen
 * werden, sondern ausschließlich über die Schaltfläche „Habe ich verstanden“.
 */
@Composable
fun Sl420IndependenceDisclaimerDialog(
    language: LoeweAppLanguage,
    onAccept: () -> Unit,
) {
    val (title, badge, body, trademarkNote, buttonLabel) = when (language) {
        LoeweAppLanguage.DE -> DisclaimerTexts(
            title = "UNABHÄNGIGE COMMUNITY-APP",
            badge = "WICHTIGER HINWEIS",
            body = "Loewe Buddy ist ein unabhängiges, privates Community-Projekt und steht in keiner geschäftlichen, vertraglichen oder offiziellen Verbindung zur Loewe Technology GmbH.",
            trademarkNote = "Alle genannten Marken-, Produkt- und Modellnamen (z. B. Loewe, Assist, Assist Media, Assist Easy, DR+) sind Eigentum der jeweiligen Rechteinhaber und dienen ausschließlich der Beschreibung der Kompatibilität mit deinen eigenen Geräten im Heimnetz.",
            buttonLabel = "Habe ich verstanden",
        )
        LoeweAppLanguage.EN -> DisclaimerTexts(
            title = "INDEPENDENT COMMUNITY APP",
            badge = "IMPORTANT NOTICE",
            body = "Loewe Buddy is an independent, private community project and is not affiliated with, endorsed by, or officially connected to Loewe Technology GmbH.",
            trademarkNote = "All brand, product, and model names mentioned (e.g. Loewe, Assist, Assist Media, Assist Easy, DR+) are the property of their respective owners and are used solely to describe compatibility with your own devices on your home network.",
            buttonLabel = "I understand",
        )
        LoeweAppLanguage.ES -> DisclaimerTexts(
            title = "APP INDEPENDIENTE DE LA COMUNIDAD",
            badge = "AVISO IMPORTANTE",
            body = "Loewe Buddy es un proyecto comunitario independiente y no tiene ninguna relación comercial, contractual ni oficial con Loewe Technology GmbH.",
            trademarkNote = "Todas las marcas y nombres de productos mencionados (p. ej. Loewe, Assist, Assist Media, Assist Easy, DR+) pertenecen a sus respectivos propietarios y solo describen la compatibilidad en tu red doméstica.",
            buttonLabel = "Lo he entendido",
        )
        LoeweAppLanguage.FR -> DisclaimerTexts(
            title = "APPLICATION INDÉPENDANTE",
            badge = "AVIS IMPORTANT",
            body = "Loewe Buddy est un projet communautaire indépendant, sans aucun lien commercial, contractuel ou officiel avec Loewe Technology GmbH.",
            trademarkNote = "Toutes les marques et noms de produits cités (ex. Loewe, Assist, Assist Media, Assist Easy, DR+) appartiennent à leurs propriétaires respectifs et servent uniquement à décrire la compatibilité sur votre réseau local.",
            buttonLabel = "J'ai compris",
        )
        LoeweAppLanguage.IT -> DisclaimerTexts(
            title = "APP INDIPENDENTE DELLA COMMUNITY",
            badge = "AVVISO IMPORTANTE",
            body = "Loewe Buddy è un progetto comunitario indipendente e non ha alcun legame commerciale, contrattuale o ufficiale con Loewe Technology GmbH.",
            trademarkNote = "Tutti i marchi e i nomi di prodotti citati (es. Loewe, Assist, Assist Media, Assist Easy, DR+) appartengono ai rispettivi proprietari e servono esclusivamente a descrivere la compatibilità nella rete domestica.",
            buttonLabel = "Ho capito",
        )
        LoeweAppLanguage.NL -> DisclaimerTexts(
            title = "ONAFHANKELIJKE COMMUNITY-APP",
            badge = "BELANGRIJKE MEDEDELING",
            body = "Loewe Buddy is een onafhankelijk, particulier communityproject en heeft geen zakelijke, contractuele of officiële band met Loewe Technology GmbH.",
            trademarkNote = "Alle genoemde merk-, product- en modelnamen (bijv. Loewe, Assist, Assist Media, Assist Easy, DR+) zijn eigendom van hun respectieve eigenaren en dienen uitsluitend om de compatibiliteit in je thuisnetwerk aan te geven.",
            buttonLabel = "Ik heb het begrepen",
        )
        LoeweAppLanguage.JA -> DisclaimerTexts(
            title = "非公式・独立コミュニティアプリ",
            badge = "重要なお知らせ",
            body = "Loewe Buddy は独立したコミュニティプロジェクトであり、Loewe Technology GmbH とは一切の提携・公式関係がありません。",
            trademarkNote = "記載されているすべてのブランド名・製品名（Loewe、Assist、Assist Media、Assist Easy、DR+ 等）は各権利者に帰属し、ご自宅のネットワーク上の対応機器を示す目的でのみ使用しています。",
            buttonLabel = "理解しました",
        )
    }

    AlertDialog(
        onDismissRequest = { /* Pflichthinweis – nur per Bestätigung schließbar */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        containerColor = LoeweAnthracite,
        shape = SharpShape,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    LoeweBuddyNotificationAvatar(
                        mood = LoeweBuddyMood.WARNING,
                        size = 44.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Sl420Badge(
                            text = badge,
                            accent = LoeweAmber,
                            container = LoeweGraphite,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LoewePlatinum,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(LoeweIceBlue),
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LoewePlatinum,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoeweGraphite, SharpShape)
                        .border(1.dp, LoeweHairline, SharpShape)
                        .padding(10.dp),
                ) {
                    Text(
                        text = trademarkNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = LoeweSilver,
                    )
                }
            }
        },
        confirmButton = {
            Sl420PrimaryButton(
                text = buttonLabel,
                onClick = onAccept,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

private data class DisclaimerTexts(
    val title: String,
    val badge: String,
    val body: String,
    val trademarkNote: String,
    val buttonLabel: String,
)

private fun formatRecordingTimerSpan(startEpoch: Long?, endEpoch: Long?): String? {
    val zone = ZoneId.systemDefault()
    val startStr = startEpoch?.takeIf { it > 0L }?.let {
        runCatching { Instant.ofEpochSecond(it).atZone(zone).format(RECORDING_SPAN_TIME_FMT) }.getOrNull()
    }
    val endStr = endEpoch?.takeIf { it > 0L }?.let {
        runCatching { Instant.ofEpochSecond(it).atZone(zone).format(RECORDING_SPAN_TIME_FMT) }.getOrNull()
    }
    return when {
        startStr != null && endStr != null -> "$startStr – $endStr"
        startStr != null -> startStr
        else -> null
    }
}
