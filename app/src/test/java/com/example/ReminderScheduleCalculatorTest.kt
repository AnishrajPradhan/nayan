package com.example

import com.example.data.SavedItemEntity
import com.example.memory.ReminderScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReminderScheduleCalculatorTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun computeNextTriggerSchedulesLaterTodayWhenTimeHasNotPassed() {
        // Monday 2026-12-14 at 10:00 UTC
        val now = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 14, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val next = ReminderScheduleCalculator.computeNextTriggerAtMillis(
            hour = 20,
            minute = 0,
            reminderDaysMask = 0b1111111, // Daily
            nowMillis = now,
            timeZone = utc
        )
        assertNotNull(next)

        val expected = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 14, 20, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expected, next)
    }

    @Test
    fun computeNextTriggerSkipsDisabledDaysAndAdvancesToNextMatchingWeekday() {
        // Monday 2026-12-14 at 21:00 UTC (after 20:00 reminder)
        val now = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 14, 21, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Enabled only on Wednesday (bit 2) and Friday (bit 4)
        val wedAndFriMask = (1 shl 2) or (1 shl 4)
        val next = ReminderScheduleCalculator.computeNextTriggerAtMillis(
            hour = 8,
            minute = 30,
            reminderDaysMask = wedAndFriMask,
            nowMillis = now,
            timeZone = utc
        )
        assertNotNull(next)

        val expectedWednesday = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 16, 8, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expectedWednesday, next)
    }

    @Test
    fun computeNextTriggerReturnsNullWhenNoDaysEnabled() {
        val next = ReminderScheduleCalculator.computeNextTriggerAtMillis(
            hour = 9,
            minute = 0,
            reminderDaysMask = 0,
            nowMillis = 1_700_000_000_000L,
            timeZone = utc
        )
        assertNull(next)
    }

    @Test
    fun formatsReminderTimesDaysAndVoiceDurationsClearly() {
        assertEquals("12:00 AM", ReminderScheduleCalculator.formatReminderTime(0, 0))
        assertEquals("8:05 AM", ReminderScheduleCalculator.formatReminderTime(8, 5))
        assertEquals("12:30 PM", ReminderScheduleCalculator.formatReminderTime(12, 30))
        assertEquals("8:00 PM", ReminderScheduleCalculator.formatReminderTime(20, 0))

        assertEquals("Daily", ReminderScheduleCalculator.formatReminderDaysSummary(0b1111111))
        assertEquals("Weekdays", ReminderScheduleCalculator.formatReminderDaysSummary(0b0011111))
        assertEquals("Weekends", ReminderScheduleCalculator.formatReminderDaysSummary(0b1100000))
        assertEquals("Mon, Wed, Fri", ReminderScheduleCalculator.formatReminderDaysSummary((1 shl 0) or (1 shl 2) or (1 shl 4)))

        assertEquals("0:00", ReminderScheduleCalculator.formatDurationMs(0L))
        assertEquals("0:08", ReminderScheduleCalculator.formatDurationMs(8_400L))
        assertEquals("1:05", ReminderScheduleCalculator.formatDurationMs(65_000L))
    }

    @Test
    fun detectsPendingTodayReminderAndMatchesOcrText() {
        val pillItem = SavedItemEntity(
            id = 1L,
            name = "Blue Pill Organizer",
            note = "Evening dose: 1 white tablet after dinner at 8:00 PM.",
            takenDaysMask = 0b0000011, // Mon, Tue taken
            reminderEnabled = true,
            reminderHour = 20,
            reminderMinute = 0,
            reminderDaysMask = 0b1111111
        )
        val keysItem = SavedItemEntity(
            id = 2L,
            name = "Front Door Keys",
            note = "Hang on the brass hook beside the mirror.",
            takenDaysMask = 0,
            reminderEnabled = false
        )

        // Monday (0) is taken -> not pending; Wednesday (2) is not taken -> pending
        assertFalse(ReminderScheduleCalculator.isReminderPendingToday(pillItem, todayIndex = 0))
        assertTrue(ReminderScheduleCalculator.isReminderPendingToday(pillItem, todayIndex = 2))
        assertFalse(ReminderScheduleCalculator.isReminderPendingToday(keysItem, todayIndex = 2))

        val matched = ReminderScheduleCalculator.matchSavedItemFromOcrText(
            rawOcrText = "BLUE PILL ORGANIZER EVENING TABLET",
            items = listOf(keysItem, pillItem)
        )
        assertEquals(pillItem.id, matched?.id)
    }
}
