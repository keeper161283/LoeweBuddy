package de.loewe.remote.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.persistence.AssistSkinMode

/**
 * Steuert app-weit, ob der klassische `LOEWE.`-Schriftzug auf den Assist-Fernbedienungs-Skins
 * angezeigt wird. Standardmäßig `false` (ausgeblendet); wird dauerhaft über die Secret Options
 * (10× Tippen auf das Versions-Banner rechts oben im Info-&-Impressum-Feld) freigeschaltet.
 */
val LocalShowLoeweBrandWordmark = staticCompositionLocalOf { false }

object RemoteBrandingConfig {
    @Volatile
    var useNeutralStoreBranding: Boolean = false

    fun wordmarkFor(
        skin: AssistSkinMode,
        neutralOverride: Boolean? = null,
    ): String {
        val neutral = neutralOverride ?: useNeutralStoreBranding
        if (neutral) {
            return when (skin) {
                AssistSkinMode.LOEWE_REMOTE_SL7 -> "BUDDY."
                else -> "TV BUDDY."
            }
        }
        return "LOEWE."
    }
}

@Composable
fun RemoteSkinBrandWordmark(
    skin: AssistSkinMode,
    color: Color,
    modifier: Modifier = Modifier,
    fontSizeSp: Float = 17f,
    fontWeight: FontWeight = FontWeight.Bold,
    letterSpacingSp: Float = 1.8f,
    neutralOverride: Boolean? = null,
    visibleOverride: Boolean? = null,
) {
    val visible = visibleOverride ?: LocalShowLoeweBrandWordmark.current
    if (!visible) return
    Text(
        text = RemoteBrandingConfig.wordmarkFor(skin, neutralOverride),
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = fontWeight,
            letterSpacing = letterSpacingSp.sp,
            fontSize = fontSizeSp.sp,
        ),
        color = color,
        maxLines = 1,
        modifier = modifier,
    )
}
