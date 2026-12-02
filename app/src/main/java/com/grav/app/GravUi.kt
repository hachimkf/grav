package com.grav.app

import android.app.DatePickerDialog
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import kotlin.math.roundToInt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs

private val Ink: Color @Composable @ReadOnlyComposable get() = LocalGrav.current.ink
private val Muted: Color @Composable @ReadOnlyComposable get() = LocalGrav.current.muted
private val Blue: Color @Composable @ReadOnlyComposable get() = LocalGrav.current.blue
private val Sky: Color @Composable @ReadOnlyComposable get() = LocalGrav.current.sky
private val Lilac: Color @Composable @ReadOnlyComposable get() = LocalGrav.current.lilac
private val Mint: Color @Composable @ReadOnlyComposable get() = LocalGrav.current.sage
private val Paper: Color @Composable @ReadOnlyComposable get() = LocalGrav.current.paper
private val CardWhite: Color @Composable @ReadOnlyComposable get() = LocalGrav.current.surface
private val Round = RoundedCornerShape(28.dp)
private fun number(n: Double): String = String.format(Locale.getDefault(), "%.1f", n)
private val dateFormat = DateTimeFormatter.ofPattern("d MMM")
private enum class Page(@StringRes val label: Int, val icon: ImageVector) {
    Home(R.string.nav_home, Icons.Outlined.Home), Progress(R.string.nav_progress, Icons.Outlined.Insights),
    History(R.string.nav_history, Icons.Outlined.History), Settings(R.string.nav_settings, Icons.Outlined.Settings)
}

