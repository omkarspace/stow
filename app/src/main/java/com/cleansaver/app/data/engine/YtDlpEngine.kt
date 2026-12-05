package com.cleansaver.app.data.engine

import android.content.Context
import com.cleansaver.app.CleanSaverApplication
import com.cleansaver.app.core.config.AppConfig
import com.cleansaver.app.core.error.AppErrorMapper
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.data.local.DownloadedMediaDao
import com.cleansaver.app.data.local.DownloadedMediaEntity
import com.cleansaver.app.data.local.MediaStoreWriter
import com.cleansaver.app.data.local.SaveOptions
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.CustomThrowable
import com.cleansaver.app.domain.model.DownloadPreset
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.domain.repository.DownloadPrefsSnapshot
import com.cleansaver.app.domain.repository.UserPrefsRepository
import com.cleansaver.app.util.ExtractionLogger
import com.cleansaver.app.util.NotificationHelper
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class StowFormatOption(
    val id: String,
    val label: String,          // e.g. "1080p · MP4" or "4K (2160p) · MKV"
    val sizeLabel: String,      // e.g. "28.4 MB" or "Auto"
    val formatSelector: String, // yt-dlp -f selector
    val isAudio: Boolean,
    val audioExt: String = "m4a",
    val trimSection: String? = null, // e.g. "*0:10-1:30"
    val container: String = "mp4",   // "mp4" (H.264 compat) | "mkv" (VP9/AV1 4K HDR native)
    val isSubtitleOnly: Boolean = false,
    val isThumbnailOnly: Boolean = false,
    val liveFromStart: Boolean = false,
    val sponsorBlockOverride: Boolean? = null,
    val extraArgsOverride: String = ""
)

@Serializable
data class StowMediaInfo(
    val id: String,
    val title: String,
    val creator: String,
    val platform: String,
    val durationSec: Int,
    val thumbnailUrl: String?,
    val sourceUrl: String,
    val description: String?,
    val videoFormats: List<StowFormatOption>,
    val audioFormats: List<StowFormatOption>,
    val alreadyInLibrary: Boolean = false,
    val infoJsonPath: String? = null,
    val isLive: Boolean = false,
    val mkvVideoFormats: List<StowFormatOption> = emptyList()
) {
    fun formattedDuration(): String = if (isLive) "LIVE" else FormatUtils.formatDurationSec(durationSec)
}

@Serializable
data class StowPlaylistEntry(
    val id: String,
    val title: String,
    val url: String,
    val durationSec: Int = 0,
    val uploader: String = ""
)

@Serializable
data class StowPlaylistInfo(
    val title: String,
    val uploader: String,
    val sourceUrl: String,
    val entries: List<StowPlaylistEntry>
)

