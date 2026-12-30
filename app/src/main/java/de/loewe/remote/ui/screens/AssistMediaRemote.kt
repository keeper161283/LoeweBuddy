package de.loewe.remote.ui.screens

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.BatteryManager
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.viewinterop.AndroidView
import de.loewe.remote.data.network.YouTubeSearchItem
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.persistence.AssistDeviceMode
import de.loewe.remote.data.persistence.AssistOledContent
import de.loewe.remote.data.persistence.AssistSeasonAnimation
import de.loewe.remote.data.persistence.AssistSkinMode
import de.loewe.remote.data.persistence.OledArtworkLayout
import de.loewe.remote.data.persistence.OledArtworkMode
import de.loewe.remote.data.persistence.OledBarMode
import de.loewe.remote.data.persistence.OledDisplaySize
import de.loewe.remote.data.persistence.OledSlotItem
import de.loewe.remote.ui.components.AssistOledArtworkBox
import de.loewe.remote.ui.components.LoeweMediaCoverResolver
import de.loewe.remote.ui.components.OledMediaKind
import de.loewe.remote.ui.components.RemoteSkinBrandWordmark
import de.loewe.remote.ui.components.Sl420ChannelLogoBox
import de.loewe.remote.data.soap.LoeweHdrKeys
import de.loewe.remote.data.soap.LoeweRCKeys
import de.loewe.remote.ui.components.LoeweMuteIcon
import de.loewe.remote.ui.state.LoeweRemoteUiState
import de.loewe.remote.ui.state.TvOperatingMode
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweRed
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

// 1:1 Farbpalette nach Original-Foto der Loewe Assist Media (Klavierlack-Schwarz + gebürstete Silberleiste + blau-schwarzes OLED)
private val AmBodyLeft = Color(0xFF15191D)
private val AmBodyDark = Color(0xFF0B0E11)
private val AmStripeTop = Color(0xFF606871)
private val AmStripeMid = Color(0xFF474E56)
private val AmStripeBottom = Color(0xFF333940)
private val AmShellBorderTop = Color(0xFF4F5760)
private val AmShellBorderBottom = Color(0xFF1A1E23)
private val AmOledBg = Color(0xFF06111F)
private val AmOledHighlight = Color(0xFF628EC4)
private val AmOledText = Color(0xFFF1F6FC)
private val AmOledSub = Color(0xFFBACCE2)
private val AmPillTop = Color(0xFF32373E)
private val AmPillBottom = Color(0xFF121518)
private val AmPillBorder = Color(0xFF4A5058)
private val AmWheelSilverLight = Color(0xFFE4E9EE)
private val AmWheelSilverMid = Color(0xFFB7C0C9)
private val AmWheelSilverDark = Color(0xFF8C959F)
private val AmWheelCenterTop = Color(0xFF2B3036)
private val AmWheelCenterBottom = Color(0xFF14171B)
private val AmPlayGreenTop = Color(0xFF2AC48A)
private val AmPlayGreenBottom = Color(0xFF13865B)
private val AmPauseRedTop = Color(0xFFE94658)
private val AmPauseRedBottom = Color(0xFFB62436)
private val AmColorRed = Color(0xFFD93F39)
private val AmColorGreen = Color(0xFF32A866)
private val AmColorYellow = Color(0xFFD6B93B)
private val AmColorBlue = Color(0xFF3B8DD6)

/**
 * 1:1 Nachbildung der **Loewe Assist Media** nach Fotovorlage:
 * - Hochglanz-schwarzer Korpus mit durchgehendem vertikalem gebürstetem Silber-Mittelstreifen
 * - Blau-schwarzes OLED-Display ganz oben mit klassischem hellblauem Auswahlbalken,
 *   interaktivem `ROOM`-TV-Wechsler und Fußzeile (Uhrzeit · aktiver Raum/TV · Batterie/Signal)
 * - Mute & Power, `TV · STB · DVD · RADIO` und `TIMER · HOME · AUDIO · ROOM`
 * - Kompakter Ziffernblock (`1–9`, `EPG · 0 AV · PIP`), Aspect / `ASSIST` / Sound, `TEXT · MENU · END · INFO`
 * - Ikonischer gebürsteter Aluminium-Navigationsring mit dunkler `OK`-Taste, flankiert von `+V/−V` & `P+/P−`
 * - 4 schmale Farbbalken, 2×3 Transporttasten (grüner ▶ Balken, roter ❚❚ Balken) und weißes `LOEWE.` Logo unten.
 */
