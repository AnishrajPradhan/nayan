package com.example.memory

import com.example.data.SavedItemEntity
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Pure-Kotlin utilities for computing offline memory item reminder schedules,
 * formatting accessible times/durations, and matching saved items from camera OCR labels.
 */
object ReminderScheduleCalculator {

    private val shortDayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    /**
     * Converts [Calendar.DAY_OF_WEEK] (Sun=1, Mon=2 .. Sat=7) into Nayan's 0..6 index
     * where 0 = Monday .. 6 = Sunday.
     */
    fun calendarDayToNayanIndex(calendarDayOfWeek: Int): Int = when (calendarDayOfWeek) {
        Calendar.MONDAY -> 0
        Calendar.TUESDAY -> 1
        Calendar.WEDNESDAY -> 2
        Calendar.THURSDAY -> 3
        Calendar.FRIDAY -> 4
        Calendar.SATURDAY -> 5
        else -> 6 // Sunday
    }

    fun currentDayOfWeekIndex(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        return calendarDayToNayanIndex(cal.get(Calendar.DAY_OF_WEEK))
    }

    /**
     * Computes the next epoch timestamp strictly after [nowMillis] matching [hour]:[minute]
     * on any enabled day bit in [reminderDaysMask] (bit 0 = Mon .. bit 6 = Sun).
     * Returns null if no days are enabled.
     */
    fun computeNextTriggerAtMillis(
        hour: Int,
        minute: Int,
        reminderDaysMask: Int,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val effectiveMask = reminderDaysMask and 0b1111111
        if (effectiveMask == 0) return null

        val clampedHour = hour.coerceIn(0, 23)
        val clampedMinute = minute.coerceIn(0, 59)

        val candidate = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, clampedHour)
            set(Calendar.MINUTE, clampedMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        for (dayOffset in 0..7) {
            val testCal = (candidate.clone() as Calendar).apply {
                if (dayOffset > 0) {
                    add(Calendar.DAY_OF_YEAR, dayOffset)
                }
            }
            val nayanDayIndex = calendarDayToNayanIndex(testCal.get(Calendar.DAY_OF_WEEK))
            val isDayEnabled = (effectiveMask and (1 shl nayanDayIndex)) != 0
            if (isDayEnabled && testCal.timeInMillis > nowMillis) {
                return testCal.timeInMillis
            }
        }
        return null
    }

    fun formatReminderTime(hour: Int, minute: Int): String {
        val h24 = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val isPm = h24 >= 12
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        val period = if (isPm) "PM" else "AM"
        return String.format(Locale.US, "%d:%02d %s", h12, m, period)
    }

    fun formatReminderDaysSummary(reminderDaysMask: Int): String {
        val mask = reminderDaysMask and 0b1111111
        return when (mask) {
            0 -> "No days"
            0b1111111 -> "Daily"
            0b0011111 -> "Weekdays"
            0b1100000 -> "Weekends"
            else -> shortDayNames.filterIndexed { idx, _ -> (mask and (1 shl idx)) != 0 }.joinToString(", ")
        }
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L).toInt()
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }

    fun isReminderPendingToday(
        item: SavedItemEntity,
        todayIndex: Int = currentDayOfWeekIndex()
    ): Boolean {
        if (!item.reminderEnabled) return false
        val bit = 1 shl todayIndex
        val scheduledToday = (item.reminderDaysMask and bit) != 0
        val takenToday = (item.takenDaysMask and bit) != 0
        return scheduledToday && !takenToday
    }

    /**
     * Checks if live OCR text from the rear camera contains identifying keywords
     * matching one of the saved memory items (e.g. "pill", "paracetamol", "tea", "keys").
     */
    fun matchSavedItemFromOcrText(
        rawOcrText: String,
        items: List<SavedItemEntity>
    ): SavedItemEntity? {
        if (rawOcrText.isBlank() || items.isEmpty()) return null
        val normalizedOcr = rawOcrText.lowercase(Locale.US)
        val stopWords = setOf(
            "the", "and", "for", "with", "after", "before", "from", "this", "that", "your", "dose", "take"
        )

        var bestItem: SavedItemEntity? = null
        var bestScore = 0

        for (item in items) {
            val nameTokens = item.name.lowercase(Locale.US)
                .split(Regex("[^a-z0-9]+"))
                .filter { it.length >= 3 && it !in stopWords }
            val noteTokens = item.note.lowercase(Locale.US)
                .split(Regex("[^a-z0-9]+"))
                .filter { it.length >= 4 && it !in stopWords }

            var score = 0
            for (token in nameTokens) {
                if (normalizedOcr.contains(token)) score += 3
            }
            for (token in noteTokens) {
                if (normalizedOcr.contains(token)) score += 1
            }

            if (score > bestScore && score >= 3) {
                bestScore = score
                bestItem = item
            }
        }
        return bestItem
    }
}
