package com.grav.app

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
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
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle as JTextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

internal val dayFormat = DateTimeFormatter.ofPattern("d MMM")

@Composable
fun GravApp(
    readings: List<Reading>,
    loading: Boolean,
    saving: Boolean,
    error: String?,
    profile: UserProfile,
    openScaleRequest: Int,
    onDismissError: () -> Unit,
    onAdd: (kg: Double, timestamp: Long, source: String, impedance: Int?, onInserted: ((Long) -> Unit)?) -> Unit,
    onAttachImpedance: (id: Long, impedance: Int) -> Unit,
    onDelete: (Long) -> Unit,
    onProfile: (UserProfile) -> Unit,
) {
    GravTheme {
        val c = LocalGrav.current
        val context = LocalContext.current
        val reduced = rememberReducedMotion()
        var tab by rememberSaveable { mutableStateOf(GravTab.Home) }
        var settingsOpen by rememberSaveable { mutableStateOf(false) }
        var add by rememberSaveable { mutableStateOf(false) }
        var editProfile by rememberSaveable { mutableStateOf(false) }
        var delete by remember { mutableStateOf<Reading?>(null) }
        var inspectMetric by remember { mutableStateOf<MetricInsight?>(null) }
        var inspectReading by remember { mutableStateOf<Reading?>(null) }
        var weekOffset by rememberSaveable { mutableIntStateOf(0) }
        var today by remember { mutableStateOf(LocalDate.now()) }
        var reminder by remember { mutableStateOf(WeighInReminder.load(context)) }
        // Bumped each time the app comes to the foreground: widgets and gauges replay their entrance.
        var entrance by remember { mutableIntStateOf(0) }

        // The reminder notification asks to open the Scale tab.
        LaunchedEffect(openScaleRequest) {
            if (openScaleRequest > 0) { settingsOpen = false; tab = GravTab.Scale }
        }

        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_START) entrance++
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) today = LocalDate.now()
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }

        // Back: Settings closes; other tabs return to Home; on Home a second press within 2 s exits.
        var lastBackAt by remember { mutableLongStateOf(0L) }
        val exitHint = stringResource(R.string.back_exit)
        BackHandler {
            when {
                settingsOpen -> settingsOpen = false
                tab != GravTab.Home -> tab = GravTab.Home
                else -> {
                    val now = System.currentTimeMillis()
                    if (now - lastBackAt < 2000) (context as? Activity)?.finish()
                    else {
                        lastBackAt = now
                        Toast.makeText(context, exitHint, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        val backdrop = rememberGlassBackdrop()
        val liquidBackdrop = rememberLayerBackdrop()
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val padding = PaddingValues(top = top + 8.dp, bottom = navBottom + 108.dp)
        // null = Settings (opened from Home's gear), otherwise the selected tab.
        val screen: GravTab? = if (settingsOpen) null else tab

        CompositionLocalProvider(LocalGlassBackdrop provides backdrop, LocalEntrance provides entrance) {
            Box(Modifier.fillMaxSize().background(c.bg)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .layerBackdrop(liquidBackdrop)
                        .glassSource(backdrop)
                        .background(c.bg),
                ) {
                    if (loading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = c.primary.accent, strokeWidth = 3.dp)
                        }
                    } else {
                        AnimatedContent(
                            targetState = screen,
                            transitionSpec = {
                                if (reduced) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                                else (fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.78f, stiffness = 360f), initialScale = 0.96f)) togetherWith
                                    (fadeOut(tween(120)) + scaleOut(targetScale = 1.02f))
                            },
                            label = "tab",
                        ) { t ->
                            when (t) {
                                null -> SettingsPage(
                                    profile = profile,
                                    reminder = reminder,
                                    padding = padding,
                                    onBack = { settingsOpen = false },
                                    onEditProfile = { editProfile = true },
                                    onReminder = { updated ->
                                        WeighInReminder.save(context, updated)
                                        reminder = updated
                                    },
                                )
                                GravTab.Home -> HomePage(
                                    readings = readings,
                                    profile = profile,
                                    today = today,
                                    weekOffset = weekOffset,
                                    reminder = reminder,
                                    padding = padding,
                                    onPrev = { weekOffset-- },
                                    onNext = { if (weekOffset < 0) weekOffset++ },
                                    onProfile = { editProfile = true },
                                    onSettings = { settingsOpen = true },
                                    onOpenScale = { tab = GravTab.Scale },
                                    onInspectMetric = { inspectMetric = it },
                                )
                                GravTab.Scale -> ScaleScreen(
                                    readings = readings,
                                    profile = profile,
                                    contentPadding = padding,
                                    onSave = { kg, ts, imp, onInserted -> onAdd(kg, ts, "Xiaomi", imp, onInserted) },
                                    onAttachImpedance = onAttachImpedance,
                                    onUndo = { ts ->
                                        readings.firstOrNull { it.timestamp == ts && it.source == "Xiaomi" }?.let { onDelete(it.id) }
                                    },
                                    onManual = { add = true },
                                )
                                GravTab.History -> HistoryPage(
                                    readings = readings,
                                    profile = profile,
                                    today = today,
                                    saving = saving,
                                    padding = padding,
                                    onAdd = { add = true },
                                    onInspect = { inspectReading = it },
                                    onDelete = { delete = it },
                                )
                                GravTab.Daily -> com.grav.app.daily.DailyPage(today, padding)
                            }
                        }
                    }
                }
                // Keep the exact Liquid Glass nav bar + edge blur unchanged.
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(top + 20.dp).edgeBlur(fromTop = true, scrimColor = c.bg, scrimAlpha = 0.72f))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(navBottom + 92.dp).edgeBlur(fromTop = false, scrimColor = c.bg, scrimAlpha = 0.85f))
                GravNavBar(tab, { settingsOpen = false; tab = it }, liquidBackdrop, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
            }
        }

        if (add) {
            AddReadingDialog(
                saving = saving,
                onDismiss = { add = false },
                onSave = { kg, ts, imp ->
                    onAdd(kg, ts, "Manual", imp, null)
                    add = false
                },
            )
        }

        if (editProfile) {
            ProfileDialog(
                profile = profile,
                onDismiss = { editProfile = false },
                onSave = { updated ->
                    onProfile(updated)
                    editProfile = false
                },
            )
        }

        inspectMetric?.let { insight ->
            MetricDetailBottomSheet(insight = insight, onDismiss = { inspectMetric = null })
        }

        inspectReading?.let { reading ->
            ReadingBreakdownSheet(
                reading = reading,
                profile = profile,
                onDismiss = { inspectReading = null },
                onInspectMetric = { m -> inspectReading = null; inspectMetric = m },
            )
        }

        delete?.let { r ->
            AlertDialog(
                onDismissRequest = { delete = null },
                shape = RoundedCornerShape(28.dp),
                title = { Text("Delete this weigh-in?", fontWeight = FontWeight.SemiBold) },
                text = {
                    Text("${kg1(r.kg)} kg on ${r.date().format(dayFormat)} will be removed from this device. Your weekly averages and trends will update.")
                },
                confirmButton = {
                    TextButton(onClick = { onDelete(r.id); delete = null }) {
                        Text("Delete", color = c.danger, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { delete = null }) { Text("Keep reading", color = c.ink) }
                },
            )
        }

        error?.let {
            AlertDialog(
                onDismissRequest = onDismissError,
                shape = RoundedCornerShape(28.dp),
                title = { Text("Couldn't complete that", fontWeight = FontWeight.SemiBold) },
                text = { Text(it) },
                confirmButton = { TextButton(onClick = onDismissError) { Text("OK", color = c.ink) } },
            )
        }
    }
}

