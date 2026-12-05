package com.cleansaver.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cleansaver.app.core.error.AppErrorMapper
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.data.engine.DownloadQueueManager
import com.cleansaver.app.data.engine.QueueTask
import com.cleansaver.app.data.engine.StowFormatOption
import com.cleansaver.app.data.engine.StowMediaInfo
import com.cleansaver.app.data.engine.StowPlaylistEntry
import com.cleansaver.app.data.engine.StowPlaylistInfo
import com.cleansaver.app.data.engine.YtDlpEngine
import com.cleansaver.app.di.AppContainer
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.DownloadPreset
import com.cleansaver.app.domain.model.DownloadProgress
import com.cleansaver.app.domain.model.MediaCandidate
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.domain.model.Platform
import com.cleansaver.app.domain.model.UrlKind
import com.cleansaver.app.domain.repository.MediaRepository
import com.cleansaver.app.domain.repository.UserPrefsRepository
import com.cleansaver.app.domain.usecase.DownloadMediaUseCase
import com.cleansaver.app.domain.usecase.EnqueuePlaylistUseCase
import com.cleansaver.app.domain.usecase.ExtractMediaUseCase
import com.cleansaver.app.domain.usecase.ValidateUrlUseCase
import com.cleansaver.app.ui.common.UiEffect
import com.cleansaver.app.ui.state.HomeUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.CopyOnWriteArrayList

