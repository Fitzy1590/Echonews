package com.fitzy.echonews.engine.queue

import com.fitzy.echonews.engine.news.FeedItem
import java.util.UUID

enum class EntryState { QUEUED, PREPARING, READY, PLAYED, NEEDS_WEB, FAILED }
data class QueueEntry(val id: String, val item: FeedItem, val state: EntryState = EntryState.QUEUED, val detail: String? = null)

/** Pure queue bookkeeping (no Android/Media3). Not thread-safe: callers use one dispatcher. */
class StoryQueue(initial: List<QueueEntry> = emptyList()) {
    private val list = initial.toMutableList()
    val entries: List<QueueEntry> get() = list.toList()

    /** Dedupes on guid. Re-adding a PLAYED or FAILED entry re-queues it. */
    fun add(item: FeedItem): QueueEntry {
        val i = list.indexOfFirst { it.item.guid == item.guid }
        if (i < 0) return QueueEntry(UUID.randomUUID().toString(), item).also { list.add(it) }
        if (list[i].state == EntryState.PLAYED || list[i].state == EntryState.FAILED) list[i] = list[i].copy(state = EntryState.QUEUED, detail = null)
        return list[i]
    }
    fun get(id: String): QueueEntry? = list.firstOrNull { it.id == id }
    fun indexOf(id: String): Int = list.indexOfFirst { it.id == id }
    fun remove(id: String): Boolean = list.removeAll { it.id == id }
    fun clear() = list.clear()
    /** Puts the entry at [to] (clamped); false when nothing changed. */
    fun move(id: String, to: Int): Boolean {
        val from = indexOf(id); val at = to.coerceIn(0, maxOf(list.lastIndex, 0))
        if (from < 0 || from == at) return false
        list.add(at, list.removeAt(from))
        return true
    }
    fun setState(id: String, state: EntryState, detail: String? = null) {
        val i = indexOf(id); if (i >= 0) list[i] = list[i].copy(state = state, detail = detail)
    }
    fun firstUnplayedIndex(): Int =
        list.indexOfFirst { it.state == EntryState.QUEUED || it.state == EntryState.PREPARING || it.state == EntryState.READY }.let { if (it < 0) list.size else it }

    /** First QUEUED entry within [baseIndex, baseIndex + lookahead]. */
    fun nextToPrepare(baseIndex: Int, lookahead: Int): QueueEntry? =
        list.withIndex().firstOrNull { (i, e) -> e.state == EntryState.QUEUED && i in baseIndex..(baseIndex + lookahead) }?.value
}
