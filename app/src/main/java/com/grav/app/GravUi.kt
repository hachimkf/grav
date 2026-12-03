package com.grav.app

import android.app.Activity
import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.grav.app.liquid.LocalGlassBackdrop
import com.grav.app.liquid.edgeBlur
import com.grav.app.liquid.glassSource
import com.grav.app.liquid.rememberGlassBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs

private val dayFormat = DateTimeFormatter.ofPattern("d MMM")

@Composable
fun GravApp(readings: List<Reading>, loading: Boolean, saving: Boolean, error: String?, name: String, goal: Double?,
    onDismissError: () -> Unit, onAdd: (Double, Long, String) -> Unit, onDelete: (Long) -> Unit,
    onProfile: (String, Double?) -> Unit, onDemo: () -> Unit, onClearDemo: () -> Unit, onExport: (Boolean) -> Unit) {
    GravTheme {
        val c = LocalGrav.current
        val context = LocalContext.current
        val reduced = rememberReducedMotion()
        var tab by rememberSaveable { mutableStateOf(GravTab.Home) }
        var add by rememberSaveable { mutableStateOf(false) }
        var profile by rememberSaveable { mutableStateOf(false) }
        var delete by remember { mutableStateOf<Reading?>(null) }
        var weekOffset by rememberSaveable { mutableIntStateOf(0) }
        var today by remember { mutableStateOf(LocalDate.now()) }
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) today = LocalDate.now() }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }

        // Back: other tabs return to Home; on Home a second press within 2 s leaves the app (as in Mintline).
        var lastBackAt by remember { mutableLongStateOf(0L) }
        val exitHint = stringResource(R.string.back_exit)
        BackHandler {
            if (tab != GravTab.Home) tab = GravTab.Home
            else {
                val now = System.currentTimeMillis()
                if (now - lastBackAt < 2000) (context as? Activity)?.finish()
                else { lastBackAt = now; Toast.makeText(context, exitHint, Toast.LENGTH_SHORT).show() }
            }
        }

        val backdrop = rememberGlassBackdrop()
        val liquidBackdrop = rememberLayerBackdrop()
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val padding = PaddingValues(top = top + 8.dp, bottom = navBottom + 104.dp)

        CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
            Box(Modifier.fillMaxSize().background(c.bg)) {
                Box(Modifier.fillMaxSize().layerBackdrop(liquidBackdrop).glassSource(backdrop).background(c.bg)) {
                    if (loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.ink, strokeWidth = 2.dp) }
                    else AnimatedContent(tab, transitionSpec = {
                        if (reduced) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                        else (fadeIn(tween(220)) + scaleIn(spring(dampingRatio = .8f, stiffness = 400f), initialScale = .96f)) togetherWith
                            (fadeOut(tween(120)) + scaleOut(targetScale = 1.02f))
                    }, label = "tab") { t ->
                        when (t) {
                            GravTab.Home -> HomePage(readings, goal, name, today, weekOffset, padding, { weekOffset-- }, { if (weekOffset < 0) weekOffset++ }, { profile = true })
                            GravTab.Scale -> ScaleScreen(readings, padding,
                                onSave = { kg, ts -> onAdd(kg, ts, "Xiaomi") },
                                onUndo = { ts -> readings.firstOrNull { it.timestamp == ts && it.source == "Xiaomi" }?.let { onDelete(it.id) } },
                                onManual = { add = true })
                            GravTab.Progress -> ProgressPage(readings, today, padding)
                            GravTab.History -> HistoryPage(readings, saving, padding, { add = true }) { delete = it }
                            GravTab.Settings -> SettingsPage(readings, goal, saving, padding, { profile = true }, onExport, onDemo, onClearDemo)
                        }
                    }
                }
                // Gradient blur edges: content dissolves under the status bar and behind the floating bar.
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(top + 20.dp).edgeBlur(fromTop = true, scrimColor = c.bg, scrimAlpha = .7f))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(navBottom + 92.dp).edgeBlur(fromTop = false, scrimColor = c.bg, scrimAlpha = .85f))
                GravNavBar(tab, { tab = it }, liquidBackdrop, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
            }
        }
        if (add) AddReadingDialog(saving, onDismiss = { add = false }, onSave = { kg, ts -> onAdd(kg, ts, "Manual"); add = false })
        if (profile) ProfileDialog(name, goal, { profile = false }) { n, g -> onProfile(n, g); profile = false }
        delete?.let { r -> AlertDialog(onDismissRequest = { delete = null }, title = { Text("Delete this weigh-in?") },
            text = { Text("${kg1(r.kg)} kg on ${r.date().format(dayFormat)} will be removed from this device. Your weekly averages will update.") },
            confirmButton = { TextButton(onClick = { onDelete(r.id); delete = null }) { Text("Delete", color = c.red) } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text("Keep reading") } }) }
        error?.let { AlertDialog(onDismissRequest = onDismissError, title = { Text("Couldn't complete that") }, text = { Text(it) },
            confirmButton = { TextButton(onClick = onDismissError) { Text("OK") } }) }
    }
}

