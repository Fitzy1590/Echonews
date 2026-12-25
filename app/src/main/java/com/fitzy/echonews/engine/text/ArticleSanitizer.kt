package com.fitzy.echonews.engine.text

import org.jsoup.Jsoup

/** Pure, deterministic. Order: DOM strip -> line strip -> speech normalization (ARCHITECTURE §4). */
object ArticleSanitizer {
    internal val junkSelector = listOf(
        "script", "style", "noscript", "figcaption", "aside", "form", "nav", "footer", "iframe", "button",
    ).plus(listOf("cookie", "consent", "gdpr", "share", "social", "sponsor", "promo", "newsletter", "related")
        .flatMap { listOf("[class*=$it]", "[id*=$it]") }).joinToString(",")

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
        "million" to "million", "billion" to "billion", "trillion" to "trillion")
    private val moneyMag = Regex("\\$(\\d[\\d,]*(?:\\.\\d+)?)[ ]?(K|M|B|T|million|billion|trillion)(?![A-Za-z])", RegexOption.IGNORE_CASE)
    private val moneyPlain = Regex("\\$(\\d[\\d,]*(?:\\.\\d+)?)")

    fun sanitizeHtml(html: String): String {
        val doc = Jsoup.parse(html)
        doc.select(junkSelector).remove()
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
        s = moneyMag.replace(s) { "${it.groupValues[1]} ${magnitude.getValue(it.groupValues[2].lowercase())} dollars" }
        s = moneyPlain.replace(s) { m -> m.groupValues[1].let { "$it ${if (it == "1") "dollar" else "dollars"}" } }
        s = s.replace(Regex("[ ]?%"), " percent").replace(Regex("[ ]*&[ ]*"), " and ")
        return s.lineSequence().joinToString("\n") { it.replace(Regex("[ \\t]+"), " ").trim() }
    }
}
