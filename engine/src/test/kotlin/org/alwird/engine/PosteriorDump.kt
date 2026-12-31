package org.alwird.engine

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Development aid: writes model outputs for several window sizes so the counter can be tuned offline. */
class PosteriorDump {
    @Test fun dump() {
        assumeTrue(System.getenv("DUMP") == "1")
        val asr = File(System.getProperty("asr.dir")); val data = File(System.getProperty("eval.dir"))
        val model = OnnxCtcModel(File(asr, "model.int8.onnx").readBytes(), File(asr, "tokens.txt").readText(), 4)
        for ((name, w) in listOf("a" to DhikrListener.Window(), "b" to DhikrListener.Window(240, 48, 64), "c" to DhikrListener.Window(320, 64, 80), "d" to DhikrListener.Window(160, 48, 80))) {
            File(data, "post-$name").mkdirs()
            for (line in File(data, "manifest.tsv").readLines()) {
                val f = line.split('\t')[1]
                val b = ByteBuffer.wrap(File(data, f).readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                val pcm = FloatArray(b.remaining()).also { b.get(it) }
                File(data, "post-$name/$f").outputStream().buffered().use { out ->
                    val l = DhikrListener(model, ListenerConfig("سبحان الله"), w) { row -> for (v in row) out.write((-v * 16).toInt().coerceIn(0, 255)) }
                    l.accept(pcm); l.finish()
                }
            }
        }
        model.close()
    }
}
