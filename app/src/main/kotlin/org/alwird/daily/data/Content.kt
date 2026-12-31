package org.alwird.daily.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.alwird.engine.ArabicText
import org.json.JSONArray

data class Surah(val number: Int, val name: String, val place: String, val ayahs: Int, val firstIndex: Int)
data class Ayah(val surah: Int, val number: Int, val text: String)
data class SearchHit(val ayah: Ayah, val surahName: String)

data class LibraryItem(val id: String, val text: String, val count: Int, val reference: String)
data class LibraryChapter(val title: String, val items: List<LibraryItem>)
data class LibraryGroup(val key: String, val title: String, val chapters: List<LibraryChapter>) {
    val items get() = chapters.flatMap { it.items }
}

/** The bundled Quran text (Tanzil, verbatim) and the adhkar library. Loaded once, on demand. */
class Content(private val context: Context) {
    private fun lines(path: String) = context.assets.open(path).bufferedReader().use { it.readLines() }.filter { it.isNotEmpty() }

    val surahs: List<Surah> by lazy {
        var index = 0
        lines("quran/surahs.txt").map {
            val (n, name, place, count) = it.split('|')
            Surah(n.toInt(), name, place, count.toInt(), index).also { s -> index += s.ayahs }
        }
    }

    private val ayahs: List<Ayah> by lazy {
        lines("quran/uthmani.txt").map {
            val (s, a, text) = it.split('|', limit = 3)
            Ayah(s.toInt(), a.toInt(), text)
        }
    }

    private val searchKeys: List<String> by lazy { lines("quran/simple.txt").map(ArabicText::searchKey) }

    val library: List<LibraryGroup> by lazy {
        val root = JSONArray(context.assets.open("adhkar/adhkar.json").bufferedReader().use { it.readText() })
        List(root.length()) { g ->
            val group = root.getJSONObject(g)
            val chapters = group.getJSONArray("chapters")
            LibraryGroup(group.getString("key"), group.getString("title"), List(chapters.length()) { c ->
                val chapter = chapters.getJSONObject(c)
                val items = chapter.getJSONArray("items")
                LibraryChapter(chapter.getString("title"), List(items.length()) { i ->
                    val item = items.getJSONObject(i)
                    LibraryItem(item.getString("id"), item.getString("text"), item.getInt("count"), item.getString("ref"))
                })
            })
        }
    }

    suspend fun surah(number: Int): List<Ayah> = withContext(Dispatchers.IO) {
        val s = surahs[number - 1]
        ayahs.subList(s.firstIndex, s.firstIndex + s.ayahs)
    }

    suspend fun search(query: String): List<SearchHit> = withContext(Dispatchers.IO) {
        val key = ArabicText.searchKey(query)
        if (key.length < 2) emptyList()
        else searchKeys.indices.asSequence().filter { searchKeys[it].contains(key) }.take(200)
            .map { SearchHit(ayahs[it], surahs[ayahs[it].surah - 1].name) }.toList()
    }

    suspend fun loadLibrary(): List<LibraryGroup> = withContext(Dispatchers.IO) { library }

    companion object {
        const val BASMALA = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"

        /** Tanzil's text carries the basmala inside the first ayah; the mushaf shows it above the surah. */
        fun displayText(a: Ayah): String =
            if (a.number == 1 && a.surah != 1 && a.surah != 9) a.text.split(' ').drop(4).joinToString(" ") else a.text

        /** First ayah of each juz. */
        val juz = listOf(
            1 to 1, 2 to 142, 2 to 253, 3 to 93, 4 to 24, 4 to 148, 5 to 82, 6 to 111, 7 to 88, 8 to 41, 9 to 93, 11 to 6, 12 to 53, 15 to 1, 17 to 1,
            18 to 75, 21 to 1, 23 to 1, 25 to 21, 27 to 56, 29 to 46, 33 to 31, 36 to 28, 39 to 32, 41 to 47, 46 to 1, 51 to 31, 58 to 1, 67 to 1, 78 to 1,
        )
    }
}