@Composable
fun AssistMediaRemoteShell(
    uiState: LoeweRemoteUiState,
    enabled: Boolean,
    onTriggerKey: (Int) -> Unit,
    onTriggerLongKey: (Int) -> Unit,
    onTriggerHdrKey: (Int) -> Unit,
    onInstantRecord: () -> Unit,
    onSelectAssistDeviceMode: (AssistDeviceMode) -> Unit,
    onSaveCecInputMapping: (AssistDeviceMode, Int) -> Unit,
    onCycleAssistOledContent: () -> Unit,
    onRefreshStatus: () -> Unit,
    onSelectTv: (String) -> Unit,
    onOpenSourcePicker: () -> Unit,
    onConsumeSeasonTest: () -> Unit = {},
    onPlayOledYouTubeOnTv: (YouTubeSearchItem, Int) -> Unit = { _, _ -> },
    onCloseOledYouTube: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val activeMode = uiState.activeAssistMode
    var oledRoomMode by rememberSaveable { mutableStateOf(false) }
    var highlightedRoomIdx by rememberSaveable(uiState.settings.activeTvId, uiState.settings.tvProfiles.size) {
        mutableStateOf(
            uiState.settings.tvProfiles.indexOfFirst { it.id == uiState.settings.activeTvId }.coerceAtLeast(0),
        )
    }

    val shellShape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 310.dp),
    ) {
        // Gehäuse-Hintergrund & Schatten als Geschwister-Layer (OHNE graphicsLayer/clip um die Kinder!),
        // damit der Hardware-Videodecoder der eingebetteten YouTube-WebView im OLED niemals schwarz clippt.
        Box(
            modifier = Modifier
                .matchParentSize()
                .shadow(16.dp, shellShape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shellShape)
                .background(Brush.horizontalGradient(listOf(AmBodyLeft, AmBodyDark, AmBodyLeft)))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(listOf(AmShellBorderTop, AmShellBorderBottom)),
                    shape = shellShape,
                ),
        ) {
            // Unverwechselbarer vertikaler gebürsteter Silber-Mittelstreifen der Assist Media (von oben bis unten!)
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.285f)
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                AmStripeBottom.copy(alpha = 0.92f),
                                AmStripeTop.copy(alpha = 0.96f),
                                AmStripeMid.copy(alpha = 0.94f),
                                AmStripeBottom.copy(alpha = 0.88f),
                            ),
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. OBERES OLED-DISPLAY (1:1 blau-schwarzes Assist-Media-Display + kurze Saison-Animationen)
            AssistMediaPhotoOledScreen(
                uiState = uiState,
                roomMode = oledRoomMode,
                highlightedRoomIndex = highlightedRoomIdx,
                onSelectRoom = { profileId ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectTv(profileId)
                    oledRoomMode = false
                },
                onTapStatusOled = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCycleAssistOledContent()
                    onRefreshStatus()
                },
                onConsumeSeasonTest = onConsumeSeasonTest,
                onPlayOledYouTubeOnTv = onPlayOledYouTubeOnTv,
                onCloseOledYouTube = onCloseOledYouTube,
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 2. MUTE (links) & POWER (rechts) – kleine runde Metall-Kuppel-Tasten mit scharfen Vektor-Symbolen darüber
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AssistMediaMiniDomeKey(
                    topLabel = "",
                    topIcon = { iconColor ->
                        LoeweMuteIcon(
                            color = iconColor,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    metallic = false,
                    accentRing = if ((uiState.currentStatus?.isMuted ?: uiState.volumes?.isMuted) == true) LoeweAmber else null,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.MUTE) },
                )
                AssistMediaMiniDomeKey(
                    topLabel = "",
                    topIcon = { iconColor ->
                        AssistMediaPowerSymbol(
                            color = iconColor,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    metallic = true,
                    accentRing = if (uiState.isDrPlusRecordingActive) LoeweRed else null,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.POWER) },
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3. GERÄTE- & FUNKTIONSREIHE 1: TV · STB · DVD (VIDEO) · RADIO
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                AssistMediaSlimKey(
                    topLabel = "TV",
                    selected = activeMode == AssistDeviceMode.TV && !oledRoomMode,
                    enabled = enabled,
                    onClick = {
                        oledRoomMode = false
                        onSelectAssistDeviceMode(AssistDeviceMode.TV)
                    },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaSlimKey(
                    topLabel = "STB",
                    selected = activeMode == AssistDeviceMode.STB && !oledRoomMode,
                    enabled = enabled,
                    onClick = {
                        oledRoomMode = false
                        onSelectAssistDeviceMode(AssistDeviceMode.STB)
                    },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaSlimKey(
                    topLabel = "DVD",
                    selected = activeMode == AssistDeviceMode.VIDEO && !oledRoomMode,
                    enabled = enabled,
                    onClick = {
                        oledRoomMode = false
                        onSelectAssistDeviceMode(AssistDeviceMode.VIDEO)
                    },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaSlimKey(
                    topLabel = "RADIO",
                    selected = activeMode == AssistDeviceMode.AUDIO && !oledRoomMode,
                    enabled = enabled,
                    onClick = {
                        oledRoomMode = false
                        onSelectAssistDeviceMode(AssistDeviceMode.AUDIO)
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 4. GERÄTE- & FUNKTIONSREIHE 2: TIMER · HOME · AUDIO · ROOM
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                AssistMediaSlimKey(
                    topLabel = "TIMER",
                    selected = false,
                    enabled = enabled,
                    onClick = { onTriggerLongKey(LoeweRCKeys.DR_PLUS) },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaSlimKey(
                    topLabel = "HOME",
                    selected = false,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.HOME) },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaSlimKey(
                    topLabel = "AUDIO",
                    selected = false,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.SOUND) },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaSlimKey(
                    topLabel = "ROOM",
                    selected = oledRoomMode,
                    enabled = uiState.settings.tvProfiles.isNotEmpty(),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        oledRoomMode = !oledRoomMode
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            // Kompakte HDMI-CEC-Leiste bei STB / DVD (VIDEO)
            if ((activeMode == AssistDeviceMode.STB || activeMode == AssistDeviceMode.VIDEO) && !oledRoomMode) {
                val mappedKey = if (activeMode == AssistDeviceMode.STB) {
                    uiState.settings.cecStbInputKey
                } else {
                    uiState.settings.cecVideoInputKey
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xCC090F17), RoundedCornerShape(4.dp))
                        .border(0.75.dp, AmOledHighlight.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "CEC",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = AmOledHighlight,
                    )
                    listOf(
                        "H1" to LoeweRCKeys.HDMI1,
                        "H2" to LoeweRCKeys.HDMI2,
                        "H3" to LoeweRCKeys.HDMI3,
                        "H4" to LoeweRCKeys.HDMI4,
                    ).forEach { (lbl, keyCode) ->
                        val isSel = mappedKey == keyCode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (isSel) AmOledHighlight.copy(alpha = 0.35f) else Color(0xFF181E27))
                                .clickable(enabled = enabled) { onSaveCecInputMapping(activeMode, keyCode) }
                                .padding(vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = lbl,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = if (isSel) Color.White else AmOledSub,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 5. ZIFFERNBLOCK (3×4 mit dunklen glänzenden Kuppel-Tasten wie im Foto)
            val digitRows = listOf(
                listOf(Triple("1", "", LoeweRCKeys.DIGIT_1), Triple("2", "abc", LoeweRCKeys.DIGIT_2), Triple("3", "def", LoeweRCKeys.DIGIT_3)),
                listOf(Triple("4", "ghi", LoeweRCKeys.DIGIT_4), Triple("5", "jkl", LoeweRCKeys.DIGIT_5), Triple("6", "mno", LoeweRCKeys.DIGIT_6)),
                listOf(Triple("7", "pqrs", LoeweRCKeys.DIGIT_7), Triple("8", "tuv", LoeweRCKeys.DIGIT_8), Triple("9", "wxyz", LoeweRCKeys.DIGIT_9)),
            )
            digitRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    row.forEach { (num, letters, keyCode) ->
                        AssistMediaDigitDomeKey(
                            primary = num,
                            secondary = letters,
                            enabled = enabled,
                            onClick = { onTriggerKey(keyCode) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(7.dp))
            }

            // Untere Ziffernreihe: EPG · 0 AV · PIP
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AssistMediaDigitDomeKey(
                    primary = "EPG",
                    secondary = "",
                    compactPrimary = true,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.EPG) },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaDigitDomeKey(
                    primary = "0",
                    secondary = "AV",
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.DIGIT_0) },
                    onLongPress = onOpenSourcePicker,
                    modifier = Modifier.weight(1f),
                )
                AssistMediaDigitDomeKey(
                    primary = "PIP",
                    secondary = "",
                    compactPrimary = true,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.PIP) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 6. FUNKTIONSLEISTE: Aspect (→□←) · ASSIST · Sound (🔊)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AssistMediaSlimKey(
                    topLabel = "→□←",
                    selected = false,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.ASPECT) },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaSlimKey(
                    topLabel = "ASSIST",
                    selected = false,
                    enabled = enabled,
                    onClick = onOpenSourcePicker,
                    modifier = Modifier.weight(1f),
                )
                AssistMediaSlimKey(
                    topLabel = "",
                    topIcon = { iconColor ->
                        AssistMediaSpeakerSymbol(
                            color = iconColor,
                            modifier = Modifier.size(12.dp),
                        )
                    },
                    selected = false,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.SOUND) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 7. MENÜ-LEISTE: TEXT · MENU (kurz/lang!) · END · INFO
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                AssistMediaSlimKey(
                    topLabel = "TEXT",
                    selected = false,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.TEXT) },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaSlimKey(
                    topLabel = "MENU",
                    selected = false,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.MENU) },
                    onLongPress = { onTriggerLongKey(LoeweRCKeys.MENU) },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaSlimKey(
                    topLabel = "END",
                    selected = false,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.BACK) },
                    onLongPress = { onTriggerKey(LoeweRCKeys.EXIT) },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaSlimKey(
                    topLabel = "INFO",
                    selected = false,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.INFO) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 8. IKONISCHER GEBÜRSTETER SILBER-NAVIGATIONSRING + (+V/−V) LINKS & (P+/P−) RECHTS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Links: +V oben, −V unten
                Column(
                    modifier = Modifier.fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AssistMediaMiniDomeKey(
                        topLabel = "+V",
                        metallic = false,
                        enabled = enabled,
                        onClick = { onTriggerKey(LoeweRCKeys.VOLUME_UP) },
                    )
                    AssistMediaMiniDomeKey(
                        topLabel = "−V",
                        metallic = false,
                        enabled = enabled,
                        onClick = { onTriggerKey(LoeweRCKeys.VOLUME_DOWN) },
                    )
                }

                // Mitte: Gebürstetes silbernes Navigationsrad mit OK-Zentrum
                AssistMediaSilverNavWheel(
                    enabled = enabled || oledRoomMode,
                    onUp = {
                        if (oledRoomMode && uiState.settings.tvProfiles.isNotEmpty()) {
                            highlightedRoomIdx = (highlightedRoomIdx - 1).coerceAtLeast(0)
                        } else if (enabled) {
                            onTriggerKey(LoeweRCKeys.UP)
                        }
                    },
                    onDown = {
                        if (oledRoomMode && uiState.settings.tvProfiles.isNotEmpty()) {
                            highlightedRoomIdx = (highlightedRoomIdx + 1)
                                .coerceAtMost(uiState.settings.tvProfiles.lastIndex)
                        } else if (enabled) {
                            onTriggerKey(LoeweRCKeys.DOWN)
                        }
                    },
                    onLeft = { if (enabled) onTriggerKey(LoeweRCKeys.LEFT) },
                    onRight = { if (enabled) onTriggerKey(LoeweRCKeys.RIGHT) },
                    onOk = {
                        if (oledRoomMode) {
                            uiState.settings.tvProfiles.getOrNull(highlightedRoomIdx)?.let { tv ->
                                onSelectTv(tv.id)
                            }
                            oledRoomMode = false
                        } else if (enabled) {
                            onTriggerKey(LoeweRCKeys.OK)
                        }
                    },
                )

                // Rechts: P+ oben, P− unten
                Column(
                    modifier = Modifier.fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AssistMediaMiniDomeKey(
                        topLabel = "P+",
                        metallic = false,
                        enabled = enabled,
                        onClick = { onTriggerKey(LoeweRCKeys.CHANNEL_UP) },
                    )
                    AssistMediaMiniDomeKey(
                        topLabel = "P−",
                        metallic = false,
                        enabled = enabled,
                        onClick = { onTriggerKey(LoeweRCKeys.CHANNEL_DOWN) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 9. 4 SCHMALE FARBBALKEN (Rot · Grün · Gelb · Blau)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    AmColorRed to LoeweRCKeys.RED,
                    AmColorGreen to LoeweRCKeys.GREEN,
                    AmColorYellow to LoeweRCKeys.YELLOW,
                    AmColorBlue to LoeweRCKeys.BLUE,
                ).forEach { (barColor, keyCode) ->
                    AssistMediaColorBarKey(
                        barColor = barColor,
                        enabled = enabled,
                        onClick = { onTriggerKey(keyCode) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 10. 2×3 TRANSPORT-CLUSTER (grüner ▶ Balken, roter ❚❚ Balken exakt nach Foto)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AssistMediaTransportBarKey(
                    symbol = "◄◄",
                    topColor = AmPillTop,
                    bottomColor = AmPillBottom,
                    enabled = enabled,
                    onClick = { onTriggerHdrKey(LoeweHdrKeys.REWIND) },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaTransportBarKey(
                    symbol = "▶",
                    topColor = AmPlayGreenTop,
                    bottomColor = AmPlayGreenBottom,
                    enabled = enabled,
                    onClick = { onTriggerHdrKey(LoeweHdrKeys.PLAY) },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaTransportBarKey(
                    symbol = "►►",
                    topColor = AmPillTop,
                    bottomColor = AmPillBottom,
                    enabled = enabled,
                    onClick = { onTriggerHdrKey(LoeweHdrKeys.FAST_FORWARD) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AssistMediaTransportBarKey(
                    symbol = "●",
                    symbolColor = Color(0xFFE55050),
                    topColor = AmPillTop,
                    bottomColor = AmPillBottom,
                    enabled = enabled,
                    onClick = onInstantRecord,
                    modifier = Modifier.weight(1f),
                )
                AssistMediaTransportBarKey(
                    symbol = "❚❚",
                    topColor = AmPauseRedTop,
                    bottomColor = AmPauseRedBottom,
                    enabled = enabled,
                    onClick = { onTriggerHdrKey(LoeweHdrKeys.PAUSE) },
                    modifier = Modifier.weight(1f),
                )
                AssistMediaTransportBarKey(
                    symbol = "■",
                    topColor = AmPillTop,
                    bottomColor = AmPillBottom,
                    enabled = enabled || uiState.oledYouTubeVideo != null,
                    onClick = {
                        if (uiState.oledYouTubeVideo != null) {
                            onCloseOledYouTube()
                        } else {
                            onTriggerHdrKey(LoeweHdrKeys.STOP)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 11. WEISSES MARKEN-LOGO AM UNTEREN ENDE (über RemoteBrandingConfig umschaltbar)
            RemoteSkinBrandWordmark(
                skin = AssistSkinMode.ASSIST_MEDIA,
                color = Color.White,
                fontSizeSp = 17f,
            )

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun AssistMediaPhotoOledScreen(
    uiState: LoeweRemoteUiState,
    roomMode: Boolean,
    highlightedRoomIndex: Int,
    onSelectRoom: (String) -> Unit,
    onTapStatusOled: () -> Unit,
    onConsumeSeasonTest: () -> Unit = {},
    onPlayOledYouTubeOnTv: (YouTubeSearchItem, Int) -> Unit = { _, _ -> },
    onCloseOledYouTube: () -> Unit = {},
) {
    val context = LocalContext.current
    var playedAutoSeasonOnce by rememberSaveable { mutableStateOf(false) }
    var activeSeasonOverlay by remember { mutableStateOf<Pair<AssistSeasonAnimation, Long>?>(null) }
    var dynamicBarSeason by remember { mutableStateOf<Pair<AssistSeasonAnimation, Long>?>(null) }
    var interactiveSeasonPlay by remember { mutableStateOf<Triple<AssistSeasonAnimation, Int, Long>?>(null) }
    var interactiveCursor by rememberSaveable { mutableIntStateOf(0) }
    val detectedSeason = remember { AssistSeasonAnimation.detectForDate() }

    // Automatische kurze Saison-Animation beim Öffnen der Assist Media (wenn im Setup aktiviert)
    val seasonsActive = uiState.settings.secretOptionsUnlocked && uiState.settings.assistOledSeasonsEnabled
    LaunchedEffect(seasonsActive) {
        if (seasonsActive && !playedAutoSeasonOnce && activeSeasonOverlay == null) {
            playedAutoSeasonOnce = true
            activeSeasonOverlay = detectedSeason to System.currentTimeMillis()
        }
    }

    // Periodische, abwechslungsreiche Display-Interaktion (wechselt durch alle 10 Verhaltensweisen je Saison)
    LaunchedEffect(seasonsActive, roomMode, uiState.oledYouTubeVideo) {
        if (!seasonsActive || roomMode || uiState.oledYouTubeVideo != null) {
            return@LaunchedEffect
        }
        while (true) {
            delay(22_000L)
            if (activeSeasonOverlay == null && interactiveSeasonPlay == null) {
                val nextVariant = interactiveCursor % SeasonPlayBehavior.entries.size
                interactiveCursor = (interactiveCursor + 1) % SeasonPlayBehavior.entries.size
                interactiveSeasonPlay = Triple(detectedSeason, nextVariant, System.currentTimeMillis())
            }
        }
    }

    // Dynamische Balken- & Display-Interaktion bei DR+-Wiedergabe oder Lautstärke-Änderung (wenn aktiviert)
    val drPlaybackActiveNow = uiState.currentStatus?.isDrPlusPlaybackActive == true
    val liveVolForTrigger = uiState.currentStatus?.volume ?: uiState.volumes?.masterVolume
    var prevDrActive by remember { mutableStateOf(false) }
    var prevVolTrigger by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(drPlaybackActiveNow, liveVolForTrigger, seasonsActive) {
        if (!seasonsActive) return@LaunchedEffect
        val drJustStarted = drPlaybackActiveNow && !prevDrActive
        val volChanged = prevVolTrigger != null && liveVolForTrigger != null && liveVolForTrigger != prevVolTrigger
        prevDrActive = drPlaybackActiveNow
        prevVolTrigger = liveVolForTrigger
        if ((drJustStarted || volChanged) && activeSeasonOverlay == null) {
            dynamicBarSeason = detectedSeason to System.currentTimeMillis()
            val nextVariant = interactiveCursor % SeasonPlayBehavior.entries.size
            interactiveCursor = (interactiveCursor + 1) % SeasonPlayBehavior.entries.size
            interactiveSeasonPlay = Triple(detectedSeason, nextVariant, System.currentTimeMillis() + 2L)
        }
    }

    // Manueller Test-Trigger aus dem Setup-Menü: spielt Gruß + dynamische Balken-Fahrt + Display-Interaktion!
    LaunchedEffect(uiState.assistSeasonTestRequest) {
        val req = uiState.assistSeasonTestRequest
        if (req != null) {
            activeSeasonOverlay = req
            dynamicBarSeason = req.first to (req.second + 1L)
            onConsumeSeasonTest()
        }
    }
    var batteryPercent by remember {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val initial = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 } ?: 100
        mutableIntStateOf(initial)
    }
    var isCharging by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        fun applyBatteryIntent(intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level >= 0 && scale > 0) {
                batteryPercent = ((level * 100f) / scale).toInt().coerceIn(0, 100)
            }
            val statusVal = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            isCharging = statusVal == BatteryManager.BATTERY_STATUS_CHARGING ||
                statusVal == BatteryManager.BATTERY_STATUS_FULL
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                applyBatteryIntent(intent)
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = runCatching { context.registerReceiver(receiver, filter) }.getOrNull()
        applyBatteryIntent(sticky)

        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    var clockText by remember {
        mutableStateOf(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
    }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
            delay(30_000L)
        }
    }

    val status = uiState.currentStatus
    val opMode = uiState.operatingMode
    val oledContent = uiState.settings.assistOledContent
    val oledAccent = Color(uiState.settings.assistOledAccent.highlightArgb)
    val oledSlots = uiState.settings.assistOledSlots
    val oledArtworkMode = uiState.settings.assistOledArtworkMode
    val oledArtworkLayout = uiState.settings.assistOledArtworkLayout
    val oledDisplaySize = uiState.settings.assistOledDisplaySize
    val oledGrowCoverOnHiddenRows = uiState.settings.assistOledGrowCoverOnHiddenRows
    val oledBarMode = uiState.settings.assistOledBarMode
    val oledShowClockAndBattery = uiState.settings.assistOledShowClockAndBattery
    val isOriginalOledHeight = oledDisplaySize == OledDisplaySize.ORIGINAL_ASSIST_MEDIA
    val oledHeightDp = if (isOriginalOledHeight) 356.dp else 168.dp
    val vol = status?.volume ?: uiState.volumes?.masterVolume
    val muted = (status?.isMuted ?: uiState.volumes?.isMuted) == true
    val activeRoomName = uiState.activeTv?.displayName ?: uiState.effectiveDeviceInfo.modelName
    val screenShape = RoundedCornerShape(3.dp)

    // DLNA-Medientyp (Video / Musik / Bild) für Header, Cover-Suche & Loewe-Fallback-Icons ermitteln
    val matchedDlnaEntry = remember(
        opMode,
        uiState.dlnaEntries,
        uiState.activeDlnaCastUrl,
        uiState.effectiveDlnaPlayback?.currentTrackUri,
        uiState.effectiveDlnaPlayback?.currentTrackTitle,
    ) {
        if (opMode != TvOperatingMode.DLNA_PLAYBACK) return@remember null
        val trackUri = uiState.effectiveDlnaPlayback?.currentTrackUri?.takeIf { it.isNotBlank() }
            ?: uiState.activeDlnaCastUrl
        val trackTitle = uiState.effectiveDlnaPlayback?.currentTrackTitle
        uiState.dlnaEntries.firstOrNull { entry ->
            (!trackUri.isNullOrBlank() && entry.streamUrl == trackUri) ||
                (!trackTitle.isNullOrBlank() && entry.title.equals(trackTitle, ignoreCase = true))
        }
    }
    val matchedRecentDlna = remember(
        opMode,
        uiState.recentDlnaPlaybacks,
        uiState.activeDlnaCastUrl,
        uiState.effectiveDlnaPlayback?.currentTrackUri,
        uiState.effectiveDlnaPlayback?.currentTrackTitle,
    ) {
        if (opMode != TvOperatingMode.DLNA_PLAYBACK) return@remember null
        val trackUri = uiState.effectiveDlnaPlayback?.currentTrackUri?.takeIf { it.isNotBlank() }
            ?: uiState.activeDlnaCastUrl
        val trackTitle = uiState.effectiveDlnaPlayback?.currentTrackTitle
        uiState.recentDlnaPlaybacks.firstOrNull { rec ->
            (!trackUri.isNullOrBlank() && rec.url == trackUri) ||
                (!trackTitle.isNullOrBlank() && rec.title.equals(trackTitle, ignoreCase = true))
        }
    }
    val resolvedMediaKind: OledMediaKind = remember(
        opMode,
        matchedDlnaEntry,
        matchedRecentDlna,
        uiState.effectiveDlnaPlayback?.currentTrackUri,
        uiState.activeDlnaCastUrl,
    ) {
        when (opMode) {
            TvOperatingMode.RADIO -> OledMediaKind.RADIO
            TvOperatingMode.DLNA_PLAYBACK -> LoeweMediaCoverResolver.detectMediaKind(
                mimeType = matchedDlnaEntry?.mimeType ?: matchedRecentDlna?.mimeType,
                mediaClass = matchedDlnaEntry?.mediaClass,
                uriOrFileName = matchedDlnaEntry?.streamUrl
                    ?: uiState.effectiveDlnaPlayback?.currentTrackUri
                    ?: uiState.activeDlnaCastUrl
                    ?: uiState.effectiveDlnaPlayback?.currentTrackTitle,
                isAudioHint = matchedRecentDlna?.isAudio == true,
                isPhotoHint = matchedRecentDlna?.mimeType?.startsWith("image/", ignoreCase = true) == true,
            )
            else -> OledMediaKind.TV
        }
    }

    val oledYouTubeVideo = uiState.oledYouTubeVideo
    if (oledYouTubeVideo != null) {
        AssistMediaOledYouTubePlayer(
            video = oledYouTubeVideo,
            canPlayOnTv = uiState.settings.effectiveTvIp.isNotBlank(),
            onPlayOnTv = { positionSec -> onPlayOledYouTubeOnTv(oledYouTubeVideo, positionSec) },
            onClose = onCloseOledYouTube,
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(oledHeightDp)
            .clip(screenShape)
            .background(AmOledBg)
            .border(1.dp, Color(0xFF2B3848), screenShape),
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(enabled = !roomMode && activeSeasonOverlay == null, onClick = onTapStatusOled),
    ) {
        // Kopfzeile im OLED (zentriert, weiß fett, wie "Room" / "Musik" im Original-Handbuch S. 2 & 3)
        Text(
            text = when {
                roomMode -> "Room"
                uiState.isDrPlusRecordingActive -> "● DR+ Aufnahme"
                opMode == TvOperatingMode.DLNA_PLAYBACK -> when (resolvedMediaKind) {
                    OledMediaKind.AUDIO -> "Musik"
                    OledMediaKind.IMAGE -> "Fotos"
                    else -> "Video"
                }
                opMode == TvOperatingMode.RADIO -> "Radio"
                else -> when (oledContent) {
                    AssistOledContent.TV_STATUS -> uiState.activeAssistMode.label
                    AssistOledContent.NOW_PLAYING_EPG -> "EPG"
                    AssistOledContent.VOLUME_AND_SIGNAL -> "Audio & LAN"
                    AssistOledContent.COMPACT_ALL -> "Status"
                }
            },
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
            ),
            color = if (uiState.isDrPlusRecordingActive && !roomMode) LoeweRed else AmOledText,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp),
        )

        // Hauptbereich im OLED (entweder Raum-Auswahlliste wie im Foto oder strukturierte TV-Statuszeilen)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            if (roomMode) {
                val profiles = uiState.settings.tvProfiles.take(if (isOriginalOledHeight) 10 else 6)
                if (profiles.isEmpty()) {
                    Text(
                        text = "Keine TVs gespeichert",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmOledSub,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp),
                    )
                } else {
                    profiles.forEachIndexed { idx, profile ->
                        val isHighlighted = idx == highlightedRoomIndex
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isHighlighted) oledAccent else Color.Transparent)
                                .clickable { onSelectRoom(profile.id) }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (isHighlighted || profile.id == uiState.settings.activeTvId) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    fontSize = 12.sp,
                                ),
                                color = if (isHighlighted) Color.White else AmOledText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                val pipLabel = uiState.activePipDisplayName
                val livePlaybackTitle = uiState.currentPlaybackDisplayTitle
                val activeChannelName = status?.serviceName?.takeIf { it.isNotBlank() }
                    ?: livePlaybackTitle
                    ?: activeRoomName
                val opText = when (opMode) {
                    TvOperatingMode.DR_RECORDING -> "● Aufnahme aktiv"
                    TvOperatingMode.DR_TIMESHIFT -> "▶ Timeshift"
                    TvOperatingMode.DR_PLAYBACK -> livePlaybackTitle?.let { "▶ DR+ · $it" } ?: "▶ DR+ Wiedergabe"
                    TvOperatingMode.DLNA_PLAYBACK -> uiState.effectiveDlnaPlayback?.currentTrackTitle?.takeIf { it.isNotBlank() }
                        ?.let { "▶ DLNA · $it" } ?: "▶ DLNA Wiedergabe"
                    TvOperatingMode.RADIO -> livePlaybackTitle?.let { "♪ $it" } ?: "♪ Radio"
                    TvOperatingMode.TV_LIVE -> livePlaybackTitle ?: "TV Ein"
                    TvOperatingMode.DLNA_READY -> "DLNA bereit"
                    TvOperatingMode.STANDBY -> "Standby"
                    TvOperatingMode.WAKING -> "Wake-on-LAN…"
                    TvOperatingMode.UNREACHABLE -> "Nicht erreichbar"
                    TvOperatingMode.UNKNOWN -> activeRoomName
                }

                // Live-EPG-Treffer (laufende + nächste Sendung) mit normalisiertem Sendernamen ("Das Erste HD" <-> "Das Erste")
                val normalizedActiveChannel = remember(activeChannelName) {
                    normalizeOledChannelName(activeChannelName)
                }
                val channelEpgEvents = remember(uiState.epg.items, activeChannelName, normalizedActiveChannel, status?.locator) {
                    uiState.epg.items.filter { ev ->
                        (status?.locator?.isNotBlank() == true && ev.locator.equals(status.locator, ignoreCase = true)) ||
                            ev.channelName.equals(activeChannelName, ignoreCase = true) ||
                            (normalizedActiveChannel.isNotBlank() && normalizeOledChannelName(ev.channelName) == normalizedActiveChannel)
                    }
                }
                val statusRealEventTitle = status?.currentEventTitle?.trim()?.takeIf { candidate ->
                    candidate.isNotBlank() &&
                        !candidate.equals(activeChannelName, ignoreCase = true) &&
                        normalizeOledChannelName(candidate) != normalizedActiveChannel
                }
                val liveEpgEvent = remember(channelEpgEvents, statusRealEventTitle) {
                    channelEpgEvents.firstOrNull { it.isLiveNow }
                        ?: statusRealEventTitle?.let { title ->
                            channelEpgEvents.firstOrNull { it.title.equals(title, ignoreCase = true) }
                        }
                }
                val nextEpgEvent = remember(channelEpgEvents, liveEpgEvent) {
                    val nowSec = System.currentTimeMillis() / 1000L
                    channelEpgEvents
                        .filter { it.uuid != liveEpgEvent?.uuid && (it.startTimeEpochSeconds ?: 0L) >= nowSec - 60L }
                        .minByOrNull { it.startTimeEpochSeconds ?: Long.MAX_VALUE }
                }

                // Live-Cover / EPG-Sendungsbild / DR+-Thumbnail / DLNA-Cover ermitteln
                val directArtworkUrl: String? = remember(
                    opMode,
                    liveEpgEvent?.thumbnailUrl,
                    uiState.drPlusArchive.items,
                    uiState.dlnaEntries,
                    uiState.activeDlnaCastUrl,
                    livePlaybackTitle,
                    uiState.effectiveDlnaPlayback?.currentTrackTitle,
                    uiState.effectiveDlnaPlayback?.currentTrackUri,
                ) {
                    when (opMode) {
                        TvOperatingMode.DR_PLAYBACK,
                        TvOperatingMode.DR_RECORDING,
                        TvOperatingMode.DR_TIMESHIFT,
                        -> uiState.drPlusArchive.items.firstOrNull { rec ->
                            rec.thumbnailUrl?.isNotBlank() == true && (
                                livePlaybackTitle != null && rec.caption.contains(livePlaybackTitle, ignoreCase = true)
                                )
                        }?.thumbnailUrl ?: liveEpgEvent?.thumbnailUrl

                        TvOperatingMode.DLNA_PLAYBACK -> {
                            val streamUri = matchedDlnaEntry?.streamUrl
                                ?: uiState.effectiveDlnaPlayback?.currentTrackUri?.takeIf { it.isNotBlank() }
                                ?: uiState.activeDlnaCastUrl
                            matchedDlnaEntry?.thumbnailUrl?.takeIf { it.isNotBlank() }
                                ?: LoeweMediaCoverResolver.deriveMediaServerArtworkUrl(streamUri)
                                ?: if (resolvedMediaKind == OledMediaKind.IMAGE) {
                                    streamUri?.takeIf { it.startsWith("http", ignoreCase = true) }
                                } else {
                                    null
                                }
                        }

                        TvOperatingMode.TV_LIVE -> liveEpgEvent?.thumbnailUrl
                        else -> null
                    }
                }

                // Im Radio-/Internetradio-Betrieb: aktueller Titel/Interpret für automatische Cover-Suche
                val radioSongQuery: String? = if (opMode == TvOperatingMode.RADIO) {
                    val rawSong = status?.currentEventTitle?.trim()
                        ?.takeIf { it.isNotBlank() && !it.equals(activeChannelName, ignoreCase = true) }
                        ?: status?.currentEventExtendedInfo?.trim()
                            ?.takeIf { it.isNotBlank() && !it.equals(activeChannelName, ignoreCase = true) }
                    rawSong
                } else {
                    null
                }

                // Bei DLNA-Film-/Audio-Wiedergabe (oder DR+ ohne Thumbnail): Titel inkl. URI-Dateiname-Fallback für freie Online-Cover-DBs
                val dlnaLookupTitle: String? = when {
                    opMode == TvOperatingMode.DLNA_PLAYBACK && resolvedMediaKind != OledMediaKind.IMAGE -> {
                        uiState.effectiveDlnaPlayback?.currentTrackTitle?.takeIf { it.isNotBlank() }
                            ?: matchedDlnaEntry?.title?.takeIf { it.isNotBlank() }
                            ?: matchedRecentDlna?.title?.takeIf { it.isNotBlank() }
                            ?: LoeweMediaCoverResolver.extractFileNameFromUri(
                                uiState.effectiveDlnaPlayback?.currentTrackUri ?: uiState.activeDlnaCastUrl,
                            )
                            ?: status?.currentEventTitle?.takeIf { it.isNotBlank() }
                    }
                    opMode == TvOperatingMode.DR_PLAYBACK && directArtworkUrl == null -> {
                        livePlaybackTitle?.takeIf { it.isNotBlank() }
                            ?: status?.currentEventTitle?.takeIf { it.isNotBlank() }
                    }
                    else -> null
                }

                val nowPlayingLine = when (opMode) {
                    TvOperatingMode.DLNA_PLAYBACK -> uiState.effectiveDlnaPlayback?.currentTrackTitle?.takeIf { it.isNotBlank() }
                        ?: dlnaLookupTitle?.takeIf { it.isNotBlank() }
                        ?: uiState.effectiveDlnaPlayback?.transportState?.takeIf { it.isNotBlank() }
                        ?: "DLNA Wiedergabe"
                    TvOperatingMode.RADIO -> radioSongQuery
                        ?: statusRealEventTitle
                        ?: liveEpgEvent?.title?.takeIf { it.isNotBlank() }
                        ?: "Keine Titel-Info"
                    TvOperatingMode.DR_PLAYBACK,
                    TvOperatingMode.DR_TIMESHIFT,
                    -> statusRealEventTitle
                        ?: livePlaybackTitle?.takeIf { it.isNotBlank() }
                        ?: "DR+ Wiedergabe"
                    else -> statusRealEventTitle
                        ?: liveEpgEvent?.title?.takeIf { it.isNotBlank() }
                        ?: "Keine EPG-Info"
                }

                val nextProgramLine = nextEpgEvent?.let { ev ->
                    val startFormatted = ev.startTimeEpochSeconds?.let { sec ->
                        runCatching {
                            java.time.Instant.ofEpochSecond(sec)
                                .atZone(java.time.ZoneId.systemDefault())
                                .toLocalTime()
                                .format(DateTimeFormatter.ofPattern("HH:mm"))
                        }.getOrNull()
                    }
                    if (!startFormatted.isNullOrBlank()) "Danach: ${ev.title} · $startFormatted" else "Danach: ${ev.title}"
                } ?: "Danach: —"

                fun resolveSlotText(slot: OledSlotItem): String? = when (slot) {
                    OledSlotItem.SOURCE_OR_CHANNEL -> opText
                    OledSlotItem.NOW_PLAYING_TITLE -> nowPlayingLine
                    OledSlotItem.NEXT_PROGRAM -> nextProgramLine
                    OledSlotItem.VOLUME_AND_MUTE -> vol?.let {
                        if (muted) "Ton: MUTE" else "Lautstärke: $it%"
                    } ?: "Lautstärke: —"
                    OledSlotItem.PIP_AND_TIMERS -> listOfNotNull(
                        pipLabel?.let { "PIP: $it" },
                        if (uiState.isDrPlusRecordingActive) "● Aufnahme" else null,
                        if (uiState.timers.items.isNotEmpty()) "${uiState.timers.items.size} Timer" else null,
                    ).joinToString(" · ").ifBlank { "PIP aus · 0 Timer" }
                    OledSlotItem.DR_PLUS_STORAGE -> uiState.drPlusStorageInfo?.let {
                        String.format(java.util.Locale.GERMAN, "DR+ %.0f GB frei", it.freeGb)
                    } ?: "DR+ Speicher: —"
                    OledSlotItem.NETWORK_LATENCY -> uiState.connectionQuality.latencyMs?.let { "LAN: $it ms" }
                        ?: uiState.effectiveDeviceInfo.ip.ifBlank { "LAN: —" }
                    OledSlotItem.TV_MODEL_CHASSIS -> listOfNotNull(
                        uiState.effectiveDeviceInfo.modelName.takeIf { it.isNotBlank() },
                        uiState.effectiveDeviceInfo.chassis.takeIf { it.isNotBlank() },
                    ).joinToString(" · ").ifBlank { activeRoomName }
                    OledSlotItem.NONE -> null
                }

                val isCenterHero = oledArtworkLayout == OledArtworkLayout.CENTER_HERO && oledArtworkMode != OledArtworkMode.OFF
                val maxVisibleRows = when {
                    isOriginalOledHeight && isCenterHero -> 6
                    isOriginalOledHeight -> 8
                    isCenterHero -> 2
                    else -> 3
                }
                val activeRows: List<Pair<String, Boolean>> = oledSlots
                    .take(maxVisibleRows)
                    .mapIndexedNotNull { idx, slot ->
                        resolveSlotText(slot)?.let { text -> text to (idx == 0) }
                    }
                    .ifEmpty { listOf(opText to true) }

                val hiddenRowCount = (maxVisibleRows - activeRows.size).coerceAtLeast(0)
                val centerHeroCoverDp = when {
                    isOriginalOledHeight && oledGrowCoverOnHiddenRows -> (118 + hiddenRowCount * 22).coerceAtMost(216).dp
                    isOriginalOledHeight -> 118.dp
                    oledGrowCoverOnHiddenRows -> (56 + hiddenRowCount * 18).coerceAtMost(92).dp
                    else -> 56.dp
                }
                val leftCompactCoverDp = when {
                    isOriginalOledHeight && oledGrowCoverOnHiddenRows -> (64 + hiddenRowCount * 8).coerceAtMost(100).dp
                    isOriginalOledHeight -> 64.dp
                    oledGrowCoverOnHiddenRows -> (52 + hiddenRowCount * 10).coerceAtMost(74).dp
                    else -> 52.dp
                }

                @Composable
                fun OledArtworkFrame(sizeDp: Dp) {
                    Box(
                        modifier = Modifier
                            .size(sizeDp)
                            .background(Color(0xFF0D1B2C))
                            .border(1.dp, if (isCenterHero) Color.White.copy(alpha = 0.65f) else oledAccent.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val innerDp = (sizeDp - 2.dp).coerceAtLeast(32.dp)
                        val logoDp = (innerDp * 0.84f).coerceAtLeast(32.dp)
                        when (oledArtworkMode) {
                            OledArtworkMode.AUTO_COVER_OR_EPG -> AssistOledArtworkBox(
                                directImageUrl = directArtworkUrl,
                                radioSongQuery = radioSongQuery,
                                mediaKind = resolvedMediaKind,
                                mediaLookupTitle = dlnaLookupTitle,
                                contentDescription = activeChannelName,
                                modifier = Modifier.size(innerDp),
                                fallback = {
                                    Sl420ChannelLogoBox(
                                        caption = activeChannelName,
                                        channelNumber = null,
                                        logoUrl = null,
                                        modifier = Modifier.size(logoDp),
                                    )
                                },
                            )
                            OledArtworkMode.STATION_LOGO_ONLY -> Sl420ChannelLogoBox(
                                caption = activeChannelName,
                                channelNumber = null,
                                logoUrl = null,
                                modifier = Modifier.size(logoDp),
                            )
                            OledArtworkMode.OFF -> Unit
                        }
                    }
                }

                @Composable
                fun OledTextRow(line: String, highlighted: Boolean, centered: Boolean) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (highlighted) oledAccent else Color.Transparent)
                            .padding(horizontal = 6.dp, vertical = if (isOriginalOledHeight) 2.5.dp else 2.dp),
                        contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
                    ) {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = if (isOriginalOledHeight) 12.sp else 11.sp,
                            ),
                            color = if (highlighted) Color.White else AmOledSub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                        )
                    }
                }

                if (isCenterHero) {
                    // Original Assist-Media-Handbuch S. 3: Zeile 1 oben -> Großes zentriertes Cover/Logo (wächst bei ausgeblendeten Zeilen!) -> weitere Zeilen darunter
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (isOriginalOledHeight) 4.dp else 2.dp),
                    ) {
                        activeRows.firstOrNull()?.let { (line, hl) ->
                            OledTextRow(line = line, highlighted = hl, centered = true)
                        }
                        OledArtworkFrame(sizeDp = centerHeroCoverDp)
                        activeRows.drop(1).forEach { (line, hl) ->
                            OledTextRow(line = line, highlighted = hl, centered = true)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (oledArtworkMode == OledArtworkMode.OFF) 0.dp else 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (oledArtworkMode != OledArtworkMode.OFF) {
                            OledArtworkFrame(sizeDp = leftCompactCoverDp)
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(if (isOriginalOledHeight) 2.5.dp else 1.5.dp),
                        ) {
                            activeRows.take(3).forEach { (line, hl) ->
                                OledTextRow(
                                    line = line,
                                    highlighted = hl,
                                    centered = oledArtworkMode == OledArtworkMode.OFF,
                                )
                            }
                        }
                    }
                    // Im Original-Modus: zusätzliche angepinnte Zeilen 4–8 sauber über volle Breite
                    if (isOriginalOledHeight && activeRows.size > 3) {
                        Spacer(modifier = Modifier.height(5.dp))
                        HorizontalDivider(color = oledAccent.copy(alpha = 0.25f), thickness = 0.6.dp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            activeRows.drop(3).forEach { (line, hl) ->
                                OledTextRow(
                                    line = line,
                                    highlighted = hl,
                                    centered = oledArtworkMode == OledArtworkMode.OFF,
                                )
                            }
                        }
                    }
                }

                // Dynamischer DR+/DLNA/EPG-Wiedergabe- oder Lautstärkebalken inkl. Spielzeitinformationen!
                val showDrBar = status?.isDrPlusPlaybackActive == true
                val dlnaStreamUriForDuration = matchedDlnaEntry?.streamUrl
                    ?: uiState.effectiveDlnaPlayback?.currentTrackUri?.takeIf { it.isNotBlank() }
                    ?: uiState.activeDlnaCastUrl
                var mediaServerDurationSec by remember(dlnaStreamUriForDuration) { mutableStateOf(0L) }
                val baseDlnaDurSec = parseOledHmsSeconds(uiState.effectiveDlnaPlayback?.trackDuration)
                    .takeIf { it > 0L }
                    ?: parseOledHmsSeconds(matchedDlnaEntry?.duration).takeIf { it > 0L }
                    ?: matchedRecentDlna?.durationSeconds?.toLong()?.takeIf { it > 0L }
                    ?: 0L
                LaunchedEffect(opMode, dlnaStreamUriForDuration, baseDlnaDurSec) {
                    if (opMode == TvOperatingMode.DLNA_PLAYBACK && baseDlnaDurSec <= 0L && !dlnaStreamUriForDuration.isNullOrBlank()) {
                        val fetched = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            LoeweMediaCoverResolver.fetchMediaServerDurationSeconds(dlnaStreamUriForDuration)
                        } ?: 0L
                        mediaServerDurationSec = fetched
                    } else {
                        mediaServerDurationSec = 0L
                    }
                }
                val dlnaDurSec = if (baseDlnaDurSec > 0L) baseDlnaDurSec else mediaServerDurationSec
                val baseDlnaRelSec = parseOledHmsSeconds(uiState.effectiveDlnaPlayback?.relTime)
                val isDlnaPaused = uiState.effectiveDlnaPlayback?.transportState?.equals("PAUSED_PLAYBACK", ignoreCase = true) == true
                val isDlnaPlaying = opMode == TvOperatingMode.DLNA_PLAYBACK &&
                    uiState.effectiveDlnaPlayback?.transportState?.equals("PLAYING", ignoreCase = true) == true

                // Flüssiger 1-Sekunden-Live-Ticker für laufende DLNA-/DR+-Wiedergabe zwischen den TV-Polls
                var liveTickOffsetSec by remember(baseDlnaRelSec, status?.drPlusPositionSeconds, isDlnaPlaying, showDrBar) {
                    mutableIntStateOf(0)
                }
                LaunchedEffect(baseDlnaRelSec, status?.drPlusPositionSeconds, isDlnaPlaying, showDrBar) {
                    liveTickOffsetSec = 0
                    if (isDlnaPlaying || showDrBar) {
                        while (true) {
                            delay(1_000L)
                            liveTickOffsetSec += 1
                        }
                    }
                }

                val dlnaRelSec = if (isDlnaPlaying && baseDlnaRelSec > 0L) {
                    val ticked = baseDlnaRelSec + liveTickOffsetSec
                    if (dlnaDurSec > 0L) ticked.coerceAtMost(dlnaDurSec) else ticked
                } else {
                    baseDlnaRelSec
                }
                val showDlnaBar = opMode == TvOperatingMode.DLNA_PLAYBACK && (dlnaDurSec > 0L || dlnaRelSec > 0L)

                // EPG-Sendungsfortschritt für Live-TV (falls Start- & Endzeit vorliegen)
                val nowEpochSec = System.currentTimeMillis() / 1000L
                val epgStartSec = liveEpgEvent?.startTimeEpochSeconds
                val epgEndSec = liveEpgEvent?.endTimeEpochSeconds
                val showEpgBar = opMode == TvOperatingMode.TV_LIVE &&
                    epgStartSec != null && epgEndSec != null &&
                    epgEndSec > epgStartSec &&
                    nowEpochSec in epgStartSec..epgEndSec

                val isProgressMode = when (oledBarMode) {
                    OledBarMode.AUTO_PROGRESS_OR_VOLUME -> showDrBar || showDlnaBar || showEpgBar
                    OledBarMode.VOLUME_ONLY -> false
                    OledBarMode.PROGRESS_ONLY -> showDrBar || showDlnaBar || showEpgBar
                    OledBarMode.OFF -> false
                }
                val barVisible = when (oledBarMode) {
                    OledBarMode.AUTO_PROGRESS_OR_VOLUME -> showDrBar || showDlnaBar || showEpgBar || vol != null || (activeSeasonOverlay == null && dynamicBarSeason != null)
                    OledBarMode.VOLUME_ONLY -> vol != null
                    OledBarMode.PROGRESS_ONLY -> showDrBar || showDlnaBar || showEpgBar
                    OledBarMode.OFF -> false
                }
                val drDurSec = status?.currentEventDurationSeconds?.takeIf { it > 0L } ?: 0L
                val drPosSec = ((status?.drPlusPositionSeconds ?: 0L) + (if (showDrBar) liveTickOffsetSec.toLong() else 0L)).let { p ->
                    if (drDurSec > 0L) p.coerceIn(0L, drDurSec) else p.coerceAtLeast(0L)
                }

                val barFraction = when {
                    isProgressMode && showDlnaBar -> if (dlnaDurSec > 0L) {
                        (dlnaRelSec.toFloat() / dlnaDurSec.toFloat()).coerceIn(0.03f, 1f)
                    } else {
                        0.5f
                    }
                    isProgressMode && showDrBar -> {
                        val effectiveDur = drDurSec.takeIf { it > 0L } ?: 5_400L
                        (drPosSec.toFloat() / effectiveDur.toFloat()).coerceIn(0.03f, 1f)
                    }
                    isProgressMode && showEpgBar && epgStartSec != null && epgEndSec != null -> {
                        ((nowEpochSec - epgStartSec).toFloat() / (epgEndSec - epgStartSec).toFloat()).coerceIn(0.03f, 1f)
                    }
                    else -> ((vol ?: 30) / 100f).coerceIn(0.03f, 1f)
                }
                val playGlyph = if (isDlnaPaused) "❚❚" else "▶"
                val barLeftLabel = when {
                    isProgressMode && showDlnaBar -> "$playGlyph ${formatOledDuration(dlnaRelSec)}"
                    isProgressMode && showDrBar -> "▶ ${formatOledDuration(drPosSec)}"
                    isProgressMode && showEpgBar && epgStartSec != null -> {
                        val elapsedMin = ((nowEpochSec - epgStartSec) / 60L).coerceAtLeast(0L)
                        "${formatOledEpochClock(epgStartSec)} · ${elapsedMin}m"
                    }
                    else -> if (muted) "Ton: MUTE" else "Lautstärke"
                }
                val barRightLabel = when {
                    isProgressMode && showDlnaBar -> if (dlnaDurSec > 0L) {
                        val remain = (dlnaDurSec - dlnaRelSec).coerceAtLeast(0L)
                        "−${formatOledDuration(remain)} / ${formatOledDuration(dlnaDurSec)}"
                    } else {
                        "DLNA"
                    }
                    isProgressMode && showDrBar -> if (drDurSec > 0L) formatOledDuration(drDurSec) else "DR+"
                    isProgressMode && showEpgBar && epgEndSec != null -> formatOledEpochClock(epgEndSec)
                    else -> vol?.let { "$it%" } ?: "—"
                }
                val activeBarSeason = if (activeSeasonOverlay == null) dynamicBarSeason else null
                if (barVisible) {
                    Spacer(modifier = Modifier.weight(1f))
                    AssistMediaDynamicSeasonBar(
                        fraction = barFraction,
                        barColor = when {
                            uiState.isDrPlusRecordingActive -> LoeweRed
                            muted && !isProgressMode -> LoeweAmber
                            else -> oledAccent
                        },
                        season = activeBarSeason?.first,
                        animationTriggerId = activeBarSeason?.second ?: 0L,
                        labelLeft = barLeftLabel,
                        labelRight = barRightLabel,
                        onAnimationFinished = { dynamicBarSeason = null },
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
        }

        // Untere OLED-Statusleiste (exakt wie "16:45  Kitchen  [Batterie]" im Foto)
        if (oledShowClockAndBattery) {
            HorizontalDivider(color = oledAccent.copy(alpha = 0.65f), thickness = 0.8.dp)
            Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = clockText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = AmOledText,
            )
            Text(
                text = activeRoomName,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = AmOledText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                textAlign = TextAlign.Center,
            )
            // Echter Live-Akkustand des Android-Endgerätes (inkl. Lade-Indikator)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (isCharging) {
                    Canvas(modifier = Modifier.size(width = 7.dp, height = 9.dp)) {
                        val bolt = Path().apply {
                            moveTo(size.width * 0.62f, 0f)
                            lineTo(size.width * 0.12f, size.height * 0.54f)
                            lineTo(size.width * 0.48f, size.height * 0.54f)
                            lineTo(size.width * 0.36f, size.height)
                            lineTo(size.width * 0.88f, size.height * 0.44f)
                            lineTo(size.width * 0.52f, size.height * 0.44f)
                            close()
                        }
                        drawPath(bolt, color = LoeweEmerald)
                    }
                }
                Text(
                    text = "$batteryPercent%",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = when {
                        isCharging -> LoeweEmerald
                        batteryPercent <= 15 -> LoeweRed
                        batteryPercent <= 30 -> LoeweAmber
                        else -> AmOledSub
                    },
                )
                Canvas(modifier = Modifier.size(width = 18.dp, height = 9.dp)) {
                    val bodyW = size.width - 2.5.dp.toPx()
                    drawRect(
                        color = AmOledText,
                        topLeft = Offset.Zero,
                        size = Size(bodyW, size.height),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawRect(
                        color = AmOledText,
                        topLeft = Offset(bodyW, size.height * 0.25f),
                        size = Size(2.dp.toPx(), size.height * 0.5f),
                    )
                    val fillColor = when {
                        isCharging -> LoeweEmerald
                        batteryPercent <= 15 -> LoeweRed
                        batteryPercent <= 30 -> LoeweAmber
                        else -> AmOledText
                    }
                    val fillFraction = (batteryPercent / 100f).coerceIn(0.05f, 1f)
                    drawRect(
                        color = fillColor,
                        topLeft = Offset(1.5.dp.toPx(), 1.5.dp.toPx()),
                        size = Size((bodyW - 3.dp.toPx()) * fillFraction, size.height - 3.dp.toPx()),
                    )
                }
            }
        }
        }
    }
    // Transparenter interaktiver Display-Layer (klettert am Text hoch, hüpft über Zeilen, spielt mit Uhr & Akku)
    if (activeSeasonOverlay == null) {
        interactiveSeasonPlay?.let { (season, variantIdx, trigId) ->
            val currentBarFrac = when {
                status?.isDrPlusPlaybackActive == true -> {
                    val dur = status.currentEventDurationSeconds?.takeIf { it > 0L } ?: 5_400L
                    val pos = status.drPlusPositionSeconds?.coerceAtLeast(0L) ?: (dur / 3L)
                    (pos.toFloat() / dur.toFloat()).coerceIn(0.05f, 0.95f)
                }
                vol != null -> (vol / 100f).coerceIn(0.05f, 0.95f)
                else -> 0.55f
            }
            AssistMediaInteractiveSeasonOverlay(
                season = season,
                variantIndex = variantIdx,
                triggerId = trigId,
                barFraction = currentBarFrac,
                onFinished = { interactiveSeasonPlay = null },
            )
        }
    }
    activeSeasonOverlay?.let { (season, trigId) ->
        AssistMediaOledSeasonOverlay(
            season = season,
            triggerId = trigId,
            onFinished = {
                activeSeasonOverlay = null
                // Nach dem kurzen Startgruß eine der 10 interaktiven Display-Animationen über dem Live-Text starten!
                if (seasonsActive) {
                    dynamicBarSeason = season to System.currentTimeMillis()
                    val nextVariant = interactiveCursor % SeasonPlayBehavior.entries.size
                    interactiveCursor = (interactiveCursor + 1) % SeasonPlayBehavior.entries.size
                    interactiveSeasonPlay = Triple(season, nextVariant, System.currentTimeMillis() + 3L)
                }
            },
        )
    }
    }
}

