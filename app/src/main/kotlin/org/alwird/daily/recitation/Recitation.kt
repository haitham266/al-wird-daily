package org.alwird.daily.recitation

import android.content.ComponentName
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.alwird.daily.WirdApp
import org.alwird.daily.counter.Mic
import java.util.concurrent.ExecutionException

data class NowPlaying(val reciter: Reciter, val surah: Int, val ayah: Int, val playing: Boolean, val loading: Boolean, val error: String? = null)

/** What the screens use to control the recitation. Main thread only. */
class Recitation(private val app: WirdApp) {
    private val state = MutableStateFlow<NowPlaying?>(null)
    val now: StateFlow<NowPlaying?> = state
    private var controller: MediaController? = null
    private var error: String? = null
    /** The last request was for a surah this reciter does not have; the player still holds the one before it. */
    private var missing = false

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish()
        override fun onPlayerError(e: PlaybackException) {
            error = if (e.errorCode in 2000..2999) "تعذر تشغيل التلاوة. تأكد من اتصالك بالإنترنت ثم أعد المحاولة." else "تعذر تشغيل هذا المقطع. جرّب قارئاً آخر."
            publish()
        }
    }

    private fun publish() {
        val c = controller ?: return
        if (missing) return
        val t = c.currentMediaItem?.mediaId?.let(Track::parse)
        if (c.isPlaying) error = null
        state.value = t?.let { NowPlaying(it.reciter, it.surah, ayah(it, c), c.playWhenReady && error == null, c.playbackState == Player.STATE_BUFFERING && error == null, error) }
    }

    /** In a recording of a whole surah the place tells the ayah. */
    private fun ayah(t: Track, c: Player): Int = if (t.ayah > 0 || !t.reciter.timed) t.ayah else app.timings.peek(t.reciter, t.surah)?.at(c.currentPosition) ?: 0

    private var follower: Job? = null
    private fun follow() {
        if (follower?.isActive == true) return
        follower = app.scope.launch {
            while (controller != null) {
                val n = state.value
                if (n != null && n.reciter.timed && n.playing) { if (!app.timings.isLoaded(n.reciter)) app.timings.load(n.reciter, n.surah); publish() }
                delay(if (n != null && n.reciter.timed && n.playing && !app.timings.isLoaded(n.reciter)) 10_000 else 150)
            }
        }
    }

    private fun connected(use: (MediaController) -> Unit) {
        controller?.takeIf { it.isConnected }?.let { use(it); return }
        val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, RecitationService::class.java))).buildAsync()
        future.addListener({
            try {
                val c = future.get()
                controller = c; c.addListener(listener); follow(); use(c)
            } catch (e: ExecutionException) { state.value = null }
        }, ContextCompat.getMainExecutor(app))
    }

    fun play(surah: Int, from: Int = 1, reciter: Reciter = Reciters.of(app.settings.value.reciter)) {
        // The microphone would hear the reciter and count him.
        if (app.session.session.value?.mic == Mic.LISTENING) app.session.pause()
        app.speaker.pause()
        if (!app.downloads.available(reciter, surah)) {
            pause()
            error = if (reciter.own) "أضف ملف هذه السورة من هاتفك أولاً." else "هذه السورة غير متوفرة لهذا القارئ. اختر قارئاً آخر."
            missing = true
            state.value = NowPlaying(reciter, surah, 0, playing = false, loading = false, error = error)
            return
        }
        error = null; missing = false
        state.value = NowPlaying(reciter, surah, if (reciter.follows) from else 0, playing = true, loading = true)
        val list = queue(reciter, surah, app.content.surahs[surah - 1].ayahs, from, app.settings.value.ayahRepeat)
        val items = list.map { MediaItem.Builder().setMediaId(it.id).build() }
        starting?.cancel()
        starting = app.scope.launch {
            // Only a start in the middle has to wait for the timings; they may still be on their way from the internet.
            val at = if (reciter.timed && from > 1) withTimeoutOrNull(12_000) { app.timings.load(reciter, surah) }?.start(from)?.toLong() ?: 0L else 0L
            connected { c -> c.setMediaItems(items, 0, at); c.prepare(); c.play() }
        }
    }

    fun toggle() {
        val n = state.value ?: return
        val c = controller
        when {
            missing || c == null || !c.isConnected -> play(n.surah, n.ayah.coerceAtLeast(1), n.reciter)
            error != null -> { error = null; c.prepare(); c.play() }
            c.playWhenReady -> c.pause()
            else -> { if (app.session.session.value?.mic == Mic.LISTENING) app.session.pause(); app.speaker.pause(); c.play() }
        }
    }

    fun pause() { controller?.takeIf { it.isConnected }?.pause() }

    private var starting: Job? = null

    /** Moves by ayah, or by surah for a reciter with whole surahs only. */
    fun step(by: Int) {
        val n = state.value ?: return
        val ayahs = app.content.surahs[n.surah - 1].ayahs
        val next = n.ayah + by
        val timing = if (n.reciter.timed) app.timings.peek(n.reciter, n.surah) else null
        if (timing != null && next in 1..ayahs) { controller?.takeIf { it.isConnected && !missing }?.let { it.seekTo(timing.start(next).toLong()); return } }
        when {
            n.reciter.byAyah && next in 1..ayahs -> play(n.surah, next, n.reciter)
            by > 0 || !n.reciter.byAyah -> play(app.downloads.neighbour(n.reciter, n.surah, by) ?: n.surah, 1, n.reciter)
            else -> play(n.surah, 1, n.reciter)
        }
    }

    fun stop() {
        starting?.cancel()
        controller?.let { it.stop(); it.clearMediaItems(); it.removeListener(listener); it.release() }
        controller = null; error = null; state.value = null
    }

    companion object {
        /** Each ayah is queued [repeat] times; the basmala only once. */
        fun queue(r: Reciter, surah: Int, ayahs: Int, from: Int, repeat: Int): List<Track> =
            Reciters.tracks(r, surah, ayahs, from).flatMap { t -> List(if (t.ayah > 0) repeat.coerceAtLeast(1) else 1) { t } }
    }
}
