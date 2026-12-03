package com.grav.app

import android.app.Activity
import android.app.DatePickerDialog
import android.content.Context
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.*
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
fun GravApp(
    readings: List<Reading>,
    loading: Boolean,
    saving: Boolean,
    error: String?,
    profile: UserProfile,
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
        var add by rememberSaveable { mutableStateOf(false) }
        var editProfile by rememberSaveable { mutableStateOf(false) }
        var delete by remember { mutableStateOf<Reading?>(null) }
        var inspectMetric by remember { mutableStateOf<MetricInsight?>(null) }
        var inspectReading by remember { mutableStateOf<Reading?>(null) }
        var weekOffset by rememberSaveable { mutableIntStateOf(0) }
        var today by remember { mutableStateOf(LocalDate.now()) }

        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) today = LocalDate.now()
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }

        // Back: other tabs return to Home; on Home a second press within 2 s exits.
        var lastBackAt by remember { mutableLongStateOf(0L) }
        val exitHint = stringResource(R.string.back_exit)
        BackHandler {
            if (tab != GravTab.Home) tab = GravTab.Home
            else {
                val now = System.currentTimeMillis()
                if (now - lastBackAt < 2000) (context as? Activity)?.finish()
                else {
                    lastBackAt = now
                    Toast.makeText(context, exitHint, Toast.LENGTH_SHORT).show()
                }
            }
        }

        val backdrop = rememberGlassBackdrop()
        val liquidBackdrop = rememberLayerBackdrop()
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val padding = PaddingValues(top = top + 8.dp, bottom = navBottom + 108.dp)

        CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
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
                            targetState = tab,
                            transitionSpec = {
                                if (reduced) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                                else (fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.78f, stiffness = 360f), initialScale = 0.96f)) togetherWith
                                    (fadeOut(tween(120)) + scaleOut(targetScale = 1.02f))
                            },
                            label = "tab",
                        ) { t ->
                            when (t) {
                                GravTab.Home -> HomePage(
                                    readings = readings,
                                    profile = profile,
                                    today = today,
                                    weekOffset = weekOffset,
                                    padding = padding,
                                    onPrev = { weekOffset-- },
                                    onNext = { if (weekOffset < 0) weekOffset++ },
                                    onProfile = { editProfile = true },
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
                                GravTab.Progress -> ProgressPage(
                                    readings = readings,
                                    profile = profile,
                                    today = today,
                                    padding = padding,
                                )
                                GravTab.History -> HistoryPage(
                                    readings = readings,
                                    profile = profile,
                                    saving = saving,
                                    padding = padding,
                                    onAdd = { add = true },
                                    onInspect = { inspectReading = it },
                                    onDelete = { delete = it },
                                )
                                GravTab.Settings -> SettingsPage(
                                    profile = profile,
                                    padding = padding,
                                    onEditProfile = { editProfile = true },
                                )
                            }
                        }
                    }
                }
                // Keep the exact Liquid Glass nav bar + edge blur unchanged.
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(top + 20.dp).edgeBlur(fromTop = true, scrimColor = c.bg, scrimAlpha = 0.72f))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(navBottom + 92.dp).edgeBlur(fromTop = false, scrimColor = c.bg, scrimAlpha = 0.85f))
                GravNavBar(tab, { tab = it }, liquidBackdrop, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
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
                title = { Text("Delete this weigh-in?", fontWeight = FontWeight.Bold) },
                text = {
                    Text("${kg1(r.kg)} kg on ${r.date().format(dayFormat)} will be removed from this device. Your weekly averages and trends will update.")
                },
                confirmButton = {
                    TextButton(onClick = { onDelete(r.id); delete = null }) {
                        Text("Delete", color = c.danger, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { delete = null }) { Text("Keep reading") }
                },
            )
        }

        error?.let {
            AlertDialog(
                onDismissRequest = onDismissError,
                shape = RoundedCornerShape(28.dp),
                title = { Text("Couldn't complete that", fontWeight = FontWeight.Bold) },
                text = { Text(it) },
                confirmButton = { TextButton(onClick = onDismissError) { Text("OK") } },
            )
        }
    }
}

// ---------------- Shared Page Header ----------------

