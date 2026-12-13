package com.grav.app.daily

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate

/** Bundled, offline content (assets/daily). Loaded once per process. */
object DailyContent {
    @Volatile private var moves: List<Exercise>? = null
    @Volatile private var dinners: List<Recipe>? = null

    private fun JSONArray.strings() = (0 until length()).map { getString(it) }
    private fun JSONObject.intOrNull(k: String) = if (isNull(k) || !has(k)) null else getInt(k)
    private fun JSONObject.doubleOrNull(k: String) = if (isNull(k) || !has(k)) null else getDouble(k)
    private fun JSONObject.strOrNull(k: String) = if (isNull(k) || !has(k)) null else getString(k)

    fun moves(context: Context): List<Exercise> = moves ?: run {
        val root = JSONObject(context.assets.open("daily/moves.json").bufferedReader().readText())
        val arr = root.getJSONArray("exercises")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Exercise(
                id = o.getString("id"), name = o.getString("name"), kind = o.getString("kind"),
                pattern = o.getString("pattern"), lowImpact = o.getBoolean("lowImpact"),
                equipment = o.getString("equipment"), level = o.getInt("level"),
                timed = o.getString("mode") == "time", amount = o.getInt("amount"),
                steps = o.getJSONArray("steps").strings(), cues = o.getJSONArray("cues").strings(),
                textCredit = o.getString("textCredit"), frames = o.getJSONArray("frames").strings(),
                sequence = o.getJSONArray("sequence").let { s -> (0 until s.length()).map { s.getInt(it) } },
                frameMs = o.getInt("frameMs"), mediaCredit = o.strOrNull("mediaCredit"),
            )
        }.also { moves = it }
    }

    fun dinners(context: Context): List<Recipe> = dinners ?: run {
        val root = JSONObject(context.assets.open("daily/dinners.json").bufferedReader().readText())
        val arr = root.getJSONArray("recipes")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val img = if (o.isNull("image")) null else o.getJSONObject("image")
            Recipe(
                id = o.getString("id"), name = o.getString("name"), url = o.getString("url"),
                description = o.optString("description"), cuisine = o.optString("cuisine"),
                prepMinutes = o.intOrNull("prep"), cookMinutes = o.intOrNull("cook"),
                totalMinutes = o.getInt("total"), servings = o.getInt("servings"),
                diet = o.getJSONArray("diet").strings().toSet(), ingredients = o.getJSONArray("ingredients").strings(),
                calories = o.intOrNull("calories"), protein = o.doubleOrNull("protein"),
                carbs = o.doubleOrNull("carbs"), fat = o.doubleOrNull("fat"),
                attribution = o.getString("attribution"),
                imageFile = img?.getString("file"), imageCredit = img?.strOrNull("credit"), imageCreditUrl = img?.strOrNull("creditUrl"),
            )
        }.also { dinners = it }
    }
}

/** Local log of finished sessions. Separate database so the weigh-in store stays untouched. */
class MoveLog(context: Context) : SQLiteOpenHelper(context, "daily.db", null, 1) {
    data class Entry(val date: LocalDate, val title: String, val mode: String, val seconds: Int, val completed: Boolean, val endedAt: Long)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE sessions (id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, title TEXT NOT NULL, " +
                "mode TEXT NOT NULL, seconds INTEGER NOT NULL, status TEXT NOT NULL CHECK(status IN ('completed','partial')), " +
                "blocks_done INTEGER NOT NULL, blocks_total INTEGER NOT NULL, ended_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX sessions_date ON sessions(date)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun add(date: LocalDate, session: Session, progress: SessionProgress) {
        val status = progress.status(session)
        if (status == SessionStatus.NotStarted) return // nothing done: nothing to save
        writableDatabase.insertOrThrow("sessions", null, ContentValues().apply {
            put("date", date.toString())
            put("title", session.title)
            put("mode", session.mode.name)
            put("seconds", progress.activeSeconds(session))
            put("status", if (status == SessionStatus.Completed) "completed" else "partial")
            put("blocks_done", progress.done.count { it !in progress.skipped && session.blocks.getOrNull(it)?.counts == true })
            put("blocks_total", session.blocks.count { it.counts })
            put("ended_at", System.currentTimeMillis())
        })
    }

