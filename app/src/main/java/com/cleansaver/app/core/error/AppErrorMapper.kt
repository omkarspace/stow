package com.cleansaver.app.core.error

import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.CustomThrowable
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Single source of truth for mapping raw exceptions / yt-dlp stderr into typed [AppError]
 * values and actionable, user-facing guidance strings across the entire application.
 */
object AppErrorMapper {

    fun fromThrowable(throwable: Throwable?, fallbackMessage: String = "Something went wrong"): AppError {
        if (throwable is CustomThrowable) return throwable.appError
        return when (throwable) {
            is UnknownHostException, is SocketTimeoutException -> AppError.NoInternet
            is IOException -> fromMessage(throwable.message.orEmpty(), fallbackMessage)
            else -> fromMessage(throwable?.message.orEmpty(), fallbackMessage)
        }
    }

    fun fromMessage(rawMessage: String, fallbackMessage: String = "Unable to fetch media info"): AppError {
        val msg = rawMessage.trim()
        return when {
            msg.contains("Sign in to confirm you", ignoreCase = true) ||
                msg.contains("not a bot", ignoreCase = true) ||
                msg.contains("JavaScript runtime", ignoreCase = true) ||
                msg.contains("n challenge", ignoreCase = true) ||
                msg.contains("nsig", ignoreCase = true) ||
                msg.contains("Only images are available", ignoreCase = true) ||
                msg.contains("PO Token", ignoreCase = true) ->
                AppError.YouTubeBotCheck
            msg.contains("cookies", ignoreCase = true) ||
                msg.contains("age-restricted", ignoreCase = true) ||
                msg.contains("login required", ignoreCase = true) ||
                msg.contains("Log in to", ignoreCase = true) ->
                AppError.CookiesRequired
            msg.contains("Private video", ignoreCase = true) ||
                msg.contains("private account", ignoreCase = true) ->
                AppError.PrivateAccountNotSupported
            msg.contains("404", ignoreCase = true) ||
                msg.contains("not found", ignoreCase = true) ||
                msg.contains("unavailable", ignoreCase = true) ||
                msg.contains("has been removed", ignoreCase = true) ->
                AppError.PostNotFound
            msg.contains("429", ignoreCase = true) ||
                msg.contains("rate-limit", ignoreCase = true) ||
                msg.contains("Too Many Requests", ignoreCase = true) ->
                AppError.NetworkRateLimited
            msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("Failed to establish", ignoreCase = true) ||
                msg.contains("Temporary failure in name resolution", ignoreCase = true) ||
                msg.contains("timed out", ignoreCase = true) ||
                msg.contains("Network is unreachable", ignoreCase = true) ->
                AppError.NoInternet
            msg.contains("No space left", ignoreCase = true) ->
                AppError.InsufficientStorage
            else -> AppError.Unknown(msg.ifBlank { fallbackMessage })
        }
    }

    fun toUserMessage(error: AppError): String = when (error) {
        is AppError.InvalidUrl ->
            "Enter a valid http:// or https:// media link from any supported site."
        is AppError.StoriesNotSupported ->
            "Stories require login cookies. Import cookies.txt in Settings to access them."
        is AppError.PrivateAccountNotSupported ->
            "This media is private. If you have access, import cookies.txt in Settings."
        is AppError.PostNotFound ->
            "Media not found or has been removed."
        is AppError.NetworkRateLimited ->
            "Rate-limited by the platform. Wait a moment, switch networks, or import cookies.txt in Settings."
        is AppError.ParserOutdated ->
            "Could not parse this link. Try updating yt-dlp (Nightly channel) in Settings."
        is AppError.NoInternet ->
            "No internet connection. Check your network and try again."
        is AppError.WifiOnlyBlocked ->
            "Wi-Fi Only mode is enabled. Connect to Wi-Fi or turn it off in Settings."
        is AppError.ChargingOnlyBlocked ->
            "Charging-Only mode is enabled. Plug in your charger or turn it off in Settings."
        is AppError.YouTubeBotCheck ->
            "YouTube requested verification. Fix: switch yt-dlp to Nightly in Settings & update, or import burner-account cookies.txt."
        is AppError.CookiesRequired ->
            "This link requires sign-in (age-restricted or login-gated). Import cookies.txt in Settings using a burner account."
        is AppError.InsufficientStorage ->
            "Not enough free storage (need at least 50 MB). Free up space and retry."
        is AppError.EngineNotReady ->
            "yt-dlp engine is still preparing. Please try again in a few seconds."
        is AppError.StorageError ->
            "Storage error: ${error.reason}"
        is AppError.Unknown ->
            error.message
    }

    fun toQueueShortMessage(error: AppError?, rawFallback: String?): String = when (error) {
        is AppError.YouTubeBotCheck -> "YouTube bot check — update yt-dlp to Nightly or add cookies in Settings"
        is AppError.CookiesRequired -> "Sign-in / cookies required — import cookies.txt in Settings"
        is AppError.InsufficientStorage -> "Low storage — free up at least 50 MB and retry"
        is AppError.NoInternet -> "No internet connection"
        is AppError.WifiOnlyBlocked -> "Waiting for Wi-Fi (Wi-Fi Only mode is ON)"
        is AppError.ChargingOnlyBlocked -> "Waiting for charger (Charging-Only mode is ON)"
        is AppError.NetworkRateLimited -> "Rate-limited — wait a moment or add cookies"
        is AppError.PostNotFound -> "Media unavailable or removed"
        null -> rawFallback?.takeIf { it.isNotBlank() } ?: "Download failed"
        else -> toUserMessage(error)
    }
}
