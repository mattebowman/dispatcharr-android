package com.dispatcharr.android.ui.player

import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/**
 * Full-screen in-app player, TiviMate-style:
 *  - video edge-to-edge, all chrome hidden behind a scrim
 *  - tap anywhere to show controls; they fade out automatically after a few
 *    seconds without interaction
 *  - generous client-side buffer so brief network hiccups don't stall playback
 * Controls: play/pause, skip back/forward 10s (seekable DVR/VOD streams only),
 * and record (server-side DVR request).
 */

private const val CONTROLS_TIMEOUT_MS = 4_000L

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(viewModel: PlayerViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current

    // Keep the display awake while a channel is playing — Android would
    // otherwise dim and lock during long unattended viewing.
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? android.app.Activity)?.window
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context)
            .setLoadControl(
                // Client-side buffer: hold up to 2 minutes of media in memory
                // (default is ~50 s) so buffering survives brief stalls.
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        /* minBufferMs */ 30_000,
                        /* maxBufferMs */ 120_000,
                        /* bufferForPlaybackMs */ 2_500,
                        /* bufferForPlaybackAfterRebufferMs */ 5_000,
                    )
                    .build()
            )
            .build()
    }

    DisposableEffect(state.streamUrl) {
        val url = state.streamUrl
        if (url.isNotBlank()) {
            exoPlayer.setMediaItem(MediaItem.fromUri(url))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
        onDispose { }
    }
    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isSeekable by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var buffering by remember { mutableStateOf(true) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactingWithControls by remember { mutableStateOf(false) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playWhenReady: Boolean) {
                isPlaying = playWhenReady && exoPlayer.playbackState == Player.STATE_READY
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                isSeekable = exoPlayer.isCurrentMediaItemSeekable
                durationMs = exoPlayer.duration.coerceAtLeast(0)
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // Auto-hide: fade controls out after a period without touch. Keeps them
    // visible while buffering, while the user is dragging the slider or when
    // an error/status message is showing.
    val showControls = controlsVisible || buffering || state.message != null
    LaunchedEffect(showControls, interactingWithControls) {
        if (showControls && !interactingWithControls && !buffering) {
            kotlinx.coroutines.delay(CONTROLS_TIMEOUT_MS)
            if (!buffering) controlsVisible = false
        }
    }

    // Position / duration tracking while playing.
    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0)
            durationMs = exoPlayer.duration.coerceAtLeast(0)
            isSeekable = exoPlayer.isCurrentMediaItemSeekable
            kotlinx.coroutines.delay(500)
        }
    }

    // Message auto-dismiss.
    val message = state.message
    LaunchedEffect(message) {
        if (message != null) {
            kotlinx.coroutines.delay(5_000)
            if (state.message == message) viewModel.dismissMessage()
        }
    }

    val scrim by animateColorAsState(
        targetValue = if (showControls) Color(0x99000000) else Color.Transparent,
        animationSpec = tween(durationMillis = 350),
        label = "scrim",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Tap anywhere on the video toggles controls.
            .pointerInput(Unit) {
                detectTapGestures {
                    controlsVisible = !controlsVisible
                }
            },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = exoPlayer
                }
            },
        )

        // Dark scrim + chrome, fading in/out together. pointerInput on the
        // overlay lets interactions with controls suppress the hide timer.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(scrim, Color.Transparent, Color.Transparent, scrim),
                    )
                )
                .pointerInput(Unit) {
                    // Tap on the scrim (not on a control) toggles controls.
                    detectTapGestures { controlsVisible = !controlsVisible }
                },
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar: back + channel name.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (showControls) scrim else Color.Transparent)
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.Close, contentDescription = "Close player", tint = Color.White)
                    }
                    Text(
                        text = state.channelName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (buffering) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }

                // Controls overlay: shown when controlsVisible (fades via scrim
                // animation; buttons simply toggle visibility).
                androidx.compose.animation.AnimatedVisibility(
                    visible = showControls,
                    enter = androidx.compose.animation.fadeIn(tween(350)),
                    exit = androidx.compose.animation.fadeOut(tween(350)),
                    modifier = Modifier.pointerInput(Unit) {
                        // Touching anywhere in the controls area keeps them up.
                        detectTapGestures { }
                    },
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (isSeekable && durationMs > 0) {
                            val dur = durationMs.toFloat()
                            Slider(
                                value = positionMs.toFloat().coerceIn(0f, dur),
                                onValueChange = {
                                    interactingWithControls = true
                                    exoPlayer.seekTo(it.toLong())
                                },
                                onValueChangeFinished = { interactingWithControls = false },
                                valueRange = 0f..dur,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            )
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        // Transport controls.
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    exoPlayer.seekTo((exoPlayer.currentPosition - 10_000).coerceAtLeast(0))
                                },
                                enabled = isSeekable,
                            ) {
                                Icon(
                                    Icons.Default.Replay10,
                                    contentDescription = "Skip back 10 seconds",
                                    tint = if (isSeekable) Color.White else Color.Gray,
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                },
                            ) {
                                Icon(
                                    if (exoPlayer.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (exoPlayer.isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(48.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    val target = (exoPlayer.currentPosition + 10_000).coerceAtMost(exoPlayer.duration)
                                    if (exoPlayer.duration > 0) exoPlayer.seekTo(target)
                                },
                                enabled = isSeekable,
                            ) {
                                Icon(
                                    Icons.Default.Forward10,
                                    contentDescription = "Skip forward 10 seconds",
                                    tint = if (isSeekable) Color.White else Color.Gray,
                                )
                            }
                            if (state.channelId != null) {
                                IconButton(
                                    onClick = { viewModel.startRecording(60) },
                                    enabled = !state.recordingStarting,
                                ) {
                                    Icon(
                                        Icons.Default.FiberManualRecord,
                                        contentDescription = "Record 60 minutes on the server",
                                        tint = if (state.recordingStarting) Color.Gray else Color.Red,
                                    )
                                }
                            }
                        }

                        message?.let { msg ->
                            Text(
                                text = msg.text,
                                color = if (msg.isError) MaterialTheme.colorScheme.error else Color.White,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        Spacer(modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
