package com.cleansaver.app.ui.home.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleansaver.app.core.error.AppErrorMapper
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.core.util.StowHaptics
import com.cleansaver.app.data.engine.QueueTask
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.ui.components.StowDarkBlock
import com.cleansaver.app.ui.components.StowSegmentedProgressBar
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowCharcoal
import com.cleansaver.app.ui.theme.StowGraphite
import com.cleansaver.app.ui.theme.StowGunmetal
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowOnVermilion
import com.cleansaver.app.ui.theme.StowVermilion
import com.cleansaver.app.ui.theme.platformAuraColor

/**
 * Floating Smart Clipboard Preview Card with instant 1-tap FETCH / QUICK MP3 / 720P actions.
 */
@Composable
fun ClipboardSuggestionBanner(
    url: String,
    onUse: () -> Unit,
    onQuickMp3: () -> Unit,
    onQuick720p: () -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val clipPlatform = FormatUtils.detectPlatformLabel(url) ?: "MEDIA LINK"
    val aura = platformAuraColor(clipPlatform)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = StowCharcoal,
        border = BorderStroke(1.2.dp, aura.copy(alpha = 0.85f)),
        shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = aura,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = null,
                        tint = StowOnVermilion,
                        modifier = Modifier.padding(9.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$clipPlatform · CLIPBOARD READY",
                        style = MaterialTheme.typography.labelSmall,
                        color = aura
                    )
                    Text(
                        text = url,
                        style = MaterialTheme.typography.bodySmall,
                        color = StowInkOnDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        StowHaptics.tick(view)
                        onDismiss()
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Default.Clear,
                        contentDescription = "Dismiss",
                        tint = StowInkMutedOnDark,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        StowHaptics.snap(view)
                        onUse()
                    },
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StowVermilion,
                        contentColor = StowOnVermilion
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    contentPadding = PaddingValues(vertical = 8.dp, horizontal = 10.dp)
                ) {
                    Text("FETCH", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = {
                        StowHaptics.snap(view)
                        onQuickMp3()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, StowGunmetal),
                    contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp)
                ) {
                    Text("MP3", style = MaterialTheme.typography.labelSmall, color = StowInkOnDark)
                }
                OutlinedButton(
                    onClick = {
                        StowHaptics.snap(view)
                        onQuick720p()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, StowGunmetal),
                    contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp)
                ) {
                    Text("720P", style = MaterialTheme.typography.labelSmall, color = StowInkOnDark)
                }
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
                    Text("UPDATE YT-DLP", color = StowVermilion, style = MaterialTheme.typography.labelSmall)
                }
            } else if (error is AppError.CookiesRequired ||
                error is AppError.WifiOnlyBlocked ||
                error is AppError.ChargingOnlyBlocked ||
                error is AppError.PrivateAccountNotSupported
            ) {
                TextButton(onClick = onOpenSettings) {
                    Text("OPEN SETTINGS", color = StowVermilion, style = MaterialTheme.typography.labelSmall)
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
                    color = if (task.phase.isNotBlank()) StowVermilion else StowInkMutedOnDark,
                    maxLines = 1
                )
            }
            TextButton(onClick = onOpenQueue) {
                Text("QUEUE →", color = StowVermilion, style = MaterialTheme.typography.labelSmall)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        StowSegmentedProgressBar(percent = task.percent)
    }
}
