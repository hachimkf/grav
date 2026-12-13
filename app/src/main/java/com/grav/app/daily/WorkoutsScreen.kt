package com.grav.app.daily

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.grav.app.ArcGauge
import com.grav.app.GaugeNumber
import com.grav.app.LocalGrav
import com.grav.app.R
import com.grav.app.RoundButton
import com.grav.app.Widget
import com.grav.app.WidgetLabel
import com.grav.app.entranceMotion
import com.grav.app.rememberEntrance
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val HeroHeight = 430.dp

/**
 * Workouts tab: a full-bleed motion photo whose lower half blurs and fades into the page, today's session
 * over it, then a compact week strip, session controls, exercise tiles and two small weekly rings.
 */
@Composable
internal fun WorkoutsScreen(
    today: LocalDate,
    store: DailyPrefs,
    log: MoveLog,
    library: List<Exercise>,
    padding: PaddingValues,
    scroll: ScrollState,
    refresh: Int,
    onPlay: () -> Unit,
) {
    val c = LocalGrav.current
    val sp = c.spectrum
    var prefs by remember { mutableStateOf(store.movePrefs()) }
    var onboarded by remember { mutableStateOf(store.hasMovePrefs) }
    var editPrefs by remember { mutableStateOf(false) }
    var credits by remember { mutableStateOf(false) }
    var openExercise by remember { mutableStateOf<Exercise?>(null) }
    var day by remember(today, prefs) { mutableStateOf(store.today(today, prefs)) }
    val session = remember(day, prefs, library) { MovePlanner.build(day, prefs, library) }
    val resume = remember(today, day, refresh) { store.resume(today) }
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val entries = remember(today, resume, refresh) { log.since(monday) }
    val week = remember(prefs, today) { MovePlanner.week(prefs, today) }.map { if (it.date == today) day else it }
    val byId = remember(library) { library.associateBy { it.id } }

    fun update(d: DayPlan) { day = d; store.saveToday(d); store.saveResume(null) }

    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        Hero(
            title = if (onboarded) session.title else "Your workouts",
            eyebrow = if (day.recovery) "Recovery day" else "Today · ${today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())}",
            chips = if (onboarded) listOf(
                "${session.estimateMinutes} min" to sp.orange,
                (if (day.recovery) "Mobility" else day.mode.label) to modeColor(day, sp),
                "${session.blocks.count { it.counts }} blocks" to sp.sky,
            ) else emptyList(),
            resumeLabel = resume?.let { "Resume · ${it.block + 1}/${session.blocks.size}" },
            showStart = onboarded,
            scroll = scroll,
            topInset = padding.calculateTopPadding(),
            onStart = onPlay,
            onPrefs = { editPrefs = true },
            onInfo = { credits = true },
        )

        Column(
            Modifier.padding(horizontal = 16.dp).padding(bottom = padding.calculateBottomPadding() + 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!onboarded) {
                MovePrefsCard(prefs, first = true, onSave = { store.saveMovePrefs(it); prefs = it; onboarded = true })
                return@Column
            }

            WeekDays(week, today, entries)

            // Session controls: mode, length and the two quick changes.
            Widget(cornerRadius = 28.dp, padding = 12.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MoveMode.entries.forEach { m ->
                        val on = !day.recovery && day.mode == m
                        ModeChip(m, on, Modifier.weight(1f)) { update(day.copy(mode = m, recovery = false)) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MovePlanner.minuteChoices.forEach { m ->
                        Chip("$m′", !day.recovery && day.minutes == m, { update(day.copy(minutes = m, recovery = false)) }, Modifier.weight(1f))
                    }
                    IconChip(Icons.Rounded.Spa, "Make today lighter", day.lighter, enabled = !day.lighter || day.minutes > 10) { update(MovePlanner.lighter(day)) }
                    IconChip(Icons.Rounded.Shuffle, "Swap session", false) { update(MovePlanner.swap(day)) }
                }
            }

            if (session.blocks.any { it.pace != null }) {
                Widget(cornerRadius = 28.dp) {
                    WidgetLabel("Intervals", modeColor(day, sp))
                    Spacer(Modifier.height(12.dp))
                    IntervalTimeline(session.blocks, current = -1)
                    Spacer(Modifier.height(12.dp))
                    session.blocks.groupBy { it.pace }.forEach { (pace, blocks) ->
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(pace?.label ?: "", color = c.ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text("${blocks.sumOf { it.seconds ?: 0 } / 60} min", color = c.muted, fontSize = 13.sp)
                        }
                    }
                }
            } else {
                val moves = session.blocks.mapNotNull { b -> b.exerciseId?.let { id -> byId[id]?.let { it to b } } }.distinctBy { it.first.id }
                Text("Exercises", color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
                moves.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { (e, b) -> ExerciseTile(e, b, Modifier.weight(1f)) { openExercise = e } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            WeekRings(entries, week)
        }
    }

    if (editPrefs) {
        AlertDialog(
            onDismissRequest = { editPrefs = false },
            confirmButton = {},
            containerColor = c.bg,
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    MovePrefsCard(prefs, first = false, onSave = { store.saveMovePrefs(it); prefs = it; editPrefs = false })
                }
            },
        )
    }
    if (credits) CreditsDialog(library) { credits = false }
    openExercise?.let { e -> ExerciseSheet(e) { openExercise = null } }
}

@Composable
private fun Hero(
    title: String,
    eyebrow: String,
    chips: List<Pair<String, Color>>,
    resumeLabel: String?,
    showStart: Boolean,
    scroll: ScrollState,
    topInset: androidx.compose.ui.unit.Dp,
    onStart: () -> Unit,
    onPrefs: () -> Unit,
    onInfo: () -> Unit,
) {
    val c = LocalGrav.current
    val enter = rememberEntrance(stiffness = 60f, damping = 1f)
    Box(Modifier.fillMaxWidth().height(HeroHeight)) {
        val photo = Modifier
            .fillMaxSize()
            .graphicsLayer {
                // Slow parallax + a gentle zoom-out on entrance.
                translationY = scroll.value * 0.45f
                val s = 1.08f - 0.08f * enter
                scaleX = s; scaleY = s
            }
        Image(painterResource(R.drawable.workout_hero), null, contentScale = ContentScale.Crop, modifier = photo)
        // Blurred copy, revealed only toward the bottom, so the photo melts into the page.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Image(
                painterResource(R.drawable.workout_hero), null, contentScale = ContentScale.Crop,
                modifier = photo
                    .blur(28.dp)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(0.35f to Color.Transparent, 0.75f to Color.Black), blendMode = BlendMode.DstIn)
                    },
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.45f),
                    0.25f to Color.Transparent,
                    0.55f to c.bg.copy(alpha = 0.25f),
                    0.86f to c.bg.copy(alpha = 0.92f),
                    1f to c.bg,
                )
            )
        )
        // Top bar over the photo.
        Row(
            Modifier.fillMaxWidth().padding(top = topInset + 6.dp, start = 20.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Workouts", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            GlassButton(Icons.Rounded.Info, "Exercise sources", onInfo)
            Spacer(Modifier.width(8.dp))
            GlassButton(Icons.Rounded.Tune, "Workout preferences", onPrefs)
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .graphicsLayer { alpha = enter; translationY = (1f - enter) * 40f },
        ) {
            WidgetLabel(eyebrow, c.primary.accent)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = c.ink, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (showStart) {
                    Spacer(Modifier.width(12.dp))
                    RoundButton(Icons.Rounded.PlayArrow, resumeLabel ?: "Start session", onStart, filled = true, size = 64.dp)
                }
            }
            if (chips.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chips.forEach { (t, col) ->
                        Text(t, color = col, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.background(col.copy(alpha = 0.16f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                    resumeLabel?.let {
                        Text(it, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.background(c.primary.accent, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.16f),
        contentColor = Color.White,
        modifier = Modifier.size(42.dp).border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
    ) { Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(20.dp)) } }
}

/** Seven compact day cards (like date cards): today in ink, done days with a lime dot. */
@Composable
private fun WeekDays(week: List<DayPlan>, today: LocalDate, entries: List<MoveLog.Entry>) {
    val c = LocalGrav.current
    val sp = c.spectrum
    Row(Modifier.fillMaxWidth().entranceMotion(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        week.forEach { d ->
            val isToday = d.date == today
            val done = entries.filter { it.date == d.date }
            val completed = done.any { it.completed }
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isToday) c.ink else c.card)
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(d.date.dayOfMonth.toString(), color = if (isToday) c.bg else c.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), color = if (isToday) c.bg.copy(alpha = 0.7f) else c.muted, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.size(6.dp).background(
                        when {
                            completed -> sp.lime
                            done.isNotEmpty() -> sp.amber
                            d.recovery -> Color.Transparent
                            else -> modeColor(d, sp)
                        },
                        CircleShape,
                    )
                )
            }
        }
    }
}

@Composable
private fun ModeChip(mode: MoveMode, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalGrav.current
    val col = when (mode) { MoveMode.Home -> c.spectrum.violet; MoveMode.Walk -> c.spectrum.sky; MoveMode.Jog -> c.spectrum.orange }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) col else c.cardTonal,
        contentColor = if (selected) Color.White else c.ink,
        modifier = modifier,
    ) {
        Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when (mode) {
                    MoveMode.Home -> Icons.Rounded.FitnessCenter
                    MoveMode.Walk -> Icons.AutoMirrored.Rounded.DirectionsWalk
                    MoveMode.Jog -> Icons.AutoMirrored.Rounded.DirectionsRun
                },
                null, Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(mode.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun IconChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalGrav.current
    Surface(
        onClick = onClick, enabled = enabled, shape = CircleShape,
        color = if (selected) c.spectrum.teal else c.cardTonal,
        contentColor = if (selected) Color.White else if (enabled) c.ink else c.muted,
        modifier = Modifier.size(40.dp),
    ) { Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(18.dp)) } }
}

