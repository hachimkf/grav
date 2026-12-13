package com.grav.app.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
        val dinners = asset("daily/dinners.json").readText()
        val images = Regex("\"file\": ?\"(daily/dinner/[^\"]+)\"").findAll(dinners).map { it.groupValues[1] }.toList()
        assertTrue(images.isNotEmpty())
        images.forEach { assertTrue("missing $it", asset(it).exists()) }
        // Only CC-BY-4.0 images are bundled.
        assertFalse(dinners.contains("Wikimedia"))
    }

    // ---------- Dinner ----------

    private fun r(id: String, kcal: Int?, minutes: Int = 30, diet: Set<String> = emptySet(), cuisine: String = "A", ingredients: List<String> = listOf("1 cup rice")) =
        Recipe(id, id, "https://example.test/$id", "", cuisine, 10, minutes - 10, minutes, 4, diet, ingredients, kcal, 20.0, 30.0, 10.0, "Recipe by Test", null, null, null)

    @Test fun calorieBoundariesAreExplicit() {
        assertTrue(CalorieBand.Under400.matches(399)); assertFalse(CalorieBand.Under400.matches(400))
        assertTrue(CalorieBand.From400To600.matches(400)); assertTrue(CalorieBand.From400To600.matches(600)); assertFalse(CalorieBand.From400To600.matches(601))
        assertFalse(CalorieBand.From600To800.matches(600)); assertTrue(CalorieBand.From600To800.matches(601)); assertTrue(CalorieBand.From600To800.matches(800))
        assertFalse(CalorieBand.From600To800.matches(801))
        // Missing calories are never 0: only "Any" shows them.
        listOf(CalorieBand.Under400, CalorieBand.From400To600, CalorieBand.From600To800).forEach { assertFalse(it.matches(null)) }
        assertTrue(CalorieBand.Any.matches(null))
        // Every value belongs to exactly one band.
        (0..800).forEach { k -> assertEquals(1, CalorieBand.entries.filter { it != CalorieBand.Any && it.matches(k) }.size) }
    }

    private val pool = (1..40).map { i ->
        r("r$i", 300 + i * 10, minutes = 15 + i, diet = if (i % 4 == 0) setOf("vegan", "dairy-free") else if (i % 2 == 0) setOf("vegetarian") else emptySet(),
            cuisine = "C${i % 5}", ingredients = if (i % 3 == 0) listOf("200 g shrimp", "1 cup rice") else listOf("1 cup rice"))
    }

    @Test fun picksAreStableForTheDayAndDistinct() {
        val a = DinnerPicker.picks(pool, CalorieBand.Any, TimeLimit.Any, DinnerPrefs(), monday)
        val b = DinnerPicker.picks(pool, CalorieBand.Any, TimeLimit.Any, DinnerPrefs(), monday)
        assertEquals(a, b)
        assertEquals(3, a.size)
        assertEquals(3, a.values.map { it.id }.toSet().size)
        val quickest = a[Slot.Quickest]!!
        assertTrue(pool.filter { it != a[Slot.Tonight] }.all { it.totalMinutes >= quickest.totalMinutes })
        val days = (0L..6L).map { DinnerPicker.picks(pool, CalorieBand.Any, TimeLimit.Any, DinnerPrefs(), monday.plusDays(it))[Slot.Tonight]!!.id }
        assertTrue(days.toSet().size > 1)
    }

    @Test fun recentRepeatsAvoidedWhenEnoughRecipes() {
        val first = DinnerPicker.picks(pool, CalorieBand.Any, TimeLimit.Any, DinnerPrefs(), monday)
        val next = DinnerPicker.picks(pool, CalorieBand.Any, TimeLimit.Any, DinnerPrefs(), monday.plusDays(1), recent = first.values.map { it.id }.toSet())
        assertTrue(next.values.none { it in first.values })
        // Too few fresh recipes: repeats are allowed rather than showing nothing.
        val small = pool.take(3)
        val again = DinnerPicker.picks(small, CalorieBand.Any, TimeLimit.Any, DinnerPrefs(), monday, recent = small.map { it.id }.toSet())
        assertEquals(3, again.size)
    }

    @Test fun dietaryExclusionsAreNeverRelaxed() {
        val vegan = DinnerPrefs(diets = setOf(Diet.Vegan))
        val picks = DinnerPicker.picks(pool, CalorieBand.Any, TimeLimit.Any, vegan, monday)
        assertTrue(picks.values.all { "vegan" in it.diet })
        val veg = DinnerPicker.eligible(pool, CalorieBand.Any, TimeLimit.Any, DinnerPrefs(diets = setOf(Diet.Vegetarian)))
        assertTrue(veg.all { "vegetarian" in it.diet || "vegan" in it.diet } && veg.any { "vegan" in it.diet })
        val noShrimp = DinnerPicker.eligible(pool, CalorieBand.Any, TimeLimit.Any, DinnerPrefs(avoid = setOf("shrimp")))
        assertTrue(noShrimp.none { it.ingredients.any { l -> "shrimp" in l } })
        // Empty result stays empty: nothing vegan under 400 kcal and 20 minutes.
        val empty = DinnerPicker.picks(pool, CalorieBand.Under400, TimeLimit.Max30, DinnerPrefs(diets = setOf(Diet.Vegan, Diet.GlutenFree)), monday)
        assertTrue(empty.isEmpty())
        assertNull(DinnerPicker.swap(pool, Slot.Tonight, CalorieBand.Any, TimeLimit.Any, DinnerPrefs(diets = setOf(Diet.GlutenFree)), monday, emptySet(), emptySet()))
    }

    @Test fun swapReplacesWithAnEligibleUnseenRecipe() {
        val picks = DinnerPicker.picks(pool, CalorieBand.From400To600, TimeLimit.Any, DinnerPrefs(), monday)
        val shown = picks.values.map { it.id }.toSet()
        val next = DinnerPicker.swap(pool, Slot.Different, CalorieBand.From400To600, TimeLimit.Any, DinnerPrefs(), monday, shown, setOf(picks[Slot.Different]!!.id))!!
        assertFalse(next.id in shown)
        assertTrue(CalorieBand.From400To600.matches(next.calories))
    }

    @Test fun ingredientScaling() {
        assertEquals("3 cups rice", IngredientScaler.scale("1½ cups rice", 2.0))
        assertEquals("¾ tsp salt", IngredientScaler.scale("¼ tsp salt", 3.0))
        assertEquals("1½ cups milk", IngredientScaler.scale("3 cups milk", 0.5))
        assertEquals("5 cups stock", IngredientScaler.scale("2 1/2 cups stock", 2.0))
        assertEquals("300 g chicken", IngredientScaler.scale("200 g chicken", 1.5))
        assertEquals("salt, to taste", IngredientScaler.scale("salt, to taste", 2.0))
        assertEquals("2 onions", IngredientScaler.scale("2 onions", 1.0))
        assertEquals("⅛ tsp chili", IngredientScaler.scale("⅛ tsp chili", 0.25)) // never rounds to nothing
        assertEquals("1 cup oats", IngredientScaler.scale("1/2 cup oats", 2.0))
        assertEquals("1⅓ cups flour", IngredientScaler.scale("2 cups flour", 2.0 / 3))
    }

    @Test fun nutritionScalesConsistently() {
        val recipe = r("n", 450)
        assertEquals(450, NutritionView.of(recipe, 2).perServing)
        assertEquals(900, NutritionView.of(recipe, 2).total)
        assertEquals(2700, NutritionView.of(recipe, 6).total)
        val missing = r("m", null)
        assertNull(NutritionView.of(missing, 4).perServing)
        assertNull(NutritionView.of(missing, 4).total)
    }
}
