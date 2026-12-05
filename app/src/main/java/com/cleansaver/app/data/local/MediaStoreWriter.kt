package com.cleansaver.app.data.local

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.cleansaver.app.core.config.AppConfig
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.CustomThrowable
import com.cleansaver.app.domain.model.MediaCandidate
import com.cleansaver.app.domain.model.MediaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class SavedFileMeta(val mediaStoreUri: String, val fileName: String, val fileSize: Long)

data class SaveOptions(
    val wifiOnly: Boolean = false,
    val fileNamingPattern: String = "DEFAULT", // "DEFAULT" | "CREATOR_DATE"
    val filenameTemplate: String = "{title}",
    val albumName: String = "Stow",
    val customOutputTreeUri: String = ""
)

class MediaStoreWriter(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private const val CDN_USER_AGENT = AppConfig.MOBILE_BROWSER_USER_AGENT

        internal fun detectImageExtension(url: String, contentType: String? = null): Pair<String, String> {
            val ct = contentType.orEmpty().lowercase(Locale.US)
            val cleanUrl = url.substringBefore('?').lowercase(Locale.US)
            return when {
                ct.contains("image/gif") || cleanUrl.endsWith(".gif") -> "gif" to "image/gif"
                ct.contains("image/png") || cleanUrl.endsWith(".png") -> "png" to "image/png"
                ct.contains("image/webp") || cleanUrl.endsWith(".webp") -> "webp" to "image/webp"
                else -> "jpg" to "image/jpeg"
            }
        }

        internal fun refererForUrl(url: String): String? {
            val lower = url.lowercase(Locale.US)
            return when {
                lower.contains("cdninstagram.com") || lower.contains("instagram.com") || lower.contains("fbcdn.net") ->
                    "https://www.instagram.com/"
                lower.contains("tiktokcdn") || lower.contains("tiktok.com") ->
                    "https://www.tiktok.com/"
                lower.contains("pinimg.com") || lower.contains("pinterest.com") ->
                    "https://www.pinterest.com/"
                else -> null
            }
        }

        fun buildFileName(
            candidate: MediaCandidate,
            pattern: String,
            template: String = "{title}",
            extOverride: String? = null
        ): String {
            val extension = extOverride ?: when (candidate.mediaType) {
                MediaType.VIDEO -> "mp4"
                MediaType.IMAGE -> detectImageExtension(candidate.downloadUrl).first
                MediaType.AUDIO -> "m4a"
            }
            val creator = candidate.creatorHandle
                ?.replace(Regex("[^A-Za-z0-9._-]"), "")
                ?.take(24)
                ?.takeIf { it.isNotBlank() }
                ?: candidate.platform.displayName
            val date = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val titlePart = FormatUtils.sanitizeFileName(
                candidate.caption?.take(40).orEmpty().ifBlank { "${candidate.shortcode}_${candidate.slideIndex}" },
                48
            ).ifBlank { "${candidate.shortcode}_${candidate.slideIndex}" }
            val slideSuffix = if (candidate.slideIndex > 0) "_${candidate.slideIndex}" else ""

            if (template.isNotBlank() && template != "{title}") {
                val base = when (template.uppercase(Locale.US)) {
                    "CREATOR_TITLE" -> "${creator}_${titlePart}$slideSuffix"
                    "DATE_TITLE" -> "${date}_${titlePart}$slideSuffix"
                    "SITE_CREATOR" -> "${candidate.platform.displayName}_${creator}_${candidate.shortcode}$slideSuffix"
                    else -> "Stow_${candidate.shortcode}_${candidate.slideIndex}"
                }
                return "${FormatUtils.sanitizeFileName(base, 72)}.$extension"
            }
            if (pattern == "CREATOR_DATE") {
                return "${creator}_${date}_${candidate.shortcode}_${candidate.slideIndex}.$extension"
            }
            return "Stow_${candidate.shortcode}_${candidate.slideIndex}.$extension"
        }
    }

    fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun isCharging(): Boolean {
        return try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged != 0
        } catch (_: Exception) {
            true
        }
    }

    suspend fun publishLocalFile(
        sourceFile: File,
        fileName: String,
        mediaType: MediaType,
        options: SaveOptions = SaveOptions()
    ): Result<SavedFileMeta> = withContext(Dispatchers.IO) {
        val album = options.albumName.ifBlank { "Stow" }
        val lowerName = fileName.lowercase(Locale.US)
        val isSubtitleDoc = lowerName.endsWith(".srt") || lowerName.endsWith(".vtt") || lowerName.endsWith(".ass")
        val (collection, relativePath, mimeType) = when {
            isSubtitleDoc -> Triple(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "Download/$album",
                if (lowerName.endsWith(".vtt")) "text/vtt" else "text/plain"
            )
            mediaType == MediaType.VIDEO -> Triple(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                "Movies/$album",
                when {
                    lowerName.endsWith(".mkv") -> "video/x-matroska"
                    lowerName.endsWith(".webm") -> "video/webm"
                    lowerName.endsWith(".mov") -> "video/quicktime"
                    else -> "video/mp4"
                }
            )
            mediaType == MediaType.AUDIO -> Triple(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                "Music/$album",
                when {
                    lowerName.endsWith(".mp3") -> "audio/mpeg"
                    lowerName.endsWith(".opus") -> "audio/opus"
                    lowerName.endsWith(".ogg") -> "audio/ogg"
                    lowerName.endsWith(".flac") -> "audio/flac"
                    lowerName.endsWith(".wav") -> "audio/wav"
                    else -> "audio/mp4"
                }
            )
            else -> Triple(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                "Pictures/$album",
                when {
                    lowerName.endsWith(".png") -> "image/png"
                    lowerName.endsWith(".webp") -> "image/webp"
                    lowerName.endsWith(".gif") -> "image/gif"
                    else -> "image/jpeg"
                }
            )
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val resolver = context.contentResolver

        // If user selected a custom SAF output folder (e.g. SD card), try writing there first
        if (options.customOutputTreeUri.isNotBlank()) {
            var createdUri: Uri? = null
            try {
                val treeUri = Uri.parse(options.customOutputTreeUri)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri,
                    DocumentsContract.getTreeDocumentId(treeUri)
                )
                createdUri = DocumentsContract.createDocument(resolver, parentDocUri, mimeType, fileName)
                if (createdUri != null) {
                    FileInputStream(sourceFile).use { input ->
                        resolver.openOutputStream(createdUri)?.use { output ->
                            val buf = ByteArray(128 * 1024)
                            var r: Int
                            while (input.read(buf).also { r = it } != -1) {
                                currentCoroutineContext().ensureActive()
                                output.write(buf, 0, r)
                            }
                            output.flush()
                        } ?: throw IllegalStateException("Failed to open SAF output stream")
                    }
                    return@withContext Result.success(SavedFileMeta(createdUri.toString(), fileName, sourceFile.length()))
                }
            } catch (ce: CancellationException) {
                createdUri?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
                throw ce
            } catch (_: Exception) {
                createdUri?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
                // Fall back gracefully to MediaStore if SAF grant was revoked or SD card unmounted
            }
        }

        val pendingUri = resolver.insert(collection, values)
            ?: return@withContext Result.failure(IllegalStateException("Failed to create MediaStore entry"))

        try {
            FileInputStream(sourceFile).use { input ->
                resolver.openOutputStream(pendingUri)?.use { output ->
                    input.copyTo(output, bufferSize = 256 * 1024)
                } ?: throw IllegalStateException("Failed to open output stream")
            }
            resolver.update(
                pendingUri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null
            )
            Result.success(SavedFileMeta(pendingUri.toString(), fileName, sourceFile.length()))
        } catch (e: Throwable) {
            try { resolver.delete(pendingUri, null, null) } catch (_: Exception) {}
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    suspend fun downloadToGallery(
        candidate: MediaCandidate,
        options: SaveOptions = SaveOptions(),
        onProgress: (bytesRead: Long, totalBytes: Long, percent: Int) -> Unit
    ): Result<SavedFileMeta> = withContext(Dispatchers.IO) {
        if (options.wifiOnly && !isOnWifi()) {
            return@withContext Result.failure(CustomThrowable(AppError.WifiOnlyBlocked))
        }

        if (candidate.mediaType == MediaType.AUDIO) {
            return@withContext downloadAndExtractAudio(candidate, options, onProgress)
        }

        if (candidate.mediaType == MediaType.VIDEO && !candidate.audioUrl.isNullOrBlank()) {
            return@withContext downloadAndMuxDashVideo(candidate, options, onProgress)
        }

        val isVideo = candidate.mediaType == MediaType.VIDEO
        val contentResolver = context.contentResolver
        var pendingUri: Uri? = null
        val tempSafFile = if (options.customOutputTreeUri.isNotBlank()) {
            File(context.cacheDir, "cs_dl_${UUID.randomUUID().toString().take(8)}.tmp")
        } else null

        try {
            val reqBuilder = Request.Builder()
                .url(candidate.downloadUrl)
                .header("User-Agent", CDN_USER_AGENT)
            refererForUrl(candidate.downloadUrl)?.let { reqBuilder.header("Referer", it) }
            val request = reqBuilder.build()

            okHttpClient.newCall(request).execute().use { response ->
                currentCoroutineContext().ensureActive()
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP server returned error code: ${response.code}")
                }

                val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.US)
                if (isVideo && (contentType.startsWith("image/") || contentType.startsWith("text/html"))) {
                    throw IllegalStateException("Expected video stream but received $contentType")
                }

                val (ext, mimeType) = if (isVideo) {
                    "mp4" to "video/mp4"
                } else {
                    detectImageExtension(candidate.downloadUrl, contentType)
                }
                val fileName = buildFileName(candidate, options.fileNamingPattern, options.filenameTemplate, ext)
                val body = response.body ?: throw IllegalStateException("Response body is null")
                val totalBytes = body.contentLength()
                val buffer = ByteArray(16384)
                var bytesReadTotal = 0L
                var lastReportedPercent = -1

                if (tempSafFile != null) {
                    body.byteStream().use { input ->
                        FileOutputStream(tempSafFile).use { output ->
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                currentCoroutineContext().ensureActive()
                                output.write(buffer, 0, read)
                                bytesReadTotal += read
                                if (totalBytes > 0) {
                                    val percent = ((bytesReadTotal * 100) / totalBytes).toInt().coerceIn(0, 100)
                                    if (percent != lastReportedPercent) {
                                        lastReportedPercent = percent
                                        onProgress(bytesReadTotal, totalBytes, percent)
                                    }
                                } else if (bytesReadTotal % (64 * 1024) < 16384) {
                                    onProgress(bytesReadTotal, -1L, 0)
                                }
                            }
                            output.flush()
                        }
                    }
                    return@withContext publishLocalFile(tempSafFile, fileName, candidate.mediaType, options)
                }

                val collection: Uri = if (isVideo) {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                val album = options.albumName.ifBlank { "Stow" }
                val relativePath = if (isVideo) "Movies/$album" else "Pictures/$album"
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                pendingUri = contentResolver.insert(collection, contentValues)
                    ?: throw IllegalStateException("Failed to create MediaStore entry")

                // Write and CLOSE outputStream BEFORE marking IS_PENDING = 0 (required for Android 11-15 FUSE)
                body.byteStream().use { input ->
                    contentResolver.openOutputStream(pendingUri!!)?.use { output ->
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            currentCoroutineContext().ensureActive()
                            output.write(buffer, 0, read)
                            bytesReadTotal += read

                            if (totalBytes > 0) {
                                val percent = ((bytesReadTotal * 100) / totalBytes).toInt().coerceIn(0, 100)
                                if (percent != lastReportedPercent) {
                                    lastReportedPercent = percent
                                    onProgress(bytesReadTotal, totalBytes, percent)
                                }
                            } else if (bytesReadTotal % (64 * 1024) < 16384) {
                                onProgress(bytesReadTotal, -1L, 0)
                            }
                        }
                        output.flush()
                    } ?: throw IllegalStateException("Failed to open output stream for URI: $pendingUri")
                }

                val publishValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                contentResolver.update(pendingUri!!, publishValues, null, null)

                Result.success(SavedFileMeta(pendingUri.toString(), fileName, bytesReadTotal))
            }
        } catch (e: Throwable) {
            pendingUri?.let { try { contentResolver.delete(it, null, null) } catch (_: Exception) {} }
            if (e is CancellationException) throw e
            Result.failure(e)
        } finally {
            tempSafFile?.let { runCatching { it.delete() } }
        }
    }

    private suspend fun downloadAndExtractAudio(
        candidate: MediaCandidate,
        options: SaveOptions,
        onProgress: (bytesRead: Long, totalBytes: Long, percent: Int) -> Unit
    ): Result<SavedFileMeta> {
        val uid = UUID.randomUUID().toString().take(8)
        val tempMp4 = File(context.cacheDir, "cs_tmp_$uid.mp4")
        val tempM4a = File(context.cacheDir, "cs_tmp_$uid.m4a")

        return try {
            val reqBuilder = Request.Builder()
                .url(candidate.downloadUrl)
                .header("User-Agent", CDN_USER_AGENT)
            refererForUrl(candidate.downloadUrl)?.let { reqBuilder.header("Referer", it) }
            val request = reqBuilder.build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP server returned error code: ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Response body is null")
                val totalBytes = body.contentLength()
                val buffer = ByteArray(16384)
                var bytesReadTotal = 0L
                var lastPercent = -1

                body.byteStream().use { input ->
                    FileOutputStream(tempMp4).use { output ->
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            currentCoroutineContext().ensureActive()
                            output.write(buffer, 0, read)
                            bytesReadTotal += read
                            if (totalBytes > 0) {
                                val percent = ((bytesReadTotal * 85) / totalBytes).toInt().coerceIn(0, 85)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(bytesReadTotal, totalBytes, percent)
                                }
                            }
                        }
                    }
                }
            }

            currentCoroutineContext().ensureActive()
            val extracted = AudioTrackExtractor.extractAudioToM4a(tempMp4, tempM4a)
            if (!extracted) {
                throw IllegalStateException("No compatible audio track found in video")
            }
            onProgress(tempM4a.length(), tempM4a.length(), 95)

            val fileName = buildFileName(candidate, options.fileNamingPattern, options.filenameTemplate, "m4a")
            val published = publishLocalFile(tempM4a, fileName, MediaType.AUDIO, options)
            if (published.isSuccess) {
                onProgress(tempM4a.length(), tempM4a.length(), 100)
            }
            published
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            Result.failure(e)
        } finally {
            try { tempMp4.delete() } catch (_: Exception) {}
            try { tempM4a.delete() } catch (_: Exception) {}
        }
    }

    private suspend fun downloadAndMuxDashVideo(
        candidate: MediaCandidate,
        options: SaveOptions,
        onProgress: (bytesRead: Long, totalBytes: Long, percent: Int) -> Unit
    ): Result<SavedFileMeta> {
        val uid = UUID.randomUUID().toString().take(8)
        val tempVideo = File(context.cacheDir, "cs_vid_$uid.mp4")
        val tempAudio = File(context.cacheDir, "cs_aud_$uid.mp4")
        val tempMuxed = File(context.cacheDir, "cs_mux_$uid.mp4")

        return try {
            // 1. Download video stream (0..75%)
            val vidReq = Request.Builder().url(candidate.downloadUrl).header("User-Agent", CDN_USER_AGENT).build()
            okHttpClient.newCall(vidReq).execute().use { response ->
                if (!response.isSuccessful) throw IllegalStateException("Video HTTP ${response.code}")
                val body = response.body ?: throw IllegalStateException("Empty video body")
                val total = body.contentLength()
                val buf = ByteArray(16384)
                var readTotal = 0L
                var lastPct = -1
                body.byteStream().use { input ->
                    FileOutputStream(tempVideo).use { out ->
                        var r: Int
                        while (input.read(buf).also { r = it } != -1) {
                            currentCoroutineContext().ensureActive()
                            out.write(buf, 0, r)
                            readTotal += r
                            if (total > 0) {
                                val pct = ((readTotal * 75) / total).toInt().coerceIn(0, 75)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(readTotal, total, pct)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Download companion audio stream (best-effort; some Reddit videos are silent)
            var hasAudio = false
            val audioUrls = listOfNotNull(
                candidate.audioUrl,
                candidate.audioUrl?.replace("DASH_AUDIO_128.mp4", "DASH_audio.mp4")
            ).distinct()
            for (aUrl in audioUrls) {
                currentCoroutineContext().ensureActive()
                try {
                    val audReq = Request.Builder().url(aUrl).header("User-Agent", CDN_USER_AGENT).build()
                    okHttpClient.newCall(audReq).execute().use { resp ->
                        if (resp.isSuccessful && resp.body != null) {
                            resp.body!!.byteStream().use { input ->
                                FileOutputStream(tempAudio).use { out -> input.copyTo(out) }
                            }
                            if (tempAudio.length() > 0) hasAudio = true
                        }
                    }
                    if (hasAudio) break
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {}
            }
            onProgress(tempVideo.length(), tempVideo.length(), 88)

            // 3. Mux video + audio via native MediaMuxer, or fall back to video-only
            val finalFile = if (hasAudio && AudioTrackExtractor.muxVideoAndAudio(tempVideo, tempAudio, tempMuxed)) {
                tempMuxed
            } else {
                tempVideo
            }

            val fileName = buildFileName(candidate, options.fileNamingPattern, options.filenameTemplate, "mp4")
            val published = publishLocalFile(finalFile, fileName, MediaType.VIDEO, options)
            if (published.isSuccess) {
                onProgress(finalFile.length(), finalFile.length(), 100)
            }
            published
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            Result.failure(e)
        } finally {
            try { tempVideo.delete() } catch (_: Exception) {}
            try { tempAudio.delete() } catch (_: Exception) {}
            try { tempMuxed.delete() } catch (_: Exception) {}
        }
    }
}
