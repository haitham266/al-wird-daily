package org.alwird.daily.counter

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import org.alwird.daily.MainActivity
import org.alwird.daily.R
import org.alwird.daily.data.Reminder
import org.alwird.daily.wird
import java.time.LocalTime
import java.time.ZonedDateTime

/** Daily reminders at times the user picks. */
object Reminders {
    private fun intent(context: Context, r: Reminder) = PendingIntent.getBroadcast(
        context, r.id.toInt(),
        Intent(context, ReminderReceiver::class.java).putExtra("id", r.id).putExtra("label", r.label),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun next(now: ZonedDateTime, hour: Int, minute: Int): ZonedDateTime {
        val today = now.with(LocalTime.of(hour, minute))
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    fun schedule(context: Context, r: Reminder) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        if (r.enabled) alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next(ZonedDateTime.now(), r.hour, r.minute).toInstant().toEpochMilli(), intent(context, r))
        else alarms.cancel(intent(context, r))
    }

    fun cancel(context: Context, r: Reminder) = context.getSystemService(AlarmManager::class.java).cancel(intent(context, r))

    suspend fun scheduleAll(context: Context) = context.wird.dao.remindersNow().forEach { schedule(context, it) }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("id", 0)
        val allowed = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (allowed) {
            val open = PendingIntent.getActivity(context, 100 + id.toInt(), Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            context.getSystemService(NotificationManager::class.java).notify(
                1000 + id.toInt(),
                NotificationCompat.Builder(context, Alerts.CHANNEL_REMINDER)
                    .setSmallIcon(R.drawable.ic_stat).setColor(context.getColor(R.color.emerald))
                    .setContentTitle(intent.getStringExtra("label")).setContentText("حان وقت وِردك")
                    .setContentIntent(open).setAutoCancel(true).build(),
            )
        }
        val pending = goAsync()
        context.wird.scope.launch { try { Reminders.scheduleAll(context) } finally { pending.finish() } }
    }
}

/** Alarms are cleared by a restart and drift when the clock changes, so they are set again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        context.wird.scope.launch { try { Reminders.scheduleAll(context) } finally { pending.finish() } }
    }
}
