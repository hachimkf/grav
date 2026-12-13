package com.grav.app.daily

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/*
 * Move planning is pure Kotlin (no Android) so it is unit-tested. Plans come from curated templates and the
 * user's stated preferences only. Weight and body-composition readings are never inputs: GRAV does not
 * infer exercise readiness from the scale. Missed days never change difficulty.
 */

data class Exercise(
    val id: String,
    val name: String,
    val kind: String,          // warmup | main | cooldown
    val pattern: String,       // push | squat | lunge | hinge | legs | core | cardio | mobility | stretch
    val lowImpact: Boolean,
    val equipment: String,     // none | chair | wall
    val level: Int,            // 1 easiest .. 3
    val timed: Boolean,        // true = seconds, false = reps
    val amount: Int,
    val steps: List<String>,
    val cues: List<String>,
    val textCredit: String,
    val frames: List<String>,  // asset paths; empty = instructions-only fallback
    val sequence: List<Int>,
    val frameMs: Int,
    val mediaCredit: String?,
)

enum class Experience(val level: Int, val label: String, val detail: String) {
    New(1, "New to exercise", "Gentle start, longer rests"),
    Some(2, "Some experience", "Active now and then"),
    Regular(3, "Train regularly", "Comfortable with harder moves"),
}

enum class MoveMode(val label: String) { Home("Home"), Walk("Walk"), Jog("Jog") }

data class MovePrefs(
    val experience: Experience = Experience.New,
    val equipment: Set<String> = emptySet(),          // "chair", "wall"; "none" is always available
    val days: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
    val lowImpact: Boolean = true,
    val minutes: Int = 20,
)

/** One day of the weekly plan. [recovery] days propose an optional gentle mobility session. */
data class DayPlan(
    val date: LocalDate,
    val recovery: Boolean,
    val mode: MoveMode,
    val minutes: Int,
    val variant: Int,
    val lighter: Boolean = false,
)

enum class BlockKind { Warmup, Exercise, Rest, Cooldown, Interval }
enum class Pace(val label: String) { Easy("Easy walk"), Brisk("Brisk walk"), Jog("Easy jog") }

data class Block(
    val kind: BlockKind,
    val label: String,
    val exerciseId: String? = null,
    val seconds: Int? = null,   // timed block
    val reps: Int? = null,      // rep block (user taps Done)
    val pace: Pace? = null,
) {
    /** Rough duration used for planning and partial-session minutes. Reps are counted at ~3 s each. */
    val estimateSeconds: Int get() = seconds ?: ((reps ?: 0) * 3 + 5)
    val counts: Boolean get() = kind != BlockKind.Rest
}

data class Session(val title: String, val mode: MoveMode, val recovery: Boolean, val blocks: List<Block>) {
    val estimateMinutes: Int get() = (blocks.sumOf { it.estimateSeconds } + 30) / 60
}

object MovePlanner {
    val minuteChoices = listOf(10, 20, 30)

    /** Mode rotation for training days, the same every week (repeatable schedule). */
    private fun rotation(prefs: MovePrefs): List<MoveMode> {
        val jogOrWalk = if (prefs.lowImpact) MoveMode.Walk else MoveMode.Jog
        return when (prefs.experience) {
            Experience.New -> listOf(MoveMode.Home, MoveMode.Walk, MoveMode.Home, jogOrWalk)
            Experience.Some -> listOf(MoveMode.Home, jogOrWalk, MoveMode.Home, MoveMode.Walk)
            Experience.Regular -> listOf(MoveMode.Home, jogOrWalk, MoveMode.Home, jogOrWalk)
        }
    }

    /** Monday-to-Sunday plan for the week containing [date]. Non-preferred days are recovery days. */
    fun week(prefs: MovePrefs, date: LocalDate): List<DayPlan> {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val modes = rotation(prefs)
        var n = 0
        return (0L..6L).map { i ->
            val d = monday.plusDays(i)
            if (d.dayOfWeek in prefs.days) {
                val mode = modes[n % modes.size]
                DayPlan(d, recovery = false, mode = mode, minutes = prefs.minutes, variant = n++)
            } else {
                DayPlan(d, recovery = true, mode = MoveMode.Home, minutes = 10, variant = 0)
            }
        }
    }

