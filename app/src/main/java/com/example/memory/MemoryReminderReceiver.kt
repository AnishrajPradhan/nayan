package com.example.memory

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.NayanDatabase
import com.example.data.NayanPreferencesRepository
import com.example.data.NayanRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles scheduled offline memory item reminder alarms and the "Mark taken"
 * notification quick action using Room without needing any network connection.
 */
class MemoryReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val itemId = intent.getLongExtra(MemoryReminderScheduler.EXTRA_ITEM_ID, -1L)
        if (itemId <= 0L) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val database = NayanDatabase.getInstance(appContext)
                val repository = NayanRepository(database, NayanPreferencesRepository(appContext))
                val scheduler = MemoryReminderScheduler(appContext)
                val item = repository.getItemById(itemId) ?: return@launch

                when (action) {
                    MemoryReminderScheduler.ACTION_MEMORY_REMINDER_TRIGGER -> {
                        if (item.reminderEnabled) {
                            scheduler.postReminderNotification(item)
                            repository.logActivity(
                                title = "Reminder: ${item.name}",
                                subtitle = item.note,
                                category = "memory"
                            )
                            // Reschedule for the next enabled day
                            scheduler.scheduleReminder(item)
                        }
                    }

                    MemoryReminderScheduler.ACTION_MARK_TAKEN -> {
                        val todayIndex = ReminderScheduleCalculator.currentDayOfWeekIndex()
                        repository.markDayTaken(item, todayIndex)
                        scheduler.dismissNotification(itemId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
