package com.cleansaver.app.data.remote.api

import com.cleansaver.app.core.config.AppConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Reusable, scalable HTTP API client built on OkHttp + Kotlinx Serialization.
 * Centralizes User-Agent headers, ETag conditional caching, per-call timeouts,
 * and typed [ApiResult] error wrapping.
 */
class HttpApiClient(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun <T> get(
        url: String,
        deserializer: KSerializer<T>,
        headers: Map<String, String> = emptyMap(),
        etag: String? = null,
        timeoutSec: Long? = null
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        val rawResult = getRaw(url, headers, etag, timeoutSec)
        when (rawResult) {
            is ApiResult.Success -> {
                try {
                    val decoded = json.decodeFromString(deserializer, rawResult.data)
                    ApiResult.Success(decoded, rawResult.etag)
                } catch (t: Throwable) {
                    ApiResult.ParseError(t)
                }
            }
            is ApiResult.NotModified -> ApiResult.NotModified
            is ApiResult.HttpError -> rawResult
            is ApiResult.NetworkError -> rawResult
            is ApiResult.ParseError -> rawResult
        }
    }

    suspend fun getRaw(
        url: String,
        headers: Map<String, String> = emptyMap(),
        etag: String? = null,
        timeoutSec: Long? = null
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        val client = if (timeoutSec != null) {
            okHttpClient.newBuilder()
                .connectTimeout(timeoutSec, TimeUnit.SECONDS)
                .readTimeout(timeoutSec, TimeUnit.SECONDS)
                .build()
        } else {
            okHttpClient
        }

        val requestBuilder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", AppConfig.APP_USER_AGENT)

        headers.forEach { (k, v) -> requestBuilder.header(k, v) }
        if (!etag.isNullOrBlank()) {
            requestBuilder.header("If-None-Match", etag)
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (response.code == 304) {
                    return@withContext ApiResult.NotModified
                }
                if (!response.isSuccessful) {
                    return@withContext ApiResult.HttpError(response.code, response.message)
                }
                val body = response.body?.string()
                    ?: return@withContext ApiResult.ParseError(IllegalStateException("Empty HTTP body"))
                ApiResult.Success(data = body, etag = response.header("ETag"))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (io: IOException) {
            ApiResult.NetworkError(io)
        } catch (t: Throwable) {
            ApiResult.ParseError(t)
        }
    }
}
