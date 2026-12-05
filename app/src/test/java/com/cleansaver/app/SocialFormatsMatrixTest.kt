package com.cleansaver.app

import com.cleansaver.app.core.error.AppErrorMapper
import com.cleansaver.app.core.util.FormatUtils
import com.cleansaver.app.data.engine.YtDlpEngine
import com.cleansaver.app.data.extractor.EmbedHttpExtractor
import com.cleansaver.app.data.extractor.MultiPlatformExtractor
import com.cleansaver.app.data.remote.dto.StrategyDto
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.CustomThrowable
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.domain.model.Platform
import com.cleansaver.app.domain.model.UrlKind
import com.cleansaver.app.domain.usecase.ValidateUrlUseCase
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Comprehensive verification matrix covering every major social platform and every supported
 * content format across Stow's Tier-1 (yt-dlp + FFmpeg) and Tier-2 (Native photo/carousel) engines.
 */
class SocialFormatsMatrixTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var validator: ValidateUrlUseCase
    private lateinit var multiExtractor: MultiPlatformExtractor
    private lateinit var igEmbedExtractor: EmbedHttpExtractor

    private val defaultIgStrategy = StrategyDto(
        id = "HTTP_EMBED",
        type = "HTTP_EMBED",
        enabled = true,
        endpointTemplate = "https://www.instagram.com/p/{shortcode}/embed/captioned/",
        timeoutMs = 8000L
    )

    @Before
    fun setUp() {
        validator = ValidateUrlUseCase()
        val client = OkHttpClient()
        val json = Json { ignoreUnknownKeys = true; isLenient = true }
        multiExtractor = MultiPlatformExtractor(client, json)
        igEmbedExtractor = EmbedHttpExtractor(client)
    }

    // =========================================================================
    // 1. YOUTUBE (Standard 4K/2K/1080p/720p/480p/360p, Shorts, Music, Live VOD, Playlists, Audio, Trim)
    // =========================================================================

    @Test
    fun `youtube standard video parses 4K through 360p mp4 and all 4 audio formats`() {
        val ytJson = """
            {
              "id": "dQw4w9WgXcQ",
              "title": "4K Nature Documentary",
              "uploader": "EarthChannel",
              "extractor_key": "Youtube",
              "duration": 612,
              "thumbnail": "https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg",
              "webpage_url": "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
              "formats": [
                {"format_id": "313", "height": 2160, "vcodec": "vp9", "filesize": 524288000},
                {"format_id": "271", "height": 1440, "vcodec": "vp9", "filesize": 262144000},
                {"format_id": "137", "height": 1080, "vcodec": "avc1", "filesize": 104857600},
                {"format_id": "136", "height": 720, "vcodec": "avc1", "filesize": 52428800},
                {"format_id": "135", "height": 480, "vcodec": "avc1", "filesize": 26214400},
                {"format_id": "134", "height": 360, "vcodec": "avc1", "filesize": 13107200},
                {"format_id": "251", "height": null, "vcodec": "none", "acodec": "opus", "filesize": 8388608}
              ]
            }
        """.trimIndent()

        val info = YtDlpEngine.parseMediaInfoJson(ytJson, "https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertEquals("dQw4w9WgXcQ", info.id)
        assertEquals("Youtube", info.platform)
        assertEquals("10:12", info.formattedDuration())
        assertEquals(6, info.videoFormats.size)
        assertEquals("v_2160", info.videoFormats.first().id)
        assertEquals("4K (2160p) · MP4", info.videoFormats.first().label)
        assertEquals("v_1440", info.videoFormats[1].id)
        assertEquals("2K (1440p) · MP4", info.videoFormats[1].label)
        assertEquals("v_360", info.videoFormats.last().id)

        // All 4 audio codecs offered
        assertEquals(listOf("m4a", "opus", "mp3", "flac"), info.audioFormats.map { it.audioExt })

        // Quality preference resolution
        assertEquals("v_2160", YtDlpEngine.pickPreferredFormat(info, "BEST").id)
        assertEquals("v_720", YtDlpEngine.pickPreferredFormat(info, "DATA_SAVER").id)
    }

    @Test
    fun `youtube shorts parses via validator, yt-dlp json, and html fallback`() {
        val url = "https://www.youtube.com/shorts/AbCdEf12345"
        assertEquals("YT SHORTS", FormatUtils.detectPlatformLabel(url))
        assertTrue(FormatUtils.isKnownMediaDomain(url))

        val parsed = validator(url).getOrThrow()
        assertEquals(Platform.YOUTUBE_SHORTS, parsed.platform)
        assertEquals(UrlKind.REEL, parsed.kind)
        assertEquals("AbCdEf12345", parsed.shortcode)

        // Fallback HTML stream extraction (SD vs HD)
        val html = """
            <meta property="og:title" content="Quick Short &amp; Tip">
            "url":"https://rr1---sn.googlevideo.com/videoplayback?itag=18\u0026mime=video%2Fmp4"
            "url":"https://rr1---sn.googlevideo.com/videoplayback?itag=22\u0026mime=video%2Fmp4"
        """.trimIndent()

        val best = multiExtractor.parseYouTubeShortsHtml(html, parsed, preferDataSaver = false).getOrThrow()
        assertEquals(1, best.size)
        assertEquals(MediaType.VIDEO, best.first().mediaType)
        assertTrue(best.first().downloadUrl.contains("itag=22"))
        assertEquals("Quick Short & Tip", best.first().caption)

        val saver = multiExtractor.parseYouTubeShortsHtml(html, parsed, preferDataSaver = true).getOrThrow()
        assertTrue(saver.first().downloadUrl.contains("itag=18"))
    }

    @Test
    fun `youtube music, live vod, explicit playlist vs watch mix, and trim sections`() {
        val ytMusicUrl = "https://music.youtube.com/watch?v=9bZkp7q19f0"
        assertEquals("YT MUSIC", FormatUtils.detectPlatformLabel(ytMusicUrl))
        assertTrue(FormatUtils.isYouTubeUrl(ytMusicUrl))
        assertTrue(FormatUtils.isKnownMediaDomain(ytMusicUrl))

        val ytLiveUrl = "https://www.youtube.com/live/jfKfPfyJRdk"
        assertEquals("YOUTUBE", FormatUtils.detectPlatformLabel(ytLiveUrl))
        assertTrue(FormatUtils.isYouTubeUrl(ytLiveUrl))

        val explicitPlaylist = "https://www.youtube.com/playlist?list=PL1234567890"
        val watchMix = "https://www.youtube.com/watch?v=abc123&list=RDabc123"
        assertTrue(YtDlpEngine.isPlaylistUrl(explicitPlaylist))
        assertFalse(YtDlpEngine.isPlaylistUrl(watchMix))

        val playlistJson = """
            {
              "title": "Lo-Fi Study Mix",
              "uploader": "ChillBeats",
              "entries": [
                {"id": "vid001", "title": "Track One", "duration": 180, "uploader": "Artist A"},
                {"id": "vid002", "title": "Track Two", "url": "https://www.youtube.com/watch?v=vid002", "duration": 215}
              ]
            }
        """.trimIndent()
        val pl = YtDlpEngine.parsePlaylistInfoJson(playlistJson, explicitPlaylist)
        assertEquals("Lo-Fi Study Mix", pl.title)
        assertEquals(2, pl.entries.size)
        assertEquals("https://www.youtube.com/watch?v=vid001", pl.entries[0].url)
        assertEquals("https://www.youtube.com/watch?v=vid002", pl.entries[1].url)

        assertEquals("*0:15-1:45", YtDlpEngine.buildTrimSection("0:15", "1:45"))
        assertEquals("*0:00-0:30", YtDlpEngine.buildTrimSection("", "0:30"))
        assertEquals("*1:00-inf", YtDlpEngine.buildTrimSection("1:00", ""))
        assertNull(YtDlpEngine.buildTrimSection(" ", ""))
    }

    // =========================================================================
    // 2. INSTAGRAM (Reel, Single Photo, Multi-Slide Carousel, IGTV, Share, Stories)
    // =========================================================================

    @Test
    fun `instagram reel, single photo, mixed carousel, tv, share, and stories`() {
        // Reels & share links
        val reel = validator("https://www.instagram.com/reel/C1234567890/?igsh=abc").getOrThrow()
        assertEquals(Platform.INSTAGRAM, reel.platform)
        assertEquals(UrlKind.REEL, reel.kind)
        assertEquals("INSTAGRAM", FormatUtils.detectPlatformLabel("https://instagr.am/p/XYZ12345/"))

        val reelHtml = """
            <meta property="og:description" content="Morning espresso &amp; code">
            {"username":"barista.dev","is_video":true,"video_url":"https:\/\/scontent.cdninstagram.com\/v\/reel1.mp4?a=1\u0026b=2","display_url":"https:\/\/scontent.cdninstagram.com\/v\/thumb1.jpg"}
        """.trimIndent()
        val reelItems = igEmbedExtractor.parseCandidatesFromHtml(reelHtml, reel.shortcode, reel.kind, reel.canonicalUrl, defaultIgStrategy)
        assertEquals(1, reelItems.size)
        assertEquals(MediaType.VIDEO, reelItems[0].mediaType)
        assertEquals("barista.dev", reelItems[0].creatorHandle)
        assertEquals("Morning espresso & code", reelItems[0].caption)

        // Single Photo Post
        val photoPost = validator("https://www.instagram.com/p/B9876543210/").getOrThrow()
        assertEquals(UrlKind.POST, photoPost.kind)
        val photoHtml = """
            <meta property="og:image" content="https://scontent.cdninstagram.com/v/photo_single.jpg">
        """.trimIndent()
        val photoItems = igEmbedExtractor.parseCandidatesFromHtml(photoHtml, photoPost.shortcode, photoPost.kind, photoPost.canonicalUrl, defaultIgStrategy)
        assertEquals(1, photoItems.size)
        assertEquals(MediaType.IMAGE, photoItems[0].mediaType)

        // Multi-Slide Carousel (1 video + 2 photos)
        val carouselHtml = """
            {"video_url":"https:\/\/cdn.ig.com\/slide0.mp4","display_url":"https:\/\/cdn.ig.com\/slide0_thumb.jpg"}
            {"display_url":"https:\/\/cdn.ig.com\/slide1.jpg"}
            {"display_url":"https:\/\/cdn.ig.com\/slide2.jpg"}
        """.trimIndent()
        val carouselItems = igEmbedExtractor.parseCandidatesFromHtml(carouselHtml, photoPost.shortcode, UrlKind.POST, photoPost.canonicalUrl, defaultIgStrategy)
        assertEquals(3, carouselItems.size)
        assertEquals(MediaType.VIDEO, carouselItems[0].mediaType)
        assertEquals(MediaType.IMAGE, carouselItems[1].mediaType)
        assertEquals(MediaType.IMAGE, carouselItems[2].mediaType)
        assertEquals(listOf(0, 1, 2), carouselItems.map { it.slideIndex })

        // IGTV & Opaque share
        assertEquals("TvCode9988", validator("https://www.instagram.com/tv/TvCode9988/").getOrThrow().shortcode)
        assertEquals("ShArETok12", validator("https://www.instagram.com/share/ShArETok12/").getOrThrow().shortcode)

        // Stories (fallback rejects without cookies; yt-dlp cookies error maps cleanly)
        val storiesRes = validator("https://www.instagram.com/stories/creator/3456789012345/")
        assertTrue(storiesRes.isFailure)
        assertEquals(AppError.StoriesNotSupported, (storiesRes.exceptionOrNull() as? CustomThrowable)?.appError)
        assertEquals(AppError.CookiesRequired, AppErrorMapper.fromMessage("Instagram sent an empty media response; Use --cookies for authentication"))
    }

    // =========================================================================
    // 3. TIKTOK (Standard HD/SD Video, Shortlinks vm/vt, Photo Slideshows)
    // =========================================================================

    @Test
    fun `tiktok video, shortlinks, and multi-photo slideshows`() {
        // Standard video
        val videoParsed = validator("https://www.tiktok.com/@creator/video/7345678901234567890").getOrThrow()
        assertEquals(Platform.TIKTOK, videoParsed.platform)
        assertEquals(UrlKind.REEL, videoParsed.kind)
        assertEquals("TIKTOK", FormatUtils.detectPlatformLabel(videoParsed.canonicalUrl))

        val videoApiJson = """
            {
              "code": 0,
              "data": {
                "title": "Clean desk tour",
                "hdplay": "https://cdn.tikwm.com/hd_nowm.mp4",
                "play": "https://cdn.tikwm.com/sd_nowm.mp4",
                "cover": "https://cdn.tikwm.com/cover.jpg",
                "author": {"unique_id": "desksetup"}
              }
            }
        """.trimIndent()
        val hdVideo = multiExtractor.parseTikTokJson(videoApiJson, videoParsed, preferDataSaver = false).getOrThrow()
        assertEquals(1, hdVideo.size)
        assertEquals(MediaType.VIDEO, hdVideo[0].mediaType)
        assertEquals("https://cdn.tikwm.com/hd_nowm.mp4", hdVideo[0].downloadUrl)

        val sdVideo = multiExtractor.parseTikTokJson(videoApiJson, videoParsed, preferDataSaver = true).getOrThrow()
        assertEquals("https://cdn.tikwm.com/sd_nowm.mp4", sdVideo[0].downloadUrl)

        // Shortlinks
        assertEquals("ZM9AbCdEf", validator("https://vm.tiktok.com/ZM9AbCdEf/").getOrThrow().shortcode)
        assertEquals("ZS8XyZ123", validator("https://vt.tiktok.com/ZS8XyZ123/").getOrThrow().shortcode)

        // TikTok Photo Slideshow (/@user/photo/<id>)
        val photoParsed = validator("https://www.tiktok.com/@traveler/photo/7399887766554433221").getOrThrow()
        assertEquals(Platform.TIKTOK, photoParsed.platform)
        assertEquals(UrlKind.POST, photoParsed.kind)
        assertEquals("7399887766554433221", photoParsed.shortcode)

        val slideshowJson = """
            {
              "code": 0,
              "data": {
                "title": "Tokyo 35mm film roll",
                "images": [
                  "https://p16-sign.tiktokcdn.com/slide1.webp",
                  "https://p16-sign.tiktokcdn.com/slide2.webp",
                  "https://p16-sign.tiktokcdn.com/slide3.webp"
                ],
                "author": {"unique_id": "traveler"}
              }
            }
        """.trimIndent()
        val slides = multiExtractor.parseTikTokJson(slideshowJson, photoParsed).getOrThrow()
        assertEquals(3, slides.size)
        assertTrue(slides.all { it.mediaType == MediaType.IMAGE })
        assertEquals(listOf(0, 1, 2), slides.map { it.slideIndex })
        assertEquals("traveler", slides[0].creatorHandle)
    }

    // =========================================================================
    // 4. X / TWITTER (Video, Animated GIF, Single Photo, Multi-Photo, fx/vx/i links)
    // =========================================================================

    @Test
    fun `x twitter video, gif, single photo, multi-photo, and alternate domains`() {
        val xParsed = validator("https://x.com/AndroidDev/status/1840000000000000000").getOrThrow()
        assertEquals(Platform.X_TWITTER, xParsed.platform)
        assertEquals("X / TWITTER", FormatUtils.detectPlatformLabel("https://fxtwitter.com/i/status/1840000000000000000"))

        // Alternate domains & /i/status/
        assertEquals("1840000000000000001", validator("https://fxtwitter.com/i/status/1840000000000000001").getOrThrow().shortcode)
        assertEquals("1840000000000000002", validator("https://vxtwitter.com/user/status/1840000000000000002").getOrThrow().shortcode)
        assertEquals("1840000000000000003", validator("https://mobile.twitter.com/user/status/1840000000000000003").getOrThrow().shortcode)

        // Video + GIF
        val videoGifJson = """
            {
              "text": "Launch demo",
              "user_screen_name": "AndroidDev",
              "media_extended": [
                {"type": "video", "url": "https://video.twimg.com/ext_tw_video/1/pu/vid/1080p.mp4", "thumbnail_url": "https://pbs.twimg.com/thumb.jpg"},
                {"type": "gif", "url": "https://video.twimg.com/tweet_video/loop.mp4", "thumbnail_url": "https://pbs.twimg.com/gif.jpg"}
              ]
            }
        """.trimIndent()
        val vidItems = multiExtractor.parseXTwitterJson(videoGifJson, xParsed).getOrThrow()
        assertEquals(2, vidItems.size)
        assertTrue(vidItems.all { it.mediaType == MediaType.VIDEO })

        // 4-Image Multi-Photo Post
        val multiPhotoJson = """
            {
              "text": "Wallpapers pack",
              "user_screen_name": "DesignStudio",
              "media_extended": [
                {"type": "image", "url": "https://pbs.twimg.com/media/img1.jpg"},
                {"type": "image", "url": "https://pbs.twimg.com/media/img2.jpg"},
                {"type": "image", "url": "https://pbs.twimg.com/media/img3.jpg"},
                {"type": "image", "url": "https://pbs.twimg.com/media/img4.jpg"}
              ]
            }
        """.trimIndent()
        val photoItems = multiExtractor.parseXTwitterJson(multiPhotoJson, xParsed).getOrThrow()
        assertEquals(4, photoItems.size)
        assertTrue(photoItems.all { it.mediaType == MediaType.IMAGE })
        assertEquals(listOf(0, 1, 2, 3), photoItems.map { it.slideIndex })
    }

    // =========================================================================
    // 5. REDDIT (DASH Video+Audio, Single Image, GIF, Multi-Image Gallery, Crosspost, Shortlinks)
    // =========================================================================

    @Test
    fun `reddit video+audio, image, gif, multi-image gallery, crosspost, and shortlinks`() {
        val post = validator("https://www.reddit.com/r/androiddev/comments/1abc2de/demo/").getOrThrow()
        assertEquals(Platform.REDDIT, post.platform)

        // Mobile /s/ share link & redd.it shortlink
        val shareLink = validator("https://www.reddit.com/r/pics/s/AbCd1234Ef").getOrThrow()
        assertEquals(Platform.REDDIT, shareLink.platform)
        assertEquals("AbCd1234Ef", shareLink.shortcode)

        val shortLink = validator("https://redd.it/1abc2de").getOrThrow()
        assertEquals(Platform.REDDIT, shortLink.platform)
        assertEquals("1abc2de", shortLink.shortcode)
        assertEquals("https://www.reddit.com/comments/1abc2de/", shortLink.canonicalUrl)

        // 1. DASH Video + companion audio URL
        val dashVideoJson = """
            [{"data":{"children":[{"data":{
              "title": "Cool animation",
              "author": "u_anim",
              "thumbnail": "https://b.thumbs.redditmedia.com/t.jpg",
              "secure_media": {"reddit_video": {"fallback_url": "https://v.redd.it/xyz999/DASH_1080.mp4?source=fallback"}}
            }}]}}]
        """.trimIndent()
        val dashItems = multiExtractor.parseRedditJson(dashVideoJson, post).getOrThrow()
        assertEquals(1, dashItems.size)
        assertEquals(MediaType.VIDEO, dashItems[0].mediaType)
        assertEquals("https://v.redd.it/xyz999/DASH_AUDIO_128.mp4", dashItems[0].audioUrl)

        // 2. Multi-Image Gallery (respecting gallery_data slide order + mp4 animated item)
        val galleryJson = """
            [{"data":{"children":[{"data":{
              "title": "Mountain hike photos",
              "author": "hiker",
              "is_gallery": true,
              "gallery_data": {"items": [{"media_id": "m2"}, {"media_id": "m1"}, {"media_id": "m3"}]},
              "media_metadata": {
                "m1": {"s": {"u": "https://preview.redd.it/photo1.jpg?auto=webp&amp;s=111"}},
                "m2": {"s": {"u": "https://preview.redd.it/photo2.png?auto=webp&amp;s=222"}},
                "m3": {"s": {"mp4": "https://preview.redd.it/anim3.mp4?s=333", "gif": "https://preview.redd.it/anim3.gif"}}
              }
            }}]}}]
        """.trimIndent()
        val galleryItems = multiExtractor.parseRedditJson(galleryJson, post).getOrThrow()
        assertEquals(3, galleryItems.size)
        assertEquals("https://preview.redd.it/photo2.png?auto=webp&s=222", galleryItems[0].downloadUrl)
        assertEquals(MediaType.IMAGE, galleryItems[0].mediaType)
        assertEquals("https://preview.redd.it/photo1.jpg?auto=webp&s=111", galleryItems[1].downloadUrl)
        assertEquals(MediaType.IMAGE, galleryItems[1].mediaType)
        assertEquals("https://preview.redd.it/anim3.mp4?s=333", galleryItems[2].downloadUrl)
        assertEquals(MediaType.VIDEO, galleryItems[2].mediaType)

        // 3. Single Animated GIF
        val gifJson = """
            [{"data":{"children":[{"data":{
              "title": "Looping cat",
              "author": "catfan",
              "url_overridden_by_dest": "https://i.redd.it/catloop.gif"
            }}]}}]
        """.trimIndent()
        val gifItems = multiExtractor.parseRedditJson(gifJson, post).getOrThrow()
        assertEquals(1, gifItems.size)
        assertEquals(MediaType.IMAGE, gifItems[0].mediaType)
        assertEquals("https://i.redd.it/catloop.gif", gifItems[0].downloadUrl)

        // 4. Crosspost fallback
        val crosspostJson = """
            [{"data":{"children":[{"data":{
              "title": "Crossposted wallpaper",
              "author": "reposter",
              "crosspost_parent_list": [{
                "url_overridden_by_dest": "https://i.redd.it/original_4k.jpg"
              }]
            }}]}}]
        """.trimIndent()
        val crossItems = multiExtractor.parseRedditJson(crosspostJson, post).getOrThrow()
        assertEquals(1, crossItems.size)
        assertEquals("https://i.redd.it/original_4k.jpg", crossItems[0].downloadUrl)
    }

    // =========================================================================
    // 6. THREADS & PINTEREST (Video + Photo + Shortlinks)
    // =========================================================================

    @Test
    fun `threads video, photo, and shortlink t urls`() {
        val postUrl = validator("https://www.threads.com/@zuck/post/C12345ABCDE").getOrThrow()
        assertEquals(Platform.THREADS, postUrl.platform)
        assertEquals("THREADS", FormatUtils.detectPlatformLabel(postUrl.canonicalUrl))

        val shortUrl = validator("https://www.threads.net/t/C98765ZYXWV").getOrThrow()
        assertEquals(Platform.THREADS, shortUrl.platform)
        assertEquals("C98765ZYXWV", shortUrl.shortcode)
        assertEquals("https://www.threads.net/t/C98765ZYXWV", shortUrl.canonicalUrl)

        val videoHtml = """
            <meta property="og:video" content="https://scontent.threads.net/v/thread_clip.mp4">
            <meta property="og:image" content="https://scontent.threads.net/v/poster.jpg">
            <meta property="og:description" content="Threads clip">
        """.trimIndent()
        val vid = multiExtractor.parseGenericMetaHtml(videoHtml, postUrl).getOrThrow()
        assertEquals(MediaType.VIDEO, vid[0].mediaType)
        assertEquals("https://scontent.threads.net/v/thread_clip.mp4", vid[0].downloadUrl)

        val photoHtml = """<meta property="og:image" content="https://scontent.threads.net/v/photo.jpg">"""
        val img = multiExtractor.parseGenericMetaHtml(photoHtml, shortUrl).getOrThrow()
        assertEquals(MediaType.IMAGE, img[0].mediaType)
    }

    @Test
    fun `pinterest video pin, image pin, regional domain, and pin-it shortlink`() {
        val pinUrl = validator("https://in.pinterest.com/pin/123456789012345/").getOrThrow()
        assertEquals(Platform.PINTEREST, pinUrl.platform)
        assertEquals("PINTEREST", FormatUtils.detectPlatformLabel("https://pin.it/6AbCdEf"))

        val shortPin = validator("https://pin.it/6AbCdEf").getOrThrow()
        assertEquals("6AbCdEf", shortPin.shortcode)

        val videoPinHtml = """<meta property="og:video:secure_url" content="https://v1.pinimg.com/videos/mc/720p/pin.mp4">"""
        assertEquals(MediaType.VIDEO, multiExtractor.parseGenericMetaHtml(videoPinHtml, pinUrl).getOrThrow()[0].mediaType)

        val imagePinHtml = """<meta property="og:image" content="https://i.pinimg.com/originals/aa/bb/cc.jpg">"""
        assertEquals(MediaType.IMAGE, multiExtractor.parseGenericMetaHtml(imagePinHtml, shortPin).getOrThrow()[0].mediaType)
    }

    // =========================================================================
    // 7. SOUNDCLOUD & BANDCAMP (Pure Audio Tracks + Playlists/Sets)
    // =========================================================================

    @Test
    fun `soundcloud pure audio track omits fake mp4 video and resolves set playlists`() {
        val trackUrl = "https://soundcloud.com/artist/midnight-synth"
        assertEquals("SOUNDCLOUD", FormatUtils.detectPlatformLabel(trackUrl))
        assertFalse(YtDlpEngine.isPlaylistUrl(trackUrl))

        val scJson = """
            {
              "id": "192837465",
              "title": "Midnight Synth",
              "uploader": "SynthWave",
              "extractor_key": "Soundcloud",
              "duration": 245,
              "formats": [
                {"format_id": "hls_opus_64", "vcodec": "none", "acodec": "opus"},
                {"format_id": "http_mp3_128", "vcodec": "none", "acodec": "mp3"}
              ]
            }
        """.trimIndent()
        val info = YtDlpEngine.parseMediaInfoJson(scJson, trackUrl)
        // Pure audio source must NOT show a bogus "Best Quality · MP4" video format
        assertTrue(info.videoFormats.isEmpty())
        assertEquals(4, info.audioFormats.size)
        val picked = YtDlpEngine.pickPreferredFormat(info, "BEST")
        assertTrue(picked.isAudio)
        assertEquals("m4a", picked.audioExt)

        // SoundCloud playlist /sets/
        val setUrl = "https://soundcloud.com/artist/sets/night-drive-ep"
        assertTrue(YtDlpEngine.isPlaylistUrl(setUrl))
        val setJson = """
            {
              "title": "Night Drive EP",
              "uploader": "SynthWave",
              "entries": [
                {"id": "1", "title": "Intro", "url": "https://soundcloud.com/artist/intro", "duration": 90},
                {"id": "2", "title": "Outrun", "url": "https://soundcloud.com/artist/outrun", "duration": 210}
              ]
            }
        """.trimIndent()
        val set = YtDlpEngine.parsePlaylistInfoJson(setJson, setUrl)
        assertEquals(2, set.entries.size)
        assertEquals("Night Drive EP", set.title)

        // Bandcamp
        assertEquals("BANDCAMP", FormatUtils.detectPlatformLabel("https://artist.bandcamp.com/track/demo"))
        assertTrue(FormatUtils.isKnownMediaDomain("https://artist.bandcamp.com/album/ep"))
    }

    // =========================================================================
    // 8. FACEBOOK, TWITCH, BLUESKY, VIMEO, SNAPCHAT, LINKEDIN, TUMBLR, DAILYMOTION, BILIBILI, VK
    // =========================================================================

    @Test
    fun `extended social platforms detection, media domain matching, and yt-dlp parsing`() {
        val platformMatrix = listOf(
            "https://www.facebook.com/reel/1234567890" to "FACEBOOK",
            "https://fb.watch/abcDEF123/" to "FACEBOOK",
            "https://clips.twitch.tv/FunClipSlug" to "TWITCH",
            "https://www.twitch.tv/videos/2100000000" to "TWITCH",
            "https://bsky.app/profile/alice.bsky.social/post/3k123456" to "BLUESKY",
            "https://vimeo.com/76979871" to "VIMEO",
            "https://www.snapchat.com/spotlight/W7_EDlXWTBiXAEEniNoMPwAAY" to "SNAPCHAT",
            "https://www.linkedin.com/posts/dev_demo-activity-7123456789" to "LINKEDIN",
            "https://coolblog.tumblr.com/post/7123456789012" to "TUMBLR",
            "https://www.dailymotion.com/video/x8abcde" to "DAILYMOTION",
            "https://dai.ly/x8abcde" to "DAILYMOTION",
            "https://www.bilibili.com/video/BV1xx411c7mD" to "BILIBILI",
            "https://b23.tv/abc1234" to "BILIBILI",
            "https://vk.com/video-123456_789012" to "VK"
        )

        platformMatrix.forEach { (url, expectedLabel) ->
            assertEquals("Platform label mismatch for $url", expectedLabel, FormatUtils.detectPlatformLabel(url))
            assertTrue("Known media domain should include $url", FormatUtils.isKnownMediaDomain(url))
        }

        // Verify yt-dlp JSON parsing on a typical single-stream social video (e.g. Facebook Reel / Bluesky / Twitch Clip)
        val bskyJson = """
            {
              "id": "3k123456",
              "title": "Sunset timelapse over ocean",
              "uploader": "alice.bsky.social",
              "extractor_key": "Bluesky",
              "duration": 22.4,
              "formats": [
                {"format_id": "hls-720", "height": 720, "vcodec": "avc1", "filesize_approx": 6291456}
              ]
            }
        """.trimIndent()
        val bskyInfo = YtDlpEngine.parseMediaInfoJson(bskyJson, "https://bsky.app/profile/alice.bsky.social/post/3k123456")
        assertEquals("Bluesky", bskyInfo.platform)
        assertEquals(22, bskyInfo.durationSec)
        assertEquals(1, bskyInfo.videoFormats.size)
        assertEquals("v_720", bskyInfo.videoFormats[0].id)
        assertEquals("6.0 MB", bskyInfo.videoFormats[0].sizeLabel)

        // Direct single-format extractor without formats array falls back to Best Quality MP4
        val directFallbackJson = """
            {
              "id": "fb999",
              "title": "FB Reel",
              "extractor_key": "Facebook"
            }
        """.trimIndent()
        val fbInfo = YtDlpEngine.parseMediaInfoJson(directFallbackJson, "https://fb.watch/abc/")
        assertEquals(1, fbInfo.videoFormats.size)
        assertEquals("best_mp4", fbInfo.videoFormats[0].id)
    }

    // =========================================================================
    // 9. OUTPUT MEDIA CLASSIFICATION, TEMP FILE PICKER & FFMPEG PHASE PARSING
    // =========================================================================

    @Test
    fun `output media classification, fragment filtering, and ffmpeg phase detection`() {
        // Media type classification across every output extension
        assertEquals(MediaType.VIDEO, YtDlpEngine.classifyOutputMediaType("mp4", isAudioFormat = false))
        assertEquals(MediaType.VIDEO, YtDlpEngine.classifyOutputMediaType("mkv", isAudioFormat = false))
        assertEquals(MediaType.VIDEO, YtDlpEngine.classifyOutputMediaType("webm", isAudioFormat = false))
        assertEquals(MediaType.AUDIO, YtDlpEngine.classifyOutputMediaType("m4a", isAudioFormat = true))
        assertEquals(MediaType.AUDIO, YtDlpEngine.classifyOutputMediaType("opus", isAudioFormat = true))
        assertEquals(MediaType.AUDIO, YtDlpEngine.classifyOutputMediaType("mp3", isAudioFormat = true))
        assertEquals(MediaType.AUDIO, YtDlpEngine.classifyOutputMediaType("flac", isAudioFormat = true))
        assertEquals(MediaType.IMAGE, YtDlpEngine.classifyOutputMediaType("jpg", isAudioFormat = false))
        assertEquals(MediaType.IMAGE, YtDlpEngine.classifyOutputMediaType("webp", isAudioFormat = false))
        assertEquals(MediaType.IMAGE, YtDlpEngine.classifyOutputMediaType("gif", isAudioFormat = false))

        // TempDir output picker ignores subtitles, fragments (.f137.mp4), and .part files
        val dir = tempFolder.newFolder("stow_dl_test")
        dir.resolve("media.en.srt").writeText("1\n00:00:01,000 --> 00:00:02,000\nHello")
        dir.resolve("media.f137.mp4").writeBytes(ByteArray(2048))
        dir.resolve("media.f140.m4a").writeBytes(ByteArray(1024))
        dir.resolve("media.mp4.part").writeBytes(ByteArray(4096))
        dir.resolve("media.mp4").writeBytes(ByteArray(1536))

        val pickedVideo = YtDlpEngine.pickFinalMediaFile(dir, isAudio = false)
        assertNotNull(pickedVideo)
        assertEquals("media.mp4", pickedVideo?.name)

        // Audio output picker picks converted .mp3 over leftover .webm source
        val audioDir = tempFolder.newFolder("stow_dl_audio")
        audioDir.resolve("media.webm").writeBytes(ByteArray(4096))
        audioDir.resolve("media.mp3").writeBytes(ByteArray(3000))
        val pickedAudio = YtDlpEngine.pickFinalMediaFile(audioDir, isAudio = true)
        assertEquals("media.mp3", pickedAudio?.name)

        // FFmpeg & post-processor phase detection
        assertEquals("Merging video & audio (FFmpeg)...", YtDlpEngine.detectPhaseFromLine("[Merger] Merging formats into \"media.mp4\""))
        assertEquals("Converting audio (FFmpeg)...", YtDlpEngine.detectPhaseFromLine("[ExtractAudio] Destination: media.mp3"))
        assertEquals("Embedding cover art...", YtDlpEngine.detectPhaseFromLine("[EmbedThumbnail] mutagen: Adding thumbnail"))
        assertEquals("Embedding subtitles...", YtDlpEngine.detectPhaseFromLine("[EmbedSubtitle] Embedding subtitles in media.mp4"))
        assertEquals("Trimming sponsor segments...", YtDlpEngine.detectPhaseFromLine("[SponsorBlock] Removing 1 sponsor segment"))
        assertEquals("Finalizing container...", YtDlpEngine.detectPhaseFromLine("[FixupM4a] Correcting container"))
        assertEquals("", YtDlpEngine.detectPhaseFromLine("[download] Destination: media.f137.mp4"))
    }
}
