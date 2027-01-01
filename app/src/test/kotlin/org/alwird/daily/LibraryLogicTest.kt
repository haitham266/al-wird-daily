package org.alwird.daily

import org.alwird.daily.data.HomeCard
import org.alwird.daily.data.order
import org.alwird.daily.library.BookText
import org.alwird.daily.library.Fold
import org.alwird.daily.library.Kind
import org.alwird.daily.library.Passage
import org.alwird.daily.speech.Segments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LibraryLogicTest {
    private fun book(source: String): BookText {
        val t = File.createTempFile("book", ".txt"); val i = File.createTempFile("book", ".idx"); i.delete()
        BookText.convert(source.byteInputStream(), t, i)
        return BookText.open(t, i)
    }

    @Test fun markupGoesAndWordsStay() {
        val b = book("""######OpenITI#
#META# 010.AuthorNAME	:: x
#META#Header#End#

# PageV00P000
### | كتاب الإيمان
# قال الله تعالى @QB@ الحمد لله @QE@ وهذا
~~سطر متصل ms12 بما قبله PageV02P015 وما بعده.
# بيت أول%~%شطر ثان
### || باب
# كلام المؤلف __________ (1) حاشية المحقق PageV02P016
# ثم يعود المتن.
# PageV02P017
""")
        assertEquals(listOf("كتاب الإيمان", "باب"), b.headings.map { it.title })
        assertEquals(listOf(1, 2), b.headings.map { it.level })
        assertEquals("قال الله تعالى ﴿الحمد لله﴾ وهذا سطر متصل بما قبله وما بعده.", b.paragraph(1).text)
        assertEquals("بيت أول ... شطر ثان", b.paragraph(2).text)
        assertEquals(2 to 15, b.page(1)); assertEquals(2 to 16, b.page(2))
        assertEquals(listOf(Kind.TEXT, Kind.NOTE, Kind.TEXT), listOf(4, 5, 6).map { b.paragraph(it).kind })
        assertEquals(2 to 17, b.page(6)); assertEquals(7, b.size)
        b.close()
    }

    @Test fun longParagraphsLoseNothing() {
        val words = (1..3000).map { "كلمة$it" + if (it % 17 == 0) "." else "" }
        val b = book("# " + words.joinToString(" "))
        val parts = (0 until b.size).map { b.paragraph(it) }
        assertTrue(b.size > 5); assertTrue(parts.all { it.text.length <= 1400 }); assertEquals(Kind.TEXT, parts[0].kind); assertTrue(parts.drop(1).all { it.kind == Kind.MORE })
        assertEquals(words, parts.flatMap { it.text.split(' ') })
        b.close()
    }

    @Test fun searchIgnoresHarakatAndFindsTheRightLetters() {
        val s = "قَالَ: إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ وَإِنَّمَا"
        val r = Fold.find(s, Fold.of("الاعمال بالنيات")).single()
        assertEquals("الأَعْمَالُ بِالنِّيَّاتِ", s.substring(r))
    }

    @Test fun speechCoversTheWholeTextAndKeepsPlaces() {
        val s = ("قال النبي ﷺ (1): «إنما الأعمال بالنيات». " + "كلام طويل يتبعه كلام، ".repeat(60)).trim()
        val l = Segments.ranges(s)
        assertEquals(s.filterNot { it.isWhitespace() }, l.joinToString("") { s.substring(it) }.filterNot { it.isWhitespace() })
        assertTrue(l.all { it.last - it.first < 330 })
        val first = Segments.of(0, s).first()
        assertTrue("صلى الله عليه وسلم" in first.spoken); assertTrue('1' !in first.spoken)
        assertEquals('إ', s[first.at(first.spoken.indexOf("إنما"))])
        assertEquals(s.length, Segments.of(0, s, 50).last().to)
    }

    @Test fun tafsirPartsKeepEveryWord() {
        val long = (1..900).joinToString(" ") { "لفظ$it" }
        val p = Passage(1, 2, "(p-٦٣)أوله\n\n* *\n$long\nصفحة ٣\nآخره")
        assertEquals("أوله", p.parts.first()); assertEquals("آخره", p.parts.last())
        assertEquals(long, p.parts.drop(1).dropLast(1).joinToString(" "))
    }

    @Test fun libraryCardComesInUnderTheWird() {
        val old = listOf(HomeCard.STATS, HomeCard.WIRD, HomeCard.PRAYER, HomeCard.RESUME, HomeCard.SHORTCUTS, HomeCard.QURAN)
        assertEquals(listOf(HomeCard.STATS, HomeCard.WIRD, HomeCard.LIBRARY, HomeCard.PRAYER, HomeCard.RESUME, HomeCard.SHORTCUTS, HomeCard.QURAN), order(old))
        assertEquals(HomeCard.entries.toList(), order(emptyList()))
    }
}