class YtDlpEngine(
    private val context: Context,
    private val mediaStoreWriter: MediaStoreWriter,
    private val downloadedMediaDao: DownloadedMediaDao,
    private val userPrefsRepository: UserPrefsRepository
) {
    private data class CachedMediaEntry(
        val info: StowMediaInfo,
        val cachedAtMs: Long
    )

    private val speedRegex = Regex("""(\d+(?:\.\d+)?\s*[KMG]i?B/s)""", RegexOption.IGNORE_CASE)
    private val illegalFsChars = Regex("""[\\/:*?"<>|\r\n\t]""")
    private val updateMutex = Mutex()
    private val activeExecutions = AtomicInteger(0)
    private val mediaInfoCache = ConcurrentHashMap<String, CachedMediaEntry>()
    private val inFlightFetches = ConcurrentHashMap<String, CompletableDeferred<Result<StowMediaInfo>>>()
    @Volatile
    private var sessionAutoHealed = false
    @Volatile
    private var ytDlpRetryInitialized = false

    private val cacheDir: File
        get() = File(context.cacheDir, "ytdlp_cache").apply { mkdirs() }

    private val infoCacheDir: File
        get() = File(context.cacheDir, "ytdlp_info").apply { mkdirs() }

    private val cookiesFile: File
        get() = File(context.filesDir, "cookies.txt")

    fun hasCookies(): Boolean = cookiesFile.exists() && cookiesFile.length() > 16L

    fun readCookiesText(): String {
        return try {
            if (cookiesFile.exists()) cookiesFile.readText() else ""
        } catch (_: Exception) {
            ""
        }
    }

    fun saveCookies(rawNetscapeText: String): Boolean {
        val trimmed = rawNetscapeText.trim()
        if (trimmed.isBlank()) return false
        return try {
            cookiesFile.writeText(trimmed)
            ExtractionLogger.log("YT-DLP", "Saved local cookies.txt (${trimmed.length} bytes)")
            true
        } catch (e: Exception) {
            ExtractionLogger.log("YT-DLP", "Failed saving cookies: ${e.message}")
            false
        }
    }

    fun mergeAndSaveCookies(incomingNetscapeText: String): Boolean {
        val trimmed = incomingNetscapeText.trim()
        if (trimmed.isBlank()) return false
        return try {
            val existing = if (cookiesFile.exists()) cookiesFile.readText() else ""
            val merged = com.cleansaver.app.util.NetscapeCookieFormatter.mergeNetscapeFiles(existing, trimmed)
            cookiesFile.writeText(merged)
            ExtractionLogger.log("YT-DLP", "Merged local cookies.txt (${merged.length} bytes)")
            true
        } catch (e: Exception) {
            ExtractionLogger.log("YT-DLP", "Failed merging cookies: ${e.message}")
            false
        }
    }

    fun clearCookies() {
        try {
            if (cookiesFile.exists()) cookiesFile.delete()
            ExtractionLogger.log("YT-DLP", "Deleted local cookies.txt")
        } catch (_: Exception) {}
    }

    suspend fun clearEngineCache(protectedTaskIds: Set<String> = emptySet()): Long = withContext(Dispatchers.IO) {
        mediaInfoCache.clear()
        val protectedDirNames = protectedTaskIds.map { "stow_dl_$it" }.toSet()
        var freed = 0L
        try {
            context.cacheDir.listFiles()?.forEach { f ->
                if (f.name in protectedDirNames) return@forEach
                if (f.name.startsWith("stow_dl_") ||
                    f.name == "ytdlp_cache" ||
                    f.name == "ytdlp_info" ||
                    f.name.startsWith("cs_")
                ) {
                    freed += f.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                    f.deleteRecursively()
                }
            }
            ExtractionLogger.log("YT-DLP", "Cleared engine cache (${formatFileSize(freed)})")
        } catch (_: Exception) {}
        freed
    }

    suspend fun getQualityPreference(): String = withContext(Dispatchers.IO) {
        userPrefsRepository.getDownloadPrefsSnapshot().qualityPreference
    }

    suspend fun getEngineVersion(): String = withContext(Dispatchers.IO) {
        awaitYtDlpReady()
        try {
            YoutubeDL.getInstance().version(context) ?: "bundled"
        } catch (_: Throwable) {
            "bundled"
        }
    }

    suspend fun awaitYtDlpReady(timeoutMs: Long = 25_000L): Boolean {
        val ready = withTimeoutOrNull(timeoutMs) {
            CleanSaverApplication.ytDlpReady.await()
        } ?: false
        if (ready || ytDlpRetryInitialized) return true
        // Retry once if startup init failed transiently
        return withContext(Dispatchers.IO) {
            try {
                com.yausername.youtubedl_android.YoutubeDL.getInstance().init(context.applicationContext)
                ytDlpRetryInitialized = true
                ExtractionLogger.log("YT-DLP", "YoutubeDL initialized on retry")
                true
            } catch (t: Throwable) {
                ExtractionLogger.log("YT-DLP", "YoutubeDL retry init failed: ${t.message}")
                false
            }
        }
    }

    suspend fun awaitFfmpegReady(timeoutMs: Long = 25_000L): Boolean {
        return withTimeoutOrNull(timeoutMs) {
            CleanSaverApplication.ffmpegReady.await()
        } ?: false
    }

    fun cancelProcess(processId: String) {
        try {
            YoutubeDL.getInstance().destroyProcessById(processId)
        } catch (_: Exception) {}
    }

    fun cancelFetch() {
        cancelProcess(FETCH_PROCESS_ID)
    }

    fun cancelPrefetch() {
        cancelProcess(PREFETCH_PROCESS_ID)
    }

    fun getCachedMediaInfo(url: String): StowMediaInfo? {
        val key = normalizeCacheKey(url)
        val entry = mediaInfoCache[key] ?: return null
        if (System.currentTimeMillis() - entry.cachedAtMs > AppConfig.INFO_JSON_CACHE_TTL_MS) {
            mediaInfoCache.remove(key)
            return null
        }
        return entry.info
    }

    /**
     * Speculatively warms the in-memory metadata cache for a single clipboard link so tapping
     * Fetch opens the Format Picker nearly instantaneously. Never blocks active user fetches.
     */
    suspend fun prefetchMediaInfo(url: String) = withContext(Dispatchers.IO) {
        if (getCachedMediaInfo(url) != null) return@withContext
        val key = normalizeCacheKey(url)
        if (inFlightFetches.containsKey(key)) return@withContext
        runCatching {
            fetchMediaInfo(url, processId = PREFETCH_PROCESS_ID)
        }
    }

    private fun isYouTubeUrl(url: String): Boolean = FormatUtils.isYouTubeUrl(url)

    private fun applyCommonOptions(
        request: YoutubeDLRequest,
        url: String,
        prefs: DownloadPrefsSnapshot,
        useFallbackYouTubeClient: Boolean = false
    ) {
        request.addOption("--cache-dir", cacheDir.absolutePath)
        request.addOption("--force-ipv4")
        request.addOption("--retries", "4")
        request.addOption("--fragment-retries", "4")
        request.addOption("--socket-timeout", "12")
        val hasLocalCookies = prefs.cookiesEnabled && hasCookies()
        if (isYouTubeUrl(url)) {
            if (!useFallbackYouTubeClient && !hasLocalCookies) {
                // Fast path (~1.2s): android_vr InnerTube API avoids downloading 2MB player JS & QuickJS n-challenge!
                request.addOption("--extractor-args", "youtube:player_client=android_vr,web_safari")
            } else {
                // Full JS challenge / authenticated fallback path (uses bundled QuickJS + EJS solver)
                request.addOption("--remote-components", "ejs:github")
                request.addOption("--extractor-args", "youtube:player_client=mweb,web,android_vr")
            }
        }
        if (hasLocalCookies) {
            request.addOption("--cookies", cookiesFile.absolutePath)
        }
    }

    suspend fun fetchPlaylistInfo(url: String): Result<StowPlaylistInfo> = withContext(Dispatchers.IO) {
        if (!awaitYtDlpReady()) {
            return@withContext Result.failure(CustomThrowable(AppError.EngineNotReady))
        }
        val prefs = userPrefsRepository.getDownloadPrefsSnapshot()
        try {
            ExtractionLogger.log("YT-DLP", "Fetching playlist: $url")
            val request = YoutubeDLRequest(url).apply {
                addOption("--flat-playlist")
                addOption("--dump-single-json")
                addOption("--no-warnings")
                addOption("--playlist-end", "50")
                applyCommonOptions(this, url, prefs)
            }
            val response = runTrackedExecution {
                YoutubeDL.getInstance().execute(request, FETCH_PROCESS_ID)
            }
            val playlistInfo = parsePlaylistInfoJson(response.out.orEmpty(), url)
            if (playlistInfo.entries.isEmpty()) {
                return@withContext Result.failure(CustomThrowable(AppError.PostNotFound))
            }
            ExtractionLogger.log("YT-DLP", "Playlist resolved: ${playlistInfo.title} (${playlistInfo.entries.size} items)")
            Result.success(playlistInfo)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            ExtractionLogger.log("YT-DLP", "Playlist fetch error: ${e.message}")
            Result.failure(mapYtDlpError(e.message.orEmpty()))
        }
    }

    private inline fun <T> runTrackedExecution(block: () -> T): T {
        activeExecutions.incrementAndGet()
        return try {
            block()
        } finally {
            activeExecutions.decrementAndGet()
        }
    }

    suspend fun fetchMediaInfo(
        url: String,
        processId: String = FETCH_PROCESS_ID
    ): Result<StowMediaInfo> = withContext(Dispatchers.IO) {
        if (!awaitYtDlpReady()) {
            return@withContext Result.failure(CustomThrowable(AppError.EngineNotReady))
        }

        val cacheKey = normalizeCacheKey(url)
        getCachedMediaInfo(url)?.let { cached ->
            ExtractionLogger.log("YT-DLP", "Cache hit (<5ms): ${cached.title}")
            val alreadySaved = downloadedMediaDao.findExisting(cached.id, 0) != null
            return@withContext Result.success(cached.copy(alreadyInLibrary = alreadySaved))
        }

        // Join an already in-flight fetch (e.g. from clipboard prefetch) instead of spawning a second Python process!
        inFlightFetches[cacheKey]?.let { existingDeferred ->
            ExtractionLogger.log("YT-DLP", "Joining in-flight fetch for $cacheKey")
            try {
                return@withContext existingDeferred.await()
            } catch (ce: CancellationException) {
                // If only the joined prefetch was cancelled while *our* coroutine is still active, fall through and run our own fetch!
                currentCoroutineContext().ensureActive()
            }
        }

        val deferred = CompletableDeferred<Result<StowMediaInfo>>()
        val raceWinner = inFlightFetches.putIfAbsent(cacheKey, deferred)
        if (raceWinner != null) {
            try {
                return@withContext raceWinner.await()
            } catch (ce: CancellationException) {
                currentCoroutineContext().ensureActive()
            }
        }

        val prefs = userPrefsRepository.getDownloadPrefsSnapshot()

        suspend fun runDump(useFallbackClient: Boolean): String {
            currentCoroutineContext().ensureActive()
            val request = YoutubeDLRequest(url).apply {
                addOption("--dump-single-json")
                addOption("--skip-download")
                addOption("--no-playlist")
                addOption("--no-warnings")
                addOption("--no-check-formats")
                addOption("--no-write-comments")
                addOption("--no-write-subs")
                addOption("--no-write-auto-subs")
                addOption("--extractor-retries", "2")
                applyCommonOptions(this, url, prefs, useFallbackYouTubeClient = useFallbackClient)
            }
            val resp = runTrackedExecution {
                YoutubeDL.getInstance().execute(request, processId)
            }
            return resp.out.orEmpty()
        }

        var outcome: Result<StowMediaInfo>? = null
        try {
            ExtractionLogger.log("YT-DLP", "Fetching info: $url")
            val rawOut = try {
                runDump(useFallbackClient = false)
            } catch (ce: CancellationException) {
                throw ce
            } catch (firstErr: Exception) {
                currentCoroutineContext().ensureActive()
                val msg = firstErr.message.orEmpty()
                if (isYouTubeUrl(url) && isRetryableYouTubeError(msg)) {
                    ExtractionLogger.log("YT-DLP", "Fast client needed JS/fallback; retrying with EJS/QuickJS...")
                    try {
                        runDump(useFallbackClient = true)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (secondErr: Exception) {
                        currentCoroutineContext().ensureActive()
                        // Self-heal stale bundled yt-dlp once per session on YouTube extraction errors
                        if (!sessionAutoHealed && processId == FETCH_PROCESS_ID) {
                            sessionAutoHealed = true
                            ExtractionLogger.log("YT-DLP", "Auto-updating yt-dlp (NIGHTLY) and retrying YouTube fetch...")
                            val upd = updateEngine("NIGHTLY")
                            currentCoroutineContext().ensureActive()
                            if (upd.isSuccess) {
                                runDump(useFallbackClient = true)
                            } else {
                                throw secondErr
                            }
                        } else {
                            throw secondErr
                        }
                    }
                } else {
                    throw firstErr
                }
            }

            val parsedBase = parseMediaInfoJson(rawOut, url)
            // Persist info JSON to cache (namespaced by platform) so download() skips slow second extraction via --load-info-json
            val platformSafe = parsedBase.platform.replace(illegalFsChars, "_").lowercase().take(16).ifBlank { "media" }
            val safeId = parsedBase.id.replace(illegalFsChars, "_").take(40)
            val savedJsonFile = File(infoCacheDir, "info_${platformSafe}_${safeId}.json")
            val infoJsonPath = try {
                val start = rawOut.indexOf('{')
                val end = rawOut.lastIndexOf('}')
                if (start >= 0 && end > start) {
                    savedJsonFile.writeText(rawOut.substring(start, end + 1))
                    savedJsonFile.absolutePath
                } else null
            } catch (_: Exception) {
                null
            }

            val alreadySaved = downloadedMediaDao.findExisting(parsedBase.id, 0) != null
            val mediaInfo = parsedBase.copy(
                alreadyInLibrary = alreadySaved,
                infoJsonPath = infoJsonPath
            )

            // Store in 10-minute in-memory LRU cache (bounded to 24 entries; delete evicted info JSON file)
            if (mediaInfoCache.size >= 24) {
                val oldestEntry = mediaInfoCache.entries.minByOrNull { it.value.cachedAtMs }
                if (oldestEntry != null) {
                    mediaInfoCache.remove(oldestEntry.key)
                    oldestEntry.value.info.infoJsonPath?.let { oldPath ->
                        runCatching { File(oldPath).delete() }
                    }
                }
            }
            mediaInfoCache[cacheKey] = CachedMediaEntry(mediaInfo, System.currentTimeMillis())

            ExtractionLogger.log("YT-DLP", "Resolved: ${mediaInfo.title} (${mediaInfo.platform}, ${mediaInfo.videoFormats.size} video opts)")
            outcome = Result.success(mediaInfo)
        } catch (ce: CancellationException) {
            deferred.cancel(ce)
            throw ce
        } catch (e: Exception) {
            ExtractionLogger.log("YT-DLP", "Fetch error: ${e.message}")
            outcome = Result.failure(mapYtDlpError(e.message.orEmpty()))
        } finally {
            inFlightFetches.remove(cacheKey, deferred)
            if (!deferred.isCompleted) {
                deferred.complete(outcome ?: Result.failure(CustomThrowable(AppError.Unknown("Fetch aborted"))))
            }
        }
        outcome ?: Result.failure(CustomThrowable(AppError.Unknown("Fetch aborted")))
    }

    suspend fun download(
        taskId: String,
        mediaInfo: StowMediaInfo,
        format: StowFormatOption,
        embedSubtitles: Boolean,
        embedThumbnail: Boolean,
        incognito: Boolean = false,
        resumeExisting: Boolean = false,
        shouldPreserveTempDir: () -> Boolean = { false },
        onProgress: (percent: Int, speed: String, etaSec: Long, phase: String) -> Unit
    ): Result<DownloadedMediaEntity> = withContext(Dispatchers.IO) {
        if (!awaitYtDlpReady()) {
            return@withContext Result.failure(CustomThrowable(AppError.EngineNotReady))
        }
        val ffmpegOk = awaitFfmpegReady()
        if (!ffmpegOk && (format.isAudio || !format.trimSection.isNullOrBlank())) {
            ExtractionLogger.log("YT-DLP", "Warning: FFmpeg not initialized; audio conversion/trim may fail")
        }

        val prefs = userPrefsRepository.getDownloadPrefsSnapshot()
        if (prefs.wifiOnly && !mediaStoreWriter.isOnWifi()) {
            return@withContext Result.failure(CustomThrowable(AppError.WifiOnlyBlocked))
        }
        if (prefs.chargingOnly && !mediaStoreWriter.isCharging()) {
            return@withContext Result.failure(CustomThrowable(AppError.ChargingOnlyBlocked))
        }
        if (context.cacheDir.usableSpace < 50L * 1024L * 1024L) {
            return@withContext Result.failure(CustomThrowable(AppError.InsufficientStorage))
        }

        val isIncognito = incognito || prefs.incognitoMode
        val tempDir = File(context.cacheDir, "stow_dl_$taskId").apply {
            if (!resumeExisting && exists()) deleteRecursively()
            mkdirs()
        }

        fun buildRequest(
            useCachedInfoJson: Boolean,
            allowThumbnailEmbed: Boolean,
            allowSubtitlesAndChapters: Boolean = true,
            useUniversalFormatFallback: Boolean = false,
            useFallbackYouTubeClient: Boolean
        ): YoutubeDLRequest {
            val infoFile = mediaInfo.infoJsonPath?.let { File(it) }
            val canUseInfoJson = useCachedInfoJson &&
                !resumeExisting &&
                !mediaInfo.isLive &&
                !format.liveFromStart &&
                !format.isSubtitleOnly &&
                !format.isThumbnailOnly &&
                !useUniversalFormatFallback &&
                infoFile != null &&
                infoFile.exists() &&
                infoFile.length() > 64L &&
                (System.currentTimeMillis() - infoFile.lastModified() < 10 * 60_000L) &&
                format.trimSection.isNullOrBlank()

            val req = if (canUseInfoJson) {
                YoutubeDLRequest(emptyList()).apply {
                    addOption("--load-info-json", infoFile!!.absolutePath)
                }
            } else {
                YoutubeDLRequest(mediaInfo.sourceUrl)
            }

            return req.apply {
                addOption("-o", "${tempDir.absolutePath}/media.%(ext)s")
                addOption("--no-mtime")
                addOption("--no-playlist")
                addOption("--no-warnings")
                addOption("--continue")
                addOption("--concurrent-fragments", "4")
                applyCommonOptions(this, mediaInfo.sourceUrl, prefs, useFallbackYouTubeClient)

                if (prefs.speedLimitKbps > 0) {
                    addOption("-r", "${prefs.speedLimitKbps}K")
                }

                // Subtitle-only transcript download
                if (format.isSubtitleOnly) {
                    addOption("--skip-download")
                    addOption("--write-subs")
                    if (prefs.includeAutoSubs) {
                        addOption("--write-auto-subs")
                    }
                    addOption("--convert-subs", "srt")
                    val langSpec = if (prefs.subtitleLang.equals("all", ignoreCase = true)) "all" else "${prefs.subtitleLang}.*"
                    addOption("--sub-langs", langSpec)
                    return@apply
                }

                // Thumbnail-only full-res cover download
                if (format.isThumbnailOnly) {
                    addOption("--skip-download")
                    addOption("--write-thumbnail")
                    addOption("--convert-thumbnails", "jpg")
                    return@apply
                }

                if (allowSubtitlesAndChapters && isYouTubeUrl(mediaInfo.sourceUrl) && !format.isAudio) {
                    addOption("--embed-chapters")
                }

                if (format.liveFromStart || mediaInfo.isLive) {
                    if (format.liveFromStart) {
                        addOption("--live-from-start")
                    }
                }

                if (!format.trimSection.isNullOrBlank()) {
                    addOption("--download-sections", format.trimSection)
                    addOption("--force-keyframes-at-cuts")
                }

                val combinedExtraArgs = listOf(prefs.customYtDlpArgs, format.extraArgsOverride)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                parseExtraArgs(combinedExtraArgs).forEach { (flag, value) ->
                    if (value != null) addOption(flag, value) else addOption(flag)
                }

                // Opt-in Aria2c for non-YouTube hosts only — skip when trimming (--download-sections needs FFmpeg)
                if (prefs.useAria2c &&
                    CleanSaverApplication.isAria2cReady.get() &&
                    !isYouTubeUrl(mediaInfo.sourceUrl) &&
                    !mediaInfo.isLive &&
                    format.trimSection.isNullOrBlank() &&
                    !mediaInfo.sourceUrl.contains(".m3u8", ignoreCase = true)
                ) {
                    addOption("--downloader", "libaria2c.so")
                    addOption("--external-downloader-args", "aria2c:--summary-interval=1 -x 4 -s 4 -k 1M")
                }

                if (format.isAudio) {
                    val selector = if (useUniversalFormatFallback) "bestaudio/best" else format.formatSelector
                    addOption("-f", selector)
                    addOption("-x")
                    addOption("--audio-format", format.audioExt)
                    val qualityArg = if (format.audioExt == "mp3") "320K" else "0"
                    addOption("--audio-quality", qualityArg)
                } else {
                    val selector = if (useUniversalFormatFallback) "bestvideo+bestaudio/best" else format.formatSelector
                    addOption("-f", selector)
                    val targetContainer = format.container.lowercase().takeIf { it == "mkv" || it == "webm" || it == "mp4" } ?: "mp4"
                    addOption("--merge-output-format", targetContainer)
                }

                if (allowThumbnailEmbed) {
                    addOption("--embed-thumbnail")
                    addOption("--add-metadata")
                }

                val useSponsorBlock = allowSubtitlesAndChapters && (format.sponsorBlockOverride ?: prefs.sponsorBlock)
                if (useSponsorBlock && isYouTubeUrl(mediaInfo.sourceUrl)) {
                    val categories = prefs.sponsorBlockCategories.ifBlank { "sponsor" }
                    addOption("--sponsorblock-remove", categories)
                }

                if (allowSubtitlesAndChapters && embedSubtitles && !format.isAudio) {
                    addOption("--write-subs")
                    if (prefs.includeAutoSubs) {
                        addOption("--write-auto-subs")
                    }
                    addOption("--embed-subs")
                    addOption("--convert-subs", "srt")
                    val langSpec = if (prefs.subtitleLang.equals("all", ignoreCase = true)) "all" else "${prefs.subtitleLang}.*"
                    addOption("--sub-langs", langSpec)
                }
            }
        }

        var lastValidPercent = 0
        var currentPhase = ""

        fun executeRequest(request: YoutubeDLRequest) {
            runTrackedExecution {
                YoutubeDL.getInstance().execute(request, taskId) { progress, etaInSeconds, line ->
                    val detectedPhase = detectPhaseFromLine(line)
                    if (detectedPhase != null) {
                        currentPhase = detectedPhase
                    }
                    val pct = if (progress >= 0f) {
                        val p = progress.toInt().coerceIn(0, 100)
                        lastValidPercent = p
                        p
                    } else {
                        lastValidPercent
                    }
                    val speed = speedRegex.find(line)?.groupValues?.getOrNull(1) ?: ""
                    onProgress(pct, speed, etaInSeconds, currentPhase)
                    NotificationHelper.notifyTaskProgress(
                        context = context,
                        taskId = taskId,
                        fileName = mediaInfo.title.take(36),
                        percent = pct,
                        speed = if (currentPhase.isNotBlank()) currentPhase else speed
                    )
                }
            }
        }

        try {
            ExtractionLogger.log("YT-DLP", "Downloading ${mediaInfo.title} [${format.label}]")
            try {
                executeRequest(
                    buildRequest(
                        useCachedInfoJson = true,
                        allowThumbnailEmbed = embedThumbnail,
                        useFallbackYouTubeClient = false
                    )
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (firstErr: Exception) {
                // Never wipe .part files or auto-restart if this download was paused or cancelled!
                if (shouldPreserveTempDir() || !currentCoroutineContext().isActive) {
                    throw firstErr
                }
                val msg = firstErr.message.orEmpty()
                val postProcFailed = msg.contains("Postprocessing", ignoreCase = true) ||
                    msg.contains("EmbedThumbnail", ignoreCase = true) ||
                    msg.contains("EmbedSubtitle", ignoreCase = true) ||
                    msg.contains("AtomicParsley", ignoreCase = true) ||
                    msg.contains("mutagen", ignoreCase = true) ||
                    msg.contains("FFmpegMetadata", ignoreCase = true) ||
                    msg.contains("SponsorBlock", ignoreCase = true)
                val formatUnavailable = msg.contains("Requested format is not available", ignoreCase = true) ||
                    msg.contains("No video formats found", ignoreCase = true)
                val cachedJsonExpired = !mediaInfo.infoJsonPath.isNullOrBlank() && (
                    msg.contains("403", ignoreCase = true) ||
                        msg.contains("HTTP Error", ignoreCase = true) ||
                        msg.contains("load-info-json", ignoreCase = true) ||
                        msg.contains("Unable to download", ignoreCase = true)
                    )
                val ytRetryable = isYouTubeUrl(mediaInfo.sourceUrl) && isRetryableYouTubeError(msg)

                if (postProcFailed || formatUnavailable || cachedJsonExpired || ytRetryable) {
                    ExtractionLogger.log(
                        "YT-DLP",
                        "Retrying download safely (postProc=$postProcFailed, fmtFallback=$formatUnavailable, freshFetch=$cachedJsonExpired, ytFallback=$ytRetryable)"
                    )
                    tempDir.listFiles()?.forEach { it.deleteRecursively() }
                    lastValidPercent = 0
                    currentPhase = ""
                    executeRequest(
                        buildRequest(
                            useCachedInfoJson = false,
                            allowThumbnailEmbed = if (postProcFailed) false else embedThumbnail,
                            allowSubtitlesAndChapters = !postProcFailed,
                            useUniversalFormatFallback = formatUnavailable,
                            useFallbackYouTubeClient = ytRetryable
                        )
                    )
                } else {
                    throw firstErr
                }
            }

            onProgress(100, "", 0L, "Saving to Gallery...")
            val outputFile = when {
                format.isSubtitleOnly -> pickSubtitleFile(tempDir)
                format.isThumbnailOnly -> pickImageFile(tempDir)
                else -> pickFinalMediaFile(tempDir, format.isAudio)
            } ?: throw IllegalStateException("Download completed but no media file was produced")

            val ext = outputFile.extension.lowercase().ifBlank {
                when {
                    format.isSubtitleOnly -> "srt"
                    format.isThumbnailOnly -> "jpg"
                    format.isAudio -> format.audioExt
                    else -> format.container.ifBlank { "mp4" }
                }
            }
            val mediaType = when {
                format.isThumbnailOnly -> MediaType.IMAGE
                else -> classifyOutputMediaType(ext, format.isAudio)
            }

            val displayFileName = buildOutputFileName(
                template = prefs.filenameTemplate,
                namingPattern = prefs.namingPattern,
                title = mediaInfo.title,
                creator = mediaInfo.creator,
                platform = mediaInfo.platform,
                id = mediaInfo.id,
                ext = ext
            )
            val resolvedAlbum = resolveAlbumPath(
                baseAlbum = prefs.albumName,
                platform = mediaInfo.platform,
                sortByPlatformSubfolder = prefs.sortByPlatformSubfolder
            )

            val published = mediaStoreWriter.publishLocalFile(
                sourceFile = outputFile,
                fileName = displayFileName,
                mediaType = mediaType,
                options = SaveOptions(
                    albumName = resolvedAlbum,
                    customOutputTreeUri = prefs.customOutputTreeUri
                )
            ).getOrThrow()

            val entity = DownloadedMediaEntity(
                shortcode = mediaInfo.id,
                slideIndex = if (format.isSubtitleOnly) -1 else 0,
                mediaType = mediaType.name,
                mediaStoreUri = published.mediaStoreUri,
                fileName = published.fileName,
                fileSizeBytes = published.fileSize,
                sourceUrl = mediaInfo.sourceUrl,
                createdAtMs = System.currentTimeMillis(),
                title = mediaInfo.title,
                durationSec = mediaInfo.durationSec,
                caption = mediaInfo.description.orEmpty(),
                creatorHandle = mediaInfo.creator,
                platform = mediaInfo.platform.uppercase()
            )
            if (!isIncognito) {
                downloadedMediaDao.upsertPreservingMeta(entity)
            }

            val mime = when {
                format.isSubtitleOnly -> "text/plain"
                mediaType == MediaType.VIDEO -> "video/*"
                mediaType == MediaType.AUDIO -> "audio/*"
                else -> "image/*"
            }
            NotificationHelper.notifyTaskCompleted(context, taskId, mediaInfo.title.take(40), published.mediaStoreUri, mime)
            ExtractionLogger.log(
                "YT-DLP",
                "Saved ${published.fileName} (${formatFileSize(published.fileSize)})${if (isIncognito) " [incognito]" else ""}"
            )
            Result.success(entity)
        } catch (ce: CancellationException) {
            NotificationHelper.cancelTaskProgress(context, taskId)
            throw ce
        } catch (e: Exception) {
            NotificationHelper.cancelTaskProgress(context, taskId)
            ExtractionLogger.log("YT-DLP", "Download failed: ${e.message}")
            Result.failure(mapYtDlpError(e.message.orEmpty()))
        } finally {
            if (!shouldPreserveTempDir()) {
                try { tempDir.deleteRecursively() } catch (_: Exception) {}
            }
        }
    }

    private fun pickFinalMediaFile(tempDir: File, isAudio: Boolean): File? =
        Companion.pickFinalMediaFile(tempDir, isAudio)

    private fun detectPhaseFromLine(line: String): String? =
        Companion.detectPhaseFromLine(line)

    private fun isRetryableYouTubeError(msg: String): Boolean =
        Companion.isRetryableYouTubeError(msg)

    fun cancel(taskId: String) {
        try {
            YoutubeDL.getInstance().destroyProcessById(taskId)
        } catch (_: Exception) {}
        NotificationHelper.cancelTaskProgress(context, taskId)
    }

    /**
     * Silently updates the bundled yt-dlp binary in the background at most once per 24 hours
     * (or immediately when the bundled binary is older than the current year, e.g. 2025.11.12).
     */
    suspend fun autoUpdateIfStale(): Result<String>? = withContext(Dispatchers.IO) {
        if (!awaitYtDlpReady()) return@withContext null
        val lastCheckMs = runCatching { userPrefsRepository.lastYtDlpAutoUpdateMs.first() }.getOrDefault(0L)
        val nowMs = System.currentTimeMillis()
        val currentVersion = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
        val staleVersion = isVersionStale(currentVersion)
        val dueByTime = (nowMs - lastCheckMs) >= AUTO_UPDATE_INTERVAL_MS

        if (!staleVersion && !dueByTime) {
            return@withContext null
        }

        if (activeExecutions.get() > 0) {
            ExtractionLogger.log("YT-DLP", "Deferring background auto-update while engine is busy")
            return@withContext null
        }

        ExtractionLogger.log("YT-DLP", "Background auto-update starting (current=${currentVersion ?: "bundled"}, stale=$staleVersion)")
        val result = updateEngine(channelName = null)
        if (result.isSuccess) {
            runCatching { userPrefsRepository.setLastYtDlpAutoUpdateMs(nowMs) }
        }
        result
    }

    suspend fun updateEngine(channelName: String? = null): Result<String> = withContext(Dispatchers.IO) {
        awaitYtDlpReady()
        updateMutex.withLock {
            // Briefly wait for any in-flight YoutubeDL execution to finish before replacing binary on disk
            var waitedMs = 0L
            while (activeExecutions.get() > 0 && waitedMs < 10_000L) {
                delay(250L)
                waitedMs += 250L
            }
            try {
                val resolvedChannel = (channelName ?: userPrefsRepository.getDownloadPrefsSnapshot().ytDlpChannel).uppercase()
                val channel = when (resolvedChannel) {
                    "NIGHTLY" -> YoutubeDL.UpdateChannel.NIGHTLY
                    "MASTER" -> YoutubeDL.UpdateChannel.MASTER
                    else -> YoutubeDL.UpdateChannel.STABLE
                }
                val status = YoutubeDL.getInstance().updateYoutubeDL(context, channel)
                val version = try { YoutubeDL.getInstance().version(context) } catch (_: Throwable) { null }
                runCatching { userPrefsRepository.setLastYtDlpAutoUpdateMs(System.currentTimeMillis()) }
                val verSuffix = if (!version.isNullOrBlank()) " ($version)" else ""
                val msg = when (status) {
                    YoutubeDL.UpdateStatus.DONE -> "yt-dlp updated on $resolvedChannel$verSuffix"
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "yt-dlp is up to date on $resolvedChannel$verSuffix"
                    else -> "yt-dlp checked on $resolvedChannel$verSuffix"
                }
                ExtractionLogger.log("YT-DLP", msg)
                Result.success(msg)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                ExtractionLogger.log("YT-DLP", "Update failed: ${e.message}")
                Result.failure(e)
            }
        }
    }

    private fun sanitizeFileName(raw: String, maxLen: Int): String = FormatUtils.sanitizeFileName(raw, maxLen)

    private fun mapYtDlpError(msg: String): CustomThrowable =
        CustomThrowable(AppErrorMapper.fromMessage(msg))

    companion object {
        const val FETCH_PROCESS_ID = "stow_fetch"
        const val PREFETCH_PROCESS_ID = "stow_prefetch"
        private const val AUTO_UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L
        private val TRACKING_QUERY_PARAMS = setOf(
            "si", "igsh", "igshid", "feature", "pp", "s", "t", "ref", "ref_src", "ref_url",
            "utm_source", "utm_medium", "utm_campaign", "utm_content", "utm_term", "fbclid", "gclid"
        )

        /**
         * Strips tracking parameters (`si=`, `igsh=`, `utm_*`, etc.) while keeping identity params (`v=`, `list=`)
         * so identical URLs copied from different apps hit the instant in-memory metadata cache.
         */
        fun normalizeCacheKey(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            val qIdx = trimmed.indexOf('?')
            if (qIdx < 0) return trimmed.trimEnd('/')
            val base = trimmed.substring(0, qIdx).trimEnd('/')
            val query = trimmed.substring(qIdx + 1)
            val kept = query.split('&')
                .filter { part ->
                    val key = part.substringBefore('=').lowercase()
                    key.isNotBlank() && key !in TRACKING_QUERY_PARAMS
                }
                .sorted()
            return if (kept.isEmpty()) base else "$base?${kept.joinToString("&")}"
        }

        internal fun isVersionStale(version: String?, currentYear: Int = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)): Boolean {
            val trimmed = version?.trim().orEmpty()
            if (trimmed.isBlank() || trimmed.equals("bundled", ignoreCase = true)) return true
            val year = trimmed.substringBefore('.').toIntOrNull() ?: return true
            return year < currentYear
        }

        internal fun isRetryableYouTubeError(msg: String): Boolean {
            return msg.contains("403", ignoreCase = true) ||
                msg.contains("Sign in to confirm", ignoreCase = true) ||
                msg.contains("not a bot", ignoreCase = true) ||
                msg.contains("JavaScript runtime", ignoreCase = true) ||
                msg.contains("n challenge", ignoreCase = true) ||
                msg.contains("nsig", ignoreCase = true) ||
                msg.contains("Only images are available", ignoreCase = true) ||
                msg.contains("Requested format is not available", ignoreCase = true) ||
                msg.contains("older than 90 days", ignoreCase = true) ||
                msg.contains("SABR", ignoreCase = true) ||
                msg.contains("PO Token", ignoreCase = true)
        }
        private val AUDIO_EXTS = setOf("mp3", "m4a", "opus", "ogg", "wav", "flac", "aac")
        private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov")
        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif")
        private val IGNORED_TEMP_EXTS = setOf("part", "ytdl", "srt", "vtt", "lrc", "json", "txt", "temp")
        private val FRAGMENT_FILE_REGEX = Regex("""\.f\d+\.[a-z0-9]+$""", RegexOption.IGNORE_CASE)
        private val SHARED_JSON = Json { ignoreUnknownKeys = true; isLenient = true }

        internal fun extractJsonObject(rawStdout: String): JsonObject {
            val start = rawStdout.indexOf('{')
            val end = rawStdout.lastIndexOf('}')
            if (start < 0 || end <= start) {
                throw IllegalStateException("No valid JSON output from yt-dlp")
            }
            return SHARED_JSON.parseToJsonElement(rawStdout.substring(start, end + 1)).jsonObject
        }

        internal fun parsePlaylistInfoJson(rawStdout: String, sourceUrl: String): StowPlaylistInfo {
            val jsonObj = extractJsonObject(rawStdout)
            val title = jsonObj["title"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { "Playlist" }
            val uploader = jsonObj["uploader"]?.jsonPrimitive?.content?.trim().orEmpty()
            val rawEntries = jsonObj["entries"]?.jsonArray.orEmpty()
            val entries = rawEntries.mapNotNull { el ->
                val obj = el.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content.orEmpty()
                val entryUrl = obj["url"]?.jsonPrimitive?.content?.takeIf { it.startsWith("http") }
                    ?: obj["webpage_url"]?.jsonPrimitive?.content?.takeIf { it.startsWith("http") }
                    ?: if (id.isNotBlank() && FormatUtils.isYouTubeUrl(sourceUrl)) "https://www.youtube.com/watch?v=$id" else null
                if (entryUrl == null) return@mapNotNull null
                val entryTitle = obj["title"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { id.ifBlank { "Item" } }
                val dur = obj["duration"]?.jsonPrimitive?.doubleOrNull?.toInt()
                    ?: obj["duration"]?.jsonPrimitive?.intOrNull
                    ?: 0
                val up = obj["uploader"]?.jsonPrimitive?.content?.trim().orEmpty()
                StowPlaylistEntry(
                    id = id.ifBlank { entryUrl.hashCode().toString() },
                    title = entryTitle,
                    url = entryUrl,
                    durationSec = dur,
                    uploader = up
                )
            }
            return StowPlaylistInfo(title = title, uploader = uploader, sourceUrl = sourceUrl, entries = entries)
        }

        internal fun parseMediaInfoJson(
            rawStdout: String,
            sourceUrl: String,
            alreadyInLibrary: Boolean = false,
            infoJsonPath: String? = null
        ): StowMediaInfo {
            val jsonObj = extractJsonObject(rawStdout)
            val resolvedId = jsonObj["id"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() }
                ?: sourceUrl.hashCode().toString()

            val rawFormats = jsonObj["formats"]?.jsonArray.orEmpty().mapNotNull {
                runCatching { it.jsonObject }.getOrNull()
            }

            val isPureAudioTrack = rawFormats.isNotEmpty() && rawFormats.all { fmt ->
                val vcodec = fmt["vcodec"]?.jsonPrimitive?.content?.lowercase()
                vcodec == "none"
            }

            val allHeights = rawFormats
                .filter { fmt ->
                    val h = fmt["height"]?.jsonPrimitive?.intOrNull ?: 0
                    val vcodec = fmt["vcodec"]?.jsonPrimitive?.content ?: "none"
                    h >= 240 && vcodec != "none"
                }
                .groupBy { it["height"]?.jsonPrimitive?.intOrNull ?: 0 }
                .entries
                .sortedByDescending { it.key }

            val preferredBuckets = listOf(2160, 1440, 1080, 720, 480, 360)
            val selectedHeights = if (allHeights.size <= 6) {
                allHeights
            } else {
                val picked = preferredBuckets.mapNotNull { target ->
                    allHeights.firstOrNull { it.key == target }
                }
                if (picked.size >= 3) picked else allHeights.take(6)
            }

            val videoOptions = mutableListOf<StowFormatOption>()
            val mkvOptions = mutableListOf<StowFormatOption>()
            if (selectedHeights.isEmpty() && !isPureAudioTrack) {
                videoOptions.add(
                    StowFormatOption(
                        id = "best_mp4",
                        label = "Best Quality · MP4",
                        sizeLabel = "Auto",
                        formatSelector = "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best",
                        isAudio = false,
                        container = "mp4"
                    )
                )
                mkvOptions.add(
                    StowFormatOption(
                        id = "best_mkv",
                        label = "Best Native · MKV",
                        sizeLabel = "Auto",
                        formatSelector = "bestvideo+bestaudio/best",
                        isAudio = false,
                        container = "mkv"
                    )
                )
            } else {
                selectedHeights.forEach { (height, group) ->
                    val sizeBytes = group.maxOfOrNull { fmt ->
                        val exact = fmt["filesize"]?.jsonPrimitive?.longOrNull ?: 0L
                        val approx = fmt["filesize_approx"]?.jsonPrimitive?.longOrNull ?: 0L
                        if (exact > 0L) exact else approx
                    } ?: 0L
                    val baseBadge = when {
                        height >= 2160 -> "4K (${height}p)"
                        height >= 1440 -> "2K (${height}p)"
                        else -> "${height}p"
                    }
                    val sizeText = if (sizeBytes > 0) formatFileSize(sizeBytes) else "Auto"
                    videoOptions.add(
                        StowFormatOption(
                            id = "v_$height",
                            label = "$baseBadge · MP4",
                            sizeLabel = sizeText,
                            formatSelector = "bestvideo[height<=$height][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=$height]+bestaudio/best[height<=$height]/best",
                            isAudio = false,
                            container = "mp4"
                        )
                    )
                    mkvOptions.add(
                        StowFormatOption(
                            id = "v_mkv_$height",
                            label = "$baseBadge · MKV (VP9/AV1)",
                            sizeLabel = sizeText,
                            formatSelector = "bestvideo[height<=$height]+bestaudio/best[height<=$height]/best",
                            isAudio = false,
                            container = "mkv"
                        )
                    )
                }
            }

            val audioOptions = listOf(
                StowFormatOption(
                    id = "a_m4a",
                    label = "Audio · M4A (Original)",
                    sizeLabel = "Fast",
                    formatSelector = "bestaudio[ext=m4a]/bestaudio",
                    isAudio = true,
                    audioExt = "m4a"
                ),
                StowFormatOption(
                    id = "a_opus",
                    label = "Audio · OPUS (Best)",
                    sizeLabel = "Smallest",
                    formatSelector = "bestaudio[ext=webm]/bestaudio",
                    isAudio = true,
                    audioExt = "opus"
                ),
                StowFormatOption(
                    id = "a_mp3",
                    label = "Audio · MP3 (320 kbps)",
                    sizeLabel = "Universal",
                    formatSelector = "bestaudio/best",
                    isAudio = true,
                    audioExt = "mp3"
                ),
                StowFormatOption(
                    id = "a_flac",
                    label = "Audio · FLAC (Lossless)",
                    sizeLabel = "Hi-Fi",
                    formatSelector = "bestaudio/best",
                    isAudio = true,
                    audioExt = "flac"
                )
            )

            val cleanTitle = jsonObj["title"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() }
                ?: "Untitled Media"
            val creator = jsonObj["uploader"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() }
                ?: jsonObj["channel"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() }
                ?: jsonObj["extractor"]?.jsonPrimitive?.content?.trim()
                ?: ""
            val platform = jsonObj["extractor_key"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() }
                ?: jsonObj["extractor"]?.jsonPrimitive?.content?.trim()
                ?: "Web"
            val durationSec = jsonObj["duration"]?.jsonPrimitive?.doubleOrNull?.toInt()
                ?: jsonObj["duration"]?.jsonPrimitive?.intOrNull
                ?: 0
            val thumbnailUrl = jsonObj["thumbnail"]?.jsonPrimitive?.content?.trim()?.takeIf { it.startsWith("http") }
            val webpageUrl = jsonObj["webpage_url"]?.jsonPrimitive?.content?.trim()?.takeIf { it.startsWith("http") }
                ?: sourceUrl
            val description = jsonObj["description"]?.jsonPrimitive?.content
            val isLive = jsonObj["is_live"]?.jsonPrimitive?.booleanOrNull == true ||
                jsonObj["live_status"]?.jsonPrimitive?.content.equals("is_live", ignoreCase = true)

            return StowMediaInfo(
                id = resolvedId,
                title = cleanTitle,
                creator = creator,
                platform = platform,
                durationSec = durationSec,
                thumbnailUrl = thumbnailUrl,
                sourceUrl = webpageUrl,
                description = description,
                videoFormats = videoOptions,
                audioFormats = audioOptions,
                alreadyInLibrary = alreadyInLibrary,
                infoJsonPath = infoJsonPath,
                isLive = isLive,
                mkvVideoFormats = mkvOptions
            )
        }

        internal fun subtitleOnlyFormat(lang: String = "en"): StowFormatOption = StowFormatOption(
            id = "sub_only_$lang",
            label = "Subtitles Only · SRT ($lang)",
            sizeLabel = "Text",
            formatSelector = "best",
            isAudio = false,
            isSubtitleOnly = true
        )

        internal fun thumbnailOnlyFormat(): StowFormatOption = StowFormatOption(
            id = "thumb_only",
            label = "Thumbnail Only · JPG",
            sizeLabel = "Cover",
            formatSelector = "best",
            isAudio = false,
            isThumbnailOnly = true
        )

        fun buildOutputFileName(
            template: String,
            namingPattern: String,
            title: String,
            creator: String,
            platform: String,
            id: String,
            ext: String,
            dateStr: String = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        ): String {
            val safeTitle = FormatUtils.sanitizeFileName(title, maxLen = 60).ifBlank { id }
            val safeCreator = FormatUtils.sanitizeFileName(creator, maxLen = 28)
            val safePlatform = FormatUtils.sanitizeFileName(platform, maxLen = 20).ifBlank { "Web" }
            val safeId = FormatUtils.sanitizeFileName(id, maxLen = 24).ifBlank { "media" }

            val activeTemplate = when {
                template.isNotBlank() && template != "{title}" -> template
                namingPattern == "CREATOR_DATE" && safeCreator.isNotBlank() -> "{creator}_{title}"
                else -> "Stow_{title}"
            }

            val expanded = activeTemplate
                .replace("{title}", safeTitle, ignoreCase = true)
                .replace("{creator}", safeCreator.ifBlank { safePlatform }, ignoreCase = true)
                .replace("{platform}", safePlatform, ignoreCase = true)
                .replace("{date}", dateStr, ignoreCase = true)
                .replace("{id}", safeId, ignoreCase = true)

            val cleaned = FormatUtils.sanitizeFileName(expanded, maxLen = 96).ifBlank { "Stow_$safeId" }
            return "$cleaned.$ext"
        }

        fun resolveAlbumPath(
            baseAlbum: String,
            platform: String,
            sortByPlatformSubfolder: Boolean
        ): String {
            val cleanBase = FormatUtils.sanitizeFileName(baseAlbum, maxLen = 40).ifBlank { "Stow" }
            if (!sortByPlatformSubfolder) return cleanBase
            val sub = when {
                platform.contains("youtube", ignoreCase = true) -> "YouTube"
                platform.contains("instagram", ignoreCase = true) -> "Instagram"
                platform.contains("tiktok", ignoreCase = true) -> "TikTok"
                platform.contains("twitter", ignoreCase = true) || platform.equals("x", ignoreCase = true) -> "X"
                platform.contains("reddit", ignoreCase = true) -> "Reddit"
                platform.contains("soundcloud", ignoreCase = true) -> "SoundCloud"
                platform.contains("facebook", ignoreCase = true) -> "Facebook"
                platform.contains("twitch", ignoreCase = true) -> "Twitch"
                platform.contains("pinterest", ignoreCase = true) -> "Pinterest"
                platform.contains("threads", ignoreCase = true) -> "Threads"
                else -> FormatUtils.sanitizeFileName(platform, maxLen = 24).ifBlank { "Web" }
            }
            return "$cleanBase/$sub"
        }

        fun resolveFormatForPreset(info: StowMediaInfo, preset: DownloadPreset): StowFormatOption {
            val base = when (preset.mode.uppercase(Locale.US)) {
                "AUDIO_MP3" -> info.audioFormats.firstOrNull { it.audioExt == "mp3" } ?: info.audioFormats.first()
                "AUDIO_M4A" -> info.audioFormats.firstOrNull { it.audioExt == "m4a" } ?: info.audioFormats.first()
                "AUDIO_OPUS" -> info.audioFormats.firstOrNull { it.audioExt == "opus" } ?: info.audioFormats.first()
                "AUDIO_FLAC" -> info.audioFormats.firstOrNull { it.audioExt == "flac" } ?: info.audioFormats.first()
                "VIDEO_720" -> {
                    val pool = if (preset.container.equals("MKV", true) && info.mkvVideoFormats.isNotEmpty()) info.mkvVideoFormats else info.videoFormats
                    pool.firstOrNull { it.id.endsWith("_720") } ?: pool.lastOrNull() ?: info.audioFormats.first()
                }
                "VIDEO_1080" -> {
                    val pool = if (preset.container.equals("MKV", true) && info.mkvVideoFormats.isNotEmpty()) info.mkvVideoFormats else info.videoFormats
                    pool.firstOrNull { it.id.endsWith("_1080") } ?: pool.firstOrNull() ?: info.audioFormats.first()
                }
                else -> {
                    val pool = if (preset.container.equals("MKV", true) && info.mkvVideoFormats.isNotEmpty()) info.mkvVideoFormats else info.videoFormats
                    pool.firstOrNull() ?: info.audioFormats.first()
                }
            }
            return base.copy(
                sponsorBlockOverride = if (preset.sponsorBlock) true else null,
                extraArgsOverride = preset.extraArgs
            )
        }

        internal fun pickSubtitleFile(tempDir: File): File? {
            return tempDir.listFiles()
                ?.filter { it.isFile && it.length() > 0L && it.extension.lowercase() in setOf("srt", "vtt", "ass") }
                ?.maxByOrNull { it.length() }
        }

        internal fun pickImageFile(tempDir: File): File? {
            return tempDir.listFiles()
                ?.filter { it.isFile && it.length() > 0L && it.extension.lowercase() in IMAGE_EXTS }
                ?.maxByOrNull { it.length() }
        }

        internal fun classifyOutputMediaType(ext: String, isAudioFormat: Boolean): MediaType {
            val lower = ext.lowercase()
            return when {
                isAudioFormat || lower in AUDIO_EXTS -> MediaType.AUDIO
                lower in IMAGE_EXTS -> MediaType.IMAGE
                else -> MediaType.VIDEO
            }
        }

        internal fun pickFinalMediaFile(tempDir: File, isAudio: Boolean): File? {
            val candidates = tempDir.listFiles()
                ?.filter { file ->
                    if (!file.isFile || file.length() <= 0L) return@filter false
                    val ext = file.extension.lowercase()
                    ext !in IGNORED_TEMP_EXTS && !file.name.endsWith(".part") && !file.name.endsWith(".ytdl")
                }
                .orEmpty()
            if (candidates.isEmpty()) return null

            val preferredExts = if (isAudio) AUDIO_EXTS else VIDEO_EXTS
            val nonFragments = candidates.filterNot { FRAGMENT_FILE_REGEX.containsMatchIn(it.name) }
            val pool = nonFragments.ifEmpty { candidates }
            return pool.filter { it.extension.lowercase() in preferredExts }.maxByOrNull { it.length() }
                ?: pool.maxByOrNull { it.length() }
        }

        internal fun detectPhaseFromLine(line: String): String? {
            return when {
                line.contains("[Merger]", ignoreCase = true) -> "Merging video & audio (FFmpeg)..."
                line.contains("[ExtractAudio]", ignoreCase = true) -> "Converting audio (FFmpeg)..."
                line.contains("[EmbedThumbnail]", ignoreCase = true) -> "Embedding cover art..."
                line.contains("[EmbedSubtitle]", ignoreCase = true) -> "Embedding subtitles..."
                line.contains("[SponsorBlock]", ignoreCase = true) -> "Trimming sponsor segments..."
                line.contains("[Fixup", ignoreCase = true) -> "Finalizing container..."
                line.contains("[download] Destination:", ignoreCase = true) -> ""
                else -> null
            }
        }

        /**
         * Only treat explicit playlist URLs as playlists (avoid slow flat-playlist scans on YouTube watch+Mix links).
         */
        fun isPlaylistUrl(url: String): Boolean {
            val lower = url.lowercase()
            return lower.contains("/playlist?") ||
                (lower.contains("soundcloud.com/") && lower.contains("/sets/")) ||
                (lower.contains("instagram.com/") && lower.contains("/stories/highlights/"))
        }

        fun buildTrimSection(start: String, end: String): String? {
            val s = start.trim()
            val e = end.trim()
            if (s.isBlank() && e.isBlank()) return null
            val from = s.ifBlank { "0:00" }
            val to = e.ifBlank { "inf" }
            return "*$from-$to"
        }

        private val BLOCKED_EXTRA_FLAGS = setOf(
            "--exec",
            "--exec-before-download",
            "--config-locations",
            "--config-location",
            "--batch-file",
            "-a",
            "--cookies",
            "--cookies-from-browser",
            "--paths",
            "-p",
            "-o",
            "--output",
            "--load-info-json",
            "--write-info-json",
            "--plugin-dirs",
            "--use-postprocessor",
            "--netrc-location",
            "--print-to-file",
            "--dump-pages",
            "--no-check-certificates",
            "--no-check-certificate"
        )

        private val NEGATIVE_VALUE_REGEX = Regex("""^-\d+(?::\d+)*(?:-\d*)?$""")

        fun parseExtraArgs(raw: String): List<Pair<String, String?>> {
            val tokens = Regex("""[^\s"']+|"([^"]*)"|'([^']*)'""")
                .findAll(raw.trim())
                .map { m ->
                    m.groupValues[1].ifEmpty { m.groupValues[2].ifEmpty { m.value } }
                }
                .toList()
            val result = mutableListOf<Pair<String, String?>>()
            var i = 0
            while (i < tokens.size) {
                val tok = tokens[i]
                if (tok.startsWith("-")) {
                    // Handle --flag=value inline syntax as well as --flag value
                    val eqIdx = tok.indexOf('=')
                    val flagName = if (eqIdx > 0) tok.substring(0, eqIdx) else tok
                    val inlineVal = if (eqIdx > 0) tok.substring(eqIdx + 1) else null
                    val isBlocked = flagName.lowercase() in BLOCKED_EXTRA_FLAGS
                    if (inlineVal != null) {
                        if (!isBlocked) result.add(flagName to inlineVal)
                        i += 1
                    } else {
                        val next = tokens.getOrNull(i + 1)
                        val nextIsValue = next != null && (!next.startsWith("-") || NEGATIVE_VALUE_REGEX.matches(next))
                        if (nextIsValue) {
                            if (!isBlocked) result.add(flagName to next)
                            i += 2
                        } else {
                            if (!isBlocked) result.add(flagName to null)
                            i += 1
                        }
                    }
                } else {
                    i += 1
                }
            }
            return result
        }

        fun pickPreferredFormat(info: StowMediaInfo, qualityPref: String): StowFormatOption {
            val videos = info.videoFormats
            if (videos.isEmpty()) return info.audioFormats.first()
            if (qualityPref.equals("DATA_SAVER", ignoreCase = true)) {
                return videos.firstOrNull { it.id == "v_720" }
                    ?: videos.firstOrNull { it.id == "v_480" }
                    ?: videos.last()
            }
            return videos.first()
        }

        fun formatFileSize(bytes: Long): String = FormatUtils.formatBytes(bytes)
    }
}
