package org.alwird.daily.library

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile

/** One heading of a book: the paragraph it stands at and how deep it is. */
data class Heading(val at: Int, val level: Int, val title: String)

enum class Kind(val code: Char) { TEXT('p'), MORE('c'), NOTE('f'), HEAD('h'), LABEL('l') }

class Paragraph(val kind: Kind, val level: Int, val text: String)

/**
 * A book opened for reading. The text stays on disk, one paragraph on a line, so that a work of
 * twenty volumes needs no more memory than a booklet.
 */
class BookText private constructor(private val file: RandomAccessFile, private val offsets: LongArray, private val pages: IntArray, val chars: Long) : Closeable {
    val size get() = pages.size
    private val cache = object : LinkedHashMap<Int, Paragraph>(64, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Paragraph>) = size > 160
    }

    /** Volume and page of the printed edition, or null when the source has none. */
    fun page(at: Int): Pair<Int, Int>? = pages.getOrNull(at)?.takeIf { it > 0 }?.let { it / PAGE to it % PAGE }

    @Synchronized
    fun paragraph(at: Int): Paragraph = cache.getOrPut(at) {
        val bytes = ByteArray((offsets[at + 1] - offsets[at]).toInt())
        file.seek(offsets[at]); file.readFully(bytes)
        parse(String(bytes, Charsets.UTF_8).removeSuffix("\n"))
    }

    val headings: List<Heading> by lazy {
        val list = ArrayList<Heading>()
        forEachLine { i, line -> if (line[0] == Kind.HEAD.code) list += Heading(i, line[1] - '0', line.substring(2)) }
        list
    }

    /** Walks the whole book without keeping it; return false to stop. */
    fun scan(use: (Int, Paragraph) -> Boolean) {
        File(path).bufferedReader().use { r -> var i = 0; while (true) { val l = r.readLine() ?: break; if (!use(i++, parse(l))) break } }
    }

    private var path = ""
    private fun forEachLine(use: (Int, String) -> Unit) = File(path).useLines { it.forEachIndexed(use) }
    override fun close() = file.close()

    companion object {
        private const val PAGE = 100_000
        private const val VERSION = 1
        /** Longer paragraphs are laid out in pieces; nothing is removed but the space at the cut. */
        private const val LONG = 1100

        private fun parse(line: String): Paragraph {
            val kind = Kind.entries.first { it.code == line[0] }
            return Paragraph(kind, line[1] - '0', line.substring(2))
        }

        fun open(text: File, index: File): BookText = DataInputStream(BufferedInputStream(index.inputStream())).use { d ->
            if (d.readInt() != VERSION) throw IOException("index version")
            val n = d.readInt(); val chars = d.readLong()
            val offsets = LongArray(n + 1) { d.readLong() }
            if (offsets[n] != text.length()) throw IOException("index does not match")
            BookText(RandomAccessFile(text, "r"), offsets, IntArray(n) { d.readInt() }, chars).also { it.path = text.path }
        }

        /**
         * Turns an OpenITI mARkdown file into the reading form. Only the markup goes: line wraps,
         * page and milestone signs, tags. The words of the author are never touched.
         */
        fun convert(input: InputStream, text: File, index: File) {
            val w = Writer(text)
            w.use { out ->
                val r: BufferedReader = input.bufferedReader()
                var line = r.readLine()
                if (line != null && line.startsWith("######OpenITI")) {
                    while (line != null && !line.startsWith("#META#Header#End#")) line = r.readLine()
                    line = r.readLine()
                }
                val b = StringBuilder()
                while (line != null) {
                    if (line.startsWith("~~")) { if (b.isNotEmpty() && b.last() != ' ') b.append(' '); b.append(line, 2, line.length) }
                    else { out.block(b.toString()); b.setLength(0); b.append(line) }
                    line = r.readLine()
                }
                out.block(b.toString())
            }
            if (w.pages.isEmpty()) throw IOException("no text")
            val part = File(index.path + ".part")
            DataOutputStream(BufferedOutputStream(part.outputStream())).use { d ->
                d.writeInt(VERSION); d.writeInt(w.pages.size); d.writeLong(w.chars)
                for (o in w.offsets) d.writeLong(o)
                d.writeLong(w.at)
                for (p in w.pages) d.writeInt(p)
            }
            if (!part.renameTo(index)) throw IOException("rename")
        }

        private val page = Regex("""\s*PageV(?:MP)?(\d+)P(\d+)[A-Z]?\s*""")
        private val milestone = Regex("""\s*\bms[A-Z]?\d+\b""")
        private val quranOpen = Regex("""@QB@\s*""")
        private val quranClose = Regex("""\s*@QE@""")
        private val tag = Regex("""@[A-Z_]+(@\d*|\d+)?(BEG|END|_)*""")
        private val html = Regex("""</?(span|div|a|p|br|b|i|u|font|img|sup|sub|table|tr|td|h\d)\b[^>]{0,300}>""", RegexOption.IGNORE_CASE)
        private val verse = Regex("""\s*%~%\s*""")
        private val half = Regex("""(?<=\S) % (?=\S)""")
        private val spaces = Regex("""[ \t\u00A0]{2,}""")
        /** Signs left over from the digitisation, standing alone between words. */
        private val loose = Regex("""(?<=^|\s)[$@~%#]+(?=\s|$)|~~|@(?=[\s:؛،.)])""")
        private val notes = Regex("""_{5,}""")
        private val headMark = Regex("""^#{1,3}\s*([|$]+)(?:\s*(?:EDITOR|PARATEXT|AUTOO?|AUT|CHECK)\b\s*\|*)*\s*(?:\d+\s*(?=\())?""")
        private val lineBreak = Regex("""\s+\|\s+""")

        private fun clean(s: String) = s
            .replace(quranOpen, "﴿").replace(quranClose, "﴾").replace(milestone, "").replace(tag, "").replace(html, "")
            .replace("NOTMATCH", "").replace(loose, "").replace("(¬", "(").replace("¬", "").replace("CHECK [", "[").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
            .replace(verse, " ... ").replace(half, " ... ").replace('\u2028', ' ').replace(spaces, " ").trim()
    }

    private class Writer(file: File) : Closeable {
        private val out = BufferedOutputStream(file.outputStream(), 1 shl 16)
        val offsets = ArrayList<Long>(); val pages = ArrayList<Int>()
        var at = 0L; var chars = 0L
        private var noPage = 0
        private var inNotes = false

        private fun emit(kind: Kind, level: Int, s: String) {
            offsets += at; pages += 0; chars += s.length
            val bytes = "${kind.code}$level$s\n".toByteArray(Charsets.UTF_8)
            out.write(bytes); at += bytes.size
        }

        /** The mark stands at the end of a page, so it names the page of everything before it. */
        private fun endPage(v: Int, p: Int) { val n = v.coerceIn(0, 999) * PAGE + p % PAGE; while (noPage < pages.size) pages[noPage++] = n; inNotes = false }

        fun block(raw: String) {
            if (raw.isBlank() || raw.startsWith("#META#") || raw.startsWith("### ENDNOTES") || raw == "### ||") return
            if (raw.startsWith("###") || (raw.startsWith("# |") || raw.startsWith("# $"))) {
                val m = headMark.find(raw)
                if (m != null) {
                    val marks = page.findAll(raw).toList()
                    val title = clean(raw.substring(m.range.last + 1).replace(page, " ")).trim(' ', '$', '|')
                    val strong = raw.startsWith("###")
                    // In some editions "# |" opens every paragraph, so there only a short line without a full stop is a heading.
                    val isHead = title.length in 1..220 && (strong || (title.length <= 90 && lineBreak.find(title) == null && !title.endsWith('.') && !title.endsWith(':') && '﴿' !in title))
                    if (isHead) {
                        val level = if ('$' in m.groupValues[1]) 4 else m.groupValues[1].length.coerceIn(1, 5)
                        val bare = title.removeSurrounding("(", ")").removeSurrounding("[", "]").trim()
                        if (bare.any { it.isLetter() }) emit(Kind.HEAD, level, bare) else if (bare.isNotEmpty()) emit(Kind.LABEL, 0, bare)
                        for (x in marks) endPage(x.groupValues[1].toInt(), x.groupValues[2].toIntOrNull() ?: 0)
                        return
                    }
                    return body(raw.substring(m.range.last + 1))
                }
            }
            body(raw.trimStart('#', ' ', '%'))
        }

        private fun body(raw: String) {
            // Notes of the editor stand below a rule at the foot of the page.
            var rest = raw; var first = true
            while (rest.isNotEmpty()) {
                val rule = if (inNotes) null else notes.find(rest)
                val stop = if (inNotes) page.find(rest)?.range?.last?.plus(1) else rule?.range?.first
                val part = if (stop == null) rest else rest.substring(0, stop)
                val kind = if (inNotes) Kind.NOTE else if (first) Kind.TEXT else Kind.MORE
                for (line in part.split(lineBreak)) write(kind, line)
                if (stop == null) return
                rest = rest.substring(rule?.range?.last?.plus(1) ?: stop)
                if (rule != null) inNotes = true
                first = false
            }
        }

        private fun write(kind: Kind, raw: String) {
            // Page marks are taken out first and remembered by their place in the clean text.
            val b = StringBuilder(); val marks = ArrayList<IntArray>(); var from = 0
            fun add(s: String) { val c = clean(s); if (c.isNotEmpty()) { if (b.isNotEmpty() && !(c.length == 1 && !c[0].isLetterOrDigit())) b.append(' '); b.append(c) } }
            for (m in page.findAll(raw)) {
                add(raw.substring(from, m.range.first)); from = m.range.last + 1
                marks += intArrayOf(b.length, m.groupValues[1].toIntOrNull() ?: 0, m.groupValues[2].toIntOrNull() ?: 0)
            }
            add(raw.substring(from))
            val s = b.toString(); var at = 0; var k = kind; var next = 0
            val close = { to: Int -> while (next < marks.size && marks[next][0] <= to) { endPage(marks[next][1], marks[next][2]); next++ } }
            while (at < s.length) {
                var end = if (s.length - at <= LONG + 300) s.length else cut(s, at)
                close(at)
                emit(k, 0, s.substring(at, end))
                if (k == Kind.TEXT) k = Kind.MORE
                while (next < marks.size && marks[next][0] in (at + 1) until end) { endPage(marks[next][1], marks[next][2]); next++ }
                while (end < s.length && s[end] == ' ') end++
                at = end
            }
            close(Int.MAX_VALUE)
        }

        private fun cut(s: String, at: Int): Int {
            val window = at + LONG / 2..at + LONG
            for (ends in listOf(".؟!", "؛:،,")) for (i in window.reversed()) if (s[i] in ends && s[i + 1] == ' ') return i + 1
            for (i in window.reversed()) if (s[i] == ' ') return i
            return at + LONG
        }

        override fun close() = out.close()
    }
}
