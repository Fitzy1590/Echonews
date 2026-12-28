import com.fitzy.echonews.engine.audio.QueueStore
import com.fitzy.echonews.engine.audio.dsp.Pcm
import com.fitzy.echonews.engine.audio.dsp.Wav
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.queue.QueueEntry
import com.fitzy.echonews.engine.text.TextChunker
import java.io.File
import kotlin.test.*

class ReviewFixTest {
    @Test fun longTokenKeepsEveryCharacterAndNoEmptyChunk() {
        val chunks = TextChunker.chunk("x".repeat(25), maxChars = 10)
        assertEquals(listOf(10, 10, 5), chunks.map { it.length })
    }
    @Test fun oneBadQueueEntryDoesNotLoseTheRest() {
        val f = File.createTempFile("queue", ".json")
        val store = QueueStore(f)
        store.save(listOf(QueueEntry("a", FeedItem("g1", "One", "https://e.com/1", null, null, "")), QueueEntry("b", FeedItem("g2", "Two", "https://e.com/2", null, null, ""))))
        f.writeText(f.readText().replaceFirst("\"QUEUED\"", "\"NOT_A_STATE\""))
        assertEquals(listOf("b"), store.load().map { it.id })
    }
    @Test fun wavDurationReadsFromHeader() {
        val f = File.createTempFile("dur", ".wav")
        Wav.writeFloat(f, Pcm(FloatArray(24_000), 48_000))
        assertEquals(500L, Wav.durationMs(f))
    }
}
