package com.cleansaver.app.util

/**
 * Pure helper converting browser `CookieManager.getCookie(url)` headers into standard
 * Netscape HTTP Cookie File format (`cookies.txt`) consumed by `yt-dlp --cookies`.
 */
object NetscapeCookieFormatter {

    data class CookieSiteTarget(
        val id: String,
        val label: String,
        val loginUrl: String,
        val cookieDomains: List<String>
    )

    val SUPPORTED_SITES: List<CookieSiteTarget> = listOf(
        CookieSiteTarget(
            id = "youtube",
            label = "YouTube",
            loginUrl = "https://m.youtube.com/signin",
            cookieDomains = listOf("https://www.youtube.com", "https://youtube.com", "https://accounts.google.com")
        ),
        CookieSiteTarget(
            id = "instagram",
            label = "Instagram",
            loginUrl = "https://www.instagram.com/accounts/login/",
            cookieDomains = listOf("https://www.instagram.com", "https://instagram.com")
        ),
        CookieSiteTarget(
            id = "x",
            label = "X / Twitter",
            loginUrl = "https://x.com/i/flow/login",
            cookieDomains = listOf("https://x.com", "https://twitter.com")
        ),
        CookieSiteTarget(
            id = "tiktok",
            label = "TikTok",
            loginUrl = "https://www.tiktok.com/login",
            cookieDomains = listOf("https://www.tiktok.com", "https://tiktok.com")
        ),
        CookieSiteTarget(
            id = "reddit",
            label = "Reddit",
            loginUrl = "https://www.reddit.com/login/",
            cookieDomains = listOf("https://www.reddit.com", "https://reddit.com")
        )
    )

    /**
     * Converts a map of `(domainUrl -> "k1=v1; k2=v2")` into a Netscape `cookies.txt` payload.
     */
    fun formatToNetscape(
        domainCookiePairs: List<Pair<String, String>>,
        expiryEpochSec: Long = (System.currentTimeMillis() / 1000L) + 365L * 24L * 3600L
    ): String {
        val sb = StringBuilder()
        sb.appendLine("# Netscape HTTP Cookie File")
        sb.appendLine("# Generated locally on-device by Stow")
        val seenKeys = LinkedHashSet<String>()

        domainCookiePairs.forEach { (urlOrHost, rawHeader) ->
            if (rawHeader.isBlank()) return@forEach
            val host = extractCookieDomain(urlOrHost)
            rawHeader.split(";").forEach { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) return@forEach
                val name = part.substring(0, idx).trim()
                val value = part.substring(idx + 1).trim()
                if (name.isBlank() || value.isBlank()) return@forEach
                val dedupeKey = "$host|$name"
                if (seenKeys.add(dedupeKey)) {
                    // domain  includeSubdomains  path  secure  expiration  name  value
                    sb.appendLine("$host\tTRUE\t/\tTRUE\t$expiryEpochSec\t$name\t$value")
                }
            }
        }
        return if (seenKeys.isEmpty()) "" else sb.toString().trim()
    }

    /**
     * Merges newly generated Netscape cookies with any existing local `cookies.txt` content
     * so signing into Instagram does not wipe existing YouTube cookies.
     */
    fun mergeNetscapeFiles(existing: String, incoming: String): String {
        if (existing.isBlank()) return incoming.trim()
        if (incoming.isBlank()) return existing.trim()

        val rowsByKey = LinkedHashMap<String, String>()
        fun ingest(text: String) {
            text.lineSequence().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isBlank() || line.startsWith("#")) return@forEach
                val cols = line.split('\t')
                if (cols.size >= 7) {
                    val key = "${cols[0]}|${cols[5]}"
                    rowsByKey[key] = line
                }
            }
        }
        ingest(existing)
        ingest(incoming)

        if (rowsByKey.isEmpty()) return incoming.trim()
        return buildString {
            appendLine("# Netscape HTTP Cookie File")
            appendLine("# Managed locally on-device by Stow")
            rowsByKey.values.forEach { appendLine(it) }
        }.trim()
    }

    /**
     * Extracts a standard HTTP `Cookie` header (`k1=v1; k2=v2`) plus optional `csrftoken` value
     * for [targetDomain] (e.g. `"instagram.com"`) from a Netscape `cookies.txt` file.
     */
    fun extractCookieHeaderForDomain(netscapeText: String, targetDomain: String): Pair<String, String?>? {
        if (netscapeText.isBlank()) return null
        val needle = targetDomain.removePrefix(".").lowercase()
        val cookies = LinkedHashMap<String, String>()
        netscapeText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isBlank() || line.startsWith("#")) return@forEach
            val cols = line.split('\t')
            if (cols.size >= 7) {
                val domain = cols[0].trim().removePrefix(".").lowercase()
                if (domain == needle || domain.endsWith(".$needle")) {
                    val name = cols[5].trim()
                    val value = cols[6].trim()
                    if (name.isNotBlank() && value.isNotBlank()) {
                        cookies[name] = value
                    }
                }
            }
        }
        if (cookies.isEmpty()) return null
        val header = cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        val csrf = cookies["csrftoken"]
        return header to csrf
    }

    internal fun extractCookieDomain(urlOrHost: String): String {
        val stripped = urlOrHost
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
            .removePrefix("www.")
            .removePrefix("m.")
            .trim()
            .lowercase()
        return if (stripped.startsWith(".")) stripped else ".$stripped"
    }
}
