package com.grav.app

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** All weights are kilograms. Optional [impedance] is raw 50 kHz BIA resistance in ohms from the Xiaomi Scale 2. */
data class Reading(
    val id: Long = 0,
    val timestamp: Long,
    val kg: Double,
    val source: String = "Manual",
    val impedance: Int? = null,
) {
    fun date(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
}

data class WeeklyProgress(val start: LocalDate, val average: Double?, val previousAverage: Double?, val count: Int) {
    val lostKg: Double? get() = if (average != null && previousAverage != null) previousAverage - average else null
}

fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun dailyAverages(readings: List<Reading>, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, Double> =
    readings.groupBy { it.date(zone) }.mapValues { (_, rows) -> rows.map { it.kg }.average() }

// Average daily means so repeated weigh-ins on one day don't dominate a weekly update.
fun weeklyProgress(readings: List<Reading>, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): WeeklyProgress {
    val start = weekStart(date)
    val daily = dailyAverages(readings, zone)
    fun average(from: LocalDate): Double? = daily.filterKeys { !it.isBefore(from) && it.isBefore(from.plusWeeks(1)) }
        .values.takeIf { it.isNotEmpty() }?.average()
    return WeeklyProgress(
        start,
        average(start),
        average(start.minusWeeks(1)),
        readings.count { val d = it.date(zone); !d.isBefore(start) && d.isBefore(start.plusWeeks(1)) }
    )
}

fun validWeight(value: Double): Boolean = value.isFinite() && value in 5.0..300.0
fun validImpedance(value: Int): Boolean = value in 100..1500
fun validHeightCm(value: Double): Boolean = value.isFinite() && value in 90.0..240.0
fun validBirthYear(year: Int, currentYear: Int = LocalDate.now().year): Boolean = year in 1920..(currentYear - 10)
