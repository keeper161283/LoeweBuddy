package de.loewe.remote.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import de.loewe.remote.data.persistence.CustomDeviceImageEntry
import de.loewe.remote.data.persistence.LoeweCustomDeviceImageStore
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweFocusWhite
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoeweSilver
import java.util.Locale

/**
 * Charakteristische Design-Familien der bekannten Loewe TV-Serien (SL1xx–SL5xx & MB180)
 * für ikonische, sofort wiedererkennbare Start-Illustrationen in TV-Übersicht und Geräte-Editor.
 */
enum class LoeweModelVisualFamily {
    REFERENCE,
    BILD_9,
    BILD_7_V_S,
    BILD_5,
    BILD_3_4,
    BILD_1_2,
    CONNECT,
    ART_UHD,
    ART_ONE,
    INDIVIDUAL,
    MB180_CLASSIC,
    ;

    companion object {
        fun resolve(modelName: String?, chassis: String? = null): LoeweModelVisualFamily {
            val combined = "${modelName.orEmpty()} ${chassis.orEmpty()}".lowercase(Locale.ROOT)
            val chUpper = chassis.orEmpty().trim().uppercase(Locale.ROOT)
            return when {
                chUpper == "MB180" || combined.contains("mb180") || combined.contains("xelos") ||
                    combined.contains("connect 22") || combined.contains("connect 26") -> MB180_CLASSIC
                combined.contains("reference") -> REFERENCE
                combined.contains("bild 9") || combined.contains("bild9") -> BILD_9
                combined.contains("bild 7") || combined.contains("bild7") ||
                    combined.contains("bild v") || combined.contains("bild s") -> BILD_7_V_S
                combined.contains("bild 5") || combined.contains("bild5") -> BILD_5
                combined.contains("bild 3") || combined.contains("bild3") ||
                    combined.contains("bild 4") || combined.contains("bild4") -> BILD_3_4
                combined.contains("bild 1") || combined.contains("bild1") ||
                    combined.contains("bild 2") || combined.contains("bild2") -> BILD_1_2
                combined.contains("individual") -> INDIVIDUAL
                combined.contains("connect") -> CONNECT
                ART_WORD_REGEX.containsMatchIn(combined) -> ART_UHD
                combined.contains("one ") || combined.endsWith(" one") -> ART_ONE
                chUpper.startsWith("SL5") -> BILD_7_V_S
                chUpper.startsWith("SL4") -> REFERENCE
                chUpper.startsWith("SL3") -> CONNECT
                chUpper.startsWith("SL2") -> INDIVIDUAL
                chUpper.startsWith("SL1") -> ART_ONE
                else -> MB180_CLASSIC
            }
        }

        private val ART_WORD_REGEX = Regex("\\bart\\b")
    }
}

/**
 * Einheitliche SL420-Gerätevorschau:
 * Zeigt bevorzugt ein vom Nutzer hinterlegtes Gerätebild ([LocalCustomDeviceImages] oder expliziter [customEntry])
 * und fällt andernfalls auf die modellspezifische ikonische Loewe-Illustration ([LoeweModelIconicArtwork]) zurück.
 */