@Composable
private fun AssistMediaMiniDomeKey(
    topLabel: String,
    metallic: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    accentRing: Color? = null,
    topIcon: (@Composable (Color) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val alpha = if (enabled) 1f else 0.45f
    val labelColor = AmOledText.copy(alpha = alpha)
    Column(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (topIcon != null) {
            topIcon(labelColor)
        } else {
            Text(
                text = topLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = labelColor,
            )
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        if (metallic) {
                            listOf(Color(0xFFD5DCE2), Color(0xFF77808A))
                        } else {
                            listOf(Color(0xFF454C55), Color(0xFF101316))
                        },
                    ),
                )
                .border(
                    width = if (accentRing != null) 1.3.dp else 0.8.dp,
                    color = accentRing ?: Color(0xFF5A626B),
                    shape = CircleShape,
                ),
        )
    }
}

@Composable
private fun AssistMediaSlimKey(
    topLabel: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    topIcon: (@Composable (Color) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val alpha = if (enabled) 1f else 0.45f
    val pillShape = RoundedCornerShape(4.dp)
    val pressModifier = if (enabled && onLongPress != null) {
        Modifier.pointerInput(onClick, onLongPress) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                val downTime = System.currentTimeMillis()
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.all { !it.pressed }) {
                        val heldMs = System.currentTimeMillis() - downTime
                        if (heldMs >= 900L) onLongPress() else onClick()
                        break
                    }
                }
            }
        }
    } else {
        Modifier.clickable(enabled = enabled, onClick = onClick)
    }

    val labelColor = if (selected) LoeweIceBlue else AmOledText.copy(alpha = alpha)
    Column(
        modifier = modifier.then(pressModifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (topIcon != null) {
            Box(modifier = Modifier.height(12.dp), contentAlignment = Alignment.Center) {
                topIcon(labelColor)
            }
        } else {
            Text(
                text = topLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = 0.4.sp,
                ),
                color = labelColor,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .shadow(2.dp, pillShape)
                .clip(pillShape)
                .background(Brush.verticalGradient(listOf(AmPillTop, AmPillBottom)))
                .border(
                    width = if (selected) 1.dp else 0.6.dp,
                    color = if (selected) LoeweIceBlue else AmPillBorder,
                    shape = pillShape,
                ),
        )
    }
}

