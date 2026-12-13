package com.grav.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

private val PillWidth = 56.dp
private val PillHeight = 74.dp
private val PillGap = 10.dp
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

private enum class TrendMetric(val label: String, val unit: String, val category: MetricCategory) {
    Weight("Weight", "KG", MetricCategory.Weight),
    BodyFat("Body Fat", "%", MetricCategory.Fat),
    Muscle("Muscle", "KG", MetricCategory.Muscle),
    Water("Water", "%", MetricCategory.Water),
    Bmi("BMI", "", MetricCategory.Vitality),
}

/**
 * History = a Mintline-style curved day calendar on top, and a week drawer under it that follows the
 * selected day: drag (or tap) its handle to pull open the week's weigh-ins. Trends sit below.
 */
@Composable
fun HistoryPage(
    readings: List<Reading>,
    profile: UserProfile,
    today: LocalDate,
    saving: Boolean,
    padding: PaddingValues,
    onAdd: () -> Unit,
    onInspect: (Reading) -> Unit,
    onDelete: (Reading) -> Unit,
) {
    val c = LocalGrav.current
    var selectedIso by rememberSaveable { mutableStateOf(today.toString()) }
    val selected = LocalDate.parse(selectedIso).let { if (it.isAfter(today)) today else it }
    val daily = remember(readings) { dailyAverages(readings) }
    val firstDate = remember(readings) { readings.minOfOrNull { it.date() } }
    val dates = remember(firstDate, today) {
        val from = weekStart(minOf(firstDate ?: today, today.minusDays(27)))
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp)) {
            PageTitle(stringResource(R.string.nav_history), "${readings.size} ${if (readings.size == 1) "weigh-in" else "weigh-ins"} on this device") {
                RoundButton(Icons.Rounded.Add, stringResource(R.string.add_weighin), onAdd, filled = true, enabled = !saving, size = 44.dp)
            }
        }

        CurvedDayStrip(
            dates = dates,
            selected = selected,
            today = today,
            logged = daily.keys,
            onSelect = { selectedIso = it.toString() },
        )

        WeekDrawer(
            readings = readings,
            daily = daily,
            selected = selected,
            today = today,
            saving = saving,
            onSelectDay = { selectedIso = it.toString() },
            onInspect = onInspect,
            onDelete = onDelete,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        if (readings.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TrendsSection(readings, profile, today)
            }
        }
    }
}

// ---------------- Curved day strip (from Mintline) ----------------