// ---------------- Shared Page Header ----------------

/** Reference-style header: a small uppercase eyebrow over a light, tight title. */
@Composable
internal fun PageTitle(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    val c = LocalGrav.current
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            subtitle?.let { WidgetLabel(it, c.muted) }
            Text(title, style = MaterialTheme.typography.headlineLarge, color = c.ink)
        }
        trailing?.invoke()
    }
}

@Composable
internal fun SectionLabel(text: String, trailing: String? = null) {
    val c = LocalGrav.current
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        WidgetLabel(text, c.muted, Modifier.weight(1f))
        trailing?.let { WidgetLabel(it, c.muted) }
    }
}

// ---------------- Home ----------------

@Composable
private fun HomePage(
    readings: List<Reading>,
    profile: UserProfile,
    today: LocalDate,
    weekOffset: Int,
    reminder: ReminderSettings,
    padding: PaddingValues,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onProfile: () -> Unit,
    onSettings: () -> Unit,
    onOpenScale: () -> Unit,
    onInspectMetric: (MetricInsight) -> Unit,
) {
    val c = LocalGrav.current
    val selected = weekStart(today).plusWeeks(weekOffset.toLong())
    val weekly = weeklyProgress(readings, selected)
    val daily = remember(readings) { dailyAverages(readings) }
    val latest = readings.maxByOrNull { it.timestamp }
    val first = readings.minByOrNull { it.timestamp }
    val latestBiaReading = remember(readings) { readings.filter { it.impedance != null }.maxByOrNull { it.timestamp } }
    val composition = remember(latestBiaReading, profile, today) {
        latestBiaReading?.let { r -> r.impedance?.let { imp -> computeBodyComposition(r.kg, imp, profile, today) } }
    }
    val basicBmi = remember(latest, profile) {
        latest?.let { computeBasicBmi(it.kg, profile) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle(
            title = if (profile.name.isBlank()) stringResource(R.string.home_title) else stringResource(R.string.home_hello, profile.name),
            subtitle = today.format(DateTimeFormatter.ofPattern("EEEE d MMMM")),
        ) {
            RoundButton(ImageVector.vectorResource(R.drawable.ic_grav_profile), "Profile and settings", onSettings, size = 44.dp)
        }

        val logged = daily.keys
            .filter { !it.isBefore(selected) && it.isBefore(selected.plusWeeks(1)) }
            .map { ChronoUnit.DAYS.between(selected, it).toInt() }
            .toSet()
        WeekDialHero(weekly, logged, today, weekOffset, onPrev, onNext)

        val daysSince = latest?.let { ChronoUnit.DAYS.between(it.date(), today).toInt() }
        if (daysSince == null || daysSince >= 7) {
            WeighInDueCard(daysSince, reminder, onOpenScale)
        }

        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LatestTile(latest, daily, Modifier.weight(1f).fillMaxHeight())
            GoalTile(first?.kg, latest?.kg, profile.goalKg, Modifier.weight(1f).fillMaxHeight(), onProfile)
        }

        // -------- Body Composition Suite (Xiaomi Scale 2 Sensors) --------
        SectionLabel("Body composition", "Xiaomi Scale 2")

        when {
            composition != null -> {
                BodyCompositionSummaryCard(composition)

                val gridRows = listOf(
                    (MetricId.BodyFat to false) to (MetricId.SkeletalMuscle to false),
                    (MetricId.BodyWater to true) to (MetricId.Bmi to false),
                    (MetricId.VisceralFat to false) to (MetricId.Bmr to false),
                    (MetricId.BoneMass to false) to (MetricId.Protein to true),
                    (MetricId.LeanMass to false) to (MetricId.MetabolicAge to false),
                    (MetricId.IdealWeight to false) to (MetricId.Impedance to false),
                )
                gridRows.forEach { (left, right) ->
                    val leftInsight = composition.insights[left.first]
                    val rightInsight = composition.insights[right.first]
                    if (leftInsight != null && rightInsight != null) {
                        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            BodyMetricTile(
                                insight = leftInsight,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                useWavyBar = left.second,
                                onClick = { onInspectMetric(leftInsight) },
                            )
                            BodyMetricTile(
                                insight = rightInsight,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                useWavyBar = right.second,
                                onClick = { onInspectMetric(rightInsight) },
                            )
                        }
                    }
                }
            }

            latestBiaReading != null && !profile.hasBiaBiometrics -> {
                GuidanceCalloutCard(
                    icon = Icons.Rounded.AccessibilityNew,
                    eyebrow = "BIA sensor ready · ${latestBiaReading.impedance} Ω",
                    title = "Complete your body profile",
                    body = "Your scale already captured ${latestBiaReading.impedance} Ω bioelectrical impedance. Add your height, birth year, and biological sex to unlock Body Fat, Skeletal Muscle, Water, Visceral Fat, Bone Mass, Protein, BMR, and Body Score.",
                    actionLabel = "Complete profile",
                    tone = c.muscle,
                    onAction = onProfile,
                )
            }

            else -> {
                if (basicBmi != null) {
                    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BodyMetricTile(
                            insight = basicBmi.bmiInsight,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = { onInspectMetric(basicBmi.bmiInsight) },
                        )
                        BodyMetricTile(
                            insight = basicBmi.idealWeightInsight,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = { onInspectMetric(basicBmi.idealWeightInsight) },
                        )
                    }
                }
                if (!profile.hasBiaBiometrics) {
                    GuidanceCalloutCard(
                        icon = Icons.Rounded.MonitorHeart,
                        eyebrow = "Unlock 13 scale metrics",
                        title = "Set up your body profile",
                        body = "Add your height, birth year, and sex so GRAV can compute BMI, Body Fat %, Skeletal Muscle, Body Water, Visceral Fat, BMR, Bone Mass, Protein, and Body Score from your Xiaomi Scale 2.",
                        actionLabel = "Set up profile",
                        tone = c.primary,
                        onAction = onProfile,
                    )
                } else {
                    GuidanceCalloutCard(
                        icon = Icons.Rounded.Sensors,
                        eyebrow = "Xiaomi Scale 2 BIA sensors",
                        title = "Step barefoot to scan body composition",
                        body = "Open the Scale tab and stand barefoot on the four metal pads until the reading locks. GRAV will capture both weight and 50 kHz impedance to compute all 13 body metrics.",
                        actionLabel = "Open Scale tab",
                        tone = c.water,
                        onAction = onOpenScale,
                    )
                }
            }
        }
    }
}

