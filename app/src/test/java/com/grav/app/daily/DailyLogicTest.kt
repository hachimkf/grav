package com.grav.app.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

class DailyLogicTest {
    // 2026-12-14 is a Monday.
    private val monday = LocalDate.of(2026, 12, 14)

    private fun ex(id: String, kind: String, pattern: String, level: Int = 1, low: Boolean = true, equip: String = "none", timed: Boolean = false, frames: Boolean = true) =
        Exercise(id, id, kind, pattern, low, equip, level, timed, if (timed) 30 else 10, listOf("Step"), emptyList(), "test",
            if (frames) listOf("daily/moves/${id}_0.webp") else emptyList(), listOf(0), 500, null)

    private val library = listOf(
        ex("march", "warmup", "cardio", timed = true, frames = false),
        ex("arms", "warmup", "mobility", timed = true),
        ex("reach", "warmup", "squat"),
        ex("wall_pushup", "main", "push", equip = "wall"),
        ex("knee_pushup", "main", "push", level = 2),
        ex("pushup", "main", "push", level = 3),
        ex("squat", "main", "squat", frames = false),
        ex("bridge", "main", "hinge"),
        ex("dead_bug", "main", "core", level = 2),
        ex("bird_dog", "main", "core", frames = false),
        ex("climber", "main", "cardio", level = 3, low = false, timed = true),
        ex("ham", "cooldown", "stretch", timed = true),
        ex("calf", "cooldown", "stretch", timed = true, equip = "wall"),
        ex("back", "cooldown", "stretch", timed = true, equip = "chair"),
    )

    // ---------- Move ----------

