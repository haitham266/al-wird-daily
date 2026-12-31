package org.alwird.engine

/** Reduces Arabic text to the letters-only alphabet the acoustic model was trained on. */
object ArabicText {
    const val WORD_SEPARATOR = '▁'
    private const val LETTERS = "ءابتثجحخدذرزسشصضطظعغفقكلمنهوي"

    /** Letters only, words separated by single spaces, hamza seats and final forms folded. */
    fun normalize(text: String): String {
        val out = StringBuilder(text.length)
        for (c in text) {
            val mapped = when (c) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى', 'ئ' -> 'ي'
                'ؤ' -> 'و'
                'ة' -> 'ه'
                else -> c
            }
            when {
                mapped in LETTERS -> out.append(mapped)
                c.isWhitespace() || c in "-،,.؛:!؟/()" ->
                    if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
                // Harakat, tatweel, digits and anything else carry no letters: dropped.
            }
        }
        return out.toString().trim()
    }

    /** Diacritic- and spelling-insensitive key for searching. */
    fun searchKey(text: String): String = normalize(text).replace("ء", "")

    fun words(text: String): List<String> = normalize(text).split(' ').filter { it.isNotEmpty() }

    /** Similarity in 0..1 based on edit distance over letters, ignoring spaces. */
    fun similarity(a: String, b: String): Float {
        val x = normalize(a).replace(" ", "")
        val y = normalize(b).replace(" ", "")
        if (x.isEmpty() || y.isEmpty()) return 0f
        var prev = IntArray(y.length + 1) { it }
        for (i in 1..x.length) {
            val cur = IntArray(y.length + 1)
            cur[0] = i
            for (j in 1..y.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (x[i - 1] == y[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return 1f - prev[y.length].toFloat() / maxOf(x.length, y.length)
    }
}
