package org.alwird.daily.library

import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.graphics.pdf.PdfRenderer
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.alwird.daily.WirdApp
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.PushbackInputStream
import java.time.LocalDate
import java.util.zip.GZIPInputStream

enum class Move { WAITING, RUNNING, PAUSED, FAILED }
data class Transfer(val state: Move, val got: Long, val whole: Long, val error: String = "") { val part get() = if (whole > 0) (got.toFloat() / whole).coerceIn(0f, 1f) else 0f }

/** The books on this phone: bundled, downloaded and the reader's own. */
class Shelf(private val app: WirdApp) {
    val db by lazy { LibraryDb.open(app) }
    val dao get() = db.dao()
    private val root get() = File(app.filesDir, "library")
    private val books get() = File(root, "books")
    private val mine get() = File(root, "own")
    /** Unpacked texts: rebuilt from the small file whenever the system clears them. */
    private val ready get() = File(app.cacheDir, "books")

    private val shown = MutableStateFlow<Catalog?>(null)
    /** Null until the list has been read from disk. */
    val catalog: StateFlow<Catalog?> get() { loading; return shown }
    private val loading: Deferred<Catalog> by lazy { app.scope.async(Dispatchers.IO) { load().also { shown.value = it } } }
    suspend fun catalog(): Catalog { loading.await(); return shown.value!! }

    val transfers = MutableStateFlow<Map<String, Transfer>>(emptyMap())
    /** Changes whenever a file is added or removed. */
    val version = MutableStateFlow(0)
    private val jobs = HashMap<String, Job>()
    private val line = Mutex()
    private val unpacking = Mutex()

    private fun asset(path: String) = app.assets.open("library/$path")

    private fun load(): Catalog {
        val bundled = asset("library.json").bufferedReader().use { it.readText() }
        val head = File(root, "library.json"); val table = File(root, "books.tsv")
        if (head.exists() && table.exists()) try {
            val text = head.readText()
            if (JSONObject(text).getInt("version") > JSONObject(bundled).getInt("version")) return table.useLines { Catalog.parse(text, it) }.also { restore(it) }
        } catch (e: JSONException) { head.delete() }
        return asset("books.tsv").bufferedReader().useLines { Catalog.parse(bundled, it) }.also { restore(it) }
    }

    /** Downloads stopped in an earlier run are shown as paused. */
    private fun restore(c: Catalog) {
        val parts = books.listFiles { f -> f.name.endsWith(".gz.part") }.orEmpty()
        transfers.update { now -> parts.mapNotNull { f -> c.book(f.name.removeSuffix(".gz.part"))?.let { it.id to Transfer(Move.PAUSED, f.length(), maxOf(it.roughBytes, f.length())) } }.toMap() + now }
    }

    /** Fetches a newer list of books, if the project has published one. Returns what to tell the reader. */
    suspend fun refresh(): String = withContext(Dispatchers.IO) {
        try {
            val now = catalog()
            val text = Fetch.text("$LIST/library.json"); val h = JSONObject(text)
            if (h.getInt("version") <= now.version) return@withContext "الفهرس محدّث، وفيه ${now.books.size} كتاباً."
            val table = Fetch.text("$LIST/books.tsv")
            val fresh = Catalog.parse(text, table.lineSequence())
            if (fresh.books.size != h.getInt("count")) throw IOException("incomplete")
            root.mkdirs(); File(root, "books.tsv").writeText(table); File(root, "library.json").writeText(text)
            shown.value = fresh
            "حُدّث الفهرس، وفيه الآن ${fresh.books.size} كتاباً."
        } catch (e: IOException) { Fetch.message(e).replace("التنزيل", "التحديث") } catch (e: JSONException) { "الفهرس المنشور غير صالح الآن. بقي فهرسك كما هو." }
    }

