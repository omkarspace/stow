package com.cleansaver.app.data.remote.api

import com.cleansaver.app.core.config.AppConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String = ""
)

/**
 * Typed API service for GitHub Releases update checks (invoked only on explicit user action).
 */
class GitHubReleaseApi(
    private val apiClient: HttpApiClient
) {
    suspend fun fetchLatestRelease(): ApiResult<GitHubReleaseDto> {
        return apiClient.get(
            url = AppConfig.githubLatestReleaseApiUrl,
            deserializer = GitHubReleaseDto.serializer(),
            headers = mapOf("Accept" to "application/vnd.github+json")
        )
    }
}
