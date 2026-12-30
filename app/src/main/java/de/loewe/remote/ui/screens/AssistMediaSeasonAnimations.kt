package de.loewe.remote.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.persistence.AssistSeasonAnimation
import de.loewe.remote.ui.components.Sl420Badge
import de.loewe.remote.ui.components.Sl420HorizontalScrollableRow
import de.loewe.remote.ui.components.Sl420PrimaryButton
import de.loewe.remote.ui.components.Sl420RibbonChip
import de.loewe.remote.ui.components.Sl420SecondaryButton
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweSilver
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

const val SEASON_ANIMATION_DURATION_MS = 4_500

private val SeasonOledBg = Color(0xFF06111F)
private val SeasonOledText = Color(0xFFF3F8FF)
private val SeasonOledHighlight = Color(0xFF628EC4)

/**
 * Kurze, sanft ein- und ausblendende Saison-Animation (~4,5 Sek.) direkt im OLED-Display
 * der **Loewe Assist Media**. Ein kurzes Antippen blendet sie bei Bedarf sofort aus.
 */
@Composable
fun AssistMediaOledSeasonOverlay(
    season: AssistSeasonAnimation,
    triggerId: Long,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = remember(season, triggerId) { Animatable(0f) }

    LaunchedEffect(season, triggerId) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = SEASON_ANIMATION_DURATION_MS,
                easing = LinearEasing,
            ),
        )
        onFinished()
    }

    val p = progress.value
    val fadeAlpha = when {
        p < 0.12f -> (p / 0.12f).coerceIn(0f, 1f)
        p > 0.86f -> ((1f - p) / 0.14f).coerceIn(0f, 1f)
        else -> 1f
    }

    val greetingLine = if (season == AssistSeasonAnimation.NEW_YEAR) {
        val nextYear = LocalDate.now().let { if (it.monthValue == 12) it.year + 1 else it.year }
        "${season.greeting} $nextYear!"
    } else {
        "${season.greeting}!"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(fadeAlpha)
            .background(SeasonOledBg.copy(alpha = 0.96f))
            .clickable { onFinished() },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (season) {
                AssistSeasonAnimation.CHRISTMAS -> drawChristmasScene(p)
                AssistSeasonAnimation.NEW_YEAR -> drawNewYearScene(p)
                AssistSeasonAnimation.WINTER -> drawWinterScene(p)
                AssistSeasonAnimation.LUNAR_NEW_YEAR -> drawLunarNewYearScene(p)
                AssistSeasonAnimation.CARNIVAL -> drawCarnivalScene(p)
                AssistSeasonAnimation.HANAMI -> drawHanamiScene(p)
                AssistSeasonAnimation.EASTER -> drawEasterScene(p)
                AssistSeasonAnimation.HALLOWEEN -> drawHalloweenScene(p)
                AssistSeasonAnimation.DIWALI -> drawDiwaliScene(p)
                AssistSeasonAnimation.SPRING -> drawSpringScene(p)
                AssistSeasonAnimation.SUMMER -> drawSummerScene(p)
                AssistSeasonAnimation.AUTUMN -> drawAutumnScene(p)
            }
        }

        // Gestochen scharfer Gruß-Balken im typischen Assist-Media-OLED-Stil
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(SeasonOledHighlight.copy(alpha = 0.88f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = greetingLine,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp,
                ),
                color = SeasonOledText,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/**
 * Dynamischer OLED-Fortschritts- / Lautstärkebalken, der interaktiv mit den Saison-Animationen
 * zusammenarbeitet (z. B. fährt bei Weihnachten der Weihnachtsmann mit Rentierschlitten direkt
 * über den DR+-Wiedergabebalken; im Sommer gleitet ein Segelboot auf der Welle usw.).
 *
 * Läuft nur kurz (~5 Sek.) bei Ereignissen/Test und blendet die Figur anschließend sanft aus,
 * sodass der reine Loewe-Fortschrittsbalken ruhig stehen bleibt.
 */
@Composable
fun AssistMediaDynamicSeasonBar(
    fraction: Float,
    barColor: Color,
    season: AssistSeasonAnimation?,
    animationTriggerId: Long,
    labelLeft: String = "",
    labelRight: String = "",
    onAnimationFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val clampedFrac = fraction.coerceIn(0.02f, 1f)
    val animProgress = remember(season, animationTriggerId) { Animatable(0f) }

    LaunchedEffect(season, animationTriggerId) {
        if (season != null && animationTriggerId > 0L) {
            animProgress.snapTo(0f)
            animProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 5_000, easing = LinearEasing),
            )
            onAnimationFinished()
        } else {
            animProgress.snapTo(0f)
        }
    }

    val p = animProgress.value
    val isAnimVisible = season != null && animationTriggerId > 0L && p > 0f && p < 1f
    val charAlpha = when {
        !isAnimVisible -> 0f
        p < 0.12f -> (p / 0.12f).coerceIn(0f, 1f)
        p > 0.85f -> ((1f - p) / 0.15f).coerceIn(0f, 1f)
        else -> 1f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (labelLeft.isNotBlank() || labelRight.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labelLeft,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = Color(0xFFBACCE2),
                    maxLines = 1,
                )
                Text(
                    text = labelRight,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = Color(0xFFBACCE2),
                    maxLines = 1,
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isAnimVisible) 24.dp else 6.dp),
        ) {
            val w = size.width
            val h = size.height
            val trackH = 3.dp.toPx()
            val trackY = h - trackH - 1.dp.toPx()
            val fillW = (w * clampedFrac).coerceIn(2.dp.toPx(), w)

            // Grundschiene
            drawRect(
                color = Color(0xFF1B2B3F),
                topLeft = Offset(0f, trackY),
                size = Size(w, trackH),
            )

            // Sommer-Welle oder geradliniger Loewe-Fortschrittsbalken
            if (isAnimVisible && season == AssistSeasonAnimation.SUMMER) {
                val wavePath = Path()
                val steps = 20
                val stepW = fillW / steps
                wavePath.moveTo(0f, trackY + trackH / 2f)
                for (i in 0..steps) {
                    val x = i * stepW
                    val y = trackY + trackH / 2f + sin(i * 0.85f + p * 14f) * 1.8.dp.toPx()
                    wavePath.lineTo(x, y)
                }
                drawPath(wavePath, color = barColor, style = Stroke(width = trackH, cap = StrokeCap.Round))
            } else {
                drawRect(
                    color = barColor,
                    topLeft = Offset(0f, trackY),
                    size = Size(fillW, trackH),
                )
            }

            // Scharfer weißer Fortschrittsmarker
            drawRect(
                color = SeasonOledText,
                topLeft = Offset((fillW - 1.5.dp.toPx()).coerceAtLeast(0f), trackY - 1.5.dp.toPx()),
                size = Size(2.5.dp.toPx(), trackH + 3.dp.toPx()),
            )

            // Dynamische Saison-Figur direkt auf dem Fortschrittsbalken!
            if (isAnimVisible && charAlpha > 0.01f) {
                when (season) {
                    AssistSeasonAnimation.CHRISTMAS ->
                        drawSantaSleighOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                    AssistSeasonAnimation.NEW_YEAR ->
                        drawSparklerOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                    AssistSeasonAnimation.WINTER ->
                        drawSnowmanOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                    AssistSeasonAnimation.LUNAR_NEW_YEAR ->
                        drawLunarDragonOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                    AssistSeasonAnimation.CARNIVAL ->
                        drawCarnivalConfettiOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                    AssistSeasonAnimation.HANAMI ->
                        drawHanamiSakuraOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                    AssistSeasonAnimation.EASTER ->
                        drawBunnyOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                    AssistSeasonAnimation.HALLOWEEN ->
                        drawBatAndPumpkinOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                    AssistSeasonAnimation.DIWALI ->
                        drawDiwaliDiyaOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                    AssistSeasonAnimation.SPRING ->
                        drawBlossomOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                    AssistSeasonAnimation.SUMMER ->
                        drawSailboatOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                    AssistSeasonAnimation.AUTUMN ->
                        drawAutumnLeavesOnBar(p = p, trackY = trackY, fillW = fillW, alpha = charAlpha)
                }
            }
        }
    }
}

