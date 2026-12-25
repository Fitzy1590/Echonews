package com.fitzy.echonews.engine.news

import com.fitzy.echonews.engine.text.ArticleSanitizer
import org.jsoup.Jsoup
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

    fun extract(html: String): Extraction {
        val doc = Jsoup.parse(html)
        val paywalled = paywallFlag.containsMatchIn(html)
        val needsJs = doc.select("noscript").any { scriptWall.containsMatchIn(it.text() + it.html()) }
        val title = doc.select("meta[property=og:title]").attr("content").ifBlank { doc.selectFirst("h1")?.text() ?: doc.title() }
        val byline = doc.select("meta[name=author]").attr("content").ifBlank { doc.selectFirst("[rel=author]")?.text() ?: "" }.ifBlank { null }
        doc.select(ArticleSanitizer.junkSelector).remove()
        val root = doc.selectFirst("[itemprop=articleBody]") ?: doc.selectFirst("article") ?: doc.selectFirst("main") ?: doc.body()
        val paras = root.select("p").map { ArticleSanitizer.sanitizeText(it.text().trim()) }.filter { it.length >= 40 }
        val text = paras.joinToString("\n")
        if (text.length < MIN_CHARS) return Extraction.NeedsFullWeb(
            if (needsJs) FallbackReason.SCRIPT_REQUIRED else if (paywalled) FallbackReason.PAYWALL else FallbackReason.TOO_SHORT)
        if (paywalled && text.length < PAYWALL_MAX_CHARS) return Extraction.NeedsFullWeb(FallbackReason.PAYWALL)
        val clean = "<h1>${Entities.escape(title)}</h1>" + paras.joinToString("") { "<p>${Entities.escape(it)}</p>" }
        return Extraction.Ok(title, byline, clean, text)
    }
}
