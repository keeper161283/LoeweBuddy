package de.loewe.remote.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import de.loewe.remote.data.persistence.UiVisualStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweSilver
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Stimmung / Animations-Typ des **Loewe Buddy**-Maskottchens für App-Benachrichtigungen & Popups:
 * - [ERROR]   -> Fehler: Buddy ist traurig (hängender Kopf, traurige Brauen & kleine Träne)
 * - [WARNING] -> Warnung / Hinweis: Buddy hebt den Zeigefinger mit pulsierender `!`-Hinweis-Plakette
 * - [WORKING] -> In Arbeit: Buddy schraubt (Schraubenschlüssel dreht Sechskant-Schraube + Funken)
 * - [SUCCESS] -> OK / Abgeschlossen: Buddy macht beide Daumen hoch (fröhliches Lächeln + Glanzsterne)
 */
enum class LoeweBuddyMood {
    ERROR,
    WARNING,
    WORKING,
    SUCCESS,
}

/**
 * Ordnet einen beliebigen Benachrichtigungstext zuverlässig dem passenden [LoeweBuddyMood] zu:
 * 1. [LoeweBuddyMood.ERROR]   – echte Fehler / Abbrüche / fehlgeschlagene Aktionen
 * 2. [LoeweBuddyMood.WORKING] – laufende Aktionen („…“, „lade …“, „wecke …“, „teste …“)
 * 3. [LoeweBuddyMood.WARNING] – Warnungen, Hinweise, Firmware-Einschränkungen, fehlende Daten
 * 4. [LoeweBuddyMood.SUCCESS] – OK / erfolgreich abgeschlossene Aktionen
 */
fun classifyLoeweBuddyMood(
    message: String,
    isError: Boolean = false,
): LoeweBuddyMood {
    if (isError) return LoeweBuddyMood.ERROR
    val trimmed = message.trim()
    val lower = trimmed.lowercase()

    // 1. Echte Fehler / fehlgeschlagene Aktionen -> trauriger Buddy
    val errorMarkers = listOf(
        "fehler",
        "fehlgeschlagen",
        "error",
        "failed",
        "konnte nicht",
        "konnte keine",
        "konnten nicht",
        "nicht erreichbar",
        "unterstützt kein",
        "keine verbindung",
        "timeout",
        "zeitüberschreitung",
        "abgelehnt",
        "verweigert",
        "denied",
        "abgebrochen",
        "ungültig",
        "❌",
        "✗",
    )
    if (errorMarkers.any { lower.contains(it) }) {
        return LoeweBuddyMood.ERROR
    }

    // 2. Eindeutig abgeschlossene / erfolgreiche Meldungen -> beide Daumen hoch
    val completedMarkers = listOf(
        "✓",
        "■",
        "angekündigt",
        "gespeichert",
        "gelöscht",
        "beendet",
        "gestartet",
        "gestoppt",
        "geöffnet",
        "geleert",
        "entfernt",
        "umgeschaltet",
        "gesendet",
        "gewechselt",
        "wiederhergestellt",
        "exportiert",
        "importiert",
        "erfolgreich",
        "bereit",
        "akzeptiert",
        "verbunden",
        "stummgeschaltet",
        "aufgehoben",
        "geschlossen",
        "eingeblendet",
        "übernommen",
        "saved",
        "deleted",
        "started",
        "stopped",
        "completed",
        "done",
        "ready",
        "connected",
    )
    val endsWithEllipsis = trimmed.endsWith("…") || trimmed.endsWith("...")

    // 3. Laufende / aktive Vorgänge -> Buddy schraubt
    val workingMarkers = listOf(
        "wecke ",
        "lösche ",
        "beende ",
        "teste ",
        "suche ",
        "lade ",
        "aktualisiere ",
        "übertrage ",
        "verbinde ",
        "starte ",
        "warte ",
        "bitte warten",
        "in arbeit",
        "wird auf ",
        "wird gestartet",
        "wird aktualisiert",
        "wird geladen",
        "wird gesucht",
        "wird geprüft",
        "waking",
        "loading",
        "searching",
        "connecting",
        "deleting",
        "waiting",
        "working",
        "processing",
        "testing",
    )
    if (endsWithEllipsis || workingMarkers.any { lower.contains(it) }) {
        if (!endsWithEllipsis && completedMarkers.any { lower.contains(it) }) {
            return LoeweBuddyMood.SUCCESS
        }
        return LoeweBuddyMood.WORKING
    }

    // 4. Warnungen & Hinweise (ohne harten Systemfehler) -> aufmerksamer Hinweis-Buddy
    val warningMarkers = listOf(
        "⚠",
        "hinweis",
        "achtung",
        "warnung",
        "warning",
        "caution",
        "bitte zuerst",
        "bitte ",
        "gesperrt",
        "einschränkung",
        "erst nach",
        "nicht verfügbar",
        "nicht möglich",
        "nicht aktiv",
        "nicht hinterlegt",
        "nicht gefunden",
        "kein aktiver",
        "keine aktive",
        "keine geräte",
        "keine treffer",
        "keine epg",
        "keine ",
        "offline",
        "standby",
        "nur möglich",
        "nur verfügbar",
    )
    if (!trimmed.startsWith("✓") && warningMarkers.any { lower.contains(it) }) {
        return LoeweBuddyMood.WARNING
    }

    return LoeweBuddyMood.SUCCESS
}

