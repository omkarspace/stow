package com.cleansaver.app.ui.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cleansaver.app.core.error.AppErrorMapper
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.data.engine.DownloadQueueManager
import com.cleansaver.app.data.engine.StowFormatOption
import com.cleansaver.app.data.engine.StowMediaInfo
import com.cleansaver.app.data.engine.StowPlaylistEntry
import com.cleansaver.app.data.engine.StowPlaylistInfo
import com.cleansaver.app.data.engine.YtDlpEngine
import com.cleansaver.app.di.AppContainer
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.DownloadProgress
import com.cleansaver.app.domain.model.MediaCandidate
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.domain.model.Platform
import com.cleansaver.app.domain.model.UrlKind
import com.cleansaver.app.domain.repository.UserPrefsRepository
import com.cleansaver.app.domain.usecase.DownloadMediaUseCase
import com.cleansaver.app.domain.usecase.EnqueuePlaylistUseCase
import com.cleansaver.app.domain.usecase.ExtractMediaUseCase
import com.cleansaver.app.domain.usecase.ValidateUrlUseCase
import com.cleansaver.app.ui.state.ShareSheetUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch

class ShareReceiverViewModel(
    private val validateUrlUseCase: ValidateUrlUseCase,
    private val extractMediaUseCase: ExtractMediaUseCase,
    private val downloadMediaUseCase: DownloadMediaUseCase,
    private val enqueuePlaylistUseCase: EnqueuePlaylistUseCase,
    private val userPrefsRepository: UserPrefsRepository,
    private val ytDlpEngine: YtDlpEngine,
    private val downloadQueueManager: DownloadQueueManager
) : ViewModel() {

    private val _uiState = MutableStateFlow<ShareSheetUiState>(ShareSheetUiState.Idle)
    val uiState: StateFlow<ShareSheetUiState> = _uiState.asStateFlow()
    private var handledShare = false

    fun handleSharedContent(sharedText: String?) {
        if (handledShare) return
        handledShare = true
        val url = sharedText?.let { FormatUtils.extractUrls(it).firstOrNull() }
        if (url.isNullOrBlank()) {
            _uiState.value = ShareSheetUiState.Error(AppError.InvalidUrl)
            return
        }

        viewModelScope.launch {
            _uiState.value = ShareSheetUiState.Loading
            val instantSave = userPrefsRepository.instantShareSave.first()
            val parsedPreCheck = validateUrlUseCase(url).getOrNull()

            // 1. Instagram Highlights: extract ALL photo + video slides first
            if (parsedPreCheck != null && parsedPreCheck.platform == Platform.INSTAGRAM && parsedPreCheck.kind == UrlKind.HIGHLIGHT) {
                val highlightRes = extractMediaUseCase(parsedPreCheck)
                if (highlightRes.isSuccess) {
                    val candidates = highlightRes.getOrThrow()
                    if (candidates.isNotEmpty()) {
                        if (instantSave) startDownload(candidates) else _uiState.value = ShareSheetUiState.PreviewReady(candidates)
                        return@launch
                    }
                }
                if (!instantSave) {
                    val playlistRes = ytDlpEngine.fetchPlaylistInfo(parsedPreCheck.canonicalUrl)
                    if (playlistRes.isSuccess && playlistRes.getOrThrow().entries.isNotEmpty()) {
                        _uiState.value = ShareSheetUiState.PlaylistPickerReady(playlistRes.getOrThrow())
                        return@launch
                    }
                }
                val err = AppErrorMapper.fromThrowable(highlightRes.exceptionOrNull(), "Instagram Highlights require login cookies in Settings")
                _uiState.value = ShareSheetUiState.Error(err)
                return@launch
            }

            // 2. Fast-path native OkHttp extractors (~200ms) for carousels, photo slideshows, galleries & multi-photos
            var preExtractedCandidates: List<MediaCandidate> = emptyList()
            val shouldTryFastNativeFirst = parsedPreCheck != null && (
                (parsedPreCheck.platform == Platform.INSTAGRAM && parsedPreCheck.kind == UrlKind.POST) ||
                    (parsedPreCheck.platform == Platform.TIKTOK && parsedPreCheck.kind == UrlKind.POST) ||
                    parsedPreCheck.platform == Platform.REDDIT ||
                    parsedPreCheck.platform == Platform.X_TWITTER ||
                    parsedPreCheck.platform == Platform.PINTEREST
                )
            if (shouldTryFastNativeFirst && parsedPreCheck != null) {
                val fastRes = extractMediaUseCase(parsedPreCheck)
                if (fastRes.isSuccess) {
                    val slides = fastRes.getOrThrow()
                    val isMultiSlideOrPhoto = slides.size > 1 || (slides.size == 1 && slides.first().mediaType == MediaType.IMAGE)
                    if (isMultiSlideOrPhoto) {
                        if (instantSave) startDownload(slides) else _uiState.value = ShareSheetUiState.PreviewReady(slides)
                        return@launch
                    }
                    preExtractedCandidates = slides
                }
            }

            if (!instantSave && YtDlpEngine.isPlaylistUrl(url)) {
                val playlistRes = ytDlpEngine.fetchPlaylistInfo(url)
                if (playlistRes.isSuccess && playlistRes.getOrThrow().entries.size > 1) {
                    _uiState.value = ShareSheetUiState.PlaylistPickerReady(playlistRes.getOrThrow())
                    return@launch
                }
            }

            val ytResult = ytDlpEngine.fetchMediaInfo(url)
            if (ytResult.isSuccess) {
                val info = ytResult.getOrThrow()
                if (instantSave) {
                    val prefs = userPrefsRepository.getDownloadPrefsSnapshot()
                    val best = if (prefs.videoContainer.equals("MKV", ignoreCase = true) && info.mkvVideoFormats.isNotEmpty()) {
                        info.mkvVideoFormats.first()
                    } else {
                        YtDlpEngine.pickPreferredFormat(info, prefs.qualityPreference)
                    }
                    downloadQueueManager.enqueue(mediaInfo = info, format = best, incognito = prefs.incognitoMode)
                    _uiState.value = ShareSheetUiState.Enqueued(info.title)
                } else {
                    _uiState.value = ShareSheetUiState.FormatPickerReady(info)
                }
                return@launch
            }

            if (preExtractedCandidates.isNotEmpty()) {
                if (instantSave) startDownload(preExtractedCandidates) else _uiState.value = ShareSheetUiState.PreviewReady(preExtractedCandidates)
                return@launch
            }

            // Fallback to legacy extractor (if not already tried above)
            if (parsedPreCheck != null && !shouldTryFastNativeFirst) {
                val extraction = extractMediaUseCase(parsedPreCheck)
                if (extraction.isSuccess) {
                    val candidates = extraction.getOrThrow()
                    if (instantSave) {
                        startDownload(candidates)
                    } else {
                        _uiState.value = ShareSheetUiState.PreviewReady(candidates)
                    }
                    return@launch
                }
            }

            val error = AppErrorMapper.fromThrowable(ytResult.exceptionOrNull(), "Failed to extract media")
            _uiState.value = ShareSheetUiState.Error(error)
        }
    }

    fun enqueueFormat(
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
        _uiState.value = ShareSheetUiState.Enqueued(mediaInfo.title)
    }

    fun enqueuePlaylist(
        playlist: StowPlaylistInfo,
        entries: List<StowPlaylistEntry>,
        mode: String
    ) {
        val count = enqueuePlaylistUseCase(playlist, entries, mode)
        _uiState.value = ShareSheetUiState.Enqueued("$count playlist item${if (count == 1) "" else "s"}")
    }

    fun startDownload(candidates: List<MediaCandidate>) {
        if (candidates.isEmpty()) return

        viewModelScope.launch {
            val initialMap = candidates.associate { it.slideIndex to (DownloadProgress.Queued as DownloadProgress) }
            _uiState.value = ShareSheetUiState.Downloading(initialMap)

            downloadMediaUseCase(candidates)
                .transformWhile { currentMap ->
                    emit(currentMap)
                    currentMap.isEmpty() || currentMap.values.any {
                        it is DownloadProgress.Queued || it is DownloadProgress.Running
                    }
                }
                .collect { currentMap ->
                    val allCompleted = currentMap.isNotEmpty() && currentMap.values.all { it is DownloadProgress.Completed }
                    val firstFailure = currentMap.values.filterIsInstance<DownloadProgress.Failed>().firstOrNull()
                    val anyRunning = currentMap.values.any { it is DownloadProgress.Queued || it is DownloadProgress.Running }

                    when {
                        allCompleted -> {
                            _uiState.value = ShareSheetUiState.Completed(currentMap.size)
                        }
                        !anyRunning && firstFailure != null -> {
                            _uiState.value = ShareSheetUiState.Error(firstFailure.error)
                        }
                        else -> {
                            _uiState.value = ShareSheetUiState.Downloading(currentMap)
                        }
                    }
                }
        }
    }

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ShareReceiverViewModel(
                        validateUrlUseCase = container.validateUrlUseCase,
                        extractMediaUseCase = container.extractMediaUseCase,
                        downloadMediaUseCase = container.downloadMediaUseCase,
                        enqueuePlaylistUseCase = container.enqueuePlaylistUseCase,
                        userPrefsRepository = container.userPrefsRepository,
                        ytDlpEngine = container.ytDlpEngine,
                        downloadQueueManager = container.downloadQueueManager
                    ) as T
                }
            }
    }
}