@Composable
fun GravApp(readings: List<Reading>, loading: Boolean, saving: Boolean, error: String?, name: String, goal: Double?,
    onDismissError: () -> Unit, onAdd: (Double, Long, String) -> Unit, onDelete: (Long) -> Unit,
    onProfile: (String, Double?) -> Unit, onDemo: () -> Unit, onClearDemo: () -> Unit, onExport: (Boolean) -> Unit) {
    val appContext = LocalContext.current
    var pageIndex by rememberSaveable { mutableIntStateOf(0) }
    val page = Page.entries[pageIndex]
    var add by rememberSaveable { mutableStateOf(false) }
    var scale by rememberSaveable { mutableStateOf(false) }
    var profile by rememberSaveable { mutableStateOf(false) }
    var delete by remember { mutableStateOf<Reading?>(null) }
    var weekOffset by rememberSaveable { mutableIntStateOf(0) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event -> if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) today = LocalDate.now() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val selected = weekStart(today).plusWeeks(weekOffset.toLong())
    val weekly = weeklyProgress(readings, selected)
    GravTheme {
        val g = LocalGrav.current
        val reduced = rememberReducedMotion()
        val heroAlpha by animateFloatAsState(if (page == Page.Home) 1f else 0f, if (reduced) snap() else tween(320), label = "hero")
        Box(Modifier.fillMaxSize().background(Paper)) {
            Box(Modifier.fillMaxWidth().height(620.dp).graphicsLayer { alpha = heroAlpha }.drawBehind {
                if (g.dark) {
                    // Charcoal with a soft blue glow behind the weekly number.
                    drawRect(Brush.radialGradient(listOf(g.blue.copy(alpha = .55f), g.gradientTop.copy(alpha = .35f), Color.Transparent),
                        center = Offset(size.width * .62f, size.height * .42f), radius = size.width * .95f))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, g.paper)))
                } else drawRect(Brush.verticalGradient(listOf(g.gradientTop, g.gradientMid, g.paper)))
            })
            Scaffold(containerColor = Color.Transparent, contentColor = Ink,
                bottomBar = {
                    GravNavBar(Page.entries.map { it.icon to stringResource(it.label) }, pageIndex, { pageIndex = it },
                        stringResource(R.string.nav_add), !saving, { add = true })
                }) { padding ->
                if (loading) Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else Crossfade(page, Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()), animationSpec = if (reduced) snap() else tween(260), label = "page") { page ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 12.dp, bottom = padding.calculateBottomPadding() + 24.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    when (page) {
                        Page.Home -> {
                            Header(name, true) { profile = true }
                            WeekPicker(selected, weekOffset, true, { weekOffset-- }, { weekOffset++ })
                            Hero(weekly, weekOffset)
                            if (readings.any { it.source == "Demo" }) Text("DEMO DATA · Remove in Settings", Modifier.fillMaxWidth(), color = Ink, textAlign = TextAlign.Center, fontSize = 12.sp)
                            DialRow(readings, selected, today, weekly)
                            GlanceCard(readings, goal, today) { profile = true }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Weekly updates", fontSize = 24.sp, fontWeight = FontWeight.Medium)
                                TextButton(onClick = { pageIndex = Page.Progress.ordinal }) { Text("View all") }
                            }
                            WeeklyCard(weekly, selected == weekStart(today))
                            SurfaceCard(CardWhite) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Icon(Icons.Outlined.Bluetooth, null, tint = Blue)
                                    Column(Modifier.weight(1f)) { Text("Your next weigh-in", fontWeight = FontWeight.Medium); Text("Add a reading to keep your weekly story going.", color = Muted, fontSize = 13.sp) }
                                }
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = { scale = true }, modifier = Modifier.fillMaxWidth(), enabled = !saving) { Text("Weigh with scale") }
                                TextButton(onClick = { add = true }, modifier = Modifier.fillMaxWidth()) { Text("Add manually") }
                            }
                        }
                        Page.Progress -> {
                            Header(name, false) { profile = true }
                            Text("Small steps.\nA clearer picture.", fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Medium)
                            WeekPicker(selected, weekOffset, false, { weekOffset-- }, { weekOffset++ })
                            SurfaceCard(Sky) {
                                Text("Weekly average", color = Muted)
                                Text(weekly.average?.let { "${number(it)} kg" } ?: "No readings", fontSize = 40.sp, fontWeight = FontWeight.Medium)
                                Text("${selected.format(dateFormat)} – ${selected.plusDays(6).format(dateFormat)}", color = Muted)
                                Spacer(Modifier.height(20.dp))
                                WeightChart(readings, selected.minusWeeks(3), selected.plusDays(6), Modifier.height(140.dp))
                                Text("Daily average · last four weeks", color = Muted, fontSize = 12.sp)
                            }
                            Text("Week by week", fontSize = 24.sp)
                            repeat(8) { i ->
                                val date = weekStart(today).minusWeeks(i.toLong())
                                WeeklyCard(weeklyProgress(readings, date), i == 0)
                            }
                            Text("Weekly changes compare daily averages from adjacent Monday–Sunday weeks. This week's average changes as you add readings.", color = Muted, fontSize = 13.sp)
                        }
                        Page.History -> {
                            Header(name, false) { profile = true }
                            Text("Your weigh-ins", fontSize = 34.sp, fontWeight = FontWeight.Medium)
                            Text("${readings.size} ${if (readings.size == 1) "reading" else "readings"} · stored on this device", color = Muted)
                            if (readings.isEmpty()) EmptyCard("Your story starts here.", "Add your first weigh-in using the + button.")
                            readings.groupBy { it.date() }.forEach { (date, rows) ->
                                Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)), color = Muted, fontSize = 13.sp)
                                SurfaceCard(CardWhite) {
                                    rows.forEach { row ->
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                                Text("${number(row.kg)} kg", fontSize = 26.sp, fontWeight = FontWeight.Medium)
                                                Text("${java.time.Instant.ofEpochMilli(row.timestamp).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))} · ${row.source}", color = Muted, fontSize = 12.sp)
                                            }
                                            IconButton(onClick = { delete = row }, enabled = !saving) { Icon(Icons.Outlined.DeleteOutline, "Delete ${number(row.kg)} kg reading") }
                                        }
                                    }
                                }
                            }
                        }
                        Page.Settings -> {
                            Header(name, false) { profile = true }
                            Text("Make it yours.", fontSize = 34.sp, fontWeight = FontWeight.Medium)
                            SurfaceCard(CardWhite) {
                                SettingRow(Icons.Outlined.PersonOutline, "Profile & goal", goal?.let { "Goal: ${number(it)} kg" } ?: "Set your name and target weight") { profile = true }
                                HorizontalDivider(color = Paper)
                                SettingRow(Icons.Outlined.IosShare, "Export CSV", "Share your readings as a spreadsheet file", enabled = readings.isNotEmpty()) { onExport(false) }
                                SettingRow(Icons.Outlined.IosShare, "Export JSON", "Share a portable copy of your readings", enabled = readings.isNotEmpty()) { onExport(true) }
                            }
                            SurfaceCard(Mint) { Icon(Icons.Outlined.Lock, null); Spacer(Modifier.height(12.dp)); Text("Your body. Your data.", fontSize = 22.sp); Spacer(Modifier.height(6.dp)); Text("No account, ads, or cloud. Readings stay on this device unless you export them. Uninstalling GRAV removes local data.", color = Muted) }
                            SurfaceCard(CardWhite) { SettingRow(Icons.Outlined.Bluetooth, "Forget saved scale", "Choose another scale at your next weigh-in") { appContext.getSharedPreferences("scale", android.content.Context.MODE_PRIVATE).edit().remove("address").apply() } }
                            Text("Preview the experience", fontSize = 20.sp)
                            SurfaceCard(CardWhite) {
                                Text("Optional sample readings", fontWeight = FontWeight.Medium)
                                Text("Adds 35 clearly labeled demo readings. Your own readings are kept.", color = Muted, fontSize = 13.sp)
                                Row { TextButton(onClick = onDemo, enabled = !saving) { Text("Load demo") }; TextButton(onClick = onClearDemo, enabled = !saving && readings.any { it.source == "Demo" }) { Text("Remove demo") } }
                            }
                            UpdateCard()
                            Text("GRAV ${BuildConfig.VERSION_NAME} · Kilograms · Weeks start Monday", color = Muted, fontSize = 12.sp)
                        }
                    }
                }
                }
            }
            if (scale) ScaleDialog(onDismiss = { scale = false }, onSave = { kg, timestamp -> onAdd(kg, timestamp, "Xiaomi"); scale = false })
            if (add) AddReadingDialog(saving, onDismiss = { add = false }, onSave = { kg, timestamp -> onAdd(kg, timestamp, "Manual"); add = false })
            if (profile) ProfileDialog(name, goal, { profile = false }) { n, g -> onProfile(n, g); profile = false }
            delete?.let { reading -> AlertDialog(onDismissRequest = { delete = null }, title = { Text("Delete this weigh-in?") }, text = { Text("${number(reading.kg)} kg on ${reading.date().format(dateFormat)} will be removed from this device. Your weekly averages will update.") }, confirmButton = { TextButton(onClick = { onDelete(reading.id); delete = null }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { delete = null }) { Text("Keep reading") } }) }
            error?.let { AlertDialog(onDismissRequest = onDismissError, title = { Text("Couldn't complete that") }, text = { Text(it) }, confirmButton = { TextButton(onClick = onDismissError) { Text("OK") } }) }
        }
    }
}