@Composable
private fun PageTitle(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    val c = LocalGrav.current
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, color = c.ink)
            subtitle?.let { Text(it, color = c.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
        }
        trailing?.invoke()
    }
}

// ---------------- Home Page (Google Health × M3 Expressive) ----------------

@Composable
private fun HomePage(
    readings: List<Reading>,
    profile: UserProfile,
    today: LocalDate,
    weekOffset: Int,
    padding: PaddingValues,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onProfile: () -> Unit,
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
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PageTitle(
            title = if (profile.name.isBlank()) stringResource(R.string.home_title) else stringResource(R.string.home_hello, profile.name),
            subtitle = today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
        ) {
            Surface(
                onClick = onProfile,
                shape = cloverShape(),
                color = c.primary.container,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (profile.name.isBlank()) {
                        Icon(Icons.Rounded.Person, stringResource(R.string.edit_profile), tint = c.primary.accent)
                    } else {
                        Text(
                            profile.name.first().uppercase(),
                            color = c.primary.onContainer,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }

        WeeklyChangeWidget(weekly, daily, weekOffset, composition, onPrev, onNext)

        val logged = daily.keys
            .filter { !it.isBefore(selected) && it.isBefore(selected.plusWeeks(1)) }
            .map { java.time.temporal.ChronoUnit.DAYS.between(selected, it).toInt() }
            .toSet()

        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WeighInsWidget(selected, today, logged, Modifier.weight(1f).fillMaxHeight())
            GoalWidget(first?.kg, latest?.kg, profile.goalKg, Modifier.weight(1f).fillMaxHeight(), onProfile)
        }

        val window = latest?.let { l ->
            val end = l.date()
            daily.filterKeys { !it.isBefore(end.minusDays(27)) && !it.isAfter(end) }.values + l.kg
        }
        LatestWidget(latest, window?.min(), window?.max())

        // -------- Body Composition Suite (Xiaomi Scale 2 Sensors) --------
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Body composition", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = c.ink, modifier = Modifier.weight(1f))
            Text("Xiaomi Scale 2", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.muted)
        }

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

// ---------------- Progress Page (Multi-metric Google Health Trends) ----------------

private enum class TrendMetric(val label: String, val unit: String, val category: MetricCategory) {
    Weight("Weight", "KG", MetricCategory.Weight),
    BodyFat("Body Fat", "%", MetricCategory.Fat),
    Muscle("Muscle", "KG", MetricCategory.Muscle),
    Water("Water", "%", MetricCategory.Water),
    Bmi("BMI", "", MetricCategory.Vitality),
}

@Composable
private fun ProgressPage(readings: List<Reading>, profile: UserProfile, today: LocalDate, padding: PaddingValues) {
    val c = LocalGrav.current
    var selectedMetric by rememberSaveable { mutableStateOf(TrendMetric.Weight) }
    val weeks = (5 downTo 0).map { weeklyProgress(readings, weekStart(today).minusWeeks(it.toLong())) }

    val dailySeries = remember(readings, profile, selectedMetric, today) {
        when (selectedMetric) {
            TrendMetric.Weight -> dailyAverages(readings)
            TrendMetric.Bmi -> readings.groupBy { it.date() }.mapNotNull { (d, rows) ->
                computeBasicBmi(rows.map { it.kg }.average(), profile)?.let { d to it.bmi }
            }.toMap()
            else -> readings.filter { it.impedance != null }.groupBy { it.date() }.mapNotNull { (d, rows) ->
                val vals = rows.mapNotNull { r ->
                    r.impedance?.let { imp -> computeBodyComposition(r.kg, imp, profile, today) }?.let { comp ->
                        when (selectedMetric) {
                            TrendMetric.BodyFat -> comp.bodyFatPct
                            TrendMetric.Muscle -> comp.skeletalMuscleKg
                            TrendMetric.Water -> comp.bodyWaterPct
                            else -> comp.weightKg
                        }
                    }
                }
                vals.takeIf { it.isNotEmpty() }?.let { d to it.average() }
            }.toMap()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PageTitle(stringResource(R.string.nav_progress), stringResource(R.string.progress_subtitle))

        // Google Health-style expressive metric selector chips
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TrendMetric.entries.forEach { metric ->
                val active = metric == selectedMetric
                val tone = c.forCategory(metric.category)
                Surface(
                    onClick = { selectedMetric = metric },
                    shape = CircleShape,
                    color = if (active) tone.accent else c.card,
                    contentColor = if (active) c.onAccent else c.ink,
                ) {
                    Text(
                        metric.label,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        TrendWidget(
            title = selectedMetric.label,
            unit = selectedMetric.unit,
            tone = c.forCategory(selectedMetric.category),
            daily = dailySeries,
            end = today,
        )

        WeeklyBarsWidget(weeks)

        // M3 Expressive grouped Week-by-Week cards
        Text(
            stringResource(R.string.week_by_week).uppercase(),
            color = c.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 6.dp, top = 2.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val totalWeeks = 8
            (0 until totalWeeks).forEach { i ->
                val w = weeklyProgress(readings, weekStart(today).minusWeeks(i.toLong()))
                val l = w.lostKg
                val deltaTone = when {
                    l == null -> null
                    abs(l) < 0.05 -> c.water
                    l > 0 -> c.vitality
                    else -> c.metabolism
                }
                Surface(shape = groupedItemShape(i, totalWeeks), color = c.card, contentColor = c.ink) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (i == 0) "This week so far" else "${w.start.format(dayFormat)} – ${w.start.plusDays(6).format(dayFormat)}",
                                fontWeight = FontWeight.Bold,
                                color = c.ink,
                                fontSize = 15.sp,
                            )
                            Text(
                                "${w.count} weigh-ins · " + (w.average?.let { "avg ${kg1(it)} kg" } ?: "no readings"),
                                color = c.muted,
                                fontSize = 12.sp,
                                style = Tabular,
                            )
                        }
                        if (deltaTone != null && l != null) {
                            StatusPill(
                                text = when {
                                    abs(l) < 0.05 -> "±0.0"
                                    l > 0 -> "−${kg1(l)}"
                                    else -> "+${kg1(abs(l))}"
                                },
                                color = deltaTone.accent,
                                containerColor = deltaTone.container,
                                showDot = false,
                            )
                        } else {
                            Text("—", color = c.muted, fontWeight = FontWeight.Bold, style = Tabular)
                        }
                    }
                }
            }
        }

        Text(
            stringResource(R.string.progress_note),
            color = c.muted,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

// ---------------- History Page (Expressive Grouped Cards + BIA Chips) ----------------

@Composable
private fun HistoryPage(
    readings: List<Reading>,
    profile: UserProfile,
    saving: Boolean,
    padding: PaddingValues,
    onAdd: () -> Unit,
    onInspect: (Reading) -> Unit,
    onDelete: (Reading) -> Unit,
) {
    val c = LocalGrav.current
    val groups = remember(readings) { readings.groupBy { it.date() }.toList() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            PageTitle(
                stringResource(R.string.nav_history),
                "${readings.size} ${if (readings.size == 1) "reading" else "readings"} · stored on this device",
            ) {
                Button(
                    onClick = onAdd,
                    enabled = !saving,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add_weighin), fontWeight = FontWeight.Bold)
                }
            }
        }

        if (readings.isEmpty()) {
            item {
                Widget(containerColor = c.primary.container, contentColor = c.primary.onContainer, cornerRadius = 28.dp) {
                    WidgetLabel(stringResource(R.string.history_empty_label), c.primary.accent)
                    Spacer(Modifier.height(6.dp))
                    Text("Your health timeline starts here.", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.history_empty_body), color = c.primary.onContainer.copy(alpha = 0.8f), fontSize = 14.sp)
                }
            }
        }

        items(groups, key = { it.first.toString() }) { (date, rows) ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)),
                    color = c.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 6.dp, bottom = 4.dp),
                )
                rows.forEachIndexed { i, row ->
                    val comp = remember(row, profile) {
                        row.impedance?.let { computeBodyComposition(row.kg, it, profile, row.date()) }
                    }
                    Surface(
                        shape = groupedItemShape(i, rows.size),
                        color = c.card,
                        contentColor = c.ink,
                        onClick = { onInspect(row) },
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${kg1(row.kg)} kg", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, style = Tabular, color = c.ink)
                                    Text(
                                        Instant.ofEpochMilli(row.timestamp).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")),
                                        color = c.muted,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                val (label, tone) = when (row.source) {
                                    "Xiaomi" -> "Scale 2" to c.water
                                    else -> "Manual" to c.muscle
                                }
                                StatusPill(label, tone.accent, tone.container, showDot = false)
                                Spacer(Modifier.width(4.dp))
                                IconButton(onClick = { onDelete(row) }, enabled = !saving) {
                                    Icon(Icons.Outlined.DeleteOutline, "Delete ${kg1(row.kg)} kg reading", tint = c.muted)
                                }
                            }
                            if (comp != null) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MiniChip("${kg1(comp.bodyFatPct)}% fat", c.fat)
                                    MiniChip("${kg1(comp.skeletalMuscleKg)} kg muscle", c.muscle)
                                    MiniChip("${kg1(comp.bodyWaterPct)}% water", c.water)
                                }
                            } else if (row.impedance != null) {
                                Spacer(Modifier.height(6.dp))
                                MiniChip("BIA ${row.impedance} Ω", c.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniChip(text: String, tone: ExpressiveTone) {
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
private fun ReadingBreakdownSheet(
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

// ---------------- Settings Page (Revamped M3 Expressive — No Demo, No Export) ----------------

@Composable
private fun SettingsPage(
    profile: UserProfile,
    padding: PaddingValues,
    onEditProfile: () -> Unit,
) {
    val c = LocalGrav.current
    val context = LocalContext.current
    val scalePrefs = remember { context.getSharedPreferences("scale", Context.MODE_PRIVATE) }
    var savedScaleAddress by remember { mutableStateOf(scalePrefs.getString("address", null)) }
    var forgotten by remember { mutableStateOf(false) }
    var showBiaGuide by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PageTitle(stringResource(R.string.nav_settings), "Profile, Xiaomi Scale 2 & app")

        // Expressive Profile Hero Card
        Widget(
            containerColor = c.primary.container,
            contentColor = c.primary.onContainer,
            cornerRadius = 30.dp,
            onClick = onEditProfile,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(56.dp).clip(scallopedShape(10, 0.08f)).background(c.primary.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    if (profile.name.isBlank()) {
                        Icon(Icons.Rounded.Person, null, tint = c.onAccent, modifier = Modifier.size(28.dp))
                    } else {
                        Text(profile.name.first().uppercase(), color = c.onAccent, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        profile.name.ifBlank { "Set up your body profile" },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = c.primary.onContainer,
                    )
                    val summary = buildList {
                        profile.heightCm?.let { add("${it.toInt()} cm") }
                        profile.age()?.let { add("$it yrs") }
                        profile.sex?.let { add(it.label) }
                        profile.goalKg?.let { add("Goal ${kg1(it)} kg") }
                    }.joinToString(" · ")
                    Text(
                        summary.ifBlank { "Add height, age, sex & goal for full BIA" },
                        fontSize = 13.sp,
                        color = c.primary.onContainer.copy(alpha = 0.78f),
                        fontWeight = FontWeight.Medium,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = c.primary.onContainer.copy(alpha = 0.12f),
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Edit, "Edit profile", tint = c.primary.onContainer, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Section 1: Body Profile (M3 Expressive grouped card rows)
        SettingsSectionLabel("Body profile & biometrics")
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val profileRows = listOf(
                Triple(Icons.Rounded.Flag, c.vitality, "Goal weight" to (profile.goalKg?.let { "${kg1(it)} kg target" } ?: "Not set · tap to add")),
                Triple(Icons.Rounded.Height, c.primary, "Height" to (profile.heightCm?.let { "${it.toInt()} cm" + (profile.idealWeightKg?.let { id -> " · Ideal ${kg1(id)} kg" } ?: "") } ?: "Required for BMI & BIA")),
                Triple(Icons.Rounded.Cake, c.muscle, "Birth year" to (profile.birthYear?.let { "$it (${profile.age()} years old)" } ?: "Required for muscle & metabolic age")),
                Triple(Icons.Rounded.Wc, c.water, "Biological sex" to (profile.sex?.label ?: "Required for BIA equations")),
            )
            profileRows.forEachIndexed { idx, (icon, tone, pair) ->
                GroupedSettingRow(
                    shape = groupedItemShape(idx, profileRows.size),
                    icon = icon,
                    tone = tone,
                    title = pair.first,
                    subtitle = pair.second,
                    onClick = onEditProfile,
                )
            }
        }

        // Section 2: Xiaomi Scale 2 Hardware & Sensors
        SettingsSectionLabel("Xiaomi Scale 2")
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            GroupedSettingRow(
                shape = groupedItemShape(0, 3),
                icon = Icons.Rounded.BluetoothConnected,
                tone = c.water,
                title = "Paired scale",
                subtitle = savedScaleAddress?.let { "Saved scale ··${it.takeLast(5)}" } ?: "Auto-pairs on your first weigh-in in Scale tab",
                onClick = {},
                showChevron = false,
            )
            GroupedSettingRow(
                shape = groupedItemShape(1, 3),
                icon = Icons.Rounded.BluetoothDisabled,
                tone = c.metabolism,
                title = "Forget saved scale",
                subtitle = when {
                    forgotten -> "Done. Next scale you step on will be saved."
                    savedScaleAddress != null -> "Switch to a different Xiaomi Scale 2"
                    else -> "No scale bound yet"
                },
                enabled = savedScaleAddress != null,
                onClick = {
                    scalePrefs.edit { remove("address") }
                    savedScaleAddress = null
                    forgotten = true
                },
            )
            GroupedSettingRow(
                shape = groupedItemShape(2, 3),
                icon = Icons.Rounded.Sensors,
                tone = c.muscle,
                title = "About BIA sensors & formulas",
                subtitle = "Sun et al. (2003), Janssen et al. (2000), Katch-McArdle",
                onClick = { showBiaGuide = true },
            )
        }

        // Section 3: App & Privacy
        SettingsSectionLabel("App & privacy")
        UpdateCard()

        Widget(containerColor = c.vitality.container, contentColor = c.vitality.onContainer, cornerRadius = 26.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).clip(cloverShape()).background(c.vitality.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.VerifiedUser, null, tint = c.onAccent, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    WidgetLabel(stringResource(R.string.privacy_label), c.vitality.accent)
                    Text("Your body. Strictly on-device.", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "No account, no ads, no cloud tracking. Every weigh-in, raw BIA impedance, and biometric calculation stays privately on this device.",
                color = c.vitality.onContainer.copy(alpha = 0.82f),
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
        }

        Text(
            "GRAV ${BuildConfig.VERSION_NAME} · Kilograms · Weeks start Monday",
            color = c.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }

    if (showBiaGuide) {
        AlertDialog(
            onDismissRequest = { showBiaGuide = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Xiaomi Scale 2 BIA Sensors", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "When you stand barefoot on the four metal ITO pads, your Xiaomi Mi Body Composition Scale 2 measures both weight (50 g precision) and 50 kHz electrical impedance (Ω).\n\n" +
                        "GRAV computes all 13 body metrics locally on-device using peer-reviewed BIA equations:\n" +
                        "• Fat-Free Mass, Body Fat & Water: Sun et al. (2003)\n" +
                        "• Skeletal Muscle Mass: Janssen et al. (2000)\n" +
                        "• Basal Metabolic Rate: Katch-McArdle (FFM)\n\n" +
                        "Note: BIA estimates are for personal fitness tracking, not medical diagnosis.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                Button(onClick = { showBiaGuide = false }, shape = CircleShape) { Text("Close") }
            },
        )
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = LocalGrav.current.muted,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp),
    )
}

@Composable
private fun GroupedSettingRow(
    shape: RoundedCornerShape,
    icon: ImageVector,
    tone: ExpressiveTone,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    val c = LocalGrav.current
    Surface(
        shape = shape,
        color = c.card,
        contentColor = c.ink,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(cloverShape())
                    .background(if (enabled) tone.container else c.cardTonal),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = if (enabled) tone.accent else c.muted, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (enabled) c.ink else c.muted)
                Text(subtitle, color = c.muted, fontSize = 12.sp)
            }
            if (showChevron) {
                Icon(Icons.Rounded.ChevronRight, null, tint = c.muted)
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
