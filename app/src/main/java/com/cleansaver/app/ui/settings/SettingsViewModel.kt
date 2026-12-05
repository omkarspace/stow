package com.cleansaver.app.ui.settings

import android.webkit.CookieManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cleansaver.app.data.engine.DownloadQueueManager
import com.cleansaver.app.data.engine.YtDlpEngine
import com.cleansaver.app.di.AppContainer
import com.cleansaver.app.domain.model.DownloadPreset
import com.cleansaver.app.domain.repository.LibraryRepository
import com.cleansaver.app.domain.repository.UserPrefsRepository
import com.cleansaver.app.domain.usecase.RefreshConfigUseCase
import com.cleansaver.app.ui.state.SettingsUiState
import com.cleansaver.app.util.AppUpdateChecker
import com.cleansaver.app.util.ExtractionLogger
import com.cleansaver.app.util.LibraryBackupManager
import com.cleansaver.app.util.ReleaseUpdateInfo
import com.cleansaver.app.util.SettingsBackupPayload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val userPrefsRepository: UserPrefsRepository,
    private val refreshConfigUseCase: RefreshConfigUseCase,
    private val libraryRepository: LibraryRepository,
    private val appUpdateChecker: AppUpdateChecker,
    private val ytDlpEngine: YtDlpEngine,
    private val downloadQueueManager: DownloadQueueManager? = null,
    private val appVersionName: String
) : ViewModel() {

    private val _isRefreshing = MutableStateFlow(false)
    private val _refreshMessage = MutableStateFlow<String?>(null)
    private val _refreshSuccess = MutableStateFlow(true)
    private val _isCheckingUpdate = MutableStateFlow(false)
    private val _updateInfo = MutableStateFlow<ReleaseUpdateInfo?>(null)
    private val _updateMessage = MutableStateFlow<String?>(null)
    private val _isUpdatingYtDlp = MutableStateFlow(false)
    private val _ytDlpMessage = MutableStateFlow<String?>(null)
    private val _ytDlpSuccess = MutableStateFlow(true)
    private val _ytDlpVersion = MutableStateFlow("bundled")
    private val _hasCookies = MutableStateFlow(ytDlpEngine.hasCookies())
    private val _logs = MutableStateFlow<List<String>>(emptyList())

    private var versionLoaded = false

    fun loadEngineVersionIfNeeded() {
        if (versionLoaded) return
        versionLoaded = true
        viewModelScope.launch {
            _ytDlpVersion.value = ytDlpEngine.getEngineVersion()
        }
    }

    private data class CorePrefs(
        val theme: String,
        val amoledDark: Boolean,
        val dynamicColor: Boolean,
        val clipboard: Boolean,
        val fairUse: Boolean
    )

    private data class AutomationPrefs(
        val instantShare: Boolean,
        val wifiOnly: Boolean,
        val vaultLock: Boolean,
        val incognito: Boolean,
        val cookiesEnabled: Boolean
    )

    private data class DownloadPrefs(
        val quality: String,
        val naming: String,
        val album: String,
        val sponsorBlock: Boolean,
        val subtitleLang: String
    )

    private data class EnginePrefs(
        val ytDlpChannel: String,
        val includeAutoSubs: Boolean,
        val concurrentDownloads: Int,
        val useAria2c: Boolean,
        val ytDlpVersion: String
    )

    private data class ActionState(
        val isRefreshing: Boolean,
        val refreshMsg: String?,
        val isCheckingUpdate: Boolean,
        val updateInfo: ReleaseUpdateInfo?,
        val updateMsg: String?
    )

    private data class EngineStatus(
        val isUpdatingYtDlp: Boolean,
        val ytDlpMsg: String?,
        val ytDlpSuccess: Boolean,
        val logs: List<String>,
        val hasCookies: Boolean
    )

    private val corePrefsFlow = combine(
        userPrefsRepository.themeMode,
        userPrefsRepository.amoledDark,
        userPrefsRepository.dynamicColor,
        userPrefsRepository.clipboardAutoDetect,
        userPrefsRepository.fairUseAccepted
    ) { theme, amoled, dynamic, clipboard, fairUse ->
        CorePrefs(theme, amoled, dynamic, clipboard, fairUse)
    }

    private val automationPrefsFlow = combine(
        userPrefsRepository.instantShareSave,
        userPrefsRepository.wifiOnlyDownloads,
        userPrefsRepository.vaultLockEnabled,
        userPrefsRepository.incognitoMode,
        userPrefsRepository.cookiesEnabled
    ) { instantShare, wifiOnly, vaultLock, incognito, cookies ->
        AutomationPrefs(instantShare, wifiOnly, vaultLock, incognito, cookies)
    }

    private val downloadPrefsFlow = combine(
        userPrefsRepository.qualityPreference,
        userPrefsRepository.fileNamingPattern,
        userPrefsRepository.customAlbumName,
        userPrefsRepository.sponsorBlockEnabled,
        userPrefsRepository.subtitleLang
    ) { quality, naming, album, sponsorBlock, subLang ->
        DownloadPrefs(quality, naming, album, sponsorBlock, subLang)
    }

    private val enginePrefsFlow = combine(
        userPrefsRepository.ytDlpChannel,
        userPrefsRepository.includeAutoSubtitles,
        userPrefsRepository.concurrentDownloads,
        userPrefsRepository.useAria2c,
        _ytDlpVersion
    ) { channel, autoSubs, concurrent, aria2c, ver ->
        EnginePrefs(channel, autoSubs, concurrent, aria2c, ver)
    }

    private val actionStateFlow = combine(
        _isRefreshing,
        _refreshMessage,
        _isCheckingUpdate,
        _updateInfo,
        _updateMessage
    ) { refreshing, msg, checkingUpd, updInfo, updMsg ->
        ActionState(refreshing, msg, checkingUpd, updInfo, updMsg)
    }

    private val engineStatusFlow = combine(
        _isUpdatingYtDlp,
        _ytDlpMessage,
        _ytDlpSuccess,
        _logs,
        _hasCookies
    ) { updating, msg, ok, logs, hasCookies ->
        EngineStatus(updating, msg, ok, logs, hasCookies)
    }

    private data class PowerPrefs(
        val customOutputTreeUri: String,
        val speedLimitKbps: Int,
        val customYtDlpArgs: String,
        val videoContainer: String,
        val sponsorBlockCategories: String
    )

    private data class ExtraDownloadPrefs(
        val filenameTemplate: String,
        val sortByPlatformSubfolder: Boolean,
        val chargingOnly: Boolean
    )

    private val powerPrefsFlow = combine(
        userPrefsRepository.customOutputTreeUri,
        userPrefsRepository.speedLimitKbps,
        userPrefsRepository.customYtDlpArgs,
        userPrefsRepository.videoContainerPreference,
        userPrefsRepository.sponsorBlockCategories
    ) { treeUri, speedKbps, customArgs, container, sbCats ->
        PowerPrefs(treeUri, speedKbps, customArgs, container, sbCats)
    }

    private val extraDownloadPrefsFlow = combine(
        userPrefsRepository.filenameTemplate,
        userPrefsRepository.sortByPlatformSubfolder,
        userPrefsRepository.chargingOnlyDownloads
    ) { template, sortSub, charging ->
        ExtraDownloadPrefs(template, sortSub, charging)
    }

    private val allPrefsFlow = combine(
        corePrefsFlow,
        automationPrefsFlow,
        downloadPrefsFlow,
        enginePrefsFlow,
        powerPrefsFlow
    ) { core, auto, dl, engPrefs, power ->
        Triple(Pair(core, auto), Pair(dl, engPrefs), power)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        allPrefsFlow,
        extraDownloadPrefsFlow,
        actionStateFlow,
        engineStatusFlow,
        _refreshSuccess
    ) { prefsTriple, extra, act, eng, refreshOk ->
        val (core, auto) = prefsTriple.first
        val (dl, engPrefs) = prefsTriple.second
        val power = prefsTriple.third
        SettingsUiState(
            themeMode = core.theme,
            amoledDark = core.amoledDark,
            dynamicColor = core.dynamicColor,
            clipboardAutoDetect = core.clipboard,
            fairUseAccepted = core.fairUse,
            instantShareSave = auto.instantShare,
            wifiOnlyDownloads = auto.wifiOnly,
            vaultLockEnabled = auto.vaultLock,
            incognitoMode = auto.incognito,
            cookiesEnabled = auto.cookiesEnabled,
            hasCookies = eng.hasCookies,
            customOutputTreeUri = power.customOutputTreeUri,
            speedLimitKbps = power.speedLimitKbps,
            customYtDlpArgs = power.customYtDlpArgs,
            videoContainerPreference = power.videoContainer,
            sponsorBlockCategories = power.sponsorBlockCategories,
            filenameTemplate = extra.filenameTemplate,
            sortByPlatformSubfolder = extra.sortByPlatformSubfolder,
            chargingOnlyDownloads = extra.chargingOnly,
            qualityPreference = dl.quality,
            fileNamingPattern = dl.naming,
            customAlbumName = dl.album,
            sponsorBlockEnabled = dl.sponsorBlock,
            subtitleLang = dl.subtitleLang,
            ytDlpChannel = engPrefs.ytDlpChannel,
            ytDlpVersion = engPrefs.ytDlpVersion,
            includeAutoSubtitles = engPrefs.includeAutoSubs,
            concurrentDownloads = engPrefs.concurrentDownloads,
            useAria2c = engPrefs.useAria2c,
            isLoaded = true,
            isRefreshingConfig = act.isRefreshing,
            configRefreshMessage = act.refreshMsg,
            configRefreshSuccess = refreshOk,
            isCheckingUpdate = act.isCheckingUpdate,
            updateInfo = act.updateInfo,
            updateCheckMessage = act.updateMsg,
            isUpdatingYtDlp = eng.isUpdatingYtDlp,
            ytDlpUpdateMessage = eng.ytDlpMsg,
            ytDlpUpdateSuccess = eng.ytDlpSuccess,
            diagnosticLogs = eng.logs,
            appVersion = appVersionName
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState(isLoaded = false, appVersion = appVersionName)
    )

    fun setThemeMode(mode: String) {
        viewModelScope.launch { userPrefsRepository.setThemeMode(mode) }
    }

    fun setAmoledDark(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setAmoledDark(enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setDynamicColor(enabled) }
    }

    fun setClipboardAutoDetect(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setClipboardAutoDetect(enabled) }
    }

    fun setFairUseAccepted(accepted: Boolean) {
        viewModelScope.launch { userPrefsRepository.setFairUseAccepted(accepted) }
    }

    fun setInstantShareSave(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setInstantShareSave(enabled) }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setWifiOnlyDownloads(enabled) }
    }

    fun setVaultLockEnabled(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setVaultLockEnabled(enabled) }
    }

    fun setQualityPreference(quality: String) {
        viewModelScope.launch { userPrefsRepository.setQualityPreference(quality) }
    }

    fun setFileNamingPattern(pattern: String) {
        viewModelScope.launch { userPrefsRepository.setFileNamingPattern(pattern) }
    }

    fun setCustomAlbumName(album: String) {
        viewModelScope.launch { userPrefsRepository.setCustomAlbumName(album) }
    }

    fun setYtDlpChannel(channel: String) {
        viewModelScope.launch { userPrefsRepository.setYtDlpChannel(channel) }
    }

    fun setIncognitoMode(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setIncognitoMode(enabled) }
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setSponsorBlockEnabled(enabled) }
    }

    fun setSubtitleLang(lang: String) {
        viewModelScope.launch { userPrefsRepository.setSubtitleLang(lang) }
    }

    fun setIncludeAutoSubtitles(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setIncludeAutoSubtitles(enabled) }
    }

    fun setConcurrentDownloads(count: Int) {
        viewModelScope.launch { userPrefsRepository.setConcurrentDownloads(count) }
    }

    fun setUseAria2c(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setUseAria2c(enabled) }
    }

    fun setCookiesEnabled(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setCookiesEnabled(enabled) }
    }

    fun setCustomOutputTreeUri(uri: String) {
        viewModelScope.launch { userPrefsRepository.setCustomOutputTreeUri(uri) }
    }

    fun setSpeedLimitKbps(kbps: Int) {
        viewModelScope.launch { userPrefsRepository.setSpeedLimitKbps(kbps) }
    }

    fun setCustomYtDlpArgs(args: String) {
        viewModelScope.launch { userPrefsRepository.setCustomYtDlpArgs(args) }
    }

    fun setVideoContainerPreference(container: String) {
        viewModelScope.launch { userPrefsRepository.setVideoContainerPreference(container) }
    }

    fun toggleSponsorBlockCategory(category: String) {
        val current = uiState.value.sponsorBlockCategories
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toMutableSet()
        if (current.contains(category)) {
            if (current.size > 1) current.remove(category)
        } else {
            current.add(category)
        }
        viewModelScope.launch {
            userPrefsRepository.setSponsorBlockCategories(current.joinToString(","))
        }
    }

    fun setFilenameTemplate(template: String) {
        viewModelScope.launch { userPrefsRepository.setFilenameTemplate(template) }
    }

    fun setSortByPlatformSubfolder(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setSortByPlatformSubfolder(enabled) }
    }

    fun setChargingOnlyDownloads(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepository.setChargingOnlyDownloads(enabled) }
    }

    fun saveCookiesFromText(rawText: String): Boolean {
        val ok = ytDlpEngine.saveCookies(rawText)
        _hasCookies.value = ytDlpEngine.hasCookies()
        if (ok) {
            viewModelScope.launch { userPrefsRepository.setCookiesEnabled(true) }
        }
        return ok
    }

    fun mergeCookiesFromWebView(rawNetscapeText: String): Boolean {
        val ok = ytDlpEngine.mergeAndSaveCookies(rawNetscapeText)
        _hasCookies.value = ytDlpEngine.hasCookies()
        if (ok) {
            viewModelScope.launch { userPrefsRepository.setCookiesEnabled(true) }
        }
        return ok
    }

    fun buildSettingsBackupPayload(onReady: (SettingsBackupPayload) -> Unit) {
        viewModelScope.launch {
            val s = uiState.value
            val presetsRaw = userPrefsRepository.downloadPresetsJson.first()
            onReady(
                SettingsBackupPayload(
                    themeMode = s.themeMode,
                    amoledDark = s.amoledDark,
                    dynamicColor = s.dynamicColor,
                    clipboardAutoDetect = s.clipboardAutoDetect,
                    instantShareSave = s.instantShareSave,
                    wifiOnlyDownloads = s.wifiOnlyDownloads,
                    chargingOnlyDownloads = s.chargingOnlyDownloads,
                    qualityPreference = s.qualityPreference,
                    videoContainerPreference = s.videoContainerPreference,
                    fileNamingPattern = s.fileNamingPattern,
                    filenameTemplate = s.filenameTemplate,
                    customAlbumName = s.customAlbumName,
                    sortByPlatformSubfolder = s.sortByPlatformSubfolder,
                    ytDlpChannel = s.ytDlpChannel,
                    sponsorBlockEnabled = s.sponsorBlockEnabled,
                    sponsorBlockCategories = s.sponsorBlockCategories,
                    subtitleLang = s.subtitleLang,
                    includeAutoSubtitles = s.includeAutoSubtitles,
                    concurrentDownloads = s.concurrentDownloads,
                    useAria2c = s.useAria2c,
                    speedLimitKbps = s.speedLimitKbps,
                    customYtDlpArgs = s.customYtDlpArgs,
                    presets = DownloadPreset.decodeList(presetsRaw)
                )
            )
        }
    }

    fun importFullBackupJson(rawJson: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val parsed = LibraryBackupManager.parseFullBackupJson(rawJson)
            if (parsed.isFailure) {
                onResult("Invalid backup JSON: ${parsed.exceptionOrNull()?.message ?: "parse error"}")
                return@launch
            }
            val bundle = parsed.getOrThrow()
            var restoredSettings = false
            bundle.settings?.let { cfg ->
                userPrefsRepository.setThemeMode(cfg.themeMode)
                userPrefsRepository.setAmoledDark(cfg.amoledDark)
                userPrefsRepository.setDynamicColor(cfg.dynamicColor)
                userPrefsRepository.setClipboardAutoDetect(cfg.clipboardAutoDetect)
                userPrefsRepository.setInstantShareSave(cfg.instantShareSave)
                userPrefsRepository.setWifiOnlyDownloads(cfg.wifiOnlyDownloads)
                userPrefsRepository.setChargingOnlyDownloads(cfg.chargingOnlyDownloads)
                userPrefsRepository.setQualityPreference(cfg.qualityPreference)
                userPrefsRepository.setVideoContainerPreference(cfg.videoContainerPreference)
                userPrefsRepository.setFileNamingPattern(cfg.fileNamingPattern)
                userPrefsRepository.setFilenameTemplate(cfg.filenameTemplate)
                userPrefsRepository.setCustomAlbumName(cfg.customAlbumName)
                userPrefsRepository.setSortByPlatformSubfolder(cfg.sortByPlatformSubfolder)
                userPrefsRepository.setYtDlpChannel(cfg.ytDlpChannel)
                userPrefsRepository.setSponsorBlockEnabled(cfg.sponsorBlockEnabled)
                userPrefsRepository.setSponsorBlockCategories(cfg.sponsorBlockCategories)
                userPrefsRepository.setSubtitleLang(cfg.subtitleLang)
                userPrefsRepository.setIncludeAutoSubtitles(cfg.includeAutoSubtitles)
                userPrefsRepository.setConcurrentDownloads(cfg.concurrentDownloads)
                userPrefsRepository.setUseAria2c(cfg.useAria2c)
                userPrefsRepository.setSpeedLimitKbps(cfg.speedLimitKbps)
                // Sanitize imported yt-dlp args to strip blocked shell/file-access flags (e.g. --exec)
                val safeCustomArgs = YtDlpEngine.parseExtraArgs(cfg.customYtDlpArgs)
                    .joinToString(" ") { (f, v) -> if (v != null) "$f $v" else f }
                userPrefsRepository.setCustomYtDlpArgs(safeCustomArgs)
                if (cfg.presets.isNotEmpty()) {
                    val safePresets = cfg.presets.map { preset ->
                        val safeExtra = YtDlpEngine.parseExtraArgs(preset.extraArgs)
                            .joinToString(" ") { (f, v) -> if (v != null) "$f $v" else f }
                        preset.copy(extraArgs = safeExtra)
                    }
                    userPrefsRepository.setDownloadPresetsJson(DownloadPreset.encodeList(safePresets))
                }
                restoredSettings = true
            }
            val libCount = if (bundle.library.isNotEmpty()) {
                libraryRepository.importBackupEntries(bundle.library).getOrDefault(0)
            } else 0
            val msg = buildString {
                if (restoredSettings) append("Settings restored")
                if (libCount > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("$libCount library item(s) restored")
                }
                if (isEmpty()) append("Backup imported (0 items)")
            }
            onResult(msg)
        }
    }

    fun clearCookies() {
        ytDlpEngine.clearCookies()
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        _hasCookies.value = false
        viewModelScope.launch { userPrefsRepository.setCookiesEnabled(false) }
    }

    fun updateYtDlpEngine() {
        viewModelScope.launch {
            _isUpdatingYtDlp.value = true
            _ytDlpMessage.value = null
            val result = ytDlpEngine.updateEngine()
            _isUpdatingYtDlp.value = false
            _ytDlpSuccess.value = result.isSuccess
            _ytDlpVersion.value = ytDlpEngine.getEngineVersion()
            _ytDlpMessage.value = result.getOrElse {
                "Update failed: ${it.message ?: "check connection"}"
            }
        }
    }

    fun refreshParserConfig() {
        viewModelScope.launch {
            _isRefreshing.value = true
            _refreshMessage.value = null
            val result = refreshConfigUseCase(force = true)
            _isRefreshing.value = false
            _refreshSuccess.value = result.isSuccess
            _refreshMessage.value = if (result.isSuccess) {
                "Parser rules are up to date."
            } else {
                "Offline — using bundled fallback rules."
            }
        }
    }

    fun checkForUpdate() {
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            _updateMessage.value = null
            val result = appUpdateChecker.checkForUpdate(appVersionName)
            _isCheckingUpdate.value = false
            if (result.isSuccess) {
                val info = result.getOrThrow()
                _updateInfo.value = info
                _updateMessage.value = if (info.isUpdateAvailable) {
                    "Update available: v${info.latestVersion}"
                } else {
                    "You're on the latest version (v$appVersionName)."
                }
            } else {
                _updateMessage.value = "Could not check GitHub Releases right now."
            }
        }
    }

    fun refreshDiagnosticLogs() {
        _logs.value = ExtractionLogger.getLogs()
    }

    fun clearDiagnosticLogs() {
        ExtractionLogger.clear()
        _logs.value = emptyList()
    }

    fun clearAllData() {
        viewModelScope.launch { libraryRepository.clearHistory() }
    }

    fun clearEngineCache(onResult: (String) -> Unit) {
        viewModelScope.launch {
            val protectedIds = downloadQueueManager?.getProtectedCacheTaskIds().orEmpty()
            val freed = ytDlpEngine.clearEngineCache(protectedIds)
            val label = if (freed > 0L) "Freed ${YtDlpEngine.formatFileSize(freed)} of temp cache" else "Engine cache is already clean"
            onResult(label)
        }
    }

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(
                        userPrefsRepository = container.userPrefsRepository,
                        refreshConfigUseCase = container.refreshConfigUseCase,
                        libraryRepository = container.libraryRepository,
                        appUpdateChecker = container.appUpdateChecker,
                        ytDlpEngine = container.ytDlpEngine,
                        downloadQueueManager = container.downloadQueueManager,
                        appVersionName = container.appVersionName
                    ) as T
                }
            }
    }
}
