package com.cleansaver.app.data.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.core.content.ContextCompat
import com.cleansaver.app.core.error.AppErrorMapper
import com.cleansaver.app.data.local.DownloadedMediaDao
import com.cleansaver.app.data.local.DownloadedMediaEntity
import com.cleansaver.app.data.local.MediaStoreWriter
import com.cleansaver.app.data.local.QueueTaskDao
import com.cleansaver.app.data.local.QueueTaskEntity
import com.cleansaver.app.data.local.SaveOptions
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.CustomThrowable
import com.cleansaver.app.domain.model.MediaCandidate
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.domain.repository.UserPrefsRepository
import com.cleansaver.app.service.StowDownloadService
import com.cleansaver.app.util.ExtractionLogger
import com.cleansaver.app.util.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class QueueTaskStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    WAITING_WIFI,
    WAITING_CHARGING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class QueueTask(
    val id: String = UUID.randomUUID().toString(),
    val mediaInfo: StowMediaInfo,
    val format: StowFormatOption,
    val embedSubtitles: Boolean = false,
    val embedThumbnail: Boolean = false,
    val incognito: Boolean = false,
    val status: QueueTaskStatus = QueueTaskStatus.QUEUED,
    val percent: Int = 0,
    val speed: String = "",
    val phase: String = "",
    val etaSec: Long = -1L,
    val savedUri: String? = null,
    val savedFileName: String? = null,
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val directCandidate: MediaCandidate? = null,
    val groupId: String? = null,
    val groupTitle: String? = null
)