@Composable
private fun AssistMediaDigitDomeKey(
    primary: String,
    secondary: String,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    compactPrimary: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val alpha = if (enabled) 1f else 0.45f
    val pressModifier = if (enabled && onLongPress != null) {
        Modifier.pointerInput(onClick, onLongPress) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                val downTime = System.currentTimeMillis()
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.all { !it.pressed }) {
                        val heldMs = System.currentTimeMillis() - downTime
                        if (heldMs >= 750L) onLongPress() else onClick()
                        break
                    }
                }
            }
        }
    } else {
        Modifier.clickable(enabled = enabled, onClick = onClick)
    }

    Column(
        modifier = modifier
            .then(pressModifier)
            .height(42.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            if (compactPrimary) {
                Text(
                    text = primary,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.4.sp,
                    ),
                    color = AmOledText.copy(alpha = alpha),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            } else {
                // Feste Spaltengeometrie wie auf der Original Assist Media:
                // 1/4/7, 2/5/8/0 und 3/6/9 stehen exakt lotrecht übereinander,
                // die SMS-Buchstaben (abc..wxyz / AV) verschieben niemals die Ziffern-Achse!
                Row(
                    modifier = Modifier.width(50.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Start,
                ) {
                    Text(
                        text = primary,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = AmOledText.copy(alpha = alpha),
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.width(18.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = secondary,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.5.sp,
                            letterSpacing = 0.2.sp,
                        ),
                        color = AmOledSub.copy(alpha = alpha * 0.92f),
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        modifier = Modifier.width(29.dp),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .size(18.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFF474E57), Color(0xFF0E1114))))
                .border(0.75.dp, Color(0xFF5D656F), CircleShape),
        )
    }
}

