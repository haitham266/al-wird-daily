package org.alwird.daily

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.runBlocking
import org.alwird.daily.counter.Mic
import org.alwird.daily.data.ThemeMode
import org.alwird.engine.DhikrListener
import org.alwird.engine.ListenerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.time.LocalDate

/** Drives the real app on a device: real database, real speech model, real microphone service. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AppTest {
    @get:Rule(order = 0) val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        *(if (android.os.Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(Manifest.permission.RECORD_AUDIO)),
    )
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.wird

    @Before fun city() = runBlocking {
        app.store.update { it.copy(latitude = 15.3694, longitude = 44.1910, placeName = "صنعاء", fontScale = 1f, theme = ThemeMode.LIGHT, arabicDigits = true) }
    }

    /** Reports any text that is cut off or runs outside the screen. */
    private fun checkLayout(name: String) {
        val screen = rule.activity.resources.displayMetrics.widthPixels
        for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()) {
            val out = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
            val r = out.firstOrNull() ?: continue
            val b = n.boundsInRoot
            val full = n.size.width
            val wide = (0 until r.lineCount).any { r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 2 }
            if (wide || r.didOverflowHeight || full > screen || (b.width > 0 && b.width < full - 1)) println("LAYOUT $name: '${r.layoutInput.text.take(40)}' lines=${r.lineCount} overflowW=$wide overflowH=${r.didOverflowHeight} width=$full visible=${b.width}")
        }
        println("LAYOUT $name checked")
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        checkLayout(name)
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { b -> File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    }

    private fun tab(t: String) = rule.onAllNodesWithText(t).onLast().performClick()
    private fun wait(text: String, ms: Long = 8000) = rule.waitUntil(ms) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun scrollTo(text: String) = rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(text, substring = true))

    @Test fun a_everyTabOpens() {
        wait("الصلاة القادمة"); shot("01-home")
        tab("القرآن"); wait("الفاتحة"); shot("02-quran")
        tab("المسبحة"); wait("أورادي"); shot("03-tasbih")
        tab("الأذكار"); wait("أذكار الصباح"); shot("04-adhkar")
        tab("المزيد"); wait("الإحصائيات والسجل"); shot("05-more")
    }

    @Test fun b_dedicationShowsNameAndNumber() {
        tab("المزيد"); wait("الإحصائيات والسجل")
        scrollTo("من هيثم العريفي")
        rule.onNodeWithText("هذا البرنامج مجاني لوجه الله تعالى").assertIsDisplayed()
        rule.onNodeWithText("من هيثم العريفي").assertIsDisplayed()
        scrollTo("مراسلة هيثم على واتساب")
        rule.onNodeWithText("00967 775 130 005").assertIsDisplayed()
        shot("06-dedication")
    }

    @Test fun c_manualCountingSavesUndoesAndFinishes() {
        val before = runBlocking { app.dao.count(LocalDate.now().toString(), 0, 1) ?: 0 }
        tab("المسبحة"); wait("أورادي"); scrollTo("أَسْتَغْفِرُ اللَّهَ")
        rule.onAllNodesWithText("أَسْتَغْفِرُ اللَّهَ").onFirst().performClick()
        wait("بدء الاستماع")
        repeat(5) { rule.onNodeWithTag("ring").performClick() }
        rule.waitUntil(5000) { app.session.session.value?.current?.done == before + 5 }
        shot("07-counter")
        rule.onNodeWithContentDescription("تراجع").performScrollTo().performClick()
        rule.onNodeWithContentDescription("إنقاص").performClick()
        rule.waitUntil(5000) { app.session.session.value?.current?.done == before + 3 }
        assertEquals(before + 3, runBlocking { app.dao.count(LocalDate.now().toString(), 0, 1) })
        rule.onNodeWithText("إنهاء").performScrollTo().performClick()
        wait("تقبّل الله منك"); shot("08-summary")
        rule.onNodeWithText("تم").performScrollTo().performClick()
    }

    @Test fun d_microphoneServiceListensPausesAndStops() {
        rule.runOnUiThread { app.session.open(2, 0) }
        rule.waitUntil(5000) { app.session.session.value?.current?.dhikr?.id == 2L }
        rule.runOnUiThread { rule.activity.startActivity(Intent(rule.activity, MainActivity::class.java).putExtra(MainActivity.OPEN, "counter").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        wait("بدء الاستماع"); rule.onNodeWithText("بدء الاستماع").performScrollTo().performClick()
        rule.waitUntil(20000) { app.session.session.value?.mic == Mic.LISTENING }
        shot("09-listening")
        val nm = rule.activity.getSystemService(android.app.NotificationManager::class.java)
        rule.waitUntil(8000) { nm.activeNotifications.any { it.id == 7 } }
        // Leave the app: the session must keep listening in the background.
        InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
        Thread.sleep(4000)
        assertEquals(Mic.LISTENING, app.session.session.value?.mic)
        app.startService(Intent(app, org.alwird.daily.counter.ListeningService::class.java).setAction("pause"))
        Thread.sleep(1500); assertEquals(Mic.PAUSED, app.session.session.value?.mic)
        app.startService(Intent(app, org.alwird.daily.counter.ListeningService::class.java).setAction("resume"))
        Thread.sleep(3000); assertEquals(Mic.LISTENING, app.session.session.value?.mic)
        app.startService(Intent(app, org.alwird.daily.counter.ListeningService::class.java).setAction("end"))
        Thread.sleep(1500)
        assertTrue(app.session.session.value?.finished == true)
        assertTrue(nm.activeNotifications.none { it.id == 7 })
        rule.runOnUiThread { app.session.close() }
    }

    @Test fun e_speechModelRunsOnTheDevice() {
        val listener = DhikrListener(app.model.get(), ListenerConfig("سبحان الله"))
        val noise = java.util.Random(1)
        val t = System.nanoTime()
        val hits = listener.accept(FloatArray(16000 * 10) { (noise.nextGaussian() * .03).toFloat() }).size + listener.finish().size
        println("model time for 10 s: ${(System.nanoTime() - t) / 1_000_000} ms")
        assertEquals(0, hits)
    }

    @Test fun f_wirdMovesToTheNextDhikrByItself() {
        rule.runOnUiThread { app.session.open(0, 1) }
        rule.waitUntil(5000) { app.session.session.value?.wirdId == 1L }
        val s = app.session.session.value!!
        rule.runOnUiThread { app.session.add(s.remaining) }
        rule.waitUntil(5000) { app.session.session.value?.index == s.index + 1 }
        rule.runOnUiThread { app.session.close() }
    }

    @Test fun g_customDhikrCanBeAddedAndFound() {
        tab("المسبحة"); scrollTo("ذكر جديد"); rule.onNodeWithText("ذكر جديد").performClick()
        wait("أو سجّله بصوتك"); shot("10-new-dhikr")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("رب اغفر لي وتب علي")
        scrollTo("حفظ الذكر"); rule.onNodeWithText("حفظ الذكر").performClick()
        wait("أورادي"); scrollTo("رب اغفر لي وتب علي")
    }

    @Test fun h_quranReadingAndSearch() {
        tab("القرآن"); wait("الفاتحة")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("الله لا اله الا هو الحي القيوم")
        wait("البقرة، الآية ٢٥٥"); rule.onNodeWithText("البقرة، الآية ٢٥٥").performClick()
        wait("سورة البقرة"); wait("٢٥٥"); shot("11-reader")
        rule.waitUntil(8000) { app.settings.value.readSurah == 2 && app.settings.value.readAyah >= 250 }
    }

    /** Uses the real servers: every reciter must really play. */
    @Test fun j_everyReciterPlays() {
        val failed = ArrayList<String>()
        for (r in org.alwird.daily.recitation.Reciters.all.filter { !it.own }) {
            rule.runOnUiThread { app.recitation.play(1, 1, r) }
            try {
                rule.waitUntil(40000) { app.recitation.now.value?.let { it.playing && !it.loading && (it.ayah >= 2 || !it.reciter.follows) } == true }
                Thread.sleep(1500)
                if (app.recitation.now.value?.error != null) failed += r.id
            } catch (e: androidx.compose.ui.test.ComposeTimeoutException) { failed += "${r.id}: ${app.recitation.now.value}" }
            println("RECITER ${r.id}: ${app.recitation.now.value}")
        }
        shot("15-mini-player")
        rule.runOnUiThread { app.recitation.pause() }
        rule.waitUntil(5000) { app.recitation.now.value?.playing == false }
        rule.runOnUiThread { app.recitation.stop() }
        assertTrue(failed.toString(), failed.isEmpty())
    }

    /** Recordings of whole surahs: the mushaf follows, an ayah can be the start, and it can be repeated. */
    @Test fun m_mushafFollowsWholeSurahReciters() {
        for (id in listOf("dukhain", "yamani", "lahoni")) {
            val r = org.alwird.daily.recitation.Reciters.of(id)
            val t = runBlocking { app.timings.load(r, 3) }!!
            for (s in app.content.surahs) assertEquals("$id ${s.number}", s.ayahs, app.timings.peek(r, s.number)!!.ayahs)
            rule.runOnUiThread { rule.activity.startActivity(Intent(rule.activity, MainActivity::class.java).putExtra(MainActivity.OPEN, "surah/3/1").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
            rule.runOnUiThread { app.recitation.play(3, 20, r) }
            rule.waitUntil(60000) { app.recitation.now.value?.let { it.playing && !it.loading && it.ayah == 20 } == true }
            wait("٢٠"); shot("20-follow-$id")
            rule.runOnUiThread { app.recitation.step(1) }
            rule.waitUntil(20000) { app.recitation.now.value?.let { !it.loading && it.ayah == 21 } == true }
            println("FOLLOW $id ayah 20 at ${t.start(20)} ${app.recitation.now.value}")
        }
        runBlocking { app.store.update { it.copy(ayahRepeat = 2) } }
        rule.waitUntil(5000) { app.settings.value.ayahRepeat == 2 }
        try {
        rule.runOnUiThread { app.recitation.play(112, 1, org.alwird.daily.recitation.Reciters.of("lahoni")) }
        val started = System.currentTimeMillis()
        rule.waitUntil(60000) { app.recitation.now.value?.let { it.surah == 112 && it.ayah == 2 } == true }
        println("FOLLOW repeat reached ayah 2 after ${System.currentTimeMillis() - started} ms of ${app.timings.peek(org.alwird.daily.recitation.Reciters.of("lahoni"), 112)!!.start(2)}")
        assertTrue(System.currentTimeMillis() - started > app.timings.peek(org.alwird.daily.recitation.Reciters.of("lahoni"), 112)!!.start(2) + 1500)
        } finally {
            rule.runOnUiThread { app.recitation.stop() }
            runBlocking { app.store.update { it.copy(ayahRepeat = 1) } }
        }
    }

    @Test fun l_missingSurahIsExplainedAndOwnFilesPlay() {
        val suhaim = org.alwird.daily.recitation.Reciters.of("suhaim")
        assertEquals(18, app.downloads.neighbour(suhaim, 1, 1))
        rule.runOnUiThread { app.recitation.play(2, 1, suhaim) }
        wait("هذه السورة غير متوفرة لهذا القارئ"); shot("17-missing")
        rule.runOnUiThread { app.recitation.stop() }
        val own = org.alwird.daily.recitation.Reciters.of("abbad_sanaani")
        app.downloads.delete(own, 36); rule.waitUntil(5000) { !app.downloads.available(own, 36) }
        val source = android.net.Uri.parse("android.resource://${app.packageName}/raw/tone_chime")
        assertTrue(runBlocking { app.downloads.add(own, 36, source) })
        rule.runOnUiThread { app.recitation.play(36, 1, own) }
        rule.waitUntil(15000) { app.recitation.now.value?.let { it.playing && !it.loading && it.error == null } == true }
        rule.runOnUiThread { app.recitation.stop() }
        app.downloads.delete(own, 36)
        runBlocking { app.store.update { it.copy(reciter = "abbad_sanaani") } }
        rule.runOnUiThread { rule.activity.startActivity(Intent(rule.activity, MainActivity::class.java).putExtra(MainActivity.OPEN, "recitation/36").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        wait("إضافة ملف السورة من هاتفك"); shot("18-own-files")
        runBlocking { app.store.update { it.copy(reciter = "husary") } }
    }

    @Test fun k_downloadThenPlayFromTheFile() {
        val r = org.alwird.daily.recitation.Reciters.of("husary")
        app.downloads.start(r, 112)
        rule.waitUntil(60000) { app.downloads.has(r, 112) }
        assertTrue(app.downloads.bytes() > 20000)
        rule.runOnUiThread { rule.activity.startActivity(Intent(rule.activity, MainActivity::class.java).putExtra(MainActivity.OPEN, "recitation/112").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        wait("محفوظة، تعمل بلا إنترنت"); shot("16-recitation")
        rule.onNodeWithText("استماع").performClick()
        rule.waitUntil(30000) { app.recitation.now.value?.ayah == 2 }
        rule.runOnUiThread { app.recitation.stop() }
    }

    @Test fun i_everyScreenFitsLargeTextAndNight() {
        runBlocking { app.store.update { it.copy(fontScale = 1.5f, theme = ThemeMode.DARK) } }
        wait("الصلاة القادمة"); shot("12-home-large-night")
        for (r in listOf("group/morning", "stats", "voice", "alerts", "reminders", "prayer", "display", "cards", "sources", "wird/1", "dhikr/1", "surah/112/1", "recitation/2")) {
            rule.runOnUiThread { rule.activity.startActivity(Intent(rule.activity, MainActivity::class.java).putExtra(MainActivity.OPEN, r).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
            rule.waitForIdle(); Thread.sleep(700); shot("13-" + r.replace('/', '-'))
        }
        rule.runOnUiThread { app.session.open(3, 0) }
        rule.waitUntil(5000) { app.session.session.value != null }
        rule.runOnUiThread { rule.activity.startActivity(Intent(rule.activity, MainActivity::class.java).putExtra(MainActivity.OPEN, "counter").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        wait("بدء الاستماع"); rule.onNodeWithText("إنهاء").performScrollTo().assertIsDisplayed(); shot("14-counter-large-night")
        rule.runOnUiThread { app.session.close() }
        runBlocking { app.store.update { it.copy(fontScale = 1f, theme = ThemeMode.LIGHT) } }
    }
}
