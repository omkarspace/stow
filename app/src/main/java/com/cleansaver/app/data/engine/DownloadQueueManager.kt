package com.cleansaver.app.data.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.cleansaver.app.data.local.QueueTaskDao
import com.cleansaver.app.data.local.QueueTaskEntity
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.CustomThrowable
import com.cleansaver.app.domain.repository.UserPrefsRepository
import com.cleansaver.app.service.StowDownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class QueueTaskStatus {
    QUEUED,
    DOWNLOADING,
    WAITING_WIFI,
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
    val createdAtMs: Long = System.currentTimeMillis()
)

class DownloadQueueManager(
    private val context: Context,
    private val ytDlpEngine: YtDlpEngine,
    private val queueTaskDao: QueueTaskDao,
    private val userPrefsRepository: UserPrefsRepository,
    private val json: Json,
    private val applicationScope: CoroutineScope
) {
    private val dispatchMutex = Mutex()
    private val runningTaskIds = mutableSetOf<String>()
    @Volatile
    private var maxConcurrency = 2
    private val lastUiUpdateMs = ConcurrentHashMap<String, Long>()

    private val _tasks = MutableStateFlow<List<QueueTask>>(emptyList())
    val tasks: StateFlow<List<QueueTask>> = _tasks.asStateFlow()

    init {
        restorePersistedQueue()
        observeConcurrencySetting()
        registerWifiAutoResumeCallback()
    }

    private fun observeConcurrencySetting() {
        applicationScope.launch(Dispatchers.IO) {
            userPrefsRepository.concurrentDownloads.collect { count ->
                maxConcurrency = count.coerceIn(1, 4)
                dispatchQueuedTasks()
            }
        }
    }

    private fun registerWifiAutoResumeCallback() {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val waiting = _tasks.value.filter { it.status == QueueTaskStatus.WAITING_WIFI }
                    waiting.forEach { retry(it.id, allowForegroundStart = false) }
                }
            })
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
                            QueueTaskStatus.FAILED
                        } else {
                            parsedStatus
                        }
                        val err = if (safeStatus == QueueTaskStatus.FAILED && row.errorMessage.isNullOrBlank()) {
                            "Interrupted by system — tap Retry to resume"
                        } else {
                            row.errorMessage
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
                            createdAtMs = row.createdAtMs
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
            try {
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
                        createdAtMs = task.createdAtMs
                    )
                )
            } catch (_: Exception) {}
        }
    }

    fun enqueue(
        mediaInfo: StowMediaInfo,
        format: StowFormatOption,
        embedSubtitles: Boolean = false,
        embedThumbnail: Boolean = format.isAudio,
        incognito: Boolean = false
    ): QueueTask {
        val task = QueueTask(
            mediaInfo = mediaInfo,
            format = format,
            embedSubtitles = embedSubtitles,
            embedThumbnail = embedThumbnail,
            incognito = incognito
        )
        _tasks.update { listOf(task) + it }
        persistTask(task)
        StowDownloadService.start(context)
        dispatchQueuedTasks()
        return task
    }

    private fun dispatchQueuedTasks() {
        applicationScope.launch(Dispatchers.IO) {
            val toLaunch = mutableListOf<QueueTask>()
            dispatchMutex.withLock {
                val availableSlots = (maxConcurrency - runningTaskIds.size).coerceAtLeast(0)
                if (availableSlots == 0) return@withLock
                // Pick oldest QUEUED tasks first (FIFO) so playlists download in order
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
        applicationScope.launch(Dispatchers.IO) {
            try {
                val current = _tasks.value.find { it.id == task.id }
                if (current == null || current.status == QueueTaskStatus.CANCELLED) return@launch

                updateTask(task.id, persist = true) {
                    it.copy(status = QueueTaskStatus.DOWNLOADING, phase = "", errorMessage = null)
                }

                val result = ytDlpEngine.download(
                    taskId = task.id,
                    mediaInfo = task.mediaInfo,
                    format = task.format,
                    embedSubtitles = task.embedSubtitles,
                    embedThumbnail = task.embedThumbnail,
                    incognito = task.incognito
                ) { pct, speed, eta, phase ->
                    val now = System.currentTimeMillis()
                    val prev = lastUiUpdateMs[task.id] ?: 0L
                    if (pct >= 100 || phase.isNotBlank() || now - prev >= 250L) {
                        lastUiUpdateMs[task.id] = now
                        updateTask(task.id, persist = false) {
                            if (it.status == QueueTaskStatus.CANCELLED) it
                            else it.copy(percent = pct, speed = speed, etaSec = eta, phase = phase)
                        }
                    }
                }

                lastUiUpdateMs.remove(task.id)
                val latest = _tasks.value.find { it.id == task.id }
                if (latest?.status == QueueTaskStatus.CANCELLED) return@launch

                if (result.isSuccess) {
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
                    if (appErr is AppError.WifiOnlyBlocked) {
                        updateTask(task.id, persist = true) {
                            it.copy(
                                status = QueueTaskStatus.WAITING_WIFI,
                                speed = "",
                                phase = "",
                                errorMessage = "Waiting for Wi-Fi (Wi-Fi Only mode is ON)"
                            )
                        }
                    } else {
                        val errText = when (appErr) {
                            is AppError.YouTubeBotCheck -> "YouTube bot check — update yt-dlp to Nightly or add cookies in Settings"
                            is AppError.CookiesRequired -> "Sign-in / cookies required — import cookies.txt in Settings"
                            is AppError.InsufficientStorage -> "Low storage — free up at least 50 MB and retry"
                            is AppError.NoInternet -> "No internet connection"
                            else -> result.exceptionOrNull()?.message ?: "Download failed"
                        }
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
            } finally {
                lastUiUpdateMs.remove(task.id)
                dispatchMutex.withLock {
                    runningTaskIds.remove(task.id)
                }
                dispatchQueuedTasks()
            }
        }
    }

    fun cancel(taskId: String) {
        updateTask(taskId, persist = true) { it.copy(status = QueueTaskStatus.CANCELLED, speed = "", phase = "") }
        ytDlpEngine.cancel(taskId)
    }

    fun pauseAll() {
        val active = _tasks.value.filter {
            it.status == QueueTaskStatus.QUEUED || it.status == QueueTaskStatus.DOWNLOADING
        }
        active.forEach { cancel(it.id) }
    }

    fun retry(taskId: String, allowForegroundStart: Boolean = true) {
        val existing = _tasks.value.find { it.id == taskId } ?: return
        // Prevent duplicate concurrent launches for the same taskId
        if (existing.status == QueueTaskStatus.QUEUED || existing.status == QueueTaskStatus.DOWNLOADING) return
        val reset = existing.copy(
            status = QueueTaskStatus.QUEUED,
            percent = 0,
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
                it.status == QueueTaskStatus.WAITING_WIFI
        }
        toRetry.forEach { retry(it.id, allowForegroundStart = true) }
    }

    fun remove(taskId: String) {
        ytDlpEngine.cancel(taskId)
        _tasks.update { list -> list.filterNot { it.id == taskId } }
        applicationScope.launch(Dispatchers.IO) {
            try { queueTaskDao.deleteById(taskId) } catch (_: Exception) {}
        }
    }

    fun clearCompleted() {
        _tasks.update { list ->
            list.filter {
                it.status == QueueTaskStatus.QUEUED ||
                    it.status == QueueTaskStatus.DOWNLOADING ||
                    it.status == QueueTaskStatus.WAITING_WIFI
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            try { queueTaskDao.clearFinished() } catch (_: Exception) {}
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
}