private fun DrawScope.drawSantaSleighOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    val w = size.width
    // Schlitten fährt von links über den gesamten Wiedergabebalken (inkl. leichter Hügelbewegung)
    val sleighX = (-26.dp.toPx()) + (w + 52.dp.toPx()) * p
    val sleighY = trackY - 3.dp.toPx() - abs(sin(p * 3f * PI.toFloat())) * 3.dp.toPx()

    // Goldene Kufen direkt auf dem Wiedergabebalken
    drawLine(
        color = LoeweAmber.copy(alpha = alpha),
        start = Offset(sleighX - 10.dp.toPx(), sleighY + 2.dp.toPx()),
        end = Offset(sleighX + 7.dp.toPx(), sleighY + 2.dp.toPx()),
        strokeWidth = 1.4.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = LoeweAmber.copy(alpha = alpha),
        start = Offset(sleighX + 7.dp.toPx(), sleighY + 2.dp.toPx()),
        end = Offset(sleighX + 10.dp.toPx(), sleighY - 1.5.dp.toPx()),
        strokeWidth = 1.3.dp.toPx(),
        cap = StrokeCap.Round,
    )
    // Roter Schlittenkörper
    drawRoundRect(
        color = LoeweRed.copy(alpha = alpha),
        topLeft = Offset(sleighX - 9.dp.toPx(), sleighY - 5.dp.toPx()),
        size = Size(15.dp.toPx(), 6.dp.toPx()),
        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
    )
    // Weihnachtsmann (Kopf + weiße Bommelmütze)
    drawCircle(
        color = Color(0xFFFFD8B8).copy(alpha = alpha),
        radius = 2.6.dp.toPx(),
        center = Offset(sleighX - 2.dp.toPx(), sleighY - 8.dp.toPx()),
    )
    val hat = Path().apply {
        moveTo(sleighX - 5.dp.toPx(), sleighY - 9.5.dp.toPx())
        lineTo(sleighX - 8.dp.toPx(), sleighY - 13.5.dp.toPx())
        lineTo(sleighX + 1.dp.toPx(), sleighY - 9.5.dp.toPx())
        close()
    }
    drawPath(hat, color = LoeweRed.copy(alpha = alpha))
    drawCircle(
        color = SeasonOledText.copy(alpha = alpha),
        radius = 1.3.dp.toPx(),
        center = Offset(sleighX - 8.dp.toPx(), sleighY - 13.5.dp.toPx()),
    )
    // Zügel zum Rentier vorneweg
    val deerX = sleighX + 19.dp.toPx()
    val deerY = sleighY - 1.dp.toPx() - abs(sin(p * 10f * PI.toFloat())) * 2.5.dp.toPx()
    drawLine(
        color = LoeweAmber.copy(alpha = alpha * 0.75f),
        start = Offset(sleighX + 5.dp.toPx(), sleighY - 3.dp.toPx()),
        end = Offset(deerX - 3.dp.toPx(), deerY - 3.dp.toPx()),
        strokeWidth = 0.8.dp.toPx(),
    )
    // Rentier-Körper, Geweih & rote Rudolph-Nase
    val deerBrown = Color(0xFFB88355).copy(alpha = alpha)
    drawOval(deerBrown, topLeft = Offset(deerX - 5.dp.toPx(), deerY - 5.dp.toPx()), size = Size(9.dp.toPx(), 5.dp.toPx()))
    drawCircle(deerBrown, radius = 2.4.dp.toPx(), center = Offset(deerX + 5.dp.toPx(), deerY - 6.dp.toPx()))
    drawLine(deerBrown, Offset(deerX + 4.dp.toPx(), deerY - 8.dp.toPx()), Offset(deerX + 2.dp.toPx(), deerY - 12.dp.toPx()), strokeWidth = 1.dp.toPx())
    drawLine(deerBrown, Offset(deerX + 5.dp.toPx(), deerY - 8.dp.toPx()), Offset(deerX + 7.dp.toPx(), deerY - 11.5.dp.toPx()), strokeWidth = 1.dp.toPx())
    drawCircle(LoeweRed.copy(alpha = alpha), radius = 1.3.dp.toPx(), center = Offset(deerX + 7.5.dp.toPx(), deerY - 5.8.dp.toPx()))

    // Glitzernde Schneespur hinter dem Schlitten
    for (i in 1..6) {
        val sx = sleighX - (10 + i * 7).dp.toPx()
        if (sx in 0f..w) {
            val sy = sleighY - 2.dp.toPx() - sin(p * 18f + i * 1.3f) * 4.dp.toPx()
            drawCircle(
                color = SeasonOledText.copy(alpha = alpha * (1f - i / 7f)),
                radius = 1.2.dp.toPx(),
                center = Offset(sx, sy),
            )
        }
    }
    // Dezenter Glanz am aktuellen Fortschrittspunkt
    drawCircle(
        color = LoeweIceBlue.copy(alpha = alpha * 0.45f),
        radius = 4.dp.toPx(),
        center = Offset(fillW, trackY + 1.dp.toPx()),
    )
}

