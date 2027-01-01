package org.alwird.daily.library

/** Arabic text reduced for searching: no harakat or tatweel, one alif, one ya, one ha. */
object Fold {
    private fun map(c: Char): Char = when (c) {
        'أ', 'إ', 'آ', 'ٱ' -> 'ا'; 'ى' -> 'ي'; 'ة' -> 'ه'; 'ؤ' -> 'و'; 'ئ' -> 'ي'; 'ک' -> 'ك'; 'ی' -> 'ي'
        in '٠'..'٩' -> '0' + (c - '٠')
        else -> if (c.isLetterOrDigit()) c.lowercaseChar() else ' '
    }
    private fun skipped(c: Char) = c in '\u0610'..'\u061A' || c in '\u064B'..'\u065F' || c == '\u0670' || c in '\u06D6'..'\u06ED' || c == 'ـ' || c in '\u200B'..'\u200F'

    fun of(s: CharSequence): String = buildString(s.length) {
        for (c in s) { if (skipped(c)) continue; val m = map(c); if (m != ' ' || (isNotEmpty() && last() != ' ')) append(m) }
    }.trim()

    /** Every place of the folded [query] in [s], as ranges of the original text. */
    fun find(s: String, query: String): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        val b = StringBuilder(s.length); val at = IntArray(s.length); 
        for (i in s.indices) { val c = s[i]; if (skipped(c)) continue; val m = map(c); if (m != ' ' || (b.isNotEmpty() && b.last() != ' ')) { at[b.length] = i; b.append(m) } }
        val out = ArrayList<IntRange>(); var from = 0
        while (true) {
            val i = b.indexOf(query, from); if (i < 0) return out
            var end = at[i + query.length - 1]
            while (end + 1 < s.length && skipped(s[end + 1])) end++
            out += at[i]..end; from = i + query.length
        }
    }
}
