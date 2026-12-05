package com.cleansaver.app.data.extractor

import com.cleansaver.app.data.engine.YtDlpEngine
import com.cleansaver.app.data.remote.dto.StrategyDto
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.CustomThrowable
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.domain.model.Platform
import com.cleansaver.app.domain.model.UrlKind
import com.cleansaver.app.domain.usecase.ValidateUrlUseCase
import com.cleansaver.app.util.NetscapeCookieFormatter
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramCarouselAndHighlightsTest {

    private val validator = ValidateUrlUseCase()
    private val embedExtractor = EmbedHttpExtractor(OkHttpClient())
    private val defaultStrategy = StrategyDto(
        id = "HTTP_EMBED",
        type = "HTTP_EMBED",
        enabled = true,
        endpointTemplate = "https://www.instagram.com/p/{shortcode}/embed/captioned/",
        timeoutMs = 8000L
    )

    @Test
    fun `instagram highlight standard url and base64 share url are parsed and canonicalized`() {
        val standard = validator("https://www.instagram.com/stories/highlights/17912345678901234/").getOrThrow()
        assertEquals(Platform.INSTAGRAM, standard.platform)
        assertEquals(UrlKind.HIGHLIGHT, standard.kind)
        assertEquals("17912345678901234", standard.shortcode)
        assertEquals("https://www.instagram.com/stories/highlights/17912345678901234/", standard.canonicalUrl)
        assertTrue(YtDlpEngine.isPlaylistUrl(standard.canonicalUrl))

        // Base64 of "highlight:17912345678901234" = "aGlnaGxpZ2h0OjE3OTEyMzQ1Njc4OTAxMjM0"
        val shareLink = validator("https://www.instagram.com/s/aGlnaGxpZ2h0OjE3OTEyMzQ1Njc4OTAxMjM0?story_media_id=333111").getOrThrow()
        assertEquals(Platform.INSTAGRAM, shareLink.platform)
        assertEquals(UrlKind.HIGHLIGHT, shareLink.kind)
        assertEquals("17912345678901234", shareLink.shortcode)
        assertEquals("https://www.instagram.com/stories/highlights/17912345678901234/", shareLink.canonicalUrl)

        // Regular user story still produces StoriesNotSupported
        val regularStory = validator("https://www.instagram.com/stories/some_user/3456789012/")
        assertTrue(regularStory.isFailure)
        assertEquals(AppError.StoriesNotSupported, (regularStory.exceptionOrNull() as? CustomThrowable)?.appError)
    }

    @Test
    fun `instagram highlights json parses mixed photo and video slides in order`() {
        val reelsApiJson = """
            {
              "reels": {
                "highlight:17912345678901234": {
                  "title": "Japan Trip",
                  "user": {"username": "travel.gram"},
                  "items": [
                    {
                      "image_versions2": {
                        "candidates": [
                          {"width": 640, "height": 1136, "url": "https://scontent.cdninstagram.com/h1_sd.jpg"},
                          {"width": 1080, "height": 1920, "url": "https://scontent.cdninstagram.com/h1_hd.jpg"}
                        ]
                      }
                    },
                    {
                      "video_versions": [
                        {"width": 720, "height": 1280, "url": "https://scontent.cdninstagram.com/h2_720.mp4"},
                        {"width": 1080, "height": 1920, "url": "https://scontent.cdninstagram.com/h2_1080.mp4"}
                      ],
                      "image_versions2": {
                        "candidates": [
                          {"width": 1080, "height": 1920, "url": "https://scontent.cdninstagram.com/h2_thumb.jpg"}
                        ]
                      }
                    },
                    {
                      "image_versions2": {
                        "candidates": [
                          {"width": 1080, "height": 1920, "url": "https://scontent.cdninstagram.com/h3_hd.jpg"}
                        ]
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val slides = InstagramMediaParser.parseHighlightsJson(
            rawJson = reelsApiJson,
            highlightId = "17912345678901234",
            sourceUrl = "https://www.instagram.com/stories/highlights/17912345678901234/"
        )
        assertEquals(3, slides.size)
        assertEquals(MediaType.IMAGE, slides[0].mediaType)
        assertEquals("https://scontent.cdninstagram.com/h1_hd.jpg", slides[0].downloadUrl)
        assertEquals(MediaType.VIDEO, slides[1].mediaType)
        assertEquals("https://scontent.cdninstagram.com/h2_1080.mp4", slides[1].downloadUrl)
        assertEquals("https://scontent.cdninstagram.com/h2_thumb.jpg", slides[1].thumbnailUrl)
        assertEquals(MediaType.IMAGE, slides[2].mediaType)
        assertEquals("travel.gram", slides[0].creatorHandle)
        assertEquals("Japan Trip", slides[0].caption)
        assertEquals(listOf(0, 1, 2), slides.map { it.slideIndex })
    }

    @Test
    fun `instagram highlight without cookies returns CookiesRequired immediately`() = runTest {
        val parsed = validator("https://www.instagram.com/stories/highlights/17912345678901234/").getOrThrow()
        val result = embedExtractor.extract(parsed, defaultStrategy, "TestUA")
        assertTrue(result.isFailure)
        assertEquals(AppError.CookiesRequired, (result.exceptionOrNull() as? CustomThrowable)?.appError)
    }

    @Test
    fun `instagram v1 api carousel json extracts all mixed photo and video slides at max resolution`() {
        val v1Json = """
            {
              "items": [
                {
                  "user": {"username": "design.daily"},
                  "caption": {"text": "Minimal setups swipe ->"},
                  "carousel_media": [
                    {
                      "image_versions2": {
                        "candidates": [
                          {"width": 480, "height": 600, "url": "https://scontent.cdninstagram.com/c1_480.jpg"},
                          {"width": 1080, "height": 1350, "url": "https://scontent.cdninstagram.com/c1_1080.jpg"}
                        ]
                      }
                    },
                    {
                      "video_versions": [
                        {"width": 720, "height": 900, "url": "https://scontent.cdninstagram.com/c2_720.mp4"},
                        {"width": 1080, "height": 1350, "url": "https://scontent.cdninstagram.com/c2_1080.mp4"}
                      ],
                      "image_versions2": {
                        "candidates": [{"width": 1080, "height": 1350, "url": "https://scontent.cdninstagram.com/c2_poster.jpg"}]
                      }
                    },
                    {
                      "image_versions2": {
                        "candidates": [{"width": 1080, "height": 1350, "url": "https://scontent.cdninstagram.com/c3_1080.jpg"}]
                      }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val slides = InstagramMediaParser.parseCarouselOrPostJson(v1Json, "C12345", "https://www.instagram.com/p/C12345/")
        assertEquals(3, slides.size)
        assertEquals(MediaType.IMAGE, slides[0].mediaType)
        assertEquals("https://scontent.cdninstagram.com/c1_1080.jpg", slides[0].downloadUrl)
        assertEquals(MediaType.VIDEO, slides[1].mediaType)
        assertEquals("https://scontent.cdninstagram.com/c2_1080.mp4", slides[1].downloadUrl)
        assertEquals(MediaType.IMAGE, slides[2].mediaType)
        assertEquals("https://scontent.cdninstagram.com/c3_1080.jpg", slides[2].downloadUrl)
        assertEquals("design.daily", slides[0].creatorHandle)
    }

    @Test
    fun `instagram public embed html with escaped edge_sidecar_to_children extracts all slides and filters avatars`() {
        val embedHtml = """
            <html><head>
            <meta property="og:description" content="Carousel test">
            <meta property="og:image" content="https://scontent.cdninstagram.com/v/t51.2885-19/s150x150/avatar.jpg">
            </head><body><script>
            window.__additionalDataLoaded('extra', "{\"shortcode_media\":{\"owner\":{\"username\":\"photo_club\"},\"edge_sidecar_to_children\":{\"edges\":[{\"node\":{\"is_video\":false,\"display_url\":\"https:\\/\\/scontent.cdninstagram.com\\/v\\/slide1.jpg?a=1\\u0026b=2\"}},{\"node\":{\"is_video\":true,\"video_url\":\"https:\\/\\/scontent.cdninstagram.com\\/v\\/slide2.mp4\",\"display_url\":\"https:\\/\\/scontent.cdninstagram.com\\/v\\/slide2_thumb.jpg\"}},{\"node\":{\"is_video\":false,\"display_url\":\"https:\\/\\/scontent.cdninstagram.com\\/v\\/slide3.jpg\"}}]}}}");
            </script></body></html>
        """.trimIndent()

        val slides = embedExtractor.parseCandidatesFromHtml(
            body = embedHtml,
            shortcode = "CAR12345",
            urlKind = UrlKind.POST,
            sourceUrl = "https://www.instagram.com/p/CAR12345/",
            strategyConfig = defaultStrategy
        )
        assertEquals(3, slides.size)
        assertEquals(MediaType.IMAGE, slides[0].mediaType)
        assertEquals("https://scontent.cdninstagram.com/v/slide1.jpg?a=1&b=2", slides[0].downloadUrl)
        assertEquals(MediaType.VIDEO, slides[1].mediaType)
        assertEquals("https://scontent.cdninstagram.com/v/slide2.mp4", slides[1].downloadUrl)
        assertEquals("https://scontent.cdninstagram.com/v/slide2_thumb.jpg", slides[1].thumbnailUrl)
        assertEquals(MediaType.IMAGE, slides[2].mediaType)
        assertEquals("https://scontent.cdninstagram.com/v/slide3.jpg", slides[2].downloadUrl)
        assertFalse(slides.any { it.downloadUrl.contains("avatar.jpg") })
    }

    @Test
    fun `netscape cookie extractor isolates instagram cookies and csrftoken`() {
        val netscape = """
            # Netscape HTTP Cookie File
            .youtube.com	TRUE	/	TRUE	1900000000	SID	yt_sid_1
            .instagram.com	TRUE	/	TRUE	1900000000	sessionid	ig_sess_99
            .instagram.com	TRUE	/	TRUE	1900000000	csrftoken	csrf_abc
        """.trimIndent()

        val extracted = NetscapeCookieFormatter.extractCookieHeaderForDomain(netscape, "instagram.com")
        assertNotNull(extracted)
        val (cookieHeader, csrf) = extracted!!
        assertTrue(cookieHeader.contains("sessionid=ig_sess_99"))
        assertTrue(cookieHeader.contains("csrftoken=csrf_abc"))
        assertFalse(cookieHeader.contains("yt_sid_1"))
        assertEquals("csrf_abc", csrf)
    }
}
