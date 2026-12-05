package com.cleansaver.app.data.extractor

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.cleansaver.app.data.remote.dto.StrategyDto
import com.cleansaver.app.domain.model.AppError
import com.cleansaver.app.domain.model.CustomThrowable
import com.cleansaver.app.domain.model.MediaCandidate
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.domain.model.ParsedUrl
import com.cleansaver.app.domain.model.Platform
import com.cleansaver.app.domain.model.UrlKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

class EphemeralWebViewExtractor(
    private val context: Context
) : MediaExtractorStrategy {

    override val id: String = "WEBVIEW_EPHEMERAL"

    override suspend fun extract(
        parsedUrl: ParsedUrl,
        strategyConfig: StrategyDto,
        userAgent: String
    ): Result<List<MediaCandidate>> = withContext(Dispatchers.Main) {
        var webView: WebView? = null
        val mainHandler = Handler(Looper.getMainLooper())
        try {
            val targetUrl = parsedUrl.canonicalUrl
            val timeoutMs = maxOf(strategyConfig.timeoutMs, 14_000L)

            withTimeout(timeoutMs) {
                suspendCancellableCoroutine { continuation ->
                    val interceptedMp4 = AtomicReference<String?>(null)
                    val interceptedThumb = AtomicReference<String?>(null)
                    var pollAttempts = 0
                    val maxPolls = 18 // 18 * 600ms ~= 10.8s polling after page load

                    fun completeWithSlides(rawItems: List<Pair<MediaType, String>>, fallbackImage: String?, finalAttempt: Boolean) {
                        if (!continuation.isActive) return
                        val seenKeys = LinkedHashSet<String>()
                        val built = mutableListOf<MediaCandidate>()

                        val itemsToUse = rawItems.toMutableList()
                        interceptedMp4.get()?.let { mp4 ->
                            if (itemsToUse.none { it.second == mp4 }) {
                                itemsToUse.add(0, MediaType.VIDEO to mp4)
                            }
                        }

                        itemsToUse.forEach { (type, url) ->
                            if (!url.startsWith("http") || url.startsWith("blob:") || InstagramMediaParser.isJunkInstagramUrl(url)) return@forEach
                            if (parsedUrl.kind == UrlKind.REEL && type != MediaType.VIDEO) return@forEach
                            if (seenKeys.add(InstagramMediaParser.assetDedupeKey(url))) {
                                built.add(
                                    MediaCandidate(
                                        shortcode = parsedUrl.shortcode,
                                        slideIndex = built.size,
                                        mediaType = type,
                                        downloadUrl = url,
                                        thumbnailUrl = if (type == MediaType.IMAGE) url else fallbackImage,
                                        platform = Platform.INSTAGRAM,
                                        sourceUrl = parsedUrl.canonicalUrl
                                    )
                                )
                            }
                        }

                        if (built.isNotEmpty()) {
                            continuation.resume(Result.success(built))
                            return
                        }

                        val bestImage = listOfNotNull(fallbackImage, interceptedThumb.get())
                            .firstOrNull { it.startsWith("http") && !InstagramMediaParser.isJunkInstagramUrl(it) }
                        if (parsedUrl.kind != UrlKind.REEL && bestImage != null && finalAttempt) {
                            continuation.resume(
                                Result.success(
                                    listOf(
                                        MediaCandidate(
                                            shortcode = parsedUrl.shortcode,
                                            slideIndex = 0,
                                            mediaType = MediaType.IMAGE,
                                            downloadUrl = bestImage,
                                            thumbnailUrl = bestImage,
                                            platform = Platform.INSTAGRAM,
                                            sourceUrl = parsedUrl.canonicalUrl
                                        )
                                    )
                                )
                            )
                            return
                        }

                        if (finalAttempt) {
                            continuation.resume(Result.failure(CustomThrowable(AppError.ParserOutdated)))
                        }
                    }

                    val extractJs = """
                        (function() {
                            var items = [];
                            var seen = {};
                            function add(type, u) {
                                if (!u || u.indexOf('http') !== 0 || u.indexOf('blob:') === 0) return;
                                if (u.indexOf('rsrc.php') !== -1 || u.indexOf('s150x150') !== -1 || u.indexOf('t51.2885-19') !== -1) return;
                                if (!seen[u]) { seen[u] = true; items.push(type + '::' + u); }
                            }

                            var ogVideo = document.querySelector('meta[property="og:video"]')?.content
                                || document.querySelector('meta[property="og:video:secure_url"]')?.content || '';
                            if (ogVideo) add('V', ogVideo);

                            var vids = document.querySelectorAll('video');
                            for (var i = 0; i < vids.length; i++) {
                                var src = vids[i].currentSrc || vids[i].src || '';
                                if (!src) {
                                    var s = vids[i].querySelector('source');
                                    if (s) src = s.src || '';
                                }
                                if (src) add('V', src);
                            }

                            var scripts = document.querySelectorAll('script');
                            for (var j = 0; j < scripts.length; j++) {
                                var txt = scripts[j].textContent || '';
                                if (txt.indexOf('video_url') !== -1 || txt.indexOf('video_versions') !== -1 || txt.indexOf('carousel_media') !== -1 || txt.indexOf('edge_sidecar_to_children') !== -1) {
                                    var vm = txt.matchAll(/"(?:video_url|playback_url)"\s*:\s*"(https?:[^"]+)"/g);
                                    for (const m of vm) { if (m[1]) add('V', m[1]); }
                                    var vv = txt.matchAll(/"video_versions"\s*:\s*\[\s*\{[^}]*?"url"\s*:\s*"(https?:[^"]+)"/g);
                                    for (const m of vv) { if (m[1]) add('V', m[1]); }
                                    var dm = txt.matchAll(/"display_url"\s*:\s*"(https?:[^"]+)"/g);
                                    for (const m of dm) { if (m[1]) add('I', m[1]); }
                                    var iv = txt.matchAll(/"image_versions2"\s*:\s*\{\s*"candidates"\s*:\s*\[\s*\{[^}]*?"url"\s*:\s*"(https?:[^"]+)"/g);
                                    for (const m of iv) { if (m[1]) add('I', m[1]); }
                                }
                            }

                            var imgs = document.querySelectorAll('article img, img.EmbeddedMediaImage');
                            for (var k = 0; k < imgs.length; k++) {
                                var w = imgs[k].naturalWidth || imgs[k].width || 0;
                                if (w >= 300 || imgs[k].className.indexOf('EmbeddedMediaImage') !== -1) {
                                    add('I', imgs[k].currentSrc || imgs[k].src || '');
                                }
                            }

                            var fallbackImage = document.querySelector('meta[property="og:image"]')?.content || '';
                            return items.join('@@') + '|||' + fallbackImage;
                        })();
                    """.trimIndent()

                    fun schedulePoll(view: WebView?) {
                        if (!continuation.isActive) return
                        pollAttempts++
                        val isFinal = pollAttempts >= maxPolls

                        if (parsedUrl.kind == UrlKind.REEL && interceptedMp4.get() != null) {
                            completeWithSlides(listOf(MediaType.VIDEO to interceptedMp4.get()!!), interceptedThumb.get(), isFinal)
                            return
                        }

                        view?.evaluateJavascript(extractJs) { rawResult ->
                            if (!continuation.isActive) return@evaluateJavascript
                            val cleaned = rawResult
                                ?.trim('"', '\'')
                                ?.replace("\\\\/", "/")
                                ?.replace("\\/", "/")
                                ?.replace("\\u0026", "&")
                                ?.replace("&amp;", "&")
                                ?: ""
                            val parts = cleaned.split("|||")
                            val rawList = parts.getOrNull(0).orEmpty()
                                .split("@@")
                                .mapNotNull { entry ->
                                    val sep = entry.indexOf("::")
                                    if (sep <= 0) return@mapNotNull null
                                    val prefix = entry.substring(0, sep)
                                    val url = entry.substring(sep + 2).trim()
                                    if (!url.startsWith("http")) return@mapNotNull null
                                    (if (prefix == "V") MediaType.VIDEO else MediaType.IMAGE) to url
                                }
                            val fallbackImage = parts.getOrNull(1)?.trim().orEmpty().takeIf { it.startsWith("http") }
                            if (fallbackImage != null) {
                                interceptedThumb.compareAndSet(null, fallbackImage)
                            }

                            val hasCarousel = rawList.size > 1
                            val hasVideo = rawList.any { it.first == MediaType.VIDEO }
                            if (hasCarousel || (parsedUrl.kind == UrlKind.REEL && hasVideo) || isFinal) {
                                completeWithSlides(rawList, fallbackImage, isFinal)
                            } else {
                                mainHandler.postDelayed({ schedulePoll(view) }, 600L)
                            }
                        }
                    }

                    val pollStarted = AtomicBoolean(false)
                    webView = WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.userAgentString = userAgent
                        settings.saveFormData = false

                        // Keep cookies disabled during anonymous fallback scraping so we never leak
                        // or wipe the user's WebView cookie sessions from CookieWebViewDialog.
                        CookieManager.getInstance().setAcceptCookie(false)

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val url = request?.url?.toString() ?: ""
                                // Capture direct MP4 video stream requested by Instagram's web player
                                if (url.contains(".mp4", ignoreCase = true) &&
                                    (url.contains("cdninstagram.com", ignoreCase = true) || url.contains("fbcdn.net", ignoreCase = true)) &&
                                    !url.contains("bytestart=", ignoreCase = true)
                                ) {
                                    interceptedMp4.compareAndSet(null, url)
                                    // For Reels (single video), complete immediately; for Posts/Carousels, let DOM poll collect all slides
                                    if (parsedUrl.kind == UrlKind.REEL) {
                                        mainHandler.post {
                                            completeWithSlides(listOf(MediaType.VIDEO to url), interceptedThumb.get(), finalAttempt = false)
                                        }
                                    }
                                }

                                val lowerUrl = url.lowercase()
                                if (lowerUrl.contains("google-analytics.com") ||
                                    lowerUrl.contains("googletagmanager.com") ||
                                    lowerUrl.contains("doubleclick.net") ||
                                    lowerUrl.contains("googlesyndication.com") ||
                                    lowerUrl.contains("facebook.net") ||
                                    lowerUrl.contains("facebook.com/tr") ||
                                    lowerUrl.contains("/logging_client_events") ||
                                    lowerUrl.contains("sentry.io") ||
                                    lowerUrl.endsWith(".ttf") ||
                                    lowerUrl.endsWith(".woff2")
                                ) {
                                    return WebResourceResponse("text/plain", "UTF-8", null)
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (pollStarted.compareAndSet(false, true)) {
                                    mainHandler.postDelayed({ schedulePoll(view) }, 700L)
                                }
                            }
                        }
                        loadUrl(targetUrl)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            mainHandler.removeCallbacksAndMessages(null)
            webView?.apply {
                stopLoading()
                clearCache(true)
                destroy()
            }
        }
    }
}
