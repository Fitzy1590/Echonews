package com.fitzy.echonews.engine.audio.dsp

import kotlin.math.*

/**
 * Offline speech chain (SPEC F9): 48 kHz resample, low shelf, presence FIR, de-esser, limiter.
 * One instance per story; the tail of each chunk warms up the filters for the next.
 * All FIR and look-ahead delay is compensated, so output length follows input length.
 */
class SpeechDsp {
    private var tail = FloatArray(0)
    private var tailRate = 0

    fun process(input: Pcm): Pcm {
        val pre = if (input.rate == tailRate) tail else FloatArray(0)
        val x = resample(pre + input.samples, input.rate, RATE)
        val warm = (pre.size.toLong() * RATE / input.rate).toInt()
        val keep = min(input.samples.size, input.rate / 10)
        tail = input.samples.copyOfRange(input.samples.size - keep, input.samples.size); tailRate = input.rate
        val y = limit(deEss(fir(shelf(x), presence)))
        return Pcm(y.copyOfRange(warm, y.size), RATE)
    }

    companion object {
        const val RATE = 48000
        private const val TAPS = 255
        private const val LOOKAHEAD = 96 // 2 ms
        private val CEILING = 10.0.pow(-1.0 / 20).toFloat()
        private val DEESS_THRESHOLD = 10.0.pow(-24.0 / 20).toFloat()
        private val DEESS_MIN_GAIN = 10.0.pow(-8.0 / 20).toFloat()

        private val presence by lazy {
            val g = 10.0.pow(6.5 / 20)
            design(listOf(0.0 to 1.0, 700.0 to 1.0, 1100.0 to g, 3700.0 to g, 4600.0 to 1.0, 24000.0 to 1.0))
        }
        private val sibilance by lazy {
            design(listOf(0.0 to 0.0, 4500.0 to 0.0, 5000.0 to 1.0, 8000.0 to 1.0, 8500.0 to 0.0, 24000.0 to 0.0))
        }

        /** Linear-phase FIR from a piecewise-linear magnitude, Hamming windowed. */
        private fun design(points: List<Pair<Double, Double>>): FloatArray {
            val grid = 4096
            val amp = DoubleArray(grid) { k ->
                val f = (k + 0.5) / grid * RATE / 2
                val i = points.indexOfLast { it.first <= f }.coerceIn(0, points.size - 2)
                val (f0, a0) = points[i]; val (f1, a1) = points[i + 1]
                a0 + (a1 - a0) * (f - f0) / (f1 - f0)
            }
            val mid = TAPS / 2
            return FloatArray(TAPS) { n ->
                var sum = 0.0
                for (k in 0 until grid) sum += amp[k] * cos(PI * (k + 0.5) / grid * (n - mid))
                (sum / grid * (0.54 - 0.46 * cos(2 * PI * n / (TAPS - 1)))).toFloat()
            }
        }

        private fun fir(x: FloatArray, h: FloatArray): FloatArray {
            val mid = h.size / 2
            return FloatArray(x.size) { n ->
                var sum = 0f
                if (n >= mid && n + mid < x.size) { // linear phase: h is symmetric, so one multiply serves two taps
                    for (k in 0 until mid) sum += h[k] * (x[n + mid - k] + x[n - mid + k])
                    sum += h[mid] * x[n]
                } else for (k in max(0, n + mid - x.size + 1)..min(h.size - 1, n + mid)) sum += h[k] * x[n + mid - k]
                sum
            }
        }

        /** RBJ low shelf, +1.5 dB below about 220 Hz. */
        private fun shelf(x: FloatArray): FloatArray {
            val a = 10.0.pow(1.5 / 40); val w = 2 * PI * 220 / RATE; val c = cos(w)
            val q = 2 * sqrt(a) * sin(w) / 2 * sqrt(2.0)
            val a0 = (a + 1) + (a - 1) * c + q
            val b0 = a * ((a + 1) - (a - 1) * c + q) / a0; val b1 = 2 * a * ((a - 1) - (a + 1) * c) / a0
            val b2 = a * ((a + 1) - (a - 1) * c - q) / a0
            val a1 = -2 * ((a - 1) + (a + 1) * c) / a0; val a2 = ((a + 1) + (a - 1) * c - q) / a0
            var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
            return FloatArray(x.size) { n ->
                val v = x[n].toDouble()
                val y = b0 * v + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
                x2 = x1; x1 = v; y2 = y1; y1 = y
                y.toFloat()
            }
        }

        /** Turns down only the 5-8 kHz band, by up to 8 dB (4:1), when it exceeds the threshold. */
        private fun deEss(x: FloatArray): FloatArray {
            val band = fir(x, sibilance)
            val release = exp(-1.0 / (0.060 * RATE)).toFloat(); val attack = exp(-1.0 / (0.001 * RATE)).toFloat()
            var env = 0f
            val gain = FloatArray(x.size) { n ->
                val v = abs(band[n])
                env = if (v > env) attack * env + (1 - attack) * v else release * env + (1 - release) * v
                if (env <= DEESS_THRESHOLD) 1f else max(DEESS_MIN_GAIN, (env / DEESS_THRESHOLD).pow(-0.75f))
            }
            return FloatArray(x.size) { n -> x[n] - band[n] * (1 - gain[min(n + LOOKAHEAD, x.size - 1)]) }
        }

        /** Look-ahead peak limiter: the gain is in place before the peak arrives, so no sample passes the ceiling. */
        private fun limit(x: FloatArray): FloatArray {
            val n = x.size
            val need = FloatArray(n) { if (abs(x[it]) > CEILING) CEILING / abs(x[it]) else 1f }
            val held = FloatArray(n)
            val q = ArrayDeque<Int>() // sliding minimum of need[i .. i+LOOKAHEAD]
            var next = 0
            val release = 1f / (0.050f * RATE)
            var last = 1f
            for (i in 0 until n) {
                while (next < n && next <= i + LOOKAHEAD) { while (q.isNotEmpty() && need[q.last()] >= need[next]) q.removeLast(); q.addLast(next++) }
                while (q.first() < i) q.removeFirst()
                last = min(need[q.first()], last + (1 - last) * release)
                held[i] = last
            }
            var sum = 0.0
            return FloatArray(n) { i ->
                sum += held[i]
                if (i > LOOKAHEAD) sum -= held[i - LOOKAHEAD - 1]
                (x[i] * (sum / min(i + 1, LOOKAHEAD + 1)).toFloat()).coerceIn(-CEILING, CEILING)
            }
        }

        /** Windowed-sinc resampler with a 512-phase table. */
        fun resample(x: FloatArray, from: Int, to: Int): FloatArray {
            if (from == to || x.isEmpty()) return x
            val half = 16; val phases = 512
            val cut = min(1.0, to.toDouble() / from)
            val table = Array(phases) { p ->
                val row = DoubleArray(half * 2) { k ->
                    val t = k - half + 1 - p.toDouble() / phases
                    val s = if (t == 0.0) 1.0 else sin(PI * cut * t) / (PI * cut * t)
                    s * cut * (0.5 + 0.5 * cos(PI * t / half))
                }
                val dc = row.sum()
                FloatArray(row.size) { (row[it] / dc).toFloat() }
            }
            return FloatArray((x.size.toLong() * to / from).toInt()) { n ->
                val pos = n.toLong() * from
                val i = (pos / to).toInt()
                val row = table[((pos % to) * phases / to).toInt()]
                var sum = 0f
                for (k in row.indices) sum += row[k] * x[(i - half + 1 + k).coerceIn(0, x.size - 1)]
                sum
            }
        }
    }
}
