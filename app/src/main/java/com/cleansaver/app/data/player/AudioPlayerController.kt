package com.cleansaver.app.data.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.cleansaver.app.data.local.DownloadedMediaEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AudioMiniPlayerState(
    val activeItem: DownloadedMediaEntity? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1f
)

/**
 * Shared in-app offline audio player backing the Spotify-style Docked Mini-Player so users can
 * listen to downloaded music/podcasts while browsing Library or queuing new links.
 */
class AudioPlayerController(
    private val context: Context
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var exoPlayer: ExoPlayer? = null

    private val _state = MutableStateFlow(AudioMiniPlayerState())
    val state: StateFlow<AudioMiniPlayerState> = _state.asStateFlow()

    private val progressPoller = object : Runnable {
        override fun run() {
            val player = exoPlayer ?: return
            _state.update {
                it.copy(
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.duration.coerceAtLeast(it.durationMs),
                    isPlaying = player.isPlaying
                )
            }
            if (player.isPlaying) {
                mainHandler.postDelayed(this, 350L)
            }
        }
    }

    private fun ensurePlayer(): ExoPlayer {
        return exoPlayer ?: ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { player ->
                player.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _state.update { it.copy(isPlaying = isPlaying) }
                        mainHandler.removeCallbacks(progressPoller)
                        if (isPlaying) mainHandler.post(progressPoller)
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            _state.update { it.copy(durationMs = player.duration.coerceAtLeast(0L)) }
                        } else if (playbackState == Player.STATE_ENDED) {
                            _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        // Release and dismiss cleanly if the audio file was deleted or corrupted
                        stopAndDismiss()
                    }
                })
                exoPlayer = player
            }
    }

    fun playItem(item: DownloadedMediaEntity) {
        if (item.mediaStoreUri.isBlank()) return
        mainHandler.post {
            val player = ensurePlayer()
            player.setMediaItem(MediaItem.fromUri(Uri.parse(item.mediaStoreUri)))
            player.setPlaybackSpeed(_state.value.playbackSpeed)
            player.prepare()
            player.playWhenReady = true
            _state.update {
                it.copy(
                    activeItem = item,
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = (item.durationSec * 1000L).coerceAtLeast(0L)
                )
            }
            mainHandler.removeCallbacks(progressPoller)
            mainHandler.post(progressPoller)
        }
    }

    fun togglePlayPause() {
        mainHandler.post {
            val player = exoPlayer ?: return@post
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0L)
                }
                player.play()
            }
        }
    }

    fun cycleSpeed() {
        mainHandler.post {
            val next = when (_state.value.playbackSpeed) {
                0.75f -> 1f
                1f -> 1.25f
                1.25f -> 1.5f
                1.5f -> 2f
                else -> 0.75f
            }
            exoPlayer?.setPlaybackSpeed(next)
            _state.update { it.copy(playbackSpeed = next) }
        }
    }

    fun stopAndDismiss() {
        mainHandler.post {
            mainHandler.removeCallbacks(progressPoller)
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
            exoPlayer?.release()
            exoPlayer = null
            _state.value = AudioMiniPlayerState()
        }
    }
}
