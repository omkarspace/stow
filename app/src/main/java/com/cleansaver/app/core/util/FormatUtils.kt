package com.cleansaver.app.core.util

import com.cleansaver.app.core.config.AppConfig
import java.util.Locale

/**
 * Pure, unit-testable formatting, URL extraction, and platform detection utilities.
 * Eliminates duplicate formatting helpers previously scattered across Engine and UI files.
 */
object FormatUtils {

    private val urlRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    private val illegalFsChars = Regex("""[\\/:*?"<>|\r\n\t]""")

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatDurationSec(durationSec: Int): String {
        if (durationSec <= 0) return ""
        val hours = durationSec / 3600
        val mins = (durationSec % 3600) / 60
        val secs = durationSec % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
    }

    fun formatTimeMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60
        val secs = totalSec % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0L) return ""
        if (seconds < 60L) return "${seconds}s"
        val mins = seconds / 60
        val secs = seconds % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun extractUrls(rawText: String): List<String> {
        return urlRegex.findAll(rawText)
            .map { it.value.trimEnd(',', '.', ')', ']', '>', '"', '\'') }
            .distinct()
            .toList()
    }

    fun sanitizeFileName(raw: String, maxLen: Int = AppConfig.MAX_FILENAME_TITLE_LEN): String {
        return raw.replace(illegalFsChars, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(maxLen)
            .trimEnd('.', ' ')
    }

    fun isYouTubeUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("youtube.com") || lower.contains("youtu.be") || lower.contains("music.youtube.com")
    }

    fun isKnownMediaDomain(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return AppConfig.knownMediaDomains.any { lower.contains(it) }
    }

    fun detectPlatformLabel(url: String): String? {
        val trimmed = url.trim()
        if (!trimmed.contains("http://", ignoreCase = true) &&
            !trimmed.contains("https://", ignoreCase = true)
        ) {
            return null
        }
        val count = urlRegex.findAll(trimmed).count()
        if (count > 1) return "BATCH · $count LINKS"
        return when {
            trimmed.contains("music.youtube.com", true) -> "YT MUSIC"
            trimmed.contains("youtube.com/shorts", true) -> "YT SHORTS"
            trimmed.contains("youtube.com", true) || trimmed.contains("youtu.be", true) -> "YOUTUBE"
            trimmed.contains("instagram.com", true) || trimmed.contains("instagr.am", true) -> "INSTAGRAM"
            trimmed.contains("tiktok.com", true) -> "TIKTOK"
            trimmed.contains("x.com", true) || trimmed.contains("twitter.com", true) ||
                trimmed.contains("vxtwitter.com", true) || trimmed.contains("fxtwitter.com", true) -> "X / TWITTER"
            trimmed.contains("reddit.com", true) || trimmed.contains("redd.it", true) -> "REDDIT"
            trimmed.contains("threads.net", true) || trimmed.contains("threads.com", true) -> "THREADS"
            trimmed.contains("pinterest.", true) || trimmed.contains("pin.it", true) -> "PINTEREST"
            trimmed.contains("soundcloud.com", true) -> "SOUNDCLOUD"
            trimmed.contains("twitch.tv", true) -> "TWITCH"
            trimmed.contains("vimeo.com", true) -> "VIMEO"
            trimmed.contains("facebook.com", true) || trimmed.contains("fb.watch", true) || trimmed.contains("fb.com", true) -> "FACEBOOK"
            trimmed.contains("bsky.app", true) -> "BLUESKY"
            trimmed.contains("snapchat.com", true) -> "SNAPCHAT"
            trimmed.contains("linkedin.com", true) -> "LINKEDIN"
            trimmed.contains("tumblr.com", true) -> "TUMBLR"
            trimmed.contains("dailymotion.com", true) || trimmed.contains("dai.ly", true) -> "DAILYMOTION"
            trimmed.contains("bilibili.com", true) || trimmed.contains("b23.tv", true) -> "BILIBILI"
            trimmed.contains("bandcamp.com", true) -> "BANDCAMP"
            trimmed.contains("vk.com", true) || trimmed.contains("vkvideo.ru", true) -> "VK"
            else -> "WEB LINK"
        }
    }
}
