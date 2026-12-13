package com.grav.app.daily

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/*
 * Dinner suggestions are pure Kotlin (unit-tested). Rules:
 * - Calorie bands have explicit, non-overlapping boundaries (see [CalorieBand]).
 * - A recipe with no calorie value is never treated as 0: it only appears under "Any".
 * - Dietary exclusions are never relaxed to fill results; the UI offers broader calorie/time filters instead.
 * - Picks are stable for a local calendar day (seeded by the date) and avoid recent repeats when possible.
 */

data class Recipe(
    val id: String,
    val name: String,
    val url: String,
    val description: String,
    val cuisine: String,
    val prepMinutes: Int?,
    val cookMinutes: Int?,
    val totalMinutes: Int,
    val servings: Int,
    val diet: Set<String>,
    val ingredients: List<String>,
    val calories: Int?,      // per serving, estimated; null = not listed
    val protein: Double?,
    val carbs: Double?,
    val fat: Double?,
    val attribution: String,
    val imageFile: String?,
    val imageCredit: String?,
    val imageCreditUrl: String?,
)

enum class CalorieBand(val label: String, val rule: String) {
    Under400("Under 400", "Less than 400 kcal per serving"),
    From400To600("400–600", "400 to 600 kcal, both included"),
    From600To800("600–800", "Over 600, up to and including 800 kcal"),
    Any("Any", "Any calories, including recipes without a listed value");

    fun matches(calories: Int?): Boolean = when (this) {
        Any -> true
        else -> calories != null && when (this) {
            Under400 -> calories < 400
            From400To600 -> calories in 400..600
            From600To800 -> calories in 601..800
            Any -> true
        }
    }
}

enum class TimeLimit(val label: String, val maxMinutes: Int?) {
    Any("Any time", null), Max45("≤ 45 min", 45), Max30("≤ 30 min", 30);
    fun matches(total: Int): Boolean = maxMinutes == null || total <= maxMinutes
}

/** Dietary needs. A recipe qualifies only if it carries one of the accepted tags (vegan implies vegetarian, …). */
enum class Diet(val label: String, val accepted: Set<String>) {
    Vegetarian("Vegetarian", setOf("vegetarian", "vegan")),
    Vegan("Vegan", setOf("vegan")),
    Pescatarian("Pescatarian", setOf("pescatarian", "vegetarian", "vegan")),
    GlutenFree("Gluten-free", setOf("gluten-free")),
    DairyFree("Dairy-free", setOf("dairy-free", "vegan")),
    NutFree("Nut-free", setOf("nut-free")),
    EggFree("Egg-free", setOf("egg-free", "vegan")),
}

data class DinnerPrefs(
    val diets: Set<Diet> = emptySet(),
    val avoid: Set<String> = emptySet(),     // ingredient words to exclude (strict)
    val like: Set<String> = emptySet(),      // ingredient words to prefer (ranking only)
    val favorites: Set<String> = emptySet(), // recipe ids (ranking only)
)

enum class Slot(val label: String) { Tonight("Tonight's pick"), Quickest("Quickest"), Different("Something different") }

object DinnerPicker {
    private fun words(r: Recipe) = r.ingredients.joinToString(" ").lowercase()

    /** Hard constraints only: diets and avoided ingredients. Never relaxed. */
    fun allowed(r: Recipe, prefs: DinnerPrefs): Boolean =
        prefs.diets.all { d -> r.diet.any { it in d.accepted } } &&
            prefs.avoid.none { a -> a.isNotBlank() && Regex("\\b${Regex.escape(a.trim().lowercase())}").containsMatchIn(words(r)) }

    fun eligible(all: List<Recipe>, band: CalorieBand, time: TimeLimit, prefs: DinnerPrefs): List<Recipe> =
        all.filter { allowed(it, prefs) && band.matches(it.calories) && time.matches(it.totalMinutes) }

    /** Deterministic per-day noise in [0,1) so the same day gives the same order. */
    private fun noise(id: String, seed: Long): Double {
        var h = seed xor id.hashCode().toLong() * 0x9E3779B97F4A7C15uL.toLong()
        h = (h xor (h ushr 33)) * -0xae502812aa7333L
        h = h xor (h ushr 33)
        return (h ushr 11).toDouble() / (1L shl 53).toDouble()
    }

    fun seed(date: LocalDate, band: CalorieBand, time: TimeLimit): Long =
        date.toEpochDay() * 31 + band.ordinal * 7 + time.ordinal

    private fun score(r: Recipe, prefs: DinnerPrefs, seed: Long): Double {
        val w = words(r)
        val likes = prefs.like.count { it.isNotBlank() && w.contains(it.lowercase()) }
        return likes * 2.0 + (if (r.id in prefs.favorites) 1.5 else 0.0) + noise(r.id, seed)
    }

