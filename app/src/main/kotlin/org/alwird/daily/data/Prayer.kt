package org.alwird.daily.data

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.CalculationParameters
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.HighLatitudeRule
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

data class PrayerTime(val name: String, val at: Instant)
data class City(val name: String, val lat: Double, val lon: Double)

object Prayer {
    val methods = listOf(
        "أم القرى (مكة)" to CalculationMethod.UMM_AL_QURA,
        "رابطة العالم الإسلامي" to CalculationMethod.MUSLIM_WORLD_LEAGUE,
        "الهيئة المصرية العامة للمساحة" to CalculationMethod.EGYPTIAN,
        "جامعة العلوم الإسلامية بكراتشي" to CalculationMethod.KARACHI,
        "دبي" to CalculationMethod.DUBAI,
        "الكويت" to CalculationMethod.KUWAIT,
        "قطر" to CalculationMethod.QATAR,
        "أمريكا الشمالية (ISNA)" to CalculationMethod.NORTH_AMERICA,
    )

    val cities = listOf(
        City("صنعاء", 15.3694, 44.1910), City("عدن", 12.7855, 45.0187), City("تعز", 13.5795, 44.0209), City("الحديدة", 14.7978, 42.9545),
        City("إب", 13.9667, 44.1833), City("المكلا", 14.5425, 49.1242), City("ذمار", 14.5427, 44.4051), City("مأرب", 15.4625, 45.3258),
        City("صعدة", 16.9402, 43.7639), City("سيئون", 15.9430, 48.7873), City("عمران", 15.6594, 43.9439), City("حجة", 15.6943, 43.6058),
        City("الضالع", 13.6957, 44.7314), City("البيضاء", 13.9852, 45.5727), City("رداع", 14.4141, 44.8377), City("سقطرى", 12.6500, 54.0200),
        City("مكة المكرمة", 21.4225, 39.8262), City("المدينة المنورة", 24.4686, 39.6142), City("الرياض", 24.7136, 46.6753), City("جدة", 21.4858, 39.1925),
        City("الدمام", 26.4207, 50.0888), City("أبها", 18.2164, 42.5053), City("جازان", 16.8892, 42.5511), City("نجران", 17.4917, 44.1277),
        City("القدس", 31.7683, 35.2137), City("غزة", 31.5017, 34.4668), City("عمّان", 31.9539, 35.9106), City("دمشق", 33.5138, 36.2765),
        City("بيروت", 33.8938, 35.5018), City("بغداد", 33.3152, 44.3661), City("البصرة", 30.5085, 47.7804), City("الكويت", 29.3759, 47.9774),
        City("المنامة", 26.2235, 50.5876), City("الدوحة", 25.2854, 51.5310), City("أبوظبي", 24.4539, 54.3773), City("دبي", 25.2048, 55.2708),
        City("مسقط", 23.5880, 58.3829), City("صلالة", 17.0151, 54.0924), City("القاهرة", 30.0444, 31.2357), City("الإسكندرية", 31.2001, 29.9187),
        City("الخرطوم", 15.5007, 32.5599), City("طرابلس", 32.8872, 13.1913), City("تونس", 36.8065, 10.1815), City("الجزائر", 36.7538, 3.0588),
        City("الرباط", 34.0209, -6.8416), City("الدار البيضاء", 33.5731, -7.5898), City("نواكشوط", 18.0735, -15.9582), City("مقديشو", 2.0469, 45.3182),
        City("جيبوتي", 11.5721, 43.1456), City("إسطنبول", 41.0082, 28.9784), City("كوالالمبور", 3.1390, 101.6869), City("جاكرتا", -6.2088, 106.8456),
        City("لندن", 51.5074, -0.1278), City("باريس", 48.8566, 2.3522), City("برلين", 52.5200, 13.4050), City("نيويورك", 40.7128, -74.0060), City("تورونتو", 43.6532, -79.3832),
    )

    fun times(day: LocalDate, s: Settings): List<PrayerTime> {
        val lat = s.latitude ?: return emptyList()
        val lon = s.longitude ?: return emptyList()
        val params: CalculationParameters = methods.getOrElse(s.method) { methods[0] }.second.parameters
        params.madhab = if (s.hanafiAsr) Madhab.HANAFI else Madhab.SHAFI
        if (kotlin.math.abs(lat) > 48) params.highLatitudeRule = HighLatitudeRule.SEVENTH_OF_THE_NIGHT
        val t = PrayerTimes(Coordinates(lat, lon), DateComponents(day.year, day.monthValue, day.dayOfMonth), params)
        return listOf("الفجر" to t.fajr, "الشروق" to t.sunrise, "الظهر" to t.dhuhr, "العصر" to t.asr, "المغرب" to t.maghrib, "العشاء" to t.isha)
            .mapNotNull { (n, d) -> d?.let { PrayerTime(n, it.toInstant()) } }
    }

    /** The next obligatory prayer (sunrise is not one). */
    fun next(now: Instant, zone: ZoneId, s: Settings): PrayerTime? {
        val today = now.atZone(zone).toLocalDate()
        return (times(today, s) + times(today.plusDays(1), s)).firstOrNull { it.name != "الشروق" && it.at.isAfter(now) }
    }

    private val hijriMonths = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )
    private val months = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    private val days = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")

    /** Umm al-Qura date; [shift] lets the user follow the local moon sighting. */
    fun hijri(day: LocalDate, shift: Int): String {
        val h = HijrahDate.from(day.plusDays(shift.toLong()))
        return "${h.get(ChronoField.DAY_OF_MONTH)} ${hijriMonths[h.get(ChronoField.MONTH_OF_YEAR) - 1]} ${h.get(ChronoField.YEAR)} هـ"
    }

    fun gregorian(day: LocalDate) = "${days[day.dayOfWeek.value - 1]} ${day.dayOfMonth} ${months[day.monthValue - 1]} ${day.year} م"
}
