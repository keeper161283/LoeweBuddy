package de.loewe.remote.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.dp
import de.loewe.remote.data.persistence.AssistSeasonAnimation
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweRed
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

const val INTERACTIVE_SEASON_DURATION_MS = 5_800

/**
 * 10 eigenständige, vollflächige Display-Choreografien, die explizit mit den realen Elementen
 * des Assist-Media-OLEDs interagieren (Header, Auswahlbalken, Textzeilen, Fortschrittsbalken,
 * Uhrzeit & Live-Akku). Jedes der 12 Saison-Themen besitzt eigene Figuren, Farben & Titel
 * für alle 10 Verhaltensweisen (= 120 einzigartige Display-Animationen).
 */
enum class SeasonPlayBehavior {
    /** 1. Klettert an den Textzeilen von unten (Uhr-Leiste) bis ganz nach oben zum Titeltext hoch. */
    CLIMB_TEXT_LADDER,

    /** 2. Hüpft zeilenweise im Parkour über die Textzeilen und löst dabei Lichtwellen auf dem Text aus. */
    ROW_HOP_PARKOUR,

    /** 3. Seilt sich vom Titeltext oben ab, schwingt vor der aktuellen Sendung und winkt. */
    HEADER_SWING_PEEK,

    /** 4. Surft rasant über den hellblauen Auswahlbalken inkl. Looping & Glitzerspur. */
    TEXT_HIGHLIGHT_SURF,

    /** 5. Spielt gezielt mit Uhrzeit (links unten) und Live-Akkusymbol (rechts unten). */
    BATTERY_SNACK_CHARGE,

    /** 6. Fliegt in eleganter S-Kurve quer über alle Zeilen und hinterlässt Themen-Partikel. */
    DIAGONAL_FLYOVER,

    /** 7. Spickt nacheinander spielerisch links, rechts und kopfüber oben über die Displaykante. */
    EDGE_CURTAIN_PEEK,

    /** 8. Schwenkt einen leuchtenden Themen-Lichtkegel / Scheinwerfer über die aktuellen Textzeilen. */
    TEXT_SPOTLIGHT_SCAN,

    /** 9. Nutzt den DR+-/Lautstärkebalken als Trampolin für einen hohen 360°-Salto bis zum Titel. */
    BAR_TRAMPOLINE_FLIP,

    /** 10. Läuft eine komplette Parade einmal rund um den Display-Rahmen bis zum Finale in der Mitte. */
    FULLSCREEN_PARADE_ORBIT,
}

data class InteractiveSeasonVariant(
    val index: Int,
    val season: AssistSeasonAnimation,
    val behavior: SeasonPlayBehavior,
    val title: String,
)

/**
 * Liefert exakt 10 themenspezifische interaktive Display-Animationen für jedes der 12 Saison-Themen.
 */
fun interactiveVariantsForSeason(season: AssistSeasonAnimation): List<InteractiveSeasonVariant> {
    val titles: List<String> = when (season) {
        AssistSeasonAnimation.CHRISTMAS -> listOf(
            "Wichtel klettert am Text",
            "Rentier hüpft über Zeilen",
            "Zuckerstange schwingt am Titel",
            "Schlitten surft auf Balken",
            "Stern lädt Uhr & Akku",
            "Sternschnuppe quer übers OLED",
            "Nikolaus spickt am Rand",
            "Adventskerze leuchtet Text an",
            "Schneemann-Salto vom Balken",
            "Lichterkette umrahmt Display",
        )
        AssistSeasonAnimation.NEW_YEAR -> listOf(
            "Rakete zündet Feuerwerk",
            "Sektflasche ploppt auf",
            "Wunderkerze & Raketenblitz",
            "Komet & Feuerwerk am Balken",
            "Countdown & Sekt-Pop",
            "Feuerwerk quer übers OLED",
            "Sektflasche spickt & ploppt",
            "Party-Spot & Feuerwerk",
            "Raketen-Salto + Feuerwerk",
            "Silvester-Lichtlauf & Sekt",
        )
        AssistSeasonAnimation.WINTER -> listOf(
            "Pinguin klettert am Text",
            "Schneeball hüpft über Zeilen",
            "Eiszapfen schwingt am Titel",
            "Snowboard surft auf Balken",
            "Frostkristall an Uhr & Akku",
            "Schneesturm quer übers OLED",
            "Eisbär spickt am Rand",
            "Polarlicht strahlt über Text",
            "Flocken-Salto vom Balken",
            "Eisrahmen umrundet Display",
        )
        AssistSeasonAnimation.LUNAR_NEW_YEAR -> listOf(
            "Laterne klettert am Text",
            "Löwentanz hüpft über Zeilen",
            "Seidenquaste schwingt am Titel",
            "Golddrache surft auf Balken",
            "Glücksmünze an Uhr & Akku",
            "Drachenflug quer übers OLED",
            "Panda spickt am Rand",
            "Laternenlicht über Textzeilen",
            "Knaller-Salto vom Balken",
            "Drachenparade am Displayrand",
        )
        AssistSeasonAnimation.CARNIVAL -> listOf(
            "Narr klettert am Text",
            "Luftballon hüpft über Zeilen",
            "Maske schwingt am Titel",
            "Luftschlange surft auf Balken",
            "Konfetti-Spaß an Uhr & Akku",
            "Kamelle-Regen quer übers OLED",
            "Harlekin spickt am Rand",
            "Bühnenspot über Textzeilen",
            "Jongleur-Salto vom Balken",
            "Umzugs-Parade am Rahmen",
        )
        AssistSeasonAnimation.HANAMI -> listOf(
            "Kirschzweig rankt am Text",
            "Koi springt über Zeilen",
            "Windspiel schwingt am Titel",
            "Blütenboot surft auf Balken",
            "Kranich spielt an Uhr & Akku",
            "Sakura-Sturm quer übers OLED",
            "Winkekatze spickt am Rand",
            "Mondschein-Laterne über Text",
            "Blüten-Salto vom Balken",
            "Kirschblüten-Rahmenlauf",
        )
        AssistSeasonAnimation.EASTER -> listOf(
            "Küken klettert am Text",
            "Osterhase hüpft über Zeilen",
            "Osterei schwingt am Titel",
            "Farb-Ei rollt über Balken",
            "Karotte & Korb an Uhr & Akku",
            "Singvogel quer übers OLED",
            "Hasenohren spicken am Rand",
            "Sonnenstrahl über Textzeilen",
            "Hasen-Salto vom Balken",
            "Ostereier-Suche am Rahmen",
        )
        AssistSeasonAnimation.HALLOWEEN -> listOf(
            "Spinne klettert am Text",
            "Kürbis hüpft über Zeilen",
            "Spinnenfaden schwingt am Titel",
            "Hexenbesen surft auf Balken",
            "Geist spukt an Uhr & Akku",
            "Fledermäuse quer übers OLED",
            "Schwarze Katze spickt am Rand",
            "Vollmond-Licht über Text",
            "Kürbis-Salto vom Balken",
            "Geister-Spuk um den Rahmen",
        )
        AssistSeasonAnimation.DIWALI -> listOf(
            "Goldranke klettert am Text",
            "Diya-Flamme hüpft über Zeilen",
            "Lotus-Ampel schwingt am Titel",
            "Rangoli surft auf Balken",
            "Lichter-Segen an Uhr & Akku",
            "Goldfunken quer übers OLED",
            "Pfauenfeder spickt am Rand",
            "Tempel-Licht über Textzeilen",
            "Feuerwerk-Salto vom Balken",
            "Lichterkranz um das Display",
        )
        AssistSeasonAnimation.SPRING -> listOf(
            "Marienkäfer klettert am Text",
            "Frosch hüpft über Zeilen",
            "Raupe schwingt am Titel",
            "Schmetterling surft auf Balken",
            "Biene summt an Uhr & Akku",
            "Falterflug quer übers OLED",
            "Rotkehlchen spickt am Rand",
            "Frühlingssonne über Text",
            "Blüten-Salto vom Balken",
            "Blumenwiese am Displayrand",
        )
        AssistSeasonAnimation.SUMMER -> listOf(
            "Krabbe klettert am Text",
            "Wasserball hüpft über Zeilen",
            "Palmenblatt schwingt am Titel",
            "Surfbrett surft auf Balken",
            "Eis am Stiel an Uhr & Akku",
            "Möwe fliegt quer übers OLED",
            "Seestern spickt am Rand",
            "Sonnen-Spot über Textzeilen",
            "Delfin-Salto vom Balken",
            "Sommerwellen am Displayrand",
        )
        AssistSeasonAnimation.AUTUMN -> listOf(
            "Eichhörnchen klettert am Text",
            "Kastanie hüpft über Zeilen",
            "Papierdrachen schwingt am Titel",
            "Ahornblatt surft auf Balken",
            "Igel rollt an Uhr & Akku",
            "Herbstwind quer übers OLED",
            "Eule spickt am Rand",
            "Laternenlicht über Textzeilen",
            "Blatt-Salto vom Balken",
            "Goldlaub-Lauf am Rahmen",
        )
    }
    return SeasonPlayBehavior.entries.mapIndexed { idx, behavior ->
        InteractiveSeasonVariant(
            index = idx,
            season = season,
            behavior = behavior,
            title = titles[idx],
        )
    }
}

