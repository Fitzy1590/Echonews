package com.fitzy.echonews.engine.audio

import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.queue.EntryState
import com.fitzy.echonews.engine.queue.QueueEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** JSON-file persistence for the queue (replaces the Room plan in ARCHITECTURE §3 for v1). */
class QueueStore(private val file: File) {
    fun load(): List<QueueEntry> = runCatching {
        val arr = JSONArray(file.readText())
        (0 until arr.length()).mapNotNull { i -> runCatching { // one bad entry must not empty the queue
            val o = arr.getJSONObject(i)
            QueueEntry(o.getString("id"), FeedItem(
                o.getString("guid"), o.getString("title"), o.getString("link"),
                if (o.has("publishedAt")) o.getLong("publishedAt") else null,
                o.optString("sourceName").ifEmpty { null }, o.optString("summary"), o.optString("sourceUrl").ifEmpty { null },
            ), EntryState.valueOf(o.getString("state")), o.optString("detail").ifEmpty { null })
        }.getOrNull() }
    }.getOrDefault(emptyList())

    fun save(entries: List<QueueEntry>) {
        runCatching {
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(JSONObject().put("id", e.id).put("guid", e.item.guid).put("title", e.item.title).put("link", e.item.link)
                    .put("summary", e.item.summary).put("state", e.state.name)
                    .apply {
                        e.item.publishedAt?.let { put("publishedAt", it) }; e.item.sourceName?.let { put("sourceName", it) }
                        e.item.sourceUrl?.let { put("sourceUrl", it) }; e.detail?.let { put("detail", it) }
                    })
            }
            // Write beside, then rename: a kill mid-write must not wipe the queue.
            val tmp = File(file.path + ".tmp")
            tmp.writeText(arr.toString())
            check(tmp.renameTo(file))
        }
    }
}
