package com.cleansaver.app.core

import com.cleansaver.app.core.error.AppErrorMapper
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.data.remote.api.ApiResult
import com.cleansaver.app.data.remote.api.GitHubReleaseDto
import com.cleansaver.app.data.remote.api.HttpApiClient
import com.cleansaver.app.domain.model.AppError
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CoreArchitectureTest {

    private lateinit var server: MockWebServer
    private lateinit var apiClient: HttpApiClient

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        apiClient = HttpApiClient(
            okHttpClient = OkHttpClient(),
            json = Json { ignoreUnknownKeys = true; isLenient = true }
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `FormatUtils formats bytes, durations, ETAs and detects platforms`() {
        assertEquals("512 B", FormatUtils.formatBytes(512L))
        assertEquals("2.0 MB", FormatUtils.formatBytes(2L * 1024L * 1024L))
        assertEquals("1:05", FormatUtils.formatDurationSec(65))
        assertEquals("1:01:05", FormatUtils.formatDurationSec(3665))
        assertEquals("45s", FormatUtils.formatEta(45))
        assertEquals("2:05", FormatUtils.formatEta(125))
        assertEquals("YOUTUBE", FormatUtils.detectPlatformLabel("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("BATCH · 2 LINKS", FormatUtils.detectPlatformLabel("https://youtu.be/a https://youtu.be/b"))
        assertTrue(FormatUtils.isKnownMediaDomain("https://www.instagram.com/reel/abc/"))
        assertFalse(FormatUtils.isKnownMediaDomain("https://docs.google.com/document/d/123"))
    }

    @Test
    fun `AppErrorMapper maps yt-dlp messages into typed AppErrors`() {
        assertEquals(AppError.YouTubeBotCheck, AppErrorMapper.fromMessage("Sign in to confirm you're not a bot"))
        assertEquals(AppError.CookiesRequired, AppErrorMapper.fromMessage("This video is age-restricted"))
        assertEquals(AppError.InsufficientStorage, AppErrorMapper.fromMessage("OSError: No space left on device"))
        assertEquals(AppError.NetworkRateLimited, AppErrorMapper.fromMessage("HTTP Error 429: Too Many Requests"))
        assertTrue(AppErrorMapper.toUserMessage(AppError.YouTubeBotCheck).contains("Nightly"))
    }

    @Test
    fun `HttpApiClient decodes JSON, handles 304 NotModified and 404 HttpError`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("ETag", "\"v1\"")
                .setBody("""{"tag_name":"v3.2.0","html_url":"https://github.com/omkarspace/stow/releases/tag/v3.2.0"}""")
        )
        val ok = apiClient.get(server.url("/latest").toString(), GitHubReleaseDto.serializer())
        assertTrue(ok is ApiResult.Success)
        val success = ok as ApiResult.Success
        assertEquals("v3.2.0", success.data.tagName)
        assertEquals("\"v1\"", success.etag)

        server.enqueue(MockResponse().setResponseCode(304))
        val notMod = apiClient.get(server.url("/latest").toString(), GitHubReleaseDto.serializer(), etag = "\"v1\"")
        assertTrue(notMod is ApiResult.NotModified)

        server.enqueue(MockResponse().setResponseCode(404))
        val notFound = apiClient.get(server.url("/latest").toString(), GitHubReleaseDto.serializer())
        assertTrue(notFound is ApiResult.HttpError && notFound.code == 404)
    }
}
