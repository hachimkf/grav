package com.grav.app.daily

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.grav.app.ArcGauge
import com.grav.app.GaugeNumber
import com.grav.app.LocalGrav
import com.grav.app.RoundButton
import com.grav.app.SignalDot
import com.grav.app.Widget
import com.grav.app.WidgetLabel
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
internal fun MoveWindow(
    today: LocalDate,
    store: DailyPrefs,
    log: MoveLog,
    library: List<Exercise>,
    onPlay: (Session, DayPlan) -> Unit,
    refresh: Int = 0,
) {
    val c = LocalGrav.current
    var prefs by remember { mutableStateOf(store.movePrefs()) }
    var onboarded by remember { mutableStateOf(store.hasMovePrefs) }
    var editPrefs by remember { mutableStateOf(false) }
    var day by remember(today, prefs) { mutableStateOf(store.today(today, prefs)) }
    val session = remember(day, prefs, library) { MovePlanner.build(day, prefs, library) }
    val resume = remember(today, day, refresh) { store.resume(today) }
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val entries = remember(today, resume, refresh) { log.since(monday) }

    fun update(d: DayPlan) { day = d; store.saveToday(d); store.saveResume(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!onboarded) {
            MovePrefsCard(prefs, first = true, onSave = {
                store.saveMovePrefs(it); prefs = it; onboarded = true
            })
            return@Column
        }

        resume?.let { r ->
            Widget(cornerRadius = 30.dp, onClick = { onPlay(session, day) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { SignalDot(); Spacer(Modifier.width(6.dp)); WidgetLabel("In progress", c.primary.accent) }
                        Text(session.title, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = c.ink, modifier = Modifier.padding(top = 4.dp))
                        Text("Block ${r.block + 1} of ${session.blocks.size}", fontSize = 12.sp, color = c.muted)
                    }
                    RoundButton(Icons.Rounded.PlayArrow, "Resume session", { onPlay(session, day) }, filled = true, size = 52.dp)
                }
            }
        }

        val planned = remember(prefs, today) { MovePlanner.week(prefs, today).count { !it.recovery } }
        val doneDays = entries.filter { it.completed }.map { it.date }.distinct().size
        val weekMinutes = entries.sumOf { it.seconds } / 60
        TodayCard(today, day, session, doneDays, planned, weekMinutes, planned * prefs.minutes, onChange = ::update, onStart = { onPlay(session, day) })
        WeekStrip(today, prefs, day, entries)
        HistoryCard(entries)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Preferences", false, { editPrefs = true })
            var credits by remember { mutableStateOf(false) }
            Chip("Exercise sources", false, { credits = true })
            if (credits) CreditsDialog(library) { credits = false }
        }
        Text(
            "Plans come from your preferences, not from your weight or body composition. Stop if anything hurts.",
            color = c.muted, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 6.dp),
        )
    }

    if (editPrefs) {
        AlertDialog(
            onDismissRequest = { editPrefs = false },
            confirmButton = {},
            containerColor = c.bg,
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    MovePrefsCard(prefs, first = false, onSave = {
                        store.saveMovePrefs(it); prefs = it; editPrefs = false
                    })
                }
            },
        )
    }
}