/**
 * Watch-face week hero: an outer ring of 7 day segments (weighed days light up in a sky→indigo gradient,
 * today is marked), an inner arc for how far through the week we are, and the weekly change in the middle.
 */
@Composable
private fun WeekDialHero(
    weekly: WeeklyProgress,
    logged: Set<Int>,
    today: LocalDate,
    offset: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val c = LocalGrav.current
    val sp = c.spectrum
    val loss = weekly.lostKg
    val isCurrent = offset == 0
    val todayIndex = if (isCurrent) ChronoUnit.DAYS.between(weekly.start, today).toInt() else -1
    val elapsed = if (isCurrent) (todayIndex + 1).toFloat() / 7f else 1f
    val (label, labelColor) = when {
        loss == null -> "WEEKLY CHANGE" to c.muted
        abs(loss) < 0.05 -> "STEADY" to sp.sky
        loss > 0 -> "KG LOST" to sp.limeInk
        else -> "KG GAINED" to sp.coral
    }
    val value = when {
        loss == null -> "--.-"
        abs(loss) < 0.05 -> "0.0"
        else -> kg1(abs(loss))
    }
    val initials = (0..6).map { weekly.start.plusDays(it.toLong()).dayOfWeek.getDisplayName(JTextStyle.NARROW, Locale.getDefault()) }
    val segments = (0..6).map { i ->
        when {
            i in logged -> listOf(sp.sky, sp.blue)
            i == todayIndex -> listOf(sp.indigo.copy(alpha = 0.35f), sp.indigo.copy(alpha = 0.35f))
            else -> null
        }
    }

    Widget(cornerRadius = 36.dp, padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (offset) { 0 -> stringResource(R.string.week_this); -1 -> stringResource(R.string.week_last); else -> stringResource(R.string.week_other) },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = c.ink,
                modifier = Modifier.weight(1f),
            )
            if (isCurrent) {
                SignalDot(color = sp.indigo)
                Spacer(Modifier.width(6.dp))
                WidgetLabel(stringResource(R.string.so_far), sp.indigo)
            }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(1f).padding(10.dp), contentAlignment = Alignment.Center) {
            SegmentRing(
                segments = segments,
                stroke = 22.dp,
                labels = initials,
                labelColors = (0..6).map { if (it in logged) Color.White else c.muted },
                highlight = todayIndex,
                modifier = Modifier.fillMaxSize(),
            )
            ArcGauge(
                progress = elapsed,
                colors = listOf(sp.indigo, sp.violet),
                stroke = 14.dp,
                ticks = 7,
                modifier = Modifier.fillMaxSize().padding(34.dp),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                WidgetLabel(label, labelColor)
                Spacer(Modifier.height(4.dp))
                AnimatedContent(value, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "heroValue") { v ->
                    Row(verticalAlignment = Alignment.Bottom) {
                        GaugeNumber(v, size = 56.sp)
                        Text("kg", color = c.muted, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 3.dp, bottom = 10.dp))
                    }
                }
                Text(
                    weekly.average?.let { "avg ${kg1(it)} kg" } ?: "no weigh-ins yet",
                    color = c.ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    style = Tabular,
                )
                Text("${weekly.count} weigh-in${if (weekly.count == 1) "" else "s"}", color = sp.sky, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Rounded.ChevronLeft, stringResource(R.string.week_prev), onPrev)
            Text(
                "${weekly.start.format(dayFormat)} – ${weekly.start.plusDays(6).format(dayFormat)}",
                color = c.ink,
                fontSize = 14.sp,
                style = Tabular,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            RoundButton(Icons.Rounded.ChevronRight, stringResource(R.string.week_next), onNext, filled = !isCurrent, enabled = !isCurrent)
        }
    }
}

