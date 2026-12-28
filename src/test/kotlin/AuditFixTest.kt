import com.fitzy.echonews.engine.news.*
import com.fitzy.echonews.engine.text.ArticleSanitizer
import java.io.ByteArrayInputStream
import kotlin.test.*

class AuditFixTest {
    private fun item(g: String, at: Long = 0) = FeedItem(g, g, "https://x/$g", at, null, "")
    private val long = "This paragraph is long enough to count as ordinary article prose for the extractor. ".repeat(2).trim()

    @Test fun keepsHeadingsListsQuotesAndShortParagraphs() { // F2-AC2
        val h = """<html><body><article><p>$long</p><h2>What happens next</h2><p>He resigned on Monday.</p>
            <ul><li>Rates stay flat</li><li><p>Bonds rally</p></li></ul><blockquote><p>We can wait.</p></blockquote>
            <p>$long</p></article></body></html>"""
        val ok = assertIs<Extraction.Ok>(ArticleExtractor.extract(h))
        assertEquals(listOf(long, "What happens next.", "He resigned on Monday.", "Rates stay flat.", "Bonds rally.", "We can wait.", long), ok.text.lines())
        assertTrue(ok.html.contains("<h2>What happens next</h2>"))
        assertTrue(ok.html.contains("<ul><li>Rates stay flat</li><li>Bonds rally</li></ul>"))
        assertTrue(ok.html.contains("<blockquote>We can wait.</blockquote>"))
    }
    @Test fun keepsArticleWrapperWhoseClassLooksLikeJunk() { // F3-AC6
        val h = """<html><body><div class="has-share-tools"><article><p>$long</p><p>$long</p><p>$long</p></article></div>
            <div class="related">Other story</div></body></html>"""
        assertIs<Extraction.Ok>(ArticleExtractor.extract(h))
        val speech = ArticleSanitizer.sanitizeHtml(h)
        assertTrue(speech.contains("ordinary article prose")); assertFalse(speech.contains("Other story"))
    }
    @Test fun cappedReadRejectsOversizeWithoutDeclaredLength() { // F1-AC7
        assertEquals("abc", readCapped(ByteArrayInputStream("abc".toByteArray()), 3).decodeToString())
        assertFails { readCapped(ByteArrayInputStream("abcd".toByteArray()), 3) }
    }
    @Test fun failedRefreshKeepsShownItems() { // F1-AC3
        val old = listOf(item("a", 1))
        val failed = Result.failure<List<FeedItem>>(RuntimeException("offline"))
        assertEquals(old, mergeRefresh(old, listOf(failed)))
        assertEquals(listOf("b", "a"), mergeRefresh(old, listOf(failed, Result.success(listOf(item("b", 2))))).map { it.guid })
        assertEquals(listOf("b"), mergeRefresh(old, listOf(Result.success(listOf(item("b", 2))))).map { it.guid })
    }
}