// Farbpalette direkt aus dem Loewe-Buddy-App-Logo
private val BuddyBgTop = Color(0xFF0A1B30)
private val BuddyBgBottom = Color(0xFF060E1A)
private val BuddySkin = Color(0xFFF6C49D)
private val BuddySkinShadow = Color(0xFFE0A47A)
private val BuddyHair = Color(0xFF1F262F)
private val BuddyHairHighlight = Color(0xFF3E4B5A)
private val BuddyOutline = Color(0xFF12171E)
private val BuddyJacketTeal = Color(0xFF39A3B5)
private val BuddyJacketHighlight = Color(0xFF60CBE0)
private val BuddyShirtDark = Color(0xFF28323D)
private val BuddySleeveDark = Color(0xFF1E2731)
private val BuddyWrenchLight = Color(0xFFE2EAF1)
private val BuddyWrenchDark = Color(0xFF7C8F9F)
private val BuddyTearBlue = Color(0xFF7AD3F0)
private val BuddySparkGold = Color(0xFFF6D365)

/** App-weiter Stil für Status-Icons & Animationen (`BUDDY` vs. schlichtes `LOEWE_MINIMAL`). */
val LocalUiVisualStyle = staticCompositionLocalOf { UiVisualStyle.BUDDY }

/**
 * Animiertes **Loewe Buddy**-Maskottchen ODER minimalistische **Loewe-os4**-Geometrie-Animation
 * (abhängig von [LocalUiVisualStyle]):
 * - [LoeweBuddyMood.ERROR]: trauriger Buddy / rotes Loewe-Diagnose-Kreuz
 * - [LoeweBuddyMood.WARNING]: Buddy-Hinweis / bernsteinfarbener Loewe-Hinweisrahmen
 * - [LoeweBuddyMood.WORKING]: Buddy schraubt / rotierendes Loewe-Auge mit Scan-Lichtbogen
 * - [LoeweBuddyMood.SUCCESS]: beide Daumen hoch / gezeichneter smaragdgrüner Loewe-Haken
 */
@Composable
fun LoeweBuddyNotificationAvatar(
    mood: LoeweBuddyMood,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
) {
    if (LocalUiVisualStyle.current == UiVisualStyle.LOEWE_MINIMAL) {
        LoeweMinimalNotificationIcon(
            mood = mood,
            modifier = modifier,
            size = size,
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "loeweBuddyMood_$mood")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mood) {
                    LoeweBuddyMood.WORKING -> 1150
                    LoeweBuddyMood.SUCCESS -> 1300
                    LoeweBuddyMood.WARNING -> 1500
                    LoeweBuddyMood.ERROR -> 1900
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "buddyPhase",
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "buddyPulse",
    )

    val accentColor = when (mood) {
        LoeweBuddyMood.ERROR -> LoeweRed
        LoeweBuddyMood.WARNING -> LoeweAmber
        LoeweBuddyMood.WORKING -> LoeweIceBlue
        LoeweBuddyMood.SUCCESS -> LoeweEmerald
    }

    Box(
        modifier = modifier
            .size(size)
            .background(
                Brush.verticalGradient(listOf(BuddyBgTop, BuddyBgBottom)),
            )
            .border(1.dp, accentColor.copy(alpha = 0.55f)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val u = w / 100f // Normierte 100×100-Koordinaten für gestochen scharfe Proportionen

            // 1. Subtile Funkwellen im Hintergrund (wie im Loewe-Buddy-App-Icon)
            val waveColor = when (mood) {
                LoeweBuddyMood.ERROR -> LoeweRed.copy(alpha = 0.16f)
                LoeweBuddyMood.WARNING -> LoeweAmber.copy(alpha = 0.22f)
                LoeweBuddyMood.WORKING -> LoeweIceBlue.copy(alpha = 0.22f)
                LoeweBuddyMood.SUCCESS -> LoeweEmerald.copy(alpha = 0.22f)
            }
            for (r in listOf(30f, 42f)) {
                drawArc(
                    color = waveColor,
                    startAngle = 205f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset((50f - r) * u, (34f - r) * u),
                    size = Size(r * 2f * u, r * 2f * u),
                    style = Stroke(width = 2.2f * u, cap = StrokeCap.Round),
                )
            }

            val rad = phase * 2f * PI.toFloat()
            val headBobY = when (mood) {
                LoeweBuddyMood.SUCCESS -> -sin(rad).coerceAtLeast(0f) * 3.4f * u
                LoeweBuddyMood.WORKING -> sin(rad * 2f) * 1.4f * u
                LoeweBuddyMood.WARNING -> -sin(rad).coerceAtLeast(0f) * 1.8f * u
                LoeweBuddyMood.ERROR -> sin(rad) * 1.8f * u + 2.5f * u
            }
            val headTiltDeg = when (mood) {
                LoeweBuddyMood.SUCCESS -> sin(rad) * 4f
                LoeweBuddyMood.WORKING -> 4f + sin(rad * 2f) * 2.5f
                LoeweBuddyMood.WARNING -> -3.5f + sin(rad) * 3.5f
                LoeweBuddyMood.ERROR -> -5f - pulse * 3f
            }

            // 2. Torso & ikonische petrolfarbene Loewe-Buddy-Weste / Jacke
            drawBuddyTorso(u = u, bobY = headBobY * 0.45f, mood = mood)

            // 3. Kopf (Gesicht, Ohren, Haare, runde Brille & Mimik je Mood)
            rotate(degrees = headTiltDeg, pivot = Offset(50f * u, 48f * u + headBobY)) {
                translate(top = headBobY) {
                    drawBuddyHead(
                        u = u,
                        mood = mood,
                    )
                }
            }

            // 4. Mood-spezifische Vordergrund-Animation (Daumen hoch / Schraubenschlüssel / Hinweis-Zeigefinger / Träne)
            when (mood) {
                LoeweBuddyMood.SUCCESS -> drawDoubleThumbsUp(u = u, phase = phase, pulse = pulse)
                LoeweBuddyMood.WORKING -> drawWrenchAction(u = u, phase = phase, pulse = pulse)
                LoeweBuddyMood.WARNING -> drawWarningHintAction(u = u, phase = phase, pulse = pulse)
                LoeweBuddyMood.ERROR -> drawSadTearAndDrops(u = u, phase = phase)
            }

            // 5. Dünnes SL420-Statusband an der Unterkante des Avatars
            drawRect(
                color = accentColor,
                topLeft = Offset(0f, h - 2.4f * u),
                size = Size(w, 2.4f * u),
            )
        }
    }
}