    fun since(from: LocalDate): List<Entry> = readableDatabase.rawQuery(
        "SELECT date,title,mode,seconds,status,ended_at FROM sessions WHERE date >= ? ORDER BY ended_at DESC",
        arrayOf(from.toString()),
    ).use { c ->
        buildList {
            while (c.moveToNext()) add(Entry(LocalDate.parse(c.getString(0)), c.getString(1), c.getString(2), c.getInt(3), c.getString(4) == "completed", c.getLong(5)))
        }
    }
}

/** Preferences, today's stable plan / picks, and the in-progress player state (SharedPreferences). */
class DailyPrefs(context: Context) {
    private val p = context.getSharedPreferences("daily", Context.MODE_PRIVATE)

    var window: Int
        get() = p.getInt("window", 0)
        set(v) = p.edit { putInt("window", v) }

    // ---- Move ----
    val hasMovePrefs: Boolean get() = p.contains("move_experience")

    fun movePrefs(): MovePrefs = MovePrefs(
        experience = Experience.entries.getOrElse(p.getInt("move_experience", 0)) { Experience.New },
        equipment = p.getStringSet("move_equipment", emptySet())!!.toSet(),
        days = p.getStringSet("move_days", null)?.mapNotNull { runCatching { DayOfWeek.valueOf(it) }.getOrNull() }?.toSet()
            ?: MovePrefs().days,
        lowImpact = p.getBoolean("move_low_impact", true),
        minutes = p.getInt("move_minutes", 20),
    )

    /** Saving preferences is an explicit change: today's stored plan is regenerated from them. */
    fun saveMovePrefs(prefs: MovePrefs) = p.edit {
        putInt("move_experience", prefs.experience.ordinal)
        putStringSet("move_equipment", prefs.equipment)
        putStringSet("move_days", prefs.days.map { it.name }.toSet())
        putBoolean("move_low_impact", prefs.lowImpact)
        putInt("move_minutes", prefs.minutes)
        remove("move_today")
    }

    /** Today's plan: created once per local date, then stable until the user swaps or edits it. */
    fun today(date: LocalDate, prefs: MovePrefs): DayPlan {
        val stored = p.getString("move_today", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (stored != null && stored.optString("date") == date.toString()) {
            return DayPlan(
                date = date,
                recovery = stored.getBoolean("recovery"),
                mode = MoveMode.valueOf(stored.getString("mode")),
                minutes = stored.getInt("minutes"),
                variant = stored.getInt("variant"),
                lighter = stored.optBoolean("lighter"),
            )
        }
        return MovePlanner.proposal(prefs, date).also { saveToday(it) }
    }

    fun saveToday(day: DayPlan) = p.edit {
        putString("move_today", JSONObject().apply {
            put("date", day.date.toString()); put("recovery", day.recovery); put("mode", day.mode.name)
            put("minutes", day.minutes); put("variant", day.variant); put("lighter", day.lighter)
        }.toString())
    }

    /** Player position for resuming: which plan, which block, seconds left, done/skipped blocks. */
    data class Resume(val date: LocalDate, val block: Int, val secondsLeft: Int?, val progress: SessionProgress)

    fun resume(date: LocalDate): Resume? = p.getString("move_resume", null)?.let { s ->
        runCatching {
            val o = JSONObject(s)
            if (o.getString("date") != date.toString()) return@runCatching null
            fun set(k: String) = o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() }
            Resume(date, o.getInt("block"), if (o.isNull("left")) null else o.getInt("left"), SessionProgress(set("done"), set("skipped")))
        }.getOrNull()
    }

    fun saveResume(r: Resume?) = p.edit {
        if (r == null) remove("move_resume")
        else putString("move_resume", JSONObject().apply {
            put("date", r.date.toString()); put("block", r.block); put("left", r.secondsLeft ?: JSONObject.NULL)
            put("done", JSONArray(r.progress.done.toList())); put("skipped", JSONArray(r.progress.skipped.toList()))
        }.toString())
    }

