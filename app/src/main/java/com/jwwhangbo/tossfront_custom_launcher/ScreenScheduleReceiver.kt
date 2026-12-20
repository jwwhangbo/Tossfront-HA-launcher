package com.jwwhangbo.tossfront_custom_launcher

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.edit
import com.jwwhangbo.tossfront_custom_launcher.ui.model.ScreenSchedule
import java.time.LocalTime
import java.time.ZonedDateTime

private const val ACTION_WAKE = "com.jwwhangbo.tossfront_custom_launcher.WAKE_SCREEN"

class ScreenScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduler = ScreenScheduler(context)
        val schedule = scheduler.read()
        scheduler.scheduleNext(schedule)
        if (intent.action == ACTION_WAKE && schedule.activeAt(LocalTime.now())) {
            wakeScreen(context)
        }
    }

    // A sleeping launcher cannot rely on an Activity being resumed to turn the display on.
    // Only bridge the wake-up. The visible launcher window owns the keep-awake interval.
    @Suppress("DEPRECATION")
    private fun wakeScreen(context: Context) {
        val power = context.getSystemService(PowerManager::class.java) ?: return
        if (!power.isInteractive) {
            power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "TossFront:ScheduledWake",
            ).acquire(5_000L)
        }
    }
}

class ScreenScheduler(private val context: Context) {
    private val prefs = context.getSharedPreferences("screen_schedule", Context.MODE_PRIVATE)
    private val alarms = checkNotNull(context.getSystemService(AlarmManager::class.java))

    fun read(): ScreenSchedule {
        val defaults = ScreenSchedule()
        fun time(key: String, fallback: LocalTime) =
            LocalTime.ofSecondOfDay(prefs.getLong(key, fallback.toSecondOfDay().toLong()))
        return ScreenSchedule(
            enabled = prefs.getBoolean("enabled", false),
            start = time("start", defaults.start),
            end = time("end", defaults.end),
        )
    }

    fun save(schedule: ScreenSchedule) {
        prefs.edit {
            putBoolean("enabled", schedule.enabled)
            putLong("start", schedule.start.toSecondOfDay().toLong())
            putLong("end", schedule.end.toSecondOfDay().toLong())
        }
        scheduleNext(schedule)
    }

    fun canWakeExactly() = alarms.canScheduleExactAlarms()

    fun scheduleNext(schedule: ScreenSchedule) {
        val operation = PendingIntent.getBroadcast(
            context, 0, Intent(context, ScreenScheduleReceiver::class.java).setAction(ACTION_WAKE),
            PendingIntent.FLAG_IMMUTABLE,
        )
        if (!schedule.enabled) {
            alarms.cancel(operation)
            return
        }
        val trigger = schedule.nextStart(ZonedDateTime.now()).toInstant().toEpochMilli()
        if (canWakeExactly()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, operation)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, operation)
        }
    }
}
