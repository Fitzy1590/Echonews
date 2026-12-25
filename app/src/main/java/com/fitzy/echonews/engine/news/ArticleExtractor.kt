package com.fitzy.echonews.engine.news

import com.fitzy.echonews.engine.text.ArticleSanitizer
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Entities

enum class FallbackReason { PAYWALL, TOO_SHORT, SCRIPT_REQUIRED }
sealed interface Extraction {
    data class Ok(val title: String, val byline: String?, val html: String, val text: String) : Extraction
    data class NeedsFullWeb(val reason: FallbackReason) : Extraction
}

/** Pure paragraph-based extractor. Thresholds are tunable and not yet validated on real pages. */
object ArticleExtractor {
    private const val MIN_CHARS = 200
    private const val PAYWALL_MAX_CHARS = 800
    private val paywallFlag = Regex("\"isAccessibleForFree\"\\s*:\\s*(false|\"false\")", RegexOption.IGNORE_CASE)
    private val scriptWall = Regex("enable javascript|javascript (is )?(required|disabled)", RegexOption.IGNORE_CASE)

    fun extract(html: String, baseUrl: String = ""): Extraction {
        val doc = Jsoup.parse(html, baseUrl)
        val paywalled = paywallFlag.containsMatchIn(html)
        val needsJs = doc.select("noscript").any { scriptWall.containsMatchIn(it.text() + it.html()) }
        val title = doc.select("meta[property=og:title]").attr("content").ifBlank { doc.selectFirst("h1")?.text() ?: doc.title() }
        val byline = doc.select("meta[name=author]").attr("content").ifBlank { doc.selectFirst("[rel=author]")?.text() ?: "" }.ifBlank { null }
        val lead = doc.select("meta[property=og:image]").attr("abs:content")
        ArticleSanitizer.stripJunk(doc)
        val root = doc.selectFirst("[itemprop=articleBody]") ?: doc.selectFirst("article") ?: doc.selectFirst("main") ?: doc.body()
        val blocks = blocks(root)
        val text = blocks.filter { it.first != "img" }.joinToString("\n") { (tag, t) -> if (tag == "p" || t.last() in ".!?:\"\u201D") t else "$t." }
        if (text.length < MIN_CHARS) return Extraction.NeedsFullWeb(
            if (needsJs) FallbackReason.SCRIPT_REQUIRED else if (paywalled) FallbackReason.PAYWALL else FallbackReason.TOO_SHORT)
        if (paywalled && text.length < PAYWALL_MAX_CHARS) return Extraction.NeedsFullWeb(FallbackReason.PAYWALL)
        val hero = if (blocks.none { it.first == "img" } && usableImage(lead)) listOf("img" to lead) else emptyList()
        val clean = "<h1>${Entities.escape(title)}</h1>" + render(hero + blocks)
        return Extraction.Ok(title, byline, clean, text)
    }

    private const val BLOCKS = "h2,h3,h4,p,li,blockquote"
    private val decoration = Regex("logo|avatar|icon|sprite|pixel|spacer|placeholder|\\.svg|\\.gif", RegexOption.IGNORE_CASE)

    private fun usableImage(url: String) = url.startsWith("https://") && !decoration.containsMatchIn(url.substringBefore('?')) &&
        !AdBlocker.isBlocked(runCatching { java.net.URI(url).host }.getOrNull())

    /** The real address of an article image (lazy-load attributes first), or null for icons, pixels and ads. */
    private fun imageUrl(e: Element): String? {
        if (listOf("width", "height").any { (e.attr(it).toIntOrNull() ?: 999) < 100 }) return null
        return listOf("data-src", "data-original", "src").map { e.absUrl(it) }.firstOrNull { usableImage(it) }
    }

    /** Outermost readable blocks in document order, as (tag, text); nested blocks are not repeated. */
    private fun blocks(root: Element): List<Pair<String, String>> = root.select("$BLOCKS,img")
        .filter { e -> e.tagName() == "img" || e.parents().takeWhile { it !== root }.none { it.`is`(BLOCKS) } }
        .map { it.tagName() to if (it.tagName() == "img") imageUrl(it).orEmpty() else ArticleSanitizer.sanitizeText(it.text().trim()).replace('\n', ' ') }
        .filter { it.second.isNotEmpty() }
        .distinctBy { if (it.first == "img") it.second else Any() }

    private fun render(blocks: List<Pair<String, String>>): String = buildString {
        var list = false
        for ((tag, t) in blocks) {
            if (list != (tag == "li")) { append(if (list) "</ul>" else "<ul>"); list = !list }
            if (tag == "img") append("<img src=\"").append(Entities.escape(t)).append("\" alt=\"\">")
            else append("<$tag>").append(Entities.escape(t)).append("</$tag>")
        }
        if (list) append("</ul>")
    }
}