    // ---- Dinner ----
    fun dinnerPrefs(): DinnerPrefs = DinnerPrefs(
        diets = p.getStringSet("dinner_diets", emptySet())!!.mapNotNull { runCatching { Diet.valueOf(it) }.getOrNull() }.toSet(),
        avoid = p.getStringSet("dinner_avoid", emptySet())!!.toSet(),
        like = p.getStringSet("dinner_like", emptySet())!!.toSet(),
        favorites = p.getStringSet("dinner_favorites", emptySet())!!.toSet(),
    )

    fun saveDinnerPrefs(d: DinnerPrefs) = p.edit {
        putStringSet("dinner_diets", d.diets.map { it.name }.toSet())
        putStringSet("dinner_avoid", d.avoid)
        putStringSet("dinner_like", d.like)
        putStringSet("dinner_favorites", d.favorites)
    }

    var calorieBand: CalorieBand
        get() = CalorieBand.entries.getOrElse(p.getInt("dinner_band", CalorieBand.Any.ordinal)) { CalorieBand.Any }
        set(v) = p.edit { putInt("dinner_band", v.ordinal) }

    var timeLimit: TimeLimit
        get() = TimeLimit.entries.getOrElse(p.getInt("dinner_time", 0)) { TimeLimit.Any }
        set(v) = p.edit { putInt("dinner_time", v.ordinal) }

    /** Today's picks for one filter/prefs combination, stored so they stay stable all day. */
    data class DayPicks(val ids: Map<Slot, String>, val excluded: Set<String>)

    private fun picksKey(date: LocalDate, band: CalorieBand, time: TimeLimit, prefs: DinnerPrefs) =
        "$date|${band.name}|${time.name}|${prefs.diets.map { it.name }.sorted()}|${prefs.avoid.sorted()}|${prefs.like.sorted()}"

    fun dayPicks(date: LocalDate, band: CalorieBand, time: TimeLimit, prefs: DinnerPrefs): DayPicks? {
        val o = p.getString("dinner_day", null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
        val entry = o.optJSONObject(picksKey(date, band, time, prefs)) ?: return null
        val ids = Slot.entries.mapNotNull { s -> entry.optString(s.name).takeIf { it.isNotEmpty() }?.let { s to it } }.toMap()
        val ex = entry.optJSONArray("excluded")?.strings()?.toSet() ?: emptySet()
        return DayPicks(ids, ex)
    }

    fun saveDayPicks(date: LocalDate, band: CalorieBand, time: TimeLimit, prefs: DinnerPrefs, picks: DayPicks) {
        val old = p.getString("dinner_day", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        // Keep only today's combinations; older days roll off automatically.
        val o = JSONObject()
        old?.keys()?.forEach { k -> if (k.startsWith("$date|")) o.put(k, old.get(k)) }
        o.put(picksKey(date, band, time, prefs), JSONObject().apply {
            picks.ids.forEach { (s, id) -> put(s.name, id) }
            put("excluded", JSONArray(picks.excluded.toList()))
        })
        p.edit { putString("dinner_day", o.toString()) }
        recordShown(date, picks.ids.values.toSet())
    }

    /** Ids shown on each of the last 7 days, used to avoid repeats. */
    fun recent(date: LocalDate): Set<String> {
        val o = p.getString("dinner_history", null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return emptySet()
        return o.keys().asSequence()
            .filter { k -> runCatching { LocalDate.parse(k) }.getOrNull()?.let { it.isBefore(date) && !it.isBefore(date.minusDays(7)) } == true }
            .flatMap { o.getJSONArray(it).strings() }
            .toSet()
    }

    private fun recordShown(date: LocalDate, ids: Set<String>) {
        val o = p.getString("dinner_history", null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
        val today = (o.optJSONArray(date.toString())?.strings()?.toSet() ?: emptySet()) + ids
        o.put(date.toString(), JSONArray(today.toList()))
        o.keys().asSequence().toList().forEach { k ->
            if (runCatching { LocalDate.parse(k).isBefore(date.minusDays(14)) }.getOrDefault(true)) o.remove(k)
        }
        p.edit { putString("dinner_history", o.toString()) }
    }

    private fun JSONArray.strings() = (0 until length()).map { getString(it) }
}
