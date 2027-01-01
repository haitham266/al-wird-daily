package org.alwird.engine

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max

/**
 * Development aid (ALIGN=1): finds where each ayah begins in the recording of a whole surah, by aligning the
 * letters of the mushaf to what the app's own speech model hears. Reciters with known timings measure its error.
 */
class AlignTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
    private val assets = File(root, "app/src/main/assets")
    private val asr = File(System.getProperty("asr.dir"))
    private val counts = File(assets, "quran/surahs.txt").readLines().filter { it.isNotEmpty() }.map { it.split('|')[3].toInt() }
    private val text = File(assets, "quran/simple.txt").readLines().filter { it.isNotEmpty() }
    private val names = mapOf('ا' to "الف", 'ل' to "لام", 'م' to "ميم", 'ص' to "صاد", 'ر' to "را", 'ك' to "كاف", 'ه' to "ها", 'ي' to "يا", 'ع' to "عين", 'ط' to "طا", 'س' to "سين", 'ح' to "حا", 'ق' to "قاف", 'ن' to "نون")
    private val opening = setOf("الم", "المص", "الر", "المر", "كهيعص", "طه", "طسم", "طس", "يس", "ص", "حم", "عسق", "ق", "ن")

    private fun ayahs(surah: Int): List<List<String>> {
        val from = counts.take(surah - 1).sum()
        return List(counts[surah - 1]) { a ->
            // The text writes the basmala in front of the first ayah.
            val w = ArabicText.words(text[from + a]).let { if (a == 0 && surah != 1 && surah != 9) { check(it.take(1) == listOf("بسم")); it.drop(4) } else it }
            if (w.isNotEmpty() && a < 2 && w[0] in opening && surah != 94 && surah != 105 && !(w[0] == "ق" && surah != 50) && !(w[0] == "ن" && surah != 68)) w[0].map { names.getValue(it) } + w.drop(1) else w
        }
    }

    /** Letter scores of a whole recording, in windows that overlap so that no letter is heard at an edge. */
    private fun hear(model: AcousticModel, url: String): Array<FloatArray> {
        val p = ProcessBuilder("ffmpeg", "-nostdin", "-v", "error", "-reconnect", "1", "-i", url, "-ac", "1", "-ar", "16000", "-f", "s16le", "-").redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val bytes = p.inputStream.readBytes(); p.waitFor()
        val pcm = FloatArray(bytes.size / 2) { ((bytes[it * 2 + 1].toInt() shl 8) or (bytes[it * 2].toInt() and 255)) / 32768f }
        val frames = Fbank().accept(pcm)
        val rows = Array(frames.size / 4) { FLOOR }
        val size = 1600; val edge = 200; var at = 0
        while (at < frames.size) {
            val part = frames.subList(at, minOf(at + size, frames.size))
            if (part.size < 40) break
            val out = model.run(part, 0f)
            val lo = if (at == 0) 0 else edge / 4; val hi = if (at + size >= frames.size) out.size else (size - edge) / 4
            for (k in lo until minOf(hi, out.size)) if (at / 4 + k < rows.size) rows[at / 4 + k] = out[k]
            at += size - 2 * edge
        }
        return rows
    }

    private class Found(val starts: IntArray, val heard: FloatArray, val end: Int, val score: Float)

    private fun align(rows: Array<FloatArray>, alphabet: CharArray, ayahs: List<List<String>>): Found {
        val id = HashMap<Char, Int>(); alphabet.forEachIndexed { i, c -> id[c] = i }
        val sep = id.getValue(ArabicText.WORD_SEPARATOR)
        val tok = ArrayList<Int>(); val open = ArrayList<Boolean>(); val first = IntArray(ayahs.size)
        ayahs.forEachIndexed { a, words -> first[a] = tok.size; for (w in words) w.forEachIndexed { i, c -> tok += id.getValue(c); open += i == 0 } }
        val n = tok.size; val states = 2 * n + 1; val t = rows.size
        // State 2i is the gap before letter i, state 2i+1 the letter itself.
        val half = max(2500, states / 4); val width = minOf(states, 2 * half)
        val lo = IntArray(t) { ((it.toLong() * states / t).toInt() - half).coerceIn(0, states - width) }
        val back = Array(t) { ByteArray(width) }
        var prev = FloatArray(states) { NO }; var cur = FloatArray(states) { NO }
        for (f in 0 until t) {
            val r = rows[f]; var top = NO; for (v in r) if (v > top) top = v
            java.util.Arrays.fill(cur, NO)
            for (s in lo[f] until lo[f] + width) {
                var best = NO; var step = 0
                if (f == 0) { if (s <= 1) best = 0f }
                else {
                    best = prev[s]
                    if (s > 0 && prev[s - 1] > best) { best = prev[s - 1]; step = 1 }
                    if (s > 1 && s % 2 == 1 && tok[s / 2] != tok[s / 2 - 1] && prev[s - 2] > best) { best = prev[s - 2]; step = 2 }
                }
                if (best == NO) continue
                val e = if (s % 2 == 1) max(r[tok[s / 2]], LOW)
                else if (s == states - 1 || open[s / 2]) maxOf(r[0], r[sep], top - OTHER) // words not in the text: isti'adha, basmala, repetitions
                else r[0]
                cur[s] = best + max(e, LOW); back[f][s - lo[f]] = step.toByte()
            }
            val x = prev; prev = cur; cur = x
        }
        var s = if (prev[states - 1] >= prev[states - 2]) states - 1 else states - 2
        val score = prev[s]
        check(score > NO) { "no path" }
        val begin = IntArray(n) { -1 }; val good = BooleanArray(n); var end = -1
        for (f in t - 1 downTo 0) {
            if (s % 2 == 1) { val i = s / 2; begin[i] = f; if (end < 0) end = f; if (rows[f].max() - rows[f][tok[i]] < 2f) good[i] = true }
            s -= back[f][s - lo[f]]
        }
        val last = IntArray(ayahs.size) { a -> (if (a + 1 < ayahs.size) first[a + 1] else n) }
        return Found(IntArray(ayahs.size) { begin[first[it]] * 40 }, FloatArray(ayahs.size) { a -> (first[a] until last[a]).count { good[it] }.toFloat() / (last[a] - first[a]) }, end * 40, score)
    }

    /** Most recordings open with the basmala, some do not: the reading that fits better wins. */
    private fun best(rows: Array<FloatArray>, alphabet: CharArray, surah: Int): Found {
        val plain = align(rows, alphabet, ayahs(surah))
        if (surah == 1 || surah == 9) return plain
        val with = align(rows, alphabet, listOf(ArabicText.words("بسم الله الرحمن الرحيم")) + ayahs(surah))
        return if (with.score > plain.score) Found(with.starts.drop(1).toIntArray(), with.heard.drop(1).toFloatArray(), with.end, with.score) else plain
    }

    @Test fun align() {
        assumeTrue(System.getenv("ALIGN") == "1")
        val bytes = File(asr, "model.int8.onnx").readBytes(); val tokens = File(asr, "tokens.txt").readText()
        val jobs = ArrayList<Triple<String, Int, String>>()
        val cdn = "https://cdn.mp3quran.net/"
        for (s in listOf(1, 18, 31, 36, 41, 50, 55, 56, 67, 75, 78, 87, 93, 99, 105, 112)) { jobs += Triple("lahoni", s, cdn + "audio/mustafa-lahouni/r1/"); jobs += Triple("yamani", s, cdn + "audio/wadee-yamani/r1/") }
        for (s in listOf(1) + (41..114)) jobs += Triple("shukri", s, "https://media.way2quran.com/abdulaziz-shukri/warsh-an-nafi/")
        for (s in listOf(1, 18, 19, 31, 49, 50, 51, 55, 56, 66, 67, 72, 75, 87, 89, 112)) jobs += Triple("suhaim", s, cdn + "download/audio/abdelaziz-sheim/r1/")
        val pool = Executors.newFixedThreadPool(4)
        val models = ThreadLocal.withInitial { OnnxCtcModel(bytes, tokens) }
        val errors = HashMap<String, ArrayList<Int>>()
        jobs.map { (who, s, base) -> pool.submit(Callable {
            try {
                val m = models.get(); val rows = hear(m, "$base${"%03d".format(s)}.mp3"); val r = best(rows, m.alphabet, s)
                val line = StringBuilder("ALIGN $who|$s|${r.end}|${r.starts.joinToString(",")}|${r.heard.joinToString(",") { "%.0f".format(it * 100) }}|${rows.size * 40}")
                File(assets, "timings/$who.txt").takeIf { it.exists() }?.useLines { l -> l.first { it.startsWith("$s|") } }?.let { known ->
                    val want = known.split('|')[2].split(',').map { it.toInt() }
                    val e = r.starts.mapIndexed { i, v -> v - want[i] }
                    synchronized(errors) { errors.getOrPut(who) { ArrayList() } += e }
                    line.append("|off ").append(e.filter { abs(it) > 1500 }.size).append(" of ").append(e.size)
                }
                println(line)
            } catch (e: Exception) { println("ALIGN FAILED $who $s $e") }
        }) }.forEach { it.get() }
        for ((who, e) in errors) { val x = e.sorted(); println("ALIGN error $who n=${x.size} p5=${x[x.size / 20]} median=${x[x.size / 2]} p95=${x[x.size * 19 / 20]} within500=${x.count { abs(it - x[x.size / 2]) < 500 }} within1500=${x.count { abs(it - x[x.size / 2]) < 1500 }}") }
    }

    private companion object { const val NO = -1e30f; const val LOW = -7f; const val OTHER = 1.5f; val FLOOR = FloatArray(31) { -3.4f } }
}
