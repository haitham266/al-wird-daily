package org.alwird.daily.speech

import org.alwird.daily.library.BookInfo
import org.alwird.daily.library.BookText
import org.alwird.daily.library.Kind
import org.alwird.daily.library.Passage
import org.alwird.daily.library.Shelf
import org.alwird.daily.library.TafsirBook

/** Something that can be read aloud, paragraph by paragraph. */
interface Script {
    val key: String
    val title: String
    val subtitle: String
    /** The screen that shows it. */
    val route: String
    val size: Int
    /** Null for what is not read, like the notes of an editor. */
    fun text(at: Int): String?
    /** The start of the chapter [by] chapters away, or null at the ends. */
    fun chapter(at: Int, by: Int): Int? = null
    /** The text before or after this one, for works read piece by piece. */
    suspend fun neighbour(by: Int): Script? = null
    suspend fun moved(at: Int, seconds: Int) {}
    fun close() {}
}

class BookScript(private val shelf: Shelf, private val info: BookInfo, private val book: BookText) : Script {
    override val key = info.id
    override val title = info.title
    override val subtitle = info.author
    override val route = "read/${info.id}/-1"
    override val size get() = book.size
    override fun text(at: Int) = book.paragraph(at).let { if (it.kind == Kind.NOTE || it.kind == Kind.LABEL) null else it.text }

    override fun chapter(at: Int, by: Int): Int? {
        val h = book.headings
        val here = h.indexOfLast { it.at <= at }
        // "Previous" first returns to the start of the chapter being read.
        return if (by > 0) h.getOrNull(here + 1)?.at else if (here < 0) null else if (at - h[here].at > 1) h[here].at else h.getOrNull(here - 1)?.at ?: 0
    }

    override suspend fun moved(at: Int, seconds: Int) {
        shelf.remember(info)
        shelf.dao.heard(info.id, at, (at + 1f) / book.size, System.currentTimeMillis())
        if (seconds > 0) shelf.spend(info.id, heard = seconds)
    }

    override fun close() = book.close()
}

class TafsirScript(
    private val tafsir: TafsirBook, private val surah: Int, private val surahName: String, private val passages: List<Passage>, private val index: Int,
) : Script {
    private val p = passages[index]
    private val parts = p.parts
    override val key = key(tafsir, surah, p.from)
    override val title = "تفسير سورة $surahName، " + if (p.to > p.from) "الآيات ${p.from} إلى ${p.to}" else "الآية ${p.from}"
    override val subtitle = tafsir.full
    override val route = "surah/$surah/${p.from}?t=${tafsir.slug}"
    override val size get() = parts.size
    override fun text(at: Int) = parts[at]
    override suspend fun neighbour(by: Int) = if (index + by in passages.indices) TafsirScript(tafsir, surah, surahName, passages, index + by) else null

    companion object { fun key(t: TafsirBook, surah: Int, from: Int) = "${t.slug}/$surah/$from" }
}

/** Text taken from a PDF, one page a paragraph. */
class PagesScript(private val shelf: Shelf, private val info: BookInfo, private val pages: List<String>) : Script {
    override val key = info.id
    override val title = info.title
    override val subtitle = info.author
    override val route = "pdf/${info.id}"
    override val size get() = pages.size
    override fun text(at: Int) = pages[at].ifBlank { null }
    override fun chapter(at: Int, by: Int) = (at + by).takeIf { it in pages.indices }
    override suspend fun moved(at: Int, seconds: Int) {
        shelf.remember(info); shelf.dao.heard(info.id, at, (at + 1f) / pages.size, System.currentTimeMillis())
        if (seconds > 0) shelf.spend(info.id, heard = seconds)
    }
}

/** A sentence to try a voice with. */
object SampleScript : Script {
    override val key = "sample"
    override val title = "تجربة الصوت"
    override val subtitle = "القراءة الصوتية"
    override val route = "speech"
    override val size = 1
    override fun text(at: Int) = "السلام عليكم ورحمة الله وبركاته. هذا الصوت يقرأ لك كتب المكتبة الإسلامية."
}