@Composable
private fun AssistMediaSilverNavWheel(
    enabled: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onOk: () -> Unit,
) {
    val wheelSize: Dp = 126.dp
    val centerSize: Dp = 54.dp
    val alpha = if (enabled) 1f else 0.5f

    Box(
        modifier = Modifier.size(wheelSize),
        contentAlignment = Alignment.Center,
    ) {
        // Äußerer gebürsteter Silberring (exakt wie das charakteristische Assist-Media-Rad im Foto)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            AmWheelSilverLight.copy(alpha = alpha),
                            AmWheelSilverDark.copy(alpha = alpha),
                            AmWheelSilverLight.copy(alpha = alpha),
                            AmWheelSilverMid.copy(alpha = alpha),
                        ),
                    ),
                )
                .border(1.2.dp, Color(0xFFF3F6F9).copy(alpha = 0.7f), CircleShape),
        )

        // 4 Richtungstasten + taktile Vertiefungspunkte (N/S/O/W)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(width = 56.dp, height = 34.dp)
                .clickable(enabled = enabled, onClick = onUp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF343B43)),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .size(width = 56.dp, height = 34.dp)
                .clickable(enabled = enabled, onClick = onDown),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF343B43)),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(width = 34.dp, height = 56.dp)
                .clickable(enabled = enabled, onClick = onLeft),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF343B43)),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(width = 34.dp, height = 56.dp)
                .clickable(enabled = enabled, onClick = onRight),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF343B43)),
            )
        }

        // Dunkle zentrale OK-Taste
        Box(
            modifier = Modifier
                .size(centerSize)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(AmWheelCenterTop, AmWheelCenterBottom)))
                .border(1.2.dp, Color(0xFF5D6670), CircleShape)
                .clickable(enabled = enabled, onClick = onOk),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "OK",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.8.sp,
                ),
                color = AmOledText.copy(alpha = alpha),
            )
        }
    }
}

