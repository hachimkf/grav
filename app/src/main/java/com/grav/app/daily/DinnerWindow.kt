package com.grav.app.daily

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.grav.app.GaugeNumber
import com.grav.app.Spectrum
import androidx.compose.ui.graphics.Color
import com.grav.app.LocalGrav
import com.grav.app.RoundButton
import com.grav.app.Widget
import com.grav.app.WidgetLabel
import java.time.LocalDate
import java.util.Locale

@Composable
internal fun DinnerWindow(today: LocalDate, store: DailyPrefs, recipes: List<Recipe>) {
    val c = LocalGrav.current
    var band by remember { mutableStateOf(store.calorieBand) }
    var time by remember { mutableStateOf(store.timeLimit) }
    var prefs by remember { mutableStateOf(store.dinnerPrefs()) }
    var editPrefs by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Recipe?>(null) }
    val byId = remember(recipes) { recipes.associateBy { it.id } }

    // Hard-constraint key: favourites only rank, so toggling one doesn't reshuffle today's picks.
    val hardPrefs = prefs.copy(favorites = emptySet())
    var picks by remember(today, band, time, hardPrefs) {
        val stored = store.dayPicks(today, band, time, hardPrefs)
        val valid = stored?.takeIf { s -> s.ids.values.all { id -> byId[id]?.let { DinnerPicker.allowed(it, prefs) && band.matches(it.calories) && time.matches(it.totalMinutes) } == true } }
        mutableStateOf(
            valid ?: DailyPrefs.DayPicks(
                DinnerPicker.picks(recipes, band, time, prefs, today, recent = store.recent(today)).mapValues { it.value.id },
                excluded = emptySet(),
            ).also { if (it.ids.isNotEmpty()) store.saveDayPicks(today, band, time, hardPrefs, it) },
        )
    }

    fun swap(slot: Slot) {
        val old = picks.ids[slot] ?: return
        val next = DinnerPicker.swap(recipes, slot, band, time, prefs, today, shown = picks.ids.values.toSet(), exclude = picks.excluded + old)
        val updated = if (next == null) picks.copy(ids = picks.ids - slot, excluded = picks.excluded + old)
        else picks.copy(ids = picks.ids + (slot to next.id), excluded = picks.excluded + old)
        picks = updated
        store.saveDayPicks(today, band, time, hardPrefs, updated)
    }

    fun toggleFavorite(id: String) {
        prefs = prefs.copy(favorites = if (id in prefs.favorites) prefs.favorites - id else prefs.favorites + id)
        store.saveDinnerPrefs(prefs)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Calorie filter on top, with its exact boundary spelled out.
        Widget(cornerRadius = 30.dp, padding = 16.dp) {
            WidgetLabel("Calories per serving", c.muted)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CalorieBand.entries.forEach { b -> Chip(b.label, band == b, { band = b; store.calorieBand = b }) }
            }
            Text(band.rule, color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TimeLimit.entries.forEach { t -> Chip(t.label, time == t, { time = t; store.timeLimit = t }) }
                Chip(
                    buildString {
                        append("Diet & ingredients")
                        val n = prefs.diets.size + prefs.avoid.size
                        if (n > 0) append(" · $n")
                    },
                    prefs.diets.isNotEmpty() || prefs.avoid.isNotEmpty(),
                    { editPrefs = true },
                )
            }
        }

        val shown = Slot.entries.mapNotNull { s -> picks.ids[s]?.let { id -> byId[id]?.let { s to it } } }
        if (shown.isEmpty()) {
            EmptyDinners(band, time, prefs, onAnyCalories = { band = CalorieBand.Any; store.calorieBand = band }, onAnyTime = { time = TimeLimit.Any; store.timeLimit = time })
        } else {
            shown.forEach { (slot, r) ->
                DinnerCard(slot, r, favorite = r.id in prefs.favorites, onOpen = { open = r }, onSwap = { swap(slot) }, onFavorite = { toggleFavorite(r.id) })
            }
            if (shown.size < 3) {
                Text(
                    "Only ${shown.size} dinner${if (shown.size == 1) "" else "s"} match. Your dietary choices stay on; try a wider calorie or time filter for more.",
                    color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        }
        Text(
            "Picks stay the same all day. Nutrition is estimated by the recipe source, per serving. Recipes: Forkue (CC BY 4.0).",
            color = c.muted, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 6.dp),
        )
    }

    if (editPrefs) DinnerPrefsDialog(prefs, onDismiss = { editPrefs = false }) { prefs = it; store.saveDinnerPrefs(it); editPrefs = false }
    open?.let { r -> RecipeDetail(r, favorite = r.id in prefs.favorites, onFavorite = { toggleFavorite(r.id) }, onDismiss = { open = null }) }
}

