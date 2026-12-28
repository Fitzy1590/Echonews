import com.fitzy.echonews.engine.news.*
import kotlin.test.*

// SYNTHETIC publisher fixtures: publisher hosts are not reachable from this environment.
class CanonicalUrlResolverTest {
    private fun item(title: String, link: String = "https://pub.example/x") =
        FeedItem(link, title, link, null, null, "")

    @Test fun stripsSourceSuffix() { // F7-AC1
        assertEquals("Rates held as inflation cools", cleanGoogleTitle("Rates held as inflation cools - The Independent", "The Independent"))
        assertEquals("A - B headline", cleanGoogleTitle("A - B headline - Reuters", null))
        assertEquals("No suffix here", cleanGoogleTitle("No suffix here", "Reuters"))
    }
    @Test fun discoversFeeds() {
        val html = """<head><link rel="stylesheet" href="/a.css">
          <link rel="alternate" type="application/rss+xml" href="/rss.xml">
          <link rel="alternate" type="application/atom+xml" href="https://feeds.ex.org/a.atom">
          <link rel="alternate" type="application/rss+xml" href="http://insecure.ex/rss"></head>"""
        assertEquals(listOf("https://www.ex.com/rss.xml", "https://feeds.ex.org/a.atom"), discoverFeedUrls(html, "https://www.ex.com"))
    }
    @Test fun matchesNormalizedTitles() {
        val c = listOf(item("Unrelated sports story about a final"), item("Rates held: ‘inflation cools’", "https://pub.example/good"))
        assertEquals("https://pub.example/good", matchByTitle("Rates held, \"inflation cools\"", c)?.link)
        assertNull(matchByTitle("Totally different headline about weather", c))
        assertNull(matchByTitle("Breaking news", listOf(item("Breaking news")))) // < 3 tokens: too ambiguous
    }
    private val feedXml = """<rss version="2.0"><channel><title>P</title><item><title>Chip maker unveils speech model</title>
        <link>https://pub.example/story-1</link></item></channel></rss>"""
    @Test fun resolvesViaPublisherFeed() { // F7-AC1
        val pages = mapOf("https://www.pub.example" to """<link rel="alternate" type="application/rss+xml" href="/feed.xml">""",
            "https://www.pub.example/feed.xml" to feedXml)
        val r = CanonicalUrlResolver(pages::get)
        val g = item("Chip maker unveils speech model - Pub", "https://news.google.com/rss/articles/CBM").copy(sourceName = "Pub", sourceUrl = "https://www.pub.example")
        assertEquals("https://pub.example/story-1", r.resolve(g))
    }
    @Test fun refetchesStalePublisherFeed() {
        var now = 0L; var xml = feedXml
        val r = CanonicalUrlResolver { u -> if (u.endsWith("feed.xml")) xml else """<link rel="alternate" type="application/rss+xml" href="/feed.xml">""" }
        r.clock = { now }
        val g = item("Battery plant opens in the north", "https://news.google.com/rss/articles/CBM").copy(sourceUrl = "https://www.pub.example")
        assertNull(r.resolve(g))
        xml = feedXml.replace("Chip maker unveils speech model", "Battery plant opens in the north")
        now += 11 * 60_000L
        assertEquals("https://pub.example/story-1", r.resolve(g))
    }
    @Test fun failuresReturnNull() { // F7-AC2
        val g = item("Chip maker unveils speech model - Pub").copy(sourceName = "Pub", sourceUrl = "https://www.pub.example")
        assertNull(CanonicalUrlResolver { null }.resolve(g))
        assertNull(CanonicalUrlResolver { "<html>no feeds</html>" }.resolve(g))
        assertNull(CanonicalUrlResolver { "<link rel=\"alternate\" type=\"application/rss+xml\" href=\"/f\">" }.resolve(g)) // feed url returns non-XML
        assertNull(CanonicalUrlResolver { error("boom") }.resolve(g))
        assertNull(CanonicalUrlResolver { null }.resolve(g.copy(sourceUrl = null)))
        assertNull(CanonicalUrlResolver { null }.resolve(g.copy(sourceUrl = "http://www.pub.example"))) // https only
    }
}