private fun DrawScope.drawBuddyTorso(
    u: Float,
    bobY: Float,
    mood: LoeweBuddyMood,
) {
    val slump = if (mood == LoeweBuddyMood.ERROR) 2.5f * u else 0f
    val topY = 67f * u + bobY + slump

    // Dunkle Ärmel / Schultern
    drawRoundRect(
        color = BuddySleeveDark,
        topLeft = Offset(20f * u, topY + 2f * u),
        size = Size(60f * u, 33f * u),
        cornerRadius = CornerRadius(14f * u, 14f * u),
    )
    drawRoundRect(
        color = BuddyOutline,
        topLeft = Offset(20f * u, topY + 2f * u),
        size = Size(60f * u, 33f * u),
        cornerRadius = CornerRadius(14f * u, 14f * u),
        style = Stroke(width = 2.2f * u),
    )

    // Petrol-türkise Loewe-Buddy-Weste (links & rechts)
    drawRoundRect(
        color = BuddyJacketTeal,
        topLeft = Offset(29f * u, topY),
        size = Size(42f * u, 34f * u),
        cornerRadius = CornerRadius(8f * u, 8f * u),
    )
    // Linkes & rechtes Revers-Highlight
    drawRect(
        color = BuddyJacketHighlight.copy(alpha = 0.55f),
        topLeft = Offset(31f * u, topY + 4f * u),
        size = Size(11f * u, 24f * u),
    )
    drawRect(
        color = BuddyJacketHighlight.copy(alpha = 0.55f),
        topLeft = Offset(58f * u, topY + 4f * u),
        size = Size(11f * u, 24f * u),
    )

    // Dunkles Unterhemd in der Mitte (V-Ausschnitt)
    val shirtPath = Path().apply {
        moveTo(41f * u, topY)
        lineTo(59f * u, topY)
        lineTo(55f * u, topY + 34f * u)
        lineTo(45f * u, topY + 34f * u)
        close()
    }
    drawPath(shirtPath, color = BuddyShirtDark)

    // Hals
    drawRoundRect(
        color = BuddySkinShadow,
        topLeft = Offset(44f * u, topY - 5f * u),
        size = Size(12f * u, 10f * u),
        cornerRadius = CornerRadius(4f * u, 4f * u),
    )
}

