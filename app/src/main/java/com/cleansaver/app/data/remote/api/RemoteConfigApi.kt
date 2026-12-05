package com.cleansaver.app.data.remote.api

import com.cleansaver.app.core.config.AppConfig

/**
 * Multi-endpoint fallback API client for parser rule configuration with ETag (304) caching.
 */
class RemoteConfigApi(
    private val apiClient: HttpApiClient
) {
    suspend fun fetchConfigRaw(
        cachedEtag: String?,
        endpoints: List<String> = AppConfig.remoteConfigUrls
    ): ApiResult<String> {
        var lastError: ApiResult<String> = ApiResult.HttpError(503, "No config endpoints available")
        for (url in endpoints) {
            val result = apiClient.getRaw(
                url = url,
                etag = cachedEtag,
                timeoutSec = AppConfig.CONFIG_FETCH_TIMEOUT_SEC
            )
            when (result) {
                is ApiResult.Success, is ApiResult.NotModified -> return result
                else -> lastError = result
            }
        }
        return lastError
    }
}
