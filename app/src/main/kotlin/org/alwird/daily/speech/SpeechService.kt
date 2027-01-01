package org.alwird.daily.speech

import android.app.PendingIntent
import android.content.Intent
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.alwird.daily.MainActivity
import org.alwird.daily.wird

/** Shows the speech as a media player, so the lock screen, the notification and headset buttons control it. */
@OptIn(UnstableApi::class)
private class SpeechPlayer(private val speaker: Speaker) : SimpleBasePlayer(Looper.getMainLooper()) {
    private val commands = Player.Commands.Builder().addAll(
        Player.COMMAND_PLAY_PAUSE, Player.COMMAND_STOP, Player.COMMAND_RELEASE, Player.COMMAND_PREPARE, Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_METADATA,
        Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
    ).build()

    fun changed() = invalidateState()

    override fun getState(): State {
        val n = speaker.now.value ?: return State.Builder().setAvailableCommands(commands).setPlaybackState(Player.STATE_IDLE).build()
        // The neighbours stand for the paragraphs before and after, so that "next" and "previous" are offered.
        fun item(at: Int) = MediaItemData.Builder("${n.key}#$at").setMediaItem(MediaItem.Builder().setMediaId("${n.key}#$at").build())
            .setMediaMetadata(MediaMetadata.Builder().setTitle(n.title).setArtist(n.subtitle).build()).setDurationUs(C.TIME_UNSET).build()
        return State.Builder().setAvailableCommands(commands)
            .setPlayWhenReady(n.playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(if (n.loading) Player.STATE_BUFFERING else Player.STATE_READY)
            .setPlaylist(listOf(item(n.para - 1), item(n.para), item(n.para + 1))).setCurrentMediaItemIndex(1).build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> { if (playWhenReady) speaker.resume() else speaker.pause(); return Futures.immediateVoidFuture() }
    override fun handlePrepare(): ListenableFuture<*> = Futures.immediateVoidFuture()
    override fun handleStop(): ListenableFuture<*> { speaker.pause(); return Futures.immediateVoidFuture() }
    override fun handleRelease(): ListenableFuture<*> = Futures.immediateVoidFuture()
    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> speaker.step(1)
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> speaker.step(-1)
        }
        return Futures.immediateVoidFuture()
    }
}

/** Keeps the reading alive with the screen off. */
class SpeechService : MediaSessionService() {
    private var session: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        // The recitation has a notification of its own.
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).setNotificationId(1002).build())
        val player = SpeechPlayer(wird.speaker)
        val open = PendingIntent.getActivity(this, 21, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, player).setId("speech").setSessionActivity(open).build()
        wird.speaker.onChange = { player.changed() }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session
    override fun onTaskRemoved(rootIntent: Intent?) { if (wird.speaker.now.value?.playing != true) stopSelf() }
    override fun onDestroy() { wird.speaker.onChange = {}; wird.speaker.pause(); session?.run { player.release(); release() }; session = null; super.onDestroy() }
}
