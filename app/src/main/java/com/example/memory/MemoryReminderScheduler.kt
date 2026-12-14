package com.example.memory

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.SavedItemEntity

/**
 * Schedules and posts offline on-device Memory Item Reminders using AlarmManager
 * (inexact setAndAllowWhileIdle for Play Policy compliance without SCHEDULE_EXACT_ALARM)
 * and Android Notification Channels.
 */
class MemoryReminderScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        ensureNotificationChannel()
    }

    fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = notificationManager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Memory Item Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Offline daily reminders for saved household items and medicines."
                    enableVibration(true)
                }
                notificationManager.createNotificationChannel(channel)
            }
        }
    }

    fun scheduleReminder(item: SavedItemEntity): Long? {
        if (!item.reminderEnabled || item.id <= 0L) {
            cancelReminder(item.id)
            return null
        }

        val triggerAtMillis = ReminderScheduleCalculator.computeNextTriggerAtMillis(
            hour = item.reminderHour,
            minute = item.reminderMinute,
            reminderDaysMask = item.reminderDaysMask
        ) ?: run {
            cancelReminder(item.id)
            return null
        }

        val pendingIntent = buildAlarmPendingIntent(item)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
        return triggerAtMillis
    }

    fun cancelReminder(itemId: Long) {
        if (itemId <= 0L) return
        val intent = Intent(appContext, MemoryReminderReceiver::class.java).apply {
            action = ACTION_MEMORY_REMINDER_TRIGGER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            alarmRequestCode(itemId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    fun syncAllReminders(items: List<SavedItemEntity>) {
        items.forEach { item ->
            if (item.reminderEnabled) {
                scheduleReminder(item)
            } else {
                cancelReminder(item.id)
            }
        }
    }

    fun postReminderNotification(item: SavedItemEntity): Boolean {
        ensureNotificationChannel()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_MEMORY_ITEM_ID, item.id)
            putExtra(EXTRA_AUTOPLAY_VOICE_NOTE, true)
        }
        val openPendingIntent = PendingIntent.getActivity(
            appContext,
            openRequestCode(item.id),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markTakenIntent = Intent(appContext, MemoryReminderReceiver::class.java).apply {
            action = ACTION_MARK_TAKEN
            putExtra(EXTRA_ITEM_ID, item.id)
        }
        val markTakenPendingIntent = PendingIntent.getBroadcast(
            appContext,
            markTakenRequestCode(item.id),
            markTakenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hasVoice = !item.voiceNotePath.isNullOrBlank()
        val bodyText = if (hasVoice) {
            "${item.note} Tap to play caregiver voice note."
        } else {
            item.note
        }

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Reminder: ${item.name}")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Mark taken", markTakenPendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(notificationId(item.id), notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun dismissNotification(itemId: Long) {
        NotificationManagerCompat.from(appContext).cancel(notificationId(itemId))
    }

    private fun buildAlarmPendingIntent(item: SavedItemEntity): PendingIntent {
        val intent = Intent(appContext, MemoryReminderReceiver::class.java).apply {
            action = ACTION_MEMORY_REMINDER_TRIGGER
            putExtra(EXTRA_ITEM_ID, item.id)
        }
        return PendingIntent.getBroadcast(
            appContext,
            alarmRequestCode(item.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun alarmRequestCode(itemId: Long): Int = (10_000 + (itemId % 10_000L)).toInt()
    private fun openRequestCode(itemId: Long): Int = (20_000 + (itemId % 10_000L)).toInt()
    private fun markTakenRequestCode(itemId: Long): Int = (30_000 + (itemId % 10_000L)).toInt()
    private fun notificationId(itemId: Long): Int = (40_000 + (itemId % 10_000L)).toInt()

    companion object {
        const val CHANNEL_ID = "nayan_memory_reminders"
        const val ACTION_MEMORY_REMINDER_TRIGGER = "com.example.action.MEMORY_REMINDER_TRIGGER"
        const val ACTION_MARK_TAKEN = "com.example.action.MEMORY_REMINDER_MARK_TAKEN"
        const val EXTRA_ITEM_ID = "extra_memory_item_id"
        const val EXTRA_OPEN_MEMORY_ITEM_ID = "extra_open_memory_item_id"
        const val EXTRA_AUTOPLAY_VOICE_NOTE = "extra_autoplay_voice_note"
    }
}