@Composable
private fun EmptyDinners(band: CalorieBand, time: TimeLimit, prefs: DinnerPrefs, onAnyCalories: () -> Unit, onAnyTime: () -> Unit) {
    val c = LocalGrav.current
    Widget(cornerRadius = 30.dp) {
        WidgetLabel("No matches", c.muted)
        Spacer(Modifier.height(6.dp))
        Text("No dinners fit these filters", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = c.ink)
        Text(
            if (prefs.diets.isNotEmpty() || prefs.avoid.isNotEmpty()) "Your dietary choices are always kept. Widen the calorie or time filter instead."
            else "Widen the calorie or time filter.",
            fontSize = 13.sp, color = c.muted, modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (band != CalorieBand.Any) Chip("Any calories", false, onAnyCalories)
            if (time != TimeLimit.Any) Chip("Any time", false, onAnyTime)
        }
        if (band == CalorieBand.Any && time == TimeLimit.Any) {
            Text("Nothing in the bundled recipes meets your dietary choices. Review them under Diet & ingredients.", fontSize = 12.sp, color = c.muted)
        }
    }
}

internal fun kcalColor(kcal: Int, sp: Spectrum): Color = when {
    kcal < 400 -> sp.teal
    kcal <= 600 -> sp.limeInk
    kcal <= 800 -> sp.amber
    else -> sp.coral
}

internal fun slotColor(slot: Slot, sp: Spectrum): Color = when (slot) {
    Slot.Tonight -> sp.orange
    Slot.Quickest -> sp.teal
    Slot.Different -> sp.violet
}

internal fun kcalText(r: Recipe): String = r.calories?.let { "$it kcal" } ?: "Calories not listed"

@Composable
private fun DinnerCard(slot: Slot, r: Recipe, favorite: Boolean, onOpen: () -> Unit, onSwap: () -> Unit, onFavorite: () -> Unit) {
    val c = LocalGrav.current
    Widget(cornerRadius = 30.dp, padding = 0.dp, onClick = onOpen) {
        val img = rememberAssetBitmap(r.imageFile)
        if (img != null) {
            Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)))
        }
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetLabel(slot.label, slotColor(slot, c.spectrum), Modifier.weight(1f))
                IconButton(onClick = onFavorite, modifier = Modifier.size(36.dp)) {
                    Icon(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (favorite) "Remove favourite" else "Add favourite",
                        tint = if (favorite) c.primary.accent else c.muted)
                }
                IconButton(onClick = onSwap, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.SwapHoriz, "Swap this suggestion", tint = c.ink) }
            }
            Text(r.name, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                if (r.calories != null) {
                    GaugeNumber(r.calories.toString(), size = 30.sp, color = kcalColor(r.calories, c.spectrum))
                    Text(" kcal / serving", color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
                } else Text("Calories not listed", color = c.muted, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Text("${r.totalMinutes} min · serves ${r.servings}", color = c.ink, fontSize = 12.sp)
            }
            MacroRow(r, Modifier.padding(top = 10.dp))
        }
    }
}

private fun g(v: Double?) = v?.let { if (it >= 10) "${it.toInt()} g" else String.format(Locale.US, "%.1f g", it) }

