package com.cleansaver.app.ui.settings

import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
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
import com.cleansaver.app.core.config.AppConfig
import com.cleansaver.app.core.util.AndroidIntentHelper
import com.cleansaver.app.ui.components.CookieWebViewDialog
import com.cleansaver.app.ui.components.StowCanvasHeader
import com.cleansaver.app.ui.components.StowDarkBlock
import com.cleansaver.app.ui.library.LibraryViewModel
import com.cleansaver.app.ui.settings.components.SettingsChipGroup
import com.cleansaver.app.ui.settings.components.SettingsClearHistoryDialog
import com.cleansaver.app.ui.settings.components.SettingsDiagnosticsDialog
import com.cleansaver.app.ui.settings.components.SettingsDivider
import com.cleansaver.app.ui.settings.components.SettingsNetworkAuditDialog
import com.cleansaver.app.ui.settings.components.SettingsToggleRow
import com.cleansaver.app.ui.theme.ErrorRedDark
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowOnVermilion
import com.cleansaver.app.ui.theme.StowPineDark
import com.cleansaver.app.ui.theme.StowPineElevated
import com.cleansaver.app.ui.theme.StowPineMuted
import com.cleansaver.app.ui.theme.SuccessGreenDark
import com.cleansaver.app.util.LibraryBackupManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    libraryViewModel: LibraryViewModel,
    snackbarHostState: SnackbarHostState,
    isVaultLocked: Boolean = false,
    onUnlockVault: (onUnlocked: () -> Unit) -> Unit = { it() },
    onBack: (() -> Unit)? = null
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
    var showCookieGenerator by remember { mutableStateOf(false) }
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

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = StowInkOnDark,
        unfocusedTextColor = StowInkOnDark,
        focusedBorderColor = StowLavender,
        unfocusedBorderColor = StowPineMuted,
        focusedContainerColor = StowPineElevated,
        unfocusedContainerColor = StowPineElevated
    )

    LaunchedEffect(state.isUpdatingYtDlp) {
        if (state.isUpdatingYtDlp) advancedExpanded = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StowCanvasHeader(
            title = "SETTINGS",
            badgeText = "V${state.appVersion}",
            trailingAction = onBack?.let { back ->
                {
                    TextButton(onClick = back) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("DONE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        )

        // Block 1: Appearance & Automation
        StowDarkBlock {
            Text("Appearance", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark)
            Spacer(modifier = Modifier.height(10.dp))
            SettingsChipGroup(
                label = "Theme",
                options = listOf("SYSTEM" to "SYSTEM", "LIGHT" to "LIGHT", "DARK" to "DARK"),
                selectedValue = state.themeMode,
                onSelect = viewModel::setThemeMode
            )

            SettingsDivider()
            SettingsToggleRow(
                title = "AMOLED pitch black",
                subtitle = "Pure #000000 background in dark mode",
                checked = state.amoledDark,
                onCheckedChange = viewModel::setAmoledDark
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SettingsDivider()
                SettingsToggleRow(
                    title = "Dynamic color (Material You)",
                    subtitle = "Match system wallpaper palette on Android 12+",
                    checked = state.dynamicColor,
                    onCheckedChange = viewModel::setDynamicColor
                )
            }

            SettingsDivider()
            SettingsToggleRow(
                title = "Clipboard auto-detect",
                subtitle = "Fetch copied media links automatically on focus",
                checked = state.clipboardAutoDetect,
                onCheckedChange = viewModel::setClipboardAutoDetect
            )

            SettingsDivider()
            SettingsToggleRow(
                title = "Instant 1-tap Share save",
                subtitle = "Skip format picker and download preferred quality on share",
                checked = state.instantShareSave,
                onCheckedChange = viewModel::setInstantShareSave
            )

            SettingsDivider()
            SettingsToggleRow(
                title = "Wi-Fi only downloads",
                subtitle = "Pause downloads on cellular and auto-resume on Wi-Fi",
                checked = state.wifiOnlyDownloads,
                onCheckedChange = viewModel::setWifiOnlyDownloads
            )

            SettingsDivider()
            SettingsToggleRow(
                title = "Download only while charging",
                subtitle = "Wait for power connection and auto-resume when plugged in",
                checked = state.chargingOnlyDownloads,
                onCheckedChange = viewModel::setChargingOnlyDownloads
            )
        }

        // Block 2: Downloads & Storage
        StowDarkBlock {
            Text("Downloads & storage", style = MaterialTheme.typography.titleLarge, color = StowInkOnDark)
            Spacer(modifier = Modifier.height(12.dp))

            SettingsChipGroup(
                label = "Default quality",
                options = listOf("BEST" to "BEST QUALITY", "DATA_SAVER" to "DATA SAVER"),
                selectedValue = state.qualityPreference,
                onSelect = viewModel::setQualityPreference
            )

            SettingsDivider()
            SettingsChipGroup(
                label = "Video codec & container",
                options = listOf("MP4" to "MP4 (H.264)", "MKV" to "MKV (VP9/AV1 4K)"),
                selectedValue = state.videoContainerPreference,
                onSelect = viewModel::setVideoContainerPreference
            )

            SettingsDivider()
            SettingsChipGroup(
                label = "Filename template",
                options = listOf(
                    "{title}" to "STOW_TITLE",
                    "{creator}_{title}" to "CREATOR_TITLE",
                    "{date}_{title}" to "DATE_TITLE",
                    "{platform}_{creator}_{title}" to "SITE_CREATOR"
                ),
                selectedValue = state.filenameTemplate,
                onSelect = viewModel::setFilenameTemplate
            )

            SettingsDivider()
            SettingsToggleRow(
                title = "Sort into platform subfolders",
                subtitle = "Save into Stow/YouTube, Stow/Instagram, Stow/TikTok, etc.",
                checked = state.sortByPlatformSubfolder,
                onCheckedChange = viewModel::setSortByPlatformSubfolder
            )

            SettingsDivider()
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
                    colors = fieldColors
                )
                Button(
                    onClick = { viewModel.setCustomAlbumName(albumDraft) },
                    enabled = albumDraft.trim() != state.customAlbumName && albumDraft.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StowLavender, contentColor = StowOnVermilion),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("SAVE", style = MaterialTheme.typography.labelSmall)
                }
            }

            SettingsDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Custom folder (SAF / SD card)", style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
                    Text(
                        text = if (state.customOutputTreeUri.isNotBlank()) {
                            "Custom folder active (falls back to Gallery if unmounted)"
                        } else {
                            "Default: Device Gallery (Movies/Music/Pictures)"
                        },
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

            SettingsDivider()
            SettingsChipGroup(
                label = "Download speed limit",
                options = listOf(0 to "MAX", 500 to "500K", 1024 to "1M", 5120 to "5M"),
                selectedValue = state.speedLimitKbps,
                onSelect = viewModel::setSpeedLimitKbps
            )

            SettingsDivider()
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
                    colors = fieldColors
                )
                Button(
                    onClick = {
                        viewModel.setCustomYtDlpArgs(customArgsDraft)
                        scope.launch { snackbarHostState.showSnackbar("Saved custom yt-dlp flags") }
                    },
                    enabled = customArgsDraft.trim() != state.customYtDlpArgs,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StowLavender, contentColor = StowOnVermilion),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("SAVE", style = MaterialTheme.typography.labelSmall)
                }
            }

            SettingsDivider()
            SettingsChipGroup(
                label = "Concurrent downloads",
                options = listOf(1 to "1", 2 to "2", 3 to "3", 4 to "4"),
                selectedValue = state.concurrentDownloads,
                onSelect = viewModel::setConcurrentDownloads
            )

            SettingsDivider()
            SettingsToggleRow(
                title = "Turbo Aria2c (non-YouTube)",
                subtitle = "Opt-in multi-connection accelerator on supported direct links",
                checked = state.useAria2c,
                onCheckedChange = viewModel::setUseAria2c
            )

            SettingsDivider()
            SettingsToggleRow(
                title = "SponsorBlock",
                subtitle = "Automatically remove unwanted segments on YouTube",
                checked = state.sponsorBlockEnabled,
                onCheckedChange = viewModel::setSponsorBlockEnabled
            )
            AnimatedVisibility(visible = state.sponsorBlockEnabled) {
                val activeCats = remember(state.sponsorBlockCategories) {
                    state.sponsorBlockCategories.split(",").map { it.trim().lowercase() }.toSet()
                }
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "sponsor" to "Sponsor",
                            "intro" to "Intro",
                            "outro" to "Outro",
                            "selfpromo" to "Self-Promo",
                            "interaction" to "Like/Sub",
                            "music_offtopic" to "Non-Music"
                        ).forEach { (key, label) ->
                            val selected = activeCats.contains(key)
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.toggleSponsorBlockCategory(key) },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StowLavender,
                                    selectedLabelColor = StowOnVermilion,
                                    containerColor = StowPineElevated,
                                    labelColor = StowInkMutedOnDark
                                )
                            )
                        }
                    }
                }
            }

            SettingsDivider()
            SettingsChipGroup(
                label = "Subtitle language",
                options = listOf("en" to "EN", "hi" to "HI", "es" to "ES", "all" to "ALL"),
                selectedValue = state.subtitleLang,
                onSelect = viewModel::setSubtitleLang
            )

            Spacer(modifier = Modifier.height(10.dp))
            SettingsToggleRow(
                title = "Include auto-generated captions",
                subtitle = "Fall back to auto-captions when manual subtitles aren't available",
                checked = state.includeAutoSubtitles,
                onCheckedChange = viewModel::setIncludeAutoSubtitles
            )
        }

        // Block 3: Privacy, Vault & Local Cookies
        StowDarkBlock {
            SettingsToggleRow(
                title = "Incognito mode",
                subtitle = "Save files to Gallery without logging them in Stow Library",
                checked = state.incognitoMode,
                onCheckedChange = viewModel::setIncognitoMode
            )

            SettingsDivider()
            SettingsToggleRow(
                title = "Biometric vault lock",
                subtitle = "Require fingerprint, face, or PIN to open Library (auto-locks in background)",
                checked = state.vaultLockEnabled,
                onCheckedChange = viewModel::setVaultLockEnabled
            )

            SettingsDivider()
            SettingsToggleRow(
                title = "Use local cookies.txt",
                subtitle = if (state.hasCookies) {
                    "Cookies stored locally on-device (burner account recommended)"
                } else {
                    "Optional: fixes YouTube bot checks, age-restricted & Instagram login walls"
                },
                checked = state.cookiesEnabled,
                onCheckedChange = viewModel::setCookiesEnabled
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { showCookieGenerator = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StowLavender, contentColor = StowOnVermilion),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("SIGN IN (WEBVIEW)", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = {
                        val clip = AndroidIntentHelper.readClipboardText(context)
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
                    Text("PASTE TEXT", style = MaterialTheme.typography.labelSmall, color = StowLavender)
                }
            }
            if (state.hasCookies) {
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        viewModel.clearCookies()
                        scope.launch { snackbarHostState.showSnackbar("Deleted all local cookies") }
                    }
                ) {
                    Text("DELETE STORED COOKIES", style = MaterialTheme.typography.labelSmall, color = ErrorRedDark)
                }
            }

            SettingsDivider()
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

        // Block 4: Collapsible Engine, Updates & Maintenance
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

            AnimatedVisibility(visible = advancedExpanded) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingsChipGroup(
                        label = "yt-dlp update channel (use Nightly for fast YouTube fixes)",
                        options = listOf("STABLE" to "STABLE", "NIGHTLY" to "NIGHTLY", "MASTER" to "MASTER"),
                        selectedValue = state.ytDlpChannel,
                        onSelect = viewModel::setYtDlpChannel
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = { viewModel.updateYtDlpEngine() },
                        enabled = !state.isUpdatingYtDlp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StowLavender, contentColor = StowOnVermilion),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                    ) {
                        if (state.isUpdatingYtDlp) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = StowOnVermilion)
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
                            val updateUrl = state.updateInfo?.takeIf { it.isUpdateAvailable }?.releaseUrl
                            if (!updateUrl.isNullOrBlank()) {
                                TextButton(onClick = { AndroidIntentHelper.openUrl(context, updateUrl) }) {
                                    Text("GET", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    SettingsDivider()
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

                    SettingsDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Backup settings & history (JSON)", style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
                            Text("Export or restore preferences, presets & library metadata", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
                        }
                        Row {
                            TextButton(onClick = {
                                val clip = AndroidIntentHelper.readClipboardText(context)
                                if (clip.isBlank()) {
                                    scope.launch { snackbarHostState.showSnackbar("Copy backup JSON to clipboard first") }
                                } else {
                                    viewModel.importFullBackupJson(clip) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                }
                            }) {
                                Text("IMPORT", color = StowInkOnDark, style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = {
                                val runExport = {
                                    viewModel.buildSettingsBackupPayload { settingsPayload ->
                                        LibraryBackupManager.shareFullBackupJson(context, settingsPayload, libraryState.allItems)
                                    }
                                }
                                if (isVaultLocked) onUnlockVault(runExport) else runExport()
                            }) {
                                Icon(Icons.Default.FileDownload, contentDescription = null, tint = StowLavender, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("EXPORT", color = StowLavender, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    SettingsDivider()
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

                    SettingsDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Clear library history", style = MaterialTheme.typography.titleMedium, color = StowInkOnDark)
                            Text("Gallery files stay intact", style = MaterialTheme.typography.bodySmall, color = StowInkMutedOnDark)
                        }
                        TextButton(onClick = {
                            if (isVaultLocked) {
                                onUnlockVault { showClearConfirm = true }
                            } else {
                                showClearConfirm = true
                            }
                        }) {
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
            TextButton(onClick = { AndroidIntentHelper.openUrl(context, AppConfig.githubRepoUrl) }) {
                Text(
                    text = "GITHUB →",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }

    if (showCookieGenerator) {
        CookieWebViewDialog(
            onCookiesCaptured = { netscapeCookies, siteLabel ->
                showCookieGenerator = false
                if (viewModel.mergeCookiesFromWebView(netscapeCookies)) {
                    scope.launch { snackbarHostState.showSnackbar("Saved $siteLabel cookies locally") }
                } else {
                    scope.launch { snackbarHostState.showSnackbar("Could not save $siteLabel cookies") }
                }
            },
            onDismiss = { showCookieGenerator = false }
        )
    }

    if (showDiagnostics) {
        SettingsDiagnosticsDialog(
            logs = state.diagnosticLogs,
            onCopy = {
                AndroidIntentHelper.copyToClipboard(context, "Stow Logs", state.diagnosticLogs.joinToString("\n"))
                scope.launch { snackbarHostState.showSnackbar("Copied logs to clipboard") }
            },
            onClear = { viewModel.clearDiagnosticLogs() },
            onDismiss = { showDiagnostics = false }
        )
    }

    if (showNetworkTransparency) {
        SettingsNetworkAuditDialog(onDismiss = { showNetworkTransparency = false })
    }

    if (showClearConfirm) {
        SettingsClearHistoryDialog(
            onConfirm = {
                viewModel.clearAllData()
                showClearConfirm = false
            },
            onDismiss = { showClearConfirm = false }
        )
    }
}
