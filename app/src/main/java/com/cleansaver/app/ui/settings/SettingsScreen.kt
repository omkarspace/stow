package com.cleansaver.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cleansaver.app.ui.components.StowCanvasHeader
import com.cleansaver.app.ui.components.StowDarkBlock
import com.cleansaver.app.ui.library.LibraryViewModel
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowPineDark
import com.cleansaver.app.ui.theme.StowPineElevated
import com.cleansaver.app.ui.theme.StowPineMuted
import com.cleansaver.app.ui.theme.SuccessGreenDark
import com.cleansaver.app.util.LibraryBackupManager
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    libraryViewModel: LibraryViewModel,
    snackbarHostState: SnackbarHostState
) {
    val state by viewModel.uiState.collectAsState()
    val libraryState by libraryViewModel.uiState.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.loadEngineVersionIfNeeded()
    }
    val scope = rememberCoroutineScope()
    var showClearConfirm by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var showNetworkTransparency by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var albumDraft by remember(state.customAlbumName) { mutableStateOf(state.customAlbumName) }
    var customArgsDraft by remember(state.customYtDlpArgs) { mutableStateOf(state.customYtDlpArgs) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                viewModel.setCustomOutputTreeUri(uri.toString())
                scope.launch { snackbarHostState.showSnackbar("Custom output folder saved") }
            } catch (_: Exception) {
                scope.launch { snackbarHostState.showSnackbar("Could not persist folder access") }
            }
        }
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = StowLavender,
        selectedLabelColor = StowPineDark,
        containerColor = StowPineElevated,
        labelColor = StowInkMutedOnDark
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Lightweight Canvas-Direct Swiss Header
        StowCanvasHeader(
            title = "SETTINGS",
            badgeText = "V${state.appVersion}"
        )

        // Block 1: Appearance & Automation
        StowDarkBlock {
            Text("Appearance", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark)
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("SYSTEM" to "SYSTEM", "LIGHT" to "LIGHT", "DARK" to "DARK").forEach { (mode, label) ->
                    FilterChip(
                        selected = state.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(10.dp),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = state.themeMode == mode,
                            borderColor = StowPineMuted
                        )
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            SettingsToggleRow(
                title = "AMOLED pitch black",
                subtitle = "Pure #000000 background in dark mode",
                checked = state.amoledDark,
                onCheckedChange = { viewModel.setAmoledDark(it) }
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)
                SettingsToggleRow(
                    title = "Dynamic color (Material You)",
                    subtitle = "Match system wallpaper palette on Android 12+",
                    checked = state.dynamicColor,
                    onCheckedChange = { viewModel.setDynamicColor(it) }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            SettingsToggleRow(
                title = "Clipboard auto-detect",
                subtitle = "Fetch copied links automatically on focus",
                checked = state.clipboardAutoDetect,
                onCheckedChange = { viewModel.setClipboardAutoDetect(it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            SettingsToggleRow(
                title = "Instant 1-tap Share save",
                subtitle = "Skip format picker and download best quality on share",
                checked = state.instantShareSave,
                onCheckedChange = { viewModel.setInstantShareSave(it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            SettingsToggleRow(
                title = "Wi-Fi only downloads",
                subtitle = "Block downloads on cellular data",
                checked = state.wifiOnlyDownloads,
                onCheckedChange = { viewModel.setWifiOnlyDownloads(it) }
            )
        }

        // Block 2: Downloads & Storage
        StowDarkBlock {
            Text("Downloads & storage", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark)
            Spacer(modifier = Modifier.height(12.dp))

            Text("Default quality", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("BEST" to "BEST QUALITY", "DATA_SAVER" to "DATA SAVER").forEach { (q, label) ->
                    FilterChip(
                        selected = state.qualityPreference == q,
                        onClick = { viewModel.setQualityPreference(q) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(10.dp),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = state.qualityPreference == q, borderColor = StowPineMuted)
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Text("File naming", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("DEFAULT" to "STOW_TITLE", "CREATOR_DATE" to "CREATOR_TITLE").forEach { (p, label) ->
                    FilterChip(
                        selected = state.fileNamingPattern == p,
                        onClick = { viewModel.setFileNamingPattern(p) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(10.dp),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = state.fileNamingPattern == p, borderColor = StowPineMuted)
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Text("Gallery subfolder", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = albumDraft,
                    onValueChange = { albumDraft = it },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = StowInkOnDark,
                        unfocusedTextColor = StowInkOnDark,
                        focusedBorderColor = StowLavender,
                        unfocusedBorderColor = StowPineMuted,
                        focusedContainerColor = StowPineElevated,
                        unfocusedContainerColor = StowPineElevated
                    )
                )
                Button(
                    onClick = { viewModel.setCustomAlbumName(albumDraft) },
                    enabled = albumDraft.trim() != state.customAlbumName && albumDraft.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StowLavender, contentColor = StowPineDark),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("SAVE", style = MaterialTheme.typography.labelSmall)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Custom folder (SAF / SD card)", style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
                    Text(
                        text = if (state.customOutputTreeUri.isNotBlank()) "Custom folder active (falls back to Gallery if unmounted)" else "Default: Device Gallery (Movies/Music/Pictures)",
                        style = MaterialTheme.typography.bodySmall,
                        color = StowInkMutedOnDark
                    )
                }
                Row {
                    if (state.customOutputTreeUri.isNotBlank()) {
                        TextButton(onClick = { viewModel.setCustomOutputTreeUri("") }) {
                            Text("RESET", color = ErrorRedDark, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    TextButton(onClick = { folderPickerLauncher.launch(null) }) {
                        Text("PICK", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Text("Download speed limit", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "MAX", 500 to "500K", 1024 to "1M", 5120 to "5M").forEach { (kbps, label) ->
                    FilterChip(
                        selected = state.speedLimitKbps == kbps,
                        onClick = { viewModel.setSpeedLimitKbps(kbps) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(10.dp),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = state.speedLimitKbps == kbps, borderColor = StowPineMuted)
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Text("Custom yt-dlp flags (advanced)", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customArgsDraft,
                    onValueChange = { customArgsDraft = it },
                    placeholder = { Text("e.g. --geo-bypass --proxy socks5://...", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = StowInkOnDark,
                        unfocusedTextColor = StowInkOnDark,
                        focusedBorderColor = StowLavender,
                        unfocusedBorderColor = StowPineMuted,
                        focusedContainerColor = StowPineElevated,
                        unfocusedContainerColor = StowPineElevated
                    )
                )
                Button(
                    onClick = {
                        viewModel.setCustomYtDlpArgs(customArgsDraft)
                        scope.launch { snackbarHostState.showSnackbar("Saved custom yt-dlp flags") }
                    },
                    enabled = customArgsDraft.trim() != state.customYtDlpArgs,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StowLavender, contentColor = StowPineDark),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("SAVE", style = MaterialTheme.typography.labelSmall)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Text("Concurrent downloads", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 4).forEach { count ->
                    FilterChip(
                        selected = state.concurrentDownloads == count,
                        onClick = { viewModel.setConcurrentDownloads(count) },
                        label = { Text("$count", style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(10.dp),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = state.concurrentDownloads == count, borderColor = StowPineMuted)
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            SettingsToggleRow(
                title = "Turbo Aria2c (non-YouTube)",
                subtitle = "Multi-connection acceleration on supported sites (auto-disabled on YouTube)",
                checked = state.useAria2c,
                onCheckedChange = { viewModel.setUseAria2c(it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            SettingsToggleRow(
                title = "SponsorBlock",
                subtitle = "Automatically remove sponsor segments & embed chapters",
                checked = state.sponsorBlockEnabled,
                onCheckedChange = { viewModel.setSponsorBlockEnabled(it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Text("Subtitle language", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("en" to "EN", "hi" to "HI", "es" to "ES", "all" to "ALL").forEach { (lang, label) ->
                    FilterChip(
                        selected = state.subtitleLang == lang,
                        onClick = { viewModel.setSubtitleLang(lang) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(10.dp),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = state.subtitleLang == lang, borderColor = StowPineMuted)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            SettingsToggleRow(
                title = "Include auto-generated captions",
                subtitle = "Fall back to auto-captions when manual subtitles aren't available",
                checked = state.includeAutoSubtitles,
                onCheckedChange = { viewModel.setIncludeAutoSubtitles(it) }
            )
        }

        // Block 3: Privacy, Vault & Local Cookies
        StowDarkBlock {
            SettingsToggleRow(
                title = "Incognito mode",
                subtitle = "Save files to Gallery without logging them in Stow Library",
                checked = state.incognitoMode,
                onCheckedChange = { viewModel.setIncognitoMode(it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            SettingsToggleRow(
                title = "Biometric vault lock",
                subtitle = "Require fingerprint, face, or PIN to open Library (auto-locks in background)",
                checked = state.vaultLockEnabled,
                onCheckedChange = { viewModel.setVaultLockEnabled(it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            SettingsToggleRow(
                title = "Use local cookies.txt",
                subtitle = if (state.hasCookies) "Cookies stored locally on-device (burner account recommended)" else "Optional: fixes YouTube bot checks, age-restricted & Instagram login walls",
                checked = state.cookiesEnabled,
                onCheckedChange = { viewModel.setCookiesEnabled(it) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        if (clip.isBlank()) {
                            scope.launch { snackbarHostState.showSnackbar("Copy Netscape cookies.txt to clipboard first") }
                        } else if (viewModel.saveCookiesFromText(clip)) {
                            scope.launch { snackbarHostState.showSnackbar("Saved local cookies.txt (on-device only)") }
                        } else {
                            scope.launch { snackbarHostState.showSnackbar("Could not save cookies") }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StowPineMuted),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("PASTE COOKIES", style = MaterialTheme.typography.labelSmall, color = StowLavender)
                }
                if (state.hasCookies) {
                    OutlinedButton(
                        onClick = {
                            viewModel.clearCookies()
                            scope.launch { snackbarHostState.showSnackbar("Deleted all local cookies") }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StowPineMuted)
                    ) {
                        Text("DELETE", style = MaterialTheme.typography.labelSmall, color = ErrorRedDark)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "100% on-device · zero ads · zero trackers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StowInkMutedOnDark,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showNetworkTransparency = true }) {
                    Text("NETWORK AUDIT", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Block 4: Collapsible Engine, Updates & Data
        StowDarkBlock {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { advancedExpanded = !advancedExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Advanced & engine", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark)
                    Text(
                        text = "yt-dlp ${state.ytDlpVersion} · Updates · Logs · Backup · Cache",
                        style = MaterialTheme.typography.bodySmall,
                        color = StowInkMutedOnDark
                    )
                }
                Text(
                    text = if (advancedExpanded) "▲ HIDE" else "▼ EXPAND",
                    style = MaterialTheme.typography.labelSmall,
                    color = StowLavender
                )
            }

            AnimatedVisibility(visible = advancedExpanded || state.isUpdatingYtDlp || state.ytDlpUpdateMessage != null) {
                Column {
            Spacer(modifier = Modifier.height(12.dp))

            Text("yt-dlp update channel (use Nightly for fast YouTube fixes)", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("STABLE" to "STABLE", "NIGHTLY" to "NIGHTLY", "MASTER" to "MASTER").forEach { (ch, label) ->
                    FilterChip(
                        selected = state.ytDlpChannel == ch,
                        onClick = { viewModel.setYtDlpChannel(ch) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(10.dp),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = state.ytDlpChannel == ch, borderColor = StowPineMuted)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Primary 1-Tap yt-dlp Engine Update Button
            Button(
                onClick = { viewModel.updateYtDlpEngine() },
                enabled = !state.isUpdatingYtDlp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StowLavender, contentColor = StowPineDark),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                if (state.isUpdatingYtDlp) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = StowPineDark)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("UPDATING YT-DLP...", style = MaterialTheme.typography.labelLarge)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("UPDATE YT-DLP ENGINE", style = MaterialTheme.typography.labelLarge)
                }
            }

            state.ytDlpUpdateMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.ytDlpUpdateSuccess) SuccessGreenDark else ErrorRedDark
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.refreshParserConfig() },
                    enabled = !state.isRefreshingConfig,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StowPineMuted),
                    modifier = Modifier.weight(1f)
                ) {
                    if (state.isRefreshingConfig) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = StowLavender)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = StowLavender, modifier = Modifier.size(15.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("SYNC RULES", style = MaterialTheme.typography.labelSmall, color = StowInkOnDark)
                }

                OutlinedButton(
                    onClick = { viewModel.checkForUpdate() },
                    enabled = !state.isCheckingUpdate,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StowPineMuted),
                    modifier = Modifier.weight(1f)
                ) {
                    if (state.isCheckingUpdate) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = StowLavender)
                    } else {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = StowLavender, modifier = Modifier.size(15.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("APP UPDATE", style = MaterialTheme.typography.labelSmall, color = StowInkOnDark)
                }
            }

            state.configRefreshMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.configRefreshSuccess) SuccessGreenDark else StowInkMutedOnDark
                )
            }

            state.updateCheckMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.updateInfo?.isUpdateAvailable == true) SuccessGreenDark else StowInkMutedOnDark,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.updateInfo?.isUpdateAvailable == true) {
                        TextButton(onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.updateInfo!!.releaseUrl)))
                            } catch (_: Exception) {}
                        }) {
                            Text("GET", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Extraction log", style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
                    Text("Recent yt-dlp & fallback logs", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
                }
                TextButton(onClick = {
                    viewModel.refreshDiagnosticLogs()
                    showDiagnostics = true
                }) {
                    Icon(Icons.Default.BugReport, contentDescription = null, tint = StowLavender, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("VIEW", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Library backup (JSON)", style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
                    Text("Export or restore favorites, tags & metadata", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
                }
                Row {
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        if (clip.isBlank()) {
                            scope.launch { snackbarHostState.showSnackbar("Copy backup JSON to clipboard first") }
                        } else {
                            libraryViewModel.importBackupJson(clip) { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        }
                    }) {
                        Text("IMPORT", color = StowInkOnDark, style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick = {
                        if (libraryState.items.isEmpty()) {
                            scope.launch { snackbarHostState.showSnackbar("Library is empty") }
                        } else {
                            LibraryBackupManager.shareBackupJson(context, libraryState.items)
                        }
                    }) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, tint = StowLavender, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("EXPORT", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Clear engine cache", style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
                    Text("Removes leftover temp & yt-dlp cache files", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
                }
                TextButton(onClick = {
                    viewModel.clearEngineCache { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                }) {
                    Text("CLEAN", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = StowPineMuted)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Clear library history", style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
                    Text("Gallery files stay intact", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
                }
                TextButton(onClick = { showClearConfirm = true }) {
                    Text("CLEAR", color = ErrorRedDark, style = MaterialTheme.typography.labelSmall)
                }
            }
                }
            }
        }

        // Open-Source Footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "STOW® · 100% ON-DEVICE · MIT",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
            )
            TextButton(
                onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/omkarspace/stow")))
                    } catch (_: Exception) {}
                }
            ) {
                Text(
                    text = "GITHUB →",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }

    if (showDiagnostics) {
        AlertDialog(
            onDismissRequest = { showDiagnostics = false },
            containerColor = StowPineDark,
            title = { Text("Extraction log", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (state.diagnosticLogs.isEmpty()) {
                        Text("No extraction activity recorded yet.", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
                    } else {
                        state.diagnosticLogs.forEach { line ->
                            Text(line, style = MaterialTheme.typography.bodySmall, color = StowInkOnDark, modifier = Modifier.padding(vertical = 2.dp))
                        }
                    }
                }
            },
            confirmButton = {
                Row {
                    if (state.diagnosticLogs.isNotEmpty()) {
                        TextButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Stow Logs", state.diagnosticLogs.joinToString("\n")))
                            scope.launch { snackbarHostState.showSnackbar("Copied logs to clipboard") }
                        }) {
                            Text("COPY", color = StowInkOnDark, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    TextButton(onClick = { showDiagnostics = false }) {
                        Text("CLOSE", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            dismissButton = {
                if (state.diagnosticLogs.isNotEmpty()) {
                    TextButton(onClick = { viewModel.clearDiagnosticLogs() }) {
                        Text("CLEAR", color = StowInkMutedOnDark, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            shape = RoundedCornerShape(22.dp)
        )
    }

    if (showNetworkTransparency) {
        AlertDialog(
            onDismissRequest = { showNetworkTransparency = false },
            containerColor = StowPineDark,
            title = { Text("Network transparency", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Stow makes ZERO network calls on startup and includes ZERO analytics, ads, Firebase, or Play Services.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StowInkOnDark
                    )
                    Text(
                        text = "• Media downloads: Direct from your device to the exact URL you paste or share (your own IP, no proxy server).",
                        style = MaterialTheme.typography.bodySmall,
                        color = StowInkMutedOnDark
                    )
                    Text(
                        text = "• Update yt-dlp (manual button only): Downloads official yt-dlp binary from GitHub.",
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
                TextButton(onClick = { showNetworkTransparency = false }) {
                    Text("GOT IT", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                }
            },
            shape = RoundedCornerShape(22.dp)
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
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
                    onClick = {
                        viewModel.clearAllData()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRedDark, contentColor = StowPineDark),
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("CLEAR ALL", style = MaterialTheme.typography.labelSmall)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("CANCEL", color = StowInkMutedOnDark, style = MaterialTheme.typography.labelSmall)
                }
            },
            shape = RoundedCornerShape(22.dp)
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StowPineDark,
                checkedTrackColor = StowLavender,
                uncheckedThumbColor = StowInkMutedOnDark,
                uncheckedTrackColor = StowPineElevated,
                uncheckedBorderColor = StowPineMuted
            )
        )
    }
}