@Composable
private fun MacroRow(r: Recipe, modifier: Modifier = Modifier) {
    val c = LocalGrav.current
    val sp = c.spectrum
    val macros = listOfNotNull(
        g(r.protein)?.let { "Protein $it" to sp.violet },
        g(r.carbs)?.let { "Carbs $it" to sp.amber },
        g(r.fat)?.let { "Fat $it" to sp.coral },
    )
    if (macros.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        macros.forEach { (m, col) ->
            Text(m, fontSize = 11.sp, color = col, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.background(col.copy(alpha = 0.14f), CircleShape).padding(horizontal = 9.dp, vertical = 4.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DinnerPrefsDialog(initial: DinnerPrefs, onDismiss: () -> Unit, onSave: (DinnerPrefs) -> Unit) {
    val c = LocalGrav.current
    var p by remember { mutableStateOf(initial) }
    var avoid by remember { mutableStateOf(initial.avoid.joinToString(", ")) }
    var like by remember { mutableStateOf(initial.like.joinToString(", ")) }
    fun words(s: String) = s.split(',').map { it.trim().lowercase() }.filter { it.length >= 2 }.toSet()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bg,
        title = { Text("Diet & ingredients", fontWeight = FontWeight.Medium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WidgetLabel("Dietary needs · always applied", c.muted)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Diet.entries.forEach { d -> Chip(d.label, d in p.diets, { p = p.copy(diets = if (d in p.diets) p.diets - d else p.diets + d) }) }
                }
                Text("Only recipes tagged by the source as meeting every choice are shown.", fontSize = 11.sp, color = c.muted, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(avoid, { avoid = it }, label = { Text("Never include (comma separated)") }, placeholder = { Text("mushroom, shrimp") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(like, { like = it }, label = { Text("Prefer ingredients") }, placeholder = { Text("chicken, lentils") }, modifier = Modifier.fillMaxWidth())
                Text("Preferences only change the order; they never hide recipes.", fontSize = 11.sp, color = c.muted, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onSave(p.copy(avoid = words(avoid), like = words(like))) }) { Text("Save", color = c.primary.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.ink) } },
    )
}

@Composable
private fun RecipeDetail(r: Recipe, favorite: Boolean, onFavorite: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalGrav.current
    val context = LocalContext.current
    var servings by remember(r.id) { mutableIntStateOf(r.servings) }
    val factor = servings.toDouble() / r.servings
    val nutrition = NutritionView.of(r, servings)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = c.bg) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(Icons.Rounded.Close, "Close", onDismiss, size = 44.dp)
                    Spacer(Modifier.weight(1f))
                    RoundButton(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (favorite) "Remove favourite" else "Add favourite", onFavorite, size = 44.dp)
                }
                rememberAssetBitmap(r.imageFile)?.let { img ->
                    Column {
                        Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(30.dp)))
                        Text("Image: ${r.imageCredit ?: "Forkue"} (CC BY 4.0)", fontSize = 10.sp, color = c.muted, modifier = Modifier.padding(top = 4.dp, start = 6.dp))
                    }
                }
                Text(r.name, fontSize = 24.sp, fontWeight = FontWeight.Medium, color = c.ink)
                if (r.description.isNotBlank()) Text(r.description, fontSize = 13.sp, color = c.muted, lineHeight = 18.sp)
                Text(
                    listOfNotNull(r.prepMinutes?.let { "Prep $it min" }, r.cookMinutes?.let { "Cook $it min" }, "Total ${r.totalMinutes} min").joinToString(" · "),
                    fontSize = 13.sp, color = c.ink,
                )

                Widget(cornerRadius = 30.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            WidgetLabel("Servings", c.muted)
                            GaugeNumber(servings.toString(), size = 40.sp)
                        }
                        RoundButton(Icons.Rounded.Remove, "Fewer servings", { if (servings > 1) servings-- }, enabled = servings > 1, size = 44.dp)
                        Spacer(Modifier.width(8.dp))
                        RoundButton(Icons.Rounded.Add, "More servings", { if (servings < 12) servings++ }, enabled = servings < 12, size = 44.dp)
                    }
                    Spacer(Modifier.height(14.dp))
                    WidgetLabel("Nutrition · estimated", c.primary.accent)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        nutrition.perServing?.let { "$it kcal per serving · ${nutrition.total} kcal for $servings" } ?: "Calories not listed by the source",
                        fontSize = 15.sp, color = c.ink, fontWeight = FontWeight.Medium,
                    )
                    MacroRow(r, Modifier.padding(top = 8.dp))
                    if (r.protein != null || r.carbs != null || r.fat != null) Text("Macros per serving.", fontSize = 11.sp, color = c.muted, modifier = Modifier.padding(top = 4.dp))
                }

                Widget(cornerRadius = 30.dp) {
                    WidgetLabel("Ingredients · for $servings", c.muted)
                    Spacer(Modifier.height(8.dp))
                    r.ingredients.forEach { line ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text("•", color = c.primary.accent, modifier = Modifier.width(16.dp))
                            Text(IngredientScaler.scale(line, factor), fontSize = 14.sp, color = c.ink)
                        }
                    }
                    if (factor != 1.0) Text("Amounts scaled from ${r.servings} servings and rounded to kitchen fractions.", fontSize = 11.sp, color = c.muted, modifier = Modifier.padding(top = 6.dp))
                }

                Widget(cornerRadius = 30.dp) {
                    WidgetLabel("Method", c.muted)
                    Spacer(Modifier.height(6.dp))
                    Text("Cooking steps aren't included in GRAV's offline copy. Follow the original recipe for the method.", fontSize = 13.sp, color = c.ink)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, r.url.toUri())) } },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.bg),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Open original recipe")
                    }
                }
                Text("${r.attribution}. Licensed CC BY 4.0. Source: ${r.url}", fontSize = 11.sp, color = c.muted, lineHeight = 15.sp)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