private data class SeasonVisualPalette(
    val primary: Color,
    val secondary: Color,
    val glow: Color,
    val trail: Color,
)

private fun paletteFor(season: AssistSeasonAnimation): SeasonVisualPalette = when (season) {
    AssistSeasonAnimation.CHRISTMAS -> SeasonVisualPalette(LoeweRed, Color(0xFFFFD86B), Color(0xFF39C483), Color.White)
    AssistSeasonAnimation.NEW_YEAR -> SeasonVisualPalette(Color(0xFFFFD86B), Color(0xFF70D8FF), Color(0xFFFF7AA2), Color(0xFFFFF3C4))
    AssistSeasonAnimation.WINTER -> SeasonVisualPalette(Color(0xFFAEE4FF), Color.White, Color(0xFF56C2F0), Color(0xFFD6F3FF))
    AssistSeasonAnimation.LUNAR_NEW_YEAR -> SeasonVisualPalette(Color(0xFFE63946), Color(0xFFFFD166), Color(0xFFFF9F1C), Color(0xFFFFE599))
    AssistSeasonAnimation.CARNIVAL -> SeasonVisualPalette(Color(0xFFFF4D94), Color(0xFFFFD166), Color(0xFF4CC9F0), Color(0xFF80ED99))
    AssistSeasonAnimation.HANAMI -> SeasonVisualPalette(Color(0xFFFFB7D5), Color(0xFFFFE3F0), Color(0xFFE63946), Color(0xFFFFC9E0))
    AssistSeasonAnimation.EASTER -> SeasonVisualPalette(Color(0xFFFFE066), Color(0xFF8BE28B), Color(0xFFFF9EC9), Color(0xFF9BE7FF))
    AssistSeasonAnimation.HALLOWEEN -> SeasonVisualPalette(Color(0xFFFF8C24), Color(0xFFB57BFF), Color(0xFF72EFDD), Color(0xFFFFC069))
    AssistSeasonAnimation.DIWALI -> SeasonVisualPalette(Color(0xFFFFB703), Color(0xFFFF595E), Color(0xFFFFE066), Color(0xFFFF924C))
    AssistSeasonAnimation.SPRING -> SeasonVisualPalette(Color(0xFF72DD7B), Color(0xFFFF9CC2), Color(0xFFFFE066), Color(0xFFB7F4BD))
    AssistSeasonAnimation.SUMMER -> SeasonVisualPalette(Color(0xFFFFD166), Color(0xFF3EC6FF), Color(0xFFFF6B6B), Color(0xFF90E0EF))
    AssistSeasonAnimation.AUTUMN -> SeasonVisualPalette(Color(0xFFE86F2C), Color(0xFFF4B942), Color(0xFFC84B31), Color(0xFFFFCF70))
}

/**
 * Transparenter, vollflächiger OLED-Animations-Layer, der **direkt über dem echten Live-Display**
 * der Assist Media läuft (ohne den Text zu verdecken) und mit den angezeigten Zeilen, dem
 * Auswahlbalken, dem Fortschrittsbalken sowie Uhrzeit & Akku interagiert.
 */
@Composable
fun AssistMediaInteractiveSeasonOverlay(
    season: AssistSeasonAnimation,
    variantIndex: Int,
    triggerId: Long,
    barFraction: Float = 0.55f,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeIdx = ((variantIndex % SeasonPlayBehavior.entries.size) + SeasonPlayBehavior.entries.size) % SeasonPlayBehavior.entries.size
    val behavior = SeasonPlayBehavior.entries[safeIdx]
    val progress = remember(season, safeIdx, triggerId) { Animatable(0f) }

    LaunchedEffect(season, safeIdx, triggerId) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = INTERACTIVE_SEASON_DURATION_MS,
                easing = LinearEasing,
            ),
        )
        onFinished()
    }

    val p = progress.value
    val fadeAlpha = when {
        p < 0.08f -> (p / 0.08f).coerceIn(0f, 1f)
        p > 0.90f -> ((1f - p) / 0.10f).coerceIn(0f, 1f)
        else -> 1f
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val pal = paletteFor(season)
        when (behavior) {
            SeasonPlayBehavior.CLIMB_TEXT_LADDER ->
                drawClimbTextLadder(season, pal, p, fadeAlpha)
            SeasonPlayBehavior.ROW_HOP_PARKOUR ->
                drawRowHopParkour(season, pal, p, fadeAlpha)
            SeasonPlayBehavior.HEADER_SWING_PEEK ->
                drawHeaderSwingPeek(season, pal, p, fadeAlpha)
            SeasonPlayBehavior.TEXT_HIGHLIGHT_SURF ->
                drawHighlightSurf(season, pal, p, fadeAlpha)
            SeasonPlayBehavior.BATTERY_SNACK_CHARGE ->
                drawBatteryAndClockPlay(season, pal, p, fadeAlpha)
            SeasonPlayBehavior.DIAGONAL_FLYOVER ->
                drawDiagonalFlyover(season, pal, p, fadeAlpha)
            SeasonPlayBehavior.EDGE_CURTAIN_PEEK ->
                drawEdgeCurtainPeek(season, pal, p, fadeAlpha)
            SeasonPlayBehavior.TEXT_SPOTLIGHT_SCAN ->
                drawTextSpotlightScan(season, pal, p, fadeAlpha)
            SeasonPlayBehavior.BAR_TRAMPOLINE_FLIP ->
                drawBarTrampolineFlip(season, pal, p, fadeAlpha, barFraction)
            SeasonPlayBehavior.FULLSCREEN_PARADE_ORBIT ->
                drawFullscreenParadeOrbit(season, pal, p, fadeAlpha)
        }
        // Neujahr-Special: Rakete zündet zwischendurch buntes Feuerwerk oder Sektflasche ploppt auf!
        if (season == AssistSeasonAnimation.NEW_YEAR) {
            drawNewYearDynamicExtras(behavior = behavior, pal = pal, p = p, alpha = fadeAlpha)
        }
    }
}

/**
 * Zusätzliche dynamische Neujahrs-Effekte über dem Live-OLED:
 * - Zündet zwischendurch mehrfarbige Feuerwerks-Explosionen von der Rakete aus.
 * - Lässt an den Sekt-Stationen eine dunkelgrün-goldene Sektflasche mit fliegendem Korken
 *   und sprudelnder Schaumfontäne aufploppen!
 */
