package com.cleansaver.app.domain.usecase

import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.CustomThrowable
import com.cleansaver.app.domain.model.ParsedUrl
import com.cleansaver.app.domain.model.Platform
import com.cleansaver.app.domain.model.UrlKind
import java.util.Base64
import java.util.regex.Pattern

class ValidateUrlUseCase {

    private val extractUrlPattern = Pattern.compile("https?://\\S+")
    private val igHighlightPattern = Pattern.compile(
        "^https?://(?:www\\.|m\\.)?(?:instagram\\.com|instagr\\.am)/stories/highlights/([0-9]{5,30})(?:/|\\?|$).*",
        Pattern.CASE_INSENSITIVE
    )
    private val igHighlightSharePattern = Pattern.compile(
        "^https?://(?:www\\.|m\\.)?(?:instagram\\.com|instagr\\.am)/s/([A-Za-z0-9_=-]{8,80})(?:/|\\?|$).*",
        Pattern.CASE_INSENSITIVE
    )
    private val storiesPattern = Pattern.compile(
        "^https?://(www\\.|m\\.)?(instagram\\.com|instagr\\.am)/stories/.*",
        Pattern.CASE_INSENSITIVE
    )
    private val igCanonicalPattern = Pattern.compile(
        "^https?://(?:www\\.|m\\.)?(?:instagram\\.com|instagr\\.am)/(?:(?:share|[A-Za-z0-9._]{1,30})/)?(reel|reels|p|tv)/([A-Za-z0-9_-]{5,32})(?:/|\\?|$).*",
        Pattern.CASE_INSENSITIVE
    )
    private val igOpaqueSharePattern = Pattern.compile(
        "^https?://(?:www\\.|m\\.)?(?:instagram\\.com|instagr\\.am)/share/([A-Za-z0-9_-]{5,40})(?:/|\\?|$).*",
        Pattern.CASE_INSENSITIVE
    )
    private val threadsPattern = Pattern.compile(
        "^https?://(?:www\\.)?threads\\.(?:net|com)/(?:@([A-Za-z0-9._]+)/)?(?:post|t)/([A-Za-z0-9_-]{5,32})(?:/|\\?|$).*",
        Pattern.CASE_INSENSITIVE
    )
    private val xTwitterPattern = Pattern.compile(
        "^https?://(?:www\\.|mobile\\.)?(?:x\\.com|twitter\\.com|vxtwitter\\.com|fxtwitter\\.com)/([A-Za-z0-9_]{1,30})/status/([0-9]{5,25})(?:/|\\?|$).*",
        Pattern.CASE_INSENSITIVE
    )
    private val redditPattern = Pattern.compile(
        "^https?://(?:www\\.|old\\.|m\\.|np\\.)?reddit\\.com/r/([A-Za-z0-9_]+)/(?:comments|s)/([A-Za-z0-9]+)/?.*",
        Pattern.CASE_INSENSITIVE
    )
    private val redditShortPattern = Pattern.compile(
        "^https?://(?:www\\.)?redd\\.it/([A-Za-z0-9]{4,16})(?:/|\\?|$).*",
        Pattern.CASE_INSENSITIVE
    )
    private val pinterestPattern = Pattern.compile(
        "^https?://(?:www\\.|[a-z]{2}\\.)?(?:pinterest\\.[a-z.]+/pin/([0-9A-Za-z_-]+)|pin\\.it/([0-9A-Za-z_-]+))(?:/|\\?|$).*",
        Pattern.CASE_INSENSITIVE
    )
    private val tiktokPattern = Pattern.compile(
        "^https?://(?:www\\.|m\\.|vm\\.|vt\\.)?tiktok\\.com/(?:@([A-Za-z0-9._]+)/(?:video|photo)/([0-9]+)|([A-Za-z0-9_-]{6,20}))(?:/|\\?|$).*",
        Pattern.CASE_INSENSITIVE
    )
    private val youtubeShortsPattern = Pattern.compile(
        "^https?://(?:www\\.|m\\.)?(?:youtube\\.com/shorts/([A-Za-z0-9_-]{6,20})|youtu\\.be/([A-Za-z0-9_-]{6,20}))(?:/|\\?|$).*",
        Pattern.CASE_INSENSITIVE
    )