@Composable
fun LoeweModelPreviewBox(
    modelName: String,
    chassis: String = "",
    fallbackDisplayName: String = modelName,
    customEntryOverride: CustomDeviceImageEntry? = null,
    useAmbientOverrides: Boolean = true,
    isActive: Boolean = false,
    isOnline: Boolean = false,
    isWaking: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val sharp = RoundedCornerShape(0.dp)
    val ambientOverrides = if (useAmbientOverrides) LocalCustomDeviceImages.current else emptyMap()
    val effectiveEntry = customEntryOverride ?: LoeweCustomDeviceImageStore.resolveOverride(
        ambientOverrides,
        modelName,
        fallbackDisplayName,
    )
    val customBitmap = rememberCustomDeviceImageBitmap(effectiveEntry)

    Box(
        modifier = modifier
            .background(LoeweObsidian, sharp)
            .border(1.dp, if (isActive) LoeweHairline else LoeweGraphite, sharp)
            .padding(if (customBitmap != null) 3.dp else 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = fallbackDisplayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LoeweModelIconicArtwork(
                modelName = modelName.ifBlank { fallbackDisplayName },
                chassis = chassis,
                isActive = isActive,
                isOnline = isOnline,
                isWaking = isWaking,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Ikonische, präzise Loewe-Design-Illustrationen für jede bekannte Modellreihe
 * (Reference, bild 9, bild 7 / v / s, bild 5, bild 3 / 4, bild 1 / 2, Connect, Art / One, Individual, MB180 / Xelos).
 */
@Composable
fun LoeweModelIconicArtwork(
    modelName: String,
    chassis: String = "",
    isActive: Boolean = false,
    isOnline: Boolean = false,
    isWaking: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val family = LoeweModelVisualFamily.resolve(modelName, chassis)
    val lineColor = if (isActive) LoeweFocusWhite else LoeweSilver
    val accentLed = when {
        isWaking -> LoeweIceBlue
        isOnline -> LoeweEmerald
        isActive -> LoeweIceBlue
        else -> LoeweSilver.copy(alpha = 0.65f)
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokePx = 1.25.dp.toPx()
        val thinPx = 0.85.dp.toPx()

        when (family) {
            LoeweModelVisualFamily.REFERENCE -> drawReferenceTv(w, h, strokePx, thinPx, lineColor, accentLed)
            LoeweModelVisualFamily.BILD_9 -> drawBild9Tv(w, h, strokePx, thinPx, lineColor, accentLed)
            LoeweModelVisualFamily.BILD_7_V_S -> drawBild7VSTv(w, h, strokePx, thinPx, lineColor, accentLed)
            LoeweModelVisualFamily.BILD_5 -> drawBild5Tv(w, h, strokePx, thinPx, lineColor, accentLed)
            LoeweModelVisualFamily.BILD_3_4 -> drawBild34Tv(w, h, strokePx, thinPx, lineColor, accentLed)
            LoeweModelVisualFamily.BILD_1_2 -> drawBild12Tv(w, h, strokePx, thinPx, lineColor, accentLed)
            LoeweModelVisualFamily.CONNECT -> drawConnectTv(w, h, strokePx, thinPx, lineColor, accentLed)
            LoeweModelVisualFamily.ART_UHD -> drawArtUhdTv(w, h, strokePx, thinPx, lineColor, accentLed)
            LoeweModelVisualFamily.ART_ONE -> drawArtOneTv(w, h, strokePx, thinPx, lineColor, accentLed)
            LoeweModelVisualFamily.INDIVIDUAL -> drawIndividualTv(w, h, strokePx, thinPx, lineColor, accentLed)
            LoeweModelVisualFamily.MB180_CLASSIC -> drawMb180ClassicTv(w, h, strokePx, thinPx, lineColor, accentLed)
        }
    }
}

private fun DrawScope.drawScreenSurface(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    isOled: Boolean = false,
) {
    val screenBrush = Brush.linearGradient(
        colors = if (isOled) {
            listOf(Color(0xFF1C232B), Color(0xFF0B0D10), Color(0xFF14181E))
        } else {
            listOf(Color(0xFF232830), Color(0xFF111317), Color(0xFF1A1E24))
        },
        start = Offset(left, top),
        end = Offset(left + width, top + height),
    )
    drawRect(brush = screenBrush, topLeft = Offset(left, top), size = Size(width, height))
    // Dezenter diagonaler Glas-Reflex
    val glint = Path().apply {
        moveTo(left + width * 0.14f, top)
        lineTo(left + width * 0.34f, top)
        lineTo(left + width * 0.16f, top + height)
        lineTo(left, top + height)
        close()
    }
    drawPath(path = glint, color = Color.White.copy(alpha = if (isOled) 0.055f else 0.04f))
}

private fun DrawScope.drawLoeweEye(cx: Float, cy: Float, ringColor: Color, ledColor: Color) {
    drawCircle(color = LoeweObsidian, radius = 3.1.dp.toPx(), center = Offset(cx, cy))
    drawCircle(
        color = ringColor,
        radius = 2.6.dp.toPx(),
        center = Offset(cx, cy),
        style = Stroke(width = 0.9.dp.toPx()),
    )
    drawCircle(color = ledColor, radius = 1.25.dp.toPx(), center = Offset(cx, cy))
}

/** Reference (SL320 / SL420 / Reference ID): Voll-Alurahmen, durchgehende Akustik-Stoffleiste, zentrales Loewe-Auge, Boden-/Tischplatte. */
private fun DrawScope.drawReferenceTv(
    w: Float,
    h: Float,
    strokePx: Float,
    thinPx: Float,
    lineColor: Color,
    accentLed: Color,
) {
    val left = w * 0.05f
    val top = h * 0.06f
    val right = w * 0.95f
    val bottom = h * 0.78f
    val panelW = right - left
    val screenH = (bottom - top) * 0.78f
    val barTop = top + screenH

    // Gebürsteter Voll-Alurahmen
    drawScreenSurface(left, top, panelW, screenH, isOled = false)
    // Durchgehende Akustik-Stoffleiste unten
    drawRect(
        color = Color(0xFF2B2F36),
        topLeft = Offset(left, barTop),
        size = Size(panelW, bottom - barTop),
    )
    // Feine Stoff-Textur-Linien
    val midBar = barTop + (bottom - barTop) * 0.5f
    drawLine(lineColor.copy(alpha = 0.30f), Offset(left + 3f, midBar), Offset(right - 3f, midBar), thinPx)
    drawLine(lineColor.copy(alpha = 0.7f), Offset(left, barTop), Offset(right, barTop), thinPx)

    // Außenkontur des Reference-Rahmens (etwas markanter)
    drawRect(
        color = lineColor,
        topLeft = Offset(left, top),
        size = Size(panelW, bottom - top),
        style = Stroke(width = strokePx * 1.2f),
    )
    drawLoeweEye(w * 0.50f, barTop + (bottom - barTop) * 0.5f, lineColor, accentLed)

    // Architektonischer Standfuß
    drawLine(lineColor, Offset(w * 0.50f, bottom), Offset(w * 0.50f, h * 0.91f), strokePx * 1.1f)
    drawLine(lineColor, Offset(w * 0.24f, h * 0.92f), Offset(w * 0.76f, h * 0.92f), strokePx * 1.2f, cap = StrokeCap.Square)
}

/** bild 9 (SL420 OLED · Bodo Sperlein): Skulpturaler warmer Gold-/Graphit-Rahmen + schwebendes OLED-Panel. */
private fun DrawScope.drawBild9Tv(
    w: Float,
    h: Float,
    strokePx: Float,
    thinPx: Float,
    lineColor: Color,
    accentLed: Color,
) {
    val gold = Color(0xFFD8B06A)
    val left = w * 0.10f
    val top = h * 0.08f
    val right = w * 0.90f
    val panelBottom = h * 0.66f
    val panelW = right - left

    // Skulpturaler bild 9 Rahmen / Beine links & rechts (bis ganz nach unten)
    drawLine(gold, Offset(w * 0.16f, h * 0.04f), Offset(w * 0.12f, h * 0.94f), strokePx)
    drawLine(gold, Offset(w * 0.84f, h * 0.04f), Offset(w * 0.88f, h * 0.94f), strokePx)
    drawLine(gold.copy(alpha = 0.85f), Offset(w * 0.16f, h * 0.04f), Offset(w * 0.84f, h * 0.04f), thinPx)
    drawLine(gold.copy(alpha = 0.75f), Offset(w * 0.13f, h * 0.82f), Offset(w * 0.87f, h * 0.82f), thinPx)

    // Schwebendes OLED-Panel + feine Soundbar
    drawScreenSurface(left, top, panelW, panelBottom - top, isOled = true)
    drawRect(lineColor, Offset(left, top), Size(panelW, panelBottom - top), style = Stroke(width = strokePx))

    val sbTop = panelBottom + 2.dp.toPx()
    val sbH = 3.5.dp.toPx()
    drawRect(Color(0xFF282D34), Offset(left + 4f, sbTop), Size(panelW - 8f, sbH))
    drawRect(gold.copy(alpha = 0.7f), Offset(left + 4f, sbTop), Size(panelW - 8f, sbH), style = Stroke(width = thinPx))
    drawLoeweEye(w * 0.50f, sbTop + sbH * 0.5f, gold, accentLed)
}

/** bild 7 / bild v / bild s (SL420 / SL520 OLED): Ultra-schlankes OLED-Panel + schwebende Soundbar + zentrales Loewe-Auge + Sockel. */
private fun DrawScope.drawBild7VSTv(
    w: Float,
    h: Float,
    strokePx: Float,
    thinPx: Float,
    lineColor: Color,
    accentLed: Color,
) {
    val left = w * 0.05f
    val top = h * 0.06f
    val right = w * 0.95f
    val panelBottom = h * 0.66f
    val panelW = right - left

    // Ultra-dünnes OLED-Panel
    drawScreenSurface(left, top, panelW, panelBottom - top, isOled = true)
    drawRect(lineColor, Offset(left, top), Size(panelW, panelBottom - top), style = Stroke(width = strokePx))

    // Abgesetzte motorisierte / integrierte Soundbar
    val sbTop = panelBottom + 2.5.dp.toPx()
    val sbH = 4.5.dp.toPx()
    drawRect(Color(0xFF2C313A), Offset(left + 2f, sbTop), Size(panelW - 4f, sbH))
    drawRect(lineColor.copy(alpha = 0.75f), Offset(left + 2f, sbTop), Size(panelW - 4f, sbH), style = Stroke(width = thinPx))
    drawLoeweEye(w * 0.50f, sbTop + sbH * 0.5f, lineColor, accentLed)

    // Schlanker Metall-Standfuß
    val standTop = sbTop + sbH
    drawLine(lineColor, Offset(w * 0.50f, standTop), Offset(w * 0.50f, h * 0.91f), strokePx)
    drawLine(lineColor, Offset(w * 0.30f, h * 0.92f), Offset(w * 0.70f, h * 0.92f), strokePx * 1.15f, cap = StrokeCap.Square)
}

/** bild 5 (SL420 / SL520 modular): Panel + deutlich abgesetzte klang 5 Soundbar + ikonische Studio-Staffelei-Beine. */
private fun DrawScope.drawBild5Tv(
    w: Float,
    h: Float,
    strokePx: Float,
    thinPx: Float,
    lineColor: Color,
    accentLed: Color,
) {
    val oak = Color(0xFFB5946B)
    val left = w * 0.07f
    val top = h * 0.06f
    val right = w * 0.93f
    val panelBottom = h * 0.60f
    val panelW = right - left

    drawScreenSurface(left, top, panelW, panelBottom - top, isOled = true)
    drawRect(lineColor, Offset(left, top), Size(panelW, panelBottom - top), style = Stroke(width = strokePx))

    // Markante, frei schwebende klang 5 Soundbar mit Luftspalt
    val sbTop = panelBottom + 3.5.dp.toPx()
    val sbH = 4.5.dp.toPx()
    drawRect(Color(0xFF313640), Offset(left + 5f, sbTop), Size(panelW - 10f, sbH))
    drawRect(lineColor.copy(alpha = 0.8f), Offset(left + 5f, sbTop), Size(panelW - 10f, sbH), style = Stroke(width = thinPx))
    drawLoeweEye(w * 0.50f, sbTop + sbH * 0.5f, lineColor, accentLed)

    // Charakteristische leicht ausgestellte Eiche/Studio-Beine
    val legTop = sbTop + sbH
    drawLine(oak, Offset(w * 0.32f, legTop), Offset(w * 0.22f, h * 0.94f), strokePx * 1.1f)
    drawLine(oak, Offset(w * 0.68f, legTop), Offset(w * 0.78f, h * 0.94f), strokePx * 1.1f)
}

/** bild 3 / bild 4 (SL310 / SL410 / SL412 / SL510): Modernes Panel, bündige Stoff-Soundbar & ikonischer runder Chrom-Fuß. */
private fun DrawScope.drawBild34Tv(
    w: Float,
    h: Float,
    strokePx: Float,
    thinPx: Float,
    lineColor: Color,
    accentLed: Color,
) {
    val left = w * 0.06f
    val top = h * 0.07f
    val right = w * 0.94f
    val bottom = h * 0.73f
    val panelW = right - left
    val screenH = (bottom - top) * 0.80f
    val barTop = top + screenH

    drawScreenSurface(left, top, panelW, screenH, isOled = true)
    drawRect(Color(0xFF2A2E36), Offset(left, barTop), Size(panelW, bottom - barTop))
    drawLine(lineColor.copy(alpha = 0.55f), Offset(left, barTop), Offset(right, barTop), thinPx)
    drawRect(lineColor, Offset(left, top), Size(panelW, bottom - top), style = Stroke(width = strokePx))
    drawLoeweEye(w * 0.50f, barTop + (bottom - barTop) * 0.5f, lineColor, accentLed)

    // Ikonischer runder/ovaler Loewe-Tellerfuß
    drawLine(lineColor, Offset(w * 0.50f, bottom), Offset(w * 0.50f, h * 0.87f), strokePx)
    drawOval(
        color = lineColor,
        topLeft = Offset(w * 0.28f, h * 0.85f),
        size = Size(w * 0.44f, h * 0.11f),
        style = Stroke(width = strokePx),
    )
}

/** bild 1 / bild 2: Minimalistisches randloses Display mit schlichtem Mittelstand. */
private fun DrawScope.drawBild12Tv(
    w: Float,
    h: Float,
    strokePx: Float,
    thinPx: Float,
    lineColor: Color,
    accentLed: Color,
) {
    val left = w * 0.06f
    val top = h * 0.08f
    val right = w * 0.94f
    val bottom = h * 0.74f
    val panelW = right - left

    drawScreenSurface(left, top, panelW, bottom - top, isOled = false)
    drawRect(lineColor, Offset(left, top), Size(panelW, bottom - top), style = Stroke(width = strokePx))
    drawLine(lineColor.copy(alpha = 0.4f), Offset(left, bottom - 3f), Offset(right, bottom - 3f), thinPx)
    drawCircle(accentLed, 1.5.dp.toPx(), Offset(w * 0.50f, bottom - 1.5f))

    drawLine(lineColor, Offset(w * 0.50f, bottom), Offset(w * 0.50f, h * 0.90f), strokePx)
    drawLine(lineColor, Offset(w * 0.34f, h * 0.91f), Offset(w * 0.66f, h * 0.91f), strokePx, cap = StrokeCap.Square)
}

/** Connect / Connect ID (SL155 / SL220 / SL221 / SL320 / SL420): Kontrastrahmen, Akustikleiste + markanter V-/Kreuzfuß. */
private fun DrawScope.drawConnectTv(
    w: Float,
    h: Float,
    strokePx: Float,
    thinPx: Float,
    lineColor: Color,
    accentLed: Color,
) {
    val left = w * 0.06f
    val top = h * 0.07f
    val right = w * 0.94f
    val bottom = h * 0.73f
    val panelW = right - left
    val screenH = (bottom - top) * 0.78f
    val barTop = top + screenH

    drawScreenSurface(left, top, panelW, screenH, isOled = false)
    drawRect(Color(0xFF2E333C), Offset(left, barTop), Size(panelW, bottom - barTop))
    // Kontrast-Rahmen
    drawRoundRect(
        color = lineColor,
        topLeft = Offset(left, top),
        size = Size(panelW, bottom - top),
        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
        style = Stroke(width = strokePx * 1.15f),
    )
    drawLine(lineColor.copy(alpha = 0.5f), Offset(left, barTop), Offset(right, barTop), thinPx)
    drawLoeweEye(w * 0.50f, barTop + (bottom - barTop) * 0.5f, lineColor, accentLed)

    // Charakteristischer Connect-Kreuz-/X-Standfuß
    drawLine(lineColor, Offset(w * 0.50f, bottom), Offset(w * 0.50f, h * 0.85f), strokePx)
    drawLine(lineColor, Offset(w * 0.50f, h * 0.85f), Offset(w * 0.24f, h * 0.94f), strokePx)
    drawLine(lineColor, Offset(w * 0.50f, h * 0.85f), Offset(w * 0.76f, h * 0.94f), strokePx)
}

/**
 * Loewe Art UHD (SL310 / SL310F / SL320 / SL410):
 * Gebürsteter Aluminium-Rahmen, integrierte nach vorne abstrahlende Soundbar mit zentriertem
 * Loewe-Auge sowie der charakteristische Table Stand Art (kurzer Mittelsteg + geradlinige Alu-Bodenplatte).
 */
private fun DrawScope.drawArtUhdTv(
    w: Float,
    h: Float,
    strokePx: Float,
    thinPx: Float,
    lineColor: Color,
    accentLed: Color,
) {
    val aluFrame = Color(0xFFD2D8E0)
    val left = w * 0.06f
    val top = h * 0.06f
    val right = w * 0.94f
    val bottom = h * 0.72f
    val panelW = right - left
    val panelH = bottom - top
    val soundbarH = panelH * 0.17f
    val screenH = panelH - soundbarH
    val barTop = top + screenH

    // Display-Fläche
    drawScreenSurface(left, top, panelW, screenH, isOled = false)
    // Integrierte Front-Soundbar (charakteristisches Art-UHD-Design mit feiner Akustik-Struktur)
    drawRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF343A44), Color(0xFF23272F))),
        topLeft = Offset(left, barTop),
        size = Size(panelW, soundbarH),
    )
    // Feine horizontale Akustik-Linie
    drawLine(
        color = aluFrame.copy(alpha = 0.45f),
        start = Offset(left, barTop),
        end = Offset(right, barTop),
        strokeWidth = thinPx,
    )
    // Präziser gebürsteter Aluminium-Rahmen
    drawRect(
        color = aluFrame.copy(alpha = 0.92f),
        topLeft = Offset(left, top),
        size = Size(panelW, panelH),
        style = Stroke(width = strokePx * 1.1f),
    )
    // Zentriertes Loewe-Auge auf der Soundbar-Leiste
    drawLoeweEye(w * 0.50f, barTop + soundbarH * 0.52f, lineColor, accentLed)

    // Charakteristischer Table Stand Art: geradliniger Mittelsteg + flache gebürstete Alu-Bodenplatte
    val neckW = w * 0.08f
    drawRect(
        color = aluFrame.copy(alpha = 0.75f),
        topLeft = Offset(w * 0.50f - neckW / 2f, bottom),
        size = Size(neckW, h * 0.14f),
    )
    val basePath = Path().apply {
        moveTo(w * 0.24f, h * 0.86f)
        lineTo(w * 0.76f, h * 0.86f)
        lineTo(w * 0.80f, h * 0.93f)
        lineTo(w * 0.20f, h * 0.93f)
        close()
    }
    drawPath(basePath, color = Color(0xFF3A404A))
    drawPath(basePath, color = aluFrame.copy(alpha = 0.9f), style = Stroke(width = strokePx))
}

