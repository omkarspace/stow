package com.cleansaver.app.domain.repository

import kotlinx.coroutines.flow.Flow

data class DownloadPrefsSnapshot(
    val wifiOnly: Boolean,
    val albumName: String,
    val namingPattern: String,
    val sponsorBlock: Boolean,
    val subtitleLang: String,
    val includeAutoSubs: Boolean,
    val useAria2c: Boolean,
    val incognitoMode: Boolean,
    val customOutputTreeUri: String,
    val speedLimitKbps: Int,
    val customYtDlpArgs: String,
    val cookiesEnabled: Boolean,
    val qualityPreference: String,
    val ytDlpChannel: String,
    val videoContainer: String = "MP4", // "MP4" (H.264/compat) | "MKV" (VP9/AV1 4K HDR native)
    val sponsorBlockCategories: String = "sponsor",
    val filenameTemplate: String = "{title}",
    val sortByPlatformSubfolder: Boolean = false,
    val chargingOnly: Boolean = false
)

interface UserPrefsRepository {
    suspend fun getDownloadPrefsSnapshot(): DownloadPrefsSnapshot
    val themeMode: Flow<String>
    val amoledDark: Flow<Boolean>
    val dynamicColor: Flow<Boolean>
    val clipboardAutoDetect: Flow<Boolean>
    val fairUseAccepted: Flow<Boolean>
    val instantShareSave: Flow<Boolean>
    val wifiOnlyDownloads: Flow<Boolean>
    val vaultLockEnabled: Flow<Boolean>
    val qualityPreference: Flow<String> // "BEST" | "DATA_SAVER"
    val fileNamingPattern: Flow<String> // "DEFAULT" | "CREATOR_DATE"
    val customAlbumName: Flow<String>
    val ytDlpChannel: Flow<String> // "STABLE" | "NIGHTLY" | "MASTER"
    val incognitoMode: Flow<Boolean>
    val sponsorBlockEnabled: Flow<Boolean>
    val subtitleLang: Flow<String> // "en", "hi", "es", "fr", "de", "ja", "all"
    val includeAutoSubtitles: Flow<Boolean>
    val concurrentDownloads: Flow<Int> // 1..4
    val useAria2c: Flow<Boolean>
    val cookiesEnabled: Flow<Boolean>
    val customOutputTreeUri: Flow<String>
    val speedLimitKbps: Flow<Int> // 0 = unlimited
    val customYtDlpArgs: Flow<String>
    val videoContainerPreference: Flow<String> // "MP4" | "MKV"
    val sponsorBlockCategories: Flow<String> // comma-separated: sponsor,intro,outro,selfpromo,interaction,music_offtopic
    val filenameTemplate: Flow<String> // e.g. "{title}", "{creator}_{title}", "{date}_{title}", "{platform}_{creator}_{title}"
    val sortByPlatformSubfolder: Flow<Boolean>
    val chargingOnlyDownloads: Flow<Boolean>
    val downloadPresetsJson: Flow<String>
    val lastYtDlpAutoUpdateMs: Flow<Long>

    suspend fun setThemeMode(mode: String)
    suspend fun setAmoledDark(enabled: Boolean)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setClipboardAutoDetect(enabled: Boolean)
    suspend fun setFairUseAccepted(accepted: Boolean)
    suspend fun setInstantShareSave(enabled: Boolean)
    suspend fun setWifiOnlyDownloads(enabled: Boolean)
    suspend fun setVaultLockEnabled(enabled: Boolean)
    suspend fun setQualityPreference(quality: String)
    suspend fun setFileNamingPattern(pattern: String)
    suspend fun setCustomAlbumName(albumName: String)
    suspend fun setYtDlpChannel(channel: String)
    suspend fun setIncognitoMode(enabled: Boolean)
    suspend fun setSponsorBlockEnabled(enabled: Boolean)
    suspend fun setSubtitleLang(lang: String)
    suspend fun setIncludeAutoSubtitles(enabled: Boolean)
    suspend fun setConcurrentDownloads(count: Int)
    suspend fun setUseAria2c(enabled: Boolean)
    suspend fun setCookiesEnabled(enabled: Boolean)
    suspend fun setCustomOutputTreeUri(uri: String)
    suspend fun setSpeedLimitKbps(kbps: Int)
    suspend fun setCustomYtDlpArgs(args: String)
    suspend fun setVideoContainerPreference(container: String)
    suspend fun setSponsorBlockCategories(categories: String)
    suspend fun setFilenameTemplate(template: String)
    suspend fun setSortByPlatformSubfolder(enabled: Boolean)
    suspend fun setChargingOnlyDownloads(enabled: Boolean)
    suspend fun setDownloadPresetsJson(json: String)
    suspend fun setLastYtDlpAutoUpdateMs(epochMs: Long)
}