private fun DrawScope.drawNewYearDynamicExtras(
    behavior: SeasonPlayBehavior,
    pal: SeasonVisualPalette,
    p: Float,
    alpha: Float,
) {
    val w = size.width
    val h = size.height
    val showChampagne = behavior == SeasonPlayBehavior.ROW_HOP_PARKOUR ||
        behavior == SeasonPlayBehavior.BATTERY_SNACK_CHARGE ||
        behavior == SeasonPlayBehavior.EDGE_CURTAIN_PEEK ||
        behavior == SeasonPlayBehavior.FULLSCREEN_PARADE_ORBIT

    if (showChampagne) {
        val anchorX = when (behavior) {
            SeasonPlayBehavior.EDGE_CURTAIN_PEEK -> w * 0.82f
            SeasonPlayBehavior.BATTERY_SNACK_CHARGE -> w * 0.22f
            else -> w * 0.18f
        }
        val tiltDeg = if (anchorX > w * 0.5f) -26f else 26f
        drawNewYearChampagnePop(
            bottleAnchor = Offset(anchorX, h * 0.78f),
            tiltDeg = tiltDeg,
            p = p,
            alpha = alpha,
        )
    }

    // Raketen-Feuerwerks-Explosionen zwischendurch (2 bis 3 versetzte Bursts)
    val bursts = when (behavior) {
        SeasonPlayBehavior.CLIMB_TEXT_LADDER -> listOf(
            Triple(Offset(w * 0.50f, h * 0.18f), 0.66f, Color(0xFFFFD86B)),
            Triple(Offset(w * 0.76f, h * 0.34f), 0.78f, Color(0xFF70D8FF)),
        )
        SeasonPlayBehavior.DIAGONAL_FLYOVER -> listOf(
            Triple(Offset(w * 0.36f, h * 0.42f), 0.34f, Color(0xFFFF6B8B)),
            Triple(Offset(w * 0.70f, h * 0.24f), 0.60f, Color(0xFFFFD86B)),
            Triple(Offset(w * 0.52f, h * 0.56f), 0.76f, LoeweEmerald),
        )
        SeasonPlayBehavior.BAR_TRAMPOLINE_FLIP -> listOf(
            Triple(Offset(w * 0.50f, h * 0.22f), 0.46f, Color(0xFFFFD86B)),
            Triple(Offset(w * 0.26f, h * 0.36f), 0.62f, Color(0xFFFF6B8B)),
            Triple(Offset(w * 0.74f, h * 0.36f), 0.66f, Color(0xFF70D8FF)),
        )
        SeasonPlayBehavior.ROW_HOP_PARKOUR,
        SeasonPlayBehavior.EDGE_CURTAIN_PEEK,
        -> listOf(
            Triple(Offset(w * 0.58f, h * 0.28f), 0.54f, pal.secondary),
        )
        else -> listOf(
            Triple(Offset(w * 0.30f, h * 0.28f), 0.38f, Color(0xFFFFD86B)),
            Triple(Offset(w * 0.72f, h * 0.34f), 0.64f, Color(0xFFFF6B8B)),
        )
    }
    bursts.forEach { (center, startP, burstColor) ->
        drawNewYearRocketFireworkBurst(
            center = center,
            localP = ((p - startP) / 0.28f).coerceIn(0f, 1f),
            primaryColor = burstColor,
            secondaryColor = pal.secondary,
            alpha = alpha,
        )
    }
}

/**
 * Zeichnet eine knallige, scharf gezeichnete OLED-Feuerwerks-Explosion mit Funken-Strahlen
 * und abfallenden Glitzersternen.
 */
private fun DrawScope.drawNewYearRocketFireworkBurst(
    center: Offset,
    localP: Float,
    primaryColor: Color,
    secondaryColor: Color,
    alpha: Float,
) {
    if (localP <= 0.01f || localP >= 0.99f) return
    val ease = 1f - (1f - localP) * (1f - localP)
    val fade = (1f - localP).coerceIn(0f, 1f) * alpha
    val maxR = 30.dp.toPx() * ease

    // Kurzer heller Kernblitz beim Auslösen
    if (localP < 0.25f) {
        val flashAlpha = (1f - localP / 0.25f) * alpha
        drawCircle(
            color = Color.White.copy(alpha = flashAlpha * 0.9f),
            radius = (4f + localP * 26f).dp.toPx(),
            center = center,
        )
    }

    val rays = 14
    for (i in 0 until rays) {
        val angle = (i * (360f / rays) + localP * 14f) * (PI / 180.0)
        val innerR = maxR * 0.32f
        val gravity = localP * localP * 9.dp.toPx()
        val start = Offset(
            center.x + cos(angle).toFloat() * innerR,
            center.y + sin(angle).toFloat() * innerR + gravity * 0.3f,
        )
        val end = Offset(
            center.x + cos(angle).toFloat() * maxR,
            center.y + sin(angle).toFloat() * maxR + gravity,
        )
        val rayColor = if (i % 3 == 0) Color.White else if (i % 2 == 0) primaryColor else secondaryColor
        drawLine(
            color = rayColor.copy(alpha = fade),
            start = start,
            end = end,
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = Color.White.copy(alpha = fade * 0.95f),
            radius = 1.3.dp.toPx(),
            center = end,
        )
    }
}

/**
 * Zeichnet eine schräg ins Display ragende dunkelgrün-goldene Sektflasche, die sich kurz schüttelt,
 * dann den Korken mit sichtbarem Druckring & sprudelnder Schaum-Fontäne quer übers OLED abfeuert!
 */
