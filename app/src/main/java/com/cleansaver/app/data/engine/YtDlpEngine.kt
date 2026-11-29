package com.cleansaver.app.data.engine

import android.content.Context
import com.cleansaver.app.CleanSaverApplication
import com.cleansaver.app.data.local.DownloadedMediaDao
import com.cleansaver.app.data.local.DownloadedMediaEntity
import com.cleansaver.app.data.local.MediaStoreWriter
import com.cleansaver.app.data.local.SaveOptions
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.CustomThrowable
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.domain.repository.DownloadPrefsSnapshot
import com.cleansaver.app.domain.repository.UserPrefsRepository
import com.cleansaver.app.util.ExtractionLogger
import com.cleansaver.app.util.NotificationHelper
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File

@Serializable
data class StowFormatOption(
    val id: String,
    val label: String,          // e.g. "1080p · MP4"
    val sizeLabel: String,      // e.g. "28.4 MB" or "Auto"
    val formatSelector: String, // yt-dlp -f selector
    val isAudio: Boolean,
    val audioExt: String = "m4a",
    val trimSection: String? = null // e.g. "*0:10-1:30"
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
    val infoJsonPath: String? = null
) {
    fun formattedDuration(): String {
        if (durationSec <= 0) return ""
        val hours = durationSec / 3600
        val mins = (durationSec % 3600) / 60
        val secs = durationSec % 60
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format("%d:%02d", mins, secs)
        }
    }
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
    private val speedRegex = Regex("""(\d+(?:\.\d+)?\s*[KMG]i?B/s)""", RegexOption.IGNORE_CASE)
    private val illegalFsChars = Regex("""[\\/:*?"<>|\r\n\t]""")
    private val fragmentFileRegex = Regex("""\.f\d+\.[a-z0-9]+$""", RegexOption.IGNORE_CASE)
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    private val cacheDir: File
        get() = File(context.cacheDir, "ytdlp_cache").apply { mkdirs() }

    private val infoCacheDir: File
        get() = File(context.cacheDir, "ytdlp_info").apply { mkdirs() }

    private val cookiesFile: File
        get() = File(context.filesDir, "cookies.txt")

    fun hasCookies(): Boolean = cookiesFile.exists() && cookiesFile.length() > 16L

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

    fun clearCookies() {
        try {
            if (cookiesFile.exists()) cookiesFile.delete()
            ExtractionLogger.log("YT-DLP", "Deleted local cookies.txt")
        } catch (_: Exception) {}
    }

    suspend fun clearEngineCache(): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        try {
            context.cacheDir.listFiles()?.forEach { f ->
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
        return withTimeoutOrNull(timeoutMs) {
            CleanSaverApplication.ytDlpReady.await()
        } ?: false
    }

    suspend fun awaitFfmpegReady(timeoutMs: Long = 25_000L): Boolean {
        return withTimeoutOrNull(timeoutMs) {
            CleanSaverApplication.ffmpegReady.await()
        } ?: false
    }

    fun cancelFetch() {
        try {
            YoutubeDL.getInstance().destroyProcessById(FETCH_PROCESS_ID)
        } catch (_: Exception) {}
    }

    private fun isYouTubeUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("youtube.com") || lower.contains("youtu.be") || lower.contains("music.youtube.com")
    }

    private fun applyCommonOptions(
        request: YoutubeDLRequest,
        url: String,
        prefs: DownloadPrefsSnapshot,
        useFallbackYouTubeClient: Boolean = false
    ) {
        request.addOption("--cache-dir", cacheDir.absolutePath)
        request.addOption("--no-check-certificates")
        if (useFallbackYouTubeClient && isYouTubeUrl(url)) {
            request.addOption("--extractor-args", "youtube:player_client=android_vr,tv_embedded")
        }
        if (prefs.cookiesEnabled && hasCookies()) {
            request.addOption("--cookies", cookiesFile.absolutePath)
        }
    }

    private fun extractJsonObject(rawStdout: String): JsonObject {
        val start = rawStdout.indexOf('{')
        val end = rawStdout.lastIndexOf('}')
        if (start < 0 || end <= start) {
            throw IllegalStateException("No valid JSON output from yt-dlp")
        }
        return jsonParser.parseToJsonElement(rawStdout.substring(start, end + 1)).jsonObject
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
                addOption("--playlist-end", "50")
                applyCommonOptions(this, url, prefs)
            }
            val response = YoutubeDL.getInstance().execute(request, FETCH_PROCESS_ID)
            val jsonObj = extractJsonObject(response.out.orEmpty())
            val title = jsonObj["title"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { "Playlist" }
            val uploader = jsonObj["uploader"]?.jsonPrimitive?.content?.trim().orEmpty()
            val rawEntries = jsonObj["entries"]?.jsonArray.orEmpty()
            val entries = rawEntries.mapNotNull { el ->
                val obj = el.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content.orEmpty()
                val entryUrl = obj["url"]?.jsonPrimitive?.content?.takeIf { it.startsWith("http") }
                    ?: obj["webpage_url"]?.jsonPrimitive?.content?.takeIf { it.startsWith("http") }
                    ?: if (id.isNotBlank() && isYouTubeUrl(url)) "https://www.youtube.com/watch?v=$id" else null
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
            if (entries.isEmpty()) {
                return@withContext Result.failure(CustomThrowable(AppError.PostNotFound))
            }
            ExtractionLogger.log("YT-DLP", "Playlist resolved: $title (${entries.size} items)")
            Result.success(StowPlaylistInfo(title = title, uploader = uploader, sourceUrl = url, entries = entries))
        } catch (e: Exception) {
            ExtractionLogger.log("YT-DLP", "Playlist fetch error: ${e.message}")
            Result.failure(mapYtDlpError(e.message.orEmpty()))
        }
    }

    suspend fun fetchMediaInfo(url: String): Result<StowMediaInfo> = withContext(Dispatchers.IO) {
        if (!awaitYtDlpReady()) {
            return@withContext Result.failure(CustomThrowable(AppError.EngineNotReady))
        }
        val prefs = userPrefsRepository.getDownloadPrefsSnapshot()

        suspend fun runDump(useFallbackClient: Boolean): String {
            val request = YoutubeDLRequest(url).apply {
                addOption("--dump-single-json")
                addOption("--no-playlist")
                addOption("--no-warnings")
                applyCommonOptions(this, url, prefs, useFallbackYouTubeClient = useFallbackClient)
            }
            val resp = YoutubeDL.getInstance().execute(request, FETCH_PROCESS_ID)
            return resp.out.orEmpty()
        }

        try {
            ExtractionLogger.log("YT-DLP", "Fetching info: $url")
            val rawOut = try {
                runDump(useFallbackClient = false)
            } catch (firstErr: Exception) {
                val msg = firstErr.message.orEmpty()
                if (isYouTubeUrl(url) && isRetryableYouTubeError(msg)) {
                    ExtractionLogger.log("YT-DLP", "Retrying YouTube fetch with fallback client...")
                    runDump(useFallbackClient = true)
                } else {
                    throw firstErr
                }
            }

            val jsonObj = extractJsonObject(rawOut)
            val resolvedId = jsonObj["id"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() }
                ?: url.hashCode().toString()

            // Persist info JSON to cache so download() skips the slow second extraction via --load-info-json!
            val safeId = resolvedId.replace(illegalFsChars, "_").take(40)
            val savedJsonFile = File(infoCacheDir, "info_${safeId}.json")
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

            val rawFormats = jsonObj["formats"]?.jsonArray.orEmpty().mapNotNull {
                runCatching { it.jsonObject }.getOrNull()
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
            if (selectedHeights.isEmpty()) {
                videoOptions.add(
                    StowFormatOption(
                        id = "best_mp4",
                        label = "Best Quality · MP4",
                        sizeLabel = "Auto",
                        formatSelector = "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best",
                        isAudio = false
                    )
                )
            } else {
                selectedHeights.forEach { (height, group) ->
                    val sizeBytes = group.maxOfOrNull { fmt ->
                        val exact = fmt["filesize"]?.jsonPrimitive?.longOrNull ?: 0L
                        val approx = fmt["filesize_approx"]?.jsonPrimitive?.longOrNull ?: 0L
                        if (exact > 0L) exact else approx
                    } ?: 0L
                    val badge = when {
                        height >= 2160 -> "4K (${height}p) · MP4"
                        height >= 1440 -> "2K (${height}p) · MP4"
                        else -> "${height}p · MP4"
                    }
                    videoOptions.add(
                        StowFormatOption(
                            id = "v_$height",
                            label = badge,
                            sizeLabel = if (sizeBytes > 0) formatFileSize(sizeBytes) else "Auto",
                            formatSelector = "bestvideo[height<=$height][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=$height]+bestaudio/best[height<=$height]/best",
                            isAudio = false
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
                ?: url
            val description = jsonObj["description"]?.jsonPrimitive?.content
            val alreadySaved = downloadedMediaDao.findExisting(resolvedId, 0) != null

            val mediaInfo = StowMediaInfo(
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
                alreadyInLibrary = alreadySaved,
                infoJsonPath = infoJsonPath
            )
            ExtractionLogger.log("YT-DLP", "Resolved: ${mediaInfo.title} ($platform, ${videoOptions.size} video opts)")
            Result.success(mediaInfo)
        } catch (e: Exception) {
            ExtractionLogger.log("YT-DLP", "Fetch error: ${e.message}")
            Result.failure(mapYtDlpError(e.message.orEmpty()))
        }
    }

    suspend fun download(
        taskId: String,
        mediaInfo: StowMediaInfo,
        format: StowFormatOption,
        embedSubtitles: Boolean,
        embedThumbnail: Boolean,
        incognito: Boolean = false,
        onProgress: (percent: Int, speed: String, etaSec: Long, phase: String) -> Unit
    ): Result<DownloadedMediaEntity> = withContext(Dispatchers.IO) {
        if (!awaitYtDlpReady()) {
            return@withContext Result.failure(CustomThrowable(AppError.EngineNotReady))
        }
        awaitFfmpegReady()

        val prefs = userPrefsRepository.getDownloadPrefsSnapshot()
        if (prefs.wifiOnly && !mediaStoreWriter.isOnWifi()) {
            return@withContext Result.failure(CustomThrowable(AppError.WifiOnlyBlocked))
        }
        if (context.cacheDir.usableSpace < 50L * 1024L * 1024L) {
            return@withContext Result.failure(CustomThrowable(AppError.InsufficientStorage))
        }

        val isIncognito = incognito || prefs.incognitoMode
        val tempDir = File(context.cacheDir, "stow_dl_$taskId").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        fun buildRequest(
            useCachedInfoJson: Boolean,
            allowThumbnailEmbed: Boolean,
            useFallbackYouTubeClient: Boolean
        ): YoutubeDLRequest {
            val infoFile = mediaInfo.infoJsonPath?.let { File(it) }
            val canUseInfoJson = useCachedInfoJson &&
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
                addOption("--concurrent-fragments", "4")
                if (isYouTubeUrl(mediaInfo.sourceUrl) && !format.isAudio) {
                    addOption("--embed-chapters")
                }
                applyCommonOptions(this, mediaInfo.sourceUrl, prefs, useFallbackYouTubeClient)

                if (prefs.speedLimitKbps > 0) {
                    addOption("-r", "${prefs.speedLimitKbps}K")
                }

                if (!format.trimSection.isNullOrBlank()) {
                    addOption("--download-sections", format.trimSection)
                    addOption("--force-keyframes-at-cuts")
                }

                parseExtraArgs(prefs.customYtDlpArgs).forEach { (flag, value) ->
                    if (value != null) addOption(flag, value) else addOption(flag)
                }

                // Opt-in Aria2c for non-YouTube hosts only — NO inner quotes (ProcessBuilder has no shell!)
                if (prefs.useAria2c &&
                    CleanSaverApplication.isAria2cReady.get() &&
                    !isYouTubeUrl(mediaInfo.sourceUrl) &&
                    !mediaInfo.sourceUrl.contains(".m3u8", ignoreCase = true)
                ) {
                    addOption("--downloader", "libaria2c.so")
                    addOption("--external-downloader-args", "aria2c:--summary-interval=1 -x 4 -s 4 -k 1M")
                }

                if (format.isAudio) {
                    addOption("-f", format.formatSelector)
                    addOption("-x")
                    addOption("--audio-format", format.audioExt)
                    val qualityArg = if (format.audioExt == "mp3") "320K" else "0"
                    addOption("--audio-quality", qualityArg)
                } else {
                    addOption("-f", format.formatSelector)
                    addOption("--merge-output-format", "mp4")
                }

                if (allowThumbnailEmbed) {
                    addOption("--embed-thumbnail")
                    addOption("--add-metadata")
                }

                if (prefs.sponsorBlock && isYouTubeUrl(mediaInfo.sourceUrl)) {
                    addOption("--sponsorblock-remove", "sponsor")
                }

                if (embedSubtitles && !format.isAudio) {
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
            } catch (firstErr: Exception) {
                val msg = firstErr.message.orEmpty()
                val postProcFailed = embedThumbnail && (
                    msg.contains("Postprocessing", ignoreCase = true) ||
                        msg.contains("EmbedThumbnail", ignoreCase = true) ||
                        msg.contains("AtomicParsley", ignoreCase = true) ||
                        msg.contains("mutagen", ignoreCase = true)
                    )
                val cachedJsonExpired = !mediaInfo.infoJsonPath.isNullOrBlank() && (
                    msg.contains("403", ignoreCase = true) ||
                        msg.contains("HTTP Error", ignoreCase = true) ||
                        msg.contains("load-info-json", ignoreCase = true) ||
                        msg.contains("Unable to download", ignoreCase = true)
                    )
                val ytRetryable = isYouTubeUrl(mediaInfo.sourceUrl) && isRetryableYouTubeError(msg)

                if (postProcFailed || cachedJsonExpired || ytRetryable) {
                    ExtractionLogger.log("YT-DLP", "Retrying download safely (postProc=$postProcFailed, freshFetch=$cachedJsonExpired, ytFallback=$ytRetryable)")
                    tempDir.listFiles()?.forEach { it.deleteRecursively() }
                    lastValidPercent = 0
                    currentPhase = ""
                    executeRequest(
                        buildRequest(
                            useCachedInfoJson = false,
                            allowThumbnailEmbed = if (postProcFailed) false else embedThumbnail,
                            useFallbackYouTubeClient = ytRetryable
                        )
                    )
                } else {
                    throw firstErr
                }
            }

            onProgress(100, "", 0L, "Saving to Gallery...")
            val outputFile = pickFinalMediaFile(tempDir, format.isAudio)
                ?: throw IllegalStateException("Download completed but no media file was produced")

            val ext = outputFile.extension.lowercase().ifBlank { if (format.isAudio) format.audioExt else "mp4" }
            val mediaType = when {
                format.isAudio || ext in AUDIO_EXTS -> MediaType.AUDIO
                ext in IMAGE_EXTS -> MediaType.IMAGE
                else -> MediaType.VIDEO
            }

            val safeTitle = sanitizeFileName(mediaInfo.title, maxLen = 60).ifBlank { mediaInfo.id }
            val displayFileName = if (prefs.namingPattern == "CREATOR_DATE" && mediaInfo.creator.isNotBlank()) {
                val creatorClean = sanitizeFileName(mediaInfo.creator, maxLen = 28)
                "${creatorClean}_${safeTitle}.$ext"
            } else {
                "Stow_${safeTitle}.$ext"
            }

            val published = mediaStoreWriter.publishLocalFile(
                sourceFile = outputFile,
                fileName = displayFileName,
                mediaType = mediaType,
                options = SaveOptions(
                    albumName = prefs.albumName,
                    customOutputTreeUri = prefs.customOutputTreeUri
                )
            ).getOrThrow()

            val entity = DownloadedMediaEntity(
                shortcode = mediaInfo.id,
                slideIndex = 0,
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
                downloadedMediaDao.upsert(entity)
            }

            val mime = when (mediaType) {
                MediaType.VIDEO -> "video/*"
                MediaType.AUDIO -> "audio/*"
                MediaType.IMAGE -> "image/*"
            }
            NotificationHelper.notifyTaskCompleted(context, taskId, mediaInfo.title.take(40), published.mediaStoreUri, mime)
            ExtractionLogger.log(
                "YT-DLP",
                "Saved ${published.fileName} (${formatFileSize(published.fileSize)})${if (isIncognito) " [incognito]" else ""}"
            )
            Result.success(entity)
        } catch (e: Exception) {
            NotificationHelper.cancelTaskProgress(context, taskId)
            ExtractionLogger.log("YT-DLP", "Download failed: ${e.message}")
            Result.failure(mapYtDlpError(e.message.orEmpty()))
        } finally {
            try { tempDir.deleteRecursively() } catch (_: Exception) {}
        }
    }

    private fun pickFinalMediaFile(tempDir: File, isAudio: Boolean): File? {
        val candidates = tempDir.listFiles()
            ?.filter { file ->
                if (!file.isFile || file.length() <= 0L) return@filter false
                val ext = file.extension.lowercase()
                ext !in IGNORED_TEMP_EXTS && !file.name.endsWith(".part") && !file.name.endsWith(".ytdl")
            }
            .orEmpty()
        if (candidates.isEmpty()) return null

        val preferredExts = if (isAudio) AUDIO_EXTS else VIDEO_EXTS
        val nonFragments = candidates.filterNot { fragmentFileRegex.containsMatchIn(it.name) }
        val pool = nonFragments.ifEmpty { candidates }
        return pool.filter { it.extension.lowercase() in preferredExts }.maxByOrNull { it.length() }
            ?: pool.maxByOrNull { it.length() }
    }

    private fun detectPhaseFromLine(line: String): String? {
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

    private fun isRetryableYouTubeError(msg: String): Boolean {
        return msg.contains("403", ignoreCase = true) ||
            msg.contains("Sign in to confirm", ignoreCase = true) ||
            msg.contains("not a bot", ignoreCase = true) ||
            msg.contains("JavaScript runtime", ignoreCase = true) ||
            msg.contains("SABR", ignoreCase = true) ||
            msg.contains("PO Token", ignoreCase = true)
    }

    fun cancel(taskId: String) {
        try {
            YoutubeDL.getInstance().destroyProcessById(taskId)
        } catch (_: Exception) {}
        NotificationHelper.cancelTaskProgress(context, taskId)
    }

    suspend fun updateEngine(channelName: String? = null): Result<String> = withContext(Dispatchers.IO) {
        awaitYtDlpReady()
        try {
            val resolvedChannel = (channelName ?: userPrefsRepository.getDownloadPrefsSnapshot().ytDlpChannel).uppercase()
            val channel = when (resolvedChannel) {
                "NIGHTLY" -> YoutubeDL.UpdateChannel.NIGHTLY
                "MASTER" -> YoutubeDL.UpdateChannel.MASTER
                else -> YoutubeDL.UpdateChannel.STABLE
            }
            val status = YoutubeDL.getInstance().updateYoutubeDL(context, channel)
            val version = try { YoutubeDL.getInstance().version(context) } catch (_: Throwable) { null }
            val verSuffix = if (!version.isNullOrBlank()) " ($version)" else ""
            val msg = when (status) {
                YoutubeDL.UpdateStatus.DONE -> "yt-dlp updated on $resolvedChannel$verSuffix"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "yt-dlp is up to date on $resolvedChannel$verSuffix"
                else -> "yt-dlp checked on $resolvedChannel$verSuffix"
            }
            ExtractionLogger.log("YT-DLP", msg)
            Result.success(msg)
        } catch (e: Exception) {
            ExtractionLogger.log("YT-DLP", "Update failed: ${e.message}")
            Result.failure(e)
        }
    }

    private fun sanitizeFileName(raw: String, maxLen: Int): String {
        return raw.replace(illegalFsChars, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(maxLen)
            .trimEnd('.', ' ')
    }

    private fun mapYtDlpError(msg: String): CustomThrowable {
        val error = when {
            msg.contains("Sign in to confirm you", ignoreCase = true) ||
                msg.contains("not a bot", ignoreCase = true) ||
                msg.contains("JavaScript runtime", ignoreCase = true) ||
                msg.contains("PO Token", ignoreCase = true) ->
                AppError.YouTubeBotCheck
            msg.contains("cookies", ignoreCase = true) ||
                msg.contains("age-restricted", ignoreCase = true) ||
                msg.contains("login required", ignoreCase = true) ||
                msg.contains("Log in to", ignoreCase = true) ->
                AppError.CookiesRequired
            msg.contains("Private video", ignoreCase = true) ||
                msg.contains("private account", ignoreCase = true) ->
                AppError.PrivateAccountNotSupported
            msg.contains("404", ignoreCase = true) ||
                msg.contains("not found", ignoreCase = true) ||
                msg.contains("unavailable", ignoreCase = true) ||
                msg.contains("has been removed", ignoreCase = true) ->
                AppError.PostNotFound
            msg.contains("429", ignoreCase = true) ||
                msg.contains("rate-limit", ignoreCase = true) ||
                msg.contains("Too Many Requests", ignoreCase = true) ->
                AppError.NetworkRateLimited
            msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("Failed to establish", ignoreCase = true) ||
                msg.contains("Temporary failure in name resolution", ignoreCase = true) ->
                AppError.NoInternet
            msg.contains("No space left", ignoreCase = true) ->
                AppError.InsufficientStorage
            else -> AppError.Unknown(msg.ifBlank { "Unable to fetch media info" })
        }
        return CustomThrowable(error)
    }

    companion object {
        const val FETCH_PROCESS_ID = "stow_fetch"
        private val AUDIO_EXTS = setOf("mp3", "m4a", "opus", "ogg", "wav", "flac", "aac")
        private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov")
        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp")
        private val IGNORED_TEMP_EXTS = setOf("part", "ytdl", "srt", "vtt", "lrc", "json", "txt", "temp")

        /**
         * Only treat explicit playlist URLs as playlists (avoid slow flat-playlist scans on YouTube watch+Mix links).
         */
        fun isPlaylistUrl(url: String): Boolean {
            val lower = url.lowercase()
            return lower.contains("/playlist?") ||
                (lower.contains("soundcloud.com/") && lower.contains("/sets/"))
        }

        fun buildTrimSection(start: String, end: String): String? {
            val s = start.trim()
            val e = end.trim()
            if (s.isBlank() && e.isBlank()) return null
            val from = s.ifBlank { "0:00" }
            val to = e.ifBlank { "inf" }
            return "*$from-$to"
        }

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
                    val next = tokens.getOrNull(i + 1)
                    if (next != null && !next.startsWith("-")) {
                        result.add(tok to next)
                        i += 2
                    } else {
                        result.add(tok to null)
                        i += 1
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

        fun formatFileSize(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format("%.0f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format("%.1f MB", mb)
            val gb = mb / 1024.0
            return String.format("%.2f GB", gb)
        }
    }
}
