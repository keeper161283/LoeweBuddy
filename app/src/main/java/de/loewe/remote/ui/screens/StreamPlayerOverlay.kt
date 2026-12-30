package de.loewe.remote.ui.screens

import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import de.loewe.remote.ui.i18n.LocalLoeweStrings
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import de.loewe.remote.data.soap.ActiveStream
import de.loewe.remote.ui.components.LoeweStreamGuard
import de.loewe.remote.ui.components.LoeweBuddySpinner
import de.loewe.remote.ui.components.Sl420Badge
import de.loewe.remote.ui.components.Sl420PrimaryButton
import de.loewe.remote.ui.components.Sl420SecondaryButton
import de.loewe.remote.ui.components.Sl420Slider
import de.loewe.remote.ui.theme.LoeweRibbonWhite
import de.loewe.remote.ui.theme.LoeweAnthracite
import de.loewe.remote.ui.theme.LoeweElevated
import de.loewe.remote.ui.theme.LoeweFocusWhite
import de.loewe.remote.ui.theme.LoeweGraphite
import de.loewe.remote.ui.theme.LoeweHairline
import de.loewe.remote.ui.theme.LoeweIceBlue
import de.loewe.remote.ui.theme.LoeweIceBlueContainer
import de.loewe.remote.ui.theme.LoeweObsidian
import de.loewe.remote.ui.theme.LoewePlatinum
import de.loewe.remote.ui.theme.LoeweRed
import de.loewe.remote.ui.theme.LoeweRedContainer
import de.loewe.remote.ui.theme.LoeweSilver
import kotlinx.coroutines.delay

/**
 * Architektur-Cinema-Player im Loewe SL420-Design auf Basis von Jetpack Media3 ExoPlayer.
 *
 * Technische Besonderheiten für Loewe SL3xx/SL4xx MPEG-TS / DLNA-Streams:
 * - Sendet DLNA-Streaming-Header (`transferMode.dlna.org: Streaming`) & erlaubt Redirects.
 * - Aktiviert `FLAG_ALLOW_NON_IDR_KEYFRAMES` + `FLAG_DETECT_ACCESS_UNITS` für DVB-S2/DR+ TS-Streams.
 * - Erzwingt bei endungslosen URLs (`/lt0/0/$0$...`) automatisch `MimeTypes.VIDEO_MP2T` als Retry
 *   und wechselt bei Fehler nahtlos auf alternative Kandidaten-URLs (z. B. UPnP ContentDirectory).
 */