private fun DrawScope.drawNewYearChampagnePop(
    bottleAnchor: Offset,
    tiltDeg: Float,
    p: Float,
    alpha: Float,
) {
    if (p < 0.08f || p > 0.92f) return
    val appearAlpha = when {
        p < 0.16f -> (p - 0.08f) / 0.08f
        p > 0.82f -> (0.92f - p) / 0.10f
        else -> 1f
    }.coerceIn(0f, 1f) * alpha

    // Vor dem Pop (0.12..0.34): Flasche wackelt aufgeregt; bei p = 0.34: PLOPP!
    val popP = 0.34f
    val shake = if (p < popP) sin(p * 75f) * 6f else if (p < popP + 0.08f) -8f * (1f - (p - popP) / 0.08f) else 0f
    val angleDeg = tiltDeg + shake
    val angleRad = (angleDeg - 90f) * (PI / 180.0)
    val bottleLen = 28.dp.toPx()
    val neckTip = Offset(
        bottleAnchor.x + cos(angleRad).toFloat() * bottleLen,
        bottleAnchor.y + sin(angleRad).toFloat() * bottleLen,
    )

    // Sektflasche (dunkelgrüner Körper, goldener Hals & Etikett)
    rotate(degrees = angleDeg, pivot = bottleAnchor) {
        val bottleGreen = Color(0xFF1F6A43)
        val foilGold = Color(0xFFFFD86B)
        // Körper
        drawRoundRect(
            color = bottleGreen.copy(alpha = appearAlpha),
            topLeft = Offset(bottleAnchor.x - 6.dp.toPx(), bottleAnchor.y - 14.dp.toPx()),
            size = Size(12.dp.toPx(), 18.dp.toPx()),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
        // Gold-Etikett
        drawRect(
            color = foilGold.copy(alpha = appearAlpha),
            topLeft = Offset(bottleAnchor.x - 5.dp.toPx(), bottleAnchor.y - 8.dp.toPx()),
            size = Size(10.dp.toPx(), 5.dp.toPx()),
        )
        // Flaschenhals mit Goldfolie
        drawRect(
            color = foilGold.copy(alpha = appearAlpha),
            topLeft = Offset(bottleAnchor.x - 2.4.dp.toPx(), bottleAnchor.y - 26.dp.toPx()),
            size = Size(4.8.dp.toPx(), 13.dp.toPx()),
        )
        // Korken vor dem Aufploppen noch im Hals
        if (p < popP) {
            drawRoundRect(
                color = Color(0xFFD29B5A).copy(alpha = appearAlpha),
                topLeft = Offset(bottleAnchor.x - 2.8.dp.toPx(), bottleAnchor.y - 30.dp.toPx()),
                size = Size(5.6.dp.toPx(), 4.5.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
            )
        }
    }

    // Nach dem Plopp: Korken fliegt im hohen Bogen davon + Druckring + sprudelnde Sekt-Fontäne!
    if (p >= popP) {
        val t = ((p - popP) / 0.56f).coerceIn(0f, 1f)
        val dirX = if (tiltDeg >= 0f) 1f else -1f

        // Sichtbarer Druckring direkt am Flaschenhals
        if (t < 0.25f) {
            val ringP = t / 0.25f
            drawCircle(
                color = Color.White.copy(alpha = (1f - ringP) * 0.85f * appearAlpha),
                radius = (4f + ringP * 16f).dp.toPx(),
                center = neckTip,
                style = Stroke(width = 1.6.dp.toPx()),
            )
        }

        // Fliegender Korken (ballistische Parabel quer übers Display)
        val corkX = neckTip.x + dirX * (t * 95.dp.toPx())
        val corkY = neckTip.y - (sin(t * PI.toFloat()) * 42.dp.toPx() + (1f - t) * 10.dp.toPx()) + t * t * 32.dp.toPx()
        rotate(degrees = t * 540f * dirX, pivot = Offset(corkX, corkY)) {
            drawRoundRect(
                color = Color(0xFFD8A05E).copy(alpha = (1f - t * 0.5f) * appearAlpha),
                topLeft = Offset(corkX - 3.dp.toPx(), corkY - 2.dp.toPx()),
                size = Size(6.dp.toPx(), 4.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
            )
        }

        // Sprudelnde gold-weiße Champagner-Bläschen & Schaum-Strahlen
        for (i in 0 until 14) {
            val bubbleT = ((t * 1.45f) - (i % 5) * 0.09f).coerceIn(0f, 1f)
            if (bubbleT <= 0.01f || bubbleT >= 0.99f) continue
            val spread = ((i - 6.5f) * 3.8f) * (PI / 180.0)
            val sprayAngle = angleRad + spread
            val dist = bubbleT * (24f + (i % 4) * 14f).dp.toPx()
            val bx = neckTip.x + cos(sprayAngle).toFloat() * dist
            val by = neckTip.y + sin(sprayAngle).toFloat() * dist + bubbleT * bubbleT * 22.dp.toPx()
            val bColor = if (i % 2 == 0) Color(0xFFFFF4C2) else Color(0xFFFFD86B)
            drawCircle(
                color = bColor.copy(alpha = (1f - bubbleT) * 0.92f * appearAlpha),
                radius = (1.3f + (i % 3) * 0.7f).dp.toPx(),
                center = Offset(bx, by),
            )
        }
    }
}

// =============================================================================
// 10 VOLLFLÄCHIGE INTERAKTIVE DISPLAY-CHOREOGRAFIEN
// =============================================================================

/**
 * 1. Am Text hochklettern: Figur greift an den Textzeilen (Zeile 4 -> 3 -> 2 -> Highlight -> Header)
 * wie an einer Leiter hoch, winkt oben vom Titel und gleitet an einem Glitzerfaden wieder hinab!
 */
private fun DrawScope.drawClimbTextLadder(
    season: AssistSeasonAnimation,
    pal: SeasonVisualPalette,
    p: Float,
    alpha: Float,
) {
    val w = size.width
    val h = size.height
    val climbX = w * 0.19f
    val rowYs = listOf(0.83f, 0.67f, 0.52f, 0.37f, 0.24f, 0.12f)

    // Kleine leuchtende Griffpunkte direkt an den Textzeilen, während geklettert wird
    rowYs.forEachIndexed { idx, ry ->
        val reached = p > idx * 0.11f && p < 0.85f
        if (reached) {
            drawCircle(
                color = pal.secondary.copy(alpha = 0.55f * alpha),
                radius = 2.2.dp.toPx(),
                center = Offset(climbX - 5.dp.toPx(), h * ry),
            )
        }
    }

    val actorPos: Offset
    val tiltDeg: Float
    if (p < 0.68f) {
        // Kletter-Stufen am linken Textrand entlang nach oben
        val climbP = p / 0.68f
        val stepCount = rowYs.size - 1
        val scaled = climbP * stepCount
        val idx = scaled.toInt().coerceIn(0, stepCount - 1)
        val frac = (scaled - idx).coerceIn(0f, 1f)
        val y = h * (rowYs[idx] + (rowYs[idx + 1] - rowYs[idx]) * frac)
        val wiggleX = sin(climbP * 10f * PI.toFloat()) * 4.5.dp.toPx()
        actorPos = Offset(climbX + wiggleX, y)
        tiltDeg = sin(climbP * 10f * PI.toFloat()) * 14f
        // Kletter-Linie / Ranke / Faden hinter der Figur
        drawLine(
            color = pal.trail.copy(alpha = 0.45f * alpha),
            start = Offset(climbX, h * 0.84f),
            end = Offset(climbX, y),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
    } else if (p < 0.84f) {
        // Triumphierend auf dem Titeltext oben entlang laufen & Konfetti auf den Text streuen!
        val topP = (p - 0.68f) / 0.16f
        val x = climbX + (w * 0.50f - climbX) * topP
        val bounce = abs(sin(topP * 3f * PI.toFloat())) * 4.dp.toPx()
        actorPos = Offset(x, h * 0.12f - bounce)
        tiltDeg = sin(topP * 6f * PI.toFloat()) * 10f
        for (i in 0 until 6) {
            val sx = x + ((i - 2.5f) * 14f)
            val sy = h * 0.15f + topP * h * 0.45f + (i % 3) * 8.dp.toPx()
            drawSeasonSparkle(Offset(sx, sy), 2.8.dp.toPx(), pal.secondary.copy(alpha = (1f - topP * 0.5f) * alpha))
        }
    } else {
        // Sanftes Hinabgleiten quer rechts am Text vorbei
        val downP = (p - 0.84f) / 0.16f
        actorPos = Offset(w * (0.50f + downP * 0.34f), h * (0.12f + downP * 0.72f))
        tiltDeg = 18f
    }

    drawSeasonActor(season, pal, actorPos, scale = 1.05f, rotationDeg = tiltDeg, phase = p, alpha = alpha)
}

/**
 * 2. Zeilen-Parkour: Hüpft energisch von Textzeile zu Textzeile (links -> mitte -> rechts -> unten)
 * und erzeugt bei jeder Landung eine kleine leuchtende Welle direkt auf der Textzeile.
 */
private fun DrawScope.drawRowHopParkour(
    season: AssistSeasonAnimation,
    pal: SeasonVisualPalette,
    p: Float,
    alpha: Float,
) {
    val w = size.width
    val h = size.height
    val waypoints = listOf(
        Offset(w * 0.10f, h * 0.28f),
        Offset(w * 0.38f, h * 0.44f),
        Offset(w * 0.76f, h * 0.30f),
        Offset(w * 0.58f, h * 0.60f),
        Offset(w * 0.24f, h * 0.75f),
        Offset(w * 0.84f, h * 0.82f),
    )
    val hops = waypoints.size - 1
    val scaled = (p * hops).coerceIn(0f, hops - 0.001f)
    val idx = scaled.toInt()
    val frac = scaled - idx
    val start = waypoints[idx]
    val end = waypoints[idx + 1]
    val arcHeight = 20.dp.toPx() * sin(frac * PI.toFloat())
    val pos = Offset(
        x = start.x + (end.x - start.x) * frac,
        y = start.y + (end.y - start.y) * frac - arcHeight,
    )

    // Leuchtende Landewelle direkt auf der getroffenen Textzeile
    if (frac < 0.35f) {
        val ripple = frac / 0.35f
        val rw = (10f + ripple * 36f).dp.toPx()
        drawLine(
            color = pal.primary.copy(alpha = (1f - ripple) * 0.85f * alpha),
            start = Offset(start.x - rw, start.y + 4.dp.toPx()),
            end = Offset(start.x + rw, start.y + 4.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }

    // Gepunktete Sprungspur
    for (k in 1..4) {
        val tp = (frac - k * 0.07f).coerceAtLeast(0f)
        val tx = start.x + (end.x - start.x) * tp
        val ty = start.y + (end.y - start.y) * tp - 20.dp.toPx() * sin(tp * PI.toFloat())
        drawCircle(
            color = pal.trail.copy(alpha = (0.55f - k * 0.11f) * alpha),
            radius = (2.6f - k * 0.4f).dp.toPx(),
            center = Offset(tx, ty),
        )
    }

    val rot = (end.x - start.x).let { if (it >= 0f) 14f else -14f } * cos(frac * PI.toFloat())
    drawSeasonActor(season, pal, pos, scale = 1.0f, rotationDeg = rot, phase = p, alpha = alpha)
}

/**
 * 3. Vom Titeltext abseilen & schwingen: Faden/Ranke hängt direkt am Header-Text,
 * Figur pendelt über die aktuelle Sendungszeile hin und her und streut Funken.
 */
private fun DrawScope.drawHeaderSwingPeek(
    season: AssistSeasonAnimation,
    pal: SeasonVisualPalette,
    p: Float,
    alpha: Float,
) {
    val w = size.width
    val h = size.height
    val anchor = Offset(w * 0.50f, h * 0.09f)

    val ropeFraction = when {
        p < 0.22f -> p / 0.22f
        p < 0.80f -> 1f
        else -> (1f - (p - 0.80f) / 0.20f).coerceIn(0f, 1f)
    }
    val ropeLen = h * 0.50f * ropeFraction
    val swingAngleDeg = sin(p * 4.5f * PI.toFloat()) * 42f * ropeFraction
    val swingRad = swingAngleDeg * (PI / 180.0)
    val bobPos = Offset(
        x = anchor.x + (sin(swingRad) * ropeLen).toFloat(),
        y = anchor.y + (cos(swingRad) * ropeLen).toFloat(),
    )

    // Seil / Spinnenfaden / Girlande direkt am Header befestigt
    drawCircle(pal.secondary.copy(alpha = 0.85f * alpha), radius = 2.6.dp.toPx(), center = anchor)
    drawLine(
        color = pal.trail.copy(alpha = 0.72f * alpha),
        start = anchor,
        end = bobPos,
        strokeWidth = 1.5.dp.toPx(),
        cap = StrokeCap.Round,
    )

    // Kleine Glitzer-Spur am Pendelbogen
    for (i in 0 until 5) {
        val a = (swingAngleDeg - i * 7f) * (PI / 180.0)
        val sp = Offset(
            anchor.x + (sin(a) * ropeLen).toFloat(),
            anchor.y + (cos(a) * ropeLen).toFloat(),
        )
        drawSeasonSparkle(sp, (2.4f - i * 0.35f).dp.toPx(), pal.glow.copy(alpha = (0.6f - i * 0.1f) * alpha))
    }

    drawSeasonActor(season, pal, bobPos, scale = 1.12f, rotationDeg = -swingAngleDeg * 0.6f, phase = p, alpha = alpha)
}

/**
 * 4. Auf dem Auswahl-Balken surfen: Gleitet direkt auf der blauen Highlight-Zeile (y ≈ 29%)
 * von links nach rechts mit kleinem Looping in der Mitte und schimmernder Welle.
 */
private fun DrawScope.drawHighlightSurf(
    season: AssistSeasonAnimation,
    pal: SeasonVisualPalette,
    p: Float,
    alpha: Float,
) {
    val w = size.width
    val h = size.height
    val barY = h * 0.285f
    val x = w * (-0.06f + p * 1.14f)

    // Looping in der Mitte (0.38..0.64)
    val inLoop = p in 0.38f..0.64f
    val pos: Offset
    val rot: Float
    if (inLoop) {
        val lp = (p - 0.38f) / 0.26f
        val r = 18.dp.toPx()
        val theta = lp * 2f * PI.toFloat() + PI.toFloat() / 2f
        val center = Offset(w * 0.50f, barY - r)
        pos = Offset(center.x + cos(theta) * r, center.y + sin(theta) * r)
        rot = -lp * 360f
    } else {
        val wave = sin(p * 12f * PI.toFloat()) * 3.dp.toPx()
        pos = Offset(x, barY - 3.dp.toPx() + wave)
        rot = cos(p * 12f * PI.toFloat()) * 9f
    }

    // Schimmernde Surf-Welle entlang der Highlight-Zeile
    val wakeStart = (pos.x - 56.dp.toPx()).coerceAtLeast(0f)
    val wakeEnd = pos.x.coerceIn(0f, w)
    if (wakeEnd > wakeStart) {
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, pal.secondary.copy(alpha = 0.85f * alpha), pal.primary.copy(alpha = alpha)),
                startX = wakeStart,
                endX = wakeEnd,
            ),
            start = Offset(wakeStart, barY + 5.dp.toPx()),
            end = Offset(wakeEnd, barY + 5.dp.toPx()),
            strokeWidth = 2.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }

    for (i in 1..6) {
        val sx = (pos.x - i * 10.dp.toPx())
        if (sx in 0f..w) {
            drawCircle(
                color = pal.trail.copy(alpha = (0.7f - i * 0.1f) * alpha),
                radius = (2.2f - i * 0.25f).dp.toPx(),
                center = Offset(sx, barY + sin((p * 10f + i).toDouble()).toFloat() * 5.dp.toPx()),
            )
        }
    }

    drawSeasonActor(season, pal, pos, scale = 1.05f, rotationDeg = rot, phase = p, alpha = alpha)
}

/**
 * 5. Mit Uhrzeit & Akku spielen: Flitzt entlang der unteren OLED-Trennlinie (y ≈ 84%)
 * erst zur Uhrzeit (links) und dann zum Live-Akku (rechts) und lädt beide mit Funken auf!
 */
private fun DrawScope.drawBatteryAndClockPlay(
    season: AssistSeasonAnimation,
    pal: SeasonVisualPalette,
    p: Float,
    alpha: Float,
) {
    val w = size.width
    val h = size.height
    val railY = h * 0.82f
    val clockX = w * 0.13f
    val batteryX = w * 0.86f

    val pos: Offset
    val rot: Float
    if (p < 0.30f) {
        // An der Uhrzeit links klopfen / hüpfen
        val lp = p / 0.30f
        val hop = abs(sin(lp * 3f * PI.toFloat())) * 10.dp.toPx()
        pos = Offset(clockX, railY - hop)
        rot = sin(lp * 6f * PI.toFloat()) * 12f
        drawCircle(
            color = pal.secondary.copy(alpha = (0.55f * (1f - lp * 0.4f)) * alpha),
            radius = (8f + lp * 10f).dp.toPx(),
            center = Offset(clockX, h * 0.91f),
            style = Stroke(width = 1.4.dp.toPx()),
        )
    } else if (p < 0.64f) {
        // Rasch über die Trennlinie von der Uhrzeit zum Akku flitzen
        val runP = (p - 0.30f) / 0.34f
        val x = clockX + (batteryX - clockX) * runP
        val hop = abs(sin(runP * 5f * PI.toFloat())) * 6.dp.toPx()
        pos = Offset(x, railY - hop)
        rot = 10f
        // Energie-Orbs wandern mit
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(pal.glow.copy(alpha = 0.15f * alpha), pal.primary.copy(alpha = 0.85f * alpha)),
                startX = clockX,
                endX = x,
            ),
            start = Offset(clockX, h * 0.845f),
            end = Offset(x, h * 0.845f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    } else {
        // Am Live-Akku rechts tanzen & Ladefunken versprühen!
        val bp = (p - 0.64f) / 0.36f
        val hop = abs(sin(bp * 4f * PI.toFloat())) * 9.dp.toPx()
        pos = Offset(batteryX - 6.dp.toPx(), railY - hop)
        rot = sin(bp * 8f * PI.toFloat()) * 16f
        for (i in 0 until 5) {
            val ang = (bp * 360f + i * 72f) * (PI / 180.0)
            val rad = (7f + bp * 12f).dp.toPx()
            drawSeasonSparkle(
                center = Offset(batteryX + (cos(ang) * rad).toFloat(), h * 0.90f + (sin(ang) * rad * 0.55f).toFloat()),
                radius = 2.8.dp.toPx(),
                color = LoeweEmerald.copy(alpha = (1f - bp * 0.5f) * alpha),
            )
        }
    }

    drawSeasonActor(season, pal, pos, scale = 1.0f, rotationDeg = rot, phase = p, alpha = alpha)
}

/**
 * 6. Quer über das gesamte Display fliegen: Doppelter eleganter S-Kurven-Überflug
 * von links-unten nach rechts-oben und zurück, begleitet von dichtem Themen-Partikelstrom.
 */
private fun DrawScope.drawDiagonalFlyover(
    season: AssistSeasonAnimation,
    pal: SeasonVisualPalette,
    p: Float,
    alpha: Float,
) {
    val w = size.width
    val h = size.height
    val x = w * (-0.08f + p * 1.16f)
    val y = h * (0.80f - p * 0.64f) + sin(p * 3f * PI.toFloat()) * h * 0.15f
    val pos = Offset(x, y)

    // Partikel-Schweif quer über den gesamten Bildschirm
    for (i in 1..14) {
        val tp = (p - i * 0.032f).coerceAtLeast(0f)
        if (tp <= 0f) continue
        val tx = w * (-0.08f + tp * 1.16f) + sin((i * 1.7f + p * 12f).toDouble()).toFloat() * 8.dp.toPx()
        val ty = h * (0.80f - tp * 0.64f) + sin(tp * 3f * PI.toFloat()) * h * 0.15f +
            cos((i * 2.1f + p * 9f).toDouble()).toFloat() * 7.dp.toPx()
        val a = ((1f - i / 15f) * 0.85f * alpha).coerceIn(0f, 1f)
        val col = if (i % 2 == 0) pal.primary else pal.secondary
        drawSeasonSparkle(Offset(tx, ty), (3.4f - i * 0.16f).dp.toPx(), col.copy(alpha = a))
    }

    val rot = -18f + cos(p * 3f * PI.toFloat()) * 14f
    drawSeasonActor(season, pal, pos, scale = 1.15f, rotationDeg = rot, phase = p, alpha = alpha)
}

/**
 * 7. Um die Display-Ecken spicken: Figur schaut erst links neben dem Text hervor,
 * dann rechts und zum Schluss kopfüber oben vom Titelrand und winkt!
 */
private fun DrawScope.drawEdgeCurtainPeek(
    season: AssistSeasonAnimation,
    pal: SeasonVisualPalette,
    p: Float,
    alpha: Float,
) {
    val w = size.width
    val h = size.height

    val (pos, rot) = when {
        p < 0.34f -> {
            // Links hereinschauen
            val lp = p / 0.34f
            val slide = sin(lp * PI.toFloat())
            Offset(w * (-0.05f + slide * 0.15f), h * 0.42f) to (slide * 24f)
        }
        p < 0.68f -> {
            // Rechts hereinschauen
            val rp = (p - 0.34f) / 0.34f
            val slide = sin(rp * PI.toFloat())
            Offset(w * (1.05f - slide * 0.15f), h * 0.56f) to (-slide * 24f)
        }
        else -> {
            // Oben über dem Titel kopfüber herunterspicken!
            val tp = (p - 0.68f) / 0.32f
            val slide = sin(tp * PI.toFloat())
            Offset(w * 0.78f, h * (-0.06f + slide * 0.22f)) to 180f
        }
    }

    // Kleines fröhliches Ausrufe-/Glitzer-Zeichen neben dem Spicker
    drawSeasonSparkle(
        center = Offset(pos.x + (if (pos.x < w * 0.5f) 16.dp.toPx() else -16.dp.toPx()), pos.y - 6.dp.toPx()),
        radius = 3.5.dp.toPx(),
        color = pal.secondary.copy(alpha = 0.85f * alpha),
    )
    drawSeasonActor(season, pal, pos, scale = 1.22f, rotationDeg = rot, phase = p, alpha = alpha)
}

/**
 * 8. Themen-Scheinwerfer / Laterne schwenkt über die Textzeilen und taucht die aktuelle
 * TV-Anzeige in warmes saisonales Licht mit schwebenden Funken.
 */
private fun DrawScope.drawTextSpotlightScan(
    season: AssistSeasonAnimation,
    pal: SeasonVisualPalette,
    p: Float,
    alpha: Float,
) {
    val w = size.width
    val h = size.height
    val sweep = (sin((p * 2f - 0.5f) * PI.toFloat()) + 1f) * 0.5f
    val source = Offset(w * (0.14f + sweep * 0.72f), h * 0.13f)
    val targetX = w * (0.86f - sweep * 0.72f)

    // Transparenter Lichtkegel über den Textzeilen (Text bleibt klar lesbar!)
    val cone = Path().apply {
        moveTo(source.x, source.y)
        lineTo((targetX - 42.dp.toPx()).coerceAtLeast(0f), h * 0.84f)
        lineTo((targetX + 42.dp.toPx()).coerceAtMost(w), h * 0.84f)
        close()
    }
    drawPath(
        path = cone,
        brush = Brush.verticalGradient(
            listOf(
                pal.secondary.copy(alpha = 0.30f * alpha),
                pal.primary.copy(alpha = 0.10f * alpha),
                Color.Transparent,
            ),
            startY = source.y,
            endY = h * 0.84f,
        ),
    )

    // Schwebende Lichtstaub-Punkte im Lichtkegel
    for (i in 0 until 8) {
        val f = ((p * 2.2f + i * 0.17f) % 1f)
        val mx = source.x + (targetX - source.x) * f + sin((i * 3.1f + p * 8f).toDouble()).toFloat() * 12.dp.toPx()
        val my = source.y + (h * 0.70f) * f
        drawSeasonSparkle(Offset(mx, my), 2.3.dp.toPx(), pal.trail.copy(alpha = 0.75f * alpha))
    }

    drawSeasonActor(season, pal, source, scale = 1.05f, rotationDeg = (sweep - 0.5f) * -24f, phase = p, alpha = alpha)
}

/**
 * 9. Trampolin-Salto vom Fortschrittsbalken: Drückt den Live-DR+-/Lautstärkebalken (y ≈ 75%)
 * elastisch nach unten, katapultiert sich mit 360°-Salto bis ganz nach oben und landet wieder!
 */
private fun DrawScope.drawBarTrampolineFlip(
    season: AssistSeasonAnimation,
    pal: SeasonVisualPalette,
    p: Float,
    alpha: Float,
    barFraction: Float,
) {
    val w = size.width
    val h = size.height
    val baseX = w * (0.20f + barFraction.coerceIn(0.15f, 0.82f) * 0.65f)
    val barY = h * 0.75f

    val pos: Offset
    val rot: Float
    var barDip = 0f

    when {
        p < 0.22f -> {
            // Anlauf & Trampolin eindrücken
            val lp = p / 0.22f
            barDip = sin(lp * PI.toFloat()) * 7.dp.toPx()
            pos = Offset(baseX, barY - 6.dp.toPx() + barDip)
            rot = 0f
        }
        p < 0.76f -> {
            // Hoher Salto bis in den Titelbereich (360° Drehung!)
            val jp = (p - 0.22f) / 0.54f
            val height = sin(jp * PI.toFloat()) * (h * 0.58f)
            val driftX = sin(jp * PI.toFloat()) * (w * 0.50f - baseX)
            pos = Offset(baseX + driftX, barY - 6.dp.toPx() - height)
            rot = jp * 720f
            // Sternen-Explosion am Scheitelpunkt
            if (jp in 0.35f..0.68f) {
                val bp = (jp - 0.35f) / 0.33f
                for (i in 0 until 8) {
                    val ang = i * 45.0 * (PI / 180.0)
                    val r = (8f + bp * 26f).dp.toPx()
                    drawSeasonSparkle(
                        center = Offset(pos.x + (cos(ang) * r).toFloat(), pos.y + (sin(ang) * r).toFloat()),
                        radius = (3.2f * (1f - bp * 0.5f)).dp.toPx(),
                        color = (if (i % 2 == 0) pal.primary else pal.secondary).copy(alpha = (1f - bp) * alpha),
                    )
                }
            }
        }
        else -> {
            // Weiche Feder-Landung auf dem Balken
            val lp = (p - 0.76f) / 0.24f
            barDip = sin(lp * PI.toFloat()) * 5.dp.toPx()
            pos = Offset(baseX, barY - 6.dp.toPx() + barDip)
            rot = sin(lp * 2f * PI.toFloat()) * 10f
        }
    }

    // Elastische Trampolin-Linie direkt auf dem Balken
    if (barDip > 0.5f) {
        val bendPath = Path().apply {
            moveTo(w * 0.08f, barY)
            quadraticTo(baseX, barY + barDip * 1.4f, w * 0.92f, barY)
        }
        drawPath(
            path = bendPath,
            color = pal.secondary.copy(alpha = 0.85f * alpha),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
    }

    drawSeasonActor(season, pal, pos, scale = 1.08f, rotationDeg = rot, phase = p, alpha = alpha)
}

/**
 * 10. Große Display-Rahmen-Parade: Läuft komplett rund um alle 4 Kanten des OLEDs
 * (unten -> rechts hoch -> oben kopfüber am Titel -> links runter) mit leuchtender Rahmen-Spur!
 */
private fun DrawScope.drawFullscreenParadeOrbit(
    season: AssistSeasonAnimation,
    pal: SeasonVisualPalette,
    p: Float,
    alpha: Float,
) {
    val w = size.width
    val h = size.height
    val m = 11.dp.toPx()
    val left = m
    val right = w - m
    val top = m
    val bottom = h - m

    fun pointAt(t: Float): Pair<Offset, Float> {
        val tt = t.coerceIn(0f, 1f)
        return when {
            tt < 0.25f -> {
                val f = tt / 0.25f
                Offset(left + (right - left) * f, bottom) to 0f
            }
            tt < 0.50f -> {
                val f = (tt - 0.25f) / 0.25f
                Offset(right, bottom - (bottom - top) * f) to -90f
            }
            tt < 0.75f -> {
                val f = (tt - 0.50f) / 0.25f
                Offset(right - (right - left) * f, top) to 180f
            }
            else -> {
                val f = (tt - 0.75f) / 0.25f
                Offset(left, top + (bottom - top) * f) to 90f
            }
        }
    }

    // Leuchtender Parade-Schweif entlang der Display-Kanten
    for (i in 1..12) {
        val tp = p - i * 0.025f
        if (tp < 0f) continue
        val (pt, _) = pointAt(tp)
        val col = if (i % 2 == 0) pal.primary else pal.secondary
        drawCircle(
            color = col.copy(alpha = ((1f - i / 13f) * 0.85f * alpha).coerceIn(0f, 1f)),
            radius = (3.2f - i * 0.18f).dp.toPx(),
            center = pt,
        )
    }

    val (pos, rot) = pointAt(p)
    drawSeasonActor(season, pal, pos, scale = 1.05f, rotationDeg = rot, phase = p, alpha = alpha)
}

// =============================================================================
// 12 BESPOKE SAISON-FIGUREN (KLEINE GESTALTETE VEKTOR-AKTEURE FÜR DAS OLED)
// =============================================================================

private fun DrawScope.drawSeasonActor(
    season: AssistSeasonAnimation,
    pal: SeasonVisualPalette,
    center: Offset,
    scale: Float,
    rotationDeg: Float,
    phase: Float,
    alpha: Float,
) {
    val s = 1.dp.toPx() * scale
    rotate(degrees = rotationDeg, pivot = center) {
        when (season) {
            AssistSeasonAnimation.CHRISTMAS -> {
                // Kleiner Wichtel / Nikolaus mit Zipfelmütze & weißem Bommel
                drawCircle(Color(0xFFF6C49D).copy(alpha = alpha), 5.5f * s, center)
                drawCircle(Color.White.copy(alpha = alpha), 4.5f * s, Offset(center.x, center.y + 3.5f * s))
                val hat = Path().apply {
                    moveTo(center.x - 6f * s, center.y - 2f * s)
                    lineTo(center.x + 6f * s, center.y - 2f * s)
                    lineTo(center.x + 2f * s, center.y - 12f * s)
                    close()
                }
                drawPath(hat, LoeweRed.copy(alpha = alpha))
                drawCircle(Color.White.copy(alpha = alpha), 2.3f * s, Offset(center.x + 2.5f * s, center.y - 12.5f * s))
                drawCircle(Color(0xFF14181F).copy(alpha = alpha), 1f * s, Offset(center.x - 2f * s, center.y - 0.5f * s))
                drawCircle(Color(0xFF14181F).copy(alpha = alpha), 1f * s, Offset(center.x + 2f * s, center.y - 0.5f * s))
            }

            AssistSeasonAnimation.NEW_YEAR -> {
                // Gold-blaue Silvester-Rakete mit flackernder Düse
                val body = Path().apply {
                    moveTo(center.x, center.y - 11f * s)
                    lineTo(center.x + 5.5f * s, center.y - 2f * s)
                    lineTo(center.x + 4.5f * s, center.y + 7f * s)
                    lineTo(center.x - 4.5f * s, center.y + 7f * s)
                    lineTo(center.x - 5.5f * s, center.y - 2f * s)
                    close()
                }
                drawPath(body, pal.primary.copy(alpha = alpha))
                drawCircle(pal.secondary.copy(alpha = alpha), 2.3f * s, Offset(center.x, center.y - 1f * s))
                val flame = (4f + abs(sin(phase * 25f)) * 5f) * s
                drawCircle(Color(0xFFFF6B35).copy(alpha = alpha), 3.2f * s, Offset(center.x, center.y + 8.5f * s))
                drawCircle(Color.White.copy(alpha = alpha), flame * 0.35f, Offset(center.x, center.y + 9.5f * s))
            }

            AssistSeasonAnimation.WINTER -> {
                // Niedlicher Pinguin mit kleinem Schal
                drawOval(Color(0xFF1A2533).copy(alpha = alpha), Offset(center.x - 6f * s, center.y - 9f * s), Size(12f * s, 17f * s))
                drawOval(Color.White.copy(alpha = alpha), Offset(center.x - 4f * s, center.y - 3f * s), Size(8f * s, 10f * s))
                drawLine(LoeweIceBlue.copy(alpha = alpha), Offset(center.x - 5f * s, center.y - 2f * s), Offset(center.x + 5f * s, center.y - 2f * s), 2.4f * s, StrokeCap.Round)
                drawCircle(Color.White.copy(alpha = alpha), 1.4f * s, Offset(center.x - 2f * s, center.y - 5.5f * s))
                drawCircle(Color.White.copy(alpha = alpha), 1.4f * s, Offset(center.x + 2f * s, center.y - 5.5f * s))
                drawCircle(LoeweAmber.copy(alpha = alpha), 1.6f * s, Offset(center.x, center.y - 3.5f * s))
            }

            AssistSeasonAnimation.LUNAR_NEW_YEAR -> {
                // Rot-goldene Glückslaterne mit schwingender Goldquaste
                drawOval(pal.primary.copy(alpha = alpha), Offset(center.x - 7.5f * s, center.y - 6.5f * s), Size(15f * s, 13f * s))
                drawOval(pal.secondary.copy(alpha = 0.8f * alpha), Offset(center.x - 3.5f * s, center.y - 6.5f * s), Size(7f * s, 13f * s), style = Stroke(1.3f * s))
                drawRect(pal.secondary.copy(alpha = alpha), Offset(center.x - 4f * s, center.y - 8.5f * s), Size(8f * s, 2.5f * s))
                drawRect(pal.secondary.copy(alpha = alpha), Offset(center.x - 4f * s, center.y + 6f * s), Size(8f * s, 2.5f * s))
                drawLine(pal.secondary.copy(alpha = alpha), Offset(center.x, center.y + 8.5f * s), Offset(center.x + sin(phase * 14f) * 3f * s, center.y + 13.5f * s), 1.8f * s, StrokeCap.Round)
            }

            AssistSeasonAnimation.CARNIVAL -> {
                // Bunte Karnevals-Maske / Narrenkappe
                drawOval(pal.primary.copy(alpha = alpha), Offset(center.x - 9f * s, center.y - 4.5f * s), Size(18f * s, 9f * s))
                drawCircle(Color(0xFF06111F).copy(alpha = alpha), 2.3f * s, Offset(center.x - 3.5f * s, center.y))
                drawCircle(Color(0xFF06111F).copy(alpha = alpha), 2.3f * s, Offset(center.x + 3.5f * s, center.y))
                drawCircle(pal.secondary.copy(alpha = alpha), 2.2f * s, Offset(center.x - 6f * s, center.y - 7.5f * s))
                drawCircle(pal.glow.copy(alpha = alpha), 2.2f * s, Offset(center.x, center.y - 9f * s))
                drawCircle(pal.trail.copy(alpha = alpha), 2.2f * s, Offset(center.x + 6f * s, center.y - 7.5f * s))
            }

            AssistSeasonAnimation.HANAMI -> {
                // 5-blättrige japanische Kirschblüte (Sakura)
                for (i in 0 until 5) {
                    val a = (i * 72f + phase * 90f) * (PI / 180.0)
                    val px = center.x + (cos(a) * 5.4f * s).toFloat()
                    val py = center.y + (sin(a) * 5.4f * s).toFloat()
                    drawCircle(pal.primary.copy(alpha = alpha), 4.1f * s, Offset(px, py))
                }
                drawCircle(Color(0xFFFFD166).copy(alpha = alpha), 2.6f * s, center)
            }

            AssistSeasonAnimation.EASTER -> {
                // Niedlicher Osterhase mit wippenden Ohren
                drawOval(Color(0xFFFFF4E0).copy(alpha = alpha), Offset(center.x - 5.5f * s, center.y - 12f * s), Size(4.2f * s, 9.5f * s))
                drawOval(Color(0xFFFFF4E0).copy(alpha = alpha), Offset(center.x + 1.3f * s, center.y - 12f * s), Size(4.2f * s, 9.5f * s))
                drawOval(Color(0xFFFFA6C9).copy(alpha = alpha), Offset(center.x - 4.3f * s, center.y - 10.5f * s), Size(2f * s, 6f * s))
                drawOval(Color(0xFFFFA6C9).copy(alpha = alpha), Offset(center.x + 2.5f * s, center.y - 10.5f * s), Size(2f * s, 6f * s))
                drawCircle(Color(0xFFFFF4E0).copy(alpha = alpha), 6.5f * s, Offset(center.x, center.y + 1f * s))
                drawCircle(Color(0xFF14181F).copy(alpha = alpha), 1.2f * s, Offset(center.x - 2.3f * s, center.y))
                drawCircle(Color(0xFF14181F).copy(alpha = alpha), 1.2f * s, Offset(center.x + 2.3f * s, center.y))
                drawCircle(Color(0xFFFF82A9).copy(alpha = alpha), 1.4f * s, Offset(center.x, center.y + 2.2f * s))
            }

            AssistSeasonAnimation.HALLOWEEN -> {
                // Grinsender Jack-o'-Lantern / kleiner Geist
                drawOval(pal.primary.copy(alpha = alpha), Offset(center.x - 7.5f * s, center.y - 6f * s), Size(15f * s, 12.5f * s))
                drawRect(Color(0xFF3FA34D).copy(alpha = alpha), Offset(center.x - 1.3f * s, center.y - 9.5f * s), Size(2.6f * s, 4f * s))
                drawCircle(Color(0xFFFFF176).copy(alpha = alpha), 1.8f * s, Offset(center.x - 2.8f * s, center.y - 1f * s))
                drawCircle(Color(0xFFFFF176).copy(alpha = alpha), 1.8f * s, Offset(center.x + 2.8f * s, center.y - 1f * s))
                drawArc(
                    color = Color(0xFFFFF176).copy(alpha = alpha),
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(center.x - 4.2f * s, center.y - 0.5f * s),
                    size = Size(8.4f * s, 5.2f * s),
                    style = Stroke(1.6f * s, cap = StrokeCap.Round),
                )
            }

            AssistSeasonAnimation.DIWALI -> {
                // Leuchtende goldene Diya-Öllampe mit tanzender Flamme
                drawArc(
                    color = Color(0xFFD97706).copy(alpha = alpha),
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(center.x - 8.5f * s, center.y - 2f * s),
                    size = Size(17f * s, 11f * s),
                )
                val flicker = sin(phase * 22f) * 1.3f * s
                val flame = Path().apply {
                    moveTo(center.x + flicker, center.y - 12f * s)
                    cubicTo(center.x + 5f * s, center.y - 5f * s, center.x + 3.5f * s, center.y, center.x, center.y + 1f * s)
                    cubicTo(center.x - 3.5f * s, center.y, center.x - 5f * s, center.y - 5f * s, center.x + flicker, center.y - 12f * s)
                    close()
                }
                drawPath(flame, Color(0xFFFFB703).copy(alpha = alpha))
                drawCircle(Color(0xFFFFF9C4).copy(alpha = alpha), 2.3f * s, Offset(center.x, center.y - 3f * s))
            }

            AssistSeasonAnimation.SPRING -> {
                // Fröhlicher Schmetterling / Marienkäfer mit flatternden Flügeln
                val flap = (0.55f + abs(sin(phase * 20f)) * 0.55f)
                drawOval(pal.secondary.copy(alpha = alpha), Offset(center.x - 9f * s * flap, center.y - 6.5f * s), Size(8f * s * flap, 7.5f * s))
                drawOval(pal.secondary.copy(alpha = alpha), Offset(center.x + 1f * s, center.y - 6.5f * s), Size(8f * s * flap, 7.5f * s))
                drawOval(pal.glow.copy(alpha = alpha), Offset(center.x - 7f * s * flap, center.y), Size(6f * s * flap, 6f * s))
                drawOval(pal.glow.copy(alpha = alpha), Offset(center.x + 1f * s, center.y), Size(6f * s * flap, 6f * s))
                drawRoundRect(Color(0xFF1F2937).copy(alpha = alpha), Offset(center.x - 1.3f * s, center.y - 5.5f * s), Size(2.6f * s, 11f * s), CornerRadius(1.3f * s, 1.3f * s))
            }

            AssistSeasonAnimation.SUMMER -> {
                // Strahlende Sommer-Sonne mit rotierenden Strahlen & Sonnenbrille
                for (i in 0 until 8) {
                    val a = (i * 45f + phase * 180f) * (PI / 180.0)
                    drawLine(
                        color = pal.primary.copy(alpha = alpha),
                        start = Offset(center.x + (cos(a) * 6.5f * s).toFloat(), center.y + (sin(a) * 6.5f * s).toFloat()),
                        end = Offset(center.x + (cos(a) * 10.5f * s).toFloat(), center.y + (sin(a) * 10.5f * s).toFloat()),
                        strokeWidth = 1.8f * s,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(pal.primary.copy(alpha = alpha), 6f * s, center)
                drawRect(Color(0xFF14181F).copy(alpha = alpha), Offset(center.x - 4.2f * s, center.y - 2f * s), Size(3.6f * s, 2.4f * s))
                drawRect(Color(0xFF14181F).copy(alpha = alpha), Offset(center.x + 0.6f * s, center.y - 2f * s), Size(3.6f * s, 2.4f * s))
            }

            AssistSeasonAnimation.AUTUMN -> {
                // Gold-oranges Ahornblatt mit Stiel
                val leaf = Path().apply {
                    moveTo(center.x, center.y - 9.5f * s)
                    lineTo(center.x + 3.5f * s, center.y - 3.5f * s)
                    lineTo(center.x + 9f * s, center.y - 4f * s)
                    lineTo(center.x + 4.5f * s, center.y + 1.5f * s)
                    lineTo(center.x + 6.5f * s, center.y + 6.5f * s)
                    lineTo(center.x, center.y + 3.5f * s)
                    lineTo(center.x - 6.5f * s, center.y + 6.5f * s)
                    lineTo(center.x - 4.5f * s, center.y + 1.5f * s)
                    lineTo(center.x - 9f * s, center.y - 4f * s)
                    lineTo(center.x - 3.5f * s, center.y - 3.5f * s)
                    close()
                }
                drawPath(leaf, pal.primary.copy(alpha = alpha))
                drawPath(leaf, pal.secondary.copy(alpha = 0.7f * alpha), style = Stroke(1.1f * s, join = StrokeJoin.Round))
                drawLine(Color(0xFF8D4E2A).copy(alpha = alpha), Offset(center.x, center.y + 3.5f * s), Offset(center.x, center.y + 10.5f * s), 1.6f * s, StrokeCap.Round)
            }
        }
    }
}

private fun DrawScope.drawSeasonSparkle(
    center: Offset,
    radius: Float,
    color: Color,
) {
    if (radius <= 0.5f) return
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
