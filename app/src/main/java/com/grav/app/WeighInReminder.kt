package com.grav.app

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** User's weekly weigh-in reminder. Off until the user turns it on in Settings. */
data class ReminderSettings(
    val enabled: Boolean = false,
    val day: DayOfWeek = DayOfWeek.MONDAY,
    val hour: Int = 8,
    val minute: Int = 0,
)

object WeighInReminder {
    private const val PREFS = "reminder"
    private const val CHANNEL = "weekly_weigh_in"
    private const val REQUEST = 7
    const val ACTION = "com.grav.app.WEIGH_IN_REMINDER"
    const val EXTRA_OPEN_SCALE = "open_scale"

    fun load(context: Context): ReminderSettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return ReminderSettings(
            enabled = p.getBoolean("enabled", false),
            day = DayOfWeek.of(p.getInt("day", DayOfWeek.MONDAY.value).coerceIn(1, 7)),
            hour = p.getInt("hour", 8).coerceIn(0, 23),
            minute = p.getInt("minute", 0).coerceIn(0, 59),
        )
    }

    fun save(context: Context, settings: ReminderSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean("enabled", settings.enabled)
            putInt("day", settings.day.value)
            putInt("hour", settings.hour)
            putInt("minute", settings.minute)
        }
        schedule(context)
    }

    /** Next moment the reminder fires, strictly after [now]. Pure, so it can be unit-tested. */
    fun nextTrigger(settings: ReminderSettings, now: LocalDateTime): LocalDateTime {
        val time = LocalTime.of(settings.hour, settings.minute)
        var candidate = now.toLocalDate().with(TemporalAdjusters.nextOrSame(settings.day)).atTime(time)
        if (!candidate.isAfter(now)) candidate = candidate.plusWeeks(1)
        return candidate
    }

    /** (Re)arms the alarm, or cancels it when the reminder is off. Safe to call any time. */
    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context)
        alarms.cancel(pending)
        val settings = load(context)
        if (!settings.enabled) return
        val zone = ZoneId.systemDefault()
        val at = nextTrigger(settings, LocalDateTime.now(zone)).atZone(zone).toInstant().toEpochMilli()
        // Inexact is fine for a weekly nudge and needs no exact-alarm permission.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, WeighInReminderReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    internal fun notify(context: Context) {
        if (!canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context,
            REQUEST,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_OPEN_SCALE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.grav_icon_mono)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(context.getString(R.string.reminder_body))
            .setColor(0xFFFF5A1F.toInt())
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(REQUEST, n)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post: nothing to show.
        }
    }
}

/** Fires the weekly notification (skipped if the user already weighed in today) and re-arms next week. */
class WeighInReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            WeighInReminder.ACTION -> {
                val pending = goAsync()
                Thread {
                    try {
                        val weighedToday = runCatching {
                            ReadingStore(context).use { store -> store.all().any { it.date() == LocalDate.now() } }
                        }.getOrDefault(false)
                        if (!weighedToday) WeighInReminder.notify(context)
                        WeighInReminder.schedule(context)
                    } finally {
                        pending.finish()
                    }
                }.start()
            }
            // Alarms are dropped on reboot, app update and clock/zone changes: re-arm.
            else -> WeighInReminder.schedule(context)
        }
    }
}
