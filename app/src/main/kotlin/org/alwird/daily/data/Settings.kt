package org.alwird.daily.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

enum class ThemeMode(val title: String) { AUTO("تلقائي"), LIGHT("نهاري"), DARK("ليلي") }
enum class AlertMode(val title: String) { BOTH("صوت واهتزاز"), SOUND("صوت فقط"), VIBRATE("اهتزاز فقط"), SILENT("صامت") }
enum class Tone(val title: String) { BELL("جرس هادئ"), CHIME("نغمات صاعدة"), DROP("قطرة"), WOOD("نقرة خشبية") }
enum class Buzz(val title: String, val pattern: LongArray) {
    SHORT("قصير", longArrayOf(0, 120)),
    DOUBLE("نبضتان", longArrayOf(0, 120, 120, 120)),
    LONG("طويل", longArrayOf(0, 500)),
    SOFT("متدرج", longArrayOf(0, 60, 80, 110, 80, 220)),
}
enum class HomeCard(val title: String) {
    PRAYER("مواقيت الصلاة"), WIRD("الوِرد اليومي"), LIBRARY("المكتبة الإسلامية"), RESUME("استكمال آخر جلسة"), SHORTCUTS("الاختصارات"), QURAN("متابعة القراءة"), STATS("إحصائيات اليوم")
}

/** How a book's page looks. */
enum class PageTone(val title: String) { AUTO("تلقائي"), DAY("نهاري"), SEPIA("مريح للعين"), NIGHT("ليلي") }
enum class BookFace(val title: String) { AMIRI("أميري"), NASKH("نسخ"), PLEX("حديث") }

data class Settings(
    val theme: ThemeMode = ThemeMode.AUTO,
    val fontScale: Float = 1f,
    val arabicDigits: Boolean = true,
    val reduceMotion: Boolean = false,
    val alertMode: AlertMode = AlertMode.BOTH,
    val tone: Tone = Tone.BELL,
    val buzz: Buzz = Buzz.DOUBLE,
    val alertGoal: Boolean = true,
    val alertNext: Boolean = true,
    val alertWird: Boolean = true,
    /** 0 = off. */
    val alertEvery: Int = 0,
    val tapFeedback: Boolean = true,
    val sensitivity: Float = 0.5f,
    val countLongerForms: Boolean = false,
    val continueAfterGoal: Boolean = true,
    val keepScreenOn: Boolean = true,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val placeName: String = "",
    val method: Int = 0,
    val hanafiAsr: Boolean = false,
    val hijriShift: Int = 0,
    val cardOrder: List<HomeCard> = HomeCard.entries,
    val hiddenCards: Set<HomeCard> = emptySet(),
    val readSurah: Int = 0,
    val readAyah: Int = 1,
    val quranFont: Float = 26f,
    val lastDhikr: Long = 0,
    val lastWird: Long = 0,
    val activeWird: Long = 1,
    val reciter: String = "husary",
    /** How many times each ayah is played. */
    val ayahRepeat: Int = 1,
    val nextSurah: Boolean = true,
    val welcomed: Boolean = false,
    val bookFont: Float = 20f,
    val bookFace: BookFace = BookFace.NASKH,
    val pageTone: PageTone = PageTone.AUTO,
    val tafsir: String = "ar-tafsir-muyassar",
    val tafsirFont: Float = 19f,
    /** Empty = the phone's default engine and its best Arabic voice. */
    val speechEngine: String = "",
    val speechVoice: String = "",
    val speechRate: Float = 1f,
    val speechPitch: Float = 1f,
)