@Composable
private fun AssistMediaColorBarKey(
    barColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .height(9.dp)
            .shadow(2.dp, shape)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        barColor.copy(alpha = if (enabled) 1f else 0.4f),
                        barColor.copy(alpha = if (enabled) 0.72f else 0.3f),
                    ),
                ),
            )
            .border(0.6.dp, Color.White.copy(alpha = 0.25f), shape)
            .clickable(enabled = enabled, onClick = onClick),
    )
}

@Composable
private fun AssistMediaTransportBarKey(
    symbol: String,
    topColor: Color,
    bottomColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    symbolColor: Color = AmOledText,
    modifier: Modifier = Modifier,
) {
    val alpha = if (enabled) 1f else 0.45f
    val shape = RoundedCornerShape(4.dp)
    Column(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = symbolColor.copy(alpha = alpha),
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .shadow(2.dp, shape)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(topColor.copy(alpha = alpha), bottomColor.copy(alpha = alpha)),
                    ),
                )
                .border(0.6.dp, Color.White.copy(alpha = 0.22f), shape),
        )
    }
}

/** Originalgetreues, gestochen scharfes Standby-/Power-Vektorsymbol für die Assist Media. */
@Composable
private fun AssistMediaPowerSymbol(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = 1.45.dp.toPx(), cap = StrokeCap.Round)
        val inset = size.minDimension * 0.14f
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        drawArc(
            color = color,
            startAngle = -52f,
            sweepAngle = 284f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = stroke,
        )
        drawLine(
            color = color,
            start = Offset(size.width / 2f, size.height * 0.06f),
            end = Offset(size.width / 2f, size.height * 0.48f),
            strokeWidth = 1.45.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/** Scharfes Lautsprecher-Vektorsymbol für die Ton-Taste auf der Assist Media (ohne System-Emoji). */
@Composable
private fun AssistMediaSpeakerSymbol(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.12f, h * 0.36f)
            lineTo(w * 0.36f, h * 0.36f)
            lineTo(w * 0.68f, h * 0.14f)
            lineTo(w * 0.68f, h * 0.86f)
            lineTo(w * 0.36f, h * 0.64f)
            lineTo(w * 0.12f, h * 0.64f)
            close()
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.25.dp.toPx(), join = StrokeJoin.Miter),
        )
        drawArc(
            color = color,
            startAngle = -45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w * 0.62f, h * 0.28f),
            size = Size(w * 0.28f, h * 0.44f),
            style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

