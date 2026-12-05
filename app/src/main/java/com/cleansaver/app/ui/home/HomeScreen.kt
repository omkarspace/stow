package com.cleansaver.app.ui.home

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cleansaver.app.core.error.AppErrorMapper
import com.cleansaver.app.core.util.AndroidIntentHelper
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.core.util.StowHaptics
import com.cleansaver.app.data.engine.QueueTaskStatus
import com.cleansaver.app.data.local.DownloadedMediaEntity
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.DownloadProgress
import com.cleansaver.app.domain.model.MediaCandidate
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.ui.common.UiEffect
import com.cleansaver.app.ui.components.FormatPickerBottomSheet
import com.cleansaver.app.ui.components.MediaPreviewDialog
import com.cleansaver.app.ui.components.PlaylistPickerBottomSheet
import com.cleansaver.app.ui.components.StowActionButton
import com.cleansaver.app.ui.components.StowCanvasHeader
import com.cleansaver.app.ui.components.StowDarkBadge
import com.cleansaver.app.ui.components.StowDarkBlock
import com.cleansaver.app.ui.components.StowExtractionShimmerBlock
import com.cleansaver.app.ui.components.StowLavenderBadge
import com.cleansaver.app.ui.components.StowSegmentedProgressBar
import com.cleansaver.app.ui.components.StowTactileBackground
import com.cleansaver.app.ui.home.components.ActiveDownloadBanner
import com.cleansaver.app.ui.home.components.ClipboardSuggestionBanner
import com.cleansaver.app.ui.home.components.HomeErrorCard
import com.cleansaver.app.ui.library.LibraryViewModel
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowCharcoal
import com.cleansaver.app.ui.theme.StowGraphite
import com.cleansaver.app.ui.theme.StowGunmetal
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowOnVermilion
import com.cleansaver.app.ui.theme.StowVermilion
import com.cleansaver.app.ui.theme.SuccessGreenDark
import com.cleansaver.app.ui.theme.platformAuraColor
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    libraryViewModel: LibraryViewModel,
    snackbarHostState: SnackbarHostState,
    clipboardSuggestion: String? = null,
    onUseClipboardSuggestion: (String) -> Unit = {},
    onDismissClipboardSuggestion: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onUpdateYtDlp: () -> Unit = {},
    onPlayAudio: (DownloadedMediaEntity) -> Unit = {},
    hasMiniPlayer: Boolean = false,
    bottomBarPadding: Dp = 96.dp,
    isVaultLocked: Boolean = false
) {
    val state by viewModel.uiState.collectAsState()
    val libraryState by libraryViewModel.uiState.collectAsState()
    val queueTasks by viewModel.queueTasks.collectAsState()
    val presets by viewModel.presets.collectAsState()
    val defaultVideoContainer by viewModel.defaultVideoContainer.collectAsState()
    val subtitleLang by viewModel.subtitleLang.collectAsState()
    val defaultIncognito by viewModel.defaultIncognito.collectAsState()

    val context = LocalContext.current
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    val activeTask = remember(queueTasks) {
        queueTasks.firstOrNull {
            it.status == QueueTaskStatus.DOWNLOADING || it.status == QueueTaskStatus.QUEUED
        }
    }

    val detectedPlatform = remember(state.inputUrl) { FormatUtils.detectPlatformLabel(state.inputUrl) }
    val clipboardPlatform = remember(clipboardSuggestion) {
        clipboardSuggestion?.let { FormatUtils.detectPlatformLabel(it) }
    }
    val activeAuraColor = remember(detectedPlatform, clipboardPlatform) {
        val label = detectedPlatform ?: clipboardPlatform
        if (label != null) platformAuraColor(label) else Color.Transparent
    }

    var previewCandidate by remember { mutableStateOf<MediaCandidate?>(null) }
    var previewRecentItem by remember { mutableStateOf<DownloadedMediaEntity?>(null) }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is UiEffect.ShowSnackbar -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    LaunchedEffect(state.actionBannerMessage) {
        state.actionBannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    fun copyWithSnackbar(label: String, text: String) {
        StowHaptics.tick(view)
        AndroidIntentHelper.copyToClipboard(context, label, text)
        scope.launch { snackbarHostState.showSnackbar("$label copied to clipboard") }
    }

    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val dockBottomPadding = if (imeBottomPx > 0) 8.dp else (bottomBarPadding + 8.dp).coerceAtLeast(if (hasMiniPlayer) 160.dp else 94.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        // Tactile Hardware Dot-Matrix Canvas + Live Platform Aura
        StowTactileBackground(auraColor = activeAuraColor)

        // Upper Scrollable Editorial Canvas
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = dockBottomPadding + 148.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Minimal Hardware Top Bar with Nightly LED & Settings Gear
            StowCanvasHeader(
                title = "STOW®",
                badgeText = "NIGHTLY",
                showBrandMark = true,
                showLiveDot = true,
                onOpenSettings = onOpenSettings
            )

            // 2. Crisp Unboxed Editorial Headline
            Column(modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)) {
                Text(
                    text = "Drop a link.\nKeep it forever.",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 38.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "YOUTUBE · INSTAGRAM · TIKTOK · X · REDDIT · 1,000+ SITES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.52f)
                )
            }

            // 3. Floating Smart Clipboard Card (with instant FETCH / MP3 / 720P)
            AnimatedVisibility(
                visible = !clipboardSuggestion.isNullOrBlank() && state.inputUrl.isBlank(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                clipboardSuggestion?.let { clipUrl ->
                    ClipboardSuggestionBanner(
                        url = clipUrl,
                        onUse = { onUseClipboardSuggestion(clipUrl) },
                        onQuickMp3 = {
                            onDismissClipboardSuggestion()
                            viewModel.onUrlChanged(clipUrl)
                            viewModel.onQuickExtract("AUDIO_MP3")
                        },
                        onQuick720p = {
                            onDismissClipboardSuggestion()
                            viewModel.onUrlChanged(clipUrl)
                            viewModel.onQuickExtract("VIDEO_720")
                        },
                        onDismiss = onDismissClipboardSuggestion
                    )
                }
            }

            // 4. Shimmer Skeleton while Fetching (with 1-tap Cancel)
            AnimatedVisibility(
                visible = state.isValidating || state.isExtracting,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StowExtractionShimmerBlock(
                        stageLabel = state.extractionStatus?.uppercase() ?: "FETCHING FORMATS"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { viewModel.cancelFetch() }) {
                            Text(
                                text = "CANCEL FETCH",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }

            // 5. Error Block
            AnimatedVisibility(
                visible = state.error != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                state.error?.let { err ->
                    HomeErrorCard(
                        error = err,
                        onUpdateYtDlp = {
                            viewModel.dismissError()
                            onUpdateYtDlp()
                        },
                        onOpenSettings = {
                            viewModel.dismissError()
                            onOpenSettings()
                        },
                        onRetry = { viewModel.onExtract() },
                        onDismiss = { viewModel.dismissError() }
                    )
                }
            }

            // 6. Live Active Download Banner
            AnimatedVisibility(
                visible = activeTask != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                activeTask?.let { task ->
                    ActiveDownloadBanner(task = task, onOpenQueue = onOpenQueue)
                }
            }

            // 7. Horizontal "Recently Stowed" Carousel Strip (hidden when Biometric Vault Lock is active)
            if (!isVaultLocked && state.extractedCandidates.isEmpty() && !state.isExtracting && !state.isValidating) {
                val recents = libraryState.allItems.take(8)
                if (recents.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "RECENTLY STOWED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                            Text(
                                text = "VAULT (${libraryState.totalCount}) →",
                                style = MaterialTheme.typography.labelSmall,
                                color = StowVermilion,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onOpenLibrary)
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            recents.forEach { item ->
                                val isAudio = item.mediaType == "AUDIO"
                                Surface(
                                    modifier = Modifier
                                        .width(126.dp)
                                        .height(158.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            StowHaptics.tick(view)
                                            if (isAudio) onPlayAudio(item) else previewRecentItem = item
                                        },
                                    shape = RoundedCornerShape(16.dp),
                                    color = StowCharcoal,
                                    border = BorderStroke(1.dp, StowGunmetal)
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        if (isAudio) {
                                            Icon(
                                                imageVector = Icons.Default.AudioFile,
                                                contentDescription = item.title,
                                                tint = StowVermilion,
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .align(Alignment.Center)
                                            )
                                        } else {
                                            AsyncImage(
                                                model = Uri.parse(item.mediaStoreUri),
                                                contentDescription = item.title,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(62.dp)
                                                .align(Alignment.BottomCenter)
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(Color.Transparent, StowCharcoal.copy(alpha = 0.94f))
                                                    )
                                                )
                                        )
                                        val badge = when {
                                            item.durationSec > 0 -> FormatUtils.formatDurationSec(item.durationSec)
                                            isAudio -> "AUDIO"
                                            item.mediaType == "VIDEO" -> "VIDEO"
                                            else -> "PHOTO"
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = StowCharcoal.copy(alpha = 0.82f),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(7.dp)
                                        ) {
                                            Text(
                                                text = badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StowInkOnDark,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = item.title.ifBlank { item.fileName.substringBeforeLast('.') },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StowInkOnDark,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(horizontal = 9.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("UP TO 4K MKV", "CAROUSELS", "100% LOCAL").forEach { tag ->
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.16f))
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 8. Multi-Slide Carousel / Highlight / Gallery Preview
            AnimatedVisibility(
                visible = state.extractedCandidates.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val pagerState = rememberPagerState(pageCount = { state.extractedCandidates.size })

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.extractedCandidates.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SLIDE ${pagerState.currentPage + 1}/${state.extractedCandidates.size} · ${state.selectedIndices.size} SELECTED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            TextButton(
                                onClick = {
                                    if (state.selectedIndices.size == state.extractedCandidates.size) {
                                        viewModel.deselectAllCandidates()
                                    } else {
                                        viewModel.selectAllCandidates()
                                    }
                                }
                            ) {
                                Text(
                                    text = if (state.selectedIndices.size == state.extractedCandidates.size) "DESELECT ALL" else "SELECT ALL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StowVermilion
                                )
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        pageSpacing = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { index ->
                        val candidate = state.extractedCandidates[index]
                        val isSelected = state.selectedIndices.contains(index)
                        val progress = state.downloadProgressMap[candidate.slideIndex]

                        StowDarkBlock {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { viewModel.toggleCandidateSelection(index) },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = StowVermilion,
                                            uncheckedColor = StowInkMutedOnDark,
                                            checkmarkColor = StowOnVermilion
                                        )
                                    )
                                    Column {
                                        Text(
                                            text = if (candidate.mediaType == MediaType.VIDEO) "Video" else "Photo",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = StowInkOnDark
                                        )
                                        Text(
                                            text = candidate.creatorHandle?.let { "@$it" } ?: candidate.platform.displayName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = StowInkMutedOnDark
                                        )
                                    }
                                }
                                StowLavenderBadge(text = candidate.platform.displayName)
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 10f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(StowGraphite)
                                    .clickable { previewCandidate = candidate },
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = candidate.thumbnailUrl ?: candidate.downloadUrl,
                                    contentDescription = "Media preview",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                if (candidate.mediaType == MediaType.VIDEO) {
                                    Surface(shape = CircleShape, color = StowCharcoal.copy(alpha = 0.8f)) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Preview",
                                            tint = StowVermilion,
                                            modifier = Modifier
                                                .padding(10.dp)
                                                .size(28.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (candidate.mediaType == MediaType.VIDEO) {
                                    TextButton(onClick = { viewModel.onDownloadAudio(candidate) }) {
                                        Icon(Icons.Default.AudioFile, contentDescription = null, tint = StowVermilion, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("AUDIO", style = MaterialTheme.typography.labelSmall, color = StowInkOnDark)
                                    }
                                }
                                if (!candidate.thumbnailUrl.isNullOrBlank()) {
                                    TextButton(onClick = { viewModel.onDownloadCover(candidate) }) {
                                        Icon(Icons.Default.Image, contentDescription = null, tint = StowVermilion, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("COVER", style = MaterialTheme.typography.labelSmall, color = StowInkOnDark)
                                    }
                                }
                                if (!candidate.caption.isNullOrBlank()) {
                                    TextButton(onClick = { copyWithSnackbar("Caption", candidate.caption) }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = StowVermilion, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("CAPTION", style = MaterialTheme.typography.labelSmall, color = StowInkOnDark)
                                    }
                                }
                            }

                            if (progress != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                when (progress) {
                                    is DownloadProgress.Running -> StowSegmentedProgressBar(percent = progress.percent)
                                    is DownloadProgress.Completed -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessGreenDark, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Saved", style = MaterialTheme.typography.bodySmall, color = SuccessGreenDark)
                                            }
                                            Row {
                                                val mime = if (candidate.mediaType == MediaType.VIDEO) "video/*" else "image/*"
                                                IconButton(
                                                    onClick = { AndroidIntentHelper.openMedia(context, progress.mediaStoreUri, mime) },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.OpenInNew, contentDescription = "Open", tint = StowInkOnDark, modifier = Modifier.size(16.dp))
                                                }
                                                IconButton(
                                                    onClick = { AndroidIntentHelper.shareMedia(context, progress.mediaStoreUri, mime) },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.Share, contentDescription = "Share", tint = StowInkOnDark, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                    is DownloadProgress.Failed -> Text(formatAppError(progress.error), style = MaterialTheme.typography.bodySmall, color = ErrorRedDark)
                                    else -> {}
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${state.selectedIndices.size} slide${if (state.selectedIndices.size != 1) "s" else ""} ready",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = {
                                    StowHaptics.snap(view)
                                    viewModel.enqueueSelectedCandidatesToQueue()
                                    onOpenQueue()
                                },
                                enabled = state.selectedIndices.isNotEmpty()
                            ) {
                                Text(
                                    text = "QUEUE STACK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StowVermilion
                                )
                            }
                            StowActionButton(
                                text = if (state.isDownloading) "Saving" else "Save",
                                onClick = { viewModel.onDownload(force = false) },
                                enabled = state.selectedIndices.isNotEmpty(),
                                isLoading = state.isDownloading
                            )
                        }
                    }
                }
            }
        }

        // =========================================================================
        // THUMB-FIRST LOWER DROPZONE DOCK (Anchored right above the floating nav!)
        // =========================================================================
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .padding(start = 12.dp, end = 12.dp, bottom = dockBottomPadding)
                .fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = StowCharcoal,
            border = BorderStroke(
                width = 1.2.dp,
                color = if (detectedPlatform != null) platformAuraColor(detectedPlatform) else StowGunmetal
            ),
            shadowElevation = 14.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Tactile 1-Tap Preset Pills Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (detectedPlatform != null) {
                        StowLavenderBadge(text = detectedPlatform)
                    }
                    presets.forEach { preset ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    StowHaptics.tick(view)
                                    keyboard?.hide()
                                    if (state.inputUrl.isBlank()) {
                                        val clip = AndroidIntentHelper.readClipboardText(context)
                                        val clipUrl = FormatUtils.extractUrls(clip).firstOrNull()
                                        if (!clipUrl.isNullOrBlank()) {
                                            viewModel.onUrlChanged(clipUrl)
                                            viewModel.onQuickPreset(preset)
                                        } else {
                                            scope.launch { snackbarHostState.showSnackbar("Paste or copy a media link first") }
                                        }
                                    } else {
                                        viewModel.onQuickPreset(preset)
                                    }
                                },
                            shape = RoundedCornerShape(9.dp),
                            color = StowGraphite,
                            border = BorderStroke(1.dp, StowGunmetal)
                        ) {
                            Text(
                                text = "⚡ ${preset.name.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StowInkOnDark,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // URL Input + Paste/Clear + Signal Vermilion STOW CTA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.inputUrl,
                        onValueChange = { viewModel.onUrlChanged(it) },
                        placeholder = {
                            Text(
                                text = "Paste any video, photo, or playlist link...",
                                style = MaterialTheme.typography.bodySmall,
                                color = StowInkMutedOnDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            if (state.inputUrl.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        StowHaptics.tick(view)
                                        viewModel.onUrlChanged("")
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear", tint = StowInkMutedOnDark, modifier = Modifier.size(17.dp))
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        StowHaptics.tick(view)
                                        val text = AndroidIntentHelper.readClipboardText(context)
                                        if (text.isNotBlank()) {
                                            viewModel.onPaste(text)
                                        }
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = StowVermilion, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(13.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = StowInkOnDark,
                            unfocusedTextColor = StowInkOnDark,
                            focusedBorderColor = StowVermilion,
                            unfocusedBorderColor = StowGunmetal,
                            cursorColor = StowVermilion,
                            focusedContainerColor = StowGraphite,
                            unfocusedContainerColor = StowGraphite
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                keyboard?.hide()
                                viewModel.onExtract()
                            }
                        )
                    )

                    StowActionButton(
                        text = if (state.isValidating || state.isExtracting) "..." else "Stow",
                        onClick = {
                            keyboard?.hide()
                            viewModel.onExtract()
                        },
                        enabled = state.inputUrl.isNotBlank(),
                        isLoading = state.isValidating || state.isExtracting
                    )
                }
            }
        }
    }

    // Visual Quality Deck Format Picker Bottom Sheet
    state.pendingMediaInfo?.let { info ->
        FormatPickerBottomSheet(
            mediaInfo = info,
            defaultVideoContainer = defaultVideoContainer,
            subtitleLang = subtitleLang,
            defaultIncognito = defaultIncognito,
            onDownload = { format, subs, thumb, incognito ->
                viewModel.enqueueDownload(info, format, subs, thumb, incognito)
            },
            onDismiss = { viewModel.dismissFormatSheet() }
        )
    }

    state.pendingPlaylistInfo?.let { playlist ->
        PlaylistPickerBottomSheet(
            playlist = playlist,
            onQueueSelected = { entries, mode ->
                viewModel.enqueuePlaylistEntries(playlist, entries, mode)
            },
            onDismiss = { viewModel.dismissPlaylistSheet() }
        )
    }

    previewCandidate?.let { candidate ->
        MediaPreviewDialog(
            mediaUriOrUrl = candidate.downloadUrl,
            isVideo = candidate.mediaType == MediaType.VIDEO,
            title = if (candidate.mediaType == MediaType.VIDEO) "Video Preview" else "Photo Preview",
            onDismiss = { previewCandidate = null }
        )
    }

    previewRecentItem?.let { item ->
        MediaPreviewDialog(
            mediaUriOrUrl = item.mediaStoreUri,
            isVideo = item.mediaType == "VIDEO",
            isAudio = item.mediaType == "AUDIO",
            title = item.title.ifBlank { item.fileName },
            onDismiss = { previewRecentItem = null }
        )
    }

    if (state.showDuplicatePrompt) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDuplicatePrompt() },
            containerColor = StowCharcoal,
            title = { Text("Already stowed", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark) },
            text = {
                Text(
                    text = "This post is already in your vault. Save another copy?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StowInkMutedOnDark
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onDownload(force = true) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StowVermilion, contentColor = StowOnVermilion),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("SAVE AGAIN", style = MaterialTheme.typography.labelSmall)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDuplicatePrompt() }) {
                    Text("CANCEL", color = StowInkMutedOnDark, style = MaterialTheme.typography.labelSmall)
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }
}

internal fun formatAppError(err: AppError): String = AppErrorMapper.toUserMessage(err)

internal fun formatBytes(bytes: Long): String = FormatUtils.formatBytes(bytes)
