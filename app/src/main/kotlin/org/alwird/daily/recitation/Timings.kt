package org.alwird.daily.recitation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.alwird.daily.WirdApp
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/** When each ayah begins in the recording of a whole surah, in milliseconds. */
class Timing(private val starts: IntArray, val end: Int) {
    /** The ayah being recited at [ms]; 0 before the first one. */
    fun at(ms: Long): Int {
        var lo = 0; var hi = starts.size
        while (lo < hi) { val mid = (lo + hi) / 2; if (starts[mid] <= ms) lo = mid + 1 else hi = mid }
        return lo
    }
    fun start(ayah: Int): Int = starts[ayah.coerceIn(1, starts.size) - 1]
    fun end(ayah: Int): Int = if (ayah < starts.size) starts[ayah.coerceAtLeast(1)] else end
    val ayahs get() = starts.size

    companion object {
        /** A line of a timings file: surah|end|start,start,... */
        fun parse(line: String): Pair<Int, Timing> = line.split('|').let { (s, end, all) -> s.toInt() to Timing(all.split(',').map { it.toInt() }.toIntArray(), end.toInt()) }
    }
}

/** Lets the mushaf follow reciters whose recordings are one file per surah. */
class Timings(private val app: WirdApp) {
    private val loaded = HashMap<String, Map<Int, Timing>>()
    private val lock = Mutex()
    private fun kept(r: Reciter) = File(app.filesDir, "timings/${r.id}.txt")

    /** What is already in memory. */
    fun peek(r: Reciter, surah: Int): Timing? = synchronized(loaded) { loaded[r.id] }?.get(surah)
    fun isLoaded(r: Reciter) = synchronized(loaded) { r.id in loaded }

    /** Null when there is none, or when it cannot be fetched now; the recitation plays all the same. */
    suspend fun load(r: Reciter, surah: Int): Timing? {
        if (!r.timed) return null
        lock.withLock {
            if (!isLoaded(r)) try {
                val map = withContext(Dispatchers.IO) {
                    val lines = if (r.timings == Reciters.BUNDLED) app.assets.open("timings/${r.id}.txt").bufferedReader().use { it.readLines() }
                    else kept(r).let { f -> if (!f.exists()) fetch(r, f); f.readLines() }
                    lines.filter { it.isNotEmpty() }.associate(Timing::parse)
                }
                synchronized(loaded) { loaded[r.id] = map }
            } catch (e: IOException) { return null } catch (e: JSONException) { return null }
        }
        return peek(r, surah)
    }

    /** Takes the timings from the project that made them. Their licence does not allow copying them into this repository. */
    private fun fetch(r: Reciter, to: File) {
        val (url, sha) = r.timings!!.split('#')
        val c = URL(url).openConnection() as HttpURLConnection
        val bytes = try {
            c.connectTimeout = 15000; c.readTimeout = 25000
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
        if (MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) } != sha) throw IOException("changed")
        val text = ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.firstOrNull { it.name == "verse_timestamps.json.gz" } ?: throw IOException("no timings")
            GZIPInputStream(zip).bufferedReader().readText()
        }
        val rows = JSONObject(text).getJSONArray("rows")
        val starts = sortedMapOf<Int, ArrayList<Int>>(); val ends = HashMap<Int, Int>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONArray(i)
            val surah = row.getString(0).substringBefore(':').toInt()
            // Other rows are passages the reciter says again; the mushaf stays on the ayah meanwhile.
            if (row.getBoolean(3)) starts.getOrPut(surah) { ArrayList() } += row.getInt(1)
            ends[surah] = maxOf(ends[surah] ?: 0, row.getInt(2))
        }
        if (starts.any { (s, l) -> l.size != app.content.surahs[s - 1].ayahs }) throw IOException("incomplete")
        to.parentFile!!.mkdirs()
        val part = File(to.path + ".part")
        part.writeText(starts.entries.joinToString("\n") { (s, l) -> "$s|${ends[s]}|${l.joinToString(",")}" })
        if (!part.renameTo(to)) throw IOException("rename")
    }
}
