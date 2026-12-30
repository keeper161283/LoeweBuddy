package de.loewe.remote.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.epg.MobileRecordingEmailHelper
import de.loewe.remote.data.soap.ChannelItem
import de.loewe.remote.data.soap.EpgEventItem
import de.loewe.remote.data.soap.LoeweSoapClient
import de.loewe.remote.data.soap.TimerItem
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweMuted
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweRibbonWhite
import de.loewe.remote.ui.theme.LoeweSilver
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIMELINE_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN)
private val TIMELINE_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EE dd.MM. HH:mm", Locale.GERMAN)
private val TIMELINE_SHORT_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM. HH:mm", Locale.GERMAN)
private val DETAIL_DATE_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EE dd.MM. · HH:mm", Locale.GERMAN)

/**
 * Formatiert die Sendezeit einer EPG-Sendung für Listen und Popups.
 * Sendungen ab morgen (Folgetag oder später) erhalten automatisch Wochentag & Datum
 * (z. B. `Mo 29.12. · 20:15 – 21:45`), während Sendungen von heute kompakt als `HH:mm – HH:mm` erscheinen.
 */
fun formatEpgTimeWindow(
    event: EpgEventItem,
    today: LocalDate? = null,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.GERMAN,
): String {
    val effectiveToday = today ?: LocalDate.now(zone)
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm", locale)
    val dateTimeFmt = DateTimeFormatter.ofPattern("EE dd.MM. · HH:mm", locale)

    val startZdt = event.startTimeEpochSeconds?.let { Instant.ofEpochSecond(it).atZone(zone) }
    val endZdt = event.endTimeEpochSeconds?.let { Instant.ofEpochSecond(it).atZone(zone) }

    val startStr = startZdt?.let { zdt ->
        if (zdt.toLocalDate().isAfter(effectiveToday)) {
            zdt.format(dateTimeFmt)
        } else {
            zdt.format(timeFmt)
        }
    } ?: event.startTimeRaw.takeIf { it.isNotBlank() }

    val endStr = endZdt?.format(timeFmt) ?: event.endTimeRaw.takeIf { it.isNotBlank() }

    return when {
        startStr != null && endStr != null -> "$startStr – $endStr"
        startStr != null -> startStr
        event.durationSeconds != null && event.durationSeconds > 0L -> "${event.durationSeconds / 60} min"
        else -> ""
    }
}

/**
 * Formatiert die Startzeit für einen Block in der EPG-Timeline.
 * Ab dem nächsten Tag wird das Datum mit angezeigt (`EE dd.MM. HH:mm` bzw. kompakt `dd.MM. HH:mm`).
 */
fun formatEpgTimelineBlockStart(
    startEpochSec: Long,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
    compact: Boolean = false,
): String {
    val zdt = Instant.ofEpochSecond(startEpochSec).atZone(zone)
    return if (zdt.toLocalDate().isAfter(today)) {
        zdt.format(if (compact) TIMELINE_SHORT_DAY_FMT else TIMELINE_DAY_FMT)
    } else {
        zdt.format(TIMELINE_TIME_FMT)
    }
}

const val EPG_TIMELINE_DP_PER_MINUTE: Float = 2.6f

data class EpgTimelinePreparedBlock(
    val event: EpgEventItem,
    val xDp: Float,
    val widthDp: Float,
    val startLabel: String,
    val isScheduledTimer: Boolean,
    val isLive: Boolean,
)

data class EpgTimelinePreparedRow(
    val rowKey: String,
    val channel: ChannelItem,
    val blocks: List<EpgTimelinePreparedBlock>,
)

data class EpgTimelineSlotMark(
    val xDp: Float,
    val widthDp: Float,
    val label: String,
    val isMidnight: Boolean,
    val isFullHour: Boolean,
)

data class EpgTimelinePreparedData(
    val startHalfHourSec: Long,
    val timelineEndSec: Long,
    val totalHours: Int,
    val totalMinutes: Int,
    val totalTimelineWidthDp: Float,
    val nowOffsetDp: Float,
    val slotMarks: List<EpgTimelineSlotMark>,
    val rows: List<EpgTimelinePreparedRow>,
)

