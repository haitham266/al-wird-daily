package org.alwird.engine

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Development aid (TUNE=1): searches window sizes and counting costs and prints the best settings. */
class TuningTest {
    private class Case(val group: String, val file: String, val target: String, val want: Int, val rivals: List<String>)

    @Test fun search() {
        assumeTrue(System.getenv("TUNE") == "1")
        val asr = File(System.getProperty("asr.dir")); val data = File(System.getProperty("eval.dir"))
        val model = OnnxCtcModel(File(asr, "model.int8.onnx").readBytes(), File(asr, "tokens.txt").readText())
        val phrases = File(data, "phrases.txt").readLines().filter { it.isNotBlank() }
        val cases = File(data, "manifest.tsv").readLines().filter { it.isNotBlank() }.map {
            val (g, f, t, n) = it.split('\t'); Case(g, f, t, n.toInt(), relatedPhrases(ListenerConfig(t, phrases)))
        }.filterIndexed { i, c -> c.group.startsWith("pace") || i % 4 == 0 }
        fun pcm(f: String): FloatArray {
            val b = ByteBuffer.wrap(File(data, f).readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            return FloatArray(b.remaining()).also { b.get(it) }
        }
        fun text(rows: List<FloatArray>): String {
            val sb = StringBuilder(); var last = 0
            for (r in rows) { var b = 0; for (k in r.indices) if (r[k] > r[b]) b = k; if (b != 0 && b != last) sb.append(model.alphabet[b]); last = b }
            return sb.toString().replace(ArabicText.WORD_SEPARATOR, ' ').trim()
        }
        val windows = ArrayList<DhikrListener.Window>()
        for (hop in listOf(160, 128, 104, 84)) for (cut in listOf(0f, -7f)) if (cut < 0 || hop == 160) windows += DhikrListener.Window(320, 64, 112, 0.5f, 2, hop, cut)
        windows += DhikrListener.Window(320, 48, 96, 0.5f, 2, 104, -7f)
        for (w in windows) {
            val rows = HashMap<String, List<FloatArray>>()
            cases.parallelStream().map { c ->
                val list = ArrayList<FloatArray>()
                val l = DhikrListener(model, ListenerConfig(c.target), w, { list += it }); l.accept(pcm(c.file)); l.finish()
                c.file to list
            }.toList().forEach { rows[it.first] = it.second }
            println("TUNE window $w")
            for (c in cases.filter { "pace-0.62" in it.group && it.target == "أستغفر الله" }.take(2)) println("TUNE   heard ${c.group}: ${text(rows[c.file]!!)}")
            class Result(val name: String, val score: Double, val detail: String)
            val grid = ArrayList<Pair<PhraseCounter.Tuning, Float>>()
            for (near in listOf(0.3f, 1f)) for (ha in listOf(0.35f, 0.8f)) for (last in listOf(0.45f, 0.65f))
                for (tol in listOf(0.2f, 0.25f, 0.3f, 0.35f, 0.4f)) grid += PhraseCounter.Tuning(neighbour = near, closingHa = ha, lastWordTolerance = last) to tol
            val results = grid.parallelStream().map { (t, tol) ->
                val err = java.util.TreeMap<String, Int>()
                for (c in cases) {
                    val counter = PhraseCounter(model.alphabet, listOf(c.target) + c.rivals, tol, t)
                    var n = 0
                    for (r in rows[c.file]!!) n += counter.accept(r).count { it.phrase == 0 }
                    n += counter.finish().count { it.phrase == 0 }
                    err.merge(c.group, abs(n - c.want), Int::plus)
                }
                val pos = err.filterKeys { !it.startsWith("neg") && !it.startsWith("~") }.values.sum(); val neg = err.filterKeys { it.startsWith("neg") }.values.sum()
                Result("near=${t.neighbour} ha=${t.closingHa} last=${t.lastWordTolerance} tol=$tol pos=$pos neg=$neg", pos + 1.5 * neg, err.toString())
            }.toList().sortedBy { it.score }
            for (r in results.take(4)) println("TUNE   ${r.name}\nTUNE      ${r.detail}")
        }
        model.close()
    }
}
