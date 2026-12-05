package com.cleansaver.app.core.config

import com.cleansaver.app.BuildConfig

/**
 * Centralized environment & runtime configuration for Stow.
 * All external endpoints, timeouts, concurrency limits, and storage thresholds live here
 * so no business logic or UI layer hardcodes environment values.
 */
object AppConfig {
    // Repository & API endpoints (injected from Gradle BuildConfig)
    val githubOwner: String get() = BuildConfig.GITHUB_OWNER
    val githubRepo: String get() = BuildConfig.GITHUB_REPO
    val githubRepoUrl: String get() = "https://github.com/$githubOwner/$githubRepo"
    val githubReleasesPageUrl: String get() = "$githubRepoUrl/releases"
    val githubLatestReleaseApiUrl: String get() = "${BuildConfig.GITHUB_API_BASE}/repos/$githubOwner/$githubRepo/releases/latest"

    val remoteConfigUrls: List<String>
        get() = listOf(
            BuildConfig.REMOTE_CONFIG_PRIMARY_URL,
            BuildConfig.REMOTE_CONFIG_FALLBACK_URL
        )

    // HTTP & Network
    const val HTTP_CONNECT_TIMEOUT_SEC = 10L
    const val HTTP_READ_TIMEOUT_SEC = 15L
    const val CONFIG_FETCH_TIMEOUT_SEC = 5L
    const val SUPPORTED_CONFIG_SCHEMA_VERSION = 1
    const val DEFAULT_CONFIG_TTL_HOURS = 24
    const val APP_USER_AGENT = "Stow-Android"
    const val MOBILE_BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    // Engine & Downloads
    const val ENGINE_READY_TIMEOUT_MS = 25_000L
    const val INFO_JSON_CACHE_TTL_MS = 10 * 60_000L
    const val MIN_FREE_STORAGE_BYTES = 50L * 1024L * 1024L
    const val FILE_COPY_BUFFER_BYTES = 256 * 1024
    const val MIN_CONCURRENCY = 1
    const val DEFAULT_CONCURRENCY = 2
    const val MAX_CONCURRENCY = 4
    const val CONCURRENT_FRAGMENTS = 4
    const val MAX_PLAYLIST_ITEMS = 50
    const val UI_PROGRESS_THROTTLE_MS = 250L
    const val NOTIFICATION_THROTTLE_MS = 500L
    const val NOTIFICATION_MIN_DELTA_PCT = 5

    // Defaults
    const val DEFAULT_ALBUM_NAME = "Stow"
    const val DEFAULT_SUBTITLE_LANG = "en"
    const val MAX_FILENAME_TITLE_LEN = 60
    const val MAX_CREATOR_LEN = 28

    // Known media hosts for smart clipboard auto-detect
    val knownMediaDomains: List<String> = listOf(
        "youtube.com", "youtu.be", "music.youtube.com",
        "instagram.com", "instagr.am",
        "tiktok.com",
        "x.com", "twitter.com", "vxtwitter.com", "fxtwitter.com",
        "reddit.com", "redd.it",
        "threads.net", "threads.com",
        "pinterest.", "pin.it",
        "soundcloud.com", "twitch.tv",
        "vimeo.com", "facebook.com", "fb.watch", "fb.com",
        "bsky.app", "snapchat.com", "linkedin.com", "tumblr.com",
        "dailymotion.com", "dai.ly", "bilibili.com", "b23.tv",
        "bandcamp.com", "vk.com", "vkvideo.ru"
    )
}
