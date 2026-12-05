package com.cleansaver.app.util

import com.cleansaver.app.core.config.AppConfig
import com.cleansaver.app.data.remote.api.ApiResult
import com.cleansaver.app.data.remote.api.GitHubReleaseApi

data class ReleaseUpdateInfo(
    val latestVersion: String,
    val releaseUrl: String,
    val isUpdateAvailable: Boolean
)

/**
 * Checks GitHub Releases for newer Stow versions via [GitHubReleaseApi].
 * Invoked only on explicit user action in Settings (never on startup).
 */
class AppUpdateChecker(
    private val gitHubReleaseApi: GitHubReleaseApi
) {
    companion object {
        fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
            val latestCore = latestTag.trimStart('v', 'V').substringBefore('-').substringBefore('+')
            val currentCore = currentVersion.trimStart('v', 'V').substringBefore('-').substringBefore('+')
            val latest = latestCore.split(".").map { it.toIntOrNull() ?: 0 }
            val current = currentCore.split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(latest.size, current.size)
            for (i in 0 until maxLen) {
                val l = latest.getOrElse(i) { 0 }
                val c = current.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
            // Stable release (no pre-release suffix) is newer than a pre-release of the same version
            val latestIsPre = latestTag.contains('-')
            val currentIsPre = currentVersion.contains('-')
            return !latestIsPre && currentIsPre
        }
    }

    suspend fun checkForUpdate(currentVersion: String): Result<ReleaseUpdateInfo> {
        return when (val res = gitHubReleaseApi.fetchLatestRelease()) {
            is ApiResult.Success -> {
                val tag = res.data.tagName.ifBlank { currentVersion }
                val url = res.data.htmlUrl.ifBlank { AppConfig.githubReleasesPageUrl }
                Result.success(
                    ReleaseUpdateInfo(
                        latestVersion = tag.trimStart('v', 'V'),
                        releaseUrl = url,
                        isUpdateAvailable = isNewerVersion(tag, currentVersion)
                    )
                )
            }
            is ApiResult.HttpError -> {
                if (res.code == 404) {
                    Result.success(ReleaseUpdateInfo(currentVersion, AppConfig.githubReleasesPageUrl, false))
                } else {
                    Result.failure(IllegalStateException("HTTP ${res.code}"))
                }
            }
            is ApiResult.NetworkError -> Result.failure(res.cause)
            is ApiResult.ParseError -> Result.failure(res.cause)
            is ApiResult.NotModified -> Result.success(
                ReleaseUpdateInfo(currentVersion, AppConfig.githubReleasesPageUrl, false)
            )
        }
    }
}
