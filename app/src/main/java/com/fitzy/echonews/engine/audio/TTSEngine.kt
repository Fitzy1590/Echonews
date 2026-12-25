package com.fitzy.echonews.engine.audio

import com.fitzy.echonews.engine.text.TextChunker
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** Chunks speech text and synthesizes each chunk to a cached file. Serializes provider calls. */
class TTSEngine(private val provider: TTSProvider, private val cacheDir: File) {
    private val mutex = Mutex()

    suspend fun synthesizeStory(entryId: String, text: String): List<File> = mutex.withLock {
        val dir = File(cacheDir, entryId).apply { mkdirs() }
        TextChunker.chunk(text).mapIndexed { i, chunk ->
            File(dir, "$i.wav").also { f ->
                if (!f.exists() || f.length() == 0L) {
                    try { provider.synthesize(chunk, f) } catch (e: Throwable) { f.delete(); throw e }
                }
            }
        }.also { if (it.isEmpty()) error("No speakable text") }
    }

    fun purge(entryId: String) { File(cacheDir, entryId).deleteRecursively() }
    fun purgeAll() { cacheDir.deleteRecursively() }
    /** Deletes cached audio for entries no longer in the queue. */
    fun trimOrphans(keepIds: Set<String>) {
        cacheDir.listFiles()?.filter { it.isDirectory && it.name !in keepIds }?.forEach { it.deleteRecursively() }
    }
}
