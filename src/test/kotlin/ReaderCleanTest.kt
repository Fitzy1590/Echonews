import com.fitzy.echonews.components.reader.*
import com.fitzy.echonews.engine.news.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*

// SYNTHETIC publisher HTML.
class ReaderCleanTest {
    private val body = "A real sentence of the story with enough words to read aloud. ".repeat(6)

    @Test fun keepsArticleImagesAndDropsAdsAndIcons() {
        val html = """<article><p>$body</p><figure><img src="/photo.jpg"><figcaption>Photo: AP</figcaption></figure>
            <img src="https://ad.doubleclick.net/banner.jpg"><img src="/logo.png"><img src="/dot.jpg" width="1"></article>"""
        val ok = assertIs<Extraction.Ok>(ArticleExtractor.extract(html, "https://example.org/story"))
        assertEquals(1, Regex("<img ").findAll(ok.html).count())
        assertTrue("https://example.org/photo.jpg" in ok.html)
        assertFalse("Photo" in ok.text || "http" in ok.text)
    }
    @Test fun blocksAdHostsBySuffix() {
        assertTrue(AdBlocker.isBlocked("securepubads.g.doubleclick.net"))
        assertFalse(AdBlocker.isBlocked("notdoubleclick.net"))
        assertFalse(AdBlocker.isBlocked("news.google.com"))
    }
    @Test fun unmatchedGoogleNewsStoryOpensThroughTheRenderer() = runBlocking {
        val item = FeedItem("g", "A headline with several words - Pub", "https://news.google.com/rss/articles/x", null, "Pub", "", "https://pub.example")
        val loader = ArticleLoader({ error("offline") }, { Rendered("https://pub.example/a", "<article><p>$body</p></article>") })
        assertEquals("https://pub.example/a", assertIs<Loaded.Article>(loader.load(item)).url)
    }
}
