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
        }.filterIndexed { i, _ -> i % 2 == 0 }
        fun pcm(f: String): FloatArray {
            val b = ByteBuffer.wrap(File(data, f).readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            return FloatArray(b.remaining()).also { b.get(it) }
        }
        fun text(rows: List<FloatArray>): String {
            val sb = StringBuilder(); var last = 0
            for (r in rows) { var b = 0; for (k in r.indices) if (r[k] > r[b]) b = k; if (b != 0 && b != last) sb.append(model.alphabet[b]); last = b }
            return sb.toString().replace(ArabicText.WORD_SEPARATOR, ' ').trim()
        }
        val reference = File(data, "sherpa.txt").readLines().associate { it.substringBefore('\t') to it.substringAfter('\t') }
        val windows = listOf(DhikrListener.Window(320, 64, 96, 0.5f, 2), DhikrListener.Window(320, 64, 160, 0.5f, 3), DhikrListener.Window(320, 64, 112, 0.5f, 2))
        val whole = cases.parallelStream().map { c ->
            ArabicText.similarity(text(model.run(Fbank().accept(pcm(c.file)), 0f).toList()), reference[c.file] ?: "")
        }.toList()
        println("TUNE feature check vs sherpa: mean similarity ${whole.average()}")
        for (w in windows) {
            val rows = HashMap<String, List<FloatArray>>()
            cases.parallelStream().map { c ->
                val list = ArrayList<FloatArray>()
                val l = DhikrListener(model, ListenerConfig(c.target), w, { list += it }); l.accept(pcm(c.file)); l.finish()
                c.file to list
            }.toList().forEach { rows[it.first] = it.second }
            val sim = cases.map { ArabicText.similarity(text(rows[it.file]!!), reference[it.file] ?: "").toDouble() }.average()
            println("TUNE window $w agreement with whole-file=$sim")
            class Result(val name: String, val score: Double, val detail: String)
            val grid = ArrayList<Pair<PhraseCounter.Tuning, Float>>()
            for (wrong in listOf(6f, 8f)) for (blank in listOf(5f, 6f, 7f)) for (last in listOf(0.4f, 0.5f, 0.6f)) for (pause in listOf(0.03f, 0.06f, 0.1f))
                for (tol in listOf(0.2f, 0.23f, 0.26f, 0.29f)) grid += PhraseCounter.Tuning(wrong = wrong, wrongAtBlank = blank, wordTolerance = 0.6f, lastWordTolerance = last, pause = pause) to tol
            val results = grid.parallelStream().map { (t, tol) ->
                val err = java.util.TreeMap<String, Int>()
                for (c in cases) {
                    val counter = PhraseCounter(model.alphabet, listOf(c.target) + c.rivals, tol, t)
                    var n = 0
                    for (r in rows[c.file]!!) n += counter.accept(r).count { it.phrase == 0 }
                    n += counter.finish().count { it.phrase == 0 }
                    if (c.group == "neg-incomplete" && n > 0) err.merge("~" + c.target.replace(" ", "_"), n, Int::plus)
                    err.merge(c.group, abs(n - c.want), Int::plus)
                }
                val pos = err.filterKeys { !it.startsWith("neg") && !it.startsWith("~") }.values.sum(); val neg = err.filterKeys { it.startsWith("neg") }.values.sum()
                Result("wrong=${t.wrong} blank=${t.wrongAtBlank} last=${t.lastWordTolerance} pause=${t.pause} tol=$tol pos=$pos neg=$neg", pos + 1.5 * neg, err.toString())
            }.toList().sortedBy { it.score }
            for (r in results.take(5)) println("TUNE   ${r.name}\nTUNE      ${r.detail}")
        }
        model.close()
    }
}
