package org.alwird.daily.speech

/** A stretch the speech engine reads in one go. [map] leads from a letter of [spoken] back to the letter of the paragraph. */
class Segment(val para: Int, val from: Int, val to: Int, val spoken: String, private val map: IntArray) {
    fun at(spokenIndex: Int) = if (map.isEmpty()) from else map[spokenIndex.coerceIn(0, map.size - 1)]
}

object Segments {
    /** Short pieces start at once and pause at natural places; engines refuse very long ones. */
    private const val LONG = 320
    private val words = mapOf(
        'ﷺ' to "صلى الله عليه وسلم", 'ﷻ' to "جل جلاله", '﷽' to "بسم الله الرحمن الرحيم", '﵀' to "رحمه الله", '﵁' to "رضي الله عنه",
        '﵂' to "رضي الله عنها", '﵃' to "رضي الله عنهم", '﵄' to "رضي الله عنهما", '﵇' to "عليه السلام", '﵎' to "تبارك وتعالى", '﷿' to "عز وجل",
    )
    /** Numbers of footnotes and printed pages are for the eye only. */
    private val silent = Regex("""\((?:p-)?[\d٠-٩]{1,4}\)|\[\[.*?]]""", RegexOption.DOT_MATCHES_ALL)

    /** The places where a paragraph is cut: [start, end) pairs covering it from [from]. */
    fun ranges(text: String, from: Int = 0): List<IntRange> {
        val out = ArrayList<IntRange>(); var a = from
        while (a < text.length) {
            while (a < text.length && text[a].isWhitespace()) a++
            if (a >= text.length) break
            var end = -1; var soft = -1; var space = -1; var i = a
            while (i < text.length && i - a < LONG) {
                val c = text[i]; val last = i + 1 == text.length || text[i + 1].isWhitespace()
                if (last && (c in ".؟!" || c == '\n') && i - a > 30) { end = i; break }
                if (c == '\n' && i > a) { end = i; break }
                if (last && c in "،؛:") soft = i
                if (c == ' ') space = i
                i++
            }
            if (end < 0) end = if (i >= text.length) text.length - 1 else if (soft - a > 80) soft else if (space > a) space else i - 1
            out += a..end; a = end + 1
        }
        return out
    }

    fun of(para: Int, text: String, from: Int = 0): List<Segment> {
        val skip = BooleanArray(text.length); for (m in silent.findAll(text)) for (i in m.range) skip[i] = true
        return ranges(text, from).mapNotNull { r ->
            val b = StringBuilder(); val map = ArrayList<Int>()
            fun add(c: Char, i: Int) { b.append(c); map += i }
            for (i in r) {
                val c = text[i]
                when {
                    skip[i] -> Unit
                    c in words -> { add(' ', i); for (x in words.getValue(c)) add(x, i); add(' ', i) }
                    c in "﴿﴾{}[]*«»\"_|" || c in '\uFDD0'..'\uFDEF' -> add(' ', i)
                    else -> add(c, i)
                }
            }
            if (b.none { it.isLetterOrDigit() }) null else Segment(para, r.first, r.last + 1, b.toString(), map.toIntArray())
        }
    }
}