    private fun file(id: String) = File(books, "$id.gz")
    fun url(b: BookInfo, c: Catalog) = c.base + b.path
    fun here(b: BookInfo) = b.bundled || b.own || file(b.id).exists()
    fun downloaded(): List<Pair<String, Long>> = books.listFiles { f -> f.name.endsWith(".gz") }.orEmpty().map { it.name.removeSuffix(".gz") to it.length() }

    fun download(b: BookInfo) {
        if (jobs[b.id]?.isActive == true || here(b)) return
        val before = transfers.value[b.id]
        transfers.update { it + (b.id to Transfer(Move.WAITING, before?.got ?: 0, before?.whole ?: 0)) }
        jobs[b.id] = app.scope.launch(Dispatchers.IO) {
            var last = before ?: Transfer(Move.WAITING, 0, 0)
            try {
                val c = catalog()
                // One at a time: kinder to a slow line, and each one finishes sooner.
                line.withLock {
                    Fetch.file(url(b, c), file(b.id)) { got, whole ->
                        ensureActive()
                        if (got == 0L || got == whole || got - last.got >= 48_000 || last.state != Move.RUNNING) { last = Transfer(Move.RUNNING, got, whole); transfers.update { it + (b.id to last) } }
                    }
                }
                // Unpacking also proves that the file arrived whole.
                unpack(b.id)
                transfers.update { it - b.id }
            } catch (e: CancellationException) {
                transfers.update { if (Fetch.part(file(b.id)).exists()) it + (b.id to last.copy(state = Move.PAUSED)) else it - b.id }
            } catch (e: IOException) {
                transfers.update { it + (b.id to last.copy(state = Move.FAILED, error = Fetch.message(e))) }
            } finally { version.update { it + 1 } }
        }
    }

    fun pause(id: String) { jobs[id]?.cancel() }

    fun cancel(id: String) = app.scope.launch(Dispatchers.IO) { jobs[id]?.let { it.cancel(); it.join() }; Fetch.discard(file(id)); transfers.update { it - id } }

    /** Removes the file only. The place, the marks and the notes stay for the next download. */
    fun delete(id: String) = app.scope.launch(Dispatchers.IO) { file(id).delete(); forget(id); version.update { it + 1 } }

    private fun forget(id: String) { File(ready, "$id.txt").delete(); File(ready, "$id.idx").delete() }

    fun bytes(): Long = (books.listFiles().orEmpty().toList() + mine.listFiles().orEmpty()).sumOf { it.length() }

    private fun source(id: String): InputStream {
        val f = file(id)
        val raw = if (f.exists()) f.inputStream() else try { asset("books/$id.bin") } catch (e: IOException) { throw NotHere() }
        val s = PushbackInputStream(raw.buffered(), 2)
        val a = s.read(); val b = s.read()
        if (b >= 0) s.unread(b); if (a >= 0) s.unread(a)
        return if (a == 0x1f && b == 0x8b) GZIPInputStream(s, 1 shl 15) else s
    }

    private suspend fun unpack(id: String): Pair<File, File> = unpacking.withLock {
        val text = File(ready, "$id.txt"); val index = File(ready, "$id.idx")
        if (!text.exists() || !index.exists()) {
            ready.mkdirs()
            try {
                val own = if (id.startsWith("own")) dao.own(id) ?: throw NotHere() else null
                val input = when (own?.kind) { null -> source(id); "epub" -> ByteArrayInputStream(Import.epub(ownFile(own)).toByteArray()); else -> ByteArrayInputStream(Import.plain(ownFile(own)).toByteArray()) }
                input.use { BookText.convert(it, text, index) }
            } catch (e: IOException) { text.delete(); index.delete(); if (own(id) == null && e !is NotHere) file(id).delete(); throw e }
        }
        text to index
    }

    private suspend fun own(id: String) = if (id.startsWith("own")) dao.own(id) else null

    suspend fun open(id: String): BookText = withContext(Dispatchers.IO) {
        try { unpack(id).let { BookText.open(it.first, it.second) } }
        catch (e: NotHere) { throw e }
        // A damaged cache is made again once from the small file.
        catch (e: IOException) { forget(id); unpack(id).let { BookText.open(it.first, it.second) } }
    }