@Composable private fun Header(name: String, light: Boolean, onProfile: () -> Unit) {
    val color = if (light) Color.White else Ink
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Surface(onClick = onProfile, shape = CircleShape, color = if (light) Color.White.copy(alpha = .22f) else Sky, modifier = Modifier.size(48.dp)) {
            Box(contentAlignment = Alignment.Center) { Text(name.firstOrNull()?.uppercase() ?: "G", fontSize = 23.sp, color = color) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text("GRAV", color = color, letterSpacing = 3.sp, fontSize = 11.sp, fontWeight = FontWeight.Bold); Text(if (name.isBlank()) "A little more you." else "Hello, $name", color = color, fontSize = 18.sp) }
        IconButton(onClick = onProfile) { Icon(Icons.Outlined.Tune, "Edit profile and goal", tint = color) }
    }
}

@Composable private fun WeekPicker(start: LocalDate, offset: Int, light: Boolean, back: () -> Unit, next: () -> Unit) {
    val color = if (light) Color.White else Ink
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(Icons.Outlined.ChevronLeft, "Previous week", tint = color) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (offset == 0) "THIS WEEK" else if (offset == -1) "LAST WEEK" else "WEEKLY VIEW", color = color, fontSize = 11.sp, letterSpacing = 2.sp)
            Text("${start.format(dateFormat)} — ${start.plusDays(6).format(DateTimeFormatter.ofPattern("d MMM yyyy"))}", color = color, fontSize = 14.sp)
        }
        IconButton(onClick = next, enabled = offset < 0) { Icon(Icons.Outlined.ChevronRight, "Next week", tint = color.copy(alpha = if (offset < 0) 1f else .35f)) }
    }
}

