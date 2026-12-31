package org.alwird.engine

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Diagnoses a private field recording (FIELD=path). Prints only letters and counts, never audio. */
class FieldClipTest {
    @Test fun diagnose() {
        val path = System.getenv("FIELD"); assumeTrue(path != null && File(path).exists())
        val asr = File(System.getProperty("asr.dir"))
        val model = OnnxCtcModel(File(asr, "model.int8.onnx").readBytes(), File(asr, "tokens.txt").readText(), 4)
        val b = ByteBuffer.wrap(File(path!!).readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        val pcm = FloatArray(b.remaining()).also { b.get(it) }
        val padded = FloatArray(8000) + pcm + FloatArray(16000)
        fun text(rows: Array<FloatArray>): String {
            val sb = StringBuilder(); var last = 0
            for (r in rows) { var k = 0; for (i in r.indices) if (r[i] > r[k]) k = i; if (k != 0 && k != last) sb.append(model.alphabet[k]); last = k }
            return sb.toString().replace(ArabicText.WORD_SEPARATOR, ' ')
        }
        for (hop in listOf(160, 136, 120, 100, 80)) for (gain in listOf(0f, -1.5f, -3f, -5f, 2f))
            println("FIELD whole hop=$hop gain=$gain -> ${text(model.run(Fbank(hop).accept(padded), gain))}")
        val known = listOf("أستغفر الله وأتوب إليه", "أستغفر الله العظيم")
        for (hop in listOf(160, 136, 120, 100, 80)) for (cut in listOf(0f, -7f)) {
            val w = DhikrListener.Window(hop = hop, maxCut = cut)
            val out = listOf(.2f, .5f, 1f).map { s ->
                val l = DhikrListener(model, ListenerConfig("أستغفر الله", known, s), w)
                val at = ArrayList<String>(); var fed = 0
                for (c in padded.toList().chunked(1600)) { fed += c.size; val n = l.accept(c.toFloatArray()).size; if (n > 0) at += "%.1f:%d".format(fed / 16000f, n) }
                val rest = l.finish().size
                if (s == .5f) println("FIELD stream hop=$hop cut=$cut heard=${l.heard}")
                "$at+$rest"
            }
            println("FIELD stream hop=$hop cut=$cut counts@.2/.5/1 = $out")
        }
        model.close()
    }
}