class DownloadQueueManager(
    private val context: Context,
    private val ytDlpEngine: YtDlpEngine,
    private val queueTaskDao: QueueTaskDao,
    private val userPrefsRepository: UserPrefsRepository,
    private val json: Json,
    private val applicationScope: CoroutineScope,
    private val mediaStoreWriter: MediaStoreWriter? = null,
    private val downloadedMediaDao: DownloadedMediaDao? = null
) {
    private val dispatchMutex = Mutex()
    private val dbMutex = Mutex()
    private val runningTaskIds = mutableSetOf<String>()
    private val activeWorkerJobs = ConcurrentHashMap<String, Job>()
    private val taskRunTokens = ConcurrentHashMap<String, Long>()
    private val runTokenCounter = AtomicLong(0L)
    private val pausedTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val resumePartTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val autoRetryCounts = ConcurrentHashMap<String, Int>()
    private val permanentlyFailedNetTaskIds = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var maxConcurrency = 2
    private val lastUiUpdateMs = ConcurrentHashMap<String, Long>()

    private val _tasks = MutableStateFlow<List<QueueTask>>(emptyList())
    val tasks: StateFlow<List<QueueTask>> = _tasks.asStateFlow()

    init {
        restorePersistedQueue()
        observeConcurrencySetting()
        registerNetworkAutoResumeCallbacks()
        registerChargingAutoResumeReceiver()
    }

    private fun observeConcurrencySetting() {
        applicationScope.launch(Dispatchers.IO) {
            userPrefsRepository.concurrentDownloads.collect { count ->
                maxConcurrency = count.coerceIn(1, 4)
                dispatchQueuedTasks()
            }
        }
    }

    private fun registerNetworkAutoResumeCallbacks() {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            // 1. Auto-resume WAITING_WIFI when Wi-Fi connects
            val wifiRequest = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            cm.registerNetworkCallback(wifiRequest, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val waiting = _tasks.value.filter { it.status == QueueTaskStatus.WAITING_WIFI }
                    waiting.forEach { retry(it.id, allowForegroundStart = false) }
                }
            })

            // 2. Auto-resume transient NoInternet failures when any internet reconnects (stop after MAX_TRANSIENT_RETRIES)
            val netRequest = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(netRequest, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val transientFailed = _tasks.value.filter {
                        it.status == QueueTaskStatus.FAILED &&
                            it.id !in permanentlyFailedNetTaskIds &&
                            it.errorMessage?.contains("internet", ignoreCase = true) == true
                    }
                    transientFailed.forEach { resume(it.id, allowForegroundStart = false) }
                }
            })
        } catch (_: Exception) {}
    }

    private fun registerChargingAutoResumeReceiver() {
        try {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action == Intent.ACTION_POWER_CONNECTED) {
                        val waiting = _tasks.value.filter { it.status == QueueTaskStatus.WAITING_CHARGING }
                        waiting.forEach { retry(it.id, allowForegroundStart = false) }
                    }
                }
            }
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(Intent.ACTION_POWER_CONNECTED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: Exception) {}
    }

    private fun restorePersistedQueue() {
        applicationScope.launch(Dispatchers.IO) {
            try {
                maxConcurrency = userPrefsRepository.concurrentDownloads.first().coerceIn(1, 4)
                val rows = queueTaskDao.getAll()
                val restored = rows.mapNotNull { row ->
                    try {
                        val info = json.decodeFromString<StowMediaInfo>(row.mediaInfoJson)
                        val fmt = json.decodeFromString<StowFormatOption>(row.formatJson)
                        val parsedStatus = runCatching { QueueTaskStatus.valueOf(row.status) }
                            .getOrDefault(QueueTaskStatus.FAILED)
                        val safeStatus = if (parsedStatus == QueueTaskStatus.QUEUED || parsedStatus == QueueTaskStatus.DOWNLOADING) {
                            QueueTaskStatus.PAUSED
                        } else {
                            parsedStatus
                        }
                        val err = if (safeStatus == QueueTaskStatus.PAUSED && row.errorMessage.isNullOrBlank()) {
                            "Paused — tap Resume to continue"
                        } else {
                            row.errorMessage
                        }
                        val restoredCandidate = row.directCandidateJson?.let { raw ->
                            runCatching { json.decodeFromString<MediaCandidate>(raw) }.getOrNull()
                        }
                        QueueTask(
                            id = row.id,
                            mediaInfo = info,
                            format = fmt,
                            embedSubtitles = row.embedSubtitles,
                            embedThumbnail = row.embedThumbnail,
                            incognito = row.incognito,
                            status = safeStatus,
                            percent = row.percent,
                            savedUri = row.savedUri,
                            savedFileName = row.savedFileName,
                            errorMessage = err,
                            createdAtMs = row.createdAtMs,
                            directCandidate = restoredCandidate,
                            groupId = row.groupId,
                            groupTitle = row.groupTitle
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                if (restored.isNotEmpty()) {
                    _tasks.update { current ->
                        val existingIds = current.map { it.id }.toSet()
                        current + restored.filterNot { it.id in existingIds }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun persistTask(task: QueueTask) {
        applicationScope.launch(Dispatchers.IO) {
            dbMutex.withLock {
                try {
                    // Never resurrect a task that was already removed from the in-memory queue
                    if (_tasks.value.none { it.id == task.id }) return@withLock
                    queueTaskDao.upsert(
                        QueueTaskEntity(
                            id = task.id,
                            mediaInfoJson = json.encodeToString(task.mediaInfo),
                            formatJson = json.encodeToString(task.format),
                            embedSubtitles = task.embedSubtitles,
                            embedThumbnail = task.embedThumbnail,
                            incognito = task.incognito,
                            status = task.status.name,
                            percent = task.percent,
                            savedUri = task.savedUri,
                            savedFileName = task.savedFileName,
                            errorMessage = task.errorMessage,
                            createdAtMs = task.createdAtMs,
                            directCandidateJson = task.directCandidate?.let { json.encodeToString(it) },
                            groupId = task.groupId,
                            groupTitle = task.groupTitle
                        )
                    )
                } catch (_: Exception) {}
            }
        }
    }

    /**
     * Returns task IDs whose temp/partial directories must NOT be deleted when the user clears cache.
     */
    fun getProtectedCacheTaskIds(): Set<String> {
        return _tasks.value
            .filter {
                it.status == QueueTaskStatus.DOWNLOADING ||
                    it.status == QueueTaskStatus.PAUSED ||
                    it.status == QueueTaskStatus.QUEUED ||
                    it.status == QueueTaskStatus.WAITING_WIFI ||
                    it.status == QueueTaskStatus.WAITING_CHARGING
            }
            .map { it.id }
            .toSet()
    }

    fun enqueue(
        mediaInfo: StowMediaInfo,
        format: StowFormatOption,
        embedSubtitles: Boolean = false,
        embedThumbnail: Boolean = format.isAudio,
        incognito: Boolean = false,
        groupId: String? = null,
        groupTitle: String? = null
    ): QueueTask {
        val task = QueueTask(
            mediaInfo = mediaInfo,
            format = format,
            embedSubtitles = embedSubtitles,
            embedThumbnail = embedThumbnail,
            incognito = incognito,
            groupId = groupId,
            groupTitle = groupTitle
        )
        _tasks.update { listOf(task) + it }
        persistTask(task)
        StowDownloadService.start(context)
        dispatchQueuedTasks()
        return task
    }

    /**
     * Batch-enqueues multiple items (e.g. a playlist) with a single service start and single dispatch pass.
     */
    fun enqueueBatch(
        items: List<StowMediaInfo>,
        format: StowFormatOption,
        embedSubtitles: Boolean = false,
        embedThumbnail: Boolean = format.isAudio,
        incognito: Boolean = false,
        groupId: String? = null,
        groupTitle: String? = null
    ): List<QueueTask> {
        if (items.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val created = items.mapIndexed { idx, info ->
            QueueTask(
                mediaInfo = info,
                format = format,
                embedSubtitles = embedSubtitles,
                embedThumbnail = embedThumbnail,
                incognito = incognito,
                createdAtMs = now + idx,
                groupId = groupId,
                groupTitle = groupTitle
            )
        }
        _tasks.update { created.reversed() + it }
        created.forEach { persistTask(it) }
        StowDownloadService.start(context)
        dispatchQueuedTasks()
        return created
    }

    /**
     * Queues photo/carousel/gallery slides (Instagram carousels, Reddit galleries, TikTok slideshows,
     * X multi-photo posts) into the unified download queue with live progress & notifications.
     */
    fun enqueueCandidates(candidates: List<MediaCandidate>, incognito: Boolean = false): List<QueueTask> {
        if (candidates.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val first = candidates.first()
        val stackGroupId = if (candidates.size > 1) "stack_${first.shortcode}_$now" else null
        val stackTitle = if (candidates.size > 1) {
            first.caption?.take(42)?.takeIf { it.isNotBlank() }
                ?: "${first.platform.displayName} · ${first.shortcode}"
        } else null
        val created = candidates.mapIndexed { idx, candidate ->
            val slideLabel = if (candidates.size > 1) "Slide ${idx + 1}/${candidates.size}" else candidate.mediaType.name
            val mediaInfo = StowMediaInfo(
                id = "${candidate.shortcode}_${candidate.slideIndex}",
                title = candidate.caption?.take(60)?.takeIf { it.isNotBlank() }
                    ?: "${candidate.platform.displayName} ${candidate.shortcode} ($slideLabel)",
                creator = candidate.creatorHandle.orEmpty(),
                platform = candidate.platform.displayName,
                durationSec = 0,
                thumbnailUrl = candidate.thumbnailUrl ?: candidate.downloadUrl.takeIf { candidate.mediaType == MediaType.IMAGE },
                sourceUrl = candidate.sourceUrl.orEmpty(),
                description = candidate.caption,
                videoFormats = emptyList(),
                audioFormats = emptyList()
            )
            val format = StowFormatOption(
                id = "direct_${candidate.mediaType.name.lowercase()}",
                label = "$slideLabel · ${candidate.mediaType.name}",
                sizeLabel = "Direct",
                formatSelector = "best",
                isAudio = candidate.mediaType == MediaType.AUDIO
            )
            QueueTask(
                mediaInfo = mediaInfo,
                format = format,
                incognito = incognito,
                createdAtMs = now + idx,
                directCandidate = candidate,
                groupId = stackGroupId,
                groupTitle = stackTitle
            )
        }
        _tasks.update { created.reversed() + it }
        created.forEach { persistTask(it) }
        StowDownloadService.start(context)
        dispatchQueuedTasks()
        return created
    }

    private fun dispatchQueuedTasks() {
        applicationScope.launch(Dispatchers.IO) {
            val toLaunch = mutableListOf<QueueTask>()
            dispatchMutex.withLock {
                val availableSlots = (maxConcurrency - runningTaskIds.size).coerceAtLeast(0)
                if (availableSlots == 0) return@withLock
                val queued = _tasks.value
                    .filter { it.status == QueueTaskStatus.QUEUED && it.id !in runningTaskIds }
                    .sortedBy { it.createdAtMs }
                    .take(availableSlots)
                queued.forEach { task ->
                    runningTaskIds.add(task.id)
                    toLaunch.add(task)
                }
            }
            toLaunch.forEach { launchDownloadWorker(it) }
        }
    }

    private fun launchDownloadWorker(task: QueueTask) {
        val runToken = runTokenCounter.incrementAndGet()
        taskRunTokens[task.id] = runToken
        val job = applicationScope.launch(Dispatchers.IO) {
            try {
                val current = _tasks.value.find { it.id == task.id }
                if (current == null || current.status == QueueTaskStatus.CANCELLED || current.status == QueueTaskStatus.PAUSED) {
                    return@launch
                }

                val resumeExisting = resumePartTaskIds.remove(task.id)
                pausedTaskIds.remove(task.id)

                updateTask(task.id, persist = true) {
                    it.copy(
                        status = QueueTaskStatus.DOWNLOADING,
                        phase = if (resumeExisting) "Resuming partial file..." else "",
                        errorMessage = null
                    )
                }

                val result: Result<DownloadedMediaEntity> = if (task.directCandidate != null && mediaStoreWriter != null) {
                    downloadDirectCandidate(task, task.directCandidate)
                } else {
                    ytDlpEngine.download(
                        taskId = task.id,
                        mediaInfo = task.mediaInfo,
                        format = task.format,
                        embedSubtitles = task.embedSubtitles,
                        embedThumbnail = task.embedThumbnail,
                        incognito = task.incognito,
                        resumeExisting = resumeExisting,
                        shouldPreserveTempDir = {
                            task.id in pausedTaskIds ||
                                task.id in resumePartTaskIds ||
                                taskRunTokens[task.id] != runToken
                        }
                    ) { pct, speed, eta, phase ->
                        val now = System.currentTimeMillis()
                        val prev = lastUiUpdateMs[task.id] ?: 0L
                        if (pct >= 100 || phase.isNotBlank() || now - prev >= 250L) {
                            lastUiUpdateMs[task.id] = now
                            updateTask(task.id, persist = false) {
                                if (it.status == QueueTaskStatus.CANCELLED || it.status == QueueTaskStatus.PAUSED || taskRunTokens[task.id] != runToken) it
                                else it.copy(percent = pct, speed = speed, etaSec = eta, phase = phase)
                            }
                        }
                    }
                }

                lastUiUpdateMs.remove(task.id)
                // If this worker was superseded by a rapid pause/resume or cancelled/paused, exit cleanly without overwriting status
                val latest = _tasks.value.find { it.id == task.id }
                if (latest == null ||
                    taskRunTokens[task.id] != runToken ||
                    latest.status == QueueTaskStatus.CANCELLED ||
                    latest.status == QueueTaskStatus.PAUSED ||
                    latest.status == QueueTaskStatus.QUEUED ||
                    task.id in pausedTaskIds
                ) {
                    return@launch
                }

                if (result.isSuccess) {
                    autoRetryCounts.remove(task.id)
                    permanentlyFailedNetTaskIds.remove(task.id)
                    val entity = result.getOrThrow()
                    updateTask(task.id, persist = true) {
                        it.copy(
                            status = QueueTaskStatus.COMPLETED,
                            percent = 100,
                            speed = "",
                            phase = "",
                            etaSec = 0,
                            savedUri = entity.mediaStoreUri,
                            savedFileName = entity.fileName
                        )
                    }
                } else {
                    val appErr = (result.exceptionOrNull() as? CustomThrowable)?.appError
                    when (appErr) {
                        is AppError.WifiOnlyBlocked -> {
                            updateTask(task.id, persist = true) {
                                it.copy(
                                    status = QueueTaskStatus.WAITING_WIFI,
                                    speed = "",
                                    phase = "",
                                    errorMessage = "Waiting for Wi-Fi (Wi-Fi Only mode is ON)"
                                )
                            }
                        }
                        is AppError.ChargingOnlyBlocked -> {
                            updateTask(task.id, persist = true) {
                                it.copy(
                                    status = QueueTaskStatus.WAITING_CHARGING,
                                    speed = "",
                                    phase = "",
                                    errorMessage = "Waiting for charger (Charging-Only mode is ON)"
                                )
                            }
                        }
                        is AppError.NoInternet -> {
                            val attempt = (autoRetryCounts[task.id] ?: 0) + 1
                            if (attempt <= MAX_TRANSIENT_RETRIES) {
                                autoRetryCounts[task.id] = attempt
                                val backoffSec = computeBackoffSeconds(attempt)
                                ExtractionLogger.log("QUEUE", "Transient network drop on ${task.id}; auto-retrying in ${backoffSec}s ($attempt/$MAX_TRANSIENT_RETRIES)")
                                updateTask(task.id, persist = true) {
                                    it.copy(
                                        status = QueueTaskStatus.FAILED,
                                        speed = "",
                                        phase = "",
                                        errorMessage = "No internet — auto-retrying in ${backoffSec}s ($attempt/$MAX_TRANSIENT_RETRIES)"
                                    )
                                }
                                applicationScope.launch(Dispatchers.IO) {
                                    delay(backoffSec * 1000L)
                                    val stillFailed = _tasks.value.find { it.id == task.id }?.status == QueueTaskStatus.FAILED
                                    if (stillFailed && task.id !in permanentlyFailedNetTaskIds) {
                                        resume(task.id, allowForegroundStart = false)
                                    }
                                }
                            } else {
                                permanentlyFailedNetTaskIds.add(task.id)
                                updateTask(task.id, persist = true) {
                                    it.copy(
                                        status = QueueTaskStatus.FAILED,
                                        speed = "",
                                        phase = "",
                                        errorMessage = AppErrorMapper.toQueueShortMessage(appErr, null)
                                    )
                                }
                            }
                        }
                        else -> {
                            val errText = AppErrorMapper.toQueueShortMessage(
                                error = appErr,
                                rawFallback = result.exceptionOrNull()?.message
                            )
                            updateTask(task.id, persist = true) {
                                it.copy(
                                    status = QueueTaskStatus.FAILED,
                                    speed = "",
                                    phase = "",
                                    errorMessage = errText
                                )
                            }
                        }
                    }
                }
            } catch (_: CancellationException) {
                // Expected when pause/cancel/remove aborts a direct-HTTP worker
                NotificationHelper.cancelTaskProgress(context, task.id)
            } finally {
                lastUiUpdateMs.remove(task.id)
                activeWorkerJobs.remove(task.id)
                dispatchMutex.withLock {
                    runningTaskIds.remove(task.id)
                }
                dispatchQueuedTasks()
            }
        }
        activeWorkerJobs[task.id] = job
    }

    private suspend fun downloadDirectCandidate(
        task: QueueTask,
        candidate: MediaCandidate
    ): Result<DownloadedMediaEntity> {
        val writer = mediaStoreWriter ?: return Result.failure(IllegalStateException("Storage writer unavailable"))
        val prefs = userPrefsRepository.getDownloadPrefsSnapshot()
        if (prefs.chargingOnly && !writer.isCharging()) {
            return Result.failure(CustomThrowable(AppError.ChargingOnlyBlocked))
        }
        val resolvedAlbum = YtDlpEngine.resolveAlbumPath(
            baseAlbum = prefs.albumName,
            platform = candidate.platform.displayName,
            sortByPlatformSubfolder = prefs.sortByPlatformSubfolder
        )
        val res = writer.downloadToGallery(
            candidate = candidate,
            options = SaveOptions(
                wifiOnly = prefs.wifiOnly,
                fileNamingPattern = prefs.namingPattern,
                filenameTemplate = prefs.filenameTemplate,
                albumName = resolvedAlbum,
                customOutputTreeUri = prefs.customOutputTreeUri
            )
        ) { _, _, percent ->
            updateTask(task.id, persist = false) {
                if (it.status == QueueTaskStatus.CANCELLED || it.status == QueueTaskStatus.PAUSED) it
                else it.copy(percent = percent)
            }
            NotificationHelper.notifyTaskProgress(
                context = context,
                taskId = task.id,
                fileName = task.mediaInfo.title.take(36),
                percent = percent,
                speed = ""
            )
        }
        currentCoroutineContext().ensureActive()
        if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Slide download failed"))
        val saved = res.getOrThrow()
        val entity = DownloadedMediaEntity(
            shortcode = candidate.shortcode,
            slideIndex = candidate.slideIndex,
            mediaType = candidate.mediaType.name,
            mediaStoreUri = saved.mediaStoreUri,
            fileName = saved.fileName,
            fileSizeBytes = saved.fileSize,
            sourceUrl = candidate.sourceUrl.orEmpty(),
            createdAtMs = System.currentTimeMillis(),
            title = task.mediaInfo.title,
            durationSec = 0,
            caption = candidate.caption.orEmpty(),
            creatorHandle = candidate.creatorHandle.orEmpty(),
            platform = candidate.platform.name
        )
        val latestStatus = _tasks.value.find { it.id == task.id }?.status
        if (latestStatus == null || latestStatus == QueueTaskStatus.CANCELLED || latestStatus == QueueTaskStatus.PAUSED) {
            throw CancellationException("Task cancelled or paused")
        }
        if (!task.incognito && !prefs.incognitoMode) {
            downloadedMediaDao?.upsertPreservingMeta(entity)
        }
        val mime = when (candidate.mediaType) {
            MediaType.VIDEO -> "video/*"
            MediaType.AUDIO -> "audio/*"
            MediaType.IMAGE -> "image/*"
        }
        NotificationHelper.notifyTaskCompleted(context, task.id, task.mediaInfo.title.take(40), saved.mediaStoreUri, mime)
        return Result.success(entity)
    }

    /**
     * Pauses an active/queued download while keeping its partial `.part` temp directory intact
     * so tapping Resume continues from where it stopped via `yt-dlp --continue`.
     */
    fun pause(taskId: String) {
        pausedTaskIds.add(taskId)
        taskRunTokens[taskId] = runTokenCounter.incrementAndGet()
        updateTask(taskId, persist = true) {
            it.copy(
                status = QueueTaskStatus.PAUSED,
                speed = "",
                phase = "",
                errorMessage = "Paused at ${it.percent}% — tap Resume to continue"
            )
        }
        activeWorkerJobs[taskId]?.cancel()
        applicationScope.launch(Dispatchers.IO) {
            ytDlpEngine.cancel(taskId)
        }
    }

    /**
     * Resumes a paused or failed download preserving any `.part` temp files for continuation.
     */
    fun resume(taskId: String, allowForegroundStart: Boolean = true) {
        val existing = _tasks.value.find { it.id == taskId } ?: return
        if (existing.status == QueueTaskStatus.QUEUED || existing.status == QueueTaskStatus.DOWNLOADING) return
        pausedTaskIds.remove(taskId)
        permanentlyFailedNetTaskIds.remove(taskId)
        resumePartTaskIds.add(taskId)
        updateTask(taskId, persist = true) {
            it.copy(
                status = QueueTaskStatus.QUEUED,
                speed = "",
                phase = "",
                errorMessage = null
            )
        }
        if (allowForegroundStart) {
            StowDownloadService.start(context)
        }
        dispatchQueuedTasks()
    }

    fun cancel(taskId: String) {
        pausedTaskIds.remove(taskId)
        resumePartTaskIds.remove(taskId)
        autoRetryCounts.remove(taskId)
        permanentlyFailedNetTaskIds.remove(taskId)
        taskRunTokens[taskId] = runTokenCounter.incrementAndGet()
        updateTask(taskId, persist = true) { it.copy(status = QueueTaskStatus.CANCELLED, speed = "", phase = "") }
        activeWorkerJobs[taskId]?.cancel()
        applicationScope.launch(Dispatchers.IO) {
            ytDlpEngine.cancel(taskId)
            try { File(context.cacheDir, "stow_dl_$taskId").deleteRecursively() } catch (_: Exception) {}
        }
    }

    fun pauseAll() {
        val active = _tasks.value.filter {
            it.status == QueueTaskStatus.QUEUED || it.status == QueueTaskStatus.DOWNLOADING
        }
        active.forEach { pause(it.id) }
    }

    fun retry(taskId: String, allowForegroundStart: Boolean = true) {
        val existing = _tasks.value.find { it.id == taskId } ?: return
        if (existing.status == QueueTaskStatus.QUEUED || existing.status == QueueTaskStatus.DOWNLOADING) return
        pausedTaskIds.remove(taskId)
        autoRetryCounts.remove(taskId)
        permanentlyFailedNetTaskIds.remove(taskId)
        val keepPart = existing.status == QueueTaskStatus.PAUSED
        if (keepPart) resumePartTaskIds.add(taskId) else resumePartTaskIds.remove(taskId)
        val reset = existing.copy(
            status = QueueTaskStatus.QUEUED,
            percent = if (keepPart) existing.percent else 0,
            speed = "",
            phase = "",
            errorMessage = null
        )
        updateTask(taskId, persist = true) { reset }
        if (allowForegroundStart) {
            StowDownloadService.start(context)
        }
        dispatchQueuedTasks()
    }

    fun retryAllFailed() {
        val toRetry = _tasks.value.filter {
            it.status == QueueTaskStatus.FAILED ||
                it.status == QueueTaskStatus.CANCELLED ||
                it.status == QueueTaskStatus.PAUSED ||
                it.status == QueueTaskStatus.WAITING_WIFI ||
                it.status == QueueTaskStatus.WAITING_CHARGING
        }
        toRetry.forEach { task ->
            if (task.status == QueueTaskStatus.PAUSED) resume(task.id, allowForegroundStart = true)
            else retry(task.id, allowForegroundStart = true)
        }
    }

    fun remove(taskId: String) {
        pausedTaskIds.remove(taskId)
        resumePartTaskIds.remove(taskId)
        autoRetryCounts.remove(taskId)
        permanentlyFailedNetTaskIds.remove(taskId)
        taskRunTokens[taskId] = runTokenCounter.incrementAndGet()
        activeWorkerJobs[taskId]?.cancel()
        _tasks.update { list -> list.filterNot { it.id == taskId } }
        applicationScope.launch(Dispatchers.IO) {
            ytDlpEngine.cancel(taskId)
            try { File(context.cacheDir, "stow_dl_$taskId").deleteRecursively() } catch (_: Exception) {}
            dbMutex.withLock {
                try { queueTaskDao.deleteById(taskId) } catch (_: Exception) {}
            }
        }
    }

    fun clearCompleted() {
        _tasks.update { list ->
            list.filter {
                it.status == QueueTaskStatus.QUEUED ||
                    it.status == QueueTaskStatus.DOWNLOADING ||
                    it.status == QueueTaskStatus.PAUSED ||
                    it.status == QueueTaskStatus.WAITING_WIFI ||
                    it.status == QueueTaskStatus.WAITING_CHARGING
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            dbMutex.withLock {
                try { queueTaskDao.clearFinished() } catch (_: Exception) {}
            }
        }
    }

    private fun updateTask(taskId: String, persist: Boolean, transform: (QueueTask) -> QueueTask) {
        var updatedTask: QueueTask? = null
        _tasks.update { list ->
            list.map {
                if (it.id == taskId) {
                    transform(it).also { t -> updatedTask = t }
                } else {
                    it
                }
            }
        }
        if (persist) {
            updatedTask?.let { persistTask(it) }
        }
    }

    companion object {
        const val MAX_TRANSIENT_RETRIES = 3

        fun computeBackoffSeconds(attempt: Int): Long = when (attempt.coerceAtLeast(1)) {
            1 -> 5L
            2 -> 15L
            else -> 30L
        }
    }
}
