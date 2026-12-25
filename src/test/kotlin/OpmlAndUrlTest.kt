import com.fitzy.echonews.engine.news.*
import com.fitzy.echonews.engine.text.ArticleSanitizer
import kotlin.test.*

// SYNTHETIC OPML written to the OPML 2.0 outline rules; real Feedly/Inoreader exports are still to be checked.
class OpmlAndUrlTest {
    private val opml = """<?xml version="1.0"?><opml version="1.0"><head><title>x</title></head><body>
        <outline text="Tech"><outline type="rss" text="A &amp; B" xmlUrl="https://a.example/rss"/>
        <outline title="Old" xmlUrl="http://b.example/rss"/></outline>
        <outline text="Loose" xmlUrl="https://c.example/feed"/><outline text="Dup" xmlUrl="https://c.example/feed"/>
        <outline text="Bad" xmlUrl="feed:x"/></body></opml>"""

    @Test fun importsFoldersAndUpgradesHttp() { // F8-AC1, AC6
        val r = OpmlParser.parse(opml)
        assertEquals(listOf(OpmlFeed("A & B", "https://a.example/rss", "Tech"), OpmlFeed("Old", "https://b.example/rss", "Tech"),
            OpmlFeed("Loose", "https://c.example/feed")), r.feeds)
        assertEquals(1, r.invalid)
    }
    @Test fun exportRoundTrips() { // F8-AC4, AC5
        val feeds = OpmlParser.parse(opml).feeds
        assertEquals(feeds.toSet(), OpmlParser.parse(OpmlParser.write(feeds)).feeds.toSet())
    }
    @Test fun rejectsBadFiles() { // F8-AC3
        assertFailsWith<FeedParseException> { OpmlParser.parse("<!DOCTYPE opml><opml/>") }
        assertFailsWith<FeedParseException> { OpmlParser.parse("<rss/>") }
        assertFailsWith<FeedParseException> { OpmlParser.parse("<opml><body>") }
    }
    @Test fun canonical() { // F7-AC3
        val page = """<link rel="canonical" href="https://www.ex.com/story?id=7&utm_source=x">"""
        assertEquals("https://www.ex.com/story?id=7", canonicalUrl(page, "https://ex.com/amp/story"))
        assertEquals("https://ex.com/a", canonicalUrl("""<link rel="canonical" href="https://other.com/a">""", "https://ex.com/a?fbclid=1&gclid=2"))
    }
    @Test fun otherCurrencies() { // F3-AC4
        assertEquals("50 million pounds and 1.2 billion euros", ArticleSanitizer.normalizeSpeech("£50M and €1.2bn"))
        assertEquals("1 pound, 20 euros", ArticleSanitizer.normalizeSpeech("£1, €20"))
    }
}