private fun DrawScope.drawSparklerOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    val origin = Offset(fillW, trackY)
    val colors = listOf(LoeweAmber, SeasonOledText, LoeweIceBlue, Color(0xFFFF6B8B))
    // 1. Funkelnde Wunderkerze direkt am Fortschrittspunkt
    for (i in 0 until 8) {
        val phase = (p * 3.2f + i * 0.19f) % 1f
        val angle = (-165f + (i * 20f)) * (PI / 180.0)
        val dist = phase * 13.dp.toPx()
        val ex = origin.x + cos(angle).toFloat() * dist
        val ey = origin.y + sin(angle).toFloat() * dist + phase * phase * 3.dp.toPx()
        drawLine(
            color = colors[i % colors.size].copy(alpha = alpha * (1f - phase)),
            start = origin,
            end = Offset(ex, ey),
            strokeWidth = 1.2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }

    // 2. Zwischendurch startet eine kleine Neujahrs-Rakete vom Balken & zündet eine Mini-Feuerwerkskrone!
    val rocketCycle = (p * 1.6f) % 1f
    val launchX = (fillW * 0.65f + size.width * 0.18f).coerceIn(18.dp.toPx(), size.width - 18.dp.toPx())
    val burstY = (trackY - 15.dp.toPx()).coerceAtLeast(4.dp.toPx())
    if (rocketCycle < 0.42f) {
        val climb = rocketCycle / 0.42f
        val ry = trackY - climb * (trackY - burstY)
        drawLine(
            color = LoeweAmber.copy(alpha = alpha * 0.85f),
            start = Offset(launchX, ry + 5.dp.toPx()),
            end = Offset(launchX, ry),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = SeasonOledText.copy(alpha = alpha),
            radius = 1.6.dp.toPx(),
            center = Offset(launchX, ry),
        )
    } else {
        val bp = ((rocketCycle - 0.42f) / 0.58f).coerceIn(0f, 1f)
        val bAlpha = (1f - bp) * alpha
        val bRadius = 11.dp.toPx() * (1f - (1f - bp) * (1f - bp))
        for (k in 0 until 10) {
            val a = (k * 36f) * (PI / 180.0)
            val end = Offset(launchX + cos(a).toFloat() * bRadius, burstY + sin(a).toFloat() * bRadius + bp * 2.dp.toPx())
            drawLine(
                color = colors[k % colors.size].copy(alpha = bAlpha),
                start = Offset(launchX, burstY),
                end = end,
                strokeWidth = 1.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawBunnyOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    val bx = (fillW * p).coerceIn(6.dp.toPx(), size.width - 8.dp.toPx())
    val hop = abs(sin(p * 5f * PI.toFloat())) * 9.dp.toPx()
    val by = trackY - 3.dp.toPx() - hop
    drawOval(SeasonOledText.copy(alpha = alpha), topLeft = Offset(bx - 5.dp.toPx(), by - 5.dp.toPx()), size = Size(9.dp.toPx(), 6.dp.toPx()))
    drawCircle(SeasonOledText.copy(alpha = alpha), radius = 2.8.dp.toPx(), center = Offset(bx + 4.dp.toPx(), by - 6.dp.toPx()))
    drawOval(SeasonOledText.copy(alpha = alpha), topLeft = Offset(bx + 2.dp.toPx(), by - 13.dp.toPx()), size = Size(2.dp.toPx(), 6.dp.toPx()))
    drawOval(SeasonOledText.copy(alpha = alpha), topLeft = Offset(bx + 4.5.dp.toPx(), by - 12.dp.toPx()), size = Size(2.dp.toPx(), 5.5.dp.toPx()))
    // Buntes Ei am Fortschrittspunkt
    drawOval(
        color = LoeweAmber.copy(alpha = alpha),
        topLeft = Offset((fillW - 3.dp.toPx()).coerceAtLeast(0f), trackY - 8.dp.toPx()),
        size = Size(6.dp.toPx(), 8.dp.toPx()),
    )
}

private fun DrawScope.drawBatAndPumpkinOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    // Kleiner glühender Kürbis direkt auf dem Fortschritts-Marker
    val px = fillW.coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
    val py = trackY - 5.dp.toPx()
    drawOval(Color(0xFFEB6E1F).copy(alpha = alpha), topLeft = Offset(px - 5.5.dp.toPx(), py - 4.dp.toPx()), size = Size(11.dp.toPx(), 8.5.dp.toPx()))
    drawCircle(Color(0xFFFFE566).copy(alpha = alpha), radius = 1.dp.toPx(), center = Offset(px - 2.dp.toPx(), py - 0.5.dp.toPx()))
    drawCircle(Color(0xFFFFE566).copy(alpha = alpha), radius = 1.dp.toPx(), center = Offset(px + 2.dp.toPx(), py - 0.5.dp.toPx()))
    // Vorbeiflatternde Fledermaus über den Balken
    val bx = size.width * p
    val by = trackY - 12.dp.toPx() + sin(p * 14f) * 3.dp.toPx()
    val wing = sin(p * 34f) * 3.dp.toPx()
    val col = Color(0xFFD2DCE8).copy(alpha = alpha)
    drawLine(col, Offset(bx - 6.dp.toPx(), by - wing), Offset(bx, by), strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
    drawLine(col, Offset(bx, by), Offset(bx + 6.dp.toPx(), by - wing), strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
}

private fun DrawScope.drawBlossomOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    val cx = fillW.coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
    val cy = trackY - 8.dp.toPx()
    val bloom = (p * 2.2f).coerceIn(0.2f, 1f)
    drawLine(LoeweEmerald.copy(alpha = alpha), Offset(cx, trackY), Offset(cx, cy), strokeWidth = 1.5.dp.toPx())
    for (i in 0 until 5) {
        val a = (i * 72f + p * 80f) * (PI / 180.0)
        drawCircle(
            color = Color(0xFFFFA8C8).copy(alpha = alpha),
            radius = 2.6.dp.toPx() * bloom,
            center = Offset(cx + cos(a).toFloat() * 3.8.dp.toPx() * bloom, cy + sin(a).toFloat() * 3.8.dp.toPx() * bloom),
        )
    }
    drawCircle(LoeweAmber.copy(alpha = alpha), radius = 2.dp.toPx() * bloom, center = Offset(cx, cy))
}

private fun DrawScope.drawSailboatOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    val bx = fillW.coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
    val bob = sin(p * 14f) * 1.8.dp.toPx()
    val by = trackY - 2.dp.toPx() + bob
    // Rumpf
    val hull = Path().apply {
        moveTo(bx - 7.dp.toPx(), by - 2.dp.toPx())
        lineTo(bx + 7.dp.toPx(), by - 2.dp.toPx())
        lineTo(bx + 4.dp.toPx(), by + 1.5.dp.toPx())
        lineTo(bx - 4.dp.toPx(), by + 1.5.dp.toPx())
        close()
    }
    drawPath(hull, color = LoeweAmber.copy(alpha = alpha))
    // Weißes Segel
    val sail = Path().apply {
        moveTo(bx, by - 14.dp.toPx())
        lineTo(bx + 6.dp.toPx(), by - 3.dp.toPx())
        lineTo(bx, by - 3.dp.toPx())
        close()
    }
    drawPath(sail, color = SeasonOledText.copy(alpha = alpha))
}

private fun DrawScope.drawAutumnLeavesOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    val cols = listOf(Color(0xFFE87A24), Color(0xFFD94A2A), LoeweAmber)
    for (i in 0 until 6) {
        val x = ((fillW * 0.2f + i * 24.dp.toPx() + p * size.width * 0.65f) % size.width)
        val y = trackY - 3.dp.toPx() - abs(sin(p * 8f + i * 1.5f)) * 10.dp.toPx()
        drawRoundRect(
            color = cols[i % cols.size].copy(alpha = alpha),
            topLeft = Offset(x, y),
            size = Size(5.5.dp.toPx(), 3.2.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
        )
    }
}

private fun DrawScope.drawSnowmanOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    val sx = fillW.coerceIn(10.dp.toPx(), size.width - 10.dp.toPx())
    val sway = sin(p * 10f) * 1.5.dp.toPx()
    // Kleiner Schneemann direkt auf dem Wiedergabebalken (inkl. Zylinder & Schal)
    drawCircle(SeasonOledText.copy(alpha = alpha), radius = 4.2.dp.toPx(), center = Offset(sx, trackY - 4.dp.toPx()))
    drawCircle(SeasonOledText.copy(alpha = alpha), radius = 3.dp.toPx(), center = Offset(sx + sway * 0.4f, trackY - 10.dp.toPx()))
    drawLine(LoeweIceBlue.copy(alpha = alpha), Offset(sx - 3.dp.toPx(), trackY - 7.5.dp.toPx()), Offset(sx + 3.dp.toPx(), trackY - 7.5.dp.toPx()), strokeWidth = 1.6.dp.toPx())
    drawRect(Color(0xFF283444).copy(alpha = alpha), topLeft = Offset(sx - 3.5.dp.toPx(), trackY - 16.dp.toPx()), size = Size(7.dp.toPx(), 3.5.dp.toPx()))
    // Feine Eiskristalle über dem Balken
    for (i in 0 until 7) {
        val fx = ((i * 29.dp.toPx() + p * size.width * 0.4f) % size.width)
        val fy = ((i * 5.dp.toPx() + p * 20.dp.toPx()) % (trackY.coerceAtLeast(10f)))
        drawCircle(LoeweIceBlue.copy(alpha = alpha * 0.85f), radius = 1.2.dp.toPx(), center = Offset(fx, fy))
    }
}

private fun DrawScope.drawLunarDragonOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    val headX = (-18.dp.toPx()) + (size.width + 36.dp.toPx()) * p
    // Rot-goldener Glücksdrache schlängelt sich in 8 Segmenten über den Wiedergabebalken
    for (seg in 7 downTo 0) {
        val x = headX - seg * 5.5.dp.toPx()
        if (x < -6.dp.toPx() || x > size.width + 6.dp.toPx()) continue
        val waveY = trackY - 7.dp.toPx() + sin(p * 18f - seg * 0.7f) * 4.dp.toPx()
        val r = if (seg == 0) 3.8.dp.toPx() else (3.0f - seg * 0.22f).coerceAtLeast(1.3f).dp.toPx()
        val col = if (seg % 2 == 0) LoeweRed else LoeweAmber
        drawCircle(col.copy(alpha = alpha), radius = r, center = Offset(x, waveY))
        if (seg == 0) {
            // Goldene Hörner & leuchtendes Auge
            drawCircle(Color(0xFFFFF3B0).copy(alpha = alpha), radius = 1.1.dp.toPx(), center = Offset(x + 1.4.dp.toPx(), waveY - 1.dp.toPx()))
        }
    }
    // Goldener Glühpunkt an der aktuellen Fortschrittsposition
    drawCircle(LoeweAmber.copy(alpha = alpha * 0.7f), radius = 3.5.dp.toPx(), center = Offset(fillW, trackY + 1.dp.toPx()))
}

