package org.alwird.daily

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.alwird.daily.data.HomeCard
import org.alwird.daily.data.ThemeMode
import org.alwird.daily.library.Fold
import org.alwird.daily.library.Kind
import org.alwird.daily.library.Move
import org.alwird.daily.speech.TafsirScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The library, the tafsir and the reading aloud, on a device and with the real sources. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class LibraryTest {
    @get:Rule(order = 0) val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        *(if (android.os.Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(Manifest.permission.RECORD_AUDIO)),
    )
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.wird

    @Before fun plain() = runBlocking {
        app.store.update { it.copy(latitude = 15.3694, longitude = 44.1910, placeName = "صنعاء", fontScale = 1f, theme = ThemeMode.LIGHT, arabicDigits = true, speechEngine = "org.alwird.daily.test", speechVoice = "", tafsir = "ar-tafsir-muyassar") }
    }

    private fun checkLayout(name: String) {
        val screen = rule.activity.resources.displayMetrics.widthPixels
        for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()) {
            val out = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
            val r = out.firstOrNull() ?: continue
            val b = n.boundsInRoot
            val wide = (0 until r.lineCount).any { r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 2 }
            if (wide || r.didOverflowHeight || n.size.width > screen || (b.width > 0 && b.width < n.size.width - 1)) println("LAYOUT $name: '${r.layoutInput.text.take(40)}' lines=${r.lineCount} overflowW=$wide overflowH=${r.didOverflowHeight} width=${n.size.width} visible=${b.width}")
        }
        println("LAYOUT $name checked")
    }

    private fun shot(name: String) {
        rule.waitForIdle(); checkLayout(name)
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { b -> File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    }

    private fun wait(text: String, ms: Long = 10000) = rule.waitUntil(ms) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun scrollTo(text: String) = rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(text, substring = true))
    private fun open(route: String) { rule.runOnUiThread { rule.activity.startActivity(Intent(rule.activity, MainActivity::class.java).putExtra(MainActivity.OPEN, route).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)) }; rule.waitForIdle() }

    /** Every ayah of the mushaf leads to its own commentary, in each tafsir that ships with the app. */
    @Test fun a_everyAyahFindsItsTafsir() {
        val missing = HashMap<String, Int>()
        for (t in app.tafsir.all.filter { it.bundled }) for (s in app.content.surahs) {
            val list = runBlocking { app.tafsir.surah(t, s.number) }
            assertTrue("${t.slug} ${s.number}", list.all { it.from in 1..s.ayahs && it.to in it.from..s.ayahs && it.text.isNotBlank() && it.parts.isNotEmpty() })
            assertTrue("${t.slug} ${s.number} order", list.zipWithNext().all { (a, b) -> a.to < b.from })
            val covered = list.sumOf { it.to - it.from + 1 }
            if (covered < s.ayahs) missing.merge(t.slug, s.ayahs - covered, Int::plus)
        }
        println("TAFSIR missing $missing")
        assertEquals(mapOf("ar-tafsir-al-jalalayn" to 226), missing)
        // Known words of known ayahs.
        fun has(slug: String, s: Int, a: Int, w: String) = assertTrue("$slug $s:$a", Fold.of(w) in Fold.of(runBlocking { app.tafsir.passage(app.tafsir.of(slug), s, a) }!!.text))
        has("ar-tafsir-al-jalalayn", 2, 1, "اللَّه أعْلَم بِمُرادِهِ"); has("ar-tafsir-muyassar", 112, 3, "ليس له ولد"); has("ar-tafsir-al-mukhtasar", 2, 1, "الحروف")
        assertNull(runBlocking { app.tafsir.passage(app.tafsir.of("ar-tafsir-al-jalalayn"), 2, 82) })
    }

    @Test fun b_touchingTheFirstAyahOfBaqarahOpensItsTafsir() {
        open("surah/2/1"); wait("الٓمٓ")
        rule.onAllNodesWithText("الٓمٓ", substring = true).onFirst().performClick()
        wait("سورة البقرة، الآية ١"); wait("التفسير الميسّر"); wait("سميت البقرة"); shot("30-tafsir-alif-lam-mim")
        rule.onNodeWithTag("tafsir-ayah").assertExists()
        rule.onNodeWithContentDescription("تكبير خط التفسير").performClick()
        rule.waitUntil(5000) { app.settings.value.tafsirFont > 19f }
        rule.onNodeWithContentDescription("حفظ التفسير في المفضلة").performClick()
        rule.waitUntil(5000) { rule.onAllNodesWithContentDescription("إزالة التفسير من المفضلة").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("التالية").performClick(); wait("سورة البقرة، الآية ٢")
        rule.onNodeWithText("السابقة").performClick(); wait("سورة البقرة، الآية ١")
        rule.onNodeWithText("تغيير").performClick(); wait("اختر التفسير"); shot("31-choose-tafsir")
        rule.onAllNodes(hasScrollAction()).onLast().performScrollToNode(hasText("ابن كثير", substring = true))
        rule.onAllNodesWithText("تفسير القرآن العظيم، ابن كثير").onLast().performClick()
        wait("ابن كثير"); rule.waitUntil(20000) { try { rule.onAllNodes(hasScrollAction()).onLast().performScrollToNode(hasText("تَفْسِيرُ سُورَةِ الْبَقَرَةِ", substring = true)); true } catch (e: AssertionError) { false } }; shot("32-ibn-kathir")
        runBlocking { app.store.update { it.copy(tafsirFont = 19f) } }
    }

    @Test fun c_groupedAyahsShowTheirRange() {
        val t = app.tafsir.of("ar-tafsir-ibn-kathir")
        val p = runBlocking { app.tafsir.surah(t, 2) }.first { it.to > it.from }
        open("surah/2/${p.to}?t=${t.slug}")
        wait("هذا التفسير للآيات من"); shot("33-tafsir-range")
    }

    @Test fun d_tafsirIsReadAloudAndGoesOn() {
        open("surah/112/1?t=ar-tafsir-muyassar"); wait("استمع للتفسير")
        rule.onNodeWithText("استمع للتفسير").performClick()
        val t = app.tafsir.of("ar-tafsir-muyassar")
        rule.waitUntil(20000) { app.speaker.now.value?.let { it.playing && !it.loading } == true }
        shot("34-tafsir-aloud")
        rule.waitUntil(40000) { app.speaker.now.value?.key == TafsirScript.key(t, 112, 2) }
        rule.waitForIdle(); wait("الآية ٢")
        rule.runOnUiThread { app.speaker.pause() }
        assertFalse(app.speaker.now.value!!.playing)
        rule.runOnUiThread { app.speaker.stop() }
    }

    @Test fun e_otherTafsirComesFromTheInternetAndStays() {
        val t = app.tafsir.of("ar-tafsir-al-tabari")
        val p = runBlocking { app.tafsir.passage(t, 112, 1) }!!
        assertTrue(p.text.length > 500)
        assertEquals(1, app.tafsir.saved(t)); assertTrue(app.tafsir.bytes() > 500)
        val small = app.tafsir.of("ar-gharib-al-quran-ibn-qutayba")
        rule.runOnUiThread { app.tafsir.download(small) }
        rule.waitUntil(120000) { app.tafsir.transfers.value[small.slug] == null || app.tafsir.transfers.value[small.slug]?.state == Move.FAILED }
        assertEquals(114, app.tafsir.saved(small))
        open("tafsirs"); wait("التفسير المختار هنا"); shot("35-tafsirs")
    }

    @Test fun f_homeCardStandsUnderTheWird() {
        val order = app.settings.value.cardOrder
        assertEquals(order.indexOf(HomeCard.WIRD) + 1, order.indexOf(HomeCard.LIBRARY))
        wait("الصلاة القادمة"); rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("المكتبة الإسلامية")); rule.waitForIdle(); shot("36-home-library")
        rule.onNodeWithTag("library-card").performSemanticsAction(SemanticsActions.OnClick)
        wait("كتاب اليوم", 20000); shot("37-library")
        scrollTo("الأقسام"); shot("38-sections")
        scrollTo("الحديث النبوي"); rule.onAllNodesWithText("الحديث النبوي").onFirst().performClick()
        wait("صحيح البخاري"); shot("39-hadith")
    }

    @Test fun g_searchOpensABookToReadOffline() {
        open("find"); rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("الاربعون النوويه")
        wait("الأربعون النووية"); wait("النووي"); Thread.sleep(600)
        rule.onAllNodesWithText("الأربعون النووية").onLast().performSemanticsAction(SemanticsActions.OnClick)
        wait("استمع إلى الكتاب", 20000); shot("40-book")
        rule.onNodeWithText("قراءة").performClick()
        wait("الفهرس", 20000); wait("بسم الله الرحمن الرحيم"); shot("41-reader")
        rule.onNodeWithText("الفهرس").performClick(); wait("علاماتي وملاحظاتي"); shot("42-index")
        rule.onAllNodesWithText("مقدمة المؤلف").onLast().performClick(); rule.waitForIdle()
        rule.onNodeWithText("بحث").performClick(); rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("انما الاعمال بالنيات")
        wait("موضع", 15000); shot("43-search-in-book")
        rule.onAllNodesWithText("الأعمال", substring = true).onLast().performClick(); Thread.sleep(700); shot("44-search-hit")
        rule.waitUntil(8000) { runBlocking { app.shelf.dao.book("0676Nawawi.ArbacunaNawawiyya")?.para ?: 0 } > 3 }
        rule.onNodeWithText("المظهر").performClick(); wait("لون الصفحة"); rule.onNodeWithText("مريح للعين").performClick(); Thread.sleep(500); shot("45-look")
        runBlocking { app.store.update { it.copy(pageTone = org.alwird.daily.data.PageTone.AUTO) } }
    }

    @Test fun h_highlightsAndNotesAreKept() {
        val id = "0676Nawawi.ArbacunaNawawiyya"
        runBlocking { app.shelf.dao.clearMarks(id) }
        open("read/$id/2"); wait("الحمد لله رب العالمين", 20000)
        rule.onAllNodesWithText("الحمد لله رب العالمين", substring = true).onFirst().performClick(); wait("استمع من هنا"); shot("46-paragraph")
        rule.onNodeWithContentDescription("تظليل أخضر").performClick()
        rule.waitUntil(5000) { runBlocking { marks(id) }.any { it.color == 1 && it.end > it.start } }
        rule.waitForIdle()
        rule.onAllNodesWithText("الحمد لله رب العالمين", substring = true).onFirst().performClick(); wait("ملاحظة")
        rule.onNodeWithText("ملاحظة").performClick(); rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("فائدة نفيسة")
        rule.onNodeWithText("حفظ الملاحظة").performClick(); wait("فائدة نفيسة"); shot("47-marked")
    }
    private suspend fun marks(id: String) = app.shelf.dao.marks(id).first()

    @Test fun i_bookIsReadAloudInTheBackground() {
        val id = "0620IbnQudamaMaqdisi.LumcatIctiqad"
        open("book/$id"); wait("استمع إلى الكتاب", 20000); rule.onNodeWithText("استمع إلى الكتاب").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(20000) { app.speaker.now.value?.let { it.key == id && it.playing && !it.loading } == true }
        shot("48-speech-bar")
        val nm = rule.activity.getSystemService(android.app.NotificationManager::class.java)
        rule.waitUntil(10000) { nm.activeNotifications.any { it.id == 1002 } }
        val before = app.speaker.now.value!!.para
        InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
        Thread.sleep(15000)
        val n = app.speaker.now.value!!
        println("SPEECH in the background from $before to ${n.para}, $n")
        assertTrue(n.playing); assertTrue(n.para > before)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { app.speaker.chapter(1) }
        val chapter = app.speaker.now.value!!.para; Thread.sleep(1500)
        runBlocking { val b = app.shelf.open(id); assertEquals(Kind.HEAD, b.paragraph(chapter).kind); b.close() }
        // The recitation of the Quran silences the book, and the book never speaks over it.
        InstrumentationRegistry.getInstrumentation().runOnMainSync { app.speaker.pause() }
        Thread.sleep(800); assertFalse(app.speaker.now.value!!.playing)
        val heard = runBlocking { app.shelf.dao.book(id)!! }
        assertTrue("$heard", heard.heard >= before && heard.heardAt > 0)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { app.speaker.stop() }
    }

    @Test fun j_downloadPausesResumesAndDeletesWithoutLosingThePlace() {
        val c = runBlocking { app.shelf.catalog() }
        println("LIBRARY ${c.books.size} books, ${c.authors} authors, ${c.sections.size} sections")
        val b = c.book("0774IbnKathir.Bidaya")!!
        rule.runOnUiThread { app.shelf.download(b) }
        rule.waitUntil(60000) { (app.shelf.transfers.value[b.id]?.got ?: 0) > 300_000 }
        rule.runOnUiThread { app.shelf.pause(b.id) }
        rule.waitUntil(20000) { app.shelf.transfers.value[b.id]?.state == Move.PAUSED || app.shelf.here(b) }
        val got = app.shelf.transfers.value[b.id]?.got ?: 0
        println("DOWNLOAD paused at $got of ${app.shelf.transfers.value[b.id]?.whole}")
        open("book/${b.id}"); rule.waitForIdle(); Thread.sleep(1500); shot("49-paused")
        val firsts = ArrayList<Long>()
        rule.runOnUiThread { app.shelf.download(b) }
        rule.waitUntil(180000) { app.shelf.transfers.value[b.id]?.let { if (it.state == Move.RUNNING) firsts += it.got }; app.shelf.here(b) && app.shelf.transfers.value[b.id] == null || app.shelf.transfers.value[b.id]?.state == Move.FAILED }
        println("DOWNLOAD resumed at ${firsts.firstOrNull()} ${app.shelf.transfers.value[b.id]}")
        assertTrue(app.shelf.here(b))
        val t = System.nanoTime(); val book = runBlocking { app.shelf.open(b.id) }
        println("BOOK ${book.size} paragraphs, ${book.headings.size} headings, opened in ${(System.nanoTime() - t) / 1_000_000} ms"); assertTrue(book.size > 50000)
        book.close()
        open("read/${b.id}/40000"); wait("الفهرس", 30000); Thread.sleep(1500); shot("50-big-book")
        rule.waitUntil(8000) { runBlocking { app.shelf.dao.book(b.id)?.para } == 40000 }
        rule.runOnUiThread { app.shelf.delete(b.id) }
        rule.waitUntil(10000) { !app.shelf.here(b) }
        assertEquals(40000, runBlocking { app.shelf.dao.book(b.id)?.para })
    }

    @Test fun k_ownEpubOpensAndScannedPdfIsExplained() {
        val dir = app.cacheDir
        val epub = File(dir, "كتابي.epub")
        ZipOutputStream(epub.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("META-INF/container.xml", """<?xml version="1.0"?><container xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/a.opf"/></rootfiles></container>""")
            put("OEBPS/a.opf", """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf"><manifest><item id="c1" href="t/one.xhtml"/><item id="c2" href="t/two.xhtml"/></manifest><spine><itemref idref="c1"/><itemref idref="c2"/></spine></package>""")
            put("OEBPS/t/one.xhtml", "<html><head><title>x</title></head><body><h1>الباب الأول</h1><p>نص <b>الفقرة</b> الأولى &amp; تتمته.</p></body></html>")
            put("OEBPS/t/two.xhtml", "<html><body><h1>الباب الثاني</h1><p>نص الفقرة الثانية.</p></body></html>")
        }
        assertNull(runBlocking { app.shelf.add(Uri.fromFile(epub)) })
        val pdf = File(dir, "مصور.pdf")
        android.graphics.pdf.PdfDocument().run { repeat(3) { i -> val p = startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(300, 400, i + 1).create()); p.canvas.drawCircle(150f, 200f, 50f, android.graphics.Paint()); finishPage(p) }; pdf.outputStream().use { writeTo(it) }; close() }
        assertNull(runBlocking { app.shelf.add(Uri.fromFile(pdf)) })
        val own = runBlocking { app.shelf.dao.own().first() }
        val e = own.first { it.kind == "epub" }; val p = own.first { it.kind == "pdf" }
        runBlocking { app.shelf.open(e.id).use { b -> assertEquals(listOf("الباب الأول", "الباب الثاني"), b.headings.map { it.title }); assertEquals("نص الفقرة الأولى & تتمته.", b.paragraph(1).text) } }
        open("books/own"); wait("إضافة كتاب من هاتفك"); shot("51-own")
        open("pdf/${p.id}"); wait("الصفحة ١ من ٣"); Thread.sleep(800); shot("52-pdf")
        rule.runOnUiThread { app.shelf.remove(e); app.shelf.remove(p) }
    }

    @Test fun l_searchInsideSavedBooks() {
        open("find"); rule.onNodeWithText("نصوص كتب هاتفي").performClick()
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("إنما الأعمال بالنيات")
        wait("موضع", 60000); Thread.sleep(1500); shot("53-search-inside")
    }

    @Test fun m_newScreensFitLargeTextAndNight() {
        runBlocking { app.store.update { it.copy(fontScale = 1.5f, theme = ThemeMode.DARK) } }
        for (r in listOf("library", "books/aqida", "book/0676Nawawi.RiyadSalihin", "read/0676Nawawi.RiyadSalihin/30", "tafsirs", "tafsir-favorites", "speech", "storage", "reading-stats", "find", "surah/112/1?t=ar-tafsir-al-mukhtasar", "sources")) {
            open(r); Thread.sleep(1200); shot("60-" + r.substringBefore('?').replace('/', '-'))
        }
        runBlocking { app.store.update { it.copy(fontScale = 1f, theme = ThemeMode.LIGHT) } }
    }

    @Test fun n_phoneWithoutArabicVoiceGetsAClearMessage() {
        runBlocking { app.store.update { it.copy(speechEngine = "") } }
        rule.waitUntil(5000) { app.settings.value.speechEngine.isEmpty() }
        open("speech"); rule.waitUntil(20000) { app.speaker.voices.value != null }
        println("VOICES ${app.speaker.voices.value} ENGINES ${app.speaker.engines.value}"); shot("61-voices")
        if (app.speaker.voices.value!!.isEmpty()) { rule.onNodeWithText("تجربة الصوت").performClick(); rule.waitUntil(20000) { app.speaker.now.value?.error != null }; println("VOICE message ${app.speaker.now.value?.error}"); shot("62-no-voice") }
        rule.runOnUiThread { app.speaker.stop() }
    }
}
