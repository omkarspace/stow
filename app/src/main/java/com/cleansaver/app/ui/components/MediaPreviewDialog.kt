package com.cleansaver.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.cleansaver.app.core.util.AndroidIntentHelper
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowPineDark
import com.cleansaver.app.ui.theme.StowPineMuted
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun MediaPreviewDialog(
    mediaUriOrUrl: String,
    isVideo: Boolean,
    title: String,
    isAudio: Boolean = false,
    positionLabel: String? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isLocalContent = mediaUriOrUrl.startsWith("content://")
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffsetY > 180f) onDismiss()
                            dragOffsetY = 0f
                        },
                        onDragCancel = { dragOffsetY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            if (dragAmount > 0f || dragOffsetY > 0f) {
                                dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                            }
                        }
                    )
                },
            color = Color.Black
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = dragOffsetY * 0.45f
                        alpha = (1f - (dragOffsetY / 700f)).coerceIn(0.4f, 1f)
                    }
            ) {
                if (isVideo || isAudio) {
                    var isPlaying by remember(mediaUriOrUrl) { mutableStateOf(true) }
                    var isMuted by remember(mediaUriOrUrl) { mutableStateOf(false) }
                    var playbackSpeed by remember(mediaUriOrUrl) { mutableFloatStateOf(1f) }
                    var isBuffering by remember(mediaUriOrUrl) { mutableStateOf(true) }
                    var playbackError by remember(mediaUriOrUrl) { mutableStateOf<String?>(null) }
                    var currentPosMs by remember(mediaUriOrUrl) { mutableLongStateOf(0L) }
                    var durationMs by remember(mediaUriOrUrl) { mutableLongStateOf(0L) }
                    var isSeeking by remember(mediaUriOrUrl) { mutableStateOf(false) }
                    var seekFraction by remember(mediaUriOrUrl) { mutableFloatStateOf(0f) }
                    val lifecycleOwner = LocalLifecycleOwner.current

                    val exoPlayer = remember(mediaUriOrUrl) {
                        val builder = ExoPlayer.Builder(context.applicationContext)
                            .setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(C.USAGE_MEDIA)
                                    .setContentType(if (isAudio) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE)
                                    .build(),
                                /* handleAudioFocus = */ true
                            )
                            .setHandleAudioBecomingNoisy(true)
                        if (!isLocalContent) {
                            val httpFactory = DefaultHttpDataSource.Factory()
                                .setUserAgent("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36")
                                .setDefaultRequestProperties(mapOf("Referer" to "https://www.instagram.com/"))
                            builder.setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
                        }
                        builder.build().apply {
                            repeatMode = Player.REPEAT_MODE_ONE
                            setMediaItem(MediaItem.fromUri(Uri.parse(mediaUriOrUrl)))
                            addListener(object : Player.Listener {
                                override fun onPlaybackStateChanged(playbackState: Int) {
                                    isBuffering = playbackState == Player.STATE_BUFFERING
                                    if (playbackState == Player.STATE_READY) {
                                        durationMs = duration.coerceAtLeast(0L)
                                    }
                                }

                                override fun onIsPlayingChanged(playing: Boolean) {
                                    isPlaying = playing
                                }

                                override fun onPlayerError(error: PlaybackException) {
                                    isBuffering = false
                                    playbackError = "Unable to stream preview. You can still save to gallery."
                                }
                            })
                            prepare()
                            playWhenReady = true
                        }
                    }

                    DisposableEffect(exoPlayer, lifecycleOwner) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                                exoPlayer.pause()
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                            exoPlayer.release()
                        }
                    }

                    LaunchedEffect(exoPlayer, isPlaying, isSeeking) {
                        if (!isPlaying || isSeeking) return@LaunchedEffect
                        while (true) {
                            currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                            val d = exoPlayer.duration
                            if (d > 0) durationMs = d
                            delay(250L)
                        }
                    }

                    if (isAudio) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = StowPineDark,
                                modifier = Modifier.size(120.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AudioFile,
                                    contentDescription = "Offline Audio",
                                    tint = StowLavender,
                                    modifier = Modifier.padding(32.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(18.dp))
                            StowLavenderBadge(text = "OFFLINE AUDIO")
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = title.ifBlank { "Audio Track" },
                                style = MaterialTheme.typography.titleLarge,
                                color = StowInkOnDark,
                                maxLines = 2
                            )
                        }
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = false
                                }
                            },
                            update = { playerView ->
                                if (playerView.player !== exoPlayer) {
                                    playerView.player = exoPlayer
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(exoPlayer) {
                                    detectTapGestures(
                                        onTap = {
                                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                        },
                                        onDoubleTap = { tapOffset ->
                                            if (tapOffset.x < size.width / 2f) {
                                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                            } else {
                                                val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))
                                                exoPlayer.seekTo(target)
                                            }
                                        }
                                    )
                                }
                        )
                    }

                    if (isBuffering) {
                        CircularProgressIndicator(
                            color = StowLavender,
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .size(34.dp)
                                .align(Alignment.Center)
                        )
                    }

                    playbackError?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = StowInkOnDark,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 32.dp)
                        )
                    }

                    // Sleek Custom Stow Bottom Playback HUD
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = StowPineDark.copy(alpha = 0.88f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 18.dp)
                            .fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Play or Pause",
                                        tint = StowLavender
                                    )
                                }

                                Slider(
                                    value = if (isSeeking) {
                                        seekFraction
                                    } else if (durationMs > 0) {
                                        (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                    } else 0f,
                                    onValueChange = { frac ->
                                        isSeeking = true
                                        seekFraction = frac
                                        if (durationMs > 0) {
                                            currentPosMs = (frac * durationMs).toLong()
                                        }
                                    },
                                    onValueChangeFinished = {
                                        if (durationMs > 0) {
                                            val target = (seekFraction * durationMs).toLong()
                                            exoPlayer.seekTo(target)
                                            currentPosMs = target
                                        }
                                        isSeeking = false
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = SliderDefaults.colors(
                                        thumbColor = StowLavender,
                                        activeTrackColor = StowLavender,
                                        inactiveTrackColor = StowPineMuted
                                    )
                                )

                                IconButton(
                                    onClick = {
                                        isMuted = !isMuted
                                        exoPlayer.volume = if (isMuted) 0f else 1f
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                        contentDescription = "Mute",
                                        tint = StowInkOnDark,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(formatTimeMs(currentPosMs), style = MaterialTheme.typography.labelSmall, color = StowInkMutedOnDark)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "-10s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StowInkOnDark,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                    Text(
                                        text = when (playbackSpeed) {
                                            0.5f -> "0.5x"
                                            0.75f -> "0.75x"
                                            1.25f -> "1.25x"
                                            1.5f -> "1.5x"
                                            2f -> "2x"
                                            else -> "1x"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StowLavender,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                playbackSpeed = when (playbackSpeed) {
                                                    0.5f -> 0.75f
                                                    0.75f -> 1f
                                                    1f -> 1.25f
                                                    1.25f -> 1.5f
                                                    1.5f -> 2f
                                                    else -> 0.5f
                                                }
                                                exoPlayer.setPlaybackSpeed(playbackSpeed)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                    Text(
                                        text = "+10s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StowInkOnDark,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))
                                                exoPlayer.seekTo(target)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(formatTimeMs(durationMs), style = MaterialTheme.typography.labelSmall, color = StowInkMutedOnDark)
                            }
                        }
                    }
                } else {
                    // Pinch-to-Zoom & Double-Tap Photo Viewer
                    var scale by remember(mediaUriOrUrl) { mutableFloatStateOf(1f) }
                    var offset by remember(mediaUriOrUrl) { mutableStateOf(Offset.Zero) }

                    AsyncImage(
                        model = if (isLocalContent) Uri.parse(mediaUriOrUrl) else mediaUriOrUrl,
                        contentDescription = "Preview",
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val newScale = (scale * zoom).coerceIn(1f, 4f)
                                    scale = newScale
                                    offset = if (newScale > 1f) offset + pan else Offset.Zero
                                }
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (scale > 1.2f) {
                                            scale = 1f
                                            offset = Offset.Zero
                                        } else {
                                            scale = 2.5f
                                        }
                                    }
                                )
                            }
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                        contentScale = ContentScale.Fit
                    )
                }

                // Minimal Top Header Overlay
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .background(StowPineDark.copy(alpha = 0.75f), CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = StowInkOnDark, modifier = Modifier.size(20.dp))
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = StowInkOnDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!positionLabel.isNullOrBlank()) {
                            Text(
                                text = positionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = StowLavender
                            )
                        }
                    }

                    if (onPrevious != null) {
                        IconButton(
                            onClick = onPrevious,
                            modifier = Modifier
                                .size(36.dp)
                                .background(StowPineDark.copy(alpha = 0.75f), CircleShape)
                        ) {
                            Text("‹", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    if (onNext != null) {
                        IconButton(
                            onClick = onNext,
                            modifier = Modifier
                                .size(36.dp)
                                .background(StowPineDark.copy(alpha = 0.75f), CircleShape)
                        ) {
                            Text("›", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    if (isLocalContent) {
                        IconButton(
                            onClick = {
                                val mime = when {
                                    isAudio -> "audio/*"
                                    isVideo -> "video/*"
                                    else -> "image/*"
                                }
                                AndroidIntentHelper.shareMedia(context, mediaUriOrUrl, mime)
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .background(StowPineDark.copy(alpha = 0.75f), CircleShape)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share", tint = StowLavender, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun formatTimeMs(ms: Long): String = FormatUtils.formatTimeMs(ms)