private fun DrawScope.drawBuddyHead(
    u: Float,
    mood: LoeweBuddyMood,
) {
    // Ohren
    drawCircle(color = BuddySkin, radius = 5.5f * u, center = Offset(26f * u, 46f * u))
    drawCircle(color = BuddyOutline, radius = 5.5f * u, center = Offset(26f * u, 46f * u), style = Stroke(2f * u))
    drawCircle(color = BuddySkin, radius = 5.5f * u, center = Offset(74f * u, 46f * u))
    drawCircle(color = BuddyOutline, radius = 5.5f * u, center = Offset(74f * u, 46f * u), style = Stroke(2f * u))

    // Gesicht (oval)
    drawOval(
        color = BuddySkin,
        topLeft = Offset(27.5f * u, 20f * u),
        size = Size(45f * u, 47f * u),
    )
    drawOval(
        color = BuddyOutline,
        topLeft = Offset(27.5f * u, 20f * u),
        size = Size(45f * u, 47f * u),
        style = Stroke(width = 2.3f * u),
    )

    // Haare (charakteristische dunkle Welle mit kleinem Seitenschwung wie im App-Icon)
    val hairPath = Path().apply {
        moveTo(26.5f * u, 41f * u)
        cubicTo(24f * u, 25f * u, 32f * u, 12f * u, 51f * u, 12.5f * u)
        cubicTo(65f * u, 13f * u, 76f * u, 22f * u, 73.5f * u, 41f * u)
        cubicTo(71f * u, 33f * u, 67f * u, 28f * u, 60f * u, 26f * u)
        cubicTo(52f * u, 31f * u, 41f * u, 30f * u, 34f * u, 27f * u)
        cubicTo(30f * u, 31f * u, 28f * u, 36f * u, 26.5f * u, 41f * u)
        close()
    }
    drawPath(hairPath, color = BuddyHair)
    // Kleine markante Haartolle oben links
    val tuftPath = Path().apply {
        moveTo(39f * u, 15f * u)
        cubicTo(42f * u, 8f * u, 52f * u, 8f * u, 57f * u, 13.5f * u)
        close()
    }
    drawPath(tuftPath, color = BuddyHair)
    // Glanzsträhne
    drawArc(
        color = BuddyHairHighlight,
        startAngle = 210f,
        sweepAngle = 80f,
        useCenter = false,
        topLeft = Offset(34f * u, 16f * u),
        size = Size(28f * u, 12f * u),
        style = Stroke(width = 2f * u, cap = StrokeCap.Round),
    )

    // Augenbrauen je nach Stimmung
    val browStroke = Stroke(width = 2.2f * u, cap = StrokeCap.Round)
    when (mood) {
        LoeweBuddyMood.ERROR -> {
            // Traurige nach innen hochgezogene Brauen (/ \)
            drawLine(BuddyHair, Offset(35f * u, 35.5f * u), Offset(45f * u, 32.5f * u), 2.3f * u, StrokeCap.Round)
            drawLine(BuddyHair, Offset(55f * u, 32.5f * u), Offset(65f * u, 35.5f * u), 2.3f * u, StrokeCap.Round)
        }
        LoeweBuddyMood.WORKING -> {
            // Konzentrierte Brauen (\ /)
            drawLine(BuddyHair, Offset(35f * u, 32.5f * u), Offset(45.5f * u, 35.2f * u), 2.3f * u, StrokeCap.Round)
            drawLine(BuddyHair, Offset(54.5f * u, 35.2f * u), Offset(65f * u, 32.5f * u), 2.3f * u, StrokeCap.Round)
        }
        LoeweBuddyMood.WARNING -> {
            // Aufmerksam: linke Braue ruhig, rechte Braue hinweisend hochgezogen
            drawLine(BuddyHair, Offset(35f * u, 34f * u), Offset(45f * u, 33.5f * u), 2.3f * u, StrokeCap.Round)
            drawArc(
                color = BuddyHair,
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(54f * u, 29.5f * u),
                size = Size(11f * u, 6f * u),
                style = browStroke,
            )
        }
        LoeweBuddyMood.SUCCESS -> {
            // Fröhlich leicht angehobene Brauen
            drawArc(
                color = BuddyHair,
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(35f * u, 31f * u),
                size = Size(11f * u, 6f * u),
                style = browStroke,
            )
            drawArc(
                color = BuddyHair,
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(54f * u, 31f * u),
                size = Size(11f * u, 6f * u),
                style = browStroke,
            )
        }
    }

    // Ikonische runde schwarze Brille + weiße Augen
    val leftEye = Offset(40.5f * u, 44.5f * u)
    val rightEye = Offset(59.5f * u, 44.5f * u)
    val lensRadius = 8.2f * u

    drawCircle(color = Color.White, radius = lensRadius, center = leftEye)
    drawCircle(color = Color.White, radius = lensRadius, center = rightEye)

    // Pupillen blicken je nach Stimmung
    val pupilOffset = when (mood) {
        LoeweBuddyMood.ERROR -> Offset(0f, 2.2f * u)
        LoeweBuddyMood.WARNING -> Offset(2.0f * u, -1.2f * u)
        LoeweBuddyMood.WORKING -> Offset(1.8f * u, 2.4f * u)
        LoeweBuddyMood.SUCCESS -> Offset(0f, -0.5f * u)
    }
    val pupilR = 3.1f * u
    drawCircle(color = BuddyOutline, radius = pupilR, center = leftEye + pupilOffset)
    drawCircle(color = BuddyOutline, radius = pupilR, center = rightEye + pupilOffset)
    // Kleine weiße Glanzlichter in den Augen
    drawCircle(color = Color.White, radius = 1.1f * u, center = leftEye + pupilOffset + Offset(-1.1f * u, -1.1f * u))
    drawCircle(color = Color.White, radius = 1.1f * u, center = rightEye + pupilOffset + Offset(-1.1f * u, -1.1f * u))

    // Halb geschlossene traurige Augenlider bei ERROR
    if (mood == LoeweBuddyMood.ERROR) {
        drawArc(
            color = BuddySkin,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(leftEye.x - lensRadius, leftEye.y - lensRadius),
            size = Size(lensRadius * 2f, lensRadius * 1.2f),
        )
        drawArc(
            color = BuddySkin,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(rightEye.x - lensRadius, rightEye.y - lensRadius),
            size = Size(lensRadius * 2f, lensRadius * 1.2f),
        )
    }

    // Brillenfassung (Ringe + Nasensteg + Bügel)
    val frameStroke = Stroke(width = 2.4f * u)
    drawCircle(color = BuddyOutline, radius = lensRadius, center = leftEye, style = frameStroke)
    drawCircle(color = BuddyOutline, radius = lensRadius, center = rightEye, style = frameStroke)
    drawLine(BuddyOutline, Offset(48.7f * u, 44.5f * u), Offset(51.3f * u, 44.5f * u), 2.4f * u)
    drawLine(BuddyOutline, Offset(28f * u, 43.5f * u), Offset(32.3f * u, 44.2f * u), 2.1f * u)
    drawLine(BuddyOutline, Offset(67.7f * u, 44.2f * u), Offset(72f * u, 43.5f * u), 2.1f * u)

    // Mund je nach Stimmung
    when (mood) {
        LoeweBuddyMood.SUCCESS -> {
            // Großes fröhliches Lächeln
            val smilePath = Path().apply {
                moveTo(41.5f * u, 56.5f * u)
                cubicTo(45f * u, 63.5f * u, 55f * u, 63.5f * u, 58.5f * u, 56.5f * u)
            }
            drawPath(
                smilePath,
                color = BuddyOutline,
                style = Stroke(width = 2.5f * u, cap = StrokeCap.Round),
            )
            // Rosige Bäckchen bei Freude
            drawCircle(Color(0x45FF7B7B), radius = 3.2f * u, center = Offset(34.5f * u, 55f * u))
            drawCircle(Color(0x45FF7B7B), radius = 3.2f * u, center = Offset(65.5f * u, 55f * u))
        }
        LoeweBuddyMood.WORKING -> {
            // Konzentriertes, leicht schmunzelndes Arbeitsgesicht
            val workMouth = Path().apply {
                moveTo(44f * u, 58.5f * u)
                cubicTo(48f * u, 58.5f * u, 53f * u, 59.5f * u, 56.5f * u, 56.8f * u)
            }
            drawPath(
                workMouth,
                color = BuddyOutline,
                style = Stroke(width = 2.3f * u, cap = StrokeCap.Round),
            )
        }
        LoeweBuddyMood.WARNING -> {
            // Aufmerksamer, freundlicher Hinweis-Mund (kleines „O“ / leichtes Schmunzeln)
            drawOval(
                color = BuddyOutline,
                topLeft = Offset(46.5f * u, 56f * u),
                size = Size(7f * u, 5.2f * u),
                style = Stroke(width = 2.2f * u),
            )
        }
        LoeweBuddyMood.ERROR -> {
            // Traurig nach unten gezogener Mund
            val frownPath = Path().apply {
                moveTo(42f * u, 61.5f * u)
                cubicTo(46f * u, 55.5f * u, 54f * u, 55.5f * u, 58f * u, 61.5f * u)
            }
            drawPath(
                frownPath,
                color = BuddyOutline,
                style = Stroke(width = 2.5f * u, cap = StrokeCap.Round),
            )
        }
    }
}