    fun proposal(prefs: MovePrefs, date: LocalDate): DayPlan = week(prefs, date).first { it.date == date }

    /** "Make today lighter": shorter, easier, and never a jog. */
    fun lighter(day: DayPlan): DayPlan = day.copy(
        minutes = minuteChoices.lastOrNull { it < day.minutes } ?: 10,
        mode = if (day.mode == MoveMode.Jog) MoveMode.Walk else day.mode,
        lighter = true,
    )

    /** "Swap session": next curated variant of the same kind of day. */
    fun swap(day: DayPlan): DayPlan = day.copy(variant = day.variant + 1)

    fun build(day: DayPlan, prefs: MovePrefs, library: List<Exercise>): Session {
        val level = if (day.lighter) 1 else prefs.experience.level
        return when {
            day.recovery -> recoverySession(day, library)
            day.mode == MoveMode.Home -> homeSession(day, prefs, level, library)
            else -> intervalSession(day, prefs, level)
        }
    }

    private fun usable(e: Exercise, prefs: MovePrefs, level: Int, lowImpact: Boolean) =
        e.level <= level && (e.equipment == "none" || e.equipment in prefs.equipment) && (!lowImpact || e.lowImpact)

    private fun <T> rotate(list: List<T>, by: Int): List<T> =
        if (list.isEmpty()) list else list.indices.map { list[(it + by).mod(list.size)] }

    private fun blockFor(e: Exercise, kind: BlockKind, scale: Double = 1.0): Block =
        if (e.timed) Block(kind, e.name, e.id, seconds = (e.amount * scale).toInt().coerceAtLeast(20))
        else Block(kind, e.name, e.id, reps = (e.amount * scale).toInt().coerceAtLeast(5))

    private fun homeSession(day: DayPlan, prefs: MovePrefs, level: Int, library: List<Exercise>): Session {
        val total = day.minutes * 60
        val warm = rotate(library.filter { it.kind == "warmup" && usable(it, prefs, level, true) }, day.variant)
        val cool = rotate(library.filter { it.kind == "cooldown" && usable(it, prefs, level, true) }, day.variant)
        val main = library.filter { it.kind == "main" && usable(it, prefs, level, prefs.lowImpact || day.lighter) }
        // Balanced circuit: one push, one lower body, one core (+ cardio when allowed), rotated by variant.
        val groups = listOf(
            main.filter { it.pattern == "push" },
            main.filter { it.pattern in setOf("squat", "lunge", "hinge", "legs") },
            main.filter { it.pattern == "core" },
            main.filter { it.pattern == "cardio" },
        ).filter { it.isNotEmpty() }
        val circuit = groups.map { g -> rotate(g.sortedByDescending { it.level }, day.variant).first() }
            .let { picked -> if (day.minutes >= 20) picked + groups.mapNotNull { g -> rotate(g, day.variant + 1).firstOrNull { it !in picked } } else picked }
            .distinct()
        val rest = when (level) { 1 -> 30; 2 -> 20; else -> 15 } + if (day.lighter) 10 else 0

        val blocks = mutableListOf<Block>()
        val warmCount = if (day.minutes <= 10) 2 else 3
        warm.take(warmCount).forEach { blocks += blockFor(it, BlockKind.Warmup) }
        val coolBlocks = cool.take(if (day.minutes <= 10) 2 else 3).map { blockFor(it, BlockKind.Cooldown) }
        val budget = total - blocks.sumOf { it.estimateSeconds } - coolBlocks.sumOf { it.estimateSeconds }
        var used = 0
        var round = 0
        val scale = if (day.lighter) 0.7 else 1.0
        while (circuit.isNotEmpty() && round < 5) {
            val roundBlocks = circuit.flatMap { e -> listOf(blockFor(e, BlockKind.Exercise, scale), Block(BlockKind.Rest, "Rest", seconds = rest)) }
            val cost = roundBlocks.sumOf { it.estimateSeconds }
            if (round > 0 && used + cost > budget) break
            blocks += roundBlocks.map { if (it.kind == BlockKind.Exercise) it.copy(label = "${it.label} · round ${round + 1}") else it }
            used += cost
            round++
        }
        if (blocks.lastOrNull()?.kind == BlockKind.Rest) blocks.removeAt(blocks.lastIndex)
        blocks += coolBlocks
        val title = if (day.lighter) "Lighter home session" else listOf("Home circuit A", "Home circuit B", "Home circuit C")[day.variant.mod(3)]
        return Session(title, MoveMode.Home, recovery = false, blocks = blocks)
    }

