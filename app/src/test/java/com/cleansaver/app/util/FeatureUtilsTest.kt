package com.cleansaver.app.util

import com.cleansaver.app.data.engine.YtDlpEngine
import com.cleansaver.app.data.local.MediaStoreWriter
import com.cleansaver.app.domain.model.MediaCandidate
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.domain.model.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureUtilsTest {

    @Test
    fun `semver comparison detects newer github release tags`() {
        assertTrue(AppUpdateChecker.isNewerVersion("v1.1.0", "1.0.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("2.0.0", "1.9.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.0.1", "1.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v0.9.9", "1.0.0"))
    }

    @Test
    fun `candidate extracts unique hashtags from caption`() {
        val candidate = MediaCandidate(
            shortcode = "ABC123",
            slideIndex = 0,
            mediaType = MediaType.VIDEO,
            downloadUrl = "https://cdn.example.com/v.mp4",
            caption = "Minimal desk setup #minimal #design #minimal #android_dev"
        )
        assertEquals(listOf("#minimal", "#design", "#android_dev"), candidate.extractHashtags())
    }

    @Test
    fun `file naming supports default, creator_date, and audio m4a`() {
        val video = MediaCandidate(
            shortcode = "XYZ789",
            slideIndex = 0,
            mediaType = MediaType.VIDEO,
            downloadUrl = "https://cdn.example.com/v.mp4",
            creatorHandle = "natgeo",
            platform = Platform.INSTAGRAM
        )
        assertEquals("Stow_XYZ789_0.mp4", MediaStoreWriter.buildFileName(video, "DEFAULT"))
        val creatorName = MediaStoreWriter.buildFileName(video, "CREATOR_DATE")
        assertTrue(creatorName.startsWith("natgeo_"))
        assertTrue(creatorName.endsWith("_XYZ789_0.mp4"))

        val audio = video.copy(mediaType = MediaType.AUDIO)
        assertEquals("Stow_XYZ789_0.m4a", MediaStoreWriter.buildFileName(audio, "DEFAULT"))
    }

    @Test
    fun `library backup json round-trips entries cleanly`() {
        val raw = """
            [
              {
                "shortcode": "dQw4w9WgXcQ",
                "platform": "YOUTUBE",
                "mediaType": "VIDEO",
                "fileName": "Stow_Demo.mp4",
                "creatorHandle": "Creator",
                "caption": "Hello",
                "sourceUrl": "https://youtu.be/dQw4w9WgXcQ",
                "isFavorite": true,
                "tag": "music",
                "createdAtMs": 1700000000000,
                "title": "Demo Title"
              }
            ]
        """.trimIndent()
        val parsed = LibraryBackupManager.parseBackupJson(raw)
        assertTrue(parsed.isSuccess)
        val entries = parsed.getOrThrow()
        assertEquals(1, entries.size)
        assertEquals("dQw4w9WgXcQ", entries.first().shortcode)
        assertTrue(entries.first().isFavorite)
        assertEquals("music", entries.first().tag)
    }

    @Test
    fun `playlist url detection handles explicit playlists and ignores watch mixes`() {
        assertTrue(YtDlpEngine.isPlaylistUrl("https://www.youtube.com/playlist?list=PL12345"))
        assertFalse(YtDlpEngine.isPlaylistUrl("https://www.youtube.com/watch?v=abc&list=RD12345"))
        assertTrue(YtDlpEngine.isPlaylistUrl("https://soundcloud.com/artist/sets/album"))
        assertFalse(YtDlpEngine.isPlaylistUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun `trim section builder formats start and end timestamps`() {
        assertEquals(null, YtDlpEngine.buildTrimSection("", ""))
        assertEquals("*0:10-1:30", YtDlpEngine.buildTrimSection("0:10", "1:30"))
        assertEquals("*0:00-0:45", YtDlpEngine.buildTrimSection("", "0:45"))
        assertEquals("*1:00-inf", YtDlpEngine.buildTrimSection("1:00", ""))
    }

    @Test
    fun `custom yt-dlp extra args parser handles flags and quoted values`() {
        val parsed = YtDlpEngine.parseExtraArgs("--geo-bypass --proxy \"socks5://127.0.0.1:9050\" -N 8")
        assertEquals(
            listOf(
                "--geo-bypass" to null,
                "--proxy" to "socks5://127.0.0.1:9050",
                "-N" to "8"
            ),
            parsed
        )
    }
}

