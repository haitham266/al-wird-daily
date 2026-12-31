package org.alwird.daily.counter

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlin.math.log10
import kotlin.math.sqrt

/** A short in-memory recording for calibration and dictation. It is never written to storage. */
class Recorder {
    val level = MutableStateFlow(0f)
    @Volatile private var stop = false

    fun stop() { stop = true }

    /** Returns up to [seconds] of 16 kHz audio, or null when the microphone is not available. */
    @SuppressLint("MissingPermission")
    suspend fun record(seconds: Int = 40): FloatArray? = withContext(Dispatchers.IO) {
        stop = false
        val r = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, 32000)
        } catch (e: IllegalArgumentException) { return@withContext null }
        try {
            if (r.state != AudioRecord.STATE_INITIALIZED) return@withContext null
            r.startRecording()
            val out = FloatArray(16000 * seconds)
            val chunk = ShortArray(1600)
            var size = 0
            while (!stop && size + chunk.size <= out.size) {
                val n = r.read(chunk, 0, chunk.size)
                if (n <= 0) break
                var e = 0.0
                for (i in 0 until n) { val v = chunk[i] / 32768f; out[size++] = v; e += v * v }
                level.value = ((20 * log10(sqrt(e / n) + 1e-6) + 60) / 50).toFloat().coerceIn(0f, 1f)
            }
            if (size == 0) null else out.copyOf(size)
        } finally { r.release(); level.value = 0f }
    }
}