    @Test fun weekIsRepeatableAndHasRecoveryDays() {
        val prefs = MovePrefs(days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        val a = MovePlanner.week(prefs, monday)
        val b = MovePlanner.week(prefs, monday.plusDays(3))
        val next = MovePlanner.week(prefs, monday.plusWeeks(1))
        assertEquals(7, a.size)
        assertEquals(a, b) // any day in the same week gives the same plan
        assertEquals(a.map { it.mode to it.recovery }, next.map { it.mode to it.recovery }) // repeats weekly
        assertEquals(4, a.count { it.recovery })
        assertTrue(a.first { it.date == monday }.let { !it.recovery })
    }

    @Test fun dailyRolloverGivesThatDaysProposal() {
        val prefs = MovePrefs()
        assertEquals(monday, MovePlanner.proposal(prefs, monday).date)
        val tue = MovePlanner.proposal(prefs, monday.plusDays(1))
        assertEquals(monday.plusDays(1), tue.date)
        assertTrue(tue.recovery)
        // Same day, same inputs -> same session every launch.
        val day = MovePlanner.proposal(prefs, monday)
        assertEquals(MovePlanner.build(day, prefs, library), MovePlanner.build(day, prefs, library))
    }

    @Test fun homeSessionHasWarmupBlocksRestAndCooldown() {
        val prefs = MovePrefs(experience = Experience.Some, minutes = 20)
        val s = MovePlanner.build(DayPlan(monday, false, MoveMode.Home, 20, 0), prefs, library)
        val kinds = s.blocks.map { it.kind }
        assertEquals(BlockKind.Warmup, kinds.first())
        assertEquals(BlockKind.Cooldown, kinds.last())
        assertTrue(BlockKind.Exercise in kinds && BlockKind.Rest in kinds)
        assertTrue(s.estimateMinutes in 10..26)
    }

    @Test fun lowImpactAndEquipmentAreRespected() {
        val prefs = MovePrefs(experience = Experience.Regular, lowImpact = true, equipment = emptySet(), minutes = 30)
        val s = MovePlanner.build(DayPlan(monday, false, MoveMode.Home, 30, 0), prefs, library)
        val ids = s.blocks.mapNotNull { it.exerciseId }.toSet()
        assertFalse("climber" in ids)
        assertFalse("wall_pushup" in ids || "calf" in ids || "back" in ids)
        val high = MovePlanner.build(DayPlan(monday, false, MoveMode.Home, 30, 0), prefs.copy(lowImpact = false), library)
        assertTrue("climber" in high.blocks.mapNotNull { it.exerciseId })
    }

    @Test fun lighterIsShorterEasierAndNeverJog() {
        val jog = DayPlan(monday, false, MoveMode.Jog, 30, 1)
        val light = MovePlanner.lighter(jog)
        assertEquals(20, light.minutes)
        assertEquals(MoveMode.Walk, light.mode)
        assertTrue(light.lighter)
        assertEquals(10, MovePlanner.lighter(light.copy(minutes = 10)).minutes)
    }

    @Test fun swapChangesTheSession() {
        val prefs = MovePrefs(experience = Experience.Regular, minutes = 20)
        val day = DayPlan(monday, false, MoveMode.Home, 20, 0)
        assertNotEquals(MovePlanner.build(day, prefs, library), MovePlanner.build(MovePlanner.swap(day), prefs, library))
    }

    @Test fun walkJogIsTimedIntervalsFillingTheTime() {
        listOf(Experience.New, Experience.Some, Experience.Regular).forEach { e ->
            listOf(10, 20, 30).forEach { m ->
                listOf(MoveMode.Walk, MoveMode.Jog).forEach { mode ->
                    val s = MovePlanner.build(DayPlan(monday, false, mode, m, 0), MovePrefs(experience = e, lowImpact = false), library)
                    assertTrue(s.blocks.all { it.kind == BlockKind.Interval && it.seconds != null && it.pace != null })
                    assertEquals(m * 60, s.blocks.sumOf { it.seconds!! })
                }
            }
        }
        val beginner = MovePlanner.build(DayPlan(monday, false, MoveMode.Jog, 20, 0), MovePrefs(experience = Experience.New, lowImpact = false), library)
        assertTrue(beginner.blocks.filter { it.pace == Pace.Jog }.all { it.seconds!! <= 60 })
    }

    @Test fun skippedBlocksNeverCountAsCompleted() {
        val s = MovePlanner.build(DayPlan(monday, false, MoveMode.Home, 10, 0), MovePrefs(), library)
        val counted = s.blocks.indices.filter { s.blocks[it].counts }.toSet()
        assertEquals(SessionStatus.NotStarted, SessionProgress().status(s))
        assertEquals(SessionStatus.Completed, SessionProgress(done = counted).status(s))
        assertEquals(SessionStatus.Partial, SessionProgress(done = counted - counted.first()).status(s))
        // Every block "skipped" is not a completion, even if it went through done.
        assertEquals(SessionStatus.Partial, SessionProgress(done = counted, skipped = setOf(counted.last())).status(s))
        assertEquals(SessionStatus.NotStarted, SessionProgress(done = emptySet(), skipped = counted).status(s))
    }

    @Test fun missingMediaStillBuildsUsableSessions() {
        val noMedia = library.map { it.copy(frames = emptyList()) }
        val s = MovePlanner.build(DayPlan(monday, false, MoveMode.Home, 20, 0), MovePrefs(), noMedia)
        assertTrue(s.blocks.isNotEmpty())
        assertTrue(s.blocks.mapNotNull { id -> noMedia.firstOrNull { it.id == id.exerciseId } }.all { it.steps.isNotEmpty() })
    }

    // ---------- Bundled content ----------

    private fun asset(path: String) = File("src/main/assets/$path").takeIf { it.exists() } ?: File("app/src/main/assets/$path")

    @Test fun everyBundledFrameAndImageExists() {
        val moves = asset("daily/moves.json").readText()
        val frames = Regex("\"(daily/moves/[^\"]+\\.webp)\"").findAll(moves).map { it.groupValues[1] }.toList()
        assertTrue(frames.size >= 60)
        frames.forEach { assertTrue("missing $it", asset(it).exists()) }
    }
}
