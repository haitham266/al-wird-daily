package org.alwird.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Streaming Kaldi-compatible log-mel filterbank: 16 kHz, 25 ms window, 10 ms hop, 80 bins.
 * Matches the features the acoustic model was trained on.
 */
class Fbank(
    /** Samples between frames. Fewer than [HOP] shows fast speech to the model at a calmer pace, at the same pitch. */
    private val hop: Int = HOP,
) {
    companion object {
        const val SAMPLE_RATE = 16000
        const val BINS = 80
        const val HOP = 160
        const val WINDOW = 400
        private const val FFT = 512
        private const val EPS = 1.1920929e-7f
        private const val LEAD = 120

        private fun mel(f: Double) = 1127.0 * ln(1.0 + f / 700.0)
    }

    private val window = FloatArray(WINDOW) {
        (0.5 - 0.5 * cos(2.0 * PI * it / (WINDOW - 1))).pow(0.85).toFloat()
    }
    private val firstBin = IntArray(BINS)
    private val weights: Array<FloatArray>
    private val cosT = FloatArray(FFT / 2) { cos(-2.0 * PI * it / FFT).toFloat() }
    private val sinT = FloatArray(FFT / 2) { sin(-2.0 * PI * it / FFT).toFloat() }
    private val re = FloatArray(FFT)
    private val im = FloatArray(FFT)

    private var pending = FloatArray(SAMPLE_RATE)
    private var pendingSize = LEAD // the first frame is centred on the first hop

    init {
        val low = mel(20.0)
        val high = mel(SAMPLE_RATE / 2.0 - 400.0)
        val delta = (high - low) / (BINS + 1)
        val binWidth = SAMPLE_RATE.toDouble() / FFT
        weights = Array(BINS) { b ->
            val left = low + b * delta
            val center = left + delta
            val right = center + delta
            val list = ArrayList<Float>()
            var first = -1
            for (i in 0 until FFT / 2) {
                val m = mel(binWidth * i)
                if (m > left && m < right) {
                    if (first < 0) first = i
                    list += (if (m <= center) (m - left) / delta else (right - m) / delta).toFloat()
                }
            }
            firstBin[b] = max(first, 0)
            list.toFloatArray()
        }
    }

    fun reset() {
        pending.fill(0f)
        pendingSize = LEAD
    }

    /** Adds samples in -1..1 and returns every newly completed frame of [BINS] values. */
    fun accept(samples: FloatArray, count: Int = samples.size): List<FloatArray> {
        if (pendingSize + count > pending.size) pending = pending.copyOf((pendingSize + count) * 2)
        System.arraycopy(samples, 0, pending, pendingSize, count)
        pendingSize += count
        val frames = ArrayList<FloatArray>()
        var start = 0
        while (start + WINDOW <= pendingSize) {
            frames += frame(start)
            start += hop
        }
        System.arraycopy(pending, start, pending, 0, pendingSize - start)
        pendingSize -= start
        return frames
    }

    private fun frame(start: Int): FloatArray {
        var mean = 0f
        for (i in 0 until WINDOW) mean += pending[start + i]
        mean /= WINDOW
        for (i in 0 until WINDOW) {
            val cur = pending[start + i] - mean
            val before = if (i == 0) cur else pending[start + i - 1] - mean
            re[i] = (cur - 0.97f * before) * window[i]
        }
        re.fill(0f, WINDOW, FFT)
        im.fill(0f)
        fft()
        val out = FloatArray(BINS)
        for (b in 0 until BINS) {
            var e = 0f
            val w = weights[b]
            val first = firstBin[b]
            for (k in w.indices) {
                val i = first + k
                e += w[k] * (re[i] * re[i] + im[i] * im[i])
            }
            out[b] = ln(max(e, EPS))
        }
        return out
    }

    private fun fft() {
        var j = 0
        for (i in 1 until FFT) {
            var bit = FFT shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) {
                val r = re[i]; re[i] = re[j]; re[j] = r
                val m = im[i]; im[i] = im[j]; im[j] = m
            }
        }
        var len = 2
        while (len <= FFT) {
            val half = len / 2
            val step = FFT / len
            var i = 0
            while (i < FFT) {
                for (k in 0 until half) {
                    val c = cosT[k * step]
                    val s = sinT[k * step]
                    val a = i + k
                    val b = a + half
                    val tr = re[b] * c - im[b] * s
                    val ti = re[b] * s + im[b] * c
                    re[b] = re[a] - tr; im[b] = im[a] - ti
                    re[a] += tr; im[a] += ti
                }
                i += len
            }
            len = len shl 1
        }
    }

    /** Energy of the main speech band (about 150 Hz to 3 kHz) in natural-log units. */
    object Energy {
        private const val FROM = 5
        private const val TO = 52
        fun of(frame: FloatArray): Float {
            var sum = 0.0
            for (i in FROM until TO) sum += exp(frame[i].toDouble())
            return ln(sum / (TO - FROM) + 1e-10).toFloat()
        }
    }
}
