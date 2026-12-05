package com.cleansaver.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cleansaver.app.domain.repository.DownloadPrefsSnapshot
import com.cleansaver.app.domain.repository.UserPrefsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class UserPrefsRepositoryImpl(
    private val dataStore: DataStore<Preferences>
) : UserPrefsRepository {

    companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_AMOLED_DARK = booleanPreferencesKey("amoled_dark")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_CLIPBOARD_AUTODETECT = booleanPreferencesKey("clipboard_autodetect")
        val KEY_FAIR_USE_ACCEPTED = booleanPreferencesKey("fair_use_accepted")
        val KEY_INSTANT_SHARE_SAVE = booleanPreferencesKey("instant_share_save")
        val KEY_WIFI_ONLY = booleanPreferencesKey("wifi_only_downloads")
        val KEY_VAULT_LOCK = booleanPreferencesKey("vault_lock_enabled")
        val KEY_QUALITY_PREF = stringPreferencesKey("quality_preference")
        val KEY_FILE_NAMING = stringPreferencesKey("file_naming_pattern")
        val KEY_CUSTOM_ALBUM = stringPreferencesKey("custom_album_name")
        val KEY_YTDLP_CHANNEL = stringPreferencesKey("ytdlp_channel")
        val KEY_INCOGNITO_MODE = booleanPreferencesKey("incognito_mode")
        val KEY_SPONSORBLOCK = booleanPreferencesKey("sponsorblock_enabled")
        val KEY_SUBTITLE_LANG = stringPreferencesKey("subtitle_lang")
        val KEY_INCLUDE_AUTO_SUBS = booleanPreferencesKey("include_auto_subs")
        val KEY_CONCURRENT_DOWNLOADS = intPreferencesKey("concurrent_downloads")
        val KEY_USE_ARIA2C = booleanPreferencesKey("use_aria2c")
        val KEY_COOKIES_ENABLED = booleanPreferencesKey("cookies_enabled")
        val KEY_CUSTOM_OUTPUT_URI = stringPreferencesKey("custom_output_tree_uri")
        val KEY_SPEED_LIMIT_KBPS = intPreferencesKey("speed_limit_kbps")
        val KEY_CUSTOM_YTDLP_ARGS = stringPreferencesKey("custom_ytdlp_args")
        val KEY_VIDEO_CONTAINER = stringPreferencesKey("video_container_pref")
        val KEY_SPONSORBLOCK_CATEGORIES = stringPreferencesKey("sponsorblock_categories")
        val KEY_FILENAME_TEMPLATE = stringPreferencesKey("filename_template")
        val KEY_SORT_BY_PLATFORM = booleanPreferencesKey("sort_by_platform_subfolder")
        val KEY_CHARGING_ONLY = booleanPreferencesKey("charging_only_downloads")
        val KEY_DOWNLOAD_PRESETS = stringPreferencesKey("download_presets_json")
        val KEY_LAST_YTDLP_AUTO_UPDATE_MS = longPreferencesKey("last_ytdlp_auto_update_ms")

        private val ILLEGAL_FS_CHARS = Regex("""[\\/:*?"<>|\r\n]""")
    }

    override val themeMode: Flow<String> = dataStore.data.map { it[KEY_THEME_MODE] ?: "SYSTEM" }
    override val amoledDark: Flow<Boolean> = dataStore.data.map { it[KEY_AMOLED_DARK] ?: false }
    override val dynamicColor: Flow<Boolean> = dataStore.data.map { it[KEY_DYNAMIC_COLOR] ?: false }
    override val clipboardAutoDetect: Flow<Boolean> = dataStore.data.map { it[KEY_CLIPBOARD_AUTODETECT] ?: false }
    override val fairUseAccepted: Flow<Boolean> = dataStore.data.map { it[KEY_FAIR_USE_ACCEPTED] ?: false }
    override val instantShareSave: Flow<Boolean> = dataStore.data.map { it[KEY_INSTANT_SHARE_SAVE] ?: false }
    override val wifiOnlyDownloads: Flow<Boolean> = dataStore.data.map { it[KEY_WIFI_ONLY] ?: false }
    override val vaultLockEnabled: Flow<Boolean> = dataStore.data.map { it[KEY_VAULT_LOCK] ?: false }
    override val qualityPreference: Flow<String> = dataStore.data.map { it[KEY_QUALITY_PREF] ?: "BEST" }
    override val fileNamingPattern: Flow<String> = dataStore.data.map { it[KEY_FILE_NAMING] ?: "DEFAULT" }
    override val customAlbumName: Flow<String> = dataStore.data.map { it[KEY_CUSTOM_ALBUM] ?: "Stow" }
    override val ytDlpChannel: Flow<String> = dataStore.data.map { it[KEY_YTDLP_CHANNEL] ?: "NIGHTLY" }
    override val incognitoMode: Flow<Boolean> = dataStore.data.map { it[KEY_INCOGNITO_MODE] ?: false }
    override val sponsorBlockEnabled: Flow<Boolean> = dataStore.data.map { it[KEY_SPONSORBLOCK] ?: false }
    override val subtitleLang: Flow<String> = dataStore.data.map { it[KEY_SUBTITLE_LANG] ?: "en" }
    override val includeAutoSubtitles: Flow<Boolean> = dataStore.data.map { it[KEY_INCLUDE_AUTO_SUBS] ?: true }
    override val concurrentDownloads: Flow<Int> = dataStore.data.map { (it[KEY_CONCURRENT_DOWNLOADS] ?: 2).coerceIn(1, 4) }
    override val useAria2c: Flow<Boolean> = dataStore.data.map { it[KEY_USE_ARIA2C] ?: false }
    override val cookiesEnabled: Flow<Boolean> = dataStore.data.map { it[KEY_COOKIES_ENABLED] ?: false }
    override val customOutputTreeUri: Flow<String> = dataStore.data.map { it[KEY_CUSTOM_OUTPUT_URI] ?: "" }
    override val speedLimitKbps: Flow<Int> = dataStore.data.map { (it[KEY_SPEED_LIMIT_KBPS] ?: 0).coerceAtLeast(0) }
    override val customYtDlpArgs: Flow<String> = dataStore.data.map { it[KEY_CUSTOM_YTDLP_ARGS] ?: "" }
    override val videoContainerPreference: Flow<String> = dataStore.data.map { it[KEY_VIDEO_CONTAINER] ?: "MP4" }
    override val sponsorBlockCategories: Flow<String> = dataStore.data.map {
        (it[KEY_SPONSORBLOCK_CATEGORIES] ?: "sponsor").ifBlank { "sponsor" }
    }
    override val filenameTemplate: Flow<String> = dataStore.data.map {
        (it[KEY_FILENAME_TEMPLATE] ?: "{title}").ifBlank { "{title}" }
    }
    override val sortByPlatformSubfolder: Flow<Boolean> = dataStore.data.map { it[KEY_SORT_BY_PLATFORM] ?: false }
    override val chargingOnlyDownloads: Flow<Boolean> = dataStore.data.map { it[KEY_CHARGING_ONLY] ?: false }
    override val downloadPresetsJson: Flow<String> = dataStore.data.map { it[KEY_DOWNLOAD_PRESETS] ?: "" }
    override val lastYtDlpAutoUpdateMs: Flow<Long> = dataStore.data.map { it[KEY_LAST_YTDLP_AUTO_UPDATE_MS] ?: 0L }

    override suspend fun getDownloadPrefsSnapshot(): DownloadPrefsSnapshot {
        val prefs = dataStore.data.first()
        return DownloadPrefsSnapshot(
            wifiOnly = prefs[KEY_WIFI_ONLY] ?: false,
            albumName = (prefs[KEY_CUSTOM_ALBUM] ?: "Stow").ifBlank { "Stow" },
            namingPattern = prefs[KEY_FILE_NAMING] ?: "DEFAULT",
            sponsorBlock = prefs[KEY_SPONSORBLOCK] ?: false,
            subtitleLang = (prefs[KEY_SUBTITLE_LANG] ?: "en").ifBlank { "en" },
            includeAutoSubs = prefs[KEY_INCLUDE_AUTO_SUBS] ?: true,
            useAria2c = prefs[KEY_USE_ARIA2C] ?: false,
            incognitoMode = prefs[KEY_INCOGNITO_MODE] ?: false,
            customOutputTreeUri = prefs[KEY_CUSTOM_OUTPUT_URI] ?: "",
            speedLimitKbps = (prefs[KEY_SPEED_LIMIT_KBPS] ?: 0).coerceAtLeast(0),
            customYtDlpArgs = prefs[KEY_CUSTOM_YTDLP_ARGS] ?: "",
            cookiesEnabled = prefs[KEY_COOKIES_ENABLED] ?: false,
            qualityPreference = prefs[KEY_QUALITY_PREF] ?: "BEST",
            ytDlpChannel = prefs[KEY_YTDLP_CHANNEL] ?: "NIGHTLY",
            videoContainer = prefs[KEY_VIDEO_CONTAINER] ?: "MP4",
            sponsorBlockCategories = (prefs[KEY_SPONSORBLOCK_CATEGORIES] ?: "sponsor").ifBlank { "sponsor" },
            filenameTemplate = (prefs[KEY_FILENAME_TEMPLATE] ?: "{title}").ifBlank { "{title}" },
            sortByPlatformSubfolder = prefs[KEY_SORT_BY_PLATFORM] ?: false,
            chargingOnly = prefs[KEY_CHARGING_ONLY] ?: false
        )
    }

    override suspend fun setThemeMode(mode: String) {
        dataStore.edit { it[KEY_THEME_MODE] = mode }
    }

    override suspend fun setAmoledDark(enabled: Boolean) {
        dataStore.edit { it[KEY_AMOLED_DARK] = enabled }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    override suspend fun setClipboardAutoDetect(enabled: Boolean) {
        dataStore.edit { it[KEY_CLIPBOARD_AUTODETECT] = enabled }
    }

    override suspend fun setFairUseAccepted(accepted: Boolean) {
        dataStore.edit { it[KEY_FAIR_USE_ACCEPTED] = accepted }
    }

    override suspend fun setInstantShareSave(enabled: Boolean) {
        dataStore.edit { it[KEY_INSTANT_SHARE_SAVE] = enabled }
    }

    override suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        dataStore.edit { it[KEY_WIFI_ONLY] = enabled }
    }

    override suspend fun setVaultLockEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_VAULT_LOCK] = enabled }
    }

    override suspend fun setQualityPreference(quality: String) {
        dataStore.edit { it[KEY_QUALITY_PREF] = quality }
    }

    override suspend fun setFileNamingPattern(pattern: String) {
        dataStore.edit { it[KEY_FILE_NAMING] = pattern }
    }

    override suspend fun setCustomAlbumName(albumName: String) {
        val sanitized = albumName.trim()
            .replace(ILLEGAL_FS_CHARS, "")
            .replace("..", "")
            .trim('.', ' ')
            .take(48)
            .ifBlank { "Stow" }
        dataStore.edit { it[KEY_CUSTOM_ALBUM] = sanitized }
    }

    override suspend fun setYtDlpChannel(channel: String) {
        dataStore.edit { it[KEY_YTDLP_CHANNEL] = channel }
    }

    override suspend fun setIncognitoMode(enabled: Boolean) {
        dataStore.edit { it[KEY_INCOGNITO_MODE] = enabled }
    }

    override suspend fun setSponsorBlockEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_SPONSORBLOCK] = enabled }
    }

    override suspend fun setSubtitleLang(lang: String) {
        dataStore.edit { it[KEY_SUBTITLE_LANG] = lang.trim().ifBlank { "en" } }
    }

    override suspend fun setIncludeAutoSubtitles(enabled: Boolean) {
        dataStore.edit { it[KEY_INCLUDE_AUTO_SUBS] = enabled }
    }

    override suspend fun setConcurrentDownloads(count: Int) {
        dataStore.edit { it[KEY_CONCURRENT_DOWNLOADS] = count.coerceIn(1, 4) }
    }

    override suspend fun setUseAria2c(enabled: Boolean) {
        dataStore.edit { it[KEY_USE_ARIA2C] = enabled }
    }

    override suspend fun setCookiesEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_COOKIES_ENABLED] = enabled }
    }

    override suspend fun setCustomOutputTreeUri(uri: String) {
        dataStore.edit { it[KEY_CUSTOM_OUTPUT_URI] = uri.trim() }
    }

    override suspend fun setSpeedLimitKbps(kbps: Int) {
        dataStore.edit { it[KEY_SPEED_LIMIT_KBPS] = kbps.coerceAtLeast(0) }
    }

    override suspend fun setCustomYtDlpArgs(args: String) {
        dataStore.edit { it[KEY_CUSTOM_YTDLP_ARGS] = args.trim().take(500) }
    }

    override suspend fun setVideoContainerPreference(container: String) {
        val normalized = if (container.equals("MKV", ignoreCase = true)) "MKV" else "MP4"
        dataStore.edit { it[KEY_VIDEO_CONTAINER] = normalized }
    }

    override suspend fun setSponsorBlockCategories(categories: String) {
        val cleaned = categories.split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(",")
            .ifBlank { "sponsor" }
        dataStore.edit { it[KEY_SPONSORBLOCK_CATEGORIES] = cleaned }
    }

    override suspend fun setFilenameTemplate(template: String) {
        val cleaned = template.trim().take(80).ifBlank { "{title}" }
        dataStore.edit { it[KEY_FILENAME_TEMPLATE] = cleaned }
    }

    override suspend fun setSortByPlatformSubfolder(enabled: Boolean) {
        dataStore.edit { it[KEY_SORT_BY_PLATFORM] = enabled }
    }

    override suspend fun setChargingOnlyDownloads(enabled: Boolean) {
        dataStore.edit { it[KEY_CHARGING_ONLY] = enabled }
    }

    override suspend fun setDownloadPresetsJson(json: String) {
        dataStore.edit { it[KEY_DOWNLOAD_PRESETS] = json.take(16_000) }
    }

    override suspend fun setLastYtDlpAutoUpdateMs(epochMs: Long) {
        dataStore.edit { it[KEY_LAST_YTDLP_AUTO_UPDATE_MS] = epochMs }
    }
}
