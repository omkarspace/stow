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
    val ytDlpChannel: String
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
}
