package com.grav.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

fun kg1(n: Double): String = String.format(Locale.getDefault(), "%.1f", n)
fun kg2(n: Double): String = String.format(Locale.getDefault(), "%.2f", n)
private val shortDate = DateTimeFormatter.ofPattern("d MMM")

// ---------- Building blocks ----------

@Composable
fun Widget(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalGrav.current
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), color = c.card, contentColor = c.ink) {
        Column(Modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp), content = content)
    }
}

@Composable
fun WidgetLabel(text: String, color: Color = LocalGrav.current.muted, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .6.sp, maxLines = 1)
}

/** "78.4 KG" style: a big tabular value followed by a small uppercase unit. */
@Composable
fun ValueText(value: String, unit: String?, size: TextUnit = 34.sp, color: Color = LocalGrav.current.ink, modifier: Modifier = Modifier) {
    val muted = LocalGrav.current.muted
    Text(buildAnnotatedString {
        append(value)
        if (unit != null) withStyle(SpanStyle(fontSize = size * .42f, color = muted, fontWeight = FontWeight.SemiBold)) { append(" " + unit.uppercase()) }
    }, modifier, color = color, fontSize = size, fontWeight = FontWeight.SemiBold, style = Tabular, maxLines = 1)
}

@Composable
fun StatusPill(text: String, color: Color, pulsing: Boolean = false) {
    val reduced = rememberReducedMotion()
    val alpha = if (pulsing && !reduced) {
        val t = rememberInfiniteTransition(label = "pulse")
        t.animateFloat(1f, .25f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulseAlpha").value
    } else 1f
    Row(Modifier.background(color.copy(alpha = .16f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(color.copy(alpha = alpha), CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(text.uppercase(), color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = .5.sp)
    }
}

// ---------- Home: weekly change hero ----------

/** Weekly kg change with the selected week, comparison week and a 14-day daily-average path. */
@Composable
fun WeeklyChangeWidget(progress: WeeklyProgress, daily: Map<LocalDate, Double>, offset: Int, onPrev: () -> Unit, onNext: () -> Unit) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val loss = progress.lostKg
    val accent = when { loss == null -> c.blue; abs(loss) < .05 -> c.cyan; loss > 0 -> c.green; else -> c.orange }
    val shown by animateFloatAsState(abs(loss ?: 0.0).toFloat(), gravSpring(reduced), label = "weekKg")
    val start = progress.start
    Widget {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrev, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.ChevronLeft, stringResource(R.string.week_prev), tint = c.muted) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                WidgetLabel(stringResource(when (offset) { 0 -> R.string.week_this; -1 -> R.string.week_last; else -> R.string.week_other }), accent)
                Text("${start.format(shortDate)} – ${start.plusDays(6).format(shortDate)}", color = c.muted, fontSize = 12.sp)
            }
            IconButton(onClick = onNext, enabled = offset < 0, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.ChevronRight, stringResource(R.string.week_next), tint = c.muted.copy(alpha = if (offset < 0) 1f else .3f))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                ValueText(if (loss == null) "—" else kg1(shown.toDouble()), if (loss == null) null else "kg", size = 58.sp,
                    modifier = Modifier.semantics { contentDescription = loss?.let { "${kg1(abs(it))} kilograms" } ?: "No weekly change yet" })
                Text(when {
                    loss == null -> "Your progress starts here"
                    abs(loss) < .05 -> "no change this week"
                    loss > 0 -> "down ${if (offset == 0) "this week" else "that week"}"
                    else -> "up ${if (offset == 0) "this week" else "that week"}"
                }, color = accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            if (loss != null && offset == 0) StatusPill(stringResource(R.string.so_far), c.yellow)
        }
        Spacer(Modifier.height(14.dp))
        val from = start.minusDays(7)
        val reveal = animatedFraction(1f, reduced, 120)
        val points = daily.filterKeys { !it.isBefore(from) && !it.isAfter(start.plusDays(6)) }.toSortedMap()
        Canvas(Modifier.fillMaxWidth().height(64.dp).clearAndSetSemantics { }) {
            val split = size.width / 2f
            drawLine(c.faint, Offset(split, 0f), Offset(split, size.height), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            if (points.isEmpty()) {
                drawLine(c.track, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx(), StrokeCap.Round)
                return@Canvas
            }
            val lo = points.values.min() - .2; val hi = points.values.max() + .2
            fun at(d: LocalDate, v: Double) = Offset(
                size.width * (ChronoUnit.DAYS.between(from, d).toFloat() + .5f) / 14f,
                (size.height - 6.dp.toPx() - (v - lo) / (hi - lo) * (size.height - 12.dp.toPx())).toFloat())
            val limitX = size.width * reveal
            var prev: Pair<LocalDate, Offset>? = null
            points.forEach { (d, v) ->
                val p = at(d, v)
                if (p.x > limitX) return@forEach
                prev?.let { (pd, pp) ->
                    if (pd.plusDays(1) == d) {
                        val col = if (d.isBefore(start)) c.muted else accent
                        drawLine(col.copy(alpha = .22f), pp, p, 9.dp.toPx(), StrokeCap.Round)
                        drawLine(col, pp, p, 3.dp.toPx(), StrokeCap.Round)
                    }
                }
                drawCircle(if (d.isBefore(start)) c.muted else accent, 3.dp.toPx(), p)
                prev = d to p
            }
            prev?.let { drawCircle(c.ink, 5.dp.toPx(), it.second); drawCircle(accent, 3.dp.toPx(), it.second) }
        }
        Spacer(Modifier.height(8.dp))
        Row {
            Text(progress.previousAverage?.let { stringResource(R.string.prev_avg, kg1(it)) } ?: stringResource(R.string.prev_none), Modifier.weight(1f), color = c.muted, fontSize = 12.sp, style = Tabular)
            Text(progress.average?.let { stringResource(R.string.this_avg, kg1(it)) } ?: stringResource(R.string.this_none), color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, style = Tabular)
        }
    }
}

// ---------- Home: weigh-in days (capsule bars) ----------

@Composable
fun WeighInsWidget(start: LocalDate, today: LocalDate, logged: Set<Int>, modifier: Modifier = Modifier) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val letters = listOf("M", "T", "W", "T", "F", "S", "S")
    val todayIndex = ChronoUnit.DAYS.between(start, today).toInt().takeIf { it in 0..6 }
    Widget(modifier.semantics(mergeDescendants = true) { contentDescription = "${logged.size} of 7 days with a weigh-in" }) {
        WidgetLabel(stringResource(R.string.widget_weighins), c.cyan)
        ValueText("${logged.size}/7", "days", size = 26.sp)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            letters.forEachIndexed { i, letter ->
                val fill = animatedFraction(if (i in logged) 1f else 0f, reduced, 60L * i)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.width(13.dp).height(56.dp).clip(RoundedCornerShape(50)).background(c.track)
                        .then(if (i == todayIndex) Modifier.border(1.5.dp, c.ink, RoundedCornerShape(50)) else Modifier),
                        contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(fill).clip(RoundedCornerShape(50)).background(Brush.verticalGradient(listOf(c.cyan, c.cyan.copy(alpha = .55f)))))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(letter, color = if (i == todayIndex) c.ink else c.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ---------- Home: goal gauge ----------

@Composable
fun GoalWidget(first: Double?, latest: Double?, goal: Double?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val progress = if (goal != null && first != null && latest != null && abs(first - goal) >= .05)
        ((first - latest) / (first - goal)).coerceIn(0.0, 1.0).toFloat() else null
    val needle = animatedFraction(progress ?: 0f, reduced, 200)
    val pct = progress?.let { (it * 100).toInt() }
    Widget(modifier.semantics(mergeDescendants = true) {
        contentDescription = if (pct == null) "No goal progress. Double tap to set a goal." else "$pct percent of the way to your goal of ${kg1(goal!!)} kilograms"
    }, onClick = onClick) {
        WidgetLabel(stringResource(R.string.widget_goal), c.green)
        ValueText(pct?.let { "$it" } ?: "—", if (pct != null) "%" else null, size = 26.sp)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 12.dp.toPx()
                val d = minOf(size.width, size.height * 2) - stroke
                val topLeft = Offset((size.width - d) / 2, size.height - d / 2)
                val zones = listOf(c.orange.copy(alpha = .55f) to .45f, c.yellow.copy(alpha = .7f) to .35f, c.green to .2f)
                var a = 180f
                zones.forEach { (col, share) ->
                    drawArc(col, a + 1f, 180f * share - 2f, false, topLeft, Size(d, d), style = Stroke(stroke))
                    a += 180f * share
                }
                if (progress != null) {
                    val ang = Math.toRadians(180.0 + 180.0 * needle)
                    val r = d / 2
                    val ctr = Offset(size.width / 2, size.height)
                    val tip = Offset(ctr.x + (r * cos(ang)).toFloat(), ctr.y + (r * sin(ang)).toFloat())
                    rotate((180f + 180f * needle) + 90f, tip) {
                        drawRoundRect(c.ink, Offset(tip.x - 2.5.dp.toPx(), tip.y - stroke * .9f), Size(5.dp.toPx(), stroke * 1.8f), CornerRadius(3.dp.toPx()))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row {
            Text(first?.let { kg1(it) } ?: "", Modifier.weight(1f), color = c.muted, fontSize = 11.sp, style = Tabular)
            Text(goal?.let { kg1(it) } ?: stringResource(R.string.set_goal), color = if (goal == null) c.green else c.muted, fontSize = 11.sp, style = Tabular)
        }
    }
}

// ---------- Home: latest weight capsule ----------

@Composable
fun LatestWidget(latest: Reading?, low: Double?, high: Double?) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val target = if (latest == null || low == null || high == null) 0f else if (high - low < .05) .5f else ((latest.kg - low) / (high - low)).toFloat()
    val f = animatedFraction(target, reduced, 260)
    Widget(Modifier.semantics(mergeDescendants = true) {
        contentDescription = latest?.let { "Latest weight ${kg1(it.kg)} kilograms. 28-day range ${kg1(low!!)} to ${kg1(high!!)}." } ?: "No weigh-ins yet"
    }) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                WidgetLabel(stringResource(R.string.widget_latest), c.lime)
                ValueText(latest?.let { kg1(it.kg) } ?: "—", if (latest != null) "kg" else null, size = 30.sp)
            }
            if (latest != null) Column(horizontalAlignment = Alignment.End) {
                Text("↓ ${kg1(low!!)}", color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, style = Tabular)
                Text("↑ ${kg1(high!!)}", color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, style = Tabular)
            }
        }
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(36.dp).clip(CircleShape).background(c.track)) {
            if (latest != null) {
                val w = maxOf(maxHeight, maxWidth * f)
                Box(Modifier.width(w).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(c.lime.copy(alpha = .25f), c.lime.copy(alpha = .9f)))))
                Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((w - maxHeight).roundToPx(), 0) }.size(maxHeight).padding(3.dp)
                    .background(c.lime, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MonitorWeight, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row {
            Text(stringResource(R.string.range_28), Modifier.weight(1f), color = c.muted, fontSize = 11.sp)
            Text(latest?.let { java.time.Instant.ofEpochMilli(it.timestamp).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE HH:mm")) + " · " + sourceLabel(it.source) } ?: "",
                color = c.muted, fontSize = 11.sp)
        }
    }
}

fun sourceLabel(source: String) = when (source) { "Xiaomi" -> "Scale"; else -> source }

// ---------- Progress: tide-style trend with point selection ----------

@Composable
fun TrendWidget(daily: Map<LocalDate, Double>, end: LocalDate, days: Int = 28) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val start = end.minusDays(days - 1L)
    val values = daily.filterKeys { !it.isBefore(start) && !it.isAfter(end) }.toSortedMap()
    var selected by remember(values) { mutableStateOf<LocalDate?>(null) }
    val reveal = animatedFraction(1f, reduced, 80)
    val measurer = rememberTextMeasurer()
    val sel = selected?.let { d -> values[d]?.let { d to it } }
    Widget {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                WidgetLabel(if (sel != null) sel.first.format(DateTimeFormatter.ofPattern("EEE d MMM")) else stringResource(R.string.widget_trend), c.blue)
                ValueText(sel?.let { kg1(it.second) } ?: values.values.lastOrNull()?.let { kg1(it) } ?: "—", if (values.isEmpty()) null else "kg", size = 30.sp)
            }
            Text(stringResource(R.string.days_logged, values.size, days), color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))
        val desc = if (values.isEmpty()) "No weight readings in the last $days days" else "${values.size} daily averages from ${kg1(values.values.first())} to ${kg1(values.values.last())} kilograms. Tap the chart to read a day."
        Canvas(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = desc }
            .pointerInput(values) {
                fun pick(x: Float) {
                    val idx = (x / size.width * days).toInt().coerceIn(0, days - 1)
                    val d = start.plusDays(idx.toLong())
                    selected = values.keys.minByOrNull { abs(ChronoUnit.DAYS.between(it, d)) }
                }
                detectTapGestures { pick(it.x) }
            }
            .pointerInput(values) {
                detectDragGestures(onDragEnd = {}) { change, _ ->
                    val idx = (change.position.x / size.width * days).toInt().coerceIn(0, days - 1)
                    val d = start.plusDays(idx.toLong())
                    selected = values.keys.minByOrNull { abs(ChronoUnit.DAYS.between(it, d)) }
                }
            }) {
            val labelH = 16.dp.toPx()
            val chartH = size.height - labelH
            // Week grid + date labels
            for (w in 0..3) {
                val x = size.width * (w * 7f) / days
                drawLine(c.faint, Offset(x, 0f), Offset(x, chartH), 1.dp.toPx())
                val t = measurer.measure(start.plusDays(w * 7L).format(shortDate), TextStyle(color = c.muted, fontSize = 10.sp))
                drawText(t, topLeft = Offset(x + 4.dp.toPx(), chartH + 3.dp.toPx()))
            }
            if (values.isEmpty()) return@Canvas
            val lo = values.values.min() - .3; val hi = values.values.max() + .3
            fun pt(d: LocalDate, v: Double) = Offset(size.width * (ChronoUnit.DAYS.between(start, d) + .5f) / days,
                (chartH - 8.dp.toPx() - (v - lo) / (hi - lo) * (chartH - 16.dp.toPx())).toFloat())
            // Runs of consecutive days: gradient area + line. Gaps stay visibly empty.
            val runs = mutableListOf<MutableList<Pair<LocalDate, Double>>>()
            values.forEach { (d, v) -> if (runs.lastOrNull()?.last()?.first?.plusDays(1) == d) runs.last().add(d to v) else runs.add(mutableListOf(d to v)) }
            val limit = size.width * reveal
            runs.forEach { run ->
                val pts = run.map { pt(it.first, it.second) }.filter { it.x <= limit }
                if (pts.size >= 2) {
                    val line = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
                    val area = Path().apply { addPath(line); lineTo(pts.last().x, chartH); lineTo(pts.first().x, chartH); close() }
                    drawPath(area, Brush.verticalGradient(listOf(c.blue.copy(alpha = .55f), c.blue.copy(alpha = 0f)), 0f, chartH))
                    drawPath(line, c.blue, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                }
                pts.forEach { drawCircle(c.ink.copy(alpha = .9f), 2.5.dp.toPx(), it) }
            }
            sel?.let { (d, v) ->
                val p = pt(d, v)
                drawLine(c.ink, Offset(p.x, 0f), Offset(p.x, chartH), 1.5.dp.toPx())
                drawCircle(c.ink, 6.dp.toPx(), p); drawCircle(c.blue, 3.5.dp.toPx(), p)
            }
        }
    }
}

