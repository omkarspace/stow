package com.cleansaver.app.data.extractor

import com.cleansaver.app.domain.model.MediaCandidate
import com.cleansaver.app.domain.model.MediaType
import com.cleansaver.app.domain.model.Platform
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Pure, unit-testable parser for Instagram Carousels (mixed photos + videos), Posts,
 * and Highlights across Instagram's v1 API, GraphQL sidecars, and `/embed/captioned/` HTML.
 */
object InstagramMediaParser {

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * Parses Instagram's v1 / GraphQL post & carousel JSON payloads:
     * - `items[0].carousel_media[]` (modern `/p/{code}/?__a=1&__d=dis` API)
     * - `graphql.shortcode_media.edge_sidecar_to_children.edges[].node`
     * - `data.xdt_shortcode_media.edge_sidecar_to_children.edges[].node`
     * - Direct `shortcode_media` or single-item payloads
     */
    fun parseCarouselOrPostJson(
        rawJson: String,
        shortcode: String,
        sourceUrl: String
    ): List<MediaCandidate> {
        val root = runCatching { lenientJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return emptyList()

        // 1. Modern v1 API format: { "items": [ { "carousel_media": [...], ... } ] }
        val firstItem = root["items"]?.jsonArray?.firstOrNull()?.jsonObject
        if (firstItem != null) {
            val fromV1 = parseV1MediaItem(firstItem, shortcode, sourceUrl)
            if (fromV1.isNotEmpty()) return fromV1
        }

        // 2. GraphQL format: { "graphql": { "shortcode_media": ... } } or { "data": { "xdt_shortcode_media": ... } }
        val shortcodeMedia = root["graphql"]?.jsonObject?.get("shortcode_media")?.jsonObject
            ?: root["data"]?.jsonObject?.get("xdt_shortcode_media")?.jsonObject
            ?: root["data"]?.jsonObject?.get("shortcode_media")?.jsonObject
            ?: root["shortcode_media"]?.jsonObject
            ?: root.takeIf { it.containsKey("edge_sidecar_to_children") || it.containsKey("display_url") || it.containsKey("video_url") }

        if (shortcodeMedia != null) {
            val fromGraphql = parseGraphqlShortcodeMedia(shortcodeMedia, shortcode, sourceUrl)
            if (fromGraphql.isNotEmpty()) return fromGraphql
        }

        // 3. Direct carousel_media array at top level
        val directCarousel = root["carousel_media"]?.jsonArray
        if (directCarousel != null) {
            return parseV1MediaItem(root, shortcode, sourceUrl)
        }

        return emptyList()
    }

    /**
     * Parses Instagram Highlights API JSON from `/api/v1/feed/reels_media/?reel_ids=highlight:<id>`:
     * supports both `{ "reels": { "highlight:<id>": { "items": [...] } } }` and `{ "reels_media": [ { "items": [...] } ] }`.
     */
    fun parseHighlightsJson(
        rawJson: String,
        highlightId: String,
        sourceUrl: String
    ): List<MediaCandidate> {
        val root = runCatching { lenientJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return emptyList()

        val reelObj: JsonObject? = root["reels"]?.jsonObject?.let { reelsMap ->
            reelsMap["highlight:$highlightId"]?.jsonObject
                ?: reelsMap.values.firstOrNull()?.jsonObject
        } ?: root["reels_media"]?.jsonArray?.firstOrNull()?.jsonObject

        val items = reelObj?.get("items")?.jsonArray ?: return emptyList()
        val reelTitle = reelObj["title"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() }
        val reelOwner = reelObj["user"]?.jsonObject?.get("username")?.jsonPrimitive?.content?.trim()

        val candidates = mutableListOf<MediaCandidate>()
        items.forEachIndexed { idx, el ->
            val itemObj = runCatching { el.jsonObject }.getOrNull() ?: return@forEachIndexed
            val creator = itemObj["user"]?.jsonObject?.get("username")?.jsonPrimitive?.content?.trim()
                ?: reelOwner
            val caption = itemObj["caption"]?.jsonObject?.get("text")?.jsonPrimitive?.content?.trim()
                ?: reelTitle
            val candidate = extractSingleV1Slide(
                slideObj = itemObj,
                shortcode = highlightId,
                slideIndex = candidates.size,
                caption = caption,
                creatorHandle = creator,
                sourceUrl = sourceUrl
            )
            if (candidate != null) {
                candidates.add(candidate)
            }
        }
        return candidates
    }

    /**
     * Scans Instagram `/embed/captioned/` or post HTML for embedded JSON structures
     * (`edge_sidecar_to_children`, `carousel_media`, `shortcode_media`, `gql_data`)
     * — including JS-escaped string literals like `\"edge_sidecar_to_children\"` —
     * and extracts every carousel slide in exact order without thumbnail/avatar duplicates.
     */
    fun extractCarouselFromHtml(
        html: String,
        shortcode: String,
        sourceUrl: String
    ): List<MediaCandidate> {
        if (html.isBlank()) return emptyList()

        // Preserve escaped quotes inside captions (\\\" -> \") while unescaping structural JS quotes (\" -> ")
        val innerQuoteToken = "\uE001"
        val singleUnescaped = html
            .replace("\\\\\\\"", innerQuoteToken)
            .replace("\\\"", "\"")
            .replace(innerQuoteToken, "\\\"")
            .replace("\\\\/", "/")
            .replace("\\/", "/")
            .replace("\\\\u0026", "&")
            .replace("\\u0026", "&")

        // Also keep double-escaped normalization fallback for doubly-encoded script blobs
        val doubleUnescaped = html
            .replace("\\\\\"", "\"")
            .replace("\\\"", "\"")
            .replace("\\\\/", "/")
            .replace("\\/", "/")
            .replace("\\\\u0026", "&")
            .replace("\\u0026", "&")

        val anchors = listOf(
            "\"shortcode_media\":",
            "\"xdt_shortcode_media\":",
            "\"edge_sidecar_to_children\":",
            "\"carousel_media\":"
        )

        val candidateSources = listOf(html, singleUnescaped, doubleUnescaped)
        for (source in candidateSources) {
            for (anchor in anchors) {
                var searchFrom = 0
                while (true) {
                    val idx = source.indexOf(anchor, startIndex = searchFrom)
                    if (idx < 0) break
                    searchFrom = idx + anchor.length

                    val valueStart = source.indexOfAny(charArrayOf('{', '['), startIndex = idx + anchor.length)
                    if (valueStart < 0 || valueStart - (idx + anchor.length) > 12) continue

                    val balanced = extractBalancedJsonFragment(source, valueStart) ?: continue
                    val wrapped = when {
                        anchor.contains("carousel_media") -> """{"carousel_media":$balanced}"""
                        anchor.contains("edge_sidecar_to_children") -> """{"edge_sidecar_to_children":$balanced}"""
                        else -> balanced
                    }
                    val parsed = parseCarouselOrPostJson(wrapped, shortcode, sourceUrl)
                    if (parsed.size > 1) {
                        return parsed
                    }
                }
            }
        }

        // Single-item JSON fallback (if embed contains a single shortcode_media JSON)
        for (source in candidateSources) {
            for (anchor in listOf("\"shortcode_media\":", "\"xdt_shortcode_media\":")) {
                val idx = source.indexOf(anchor)
                if (idx < 0) continue
                val valueStart = source.indexOf('{', startIndex = idx + anchor.length)
                if (valueStart < 0 || valueStart - (idx + anchor.length) > 12) continue
                val balanced = extractBalancedJsonFragment(source, valueStart) ?: continue
                val parsed = parseCarouselOrPostJson(balanced, shortcode, sourceUrl)
                if (parsed.isNotEmpty()) return parsed
            }
        }

        return emptyList()
    }

    /**
     * Filters out Instagram UI sprites, profile avatars (`s150x150`), and static assets.
     */
    fun isJunkInstagramUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("static.cdninstagram.com/rsrc.php") ||
            lower.contains("/s150x150/") ||
            lower.contains("/s320x320/") ||
            lower.contains("t51.2885-19") // Instagram profile picture CDN bucket
    }

    /**
     * Deduplicates image URLs that point to the same CDN file at different query params/resolutions.
     */
    fun assetDedupeKey(url: String): String {
        val path = url.substringBefore("?").substringAfterLast("/")
        return path.ifBlank { url }
    }

    private fun parseV1MediaItem(
        itemObj: JsonObject,
        shortcode: String,
        sourceUrl: String
    ): List<MediaCandidate> {
        val creator = itemObj["user"]?.jsonObject?.get("username")?.jsonPrimitive?.content?.trim()
        val caption = itemObj["caption"]?.jsonObject?.get("text")?.jsonPrimitive?.content?.trim()

        val carouselArray = itemObj["carousel_media"]?.jsonArray
        if (carouselArray != null && carouselArray.isNotEmpty()) {
            val slides = mutableListOf<MediaCandidate>()
            carouselArray.forEach { el ->
                val slideObj = runCatching { el.jsonObject }.getOrNull() ?: return@forEach
                val candidate = extractSingleV1Slide(
                    slideObj = slideObj,
                    shortcode = shortcode,
                    slideIndex = slides.size,
                    caption = caption,
                    creatorHandle = creator,
                    sourceUrl = sourceUrl
                )
                if (candidate != null) slides.add(candidate)
            }
            if (slides.isNotEmpty()) return slides
        }

        val single = extractSingleV1Slide(
            slideObj = itemObj,
            shortcode = shortcode,
            slideIndex = 0,
            caption = caption,
            creatorHandle = creator,
            sourceUrl = sourceUrl
        )
        return listOfNotNull(single)
    }

    private fun extractSingleV1Slide(
        slideObj: JsonObject,
        shortcode: String,
        slideIndex: Int,
        caption: String?,
        creatorHandle: String?,
        sourceUrl: String
    ): MediaCandidate? {
        val bestVideo = pickHighestResFromArray(slideObj["video_versions"]?.jsonArray)
        val bestImage = pickHighestResFromArray(
            slideObj["image_versions2"]?.jsonObject?.get("candidates")?.jsonArray
        ) ?: slideObj["display_url"]?.jsonPrimitive?.content
            ?.let { cleanUrl(it) }
            ?.takeIf { it.startsWith("http") }
            ?.let { Triple(it, null, null) }

        return when {
            bestVideo != null -> MediaCandidate(
                shortcode = shortcode,
                slideIndex = slideIndex,
                mediaType = MediaType.VIDEO,
                downloadUrl = bestVideo.first,
                thumbnailUrl = bestImage?.first,
                width = bestVideo.second,
                height = bestVideo.third,
                caption = caption,
                creatorHandle = creatorHandle,
                platform = Platform.INSTAGRAM,
                sourceUrl = sourceUrl
            )
            bestImage != null && !isJunkInstagramUrl(bestImage.first) -> MediaCandidate(
                shortcode = shortcode,
                slideIndex = slideIndex,
                mediaType = MediaType.IMAGE,
                downloadUrl = bestImage.first,
                thumbnailUrl = bestImage.first,
                width = bestImage.second,
                height = bestImage.third,
                caption = caption,
                creatorHandle = creatorHandle,
                platform = Platform.INSTAGRAM,
                sourceUrl = sourceUrl
            )
            else -> null
        }
    }

    private fun parseGraphqlShortcodeMedia(
        mediaObj: JsonObject,
        shortcode: String,
        sourceUrl: String
    ): List<MediaCandidate> {
        val creator = mediaObj["owner"]?.jsonObject?.get("username")?.jsonPrimitive?.content?.trim()
        val caption = mediaObj["edge_media_to_caption"]?.jsonObject
            ?.get("edges")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("node")?.jsonObject?.get("text")?.jsonPrimitive?.content?.trim()

        val sidecarEdges = mediaObj["edge_sidecar_to_children"]?.jsonObject?.get("edges")?.jsonArray
        if (sidecarEdges != null && sidecarEdges.isNotEmpty()) {
            val slides = mutableListOf<MediaCandidate>()
            sidecarEdges.forEach { el ->
                val node = runCatching { el.jsonObject["node"]?.jsonObject }.getOrNull() ?: return@forEach
                val candidate = extractSingleGraphqlNode(
                    node = node,
                    shortcode = shortcode,
                    slideIndex = slides.size,
                    caption = caption,
                    creatorHandle = creator,
                    sourceUrl = sourceUrl
                )
                if (candidate != null) slides.add(candidate)
            }
            if (slides.isNotEmpty()) return slides
        }

        val single = extractSingleGraphqlNode(
            node = mediaObj,
            shortcode = shortcode,
            slideIndex = 0,
            caption = caption,
            creatorHandle = creator,
            sourceUrl = sourceUrl
        )
        return listOfNotNull(single)
    }

    private fun extractSingleGraphqlNode(
        node: JsonObject,
        shortcode: String,
        slideIndex: Int,
        caption: String?,
        creatorHandle: String?,
        sourceUrl: String
    ): MediaCandidate? {
        val videoUrl = node["video_url"]?.jsonPrimitive?.content?.let { cleanUrl(it) }
            ?.takeIf { it.startsWith("http") && !isJunkInstagramUrl(it) }
            ?: pickHighestResFromArray(node["video_versions"]?.jsonArray)?.first

        val bestDisplayRes = node["display_resources"]?.jsonArray
            ?.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            ?.maxByOrNull { it["config_width"]?.jsonPrimitive?.intOrNull ?: 0 }
            ?.get("src")?.jsonPrimitive?.content?.let { cleanUrl(it) }

        val imageUrl = (bestDisplayRes
            ?: node["display_url"]?.jsonPrimitive?.content?.let { cleanUrl(it) }
            ?: pickHighestResFromArray(node["image_versions2"]?.jsonObject?.get("candidates")?.jsonArray)?.first)
            ?.takeIf { it.startsWith("http") && !isJunkInstagramUrl(it) }

        val isVideo = node["is_video"]?.jsonPrimitive?.booleanOrNull == true || videoUrl != null
        val dims = node["dimensions"]?.jsonObject
        val w = dims?.get("width")?.jsonPrimitive?.intOrNull
        val h = dims?.get("height")?.jsonPrimitive?.intOrNull

        return when {
            isVideo && videoUrl != null -> MediaCandidate(
                shortcode = shortcode,
                slideIndex = slideIndex,
                mediaType = MediaType.VIDEO,
                downloadUrl = videoUrl,
                thumbnailUrl = imageUrl,
                width = w,
                height = h,
                caption = caption,
                creatorHandle = creatorHandle,
                platform = Platform.INSTAGRAM,
                sourceUrl = sourceUrl
            )
            imageUrl != null -> MediaCandidate(
                shortcode = shortcode,
                slideIndex = slideIndex,
                mediaType = MediaType.IMAGE,
                downloadUrl = imageUrl,
                thumbnailUrl = imageUrl,
                width = w,
                height = h,
                caption = caption,
                creatorHandle = creatorHandle,
                platform = Platform.INSTAGRAM,
                sourceUrl = sourceUrl
            )
            else -> null
        }
    }

    private fun pickHighestResFromArray(array: JsonArray?): Triple<String, Int?, Int?>? {
        if (array == null || array.isEmpty()) return null
        val parsed = array.mapNotNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.content?.let { cleanUrl(it) }
                ?.takeIf { it.startsWith("http") && !isJunkInstagramUrl(it) }
                ?: return@mapNotNull null
            val w = obj["width"]?.jsonPrimitive?.intOrNull
            val h = obj["height"]?.jsonPrimitive?.intOrNull
            Triple(url, w, h)
        }
        return parsed.maxByOrNull { (it.second ?: 0) * (it.third ?: 1) } ?: parsed.firstOrNull()
    }

    private fun cleanUrl(url: String): String {
        return url
            .replace("\\\\/", "/")
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\\\u0026", "&")
            .replace("&amp;", "&")
            .trim()
    }

    private fun extractBalancedJsonFragment(text: String, startIndex: Int): String? {
        if (startIndex !in text.indices) return null
        val openChar = text[startIndex]
        val closeChar = when (openChar) {
            '{' -> '}'
            '[' -> ']'
            else -> return null
        }
        var depth = 0
        var inString = false
        var escaped = false
        val maxEnd = minOf(text.length, startIndex + 300_000)
        for (i in startIndex until maxEnd) {
            val c = text[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    inString = false
                }
            } else {
                when (c) {
                    '"' -> inString = true
                    openChar -> depth++
                    closeChar -> {
                        depth--
                        if (depth == 0) {
                            return text.substring(startIndex, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }
}
