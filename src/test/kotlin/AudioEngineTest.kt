import com.fitzy.echonews.engine.audio.*
import com.fitzy.echonews.engine.audio.dsp.*
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlin.test.*

class AudioEngineTest {
    private val dir: File = Files.createTempDirectory("tts").toFile().apply { deleteOnExit() }
    private class Tone : TTSProvider {
        override suspend fun synthesize(text: String, out: File) = Wav.writeFloat(out, Pcm(FloatArray(2205) { 0.1f }, 22050))
    }
    private val broken = object : TTSProvider { override suspend fun synthesize(text: String, out: File) = error("down") }

    @Test fun undoWalksBackSkipsRemovedAndIsBounded() { // F10-AC2, AC4, AC5
        val h = JumpHistory()
        repeat(60) { h.push(Jump("s$it", it.toLong())) }
        assertEquals(50, h.size)
        assertEquals(Jump("s59", 59), h.pop { true })
        assertEquals(Jump("s57", 57), h.pop { it != "s58" })
        assertNull(h.pop { false })
    }
    @Test fun timelineSpansChunks() { // F10-AC1
        val t = StoryTimeline(listOf(1000, 2000, 500))
        assertEquals(3500, t.totalMs); assertEquals(1500, t.positionOf(1, 500))
        assertEquals(1 to 500L, t.locate(1500)); assertEquals(2 to 0L, t.locate(3000)); assertEquals(2 to 500L, t.locate(9999))
    }
    @Test fun fallsBackToTheNextEngine() = runBlocking { // F4-AC5
        val out = File(dir, "a.wav")
        FallbackTtsProvider { listOf(broken, Tone()) }.synthesize("x", out)
        assertTrue(out.length() > 44)
        assertFails { FallbackTtsProvider { listOf(broken) }.synthesize("x", out) }
        Unit
    }
    @Test fun engineWritesProcessedFloatOrTheRawVoice() = runBlocking { // F9-AC1, AC7
        val on = TTSEngine(Tone(), File(dir, "on")).synthesizeStory("e", "Hello there.").single()
        assertEquals(48000, Wav.read(on).rate)
        val off = TTSEngine(Tone(), File(dir, "off"), clarity = { false }).synthesizeStory("e", "Hello there.").single()
        assertEquals(22050, Wav.read(off).rate)
        assertEquals(listOf("0.wav"), on.parentFile.list()!!.toList())
    }
    @Test fun dropsOldestFirstWhenOverCap() { // F5-AC3
        val e = TTSEngine(Tone(), File(dir, "cap"), capBytes = 250)
        for (id in listOf("a", "b", "c")) File(dir, "cap/$id").apply { mkdirs() }.resolve("0.wav").writeBytes(ByteArray(100))
        assertEquals(listOf("a"), e.overCap(listOf("a", "b")))
    }
    @Test fun voiceStudioAddressRules() { // F4-AC4
        assertEquals("http://localhost:3900", voiceStudioUrl("http://localhost:3900/"))
        assertEquals("https://pc.example:3900", voiceStudioUrl("https://pc.example:3900"))
        assertNull(voiceStudioUrl("http://192.168.1.5:3900")); assertNull(voiceStudioUrl("localhost:3900"))
    }
    @Test fun voiceStudioRequest() = runBlocking { // F4-AC3, against a stand-in server
        var body = ""; var path = ""
        val wav = File(dir, "s.wav").also { Wav.writeFloat(it, Pcm(FloatArray(10), 24000)) }.readBytes()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { x -> path = x.requestURI.path; body = x.requestBody.readBytes().decodeToString(); x.sendResponseHeaders(200, wav.size.toLong()); x.responseBody.use { it.write(wav) } }
        server.start()
        try {
            val out = File(dir, "v.wav")
            VoiceStudioProvider("http://127.0.0.1:${server.address.port}").synthesize("Say \"hi\"\nnow", out)
            assertEquals("/v1/audio/speech", path); assertContentEquals(wav, out.readBytes())
            assertTrue(body.contains("\"input\":\"Say \\\"hi\\\"\\u000anow\""), body)
        } finally { server.stop(0) }
    }
}