private fun DrawScope.drawCarnivalConfettiOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    val cols = listOf(LoeweRed, LoeweAmber, LoeweIceBlue, LoeweEmerald, Color(0xFFE066FF))
    val origin = Offset(fillW, trackY)
    for (i in 0 until 12) {
        val phase = (p * 2.8f + i * 0.14f) % 1f
        val angle = (-160f + i * 13f) * (PI / 180.0)
        val dist = phase * 19.dp.toPx()
        val cx = origin.x + cos(angle).toFloat() * dist
        val cy = origin.y + sin(angle).toFloat() * dist + phase * phase * 6.dp.toPx()
        drawCircle(
            color = cols[i % cols.size].copy(alpha = alpha * (1f - phase * 0.8f)),
            radius = 1.9.dp.toPx(),
            center = Offset(cx, cy),
        )
    }
}

private fun DrawScope.drawHanamiSakuraOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    // Kleines rotes japanisches Torii-Tor am Fortschrittspunkt + tanzende Sakura-Blütenblätter
    val tx = fillW.coerceIn(12.dp.toPx(), size.width - 12.dp.toPx())
    val toriiRed = Color(0xFFE0483E).copy(alpha = alpha)
    drawLine(toriiRed, Offset(tx - 6.dp.toPx(), trackY), Offset(tx - 6.dp.toPx(), trackY - 13.dp.toPx()), strokeWidth = 1.8.dp.toPx())
    drawLine(toriiRed, Offset(tx + 6.dp.toPx(), trackY), Offset(tx + 6.dp.toPx(), trackY - 13.dp.toPx()), strokeWidth = 1.8.dp.toPx())
    drawLine(toriiRed, Offset(tx - 9.dp.toPx(), trackY - 13.5.dp.toPx()), Offset(tx + 9.dp.toPx(), trackY - 13.5.dp.toPx()), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
    drawLine(toriiRed, Offset(tx - 7.dp.toPx(), trackY - 9.5.dp.toPx()), Offset(tx + 7.dp.toPx(), trackY - 9.5.dp.toPx()), strokeWidth = 1.4.dp.toPx())

    // Zarte rosa Sakura-Blütenblätter im Frühlingswind über dem Balken
    for (i in 0 until 10) {
        val sx = ((i * 22.dp.toPx() + p * size.width * 0.85f) % size.width)
        val sy = trackY - 3.dp.toPx() - abs(sin(p * 10f + i * 1.1f)) * 14.dp.toPx()
        drawOval(
            color = Color(0xFFFFB7D5).copy(alpha = alpha * 0.92f),
            topLeft = Offset(sx, sy),
            size = Size(4.8.dp.toPx(), 2.8.dp.toPx()),
        )
    }
}

private fun DrawScope.drawDiwaliDiyaOnBar(p: Float, trackY: Float, fillW: Float, alpha: Float) {
    // Leuchtende Diya-Öllampe direkt am Fortschrittspunkt + flackernde goldene Flamme
    val dx = fillW.coerceIn(10.dp.toPx(), size.width - 10.dp.toPx())
    val flicker = 0.78f + 0.22f * sin(p * 30f)
    // Tonschale
    val bowl = Path().apply {
        moveTo(dx - 7.dp.toPx(), trackY - 4.dp.toPx())
        lineTo(dx + 7.dp.toPx(), trackY - 4.dp.toPx())
        lineTo(dx + 4.dp.toPx(), trackY)
        lineTo(dx - 4.dp.toPx(), trackY)
        close()
    }
    drawPath(bowl, color = Color(0xFFD9722A).copy(alpha = alpha))
    // Flamme + warmer Lichtschein
    drawCircle(LoeweAmber.copy(alpha = alpha * 0.35f * flicker), radius = 9.dp.toPx(), center = Offset(dx, trackY - 10.dp.toPx()))
    drawOval(
        color = Color(0xFFFFD84D).copy(alpha = alpha * flicker),
        topLeft = Offset(dx - 2.6.dp.toPx(), trackY - 14.dp.toPx()),
        size = Size(5.2.dp.toPx(), 9.dp.toPx()),
    )
    drawOval(
        color = SeasonOledText.copy(alpha = alpha),
        topLeft = Offset(dx - 1.2.dp.toPx(), trackY - 10.dp.toPx()),
        size = Size(2.4.dp.toPx(), 4.5.dp.toPx()),
    )
}

/**
 * Live-Testdialog im Setup-Menü: spielt die gewählte Saison-Animation wahlweise als:
 * - **Interaktiv (10)** (alle 10 quer über Text, Balken, Uhr & Akku spielenden Animationen pro Thema),
 * - **DR+ Balken** (dynamische Balken-Fahrt), oder
 * - **Start-Gruß** (Vollbild-OLED-Begrüßung).
 */
