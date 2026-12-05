package com.cleansaver.app.data.remote.api

import java.io.IOException

/**
 * Typed network response wrapper for all HTTP API clients in Stow.
 * Enables uniform handling of 2xx responses, 304 Not Modified (ETag), HTTP errors,
 * connectivity failures, and JSON parsing errors without raw exception leakage.
 */
sealed interface ApiResult<out T> {
    data class Success<T>(val data: T, val etag: String? = null) : ApiResult<T>
    data object NotModified : ApiResult<Nothing>
    data class HttpError(val code: Int, val message: String) : ApiResult<Nothing>
    data class NetworkError(val cause: IOException) : ApiResult<Nothing>
    data class ParseError(val cause: Throwable) : ApiResult<Nothing>

    fun getOrNull(): T? = (this as? Success)?.data
}
