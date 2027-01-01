package org.alwird.daily.recitation

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.alwird.daily.MainActivity
import org.alwird.daily.wird

/** Plays the Quran with the screen off, with the system's own media notification and headset buttons. */
class RecitationService : MediaSessionService() {
    private var session: MediaSession? = null
    private var repeater: Job? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK).build()
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                val last = player.currentMediaItem?.mediaId?.let(Track::parse) ?: return
                if (state != Player.STATE_ENDED || !wird.settings.value.nextSurah) return
                val next = wird.downloads.neighbour(last.reciter, last.surah, 1) ?: return
                player.setMediaItems(queue(last.reciter, next, 1).map(::resolve))
                player.prepare(); player.play()
            }
        })
        // Repeats an ayah inside the recording of a whole surah by going back to its start.
        repeater = wird.scope.launch {
            var track = ""; var ayah = 0; var done = 0
            while (true) {
                delay(50)
                if (!player.isPlaying) continue
                val t = player.currentMediaItem?.mediaId?.let(Track::parse) ?: continue
                val times = wird.settings.value.ayahRepeat
                if (!t.reciter.timed || t.ayah > 0 || times <= 1) { ayah = 0; continue }
                val timing = wird.timings.load(t.reciter, t.surah) ?: run { delay(5000); null } ?: continue
                val at = player.currentPosition; val now = timing.at(at)
                // Turning back a moment early keeps the next ayah from being heard or lit.
                val ended = ayah > 0 && t.id == track && ((now == ayah && at >= timing.end(ayah) - 130) || (now == ayah + 1 && at - timing.start(now) < 1000))
                if (ended && done < times - 1) { done++; player.seekTo(timing.start(ayah).toLong()) }
                else if (now != ayah || t.id != track) { ayah = now; done = 0; track = t.id }
            }
        }
        val open = PendingIntent.getActivity(this, 20, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, player).setSessionActivity(open).setCallback(object : MediaSession.Callback {
            override fun onAddMediaItems(s: MediaSession, c: MediaSession.ControllerInfo, items: List<MediaItem>): ListenableFuture<List<MediaItem>> =
                Futures.immediateFuture(items.mapNotNull { Track.parse(it.mediaId) }.map(::resolve))
        }).build()
    }

    private fun queue(r: Reciter, surah: Int, from: Int) = Recitation.queue(r, surah, wird.content.surahs[surah - 1].ayahs, from, wird.settings.value.ayahRepeat)

    /** Uses the downloaded file when there is one. */
    private fun resolve(t: Track): MediaItem {
        val file = wird.downloads.file(t)
        val surah = wird.content.surahs[t.surah - 1]
        return MediaItem.Builder().setMediaId(t.id).setUri(if (file.exists()) Uri.fromFile(file) else Uri.parse(t.url))
            .setMediaMetadata(MediaMetadata.Builder().setTitle(if (t.ayah > 0) "سورة ${surah.name}، الآية ${t.ayah}" else "سورة ${surah.name}").setArtist(t.reciter.name).build()).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) { if (session?.player?.playWhenReady != true) stopSelf() }

    override fun onDestroy() { repeater?.cancel(); session?.run { player.release(); release() }; session = null; super.onDestroy() }
}
