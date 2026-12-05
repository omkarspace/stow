package com.cleansaver.app.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Reusable 1-tap download preset for Home & Share Sheet quick actions.
 */
@Serializable
data class DownloadPreset(
    val id: String,
    val name: String,
    val mode: String, // "VIDEO_BEST" | "VIDEO_1080" | "VIDEO_720" | "AUDIO_MP3" | "AUDIO_M4A" | "AUDIO_OPUS" | "AUDIO_FLAC"
    val container: String = "MP4", // "MP4" | "MKV"
    val embedSubtitles: Boolean = false,
    val sponsorBlock: Boolean = false,
    val extraArgs: String = ""
) {
    val isAudio: Boolean
        get() = mode.startsWith("AUDIO_")

    companion object {
        private val codecJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        val DEFAULTS: List<DownloadPreset> = listOf(
            DownloadPreset(
                id = "preset_podcast_mp3",
                name = "Podcast MP3",
                mode = "AUDIO_MP3",
                sponsorBlock = true
            ),
            DownloadPreset(
                id = "preset_1080_archival",
                name = "1080p + Subs",
                mode = "VIDEO_1080",
                container = "MP4",
                embedSubtitles = true
            ),
            DownloadPreset(
                id = "preset_720_saver",
                name = "720p Saver",
                mode = "VIDEO_720",
                container = "MP4"
            ),
            DownloadPreset(
                id = "preset_4k_mkv",
                name = "4K Native MKV",
                mode = "VIDEO_BEST",
                container = "MKV"
            )
        )

        fun decodeList(rawJson: String): List<DownloadPreset> {
            if (rawJson.isBlank()) return DEFAULTS
            return runCatching {
                val parsed = codecJson.decodeFromString<List<DownloadPreset>>(rawJson)
                parsed.ifEmpty { DEFAULTS }
            }.getOrDefault(DEFAULTS)
        }

        fun encodeList(presets: List<DownloadPreset>): String = codecJson.encodeToString(presets)
    }
}
