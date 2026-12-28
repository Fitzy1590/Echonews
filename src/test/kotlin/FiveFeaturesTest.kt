import com.fitzy.echonews.engine.diag.DiagnosticLog
import com.fitzy.echonews.engine.diag.redact
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.queue.StoryQueue
import com.fitzy.echonews.engine.text.TextChunker
import com.fitzy.echonews.engine.update.isNewer
import com.fitzy.echonews.engine.update.parseRelease
import kotlin.test.*

class FiveFeaturesTest {
    @Test fun firstChunkIsShortSoPlaybackStartsSooner() {
        val text = (1..40).joinToString(" ") { "This is sentence number $it of the story." }
        val chunks = TextChunker.chunk(text, maxChars = 1000, firstMax = 100)
        assertTrue(chunks.first().length <= 100)
        assertTrue(chunks.drop(1).any { it.length > 500 })
        assertEquals(text, chunks.joinToString(" "))
    }
    @Test fun moveReordersTheQueue() {
        val q = StoryQueue()
        val ids = (1..3).map { q.add(FeedItem("g$it", "T$it", "https://e.com/$it", null, null, "")).id }
        assertTrue(q.move(ids[2], 0))
        assertEquals(listOf(ids[2], ids[0], ids[1]), q.entries.map { it.id })
        assertFalse(q.move(ids[2], 0))
        assertTrue(q.move(ids[2], 99))
        assertEquals(ids, q.entries.map { it.id })
    }
    @Test fun secretsAreRedacted() {
        val raw = "SWID={ABC-123}; espn_s2=zzz999 Authorization: Bearer abc.def api_key=k1 password: hunter2 https://u:pw@h.com/a?token=t0k"
        val out = redact(raw)
        listOf("ABC-123", "zzz999", "abc.def", "k1", "hunter2", "u:pw", "t0k").forEach { assertFalse(it in out, "$it leaked: $out") }
    }
    @Test fun logDoesNothingUntilTurnedOn() {
        val log = DiagnosticLog()
        log.add { error("must not be evaluated") }
        log.enabled = true
        repeat(600) { log.add { "line $it" } }
        val report = log.report("app 1", "state")
        assertFalse("line 0\n" in report); assertTrue("line 599" in report)
    }
    @Test fun releaseParsingAndVersionOrder() {
        assertTrue(isNewer("v0.10.0", "0.9.1")); assertFalse(isNewer("v0.2.0", "0.2.0")); assertFalse(isNewer("v0.1.0-alpha", "0.2.0"))
        val json = """{"tag_name":"v0.3.0","body":"notes","assets":[{"name":"a.txt","browser_download_url":"https://x/a"},
          {"name":"EchoNews.apk","browser_download_url":"https://github.com/Fitzy1590/Echonews/releases/download/v0.3.0/EchoNews.apk","size":5,"digest":"sha256:ab"}]}"""
        val r = parseRelease(json)!!
        assertEquals("v0.3.0", r.tag); assertEquals("ab", r.sha256); assertEquals(5L, r.size)
        assertNull(parseRelease("""{"tag_name":"v1","assets":[]}"""))
        assertNull(parseRelease(json.replace("https://github.com/Fitzy1590/Echonews/", "https://evil.example/")))
    }
}