@Composable
private fun CurvedDayStrip(
    dates: List<LocalDate>,
    selected: LocalDate,
    today: LocalDate,
    logged: Set<LocalDate>,
    onSelect: (LocalDate) -> Unit,
) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val haptics = LocalHapticFeedback.current
    val selectedIndex = dates.indexOf(selected).coerceAtLeast(0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    val fling = rememberSnapFlingBehavior(state)

    LaunchedEffect(selectedIndex) {
        if (reduced) state.scrollToItem(selectedIndex) else state.animateScrollToItem(selectedIndex)
    }

    // Reactive: the day under the centre ticks as you swipe, and becomes the selection when it settles.
    fun centred(): Int? {
        val info = state.layoutInfo
        val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
        return info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - mid) }?.index
    }
    LaunchedEffect(state) {
        snapshotFlow { centred() }.distinctUntilChanged().collect {
            if (state.isScrollInProgress) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.distinctUntilChanged().collect { scrolling ->
            if (!scrolling) centred()?.let { i -> dates.getOrNull(i)?.let { if (it != selected) onSelect(it) } }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (selected == today) "Today" else selected.format(DateTimeFormatter.ofPattern("EEEE")),
                color = c.muted,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = { onSelect(today) },
                shape = CircleShape,
                color = c.card,
            ) {
                Text(
                    selected.format(DateTimeFormatter.ofPattern("MMMM d")),
                    color = c.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth().height(150.dp)) {
            val density = LocalDensity.current
            val side = (maxWidth - PillWidth) / 2
            val halfViewportPx = with(density) { maxWidth.toPx() } / 2f
            val dipPx = with(density) { 34.dp.toPx() }

            LazyRow(
                state = state,
                flingBehavior = fling,
                contentPadding = PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(PillGap),
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                itemsIndexed(dates, key = { _, d -> d.toString() }) { index, day ->
                    DayPill(
                        day = day,
                        selected = day == selected,
                        isToday = day == today,
                        weighed = day in logged,
                        onClick = { onSelect(day) },
                        modifier = Modifier.graphicsLayer {
                            // Ride along an arc that dips away from the centre (draw phase only).
                            val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                            if (info != null) {
                                val center = info.offset + info.size / 2f - state.layoutInfo.viewportStartOffset
                                val viewportCenter = (state.layoutInfo.viewportEndOffset - state.layoutInfo.viewportStartOffset) / 2f
                                val d = ((center - viewportCenter) / halfViewportPx).coerceIn(-1.3f, 1.3f)
                                translationY = d * d * dipPx
                                rotationZ = d * 10f
                                alpha = 1f - 0.45f * abs(d).coerceAtMost(1f)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DayPill(day: LocalDate, selected: Boolean, isToday: Boolean, weighed: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val selColor = if (c.dark) c.primary.accent else c.ink
    val onSel = Color.White
    val bg by animateColorAsState(if (selected) selColor else c.card, spring(stiffness = 500f), label = "pillBg")
    val fg by animateColorAsState(if (selected) onSel else c.ink, spring(stiffness = 500f), label = "pillFg")
    val lift by animateFloatAsState(if (selected && !reduced) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 380f), label = "lift")

    Column(
        modifier
            .width(PillWidth)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .semantics { contentDescription = day.format(DateTimeFormatter.ofPattern("EEEE d MMMM")) + if (weighed) ", weighed in" else "" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (isToday) "Today" else day.format(DateTimeFormatter.ofPattern("EEE")),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else null,
            color = if (selected || isToday) c.ink else c.muted,
            maxLines = 1,
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .graphicsLayer {
                    val s = 1f + 0.06f * lift
                    scaleX = s; scaleY = s
                    translationY = -4.dp.toPx() * lift
                }
                .clip(RoundedCornerShape(50))
                .background(bg)
                .drawBehind {
                    if (selected) {
                        // Glossy highlight like Mintline's selected pill.
                        drawRoundRect(
                            Brush.verticalGradient(0f to Color.White.copy(alpha = 0.30f), 0.45f to Color.White.copy(alpha = 0.04f), 1f to Color.Transparent),
                            cornerRadius = CornerRadius(size.width / 2),
                        )
                    }
                }
                .size(PillWidth, PillHeight),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(day.dayOfMonth.toString(), fontSize = 20.sp, fontWeight = FontWeight.Medium, color = fg, style = Tabular)
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.size(6.dp).background(
                        when {
                            weighed && selected -> onSel
                            weighed -> c.spectrum.sky
                            isToday -> c.primary.accent
                            else -> Color.Transparent
                        },
                        CircleShape,
                    )
                )
            }
        }
    }
}

// ---------------- Week drawer ----------------

@Composable
private fun WeekDrawer(
    readings: List<Reading>,
    daily: Map<LocalDate, Double>,
    selected: LocalDate,
    today: LocalDate,
    saving: Boolean,
    onSelectDay: (LocalDate) -> Unit,
    onInspect: (Reading) -> Unit,
    onDelete: (Reading) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val start = weekStart(selected)
    val weekly = remember(readings, start) { weeklyProgress(readings, start) }
    val weekRows = remember(readings, start) {
        readings.filter { val d = it.date(); !d.isBefore(start) && d.isBefore(start.plusWeeks(1)) }
            .sortedByDescending { it.timestamp }
    }

    // 0 = closed (summary + bars), 1 = open (the week's weigh-ins). Follows the finger, springs on release.
    val open = remember { Animatable(0f) }
    var bodyPx by remember { mutableIntStateOf(1) }
    val settle = spring<Float>(dampingRatio = 0.72f, stiffness = 420f)
    fun snapTo(target: Float) = scope.launch {
        if (reduced) open.snapTo(target) else open.animateTo(target, settle)
    }
    val drag = rememberDraggableState { delta ->
        scope.launch { open.snapTo((open.value - delta / bodyPx.coerceAtLeast(1)).coerceIn(0f, 1f)) }
    }

    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(36.dp), color = c.card, contentColor = c.ink) {
        Column {
            // Draggable header: handle, week summary, day bars.
            Column(
                Modifier
                    .draggable(
                        drag,
                        Orientation.Vertical,
                        onDragStopped = { v ->
                            val target = when {
                                v < -600f -> 1f
                                v > 600f -> 0f
                                else -> if (open.value > 0.5f) 1f else 0f
                            }
                            if (target != open.targetValue) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            snapTo(target)
                        },
                    )
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 18.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(CircleShape)
                        .clickable { snapTo(if (open.value > 0.5f) 0f else 1f) }
                        .padding(horizontal = 24.dp, vertical = 8.dp)
                ) {
                    Box(Modifier.size(36.dp, 4.dp).background(c.faint, CircleShape))
                }
                AnimatedContent(
                    targetState = weekly,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                    contentKey = { it.start },
                    label = "weekSummary",
                ) { w -> WeekSummary(w, today) }
                Spacer(Modifier.height(18.dp))
                DayBars(start = start, daily = daily, selected = selected, today = today, onSelectDay = onSelectDay)
            }

            // Expandable body: measured at full height, shown at open × height.
            Box(
                Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                        bodyPx = p.height.coerceAtLeast(1)
                        val h = (p.height * open.value).roundToInt()
                        layout(p.width, h) { p.place(0, 0) }
                    }
                    .graphicsLayer { alpha = open.value }
            ) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 14.dp)) {
                    if (weekRows.isEmpty()) {
                        Text("No weigh-ins this week.", color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                    }
                    weekRows.forEachIndexed { i, r ->
                        ReadingRow(r, highlight = r.date() == selected, saving = saving, shape = groupedItemShape(i, weekRows.size), onInspect = onInspect, onDelete = onDelete)
                        if (i < weekRows.lastIndex) Spacer(Modifier.height(3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekSummary(w: WeeklyProgress, today: LocalDate) {
    val c = LocalGrav.current
    val loss = w.lostKg
    val current = w.start == weekStart(today)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (current) { SignalDot(color = c.spectrum.indigo); Spacer(Modifier.width(6.dp)) }
                WidgetLabel(
                    if (current) "This week so far" else "Week of ${w.start.format(DateTimeFormatter.ofPattern("d MMM"))}",
                    if (current) c.spectrum.indigo else c.muted,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                GaugeNumber(
                    when {
                        loss == null -> "--.-"
                        abs(loss) < 0.05 -> "0.0"
                        loss > 0 -> "−" + kg1(loss)
                        else -> "+" + kg1(abs(loss))
                    },
                    size = 36.sp,
                    color = when {
                        loss == null || abs(loss) < 0.05 -> c.ink
                        loss > 0 -> c.spectrum.limeInk
                        else -> c.spectrum.coral
                    },
                )
                Spacer(Modifier.width(8.dp))
                Text("kg vs last week", color = c.muted, fontSize = 12.sp)
            }
        }
        // Days weighed this week, as a small ring.
        val days = remember(w) { w.count }
        Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
            ArcGauge(minOf(days, 7) / 7f, listOf(c.spectrum.sky, c.spectrum.indigo), stroke = 8.dp, startAngle = -90f, sweep = 360f, knob = false, modifier = Modifier.fillMaxSize())
            Text("${w.average?.let { kg1(it) } ?: "—"}", fontSize = 12.sp, color = c.ink, style = Tabular, fontWeight = FontWeight.Medium)
        }
    }
}

/** Seven columns, Monday → Sunday. Heights spring in with a stagger whenever the week changes. */
@Composable
private fun DayBars(start: LocalDate, daily: Map<LocalDate, Double>, selected: LocalDate, today: LocalDate, onSelectDay: (LocalDate) -> Unit) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val values = (0..6).map { daily[start.plusDays(it.toLong())] }
    val present = values.filterNotNull()
    val lo = (present.minOrNull() ?: 0.0) - 0.6
    val hi = (present.maxOrNull() ?: 1.0) + 0.3
    Row(Modifier.fillMaxWidth().height(132.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (0..6).forEach { i ->
            val day = start.plusDays(i.toLong())
            val v = values[i]
            val target = v?.let { ((it - lo) / (hi - lo)).toFloat().coerceIn(0.12f, 1f) } ?: 0f
            val anim = remember { Animatable(0f) }
            LaunchedEffect(start, target) {
                if (reduced) anim.snapTo(target)
                else {
                    anim.snapTo(0f)
                    delay(i * 35L)
                    anim.animateTo(target, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
                }
            }
            val isSel = day == selected
            val future = day.isAfter(today)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !future) { onSelectDay(day) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    if (v == null) {
                        // Missing day: dotted outline so gaps stay honest.
                        Canvas(Modifier.fillMaxWidth().fillMaxHeight(0.22f)) {
                            drawRoundRect(
                                color = if (isSel) c.primary.accent else c.faint,
                                cornerRadius = CornerRadius(12.dp.toPx()),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f))),
                            )
                        }
                    } else {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(anim.value.coerceAtLeast(0.001f))
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSel) Brush.verticalGradient(listOf(c.spectrum.amber, c.spectrum.orange))
                                    else Brush.verticalGradient(listOf(c.spectrum.sky, c.spectrum.indigo))
                                )
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    day.format(DateTimeFormatter.ofPattern("EEEEE")),
                    color = if (isSel) c.primary.accent else c.muted,
                    fontSize = 12.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
    val v = daily[selected]
    Text(
        selected.format(DateTimeFormatter.ofPattern("EEEE d MMM")) + " · " + (v?.let { "${kg1(it)} kg" } ?: "no weigh-in"),
        color = c.muted,
        fontSize = 12.sp,
        style = Tabular,
        modifier = Modifier.padding(top = 10.dp),
    )
}

@Composable
private fun ReadingRow(
    r: Reading,
    highlight: Boolean,
    saving: Boolean,
    shape: RoundedCornerShape,
    onInspect: (Reading) -> Unit,
    onDelete: (Reading) -> Unit,
) {
    val c = LocalGrav.current
    Surface(shape = shape, color = if (highlight) c.cardTonal else c.cardTonal.copy(alpha = 0.55f), onClick = { onInspect(r) }) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    r.date().format(DateTimeFormatter.ofPattern("EEE d")) + " · " +
                        Instant.ofEpochMilli(r.timestamp).atZone(ZoneId.systemDefault()).format(timeFormat),
                    color = if (highlight) c.ink else c.muted,
                    fontSize = 12.sp,
                )
                Text("${kg1(r.kg)} kg", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.Medium, style = Tabular)
            }
            Text(
                if (r.source == "Xiaomi") (if (r.impedance != null) "Scale · BIA" else "Scale") else "Manual",
                color = c.muted,
                fontSize = 11.sp,
            )
            IconButton(onClick = { onDelete(r) }, enabled = !saving) {
                Icon(Icons.Outlined.DeleteOutline, "Delete ${kg1(r.kg)} kg reading", tint = c.muted)
            }
        }
    }
}

// ---------------- Trends (from the old Progress tab) ----------------

@Composable
private fun TrendsSection(readings: List<Reading>, profile: UserProfile, today: LocalDate) {
    val c = LocalGrav.current
    var metric by rememberSaveable { mutableStateOf(TrendMetric.Weight) }
    val weeks = (5 downTo 0).map { weeklyProgress(readings, weekStart(today).minusWeeks(it.toLong())) }
    val series = remember(readings, profile, metric, today) {
        when (metric) {
            TrendMetric.Weight -> dailyAverages(readings)
            TrendMetric.Bmi -> readings.groupBy { it.date() }.mapNotNull { (d, rows) ->
                computeBasicBmi(rows.map { it.kg }.average(), profile)?.let { d to it.bmi }
            }.toMap()
            else -> readings.filter { it.impedance != null }.groupBy { it.date() }.mapNotNull { (d, rows) ->
                val vals = rows.mapNotNull { r ->
                    r.impedance?.let { imp -> computeBodyComposition(r.kg, imp, profile, today) }?.let { comp ->
                        when (metric) {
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

    SectionLabel("Trends")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TrendMetric.entries.forEach { m ->
            val active = m == metric
            Surface(
                onClick = { metric = m },
                shape = CircleShape,
                color = if (active) c.ink else c.card,
                contentColor = if (active) c.bg else c.ink,
            ) {
                Text(m.label, modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
    TrendWidget(title = metric.label, unit = metric.unit, tone = c.forCategory(metric.category), daily = series, end = today)
    WeeklyBarsWidget(weeks)
}