@Composable
private fun WeighInDueCard(daysSince: Int?, reminder: ReminderSettings, onOpenScale: () -> Unit) {
    val c = LocalGrav.current
    Widget(cornerRadius = 30.dp, onClick = onOpenScale) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SignalDot()
                    Spacer(Modifier.width(6.dp))
                    WidgetLabel("Weigh-in due", c.primary.accent)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (daysSince == null) "Take your first weigh-in" else "It's been $daysSince days",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.ink,
                )
                Text(
                    if (reminder.enabled) "Weekly reminder · ${reminder.day.getDisplayName(JTextStyle.FULL, Locale.getDefault())} ${"%02d:%02d".format(reminder.hour, reminder.minute)}"
                    else "Turn on the weekly reminder in Settings",
                    color = c.muted,
                    fontSize = 12.sp,
                )
            }
            RoundButton(Icons.Rounded.MonitorWeight, stringResource(R.string.nav_scale), onOpenScale, filled = true, size = 52.dp)
        }
    }
}

@Composable
private fun LatestTile(latest: Reading?, daily: Map<LocalDate, Double>, modifier: Modifier) {
    val c = LocalGrav.current
    val sp = c.spectrum
    val end = latest?.date() ?: LocalDate.now()
    val window = (13 downTo 0).map { end.minusDays(it.toLong()) }
    val values = window.mapNotNull { daily[it] }
    val lo = values.minOrNull() ?: 0.0
    val hi = values.maxOrNull() ?: 0.0
    Widget(modifier, cornerRadius = 30.dp) {
        WidgetLabel(stringResource(R.string.widget_latest), sp.sky)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            GaugeNumber(latest?.let { kg1(it.kg) } ?: "--.-", size = 36.sp)
            Text("kg", color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 3.dp, bottom = 6.dp))
        }
        Text(latest?.date()?.format(dayFormat) ?: "No readings", color = c.muted, fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        // 14-day mini bars: height follows weight within the window, gradient sky→indigo; empty days are dots.
        Row(
            Modifier.fillMaxWidth().height(44.dp).padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            window.forEach { d ->
                val v = daily[d]
                val f = if (v == null) 0f else if (hi - lo < 0.05) 0.6f else (0.3f + 0.7f * ((v - lo) / (hi - lo))).toFloat()
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(if (v == null) 0.14f else f)
                        .background(
                            if (v == null) SolidColor(c.faint) else Brush.verticalGradient(listOf(sp.sky, sp.indigo)),
                            CircleShape,
                        )
                )
            }
        }
    }
}