/**
 * Bereitet die komplette EPG-Timeline in O(N) für den Hintergrund-Thread (`Dispatchers.Default`) auf,
 * sodass das Öffnen großer EPG-Datenbanken (bis 250 Sender × 48h) die UI nie blockiert.
 */
fun prepareEpgTimelineData(
    channels: List<ChannelItem>,
    events: List<EpgEventItem>,
    timers: List<TimerItem>,
    forecastHours: Int = 24,
    nowSec: Long = System.currentTimeMillis() / 1000L,
    zone: ZoneId = ZoneId.systemDefault(),
): EpgTimelinePreparedData {
    val startHalfHourSec = ((nowSec - 900L) / 1800L) * 1800L
    // Horizontale Timeline bleibt auch bei 7T/Max.-Anbieter-Cache (336h) butterweich auf max. 72h;
    // alle weiteren Tage sind in der Sender-EPG-Detailansicht & Listenansicht abrufbar.
    val totalHours = forecastHours.coerceIn(8, 72)
    val totalMinutes = totalHours * 60
    val timelineEndSec = startHalfHourSec + totalMinutes * 60L
    val dpPerMinute = EPG_TIMELINE_DP_PER_MINUTE
    val totalTimelineWidthDp = totalMinutes * dpPerMinute
    val nowOffsetDp = ((nowSec - startHalfHourSec).coerceIn(0L, totalMinutes * 60L) / 60f) * dpPerMinute

    val slotMarks = List(totalHours * 2) { slot ->
        val slotSec = startHalfHourSec + slot * 1800L
        val zdt = Instant.ofEpochSecond(slotSec).atZone(zone)
        val isMidnight = zdt.hour == 0 && zdt.minute == 0
        EpgTimelineSlotMark(
            xDp = slot * 30 * dpPerMinute,
            widthDp = (if (isMidnight) 55 else 30) * dpPerMinute,
            label = if (isMidnight) zdt.format(TIMELINE_DAY_FMT) else zdt.format(TIMELINE_TIME_FMT),
            isMidnight = isMidnight,
            isFullHour = slot % 2 == 0,
        )
    }

    // O(N) Indexierung nach kanonischem Schlüssel und Sendernamen (kein O(C*N)-Scan!)
    val eventsByKey = LinkedHashMap<String, MutableList<EpgEventItem>>(256)
    val eventsByName = HashMap<String, MutableList<EpgEventItem>>(256)
    for (ev in events) {
        val rawStart = ev.startTimeEpochSeconds ?: continue
        val rawEnd = ev.endTimeEpochSeconds ?: (rawStart + (ev.durationSeconds ?: 1800L))
        if (rawEnd <= startHalfHourSec || rawStart >= timelineEndSec) continue

        val key = LoeweSoapClient.extractCanonicalChannelKey(ev.locator.ifBlank { ev.channelUuid })
            .ifBlank { ev.channelName.lowercase(Locale.ROOT).trim() }
        if (key.isNotBlank()) {
            eventsByKey.getOrPut(key) { ArrayList() }.add(ev)
        }
        val lowerName = ev.channelName.lowercase(Locale.ROOT).trim()
        if (lowerName.isNotBlank()) {
            eventsByName.getOrPut(lowerName) { ArrayList() }.add(ev)
        }
    }

    // O(T) Timer-Index für O(1)-Lookup pro Sender
    val timersByKey = HashMap<String, MutableList<Pair<Long, Long>>>()
    val timersByName = HashMap<String, MutableList<Pair<Long, Long>>>()
    for (t in timers) {
        val ts = t.startTimeEpochSeconds ?: continue
        val te = t.endTimeEpochSeconds ?: continue
        val tk = LoeweSoapClient.extractCanonicalChannelKey(t.locator)
        if (tk.isNotBlank()) timersByKey.getOrPut(tk) { ArrayList() }.add(ts to te)
        val tn = t.channelName.lowercase(Locale.ROOT).trim()
        if (tn.isNotBlank()) timersByName.getOrPut(tn) { ArrayList() }.add(ts to te)
    }

    val todayDate = Instant.ofEpochSecond(nowSec).atZone(zone).toLocalDate()

    fun buildBlocks(channel: ChannelItem, channelKey: String, channelEvents: List<EpgEventItem>): List<EpgTimelinePreparedBlock> {
        val sorted = channelEvents.sortedBy { it.startTimeEpochSeconds ?: Long.MAX_VALUE }
        val lowerCaption = channel.caption.lowercase(Locale.ROOT).trim()
        val chTimers = timersByKey[channelKey].orEmpty() + timersByName[lowerCaption].orEmpty()
        return sorted.mapNotNull { ev ->
            val rawStart = ev.startTimeEpochSeconds ?: return@mapNotNull null
            val rawEnd = ev.endTimeEpochSeconds ?: (rawStart + (ev.durationSeconds ?: 1800L))
            if (rawEnd <= startHalfHourSec || rawStart >= timelineEndSec) return@mapNotNull null

            val clampedStart = rawStart.coerceAtLeast(startHalfHourSec)
            val clampedEnd = rawEnd.coerceAtMost(timelineEndSec)
            val widthMin = ((clampedEnd - clampedStart) / 60f).coerceAtLeast(8f)
            val xDp = ((clampedStart - startHalfHourSec) / 60f) * dpPerMinute
            val widthDp = (widthMin * dpPerMinute - 2f).coerceAtLeast(24f)
            val isScheduled = chTimers.any { (ts, te) -> ts < rawEnd && te > rawStart }
            val startLabel = formatEpgTimelineBlockStart(
                startEpochSec = rawStart,
                today = todayDate,
                zone = zone,
                compact = widthDp < 120f,
            )
            EpgTimelinePreparedBlock(
                event = ev,
                xDp = xDp,
                widthDp = widthDp,
                startLabel = startLabel,
                isScheduledTimer = isScheduled,
                isLive = rawStart <= nowSec && nowSec < rawEnd,
            )
        }
    }

    val rows = ArrayList<EpgTimelinePreparedRow>(channels.size.coerceAtLeast(16))
    val seenKeys = HashSet<String>(channels.size * 2 + 16)
    val seenNames = HashSet<String>(channels.size * 2 + 16)

    channels.filterNot { it.isExternalInput }.forEachIndexed { idx, ch ->
        val key = LoeweSoapClient.extractCanonicalChannelKey(ch.locator.ifBlank { ch.uuid })
            .ifBlank { ch.caption.lowercase(Locale.ROOT).trim() }
        val lowerName = ch.caption.lowercase(Locale.ROOT).trim()
        val matched = eventsByKey[key] ?: eventsByName[lowerName]
        if (!matched.isNullOrEmpty()) {
            seenKeys.add(key)
            if (lowerName.isNotBlank()) seenNames.add(lowerName)
            val blocks = buildBlocks(ch, key, matched)
            if (blocks.isNotEmpty()) {
                rows.add(
                    EpgTimelinePreparedRow(
                        rowKey = "epg_row_${idx}_${key}",
                        channel = ch,
                        blocks = blocks,
                    ),
                )
            }
        }
    }

    var extraIdx = 0
    eventsByKey.forEach { (key, evs) ->
        if (key !in seenKeys && evs.isNotEmpty()) {
            val first = evs.first()
            val lowerName = first.channelName.lowercase(Locale.ROOT).trim()
            if (lowerName.isBlank() || lowerName !in seenNames) {
                val ch = ChannelItem(
                    uuid = first.channelUuid,
                    caption = first.channelName.ifBlank { "TV" },
                    locator = first.locator,
                )
                val blocks = buildBlocks(ch, key, evs)
                if (blocks.isNotEmpty()) {
                    rows.add(
                        EpgTimelinePreparedRow(
                            rowKey = "epg_extra_${extraIdx++}_$key",
                            channel = ch,
                            blocks = blocks,
                        ),
                    )
                }
            }
        }
    }

    return EpgTimelinePreparedData(
        startHalfHourSec = startHalfHourSec,
        timelineEndSec = timelineEndSec,
        totalHours = totalHours,
        totalMinutes = totalMinutes,
        totalTimelineWidthDp = totalTimelineWidthDp,
        nowOffsetDp = nowOffsetDp,
        slotMarks = slotMarks,
        rows = rows,
    )
}

