package com.cleansaver.app.ui.queue.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.data.engine.QueueTask
import com.cleansaver.app.data.engine.QueueTaskStatus
import com.cleansaver.app.ui.components.StowDarkBlock
import com.cleansaver.app.ui.components.StowSegmentedProgressBar
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowCharcoal
import com.cleansaver.app.ui.theme.StowGunmetal
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowOnVermilion
import com.cleansaver.app.ui.theme.StowPineDark
import com.cleansaver.app.ui.theme.StowPineElevated
import com.cleansaver.app.ui.theme.StowVermilion
import com.cleansaver.app.ui.theme.SuccessGreenDark

/**
 * Collapsible Smart Stack Card grouping a multi-slide Instagram Carousel / Highlight,
 * Reddit Gallery, TikTok Slideshow, or Playlist into one clean expandable card.
 */
@Composable
fun GroupedQueueStackCard(
    groupId: String,
    title: String,
    tasks: List<QueueTask>,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onRemoveStack: () -> Unit,
    onOpenTask: (QueueTask) -> Unit,
    onRetryTask: (QueueTask) -> Unit
) {
    var expanded by remember(groupId) { mutableStateOf(false) }
    val doneCount = tasks.count { it.status == QueueTaskStatus.COMPLETED }
    val failedCount = tasks.count { it.status == QueueTaskStatus.FAILED }
    val activeCount = tasks.count { it.status == QueueTaskStatus.DOWNLOADING || it.status == QueueTaskStatus.QUEUED }
    val combinedPercent = if (tasks.isEmpty()) 0 else {
        tasks.sumOf {
            when (it.status) {
                QueueTaskStatus.COMPLETED -> 100
                else -> it.percent.coerceIn(0, 100)
            }
        } / tasks.size
    }

    StowDarkBlock(modifier = Modifier.clickable { expanded = !expanded }) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StowVermilion.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, StowVermilion.copy(alpha = 0.5f)),
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Layers,
                    contentDescription = null,
                    tint = StowVermilion,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = StowInkOnDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val summary = buildString {
                    append("$doneCount/${tasks.size} slides")
                    if (activeCount > 0) append(" · $activeCount active")
                    if (failedCount > 0) append(" · $failedCount failed")
                }
                Text(
                    text = summary.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (doneCount == tasks.size) SuccessGreenDark else StowInkMutedOnDark
                )
            }
            if (activeCount > 0) {
                IconButton(onClick = onPauseAll, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Pause, contentDescription = "Pause stack", tint = StowVermilion, modifier = Modifier.size(18.dp))
                }
            } else {
                if (doneCount < tasks.size) {
                    IconButton(onClick = onResumeAll, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Resume stack", tint = StowVermilion, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = onRemoveStack, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Remove stack", tint = StowInkMutedOnDark, modifier = Modifier.size(17.dp))
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = StowInkMutedOnDark,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        StowSegmentedProgressBar(percent = combinedPercent)

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                HorizontalDivider(color = StowGunmetal)
                Spacer(modifier = Modifier.height(8.dp))
                tasks.forEachIndexed { idx, task ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${(idx + 1).toString().padStart(2, '0')} · ${task.mediaInfo.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = StowInkOnDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        when (task.status) {
                            QueueTaskStatus.COMPLETED -> Text(
                                text = "SAVED",
                                style = MaterialTheme.typography.labelSmall,
                                color = SuccessGreenDark,
                                modifier = Modifier.clickable { onOpenTask(task) }
                            )
                            QueueTaskStatus.DOWNLOADING -> Text(
                                text = "${task.percent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = StowVermilion
                            )
                            QueueTaskStatus.FAILED -> Text(
                                text = "RETRY",
                                style = MaterialTheme.typography.labelSmall,
                                color = ErrorRedDark,
                                modifier = Modifier.clickable { onRetryTask(task) }
                            )
                            QueueTaskStatus.PAUSED,
                            QueueTaskStatus.CANCELLED,
                            QueueTaskStatus.WAITING_WIFI,
                            QueueTaskStatus.WAITING_CHARGING -> Text(
                                text = "RESUME",
                                style = MaterialTheme.typography.labelSmall,
                                color = StowVermilion,
                                modifier = Modifier.clickable { onRetryTask(task) }
                            )
                            else -> Text(
                                text = task.status.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = StowInkMutedOnDark
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QueueEmptyState() {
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
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    tint = StowPineDark,
                    modifier = Modifier.padding(14.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "No active downloads.",
                style = MaterialTheme.typography.titleLarge,
                color = StowInkOnDark
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Paste any link on Stow or share from another app to start downloading.",
                style = MaterialTheme.typography.bodySmall,
                color = StowInkMutedOnDark,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun QueueTaskCard(
    task: QueueTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit
) {
    StowDarkBlock {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(StowPineElevated),
                contentAlignment = Alignment.Center
            ) {
                if (!task.mediaInfo.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = task.mediaInfo.thumbnailUrl,
                        contentDescription = task.mediaInfo.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = if (task.format.isAudio) Icons.Default.AudioFile else Icons.Default.Videocam,
                        contentDescription = null,
                        tint = StowLavender,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.mediaInfo.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = StowInkOnDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val meta = listOfNotNull(
                    task.format.label,
                    task.mediaInfo.platform.takeIf { it.isNotBlank() },
                    if (task.incognito) "INCOGNITO" else null,
                    if (!task.format.trimSection.isNullOrBlank()) "TRIMMED" else null
                ).joinToString(" · ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = StowInkMutedOnDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            when (task.status) {
                QueueTaskStatus.DOWNLOADING, QueueTaskStatus.QUEUED -> {
                    IconButton(onClick = onPause, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause", tint = StowLavender, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel", tint = StowInkMutedOnDark, modifier = Modifier.size(18.dp))
                    }
                }
                QueueTaskStatus.COMPLETED -> {
                    IconButton(onClick = onOpen, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.OpenInNew, contentDescription = "Open", tint = StowInkOnDark, modifier = Modifier.size(17.dp))
                    }
                    IconButton(onClick = onShare, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = StowLavender, modifier = Modifier.size(17.dp))
                    }
                }
                QueueTaskStatus.PAUSED,
                QueueTaskStatus.FAILED,
                QueueTaskStatus.CANCELLED,
                QueueTaskStatus.WAITING_WIFI,
                QueueTaskStatus.WAITING_CHARGING -> {
                    IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = StowInkMutedOnDark, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (task.status) {
            QueueTaskStatus.QUEUED -> {
                Text(
                    text = "Queued · waiting for slot...",
                    style = MaterialTheme.typography.bodySmall,
                    color = StowInkMutedOnDark
                )
            }

            QueueTaskStatus.DOWNLOADING -> {
                val hasPhase = task.phase.isNotBlank()
                val stats = if (hasPhase) {
                    "⚙ ${task.phase}"
                } else {
                    buildList {
                        if (task.speed.isNotBlank()) add(task.speed)
                        if (task.etaSec > 0) add("${FormatUtils.formatEta(task.etaSec)} left")
                    }.joinToString(" · ")
                }
                if (stats.isNotBlank()) {
                    Text(
                        text = stats,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasPhase) StowLavender else StowInkMutedOnDark
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                StowSegmentedProgressBar(percent = task.percent)
            }

            QueueTaskStatus.COMPLETED -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = SuccessGreenDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Saved · ${task.savedFileName ?: "Gallery"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SuccessGreenDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            QueueTaskStatus.PAUSED -> {
                if (task.percent > 0) {
                    StowSegmentedProgressBar(percent = task.percent)
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = task.errorMessage ?: "Paused at ${task.percent}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = StowLavender,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = onResume,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StowLavender,
                            contentColor = StowOnVermilion
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("RESUME", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            QueueTaskStatus.FAILED,
            QueueTaskStatus.CANCELLED,
            QueueTaskStatus.WAITING_WIFI,
            QueueTaskStatus.WAITING_CHARGING -> {
                val isWaiting = task.status == QueueTaskStatus.WAITING_WIFI ||
                    task.status == QueueTaskStatus.WAITING_CHARGING
                val statusColor = if (isWaiting) StowLavender else ErrorRedDark
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when (task.status) {
                                QueueTaskStatus.CANCELLED -> "Cancelled"
                                QueueTaskStatus.WAITING_WIFI -> task.errorMessage ?: "Waiting for Wi-Fi"
                                QueueTaskStatus.WAITING_CHARGING -> task.errorMessage ?: "Waiting for charger"
                                else -> task.errorMessage ?: "Download failed"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StowLavender,
                            contentColor = StowOnVermilion
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("RETRY", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