@Composable private fun Hero(progress: WeeklyProgress, offset: Int) {
    val loss = progress.lostKg
    val reduced = rememberReducedMotion()
    val shown by animateFloatAsState(abs(loss ?: 0.0).toFloat(), gravSpring(reduced), label = "heroKg")
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val pill = when { loss == null -> "Your weekly rhythm"; offset == 0 -> stringResource(R.string.hero_so_far); else -> stringResource(R.string.hero_final) }
        Surface(color = Color.White.copy(alpha = .2f), shape = RoundedCornerShape(50)) { Text(pill, Modifier.padding(horizontal = 18.dp, vertical = 9.dp), color = Color.White, fontSize = 13.sp) }
        Spacer(Modifier.height(12.dp))
        Text(if (loss == null) "—" else number(shown.toDouble()), Modifier.semantics { contentDescription = loss?.let { "${number(abs(it))} kilograms" } ?: "No weekly change yet" },
            color = Color.White, fontSize = 100.sp, lineHeight = 110.sp, fontWeight = FontWeight.ExtraLight, letterSpacing = (-5).sp, style = Tabular)
        Text(when { loss == null -> "Your progress starts here"; abs(loss) < .05 -> "kg change this week"; loss > 0 -> "kg down ${if (offset == 0) "this week" else "that week"}"; else -> "kg up ${if (offset == 0) "this week" else "that week"}" }, color = Color.White, fontSize = 20.sp)
        Text(if (loss == null) "Add readings in two consecutive weeks" else "Compared with the previous week's average", Modifier.padding(top = 8.dp), color = Ink, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

/** Two clock-style widgets: weigh-in days for the selected week, and the stopwatch change dial. */
@Composable private fun DialRow(readings: List<Reading>, start: LocalDate, today: LocalDate, weekly: WeeklyProgress) {
    val g = LocalGrav.current
    val logged = dailyAverages(readings).keys.filter { !it.isBefore(start) && it.isBefore(start.plusWeeks(1)) }
        .map { java.time.temporal.ChronoUnit.DAYS.between(start, it).toInt() }.toSet()
    val todayIndex = java.time.temporal.ChronoUnit.DAYS.between(start, today).toInt().takeIf { it in 0..6 }
    val loss = weekly.lostKg
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Max)) {
        DialCard(g.sky, Icons.Outlined.CalendarMonth, stringResource(R.string.widget_week_title), Modifier.weight(1f).fillMaxHeight()) {
            WeekDial(logged, todayIndex, g.skyAccent, "${logged.size}", stringResource(R.string.widget_week_caption),
                stringResource(R.string.widget_week_desc, logged.size))
        }
        val caption = stringResource(when { loss == null -> R.string.widget_change_unknown; abs(loss) < .05 -> R.string.widget_change_flat; loss > 0 -> R.string.widget_change_down; else -> R.string.widget_change_up })
        DialCard(g.lilac, Icons.Outlined.Timer, stringResource(R.string.widget_change_title), Modifier.weight(1f).fillMaxHeight(), glow = true) {
            ChangeDial(loss, if (loss != null && loss < 0) g.lilacAccent else g.skyAccent, loss?.let { number(abs(it)) } ?: stringResource(R.string.no_data), caption,
                if (loss == null) stringResource(R.string.widget_change_desc_unknown) else stringResource(R.string.widget_change_desc, "${number(abs(loss))} $caption"))
        }
    }
}

