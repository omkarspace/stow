package com.cleansaver.app.ui.home

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleansaver.app.data.engine.QueueTaskStatus
import com.cleansaver.app.data.local.DownloadedMediaEntity
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.DownloadProgress
import com.cleansaver.app.domain.model.MediaCandidate
import com.cleansaver.app.domain.model.MediaType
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
import com.cleansaver.app.ui.library.LibraryViewModel
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowPineDark
import com.cleansaver.app.ui.theme.StowPineElevated
import com.cleansaver.app.ui.theme.StowPineMuted
import com.cleansaver.app.ui.theme.SuccessGreenDark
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
    onUpdateYtDlp: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val libraryState by libraryViewModel.uiState.collectAsState()
    val queueTasks by viewModel.queueTasks.collectAsState()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    val activeTask = remember(queueTasks) {
        queueTasks.firstOrNull {
            it.status == QueueTaskStatus.DOWNLOADING || it.status == QueueTaskStatus.QUEUED
        }
    }

    val detectedPlatform = remember(state.inputUrl) { detectPlatformLabel(state.inputUrl) }

    var previewCandidate by remember { mutableStateOf<MediaCandidate?>(null) }
    var previewRecentItem by remember { mutableStateOf<DownloadedMediaEntity?>(null) }

    LaunchedEffect(state.actionBannerMessage) {
        state.actionBannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    fun copyWithSnackbar(label: String, text: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        scope.launch { snackbarHostState.showSnackbar("$label copied to clipboard") }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Lightweight Canvas-Direct Swiss Top Header with Micro-Reel Brand Mark
        StowCanvasHeader(
            title = "STOW®",
            badgeText = "YT-DLP · 1000+",
            showBrandMark = true
        )

        // 2. Smart Clipboard Detection Pill
        AnimatedVisibility(
            visible = !clipboardSuggestion.isNullOrBlank() && state.inputUrl.isBlank(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            clipboardSuggestion?.let { clipUrl ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUseClipboardSuggestion(clipUrl)
                        },
                    shape = RoundedCornerShape(18.dp),
                    color = StowLavender
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = null,
                            tint = StowPineDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val clipPlatform = detectPlatformLabel(clipUrl) ?: "LINK"
                            Text(
                                text = "$clipPlatform IN CLIPBOARD · TAP TO FETCH",
                                style = MaterialTheme.typography.labelSmall,
                                color = StowPineDark
                            )
                            Text(
                                text = clipUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = StowPineDark.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismissClipboardSuggestion, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Clear, contentDescription = "Dismiss", tint = StowPineDark, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // 3. Single Hero Dark Modular Block
        StowDarkBlock {
            Text(
                text = "Save anything,\nanywhere.",
                style = MaterialTheme.typography.headlineLarge,
                color = StowInkOnDark
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "YouTube · Instagram · TikTok · X · Reddit · 1,000+ sites",
                style = MaterialTheme.typography.bodySmall,
                color = StowInkMutedOnDark
            )

            Spacer(modifier = Modifier.height(18.dp))

            OutlinedTextField(
                value = state.inputUrl,
                onValueChange = { viewModel.onUrlChanged(it) },
                placeholder = {
                    Text(
                        text = "Paste any video or audio URL...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StowInkMutedOnDark
                    )
                },
                trailingIcon = {
                    if (state.inputUrl.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onUrlChanged("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear", tint = StowInkMutedOnDark, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    if (clipboard?.hasPrimaryClip() == true &&
                                        clipboard.primaryClipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true
                                    ) {
                                        val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                                        viewModel.onPaste(text)
                                    }
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = StowLavender
                        ) {
                            Text(
                                text = "PASTE",
                                style = MaterialTheme.typography.labelSmall,
                                color = StowPineDark,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(
                    onGo = {
                        keyboard?.hide()
                        viewModel.onExtract()
                    }
                ),
                minLines = 1,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = StowInkOnDark,
                    unfocusedTextColor = StowInkOnDark,
                    cursorColor = StowLavender,
                    focusedBorderColor = StowLavender,
                    unfocusedBorderColor = StowPineMuted,
                    focusedContainerColor = StowPineElevated,
                    unfocusedContainerColor = StowPineElevated
                )
            )

            // Live Platform Detection Pill inside Hero Block
            AnimatedVisibility(visible = detectedPlatform != null) {
                detectedPlatform?.let { platform ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StowLavenderBadge(text = platform)
                        Text(
                            text = "Ready to fetch formats",
                            style = MaterialTheme.typography.bodySmall,
                            color = StowInkMutedOnDark
                        )
                    }
                }
            }
        }

        // 4. Light-Canvas Contrast Action Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                StowDarkBadge(text = if (state.isExtracting) "FETCHING FORMATS" else "100% ON-DEVICE")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = state.extractionStatus
                        ?: if (state.inputUrl.isBlank()) "Paste or share any link" else "Tap fetch to pick quality",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            StowActionButton(
                text = if (state.isValidating || state.isExtracting) "Fetching" else "Fetch",
                onClick = {
                    keyboard?.hide()
                    viewModel.onExtract()
                },
                enabled = state.inputUrl.isNotBlank(),
                isLoading = state.isValidating || state.isExtracting
            )

            // 1-Tap Quick Action Presets when a URL is present
            AnimatedVisibility(visible = state.inputUrl.isNotBlank() && !state.isExtracting) {
                Row(
                    modifier = Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                keyboard?.hide()
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.onQuickExtract("AUDIO_MP3")
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = StowPineElevated,
                        border = BorderStroke(1.dp, StowPineMuted)
                    ) {
                        Text(
                            text = "⚡ QUICK MP3",
                            style = MaterialTheme.typography.labelSmall,
                            color = StowInkOnDark,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                keyboard?.hide()
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.onQuickExtract("VIDEO_720")
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = StowPineElevated,
                        border = BorderStroke(1.dp, StowPineMuted)
                    ) {
                        Text(
                            text = "⚡ 720P SAVER",
                            style = MaterialTheme.typography.labelSmall,
                            color = StowInkOnDark,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // Shimmer Skeleton while Fetching (with 1-tap Cancel)
        AnimatedVisibility(
            visible = state.isValidating || state.isExtracting,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

        // Error Block
        AnimatedVisibility(
            visible = state.error != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            state.error?.let { err ->
                StowDarkBlock {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ErrorRedDark, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Unable to fetch media", style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(formatAppError(err), style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (err is AppError.YouTubeBotCheck || err is AppError.ParserOutdated) {
                            TextButton(onClick = {
                                viewModel.dismissError()
                                onUpdateYtDlp()
                            }) {
                                Text("UPDATE YT-DLP", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                            }
                        } else if (err is AppError.CookiesRequired || err is AppError.WifiOnlyBlocked || err is AppError.PrivateAccountNotSupported) {
                            TextButton(onClick = {
                                viewModel.dismissError()
                                onOpenSettings()
                            }) {
                                Text("OPEN SETTINGS", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        TextButton(onClick = { viewModel.onExtract() }) {
                            Text("RETRY", color = StowInkOnDark, style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { viewModel.dismissError() }) {
                            Text("DISMISS", color = StowInkMutedOnDark, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // 5. Single Live Active Download Card (only when a download is running)
        AnimatedVisibility(
            visible = activeTask != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            activeTask?.let { task ->
                StowDarkBlock {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.mediaInfo.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = StowInkOnDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val subtitle = if (task.phase.isNotBlank()) {
                                "⚙ ${task.phase}"
                            } else {
                                listOfNotNull(
                                    task.format.label,
                                    task.speed.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = StowInkMutedOnDark,
                                maxLines = 1
                            )
                        }
                        TextButton(onClick = onOpenQueue) {
                            Text("QUEUE →", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    StowSegmentedProgressBar(percent = task.percent)
                }
            }
        }

        // 6. Lightweight Canvas-Direct "Recently Stowed" 3-Tile Strip (Zero Heavy Box Clutter)
        if (state.extractedCandidates.isEmpty() && !state.isExtracting && !state.isValidating) {
            val recents = libraryState.items.take(3)
            if (recents.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "RECENTLY STOWED",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                        Text(
                            text = "LIBRARY (${libraryState.totalCount}) →",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenLibrary)
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        recents.forEach { item ->
                            val isAudio = item.mediaType == "AUDIO"
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(4f / 5f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        if (isAudio) {
                                            try {
                                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(Uri.parse(item.mediaStoreUri), "audio/*")
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(intent)
                                            } catch (_: Exception) {}
                                        } else {
                                            previewRecentItem = item
                                        }
                                    },
                                shape = RoundedCornerShape(16.dp),
                                color = StowPineElevated
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    if (isAudio) {
                                        Icon(
                                            imageVector = Icons.Default.AudioFile,
                                            contentDescription = item.title,
                                            tint = StowLavender,
                                            modifier = Modifier
                                                .size(28.dp)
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
                                            .height(54.dp)
                                            .align(Alignment.BottomCenter)
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color.Transparent, StowPineDark.copy(alpha = 0.9f))
                                                )
                                            )
                                    )
                                    Text(
                                        text = item.title.ifBlank { item.fileName.substringBeforeLast('.') },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StowInkOnDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(horizontal = 8.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                        repeat((3 - recents.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                // Clean, breathable capability pills on first launch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("UP TO 4K MP4", "MP3 / M4A AUDIO", "ZERO ADS").forEach { tag ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f))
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

        // 7. Legacy Photo / Carousel Fallback Preview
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
                            text = "Slide ${pagerState.currentPage + 1}/${state.extractedCandidates.size} · ${state.selectedIndices.size} selected",
                            style = MaterialTheme.typography.bodySmall,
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
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    pageSpacing = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) { pageIndex ->
                    val candidate = state.extractedCandidates[pageIndex]
                    val isSelected = state.selectedIndices.contains(pageIndex)
                    val progress = state.downloadProgressMap[candidate.slideIndex]

                    StowDarkBlock {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.extractedCandidates.size > 1) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { viewModel.toggleCandidateSelection(pageIndex) },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = StowLavender,
                                        checkmarkColor = StowPineDark,
                                        uncheckedColor = StowInkMutedOnDark
                                    )
                                )
                            }
                            StowLavenderBadge(
                                text = "${candidate.platform.displayName} · ${if (candidate.mediaType == MediaType.VIDEO) "VIDEO" else "PHOTO"}"
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = candidate.creatorHandle?.let { "@$it" } ?: candidate.shortcode,
                                style = MaterialTheme.typography.bodySmall,
                                color = StowInkMutedOnDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        val previewImageUrl = candidate.thumbnailUrl
                            ?: candidate.downloadUrl.takeIf { candidate.mediaType == MediaType.IMAGE }

                        if (previewImageUrl != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(StowPineElevated)
                                    .clickable { previewCandidate = candidate }
                            ) {
                                AsyncImage(
                                    model = previewImageUrl,
                                    contentDescription = "Media preview",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                if (candidate.mediaType == MediaType.VIDEO) {
                                    Surface(
                                        shape = CircleShape,
                                        color = StowPineDark.copy(alpha = 0.8f),
                                        modifier = Modifier
                                            .size(44.dp)
                                            .align(Alignment.Center)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = StowLavender, modifier = Modifier.padding(10.dp))
                                    }
                                }
                            }
                        }

                        candidate.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                            Spacer(modifier = Modifier.height(10.dp))
                            val hashtags = remember(caption) { candidate.extractHashtags() }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { copyWithSnackbar("Caption", caption) }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = StowLavender, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("COPY CAPTION", style = MaterialTheme.typography.labelSmall, color = StowInkOnDark)
                                }
                                if (hashtags.isNotEmpty()) {
                                    TextButton(onClick = { copyWithSnackbar("Hashtags", hashtags.joinToString(" ")) }) {
                                        Icon(Icons.Default.Tag, contentDescription = null, tint = StowLavender, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("TAGS (${hashtags.size})", style = MaterialTheme.typography.labelSmall, color = StowInkOnDark)
                                    }
                                }
                            }
                        }

                        if (candidate.mediaType == MediaType.VIDEO) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.onDownloadAudio(candidate) },
                                    enabled = !state.isDownloading,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, StowPineMuted)
                                ) {
                                    Icon(Icons.Default.AudioFile, contentDescription = null, tint = StowLavender, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("AUDIO .M4A", style = MaterialTheme.typography.labelSmall, color = StowInkOnDark)
                                }
                                if (!candidate.thumbnailUrl.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = { viewModel.onDownloadCover(candidate) },
                                        enabled = !state.isDownloading,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, StowPineMuted)
                                    ) {
                                        Icon(Icons.Default.Image, contentDescription = null, tint = StowLavender, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("COVER", style = MaterialTheme.typography.labelSmall, color = StowInkOnDark)
                                    }
                                }
                            }
                        }

                        if (progress != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            when (progress) {
                                is DownloadProgress.Running -> StowSegmentedProgressBar(percent = progress.percent)
                                is DownloadProgress.Completed -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessGreenDark, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Saved · ${progress.fileName}", style = MaterialTheme.typography.bodySmall, color = SuccessGreenDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Row {
                                            IconButton(
                                                onClick = {
                                                    try {
                                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                            setDataAndType(Uri.parse(progress.mediaStoreUri), if (candidate.mediaType == MediaType.VIDEO) "video/*" else "image/*")
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        context.startActivity(viewIntent)
                                                    } catch (_: Exception) {}
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(Icons.Default.OpenInNew, contentDescription = "Open", tint = StowInkOnDark, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    try {
                                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                            type = if (candidate.mediaType == MediaType.VIDEO) "video/*" else "image/*"
                                                            putExtra(Intent.EXTRA_STREAM, Uri.parse(progress.mediaStoreUri))
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        context.startActivity(Intent.createChooser(shareIntent, "Share Media"))
                                                    } catch (_: Exception) {}
                                                },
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
                        text = "${state.selectedIndices.size} item${if (state.selectedIndices.size > 1) "s" else ""} ready",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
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

    // Seal-style Stow Swiss Format Picker Bottom Sheet
    state.pendingMediaInfo?.let { info ->
        FormatPickerBottomSheet(
            mediaInfo = info,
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
            title = item.title.ifBlank { item.fileName },
            onDismiss = { previewRecentItem = null }
        )
    }

    if (state.showDuplicatePrompt) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDuplicatePrompt() },
            containerColor = StowPineDark,
            title = { Text("Already stowed", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark) },
            text = {
                Text(
                    text = "This post is already in your library. Save another copy?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StowInkMutedOnDark
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onDownload(force = true) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StowLavender, contentColor = StowPineDark),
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
            shape = RoundedCornerShape(22.dp)
        )
    }
}

private fun detectPlatformLabel(raw: String): String? {
    val trimmed = raw.trim()
    if (!trimmed.contains("http://", ignoreCase = true) && !trimmed.contains("https://", ignoreCase = true)) {
        return null
    }
    val urls = Regex("""https?://\S+""", RegexOption.IGNORE_CASE).findAll(trimmed).count()
    if (urls > 1) return "BATCH · $urls LINKS"
    return when {
        trimmed.contains("youtube.com", true) || trimmed.contains("youtu.be", true) -> "YOUTUBE"
        trimmed.contains("instagram.com", true) || trimmed.contains("instagr.am", true) -> "INSTAGRAM"
        trimmed.contains("tiktok.com", true) -> "TIKTOK"
        trimmed.contains("x.com", true) || trimmed.contains("twitter.com", true) -> "X / TWITTER"
        trimmed.contains("reddit.com", true) || trimmed.contains("redd.it", true) -> "REDDIT"
        trimmed.contains("threads.net", true) || trimmed.contains("threads.com", true) -> "THREADS"
        trimmed.contains("pinterest.", true) || trimmed.contains("pin.it", true) -> "PINTEREST"
        trimmed.contains("soundcloud.com", true) -> "SOUNDCLOUD"
        trimmed.contains("twitch.tv", true) -> "TWITCH"
        trimmed.contains("vimeo.com", true) -> "VIMEO"
        trimmed.contains("facebook.com", true) || trimmed.contains("fb.watch", true) -> "FACEBOOK"
        else -> "WEB LINK"
    }
}

internal fun formatAppError(err: AppError): String = when (err) {
    is AppError.InvalidUrl -> "Enter a valid http:// or https:// media link from any supported site."
    is AppError.StoriesNotSupported -> "Stories require login cookies. Import cookies.txt in Settings to access them."
    is AppError.PrivateAccountNotSupported -> "This media is private. If you have access, import cookies.txt in Settings."
    is AppError.PostNotFound -> "Media not found or has been removed."
    is AppError.NetworkRateLimited -> "Rate-limited by the platform. Wait a moment, switch networks, or import cookies.txt in Settings."
    is AppError.ParserOutdated -> "Could not parse this link. Try updating yt-dlp (Nightly channel) in Settings."
    is AppError.NoInternet -> "No internet connection. Check your network and try again."
    is AppError.WifiOnlyBlocked -> "Wi-Fi Only mode is enabled. Connect to Wi-Fi or turn it off in Settings."
    is AppError.YouTubeBotCheck -> "YouTube requested verification. Fix: switch yt-dlp to Nightly in Settings & update, or import burner-account cookies.txt."
    is AppError.CookiesRequired -> "This link requires sign-in (age-restricted or login-gated). Import cookies.txt in Settings using a burner account."
    is AppError.InsufficientStorage -> "Not enough free storage (need at least 50 MB). Free up space and retry."
    is AppError.EngineNotReady -> "yt-dlp engine is still preparing. Please try again in a few seconds."
    is AppError.StorageError -> "Storage error: ${err.reason}"
    is AppError.Unknown -> err.message
}

internal fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format("%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format("%.2f GB", gb)
}
