package de.loewe.remote.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.loewe.remote.data.network.LoeweTvApp
import de.loewe.remote.data.persistence.AssistDeviceMode
import de.loewe.remote.data.persistence.AssistSkinMode
import de.loewe.remote.data.soap.LoeweHdrKeys
import de.loewe.remote.data.soap.LoeweRCKeys
import de.loewe.remote.ui.components.LoeweMuteIcon
import de.loewe.remote.ui.components.RemoteSkinBrandWordmark
import de.loewe.remote.ui.state.LoeweRemoteUiState
import de.loewe.remote.ui.theme.LoeweAmber
import de.loewe.remote.ui.theme.LoeweEmerald
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweRed

// =============================================================================
// 1:1 PORTIERUNG 1 — LOEWE ASSIST EASY (Kompakte silberne Alu-Fernbedienung)
// =============================================================================

private val EasyBodyTop = Color(0xFFE5E8EC)
private val EasyBodyMid = Color(0xFFD8DCE2)
private val EasyBodyBottom = Color(0xFFC9CED6)
private val EasyBorder = Color(0xFF7D838C)
private val EasyHairline = Color(0xFF565B64)
private val EasyKeyTop = Color(0xFFE7EAEE)
private val EasyKeyBottom = Color(0xFFCFD4DC)
private val EasyKeyBorder = Color(0xFF6B717A)
private val EasyInk = Color(0xFF202328)
private val EasySubInk = Color(0xFF3A3F47)
private val EasyDpadRingTop = Color(0xFFC0C5CD)
private val EasyDpadRingBottom = Color(0xFFA9B0B9)
private val EasyPauseRedTop = Color(0xFFC42A3B)
private val EasyPauseRedBottom = Color(0xFF961827)

