package com.cleansaver.app.ui.settings.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowOnVermilion
import com.cleansaver.app.ui.theme.StowPineDark
import com.cleansaver.app.ui.theme.StowPineElevated
import com.cleansaver.app.ui.theme.StowPineMuted

@Composable
fun SettingsDivider() {
    HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)
}

@Composable
fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StowOnVermilion,
                checkedTrackColor = StowLavender,
                uncheckedThumbColor = StowInkMutedOnDark,
                uncheckedTrackColor = StowPineElevated,
                uncheckedBorderColor = StowPineMuted
            )
        )
    }
}

@Composable
fun <T> SettingsChipGroup(
    label: String,
    options: List<Pair<T, String>>,
    selectedValue: T,
    onSelect: (T) -> Unit
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = StowLavender,
        selectedLabelColor = StowOnVermilion,
        containerColor = StowPineElevated,
        labelColor = StowInkMutedOnDark
    )
    Text(label, style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
    Spacer(modifier = Modifier.height(6.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, text) ->
            val selected = selectedValue == value
            FilterChip(
                selected = selected,
                onClick = { onSelect(value) },
                label = { Text(text, style = MaterialTheme.typography.labelSmall) },
                shape = RoundedCornerShape(10.dp),
                colors = chipColors,
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = StowPineMuted
                )
            )
        }
    }
}

@Composable
fun SettingsDiagnosticsDialog(
    logs: List<String>,
    onCopy: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StowPineDark,
        title = { Text("Extraction log", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (logs.isEmpty()) {
                    Text("No extraction activity recorded yet.", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
                } else {
                    logs.forEach { line ->
                        Text(line, style = MaterialTheme.typography.bodySmall, color = StowInkOnDark, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }
        },
        confirmButton = {
            Row {
                if (logs.isNotEmpty()) {
                    TextButton(onClick = onCopy) {
                        Text("COPY", color = StowInkOnDark, style = MaterialTheme.typography.labelSmall)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("CLOSE", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        dismissButton = {
            if (logs.isNotEmpty()) {
                TextButton(onClick = onClear) {
                    Text("CLEAR", color = StowInkMutedOnDark, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        shape = RoundedCornerShape(22.dp)
    )
}

@Composable
fun SettingsNetworkAuditDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StowPineDark,
        title = { Text("Network transparency", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Stow includes ZERO analytics, ads, Firebase, or Play Services, and never sends your links or cookies to any third-party proxy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StowInkOnDark
                )
                Text(
                    text = "• Media downloads: Direct from your device to the exact URL you paste or share (optional clipboard prefetch only when Auto-Detect is ON and Incognito is OFF).",
                    style = MaterialTheme.typography.bodySmall,
                    color = StowInkMutedOnDark
                )
                Text(
                    text = "• yt-dlp engine updates: Checks GitHub Releases at most once every 24 hours (or when you tap Update) to keep YouTube/social extractors fresh.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StowInkMutedOnDark
                )
                Text(
                    text = "• Check App Update / Sync Rules (manual buttons only): Queries github.com/omkarspace/stow.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StowInkMutedOnDark
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("GOT IT", color = StowLavender, style = MaterialTheme.typography.labelSmall)
            }
        },
        shape = RoundedCornerShape(22.dp)
    )
}

@Composable
fun SettingsClearHistoryDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StowPineDark,
        title = { Text("Clear history?", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark) },
        text = {
            Text(
                text = "This removes all download records from Stow. Files already saved in your device gallery will not be deleted.",
                style = MaterialTheme.typography.bodyMedium,
                color = StowInkMutedOnDark
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = ErrorRedDark, contentColor = StowPineDark),
                shape = RoundedCornerShape(10.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Text("CLEAR ALL", style = MaterialTheme.typography.labelSmall)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = StowInkMutedOnDark, style = MaterialTheme.typography.labelSmall)
            }
        },
        shape = RoundedCornerShape(22.dp)
    )
}
