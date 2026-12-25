import com.fitzy.echonews.engine.text.ArticleSanitizer as S
import kotlin.test.*

class ArticleSanitizerTest {
    @Test fun acronyms() { // F3-AC3
        assertEquals("The United States and United Kingdom agreed.", S.normalizeSpeech("The U.S. and U.K. agreed."))
        assertEquals("European Union rules", S.normalizeSpeech("E.U. rules"))
    }
    @Test fun currency() { // F3-AC4
        assertEquals("50 million dollars", S.normalizeSpeech("\$50M"))
        assertEquals("1.2 billion dollars", S.normalizeSpeech("\$1.2B"))
        assertEquals("50 dollars", S.normalizeSpeech("\$50"))
        assertEquals("3 thousand dollars", S.normalizeSpeech("\$3K"))
    }
    @Test fun symbols() { // F3-AC5
        assertEquals("grew 5 percent", S.normalizeSpeech("grew 5%"))
        assertEquals("Tom and Jerry", S.normalizeSpeech("Tom & Jerry"))
    }
    @Test fun bareUsNotExpanded() = assertEquals("tell US now", S.normalizeSpeech("tell US now"))
    @Test fun stripsBoilerplateLines() { // F3-AC1, F3-AC2
        val raw = listOf(
            "We use cookies to improve your experience. Accept all",
            "Advertisement", "Sponsored content",
            "Share on X", "Follow us on Facebook",
            "Photo: Getty Images", "(AP Photo/Jane Roe)",
            "Rates were held steady on Thursday.",
            "Jane Roe is a reporter at The Daily.",
        ).joinToString("\n")
        assertEquals("Rates were held steady on Thursday.", S.sanitizeText(raw))
    }
    @Test fun keepsLegitSentencesResemblingBoilerplate() { // F3-AC6
        val t = "Critics said the cookies recipe was shared widely, and the sponsored bill passed."
        assertEquals(t, S.sanitizeText(t))
    }
    @Test fun domStrip() { // F3-AC1/2 at DOM level
        val html = """<article><div class="cookie-banner">We value your privacy</div>
            <p>Markets rose 2% today.</p><figure><img src="a.jpg"><figcaption>A trader. Reuters</figcaption></figure>
            <div class="share-bar">Share this</div><aside>Related: other story</aside><p>Second paragraph.</p></article>"""
        assertEquals("Markets rose 2 percent today.\nSecond paragraph.", S.sanitizeHtml(html))
    }
    @Test fun deterministic() { // F3-AC7
        val h = "<p>The U.S. spent \$5M.</p>"
        assertEquals(S.sanitizeHtml(h), S.sanitizeHtml(h))
    }
}