@OptIn(UnstableApi::class)
@Composable
fun StreamPlayerOverlay(
    stream: ActiveStream,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val candidates = remember(stream) { stream.allCandidateUrls }
    var activeCandidateIndex by remember(stream) { mutableIntStateOf(0) }
    var forceMpegTsMime by remember(stream) { mutableStateOf(true) }
    var retryCounter by remember(stream) { mutableIntStateOf(0) }

    var isBuffering by remember(stream) { mutableStateOf(true) }
    var isPlaying by remember(stream) { mutableStateOf(true) }
    var isMuted by remember(stream) { mutableStateOf(false) }
    var zoomMode by remember(stream) { mutableStateOf(false) }
    var controlsVisible by remember(stream) { mutableStateOf(true) }
    var lastInteractionMs by remember(stream) { mutableLongStateOf(System.currentTimeMillis()) }

    var currentPositionMs by remember(stream) { mutableLongStateOf(0L) }
    var durationMs by remember(stream) { mutableLongStateOf(0L) }
    var isScrubbing by remember(stream) { mutableStateOf(false) }
    var scrubPositionMs by remember(stream) { mutableLongStateOf(0L) }

    var playbackError by remember(stream) { mutableStateOf<String?>(null) }
    var failoverNotice by remember(stream) { mutableStateOf<String?>(null) }

    val activeUrl = candidates.getOrNull(activeCandidateIndex) ?: stream.streamUrl

    val exoPlayer = remember(stream) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("LoeweRemote/1.0 (Android; DLNA)")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(15_000)
            .setDefaultRequestProperties(
                mapOf(
                    "transferMode.dlna.org" to "Streaming",
                    "getcontentFeatures.dlna.org" to "1",
                ),
            )
        val extractorsFactory = DefaultExtractorsFactory()
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS,
            )
            .setConstantBitrateSeekingEnabled(true)

        val mediaSourceFactory = DefaultMediaSourceFactory(httpFactory, extractorsFactory)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
    }

    // Aktiven Stream laden / neu starten
    LaunchedEffect(activeUrl, forceMpegTsMime, retryCounter) {
        playbackError = null
        isBuffering = true
        val builder = MediaItem.Builder().setUri(activeUrl)
        val looksExtensionless = !activeUrl.substringAfterLast('/').contains('.')
        if (forceMpegTsMime && looksExtensionless) {
            builder.setMimeType(MimeTypes.VIDEO_MP2T)
        }
        Log.d("LoewePlayer", "Preparing candidate #${activeCandidateIndex + 1}/${candidates.size} (tsHint=$forceMpegTsMime): $activeUrl")
        exoPlayer.setMediaItem(builder.build())
        exoPlayer.playWhenReady = true
        exoPlayer.prepare()
    }

    // Positionspolling für die SL420-Zeitleiste
    LaunchedEffect(exoPlayer) {
        while (true) {
            if (!isScrubbing) {
                currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val rawDur = exoPlayer.duration
                durationMs = if (rawDur > 0L) rawDur else 0L
            }
            isPlaying = exoPlayer.isPlaying
            delay(400L)
        }
    }

    // Bedienelemente nach 4 s Inaktivität während laufender Wiedergabe dezent ausblenden
    LaunchedEffect(controlsVisible, isPlaying, isScrubbing, lastInteractionMs, playbackError) {
        if (controlsVisible && isPlaying && !isScrubbing && playbackError == null) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    DisposableEffect(exoPlayer) {
        LoeweStreamGuard.isPlaybackActive = true
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    playbackError = null
                    failoverNotice = null
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("LoewePlayer", "Playback error on $activeUrl (tsHint=$forceMpegTsMime): ${error.errorCodeName} - ${error.message}", error)
                val isNetworkTimeout =
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                // 1. Falls TS-MIME-Hint aktiv war (und kein reines Netzwerk-Timeout): einmal ohne erzwungenes MIME-Sniffing testen
                if (forceMpegTsMime && !isNetworkTimeout) {
                    failoverNotice = "Prüfe Stream-Container…"
                    forceMpegTsMime = false
                    return
                }
                // 2. Falls alternative Stream-URL vorhanden (z. B. UPnP ContentDirectory): nahtlos wechseln
                if (activeCandidateIndex + 1 < candidates.size) {
                    failoverNotice = "Wechsle auf alternative TV-Stream-Quelle (${activeCandidateIndex + 2}/${candidates.size})…"
                    activeCandidateIndex += 1
                    forceMpegTsMime = true
                    return
                }
                isBuffering = false
                failoverNotice = null
                controlsVisible = true
                playbackError = buildFriendlyPlaybackError(error)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            LoeweStreamGuard.isPlaybackActive = false
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    fun pokeControls() {
        lastInteractionMs = System.currentTimeMillis()
        controlsVisible = true
    }

    fun togglePlayPause() {
        pokeControls()
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
    }

    fun seekRelative(deltaMs: Long) {
        pokeControls()
        val target = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
        val clamped = if (durationMs > 0L) target.coerceAtMost(durationMs) else target
        exoPlayer.seekTo(clamped)
        currentPositionMs = clamped
    }

    fun toggleMute() {
        pokeControls()
        isMuted = !isMuted
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    fun switchSource() {
        if (candidates.size <= 1) return
        pokeControls()
        activeCandidateIndex = (activeCandidateIndex + 1) % candidates.size
        forceMpegTsMime = true
        failoverNotice = "Quelle ${activeCandidateIndex + 1}/${candidates.size} wird geladen…"
    }

    fun openInExternalPlayer() {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(activeUrl), "video/*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "Stream öffnen mit")) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    if (controlsVisible && playbackError == null) {
                        controlsVisible = false
                    } else {
                        pokeControls()
                    }
                },
        ) {
            // Vollbild-Videofläche (eigene SL420-Steuerung statt Standard-Android-Leiste)
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        keepScreenOn = true
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                update = { view ->
                    view.player = exoPlayer
                    view.resizeMode = if (zoomMode) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Lade- / Failover-Indikator
            if (isBuffering && playbackError == null) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LoeweBuddySpinner(size = 54.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = failoverNotice ?: if (stream.isLive) "Live-Stream wird aufgebaut…" else "DR+ Aufnahme wird gepuffert…",
                        style = MaterialTheme.typography.labelMedium,
                        color = LoewePlatinum,
                    )
                }
            }

            // SL420 Cinema-HUD (Kopfzeile, Mittel-Transport, Fußzeile mit Scrubber)
            AnimatedVisibility(
                visible = controlsVisible || playbackError != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Obere Gradient-Kopfzeile
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(LoeweObsidian.copy(alpha = 0.94f), Color.Transparent),
                                ),
                            )
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (stream.isLive) {
                                    Sl420Badge("● LIVE TV", LoeweRed)
                                } else {
                                    Sl420Badge("DR+ ARCHIV", LoeweIceBlue)
                                }
                                Text(
                                    text = stream.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                    color = LoewePlatinum,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (stream.subtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stream.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LoeweSilver,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        // Minimalistischer SL420 Schließen-Button
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .border(1.dp, LoeweHairline, RoundedCornerShape(4.dp))
                                .background(LoeweAnthracite.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "✕",
                                style = MaterialTheme.typography.titleMedium,
                                color = LoewePlatinum,
                            )
                        }
                    }

                    // Zentrale SL420-Transport-Tasten (ausgeblendet bei Fehler oder erstem Buffering)
                    if (playbackError == null && !isBuffering) {
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                        ) {
                            if (!stream.isLive) {
                                PlayerCircleButton(
                                    label = "−10s",
                                    sizeDp = 50,
                                    onClick = { seekRelative(-10_000L) },
                                )
                            }
                            PlayerCircleButton(
                                label = if (isPlaying) "❚❚" else "▶",
                                sizeDp = 66,
                                highlighted = true,
                                onClick = ::togglePlayPause,
                            )
                            if (!stream.isLive) {
                                PlayerCircleButton(
                                    label = "+30s",
                                    sizeDp = 50,
                                    onClick = { seekRelative(30_000L) },
                                )
                            }
                        }
                    }

                    // Untere Gradient-Steuerleiste mit Zeitleiste & Werkzeugen
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, LoeweObsidian.copy(alpha = 0.96f)),
                                ),
                            )
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        if (!stream.isLive && durationMs > 0L) {
                            val shownPos = if (isScrubbing) scrubPositionMs else currentPositionMs
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = formatPlayerTime(shownPos),
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                    color = LoewePlatinum,
                                )
                                Text(
                                    text = formatPlayerTime(durationMs),
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                    color = LoeweSilver,
                                )
                            }
                            Sl420Slider(
                                value = shownPos.toFloat().coerceIn(0f, durationMs.toFloat()),
                                valueRange = 0f..durationMs.toFloat(),
                                onValueChange = {
                                    isScrubbing = true
                                    scrubPositionMs = it.toLong()
                                    pokeControls()
                                },
                                onValueChangeFinished = {
                                    exoPlayer.seekTo(scrubPositionMs)
                                    currentPositionMs = scrubPositionMs
                                    isScrubbing = false
                                },
                                activeColor = LoeweIceBlue,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else if (stream.isLive) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(2.dp)
                                        .background(LoeweRed),
                                )
                                Text(
                                    text = "LIVE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LoeweRed,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlayerControlPill(
                                label = if (isMuted) "TON AUS" else "TON AN",
                                active = isMuted,
                                onClick = ::toggleMute,
                                modifier = Modifier.weight(1f),
                            )
                            PlayerControlPill(
                                label = if (zoomMode) "FORMAT: ZOOM" else "FORMAT: FIT",
                                active = zoomMode,
                                onClick = {
                                    pokeControls()
                                    zoomMode = !zoomMode
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (candidates.size > 1) {
                                PlayerControlPill(
                                    label = "QUELLE ${activeCandidateIndex + 1}/${candidates.size}",
                                    active = false,
                                    onClick = ::switchSource,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            PlayerControlPill(
                                label = "EXTERN (VLC)",
                                active = false,
                                onClick = ::openInExternalPlayer,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Fehlerkarte im SL420-Design (erst nachdem alle Stream-Quellen probiert wurden)
            if (playbackError != null) {
                Surface(
                    color = LoeweAnthracite.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(1.dp, LoeweRed),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val playerStrings = LocalLoeweStrings.current
                        Text(
                            text = playerStrings.ui.streamErrorTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = LoeweRed,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = playbackError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LoewePlatinum,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = playerStrings.ui.streamErrorHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = LoeweSilver,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Sl420SecondaryButton(
                                text = playerStrings.ui.streamRetry,
                                onClick = {
                                    activeCandidateIndex = 0
                                    forceMpegTsMime = true
                                    retryCounter += 1
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Sl420PrimaryButton(
                                text = playerStrings.ui.streamOpenVlc,
                                onClick = ::openInExternalPlayer,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerCircleButton(
    label: String,
    sizeDp: Int,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .border(
                width = if (highlighted) 1.5.dp else 1.dp,
                color = if (highlighted) LoeweFocusWhite else LoeweHairline,
                shape = CircleShape,
            )
            .background(
                if (highlighted) LoeweObsidian.copy(alpha = 0.82f) else LoeweAnthracite.copy(alpha = 0.78f),
                CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = if (highlighted) {
                MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Light)
            } else {
                MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium)
            },
            color = LoewePlatinum,
        )
    }
}

@Composable
private fun PlayerControlPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sharp = RoundedCornerShape(0.dp)
    val bandColor = if (active) LoeweIceBlue else LoeweRibbonWhite.copy(alpha = 0.8f)
    Column(
        modifier = modifier
            .background(LoeweGraphite.copy(alpha = 0.92f), sharp)
            .border(1.dp, LoeweHairline, sharp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = LoewePlatinum,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (active) 3.dp else 2.dp)
                .background(bandColor),
        )
    }
}

private fun formatPlayerTime(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val h = totalSec / 3_600L
    val m = (totalSec % 3_600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        "%d:%02d:%02d".format(h, m, s)
    } else {
        "%02d:%02d".format(m, s)
    }
}

private fun buildFriendlyPlaybackError(error: PlaybackException): String {
    if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) {
        return "Zeitüberschreitung beim Loewe Streaming-Server (Port 1543). Falls der interne TV-Medienserver hängt, hilft ein kurzes Standby / Aus- und Einschalten am Fernseher."
    }
    val cause = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
    val base = error.localizedMessage?.takeIf { it.isNotBlank() } ?: error.errorCodeName
    return if (cause != null && !base.contains(cause)) "$base ($cause)" else base
}
