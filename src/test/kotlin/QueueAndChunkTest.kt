import com.fitzy.echonews.engine.news.*
import com.fitzy.echonews.engine.queue.*
import com.fitzy.echonews.engine.text.TextChunker
import kotlin.test.*

class QueueAndChunkTest {
    private fun item(g: String) = FeedItem(g, "T$g", "https://x/$g", null, null, "")

    @Test fun addDedupesAndRequeuesPlayed() { // F5-AC1
        val q = StoryQueue()
        val a = q.add(item("a")); assertSame(a.id, q.add(item("a")).id); assertEquals(1, q.entries.size)
        q.setState(a.id, EntryState.PLAYED); q.add(item("a"))
        assertEquals(EntryState.QUEUED, q.get(a.id)!!.state)
        q.setState(a.id, EntryState.NEEDS_WEB, "paywall"); q.add(item("a"))
        assertEquals(EntryState.NEEDS_WEB, q.get(a.id)!!.state) // stays: needs Full Web, not a retry
    }
    @Test fun lookaheadSelection() { // F5-AC3
        val q = StoryQueue(); val e = (1..5).map { q.add(item("g$it")) }
        assertEquals(e[0].id, q.nextToPrepare(0, 2)!!.id)
        q.setState(e[0].id, EntryState.READY); q.setState(e[1].id, EntryState.READY)
        assertEquals(e[2].id, q.nextToPrepare(0, 2)!!.id)
        q.setState(e[2].id, EntryState.PREPARING)
        assertNull(q.nextToPrepare(0, 2)) // e3, e4 are beyond lookahead 2
        assertEquals(e[3].id, q.nextToPrepare(1, 2)!!.id)
    }
    @Test fun skippedEntriesDoNotBlock() { // F5-AC9
        val q = StoryQueue(); val e = (1..3).map { q.add(item("s$it")) }
        q.setState(e[0].id, EntryState.NEEDS_WEB); q.setState(e[1].id, EntryState.FAILED)
        assertEquals(e[2].id, q.nextToPrepare(0, 2)!!.id)
        assertEquals(0 + 2, q.firstUnplayedIndex())
    }
    @Test fun removeAndClear() {
        val q = StoryQueue(); val a = q.add(item("a")); q.add(item("b"))
        assertTrue(q.remove(a.id)); assertEquals(1, q.entries.size); q.clear(); assertTrue(q.entries.isEmpty())
    }
    @Test fun chunkingRespectsMaxAndKeepsAllWords() {
        val text = (1..200).joinToString(" ") { "Sentence number $it ends here." }
        val chunks = TextChunker.chunk(text, 500)
        assertTrue(chunks.size > 1); assertTrue(chunks.all { it.length <= 500 })
        assertEquals(text.split(" "), chunks.joinToString(" ").split(" "))
    }
    @Test fun chunkingEdgeCases() {
        assertEquals(listOf("Short one."), TextChunker.chunk("Short one."))
        assertTrue(TextChunker.chunk("   \n ").isEmpty())
        val noPunct = "word ".repeat(400).trim()
        assertTrue(TextChunker.chunk(noPunct, 300).all { it.length <= 300 })
    }
}

class FeedAggregatorTest {
    @Test fun sortsNewestFirstAndDedupes() {
        val xml = """<rss version="2.0"><channel><title>x</title>
          <item><title>Old</title><link>https://a/1</link><guid>1</guid><pubDate>Mon, 01 Jan 2024 00:00:00 GMT</pubDate></item>
          <item><title>New</title><link>https://a/2</link><guid>2</guid><pubDate>Tue, 02 Jan 2024 00:00:00 GMT</pubDate></item>
          <item><title>Dup</title><link>https://a/1</link><guid>1</guid></item></channel></rss>"""
        assertEquals(listOf("New", "Old"), FeedAggregator { xml }.load("u").getOrThrow().map { it.title })
    }
    @Test fun failuresAreResultsNotCrashes() { // F1-AC3
        assertIs<FeedParseException>(FeedAggregator { "garbage" }.load("u").exceptionOrNull())
        assertNotNull(FeedAggregator { error("offline") }.load("u").exceptionOrNull())
    }
    @Test fun categoriesAndCustomFeeds() { // F1-AC5
        assertEquals(listOf("Top Stories", "Tech", "World", "Finance", "Science", "Custom"), DefaultFeeds.categories)
        assertTrue(DefaultFeeds.all.all { it.url.startsWith("https://news.google.com/rss") })
        assertEquals("https://x.com/f.xml", customFeedUrl(" https://x.com/f.xml "))
        assertNull(customFeedUrl("http://insecure/f")); assertNull(customFeedUrl("  "))
        assertTrue(customFeedUrl("ai chips")!!.startsWith("https://news.google.com/rss/search?q=ai%20chips"))
    }
}
