package de.loewe.remote.data.epg

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Hilfsklasse für die offizielle Loewe Mobile-Recording-Funktion (E-Mail-Timer) für SL320/SL420.
 *
 * Offizielles Loewe-Betreff-Format (Reference-85 / SL420 Bedienungsanleitung):
 * - Heute: `<PIN> <HH:MM> <Sendername>` (z. B. `1234 20:15 Das Erste HD`)
 * - Künftiger Tag: `<PIN> <TT.MM.JJJJ> <HH:MM> <Sendername>` (z. B. `1234 28.12.2026 20:15 ZDF HD`)
 */
object MobileRecordingEmailHelper {
    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN)
    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.GERMAN)

    fun buildSubject(
        pin: String,
        channelName: String,
        startEpochSeconds: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId),
    ): String {
        val cleanPin = pin.trim().ifBlank { "1234" }
        val cleanChannel = channelName.trim().ifBlank { "TV" }
        val zdt = Instant.ofEpochSecond(startEpochSeconds).atZone(zoneId)
        val timePart = zdt.format(TIME_FMT)
        return if (zdt.toLocalDate() == today) {
            "$cleanPin $timePart $cleanChannel"
        } else {
            "$cleanPin ${zdt.format(DATE_FMT)} $timePart $cleanChannel"
        }
    }

    fun buildBody(
        title: String,
        channelName: String,
        startEpochSeconds: Long,
        endEpochSeconds: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val startDt = Instant.ofEpochSecond(startEpochSeconds).atZone(zoneId)
        val endDt = Instant.ofEpochSecond(endEpochSeconds).atZone(zoneId)
        val durMin = ((endEpochSeconds - startEpochSeconds) / 60L).coerceAtLeast(1L)
        return buildString {
            appendLine("Loewe Mobile Recording · E-Mail-Timer")
            if (title.isNotBlank()) appendLine("Sendung: $title")
            appendLine("Sender: ${channelName.ifBlank { "—" }}")
            appendLine("Zeit: ${startDt.format(DATE_FMT)} · ${startDt.format(TIME_FMT)} – ${endDt.format(TIME_FMT)} ($durMin Min.)")
        }
    }

    fun launchEmailComposer(
        context: Context,
        recipientEmail: String,
        pin: String,
        title: String,
        channelName: String,
        startEpochSeconds: Long,
        endEpochSeconds: Long,
    ): Boolean {
        val subject = buildSubject(
            pin = pin,
            channelName = channelName,
            startEpochSeconds = startEpochSeconds,
        )
        val body = buildBody(
            title = title,
            channelName = channelName,
            startEpochSeconds = startEpochSeconds,
            endEpochSeconds = endEpochSeconds,
        )
        val uri = Uri.parse(
            "mailto:${Uri.encode(recipientEmail.trim())}" +
                "?subject=${Uri.encode(subject)}" +
                "&body=${Uri.encode(body)}",
        )
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "E-Mail-Timer senden").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }
}