@Composable
private fun TodayCard(
    today: LocalDate,
    day: DayPlan,
    session: Session,
    doneDays: Int,
    plannedDays: Int,
    weekMinutes: Int,
    plannedMinutes: Int,
    onChange: (DayPlan) -> Unit,
    onStart: () -> Unit,
) {
    val c = LocalGrav.current
    val sp = c.spectrum
    Widget(cornerRadius = 36.dp) {
        WidgetLabel("Today · ${today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())}", c.muted)
        Spacer(Modifier.height(6.dp))
        Text(session.title, fontSize = 22.sp, fontWeight = FontWeight.Medium, color = c.ink)
        if (day.recovery) {
            Text("Recovery day. This gentle session is optional.", fontSize = 13.sp, color = c.muted)
        }
        Spacer(Modifier.height(8.dp))
        // Activity face: left arc = training days done this week, right arc = active minutes this week.
        Box(Modifier.fillMaxWidth().height(196.dp), contentAlignment = Alignment.Center) {
            ArcGauge(
                progress = if (plannedDays == 0) 0f else doneDays.toFloat() / plannedDays,
                colors = listOf(sp.coral, sp.orange), stroke = 14.dp, startAngle = 132f, sweep = 96f,
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
            )
            ArcGauge(
                progress = if (plannedMinutes == 0) 0f else weekMinutes.toFloat() / plannedMinutes,
                colors = listOf(sp.teal, sp.sky), stroke = 14.dp, startAngle = 132f, sweep = 96f, mirror = true,
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GaugeNumber(session.estimateMinutes.toString(), size = 58.sp)
                WidgetLabel("Minutes today", c.muted)
                Text("${session.blocks.count { it.counts }} blocks", color = modeColor(day, sp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            FaceStat("$doneDays/$plannedDays", "Days", sp.coral)
            FaceStat("$weekMinutes", "Min this week", sp.teal)
        }
        Spacer(Modifier.height(14.dp))
        if (session.blocks.any { it.pace != null }) IntervalTimeline(session.blocks, current = -1)
        else BlockSummary(session)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MoveMode.entries.forEach { m ->
                Chip(m.label, !day.recovery && day.mode == m, { onChange(day.copy(mode = m, recovery = false)) }, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MovePlanner.minuteChoices.forEach { m ->
                Chip("$m min", !day.recovery && day.minutes == m, { onChange(day.copy(minutes = m, recovery = false)) }, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Make today lighter", day.lighter, { onChange(MovePlanner.lighter(day)) }, enabled = !day.lighter || day.minutes > 10)
            Chip("Swap session", false, { onChange(MovePlanner.swap(day)) })
            Spacer(Modifier.weight(1f))
            RoundButton(Icons.Rounded.PlayArrow, "Start session", onStart, filled = true, size = 52.dp)
        }
    }
}

internal fun modeColor(day: DayPlan, sp: com.grav.app.Spectrum) = when {
    day.recovery -> sp.teal
    day.mode == MoveMode.Home -> sp.violet
    day.mode == MoveMode.Walk -> sp.sky
    else -> sp.orange
}

@Composable
private fun FaceStat(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GaugeNumber(value, size = 22.sp, color = color)
        Text(label.uppercase(), color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

/** Colour pair for a player block, so the ring and label match the kind of work. */
internal fun blockColors(b: Block, sp: com.grav.app.Spectrum): List<Color> = when (b.kind) {
    BlockKind.Warmup -> listOf(sp.amber, sp.orange)
    BlockKind.Exercise -> listOf(sp.coral, sp.orange)
    BlockKind.Rest -> listOf(sp.sky, sp.blue)
    BlockKind.Cooldown -> listOf(sp.teal, sp.sky)
    BlockKind.Interval -> when (b.pace) {
        Pace.Jog -> listOf(sp.orange, sp.coral)
        Pace.Brisk -> listOf(sp.lime, sp.teal)
        else -> listOf(sp.sky, sp.blue)
    }
}

@Composable
private fun BlockSummary(session: Session) {
    val c = LocalGrav.current
    val warm = session.blocks.count { it.kind == BlockKind.Warmup }
    val main = session.blocks.count { it.kind == BlockKind.Exercise }
    val cool = session.blocks.count { it.kind == BlockKind.Cooldown }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val sp = c.spectrum
        listOf(Triple("Warm-up", warm, sp.amber), Triple("Exercises", main, sp.coral), Triple("Cool-down", cool, sp.teal)).filter { it.second > 0 }.forEach { (l, n, col) ->
            Text("$l $n", color = col, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.background(col.copy(alpha = 0.14f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp))
        }
    }
}

/** Walk/jog interval timeline: block widths follow their duration; jog in orange, brisk in ink, easy in grey. */
@Composable
internal fun IntervalTimeline(blocks: List<Block>, current: Int, modifier: Modifier = Modifier) {
    val c = LocalGrav.current
    val total = blocks.sumOf { it.seconds ?: 0 }.coerceAtLeast(1)
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(18.dp)) {
            var x = 0f
            val gap = 3.dp.toPx()
            blocks.forEachIndexed { i, b ->
                val w = size.width * (b.seconds ?: 0) / total
                val col = when (b.pace) { Pace.Jog -> c.spectrum.orange; Pace.Brisk -> c.spectrum.lime; else -> c.spectrum.sky }
                val h = if (i == current) size.height else size.height * 0.62f
                drawRoundRect(col.copy(alpha = if (current >= 0 && i < current) 0.35f else 1f), Offset(x, (size.height - h) / 2), Size((w - gap).coerceAtLeast(2f), h), CornerRadius(6.dp.toPx()))
                x += w
            }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(Pace.Easy to c.spectrum.sky, Pace.Brisk to c.spectrum.lime, Pace.Jog to c.spectrum.orange)
                .filter { p -> blocks.any { it.pace == p.first } }
                .forEach { (p, col) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(col, CircleShape)); Spacer(Modifier.width(4.dp))
                        Text(p.label, fontSize = 11.sp, color = c.muted)
                    }
                }
        }
    }
}

@Composable
private fun WeekStrip(today: LocalDate, prefs: MovePrefs, todayPlan: DayPlan, entries: List<MoveLog.Entry>) {
    val c = LocalGrav.current
    val week = remember(prefs, today) { MovePlanner.week(prefs, today) }.map { if (it.date == today) todayPlan else it }
    Widget(cornerRadius = 30.dp) {
        WidgetLabel("This week's plan", c.muted)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            week.forEach { d ->
                val done = entries.filter { it.date == d.date }
                val completed = done.any { it.completed }
                val partial = !completed && done.isNotEmpty()
                val isToday = d.date == today
                Column(
                    Modifier
                        .weight(1f)
                        .background(if (isToday) c.cardTonal else Color.Transparent, RoundedCornerShape(16.dp))
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(d.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), fontSize = 12.sp,
                        color = if (isToday) c.ink else c.muted, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Icon(
                        when {
                            d.recovery -> Icons.Rounded.SelfImprovement
                            d.mode == MoveMode.Home -> Icons.Rounded.FitnessCenter
                            d.mode == MoveMode.Walk -> Icons.AutoMirrored.Rounded.DirectionsWalk
                            else -> Icons.AutoMirrored.Rounded.DirectionsRun
                        },
                        if (d.recovery) "Recovery" else d.mode.label,
                        tint = modeColor(d, c.spectrum),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .size(8.dp)
                            .then(
                                when {
                                    completed -> Modifier.background(c.spectrum.lime, CircleShape)
                                    partial -> Modifier.border(1.5.dp, c.spectrum.lime, CircleShape)
                                    else -> Modifier.background(c.faint, CircleShape)
                                }
                            )
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("● done   ○ partly done   — recovery days are optional", color = c.muted, fontSize = 11.sp)
    }
}

@Composable
private fun HistoryCard(entries: List<MoveLog.Entry>) {
    val c = LocalGrav.current
    Widget(cornerRadius = 30.dp) {
        WidgetLabel("This week", c.muted)
        Spacer(Modifier.height(8.dp))
        val minutes = entries.sumOf { it.seconds } / 60
        Text(
            if (entries.isEmpty()) "No sessions yet this week" else "${entries.size} session${if (entries.size == 1) "" else "s"} · $minutes active min",
            fontSize = 16.sp, color = c.ink, fontWeight = FontWeight.Medium,
        )
        entries.take(5).forEach { e ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), color = c.muted, fontSize = 12.sp, modifier = Modifier.width(40.dp))
                Text(e.title, color = c.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(if (e.completed) "Completed" else "Partial · ${e.seconds / 60} min", color = if (e.completed) c.spectrum.limeInk else c.muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun MovePrefsCard(initial: MovePrefs, first: Boolean, onSave: (MovePrefs) -> Unit) {
    val c = LocalGrav.current
    var p by remember { mutableStateOf(initial) }
    Widget(cornerRadius = 30.dp) {
        WidgetLabel(if (first) "Set up Move · asked once" else "Move preferences", c.primary.accent)
        Spacer(Modifier.height(6.dp))
        Text(if (first) "A few questions to build your week" else "Changes rebuild today's plan", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = c.ink)

        Label("Experience")
        Experience.entries.forEach { e ->
            Surface(onClick = { p = p.copy(experience = e) }, shape = RoundedCornerShape(18.dp),
                color = if (p.experience == e) c.ink else c.cardTonal, contentColor = if (p.experience == e) c.bg else c.ink,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(e.label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(e.detail, fontSize = 12.sp, color = if (p.experience == e) c.bg.copy(alpha = 0.75f) else c.muted)
                }
            }
        }

        Label("Equipment you have")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("chair" to "Sturdy chair", "wall" to "Free wall").forEach { (k, l) ->
                Chip(l, k in p.equipment, { p = p.copy(equipment = if (k in p.equipment) p.equipment - k else p.equipment + k) })
            }
        }

        Label("Preferred days")
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DayOfWeek.entries.forEach { d ->
                val on = d in p.days
                Surface(
                    onClick = { p = p.copy(days = if (on) p.days - d else p.days + d) },
                    shape = CircleShape, color = if (on) c.ink else c.cardTonal, contentColor = if (on) c.bg else c.ink,
                    modifier = Modifier.weight(1f).aspectRatio(1f),
                ) { Box(contentAlignment = Alignment.Center) { Text(d.getDisplayName(TextStyle.NARROW, Locale.getDefault()), fontSize = 13.sp) } }
            }
        }

        Label("Usual length")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MovePlanner.minuteChoices.forEach { m -> Chip("$m min", p.minutes == m, { p = p.copy(minutes = m) }, Modifier.weight(1f)) }
        }

        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Low impact", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.ink)
                Text("No jumping or jogging", fontSize = 12.sp, color = c.muted)
            }
            Switch(p.lowImpact, { p = p.copy(lowImpact = it) }, colors = SwitchDefaults.colors(checkedTrackColor = c.primary.accent, checkedThumbColor = Color.White))
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { onSave(p) },
            enabled = p.days.isNotEmpty(),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = c.primary.accent, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (first) "Build my week" else "Save", fontWeight = FontWeight.Medium) }
        if (p.days.isEmpty()) Text("Pick at least one day.", color = c.danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Label(text: String) {
    WidgetLabel(text, LocalGrav.current.muted, Modifier.padding(top = 16.dp, bottom = 8.dp))
}

@Composable
private fun CreditsDialog(library: List<Exercise>, onDismiss: () -> Unit) {
    val c = LocalGrav.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = c.ink) } },
        title = { Text("Exercise sources", fontWeight = FontWeight.Medium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Illustrations: Flow exercise dataset, CC0-1.0 (github.com/ozansozuozgit/flow-exercise-dataset). Stylised AI-assisted frames, reviewed by GRAV for the moves included here.", fontSize = 12.sp)
                Text("Instructions: Flow / Hasan Emir Yıldırım exercises-dataset (MIT) and free-exercise-db-with-videos (MIT) form cues; some steps rewritten by GRAV to match the illustration. No third-party videos are included.", fontSize = 12.sp)
                library.forEach { e ->
                    Text("${e.name}: ${e.mediaCredit ?: "no illustration"} · Text: ${e.textCredit}", fontSize = 11.sp, color = c.muted)
                }
            }
        },
    )
}

// ---------------- Session player ----------------

/**
 * Full-screen player. Timed blocks count down and move on; rep blocks wait for "Done". Pause, skip and next are
 * always available. Leaving or backgrounding pauses and saves the position so the session can be resumed.
 */
@Composable
internal fun SessionPlayer(
    session: Session,
    day: DayPlan,
    library: List<Exercise>,
    store: DailyPrefs,
    log: MoveLog,
    onClose: () -> Unit,
) {
    val c = LocalGrav.current
    val byId = remember(library) { library.associateBy { it.id } }
    val saved = remember { store.resume(day.date) }
    var index by remember { mutableIntStateOf(saved?.block?.coerceIn(0, session.blocks.lastIndex) ?: 0) }
    var progress by remember { mutableStateOf(saved?.progress ?: SessionProgress()) }
    var left by remember { mutableStateOf(saved?.secondsLeft ?: session.blocks[index].seconds) }
    var running by remember { mutableStateOf(true) }
    var finished by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    val block = session.blocks[index]

    fun persist() { if (!finished) store.saveResume(DailyPrefs.Resume(day.date, index, left, progress)) }
    fun goTo(i: Int) {
        if (i > session.blocks.lastIndex) { finished = true; running = false; return }
        index = i; left = session.blocks[i].seconds; persist()
    }
    fun complete() { progress = progress.copy(done = progress.done + index, skipped = progress.skipped - index); goTo(index + 1) }
    fun skip() { progress = progress.copy(skipped = progress.skipped + index); goTo(index + 1) }

    // Pause and save whenever the app leaves the foreground.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { running = false; persist() } }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(index, running, finished) {
        while (running && !finished && (left ?: 0) > 0) {
            delay(1000)
            left = (left ?: 1) - 1
        }
        if (running && !finished && left == 0) complete()
    }
    BackHandler { if (finished) onClose() else { running = false; confirmExit = true } }

    Surface(Modifier.fillMaxSize(), color = c.bg) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Rounded.Close, "End session", { if (finished) onClose() else { running = false; confirmExit = true } }, size = 44.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    WidgetLabel(session.title, c.muted)
                    Text(if (finished) "Finished" else "${index + 1} of ${session.blocks.size}", color = c.ink, fontSize = 14.sp)
                }
            }
            // Segment bar of all blocks
            if (session.blocks.any { it.pace != null }) IntervalTimeline(session.blocks, if (finished) session.blocks.size else index)
            else Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth().height(6.dp)) {
                session.blocks.forEachIndexed { i, _ ->
                    val col = when {
                        i in progress.skipped -> c.faint
                        i in progress.done -> c.primary.accent
                        i == index && !finished -> c.ink
                        else -> c.faint.copy(alpha = 0.6f)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().background(col, CircleShape))
                }
            }

            if (finished) {
                FinishCard(session, progress, onSave = { log.add(day.date, session, progress); store.saveResume(null); onClose() }, onDiscard = { store.saveResume(null); onClose() })
                return@Column
            }

            val exercise = block.exerciseId?.let { byId[it] }
            Widget(Modifier.weight(1f), cornerRadius = 36.dp) {
                WidgetLabel(
                    when (block.kind) {
                        BlockKind.Warmup -> "Warm-up"; BlockKind.Cooldown -> "Cool-down"; BlockKind.Rest -> "Rest"
                        BlockKind.Interval -> block.pace?.label ?: "Interval"; BlockKind.Exercise -> "Exercise"
                    },
                    blockColors(block, c.spectrum).first(),
                )
                Text(block.label, fontSize = 22.sp, fontWeight = FontWeight.Medium, color = c.ink, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    when {
                        exercise != null && hasMedia(exercise) -> ExerciseAnimation(exercise, play = running, modifier = Modifier.fillMaxSize())
                        exercise != null -> NoMediaNote(Modifier.fillMaxWidth())
                        block.kind == BlockKind.Rest -> {
                            val next = session.blocks.getOrNull(index + 1)
                            Text(next?.let { "Next: ${it.label}" } ?: "Last one", color = c.muted, fontSize = 15.sp)
                        }
                        else -> Icon(
                            if (block.pace == Pace.Jog) Icons.AutoMirrored.Rounded.DirectionsRun else Icons.AutoMirrored.Rounded.DirectionsWalk,
                            null, tint = if (block.pace == Pace.Jog) c.primary.accent else c.ink, modifier = Modifier.size(96.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val total = block.seconds
                    ArcGauge(
                        progress = if (total != null && total > 0) (left ?: 0).toFloat() / total else 1f,
                        colors = blockColors(block, c.spectrum),
                        stroke = 9.dp, startAngle = -90f, sweep = 360f, knob = total != null,
                        modifier = Modifier.size(64.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    if (total != null) GaugeNumber(mmss(left ?: 0), size = 52.sp)
                    else { GaugeNumber((block.reps ?: 0).toString(), size = 52.sp); Spacer(Modifier.width(8.dp)); Text("reps", color = c.muted, fontSize = 15.sp) }
                }
                if (exercise != null) {
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.heightIn(max = 150.dp).verticalScroll(rememberScrollState())) {
                        exercise.steps.forEachIndexed { i, s -> Text("${i + 1}. $s", fontSize = 13.sp, color = c.ink, lineHeight = 18.sp) }
                        if (exercise.cues.isNotEmpty()) Text(exercise.cues.joinToString(" · "), fontSize = 12.sp, color = c.muted, modifier = Modifier.padding(top = 4.dp))
                    }
                } else if (block.pace != null) {
                    Text(
                        when (block.pace) {
                            Pace.Easy -> "Relaxed pace. You can talk easily."
                            Pace.Brisk -> "Purposeful pace. You can talk, but not sing."
                            Pace.Jog -> "Gentle jog. Slow down or walk if you can't speak in short sentences."
                        },
                        fontSize = 13.sp, color = c.muted,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                Chip("Skip", false, ::skip)
                Spacer(Modifier.weight(1f))
                if (block.seconds != null) {
                    RoundButton(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (running) "Pause" else "Resume", { running = !running; persist() }, filled = true, size = 60.dp)
                }
                RoundButton(if (block.seconds == null) Icons.Rounded.Check else Icons.Rounded.SkipNext, if (block.seconds == null) "Done" else "Next", ::complete, size = 52.dp)
            }
        }
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Leave this session?", fontWeight = FontWeight.Medium) },
            text = { Text("You can resume it later today, or save what you've done as a partial session.") },
            confirmButton = {
                TextButton(onClick = { confirmExit = false; persist(); onClose() }) { Text("Resume later", color = c.ink) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmExit = false
                    log.add(day.date, session, progress)
                    store.saveResume(null)
                    onClose()
                }) { Text("Save as partial", color = c.primary.accent) }
            },
        )
    }
}

@Composable
private fun FinishCard(session: Session, progress: SessionProgress, onSave: () -> Unit, onDiscard: () -> Unit) {
    val c = LocalGrav.current
    val status = progress.status(session)
    Widget(cornerRadius = 36.dp) {
        WidgetLabel(
            when (status) { SessionStatus.Completed -> "Completed"; SessionStatus.Partial -> "Partly done"; SessionStatus.NotStarted -> "Nothing done" },
            if (status == SessionStatus.Completed) c.spectrum.limeInk else c.muted,
        )
        Spacer(Modifier.height(10.dp))
        GaugeNumber((progress.activeSeconds(session) / 60).toString(), size = 56.sp, color = if (status == SessionStatus.Completed) c.spectrum.limeInk else c.ink)
        Text("active minutes", color = c.muted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        val skipped = progress.skipped.count { session.blocks.getOrNull(it)?.counts == true }
        if (skipped > 0) Text("$skipped block${if (skipped == 1) "" else "s"} skipped, so this is saved as partial.", color = c.muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        if (status == SessionStatus.NotStarted) {
            Button(onClick = onDiscard, shape = CircleShape, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.bg)) { Text("Close without saving") }
        } else {
            Button(onClick = onSave, shape = CircleShape, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = c.primary.accent, contentColor = Color.White)) {
                Text(if (status == SessionStatus.Completed) "Save session" else "Save as partial")
            }
        }
    }
}
