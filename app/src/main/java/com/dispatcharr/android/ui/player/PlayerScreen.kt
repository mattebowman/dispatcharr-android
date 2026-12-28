package com.dispatcharr.android.ui.player

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
 * Full-screen in-app player.
 *
 * Playback is handled by ExoPlayer (media3) with a deliberately generous
 * client-side buffer so short network hiccups don't stall playback. Controls:
 * play/pause, skip back/forward 10s (only enabled when the stream position
 * is seekable, i.e. DVR/timeshift or VOD — live TS streams can't rewind),
 * and a record button that asks the server to DVR the channel.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(viewModel: PlayerViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current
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

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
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

        // Position / duration tracking while playing.
        androidx.compose.runtime.LaunchedEffect(exoPlayer) {
            while (true) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0)
                durationMs = exoPlayer.duration.coerceAtLeast(0)
                isSeekable = exoPlayer.isCurrentMediaItemSeekable
                kotlinx.coroutines.delay(500)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: channel name + close.
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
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
                CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.CenterHorizontally))
            }

            // Seek bar (only meaningful for seekable streams).
            if (isSeekable && durationMs > 0) {
                val dur = durationMs.toFloat()
                Slider(
                    value = positionMs.toFloat().coerceIn(0f, dur),
                    onValueChange = { exoPlayer.seekTo(it.toLong()) },
                    valueRange = 0f..dur,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }

            // Transport controls.
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000).coerceAtLeast(0)) },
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

            val message = state.message
            androidx.compose.runtime.LaunchedEffect(message) {
                if (message != null) {
                    kotlinx.coroutines.delay(5_000)
                    if (state.message == message) viewModel.dismissMessage()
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