// ---------- Progress: weekly average bars ----------

@Composable
fun WeeklyBarsWidget(weeks: List<WeeklyProgress>) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val reveal = animatedFraction(1f, reduced, 140)
    val current = weeks.last()
    val measurer = rememberTextMeasurer()
    Widget {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                WidgetLabel(stringResource(R.string.widget_weekly_avg), c.purple)
                ValueText(current.average?.let { kg1(it) } ?: "—", if (current.average != null) "kg" else null, size = 30.sp)
            }
            current.lostKg?.let { val down = it > 0
                Text((if (down) "−" else "+") + kg1(abs(it)), color = if (down) c.green else c.orange, fontSize = 15.sp, fontWeight = FontWeight.Bold, style = Tabular)
            }
        }
        Spacer(Modifier.height(12.dp))
        val avgs = weeks.mapNotNull { it.average }
        Canvas(Modifier.fillMaxWidth().height(120.dp).semantics {
            contentDescription = weeks.joinToString { w -> "Week of ${w.start.format(shortDate)}: " + (w.average?.let { "${kg1(it)} kilograms" } ?: "no readings") }
        }) {
            val labelH = 16.dp.toPx()
            val chartH = size.height - labelH
            val slot = size.width / weeks.size
            val barW = slot * .62f
            val lo = (avgs.minOrNull() ?: 0.0) - .6; val hi = (avgs.maxOrNull() ?: 1.0) + .2
            weeks.forEachIndexed { i, w ->
                val x = i * slot + (slot - barW) / 2
                val isCurrent = i == weeks.lastIndex
                val lbl = measurer.measure(w.start.format(shortDate), TextStyle(color = if (isCurrent) c.ink else c.muted, fontSize = 10.sp))
                drawText(lbl, topLeft = Offset(x + (barW - lbl.size.width) / 2, chartH + 3.dp.toPx()))
                val v = w.average
                if (v == null) {
                    drawRoundRect(c.faint, Offset(x, chartH - 18.dp.toPx()), Size(barW, 18.dp.toPx()), CornerRadius(5.dp.toPx()),
                        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))))
                    return@forEachIndexed
                }
                val h = ((v - lo) / (hi - lo) * chartH).toFloat().coerceAtLeast(8.dp.toPx()) * reveal
                val col = when { isCurrent -> c.ink; w.lostKg == null -> c.muted.copy(alpha = .6f); w.lostKg!! > 0 -> c.green.copy(alpha = .75f); else -> c.orange.copy(alpha = .75f) }
                drawRoundRect(Brush.verticalGradient(listOf(col, col.copy(alpha = col.alpha * .45f)), chartH - h, chartH), Offset(x, chartH - h), Size(barW, h), CornerRadius(5.dp.toPx()))
            }
        }
    }
}

