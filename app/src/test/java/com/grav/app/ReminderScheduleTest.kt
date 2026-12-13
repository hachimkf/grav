package com.grav.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime

class ReminderScheduleTest {
    private val monday8 = ReminderSettings(enabled = true, day = DayOfWeek.MONDAY, hour = 8, minute = 0)

    @Test fun laterSameDayFiresToday() {
        // 2026-12-14 is a Monday.
        assertEquals(LocalDateTime.of(2026, 12, 14, 8, 0), WeighInReminder.nextTrigger(monday8, LocalDateTime.of(2026, 12, 14, 7, 59)))
    }

    @Test fun exactlyAtTimeMovesToNextWeek() {
        assertEquals(LocalDateTime.of(2026, 12, 21, 8, 0), WeighInReminder.nextTrigger(monday8, LocalDateTime.of(2026, 12, 14, 8, 0)))
    }

    @Test fun midWeekFindsNextMonday() {
        assertEquals(LocalDateTime.of(2026, 12, 14, 8, 0), WeighInReminder.nextTrigger(monday8, LocalDateTime.of(2026, 12, 10, 20, 0)))
    }

    @Test fun otherDayAndTime() {
        val sunday = ReminderSettings(enabled = true, day = DayOfWeek.SUNDAY, hour = 21, minute = 30)
        assertEquals(LocalDateTime.of(2026, 12, 13, 21, 30), WeighInReminder.nextTrigger(sunday, LocalDateTime.of(2026, 12, 13, 9, 0)))
    }
}
