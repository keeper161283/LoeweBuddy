package de.loewe.remote.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.network.LoeweTvApp
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum

/**
 * Typische, offline-fähige Vektor-App-Logos für die TV-Apps in der Assist-Ansicht,
 * im Such-/Start-Dialog und in den Setup-Sichtbarkeitsoptionen.
 */
@Composable
fun TvAppLogoIcon(
    app: LoeweTvApp,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
) {
    when (app.id) {
        LoeweTvApp.ID_YOUTUBE -> YouTubeLogo(size = size, modifier = modifier)
        LoeweTvApp.ID_ARD -> ArdMediathekLogo(size = size, modifier = modifier)
        LoeweTvApp.ID_ZDF -> ZdfMediathekLogo(size = size, modifier = modifier)
        LoeweTvApp.ID_ARTE -> ArteLogo(size = size, modifier = modifier)
        LoeweTvApp.ID_TIDAL -> TidalLogo(size = size, modifier = modifier)
        LoeweTvApp.ID_BROWSER -> TvBrowserLogo(size = size, modifier = modifier)
        LoeweTvApp.ID_HBBTV -> HbbTvRedButtonLogo(size = size, modifier = modifier)
        "netflix" -> NetflixLogo(size = size, modifier = modifier)
        "spotify" -> SpotifyLogo(size = size, modifier = modifier)
        "plex" -> PlexLogo(size = size, modifier = modifier)
        "disney_plus" -> DisneyPlusLogo(size = size, modifier = modifier)
        "dazn" -> DaznLogo(size = size, modifier = modifier)
        "deezer" -> DeezerLogo(size = size, modifier = modifier)
        "vimeo" -> VimeoLogo(size = size, modifier = modifier)
        else -> GenericTvAppLogo(app = app, size = size, modifier = modifier)
    }
}

@Composable
private fun YouTubeLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val rectTop = h * 0.14f
        val rectH = h * 0.72f
        val corner = CornerRadius(h * 0.19f, h * 0.19f)
        drawRoundRect(
            color = Color(0xFFFF0000),
            topLeft = Offset(w * 0.04f, rectTop),
            size = Size(w * 0.92f, rectH),
            cornerRadius = corner,
        )
        val play = Path().apply {
            moveTo(w * 0.41f, h * 0.34f)
            lineTo(w * 0.67f, h * 0.50f)
            lineTo(w * 0.41f, h * 0.66f)
            close()
        }
        drawPath(path = play, color = Color.White)
    }
}

@Composable
private fun ArdMediathekLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val radius = minOf(w, h) * 0.46f
        val center = Offset(w / 2f, h / 2f)
        drawCircle(color = Color(0xFF003B7E), radius = radius, center = center)
        drawCircle(
            color = Color(0xFF5FA8D3),
            radius = radius,
            center = center,
            style = Stroke(width = (w * 0.05f).coerceAtLeast(1.2f)),
        )
        // Charakteristische ARD-"1" mit geschwungenem Anstrich
        val one = Path().apply {
            moveTo(w * 0.58f, h * 0.22f)
            lineTo(w * 0.58f, h * 0.78f)
            lineTo(w * 0.47f, h * 0.78f)
            lineTo(w * 0.47f, h * 0.42f)
            quadraticTo(w * 0.42f, h * 0.46f, w * 0.34f, h * 0.47f)
            lineTo(w * 0.34f, h * 0.36f)
            quadraticTo(w * 0.45f, h * 0.33f, w * 0.49f, h * 0.22f)
            close()
        }
        drawPath(path = one, color = Color.White)
    }
}

@Composable
private fun ZdfMediathekLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(size * 0.54f)
                    .clip(CircleShape)
                    .background(Color(0xFFFA7D19)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "2",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = (size.value * 0.34f).sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    maxLines = 1,
                )
            }
            Text(
                text = "DF",
                color = Color(0xFFFA7D19),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = (size.value * 0.28f).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.4).sp,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ArteLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFFFA481C)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "arte",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = (size.value * 0.33f).sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.2.sp,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun TidalLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF101317))
            .border(1.dp, LoeweHairline, RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val r = w * 0.135f
            fun drawDiamond(cx: Float, cy: Float) {
                val p = Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + r, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx - r, cy)
                    close()
                }
                drawPath(path = p, color = Color.White)
            }
            // Klassische TIDAL 4-Diamanten-Anordnung (3 oben, 1 zentriert darunter)
            drawDiamond(w * 0.23f, h * 0.38f)
            drawDiamond(w * 0.50f, h * 0.38f)
            drawDiamond(w * 0.77f, h * 0.38f)
            drawDiamond(w * 0.50f, h * 0.65f)
        }
    }
}

