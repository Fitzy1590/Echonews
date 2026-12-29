import com.fitzy.echonews.engine.diag.redact
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.summary.SummaryApi
import com.fitzy.echonews.engine.summary.SummaryModel
import com.fitzy.echonews.engine.summary.isSummary
import com.fitzy.echonews.engine.summary.spokenSummary
import com.fitzy.echonews.engine.summary.summaryItem
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun reply(stop: String, text: String = "Main points\n- One.") =
    """{"stop_reason":"$stop","content":[{"type":"thinking","thinking":""},{"type":"text","text":${JSONObject.quote(text)}}]}"""

class SummaryTest {
    @Test fun requestCarriesArticleAsDataAndAsksForTheThreeSections() {
        val body = JSONObject(SummaryApi.body(SummaryModel.OPUS, "Title", "Body \"quoted\""))
        assertEquals("claude-opus-5-6", body.getString("model"))
        assertEquals("low", body.getJSONObject("output_config").getString("effort"))
        assertEquals("default", body.getString("fallbacks"))
        val user = body.getJSONArray("messages").getJSONObject(0).getString("content")
        assertTrue("<article>" in user && "Body \"quoted\"" in user)
        listOf("Main points", "Key facts", "Takeaways").forEach { assertTrue(it in body.getString("system")) }
    }

    @Test fun haikuSendsNoFallback() {
        assertFalse(JSONObject(SummaryApi.body(SummaryModel.HAIKU, "t", "b")).has("fallbacks"))
        assertFalse("anthropic-beta" in SummaryApi.headers("k", SummaryModel.HAIKU))
        assertEquals("k", SummaryApi.headers("k", SummaryModel.HAIKU)["x-api-key"])
        assertEquals("server-side-fallback-2026-07-01", SummaryApi.headers("k", SummaryModel.OPUS)["anthropic-beta"])
    }

    @Test fun parsesOnlyTextBlocks() = assertEquals("Main points\n- One.", SummaryApi.parse(200, reply("end_turn")))

    @Test fun refusesPartialOrDeclinedAnswers() {
        assertFailsWith<IllegalStateException> { SummaryApi.parse(200, reply("refusal")) }
        assertFailsWith<IllegalStateException> { SummaryApi.parse(200, reply("max_tokens")) }
        assertFailsWith<IllegalStateException> { SummaryApi.parse(200, reply("end_turn", "  ")) }
    }

    @Test fun errorsAreReadable() {
        val e = assertFailsWith<IllegalStateException> { SummaryApi.parse(401, """{"error":{"message":"invalid x-api-key"}}""") }
        assertTrue("key" in e.message!!)
        assertTrue("429" in assertFailsWith<IllegalStateException> { SummaryApi.parse(429, "<html>") }.message!!)
    }

    @Test fun summaryIsItsOwnQueueStory() {
        val item = FeedItem("g1", "Headline", "https://a.example/x", null, "Src", "feed blurb")
        val s = summaryItem(item, "Main points\n- One")
        assertTrue(s.isSummary && !item.isSummary && s.guid != item.guid)
        assertEquals("Summary: Headline", s.title)
        assertEquals("Summary: Headline.\nMain points.\nOne.", spokenSummary(s.title, s.summary))
    }

    @Test fun apiKeyNeverReachesDiagnostics() = assertFalse("abc123" in redact("key sk-ant-api03-abc123_x-y failed"))
}
