package com.muttaqien.glossaquran

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

internal const val DEFAULT_REMINDER_MINUTE = 5 * 60
internal const val OPEN_DAILY = "com.muttaqien.glossaquran.OPEN_DAILY"
private const val DELIVER = "com.muttaqien.glossaquran.DAILY_REMINDER"
private const val CHANNEL = "daily_ayah"
private const val ID = 501

internal enum class DailyAlert(val notificationId: Int) {
    Scheduled(ID), Test(502);

    fun canPost(enabled: Boolean, allowed: Boolean, due: Boolean): Boolean =
        enabled && allowed && (this == Test || due)
}

// Schedule one wall-clock occurrence at a time. A local day need not be 24 hours.
internal fun nextReminder(now: ZonedDateTime, minute: Int, lastDay: Long): ZonedDateTime {
    val time = LocalTime.of(minute / 60, minute % 60)
    val today = now.toLocalDate()
    val candidate = today.atTime(time).atZone(now.zone)
    return if (today.toEpochDay() != lastDay && candidate.isAfter(now)) candidate
        else today.plusDays(1).atTime(time).atZone(now.zone)
}

internal fun reminderDue(now: ZonedDateTime, scheduled: Long, minute: Int, lastDay: Long): Boolean {
    val day = now.toLocalDate().toEpochDay()
    val today = now.toLocalDate().atTime(minute / 60, minute % 60).atZone(now.zone)
    return day != lastDay && scheduled == today.toInstant().toEpochMilli() && !today.isAfter(now)
}

internal class DailyReminder(private val context: Context) {
    private val prefs = context.getSharedPreferences("reader", Context.MODE_PRIVATE)
    private val notifications = context.getSystemService(NotificationManager::class.java)!!
    private val alarms = context.getSystemService(AlarmManager::class.java)!!
    private val lastDay get() = prefs.getLong("daily_last_sent", Long.MIN_VALUE)
    val enabled get() = prefs.getBoolean("daily_reminder", false)
    val minute get() = prefs.getInt("daily_minute", DEFAULT_REMINDER_MINUTE).coerceIn(0, 1439)

    fun allowed() = notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    // Keep the channel ID stable. Android retains any settings on existing channels.
    fun prepareChannel(label: String) {
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, label, NotificationManager.IMPORTANCE_HIGH)
        )
    }

    fun notificationSettings(): Intent {
        val showChannel = notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(CHANNEL) != null
        return Intent(if (showChannel) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
            else Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            if (showChannel) putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL)
        }
    }

    fun configure(enable: Boolean, at: Int) {
        require(at in 0..1439)
        prefs.edit {
            putBoolean("daily_reminder", enable)
            putInt("daily_minute", at)
        }
        schedule()
    }

    fun dismiss() {
        DailyAlert.entries.forEach { notifications.cancel(it.notificationId) }
    }

    fun schedule(restoreOnly: Boolean = false) {
        val intent = Intent(context, DailyReminderReceiver::class.java).setAction(DELIVER)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
        if (!enabled || restoreOnly) {
            val existing = PendingIntent.getBroadcast(context, ID, intent, flags or PendingIntent.FLAG_NO_CREATE)
            if (!enabled) {
                existing?.let {
                    alarms.cancel(it)
                    it.cancel()
                }
                dismiss()
                return
            }
            // Opening the app must not postpone a pending, slightly delayed alarm until tomorrow.
            if (existing != null) return
        }
        val at = nextReminder(ZonedDateTime.now(), minute, lastDay).toInstant().toEpochMilli()
        val alarm = PendingIntent.getBroadcast(context, ID, intent.putExtra("at", at),
            flags or PendingIntent.FLAG_UPDATE_CURRENT)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
    }

    suspend fun deliver(at: Long) = post(DailyAlert.Scheduled, at)

    suspend fun sendTest() = post(DailyAlert.Test, null)

    private suspend fun post(alert: DailyAlert, at: Long?): Boolean {
        fun canPost(now: ZonedDateTime) = alert.canPost(enabled, allowed(),
            at != null && reminderDue(now, at, minute, lastDay))
        if (!canPost(ZonedDateTime.now())) return false
        val settings = AppPreferences(context)
        val topic = settings.dailyTopic
        val day = ZonedDateTime.now().toLocalDate().toEpochDay()
        val repository = QuranRepository(context)
        val pick = repository.dailyPick(topic, settings.dailySeed, day)
        val surah = repository.surahs()[pick.ref.surah - 1]
        val now = ZonedDateTime.now()
        if (!canPost(now) || day != now.toLocalDate().toEpochDay()) return false
        val latest = AppPreferences(context)
        if (latest.dailyTopic != topic) return false
        val ui = localizedUi(context, latest.language)
        val label = ui(R.string.daily_ayah)
        prepareChannel(label)
        val open = Intent(context, MainActivity::class.java).setAction(OPEN_DAILY)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(context, ID, open, PendingIntent.FLAG_IMMUTABLE)
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_daily_notification)
            .setColor(0xFFE84D4D.toInt())
            .setContentTitle("$label (${ui(pick.topic.label)})")
            .setContentText(ui.verseLabel(surah, pick.ref.ayah))
            .setContentIntent(tap)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setTimeoutAfter(Duration.between(now, midnight).toMillis().coerceAtLeast(1))
            .setAutoCancel(true)
            .build()
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        if (!allowed()) return false
        notifications.notify(alert.notificationId, notification)
        if (alert == DailyAlert.Scheduled) prefs.edit { putLong("daily_last_sent", day) }
        return true
    }
}

class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminder = DailyReminder(context.applicationContext)
        if (!reminder.enabled) return
        // Re-arm even when notification permission has been revoked or local data is unavailable.
        reminder.schedule()
        if (intent.action != DELIVER) {
            // The previous notification may now refer to another local date.
            if (intent.action == Intent.ACTION_TIMEZONE_CHANGED || intent.action == Intent.ACTION_TIME_CHANGED) {
                reminder.dismiss()
            }
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                reminder.deliver(intent.getLongExtra("at", -1L))
            } catch (e: Exception) {
                Log.w("DailyReminder", "Could not post the daily ayah", e)
            } finally {
                pending.finish()
            }
        }
    }
}
