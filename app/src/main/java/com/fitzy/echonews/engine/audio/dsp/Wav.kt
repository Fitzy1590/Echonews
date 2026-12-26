package com.fitzy.echonews.engine.audio.dsp

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Mono samples in [-1, 1]. */
class Pcm(val samples: FloatArray, val rate: Int)

/** RIFF/WAVE reader (8, 16, 24, 32-bit integer or 32-bit float; channels are averaged) and float writer. */
object Wav {
    fun read(file: File): Pcm {
        val b = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        require(b.capacity() >= 12 && b.getInt(0) == RIFF && b.getInt(8) == WAVE) { "Not a WAV file" }
        var pos = 12; var format = 0; var channels = 0; var rate = 0; var bits = 0
        while (pos + 8 <= b.capacity()) {
            val id = b.getInt(pos); var size = b.getInt(pos + 4); val body = pos + 8
            if (id == FMT) {
                format = b.getShort(body).toInt() and 0xFFFF; channels = b.getShort(body + 2).toInt()
                rate = b.getInt(body + 4); bits = b.getShort(body + 14).toInt()
                if (format == 0xFFFE) format = b.getShort(body + 24).toInt() // extensible
            } else if (id == DATA) {
                require(channels > 0 && rate > 0) { "WAV data before format" }
                val float = format == 3 && bits == 32
                require(float || format == 1 && bits in listOf(8, 16, 24, 32)) { "Unsupported WAV format $format/$bits" }
                if (size <= 0 || size > b.capacity() - body) size = b.capacity() - body // some engines leave it unset
                val step = bits / 8
                val out = FloatArray(size / (step * channels))
                var p = body
                for (i in out.indices) {
                    var sum = 0f
                    repeat(channels) {
                        sum += when {
                            float -> b.getFloat(p)
                            bits == 8 -> ((b.get(p).toInt() and 0xFF) - 128) / 128f
                            bits == 16 -> b.getShort(p) / 32768f
                            bits == 24 -> ((b.get(p).toInt() and 0xFF) or ((b.get(p + 1).toInt() and 0xFF) shl 8) or (b.get(p + 2).toInt() shl 16)) / 8388608f
                            else -> b.getInt(p) / 2147483648f
                        }
                        p += step
                    }
                    out[i] = sum / channels
                }
                return Pcm(out, rate)
            }
            pos = body + size + (size and 1)
        }
        error("WAV has no data")
    }

    fun writeFloat(file: File, pcm: Pcm) {
        val data = pcm.samples.size * 4
        val b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(RIFF).putInt(36 + data).putInt(WAVE).putInt(FMT).putInt(16)
        b.putShort(3).putShort(1).putInt(pcm.rate).putInt(pcm.rate * 4).putShort(4).putShort(32)
        b.putInt(DATA).putInt(data)
        for (s in pcm.samples) b.putFloat(s)
        file.writeBytes(b.array())
    }

    /** Reads only the 44-byte header for our own float files; anything else is decoded. */
    fun durationMs(file: File): Long {
        val h = ByteArray(44)
        val got = file.inputStream().use { it.read(h) }
        val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
        val ours = got == 44 && b.getInt(0) == RIFF && b.getInt(12) == FMT && b.getShort(20).toInt() == 3 &&
            b.getShort(22).toInt() == 1 && b.getShort(34).toInt() == 32 && b.getInt(36) == DATA && b.getInt(24) > 0
        if (ours) return b.getInt(40) / 4 * 1000L / b.getInt(24)
        return read(file).let { it.samples.size * 1000L / it.rate }
    }

    private const val RIFF = 0x46464952; private const val WAVE = 0x45564157
    private const val FMT = 0x20746d66; private const val DATA = 0x61746164
}