/**
 * OK / Erfolg: Beide Hände erhoben mit klar erkennbarem doppeltem Daumen hoch + Glanzsterne.
 */
private fun DrawScope.drawDoubleThumbsUp(
    u: Float,
    phase: Float,
    pulse: Float,
) {
    val rad = phase * 2f * PI.toFloat()
    val bounce = -sin(rad).coerceAtLeast(0f) * 5.2f * u

    fun drawThumbHand(centerX: Float, mirrorX: Float) {
        translate(top = bounce) {
            // Kleiner Unterarm-Ansatz
            drawRoundRect(
                color = BuddySleeveDark,
                topLeft = Offset((centerX - 5.5f) * u, 77f * u),
                size = Size(11f * u, 16f * u),
                cornerRadius = CornerRadius(4f * u, 4f * u),
            )
            // Daumen nach oben (markant & klar lesbar)
            val thumbX = (centerX + mirrorX * 1.2f) * u
            drawRoundRect(
                color = BuddySkin,
                topLeft = Offset(thumbX - 3.6f * u, 53.5f * u),
                size = Size(7.2f * u, 16f * u),
                cornerRadius = CornerRadius(3.6f * u, 3.6f * u),
            )
            drawRoundRect(
                color = BuddyOutline,
                topLeft = Offset(thumbX - 3.6f * u, 53.5f * u),
                size = Size(7.2f * u, 16f * u),
                cornerRadius = CornerRadius(3.6f * u, 3.6f * u),
                style = Stroke(width = 2f * u),
            )
            // Geballte Faust
            drawRoundRect(
                color = BuddySkin,
                topLeft = Offset((centerX - 7.5f) * u, 65.5f * u),
                size = Size(15f * u, 14.5f * u),
                cornerRadius = CornerRadius(5f * u, 5f * u),
            )
            drawRoundRect(
                color = BuddyOutline,
                topLeft = Offset((centerX - 7.5f) * u, 65.5f * u),
                size = Size(15f * u, 14.5f * u),
                cornerRadius = CornerRadius(5f * u, 5f * u),
                style = Stroke(width = 2f * u),
            )
            // Finger-Linien auf der Faust
            drawLine(
                color = BuddySkinShadow,
                start = Offset((centerX - 4f) * u, 70.5f * u),
                end = Offset((centerX + 4f) * u, 70.5f * u),
                strokeWidth = 1.6f * u,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = BuddySkinShadow,
                start = Offset((centerX - 4f) * u, 75f * u),
                end = Offset((centerX + 4f) * u, 75f * u),
                strokeWidth = 1.6f * u,
                cap = StrokeCap.Round,
            )
        }
    }

    // Linke Hand + Rechte Hand -> BEIDE Daumen hoch!
    drawThumbHand(centerX = 16f, mirrorX = 1f)
    drawThumbHand(centerX = 84f, mirrorX = -1f)

    // Funkelnde Glanzsterne über den Daumen
    val starScale = (0.65f + pulse * 0.45f) * u
    drawSparkleStar(center = Offset(14f * u, 42f * u + bounce * 0.6f), radius = 5.5f * starScale, color = BuddySparkGold)
    drawSparkleStar(center = Offset(86f * u, 42f * u + bounce * 0.6f), radius = 5.5f * starScale, color = LoeweIceBlue)
    drawSparkleStar(center = Offset(50f * u, 7f * u), radius = 3.6f * starScale, color = LoeweEmerald)
}

/**
 * In Arbeit: Buddy schraubt mit silbernem Maulschlüssel an einer drehenden Sechskant-Schraube.
 */
