package com.fitzy.echonews.engine.news

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

data class OpmlFeed(val title: String, val url: String, val folder: String? = null)
data class OpmlImport(val feeds: List<OpmlFeed>, val invalid: Int)

/** OPML subscription lists (SPEC F8). Malformed input or a DOCTYPE throws FeedParseException. */
object OpmlParser {
    fun parse(xml: String): OpmlImport = try {
        if (xml.contains("<!DOCTYPE", ignoreCase = true)) throw FeedParseException("DOCTYPE not allowed")
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(xml.removePrefix("\uFEFF").toByteArray())).documentElement
        if (root.tagName != "opml") throw FeedParseException("Not an OPML file")
        val feeds = mutableListOf<OpmlFeed>()
        var invalid = 0
        fun walk(e: Element, folder: String?) {
            for (i in 0 until e.childNodes.length) {
                val c = e.childNodes.item(i) as? Element ?: continue
                if (c.tagName != "outline") { walk(c, folder); continue }
                val name = c.getAttribute("text").ifBlank { c.getAttribute("title") }
                val url = c.getAttribute("xmlUrl").trim()
                if (url.isEmpty()) { walk(c, name.ifBlank { folder }); continue }
                val secure = if (url.startsWith("http://", true)) "https://" + url.substring(7) else url
                if (secure.startsWith("https://", true)) feeds.add(OpmlFeed(name.ifBlank { secure }, secure, folder)) else invalid++
            }
        }
        walk(root, null)
        OpmlImport(feeds.distinctBy { it.url }, invalid)
    } catch (e: FeedParseException) { throw e } catch (e: Exception) { throw FeedParseException("OPML parse failed: ${e.message}", e) }

    fun write(feeds: List<OpmlFeed>): String = buildString {
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        fun line(f: OpmlFeed, pad: String) =
            append("$pad<outline type=\"rss\" text=\"${esc(f.title)}\" title=\"${esc(f.title)}\" xmlUrl=\"${esc(f.url)}\"/>\n")
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<opml version=\"2.0\">\n  <head><title>EchoNews subscriptions</title></head>\n  <body>\n")
        feeds.filter { it.folder == null }.forEach { line(it, "    ") }
        feeds.filter { it.folder != null }.groupBy { it.folder!! }.forEach { (folder, group) ->
            append("    <outline text=\"${esc(folder)}\">\n"); group.forEach { line(it, "      ") }; append("    </outline>\n")
        }
        append("  </body>\n</opml>\n")
    }
}
