package org.alwird.daily.speech

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.alwird.daily.WirdApp
import org.alwird.daily.counter.Mic
import java.util.Locale
import java.util.concurrent.ExecutionException

data class Speaking(val key: String, val title: String, val subtitle: String, val route: String, val para: Int, val size: Int, val from: Int, val to: Int, val playing: Boolean, val loading: Boolean, val error: String? = null, val fix: Boolean = false)

data class ArabicVoice(val name: String, val title: String, val online: Boolean)
data class SpeechEngine(val name: String, val title: String)

/**
 * Reads books and tafsir aloud with the phone's own speech engine: free, and without any account.
 * It is never used for the Quran itself, which is heard only from reciters. Main thread only.
 */
class Speaker(private val app: WirdApp) {
    private val state = MutableStateFlow<Speaking?>(null)
    val now: StateFlow<Speaking?> = state
    /** Arabic voices of the engine in use; null until it has answered. */
    val voices = MutableStateFlow<List<ArabicVoice>?>(null)
    val engines = MutableStateFlow<List<SpeechEngine>>(emptyList())
    /** When the reading will stop by itself; 0 = never, -1 = at the end of the chapter. */
    val sleepAt = MutableStateFlow(0L)

    private var tts: TextToSpeech? = null
    private var ready = false
    private var engine = ""
    private var script: Script? = null
    private var para = 0
    /** The letter to go on from after a pause. */
    private var offset = 0
    private var queue: List<Segment> = emptyList()
    private var playing = false
    private var error: String? = null
    private var fix = false
    /** Callbacks of an utterance that was cut off carry an older number and are ignored. */
    private var turn = 0
    private var heardFrom = 0L
    private var controller: MediaController? = null
    private var sleeper: Job? = null
    private var starter: Job? = null
    var onChange: () -> Unit = {}

