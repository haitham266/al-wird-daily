package org.alwird.daily.recitation

/** A reciter and where the recordings live. [byAyah] sources have one file per ayah, the others one per surah. */
data class Reciter(val id: String, val name: String, val base: String, val byAyah: Boolean) {
    fun path(surah: Int, ayah: Int): String = "%03d".format(java.util.Locale.ROOT, surah) + (if (byAyah) "%03d".format(java.util.Locale.ROOT, ayah) else "") + ".mp3"
}

/** One thing to play. Ayah 0 is the basmala before a surah, or the whole surah for a surah-only reciter. */
data class Track(val reciter: Reciter, val surah: Int, val ayah: Int) {
    val id get() = "${reciter.id}/$surah/$ayah"

    /** The basmala is the first ayah of al-Fatiha, so it is fetched and stored once. */
    val path get() = if (reciter.byAyah && ayah == 0) reciter.path(1, 1) else reciter.path(surah, ayah)
    val url get() = reciter.base + path

    companion object {
        fun parse(id: String): Track? {
            val p = id.split('/')
            return if (p.size == 3) Track(Reciters.of(p[0]), p[1].toIntOrNull() ?: return null, p[2].toIntOrNull() ?: return null) else null
        }
    }
}

object Reciters {
    private const val AYAH = "https://everyayah.com/data/"
    val all = listOf(
        Reciter("husary", "محمود خليل الحصري", AYAH + "Husary_64kbps/", true),
        Reciter("minshawi", "محمد صديق المنشاوي", AYAH + "Minshawy_Murattal_128kbps/", true),
        Reciter("abdulbasit", "عبد الباسط عبد الصمد", AYAH + "Abdul_Basit_Murattal_64kbps/", true),
        Reciter("afasy", "مشاري العفاسي", AYAH + "Alafasy_64kbps/", true),
        Reciter("ghamdi", "سعد الغامدي", AYAH + "Ghamadi_40kbps/", true),
        Reciter("dukhain", "هيثم الدخين", "https://server16.mp3quran.net/h_dukhain/Rewayat-Hafs-A-n-Assem/", false),
    )

    fun of(id: String) = all.firstOrNull { it.id == id } ?: all[0]

    /** Everything needed to play a surah from an ayah to its end. */
    fun tracks(r: Reciter, surah: Int, ayahs: Int, from: Int = 1): List<Track> = when {
        !r.byAyah -> listOf(Track(r, surah, 0))
        else -> (if (from <= 1 && surah != 1 && surah != 9) listOf(Track(r, surah, 0)) else emptyList()) + (from.coerceAtLeast(1)..ayahs).map { Track(r, surah, it) }
    }
}