private fun DrawScope.drawWrenchAction(
    u: Float,
    phase: Float,
    pulse: Float,
) {
    val rad = phase * 2f * PI.toFloat()
    val wrenchAngle = sin(rad) * 28f - 10f
    val boltPivot = Offset(54f * u, 80f * u)

    // Sechskant-Schraube / Mutter dreht mit dem Schlüssel
    rotate(degrees = wrenchAngle * 0.85f, pivot = boltPivot) {
        val hexPath = Path()
        val hexR = 7.8f * u
        for (i in 0 until 6) {
            val a = (i * 60f - 30f) * (PI / 180.0)
            val px = boltPivot.x + (cos(a) * hexR).toFloat()
            val py = boltPivot.y + (sin(a) * hexR).toFloat()
            if (i == 0) hexPath.moveTo(px, py) else hexPath.lineTo(px, py)
        }
        hexPath.close()
        drawPath(hexPath, color = LoeweAmber)
        drawPath(hexPath, color = BuddyOutline, style = Stroke(width = 1.9f * u, join = StrokeJoin.Round))
        drawCircle(color = BuddyShirtDark, radius = 2.8f * u, center = boltPivot)
    }

    // Silberner Maulschlüssel (dreht sich kräftig um die Schraube)
    rotate(degrees = wrenchAngle, pivot = boltPivot) {
        // Schaft nach rechts-unten zur Hand
        drawRoundRect(
            color = BuddyWrenchLight,
            topLeft = Offset(boltPivot.x + 2f * u, boltPivot.y - 3.4f * u),
            size = Size(29f * u, 6.8f * u),
            cornerRadius = CornerRadius(3f * u, 3f * u),
        )
        drawRoundRect(
            color = BuddyOutline,
            topLeft = Offset(boltPivot.x + 2f * u, boltPivot.y - 3.4f * u),
            size = Size(29f * u, 6.8f * u),
            cornerRadius = CornerRadius(3f * u, 3f * u),
            style = Stroke(width = 1.8f * u),
        )
        // Maul-Kopf (C-förmig um die Sechskant-Schraube)
        drawArc(
            color = BuddyWrenchLight,
            startAngle = 35f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(boltPivot.x - 10.5f * u, boltPivot.y - 10.5f * u),
            size = Size(21f * u, 21f * u),
            style = Stroke(width = 4.5f * u, cap = StrokeCap.Round),
        )
        drawArc(
            color = BuddyWrenchDark,
            startAngle = 35f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(boltPivot.x - 10.5f * u, boltPivot.y - 10.5f * u),
            size = Size(21f * u, 21f * u),
            style = Stroke(width = 1.5f * u, cap = StrokeCap.Round),
        )
        // Buddys rechte Hand greift den Schraubenschlüssel
        drawCircle(
            color = BuddySkin,
            radius = 6.2f * u,
            center = Offset(boltPivot.x + 25f * u, boltPivot.y + 0.5f * u),
        )
        drawCircle(
            color = BuddyOutline,
            radius = 6.2f * u,
            center = Offset(boltPivot.x + 25f * u, boltPivot.y + 0.5f * u),
            style = Stroke(width = 1.9f * u),
        )
    }

    // Buddys linke Hand stützt das Werkstück
    drawCircle(color = BuddySkin, radius = 5.4f * u, center = Offset(34f * u, 82f * u))
    drawCircle(color = BuddyOutline, radius = 5.4f * u, center = Offset(34f * u, 82f * u), style = Stroke(1.9f * u))

    // Kleine animierte Arbeits-Bewegungslinien / Funken um den Schlüsselkopf
    val sparkAlpha = (0.35f + pulse * 0.65f).coerceIn(0f, 1f)
    drawLine(
        color = BuddySparkGold.copy(alpha = sparkAlpha),
        start = Offset(40f * u, 68f * u),
        end = Offset(35f * u, 63f * u),
        strokeWidth = 2f * u,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = LoeweIceBlue.copy(alpha = sparkAlpha),
        start = Offset(66f * u, 67f * u),
        end = Offset(71f * u, 62f * u),
        strokeWidth = 2f * u,
        cap = StrokeCap.Round,
    )
}

/**
 * Warnung / Hinweis: Buddy hebt den rechten Zeigefinger nach oben neben einer sanft
 * pulsierenden bernsteinfarbenen `!`-Hinweis-Plakette mit Lichtstrahlen.
 */
private fun DrawScope.drawWarningHintAction(
    u: Float,
    phase: Float,
    pulse: Float,
) {
    val rad = phase * 2f * PI.toFloat()
    val handBob = -sin(rad).coerceAtLeast(0f) * 3.6f * u

    // Erhobene rechte Hand mit deutendem Zeigefinger
    translate(top = handBob) {
        drawRoundRect(
            color = BuddySleeveDark,
            topLeft = Offset(77f * u, 77f * u),
            size = Size(11f * u, 16f * u),
            cornerRadius = CornerRadius(4f * u, 4f * u),
        )
        // Zeigefinger nach oben
        drawRoundRect(
            color = BuddySkin,
            topLeft = Offset(80.2f * u, 51f * u),
            size = Size(5.6f * u, 18f * u),
            cornerRadius = CornerRadius(2.8f * u, 2.8f * u),
        )
        drawRoundRect(
            color = BuddyOutline,
            topLeft = Offset(80.2f * u, 51f * u),
            size = Size(5.6f * u, 18f * u),
            cornerRadius = CornerRadius(2.8f * u, 2.8f * u),
            style = Stroke(width = 1.9f * u),
        )
        // Handfläche / eingeklappte Finger
        drawRoundRect(
            color = BuddySkin,
            topLeft = Offset(75.5f * u, 65.5f * u),
            size = Size(14.5f * u, 13.5f * u),
            cornerRadius = CornerRadius(5f * u, 5f * u),
        )
        drawRoundRect(
            color = BuddyOutline,
            topLeft = Offset(75.5f * u, 65.5f * u),
            size = Size(14.5f * u, 13.5f * u),
            cornerRadius = CornerRadius(5f * u, 5f * u),
            style = Stroke(width = 1.9f * u),
        )
    }

    // Pulsierende bernsteinfarbene Hinweis-/Warnplakette (!) oben rechts
    val badgeCenter = Offset(82f * u, 24f * u + handBob * 0.45f)
    val badgeR = (11.5f + pulse * 1.4f) * u
    val glowAlpha = (0.28f + pulse * 0.35f).coerceIn(0f, 1f)
    drawCircle(
        color = LoeweAmber.copy(alpha = glowAlpha),
        radius = badgeR + 4.5f * u,
        center = badgeCenter,
    )
    val triPath = Path().apply {
        moveTo(badgeCenter.x, badgeCenter.y - badgeR)
        lineTo(badgeCenter.x + badgeR * 1.05f, badgeCenter.y + badgeR * 0.85f)
        lineTo(badgeCenter.x - badgeR * 1.05f, badgeCenter.y + badgeR * 0.85f)
        close()
    }
    drawPath(triPath, color = LoeweAmber)
    drawPath(triPath, color = BuddyOutline, style = Stroke(width = 1.8f * u, join = StrokeJoin.Round))
    // Ausrufezeichen (!) im Dreieck
    drawLine(
        color = BuddyOutline,
        start = Offset(badgeCenter.x, badgeCenter.y - badgeR * 0.42f),
        end = Offset(badgeCenter.x, badgeCenter.y + badgeR * 0.22f),
        strokeWidth = 2.6f * u,
        cap = StrokeCap.Round,
    )
    drawCircle(
        color = BuddyOutline,
        radius = 1.5f * u,
        center = Offset(badgeCenter.x, badgeCenter.y + badgeR * 0.52f),
    )
}

