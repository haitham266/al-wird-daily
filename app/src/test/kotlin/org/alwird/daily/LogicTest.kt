package org.alwird.daily

import org.alwird.daily.counter.Reminders
import org.alwird.daily.data.Content
import org.alwird.daily.data.Prayer
import org.alwird.daily.data.Settings
import org.alwird.daily.recitation.Recitation
import org.alwird.daily.recitation.Reciters
import org.alwird.daily.recitation.Track
import org.alwird.daily.ui.digits
import org.alwird.daily.ui.duration
import org.alwird.daily.ui.streak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class LogicTest {
    private val aden = ZoneId.of("Asia/Aden")
    private val sanaa = Settings(latitude = 15.3694, longitude = 44.1910)

    @Test fun prayerTimesAreInOrderAllYear() {
        for (d in 0L until 366) {
            val t = Prayer.times(LocalDate.of(2027, 1, 1).plusDays(d), sanaa)
            assertEquals(6, t.size)
            assertTrue(t.zipWithNext().all { (a, b) -> a.at < b.at })
        }
    }

    @Test fun sanaaNoonIsPlausible() {
        val dhuhr = Prayer.times(LocalDate.of(2027, 1, 1), sanaa)[2].at.atZone(aden)
        // Solar noon at 44.19 E is 12:03 local mean clock time plus the equation of time (about 3 minutes).
        assertTrue(dhuhr.toString(), dhuhr.hour == 12 && dhuhr.minute in 4..10)
    }

    @Test fun afterIshaTheNextPrayerIsTomorrowsFajr() {
        val next = Prayer.next(Instant.parse("2027-01-01T20:00:00Z"), aden, sanaa)!!
        assertEquals("الفجر", next.name)
        assertEquals(LocalDate.of(2027, 1, 2), next.at.atZone(aden).toLocalDate())
    }

    @Test fun hijriDate() {
        assertEquals("1 رمضان 1446 هـ", Prayer.hijri(LocalDate.of(2025, 3, 1), 0))
        assertEquals("2 رمضان 1446 هـ", Prayer.hijri(LocalDate.of(2025, 3, 1), 1))
    }

    @Test fun reminderRollsToTomorrow() {
        val now = ZonedDateTime.of(2027, 1, 1, 18, 0, 0, 0, aden)
        assertEquals(2, Reminders.next(now, 6, 0).dayOfMonth)
        assertEquals(1, Reminders.next(now, 18, 30).dayOfMonth)
    }

    @Test fun streakSurvivesAnUnfinishedToday() {
        val today = LocalDate.of(2027, 1, 10)
        assertEquals(2, streak(listOf("2027-01-09", "2027-01-08", "2027-01-05"), today))
        assertEquals(3, streak(listOf("2027-01-10", "2027-01-09", "2027-01-08"), today))
        assertEquals(0, streak(listOf("2027-01-07"), today))
    }

    @Test fun formatting() {
        assertEquals("٦٥٠", digits(650, Settings()))
        assertEquals("650", digits(650, Settings(arabicDigits = false)))
        assertEquals("01:05", duration(65_000)); assertEquals("1:00:01", duration(3_601_000))
    }

    @Test fun recitationQueue() {
        val husary = Reciters.of("husary"); val dukhain = Reciters.of("dukhain")
        val q = Recitation.queue(husary, 112, 4, 1, 2)
        assertEquals(listOf(0, 1, 1, 2, 2, 3, 3, 4, 4), q.map { it.ayah })
        assertTrue(q[0].url.endsWith("/001001.mp3")); assertTrue(q[1].url.endsWith("/112001.mp3"))
        assertEquals(1, Recitation.queue(husary, 9, 129, 1, 1).first().ayah) // no basmala before at-Tawbah
        assertEquals(255, Recitation.queue(husary, 2, 286, 255, 1).first().ayah)
        assertTrue(Recitation.queue(dukhain, 18, 110, 5, 3).single().url.endsWith("/018.mp3"))
        assertEquals(q[1], Track.parse(q[1].id))
    }

    @Test fun placeInTheRecordingTellsTheAyah() {
        val (surah, t) = org.alwird.daily.recitation.Timing.parse("112|19879|5220,7720,10080,12860")
        assertEquals(112, surah); assertEquals(listOf(0, 1, 1, 2, 4, 4), listOf(0L, 5220L, 7719L, 7720L, 12860L, 99999L).map(t::at))
        assertEquals(7720, t.end(1)); assertEquals(19879, t.end(4)); assertEquals(10080, t.start(3))
    }

    @Test fun timingsFitTheMushaf() {
        val counts = java.io.File("src/main/assets/quran/surahs.txt").readLines().filter { it.isNotEmpty() }.map { it.split('|')[3].toInt() }
        for (r in Reciters.all.filter { it.timings == Reciters.BUNDLED }) {
            val all = java.io.File("src/main/assets/timings/${r.id}.txt").readLines().filter { it.isNotEmpty() }.associate(org.alwird.daily.recitation.Timing::parse)
            assertEquals(r.id, r.surahs ?: (1..114).toSet(), all.keys)
            for ((s, t) in all) { assertEquals(counts[s - 1], t.ayahs); assertTrue((1..t.ayahs).all { t.start(it) < t.end(it) }) }
        }
    }

    @Test fun thirtyJuz() = assertEquals(30, Content.juz.size)
}