@Composable
private fun TvBrowserLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (w * 0.065f).coerceAtLeast(1.4f)
        val radius = minOf(w, h) * 0.40f
        val cx = w / 2f
        val cy = h / 2f
        drawCircle(color = Color(0xFF1A2A38), radius = radius, center = Offset(cx, cy))
        drawCircle(color = LoeweIceBlue, radius = radius, center = Offset(cx, cy), style = Stroke(width = stroke))
        drawOval(
            color = LoeweIceBlue,
            topLeft = Offset(cx - radius * 0.48f, cy - radius),
            size = Size(radius * 0.96f, radius * 2f),
            style = Stroke(width = stroke * 0.85f),
        )
        drawLine(
            color = LoeweIceBlue,
            start = Offset(cx - radius, cy),
            end = Offset(cx + radius, cy),
            strokeWidth = stroke * 0.85f,
        )
        drawLine(
            color = LoeweIceBlue,
            start = Offset(cx - radius * 0.86f, cy - radius * 0.45f),
            end = Offset(cx + radius * 0.86f, cy - radius * 0.45f),
            strokeWidth = stroke * 0.7f,
        )
        drawLine(
            color = LoeweIceBlue,
            start = Offset(cx - radius * 0.86f, cy + radius * 0.45f),
            end = Offset(cx + radius * 0.86f, cy + radius * 0.45f),
            strokeWidth = stroke * 0.7f,
        )
    }
}

@Composable
private fun HbbTvRedButtonLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(
            color = Color(0xFF1A1D22),
            topLeft = Offset(w * 0.08f, h * 0.14f),
            size = Size(w * 0.84f, h * 0.72f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
        )
        drawRoundRect(
            color = Color(0xFF4A505A),
            topLeft = Offset(w * 0.08f, h * 0.14f),
            size = Size(w * 0.84f, h * 0.72f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
            style = Stroke(width = (w * 0.05f).coerceAtLeast(1.2f)),
        )
        drawCircle(
            color = Color(0xFFE53935),
            radius = minOf(w, h) * 0.22f,
            center = Offset(w / 2f, h / 2f),
        )
    }
}

@Composable
private fun NetflixLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF111111)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val barW = w * 0.18f
            val top = h * 0.14f
            val bottom = h * 0.86f
            drawRect(color = Color(0xFFB20710), topLeft = Offset(w * 0.22f, top), size = Size(barW, bottom - top))
            drawRect(color = Color(0xFFB20710), topLeft = Offset(w * 0.60f, top), size = Size(barW, bottom - top))
            val diag = Path().apply {
                moveTo(w * 0.22f, top)
                lineTo(w * 0.40f, top)
                lineTo(w * 0.78f, bottom)
                lineTo(w * 0.60f, bottom)
                close()
            }
            drawPath(path = diag, color = Color(0xFFE50914))
        }
    }
}

@Composable
private fun SpotifyLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val radius = minOf(w, h) * 0.45f
        drawCircle(color = Color(0xFF1DB954), radius = radius, center = Offset(w / 2f, h / 2f))
        val stroke = (w * 0.075f).coerceAtLeast(1.5f)
        fun drawWave(yFrac: Float, xInset: Float) {
            val p = Path().apply {
                moveTo(w * xInset, h * yFrac)
                quadraticTo(w * 0.50f, h * (yFrac - 0.10f), w * (1f - xInset), h * (yFrac + 0.03f))
            }
            drawPath(path = p, color = Color(0xFF0E1410), style = Stroke(width = stroke, cap = StrokeCap.Round))
        }
        drawWave(0.38f, 0.25f)
        drawWave(0.52f, 0.29f)
        drawWave(0.65f, 0.33f)
    }
}

@Composable
private fun PlexLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF1F2326)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val chevron = Path().apply {
                moveTo(w * 0.30f, h * 0.18f)
                lineTo(w * 0.52f, h * 0.18f)
                lineTo(w * 0.74f, h * 0.50f)
                lineTo(w * 0.52f, h * 0.82f)
                lineTo(w * 0.30f, h * 0.82f)
                lineTo(w * 0.52f, h * 0.50f)
                close()
            }
            drawPath(path = chevron, color = Color(0xFFE5A00D))
        }
    }
}

@Composable
private fun DisneyPlusLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF113CCF)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "D+",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = (size.value * 0.40f).sp,
                fontWeight = FontWeight.ExtraBold,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun DaznLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .background(Color(0xFF0C0E10))
            .border(1.5.dp, Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "DAZN",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = (size.value * 0.24f).sp,
                fontWeight = FontWeight.Black,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun DeezerLogo(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cols = listOf(Color(0xFFA238FF), Color(0xFF00C7F2), Color(0xFF29D967), Color(0xFFFFB703))
        val heights = listOf(0.42f, 0.65f, 0.82f, 0.55f)
        val barW = w * 0.16f
        val gap = w * 0.06f
        val startX = (w - (barW * 4 + gap * 3)) / 2f
        cols.forEachIndexed { i, c ->
            val bh = h * heights[i]
            drawRect(
                color = c,
                topLeft = Offset(startX + i * (barW + gap), h * 0.86f - bh),
                size = Size(barW, bh),
            )
        }
    }
}

@Composable
private fun VimeoLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF1AB7EA)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "v",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = (size.value * 0.56f).sp,
                fontWeight = FontWeight.ExtraBold,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun GenericTvAppLogo(app: LoeweTvApp, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(3.dp))
            .background(LoeweObsidian)
            .border(1.dp, Color(app.accentHex), RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = app.shortBadge.take(4),
            color = LoewePlatinum,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = (size.value * 0.26f).sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
    }
}