/**
 * Fehler: Kleine animierte blaue Träne, die unter dem Brillenglas hervorrollt.
 */
private fun DrawScope.drawSadTearAndDrops(
    u: Float,
    phase: Float,
) {
    // Sanfter Tropfen-Zyklus (0.0 -> 0.85 fällt, 0.85 -> 1.0 blendet aus)
    val dropProgress = (phase * 1.15f).coerceIn(0f, 1f)
    val tearAlpha = when {
        dropProgress < 0.15f -> dropProgress / 0.15f
        dropProgress > 0.80f -> (1f - dropProgress) / 0.20f
        else -> 1f
    }.coerceIn(0f, 1f)

    val tearX = 35.5f * u
    val tearY = (53.5f + dropProgress * 22f) * u
    val tearPath = Path().apply {
        moveTo(tearX, tearY - 5.2f * u)
        cubicTo(tearX + 4.4f * u, tearY, tearX + 4.2f * u, tearY + 5f * u, tearX, tearY + 5.2f * u)
        cubicTo(tearX - 4.2f * u, tearY + 5f * u, tearX - 4.4f * u, tearY, tearX, tearY - 5.2f * u)
        close()
    }
    drawPath(tearPath, color = BuddyTearBlue.copy(alpha = tearAlpha * 0.92f))
    drawCircle(
        color = Color.White.copy(alpha = tearAlpha * 0.85f),
        radius = 1.1f * u,
        center = Offset(tearX - 1.1f * u, tearY + 1.2f * u),
    )
}

private fun DrawScope.drawSparkleStar(
    center: Offset,
    radius: Float,
    color: Color,
) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + radius * 0.28f, center.y - radius * 0.28f)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + radius * 0.28f, center.y + radius * 0.28f)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - radius * 0.28f, center.y + radius * 0.28f)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - radius * 0.28f, center.y - radius * 0.28f)
        close()
    }
    drawPath(path, color = color)
}

/**
 * Kompakter animierter **Loewe Buddy**-Ladeindikator (Buddy schraubt):
 * ersetzt alle Standard-`LinearProgressIndicator`-Balken app-weit.
 */
@Composable
fun LoeweBuddyLoadingBar(
    modifier: Modifier = Modifier,
    label: String? = null,
    compact: Boolean = false,
) {
    val transition = rememberInfiniteTransition(label = "buddyLoadingStrip")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "buddySweep",
    )

    val isMinimal = LocalUiVisualStyle.current == UiVisualStyle.LOEWE_MINIMAL
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(LoeweAnthracite)
            .border(1.dp, LoeweHairline)
            .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = if (compact) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LoeweBuddyNotificationAvatar(
            mood = LoeweBuddyMood.WORKING,
            size = if (compact) 26.dp else 32.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!label.isNullOrBlank()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = LoeweSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Feines SL420-Arbeitsband (im schlichten Modus reines Loewe-Eisblau/Weiß)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isMinimal) 2.5.dp else 3.dp),
            ) {
                drawRect(color = LoeweGraphite, size = size)
                val segW = size.width * if (isMinimal) 0.26f else 0.32f
                val startX = (size.width - segW) * sweep
                val barColors = if (isMinimal) {
                    listOf(LoeweIceBlue.copy(alpha = 0.15f), Color.White, LoeweIceBlue)
                } else {
                    listOf(LoeweAmber.copy(alpha = 0.2f), LoeweIceBlue, LoeweAmber)
                }
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = barColors,
                        startX = startX,
                        endX = startX + segW,
                    ),
                    topLeft = Offset(startX, 0f),
                    size = Size(segW, size.height),
                )
            }
        }
    }
}

/**
 * Schlichte, architektonische **Loewe-os4**-Status- & Lade-Animation (alternativ zum Buddy-Maskottchen):
 * scharfe 0dp-Kanten, feine Haarlinien, präzise Bauhaus-/Loewe-Auge-Bewegung.
 */
