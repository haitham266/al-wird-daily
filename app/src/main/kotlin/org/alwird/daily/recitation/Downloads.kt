package org.alwird.daily.recitation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.alwird.daily.WirdApp
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Keeps chosen surahs on the phone. A stopped download continues from the files it already has. */
class Downloads(private val app: WirdApp) {
    /** Progress 0..1 by "reciter/surah"; -1 means the last attempt failed. */
    val progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    /** Changes whenever files are added or removed. */
    val version = MutableStateFlow(0)
    private val jobs = HashMap<String, Job>()
    private val root get() = File(app.filesDir, "recitation")

    fun file(t: Track) = File(root, "${t.reciter.id}/${t.path}")
    private fun tracks(r: Reciter, surah: Int) = Reciters.tracks(r, surah, app.content.surahs[surah - 1].ayahs)
    fun has(r: Reciter, surah: Int) = tracks(r, surah).all { file(it).exists() }
    fun bytes(): Long = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun start(r: Reciter, surah: Int) {
        val key = "${r.id}/$surah"
        if (jobs[key]?.isActive == true) return
        progress.update { it + (key to 0f) }
        jobs[key] = app.scope.launch(Dispatchers.IO) {
            var ok = false
            try {
                val list = tracks(r, surah)
                list.forEachIndexed { i, t ->
                    ensureActive()
                    val f = file(t)
                    if (!f.exists()) fetch(t.url, f) { part -> ensureActive(); progress.update { it + (key to (i + part) / list.size) } }
                    progress.update { it + (key to (i + 1f) / list.size) }
                }
                ok = true
            } catch (e: IOException) {
                // No connection or no space: reported through the progress value below.
            } finally {
                val stopped = !ok && jobs[key]?.isCancelled == true
                progress.update { if (ok || stopped) it - key else it + (key to -1f) }
                version.update { it + 1 }
            }
        }
    }

    fun cancel(r: Reciter, surah: Int) { jobs["${r.id}/$surah"]?.cancel() }

    fun delete(r: Reciter, surah: Int) = app.scope.launch(Dispatchers.IO) {
        // The basmala is shared by every surah, so it stays.
        for (t in tracks(r, surah)) if (surah == 1 || t.ayah > 0 || !r.byAyah) file(t).delete()
        version.update { it + 1 }
    }

    fun deleteAll() = app.scope.launch(Dispatchers.IO) { jobs.values.forEach { it.cancel() }; root.deleteRecursively(); version.update { it + 1 } }

    private fun fetch(url: String, to: File, step: (Float) -> Unit) {
        to.parentFile!!.mkdirs()
        val part = File(to.path + ".part")
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000; c.readTimeout = 20000
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val size = c.contentLengthLong
            var got = 0L
            c.inputStream.use { input -> part.outputStream().use { out ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buffer); if (n < 0) break
                    out.write(buffer, 0, n); got += n
                    if (size > 0) step(got.toFloat() / size)
                }
            } }
            if (size > 0 && got != size) throw IOException("incomplete")
            if (!part.renameTo(to)) throw IOException("rename")
        } finally { c.disconnect(); part.delete() }
    }
}
