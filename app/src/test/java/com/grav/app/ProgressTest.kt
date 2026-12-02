package com.grav.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ProgressTest {
    private val zone = ZoneId.of("UTC")
    private fun row(date: String, kg: Double) = Reading(timestamp = LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli(), kg = kg)
    @Test fun `week boundaries cross year correctly`() {
        assertEquals(LocalDate.parse("2025-12-29"), weekStart(LocalDate.parse("2026-01-04")))
    }
    @Test fun `weekly loss compares daily means and excludes next week`() {
        val data = listOf(row("2026-11-23", 80.0), row("2026-11-30", 78.0), row("2026-11-30", 80.0), row("2026-12-01", 77.0), row("2026-12-07", 60.0))
        val report = weeklyProgress(data, LocalDate.parse("2026-12-02"), zone)
        assertEquals(78.0, report.average!!, 0.001)
        assertEquals(2.0, report.lostKg!!, 0.001)
        assertEquals(3, report.count)
    }
    @Test fun `missing week is unknown not zero loss`() {
        val report = weeklyProgress(listOf(row("2026-12-01", 78.0)), LocalDate.parse("2026-12-02"), zone)
        assertNull(report.lostKg)
        assertNull(weeklyProgress(emptyList(), LocalDate.parse("2026-12-02"), zone).average)
    }
    @Test fun `gain is negative loss`() {
        val report = weeklyProgress(listOf(row("2026-11-23", 78.0), row("2026-11-30", 79.0)), LocalDate.parse("2026-12-02"), zone)
        assertEquals(-1.0, report.lostKg!!, 0.001)
    }
    @Test fun `weights reject non finite and out of range`() {
        assertFalse(validWeight(Double.NaN)); assertFalse(validWeight(Double.POSITIVE_INFINITY))
        assertFalse(validWeight(0.0)); assertFalse(validWeight(301.0)); assertTrue(validWeight(78.4))
    }
}