/** Large animated sliders built only from stored readings and the user's own goal. */
@Composable private fun GlanceCard(readings: List<Reading>, goal: Double?, today: LocalDate, onEditGoal: () -> Unit) {
    val g = LocalGrav.current
    val daily = dailyAverages(readings)
    val latest = readings.maxByOrNull { it.timestamp }
    SurfaceCard(CardWhite) {
        Text(stringResource(R.string.glance_title), fontSize = 20.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(10.dp))
        // Latest weight positioned in its trailing 28-day daily-average range.
        if (latest == null) PillSlider(stringResource(R.string.slider_latest), stringResource(R.string.no_data), null, g.skyAccent, null, null, stringResource(R.string.slider_latest) + ": " + stringResource(R.string.no_data))
        else {
            val end = latest.date()
            val window = daily.filterKeys { !it.isBefore(end.minusDays(27)) && !it.isAfter(end) }.values + latest.kg
            val low = window.min(); val high = window.max()
            val f = if (high - low < .05) .5f else ((latest.kg - low) / (high - low)).toFloat()
            PillSlider(stringResource(R.string.slider_latest), "${number(latest.kg)} kg", f, g.skyAccent,
                stringResource(R.string.slider_low, number(low)), stringResource(R.string.slider_high, number(high)),
                stringResource(R.string.slider_latest_desc, number(latest.kg), number(low), number(high)), delayMs = 120)
        }
        Spacer(Modifier.height(14.dp))
        // Goal progress from the first stored reading toward the user's goal.
        val first = readings.minByOrNull { it.timestamp }
        if (goal == null || first == null || latest == null || abs(first.kg - goal) < .05) {
            PillSlider(stringResource(R.string.slider_goal), if (goal == null) stringResource(R.string.slider_goal_set) else "${number(goal)} kg", null, g.lilacAccent,
                null, null, stringResource(R.string.slider_goal_desc_none), onClick = onEditGoal)
        } else {
            val f = ((first.kg - latest.kg) / (first.kg - goal)).coerceIn(0.0, 1.0).toFloat()
            val pct = (f * 100).roundToInt()
            PillSlider(stringResource(R.string.slider_goal), "$pct%", f, g.lilacAccent,
                stringResource(R.string.slider_goal_start, number(first.kg)), stringResource(R.string.slider_goal_end, number(goal)),
                stringResource(R.string.slider_goal_desc, pct, number(first.kg), number(goal)), delayMs = 220, onClick = onEditGoal)
        }
        Spacer(Modifier.height(14.dp))
        val days = daily.keys.count { !it.isBefore(today.minusDays(27)) && !it.isAfter(today) }
        PillSlider(stringResource(R.string.slider_consistency), stringResource(R.string.slider_consistency_value, days), if (readings.isEmpty()) null else days / 28f, g.sageAccent,
            null, null, stringResource(R.string.slider_consistency_desc, days), delayMs = 320)
    }
}

@Composable private fun WeeklyCard(progress: WeeklyProgress, current: Boolean) {
    SurfaceCard(if (current) Mint else CardWhite) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(CardWhite.copy(alpha = .65f), CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.DateRange, null, tint = Ink) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Text(if (current) "This week so far" else "${progress.start.format(dateFormat)} – ${progress.start.plusDays(6).format(dateFormat)}", fontWeight = FontWeight.Medium); Text("${progress.count} weigh-ins", color = Muted, fontSize = 12.sp) }
            Text(progress.lostKg?.let { if (abs(it) < .05) "No change" else "${number(abs(it))} kg ${if (it > 0) "down" else "up"}" } ?: "—", fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(16.dp))
        Text(progress.average?.let { "Average ${number(it)} kg" } ?: "No readings for this week", fontSize = 23.sp)
        Spacer(Modifier.height(5.dp))
        Text(if (progress.previousAverage == null) "Add a reading in the previous week to see your change." else "Previous week: ${number(progress.previousAverage)} kg average", color = Muted, fontSize = 12.sp)
    }
}

