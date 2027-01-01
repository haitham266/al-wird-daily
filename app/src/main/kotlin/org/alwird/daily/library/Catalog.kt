package org.alwird.daily.library

import org.json.JSONObject

data class Section(val key: String, val title: String)

/** One entry of the library. Books the reader adds himself have an id that begins with "own". */
data class BookInfo(
    val id: String, val title: String, val author: String, val died: Int, val section: String, val school: String,
    val path: String, val chars: Int, val edition: String, val rank: Int, val bundled: Boolean,
) {
    val own get() = id.startsWith("own")
    /** Arabic text compresses to about this many bytes a letter; the exact size comes from the server. */
    val roughBytes get() = chars * 62L / 100
    val key by lazy { Fold.of("$title $author") }
}

class Catalog(val version: Int, val base: String, val sections: List<Section>, val books: List<BookInfo>) {
    private val byId = books.associateBy { it.id }
    private val bySection = books.groupBy { it.section }
    val featured = books.filter { it.rank > 0 }.sortedBy { it.rank }
    val authors by lazy { books.distinctBy { it.id.substringBefore('.') }.size }

    fun book(id: String) = byId[id]
    /** The best known first, then by the age of the author. */
    fun of(section: String) = bySection[section].orEmpty().sortedWith(compareBy({ if (it.rank > 0) it.rank else 999 }, { it.died }))
    fun count(section: String) = bySection[section]?.size ?: 0

    fun search(query: String): List<BookInfo> {
        val words = Fold.of(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val first = words.joinToString(" ")
        return books.filter { b -> words.all { it in b.key } }
            .sortedWith(compareBy({ if (it.key.startsWith(first)) 0 else 1 }, { if (it.rank > 0) it.rank else 999 }, { it.title.length }))
    }

    fun ofDay(day: Long) = featured.getOrNull((day % featured.size.coerceAtLeast(1)).toInt())

    companion object {
        fun parse(head: String, table: Sequence<String>): Catalog {
            val h = JSONObject(head)
            val s = h.getJSONArray("sections")
            val sections = List(s.length()) { i -> s.getJSONObject(i).let { Section(it.getString("key"), it.getString("title")) } }
            val books = table.mapNotNull { line ->
                val f = line.split('\t')
                if (f.size < 11) null else BookInfo(f[0], f[1], f[2], f[3].toIntOrNull() ?: 0, f[4], f[5], f[6], f[7].toIntOrNull() ?: 0, f[8], f[9].toIntOrNull() ?: 0, f[10] == "b")
            }.toList()
            return Catalog(h.getInt("version"), h.getString("base"), sections.filter { x -> books.any { it.section == x.key } }, books)
        }
    }
}
