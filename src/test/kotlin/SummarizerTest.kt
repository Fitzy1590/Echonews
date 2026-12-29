import com.fitzy.echonews.components.reader.Loaded
import com.fitzy.echonews.engine.news.Extraction
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.summary.Summarizer
import com.fitzy.echonews.engine.summary.SummaryModel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SummarizerTest {
    private val item = FeedItem("g", "T", "https://a.example/x", null, null, "")
    private val article = Loaded.Article(item.link, Extraction.Ok("T", null, "", "Body"))
    private val ok = 200 to """{"stop_reason":"end_turn","content":[{"type":"text","text":"S"}]}"""

    @Test fun successIsPaidForOnceAndFailureCanBeRetried() = runBlocking {
        var calls = 0
        val s = Summarizer(this, { article }, { "k" }, { SummaryModel.HAIKU }) { _, _ -> if (calls++ == 0) 529 to "" else ok }
        assertTrue(s.summarize(item).isFailure)
        assertEquals("S", s.summarize(item).getOrThrow())
        assertEquals("S", s.summarize(item).getOrThrow())
        assertEquals(2, calls)
    }

    @Test fun nothingIsSentWithoutAKeyOrArticleText() = runBlocking {
        var calls = 0
        val noKey = Summarizer(this, { article }, { null }, { SummaryModel.HAIKU }) { _, _ -> calls++; ok }
        val paywall = Summarizer(this, { Loaded.FullWeb(item.link, "Paywalled article") }, { "k" }, { SummaryModel.HAIKU }) { _, _ -> calls++; ok }
        assertTrue("Settings" in noKey.summarize(item).exceptionOrNull()!!.message!!)
        assertTrue("Paywalled" in paywall.summarize(item).exceptionOrNull()!!.message!!)
        assertEquals(0, calls)
    }
}
