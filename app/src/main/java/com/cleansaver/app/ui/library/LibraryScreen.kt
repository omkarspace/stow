package com.cleansaver.app.ui.library

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleansaver.app.core.util.AndroidIntentHelper
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.core.util.StowHaptics
import com.cleansaver.app.data.local.DownloadedMediaEntity
import com.cleansaver.app.ui.components.MediaPreviewDialog
import com.cleansaver.app.ui.components.StowCanvasHeader
import com.cleansaver.app.ui.components.StowDarkBlock
import com.cleansaver.app.ui.components.StowLavenderBadge
import com.cleansaver.app.ui.components.StowTactileBackground
import com.cleansaver.app.ui.home.formatBytes
import com.cleansaver.app.ui.library.components.LibrarySelectionBar
import com.cleansaver.app.ui.library.components.LibraryStorageBreakdownBar
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowOnVermilion
import com.cleansaver.app.ui.theme.StowPineDark
import com.cleansaver.app.ui.theme.StowPineElevated
import com.cleansaver.app.ui.theme.StowPineMuted
import com.cleansaver.app.ui.theme.SuccessGreenDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    snackbarHostState: SnackbarHostState,
    onRedownloadUrl: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onPlayAudio: ((DownloadedMediaEntity) -> Unit)? = null,
    bottomBarPadding: Dp = 112.dp
) {
    val state by viewModel.uiState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val pendingDeleteIds by viewModel.pendingDeleteIds.collectAsState()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var previewItem by remember { mutableStateOf<DownloadedMediaEntity?>(null) }
    var actionSheetItem by remember { mutableStateOf<DownloadedMediaEntity?>(null) }
    var itemToTag by remember { mutableStateOf<DownloadedMediaEntity?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }

    val visibleItems = remember(state.items, pendingDeleteIds) {
        state.items.filterNot { pendingDeleteIds.contains(it.id) }
    }
    val inSelectionMode = state.selectedIds.isNotEmpty()
    val smartPlatforms = state.availablePlatforms

    BackHandler(enabled = inSelectionMode) {
        viewModel.clearSelection()
    }

    fun deleteWithUndo(item: DownloadedMediaEntity) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        viewModel.scheduleDeleteWithUndo(item)
        scope.launch {
            val label = item.title.ifBlank { item.fileName }.take(28)
            val result = snackbarHostState.showSnackbar(
                message = "Removed $label",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoScheduledDelete(item.id)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        StowTactileBackground()
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                isRefreshing = true
                viewModel.pruneStaleEntries()
                scope.launch {
                    delay(550L)
                    isRefreshing = false
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(minSize = 156.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalItemSpacing = 12.dp,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = bottomBarPadding + 28.dp)
            ) {
                // Lightweight Canvas-Direct Header (or Selection Bar)
                item(span = StaggeredGridItemSpan.FullLine) {
                    if (inSelectionMode) {
                        LibrarySelectionBar(
                            selectedCount = state.selectedIds.size,
                            onCancel = { viewModel.clearSelection() },
                            onSelectAll = { viewModel.selectAllVisible() },
                            onShareSelected = {
                                val uris = visibleItems
                                    .filter { state.selectedIds.contains(it.id) }
                                    .map { it.mediaStoreUri }
                                AndroidIntentHelper.shareMultipleMedia(context, uris)
                            },
                            onDeleteSelected = { showBulkDeleteConfirm = true }
                        )
                    } else {
                        StowCanvasHeader(
                            title = "VAULT",
                            badgeText = if (state.totalCount > 0) {
                                "${state.totalCount} · ${formatBytes(state.totalSizeBytes)}"
                            } else {
                                "0 SAVED"
                            },
                            onOpenSettings = onOpenSettings
                        )
                    }
                }

                if (state.totalCount > 0 && state.totalSizeBytes > 0L) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        LibraryStorageBreakdownBar(
                            totalSizeBytes = state.totalSizeBytes,
                            videoSizeBytes = state.videoSizeBytes,
                            audioSizeBytes = state.audioSizeBytes,
                            imageSizeBytes = state.imageSizeBytes
                        )
                    }
                }

                if (state.totalCount > 0) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { viewModel.setSearchQuery(it) },
                                placeholder = {
                                    Text(
                                        text = "Search title, @creator, tag...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                            Icon(Icons.Default.Clear, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = MaterialTheme.colorScheme.onBackground,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                                    focusedBorderColor = StowPineDark,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.18f),
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent
                                )
                            )

                            Box {
                                Surface(shape = RoundedCornerShape(14.dp), color = StowPineDark) {
                                    IconButton(onClick = { showSortMenu = true }) {
                                        Icon(Icons.Default.Sort, contentDescription = "Sort", tint = StowLavender)
                                    }
                                }
                                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                    listOf(
                                        "NEWEST" to "Newest first",
                                        "OLDEST" to "Oldest first",
                                        "LARGEST" to "Largest file",
                                        "DURATION" to "Longest duration",
                                        "PLATFORM" to "Platform A–Z",
                                        "CREATOR" to "Creator A–Z"
                                    ).forEach { (key, label) ->
                                        DropdownMenuItem(
                                            text = { Text(if (state.sortBy == key) "• $label" else label) },
                                            onClick = {
                                                viewModel.setSortBy(key)
                                                showSortMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val chipColors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StowPineDark,
                            selectedLabelColor = StowLavender,
                            containerColor = Color.Transparent,
                            labelColor = MaterialTheme.colorScheme.onBackground
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "ALL" to "ALL (${state.totalCount})",
                                "VIDEO" to "VIDEOS (${state.videoCount})",
                                "AUDIO" to "MUSIC (${state.audioCount})",
                                "IMAGE" to "PHOTOS (${state.imageCount})",
                                "FAVORITES" to "FAVS (${state.favoriteCount})"
                            ).forEach { (type, label) ->
                                FilterChip(
                                    selected = state.filterType == type,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setFilter(type)
                                    },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = chipColors,
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = state.filterType == type,
                                        borderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.18f)
                                    )
                                )
                            }
                            // Smart Platform Auto-Collections (independent of text search)
                            smartPlatforms.forEach { (plat, count) ->
                                val isPlatActive = state.selectedPlatform.equals(plat, ignoreCase = true)
                                FilterChip(
                                    selected = isPlatActive,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setPlatformFilter(plat)
                                    },
                                    label = { Text("$plat ($count)", style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = chipColors,
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isPlatActive,
                                        borderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.18f)
                                    )
                                )
                            }
                        }

                        if (state.availableTags.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.availableTags.forEach { tag ->
                                    FilterChip(
                                        selected = state.selectedTag == tag,
                                        onClick = { viewModel.setSelectedTag(tag) },
                                        label = { Text("#$tag", style = MaterialTheme.typography.labelSmall) },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = chipColors
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (visibleItems.isEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    StowDarkBlock(modifier = Modifier.padding(top = 6.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = StowLavender,
                                modifier = Modifier.size(54.dp)
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = StowPineDark, modifier = Modifier.padding(14.dp))
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = if (state.totalCount == 0) "Nothing stowed yet." else "No matching items.",
                                style = MaterialTheme.typography.titleLarge,
                                color = StowInkOnDark
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (state.totalCount == 0) {
                                    "Paste a link on the Stow tab or share from any app."
                                } else {
                                    "Try clearing your search or switching filters."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = StowInkMutedOnDark,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(visibleItems, key = { it.id }) { item ->
                    val isVideo = item.mediaType == "VIDEO"
                    val isAudio = item.mediaType == "AUDIO"
                    val isSelected = state.selectedIds.contains(item.id)
                    val isMissing = state.missingFileIds.contains(item.id)
                    val tileAspectRatio = when {
                        isAudio -> 1f // Square album-art cover
                        isVideo && (item.platform.contains("YOUTUBE", true) ||
                            item.platform.contains("VIMEO", true) ||
                            item.platform.contains("TWITCH", true)) &&
                            !item.sourceUrl.contains("/shorts/", true) -> 16f / 10f // Cinematic landscape
                        else -> 4f / 5f // Tall editorial Reels / Shorts / Photos
                    }

                    // Aspect-Ratio-Aware Masonry Vault Tile
                    Surface(
                        modifier = Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .aspectRatio(tileAspectRatio)
                            .combinedClickable(
                                onClick = {
                                    if (inSelectionMode) {
                                        viewModel.toggleSelect(item.id)
                                    } else if (isMissing) {
                                        if (item.sourceUrl.isNotBlank()) {
                                            onRedownloadUrl(item.sourceUrl)
                                        } else {
                                            scope.launch { snackbarHostState.showSnackbar("File removed from device (no source link)") }
                                        }
                                    } else if (isAudio && onPlayAudio != null) {
                                        onPlayAudio(item)
                                    } else {
                                        previewItem = item
                                    }
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleSelect(item.id)
                                }
                            ),
                        shape = RoundedCornerShape(18.dp),
                        color = StowPineElevated,
                        border = if (isSelected) BorderStroke(2.5.dp, StowLavender) else null
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (isAudio) {
                                Icon(
                                    imageVector = Icons.Default.AudioFile,
                                    contentDescription = item.title,
                                    tint = StowLavender,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .align(Alignment.Center)
                                )
                            } else {
                                AsyncImage(
                                    model = Uri.parse(item.mediaStoreUri),
                                    contentDescription = item.title.ifBlank { item.fileName },
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                if (isVideo) {
                                    Surface(
                                        shape = CircleShape,
                                        color = StowPineDark.copy(alpha = 0.65f),
                                        modifier = Modifier
                                            .size(34.dp)
                                            .align(Alignment.Center)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = StowLavender,
                                            modifier = Modifier.padding(7.dp)
                                        )
                                    }
                                }
                            }

                            // Bottom dark gradient scrim
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, StowPineDark.copy(alpha = 0.94f))
                                        )
                                    )
                            )

                            // Top-left: opens sleek Stow Swiss Action Bottom Sheet
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    actionSheetItem = item
                                },
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                                    .size(28.dp)
                                    .background(StowPineDark.copy(alpha = 0.62f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = if (item.isFavorite) Icons.Filled.Star else Icons.Default.MoreVert,
                                    contentDescription = "Options",
                                    tint = if (item.isFavorite) StowLavender else StowInkOnDark,
                                    modifier = Modifier.size(15.dp)
                                )
                            }

                            // Top-right: Duration / Type badge or Selected check
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = StowLavender,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .size(22.dp)
                                )
                            } else {
                                val badgeText = when {
                                    isMissing -> "RE-DOWNLOAD"
                                    item.durationSec > 0 -> formatDuration(item.durationSec)
                                    isAudio -> "AUDIO"
                                    isVideo -> "VIDEO"
                                    else -> "PHOTO"
                                }
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = if (isMissing) ErrorRedDark else StowPineDark.copy(alpha = 0.78f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StowInkOnDark,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            // Bottom Scrim Text: Real Title + Creator · Size
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = 11.dp, vertical = 10.dp)
                            ) {
                                val displayTitle = item.title.takeIf { it.isNotBlank() }
                                    ?: item.fileName.substringBeforeLast('.')
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StowInkOnDark,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val sub = listOfNotNull(
                                    item.creatorHandle.takeIf { it.isNotBlank() }?.let { "@$it" },
                                    formatBytes(item.fileSizeBytes)
                                ).joinToString(" · ")
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StowInkMutedOnDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }

    // Modern Stow Swiss Media Action Bottom Sheet (replaces plain DropdownMenu)
    actionSheetItem?.let { item ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val isVideo = item.mediaType == "VIDEO"
        val isAudio = item.mediaType == "AUDIO"
        ModalBottomSheet(
            onDismissRequest = { actionSheetItem = null },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = StowPineDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StowLavenderBadge(text = item.platform.ifBlank { item.mediaType })
                    Text(
                        text = formatBytes(item.fileSizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = StowInkMutedOnDark
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = item.title.ifBlank { item.fileName },
                    style = MaterialTheme.typography.titleLarge,
                    color = StowInkOnDark,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.creatorHandle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "@${item.creatorHandle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StowInkMutedOnDark
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

                ActionSheetRow(
                    icon = if (item.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    label = if (item.isFavorite) "Remove from Favorites" else "Add to Favorites",
                    tint = StowLavender,
                    onClick = {
                        viewModel.toggleFavorite(item)
                        actionSheetItem = null
                    }
                )
                ActionSheetRow(
                    icon = Icons.Default.Label,
                    label = if (item.tag.isBlank()) "Add collection tag" else "Edit tag (#${item.tag})",
                    onClick = {
                        actionSheetItem = null
                        itemToTag = item
                    }
                )
                if (item.caption.isNotBlank()) {
                    ActionSheetRow(
                        icon = Icons.Default.ContentCopy,
                        label = "Copy caption",
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Caption", item.caption))
                            actionSheetItem = null
                            scope.launch { snackbarHostState.showSnackbar("Caption copied") }
                        }
                    )
                }
                ActionSheetRow(
                    icon = Icons.Default.Share,
                    label = "Share media",
                    onClick = {
                        actionSheetItem = null
                        try {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = when {
                                    isVideo -> "video/*"
                                    isAudio -> "audio/*"
                                    else -> "image/*"
                                }
                                putExtra(Intent.EXTRA_STREAM, Uri.parse(item.mediaStoreUri))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Media"))
                        } catch (_: Exception) {}
                    }
                )
                if (item.sourceUrl.startsWith("http")) {
                    ActionSheetRow(
                        icon = Icons.Default.Download,
                        label = "Re-download from source",
                        onClick = {
                            actionSheetItem = null
                            onRedownloadUrl(item.sourceUrl)
                        }
                    )
                    ActionSheetRow(
                        icon = Icons.Default.OpenInNew,
                        label = "Open original link",
                        onClick = {
                            actionSheetItem = null
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.sourceUrl)))
                            } catch (_: Exception) {}
                        }
                    )
                }
                ActionSheetRow(
                    icon = Icons.Default.Delete,
                    label = "Delete from device",
                    tint = ErrorRedDark,
                    onClick = {
                        actionSheetItem = null
                        deleteWithUndo(item)
                    }
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    previewItem?.let { item ->
        val currentIdx = visibleItems.indexOfFirst { it.id == item.id }
        val prevItem = if (currentIdx > 0) visibleItems[currentIdx - 1] else null
        val nextItem = if (currentIdx in 0 until visibleItems.lastIndex) visibleItems[currentIdx + 1] else null
        val posLabel = if (currentIdx >= 0 && visibleItems.size > 1) "${currentIdx + 1} / ${visibleItems.size}" else null
        MediaPreviewDialog(
            mediaUriOrUrl = item.mediaStoreUri,
            isVideo = item.mediaType == "VIDEO",
            isAudio = item.mediaType == "AUDIO",
            title = item.title.ifBlank { item.fileName },
            positionLabel = posLabel,
            onPrevious = prevItem?.let { { previewItem = it } },
            onNext = nextItem?.let { { previewItem = it } },
            onDismiss = { previewItem = null }
        )
    }

    itemToTag?.let { item ->
        var tagInput by remember(item.id) { mutableStateOf(item.tag) }
        AlertDialog(
            onDismissRequest = { itemToTag = null },
            containerColor = StowPineDark,
            title = { Text("Collection tag", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark) },
            text = {
                OutlinedTextField(
                    value = tagInput,
                    onValueChange = { tagInput = it },
                    placeholder = { Text("Design, Recipes, Workouts", color = StowInkMutedOnDark) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = StowInkOnDark,
                        unfocusedTextColor = StowInkOnDark,
                        focusedBorderColor = StowLavender,
                        unfocusedBorderColor = StowPineMuted
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setTag(item, tagInput)
                        itemToTag = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StowLavender, contentColor = StowOnVermilion),
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("SAVE", style = MaterialTheme.typography.labelSmall)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToTag = null }) {
                    Text("CANCEL", color = StowInkMutedOnDark, style = MaterialTheme.typography.labelSmall)
                }
            },
            shape = RoundedCornerShape(22.dp)
        )
    }

    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            containerColor = StowPineDark,
            title = { Text("Delete ${state.selectedIds.size} items?", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark) },
            text = {
                Text(
                    text = "Selected files will be removed from your gallery and library.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StowInkMutedOnDark
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSelected()
                        showBulkDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRedDark, contentColor = StowPineDark),
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("DELETE ALL", style = MaterialTheme.typography.labelSmall)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) {
                    Text("CANCEL", color = StowInkMutedOnDark, style = MaterialTheme.typography.labelSmall)
                }
            },
            shape = RoundedCornerShape(22.dp)
        )
    }
}

@Composable
private fun ActionSheetRow(
    icon: ImageVector,
    label: String,
    tint: Color = StowInkOnDark,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(text = label, style = MaterialTheme.typography.titleMedium, color = tint)
    }
}

private fun formatDuration(seconds: Int): String = FormatUtils.formatDurationSec(seconds)