/** Exercise tile: still demonstration frame on a soft colour glow, name and amount. */
@Composable
private fun ExerciseTile(e: Exercise, block: Block, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalGrav.current
    val col = blockColors(block, c.spectrum).first()
    Widget(modifier.height(176.dp), cornerRadius = 28.dp, padding = 14.dp, onClick = onClick) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.size(92.dp).background(Brush.radialGradient(listOf(col.copy(alpha = 0.28f), Color.Transparent)), CircleShape))
            if (hasMedia(e)) ExerciseAnimation(e, play = false, modifier = Modifier.fillMaxSize().padding(4.dp))
            else Icon(Icons.Rounded.SelfImprovement, null, tint = col, modifier = Modifier.size(44.dp))
        }
        Text(e.name, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            block.seconds?.let { "${it}s" } ?: "${block.reps} reps",
            color = col, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Two small rings: training days done and active minutes this week. */
@Composable
private fun WeekRings(entries: List<MoveLog.Entry>, week: List<DayPlan>) {
    val c = LocalGrav.current
    val sp = c.spectrum
    val planned = week.count { !it.recovery }
    val plannedMin = week.filter { !it.recovery }.sumOf { it.minutes }
    val days = entries.filter { it.completed }.map { it.date }.distinct().size
    val minutes = entries.sumOf { it.seconds } / 60
    Widget(cornerRadius = 28.dp) {
        WidgetLabel("This week", c.muted)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf(
                Triple(if (planned == 0) 0f else days.toFloat() / planned, "$days/$planned", "Days" to listOf(sp.coral, sp.orange)),
                Triple(if (plannedMin == 0) 0f else minutes.toFloat() / plannedMin, "$minutes", "Minutes" to listOf(sp.teal, sp.sky)),
            ).forEach { (p, value, meta) ->
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    ArcGauge(p, meta.second, stroke = 8.dp, startAngle = -90f, sweep = 360f, knob = false, modifier = Modifier.size(52.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        GaugeNumber(value, size = 22.sp, color = meta.second.first())
                        Text(meta.first.uppercase(), color = c.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseSheet(e: Exercise, onDismiss: () -> Unit) {
    val c = LocalGrav.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.bg) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
            if (hasMedia(e)) {
                Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(28.dp)).background(c.card), contentAlignment = Alignment.Center) {
                    ExerciseAnimation(e, play = true, modifier = Modifier.fillMaxSize().padding(16.dp))
                }
            } else NoMediaNote(Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Text(e.name, color = c.ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            e.steps.forEachIndexed { i, s -> Text("${i + 1}. $s", color = c.ink, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 2.dp)) }
            if (e.cues.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(e.cues.joinToString(" · "), color = c.spectrum.teal, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(12.dp))
            Text(listOfNotNull(e.mediaCredit, "Text: ${e.textCredit}").joinToString("\n"), color = c.muted, fontSize = 10.sp, lineHeight = 14.sp)
        }
    }
}