class SettingsStore(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme"); val font = floatPreferencesKey("font"); val digits = booleanPreferencesKey("digits")
        val motion = booleanPreferencesKey("motion"); val alert = stringPreferencesKey("alert"); val tone = stringPreferencesKey("tone")
        val buzz = stringPreferencesKey("buzz"); val aGoal = booleanPreferencesKey("aGoal"); val aNext = booleanPreferencesKey("aNext")
        val aWird = booleanPreferencesKey("aWird"); val every = intPreferencesKey("every"); val tap = booleanPreferencesKey("tap")
        val sens = floatPreferencesKey("sens2") /* scale changed in 1.1 */; val longer = booleanPreferencesKey("longer"); val cont = booleanPreferencesKey("cont")
        val screen = booleanPreferencesKey("screen"); val lat = doublePreferencesKey("lat"); val lon = doublePreferencesKey("lon")
        val place = stringPreferencesKey("place"); val method = intPreferencesKey("method"); val hanafi = booleanPreferencesKey("hanafi")
        val hijri = intPreferencesKey("hijri"); val order = stringPreferencesKey("order"); val hidden = stringPreferencesKey("hidden")
        val surah = intPreferencesKey("surah"); val ayah = intPreferencesKey("ayah"); val qFont = floatPreferencesKey("qFont")
        val lastDhikr = longPreferencesKey("lastDhikr"); val lastWird = longPreferencesKey("lastWird")
        val reciter = stringPreferencesKey("reciter"); val repeat = intPreferencesKey("ayahRepeat"); val next = booleanPreferencesKey("nextSurah")
        val active = longPreferencesKey("activeWird"); val welcomed = booleanPreferencesKey("welcomed")
        val bookFont = floatPreferencesKey("bookFont"); val bookFace = stringPreferencesKey("bookFace"); val pageTone = stringPreferencesKey("pageTone")
        val tafsir = stringPreferencesKey("tafsir"); val tafsirFont = floatPreferencesKey("tafsirFont")
        val engine = stringPreferencesKey("speechEngine"); val voice = stringPreferencesKey("speechVoice"); val rate = floatPreferencesKey("speechRate"); val pitch = floatPreferencesKey("speechPitch")
    }

    val flow: Flow<Settings> = context.store.data.map(::read)

    suspend fun update(change: (Settings) -> Settings) {
        context.store.edit { p -> write(p, change(read(p))) }
    }

    private inline fun <reified E : Enum<E>> parse(s: String?, default: E): E = enumValues<E>().firstOrNull { it.name == s } ?: default

    private fun read(p: Preferences): Settings {
        val d = Settings()
        val saved = p[K.order]?.split(',')?.mapNotNull { n -> HomeCard.entries.firstOrNull { it.name == n } } ?: emptyList()
        return Settings(
            theme = parse(p[K.theme], d.theme), fontScale = p[K.font] ?: d.fontScale, arabicDigits = p[K.digits] ?: d.arabicDigits,
            reduceMotion = p[K.motion] ?: d.reduceMotion, alertMode = parse(p[K.alert], d.alertMode), tone = parse(p[K.tone], d.tone),
            buzz = parse(p[K.buzz], d.buzz), alertGoal = p[K.aGoal] ?: d.alertGoal, alertNext = p[K.aNext] ?: d.alertNext,
            alertWird = p[K.aWird] ?: d.alertWird, alertEvery = p[K.every] ?: d.alertEvery, tapFeedback = p[K.tap] ?: d.tapFeedback,
            sensitivity = p[K.sens] ?: d.sensitivity, countLongerForms = p[K.longer] ?: d.countLongerForms,
            continueAfterGoal = p[K.cont] ?: d.continueAfterGoal, keepScreenOn = p[K.screen] ?: d.keepScreenOn,
            latitude = p[K.lat], longitude = p[K.lon], placeName = p[K.place] ?: "", method = p[K.method] ?: d.method,
            hanafiAsr = p[K.hanafi] ?: d.hanafiAsr, hijriShift = p[K.hijri] ?: d.hijriShift,
            cardOrder = order(saved),
            hiddenCards = p[K.hidden]?.split(',')?.mapNotNull { n -> HomeCard.entries.firstOrNull { it.name == n } }?.toSet() ?: emptySet(),
            readSurah = p[K.surah] ?: 0, readAyah = p[K.ayah] ?: 1, quranFont = p[K.qFont] ?: d.quranFont,
            lastDhikr = p[K.lastDhikr] ?: 0, lastWird = p[K.lastWird] ?: 0, activeWird = p[K.active] ?: 1, welcomed = p[K.welcomed] ?: false,
            reciter = p[K.reciter] ?: d.reciter, ayahRepeat = p[K.repeat] ?: 1, nextSurah = p[K.next] ?: true,
            bookFont = p[K.bookFont] ?: d.bookFont, bookFace = parse(p[K.bookFace], d.bookFace), pageTone = parse(p[K.pageTone], d.pageTone),
            tafsir = p[K.tafsir] ?: d.tafsir, tafsirFont = p[K.tafsirFont] ?: d.tafsirFont,
            speechEngine = p[K.engine] ?: "", speechVoice = p[K.voice] ?: "", speechRate = p[K.rate] ?: 1f, speechPitch = p[K.pitch] ?: 1f,
        )
    }

    private fun write(p: MutablePreferences, s: Settings) {
        p[K.theme] = s.theme.name; p[K.font] = s.fontScale; p[K.digits] = s.arabicDigits; p[K.motion] = s.reduceMotion
        p[K.alert] = s.alertMode.name; p[K.tone] = s.tone.name; p[K.buzz] = s.buzz.name; p[K.aGoal] = s.alertGoal
        p[K.aNext] = s.alertNext; p[K.aWird] = s.alertWird; p[K.every] = s.alertEvery; p[K.tap] = s.tapFeedback
        p[K.sens] = s.sensitivity; p[K.longer] = s.countLongerForms; p[K.cont] = s.continueAfterGoal; p[K.screen] = s.keepScreenOn
        if (s.latitude != null && s.longitude != null) { p[K.lat] = s.latitude; p[K.lon] = s.longitude }
        p[K.place] = s.placeName; p[K.method] = s.method; p[K.hanafi] = s.hanafiAsr; p[K.hijri] = s.hijriShift
        p[K.order] = s.cardOrder.joinToString(",") { it.name }; p[K.hidden] = s.hiddenCards.joinToString(",") { it.name }
        p[K.surah] = s.readSurah; p[K.ayah] = s.readAyah; p[K.qFont] = s.quranFont
        p[K.lastDhikr] = s.lastDhikr; p[K.lastWird] = s.lastWird; p[K.active] = s.activeWird; p[K.welcomed] = s.welcomed
        p[K.reciter] = s.reciter; p[K.repeat] = s.ayahRepeat; p[K.next] = s.nextSurah
        p[K.bookFont] = s.bookFont; p[K.bookFace] = s.bookFace.name; p[K.pageTone] = s.pageTone.name
        p[K.tafsir] = s.tafsir; p[K.tafsirFont] = s.tafsirFont
        p[K.engine] = s.speechEngine; p[K.voice] = s.speechVoice; p[K.rate] = s.speechRate; p[K.pitch] = s.speechPitch
    }
}

/** Keeps the user's own order; a card that is new to him comes in at its natural place. */
fun order(saved: List<HomeCard>): List<HomeCard> {
    val list = saved.toMutableList()
    for (c in HomeCard.entries) if (c !in list) {
        val before = HomeCard.entries.getOrNull(c.ordinal - 1)
        list.add(list.indexOf(before) + 1, c)
    }
    return list
}