    fun extractAllUrls(input: String): List<String> {
        val urls = mutableListOf<String>()
        val matcher = extractUrlPattern.matcher(input)
        while (matcher.find()) {
            val cleaned = matcher.group(0)
                .trimEnd('.', ',', ')', ']', '!', '?', ';', '"', '\'')
            if (cleaned.isNotBlank()) urls.add(cleaned)
        }
        return urls.distinct()
    }

    operator fun invoke(input: String): Result<ParsedUrl> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return Result.failure(CustomThrowable(AppError.InvalidUrl))

        val matcher = extractUrlPattern.matcher(trimmed)
        val rawUrl = (if (matcher.find()) matcher.group(0) else trimmed)
            .trimEnd('.', ',', ')', ']', '!', '?', ';', '"', '\'')

        // 0. Instagram Highlights (/stories/highlights/<id>/ or /s/<base64> share links)
        val igHighlightMatcher = igHighlightPattern.matcher(rawUrl)
        if (igHighlightMatcher.matches()) {
            val highlightId = igHighlightMatcher.group(1) ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            return Result.success(
                ParsedUrl(
                    rawUrl = rawUrl,
                    canonicalUrl = "https://www.instagram.com/stories/highlights/$highlightId/",
                    shortcode = highlightId,
                    kind = UrlKind.HIGHLIGHT,
                    platform = Platform.INSTAGRAM
                )
            )
        }
        val igHighlightShareMatcher = igHighlightSharePattern.matcher(rawUrl)
        if (igHighlightShareMatcher.matches()) {
            val encodedToken = igHighlightShareMatcher.group(1).orEmpty()
            val highlightId = decodeHighlightShareId(encodedToken)
            if (highlightId != null) {
                return Result.success(
                    ParsedUrl(
                        rawUrl = rawUrl,
                        canonicalUrl = "https://www.instagram.com/stories/highlights/$highlightId/",
                        shortcode = highlightId,
                        kind = UrlKind.HIGHLIGHT,
                        platform = Platform.INSTAGRAM
                    )
                )
            }
        }

        if (storiesPattern.matcher(rawUrl).matches()) {
            return Result.failure(CustomThrowable(AppError.StoriesNotSupported))
        }

        // 1. Instagram standard / username / share/reel
        val igMatcher = igCanonicalPattern.matcher(rawUrl)
        if (igMatcher.matches()) {
            val typeSegment = igMatcher.group(1)?.lowercase() ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            val shortcode = igMatcher.group(2) ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            val kind = if (typeSegment == "reel" || typeSegment == "reels") UrlKind.REEL else UrlKind.POST
            val normalizedSegment = if (typeSegment == "reels") "reel" else typeSegment
            return Result.success(
                ParsedUrl(
                    rawUrl = rawUrl,
                    canonicalUrl = "https://www.instagram.com/$normalizedSegment/$shortcode/",
                    shortcode = shortcode,
                    kind = kind,
                    platform = Platform.INSTAGRAM
                )
            )
        }

        // 2. Instagram opaque share link
        val igOpaqueMatcher = igOpaqueSharePattern.matcher(rawUrl)
        if (igOpaqueMatcher.matches()) {
            val shareToken = igOpaqueMatcher.group(1) ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            return Result.success(
                ParsedUrl(
                    rawUrl = rawUrl,
                    canonicalUrl = "https://www.instagram.com/share/$shareToken/",
                    shortcode = shareToken,
                    kind = UrlKind.REEL,
                    platform = Platform.INSTAGRAM
                )
            )
        }

        // 3. Threads
        val threadsMatcher = threadsPattern.matcher(rawUrl)
        if (threadsMatcher.matches()) {
            val user = threadsMatcher.group(1)
            val code = threadsMatcher.group(2) ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            val canonical = if (!user.isNullOrBlank()) {
                "https://www.threads.net/@$user/post/$code"
            } else {
                "https://www.threads.net/t/$code"
            }
            return Result.success(
                ParsedUrl(
                    rawUrl = rawUrl,
                    canonicalUrl = canonical,
                    shortcode = code,
                    kind = UrlKind.POST,
                    platform = Platform.THREADS
                )
            )
        }

        // 4. X / Twitter
        val xMatcher = xTwitterPattern.matcher(rawUrl)
        if (xMatcher.matches()) {
            val user = xMatcher.group(1) ?: "i"
            val statusId = xMatcher.group(2) ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            return Result.success(
                ParsedUrl(
                    rawUrl = rawUrl,
                    canonicalUrl = "https://x.com/$user/status/$statusId",
                    shortcode = statusId,
                    kind = UrlKind.POST,
                    platform = Platform.X_TWITTER
                )
            )
        }