/**
 * 1:1 Nachbildung der klassischen **Loewe Assist Easy**:
 * - Schwarze Hochglanz-IR-Kappe oben mit diagonalem Glanzreflex
 * - Kompaktes, gebürstetes silbernes Gehäuse
 * - Mute (links) & Standby/Power (rechts)
 * - 3 LED-Indikatorpunkte über TV · AUDIO · RADIO
 * - TEXT/EPG · HOME/MENU · INFO
 * - Gerahmtes 4-Quadranten-Steuerfeld (+V / P+ / −V / P−) mit großem rundem Steuerkreuz & OK
 * - 4 Farbbalken (Rot/Grün/Gelb/Blau) direkt über den 4 runden Transporttasten (◄◄ / ▶ / ■ / ►►)
 * - AUX/REC (links mit rotem Aufnahmepunkt) & rote runde Pause-Taste (rechts)
 * - Zentriertes dunkles „LOEWE.“-Logo auf der unteren Handballenauflage.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AssistEasyRemoteShell(
    uiState: LoeweRemoteUiState,
    enabled: Boolean,
    onTriggerKey: (Int) -> Unit,
    onTriggerLongKey: (Int) -> Unit,
    onTriggerHdrKey: (Int) -> Unit,
    onInstantRecord: () -> Unit,
    onSelectAssistDeviceMode: (AssistDeviceMode) -> Unit,
    onOpenSourcePicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = uiState.currentStatus
    val isMuted = (status?.isMuted ?: uiState.volumes?.isMuted) == true
    val activeMode = uiState.activeAssistMode
    val activeLed = when {
        uiState.isDrPlusRecordingActive -> LoeweRed
        status?.isPoweredOn == true -> LoeweEmerald
        status?.isStandby == true -> LoeweAmber
        else -> Color(0xFF3E444D)
    }
    val inactiveLed = Color(0xFF2B2F36)
    val tvLed = if (activeMode == AssistDeviceMode.TV) activeLed else inactiveLed
    val audioLed = if (activeMode == AssistDeviceMode.AUDIO) LoeweEmerald else inactiveLed
    val radioLed = if (status?.isRadioMode == true) LoeweIceBlue else inactiveLed

    val shellShape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 312.dp)
            .shadow(14.dp, shellShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shellShape)
            .background(Brush.verticalGradient(listOf(EasyBodyTop, EasyBodyMid, EasyBodyBottom)))
            .border(1.dp, EasyBorder, shellShape),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 1. Schwarze Hochglanz-IR-Kappe mit feinem diagonalem Reflex links
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFF0B0C0E), Color(0xFF1A1D22)))),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gloss = Path().apply {
                    moveTo(size.width * 0.12f, size.height)
                    lineTo(size.width * 0.24f, 0f)
                    lineTo(size.width * 0.34f, 0f)
                    lineTo(size.width * 0.22f, size.height)
                    close()
                }
                drawPath(gloss, color = Color.White.copy(alpha = 0.14f))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 2. Mute (links) & Standby/Power (rechts)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EasyRoundButton(
                    size = 44.dp,
                    enabled = enabled,
                    borderColor = if (isMuted) LoeweAmber else EasyKeyBorder,
                    onClick = { onTriggerKey(LoeweRCKeys.MUTE) },
                ) { ink ->
                    LoeweMuteIcon(color = if (isMuted) Color(0xFFB46900) else ink)
                }

                EasyRoundButton(
                    size = 44.dp,
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.POWER) },
                ) { ink ->
                    SkinPowerVectorIcon(color = ink)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Drei LED-Indikatorpunkte + TV · AUDIO · RADIO
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                EasyModeColumn(
                    ledColor = tvLed,
                    label = "TV",
                    enabled = enabled,
                    onClick = {
                        onSelectAssistDeviceMode(AssistDeviceMode.TV)
                        onTriggerKey(LoeweRCKeys.TV_MODE)
                    },
                )
                EasyModeColumn(
                    ledColor = audioLed,
                    label = "AUDIO",
                    enabled = enabled,
                    onClick = {
                        onSelectAssistDeviceMode(AssistDeviceMode.AUDIO)
                        onTriggerKey(LoeweRCKeys.SOUND)
                    },
                )
                EasyModeColumn(
                    ledColor = radioLed,
                    label = "RADIO",
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.RADIO_MODE) },
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 4. TEXT/EPG · HOME/MENU · INFO
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "TEXT/EPG",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EasySubInk,
                        letterSpacing = 0.4.sp,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    EasyRoundButton(
                        size = 44.dp,
                        enabled = enabled,
                        onClick = { onTriggerKey(LoeweRCKeys.EPG) },
                        onLongClick = { onTriggerKey(LoeweRCKeys.TEXT) },
                    ) { ink ->
                        SkinEpgTextVectorIcon(color = ink)
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "HOME",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EasySubInk,
                        letterSpacing = 0.5.sp,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    EasyRoundButton(
                        size = 44.dp,
                        enabled = enabled,
                        onClick = { onTriggerKey(LoeweRCKeys.MENU) },
                        onLongClick = { onTriggerKey(LoeweRCKeys.HOME) },
                    ) { ink ->
                        Text(
                            text = "MENU",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = ink,
                            letterSpacing = 0.3.sp,
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(modifier = Modifier.height(14.dp))
                    EasyRoundButton(
                        size = 44.dp,
                        enabled = enabled,
                        onClick = { onTriggerKey(LoeweRCKeys.INFO) },
                        onLongClick = { onTriggerKey(LoeweRCKeys.BACK) },
                    ) { ink ->
                        Text(
                            text = "INFO",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = ink,
                            letterSpacing = 0.3.sp,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 5. Gerahmtes 4-Quadranten-Steuerfeld (+V / P+ / −V / P−) mit rundem Steuerkreuz & OK
            val navBoxShape = RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(194.dp)
                    .clip(navBoxShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFFDADEE4), Color(0xFFCCD1D9))))
                    .border(1.2.dp, EasyHairline, navBoxShape),
                contentAlignment = Alignment.Center,
            ) {
                // 4 Quadranten mit Kreuztrennlinien
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.VOLUME_UP) }
                                .padding(start = 12.dp, top = 10.dp),
                            contentAlignment = Alignment.TopStart,
                        ) {
                            Text(
                                text = "+V",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EasyInk,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(EasyHairline),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.CHANNEL_UP) }
                                .padding(end = 12.dp, top = 10.dp),
                            contentAlignment = Alignment.TopEnd,
                        ) {
                            Text(
                                text = "P+",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EasyInk,
                            )
                        }
                    }
                    HorizontalDivider(color = EasyHairline, thickness = 1.dp)
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.VOLUME_DOWN) }
                                .padding(start = 12.dp, bottom = 10.dp),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            Text(
                                text = "−V",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EasyInk,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(EasyHairline),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.CHANNEL_DOWN) }
                                .padding(end = 12.dp, bottom = 10.dp),
                            contentAlignment = Alignment.BottomEnd,
                        ) {
                            Text(
                                text = "P−",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EasyInk,
                            )
                        }
                    }
                }

                // Zentraler runder Steuerkreuz-Ring + OK
                Box(
                    modifier = Modifier
                        .size(144.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(EasyDpadRingTop, EasyDpadRingBottom)))
                        .border(1.2.dp, EasyHairline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    // Oben
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .size(width = 66.dp, height = 42.dp)
                            .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.UP) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("▲", fontSize = 10.sp, color = Color(0xFFEBEEF2))
                    }
                    // Unten
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .size(width = 66.dp, height = 42.dp)
                            .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.DOWN) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("▼", fontSize = 10.sp, color = Color(0xFFEBEEF2))
                    }
                    // Links
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(width = 42.dp, height = 66.dp)
                            .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.LEFT) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("◄", fontSize = 10.sp, color = Color(0xFFEBEEF2))
                    }
                    // Rechts
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(width = 42.dp, height = 66.dp)
                            .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.RIGHT) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("►", fontSize = 10.sp, color = Color(0xFFEBEEF2))
                    }

                    // Zentraler OK-Button
                    EasyRoundButton(
                        size = 58.dp,
                        enabled = enabled,
                        onClick = { onTriggerKey(LoeweRCKeys.OK) },
                        onLongClick = { onTriggerLongKey(LoeweRCKeys.OK) },
                    ) { ink ->
                        Text(
                            text = "OK",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = ink,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 6. Vier Farbbalken direkt über den 4 runden Transporttasten
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EasyColorTransportItem(
                    barColor = Color(0xFFC82333),
                    symbol = "◄◄",
                    enabled = enabled,
                    onColorClick = { onTriggerKey(LoeweRCKeys.RED) },
                    onTransportClick = { onTriggerHdrKey(LoeweHdrKeys.REWIND) },
                )
                EasyColorTransportItem(
                    barColor = Color(0xFF3E9C5B),
                    symbol = "▶",
                    enabled = enabled,
                    onColorClick = { onTriggerKey(LoeweRCKeys.GREEN) },
                    onTransportClick = { onTriggerHdrKey(LoeweHdrKeys.PLAY) },
                )
                EasyColorTransportItem(
                    barColor = Color(0xFFE5C428),
                    symbol = "■",
                    enabled = enabled,
                    onColorClick = { onTriggerKey(LoeweRCKeys.YELLOW) },
                    onTransportClick = { onTriggerHdrKey(LoeweHdrKeys.STOP) },
                )
                EasyColorTransportItem(
                    barColor = Color(0xFF3F69A8),
                    symbol = "►►",
                    enabled = enabled,
                    onColorClick = { onTriggerKey(LoeweRCKeys.BLUE) },
                    onTransportClick = { onTriggerHdrKey(LoeweHdrKeys.FAST_FORWARD) },
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 7. AUX / REC (links) & große rote Pause-Taste (rechts)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "AUX",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EasySubInk,
                        letterSpacing = 0.5.sp,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    EasyRoundButton(
                        size = 42.dp,
                        enabled = enabled,
                        borderColor = if (uiState.isDrPlusRecordingActive) LoeweRed else EasyKeyBorder,
                        onClick = onInstantRecord,
                        onLongClick = onOpenSourcePicker,
                    ) { _ ->
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFC82333)),
                        )
                    }
                }

                // Rote runde Pause-Taste
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .alpha(if (enabled) 1f else 0.45f)
                        .shadow(3.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(EasyPauseRedTop, EasyPauseRedBottom)))
                        .border(1.dp, Color(0xFF7A1420), CircleShape)
                        .clickable(enabled = enabled) { onTriggerHdrKey(LoeweHdrKeys.PAUSE) },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(width = 3.dp, height = 11.dp).background(Color.White))
                        Box(Modifier.size(width = 3.dp, height = 11.dp).background(Color.White))
                    }
                }
            }

            Spacer(modifier = Modifier.height(48.dp))

            // 8. Klassisches dunkles Marken-Logo unten zentriert (über RemoteBrandingConfig umschaltbar)
            RemoteSkinBrandWordmark(
                skin = AssistSkinMode.ASSIST_EASY,
                color = Color(0xFF22252A),
                fontSizeSp = 18f,
                fontWeight = FontWeight.Black,
                letterSpacingSp = 1.6f,
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun EasyModeColumn(
    ledColor: Color,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(ledColor),
        )
        Spacer(modifier = Modifier.height(7.dp))
        EasyRoundButton(
            size = 44.dp,
            enabled = enabled,
            onClick = onClick,
        ) { ink ->
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
                letterSpacing = 0.2.sp,
            )
        }
    }
}

@Composable
private fun EasyColorTransportItem(
    barColor: Color,
    symbol: String,
    enabled: Boolean,
    onColorClick: () -> Unit,
    onTransportClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 22.dp, height = 9.dp)
                .alpha(if (enabled) 1f else 0.45f)
                .clip(RoundedCornerShape(3.dp))
                .background(barColor)
                .clickable(enabled = enabled, onClick = onColorClick),
        )
        EasyRoundButton(
            size = 42.dp,
            enabled = enabled,
            onClick = onTransportClick,
        ) { ink ->
            Text(
                text = symbol,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EasyRoundButton(
    size: Dp,
    enabled: Boolean,
    borderColor: Color = EasyKeyBorder,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable (Color) -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.45f)
            .shadow(2.dp, CircleShape)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(EasyKeyTop, EasyKeyBottom)))
            .border(1.dp, borderColor, CircleShape)
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content(EasyInk)
    }
}

// =============================================================================
// 1:1 PORTIERUNG 2 — LOEWE REMOTE (SL7 / bild i · Gebürstetes Alu + Streaming-Tasten)
// =============================================================================

private val Sl7HeadTop = Color(0xFF31343A)
private val Sl7HeadBottom = Color(0xFF1F2227)
private val Sl7BodyLeft = Color(0xFFDFE2E6)
private val Sl7BodyMid = Color(0xFFD0D4DA)
private val Sl7BodyRight = Color(0xFFBFC4CC)
private val Sl7Seam = Color(0xFF565B64)
private val Sl7KeyTop = Color(0xFFDBDFE5)
private val Sl7KeyBottom = Color(0xFFC1C6CE)
private val Sl7KeyBorder = Color(0xFF8C929B)
private val Sl7Ink = Color(0xFF252930)
private val Sl7SoftInk = Color(0xFF4F555F)

/**
 * 1:1 Nachbildung der modernen silbernen **Loewe Remote (SL7 / bild i)**:
 * - Schlanker, gebürsteter Aluminium-Korpus mit mattschwarzem Kopfbereich
 * - Kopf: Mute (links), silberner Standby-Button (rechts) sowie Quelle · Mikrofon/Suche · DR+/Guide
 * - 3×4 runde Aluminium-Zifferntasten (1–9, Text, 0, EPG) + 2×3 runde Steuer- & Navigationstasten
 * - Freistehendes Steuerkreuz-Feld mit 4 Eck-Wippen (+ / − Lautstärke, ∧ / ∨ Kanal),
 *   vertieftem Aluminium-Ring & zentralem OK-Kreis
 * - 4-Farben-Leiste mit präzisen Farbpunkten (Rot · Grün · Gelb · Blau)
 * - 3×2 flache Streaming-Direkttasten im Original-Raster:
 *   NETFLIX · prime video | Rakuten TV · deezer | YouTube · Media
 * - Lange gebürstete Alu-Fläche unten mit dezenter „LOEWE.“-Gravur.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LoeweRemoteSl7Shell(
    uiState: LoeweRemoteUiState,
    enabled: Boolean,
    onTriggerKey: (Int) -> Unit,
    onTriggerLongKey: (Int) -> Unit,
    onTriggerHdrKey: (Int) -> Unit,
    onOpenSourcePicker: () -> Unit,
    onLaunchStreamingApp: (LoeweTvApp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = uiState.currentStatus
    val isMuted = (status?.isMuted ?: uiState.volumes?.isMuted) == true
    val shellShape = RoundedCornerShape(18.dp)

    fun resolveOrBuildApp(
        id: String,
        name: String,
        shortBadge: String,
        accentArgb: Long,
        dialName: String?,
        fallbackUri: String,
    ): LoeweTvApp = uiState.tvApps.firstOrNull {
        it.id.equals(id, ignoreCase = true) || it.name.contains(name, ignoreCase = true)
    } ?: LoeweTvApp(
        id = id,
        name = name,
        shortBadge = shortBadge,
        accentHex = accentArgb,
        dialAppName = dialName,
        defaultContentUri = fallbackUri,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 264.dp)
            .shadow(16.dp, shellShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shellShape)
            .background(Brush.horizontalGradient(listOf(Sl7BodyLeft, Sl7BodyMid, Sl7BodyRight)))
            .border(1.dp, Color(0xFF8C9199), shellShape),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 1. SCHWARZER KOPFBEREICH
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Sl7HeadTop, Sl7HeadBottom)))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Reihe 1: Mute (dunkel, links) & Standby/Power (silber-matt, rechts)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .alpha(if (enabled) 1f else 0.45f)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF3A3E46), Color(0xFF23262C))))
                        .border(1.dp, if (isMuted) LoeweAmber else Color(0xFF565B64), CircleShape)
                        .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.MUTE) },
                    contentAlignment = Alignment.Center,
                ) {
                    LoeweMuteIcon(color = if (isMuted) LoeweAmber else Color(0xFFE6E9EE))
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .alpha(if (enabled) 1f else 0.45f)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFFA8ADB5), Color(0xFF878C95))))
                        .border(1.dp, Color(0xFFBFC4CC), CircleShape)
                        .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.POWER) },
                    contentAlignment = Alignment.Center,
                ) {
                    SkinPowerVectorIcon(color = Color(0xFF1F2227))
                }
            }

            // Reihe 2: Quelle · Mikrofon/Info · DR+/Archiv
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Sl7DarkHeadIconKey(
                    enabled = enabled,
                    onClick = onOpenSourcePicker,
                    onLongClick = { onTriggerKey(LoeweRCKeys.TV_MODE) },
                ) { ink ->
                    SkinSourceScreenVectorIcon(color = ink)
                }

                Sl7DarkHeadIconKey(
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.INFO) },
                    onLongClick = { onTriggerKey(LoeweRCKeys.HOME) },
                ) { ink ->
                    SkinMicVectorIcon(color = ink)
                }

                Sl7DarkHeadIconKey(
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.DR_PLUS) },
                    onLongClick = { onTriggerKey(LoeweRCKeys.EPG) },
                ) { ink ->
                    SkinGuideListVectorIcon(color = ink)
                }
            }
        }

        // 2. ZIFFERNBLOCK (3×4) + 2×3 STEUER- & MENÜTASTEN
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val digitRows = listOf(
                listOf("1" to LoeweRCKeys.DIGIT_1, "2" to LoeweRCKeys.DIGIT_2, "3" to LoeweRCKeys.DIGIT_3),
                listOf("4" to LoeweRCKeys.DIGIT_4, "5" to LoeweRCKeys.DIGIT_5, "6" to LoeweRCKeys.DIGIT_6),
                listOf("7" to LoeweRCKeys.DIGIT_7, "8" to LoeweRCKeys.DIGIT_8, "9" to LoeweRCKeys.DIGIT_9),
            )
            digitRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    row.forEach { (label, keyCode) ->
                        Sl7AluRoundKey(
                            enabled = enabled,
                            onClick = { onTriggerKey(keyCode) },
                        ) { ink ->
                            Text(
                                text = label,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = ink,
                            )
                        }
                    }
                }
            }

            // Reihe 4: TEXT/SUB · 0 · EPG
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Sl7AluRoundKey(
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.TEXT) },
                ) { ink ->
                    SkinEpgTextVectorIcon(color = ink)
                }
                Sl7AluRoundKey(
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.DIGIT_0) },
                    onLongClick = { onTriggerLongKey(LoeweRCKeys.DIGIT_0) },
                ) { ink ->
                    Text(
                        text = "0",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = ink,
                    )
                }
                Sl7AluRoundKey(
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.EPG) },
                ) { ink ->
                    Text(
                        text = "EPG",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Reihe 5: Untertitel/Ton · Play/Pause · Menü
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Sl7AluRoundKey(
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.SOUND) },
                    onLongClick = { onTriggerKey(LoeweRCKeys.INFO) },
                ) { ink ->
                    Text(
                        text = "i",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                    )
                }
                Sl7AluRoundKey(
                    enabled = enabled,
                    onClick = { onTriggerHdrKey(LoeweHdrKeys.PLAY) },
                    onLongClick = { onTriggerHdrKey(LoeweHdrKeys.PAUSE) },
                ) { ink ->
                    Text(
                        text = "▶❚❚",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                    )
                }
                Sl7AluRoundKey(
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.MENU) },
                    onLongClick = { onTriggerLongKey(LoeweRCKeys.MENU) },
                ) { ink ->
                    SkinMenuBarsVectorIcon(color = ink)
                }
            }

            // Reihe 6: Zurück · Exit · Home
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Sl7AluRoundKey(
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.BACK) },
                ) { ink ->
                    Text(
                        text = "↩",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                    )
                }
                Sl7AluRoundKey(
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.EXIT) },
                ) { ink ->
                    Text(
                        text = "‹",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                    )
                }
                Sl7AluRoundKey(
                    enabled = enabled,
                    onClick = { onTriggerKey(LoeweRCKeys.HOME) },
                ) { ink ->
                    SkinHomeVectorIcon(color = ink)
                }
            }
        }

        // 3. STEUERKREUZ-SEKTOR MIT 4 ECKWIPPEN (+ / − / ∧ / ∨) UND VERTIEFTEM D-PAD-RING
        HorizontalDivider(color = Sl7Seam, thickness = 1.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            // 4 Eckzonen (V+/V- links, P+/P- rechts)
            Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.VOLUME_UP) }
                            .padding(start = 8.dp, top = 4.dp),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        Text("+", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Sl7SoftInk)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.CHANNEL_UP) }
                            .padding(end = 8.dp, top = 4.dp),
                        contentAlignment = Alignment.TopEnd,
                    ) {
                        Text("∧", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Sl7SoftInk)
                    }
                }
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.VOLUME_DOWN) }
                            .padding(start = 8.dp, bottom = 4.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        Text("−", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Sl7SoftInk)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.CHANNEL_DOWN) }
                            .padding(end = 8.dp, bottom = 4.dp),
                        contentAlignment = Alignment.BottomEnd,
                    ) {
                        Text("∨", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Sl7SoftInk)
                    }
                }
            }

            // Vertiefter runder Steuerkreuz-Ring mit schwarzer Rille außen
            Box(
                modifier = Modifier
                    .size(134.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2D3138))
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFFDDE1E6), Color(0xFFBFC4CC))))
                    .border(1.dp, Color(0xFF9399A2), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(width = 62.dp, height = 38.dp)
                        .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.UP) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("▲", fontSize = 9.sp, color = Sl7SoftInk)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .size(width = 62.dp, height = 38.dp)
                        .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.DOWN) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("▼", fontSize = 9.sp, color = Sl7SoftInk)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(width = 38.dp, height = 62.dp)
                        .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.LEFT) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("◄", fontSize = 9.sp, color = Sl7SoftInk)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(width = 38.dp, height = 62.dp)
                        .clickable(enabled = enabled) { onTriggerKey(LoeweRCKeys.RIGHT) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("►", fontSize = 9.sp, color = Sl7SoftInk)
                }

                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFFE6E9EE), Color(0xFFCBD0D8))))
                        .border(1.dp, Color(0xFF969CA6), CircleShape)
                        .combinedClickable(
                            enabled = enabled,
                            onClick = { onTriggerKey(LoeweRCKeys.OK) },
                            onLongClick = { onTriggerLongKey(LoeweRCKeys.OK) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "OK",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Sl7Ink,
                    )
                }
            }
        }

        // 4. VIER-FARBEN-LEISTE IM 4-SPALTEN-RASTER
        HorizontalDivider(color = Sl7Seam, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val colorDots = listOf(
                Color(0xFFD92B2B) to LoeweRCKeys.RED,
                Color(0xFF289A55) to LoeweRCKeys.GREEN,
                Color(0xFFE0B81C) to LoeweRCKeys.YELLOW,
                Color(0xFF2B6CC4) to LoeweRCKeys.BLUE,
            )
            colorDots.forEachIndexed { idx, (dotColor, keyCode) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .alpha(if (enabled) 1f else 0.45f)
                        .clickable(enabled = enabled) { onTriggerKey(keyCode) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
                if (idx < colorDots.lastIndex) {
                    Box(
                        modifier = Modifier
                            .width(0.8.dp)
                            .fillMaxHeight()
                            .background(Sl7Seam.copy(alpha = 0.65f)),
                    )
                }
            }
        }

        // 5. STREAMING-DIREKTTASTEN (3×2 RASTER EXAKT WIE AUF DER SL7-FERNBEDIENUNG)
        HorizontalDivider(color = Sl7Seam, thickness = 1.dp)

        // Reihe A: NETFLIX | prime video
        Row(modifier = Modifier.fillMaxWidth().height(40.dp)) {
            Sl7StreamingCell(
                enabled = enabled,
                onClick = {
                    onLaunchStreamingApp(
                        resolveOrBuildApp(
                            id = "netflix",
                            name = "Netflix",
                            shortBadge = "NF",
                            accentArgb = 0xFFE50914L,
                            dialName = "Netflix",
                            fallbackUri = "https://www.netflix.com/",
                        ),
                    )
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "NETFLIX",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFD61F26),
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                )
            }
            Box(Modifier.width(0.8.dp).fillMaxHeight().background(Sl7Seam.copy(alpha = 0.65f)))
            Sl7StreamingCell(
                enabled = enabled,
                onClick = {
                    onLaunchStreamingApp(
                        resolveOrBuildApp(
                            id = "prime_video",
                            name = "Prime Video",
                            shortBadge = "PRIME",
                            accentArgb = 0xFF00A8E1L,
                            dialName = "PrimeVideo",
                            fallbackUri = "https://www.primevideo.com/",
                        ),
                    )
                },
                modifier = Modifier.weight(1f),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "prime video",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF007EB9),
                        maxLines = 1,
                    )
                    Canvas(modifier = Modifier.size(width = 34.dp, height = 5.dp)) {
                        val arc = Path().apply {
                            moveTo(2f, 1f)
                            quadraticTo(size.width * 0.5f, size.height + 2f, size.width - 2f, 1f)
                        }
                        drawPath(arc, Color(0xFF007EB9), style = Stroke(width = 1.6f, cap = StrokeCap.Round))
                    }
                }
            }
        }

        HorizontalDivider(color = Sl7Seam.copy(alpha = 0.7f), thickness = 0.8.dp)

        // Reihe B: Rakuten TV | deezer
        Row(modifier = Modifier.fillMaxWidth().height(40.dp)) {
            Sl7StreamingCell(
                enabled = enabled,
                onClick = {
                    onLaunchStreamingApp(
                        resolveOrBuildApp(
                            id = "rakuten_tv",
                            name = "Rakuten TV",
                            shortBadge = "RTV",
                            accentArgb = 0xFFBF0000L,
                            dialName = "RakutenTV",
                            fallbackUri = "https://www.rakuten.tv/",
                        ),
                    )
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "Rakuten TV",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFB5121B),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(Modifier.width(0.8.dp).fillMaxHeight().background(Sl7Seam.copy(alpha = 0.65f)))
            Sl7StreamingCell(
                enabled = enabled,
                onClick = {
                    onLaunchStreamingApp(
                        resolveOrBuildApp(
                            id = "deezer",
                            name = "Deezer",
                            shortBadge = "DZ",
                            accentArgb = 0xFFA238FFL,
                            dialName = "Deezer",
                            fallbackUri = "https://www.deezer.com/",
                        ),
                    )
                },
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Kleine Deezer-Equalizer-Balken
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                    ) {
                        Box(Modifier.size(width = 2.dp, height = 4.dp).background(Sl7Ink))
                        Box(Modifier.size(width = 2.dp, height = 7.dp).background(Sl7Ink))
                        Box(Modifier.size(width = 2.dp, height = 10.dp).background(Sl7Ink))
                    }
                    Text(
                        text = "deezer",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Sl7Ink,
                        maxLines = 1,
                    )
                }
            }
        }

        HorizontalDivider(color = Sl7Seam.copy(alpha = 0.7f), thickness = 0.8.dp)

        // Reihe C: YouTube | Media (DR+ / Home)
        Row(modifier = Modifier.fillMaxWidth().height(40.dp)) {
            Sl7StreamingCell(
                enabled = enabled,
                onClick = {
                    onLaunchStreamingApp(
                        resolveOrBuildApp(
                            id = LoeweTvApp.ID_YOUTUBE,
                            name = "YouTube",
                            shortBadge = "YT",
                            accentArgb = 0xFFFF0000L,
                            dialName = "YouTube",
                            fallbackUri = "https://www.youtube.com/tv",
                        ),
                    )
                },
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 18.dp, height = 13.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFFD92020)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("▶", fontSize = 7.sp, color = Color.White)
                    }
                    Text(
                        text = "YouTube",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Sl7Ink,
                        maxLines = 1,
                    )
                }
            }
            Box(Modifier.width(0.8.dp).fillMaxHeight().background(Sl7Seam.copy(alpha = 0.65f)))
            Sl7StreamingCell(
                enabled = enabled,
                onClick = { onTriggerKey(LoeweRCKeys.DR_PLUS) },
                onLongClick = { onTriggerKey(LoeweRCKeys.HOME) },
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "Media",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Sl7SoftInk,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }

        HorizontalDivider(color = Sl7Seam, thickness = 1.dp)

        // 6. UNTERE GEBÜRSTETE ALU-FLÄCHE MIT DEZENTEM MARKEN-LOGO (über RemoteBrandingConfig umschaltbar)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            RemoteSkinBrandWordmark(
                skin = AssistSkinMode.LOEWE_REMOTE_SL7,
                color = Color(0xFF454A52),
                fontSizeSp = 14f,
                fontWeight = FontWeight.Bold,
                letterSpacingSp = 1.6f,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Sl7DarkHeadIconKey(
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable (Color) -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF363A41), Color(0xFF21242A))))
            .border(0.8.dp, Color(0xFF525861), CircleShape)
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content(Color(0xFFE6E9EE))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Sl7AluRoundKey(
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable (Color) -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .shadow(2.dp, CircleShape)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Sl7KeyTop, Sl7KeyBottom)))
            .border(0.9.dp, Sl7KeyBorder, CircleShape)
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content(Sl7Ink)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Sl7StreamingCell(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .alpha(if (enabled) 1f else 0.45f)
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

// =============================================================================
// GEMEINSAME VEKTOR-SYMBOLE FÜR BEIDE 1:1 SKINS
// =============================================================================

@Composable
private fun SkinPowerVectorIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val stroke = Stroke(width = size.minDimension * 0.13f, cap = StrokeCap.Round)
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(size.width * 0.14f, size.height * 0.18f),
            size = Size(size.width * 0.72f, size.height * 0.72f),
            style = stroke,
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.5f, size.height * 0.08f),
            end = Offset(size.width * 0.5f, size.height * 0.48f),
            strokeWidth = size.minDimension * 0.13f,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun SkinEpgTextVectorIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.10f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.12f, h * 0.18f),
            size = Size(w * 0.76f, h * 0.64f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = sw),
        )
        drawLine(color, Offset(w * 0.26f, h * 0.40f), Offset(w * 0.74f, h * 0.40f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.26f, h * 0.58f), Offset(w * 0.62f, h * 0.58f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun SkinSourceScreenVectorIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.11f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.22f, h * 0.20f),
            size = Size(w * 0.68f, h * 0.60f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = sw),
        )
        drawLine(color, Offset(w * 0.08f, h * 0.50f), Offset(w * 0.54f, h * 0.50f), strokeWidth = sw, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.40f, h * 0.36f)
            lineTo(w * 0.56f, h * 0.50f)
            lineTo(w * 0.40f, h * 0.64f)
        }
        drawPath(arrow, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun SkinMicVectorIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.11f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.36f, h * 0.12f),
            size = Size(w * 0.28f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = sw),
        )
        drawArc(
            color = color,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.22f, h * 0.34f),
            size = Size(w * 0.56f, h * 0.38f),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        drawLine(color, Offset(w * 0.50f, h * 0.72f), Offset(w * 0.50f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.34f, h * 0.88f), Offset(w * 0.66f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun SkinGuideListVectorIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.10f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.18f, h * 0.14f),
            size = Size(w * 0.64f, h * 0.72f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = sw),
        )
        drawLine(color, Offset(w * 0.32f, h * 0.36f), Offset(w * 0.68f, h * 0.36f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.52f), Offset(w * 0.68f, h * 0.52f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.68f), Offset(w * 0.56f, h * 0.68f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun SkinMenuBarsVectorIcon(color: Color) {
    Canvas(modifier = Modifier.size(15.dp)) {
        val w = size.width
        val h = size.height
        val sw = h * 0.13f
        listOf(0.24f, 0.50f, 0.76f).forEach { y ->
            drawLine(color, Offset(w * 0.14f, h * y), Offset(w * 0.86f, h * y), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun SkinHomeVectorIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.11f
        val roof = Path().apply {
            moveTo(w * 0.14f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.86f, h * 0.50f)
        }
        drawPath(roof, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val walls = Path().apply {
            moveTo(w * 0.24f, h * 0.46f)
            lineTo(w * 0.24f, h * 0.84f)
            lineTo(w * 0.76f, h * 0.84f)
            lineTo(w * 0.76f, h * 0.46f)
        }
        drawPath(walls, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