/**
 * Fixierte Kopfzeile der EPG-Timeline (Sender-Spalte + synchron scrollbare 30-Min-Zeitachse).
 * Wird direkt als Item in der äußeren `LazyColumn` gerendert.
 */
@Composable
fun Sl420EpgTimelineHeader(
    prepared: EpgTimelinePreparedData,
    scrollState: ScrollState,
    channelColWidth: Dp = 96.dp,
    modifier: Modifier = Modifier,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    val totalTimelineWidthDp = prepared.totalTimelineWidthDp.dp
    val nowOffsetDp = prepared.nowOffsetDp.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweObsidian, sharp)
            .border(1.dp, LoeweHairline, sharp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(channelColWidth)
                    .fillMaxHeight()
                    .border(1.dp, LoeweHairline, sharp)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = strings.epgChannelHeader,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = LoeweSilver,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(scrollState)
                    .clipToBounds(),
            ) {
                Box(modifier = Modifier.width(totalTimelineWidthDp).fillMaxHeight()) {
                    prepared.slotMarks.forEach { mark ->
                        Row(
                            modifier = Modifier
                                .offset(x = mark.xDp.dp)
                                .width(mark.widthDp.dp)
                                .fillMaxHeight()
                                .padding(start = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(if (mark.isMidnight) 2.dp else 1.dp)
                                    .height(if (mark.isMidnight) 20.dp else 14.dp)
                                    .background(if (mark.isMidnight) LoeweIceBlue else LoeweHairline),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = mark.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (mark.isMidnight || mark.isFullHour) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                color = when {
                                    mark.isMidnight -> LoeweIceBlue
                                    mark.isFullHour -> LoewePlatinum
                                    else -> LoeweMuted
                                },
                                maxLines = 1,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .offset(x = nowOffsetDp)
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(LoeweIceBlue),
                    )
                }
            }
        }
    }
}

