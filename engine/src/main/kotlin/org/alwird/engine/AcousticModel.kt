package org.alwird.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * Turns feature frames into per-frame letter log-probabilities.
 * Swap the implementation to change the speech model without touching the counter or the app.
 */
interface AcousticModel : Closeable {
    /** Letter for each output index; index 0 is the CTC blank. */
    val alphabet: CharArray

    /** Input frames per output frame. */
    val subsampling: Int

    /** One row per output frame, each with [alphabet].size log-probabilities. */
    fun run(frames: List<FloatArray>, gain: Float): Array<FloatArray>
}

/** quran-asr-tiny (MIT): a 16M-parameter Arabic letter CTC model, run fully on the device. */
class OnnxCtcModel(modelBytes: ByteArray, tokens: String, threads: Int = 1) : AcousticModel {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    override val alphabet: CharArray
    override val subsampling = 4

    init {
        val rows = tokens.lines().filter { it.isNotBlank() }.map {
            val cut = it.lastIndexOf(' ')
            it.substring(cut + 1).trim().toInt() to it.substring(0, cut)
        }
        alphabet = CharArray(rows.maxOf { it.first } + 1)
        for ((id, symbol) in rows) alphabet[id] = if (id == 0) '\u0000' else symbol[0]
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(threads)
            setInterOpNumThreads(1)
            // Spinning keeps a core busy between chunks; a counting session lasts minutes.
            addConfigEntry("session.intra_op.allow_spinning", "0")
        }
        session = env.createSession(modelBytes, options)
    }

    override fun run(frames: List<FloatArray>, gain: Float): Array<FloatArray> {
        val t = frames.size
        val input = FloatBuffer.allocate(t * Fbank.BINS)
        for (f in frames) for (v in f) input.put(v + gain)
        input.rewind()
        OnnxTensor.createTensor(env, input, longArrayOf(1, t.toLong(), Fbank.BINS.toLong())).use { x ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(t.toLong())), longArrayOf(1)).use { len ->
                session.run(mapOf("x" to x, "x_lens" to len)).use { result ->
                    @Suppress("UNCHECKED_CAST")
                    return (result[0].value as Array<Array<FloatArray>>)[0]
                }
            }
        }
    }

    override fun close() = session.close()
}
