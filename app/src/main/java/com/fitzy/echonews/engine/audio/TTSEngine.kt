package com.fitzy.echonews.engine.audio

import com.fitzy.echonews.engine.audio.dsp.SpeechDsp
import com.fitzy.echonews.engine.audio.dsp.Wav
import com.fitzy.echonews.engine.text.TextChunker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Chunks speech text, synthesizes each chunk and processes it into a cached file. Serializes provider calls. */
class TTSEngine(
    private val provider: TTSProvider,
    private val cacheDir: File,
    private val clarity: () -> Boolean = { true },
    private val capBytes: Long = 512L * 1024 * 1024,
) {
    private val mutex = Mutex()

    /** [onChunk] gets each file as soon as it is ready, with the total number of chunks. */
    suspend fun synthesizeStory(entryId: String, text: String, onChunk: suspend (Int, Int, File) -> Unit = { _, _, _ -> }): List<File> = mutex.withLock {
        val dir = File(cacheDir, entryId).apply { mkdirs() }
        val dsp = if (clarity()) SpeechDsp() else null
        val chunks = TextChunker.chunk(text, firstMax = FIRST_CHUNK_CHARS)
        chunks.mapIndexed { i, chunk ->
            File(dir, "$i.wav").also { f ->
                if (!f.exists() || f.length() == 0L) {
                    val raw = File(dir, "$i.part")
                    try {
                        provider.synthesize(chunk, raw)
                        finish(dsp, raw, f)
                    } finally { raw.delete() }
                }
                onChunk(i, chunks.size, f)
            }
        }.also { if (it.isEmpty()) error("No speakable text") }
    }

    private companion object { const val FIRST_CHUNK_CHARS = 500 }

    /** Processed float audio; audio the reader cannot parse, or clarity off, is kept as the engine made it. */
    private suspend fun finish(dsp: SpeechDsp?, raw: File, out: File) = withContext(Dispatchers.Default) {
        val done = File(out.path + ".tmp")
        val processed = dsp != null && runCatching { Wav.writeFloat(done, dsp.process(Wav.read(raw))) }.isSuccess
        if (!processed) raw.copyTo(done, overwrite = true)
        check(done.renameTo(out)) { "Could not save audio" }
    }

    fun purge(entryId: String) { File(cacheDir, entryId).deleteRecursively() }
    fun purgeAll() { cacheDir.deleteRecursively() }
    /** Deletes cached audio for entries no longer in the queue. */
    fun trimOrphans(keepIds: Set<String>) {
        cacheDir.listFiles()?.filter { it.isDirectory && it.name !in keepIds }?.forEach { it.deleteRecursively() }
    }
    /** Entry ids to drop from the cache, oldest first, to get back under the cap (F5-AC3). [order] lists droppable ids. */
    fun overCap(order: List<String>): List<String> {
        var total = cacheDir.walk().filter { it.isFile }.sumOf { it.length() }
        return order.takeWhile { id ->
            if (total <= capBytes) return@takeWhile false
            total -= File(cacheDir, id).walk().filter { it.isFile }.sumOf { it.length() }
            true
        }
    }
}