    /**
     * Three distinct picks. [recent] ids (shown on previous days) are avoided when at least three other
     * matching recipes exist. [exclude] holds ids the user swapped away today.
     */
    fun picks(
        all: List<Recipe>,
        band: CalorieBand,
        time: TimeLimit,
        prefs: DinnerPrefs,
        date: LocalDate,
        recent: Set<String> = emptySet(),
        exclude: Set<String> = emptySet(),
    ): Map<Slot, Recipe> {
        val seed = seed(date, band, time)
        val base = eligible(all, band, time, prefs).filter { it.id !in exclude }
        val fresh = base.filter { it.id !in recent }
        val pool = if (fresh.size >= 3) fresh else base
        if (pool.isEmpty()) return emptyMap()
        val out = linkedMapOf<Slot, Recipe>()
        val tonight = pool.maxBy { score(it, prefs, seed) }
        out[Slot.Tonight] = tonight
        pool.filter { it != tonight }.minWithOrNull(compareBy<Recipe> { it.totalMinutes }.thenBy { noise(it.id, seed) })
            ?.let { out[Slot.Quickest] = it }
        val taken = out.values.toSet()
        val rest = pool.filter { it !in taken }
        (rest.filter { it.cuisine != tonight.cuisine }.ifEmpty { rest })
            .maxByOrNull { noise(it.id, seed + 1) }
            ?.let { out[Slot.Different] = it }
        return out
    }

    /** Replacement for one slot: same rules, skipping everything already shown or swapped away. */
    fun swap(
        all: List<Recipe>,
        slot: Slot,
        band: CalorieBand,
        time: TimeLimit,
        prefs: DinnerPrefs,
        date: LocalDate,
        shown: Set<String>,
        exclude: Set<String>,
    ): Recipe? {
        val seed = seed(date, band, time) + 17 + exclude.size
        val pool = eligible(all, band, time, prefs).filter { it.id !in shown && it.id !in exclude }
        return when (slot) {
            Slot.Quickest -> pool.minWithOrNull(compareBy<Recipe> { it.totalMinutes }.thenBy { noise(it.id, seed) })
            else -> pool.maxByOrNull { score(it, prefs, seed) }
        }
    }
}

/** Scales the leading quantity of an ingredient line ("1½ cups rice" × 2 → "3 cups rice"). */
object IngredientScaler {
    private val unicode = mapOf(
        '½' to 0.5, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3, '¼' to 0.25, '¾' to 0.75,
        '⅛' to 0.125, '⅜' to 0.375, '⅝' to 0.625, '⅞' to 0.875, '⅕' to 0.2, '⅙' to 1.0 / 6,
    )
    // "2 1/2", "1/2", "1½", "½", "1.5", "2" (each followed by a space or end).
    private val lead = Regex("^(?:(\\d+)\\s+(\\d+)/(\\d+)|(\\d+)/(\\d+)|(\\d+(?:\\.\\d+)?)?\\s?([½⅓⅔¼¾⅛⅜⅝⅞⅕⅙])?)(?=\\s|$)")

    /** Returns the parsed amount and the rest of the line, or null if the line has no leading number. */
    fun parse(line: String): Pair<Double, String>? {
        val m = lead.find(line) ?: return null
        if (m.value.isBlank()) return null
        val g = m.groupValues
        val amount = when {
            g[1].isNotEmpty() -> g[1].toDouble() + g[2].toDouble() / g[3].toDouble()
            g[4].isNotEmpty() -> g[4].toDouble() / g[5].toDouble()
            else -> (g[6].toDoubleOrNull() ?: 0.0) + (g[7].firstOrNull()?.let { unicode[it] } ?: 0.0)
        }
        if (amount <= 0.0 || amount.isInfinite() || amount.isNaN()) return null
        return amount to line.substring(m.value.length).trimStart()
    }

    fun format(amount: Double): String {
        if (amount >= 10) return amount.roundToInt().toString()
        val whole = floor(amount).toInt()
        val rest = amount - whole
        val fractions = listOf(0.0 to "", 0.125 to "⅛", 0.25 to "¼", 1.0 / 3 to "⅓", 0.375 to "⅜", 0.5 to "½",
            0.625 to "⅝", 2.0 / 3 to "⅔", 0.75 to "¾", 0.875 to "⅞", 1.0 to "")
        val (value, glyph) = fractions.minBy { abs(it.first - rest) }
        val w = whole + if (value == 1.0) 1 else 0
        return when {
            w == 0 && glyph.isEmpty() -> "⅛" // never round a real amount down to nothing
            w == 0 -> glyph
            else -> "$w$glyph"
        }
    }

    fun scale(line: String, factor: Double): String {
        if (factor == 1.0) return line
        val (amount, rest) = parse(line) ?: return line
        return "${format(amount * factor)} $rest"
    }
}

/** Per-serving values stay fixed; totals scale with servings. All values are estimates from the source. */
data class NutritionView(val perServing: Int?, val total: Int?, val protein: Double?, val carbs: Double?, val fat: Double?) {
    companion object {
        fun of(r: Recipe, servings: Int) = NutritionView(
            perServing = r.calories,
            total = r.calories?.let { it * servings },
            protein = r.protein, carbs = r.carbs, fat = r.fat,
        )
    }
}
