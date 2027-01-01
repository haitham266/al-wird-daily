package org.alwird.daily.library

import android.text.Html
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.util.zip.ZipException
import java.util.zip.ZipFile

/** Brings the reader's own EPUB and text files to the same form as the books of the library. */
object Import {
    private fun xml(input: InputStream, use: (XmlPullParser) -> Unit) {
        val p = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        p.setInput(input, null)
        while (p.next() != XmlPullParser.END_DOCUMENT) if (p.eventType == XmlPullParser.START_TAG) use(p)
    }

    private val body = Regex("""<body[^>]*>(.*)</body>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val quiet = Regex("""<(script|style|svg)\b.*?</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val block = Regex("""<(h[1-6]|/h[1-6]|p|/p|div|/div|br|li|/li|tr|blockquote|section|title)\b[^>]*>""", RegexOption.IGNORE_CASE)

    /** The chapters of an EPUB in reading order, as lines of the library's own markup. */
    fun epub(file: File): String = try {
        ZipFile(file).use { zip ->
            fun entry(path: String) = zip.getEntry(path) ?: throw IOException("missing $path")
            var opf = ""
            xml(zip.getInputStream(entry("META-INF/container.xml"))) { if (it.name == "rootfile" && opf.isEmpty()) opf = it.getAttributeValue(null, "full-path").orEmpty() }
            val files = HashMap<String, String>(); val order = ArrayList<String>()
            xml(zip.getInputStream(entry(opf))) {
                if (it.name == "item") files[it.getAttributeValue(null, "id").orEmpty()] = it.getAttributeValue(null, "href").orEmpty()
                if (it.name == "itemref") order += it.getAttributeValue(null, "idref").orEmpty()
            }
            val root = opf.substringBeforeLast('/', "")
            buildString {
                for (id in order) {
                    val href = java.net.URLDecoder.decode((files[id] ?: continue).substringBefore('#').replace("+", "%2B"), "UTF-8")
                    val path = File("/$root", href).normalize().path.removePrefix("/")
                    val html = zip.getEntry(path)?.let { e -> zip.getInputStream(e).use { it.readBytes().toString(Charsets.UTF_8) } } ?: continue
                    html(body.find(html)?.groupValues?.get(1) ?: html)
                }
            }
        }
    } catch (e: XmlPullParserException) { throw IOException(e) } catch (e: ZipException) { throw IOException(e) }

    private fun StringBuilder.html(source: String) {
        var head = 0; var from = 0
        val s = source.replace(quiet, "")
        fun flush(to: Int) {
            val t = Html.fromHtml(s.substring(from, to), Html.FROM_HTML_MODE_COMPACT).toString().replace('\uFFFC', ' ').replace(Regex("\\s+"), " ").trim()
            if (t.isNotEmpty()) append(if (head > 0) "### ${"|".repeat(head.coerceAtMost(5))} " else "# ").append(t).append('\n')
        }
        for (m in block.findAll(s)) {
            flush(m.range.first); from = m.range.last + 1
            val tag = m.groupValues[1].lowercase()
            head = if (tag.length == 2 && tag[0] == 'h') tag[1] - '0' else if (head > 0 && tag == "br") head else 0
        }
        flush(s.length)
    }

    fun plain(file: File): String {
        val bytes = file.readBytes()
        val text = try { Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString() } catch (e: CharacterCodingException) { String(bytes, Charset.forName("windows-1256")) }
        return text.removePrefix("\uFEFF").lineSequence().filter { it.isNotBlank() }.joinToString("\n") { if (it.startsWith("### ")) it else "# ${it.trim()}" }
    }
}
