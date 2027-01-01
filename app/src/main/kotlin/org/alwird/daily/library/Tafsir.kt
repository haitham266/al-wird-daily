package org.alwird.daily.library

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.alwird.daily.WirdApp
import org.json.JSONArray
import org.json.JSONException
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class TafsirBook(val slug: String, val title: String, val author: String, val died: Int, val ayahs: Int, val kb: Int, val lastSurah: Int, val note: String, val bundled: Boolean) {
    /** What readers call it: the book and its author. */
    val full get() = if (bundled && died == 0) title else "$title، $author"
}

/** One piece of commentary; most works explain several ayahs together. */
data class Passage(val from: Int, val to: Int, val text: String) {
    /** The text by paragraphs. Only signs of the printed page are left out, never a word of the commentary. */
    val parts: List<String> by lazy {
        text.replace(pageSign, "").split('\n').map { it.trim() }.filter { it.isNotEmpty() && !rule.matches(it) }.flatMap(::pieces)
    }
    val whole get() = text.replace(pageSign, "").split('\n').filter { !rule.matches(it.trim()) }.joinToString("\n").trim()

    private companion object {
        val pageSign = Regex("""\(p-[\d٠-٩]+\)|^صفحة [\d٠-٩]+$""", RegexOption.MULTILINE)
        val rule = Regex("""[*_\-=\s]+""")
        const val LONG = 1400
        /** A paragraph of many pages is laid out in pieces, cut where a sentence ends. */
        fun pieces(s: String): List<String> {
            val out = ArrayList<String>(); var a = 0
            while (s.length - a > LONG + 400) {
                val w = a + LONG / 2..a + LONG
                val cut = w.reversed().firstOrNull { s[it] in ".؟!" && s[it + 1] == ' ' } ?: w.reversed().firstOrNull { s[it] in "،؛:" && s[it + 1] == ' ' } ?: w.reversed().firstOrNull { s[it] == ' ' } ?: (a + LONG)
                out += s.substring(a, cut + 1).trim(); a = cut + 1
            }
            out += s.substring(a).trim()
            return out
        }
    }
}

class Tafsir(private val app: WirdApp) {
    val all: List<TafsirBook> by lazy {
        app.assets.open("tafsir/index.tsv").bufferedReader().useLines { l ->
            l.filter { it.isNotEmpty() }.map { it.split('\t') }.map { TafsirBook(it[0], it[1], it[2], it[3].toIntOrNull() ?: 0, it[4].toInt(), it[5].toInt(), it[6].toInt(), it[7], it[8] == "b") }.toList()
        }
    }
    fun of(slug: String) = all.firstOrNull { it.slug == slug } ?: all.first()

    val transfers = MutableStateFlow<Map<String, Transfer>>(emptyMap())
    val version = MutableStateFlow(0)
    private val jobs = HashMap<String, Job>()
    private val root get() = File(app.filesDir, "tafsir")
    private fun file(slug: String, surah: Int) = File(root, "$slug/$surah.bin")