@Composable private fun WeightChart(readings: List<Reading>, start: LocalDate, end: LocalDate, modifier: Modifier = Modifier) {
    val values = dailyAverages(readings).filterKeys { !it.isBefore(start) && !it.isAfter(end) }.toSortedMap()
    val description = if (values.isEmpty()) "No weight readings in this period" else "${values.size} daily averages, from ${number(values.values.first())} to ${number(values.values.last())} kilograms"
    val muted = Muted
    val blue = Blue
    Canvas(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        if (values.isEmpty()) {
            drawLine(muted.copy(alpha = .2f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2f)
        } else {
            val low = values.values.min() - .3
            val high = values.values.max() + .3
            val days = java.time.temporal.ChronoUnit.DAYS.between(start, end).coerceAtLeast(1)
            var previous: Pair<LocalDate, Offset>? = null
            values.forEach { (date, kg) ->
                val point = Offset(8f + ((java.time.temporal.ChronoUnit.DAYS.between(start, date).toFloat() / days) * (size.width - 16f)), (size.height - 8f - ((kg - low) / (high - low) * (size.height - 16f))).toFloat())
                previous?.let { (previousDate, previousPoint) -> if (previousDate.plusDays(1) == date) drawLine(blue, previousPoint, point, 3.dp.toPx(), StrokeCap.Round) }
                drawCircle(blue, 3.dp.toPx(), point)
                previous = date to point
            }
        }
    }
}

@Composable private fun SurfaceCard(color: Color, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = Round, color = color, contentColor = Ink) { Column(Modifier.padding(20.dp), content = content) }
}
@Composable private fun EmptyCard(title: String, body: String) { SurfaceCard(Sky) { Text(title, fontSize = 25.sp); Spacer(Modifier.height(8.dp)); Text(body, color = Muted) } }
@Composable private fun SettingRow(icon: ImageVector, title: String, subtitle: String, enabled: Boolean = true, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = action).padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (enabled) Ink else Muted); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Medium); Text(subtitle, color = Muted, fontSize = 12.sp) }; Icon(Icons.Outlined.ChevronRight, null, tint = Muted)
    }
}

@Composable private fun AddReadingDialog(saving: Boolean, onDismiss: () -> Unit, onSave: (Double, Long) -> Unit) {
    var value by rememberSaveable { mutableStateOf("") }
    var dateString by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val date = LocalDate.parse(dateString)
    val context = LocalContext.current
    val kg = value.replace(',', '.').toDoubleOrNull()
    val valid = kg != null && validWeight(kg)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add a weigh-in") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Your reading stays on this device.", color = Muted)
            OutlinedTextField(value, { value = it }, label = { Text("Weight (kg)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = value.isNotEmpty() && !valid, supportingText = { Text("Enter a weight between 5 and 300 kg") })
            OutlinedButton(onClick = {
                DatePickerDialog(context, { _, year, month, day -> dateString = LocalDate.of(year, month + 1, day).toString() }, date.year, date.monthValue - 1, date.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
            }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.CalendarMonth, null); Spacer(Modifier.width(8.dp)); Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))) }
            Text("Add older readings to build your weekly history.", color = Muted, fontSize = 12.sp)
        }
    }, confirmButton = { Button(enabled = valid && !saving, onClick = {
        val timestamp = if (date == LocalDate.now()) System.currentTimeMillis() else date.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        onSave(kg!!, timestamp)
    }) { Text("Save weigh-in") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun ProfileDialog(name: String, goal: Double?, onDismiss: () -> Unit, onSave: (String, Double?) -> Unit) {
    var inputName by rememberSaveable { mutableStateOf(name) }
    var inputGoal by rememberSaveable { mutableStateOf(goal?.toString().orEmpty()) }
    val parsed = inputGoal.replace(',', '.').toDoubleOrNull()
    val valid = inputGoal.isBlank() || parsed?.let(::validWeight) == true
    AlertDialog(onDismissRequest = onDismiss, title = { Text("A little more you.") }, text = { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OutlinedTextField(inputName, { inputName = it.take(40) }, label = { Text("Your name (optional)") }, singleLine = true)
        OutlinedTextField(inputGoal, { inputGoal = it }, label = { Text("Goal weight (kg, optional)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = !valid, supportingText = { Text("You can change or remove your goal anytime.") })
    } }, confirmButton = { Button(onClick = { onSave(inputName.trim(), parsed) }, enabled = valid) { Text("Save profile") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