/** One / Art Classic (SL150 / SL302): Klare, kantige Architektur mit schmalem Aluminium-Fuß. */
private fun DrawScope.drawArtOneTv(
    w: Float,
    h: Float,
    strokePx: Float,
    thinPx: Float,
    lineColor: Color,
    accentLed: Color,
) {
    val left = w * 0.06f
    val top = h * 0.08f
    val right = w * 0.94f
    val bottom = h * 0.74f
    val panelW = right - left

    drawScreenSurface(left, top, panelW, bottom - top, isOled = false)
    drawRect(lineColor, Offset(left, top), Size(panelW, bottom - top), style = Stroke(width = strokePx))
    // Schmale gebürstete Unterkante
    drawRect(
        color = lineColor.copy(alpha = 0.20f),
        topLeft = Offset(left, bottom - 4.dp.toPx()),
        size = Size(panelW, 4.dp.toPx()),
    )
    drawLoeweEye(w * 0.50f, bottom - 2.dp.toPx(), lineColor, accentLed)

    // Geradliniger offener Aluminium-Bügelfuß
    drawLine(lineColor, Offset(w * 0.34f, bottom), Offset(w * 0.30f, h * 0.91f), strokePx)
    drawLine(lineColor, Offset(w * 0.66f, bottom), Offset(w * 0.70f, h * 0.91f), strokePx)
    drawLine(lineColor.copy(alpha = 0.85f), Offset(w * 0.28f, h * 0.91f), Offset(w * 0.72f, h * 0.91f), thinPx)
}