// ---------- Scale: analog tape dial ----------

/**
 * A mechanical-scale tape that rotates under a fixed red needle. [kg] null draws the dial dimmed
 * around [rest] so no reading is implied before the scale actually sends one.
 */
@Composable
fun ScaleDial(kg: Double?, rest: Double, modifier: Modifier = Modifier) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val anim = remember { Animatable(rest.toFloat()) }
    LaunchedEffect(kg, rest) {
        val target = (kg ?: rest).toFloat()
        if (reduced) anim.snapTo(target) else anim.animateTo(target, androidx.compose.animation.core.spring(dampingRatio = .55f, stiffness = 90f))
    }
    val measurer = rememberTextMeasurer()
    val active = kg != null
    val alphaFace by animateFloatAsState(if (active) 1f else .4f, label = "dialAlpha")
    Canvas(modifier.fillMaxWidth().height(190.dp).clearAndSetSemantics { }) {
        val v = anim.value.toDouble()
        val radius = size.width * .78f
        val ctr = Offset(size.width / 2, radius + 26.dp.toPx())
        val degPerKg = 3.2
        val tickCol = c.ink.copy(alpha = alphaFace)
        var k = floor(v - 24)
        while (k <= v + 24) {
            val deg = (k - v) * degPerKg
            if (abs(deg) <= 64) {
                val major = abs(k % 5) < 1e-6
                val half = abs(k % 1) < 1e-6
                val len = when { major -> 26.dp.toPx(); half -> 15.dp.toPx(); else -> 9.dp.toPx() }
                val a = Math.toRadians(deg - 90)
                val o = Offset(ctr.x + (radius * cos(a)).toFloat(), ctr.y + (radius * sin(a)).toFloat())
                val i2 = Offset(ctr.x + ((radius - len) * cos(a)).toFloat(), ctr.y + ((radius - len) * sin(a)).toFloat())
                val fade = (1f - (abs(deg) / 64f).toFloat()).coerceIn(0f, 1f)
                drawLine(tickCol.copy(alpha = tickCol.alpha * (.25f + .75f * fade)), o, i2, (if (major) 2.5 else 1.4).dp.toPx(), StrokeCap.Round)
                if (major) {
                    val t = measurer.measure(k.toInt().toString(), TextStyle(color = tickCol.copy(alpha = tickCol.alpha * (.3f + .7f * fade)), fontSize = 22.sp, fontWeight = FontWeight.SemiBold))
                    val lr = radius - 46.dp.toPx()
                    val lp = Offset(ctr.x + (lr * cos(a)).toFloat(), ctr.y + (lr * sin(a)).toFloat())
                    rotate(deg.toFloat(), lp) { drawText(t, topLeft = Offset(lp.x - t.size.width / 2, lp.y - t.size.height / 2)) }
                }
            }
            k += .5
        }
        // Fixed needle
        val top = Offset(ctr.x, ctr.y - radius - 6.dp.toPx())
        drawLine(c.red, top, Offset(ctr.x, size.height), 3.dp.toPx(), StrokeCap.Round)
        drawCircle(c.red, 5.dp.toPx(), top)
    }
}

