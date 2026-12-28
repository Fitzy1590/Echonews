package com.fitzy.echonews.engine.news

import org.jsoup.Jsoup

/** Google News titles end with " - <Source>". */
fun cleanGoogleTitle(title: String, source: String?): String {
    val t = title.trim()
    if (source != null && t.endsWith(" - $source")) return t.removeSuffix(" - $source").trim()
    val i = t.lastIndexOf(" - ")
    return if (source == null && i > 0) t.substring(0, i).trim() else t
}

/** https feed URLs advertised via <link rel="alternate" type="application/(rss|atom)+xml">. */
fun discoverFeedUrls(homepageHtml: String, baseUrl: String): List<String> =
    Jsoup.parse(homepageHtml, baseUrl).select("link[href]").filter {
        it.attr("rel").lowercase().split(' ').contains("alternate") && Regex("(rss|atom)\\+xml", RegexOption.IGNORE_CASE).containsMatchIn(it.attr("type"))
    }.map { it.absUrl("href") }.filter { it.startsWith("https://") }.distinct()

private fun tokens(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}\\s]"), " ").split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet()

/** Best candidate whose title token-set Jaccard similarity is >= 0.85; titles under 3 tokens are never matched. */
fun matchByTitle(googleTitle: String, candidates: List<FeedItem>): FeedItem? {
    val a = tokens(googleTitle)
    if (a.size < 3) return null
    return candidates.map { it to tokens(it.title).let { b -> (a intersect b).size.toDouble() / (a union b).size } }
        .filter { it.second >= 0.85 }.maxByOrNull { it.second }?.first
}

/** Resolves a Google News item to the publisher's own article URL by finding it in the publisher's RSS (no token decoding). */
class CanonicalUrlResolver(private val fetch: (String) -> String?) {
    var clock: () -> Long = System::currentTimeMillis // replaced in tests
    // Shared by the reader and the player on IO threads; feeds gain stories, so entries expire.
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<FeedItem>>>()

    fun resolve(item: FeedItem): String? = runCatching {
        val home = item.sourceUrl?.takeIf { it.startsWith("https://") } ?: return null
        val items = cache[home]?.takeIf { clock() - it.first < TTL_MS }?.second
            ?: loadFeeds(home).also { if (it.isNotEmpty()) cache[home] = clock() to it }
        matchByTitle(cleanGoogleTitle(item.title, item.sourceName), items)?.link?.takeIf { it.startsWith("https://") }
    }.getOrNull()

    private companion object { const val TTL_MS = 10 * 60_000L }

    private fun loadFeeds(home: String): List<FeedItem> {
        val page = fetch(home) ?: return emptyList()
        return discoverFeedUrls(page, home).take(3).flatMap { url ->
            fetch(url)?.let { runCatching { FeedParser.parse(it).items }.getOrNull() } ?: emptyList()
        }
    }
}

/** The page's own canonical link when it is https and on the same site, without tracking parameters (F7-AC3). */
fun canonicalUrl(html: String, pageUrl: String): String {
    fun site(u: String) = runCatching { java.net.URI(u).host?.removePrefix("www.") }.getOrNull()
    val declared = Jsoup.parse(html, pageUrl).selectFirst("link[rel=canonical]")?.absUrl("href")
    val url = declared?.takeIf { it.startsWith("https://") && site(it) == site(pageUrl) } ?: pageUrl
    val q = url.indexOf('?')
    if (q < 0) return url
    val hash = url.indexOf('#', q).let { if (it < 0) url.length else it }
    val kept = url.substring(q + 1, hash).split('&').filterNot { p ->
        p.startsWith("utm_") || p.substringBefore('=') in setOf("gclid", "fbclid")
    }.joinToString("&")
    return url.substring(0, q) + (if (kept.isEmpty()) "" else "?$kept") + url.substring(hash)
}
