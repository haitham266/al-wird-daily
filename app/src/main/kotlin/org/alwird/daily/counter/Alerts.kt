package org.alwird.daily.counter

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import org.alwird.daily.R
import org.alwird.daily.data.AlertMode
import org.alwird.daily.data.Buzz
import org.alwird.daily.data.Settings
import org.alwird.daily.data.Tone

/** Plays the user's chosen sound and vibration. The tones are not speech, so the counter ignores them. */
class Alerts(private val context: Context) {
    private var player: MediaPlayer? = null

    private val vibrator: Vibrator by lazy {
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
    }

    fun notify(s: Settings) {
        if (s.alertMode == AlertMode.BOTH || s.alertMode == AlertMode.SOUND) play(s.tone)
        if (s.alertMode == AlertMode.BOTH || s.alertMode == AlertMode.VIBRATE) buzz(s.buzz)
    }

    fun play(tone: Tone) {
        val res = when (tone) {
            Tone.BELL -> R.raw.tone_bell
            Tone.CHIME -> R.raw.tone_chime
            Tone.DROP -> R.raw.tone_drop
            Tone.WOOD -> R.raw.tone_wood
        }
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        player?.release()
        player = MediaPlayer.create(context, res, attributes, 0)?.apply {
            setOnCompletionListener { it.release(); if (player === it) player = null }
            start()
        }
    }

    fun buzz(b: Buzz) = vibrator.vibrate(VibrationEffect.createWaveform(b.pattern, -1))

    fun tick() = vibrator.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))

    companion object {
        const val CHANNEL_SESSION = "session"
        const val CHANNEL_REMINDER = "reminder"

        fun createChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL_SESSION, "جلسة العدّ", NotificationManager.IMPORTANCE_LOW).apply {
                description = "يظهر طوال فترة استماع المسبحة الصوتية"
                setShowBadge(false)
            })
            nm.createNotificationChannel(NotificationChannel(CHANNEL_REMINDER, "التذكيرات اليومية", NotificationManager.IMPORTANCE_HIGH))
        }
    }
}