@Composable
private fun GoalTile(first: Double?, latest: Double?, goal: Double?, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalGrav.current
    val sp = c.spectrum
    val fraction = if (first != null && latest != null && goal != null && abs(first - goal) > 0.01) {
        ((first - latest) / (first - goal)).toFloat().coerceIn(0f, 1f)
    } else 0f
    Widget(modifier, cornerRadius = 30.dp, onClick = onClick) {
        WidgetLabel(stringResource(R.string.widget_goal), sp.limeInk)
        Box(Modifier.fillMaxWidth().aspectRatio(1f).padding(top = 8.dp), contentAlignment = Alignment.Center) {
            ArcGauge(progress = fraction, colors = listOf(sp.teal, sp.lime), stroke = 12.dp, modifier = Modifier.fillMaxSize())
            if (goal == null) {
                Text(stringResource(R.string.set_goal), color = sp.limeInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GaugeNumber("${(fraction * 100).toInt()}%", size = 28.sp)
                    Text("to ${kg1(goal)} kg", color = c.muted, fontSize = 11.sp)
                }
            }
        }
    }
}

// ---------------- Settings (essentials only) ----------------

@Composable
private fun SettingsPage(
    profile: UserProfile,
    reminder: ReminderSettings,
    padding: PaddingValues,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onReminder: (ReminderSettings) -> Unit,
) {
    val c = LocalGrav.current
    val context = LocalContext.current
    val scalePrefs = remember { context.getSharedPreferences("scale", Context.MODE_PRIVATE) }
    var savedScaleAddress by remember { mutableStateOf(scalePrefs.getString("address", null)) }
    var notifyDenied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifyDenied = !granted
        onReminder(reminder.copy(enabled = granted))
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, size = 44.dp)
        }
        PageTitle(stringResource(R.string.nav_settings), "GRAV ${BuildConfig.VERSION_NAME}")

        // Profile
        Widget(cornerRadius = 30.dp, onClick = onEditProfile) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(c.ink, CircleShape), contentAlignment = Alignment.Center) {
                    if (profile.name.isBlank()) Icon(ImageVector.vectorResource(R.drawable.ic_grav_profile), null, tint = c.bg, modifier = Modifier.size(24.dp))
                    else Text(profile.name.first().uppercase(), color = c.bg, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(profile.name.ifBlank { "Your profile" }, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = c.ink)
                    val summary = buildList {
                        profile.goalKg?.let { add("Goal ${kg1(it)} kg") }
                        profile.heightCm?.let { add("${it.toInt()} cm") }
                        profile.age()?.let { add("$it yrs") }
                        profile.sex?.let { add(it.label) }
                    }.joinToString(" · ")
                    Text(summary.ifBlank { "Goal, height, age and sex" }, fontSize = 12.sp, color = c.muted)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = c.muted)
            }
        }

        // Weekly reminder
        Widget(cornerRadius = 30.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Weekly weigh-in reminder", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = c.ink)
                    Text(
                        when {
                            notifyDenied -> "Notifications are blocked for GRAV"
                            reminder.enabled -> "Every ${reminder.day.getDisplayName(JTextStyle.FULL, Locale.getDefault())} at ${"%02d:%02d".format(reminder.hour, reminder.minute)}"
                            else -> "Off"
                        },
                        fontSize = 12.sp,
                        color = if (notifyDenied) c.danger else c.muted,
                    )
                }
                Switch(
                    checked = reminder.enabled,
                    onCheckedChange = { on ->
                        if (on && Build.VERSION.SDK_INT >= 33 && !WeighInReminder.canNotify(context)) {
                            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            notifyDenied = false
                            onReminder(reminder.copy(enabled = on))
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = c.primary.accent,
                        checkedThumbColor = Color.White,
                        uncheckedTrackColor = c.cardTonal,
                        uncheckedThumbColor = c.muted,
                        uncheckedBorderColor = c.faint,
                    ),
                )
            }
            if (reminder.enabled) {
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    DayOfWeek.entries.forEach { d ->
                        val on = d == reminder.day
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(if (on) c.ink else c.cardTonal)
                                .clickable { onReminder(reminder.copy(day = d)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                d.getDisplayName(JTextStyle.NARROW, Locale.getDefault()),
                                color = if (on) c.bg else c.ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    onClick = {
                        TimePickerDialog(context, { _, h, m -> onReminder(reminder.copy(hour = h, minute = m)) }, reminder.hour, reminder.minute, true).show()
                    },
                    shape = CircleShape,
                    color = c.cardTonal,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, null, tint = c.ink, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Time", color = c.ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        GaugeNumber("%02d:%02d".format(reminder.hour, reminder.minute), size = 22.sp)
                    }
                }
            }
        }

        // Scale
        if (savedScaleAddress != null) {
            Widget(cornerRadius = 30.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Xiaomi Scale 2", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = c.ink)
                        Text("Paired ··${savedScaleAddress?.takeLast(5)}", fontSize = 12.sp, color = c.muted)
                    }
                    TextButton(onClick = {
                        scalePrefs.edit { remove("address") }
                        savedScaleAddress = null
                    }) { Text("Forget", color = c.danger, fontWeight = FontWeight.Medium) }
                }
            }
        }

        UpdateCard()

        Text(
            "Kilograms · weeks start Monday · everything stays on this device",
            color = c.muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}