// ---------------- Pages ----------------

@Composable private fun PageTitle(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    val c = LocalGrav.current
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
            subtitle?.let { Text(it, color = c.muted, fontSize = 14.sp) }
        }
        trailing?.invoke()
    }
}

@Composable private fun HomePage(readings: List<Reading>, goal: Double?, name: String, today: LocalDate, weekOffset: Int,
                                 padding: PaddingValues, onPrev: () -> Unit, onNext: () -> Unit, onProfile: () -> Unit) {
    val c = LocalGrav.current
    val selected = weekStart(today).plusWeeks(weekOffset.toLong())
    val weekly = weeklyProgress(readings, selected)
    val daily = remember(readings) { dailyAverages(readings) }
    val latest = readings.maxByOrNull { it.timestamp }
    val first = readings.minByOrNull { it.timestamp }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(if (name.isBlank()) stringResource(R.string.home_title) else stringResource(R.string.home_hello, name),
            today.format(DateTimeFormatter.ofPattern("EEEE d MMMM"))) {
            Surface(onClick = onProfile, shape = CircleShape, color = c.card, modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    if (name.isBlank()) Icon(Icons.Outlined.PersonOutline, stringResource(R.string.edit_profile), tint = c.ink)
                    else Text(name.first().uppercase(), color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (readings.any { it.source == "Demo" }) StatusPill(stringResource(R.string.demo_badge), c.yellow)
        WeeklyChangeWidget(weekly, daily, weekOffset, onPrev, onNext)
        val logged = daily.keys.filter { !it.isBefore(selected) && it.isBefore(selected.plusWeeks(1)) }
            .map { java.time.temporal.ChronoUnit.DAYS.between(selected, it).toInt() }.toSet()
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WeighInsWidget(selected, today, logged, Modifier.weight(1f).fillMaxHeight())
            GoalWidget(first?.kg, latest?.kg, goal, Modifier.weight(1f).fillMaxHeight(), onProfile)
        }
        val window = latest?.let { l -> val end = l.date(); daily.filterKeys { !it.isBefore(end.minusDays(27)) && !it.isAfter(end) }.values + l.kg }
        LatestWidget(latest, window?.min(), window?.max())
    }
}

@Composable private fun ProgressPage(readings: List<Reading>, today: LocalDate, padding: PaddingValues) {
    val c = LocalGrav.current
    val daily = remember(readings) { dailyAverages(readings) }
    val weeks = (5 downTo 0).map { weeklyProgress(readings, weekStart(today).minusWeeks(it.toLong())) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(stringResource(R.string.nav_progress), stringResource(R.string.progress_subtitle))
        TrendWidget(daily, today)
        WeeklyBarsWidget(weeks)
        Widget {
            WidgetLabel(stringResource(R.string.week_by_week), c.muted)
            Spacer(Modifier.height(6.dp))
            (0 until 8).forEach { i ->
                val w = weeklyProgress(readings, weekStart(today).minusWeeks(i.toLong()))
                if (i > 0) HorizontalDivider(color = c.faint)
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (i == 0) "This week so far" else "${w.start.format(dayFormat)} – ${w.start.plusDays(6).format(dayFormat)}", fontWeight = FontWeight.Medium, color = c.ink, fontSize = 15.sp)
                        Text("${w.count} weigh-ins · " + (w.average?.let { "avg ${kg1(it)} kg" } ?: "no readings"), color = c.muted, fontSize = 12.sp, style = Tabular)
                    }
                    val l = w.lostKg
                    Text(when { l == null -> "—"; abs(l) < .05 -> "±0.0"; l > 0 -> "−${kg1(l)}"; else -> "+${kg1(abs(l))}" },
                        color = when { l == null -> c.muted; abs(l) < .05 -> c.cyan; l > 0 -> c.green; else -> c.orange }, fontWeight = FontWeight.Bold, style = Tabular)
                }
            }
        }
        Text(stringResource(R.string.progress_note), color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable private fun HistoryPage(readings: List<Reading>, saving: Boolean, padding: PaddingValues, onAdd: () -> Unit, onDelete: (Reading) -> Unit) {
    val c = LocalGrav.current
    val groups = remember(readings) { readings.groupBy { it.date() }.toList() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageTitle(stringResource(R.string.nav_history), "${readings.size} ${if (readings.size == 1) "reading" else "readings"} · stored on this device") {
                FilledTonalButton(onClick = onAdd, enabled = !saving, colors = ButtonDefaults.filledTonalButtonColors(containerColor = c.card, contentColor = c.ink)) {
                    Text(stringResource(R.string.add_weighin))
                }
            }
        }
        if (readings.isEmpty()) item {
            Widget {
                WidgetLabel(stringResource(R.string.history_empty_label), c.cyan)
                Spacer(Modifier.height(6.dp))
                Text("Your story starts here.", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                Text(stringResource(R.string.history_empty_body), color = c.muted)
            }
        }
        items(groups, key = { it.first.toString() }) { (date, rows) ->
            Column {
                Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)), color = c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                Widget {
                    rows.forEachIndexed { i, row ->
                        if (i > 0) HorizontalDivider(color = c.faint)
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${kg1(row.kg)} kg", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, style = Tabular, color = c.ink)
                                Text(Instant.ofEpochMilli(row.timestamp).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")), color = c.muted, fontSize = 12.sp)
                            }
                            val (label, col) = when (row.source) { "Xiaomi" -> "Scale" to c.cyan; "Demo" -> "Demo" to c.yellow; else -> "Manual" to c.purple }
                            Text(label.uppercase(), color = col, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.background(col.copy(alpha = .15f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 4.dp))
                            IconButton(onClick = { onDelete(row) }, enabled = !saving) { Icon(Icons.Outlined.DeleteOutline, "Delete ${kg1(row.kg)} kg reading", tint = c.muted) }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun SettingsPage(readings: List<Reading>, goal: Double?, saving: Boolean, padding: PaddingValues, onProfile: () -> Unit,
                                     onExport: (Boolean) -> Unit, onDemo: () -> Unit, onClearDemo: () -> Unit) {
    val c = LocalGrav.current
    val context = LocalContext.current
    var forgotten by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(stringResource(R.string.nav_settings))
        Widget {
            SettingRow(Icons.Outlined.PersonOutline, c.blue, "Profile & goal", goal?.let { "Goal: ${kg1(it)} kg" } ?: "Set your name and target weight", onClick = onProfile)
            SettingRow(Icons.Outlined.IosShare, c.green, "Export CSV", "Share your readings as a spreadsheet file", enabled = readings.isNotEmpty()) { onExport(false) }
            SettingRow(Icons.Outlined.DataObject, c.purple, "Export JSON", "Share a portable copy of your readings", enabled = readings.isNotEmpty()) { onExport(true) }
            SettingRow(Icons.Outlined.BluetoothDisabled, c.cyan, "Forget saved scale", if (forgotten) "Done. The next scale you use will be saved." else "Choose another scale at your next weigh-in") {
                context.getSharedPreferences("scale", android.content.Context.MODE_PRIVATE).edit { remove("address") }; forgotten = true
            }
        }
        Widget {
            WidgetLabel(stringResource(R.string.demo_label), c.yellow)
            Spacer(Modifier.height(4.dp))
            Text("Optional sample readings", fontWeight = FontWeight.SemiBold, color = c.ink)
            Text("Adds 35 clearly labeled demo readings. Your own readings are kept.", color = c.muted, fontSize = 13.sp)
            Row { TextButton(onClick = onDemo, enabled = !saving) { Text("Load demo") }; TextButton(onClick = onClearDemo, enabled = !saving && readings.any { it.source == "Demo" }) { Text("Remove demo") } }
        }
        UpdateCard()
        Widget {
            WidgetLabel(stringResource(R.string.privacy_label), c.green)
            Spacer(Modifier.height(4.dp))
            Text("Your body. Your data.", fontWeight = FontWeight.SemiBold, color = c.ink, fontSize = 18.sp)
            Text("No account, ads, or cloud. Readings stay on this device unless you export them. Uninstalling GRAV removes local data.", color = c.muted, fontSize = 13.sp)
        }
        Text("GRAV ${BuildConfig.VERSION_NAME} · Kilograms · Weeks start Monday", color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable private fun SettingRow(icon: ImageVector, tint: Color, title: String, subtitle: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalGrav.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(tint.copy(alpha = if (enabled) .18f else .08f), RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (enabled) tint else c.muted, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, color = if (enabled) c.ink else c.muted)
            Text(subtitle, color = c.muted, fontSize = 12.sp)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = c.muted)
    }
}

// ---------------- Dialogs ----------------

@Composable private fun AddReadingDialog(saving: Boolean, onDismiss: () -> Unit, onSave: (Double, Long) -> Unit) {
    val c = LocalGrav.current
    var value by rememberSaveable { mutableStateOf("") }
    var dateString by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val date = LocalDate.parse(dateString)
    val context = LocalContext.current
    val kg = value.replace(',', '.').toDoubleOrNull()
    val valid = kg != null && validWeight(kg)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add a weigh-in") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(value, { value = it }, label = { Text("Weight (kg)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = value.isNotEmpty() && !valid,
                supportingText = { Text(if (value.isNotEmpty() && !valid) "Enter a weight between 5 and 300 kg" else "Stored on this device only") })
            OutlinedButton(onClick = {
                DatePickerDialog(context, { _, y, m, d -> dateString = LocalDate.of(y, m + 1, d).toString() }, date.year, date.monthValue - 1, date.dayOfMonth)
                    .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
            }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.CalendarMonth, null, tint = c.ink); Spacer(Modifier.width(8.dp))
                Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)), color = c.ink)
            }
        }
    }, confirmButton = { Button(enabled = valid && !saving, onClick = {
        val ts = if (date == LocalDate.now()) System.currentTimeMillis() else date.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        onSave(kg!!, ts)
    }) { Text("Save weigh-in") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun ProfileDialog(name: String, goal: Double?, onDismiss: () -> Unit, onSave: (String, Double?) -> Unit) {
    var inputName by rememberSaveable { mutableStateOf(name) }
    var inputGoal by rememberSaveable { mutableStateOf(goal?.toString().orEmpty()) }
    val parsed = inputGoal.replace(',', '.').toDoubleOrNull()
    val valid = inputGoal.isBlank() || parsed?.let(::validWeight) == true
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Profile & goal") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(inputName, { inputName = it.take(40) }, label = { Text("Your name (optional)") }, singleLine = true)
            OutlinedTextField(inputGoal, { inputGoal = it }, label = { Text("Goal weight (kg, optional)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = !valid,
                supportingText = { Text("You can change or remove your goal anytime.") })
        }
    }, confirmButton = { Button(onClick = { onSave(inputName.trim(), parsed) }, enabled = valid) { Text("Save profile") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
