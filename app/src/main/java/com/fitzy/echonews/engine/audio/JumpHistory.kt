package com.fitzy.echonews.engine.audio

/** A place to return to after a jump: a queue entry and the time within the whole story. */
data class Jump(val storyId: String, val positionMs: Long)

/** Undo Jump stack (SPEC F10). Only user jumps are pushed; taking one back does not push. */
class JumpHistory(private val limit: Int = 50) {
    private val stack = ArrayDeque<Jump>()
    val size: Int get() = stack.size
    fun push(jump: Jump) { stack.addLast(jump); if (stack.size > limit) stack.removeFirst() }
    /** Latest jump whose story still exists; entries for removed stories are dropped. */
    fun pop(exists: (String) -> Boolean): Jump? {
        while (stack.isNotEmpty()) { val j = stack.removeLast(); if (exists(j.storyId)) return j }
        return null
    }
    fun peek(exists: (String) -> Boolean): Jump? = stack.lastOrNull { exists(it.storyId) }
    fun clear() = stack.clear()
}

/** Maps between (chunk, offset) in the player and the time within the whole story. */
class StoryTimeline(private val chunkMs: List<Long>) {
    val totalMs: Long = chunkMs.sum()
    fun positionOf(chunk: Int, offsetMs: Long): Long = (chunkMs.take(chunk).sum() + offsetMs).coerceIn(0, totalMs)
    fun locate(positionMs: Long): Pair<Int, Long> {
        var left = positionMs.coerceIn(0, totalMs)
        for ((i, ms) in chunkMs.withIndex()) { if (left < ms || i == chunkMs.lastIndex) return i to left; left -= ms }
        return 0 to 0L
    }
}