        // 5. Reddit (standard post, mobile /s/ share link, and redd.it shortlink)
        val redditMatcher = redditPattern.matcher(rawUrl)
        if (redditMatcher.matches()) {
            val sub = redditMatcher.group(1) ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            val postId = redditMatcher.group(2) ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            val isShareToken = rawUrl.contains("/s/", ignoreCase = true)
            val canonical = if (isShareToken) {
                "https://www.reddit.com/r/$sub/s/$postId"
            } else {
                "https://www.reddit.com/r/$sub/comments/$postId/"
            }
            return Result.success(
                ParsedUrl(
                    rawUrl = rawUrl,
                    canonicalUrl = canonical,
                    shortcode = postId,
                    kind = UrlKind.POST,
                    platform = Platform.REDDIT
                )
            )
        }
        val redditShortMatcher = redditShortPattern.matcher(rawUrl)
        if (redditShortMatcher.matches()) {
            val postId = redditShortMatcher.group(1) ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            return Result.success(
                ParsedUrl(
                    rawUrl = rawUrl,
                    canonicalUrl = "https://www.reddit.com/comments/$postId/",
                    shortcode = postId,
                    kind = UrlKind.POST,
                    platform = Platform.REDDIT
                )
            )
        }

        // 6. Pinterest
        val pinMatcher = pinterestPattern.matcher(rawUrl)
        if (pinMatcher.matches()) {
            val pinId = pinMatcher.group(1) ?: pinMatcher.group(2) ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            return Result.success(
                ParsedUrl(
                    rawUrl = rawUrl,
                    canonicalUrl = rawUrl.substringBefore("?"),
                    shortcode = pinId,
                    kind = UrlKind.POST,
                    platform = Platform.PINTEREST
                )
            )
        }

        // 7. TikTok (videos, shortlinks, and photo slideshows)
        val tiktokMatcher = tiktokPattern.matcher(rawUrl)
        if (tiktokMatcher.matches()) {
            val videoId = tiktokMatcher.group(2) ?: tiktokMatcher.group(3)
                ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            val isPhotoSlideshow = rawUrl.contains("/photo/", ignoreCase = true)
            return Result.success(
                ParsedUrl(
                    rawUrl = rawUrl,
                    canonicalUrl = rawUrl.substringBefore("?"),
                    shortcode = videoId,
                    kind = if (isPhotoSlideshow) UrlKind.POST else UrlKind.REEL,
                    platform = Platform.TIKTOK
                )
            )
        }

        // 8. YouTube Shorts / youtu.be
        val ytMatcher = youtubeShortsPattern.matcher(rawUrl)
        if (ytMatcher.matches()) {
            val isShortUrl = ytMatcher.group(1) != null
            val videoId = ytMatcher.group(1) ?: ytMatcher.group(2)
                ?: return Result.failure(CustomThrowable(AppError.InvalidUrl))
            val canonical = if (isShortUrl) {
                "https://www.youtube.com/shorts/$videoId"
            } else {
                "https://www.youtube.com/watch?v=$videoId"
            }
            return Result.success(
                ParsedUrl(
                    rawUrl = rawUrl,
                    canonicalUrl = canonical,
                    shortcode = videoId,
                    kind = UrlKind.REEL,
                    platform = Platform.YOUTUBE_SHORTS
                )
            )
        }

        return Result.failure(CustomThrowable(AppError.InvalidUrl))
    }

    /**
     * Decodes Instagram's `/s/<base64>` Highlight share token (e.g. `aGlnaGxpZ2h0OjE3OTEyMzQ1Njc4OTAxMjM0`
     * -> `highlight:17912345678901234`) into the numeric Highlight ID.
     */
    private fun decodeHighlightShareId(token: String): String? {
        if (token.isBlank()) return null
        val decoded = runCatching {
            val padded = token.replace('-', '+').replace('_', '/').let { s ->
                val rem = s.length % 4
                if (rem == 0) s else s + "=".repeat(4 - rem)
            }
            String(Base64.getDecoder().decode(padded), Charsets.UTF_8)
        }.getOrNull() ?: return null
        val match = Regex("""highlight:(\d{5,30})""").find(decoded)
        return match?.groupValues?.getOrNull(1)
    }
}