    private fun recoverySession(day: DayPlan, library: List<Exercise>): Session {
        val gentle = library.filter { (it.kind == "warmup" || it.kind == "cooldown") && it.lowImpact && it.level == 1 && it.equipment == "none" }
        val blocks = rotate(gentle, day.variant).take(5).map { blockFor(it, if (it.kind == "warmup") BlockKind.Warmup else BlockKind.Cooldown) }
        return Session("Recovery · gentle mobility", MoveMode.Home, recovery = true, blocks = blocks)
    }

    /** Walk and jog sessions as timed blocks. No GPS: pace is by feel. */
    private fun intervalSession(day: DayPlan, prefs: MovePrefs, level: Int): Session {
        val total = day.minutes
        val warm = if (total <= 10) 2 else 3
        val cool = if (total <= 10) 2 else 3
        val middle = (total - warm - cool).coerceAtLeast(2)
        val blocks = mutableListOf(Block(BlockKind.Interval, "Warm-up walk", seconds = warm * 60, pace = Pace.Easy))
        if (day.mode == MoveMode.Walk) {
            // Walk: alternate brisk stretches with easy ones; variant swaps the shape.
            val (brisk, easy) = if (day.variant % 2 == 0) 3 to 1 else 4 to 2
            var left = middle
            while (left > 0) {
                val b = minOf(brisk, left); blocks += Block(BlockKind.Interval, "Brisk walk", seconds = b * 60, pace = Pace.Brisk); left -= b
                if (left > 0) { val e = minOf(easy, left); blocks += Block(BlockKind.Interval, "Easy walk", seconds = e * 60, pace = Pace.Easy); left -= e }
            }
        } else {
            // Beginner-friendly walk/jog intervals by experience (seconds jog, seconds walk).
            val (jog, walk) = when (level) { 1 -> 60 to 120; 2 -> 120 to 60; else -> 240 to 60 }
                .let { (j, w) -> if (day.variant % 2 == 1) (j * 3 / 4) to w else j to w }
            var left = middle * 60
            while (left > 0) {
                val j = minOf(jog, left); blocks += Block(BlockKind.Interval, "Jog", seconds = j, pace = Pace.Jog); left -= j
                if (left > 0) { val w = minOf(walk, left); blocks += Block(BlockKind.Interval, "Walk", seconds = w, pace = Pace.Brisk); left -= w }
            }
        }
        blocks += Block(BlockKind.Interval, "Cool-down walk", seconds = cool * 60, pace = Pace.Easy)
        val title = when (day.mode) {
            MoveMode.Walk -> if (day.lighter) "Easy walk" else "Brisk walk intervals"
            else -> if (level == 1) "Beginner walk / jog" else "Walk / jog intervals"
        }
        return Session(title, day.mode, recovery = false, blocks = blocks)
    }
}

/** Progress through a session. A session counts as completed only when every counted block was finished. */
data class SessionProgress(val done: Set<Int> = emptySet(), val skipped: Set<Int> = emptySet()) {
    fun status(session: Session): SessionStatus {
        val counted = session.blocks.indices.filter { session.blocks[it].counts }
        val finished = counted.count { it in done && it !in skipped }
        return when {
            finished == 0 -> SessionStatus.NotStarted
            finished == counted.size -> SessionStatus.Completed
            else -> SessionStatus.Partial
        }
    }

    fun activeSeconds(session: Session): Int =
        done.filter { it !in skipped }.sumOf { session.blocks.getOrNull(it)?.estimateSeconds ?: 0 }
}

enum class SessionStatus { NotStarted, Partial, Completed }
