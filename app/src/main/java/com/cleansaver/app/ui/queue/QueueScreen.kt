package com.cleansaver.app.ui.queue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cleansaver.app.core.util.AndroidIntentHelper
import com.cleansaver.app.data.engine.QueueTask
import com.cleansaver.app.data.engine.QueueTaskStatus
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.ui.components.StowCanvasHeader
import com.cleansaver.app.ui.components.StowDarkBlock
import com.cleansaver.app.ui.components.StowTactileBackground
import com.cleansaver.app.ui.home.HomeViewModel
import com.cleansaver.app.ui.queue.components.GroupedQueueStackCard
import com.cleansaver.app.ui.queue.components.QueueEmptyState
import com.cleansaver.app.ui.queue.components.QueueTaskCard
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowVermilion

private sealed interface QueueEntry {
    val key: String
    data class Single(val task: QueueTask) : QueueEntry {
        override val key: String = task.id
    }
    data class Stack(val groupId: String, val title: String, val tasks: List<QueueTask>) : QueueEntry {
        override val key: String = "stack_$groupId"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    homeViewModel: HomeViewModel,
    onOpenSettings: () -> Unit = {},
    bottomBarPadding: Dp = 112.dp
) {
    val tasks by homeViewModel.queueTasks.collectAsState()
    val context = LocalContext.current

    val activeCount = tasks.count {
        it.status == QueueTaskStatus.DOWNLOADING || it.status == QueueTaskStatus.QUEUED
    }
    val hasRetryable = tasks.any {
        it.status == QueueTaskStatus.FAILED ||
            it.status == QueueTaskStatus.CANCELLED ||
            it.status == QueueTaskStatus.PAUSED ||
            it.status == QueueTaskStatus.WAITING_WIFI ||
            it.status == QueueTaskStatus.WAITING_CHARGING
    }
    val hasFinished = tasks.any {
        it.status == QueueTaskStatus.COMPLETED ||
            it.status == QueueTaskStatus.FAILED ||
            it.status == QueueTaskStatus.CANCELLED
    }

    val liveSpeed = remember(tasks) {
        tasks.firstOrNull { it.status == QueueTaskStatus.DOWNLOADING && it.speed.isNotBlank() }?.speed
            ?: if (activeCount > 0) "ACTIVE" else "IDLE"
    }

    // Group multi-slide carousels, highlights, galleries & playlists into collapsible Stack Cards
    val entries = remember(tasks) {
        val grouped = LinkedHashMap<String, MutableList<QueueTask>>()
        val result = mutableListOf<QueueEntry>()
        val emittedGroups = HashSet<String>()

        tasks.forEach { t ->
            val gid = t.groupId
            if (!gid.isNullOrBlank()) {
                grouped.getOrPut(gid) { mutableListOf() }.add(t)
            }
        }
        tasks.forEach { t ->
            val gid = t.groupId
            if (!gid.isNullOrBlank() && (grouped[gid]?.size ?: 0) > 1) {
                if (emittedGroups.add(gid)) {
                    val members = grouped[gid]!!.sortedBy { it.createdAtMs }
                    result.add(
                        QueueEntry.Stack(
                            groupId = gid,
                            title = t.groupTitle ?: "Media Stack",
                            tasks = members
                        )
                    )
                }
            } else {
                result.add(QueueEntry.Single(t))
            }
        }
        result
    }

    Box(modifier = Modifier.fillMaxSize()) {
        StowTactileBackground()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = bottomBarPadding + 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                StowCanvasHeader(
                    title = "ACTIVITY",
                    badgeText = if (activeCount > 0) "$activeCount LIVE" else "IDLE",
                    showLiveDot = activeCount > 0,
                    onOpenSettings = onOpenSettings
                )
            }

            if (tasks.isNotEmpty()) {
                item {
                    StowDarkBlock {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "LIVE THROUGHPUT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StowInkMutedOnDark
                                )
                                Text(
                                    text = liveSpeed,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = StowVermilion
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (activeCount > 0) {
                                    TextButton(onClick = { homeViewModel.pauseAllQueue() }) {
                                        Text("PAUSE", style = MaterialTheme.typography.labelSmall, color = ErrorRedDark)
                                    }
                                }
                                if (hasRetryable) {
                                    TextButton(onClick = { homeViewModel.retryAllFailedQueue() }) {
                                        Text("RESUME", style = MaterialTheme.typography.labelSmall, color = StowVermilion)
                                    }
                                }
                                if (hasFinished) {
                                    TextButton(onClick = { homeViewModel.clearCompletedQueue() }) {
                                        Text("CLEAR", style = MaterialTheme.typography.labelSmall, color = StowInkMutedOnDark)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (entries.isEmpty()) {
                item { QueueEmptyState() }
            } else {
                items(entries, key = { it.key }) { entry ->
                    when (entry) {
                        is QueueEntry.Stack -> {
                            Box(modifier = Modifier.animateItem()) {
                                GroupedQueueStackCard(
                                    groupId = entry.groupId,
                                    title = entry.title,
                                    tasks = entry.tasks,
                                    onPauseAll = {
                                        entry.tasks.forEach { t ->
                                            if (t.status == QueueTaskStatus.DOWNLOADING || t.status == QueueTaskStatus.QUEUED) {
                                                homeViewModel.pauseQueueTask(t.id)
                                            }
                                        }
                                    },
                                    onResumeAll = {
                                        entry.tasks.forEach { t ->
                                            when (t.status) {
                                                QueueTaskStatus.PAUSED -> homeViewModel.resumeQueueTask(t.id)
                                                QueueTaskStatus.FAILED,
                                                QueueTaskStatus.CANCELLED,
                                                QueueTaskStatus.WAITING_WIFI,
                                                QueueTaskStatus.WAITING_CHARGING -> homeViewModel.retryQueueTask(t.id)
                                                else -> Unit
                                            }
                                        }
                                    },
                                    onRemoveStack = {
                                        entry.tasks.forEach { t -> homeViewModel.removeQueueTask(t.id) }
                                    },
                                    onOpenTask = { t ->
                                        val mime = when {
                                            t.format.isSubtitleOnly -> "text/plain"
                                            t.format.isThumbnailOnly || t.directCandidate?.mediaType == MediaType.IMAGE -> "image/*"
                                            t.format.isAudio || t.directCandidate?.mediaType == MediaType.AUDIO -> "audio/*"
                                            else -> "video/*"
                                        }
                                        t.savedUri?.let { AndroidIntentHelper.openMedia(context, it, mime) }
                                    },
                                    onRetryTask = { t ->
                                        if (t.status == QueueTaskStatus.PAUSED) homeViewModel.resumeQueueTask(t.id)
                                        else homeViewModel.retryQueueTask(t.id)
                                    }
                                )
                            }
                        }

                        is QueueEntry.Single -> {
                            val task = entry.task
                            val canSwipeDismiss = task.status == QueueTaskStatus.COMPLETED ||
                                task.status == QueueTaskStatus.FAILED ||
                                task.status == QueueTaskStatus.CANCELLED
                            val mime = when {
                                task.format.isSubtitleOnly -> "text/plain"
                                task.format.isThumbnailOnly || task.directCandidate?.mediaType == MediaType.IMAGE -> "image/*"
                                task.format.isAudio || task.directCandidate?.mediaType == MediaType.AUDIO -> "audio/*"
                                else -> "video/*"
                            }
                            val cardContent: @Composable () -> Unit = {
                                QueueTaskCard(
                                    task = task,
                                    onPause = { homeViewModel.pauseQueueTask(task.id) },
                                    onResume = { homeViewModel.resumeQueueTask(task.id) },
                                    onCancel = { homeViewModel.cancelQueueTask(task.id) },
                                    onRetry = { homeViewModel.retryQueueTask(task.id) },
                                    onRemove = { homeViewModel.removeQueueTask(task.id) },
                                    onOpen = { task.savedUri?.let { AndroidIntentHelper.openMedia(context, it, mime) } },
                                    onShare = { task.savedUri?.let { AndroidIntentHelper.shareMedia(context, it, mime) } }
                                )
                            }

                            if (canSwipeDismiss) {
                                val dismissState = rememberSwipeToDismissBoxState(
                                    confirmValueChange = { value ->
                                        if (value != SwipeToDismissBoxValue.Settled) {
                                            homeViewModel.removeQueueTask(task.id)
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                )
                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = false,
                                    enableDismissFromEndToStart = true,
                                    backgroundContent = {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(ErrorRedDark.copy(alpha = 0.22f))
                                                .padding(horizontal = 22.dp),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Remove",
                                                tint = ErrorRedDark
                                            )
                                        }
                                    },
                                    modifier = Modifier.animateItem(),
                                    content = { cardContent() }
                                )
                            } else {
                                Box(modifier = Modifier.animateItem()) {
                                    cardContent()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