@Composable
internal fun MiniChip(text: String, tone: ExpressiveTone) {
    Text(
        text,
        color = tone.accent,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        style = Tabular,
        modifier = Modifier
            .background(tone.container, CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

// ---------------- History Reading Breakdown Sheet ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReadingBreakdownSheet(
    reading: Reading,
    profile: UserProfile,
    onDismiss: () -> Unit,
    onInspectMetric: (MetricInsight) -> Unit,
) {
    val c = LocalGrav.current
    val comp = remember(reading, profile) {
        reading.impedance?.let { computeBodyComposition(reading.kg, it, profile, reading.date()) }
    }
    val basic = remember(reading, profile) { computeBasicBmi(reading.kg, profile) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        contentColor = c.ink,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    WidgetLabel(
                        Instant.ofEpochMilli(reading.timestamp).atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("EEEE d MMM · HH:mm")),
                        c.primary.accent,
                    )
                    ValueText(kg2(reading.kg), "KG", size = 40.sp)
                }
                if (comp != null) {
                    Box(
                        Modifier.size(64.dp).clip(scallopedShape(10, 0.08f)).background(c.vitality.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${comp.bodyScore}", color = c.onAccent, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, style = Tabular)
                            Text("SCORE", color = c.onAccent.copy(alpha = 0.85f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (comp != null) {
                Text("Body type: ${comp.bodyType} · Impedance: ${comp.impedanceOhms} Ω", color = c.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                comp.insights.values.forEach { insight ->
                    val tone = c.forCategory(insight.id.category)
                    Surface(
                        onClick = { onInspectMetric(insight) },
                        shape = RoundedCornerShape(18.dp),
                        color = c.cardTonal,
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(metricIcon(insight.id), null, tint = tone.accent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(insight.id.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.ink)
                                Text(insight.secondaryText, fontSize = 12.sp, color = c.muted)
                            }
                            Text(
                                "${insight.formattedValue} ${insight.id.unit}".trim(),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                style = Tabular,
                                color = tone.accent,
                            )
                        }
                    }
                }
            } else if (basic != null) {
                Surface(shape = RoundedCornerShape(18.dp), color = c.cardTonal) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("BMI", color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(basic.bmiInsight.formattedValue, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, style = Tabular)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Ideal weight", color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("${kg1(basic.idealWeightKg)} kg", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, style = Tabular)
                        }
                    }
                }
                Text("This weigh-in did not include BIA impedance data.", color = c.muted, fontSize = 13.sp)
            } else {
                Text("Add your height, age, and sex in Settings to view BMI and body composition metrics.", color = c.muted, fontSize = 13.sp)
            }
        }
    }
}

// ---------------- Dialogs ----------------

@Composable
private fun AddReadingDialog(
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (Double, Long, Int?) -> Unit,
) {
    val c = LocalGrav.current
    var value by rememberSaveable { mutableStateOf("") }
    var impValue by rememberSaveable { mutableStateOf("") }
    var dateString by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val date = LocalDate.parse(dateString)
    val context = LocalContext.current
    val kg = value.replace(',', '.').toDoubleOrNull()
    val validKg = kg != null && validWeight(kg)
    val imp = impValue.trim().toIntOrNull()
    val validImp = impValue.isBlank() || (imp != null && validImpedance(imp))

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(30.dp),
        title = { Text("Add a weigh-in", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Weight (kg)") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = value.isNotEmpty() && !validKg,
                    supportingText = {
                        Text(if (value.isNotEmpty() && !validKg) "Enter a weight between 5 and 300 kg" else "Stored on this device only")
                    },
                )
                OutlinedTextField(
                    value = impValue,
                    onValueChange = { impValue = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("BIA impedance Ω (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = !validImp,
                    supportingText = {
                        Text(if (!validImp) "Typical Xiaomi Scale 2 range: 100–1500 Ω" else "Leave empty for weight only")
                    },
                )
                FilledTonalButton(
                    onClick = {
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> dateString = LocalDate.of(y, m + 1, d).toString() },
                            date.year,
                            date.monthValue - 1,
                            date.dayOfMonth,
                        ).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = c.cardTonal, contentColor = c.ink),
                ) {
                    Icon(Icons.Outlined.CalendarMonth, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)), fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = validKg && validImp && !saving,
                shape = CircleShape,
                onClick = {
                    val ts = if (date == LocalDate.now()) System.currentTimeMillis()
                    else date.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    onSave(kg!!, ts, imp)
                },
            ) { Text("Save weigh-in", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun ProfileDialog(
    profile: UserProfile,
    onDismiss: () -> Unit,
    onSave: (UserProfile) -> Unit,
) {
    var inputName by rememberSaveable { mutableStateOf(profile.name) }
    var inputGoal by rememberSaveable { mutableStateOf(profile.goalKg?.let { kg1(it) }.orEmpty()) }
    var inputHeight by rememberSaveable { mutableStateOf(profile.heightCm?.toInt()?.toString().orEmpty()) }
    var inputBirthYear by rememberSaveable { mutableStateOf(profile.birthYear?.toString().orEmpty()) }
    var inputSex by rememberSaveable { mutableStateOf(profile.sex) }

    val parsedGoal = inputGoal.replace(',', '.').toDoubleOrNull()
    val validGoal = inputGoal.isBlank() || parsedGoal?.let(::validWeight) == true
    val parsedHeight = inputHeight.replace(',', '.').toDoubleOrNull()
    val validHeight = inputHeight.isBlank() || parsedHeight?.let(::validHeightCm) == true
    val parsedBirthYear = inputBirthYear.trim().toIntOrNull()
    val validYear = inputBirthYear.isBlank() || parsedBirthYear?.let { validBirthYear(it) } == true
    val allValid = validGoal && validHeight && validYear

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(30.dp),
        title = { Text("Body profile", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = inputName,
                    onValueChange = { inputName = it.take(40) },
                    label = { Text("Name (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = inputGoal,
                    onValueChange = { inputGoal = it },
                    label = { Text("Goal weight (kg)") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = !validGoal,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = inputHeight,
                        onValueChange = { inputHeight = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) },
                        label = { Text("Height (cm)") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = !validHeight,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = inputBirthYear,
                        onValueChange = { inputBirthYear = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("Birth year") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = !validYear,
                        modifier = Modifier.weight(1f),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Biological sex (for Xiaomi BIA equations)",
                        color = LocalGrav.current.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        BiologicalSex.entries.forEachIndexed { idx, sex ->
                            SegmentedButton(
                                selected = inputSex == sex,
                                onClick = { inputSex = sex },
                                shape = SegmentedButtonDefaults.itemShape(idx, BiologicalSex.entries.size),
                                label = { Text(sex.label, fontWeight = FontWeight.Bold) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        UserProfile(
                            name = inputName.trim(),
                            goalKg = parsedGoal,
                            heightCm = parsedHeight,
                            birthYear = parsedBirthYear,
                            sex = inputSex,
                        ),
                    )
                },
                enabled = allValid,
                shape = CircleShape,
            ) { Text("Save profile", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