    private val cache = object : LinkedHashMap<String, List<Passage>>(8, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, List<Passage>>) = size > 4 }

    /** How many surahs of a downloaded tafsir are on the phone. */
    fun saved(t: TafsirBook) = if (t.bundled) t.lastSurah else File(root, t.slug).list { _, n -> n.endsWith(".bin") }?.size ?: 0
    fun bytes(): Long = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** The commentary of a surah, from the phone or, the first time, from the internet. */
    suspend fun surah(t: TafsirBook, surah: Int): List<Passage> = withContext(Dispatchers.IO) {
        val key = "${t.slug}/$surah"
        synchronized(cache) { cache[key] }?.let { return@withContext it }
        val f = file(t.slug, surah)
        if (!t.bundled && !f.exists()) fetch(t, surah)
        val list = (if (t.bundled) app.assets.open("tafsir/${t.slug}/$surah.bin") else f.inputStream()).use { s ->
            GZIPInputStream(s).bufferedReader().useLines { l -> l.map { val (a, b, text) = it.split('|', limit = 3); Passage(a.toInt(), b.toInt(), text.replace('\u2028', '\n')) }.toList() }
        }
        synchronized(cache) { cache[key] = list }
        list
    }

    /** Null when this work says nothing about the ayah. */
    suspend fun passage(t: TafsirBook, surah: Int, ayah: Int): Passage? = if (surah > t.lastSurah) null else surah(t, surah).firstOrNull { ayah in it.from..it.to }

    private fun fetch(t: TafsirBook, surah: Int) {
        var failure: IOException? = null
        for (base in SOURCES) try {
            val list = group(JSONArray(Fetch.text("$base/${t.slug}/$surah.json")), surah, app.content.surahs[surah - 1].ayahs)
            val f = file(t.slug, surah); f.parentFile!!.mkdirs()
            val part = File(f.path + ".part")
            GZIPOutputStream(part.outputStream()).bufferedWriter().use { w -> w.write(list.joinToString("\n") { "${it.from}|${it.to}|${it.text.replace('\n', '\u2028')}" }) }
            if (!part.renameTo(f)) throw IOException("rename")
            return
        } catch (e: IOException) { failure = failure ?: e } catch (e: JSONException) { failure = failure ?: IOException("HTTP data") }
        throw failure!!
    }

    fun download(t: TafsirBook) {
        if (jobs[t.slug]?.isActive == true || t.bundled) return
        transfers.update { it + (t.slug to Transfer(Move.RUNNING, saved(t).toLong(), t.lastSurah.toLong())) }
        jobs[t.slug] = app.scope.launch(Dispatchers.IO) {
            var error = ""; var stopped = false
            try {
                for (s in 1..t.lastSurah) {
                    ensureActive()
                    if (file(t.slug, s).exists()) continue
                    fetch(t, s)
                    transfers.update { it + (t.slug to Transfer(Move.RUNNING, saved(t).toLong(), t.lastSurah.toLong())) }
                }
            } catch (e: CancellationException) { stopped = true } catch (e: IOException) { error = Fetch.message(e) }
            val now = Transfer(if (stopped) Move.PAUSED else Move.FAILED, saved(t).toLong(), t.lastSurah.toLong(), error)
            transfers.update { if (stopped || error.isNotEmpty()) it + (t.slug to now) else it - t.slug }
            version.update { it + 1 }
        }
    }

    fun pause(slug: String) { jobs[slug]?.cancel() }

    fun delete(t: TafsirBook) = app.scope.launch(Dispatchers.IO) {
        jobs[t.slug]?.let { it.cancel(); it.join() }
        File(root, t.slug).deleteRecursively(); synchronized(cache) { cache.keys.removeAll { it.startsWith(t.slug + "/") } }
        transfers.update { it - t.slug }; version.update { it + 1 }
    }

    companion object {
        const val COMMIT = "3dc9adbd08e899343a55ae1883fb32dc6fa2e480"
        /** The first is fixed to the very files whose numbering was checked; the other serves when it cannot be reached. */
        private val SOURCES = listOf("https://raw.githubusercontent.com/spa5k/tafsir_api/$COMMIT/tafsir", "https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@$COMMIT/tafsir")

        /** Joins consecutive ayahs that carry one and the same commentary into a range. */
        fun group(json: JSONArray, surah: Int, ayahs: Int): List<Passage> {
            val text = arrayOfNulls<String>(ayahs + 1)
            for (i in 0 until json.length()) json.getJSONObject(i).let { o ->
                val a = o.getInt("ayah")
                if (o.getInt("surah") != surah || a !in 1..ayahs) throw JSONException("ayah $surah:$a")
                text[a] = if (o.isNull("text")) "" else o.getString("text").trim()
            }
            val out = ArrayList<Passage>(); var a = 1
            while (a <= ayahs) {
                val t = text[a].orEmpty(); var z = a
                while (t.isNotEmpty() && z < ayahs && text[z + 1] == t) z++
                if (t.isNotEmpty()) out += Passage(a, z, t)
                a = z + 1
            }
            return out
        }
    }
}
