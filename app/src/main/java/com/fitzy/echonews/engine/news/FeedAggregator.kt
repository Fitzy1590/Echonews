package com.fitzy.echonews.engine.news

import org.jsoup.Jsoup
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory

data class FeedItem(
    val guid: String, val title: String, val link: String,
    val publishedAt: Long?, val sourceName: String?, val summary: String,
    val sourceUrl: String? = null,
)
data class ParsedFeed(val title: String, val items: List<FeedItem>)
class FeedParseException(msg: String, cause: Throwable? = null) : Exception(msg, cause)

object FeedParser {
    /** RSS 2.0 + Atom 1.0. Throws only FeedParseException. DOCTYPE is rejected (XXE guard). */
    fun parse(xml: String): ParsedFeed = try {
        if (Regex("<!DOCTYPE", RegexOption.IGNORE_CASE).containsMatchIn(xml)) throw FeedParseException("DOCTYPE not allowed")
        val f = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val root = f.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray())).documentElement
        when (root.localName ?: root.tagName) {
            "rss" -> root.kids("channel").firstOrNull()?.let { ch -> ParsedFeed(ch.text("title"), ch.kids("item").map(::rssItem)) }
                ?: throw FeedParseException("rss without channel")
            "feed" -> ParsedFeed(root.text("title"), root.kids("entry").map(::atomItem))
            else -> throw FeedParseException("unknown root: ${root.tagName}")
        }
    } catch (e: FeedParseException) { throw e } catch (e: Exception) { throw FeedParseException("parse failed: ${e.message}", e) }

    private fun Element.kids(name: String): List<Element> = (0 until childNodes.length).map { childNodes.item(it) }
        .filterIsInstance<Element>().filter { (it.localName ?: it.tagName) == name }
    private fun Element.text(name: String): String = kids(name).firstOrNull()?.textContent?.trim().orEmpty()
    private fun plain(s: String) = Jsoup.parse(s).text()

    private fun rssItem(e: Element): FeedItem {
        val link = e.text("link")
        return FeedItem(e.text("guid").ifEmpty { link }, e.text("title"), link,
            parseDate(e.text("pubDate")), e.text("source").ifEmpty { null }, plain(e.text("description")),
            e.kids("source").firstOrNull()?.getAttribute("url")?.ifEmpty { null })
    }
    private fun atomItem(e: Element): FeedItem {
        val link = e.kids("link").firstOrNull { it.getAttribute("rel").let { r -> r.isEmpty() || r == "alternate" } }?.getAttribute("href").orEmpty()
        return FeedItem(e.text("id").ifEmpty { link }, e.text("title"), link,
            parseDate(e.text("published").ifEmpty { e.text("updated") }), null,
            plain(e.text("summary").ifEmpty { e.text("content") }))
    }
    private fun parseDate(s: String): Long? = if (s.isEmpty()) null else runCatching {
        OffsetDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
    }.recoverCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()
}

fun googleNewsSearchUrl(query: String): String =
    "https://news.google.com/rss/search?q=" + URLEncoder.encode(query, "UTF-8").replace("+", "%20")

/** Keeps existing items; appends incoming items whose guid is new. */
fun mergeItems(existing: List<FeedItem>, incoming: List<FeedItem>): List<FeedItem> {
    val seen = existing.mapTo(HashSet()) { it.guid }
    return existing + incoming.filter { seen.add(it.guid) }
}

data class FeedSource(val title: String, val url: String, val category: String)

object DefaultFeeds {
    const val LOCALE = "&hl=en-US&gl=US&ceid=US:en"
    val categories = listOf("Top Stories", "Tech", "World", "Finance", "Science", "Custom")
    val all = listOf(
        FeedSource("Top Stories", "https://news.google.com/rss?hl=en-US&gl=US&ceid=US:en", "Top Stories"),
        FeedSource("Tech", googleNewsSearchUrl("technology") + LOCALE, "Tech"),
        FeedSource("World", googleNewsSearchUrl("world news") + LOCALE, "World"),
        FeedSource("Finance", googleNewsSearchUrl("finance") + LOCALE, "Finance"),
        FeedSource("Science", googleNewsSearchUrl("science") + LOCALE, "Science"),
    )
}

/** https URL -> itself; any other non-blank text -> Google News search query feed. */
fun customFeedUrl(input: String): String? {
    val t = input.trim()
    return when {
        t.isEmpty() -> null
        t.startsWith("https://") -> t
        t.startsWith("http://") -> null
        else -> googleNewsSearchUrl(t) + DefaultFeeds.LOCALE
    }
}

class FeedAggregator(private val fetch: (String) -> String) {
    fun load(url: String): Result<List<FeedItem>> = runCatching {
        mergeItems(emptyList(), FeedParser.parse(fetch(url)).items).sortedByDescending { it.publishedAt ?: 0L }
    }
}

/** Reads at most [max] bytes and fails beyond that, whether or not a length was declared (F1-AC7). */
fun readCapped(input: java.io.InputStream, max: Long): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (true) {
        val n = input.read(buf)
        if (n < 0) return out.toByteArray()
        check(out.size() + n <= max) { "Response too large" }
        out.write(buf, 0, n)
    }
}

/** New items; a source that failed keeps what was already shown (F1-AC3). */
fun mergeRefresh(previous: List<FeedItem>?, results: List<Result<List<FeedItem>>>): List<FeedItem> {
    val kept = if (results.any { it.isFailure }) previous.orEmpty() else emptyList()
    return (results.flatMap { it.getOrDefault(emptyList()) } + kept).distinctBy { it.guid }.sortedByDescending { it.publishedAt ?: 0L }
}
