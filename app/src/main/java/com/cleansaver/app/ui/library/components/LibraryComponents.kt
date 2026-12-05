package com.cleansaver.app.ui.library.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.unit.dp
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowPineDark
import com.cleansaver.app.ui.theme.StowPineElevated
import com.cleansaver.app.ui.theme.SuccessGreenDark

@Composable
fun LibrarySelectionBar(
    selectedCount: Int,
    onCancel: () -> Unit,
    onSelectAll: () -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = StowPineDark
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Cancel", tint = StowInkOnDark)
            }
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.titleMedium,
                color = StowInkOnDark,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onSelectAll) {
                Text("ALL", color = StowLavender, style = MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick = onShareSelected) {
                Icon(Icons.Default.Share, contentDescription = "Share selected", tint = StowLavender)
            }
            IconButton(onClick = onDeleteSelected) {
                Icon(Icons.Default.Delete, contentDescription = "Delete selected", tint = ErrorRedDark)
            }
        }
    }
}

@Composable
fun LibraryStorageBreakdownBar(
    totalSizeBytes: Long,
    videoSizeBytes: Long,
    audioSizeBytes: Long,
    imageSizeBytes: Long
) {
    val total = totalSizeBytes.coerceAtLeast(1L).toFloat()
    val vidFrac = (videoSizeBytes / total).coerceIn(0f, 1f)
    val audFrac = (audioSizeBytes / total).coerceIn(0f, 1f)
    val imgFrac = (imageSizeBytes / total).coerceIn(0f, 1f)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(StowPineElevated),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (vidFrac > 0.01f) {
                    Box(modifier = Modifier.weight(vidFrac).fillMaxSize().background(StowLavender))
                }
                if (audFrac > 0.01f) {
                    Box(modifier = Modifier.weight(audFrac).fillMaxSize().background(SuccessGreenDark))
                }
                if (imgFrac > 0.01f) {
                    Box(modifier = Modifier.weight(imgFrac).fillMaxSize().background(StowInkMutedOnDark))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Video ${FormatUtils.formatBytes(videoSizeBytes)}", style = MaterialTheme.typography.labelSmall, color = StowLavender)
                Text("Audio ${FormatUtils.formatBytes(audioSizeBytes)}", style = MaterialTheme.typography.labelSmall, color = SuccessGreenDark)
                Text("Photo ${FormatUtils.formatBytes(imageSizeBytes)}", style = MaterialTheme.typography.labelSmall, color = StowInkMutedOnDark)
            }
        }
    }
}
