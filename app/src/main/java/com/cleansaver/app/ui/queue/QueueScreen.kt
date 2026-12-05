package com.cleansaver.app.ui.queue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cleansaver.app.core.util.AndroidIntentHelper
import com.cleansaver.app.data.engine.QueueTaskStatus
import com.cleansaver.app.ui.components.StowCanvasHeader
import com.cleansaver.app.ui.home.HomeViewModel
import com.cleansaver.app.ui.queue.components.QueueEmptyState
import com.cleansaver.app.ui.queue.components.QueueTaskCard
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowLavender

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    homeViewModel: HomeViewModel
) {
    val tasks by homeViewModel.queueTasks.collectAsState()
    val context = LocalContext.current

    val activeTasks = tasks.filter {
        it.status == QueueTaskStatus.DOWNLOADING ||
            it.status == QueueTaskStatus.QUEUED ||
            it.status == QueueTaskStatus.PAUSED ||
            it.status == QueueTaskStatus.WAITING_WIFI ||
            it.status == QueueTaskStatus.WAITING_CHARGING
    }
    val failedTasks = tasks.filter {
        it.status == QueueTaskStatus.FAILED || it.status == QueueTaskStatus.CANCELLED
    }
    val completedTasks = tasks.filter { it.status == QueueTaskStatus.COMPLETED }

    val activeCount = tasks.count {
        it.status == QueueTaskStatus.DOWNLOADING || it.status == QueueTaskStatus.QUEUED
    }
    val hasRetryable = failedTasks.isNotEmpty() || tasks.any {
        it.status == QueueTaskStatus.PAUSED ||
            it.status == QueueTaskStatus.WAITING_WIFI ||
            it.status == QueueTaskStatus.WAITING_CHARGING
    }
    val hasFinished = failedTasks.isNotEmpty() || completedTasks.isNotEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 18.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StowCanvasHeader(
                title = "QUEUE",
                badgeText = if (activeCount > 0) "$activeCount ACTIVE" else "IDLE",
                trailingAction = if (activeCount > 0 || hasRetryable || hasFinished) {
                    {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (activeCount > 0) {
                                TextButton(onClick = { homeViewModel.pauseAllQueue() }) {
                                    Text("PAUSE ALL", style = MaterialTheme.typography.labelSmall, color = ErrorRedDark)
                                }
                            }
                            if (hasRetryable) {
                                TextButton(onClick = { homeViewModel.retryAllFailedQueue() }) {
                                    Text("RETRY ALL", style = MaterialTheme.typography.labelSmall, color = StowLavender)
                                }
                            }
                            if (hasFinished) {
                                TextButton(onClick = { homeViewModel.clearCompletedQueue() }) {
                                    Text(
                                        text = "CLEAR DONE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                } else null
            )
        }

        if (tasks.isEmpty()) {
            item { QueueEmptyState() }
        } else {
            val sections = listOf(
                "ACTIVE (${activeTasks.size})" to activeTasks,
                "FAILED (${failedTasks.size})" to failedTasks,
                "COMPLETED (${completedTasks.size})" to completedTasks
            ).filter { it.second.isNotEmpty() }

            sections.forEach { (sectionTitle, sectionTasks) ->
                item(key = "header_$sectionTitle") {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                    )
                }
                items(sectionTasks, key = { it.id }) { task ->
                    val canSwipeDismiss = task.status == QueueTaskStatus.COMPLETED ||
                        task.status == QueueTaskStatus.FAILED ||
                        task.status == QueueTaskStatus.CANCELLED
                    val mime = when {
                        task.format.isSubtitleOnly -> "text/plain"
                        task.format.isThumbnailOnly -> "image/*"
                        task.format.isAudio -> "audio/*"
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
                                        .clip(RoundedCornerShape(24.dp))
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
