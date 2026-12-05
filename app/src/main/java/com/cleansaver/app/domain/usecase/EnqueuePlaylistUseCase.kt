package com.cleansaver.app.domain.usecase

import com.cleansaver.app.data.engine.DownloadQueueManager
import com.cleansaver.app.data.engine.StowFormatOption
import com.cleansaver.app.data.engine.StowMediaInfo
import com.cleansaver.app.data.engine.StowPlaylistEntry
import com.cleansaver.app.data.engine.StowPlaylistInfo

/**
 * Shared domain use case for batch-enqueuing playlist entries into [DownloadQueueManager].
 * Eliminates duplicated format-mapping & queueing logic between HomeViewModel and ShareReceiverViewModel.
 */
class EnqueuePlaylistUseCase(
    private val downloadQueueManager: DownloadQueueManager
) {
    operator fun invoke(
        playlist: StowPlaylistInfo,
        entries: List<StowPlaylistEntry>,
        mode: String
    ): Int {
        if (entries.isEmpty()) return 0
        val format = formatForMode(mode)
        val groupId = if (entries.size > 1) "pl_${playlist.sourceUrl.hashCode()}_${System.currentTimeMillis()}" else null
        val groupTitle = if (entries.size > 1) playlist.title.ifBlank { "Playlist" } else null
        val detectedPlatform = detectPlatformFromUrl(playlist.sourceUrl)
        val items = entries.map { entry ->
            StowMediaInfo(
                id = entry.id,
                title = entry.title,
                creator = entry.uploader.ifBlank { playlist.uploader },
                platform = detectedPlatform,
                durationSec = entry.durationSec,
                thumbnailUrl = null,
                sourceUrl = entry.url,
                description = null,
                videoFormats = listOf(format),
                audioFormats = listOf(format)
            )
        }
        downloadQueueManager.enqueueBatch(
            items = items,
            format = format,
            groupId = groupId,
            groupTitle = groupTitle
        )
        return entries.size
    }

    private fun detectPlatformFromUrl(url: String): String {
        val lower = url.lowercase()
        return when {
            lower.contains("youtube.com") || lower.contains("youtu.be") -> "YouTube"
            lower.contains("soundcloud.com") -> "SoundCloud"
            lower.contains("instagram.com") -> "Instagram"
            lower.contains("bandcamp.com") -> "Bandcamp"
            lower.contains("vimeo.com") -> "Vimeo"
            lower.contains("twitch.tv") -> "Twitch"
            else -> "Playlist"
        }
    }

    companion object {
        fun formatForMode(mode: String): StowFormatOption = when (mode) {
            "AUDIO_M4A" -> StowFormatOption(
                id = "a_m4a",
                label = "Audio · M4A (Original)",
                sizeLabel = "Fast",
                formatSelector = "bestaudio[ext=m4a]/bestaudio",
                isAudio = true,
                audioExt = "m4a"
            )
            "AUDIO_MP3" -> StowFormatOption(
                id = "a_mp3",
                label = "Audio · MP3 (320 kbps)",
                sizeLabel = "Universal",
                formatSelector = "bestaudio/best",
                isAudio = true,
                audioExt = "mp3"
            )
            else -> StowFormatOption(
                id = "best_mp4",
                label = "Best Quality · MP4",
                sizeLabel = "Auto",
                formatSelector = "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best",
                isAudio = false
            )
        }
    }
}