/**
 * Eingebetteter YouTube-Mini-Player direkt im OLED-Fenster der **Loewe Assist Media**:
 * Spielt das aus der YouTube-Suche gewählte Video direkt im OLED-Display (16:9) ab, inklusive
 * Hardware-Videocompositing ohne Rounded-Clip-Layer, 1-Tap-Übergabe auf den Loewe TV (`TV`),
 * Web-Fallback (`Web`) und sauberem Schließen (`✕`).
 */
private fun normalizeOledChannelName(raw: String?): String =
    raw.orEmpty()
        .lowercase(java.util.Locale.ROOT)
        .replace(Regex("\\b(hd|uhd|sd|tv|4k)\\b"), "")
        .replace(Regex("[^a-z0-9äöüß]"), "")
        .trim()

private fun formatOledDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return if (h > 0L) {
        String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(java.util.Locale.ROOT, "%02d:%02d", m, s)
    }
}

private fun formatOledEpochClock(epochSec: Long): String =
    runCatching {
        java.time.Instant.ofEpochSecond(epochSec)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalTime()
            .format(DateTimeFormatter.ofPattern("HH:mm"))
    }.getOrDefault("")

private fun parseOledHmsSeconds(raw: String?): Long {
    val clean = raw?.trim()?.takeIf { it.isNotBlank() && !it.contains("NOT_IMPLEMENTED", ignoreCase = true) }
        ?: return 0L
    val parts = clean.split(':')
    if (parts.size == 3) {
        val h = parts[0].toLongOrNull() ?: return 0L
        val m = parts[1].toLongOrNull() ?: return 0L
        val s = parts[2].substringBefore('.').toLongOrNull() ?: return 0L
        return (h * 3600L + m * 60L + s).coerceAtLeast(0L)
    }
    if (parts.size == 2) {
        val m = parts[0].toLongOrNull() ?: return 0L
        val s = parts[1].substringBefore('.').toLongOrNull() ?: return 0L
        return (m * 60L + s).coerceAtLeast(0L)
    }
    return 0L
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AssistMediaOledYouTubePlayer(
    video: YouTubeSearchItem,
    canPlayOnTv: Boolean,
    onPlayOnTv: (startTimeSeconds: Int) -> Unit,
    onClose: () -> Unit,
) {
    var useMobileWebFallback by rememberSaveable(video.videoId) { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastKnownPositionSec by remember(video.videoId) { mutableIntStateOf(0) }
    var handoffTriggered by remember(video.videoId) { mutableStateOf(false) }

    fun stopAndHandOffToTv() {
        if (handoffTriggered) return
        handoffTriggered = true
        val wv = webViewRef
        val fallbackSec = lastKnownPositionSec.coerceAtLeast(0)
        if (wv == null) {
            onPlayOnTv(fallbackSec)
            return
        }
        val queryTimeJs = """
            (function(){
              try {
                if (window._loeweYtPlayer && typeof window._loeweYtPlayer.getCurrentTime === 'function') {
                  var t = window._loeweYtPlayer.getCurrentTime();
                  if (typeof t === 'number' && !isNaN(t) && t >= 0) return Math.floor(t);
                }
              } catch(_) {}
              try {
                var v = document.querySelector('video');
                if (v && typeof v.currentTime === 'number' && !isNaN(v.currentTime) && v.currentTime >= 0) {
                  return Math.floor(v.currentTime);
                }
              } catch(_) {}
              return -1;
            })();
        """.trimIndent()
        runCatching {
            wv.evaluateJavascript(queryTimeJs) { raw ->
                val parsed = raw?.trim()?.trim('"')?.toDoubleOrNull()?.toInt()
                val finalSec = if (parsed != null && parsed >= 0) parsed else fallbackSec
                runCatching {
                    wv.onPause()
                    wv.loadUrl("about:blank")
                }
                onPlayOnTv(finalSec)
            }
        }.onFailure {
            runCatching {
                wv.onPause()
                wv.loadUrl("about:blank")
            }
            onPlayOnTv(fallbackSec)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.onPause()
                webViewRef?.loadUrl("about:blank")
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AmOledBg)
            .border(1.dp, Color(0xFF456284)),
    ) {
        // Kompakte OLED-Steuerleiste über dem YouTube-Video
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A1728))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = "▶ ${video.title}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = AmOledText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .background(Color(0xFF1A2A3D), RoundedCornerShape(2.dp))
                    .clickable { useMobileWebFallback = !useMobileWebFallback }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (useMobileWebFallback) "Embed" else "Web",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                    color = AmOledSub,
                )
            }
            if (canPlayOnTv) {
                Box(
                    modifier = Modifier
                        .background(AmOledHighlight, RoundedCornerShape(2.dp))
                        .clickable { stopAndHandOffToTv() }
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "TV",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .background(LoeweRed.copy(alpha = 0.85f), RoundedCornerShape(2.dp))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "✕",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                )
            }
        }

        // Live-YouTube-Video im exakten 16:9-OLED-Fenster (kein clip/shadow-Ancestor -> Hardware-Video sichtbar!)
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            factory = { ctx ->
                val container = FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.BLACK)
                    clipChildren = false
                    clipToPadding = false
                }
                val wv = WebView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.BLACK)
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    isFocusable = true
                    isFocusableInTouchMode = true
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.loadWithOverviewMode = false
                    settings.useWideViewPort = false
                    settings.builtInZoomControls = false
                    settings.displayZoomControls = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    // Moderner Chrome-Mobile-UA ohne "; wv" verhindert YouTube-Embed-152-4/Bot-Blockaden
                    settings.userAgentString =
                        "Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                    runCatching {
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    }
                    addJavascriptInterface(
                        object {
                            @Suppress("unused")
                            @JavascriptInterface
                            fun onEmbedError(code: Int) {
                                // Bei Embed-Sperre (101 / 150 / 152 / 153) automatisch auf m.youtube.com umschalten
                                if (code >= 0) {
                                    post {
                                        if (!useMobileWebFallback) {
                                            useMobileWebFallback = true
                                        }
                                    }
                                }
                            }

                            @Suppress("unused")
                            @JavascriptInterface
                            fun onTimeUpdate(seconds: Double) {
                                val sec = seconds.toInt()
                                if (sec >= 0) {
                                    post { lastKnownPositionSec = sec }
                                }
                            }
                        },
                        "AndroidOledBridge",
                    )
                    var customVideoView: View? = null
                    var customCallback: WebChromeClient.CustomViewCallback? = null
                    webChromeClient = object : WebChromeClient() {
                        override fun getDefaultVideoPoster(): Bitmap =
                            Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
                                eraseColor(android.graphics.Color.BLACK)
                            }

                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            if (view == null) return
                            customVideoView?.let { container.removeView(it) }
                            customVideoView = view
                            customCallback = callback
                            container.addView(
                                view,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }

                        override fun onHideCustomView() {
                            customVideoView?.let { container.removeView(it) }
                            customVideoView = null
                            customCallback?.onCustomViewHidden()
                            customCallback = null
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val scheme = request?.url?.scheme?.lowercase().orEmpty()
                            // Keine App-Intents (intent://, vnd.youtube://) nach außen öffnen – im OLED bleiben!
                            return scheme != "http" && scheme != "https"
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (url?.contains("m.youtube.com/watch") == true) {
                                // Auf m.youtube.com die obere App-Leiste ausblenden, Video einpassen & Zeitposition melden
                                view?.evaluateJavascript(
                                    """
                                    (function(){
                                      var s = document.getElementById('loewe-oled-css');
                                      if (!s) {
                                        s = document.createElement('style');
                                        s.id = 'loewe-oled-css';
                                        s.textContent = 'ytm-mobile-topbar-renderer, .mobile-topbar-header, ytm-promoted-sparkles-web-renderer { display:none !important; } body, ytm-app { padding-top:0 !important; background:#000 !important; } #player-container-id, .player-container { position:fixed !important; top:0 !important; left:0 !important; width:100vw !important; height:100vh !important; z-index:9999 !important; background:#000 !important; }';
                                        document.head.appendChild(s);
                                      }
                                      var v = document.querySelector('video');
                                      if (v) { v.setAttribute('playsinline',''); v.play().catch(function(){}); }
                                      if (!window._loeweTimeTimer) {
                                        window._loeweTimeTimer = setInterval(function(){
                                          var vid = document.querySelector('video');
                                          if (vid && typeof vid.currentTime === 'number' && !isNaN(vid.currentTime) && window.AndroidOledBridge && window.AndroidOledBridge.onTimeUpdate) {
                                            window.AndroidOledBridge.onTimeUpdate(vid.currentTime);
                                          }
                                        }, 1000);
                                      }
                                    })();
                                    """.trimIndent(),
                                    null,
                                )
                            }
                        }
                    }
                    onResume()
                    resumeTimers()
                }
                container.addView(wv)
                container.tag = wv
                webViewRef = wv
                container
            },
            update = { container ->
                val wv = (container.tag as? WebView) ?: return@AndroidView
                val tagKey = "${video.videoId}|$useMobileWebFallback"
                if (wv.tag != tagKey) {
                    wv.tag = tagKey
                    val safeId = video.videoId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
                    val appOrigin = "https://${container.context.packageName}"
                    if (useMobileWebFallback) {
                        wv.settings.useWideViewPort = true
                        wv.settings.loadWithOverviewMode = true
                        val startSuffix = if (lastKnownPositionSec > 1) "&t=${lastKnownPositionSec}s" else ""
                        wv.loadUrl("https://m.youtube.com/watch?v=$safeId$startSuffix")
                    } else {
                        wv.settings.useWideViewPort = false
                        wv.settings.loadWithOverviewMode = false
                        // Offizielle YouTube IFrame Player API mit App-Identität als Origin/Referer (https://de.loewe.remote):
                        // behebt Error 152-4 / 153, meldet Live-Zeitposition und schaltet bei Embed-Sperre automatisch auf m.youtube.com um!
                        val html = """
                            <!DOCTYPE html>
                            <html>
                            <head>
                              <meta charset="utf-8"/>
                              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
                              <meta name="referrer" content="strict-origin-when-cross-origin"/>
                              <style>
                                html, body, #player { margin:0; padding:0; width:100vw; height:100vh; background:#000; overflow:hidden; }
                                iframe { position:fixed; top:0; left:0; width:100vw; height:100vh; border:0; }
                              </style>
                            </head>
                            <body>
                              <div id="player"></div>
                              <script>
                                var tag = document.createElement('script');
                                tag.src = 'https://www.youtube.com/iframe_api';
                                document.head.appendChild(tag);
                                function onYouTubeIframeAPIReady() {
                                  window._loeweYtPlayer = new YT.Player('player', {
                                    videoId: '$safeId',
                                    width: '100%',
                                    height: '100%',
                                    playerVars: {
                                      autoplay: 1,
                                      playsinline: 1,
                                      controls: 1,
                                      rel: 0,
                                      modestbranding: 1,
                                      fs: 1,
                                      enablejsapi: 1,
                                      origin: '$appOrigin'
                                    },
                                    events: {
                                      onReady: function(e) {
                                        try { e.target.playVideo(); } catch(_) {}
                                        setInterval(function(){
                                          try {
                                            var t = e.target.getCurrentTime();
                                            if (typeof t === 'number' && !isNaN(t) && window.AndroidOledBridge && window.AndroidOledBridge.onTimeUpdate) {
                                              window.AndroidOledBridge.onTimeUpdate(t);
                                            }
                                          } catch(_) {}
                                        }, 1000);
                                      },
                                      onError: function(e) {
                                        if (window.AndroidOledBridge && window.AndroidOledBridge.onEmbedError) {
                                          window.AndroidOledBridge.onEmbedError(e && e.data ? e.data : 152);
                                        }
                                      }
                                    }
                                  });
                                }
                              </script>
                            </body>
                            </html>
                        """.trimIndent()
                        wv.loadDataWithBaseURL(
                            appOrigin,
                            html,
                            "text/html",
                            "utf-8",
                            null,
                        )
                    }
                }
            },
        )
    }
}
