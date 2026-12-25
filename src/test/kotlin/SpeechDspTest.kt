import com.fitzy.echonews.engine.audio.dsp.*
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import kotlin.test.*

class SpeechDspTest {
    private val fs = SpeechDsp.RATE
    private fun sine(hz: Double, amp: Double, n: Int = fs / 2, rate: Int = fs) = FloatArray(n) { (amp * sin(2 * PI * hz * it / rate)).toFloat() }
    /** Level of one frequency over the middle half of the signal. */
    private fun level(x: FloatArray, hz: Double, rate: Int = fs): Double {
        var re = 0.0; var im = 0.0
        val from = x.size / 4; val n = x.size / 2
        for (i in from until from + n) { val w = 2 * PI * hz * i / rate; re += x[i] * cos(w); im += x[i] * sin(w) }
        return 2 * hypot(re, im) / n
    }
    private fun gainDb(hz: Double, amp: Double = 0.04) =
        20 * log10(level(SpeechDsp().process(Pcm(sine(hz, amp), fs)).samples, hz) / amp)

    @Test fun presenceBoost() { // F9-AC2
        for (f in listOf(1300.0, 2000.0, 2500.0, 3400.0)) assertTrue(abs(gainDb(f) - 6.5) < 0.5, "$f ${gainDb(f)}")
        for (f in listOf(1000.0, 4000.0)) assertTrue(gainDb(f) > 4.0, "$f ${gainDb(f)}")
        for (f in listOf(5500.0, 7000.0, 12000.0)) assertTrue(abs(gainDb(f)) < 0.2, "$f ${gainDb(f)}")
    }
    @Test fun warmthNeverCuts() { // F9-AC3
        for (f in listOf(120.0, 160.0, 200.0, 250.0)) assertTrue(gainDb(f) in 0.0..1.6, "$f ${gainDb(f)}")
    }
    @Test fun deEsserCutsOnlyTheSibilantBand() { // F9-AC4
        val loud = gainDb(6500.0, 0.5)
        assertTrue(loud < -4 && loud > -8.5, "$loud")
        val mix = sine(300.0, 0.1).zip(sine(6500.0, 0.4)) { a, b -> a + b }.toFloatArray()
        val out = SpeechDsp().process(Pcm(mix, fs)).samples
        assertTrue(abs(20 * log10(level(out, 300.0) / 0.1) - gainDb(300.0)) < 0.5)
    }
    @Test fun limiterHoldsTheCeiling() { // F9-AC5
        val out = SpeechDsp().process(Pcm(sine(2000.0, 1.0), fs)).samples
        assertTrue(out.maxOf { abs(it) } <= 10.0.pow(-1.0 / 20) + 1e-6)
    }
    @Test fun nextChunkStartsWarm() { // F9-AC6
        val all = sine(2000.0, 0.04, fs)
        val whole = SpeechDsp().process(Pcm(all, fs)).samples
        val d = SpeechDsp()
        d.process(Pcm(all.copyOfRange(0, fs / 2), fs))
        val second = d.process(Pcm(all.copyOfRange(fs / 2, fs), fs)).samples
        for (i in 0 until 2000) assertTrue(abs(second[i] - whole[fs / 2 + i]) < 0.002f, "at $i")
    }
    @Test fun resamplesTo48kFloat() { // F9-AC1
        val out = SpeechDsp().process(Pcm(sine(2000.0, 0.04, 11025, 22050), 22050))
        assertEquals(48000, out.rate); assertEquals(24000, out.samples.size)
        assertTrue(abs(20 * log10(level(out.samples, 2000.0) / 0.04) - 6.5) < 0.6)
    }
    @Test fun wavReadsInt16AndRoundTripsFloat() {
        val f = File.createTempFile("wav", ".wav").apply { deleteOnExit() }
        val b = ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(40).put("WAVEfmt ".toByteArray()).putInt(16)
        b.putShort(1).putShort(1).putInt(22050).putInt(44100).putShort(2).putShort(16)
        b.put("data".toByteArray()).putInt(0).putShort(16384).putShort(-16384) // unset data size
        f.writeBytes(b.array())
        val p = Wav.read(f); assertEquals(22050, p.rate); assertContentEquals(floatArrayOf(0.5f, -0.5f), p.samples)
        Wav.writeFloat(f, p); assertContentEquals(p.samples, Wav.read(f).samples)
    }
    @Test fun fasterThanRealTime() { // F9-AC8 on this computer only; the phone is still to be measured
        val x = Pcm(sine(440.0, 0.3, 22050 * 10, 22050), 22050)
        val t = System.nanoTime(); SpeechDsp().process(x)
        assertTrue((System.nanoTime() - t) / 1e9 < 3.0)
    }
}
