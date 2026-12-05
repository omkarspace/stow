package com.cleansaver.app.ui.home.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleansaver.app.core.error.AppErrorMapper
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.data.engine.QueueTask
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.ui.components.StowDarkBlock
import com.cleansaver.app.ui.components.StowSegmentedProgressBar
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowPineDark

@Composable
fun ClipboardSuggestionBanner(
    url: String,
    onUse: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onUse),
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
                val clipPlatform = FormatUtils.detectPlatformLabel(url) ?: "LINK"
                Text(
                    text = "$clipPlatform IN CLIPBOARD · TAP TO FETCH",
                    style = MaterialTheme.typography.labelSmall,
                    color = StowPineDark
                )
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall,
                    color = StowPineDark.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Clear, contentDescription = "Dismiss", tint = StowPineDark, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun HomeErrorCard(
    error: AppError,
    onUpdateYtDlp: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    StowDarkBlock {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ErrorRedDark, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text("Unable to fetch media", style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(AppErrorMapper.toUserMessage(error), style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (error is AppError.YouTubeBotCheck || error is AppError.ParserOutdated) {
                TextButton(onClick = onUpdateYtDlp) {
                    Text("UPDATE YT-DLP", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                }
            } else if (error is AppError.CookiesRequired ||
                error is AppError.WifiOnlyBlocked ||
                error is AppError.ChargingOnlyBlocked ||
                error is AppError.PrivateAccountNotSupported
            ) {
                TextButton(onClick = onOpenSettings) {
                    Text("OPEN SETTINGS", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                }
            }
            TextButton(onClick = onRetry) {
                Text("RETRY", color = StowInkOnDark, style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = onDismiss) {
                Text("DISMISS", color = StowInkMutedOnDark, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun ActiveDownloadBanner(
    task: QueueTask,
    onOpenQueue: () -> Unit
) {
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
                    color = if (task.phase.isNotBlank()) StowLavender else StowInkMutedOnDark,
                    maxLines = 1
                )
            }
            TextButton(onClick = onOpenQueue) {
                Text("QUEUE →", color = StowLavender, style = MaterialTheme.typography.labelSmall)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        StowSegmentedProgressBar(percent = task.percent)
    }
}
