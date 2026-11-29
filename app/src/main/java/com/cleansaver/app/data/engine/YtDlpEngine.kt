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
import com.cleansaver.app.domain.repository.UserPrefsRepository
import com.cleansaver.app.util.ExtractionLogger
import com.cleansaver.app.util.NotificationHelper
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
    val alreadyInLibrary: Boolean = false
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

    private val cacheDir: File
        get() = File(context.cacheDir, "ytdlp_cache").apply { mkdirs() }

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
                if (f.name.startsWith("stow_dl_") || f.name == "ytdlp_cache" || f.name.startsWith("cs_")) {
                    freed += f.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                    f.deleteRecursively()
                }
            }
            ExtractionLogger.log("YT-DLP", "Cleared engine cache (${formatFileSize(freed)})")
        } catch (_: Exception) {}
        freed
    }

    suspend fun getQualityPreference(): String = withContext(Dispatchers.IO) {
        userPrefsRepository.qualityPreference.first()
    }

    suspend fun getEngineVersion(): String = withContext(Dispatchers.IO) {
        awaitEngineReady()
        try {
            YoutubeDL.getInstance().version(context) ?: "bundled"
        } catch (_: Throwable) {
            "bundled"
        }
    }

    suspend fun awaitEngineReady(timeoutMs: Long = 25_000L): Boolean {
        return withTimeoutOrNull(timeoutMs) {
            CleanSaverApplication.engineReady.await()
        } ?: false
    }

    private fun isYouTubeUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("youtube.com") || lower.contains("youtu.be") || lower.contains("music.youtube.com")
    }

    private suspend fun applyCommonOptions(request: YoutubeDLRequest, url: String) {
        request.addOption("--cache-dir", cacheDir.absolutePath)
        request.addOption("--no-check-certificates")
        if (isYouTubeUrl(url)) {
            // Resilient YouTube client fallback when JS runtime / PO token restricts web client
            request.addOption("--extractor-args", "youtube:player_client=android_vr,web_safari,web")
        }
        val useCookies = userPrefsRepository.cookiesEnabled.first()
        if (useCookies && hasCookies()) {
            request.addOption("--cookies", cookiesFile.absolutePath)
        }
    }

    suspend fun isAlreadyDownloaded(mediaId: String, isAudio: Boolean): Boolean = withContext(Dispatchers.IO) {
        val existing = downloadedMediaDao.findExisting(mediaId, 0) ?: return@withContext false
        val expectedType = if (isAudio) MediaType.AUDIO.name else MediaType.VIDEO.name
        if (existing.mediaType != expectedType) return@withContext false
        try {
            context.contentResolver.openAssetFileDescriptor(android.net.Uri.parse(existing.mediaStoreUri), "r")?.use { }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchPlaylistInfo(url: String): Result<StowPlaylistInfo> = withContext(Dispatchers.IO) {
        if (!awaitEngineReady()) {
            return@withContext Result.failure(CustomThrowable(AppError.EngineNotReady))
        }
        try {
            ExtractionLogger.log("YT-DLP", "Fetching playlist: $url")
            val request = YoutubeDLRequest(url).apply {
                addOption("--flat-playlist")
                addOption("--dump-single-json")
                addOption("--playlist-end", "50")
                applyCommonOptions(this, url)
            }
            val response = YoutubeDL.getInstance().execute(request)
            val rawOut = response.out.orEmpty().trim()
            val jsonObj = Json { ignoreUnknownKeys = true; isLenient = true }.parseToJsonElement(rawOut).jsonObject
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
                val dur = obj["duration"]?.jsonPrimitive?.intOrNull ?: 0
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
        if (!awaitEngineReady()) {
            return@withContext Result.failure(CustomThrowable(AppError.EngineNotReady))
        }
        try {
            ExtractionLogger.log("YT-DLP", "Fetching info: $url")
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                applyCommonOptions(this, url)
            }
            val info = YoutubeDL.getInstance().getInfo(request)

            val rawFormats = info.formats.orEmpty()
            val allHeights = rawFormats
                .filter { (it.height ?: 0) >= 240 && it.vcodec != "none" }
                .groupBy { it.height ?: 0 }
                .entries
                .sortedByDescending { it.key }

            // Preserve both high (up to 4K) and data-saver resolutions (720p/480p/360p)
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
                    val bestInHeight = group.maxByOrNull { it.fileSize.coerceAtLeast(it.fileSizeApproximate) }
                    val sizeBytes = bestInHeight?.let {
                        if (it.fileSize > 0) it.fileSize else it.fileSizeApproximate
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

            val cleanTitle = info.title?.trim()?.takeIf { it.isNotBlank() } ?: "Untitled Media"
            val creator = info.uploader?.trim()?.takeIf { it.isNotBlank() }
                ?: info.extractor?.trim()
                ?: ""
            val platform = info.extractorKey?.trim()?.takeIf { it.isNotBlank() }
                ?: info.extractor?.trim()
                ?: "Web"

            val resolvedId = info.id ?: url.hashCode().toString()
            val alreadySaved = downloadedMediaDao.findExisting(resolvedId, 0) != null

            val mediaInfo = StowMediaInfo(
                id = resolvedId,
                title = cleanTitle,
                creator = creator,
                platform = platform,
                durationSec = info.duration,
                thumbnailUrl = info.thumbnail,
                sourceUrl = info.webpageUrl ?: url,
                description = info.description,
                videoFormats = videoOptions,
                audioFormats = audioOptions,
                alreadyInLibrary = alreadySaved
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
        onProgress: (percent: Int, speed: String, etaSec: Long) -> Unit
    ): Result<DownloadedMediaEntity> = withContext(Dispatchers.IO) {
        if (!awaitEngineReady()) {
            return@withContext Result.failure(CustomThrowable(AppError.EngineNotReady))
        }
        val wifiOnly = userPrefsRepository.wifiOnlyDownloads.first()
        if (wifiOnly && !mediaStoreWriter.isOnWifi()) {
            return@withContext Result.failure(CustomThrowable(AppError.WifiOnlyBlocked))
        }

        // Guard against running out of storage mid-download (cache + MediaStore copy needs headroom)
        if (context.cacheDir.usableSpace < 50L * 1024L * 1024L) {
            return@withContext Result.failure(CustomThrowable(AppError.InsufficientStorage))
        }

        val albumName = userPrefsRepository.customAlbumName.first().ifBlank { "Stow" }
        val namingPattern = userPrefsRepository.fileNamingPattern.first()
        val sponsorBlock = userPrefsRepository.sponsorBlockEnabled.first()
        val subLang = userPrefsRepository.subtitleLang.first().ifBlank { "en" }
        val includeAutoSubs = userPrefsRepository.includeAutoSubtitles.first()
        val useAria2c = userPrefsRepository.useAria2c.first()
        val globalIncognito = userPrefsRepository.incognitoMode.first()
        val customOutputTreeUri = userPrefsRepository.customOutputTreeUri.first()
        val speedLimitKbps = userPrefsRepository.speedLimitKbps.first()
        val customArgs = userPrefsRepository.customYtDlpArgs.first()
        val isIncognito = incognito || globalIncognito

        val tempDir = File(context.cacheDir, "stow_dl_$taskId").apply { mkdirs() }

        try {
            val request = YoutubeDLRequest(mediaInfo.sourceUrl).apply {
                addOption("-o", "${tempDir.absolutePath}/media.%(ext)s")
                addOption("--no-mtime")
                addOption("--no-playlist")
                addOption("--concurrent-fragments", "4")
                addOption("--embed-chapters")
                applyCommonOptions(this, mediaInfo.sourceUrl)

                if (speedLimitKbps > 0) {
                    addOption("-r", "${speedLimitKbps}K")
                }

                if (!format.trimSection.isNullOrBlank()) {
                    addOption("--download-sections", format.trimSection)
                    addOption("--force-keyframes-at-cuts")
                }

                // Apply user-configured custom yt-dlp flags (power users)
                parseExtraArgs(customArgs).forEach { (flag, value) ->
                    if (value != null) addOption(flag, value) else addOption(flag)
                }

                // Use Aria2c for non-YouTube hosts only (YouTube frequently 403s multi-connection aria2c)
                if (useAria2c && CleanSaverApplication.isAria2cReady.get() && !isYouTubeUrl(mediaInfo.sourceUrl)) {
                    addOption("--downloader", "libaria2c.so")
                    addOption("--external-downloader-args", "aria2c:\"--summary-interval=1 -x 4 -s 4 -k 1M\"")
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

                if (embedThumbnail) {
                    addOption("--embed-thumbnail")
                    addOption("--add-metadata")
                }

                if (sponsorBlock) {
                    addOption("--sponsorblock-remove", "sponsor")
                }

                if (embedSubtitles && !format.isAudio) {
                    addOption("--write-subs")
                    if (includeAutoSubs) {
                        addOption("--write-auto-subs")
                    }
                    addOption("--embed-subs")
                    addOption("--convert-subs", "srt")
                    val langSpec = if (subLang.equals("all", ignoreCase = true)) "all" else "$subLang.*"
                    addOption("--sub-langs", langSpec)
                }
            }

            ExtractionLogger.log("YT-DLP", "Downloading ${mediaInfo.title} [${format.label}]")
            YoutubeDL.getInstance().execute(request, taskId) { progress, etaInSeconds, line ->
                val pct = progress.toInt().coerceIn(0, 100)
                val speed = speedRegex.find(line)?.groupValues?.getOrNull(1) ?: ""
                onProgress(pct, speed, etaInSeconds)
                NotificationHelper.notifyTaskProgress(context, taskId, mediaInfo.title.take(36), pct, speed)
            }

            val outputFile = tempDir.listFiles()
                ?.filter { it.isFile && it.length() > 0 && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                ?.maxByOrNull { it.length() }
                ?: throw IllegalStateException("Download completed but no media file was produced")

            val ext = outputFile.extension.lowercase().ifBlank { if (format.isAudio) format.audioExt else "mp4" }
            val mediaType = when {
                format.isAudio || ext in setOf("mp3", "m4a", "opus", "ogg", "wav", "flac") -> MediaType.AUDIO
                ext in setOf("jpg", "jpeg", "png", "webp") -> MediaType.IMAGE
                else -> MediaType.VIDEO
            }

            // Preserve Unicode titles (Hindi, Tamil, Arabic, Japanese, etc.), strip only filesystem-illegal chars
            val safeTitle = sanitizeFileName(mediaInfo.title, maxLen = 60).ifBlank { mediaInfo.id }
            val displayFileName = if (namingPattern == "CREATOR_DATE" && mediaInfo.creator.isNotBlank()) {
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
                    albumName = albumName,
                    customOutputTreeUri = customOutputTreeUri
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

    fun cancel(taskId: String) {
        try {
            YoutubeDL.getInstance().destroyProcessById(taskId)
        } catch (_: Exception) {}
        NotificationHelper.cancelTaskProgress(context, taskId)
    }

    suspend fun updateEngine(channelName: String? = null): Result<String> = withContext(Dispatchers.IO) {
        awaitEngineReady()
        try {
            val resolvedChannel = (channelName ?: userPrefsRepository.ytDlpChannel.first()).uppercase()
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
        fun isPlaylistUrl(url: String): Boolean {
            val lower = url.lowercase()
            return lower.contains("/playlist?") ||
                lower.contains("&list=") ||
                lower.contains("?list=") ||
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
