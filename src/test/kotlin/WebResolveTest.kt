import engine.news.*
import kotlin.test.*

class WebResolveTest {
    @Test fun publisherUrls() { // F7-AC5
        assertTrue(isPublisherUrl("https://www.al.com/alabama-football/2026/11/story.html"))
        assertTrue(isPublisherUrl("http://example.org/x"))
        assertFalse(isPublisherUrl("https://news.google.com/rss/articles/CBMi123"))
        assertFalse(isPublisherUrl("https://consent.google.com/ml?continue=x"))
        assertFalse(isPublisherUrl("about:blank")); assertFalse(isPublisherUrl("javascript:alert(1)")); assertFalse(isPublisherUrl("not a url"))
    }
    @Test fun decodesJsStrings() {
        assertEquals("<html lang=\"en\">\n<body>é</body></html>", jsStringResult("\"<html lang=\\\"en\\\">\\n<body>\\u00e9</body></html>\""))
        assertNull(jsStringResult("null")); assertNull(jsStringResult(null)); assertNull(jsStringResult("42"))
    }
}