@Composable
private fun LoeweMinimalNotificationIcon(
    mood: LoeweBuddyMood,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
) {
    val transition = rememberInfiniteTransition(label = "loeweMinimalMood_$mood")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mood) {
                    LoeweBuddyMood.WORKING -> 1300
                    LoeweBuddyMood.SUCCESS -> 1800
                    LoeweBuddyMood.WARNING -> 1400
                    LoeweBuddyMood.ERROR -> 1600
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "minimalPhase",
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "minimalPulse",
    )

    val accentColor = when (mood) {
        LoeweBuddyMood.ERROR -> LoeweRed
        LoeweBuddyMood.WARNING -> LoeweAmber
        LoeweBuddyMood.WORKING -> LoeweIceBlue
        LoeweBuddyMood.SUCCESS -> LoeweEmerald
    }

    Box(
        modifier = modifier
            .size(size)
            .background(Color(0xFF0E1116))
            .border(1.dp, LoeweHairline),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val u = w / 100f
            val center = Offset(50f * u, 48f * u)

            // Feine Ecken-Markierungen (Loewe-os4 Mess-Rahmen)
            val cornerLen = 10f * u
            val cornerColor = accentColor.copy(alpha = 0.45f + 0.35f * pulse)
            val cornerStroke = 1.8f * u
            // Oben links
            drawLine(cornerColor, Offset(7f * u, 7f * u), Offset(7f * u + cornerLen, 7f * u), cornerStroke)
            drawLine(cornerColor, Offset(7f * u, 7f * u), Offset(7f * u, 7f * u + cornerLen), cornerStroke)
            // Oben rechts
            drawLine(cornerColor, Offset(93f * u, 7f * u), Offset(93f * u - cornerLen, 7f * u), cornerStroke)
            drawLine(cornerColor, Offset(93f * u, 7f * u), Offset(93f * u, 7f * u + cornerLen), cornerStroke)

            when (mood) {
                LoeweBuddyMood.WORKING -> {
                    // Ikonisches minimalistisches Loewe-Auge: äußerer Ring + rotierender Präzisions-Bogen + Kernpunkt
                    drawCircle(
                        color = LoeweHairline.copy(alpha = 0.85f),
                        radius = 27f * u,
                        center = center,
                        style = Stroke(width = 3.2f * u),
                    )
                    drawArc(
                        color = LoeweIceBlue,
                        startAngle = phase * 360f - 90f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = Offset(23f * u, 21f * u),
                        size = Size(54f * u, 54f * u),
                        style = Stroke(width = 4.2f * u, cap = StrokeCap.Butt),
                    )
                    drawArc(
                        color = Color.White.copy(alpha = 0.85f),
                        startAngle = phase * 360f + 90f,
                        sweepAngle = 42f,
                        useCenter = false,
                        topLeft = Offset(23f * u, 21f * u),
                        size = Size(54f * u, 54f * u),
                        style = Stroke(width = 2.6f * u, cap = StrokeCap.Butt),
                    )
                    drawCircle(
                        color = LoeweIceBlue.copy(alpha = 0.45f + 0.55f * pulse),
                        radius = (5.5f + 2.2f * pulse) * u,
                        center = center,
                    )
                }

                LoeweBuddyMood.SUCCESS -> {
                    // Scharfkantiger geometrischer Loewe-Haken in feinem Ring mit pulsierendem Glanz
                    drawCircle(
                        color = LoeweEmerald.copy(alpha = 0.25f + 0.30f * pulse),
                        radius = 28f * u,
                        center = center,
                        style = Stroke(width = 2.4f * u),
                    )
                    val p1 = Offset(34f * u, 50f * u)
                    val p2 = Offset(45.5f * u, 61.5f * u)
                    val p3 = Offset(67f * u, 36.5f * u)
                    val drawProg = (phase * 1.45f).coerceIn(0f, 1f)
                    val checkPath = Path().apply {
                        moveTo(p1.x, p1.y)
                        if (drawProg <= 0.4f) {
                            val t = drawProg / 0.4f
                            lineTo(p1.x + (p2.x - p1.x) * t, p1.y + (p2.y - p1.y) * t)
                        } else {
                            lineTo(p2.x, p2.y)
                            val t = ((drawProg - 0.4f) / 0.6f).coerceIn(0f, 1f)
                            lineTo(p2.x + (p3.x - p2.x) * t, p2.y + (p3.y - p2.y) * t)
                        }
                    }
                    drawPath(
                        path = checkPath,
                        color = LoeweEmerald,
                        style = Stroke(width = 5.2f * u, cap = StrokeCap.Square, join = StrokeJoin.Miter),
                    )
                }

                LoeweBuddyMood.WARNING -> {
                    // Scharfkantiges geometrisches Hinweis-Dreieck mit pulsierendem Ausrufezeichen
                    val tri = Path().apply {
                        moveTo(50f * u, 19f * u)
                        lineTo(79f * u, 71f * u)
                        lineTo(21f * u, 71f * u)
                        close()
                    }
                    drawPath(
                        path = tri,
                        color = LoeweAmber.copy(alpha = 0.14f + 0.12f * pulse),
                    )
                    drawPath(
                        path = tri,
                        color = LoeweAmber,
                        style = Stroke(width = 3.2f * u, join = StrokeJoin.Miter),
                    )
                    val barAlpha = 0.65f + 0.35f * pulse
                    drawLine(
                        color = Color.White.copy(alpha = barAlpha),
                        start = Offset(50f * u, 37f * u),
                        end = Offset(50f * u, 54f * u),
                        strokeWidth = 4.4f * u,
                        cap = StrokeCap.Butt,
                    )
                    drawRect(
                        color = LoeweAmber.copy(alpha = barAlpha),
                        topLeft = Offset(47.6f * u, 60f * u),
                        size = Size(4.8f * u, 4.8f * u),
                    )
                }

                LoeweBuddyMood.ERROR -> {
                    // Scharfes rotes Diagnose-Kreuz im Status-Quadrat mit pulsierendem Fehler-Indikator
                    drawRect(
                        color = LoeweRed.copy(alpha = 0.12f + 0.12f * pulse),
                        topLeft = Offset(22f * u, 20f * u),
                        size = Size(56f * u, 56f * u),
                    )
                    drawRect(
                        color = LoeweRed.copy(alpha = 0.55f + 0.45f * pulse),
                        topLeft = Offset(22f * u, 20f * u),
                        size = Size(56f * u, 56f * u),
                        style = Stroke(width = 2.6f * u),
                    )
                    drawLine(
                        color = LoeweRed,
                        start = Offset(35f * u, 33f * u),
                        end = Offset(65f * u, 63f * u),
                        strokeWidth = 4.8f * u,
                        cap = StrokeCap.Square,
                    )
                    drawLine(
                        color = LoeweRed,
                        start = Offset(65f * u, 33f * u),
                        end = Offset(35f * u, 63f * u),
                        strokeWidth = 4.8f * u,
                        cap = StrokeCap.Square,
                    )
                }
            }

            // Scharfes Loewe-os4-Statusband an der Unterkante
            drawRect(
                color = accentColor,
                topLeft = Offset(0f, h - 3.2f * u),
                size = Size(w, 3.2f * u),
            )
        }
    }
}

/**
 * Kompakter quadratischer Spinner (folgt automatisch [LocalUiVisualStyle]: Buddy schraubt oder Loewe-os4-Auge):
 * ersetzt alle Standard-`CircularProgressIndicator`-Spinner (Tabs, EPG-Zeitleiste, Video-Buffering, Refresh-Button).
 */
@Composable
fun LoeweBuddySpinner(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    LoeweBuddyNotificationAvatar(
        mood = LoeweBuddyMood.WORKING,
        size = size,
        modifier = modifier,
    )
}

