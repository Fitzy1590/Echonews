import com.fitzy.echonews.engine.news.*
import kotlin.test.*

// SYNTHETIC publisher HTML. Thresholds (200 / 800 chars) are tunable and unvalidated on real pages.
class ArticleExtractorTest {
    private fun para(n: Int) = "Sentence number $n of the story has enough words to count as a real paragraph. ".repeat(2).trim()
    private fun page(body: String, head: String = "") = "<html><head><title>T</title>$head</head><body>$body</body></html>"

    @Test fun extractsCleanArticle() { // F2-AC1
        val h = page("""<div class="cookie-banner">We value your privacy and cookies</div><article><h1>Big Headline</h1>
            <p>${para(1)}</p><p>${para(2)}</p><p>Share this</p><p>${para(3)}</p><script>alert(1)</script></article>""",
            """<meta property="og:title" content="Big Headline"><meta name="author" content="Jane Roe">""")
        val ok = assertIs<Extraction.Ok>(ArticleExtractor.extract(h))
        assertEquals("Big Headline", ok.title); assertEquals("Jane Roe", ok.byline)
        assertTrue(ok.text.contains(para(1)) && ok.text.contains(para(3)))
        assertFalse(ok.text.contains("privacy") || ok.text.contains("Share this"))
        assertFalse(ok.html.contains("<script") || ok.html.contains("alert"))
    }
    @Test fun tooShortFallsBack() { // F2-AC3
        assertEquals(Extraction.NeedsFullWeb(FallbackReason.TOO_SHORT), ArticleExtractor.extract(page("<article><p>Short teaser only for this page.</p></article>")))
    }
    @Test fun scriptBarrier() { // F2-AC5
        val h = page("""<noscript>Please enable JavaScript to continue</noscript><div id="root"></div>""")
        assertEquals(Extraction.NeedsFullWeb(FallbackReason.SCRIPT_REQUIRED), ArticleExtractor.extract(h))
    }
    private val paywallLd = """<script type="application/ld+json">{"@type":"NewsArticle","isAccessibleForFree":false}</script>"""
    @Test fun paywalledTeaser() { // F2-AC5
        val h = page("<article><p>${para(1)}</p><p>${para(2)}</p></article>", paywallLd)
        assertEquals(Extraction.NeedsFullWeb(FallbackReason.PAYWALL), ArticleExtractor.extract(h))
    }
    @Test fun flaggedButFullTextIsKept() {
        val h = page("<article>" + (1..12).joinToString("") { "<p>${para(it)}</p>" } + "</article>", paywallLd)
        assertIs<Extraction.Ok>(ArticleExtractor.extract(h))
    }
}