/** Individual (Slim Frame SL220 / Compose 3D SL151): Markante seitliche Alu-Intarsien + abgesetzter Stereospeaker + Sockel. */
private fun DrawScope.drawIndividualTv(
    w: Float,
    h: Float,
    strokePx: Float,
    thinPx: Float,
    lineColor: Color,
    accentLed: Color,
) {
    val alu = Color(0xFFC8CFD8)
    val left = w * 0.05f
    val top = h * 0.06f
    val right = w * 0.95f
    val panelBottom = h * 0.64f
    val panelW = right - left

    drawScreenSurface(left, top, panelW, panelBottom - top, isOled = false)
    // Markante Alu-Seitenleisten (Individual-Intarsien)
    drawRect(alu.copy(alpha = 0.75f), Offset(left, top), Size(3.dp.toPx(), panelBottom - top))
    drawRect(alu.copy(alpha = 0.75f), Offset(right - 3.dp.toPx(), top), Size(3.dp.toPx(), panelBottom - top))
    drawRect(lineColor, Offset(left, top), Size(panelW, panelBottom - top), style = Stroke(width = strokePx))

    // Abgesetzter Stereospeaker unten
    val sbTop = panelBottom + 2.5.dp.toPx()
    val sbH = 4.5.dp.toPx()
    drawRoundRect(
        color = Color(0xFF333942),
        topLeft = Offset(left + 4f, sbTop),
        size = Size(panelW - 8f, sbH),
        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
    )
    drawRoundRect(
        color = alu.copy(alpha = 0.7f),
        topLeft = Offset(left + 4f, sbTop),
        size = Size(panelW - 8f, sbH),
        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
        style = Stroke(width = thinPx),
    )
    drawLoeweEye(w * 0.50f, sbTop + sbH * 0.5f, alu, accentLed)

    // Klassischer Individual-Tellerfuß
    drawLine(alu, Offset(w * 0.50f, sbTop + sbH), Offset(w * 0.50f, h * 0.91f), strokePx * 1.1f)
    drawLine(alu, Offset(w * 0.25f, h * 0.92f), Offset(w * 0.75f, h * 0.92f), strokePx * 1.2f, cap = StrokeCap.Square)
}