@Composable
fun AssistSeasonPreviewDialog(
    season: AssistSeasonAnimation,
    onPlayOnAssistMedia: (AssistSeasonAnimation) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalLoeweStrings.current
    val sharp = RoundedCornerShape(0.dp)
    val variants = remember(season) { interactiveVariantsForSeason(season) }
    var replayCount by remember(season) { mutableIntStateOf(1) }
    var isPlaying by remember(season) { androidx.compose.runtime.mutableStateOf(true) }
    // 0 = Interaktiv (10 Display-Animationen), 1 = DR+ Balken, 2 = Start-Gruß
    var previewMode by remember(season) { mutableIntStateOf(0) }
    var selectedVariantIdx by remember(season) { mutableIntStateOf(0) }
    val activeVariant = variants[selectedVariantIdx.coerceIn(0, variants.lastIndex)]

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
                    text = "OLED-TEST · ${season.label.uppercase()}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Sl420Badge(
                    text = when (previewMode) {
                        0 -> "${selectedVariantIdx + 1}/10"
                        1 -> "DR+ BALKEN"
                        else -> "4,5 s"
                    },
                    accent = LoeweIceBlue,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Sl420RibbonChip(
                        label = "Interaktiv (10)",
                        selected = previewMode == 0,
                        onClick = {
                            previewMode = 0
                            replayCount++
                            isPlaying = true
                        },
                        modifier = Modifier.weight(1.15f),
                    )
                    Sl420RibbonChip(
                        label = "DR+ Balken",
                        selected = previewMode == 1,
                        onClick = {
                            previewMode = 1
                            replayCount++
                            isPlaying = true
                        },
                        modifier = Modifier.weight(0.95f),
                    )
                    Sl420RibbonChip(
                        label = "Gruß",
                        selected = previewMode == 2,
                        onClick = {
                            previewMode = 2
                            replayCount++
                            isPlaying = true
                        },
                        modifier = Modifier.weight(0.75f),
                    )
                }

                if (previewMode == 0) {
                    Sl420HorizontalScrollableRow {
                        variants.forEach { variant ->
                            Sl420RibbonChip(
                                label = "${variant.index + 1}. ${variant.title}",
                                selected = variant.index == selectedVariantIdx,
                                onClick = {
                                    selectedVariantIdx = variant.index
                                    replayCount++
                                    isPlaying = true
                                },
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(164.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SeasonOledBg)
                        .border(1.dp, Color(0xFF456284), RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    when (previewMode) {
                        0 -> {
                            // Echte Assist-Media-OLED-Vorschau mit Text, Highlight, Balken, Uhr & Akku darunter
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "TV",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = SeasonOledText,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(SeasonOledHighlight)
                                            .padding(vertical = 2.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "▶ DR+ Wiedergabe",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
                                            color = Color.White,
                                        )
                                    }
                                    Text(
                                        text = "Das Erste HD · Tatort",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = Color(0xFFBACCE2),
                                    )
                                    Text(
                                        text = "Lautstärke: 28% · LAN 14 ms",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        color = Color(0xFF9AB4D2),
                                    )
                                }
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    AssistMediaDynamicSeasonBar(
                                        fraction = 0.62f,
                                        barColor = LoeweIceBlue,
                                        season = null,
                                        animationTriggerId = 0L,
                                        labelLeft = "38:15",
                                        labelRight = "61:30",
                                        onAnimationFinished = {},
                                        modifier = Modifier.padding(bottom = 2.dp),
                                    )
                                    HorizontalDivider(color = Color(0xFF456284), thickness = 0.8.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text("18:55", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = SeasonOledText)
                                        Text("Reference 85", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = SeasonOledText)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text("86%", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = Color(0xFF9AB4D2))
                                            Canvas(modifier = Modifier.size(width = 16.dp, height = 8.dp)) {
                                                val bodyW = size.width - 2.dp.toPx()
                                                drawRect(Color(0xFF9AB4D2), Offset.Zero, Size(bodyW, size.height), style = Stroke(1.dp.toPx()))
                                                drawRect(Color(0xFF9AB4D2), Offset(bodyW, size.height * 0.25f), Size(2.dp.toPx(), size.height * 0.5f))
                                                drawRect(LoeweIceBlue, Offset(1.5.dp.toPx(), 1.5.dp.toPx()), Size((bodyW - 3.dp.toPx()) * 0.86f, size.height - 3.dp.toPx()))
                                            }
                                        }
                                    }
                                }
                            }
                            if (isPlaying) {
                                AssistMediaInteractiveSeasonOverlay(
                                    season = season,
                                    variantIndex = selectedVariantIdx,
                                    triggerId = replayCount.toLong(),
                                    barFraction = 0.62f,
                                    onFinished = { isPlaying = false },
                                )
                            }
                        }

                        1 -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = "DR+",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = SeasonOledText,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(SeasonOledHighlight)
                                            .padding(vertical = 3.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "▶ DR+ Wiedergabe",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                        )
                                    }
                                    Text(
                                        text = "Demo-Aufnahme · Das Erste HD",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFBACCE2),
                                    )
                                }
                                AssistMediaDynamicSeasonBar(
                                    fraction = 0.62f,
                                    barColor = LoeweIceBlue,
                                    season = if (isPlaying) season else null,
                                    animationTriggerId = if (isPlaying) replayCount.toLong() else 0L,
                                    labelLeft = "38:15",
                                    labelRight = "61:30",
                                    onAnimationFinished = { isPlaying = false },
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                        }

                        else -> {
                            if (isPlaying) {
                                AssistMediaOledSeasonOverlay(
                                    season = season,
                                    triggerId = replayCount.toLong(),
                                    onFinished = { isPlaying = false },
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "Animation beendet",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SeasonOledText,
                                    )
                                    Text(
                                        text = "Tippe auf „Nochmal“, um die Vorschau erneut zu starten.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LoeweSilver,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (previewMode == 0) {
                    Text(
                        text = "${activeVariant.index + 1}/10 · ${activeVariant.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LoeweIceBlue,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sl420SecondaryButton(
                        text = if (previewMode == 0) "↻ / Nächste" else "↻ Nochmal",
                        accentColor = LoeweIceBlue,
                        onClick = {
                            if (previewMode == 0 && !isPlaying) {
                                selectedVariantIdx = (selectedVariantIdx + 1) % variants.size
                            }
                            replayCount++
                            isPlaying = true
                        },
                        modifier = Modifier.weight(0.95f),
                    )
                    Sl420PrimaryButton(
                        text = "Auf Assist starten",
                        onClick = {
                            onPlayOnAssistMedia(season)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1.05f),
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

// =============================================================================
// 7 Gestochen scharfe OLED-Saison-Animationen (Canvas-Vektor-Engine)
// =============================================================================

private fun DrawScope.drawChristmasScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()
    val cx = w * 0.5f

    // Stilistischer Weihnachtsbaum (3 grüne Dreieck-Ebenen)
    val treeGreen = Color(0xFF2FA86E)
    val layers = listOf(
        Triple(0.18f, 0.44f, 0.16f),
        Triple(0.32f, 0.62f, 0.24f),
        Triple(0.48f, 0.84f, 0.31f),
    )
    layers.forEach { (topF, botF, halfW) ->
        val path = Path().apply {
            moveTo(cx, h * topF)
            lineTo(cx - w * halfW, h * botF)
            lineTo(cx + w * halfW, h * botF)
            close()
        }
        drawPath(path, color = treeGreen.copy(alpha = 0.88f))
    }
    // Stamm
    drawRect(
        color = Color(0xFF8C5A34),
        topLeft = Offset(cx - w * 0.045f, h * 0.84f),
        size = Size(w * 0.09f, h * 0.14f),
    )
    // Funkelnder goldener Stern an der Spitze
    val starPulse = 0.72f + 0.28f * sin(p * 14f).toFloat()
    val starY = h * 0.15f
    val starR = 7.dp.toPx() * starPulse
    drawLine(LoeweAmber, Offset(cx - starR, starY), Offset(cx + starR, starY), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    drawLine(LoeweAmber, Offset(cx, starY - starR), Offset(cx, starY + starR), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(Color(0xFFFFF3B0), radius = 2.5.dp.toPx(), center = Offset(cx, starY))

    // Blinkende Kugeln am Baum
    val ornaments = listOf(
        Triple(0.46f, 0.40f, LoeweRed),
        Triple(0.55f, 0.52f, LoeweAmber),
        Triple(0.42f, 0.62f, LoeweIceBlue),
        Triple(0.58f, 0.72f, LoeweRed),
        Triple(0.38f, 0.76f, LoeweAmber),
        Triple(0.50f, 0.70f, Color(0xFFFFF3B0)),
    )
    ornaments.forEachIndexed { i, (fx, fy, col) ->
        val glow = 0.55f + 0.45f * sin(p * 12f + i * 1.4f).toFloat()
        drawCircle(col.copy(alpha = glow), radius = 2.8.dp.toPx(), center = Offset(w * fx, h * fy))
    }

    // Sanft rieselnde Schneeflocken
    for (i in 0 until 22) {
        val seed = (i * 37 % 100) / 100f
        val speed = 0.65f + (i % 4) * 0.22f
        val yFrac = ((seed + p * speed) % 1f)
        val xFrac = ((i * 19 % 94) + 3) / 100f + 0.03f * sin(p * 8f + i).toFloat()
        val r = (1.2f + (i % 3) * 0.7f).dp.toPx()
        drawCircle(SeasonOledText.copy(alpha = 0.85f), radius = r, center = Offset(w * xFrac, h * yFrac))
    }
}

private fun DrawScope.drawNewYearScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()

    data class Burst(val xF: Float, val yF: Float, val startP: Float, val color: Color, val maxR: Float)
    val bursts = listOf(
        Burst(0.28f, 0.36f, 0.04f, LoeweAmber, 34f),
        Burst(0.72f, 0.32f, 0.20f, LoeweIceBlue, 38f),
        Burst(0.50f, 0.48f, 0.38f, Color(0xFFFF6B8B), 42f),
        Burst(0.32f, 0.55f, 0.56f, LoeweEmerald, 32f),
        Burst(0.68f, 0.50f, 0.68f, Color(0xFFFFE066), 36f),
    )

    // Kleine aufploppende Sektflasche unten links im Vollbild-Neujahrsgruß
    val bottleBase = Offset(w * 0.14f, h * 0.88f)
    val popAt = 0.28f
    drawRoundRect(
        color = Color(0xFF1F6A43),
        topLeft = Offset(bottleBase.x - 5.dp.toPx(), bottleBase.y - 16.dp.toPx()),
        size = Size(10.dp.toPx(), 18.dp.toPx()),
        cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
    )
    drawRect(
        color = LoeweAmber,
        topLeft = Offset(bottleBase.x - 2.dp.toPx(), bottleBase.y - 24.dp.toPx()),
        size = Size(4.dp.toPx(), 9.dp.toPx()),
    )
    if (p >= popAt) {
        val ct = ((p - popAt) / 0.55f).coerceIn(0f, 1f)
        val corkPos = Offset(
            bottleBase.x + ct * 42.dp.toPx(),
            bottleBase.y - 26.dp.toPx() - sin(ct * PI.toFloat()) * 32.dp.toPx(),
        )
        drawCircle(Color(0xFFD8A05E).copy(alpha = 1f - ct * 0.6f), radius = 2.6.dp.toPx(), center = corkPos)
        for (s in 0 until 8) {
            val sp = ((ct * 1.6f) - (s % 4) * 0.10f).coerceIn(0f, 1f)
            if (sp > 0.01f && sp < 0.99f) {
                val sx = bottleBase.x + (s - 3) * 3.dp.toPx() * sp + sp * 14.dp.toPx()
                val sy = bottleBase.y - 26.dp.toPx() - sp * 24.dp.toPx() + sp * sp * 14.dp.toPx()
                drawCircle(Color(0xFFFFF4C2).copy(alpha = 1f - sp), radius = 1.5.dp.toPx(), center = Offset(sx, sy))
            }
        }
    }

    bursts.forEach { b ->
        val local = ((p - b.startP) / 0.34f).coerceIn(0f, 1f)
        if (local <= 0f || local >= 1f) return@forEach
        val alpha = (1f - local).coerceIn(0f, 1f)
        val center = Offset(w * b.xF, h * b.yF)
        val radius = b.maxR.dp.toPx() * (1f - (1f - local) * (1f - local))
        val rays = 12
        for (i in 0 until rays) {
            val angle = (i * 2.0 * PI / rays).toFloat()
            val inner = radius * 0.35f
            val sx = center.x + cos(angle) * inner
            val sy = center.y + sin(angle) * inner
            val ex = center.x + cos(angle) * radius
            val ey = center.y + sin(angle) * radius + local * local * 8.dp.toPx()
            drawLine(
                color = b.color.copy(alpha = alpha),
                start = Offset(sx, sy),
                end = Offset(ex, ey),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = SeasonOledText.copy(alpha = alpha),
                radius = 1.6.dp.toPx(),
                center = Offset(ex, ey),
            )
        }
    }
}

private fun DrawScope.drawEasterScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()

    // Wiese unten
    drawRect(
        color = Color(0xFF1F6E4A),
        topLeft = Offset(0f, h * 0.78f),
        size = Size(w, h * 0.22f),
    )

    // 3 bunte Ostereier
    val eggs = listOf(
        Triple(0.20f, 0.72f, Color(0xFFE95C7A)),
        Triple(0.76f, 0.72f, LoeweAmber),
        Triple(0.87f, 0.75f, LoeweIceBlue),
    )
    eggs.forEach { (fx, fy, col) ->
        val ew = 16.dp.toPx()
        val eh = 22.dp.toPx()
        val left = w * fx - ew / 2f
        val top = h * fy - eh / 2f
        drawOval(color = col, topLeft = Offset(left, top), size = Size(ew, eh))
        drawLine(
            color = SeasonOledText.copy(alpha = 0.85f),
            start = Offset(left + 2.dp.toPx(), top + eh * 0.5f),
            end = Offset(left + ew - 2.dp.toPx(), top + eh * 0.5f),
            strokeWidth = 1.6.dp.toPx(),
        )
    }

    // Hüpfender weißer OLED-Osterhase
    val hopX = w * (0.28f + 0.36f * p)
    val hopArc = abs(sin(p * 4f * PI.toFloat())) * 22.dp.toPx()
    val baseY = h * 0.74f - hopArc

    // Körper + Kopf + lange Ohren + Puschelschwanz
    drawOval(SeasonOledText, topLeft = Offset(hopX - 13.dp.toPx(), baseY - 12.dp.toPx()), size = Size(24.dp.toPx(), 16.dp.toPx()))
    drawCircle(SeasonOledText, radius = 7.dp.toPx(), center = Offset(hopX + 10.dp.toPx(), baseY - 14.dp.toPx()))
    drawOval(SeasonOledText, topLeft = Offset(hopX + 5.dp.toPx(), baseY - 31.dp.toPx()), size = Size(4.5.dp.toPx(), 14.dp.toPx()))
    drawOval(SeasonOledText, topLeft = Offset(hopX + 10.dp.toPx(), baseY - 30.dp.toPx()), size = Size(4.5.dp.toPx(), 13.dp.toPx()))
    drawCircle(SeasonOledText, radius = 3.5.dp.toPx(), center = Offset(hopX - 14.dp.toPx(), baseY - 6.dp.toPx()))
    drawCircle(SeasonOledBg, radius = 1.4.dp.toPx(), center = Offset(hopX + 12.5.dp.toPx(), baseY - 15.dp.toPx()))
}

private fun DrawScope.drawHalloweenScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()
    val cx = w * 0.5f
    val cy = h * 0.58f

    // Vollmond
    drawCircle(Color(0xFFFFF1B5).copy(alpha = 0.85f), radius = 14.dp.toPx(), center = Offset(w * 0.80f, h * 0.24f))

    // Leuchtender Kürbis (Jack-o'-Lantern)
    val pumpkinOrange = Color(0xFFEB6E1F)
    val flicker = 0.65f + 0.35f * sin(p * 26f).toFloat()
    drawOval(pumpkinOrange, topLeft = Offset(cx - 26.dp.toPx(), cy - 18.dp.toPx()), size = Size(52.dp.toPx(), 38.dp.toPx()))
    drawRect(Color(0xFF3E8E41), topLeft = Offset(cx - 3.dp.toPx(), cy - 25.dp.toPx()), size = Size(6.dp.toPx(), 8.dp.toPx()))

    // Leuchtende Augen & gezacktes Grinsen
    val glowCol = Color(0xFFFFE566).copy(alpha = flicker)
    val leftEye = Path().apply {
        moveTo(cx - 13.dp.toPx(), cy - 2.dp.toPx())
        lineTo(cx - 8.dp.toPx(), cy - 10.dp.toPx())
        lineTo(cx - 3.dp.toPx(), cy - 2.dp.toPx())
        close()
    }
    val rightEye = Path().apply {
        moveTo(cx + 3.dp.toPx(), cy - 2.dp.toPx())
        lineTo(cx + 8.dp.toPx(), cy - 10.dp.toPx())
        lineTo(cx + 13.dp.toPx(), cy - 2.dp.toPx())
        close()
    }
    drawPath(leftEye, color = glowCol)
    drawPath(rightEye, color = glowCol)
    drawArc(
        color = glowCol,
        startAngle = 15f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = Offset(cx - 14.dp.toPx(), cy - 2.dp.toPx()),
        size = Size(28.dp.toPx(), 14.dp.toPx()),
        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
    )

    // 3 vorbeiflatternde kleine Fledermäuse
    for (b in 0 until 3) {
        val bx = w * (((b * 0.33f + p * 0.9f) % 1.2f) - 0.1f)
        val by = h * (0.20f + b * 0.11f) + sin(p * 12f + b * 2f).toFloat() * 5.dp.toPx()
        val wingFlap = sin(p * 32f + b * 1.7f).toFloat() * 4.dp.toPx()
        val batColor = Color(0xFFD2DCE8)
        drawLine(batColor, Offset(bx - 8.dp.toPx(), by - wingFlap), Offset(bx, by), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
        drawLine(batColor, Offset(bx, by), Offset(bx + 8.dp.toPx(), by - wingFlap), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawSpringScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()
    val cx = w * 0.5f
    val stemTop = h * (0.85f - 0.42f * (p * 2f).coerceAtMost(1f))

    // Wachsender grüner Stiel + Blätter
    drawLine(LoeweEmerald, Offset(cx, h * 0.92f), Offset(cx, stemTop), strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
    if (p > 0.25f) {
        val bloom = ((p - 0.25f) / 0.35f).coerceIn(0f, 1f)
        val petalR = 8.dp.toPx() * bloom
        val petalColor = Color(0xFFFFA8C8)
        for (i in 0 until 6) {
            val angle = (i * 60f + p * 40f) * (PI / 180.0)
            val px = cx + cos(angle).toFloat() * petalR * 1.15f
            val py = stemTop + sin(angle).toFloat() * petalR * 1.15f
            drawCircle(petalColor, radius = petalR * 0.65f, center = Offset(px, py))
        }
        drawCircle(LoeweAmber, radius = 4.5.dp.toPx() * bloom, center = Offset(cx, stemTop))
    }

    // Schwebende Kirschblütenblätter
    for (i in 0 until 14) {
        val xF = ((i * 23 % 90) / 100f + p * 0.35f) % 1f
        val yF = ((i * 31 % 100) / 100f + p * 0.45f) % 1f
        drawOval(
            color = Color(0xFFFFC1D9).copy(alpha = 0.85f),
            topLeft = Offset(w * xF, h * yF),
            size = Size(5.dp.toPx(), 3.dp.toPx()),
        )
    }
}

private fun DrawScope.drawSummerScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()
    val sunCenter = Offset(w * 0.5f, h * 0.36f)
    val sunR = 14.dp.toPx()

    // Rotierende Sonnenstrahlen
    for (i in 0 until 12) {
        val angle = (i * 30f + p * 90f) * (PI / 180.0)
        val s1 = Offset(
            sunCenter.x + cos(angle).toFloat() * (sunR + 4.dp.toPx()),
            sunCenter.y + sin(angle).toFloat() * (sunR + 4.dp.toPx()),
        )
        val s2 = Offset(
            sunCenter.x + cos(angle).toFloat() * (sunR + 12.dp.toPx()),
            sunCenter.y + sin(angle).toFloat() * (sunR + 12.dp.toPx()),
        )
        drawLine(LoeweAmber, s1, s2, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    }
    drawCircle(Color(0xFFFFD84D), radius = sunR, center = sunCenter)

    // Sanfte animierte Meereswellen unten
    for (waveIdx in 0 until 2) {
        val path = Path()
        val baseY = h * (0.76f + waveIdx * 0.11f)
        val step = w / 24f
        path.moveTo(0f, baseY)
        for (i in 0..24) {
            val x = i * step
            val y = baseY + sin(i * 0.65f + p * 10f + waveIdx * 2f).toFloat() * 4.5.dp.toPx()
            path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = if (waveIdx == 0) LoeweIceBlue else Color(0xFF3E78B2),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawAutumnScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()
    val leafColors = listOf(Color(0xFFE87A24), Color(0xFFD94A2A), LoeweAmber, Color(0xFFB85C24))

    for (i in 0 until 18) {
        val seed = (i * 41 % 100) / 100f
        val yF = (seed + p * (0.55f + (i % 3) * 0.2f)) % 1f
        val xF = ((i * 29 % 92) + 4) / 100f + 0.08f * sin(p * 9f + i * 1.3f)
        val col = leafColors[i % leafColors.size]
        drawRoundRect(
            color = col.copy(alpha = 0.92f),
            topLeft = Offset(w * xF, h * yF),
            size = Size(7.dp.toPx(), 4.5.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
    }
}

private fun DrawScope.drawWinterScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()
    val cx = w * 0.5f

    // Schneeboden
    drawRect(color = Color(0xFFDCE9F7).copy(alpha = 0.22f), topLeft = Offset(0f, h * 0.80f), size = Size(w, h * 0.20f))

    // Schneemann mittig
    drawCircle(SeasonOledText, radius = 16.dp.toPx(), center = Offset(cx, h * 0.68f))
    drawCircle(SeasonOledText, radius = 11.dp.toPx(), center = Offset(cx, h * 0.44f))
    drawLine(LoeweIceBlue, Offset(cx - 10.dp.toPx(), h * 0.54f), Offset(cx + 10.dp.toPx(), h * 0.54f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    drawRect(Color(0xFF283444), topLeft = Offset(cx - 10.dp.toPx(), h * 0.24f), size = Size(20.dp.toPx(), 10.dp.toPx()))
    drawLine(Color(0xFF283444), Offset(cx - 14.dp.toPx(), h * 0.34f), Offset(cx + 14.dp.toPx(), h * 0.34f), strokeWidth = 2.4.dp.toPx())
    drawCircle(SeasonOledBg, radius = 1.6.dp.toPx(), center = Offset(cx - 3.5.dp.toPx(), h * 0.42f))
    drawCircle(SeasonOledBg, radius = 1.6.dp.toPx(), center = Offset(cx + 3.5.dp.toPx(), h * 0.42f))
    drawCircle(Color(0xFFEB6E1F), radius = 1.8.dp.toPx(), center = Offset(cx, h * 0.46f))

    // Glitzernde Schneekristalle
    for (i in 0 until 20) {
        val yF = ((i * 23 % 100) / 100f + p * 0.75f) % 1f
        val xF = ((i * 37 % 92) + 4) / 100f + 0.03f * sin(p * 7f + i)
        drawCircle(LoeweIceBlue.copy(alpha = 0.85f), radius = (1.3f + (i % 3) * 0.6f).dp.toPx(), center = Offset(w * xF, h * yF))
    }
}

private fun DrawScope.drawLunarNewYearScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()

    // 3 schwebende rote Papierlaternen mit goldenen Quasten
    val lanterns = listOf(0.24f to 0.36f, 0.50f to 0.28f, 0.76f to 0.36f)
    lanterns.forEachIndexed { i, (fx, fy) ->
        val bob = sin(p * 8f + i * 1.4f) * 4.dp.toPx()
        val lx = w * fx
        val ly = h * fy + bob
        drawLine(LoeweAmber, Offset(lx, 0f), Offset(lx, ly - 12.dp.toPx()), strokeWidth = 1.dp.toPx())
        drawOval(LoeweRed, topLeft = Offset(lx - 11.dp.toPx(), ly - 12.dp.toPx()), size = Size(22.dp.toPx(), 24.dp.toPx()))
        drawRect(LoeweAmber, topLeft = Offset(lx - 6.dp.toPx(), ly - 14.dp.toPx()), size = Size(12.dp.toPx(), 3.dp.toPx()))
        drawRect(LoeweAmber, topLeft = Offset(lx - 6.dp.toPx(), ly + 11.dp.toPx()), size = Size(12.dp.toPx(), 3.dp.toPx()))
        drawLine(LoeweAmber, Offset(lx, ly + 14.dp.toPx()), Offset(lx, ly + 22.dp.toPx()), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
    }

    // Goldener Drache gleitet unten durch
    drawLunarDragonOnBar(p = p, trackY = h * 0.88f, fillW = w * p, alpha = 1f)
}

private fun DrawScope.drawCarnivalScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()
    val cols = listOf(LoeweRed, LoeweAmber, LoeweIceBlue, LoeweEmerald, Color(0xFFE066FF), Color(0xFFFF70A6))

    // Bunter Konfetti-Regen & wirbelnde Kreise
    for (i in 0 until 28) {
        val yF = ((i * 29 % 100) / 100f + p * (0.65f + (i % 4) * 0.18f)) % 1f
        val xF = ((i * 19 % 92) + 4) / 100f + 0.05f * sin(p * 11f + i)
        val col = cols[i % cols.size]
        if (i % 2 == 0) {
            drawCircle(col, radius = (2.2f + (i % 3) * 0.8f).dp.toPx(), center = Offset(w * xF, h * yF))
        } else {
            drawRoundRect(
                color = col,
                topLeft = Offset(w * xF, h * yF),
                size = Size(6.dp.toPx(), 3.dp.toPx()),
                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
            )
        }
    }
}

private fun DrawScope.drawHanamiScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()
    val cx = w * 0.5f

    // Stilisiertes japanisches rotes Torii-Tor vor sanftem Vollmond
    drawCircle(Color(0xFFFFF0F5).copy(alpha = 0.25f), radius = 26.dp.toPx(), center = Offset(cx, h * 0.48f))
    val toriiRed = Color(0xFFE0483E)
    drawLine(toriiRed, Offset(cx - 24.dp.toPx(), h * 0.90f), Offset(cx - 22.dp.toPx(), h * 0.30f), strokeWidth = 4.5.dp.toPx())
    drawLine(toriiRed, Offset(cx + 24.dp.toPx(), h * 0.90f), Offset(cx + 22.dp.toPx(), h * 0.30f), strokeWidth = 4.5.dp.toPx())
    drawLine(toriiRed, Offset(cx - 38.dp.toPx(), h * 0.28f), Offset(cx + 38.dp.toPx(), h * 0.28f), strokeWidth = 5.5.dp.toPx(), cap = StrokeCap.Round)
    drawLine(toriiRed, Offset(cx - 30.dp.toPx(), h * 0.44f), Offset(cx + 30.dp.toPx(), h * 0.44f), strokeWidth = 3.5.dp.toPx())

    // Sanfter Sakura-Kirschblütenregen im Frühlingswind
    for (i in 0 until 24) {
        val xF = ((i * 23 % 100) / 100f + p * 0.55f) % 1f
        val yF = ((i * 37 % 100) / 100f + p * (0.45f + (i % 3) * 0.14f)) % 1f
        val petalCol = if (i % 3 == 0) Color(0xFFFFD6E7) else Color(0xFFFF9EC4)
        drawOval(
            color = petalCol.copy(alpha = 0.92f),
            topLeft = Offset(w * xF, h * yF),
            size = Size(5.5.dp.toPx(), 3.2.dp.toPx()),
        )
    }
}

private fun DrawScope.drawDiwaliScene(p: Float) {
    val w = size.width
    val h = size.height - 26.dp.toPx()

    // 3 warm leuchtende Diya-Öllampen mit flackernden Flammen & goldenem Lichterglanz
    val positions = listOf(0.24f, 0.50f, 0.76f)
    positions.forEachIndexed { idx, fx ->
        val dx = w * fx
        val baseY = h * 0.76f
        val flicker = 0.78f + 0.22f * sin(p * 24f + idx * 1.9f)
        val bowl = Path().apply {
            moveTo(dx - 16.dp.toPx(), baseY - 8.dp.toPx())
            lineTo(dx + 16.dp.toPx(), baseY - 8.dp.toPx())
            lineTo(dx + 9.dp.toPx(), baseY)
            lineTo(dx - 9.dp.toPx(), baseY)
            close()
        }
        drawPath(bowl, color = Color(0xFFD9722A))
        drawCircle(LoeweAmber.copy(alpha = 0.30f * flicker), radius = 18.dp.toPx(), center = Offset(dx, baseY - 20.dp.toPx()))
        drawOval(Color(0xFFFFD84D).copy(alpha = flicker), topLeft = Offset(dx - 5.dp.toPx(), baseY - 28.dp.toPx()), size = Size(10.dp.toPx(), 18.dp.toPx()))
        drawOval(SeasonOledText, topLeft = Offset(dx - 2.4.dp.toPx(), baseY - 20.dp.toPx()), size = Size(4.8.dp.toPx(), 9.dp.toPx()))
    }

    // Goldene funkelnde Sterne darüber
    for (i in 0 until 12) {
        val sx = w * ((i * 29 % 88 + 6) / 100f)
        val sy = h * ((i * 17 % 38 + 8) / 100f)
        val glow = 0.45f + 0.55f * abs(sin(p * 10f + i * 1.1f))
        drawCircle(Color(0xFFFFE57F).copy(alpha = glow), radius = 2.dp.toPx(), center = Offset(sx, sy))
    }
}