/**
 * Einzelne virtualisierbare EPG-Senderzeile für `LazyColumn`:
 * Halbstunden-Gitterlinien und „JETZT“-Linie werden direkt per GPU-`drawBehind` gezeichnet (0 Extra-Nodes).
 */
@Composable
fun Sl420EpgTimelineRow(
    row: EpgTimelinePreparedRow,
    prepared: EpgTimelinePreparedData,
    scrollState: ScrollState,
    onSelectEvent: (EpgEventItem) -> Unit,
    channelColWidth: Dp = 96.dp,
    rowHeight: Dp = 54.dp,
    modifier: Modifier = Modifier,
) {
    val sharp = RoundedCornerShape(0.dp)
    val channel = row.channel
    val totalTimelineWidthDp = prepared.totalTimelineWidthDp.dp
    val halfHourStepDp = (30f * EPG_TIMELINE_DP_PER_MINUTE).dp
    val totalSlots = prepared.totalHours * 2
    val nowOffsetDp = prepared.nowOffsetDp.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweAnthracite, sharp)
            .border(width = 0.5.dp, color = LoeweHairline, shape = sharp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Fixierte Senderspalte links
            Column(
                modifier = Modifier
                    .width(channelColWidth)
                    .fillMaxHeight()
                    .background(LoeweObsidian)
                    .border(0.5.dp, LoeweGraphite, sharp)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                if (channel.channelNumber != null) {
                    Text(
                        text = "#${channel.channelNumber}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = LoeweMuted,
                        maxLines = 1,
                    )
                }
                Text(
                    text = channel.caption.ifBlank { "TV" },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = LoewePlatinum,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Synchron scrollbarer Zeitbalken-Streifen
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(LoeweAnthracite)
                    .horizontalScroll(scrollState)
                    .clipToBounds(),
            ) {
                Box(
                    modifier = Modifier
                        .width(totalTimelineWidthDp)
                        .fillMaxHeight()
                        .drawBehind {
                            val stepPx = halfHourStepDp.toPx()
                            val gridColor = LoeweGraphite.copy(alpha = 0.7f)
                            val strokePx = 1.dp.toPx()
                            for (slot in 1 until totalSlots) {
                                val x = slot * stepPx
                                drawLine(
                                    color = gridColor,
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = strokePx,
                                )
                            }
                            val nowX = nowOffsetDp.toPx()
                            drawLine(
                                color = LoeweIceBlue.copy(alpha = 0.85f),
                                start = Offset(nowX, 0f),
                                end = Offset(nowX, size.height),
                                strokeWidth = 2.dp.toPx(),
                            )
                        },
                ) {
                    row.blocks.forEach { block ->
                        val barColor = when {
                            block.isScheduledTimer -> LoeweRed
                            block.isLive -> LoeweIceBlue
                            else -> LoeweRibbonWhite.copy(alpha = 0.6f)
                        }
                        Column(
                            modifier = Modifier
                                .offset(x = block.xDp.dp)
                                .width(block.widthDp.dp)
                                .fillMaxHeight()
                                .padding(vertical = 3.dp)
                                .background(LoeweGraphite, sharp)
                                .border(1.dp, LoeweHairline, sharp)
                                .clickable { onSelectEvent(block.event) },
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 5.dp, vertical = 3.dp),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = if (block.isScheduledTimer) "● ${block.event.title}" else block.event.title,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (block.isLive) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    color = LoewePlatinum,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = block.startLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = LoeweSilver,
                                    maxLines = 1,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (block.isLive || block.isScheduledTimer) 3.dp else 2.dp)
                                    .background(barColor),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Kompakte Wrapper-Variante (für Previews/kleine Listen); große Listen nutzen direkt
 * [Sl420EpgTimelineHeader] + virtualisierte [Sl420EpgTimelineRow]-Items in `LazyColumn`.
 */
@Composable
fun Sl420EpgTimelineGrid(
    channels: List<ChannelItem>,
    events: List<EpgEventItem>,
    timers: List<TimerItem>,
    onSelectEvent: (EpgEventItem) -> Unit,
    modifier: Modifier = Modifier,
    forecastHours: Int = 24,
) {
    val prepared = remember(channels, events, timers, forecastHours) {
        prepareEpgTimelineData(
            channels = channels,
            events = events,
            timers = timers,
            forecastHours = forecastHours,
        )
    }
    val scrollState = rememberScrollState()
    Column(modifier = modifier.fillMaxWidth()) {
        Sl420EpgTimelineHeader(prepared = prepared, scrollState = scrollState)
        prepared.rows.forEach { row ->
            Sl420EpgTimelineRow(
                row = row,
                prepared = prepared,
                scrollState = scrollState,
                onSelectEvent = onSelectEvent,
            )
        }
    }
}

/**
 * Vollständiger Reference-85 Detaildialog beim Antippen einer Sendung (sowohl im EPG-Zeitbalken-System
 * als auch aus der Sendertabelle) inkl. Umschalten, Aufnahme/Timer und E-Mail-Timer (Mobile Recording).
 */
@Composable
fun Sl420EpgEventDetailDialog(
    event: EpgEventItem,
    enabled: Boolean,
    mobileRecordingEmail: String,
    mobileRecordingPin: String,
    hideDiagnostics: Boolean,
    onZapTv: () -> Unit,
    onRecord: () -> Unit,
    onOpenEmailSetup: () -> Unit,
    onDismiss: () -> Unit,
    tvDisplayName: String = "Loewe TV",
    isTvOffline: Boolean = false,
) {
    val strings = LocalLoeweStrings.current
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val nowSec = System.currentTimeMillis() / 1000L
    val isLive = event.isLiveNow
    val sharp = RoundedCornerShape(0.dp)

    val startEpoch = event.startTimeEpochSeconds
    val endEpoch = event.endTimeEpochSeconds ?: startEpoch?.let { it + (event.durationSeconds ?: 3600L) }
    val timeSummary = if (startEpoch != null && endEpoch != null && endEpoch > startEpoch) {
        val s = Instant.ofEpochSecond(startEpoch).atZone(zone)
        val e = Instant.ofEpochSecond(endEpoch).atZone(zone)
        val durMin = ((endEpoch - startEpoch) / 60L).coerceAtLeast(1L)
        "${s.format(DETAIL_DATE_TIME_FMT)} – ${e.format(TIMELINE_TIME_FMT)} · $durMin Min."
    } else {
        listOf(event.startTimeRaw, event.endTimeRaw).filter { it.isNotBlank() }.joinToString(" – ")
    }

    val liveProgress = if (isLive && startEpoch != null && endEpoch != null && endEpoch > startEpoch) {
        ((nowSec - startEpoch).toFloat() / (endEpoch - startEpoch).toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoeweAnthracite,
        titleContentColor = LoewePlatinum,
        textContentColor = LoeweSilver,
        shape = sharp,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = event.channelName.ifBlank { "TV-Sendung" }.uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
                        color = LoeweSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    if (isLive) {
                        Sl420Badge(strings.epgDetailLiveNow, LoeweIceBlue)
                    } else if (!hideDiagnostics && event.source.isNotBlank()) {
                        Sl420Badge(event.source, LoeweRibbonWhite)
                    }
                }
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = LoewePlatinum,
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
                if (timeSummary.isNotBlank()) {
                    Text(
                        text = timeSummary,
                        style = MaterialTheme.typography.labelMedium,
                        color = LoewePlatinum,
                    )
                }

                if (liveProgress != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(LoeweGraphite),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(liveProgress)
                                .fillMaxHeight()
                                .background(LoeweIceBlue),
                        )
                    }
                }

                // Sendungsbild vom EPG-Anbieter (falls vorhanden)
                Sl420EpgArtworkImage(
                    imageUrl = event.thumbnailUrl,
                    title = event.title,
                    modifier = Modifier.border(1.dp, LoeweHairline, sharp),
                )

                val detailText = event.description.ifBlank { event.shortInfo }
                if (detailText.isNotBlank()) {
                    Text(
                        text = detailText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoeweSilver,
                    )
                } else {
                    Text(
                        text = strings.epgDetailNoDescription,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LoeweMuted,
                    )
                }

                HorizontalDivider(color = LoeweGraphite)

                val effectiveStart = startEpoch ?: (nowSec + 300L)
                val effectiveEnd = endEpoch ?: (effectiveStart + 3600L)
                val emailSubjectPreview = MobileRecordingEmailHelper.buildSubject(
                    pin = mobileRecordingPin,
                    channelName = event.channelName,
                    startEpochSeconds = effectiveStart,
                )
                val launchEmailTimer = {
                    if (mobileRecordingEmail.isBlank()) {
                        onDismiss()
                        onOpenEmailSetup()
                    } else {
                        MobileRecordingEmailHelper.launchEmailComposer(
                            context = context,
                            recipientEmail = mobileRecordingEmail,
                            pin = mobileRecordingPin,
                            title = event.title,
                            channelName = event.channelName,
                            startEpochSeconds = effectiveStart,
                            endEpochSeconds = effectiveEnd,
                        )
                        onDismiss()
                    }
                }

                if (isTvOffline) {
                    // Unterwegs / TV nicht im Heimnetz: Mobile Recording (E-Mail-Timer) prominent nach oben!
                    Sl420RecordButton(
                        text = if (mobileRecordingEmail.isNotBlank()) {
                            "${strings.epgDetailEmailTimerTo} $tvDisplayName"
                        } else {
                            "${strings.epgDetailEmailTimerSetup} ($tvDisplayName)"
                        },
                        onClick = launchEmailTimer,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Mobile Recording · $emailSubjectPreview",
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweSilver,
                    )
                }

                // Direkt-Aktionen im Detaildialog (Heimnetz)
                if (event.locator.isNotBlank()) {
                    Sl420PrimaryButton(
                        text = strings.epgDetailSwitchTv,
                        enabled = enabled,
                        onClick = {
                            onZapTv()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Sl420RecordButton(
                    text = if (isLive) strings.epgDetailRecordNow else strings.epgDetailScheduleTimer,
                    enabled = enabled,
                    onClick = {
                        onRecord()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!isTvOffline) {
                    // E-Mail-Timer (Loewe Mobile Recording)
                    Sl420SecondaryButton(
                        text = if (mobileRecordingEmail.isNotBlank()) {
                            "${strings.epgDetailEmailTimerTo} $tvDisplayName"
                        } else {
                            strings.epgDetailEmailTimerSetup
                        },
                        onClick = launchEmailTimer,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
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
