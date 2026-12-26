package com.fitzy.echonews.engine.text

/** Splits speech text into chunks <= maxChars at sentence boundaries (TTS engines cap input length). */
object TextChunker {
    fun chunk(text: String, maxChars: Int = 3000): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        fun flush() { if (cur.isNotBlank()) out.add(cur.toString().trim()); cur.clear() }
        for (s in text.split(Regex("(?<=[.!?])\\s+|\\n+")).map { it.trim() }.filter { it.isNotEmpty() }) {
            if (s.length > maxChars) { flush(); out.addAll(hardSplit(s, maxChars)); continue }
            if (cur.length + s.length + 1 > maxChars) flush()
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(s)
        }
        flush()
        return out
    }

    private fun hardSplit(s: String, max: Int): List<String> {
        val out = mutableListOf<String>(); val cur = StringBuilder()
        for (piece in s.split(' ').flatMap { it.chunked(max) }) { // chunked: an over-long token loses nothing
            if (cur.isNotEmpty() && cur.length + piece.length + 1 > max) { out.add(cur.toString()); cur.clear() }
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(piece)
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }
}
