package org.alwird.daily.recitation

/** A reciter and where the recordings live. [byAyah] sources have one file per ayah, the others one per surah. */
data class Reciter(
    val id: String,
    val name: String,
    /** Empty for a reciter whose files the user adds from the phone. */
    val base: String,
    val byAyah: Boolean,
    /** Shown under the name when there is something to know. */
    val note: String? = null,
    /** The surahs that exist, or null for all of them. */
    val surahs: Set<Int>? = null,
) {
    val own get() = base.isEmpty()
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
        Reciter("jaber", "علي جابر", AYAH + "Ali_Jaber_64kbps/", true),
        Reciter("budair", "صلاح البدير", AYAH + "Salah_Al_Budair_128kbps/", true),
        Reciter("bukhatir", "صلاح بو خاطر", AYAH + "Salaah_AbdulRahman_Bukhatir_128kbps/", true),
        Reciter("abbad", "فارس عباد", AYAH + "Fares_Abbad_64kbps/", true, "المصحف المرتل"),
        Reciter("yamani", "وديع اليمني", "https://server6.mp3quran.net/wdee3/", false, "المصحف المرتل"),
        Reciter("dukhain", "هيثم الدخين", "https://server16.mp3quran.net/h_dukhain/Rewayat-Hafs-A-n-Assem/", false),
        Reciter("lahoni", "مصطفى اللاهوني", "https://server6.mp3quran.net/lahoni/", false),
        Reciter("shukri", "عبد العزيز شوكري", "https://media.way2quran.com/abdulaziz-shukri/warsh-an-nafi/", false, "برواية ورش، 75 سورة: الفاتحة ومن فصلت إلى الناس", (41..114).toSet() + 1),
        Reciter("suhaim", "عبد العزيز سحيم", "https://cdn.mp3quran.net/download/audio/abdelaziz-sheim/r1/", false, "برواية ورش، 16 سورة", setOf(1, 18, 19, 31, 49, 50, 51, 55, 56, 66, 67, 72, 75, 87, 89, 112)),
        Reciter("abbad_sanaani", "فارس عباد (المقام الصنعاني)", "", false, "من ملفات تضيفها من هاتفك"),
        Reciter("yamani_sanaani", "وديع اليمني (المقام الصنعاني)", "", false, "من ملفات تضيفها من هاتفك"),
    )

    fun of(id: String) = all.firstOrNull { it.id == id } ?: all[0]

    /** Everything needed to play a surah from an ayah to its end. */
    fun tracks(r: Reciter, surah: Int, ayahs: Int, from: Int = 1): List<Track> = when {
        !r.byAyah -> listOf(Track(r, surah, 0))
        else -> (if (from <= 1 && surah != 1 && surah != 9) listOf(Track(r, surah, 0)) else emptyList()) + (from.coerceAtLeast(1)..ayahs).map { Track(r, surah, it) }
    }
}
