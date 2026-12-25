import com.fitzy.echonews.engine.news.*
import kotlin.test.*

// Fixtures are SYNTHETIC (hand-written to the RSS 2.0 / Atom 1.0 specs). Recorded real feeds
// (incl. Google News) are still needed: news.google.com is blocked in this environment.
class FeedParserTest {
    private val rss = """<?xml version="1.0"?><rss version="2.0"><channel><title>Wire</title>
      <item><title>Rates held</title><link>https://ex.com/a</link><guid>g1</guid>
      <pubDate>Thu, 02 Jan 2025 15:04:05 GMT</pubDate><source url="https://ex.com">Example</source>
      <description>&lt;p&gt;Body &lt;b&gt;text&lt;/b&gt;&lt;/p&gt;</description></item>
      <item><title>No guid</title><link>https://ex.com/b</link></item></channel></rss>"""
    private val atom = """<?xml version="1.0"?><feed xmlns="http://www.w3.org/2005/Atom"><title>AtomFeed</title>
      <entry><title>Entry1</title><id>urn:1</id><link rel="alternate" href="https://ex.com/e1"/>
      <updated>2025-01-02T15:04:05Z</updated><summary>Sum</summary></entry></feed>"""

    @Test fun rss() { // F1-AC1
        val f = FeedParser.parse(rss)
        assertEquals("Wire", f.title); assertEquals(2, f.items.size)
        val a = f.items[0]
        assertEquals("g1", a.guid); assertEquals("https://ex.com/a", a.link)
        assertEquals(1735830245000L, a.publishedAt); assertEquals("Example", a.sourceName)
        assertEquals("Body text", a.summary)
        assertEquals("https://ex.com/b", f.items[1].guid) // guid falls back to link
    }
    @Test fun atom() {
        val e = FeedParser.parse(atom).items.single()
        assertEquals("urn:1", e.guid); assertEquals("https://ex.com/e1", e.link)
        assertEquals(1735830245000L, e.publishedAt); assertEquals("Sum", e.summary)
    }
    @Test fun malformedThrowsTyped() { // F1-AC3
        assertFailsWith<FeedParseException> { FeedParser.parse("<rss><channel><item>") }
        assertFailsWith<FeedParseException> { FeedParser.parse("not xml") }
    }
    @Test fun rejectsDoctype() { // XXE guard
        assertFailsWith<FeedParseException> {
            FeedParser.parse("""<!DOCTYPE x [<!ENTITY e SYSTEM "file:///etc/passwd">]><rss><channel><title>&e;</title></channel></rss>""")
        }
    }
    @Test fun googleNewsUrl() { // F1-AC2
        assertEquals("https://news.google.com/rss/search?q=ai%20chips%20%26%20power", googleNewsSearchUrl("ai chips & power"))
    }
    @Test fun dedupe() { // F1-AC4
        val i = FeedParser.parse(rss).items
        assertEquals(2, mergeItems(i, i).size)
        assertEquals(3, mergeItems(i, i + i[0].copy(guid = "new")).size)
    }
}

// REAL Google News response recorded 2026-11-28 (trimmed to 5 items). Personal, non-commercial feed per Google's notice.
class GoogleNewsFixtureTest {
    @Test fun parsesRecordedFeed() {
        val f = FeedParser.parse(javaClass.getResource("/feeds/gnews_search_technology.xml")!!.readText())
        assertEquals(5, f.items.size)
        f.items.forEach {
            assertTrue(it.guid.isNotBlank() && it.title.isNotBlank() && it.summary.isNotBlank())
            assertNotNull(it.publishedAt); assertNotNull(it.sourceName)
            assertTrue(it.sourceUrl!!.startsWith("http"))
            // F1-AC6: link is a Google article URL, not the publisher's (HTTP GET returns an app page, not a redirect)
            assertTrue(it.link.startsWith("https://news.google.com/rss/articles/"))
        }
    }
}