class HomeViewModel(
    private val validateUrlUseCase: ValidateUrlUseCase,
    private val extractMediaUseCase: ExtractMediaUseCase,
    private val downloadMediaUseCase: DownloadMediaUseCase,
    private val enqueuePlaylistUseCase: EnqueuePlaylistUseCase,
    private val mediaRepository: MediaRepository,
    private val ytDlpEngine: YtDlpEngine,
    private val downloadQueueManager: DownloadQueueManager,
    private val userPrefsRepository: UserPrefsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<UiEffect>(extraBufferCapacity = 8)
    val effects: SharedFlow<UiEffect> = _effects.asSharedFlow()

    val queueTasks: StateFlow<List<QueueTask>> = downloadQueueManager.tasks

    val presets: StateFlow<List<DownloadPreset>> = userPrefsRepository.downloadPresetsJson
        .map { DownloadPreset.decodeList(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DownloadPreset.DEFAULTS)

    val defaultVideoContainer: StateFlow<String> = userPrefsRepository.videoContainerPreference
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "MP4")

    val subtitleLang: StateFlow<String> = userPrefsRepository.subtitleLang
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "en")

    val defaultIncognito: StateFlow<Boolean> = userPrefsRepository.incognitoMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private var fetchJob: Job? = null
    private var prefetchJob: Job? = null
    private val activeBatchProcessIds = CopyOnWriteArrayList<String>()

    fun prefetchUrl(url: String) {
        if (url.isBlank() || _uiState.value.isExtracting) return
        if (YtDlpEngine.isPlaylistUrl(url)) return
        val parsed = validateUrlUseCase(url).getOrNull()
        // Only prefetch yt-dlp links (fast native APIs already resolve in ~200ms on demand)
        if (parsed != null && (parsed.kind == UrlKind.HIGHLIGHT || (parsed.platform == Platform.INSTAGRAM && parsed.kind == UrlKind.POST))) {
            return
        }
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            ytDlpEngine.prefetchMediaInfo(url)
        }
    }

    private fun emitSnackbar(message: String) {
        _effects.tryEmit(UiEffect.ShowSnackbar(message))
    }

    fun cancelFetch() {
        fetchJob?.cancel()
        fetchJob = null
        ytDlpEngine.cancelFetch()
        activeBatchProcessIds.forEach { ytDlpEngine.cancelProcess(it) }
        activeBatchProcessIds.clear()
        _uiState.update {
            it.copy(
                isValidating = false,
                isExtracting = false,
                extractionStatus = null
            )
        }
    }

    fun onUrlChanged(newUrl: String) {
        _uiState.update { it.copy(inputUrl = newUrl, error = null, actionBannerMessage = null) }
    }

    fun onPaste(text: String) {
        onUrlChanged(text)
        if (text.isNotBlank()) {
            onExtract()
        }
    }

    fun onQuickExtract(mode: String) {
        val rawInput = _uiState.value.inputUrl.trim()
        if (rawInput.isEmpty()) return
        val url = FormatUtils.extractUrls(rawInput).firstOrNull()
        if (url.isNullOrBlank()) {
            _uiState.update { it.copy(error = AppError.InvalidUrl) }
            return
        }
        fetchJob?.cancel()
        ytDlpEngine.cancelFetch()
        fetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExtracting = true,
                    error = null,
                    extractionStatus = if (mode == "AUDIO_MP3") "Preparing Quick MP3..." else "Preparing 720p Saver..."
                )
            }
            val infoResult = ytDlpEngine.fetchMediaInfo(url)
            if (infoResult.isSuccess) {
                val info = infoResult.getOrThrow()
                val chosen = if (mode == "AUDIO_MP3") {
                    info.audioFormats.firstOrNull { it.audioExt == "mp3" } ?: info.audioFormats.first()
                } else {
                    YtDlpEngine.pickPreferredFormat(info, "DATA_SAVER")
                }
                downloadQueueManager.enqueue(mediaInfo = info, format = chosen)
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        extractionStatus = null,
                        inputUrl = ""
                    )
                }
                emitSnackbar("Queued ${chosen.label.substringBefore(" · ")} · ${info.title.take(28)}")
            } else {
                val err = AppErrorMapper.fromThrowable(infoResult.exceptionOrNull(), "Unable to fetch media")
                _uiState.update { it.copy(isExtracting = false, extractionStatus = null, error = err) }
            }
        }
    }

    fun onExtract() {
        val rawInput = _uiState.value.inputUrl.trim()
        if (rawInput.isEmpty()) return

        fetchJob?.cancel()
        ytDlpEngine.cancelFetch()
        fetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isValidating = true,
                    isDownloading = false,
                    error = null,
                    actionBannerMessage = null,
                    extractionStatus = null,
                    pendingMediaInfo = null,
                    pendingPlaylistInfo = null,
                    extractedCandidates = emptyList(),
                    selectedIndices = emptySet(),
                    downloadProgressMap = emptyMap(),
                    showDuplicatePrompt = false
                )
            }

            val urls = FormatUtils.extractUrls(rawInput)

            if (urls.isEmpty()) {
                _uiState.update { it.copy(isValidating = false, error = AppError.InvalidUrl) }
                return@launch
            }

            _uiState.update { it.copy(isValidating = false, isExtracting = true) }

            // Single link -> smart routing for Instagram Highlights & Carousels first, then yt-dlp
            if (urls.size == 1) {
                val url = urls.first()
                val parsedPreCheck = validateUrlUseCase(url).getOrNull()

                // 1. Instagram Highlights (/stories/highlights/<id>/ or /s/<base64>):
                // Extract ALL photo + video slides via Instagram API first, then fallback to yt-dlp playlist
                if (parsedPreCheck != null && parsedPreCheck.platform == Platform.INSTAGRAM && parsedPreCheck.kind == UrlKind.HIGHLIGHT) {
                    _uiState.update { it.copy(extractionStatus = "Fetching Instagram Highlight slides...") }
                    val highlightRes = extractMediaUseCase(parsedPreCheck)
                    if (highlightRes.isSuccess) {
                        val slides = highlightRes.getOrThrow()
                        if (slides.isNotEmpty()) {
                            _uiState.update {
                                it.copy(
                                    isExtracting = false,
                                    extractionStatus = null,
                                    extractedCandidates = slides,
                                    selectedIndices = slides.indices.toSet()
                                )
                            }
                            return@launch
                        }
                    }
                    // Fallback: try yt-dlp playlist mode on normalized canonical Highlight URL
                    _uiState.update { it.copy(extractionStatus = "Trying yt-dlp for Highlight...") }
                    val playlistRes = ytDlpEngine.fetchPlaylistInfo(parsedPreCheck.canonicalUrl)
                    if (playlistRes.isSuccess && playlistRes.getOrThrow().entries.isNotEmpty()) {
                        _uiState.update {
                            it.copy(
                                isExtracting = false,
                                extractionStatus = null,
                                pendingPlaylistInfo = playlistRes.getOrThrow()
                            )
                        }
                        return@launch
                    }
                    val err = AppErrorMapper.fromThrowable(
                        highlightRes.exceptionOrNull() ?: playlistRes.exceptionOrNull(),
                        "Instagram Highlights require login cookies in Settings"
                    )
                    _uiState.update { it.copy(isExtracting = false, extractionStatus = null, error = err) }
                    return@launch
                }

                // 2. Fast-path native OkHttp extractors (~200ms vs spawning Python yt-dlp ~4-6s!):
                // Handles Instagram Carousels/Posts, TikTok Photo Slideshows, Reddit Images/Galleries,
                // X/Twitter Multi-Photos, and Pinterest Image Pins instantaneously!
                var preExtractedCandidates: List<MediaCandidate> = emptyList()
                val shouldTryFastNativeFirst = parsedPreCheck != null && (
                    (parsedPreCheck.platform == Platform.INSTAGRAM && parsedPreCheck.kind == UrlKind.POST) ||
                        (parsedPreCheck.platform == Platform.TIKTOK && parsedPreCheck.kind == UrlKind.POST) ||
                        parsedPreCheck.platform == Platform.REDDIT ||
                        parsedPreCheck.platform == Platform.X_TWITTER ||
                        parsedPreCheck.platform == Platform.PINTEREST
                    )
                if (shouldTryFastNativeFirst && parsedPreCheck != null) {
                    _uiState.update { it.copy(extractionStatus = "Checking fast media extractor...") }
                    val fastRes = extractMediaUseCase(parsedPreCheck)
                    if (fastRes.isSuccess) {
                        val slides = fastRes.getOrThrow()
                        val isMultiSlideOrPhoto = slides.size > 1 || (slides.size == 1 && slides.first().mediaType == MediaType.IMAGE)
                        if (isMultiSlideOrPhoto) {
                            _uiState.update {
                                it.copy(
                                    isExtracting = false,
                                    extractionStatus = null,
                                    extractedCandidates = slides,
                                    selectedIndices = slides.indices.toSet()
                                )
                            }
                            return@launch
                        }
                        preExtractedCandidates = slides
                    }
                }

                if (YtDlpEngine.isPlaylistUrl(url)) {
                    _uiState.update { it.copy(extractionStatus = "Fetching playlist items...") }
                    val playlistRes = ytDlpEngine.fetchPlaylistInfo(url)
                    if (playlistRes.isSuccess && playlistRes.getOrThrow().entries.size > 1) {
                        _uiState.update {
                            it.copy(
                                isExtracting = false,
                                extractionStatus = null,
                                pendingPlaylistInfo = playlistRes.getOrThrow()
                            )
                        }
                        return@launch
                    }
                }
                _uiState.update { it.copy(extractionStatus = "Fetching available formats...") }
                val infoResult = ytDlpEngine.fetchMediaInfo(url)

                if (infoResult.isSuccess) {
                    _uiState.update {
                        it.copy(
                            isExtracting = false,
                            extractionStatus = null,
                            pendingMediaInfo = infoResult.getOrThrow()
                        )
                    }
                    return@launch
                }

                if (preExtractedCandidates.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            isExtracting = false,
                            extractionStatus = null,
                            extractedCandidates = preExtractedCandidates,
                            selectedIndices = preExtractedCandidates.indices.toSet()
                        )
                    }
                    return@launch
                }

                // Fallback to legacy extractor chain (if not already tried above)
                if (parsedPreCheck != null && !shouldTryFastNativeFirst) {
                    _uiState.update { it.copy(extractionStatus = "Checking photo/carousel extractor...") }
                    val fallbackResult = extractMediaUseCase(parsedPreCheck)
                    if (fallbackResult.isSuccess) {
                        val candidates = fallbackResult.getOrThrow()
                        if (candidates.isNotEmpty()) {
                            _uiState.update {
                                it.copy(
                                    isExtracting = false,
                                    extractionStatus = null,
                                    extractedCandidates = candidates,
                                    selectedIndices = candidates.indices.toSet()
                                )
                            }
                            return@launch
                        }
                    }
                }

                val err = AppErrorMapper.fromThrowable(infoResult.exceptionOrNull(), "Unable to fetch media")
                _uiState.update {
                    it.copy(isExtracting = false, extractionStatus = null, error = err)
                }
                return@launch
            }

            // Batch paste (multiple URLs) -> resolve up to 3 links in parallel (3x faster!)
            val qualityPref = ytDlpEngine.getQualityPreference()
            val semaphore = Semaphore(permits = 3)
            _uiState.update { it.copy(extractionStatus = "Resolving ${urls.size} links in parallel...") }
            val results = coroutineScope {
                urls.map { batchUrl ->
                    async {
                        semaphore.withPermit {
                            val pid = "stow_batch_${batchUrl.hashCode()}"
                            activeBatchProcessIds.add(pid)
                            try {
                                val infoResult = ytDlpEngine.fetchMediaInfo(batchUrl, processId = pid)
                                if (infoResult.isSuccess) {
                                    val info = infoResult.getOrThrow()
                                    val bestFormat = YtDlpEngine.pickPreferredFormat(info, qualityPref)
                                    downloadQueueManager.enqueue(mediaInfo = info, format = bestFormat)
                                    Result.success(Unit)
                                } else {
                                    Result.failure(infoResult.exceptionOrNull() ?: IllegalStateException("Failed to queue link"))
                                }
                            } finally {
                                activeBatchProcessIds.remove(pid)
                            }
                        }
                    }
                }.awaitAll()
            }
            val queuedCount = results.count { it.isSuccess }
            val lastError = results.lastOrNull { it.isFailure }?.exceptionOrNull()?.let {
                AppErrorMapper.fromThrowable(it, "Failed to queue link")
            }

            if (queuedCount > 0) {
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        extractionStatus = null,
                        inputUrl = ""
                    )
                }
                emitSnackbar("Queued $queuedCount download${if (queuedCount > 1) "s" else ""}")
            } else {
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        extractionStatus = null,
                        error = lastError ?: AppError.ParserOutdated
                    )
                }
            }
        }
    }

    fun enqueueDownload(
        mediaInfo: StowMediaInfo,
        format: StowFormatOption,
        embedSubtitles: Boolean,
        embedThumbnail: Boolean,
        incognito: Boolean = false
    ) {
        downloadQueueManager.enqueue(
            mediaInfo = mediaInfo,
            format = format,
            embedSubtitles = embedSubtitles,
            embedThumbnail = embedThumbnail,
            incognito = incognito
        )
        _uiState.update {
            it.copy(
                pendingMediaInfo = null,
                inputUrl = ""
            )
        }
        emitSnackbar("Downloading ${mediaInfo.title.take(36)}")
    }

    fun dismissFormatSheet() {
        _uiState.update { it.copy(pendingMediaInfo = null) }
    }

    fun dismissPlaylistSheet() {
        _uiState.update { it.copy(pendingPlaylistInfo = null) }
    }

    fun enqueuePlaylistEntries(
        playlist: StowPlaylistInfo,
        entries: List<StowPlaylistEntry>,
        mode: String
    ) {
        val count = enqueuePlaylistUseCase(playlist, entries, mode)
        _uiState.update {
            it.copy(
                pendingPlaylistInfo = null,
                inputUrl = ""
            )
        }
        if (count > 0) {
            emitSnackbar("Queued $count playlist item${if (count == 1) "" else "s"}")
        }
    }

    fun onQuickPreset(preset: DownloadPreset) {
        val rawInput = _uiState.value.inputUrl.trim()
        if (rawInput.isEmpty()) return
        val url = FormatUtils.extractUrls(rawInput).firstOrNull()
        if (url.isNullOrBlank()) {
            _uiState.update { it.copy(error = AppError.InvalidUrl) }
            return
        }
        fetchJob?.cancel()
        ytDlpEngine.cancelFetch()
        fetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExtracting = true,
                    error = null,
                    extractionStatus = "Running preset: ${preset.name}..."
                )
            }
            val infoResult = ytDlpEngine.fetchMediaInfo(url)
            if (infoResult.isSuccess) {
                val info = infoResult.getOrThrow()
                val chosen = YtDlpEngine.resolveFormatForPreset(info, preset)
                downloadQueueManager.enqueue(
                    mediaInfo = info,
                    format = chosen,
                    embedSubtitles = preset.embedSubtitles,
                    embedThumbnail = chosen.isAudio
                )
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        extractionStatus = null,
                        inputUrl = ""
                    )
                }
                emitSnackbar("Queued [${preset.name}] · ${info.title.take(28)}")
            } else {
                val err = AppErrorMapper.fromThrowable(infoResult.exceptionOrNull(), "Unable to fetch media")
                _uiState.update { it.copy(isExtracting = false, extractionStatus = null, error = err) }
            }
        }
    }

    fun redownloadSourceUrl(sourceUrl: String) {
        if (sourceUrl.isBlank()) return
        onUrlChanged(sourceUrl)
        onExtract()
    }

    fun pauseQueueTask(taskId: String) {
        downloadQueueManager.pause(taskId)
    }

    fun resumeQueueTask(taskId: String) {
        downloadQueueManager.resume(taskId)
    }

    fun cancelQueueTask(taskId: String) {
        downloadQueueManager.cancel(taskId)
    }

    fun pauseAllQueue() {
        downloadQueueManager.pauseAll()
    }

    fun retryQueueTask(taskId: String) {
        downloadQueueManager.retry(taskId)
    }

    fun retryAllFailedQueue() {
        downloadQueueManager.retryAllFailed()
    }

    fun removeQueueTask(taskId: String) {
        downloadQueueManager.remove(taskId)
    }

    fun clearCompletedQueue() {
        downloadQueueManager.clearCompleted()
    }

    fun toggleCandidateSelection(index: Int) {
        _uiState.update { state ->
            val updated = state.selectedIndices.toMutableSet()
            if (updated.contains(index)) updated.remove(index) else updated.add(index)
            state.copy(selectedIndices = updated)
        }
    }

    fun selectAllCandidates() {
        _uiState.update { state ->
            state.copy(selectedIndices = state.extractedCandidates.indices.toSet())
        }
    }

    fun deselectAllCandidates() {
        _uiState.update { state ->
            state.copy(selectedIndices = emptySet())
        }
    }

    fun onDownload(force: Boolean = false) {
        val candidates = _uiState.value.extractedCandidates
        val selected = _uiState.value.selectedIndices
        val candidatesToDownload = candidates.filterIndexed { index, _ -> selected.contains(index) }
        if (candidatesToDownload.isEmpty()) return

        viewModelScope.launch {
            if (!force) {
                val anyDuplicate = candidatesToDownload.any {
                    mediaRepository.isMediaAlreadyDownloaded(it.shortcode, it.slideIndex)
                }
                if (anyDuplicate) {
                    _uiState.update { it.copy(showDuplicatePrompt = true) }
                    return@launch
                }
            }

            _uiState.update { it.copy(showDuplicatePrompt = false, isDownloading = true, actionBannerMessage = null) }
            collectDownloadFlow(candidatesToDownload)
        }
    }

    fun onDownloadAudio(candidate: MediaCandidate) {
        if (candidate.mediaType != MediaType.VIDEO) return
        val audioCandidate = candidate.copy(mediaType = MediaType.AUDIO, slideIndex = candidate.slideIndex + 2000)
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloading = true, actionBannerMessage = "Extracting audio (.m4a)...") }
            val ok = collectDownloadFlow(listOf(audioCandidate), updateSlideProgress = false)
            _uiState.update {
                it.copy(
                    actionBannerMessage = if (ok) "Audio saved to Music folder" else "Audio extraction failed"
                )
            }
            if (ok) emitSnackbar("Audio saved to Music folder")
        }
    }

    fun onDownloadCover(candidate: MediaCandidate) {
        val thumbUrl = candidate.thumbnailUrl ?: return
        val coverCandidate = candidate.copy(
            mediaType = MediaType.IMAGE,
            downloadUrl = thumbUrl,
            slideIndex = candidate.slideIndex + 1000
        )
        viewModelScope.launch {
            _uiState.update { it.copy(actionBannerMessage = "Saving cover image...") }
            val ok = collectDownloadFlow(listOf(coverCandidate), updateSlideProgress = false)
            _uiState.update {
                it.copy(
                    actionBannerMessage = if (ok) "Cover image saved to Gallery" else "Cover save failed"
                )
            }
            if (ok) emitSnackbar("Cover image saved to Gallery")
        }
    }

    private suspend fun collectDownloadFlow(
        targets: List<MediaCandidate>,
        updateSlideProgress: Boolean = true
    ): Boolean {
        var allSucceeded = false
        downloadMediaUseCase(targets)
            .transformWhile { progressBySlide ->
                emit(progressBySlide)
                progressBySlide.isEmpty() || progressBySlide.values.any {
                    it is DownloadProgress.Queued || it is DownloadProgress.Running
                }
            }
            .collect { progressBySlide ->
                val isStillRunning = progressBySlide.values.any {
                    it is DownloadProgress.Queued || it is DownloadProgress.Running
                }
                if (!isStillRunning && progressBySlide.isNotEmpty()) {
                    allSucceeded = progressBySlide.values.all { it is DownloadProgress.Completed }
                }
                _uiState.update { state ->
                    state.copy(
                        isDownloading = isStillRunning,
                        downloadProgressMap = if (updateSlideProgress) {
                            state.downloadProgressMap + progressBySlide
                        } else {
                            state.downloadProgressMap
                        }
                    )
                }
            }
        _uiState.update { it.copy(isDownloading = false) }
        return allSucceeded
    }

    fun dismissDuplicatePrompt() {
        _uiState.update { it.copy(showDuplicatePrompt = false) }
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(actionBannerMessage = null) }
    }

    fun enqueueSelectedCandidatesToQueue() {
        val candidates = _uiState.value.extractedCandidates
        val selected = _uiState.value.selectedIndices
        val targets = candidates.filterIndexed { index, _ -> selected.contains(index) }
        if (targets.isEmpty()) return
        val queued = downloadQueueManager.enqueueCandidates(targets)
        _uiState.update {
            it.copy(
                extractedCandidates = emptyList(),
                selectedIndices = emptySet(),
                inputUrl = ""
            )
        }
        emitSnackbar("Queued ${queued.size} slide${if (queued.size == 1) "" else "s"} in background")
    }

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(
                        validateUrlUseCase = container.validateUrlUseCase,
                        extractMediaUseCase = container.extractMediaUseCase,
                        downloadMediaUseCase = container.downloadMediaUseCase,
                        enqueuePlaylistUseCase = container.enqueuePlaylistUseCase,
                        mediaRepository = container.mediaRepository,
                        ytDlpEngine = container.ytDlpEngine,
                        downloadQueueManager = container.downloadQueueManager,
                        userPrefsRepository = container.userPrefsRepository
                    ) as T
                }
            }
    }
}
