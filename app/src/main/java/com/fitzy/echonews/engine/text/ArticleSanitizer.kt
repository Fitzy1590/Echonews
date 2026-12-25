package com.fitzy.echonews.engine.text

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** Pure, deterministic. Order: DOM strip -> line strip -> speech normalization (ARCHITECTURE §4). */
object ArticleSanitizer {
    private const val junkTags = "script,style,noscript,figcaption,aside,form,nav,footer,iframe,button"
    private val junkNames = listOf("cookie", "consent", "gdpr", "share", "social", "sponsor", "promo", "newsletter", "related")
        .flatMap { listOf("[class*=$it]", "[id*=$it]") }.joinToString(",")

    /** Removes boilerplate, but never a class/id match that holds most of the paragraph text (F3-AC6). */
    internal fun stripJunk(doc: Document) {
        doc.select(junkTags).remove()
        fun prose(e: Element) = e.select("p").sumOf { it.text().length }
        val total = prose(doc.body())
        doc.body().select(junkNames).filter { total == 0 || prose(it) * 2 <= total }.forEach { it.remove() }
    }

    private val lineRules = listOf(
        "(we use|this (web)?site uses) cookies\\b.*", "accept( all)?( cookies)?", ".{0,40}cookie (policy|settings|preferences)",
        "advertisement|ad|sponsored( content)?|paid (content|post)|promoted( content)?",
        "this (article|post) (contains|includes) affiliate links.*",
        "share (on|via|this)\\b.{0,40}", "follow us (on|at)\\b.{0,40}", "(subscribe|sign up) (to|for)\\b.{0,60}",
        "(photo|image|credit)s?:\\s.*", "\\((ap|afp|reuters|getty)\\b[^)]*\\)",
        ".{1,60} is (a|an|the) [\\w\\s,]{0,60}(reporter|correspondent|editor|writer|columnist) (at|for|with)\\b.*",
        "contact .{1,40} at \\S+@\\S+\\.\\S+.*",
    ).map { Regex("^($it)$", RegexOption.IGNORE_CASE) }

    private val acronyms = linkedMapOf("U.S.A." to "United States of America", "U.S." to "United States",
        "U.K." to "United Kingdom", "E.U." to "European Union", "U.N." to "United Nations")
    private val magnitude = mapOf("k" to "thousand", "m" to "million", "b" to "billion", "t" to "trillion",
        "million" to "million", "bn" to "billion", "billion" to "billion", "trillion" to "trillion")
    private val currency = mapOf("$" to "dollar", "£" to "pound", "€" to "euro")
    private val moneyMag = Regex("([$£€])(\\d+(?:,\\d{3})*(?:\\.\\d+)?)[ ]?(K|M|bn|B|T|million|billion|trillion)(?![A-Za-z])", RegexOption.IGNORE_CASE)
    private val moneyPlain = Regex("([$£€])(\\d+(?:,\\d{3})*(?:\\.\\d+)?)")

    fun sanitizeHtml(html: String): String {
        val doc = Jsoup.parse(html)
        stripJunk(doc)
        val blocks = doc.select("p,h1,h2,h3,h4,h5,h6,li").map { it.text() }
        val text = if (blocks.isEmpty()) doc.body().text() else blocks.joinToString("\n")
        return normalizeSpeech(sanitizeText(text))
    }

    fun sanitizeText(text: String): String = text.lineSequence().map { it.trim() }
        .filter { it.isNotEmpty() && lineRules.none { r -> r.matches(it) } }.joinToString("\n")

    fun normalizeSpeech(text: String): String {
        var s = text
        for ((k, v) in acronyms) {
            val e = Regex.escape(k)
            s = s.replace(Regex("(?<![A-Za-z])$e(?=[ \\t]*$)", RegexOption.MULTILINE), "$v.")
            s = s.replace(Regex("(?<![A-Za-z])$e(?![A-Za-z])"), v)
        }
        s = moneyMag.replace(s) { m -> val (sign, n, size) = m.destructured; "$n ${magnitude.getValue(size.lowercase())} ${currency.getValue(sign)}s" }
        s = moneyPlain.replace(s) { m -> val (sign, n) = m.destructured; "$n ${currency.getValue(sign)}${if (n == "1") "" else "s"}" }
        s = s.replace(Regex("[ ]?%"), " percent").replace(Regex("[ ]*&[ ]*"), " and ")
        return s.lineSequence().joinToString("\n") { it.replace(Regex("[ \\t]+"), " ").trim() }
    }
}
