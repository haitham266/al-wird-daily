package org.alwird.engine

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Runs the shipped model and counter on real audio files and reports measured accuracy. */
class VoiceEvaluationTest {
    private class Case(val group: String, val file: File, val target: String, val expected: Int)

    private fun read(f: File): FloatArray {
        val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(b.remaining()).also { b.get(it) }
    }

    @Test fun measuredAccuracy() {
        val asr = File(System.getProperty("asr.dir"))
        val data = File(System.getProperty("eval.dir"))
        assumeTrue("needs model and eval data", File(asr, "model.int8.onnx").exists() && File(data, "manifest.tsv").exists())
        val model = OnnxCtcModel(File(asr, "model.int8.onnx").readBytes(), File(asr, "tokens.txt").readText())
        val phrases = File(data, "phrases.txt").readLines().filter { it.isNotBlank() } + KnownPhrases.all
        val cases = File(data, "manifest.tsv").readLines().filter { it.isNotBlank() }.map {
            val (g, f, t, n) = it.split('\t'); Case(g, File(data, f), t, n.toInt())
        }
        val report = StringBuilder("| المجموعة | المقاطع | المتوقع | المعدود | الخطأ المطلق | مقاطع مضبوطة |\n|---|---|---|---|---|---|\n")
        var audio = 0.0; var spent = 0L
        val levels = listOf(0.2f, 0.5f, 1f)
        val delays = java.util.Collections.synchronizedList(ArrayList<Double>())
        val errorAtDefault = HashMap<String, Pair<Int, Int>>()
        for (level in levels) for ((group, list) in cases.groupBy { it.group }) {
            var want = 0; var got = 0; var err = 0; var exact = 0
            val t0 = System.nanoTime()
            val counts = list.parallelStream().map { c ->
                val pcm = read(c.file)
                val l = DhikrListener(model, ListenerConfig(c.target, phrases, level))
                var n = 0
                var seen = 0
                var at = 0
                val chunk = FloatArray(1600)
                while (at < pcm.size) {
                    val len = minOf(1600, pcm.size - at)
                    System.arraycopy(pcm, at, chunk, 0, len)
                    at += len
                    val hits = l.accept(chunk, len)
                    n += hits.size
                    // When the number on the screen first rises, including not-yet-confirmed repetitions.
                    val shown = n + l.tentative
                    if (level == 0.5f && c.expected > 0 && shown > seen) { for (h in (hits + l.newest()).takeLast(shown - seen)) delays += at / 16000.0 - h.endFrame * l.secondsPerFrame; seen = shown }
                }
                n += l.finish().size
                if (level == 0.5f && n != c.expected) println("MISS ${c.group} ${c.file.name} want=${c.expected} got=$n target=${c.target} heard=${l.heard.take(260)}")
                n
            }.toList()
            spent += System.nanoTime() - t0
            for ((c, n) in list.zip(counts)) { want += c.expected; got += n; err += abs(n - c.expected); if (n == c.expected) exact++; audio += c.file.length() / 64000.0 }
            if (level == 0.5f) errorAtDefault[group] = err to want
            val name = if (level == 0.5f) group else "$group (حساسية ${(level * 100).toInt()}%)"
            report.append("| $name | ${list.size} | $want | $got | $err | $exact |\n")
        }
        report.append("\nزمن المعالجة: ${"%.3f".format(spent / 1e9 / audio)} من مدة الصوت على خادم بأربع أنوية\n\nالتأخير بعد انتهاء النطق: المتوسط ${"%.2f".format(delays.average())} ث، و95% خلال ${"%.2f".format(delays.sorted()[delays.size * 95 / 100])} ث\n")
        println("REPORT-BEGIN\n$report\nREPORT-END")
        File(data, "report.md").writeText(report.toString())
        val counting = errorAtDefault.filterKeys { !it.startsWith("neg") }.values
        val rate = counting.sumOf { it.first }.toDouble() / counting.sumOf { it.second }
        println("counting error rate = $rate")
        assertTrue("counting error rate $rate is above the agreed limit", rate < System.getProperty("eval.limit", "0.10").toDouble())
        model.close()
    }
}