    class NotHere : IOException("not downloaded")

    // The reader's own files

    fun ownFile(b: OwnBook) = File(mine, "${b.id}.${b.kind}")

    suspend fun info(id: String): BookInfo? = if (id.startsWith("own")) dao.own(id)?.let(::info) else catalog().book(id)
    fun info(b: OwnBook) = BookInfo(b.id, b.title, if (b.kind == "pdf") "ملف PDF من هاتفك" else "ملف من هاتفك", 0, "own", "", b.kind, 0, "", 0, false)

    /** Returns null when it worked, or what went wrong. */
    suspend fun add(from: Uri): String? = withContext(Dispatchers.IO) {
        val name = app.contentResolver.query(from, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: from.lastPathSegment?.substringAfterLast('/') ?: "كتاب"
        val type = app.contentResolver.getType(from).orEmpty()
        val kind = when { name.endsWith(".pdf", true) || type == "application/pdf" -> "pdf"; name.endsWith(".epub", true) || "epub" in type -> "epub"; name.endsWith(".txt", true) || type.startsWith("text/") -> "txt"; else -> return@withContext "الأنواع المدعومة: PDF وEPUB وTXT." }
        val b = OwnBook("own${System.currentTimeMillis()}", name.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "كتاب" }, kind)
        val to = ownFile(b)
        try {
            mine.mkdirs()
            app.contentResolver.openInputStream(from)?.use { i -> to.outputStream().use { i.copyTo(it) } } ?: throw IOException("no stream")
            dao.save(b)
            if (kind == "pdf") ParcelFileDescriptor.open(to, ParcelFileDescriptor.MODE_READ_ONLY).use { PdfRenderer(it).use { r -> if (r.pageCount == 0) throw IOException("empty") } } else unpack(b.id)
            version.update { it + 1 }
            null
        } catch (e: IOException) { drop(b); "تعذر فتح هذا الملف. قد يكون تالفاً أو محمياً." } catch (e: SecurityException) { drop(b); "هذا الملف محمي بكلمة مرور أو لا يمكن قراءته." }
    }

    private suspend fun drop(b: OwnBook) { ownFile(b).delete(); forget(b.id); dao.removeOwn(b.id) }
    fun remove(b: OwnBook) = app.scope.launch(Dispatchers.IO) { drop(b); dao.forget(b.id); dao.clearMarks(b.id); version.update { it + 1 } }

    // Progress

    suspend fun remember(b: BookInfo) = dao.add(BookState(b.id, b.title, b.author, b.section))

    suspend fun spend(book: String, seconds: Int = 0, heard: Int = 0) {
        val day = LocalDate.now().toString()
        dao.add(Reading(day, book, 0, 0)); dao.spend(day, book, seconds, heard)
    }

    /** Looks through the full text of every book on the phone, one after another. */
    suspend fun searchInside(query: String, found: (BookInfo, List<Pair<Int, String>>) -> Unit, progress: (Int, Int) -> Unit) = withContext(Dispatchers.IO) {
        val q = Fold.of(query); val c = catalog()
        val list = c.featured.filter { it.bundled } + downloaded().mapNotNull { c.book(it.first) }
        list.forEachIndexed { i, b ->
            ensureActive(); progress(i, list.size)
            val hits = ArrayList<Pair<Int, String>>()
            try {
                open(b.id).use { t -> t.scan { at, p -> if (hits.size < 50 && q in Fold.of(p.text)) hits += at to p.text; if (at % 500 == 0) ensureActive(); hits.size < 50 } }
            } catch (e: IOException) { return@forEachIndexed }
            if (hits.isNotEmpty()) found(b, hits)
        }
        progress(list.size, list.size)
    }

    companion object { private const val LIST = "https://raw.githubusercontent.com/haitham266/al-wird-daily/main/catalog" }
}
