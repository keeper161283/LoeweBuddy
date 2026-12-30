package de.loewe.remote.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private fun buildLoeweSl420ColorScheme(
    accent: Color,
    accentContainer: Color,
) = darkColorScheme(
    primary = accent,
    onPrimary = LoeweObsidian,
    primaryContainer = accentContainer,
    onPrimaryContainer = LoewePlatinum,
    secondary = LoeweRibbonWhite,
    onSecondary = LoeweObsidian,
    secondaryContainer = LoeweElevated,
    onSecondaryContainer = LoewePlatinum,
    tertiary = LoeweRed,
    onTertiary = LoewePlatinum,
    tertiaryContainer = LoeweRedContainer,
    onTertiaryContainer = LoewePlatinum,
    background = LoeweObsidian,
    onBackground = LoewePlatinum,
    surface = LoeweAnthracite,
    onSurface = LoewePlatinum,
    surfaceVariant = LoeweGraphite,
    onSurfaceVariant = LoeweSilver,
    outline = LoeweHairline,
    outlineVariant = LoeweGraphite,
    error = LoeweRed,
    onError = LoewePlatinum,
    errorContainer = LoeweRedContainer,
    onErrorContainer = LoewePlatinum,
)

// Strikte geradlinige SL420-Geometrie (0dp Ecken für das authentische Loewe-Menüband)
private val LoeweSl420Shapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(1.dp),
    extraLarge = RoundedCornerShape(2.dp),
)

@Composable
fun LoeweRemoteTheme(
    accentColor: Color = LoeweAccentThemeState.accentColor,
    accentContainerColor: Color = LoeweAccentThemeState.containerColor,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = buildLoeweSl420ColorScheme(accentColor, accentContainerColor),
        typography = Typography,
        shapes = LoeweSl420Shapes,
        content = content,
    )
}