    private val audio = app.getSystemService(AudioManager::class.java)
    private val lock = app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "alwird:speech").apply { setReferenceCounted(false) }
    private var resumeAfter = false
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> if (resumeAfter) { resumeAfter = false; resume() }
                AudioManager.AUDIOFOCUS_LOSS -> { resumeAfter = false; pause() }
                else -> if (playing) { halt(); resumeAfter = true }
            }
        }.build()
    private val unplugged = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { pause() } }
    private var registered = false

    private fun publish() {
        val s = script
        val seg = queue.firstOrNull()
        state.value = s?.let { Speaking(it.key, it.title, it.subtitle, it.route, para, it.size, seg?.from ?: offset, seg?.to ?: offset, playing, playing && !ready, error, fix) }
        onChange()
    }

    // The engine

    private fun start(then: () -> Unit) {
        val wanted = app.settings.value.speechEngine
        if (tts != null && ready && wanted == engine) return then()
        tts?.shutdown(); ready = false; engine = wanted; voices.value = null
        var made: TextToSpeech? = null
        val done = TextToSpeech.OnInitListener { status ->
            // With no engine at all the answer comes before the constructor returns, so it is handled a moment later.
            app.scope.launch(Dispatchers.Main) {
                if (made !== tts || made == null) return@launch
                val t = made!!
                engines.value = t.engines.map { SpeechEngine(it.name, it.label) }
                if (status != TextToSpeech.SUCCESS) { fail("لا يوجد محرك نطق يعمل في هذا الهاتف. ثبّت محرك نطق يدعم العربية من إعدادات الهاتف.", true); voices.value = emptyList(); return@launch }
                t.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                t.setOnUtteranceProgressListener(listener)
                voices.value = list(t)
                ready = true; then()
            }
        }
        made = if (wanted.isEmpty()) TextToSpeech(app, done) else TextToSpeech(app, done, wanted)
        tts = made
    }

    private fun arabic(t: TextToSpeech): List<Voice> = (try { t.voices } catch (e: RuntimeException) { null /* some engines crash here */ }).orEmpty()
        .filter { v -> v.locale.language in setOf("ar", "ara") && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty() }
        .sortedWith(compareBy({ it.isNetworkConnectionRequired }, { -it.quality }, { it.name }))

    private fun list(t: TextToSpeech): List<ArabicVoice> = arabic(t).mapIndexed { i, v ->
        val hint = (v.name + " " + v.features.orEmpty().joinToString(" ")).lowercase()
        // Only what the engine itself says: most do not tell whether a voice is a man's or a woman's.
        val who = if ("female" in hint) "امرأة" else if (Regex("""\bmale\b|#male""").containsMatchIn(hint)) "رجل" else ""
        ArabicVoice(v.name, "الصوت ${i + 1}" + if (who.isEmpty()) "" else "، $who", v.isNetworkConnectionRequired)
    }

    /** Loads the voices for the settings page. */
    fun prepare() { if (voices.value == null || app.settings.value.speechEngine != engine) { if (playing) halt(); start { } } }

    private fun apply(t: TextToSpeech): Boolean {
        val set = app.settings.value
        val list = arabic(t)
        val voice = list.firstOrNull { it.name == set.speechVoice } ?: list.firstOrNull()
        val ok = if (voice != null) t.setVoice(voice) == TextToSpeech.SUCCESS else t.setLanguage(Locale.forLanguageTag("ar")) >= TextToSpeech.LANG_AVAILABLE
        t.setSpeechRate(set.speechRate); t.setPitch(set.speechPitch)
        return ok
    }

    private val listener = object : UtteranceProgressListener() {
        private fun on(id: String?, use: () -> Unit) { app.scope.launch { if (id?.substringBefore(':')?.toIntOrNull() == turn) use() } }
        override fun onStart(id: String?) {}
        override fun onRangeStart(id: String?, start: Int, end: Int, frame: Int) = on(id) { queue.firstOrNull()?.let { if (id == "$turn:${it.para}:${it.from}") offset = it.at(start) } }
        override fun onDone(id: String?) = on(id) { advance() }
        @Deprecated("old engines") override fun onError(id: String?) = on(id) { broken(0) }
        override fun onError(id: String?, code: Int) = on(id) { broken(code) }
    }

    private fun broken(code: Int) = fail(
        if (code == TextToSpeech.ERROR_NETWORK || code == TextToSpeech.ERROR_NETWORK_TIMEOUT) "هذا الصوت يحتاج إلى الإنترنت. اتصل بالإنترنت أو اختر صوتاً يعمل بدونه."
        else "تعذر نطق هذا المقطع. جرّب صوتاً آخر من إعدادات القراءة الصوتية.", false)

    private fun fail(text: String, canFix: Boolean) { halt(); error = text; fix = canFix; release(); publish() }

    // Reading

    fun play(s: Script, at: Int = 0, from: Int = 0) {
        // The microphone would hear the reader, and two voices must never overlap.
        if (app.session.session.value?.mic == Mic.LISTENING) app.session.pause()
        app.recitation.pause()
        starter?.cancel()
        if (script !== s) { account(); script?.close(); script = s }
        para = at.coerceIn(0, (s.size - 1).coerceAtLeast(0)); offset = from
        resume()
    }

    fun toggle() = if (playing) pause() else resume()

    fun resume() {
        val s = script ?: return
        if (app.session.session.value?.mic == Mic.LISTENING) app.session.pause()
        app.recitation.pause()
        error = null; fix = false; queue = emptyList(); turn++; playing = true; resumeAfter = false
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { playing = false; error = "الصوت مشغول الآن بمكالمة أو تطبيق آخر."; publish(); return }
        if (!registered) { ContextCompat.registerReceiver(app, unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED); registered = true }
        lock.acquire(LOCK)
        heardFrom = SystemClock.elapsedRealtime()
        publish(); connect()
        start {
            if (script !== s || !playing) return@start
            val t = tts ?: return@start
            t.stop(); turn++
            if (!apply(t)) fail("لا يوجد صوت عربي في محرك النطق. نزّل بيانات اللغة العربية من إعدادات الهاتف ثم أعد المحاولة.", true)
            else { queue = Segments.of(para, s.text(para).orEmpty(), offset); say() }
        }
    }

    /** Speaks the first segment of the queue, moving over paragraphs with nothing to say. */
    private fun say() {
        val s = script ?: return; val t = tts ?: return
        while (queue.isEmpty()) {
            if (para + 1 >= s.size) return finished()
            val next = para + 1
            if (sleepAt.value == -1L && s.chapter(para, 1) == next) { sleepAt.value = 0; para = next; offset = 0; pause(); return }
            para = next; offset = 0
            queue = Segments.of(para, s.text(para).orEmpty())
            account()
        }
        val seg = queue.first()
        offset = seg.from
        lock.acquire(LOCK)
        publish()
        if (t.speak(seg.spoken, TextToSpeech.QUEUE_ADD, Bundle.EMPTY, "$turn:${seg.para}:${seg.from}") != TextToSpeech.SUCCESS) { ready = false; fail("توقف محرك النطق. اضغط تشغيل مرة أخرى.", false) }
    }

    private fun advance() { if (!playing) return; queue = queue.drop(1); say() }

    /** A book ends here; a tafsir goes on to the ayahs that follow. */
    private fun finished() {
        val s = script ?: return
        account()
        starter = app.scope.launch {
            val next = if (sleepAt.value == -1L) null else s.neighbour(1)
            if (script !== s) return@launch
            if (next != null && playing) play(next) else { halt(); para = 0; offset = 0; sleepAt.value = 0; release(); publish() }
        }
    }

    /** Stops the voice and keeps the place. */
    private fun halt() {
        if (!playing) return
        account()
        playing = false; turn++; queue = emptyList(); tts?.stop()
        if (lock.isHeld) lock.release()
        publish()
    }

    private fun release() { audio.abandonAudioFocusRequest(focus); if (registered) { app.unregisterReceiver(unplugged); registered = false } }

    fun pause() { resumeAfter = false; halt(); release() }

    /** Saves the place and the time heard since the last save. */
    private fun account() {
        val s = script ?: return
        val t = SystemClock.elapsedRealtime()
        val seconds = if (playing && heardFrom > 0) ((t - heardFrom) / 1000).toInt() else 0
        heardFrom = t; val at = para
        app.scope.launch { s.moved(at, seconds) }
    }

    fun step(by: Int) {
        val s = script ?: return
        val target = para + by
        // A short piece of tafsir has few paragraphs, so its edges lead to the neighbouring ayahs.
        if (target !in 0 until s.size) return chapter(by)
        move(target)
    }

    fun chapter(by: Int) {
        val s = script ?: return
        val at = s.chapter(para, by)
        if (at != null) return move(at)
        starter?.cancel()
        starter = app.scope.launch { s.neighbour(by)?.let { if (script === s) play(it) } ?: if (by < 0) move(0) else Unit }
    }

    private fun move(to: Int) { val was = playing; account(); para = to; offset = 0; queue = emptyList(); if (was) resume() else { error = null; publish() } }

    /** Voice, speed and pitch are heard at once. */
    fun refresh() { if (playing) resume() }

    fun sleep(minutes: Int) {
        sleeper?.cancel()
        sleepAt.value = when { minutes < 0 -> -1; minutes == 0 -> 0; else -> System.currentTimeMillis() + minutes * 60_000L }
        if (minutes > 0) sleeper = app.scope.launch { delay(minutes * 60_000L); sleepAt.value = 0; pause() }
    }

    fun stop() {
        account(); pause(); sleep(0); starter?.cancel()
        script?.close(); script = null; error = null; para = 0; offset = 0
        publish()
        controller?.release(); controller = null
    }

    /** Binding the service lets it show the system's media notification and go on with the screen off. */
    private fun connect() {
        if (controller?.isConnected == true) return
        val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, SpeechService::class.java))).buildAsync()
        future.addListener({ try { controller = future.get() } catch (e: ExecutionException) { /* read on without the notification */ } }, ContextCompat.getMainExecutor(app))
    }

    private companion object { const val LOCK = 5 * 60_000L }
}
