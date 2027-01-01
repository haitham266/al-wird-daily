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
    /** For whole surahs: where the start of each ayah is known from. Null = not known. */
    val timings: String? = null,
) {
    val timed get() = timings != null
    /** The mushaf can follow this reciter, and one can start from any ayah and repeat it. */
    val follows get() = byAyah || timed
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
    const val BUNDLED = "bundled"
    private const val CDN = "https://cdn.mp3quran.net/audio/"
    private const val QUA = "https://github.com/QUD-Technologies/quranic-universal-audio/releases/download/v5.2.0/"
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
        Reciter("yamani", "وديع اليمني", CDN + "wadee-yamani/r1/", false, "المصحف المرتل", timings = BUNDLED),
        Reciter("dukhain", "هيثم الدخين", CDN + "haitham-dukhain/r1/", false, timings = QUA + "haitham_al_dukhain_mp3quran.zip#9e99a8fb6f7c72e50c79803db9d4cf3a455e0bb74cb969343b441e20017e31c7"),
        Reciter("lahoni", "مصطفى اللاهوني", CDN + "mustafa-lahouni/r1/", false, timings = BUNDLED),
        Reciter("shukri", "عبد العزيز شوكري", "https://media.way2quran.com/abdulaziz-shukri/warsh-an-nafi/", false, "برواية ورش، 75 سورة: الفاتحة ومن فصلت إلى الناس", (41..114).toSet() + 1, BUNDLED),
        Reciter("suhaim", "عبد العزيز سحيم", "https://cdn.mp3quran.net/download/audio/abdelaziz-sheim/r1/", false, "برواية ورش، 16 سورة", setOf(1, 18, 19, 31, 49, 50, 51, 55, 56, 66, 67, 72, 75, 87, 89, 112), BUNDLED),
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