/** MB180 / Xelos / Connect 22–26 SL: Klassischer kompakter Flachbild-TV ohne Loewe-Auge, Eck-LED & schlichter Standfuß. */
private fun DrawScope.drawMb180ClassicTv(
    w: Float,
    h: Float,
    strokePx: Float,
    thinPx: Float,
    lineColor: Color,
    accentLed: Color,
) {
    val left = w * 0.07f
    val top = h * 0.10f
    val right = w * 0.93f
    val bottom = h * 0.74f
    val panelW = right - left

    drawScreenSurface(left, top, panelW, bottom - top, isOled = false)
    drawRect(lineColor, Offset(left, top), Size(panelW, bottom - top), style = Stroke(width = strokePx))
    drawRect(
        color = lineColor.copy(alpha = 0.28f),
        topLeft = Offset(left + 3f, top + 3f),
        size = Size((panelW - 6f).coerceAtLeast(1f), (bottom - top - 6f).coerceAtLeast(1f)),
        style = Stroke(width = thinPx),
    )
    // Dezente Eck-Status-LED unten rechts (kein Loewe-Auge)
    drawCircle(accentLed, 1.5.dp.toPx(), Offset(right - 5f, bottom - 4f))

    // Klassischer V-Standfuß
    drawLine(lineColor.copy(alpha = 0.85f), Offset(w * 0.32f, bottom), Offset(w * 0.24f, h * 0.92f), strokePx)
    drawLine(lineColor.copy(alpha = 0.85f), Offset(w * 0.68f, bottom), Offset(w * 0.76f, h * 0.92f), strokePx)
    drawLine(lineColor.copy(alpha = 0.6f), Offset(w * 0.22f, h * 0.92f), Offset(w * 0.78f, h * 0.92f), thinPx)
}
