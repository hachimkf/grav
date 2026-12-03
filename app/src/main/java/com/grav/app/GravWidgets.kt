package com.grav.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

fun kg1(n: Double): String = String.format(Locale.getDefault(), "%.1f", n)
fun kg2(n: Double): String = String.format(Locale.getDefault(), "%.2f", n)
private val shortDate = DateTimeFormatter.ofPattern("d MMM")

// ---------- M3 Expressive Organic Shapes ----------

/** Material 3 Expressive scalloped "Sunny / Cookie" shape for hero scores and badges. */
fun scallopedShape(lobes: Int = 10, depth: Float = 0.085f): Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val baseR = minOf(cx, cy) * (1f - depth)
    val amp = minOf(cx, cy) * depth
    val steps = lobes * 16
    for (i in 0..steps) {
        val theta = (2.0 * PI * i) / steps
        val r = baseR + amp * cos(lobes * theta).toFloat()
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Material 3 Expressive 4-lobe soft clover shape for icon containers. */
fun cloverShape(): Shape = scallopedShape(lobes = 4, depth = 0.11f)

fun metricIcon(id: MetricId): ImageVector = when (id) {
    MetricId.BodyFat -> Icons.Rounded.LocalFireDepartment
    MetricId.SkeletalMuscle -> Icons.Rounded.FitnessCenter
    MetricId.BodyWater -> Icons.Rounded.WaterDrop
    MetricId.Bmi -> Icons.Rounded.Speed
    MetricId.VisceralFat -> Icons.Rounded.FavoriteBorder
    MetricId.Bmr -> Icons.Rounded.Bolt
    MetricId.BoneMass -> Icons.Rounded.AccessibilityNew
    MetricId.Protein -> Icons.Rounded.Science
    MetricId.LeanMass -> Icons.AutoMirrored.Rounded.DirectionsRun
    MetricId.MetabolicAge -> Icons.Rounded.AutoAwesome
    MetricId.IdealWeight -> Icons.Rounded.Flag
    MetricId.Impedance -> Icons.Rounded.Sensors
}

// ---------- Core Expressive Building Blocks ----------

@Composable
fun Widget(
    modifier: Modifier = Modifier,
    containerColor: Color = LocalGrav.current.card,
    contentColor: Color = LocalGrav.current.ink,
    cornerRadius: Dp = 28.dp,
    padding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(
            Modifier
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(padding),
            content = content,
        )
    }
}

@Composable
fun WidgetLabel(text: String, color: Color = LocalGrav.current.muted, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Expressive big tabular figure followed by an uppercase unit. */
@Composable
fun ValueText(
    value: String,
    unit: String?,
    size: TextUnit = 34.sp,
    color: Color = LocalGrav.current.ink,
    unitColor: Color = color.copy(alpha = 0.62f),
    modifier: Modifier = Modifier,
) {
    Text(
        buildAnnotatedString {
            append(value)
            if (!unit.isNullOrBlank()) {
                withStyle(SpanStyle(fontSize = size * 0.42f, color = unitColor, fontWeight = FontWeight.Bold)) {
                    append(" $unit")
                }
            }
        },
        modifier = modifier,
        color = color,
        fontSize = size,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.6).sp,
        style = Tabular,
        maxLines = 1,
    )
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    containerColor: Color = color.copy(alpha = 0.16f),
    pulsing: Boolean = false,
    showDot: Boolean = true,
) {
    val reduced = rememberReducedMotion()
    val alpha = if (pulsing && !reduced) {
        val t = rememberInfiniteTransition(label = "pulse")
        t.animateFloat(1f, 0.25f, infiniteRepeatable(tween(720), RepeatMode.Reverse), label = "pulseAlpha").value
    } else 1f
    Row(
        Modifier
            .background(containerColor, CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showDot) {
            Box(Modifier.size(7.dp).background(color.copy(alpha = alpha), CircleShape))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.3.sp,
            maxLines = 1,
        )
    }
}

/** Material 3 Expressive wavy linear progress track (animated sinusoidal active stroke). */
@Composable
fun WavyLinearProgress(
    progress: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    animateWave: Boolean = true,
) {
    val reduced = rememberReducedMotion()
    val animProgress = animatedFraction(progress.coerceIn(0f, 1f), reduced, 100)
    val phase = if (animateWave && !reduced) {
        val t = rememberInfiniteTransition(label = "wave")
        t.animateFloat(0f, (2.0 * PI).toFloat(), infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "wavePhase").value
    } else 0f

    Canvas(modifier.fillMaxWidth().height(14.dp).clearAndSetSemantics { }) {
        val cy = size.height / 2f
        val stroke = 4.dp.toPx()
        val amp = 2.6.dp.toPx()
        val waveLen = 22.dp.toPx()
        val activeEnd = (size.width * animProgress).coerceIn(0f, size.width)

        // Inactive straight track
        val gap = if (activeEnd > 0f && activeEnd < size.width) 6.dp.toPx() else 0f
        if (activeEnd + gap < size.width) {
            drawLine(
                color = trackColor,
                start = Offset(activeEnd + gap, cy),
                end = Offset(size.width, cy),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }

        // Active wavy stroke
        if (activeEnd > 2f) {
            val path = Path()
            val step = 2.dp.toPx()
            var x = 0f
            var first = true
            while (x <= activeEnd) {
                val y = cy + sin((x / waveLen) * 2.0 * PI - phase).toFloat() * amp
                if (first) {
                    path.moveTo(x, y); first = false
                } else {
                    path.lineTo(x, y)
                }
                x += step
            }
            val endY = cy + sin((activeEnd / waveLen) * 2.0 * PI - phase).toFloat() * amp
            path.lineTo(activeEnd, endY)
            drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }
    }
}

/** Google Health-style 3-band range bar with highlighted optimal band and spring-animated marker. */
@Composable
fun SegmentedRangeBar(
    fraction: Float,
    optimalStart: Float,
    optimalEnd: Float,
    accent: Color,
    trackColor: Color,
    markerColor: Color = LocalGrav.current.ink,
    modifier: Modifier = Modifier,
) {
    val reduced = rememberReducedMotion()
    val pos = animatedFraction(fraction.coerceIn(0f, 1f), reduced, 120)
    Canvas(modifier.fillMaxWidth().height(18.dp).clearAndSetSemantics { }) {
        val barH = 7.dp.toPx()
        val y = (size.height - barH) / 2f
        val gap = 3.dp.toPx()
        val r = CornerRadius(barH / 2f, barH / 2f)
        val s1 = (size.width * optimalStart.coerceIn(0.05f, 0.85f))
        val s2 = (size.width * optimalEnd.coerceIn(optimalStart + 0.1f, 0.96f))

        // Low band
        if (s1 > gap) {
            drawRoundRect(trackColor, Offset(0f, y), Size(s1 - gap, barH), r)
        }
        // Optimal band (tinted with accent)
        drawRoundRect(accent.copy(alpha = 0.42f), Offset(s1, y), Size((s2 - s1).coerceAtLeast(4f), barH), r)
        // High band
        if (size.width - s2 > gap) {
            drawRoundRect(trackColor, Offset(s2 + gap, y), Size((size.width - s2 - gap).coerceAtLeast(0f), barH), r)
        }
        // Marker pill
        val mx = (pos * size.width).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
        drawCircle(markerColor, 7.dp.toPx(), Offset(mx, size.height / 2f))
        drawCircle(accent, 4.dp.toPx(), Offset(mx, size.height / 2f))
    }
}

// ---------- Home: Expressive Hero (Weekly Change + Body Score) ----------

@Composable
fun WeeklyChangeWidget(
    progress: WeeklyProgress,
    daily: Map<LocalDate, Double>,
    offset: Int,
    composition: BodyComposition?,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val loss = progress.lostKg
    val tone = when {
        loss == null -> c.primary
        abs(loss) < 0.05 -> c.water
        loss > 0 -> c.vitality
        else -> c.metabolism
    }
    val shown by animateFloatAsState(abs(loss ?: 0.0).toFloat(), gravSpring(reduced), label = "weekKg")
    val start = progress.start

    Widget(
        containerColor = tone.container,
        contentColor = tone.onContainer,
        cornerRadius = 32.dp,
        padding = 20.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = onPrev,
                shape = CircleShape,
                color = tone.onContainer.copy(alpha = 0.08f),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.ChevronLeft, stringResource(R.string.week_prev), tint = tone.onContainer)
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                WidgetLabel(
                    stringResource(when (offset) { 0 -> R.string.week_this; -1 -> R.string.week_last; else -> R.string.week_other }),
                    tone.accent,
                )
                Text(
                    "${start.format(shortDate)} – ${start.plusDays(6).format(shortDate)}",
                    color = tone.onContainer.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Surface(
                onClick = onNext,
                enabled = offset < 0,
                shape = CircleShape,
                color = tone.onContainer.copy(alpha = if (offset < 0) 0.08f else 0.03f),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        stringResource(R.string.week_next),
                        tint = tone.onContainer.copy(alpha = if (offset < 0) 1f else 0.25f),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                ValueText(
                    value = if (loss == null) "—" else kg1(shown.toDouble()),
                    unit = if (loss == null) null else "KG",
                    size = 54.sp,
                    color = tone.onContainer,
                    unitColor = tone.onContainer.copy(alpha = 0.6f),
                    modifier = Modifier.semantics {
                        contentDescription = loss?.let { "${kg1(abs(it))} kilograms" } ?: "No weekly change yet"
                    },
                )
                Text(
                    when {
                        loss == null -> "Your progress starts here"
                        abs(loss) < 0.05 -> "steady this week"
                        loss > 0 -> "down ${if (offset == 0) "this week" else "that week"}"
                        else -> "up ${if (offset == 0) "this week" else "that week"}"
                    },
                    color = tone.accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (loss != null && offset == 0) {
                    Spacer(Modifier.height(6.dp))
                    StatusPill(
                        text = stringResource(R.string.so_far),
                        color = tone.onContainer,
                        containerColor = tone.onContainer.copy(alpha = 0.10f),
                    )
                }
            }

            // Expressive M3E Scalloped Body Score Badge when Xiaomi Scale 2 BIA data is present
            if (composition != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(78.dp)
                            .clip(scallopedShape(10, 0.085f))
                            .background(tone.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "${composition.bodyScore}",
                                color = c.onAccent,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                style = Tabular,
                            )
                            Text(
                                "SCORE",
                                color = c.onAccent.copy(alpha = 0.85f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        composition.bodyType,
                        color = tone.onContainer,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // 14-day smooth sparkline comparing previous week & selected week
        val from = start.minusDays(7)
        val reveal = animatedFraction(1f, reduced, 100)
        val points = daily.filterKeys { !it.isBefore(from) && !it.isAfter(start.plusDays(6)) }.toSortedMap()
        Canvas(Modifier.fillMaxWidth().height(64.dp).clearAndSetSemantics { }) {
            val split = size.width / 2f
            drawLine(
                tone.onContainer.copy(alpha = 0.16f),
                Offset(split, 0f),
                Offset(split, size.height),
                1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
            )
            if (points.isEmpty()) {
                drawLine(
                    tone.onContainer.copy(alpha = 0.15f),
                    Offset(0f, size.height / 2f),
                    Offset(size.width, size.height / 2f),
                    3.dp.toPx(),
                    StrokeCap.Round,
                )
                return@Canvas
            }
            val lo = points.values.min() - 0.25
            val hi = points.values.max() + 0.25
            fun at(d: LocalDate, v: Double) = Offset(
                size.width * (ChronoUnit.DAYS.between(from, d).toFloat() + 0.5f) / 14f,
                (size.height - 7.dp.toPx() - (v - lo) / (hi - lo) * (size.height - 14.dp.toPx())).toFloat(),
            )
            val limitX = size.width * reveal
            var prev: Pair<LocalDate, Offset>? = null
            points.forEach { (d, v) ->
                val p = at(d, v)
                if (p.x > limitX) return@forEach
                prev?.let { (pd, pp) ->
                    if (pd.plusDays(1) == d) {
                        val col = if (d.isBefore(start)) tone.onContainer.copy(alpha = 0.42f) else tone.accent
                        val midX = (pp.x + p.x) / 2f
                        val curve = Path().apply {
                            moveTo(pp.x, pp.y)
                            cubicTo(midX, pp.y, midX, p.y, p.x, p.y)
                        }
                        drawPath(curve, col.copy(alpha = 0.22f), style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
                        drawPath(curve, col, style = Stroke(3.2.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
                drawCircle(if (d.isBefore(start)) tone.onContainer.copy(alpha = 0.48f) else tone.accent, 3.2.dp.toPx(), p)
                prev = d to p
            }
            prev?.let {
                drawCircle(tone.container, 6.dp.toPx(), it.second)
                drawCircle(tone.accent, 4.dp.toPx(), it.second)
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                progress.previousAverage?.let { stringResource(R.string.prev_avg, kg1(it)) } ?: stringResource(R.string.prev_none),
                Modifier.weight(1f),
                color = tone.onContainer.copy(alpha = 0.72f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                style = Tabular,
            )
            Text(
                progress.average?.let { stringResource(R.string.this_avg, kg1(it)) } ?: stringResource(R.string.this_none),
                color = tone.onContainer,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                style = Tabular,
            )
        }
    }
}

// ---------- Home: Expressive Bento Row (Weigh-ins + Goal) ----------

@Composable
fun WeighInsWidget(start: LocalDate, today: LocalDate, logged: Set<Int>, modifier: Modifier = Modifier) {
    val c = LocalGrav.current
    val tone = c.water
    val reduced = rememberReducedMotion()
    val letters = listOf("M", "T", "W", "T", "F", "S", "S")
    val todayIndex = ChronoUnit.DAYS.between(start, today).toInt().takeIf { it in 0..6 }

    Widget(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "${logged.size} of 7 days with a weigh-in"
        },
        containerColor = tone.container,
        contentColor = tone.onContainer,
        cornerRadius = 26.dp,
        padding = 16.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).clip(cloverShape()).background(tone.accent.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.CalendarToday, null, tint = tone.accent, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(8.dp))
            WidgetLabel(stringResource(R.string.widget_weighins), tone.onContainer.copy(alpha = 0.8f))
        }
        Spacer(Modifier.height(8.dp))
        ValueText("${logged.size}/7", "DAYS", size = 26.sp, color = tone.onContainer, unitColor = tone.onContainer.copy(alpha = 0.6f))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            letters.forEachIndexed { i, letter ->
                val fill = animatedFraction(if (i in logged) 1f else 0f, reduced, 55L * i)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .width(14.dp)
                            .height(52.dp)
                            .clip(CircleShape)
                            .background(tone.onContainer.copy(alpha = 0.10f))
                            .then(if (i == todayIndex) Modifier.border(1.6.dp, tone.onContainer, CircleShape) else Modifier),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(fill)
                                .clip(CircleShape)
                                .background(tone.accent),
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        letter,
                        color = if (i == todayIndex) tone.onContainer else tone.onContainer.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        fontWeight = if (i == todayIndex) FontWeight.ExtraBold else FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
fun GoalWidget(first: Double?, latest: Double?, goal: Double?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LocalGrav.current
    val tone = c.vitality
    val reduced = rememberReducedMotion()
    val progress = if (goal != null && first != null && latest != null && abs(first - goal) >= 0.05) {
        ((first - latest) / (first - goal)).coerceIn(0.0, 1.0).toFloat()
    } else null
    val needle = animatedFraction(progress ?: 0f, reduced, 180)
    val pct = progress?.let { (it * 100).toInt() }
    val remaining = if (goal != null && latest != null) latest - goal else null

    Widget(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = if (pct == null) "No goal progress. Double tap to set a goal."
            else "$pct percent of the way to your goal of ${kg1(goal!!)} kilograms"
        },
        containerColor = tone.container,
        contentColor = tone.onContainer,
        cornerRadius = 26.dp,
        padding = 16.dp,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).clip(scallopedShape(8, 0.09f)).background(tone.accent.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Flag, null, tint = tone.accent, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(8.dp))
            WidgetLabel(stringResource(R.string.widget_goal), tone.onContainer.copy(alpha = 0.8f))
        }
        Spacer(Modifier.height(8.dp))
        ValueText(
            pct?.let { "$it" } ?: "—",
            if (pct != null) "%" else null,
            size = 26.sp,
            color = tone.onContainer,
            unitColor = tone.onContainer.copy(alpha = 0.6f),
        )
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 10.dp.toPx()
                val bottomInset = 8.dp.toPx()
                val availH = (size.height - bottomInset).coerceAtLeast(24f)
                val d = minOf(size.width - stroke, availH * 2f - stroke)
                val arcBottomY = size.height - bottomInset
                val topLeft = Offset((size.width - d) / 2f, arcBottomY - d / 2f)
                drawArc(
                    tone.onContainer.copy(alpha = 0.12f),
                    180f,
                    180f,
                    false,
                    topLeft,
                    Size(d, d),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                if (progress != null) {
                    drawArc(
                        tone.accent,
                        180f,
                        (180f * needle).coerceAtLeast(4f),
                        false,
                        topLeft,
                        Size(d, d),
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                    val ang = Math.toRadians(180.0 + 180.0 * needle)
                    val r = d / 2f
                    val ctr = Offset(size.width / 2f, arcBottomY)
                    val tip = Offset(ctr.x + (r * cos(ang)).toFloat(), ctr.y + (r * sin(ang)).toFloat())
                    drawCircle(tone.onContainer, 6.5.dp.toPx(), tip)
                    drawCircle(tone.container, 3.2.dp.toPx(), tip)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                remaining?.let {
                    if (abs(it) < 0.1) "Goal hit!" else "${kg1(abs(it))} kg left"
                } ?: (first?.let { kg1(it) } ?: ""),
                Modifier.weight(1f),
                color = tone.onContainer.copy(alpha = 0.72f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                style = Tabular,
                maxLines = 1,
            )
            Text(
                goal?.let { "${kg1(it)} kg" } ?: stringResource(R.string.set_goal),
                color = tone.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                style = Tabular,
            )
        }
    }
}

// ---------- Home: Latest Weight Expressive Card ----------

@Composable
fun LatestWidget(latest: Reading?, low: Double?, high: Double?) {
    val c = LocalGrav.current
    val target = if (latest == null || low == null || high == null) 0f
    else if (high - low < 0.05) 0.5f
    else ((latest.kg - low) / (high - low)).toFloat()

    Widget(containerColor = c.card, contentColor = c.ink, cornerRadius = 28.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WidgetLabel(stringResource(R.string.widget_latest), c.primary.accent)
                    if (latest?.impedance != null) {
                        StatusPill(
                            text = "BIA ${latest.impedance} Ω",
                            color = c.muscle.accent,
                            containerColor = c.muscle.container,
                            showDot = false,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                ValueText(latest?.let { kg1(it.kg) } ?: "—", if (latest != null) "KG" else null, size = 34.sp)
            }
            if (latest != null && low != null && high != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text("Low ${kg1(low)}", color = c.vitality.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = Tabular)
                    Text("High ${kg1(high)}", color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, style = Tabular)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        WavyLinearProgress(
            progress = if (latest != null) target.coerceIn(0.08f, 0.96f) else 0f,
            color = c.primary.accent,
            trackColor = c.track,
            animateWave = false,
        )
        Spacer(Modifier.height(8.dp))
        Row {
            Text(stringResource(R.string.range_28), Modifier.weight(1f), color = c.muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Text(
                latest?.let {
                    java.time.Instant.ofEpochMilli(it.timestamp).atZone(java.time.ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("EEE HH:mm")) + " · " + sourceLabel(it.source)
                } ?: "",
                color = c.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

fun sourceLabel(source: String) = when (source) {
    "Xiaomi" -> "Xiaomi Scale 2"
    else -> source
}

// ---------- Home: Google Health Body Composition Suite (Xiaomi Scale 2 Sensors) ----------

@Composable
fun BodyCompositionSummaryCard(comp: BodyComposition) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val reveal = animatedFraction(1f, reduced, 140)
    val muscleShare = (comp.skeletalMuscleKg / comp.weightKg).toFloat().coerceIn(0.15f, 0.60f)
    val fatShare = (comp.fatMassKg / comp.weightKg).toFloat().coerceIn(0.04f, 0.55f)
    val boneShare = (comp.boneMassKg / comp.weightKg).toFloat().coerceIn(0.02f, 0.10f)
    val otherShare = (1f - muscleShare - fatShare - boneShare).coerceAtLeast(0.08f)

    Widget(containerColor = c.card, contentColor = c.ink, cornerRadius = 28.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                WidgetLabel("Body composition", c.muscle.accent)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${comp.bodyType} · Score ${comp.bodyScore}/100",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.ink,
                )
            }
            StatusPill(
                text = "${comp.impedanceOhms} Ω BIA",
                color = c.primary.accent,
                containerColor = c.primary.container,
                showDot = false,
            )
        }

        Spacer(Modifier.height(14.dp))

        // Expressive segmented stacked composition bar
        Row(
            Modifier.fillMaxWidth().height(16.dp).clip(CircleShape),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(Modifier.weight((muscleShare * reveal).coerceAtLeast(0.01f)).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(c.muscle.accent))
            Box(Modifier.weight((otherShare * reveal).coerceAtLeast(0.01f)).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(c.water.accent))
            Box(Modifier.weight((fatShare * reveal).coerceAtLeast(0.01f)).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(c.fat.accent))
            Box(Modifier.weight((boneShare * reveal).coerceAtLeast(0.01f)).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(c.bone.accent))
        }

        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            CompositionLegendDot("Muscle", "${kg1(comp.skeletalMuscleKg)} kg", c.muscle.accent)
            CompositionLegendDot("Water", "${kg1(comp.bodyWaterPct)}%", c.water.accent)
            CompositionLegendDot("Fat", "${kg1(comp.bodyFatPct)}%", c.fat.accent)
            CompositionLegendDot("Bone", "${kg1(comp.boneMassKg)} kg", c.bone.accent)
        }
    }
}

@Composable
private fun CompositionLegendDot(label: String, value: String, color: Color) {
    val c = LocalGrav.current
    Column(horizontalAlignment = Alignment.Start) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(color, CircleShape))
            Spacer(Modifier.width(5.dp))
            Text(label, fontSize = 11.sp, color = c.muted, fontWeight = FontWeight.SemiBold)
        }
        Text(value, fontSize = 13.sp, color = c.ink, fontWeight = FontWeight.Bold, style = Tabular)
    }
}

/** 2-column Google Health / M3 Expressive metric bento tile. */
@Composable
fun BodyMetricTile(
    insight: MetricInsight,
    modifier: Modifier = Modifier,
    useWavyBar: Boolean = false,
    onClick: () -> Unit,
) {
    val c = LocalGrav.current
    val tone = c.forCategory(insight.id.category)
    val zoneTone = c.forZone(insight.zone)

    Widget(
        modifier = modifier,
        containerColor = c.card,
        contentColor = c.ink,
        cornerRadius = 24.dp,
        padding = 15.dp,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(if (useWavyBar) scallopedShape(8, 0.08f) else cloverShape())
                    .background(tone.container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(metricIcon(insight.id), null, tint = tone.accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(1f))
            StatusPill(
                text = insight.zoneLabel,
                color = zoneTone.accent,
                containerColor = zoneTone.container,
                showDot = false,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            insight.id.shortTitle,
            color = c.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ValueText(
            value = insight.formattedValue,
            unit = insight.id.unit.ifBlank { null },
            size = 26.sp,
            color = c.ink,
        )
        Text(
            insight.secondaryText,
            color = c.muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        if (useWavyBar) {
            WavyLinearProgress(
                progress = insight.rangeFraction,
                color = tone.accent,
                trackColor = c.track,
                animateWave = false,
            )
        } else {
            SegmentedRangeBar(
                fraction = insight.rangeFraction,
                optimalStart = insight.optimalStart,
                optimalEnd = insight.optimalEnd,
                accent = tone.accent,
                trackColor = c.track,
            )
        }
    }
}

/** Expressive tonal prompt card guiding user to complete profile biometrics or step barefoot on Scale 2. */
@Composable
fun GuidanceCalloutCard(
    icon: ImageVector,
    eyebrow: String,
    title: String,
    body: String,
    actionLabel: String,
    tone: ExpressiveTone,
    onAction: () -> Unit,
) {
    val onAccent = LocalGrav.current.onAccent
    Widget(containerColor = tone.container, contentColor = tone.onContainer, cornerRadius = 28.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(scallopedShape(10, 0.08f)).background(tone.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = onAccent, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                WidgetLabel(eyebrow, tone.accent)
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = tone.onContainer)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(body, color = tone.onContainer.copy(alpha = 0.82f), fontSize = 13.sp, lineHeight = 19.sp)
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onAction,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = tone.accent, contentColor = onAccent),
        ) {
            Text(actionLabel, fontWeight = FontWeight.Bold)
        }
    }
}

// ---------- Google Health-style Metric Detail Bottom Sheet ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricDetailBottomSheet(
    insight: MetricInsight,
    onDismiss: () -> Unit,
) {
    val c = LocalGrav.current
    val tone = c.forCategory(insight.id.category)
    val zoneTone = c.forZone(insight.zone)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        contentColor = c.ink,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).clip(scallopedShape(10, 0.08f)).background(tone.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(metricIcon(insight.id), null, tint = tone.accent, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(insight.id.title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = c.ink)
                    Text(insight.secondaryText, fontSize = 13.sp, color = c.muted)
                }
                StatusPill(insight.zoneLabel, zoneTone.accent, zoneTone.container, showDot = false)
            }

            ValueText(
                value = insight.formattedValue,
                unit = insight.id.unit.ifBlank { null },
                size = 46.sp,
                color = tone.accent,
                unitColor = c.muted,
            )

            Surface(shape = RoundedCornerShape(22.dp), color = c.cardTonal) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Healthy zone", color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(insight.optimalRangeText, color = tone.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = Tabular)
                    }
                    SegmentedRangeBar(
                        fraction = insight.rangeFraction,
                        optimalStart = insight.optimalStart,
                        optimalEnd = insight.optimalEnd,
                        accent = tone.accent,
                        trackColor = c.cardHigh,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(insight.rangeMinLabel, color = c.muted, fontSize = 11.sp, style = Tabular)
                        Text(insight.rangeMaxLabel, color = c.muted, fontSize = 11.sp, style = Tabular)
                    }
                }
            }

            Text(insight.explanation, color = c.muted, fontSize = 14.sp, lineHeight = 20.sp)

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = tone.accent, contentColor = c.onAccent),
            ) {
                Text("Got it", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ---------- Progress: Expressive Metric Area Trend Chart ----------

@Composable
fun TrendWidget(
    title: String,
    unit: String,
    tone: ExpressiveTone,
    daily: Map<LocalDate, Double>,
    end: LocalDate,
    days: Int = 28,
) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val start = end.minusDays(days - 1L)
    val values = daily.filterKeys { !it.isBefore(start) && !it.isAfter(end) }.toSortedMap()
    var selected by remember(values, title) { mutableStateOf<LocalDate?>(null) }
    val reveal = animatedFraction(1f, reduced, 80)
    val measurer = rememberTextMeasurer()
    val sel = selected?.let { d -> values[d]?.let { d to it } }

    Widget(containerColor = c.card, contentColor = c.ink, cornerRadius = 28.dp) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                WidgetLabel(
                    if (sel != null) sel.first.format(DateTimeFormatter.ofPattern("EEE d MMM")) else title,
                    tone.accent,
                )
                ValueText(
                    sel?.let { kg1(it.second) } ?: values.values.lastOrNull()?.let { kg1(it) } ?: "—",
                    if (values.isEmpty() || unit.isBlank()) null else unit,
                    size = 32.sp,
                )
            }
            StatusPill(
                text = stringResource(R.string.days_logged, values.size, days),
                color = tone.accent,
                containerColor = tone.container,
                showDot = false,
            )
        }
        Spacer(Modifier.height(14.dp))
        val desc = if (values.isEmpty()) "No $title readings in the last $days days"
        else "${values.size} daily averages from ${kg1(values.values.first())} to ${kg1(values.values.last())} $unit. Tap or drag to inspect."

        Canvas(
            Modifier
                .fillMaxWidth()
                .height(164.dp)
                .semantics { contentDescription = desc }
                .pointerInput(values) {
                    fun pick(x: Float) {
                        val idx = (x / size.width * days).toInt().coerceIn(0, days - 1)
                        val d = start.plusDays(idx.toLong())
                        selected = values.keys.minByOrNull { abs(ChronoUnit.DAYS.between(it, d)) }
                    }
                    detectTapGestures { pick(it.x) }
                }
                .pointerInput(values) {
                    detectDragGestures { change, _ ->
                        val idx = (change.position.x / size.width * days).toInt().coerceIn(0, days - 1)
                        val d = start.plusDays(idx.toLong())
                        selected = values.keys.minByOrNull { abs(ChronoUnit.DAYS.between(it, d)) }
                    }
                },
        ) {
            val labelH = 18.dp.toPx()
            val chartH = size.height - labelH
            for (w in 0..3) {
                val x = size.width * (w * 7f) / days
                drawLine(c.faint, Offset(x, 0f), Offset(x, chartH), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                val t = measurer.measure(start.plusDays(w * 7L).format(shortDate), TextStyle(color = c.muted, fontSize = 10.sp))
                drawText(t, topLeft = Offset(x + 4.dp.toPx(), chartH + 4.dp.toPx()))
            }
            if (values.isEmpty()) return@Canvas
            val lo = values.values.min() - 0.35
            val hi = values.values.max() + 0.35
            fun pt(d: LocalDate, v: Double) = Offset(
                size.width * (ChronoUnit.DAYS.between(start, d) + 0.5f) / days,
                (chartH - 10.dp.toPx() - (v - lo) / (hi - lo) * (chartH - 20.dp.toPx())).toFloat(),
            )
            val runs = mutableListOf<MutableList<Pair<LocalDate, Double>>>()
            values.forEach { (d, v) ->
                if (runs.lastOrNull()?.last()?.first?.plusDays(1) == d) runs.last().add(d to v)
                else runs.add(mutableListOf(d to v))
            }
            val limit = size.width * reveal
            runs.forEach { run ->
                val pts = run.map { pt(it.first, it.second) }.filter { it.x <= limit }
                if (pts.size >= 2) {
                    val line = Path().apply {
                        moveTo(pts[0].x, pts[0].y)
                        for (i in 1 until pts.size) {
                            val prev = pts[i - 1]
                            val cur = pts[i]
                            val midX = (prev.x + cur.x) / 2f
                            cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                        }
                    }
                    val area = Path().apply {
                        addPath(line)
                        lineTo(pts.last().x, chartH)
                        lineTo(pts.first().x, chartH)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(tone.accent.copy(alpha = 0.42f), tone.accent.copy(alpha = 0.0f)), 0f, chartH))
                    drawPath(line, tone.accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                }
                pts.forEach {
                    drawCircle(c.card, 4.dp.toPx(), it)
                    drawCircle(tone.accent, 2.8.dp.toPx(), it)
                }
            }
            sel?.let { (d, v) ->
                val p = pt(d, v)
                drawLine(tone.accent.copy(alpha = 0.55f), Offset(p.x, 0f), Offset(p.x, chartH), 1.6.dp.toPx())
                drawCircle(c.ink, 6.5.dp.toPx(), p)
                drawCircle(tone.accent, 4.dp.toPx(), p)
            }
        }
    }
}

// ---------- Progress: Expressive Weekly Average Bars ----------

@Composable
fun WeeklyBarsWidget(weeks: List<WeeklyProgress>) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val reveal = animatedFraction(1f, reduced, 140)
    val current = weeks.last()
    val measurer = rememberTextMeasurer()

    Widget(containerColor = c.card, contentColor = c.ink, cornerRadius = 28.dp) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                WidgetLabel(stringResource(R.string.widget_weekly_avg), c.muscle.accent)
                ValueText(current.average?.let { kg1(it) } ?: "—", if (current.average != null) "KG" else null, size = 32.sp)
            }
            current.lostKg?.let {
                val down = it > 0
                val deltaTone = if (down) c.vitality else c.metabolism
                StatusPill(
                    text = (if (down) "−" else "+") + kg1(abs(it)) + " kg",
                    color = deltaTone.accent,
                    containerColor = deltaTone.container,
                    showDot = false,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        val avgs = weeks.mapNotNull { it.average }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(126.dp)
                .semantics {
                    contentDescription = weeks.joinToString { w ->
                        "Week of ${w.start.format(shortDate)}: " + (w.average?.let { "${kg1(it)} kilograms" } ?: "no readings")
                    }
                },
        ) {
            val labelH = 18.dp.toPx()
            val chartH = size.height - labelH
            val slot = size.width / weeks.size
            val barW = slot * 0.62f
            val lo = (avgs.minOrNull() ?: 0.0) - 0.6
            val hi = (avgs.maxOrNull() ?: 1.0) + 0.2
            weeks.forEachIndexed { i, w ->
                val x = i * slot + (slot - barW) / 2f
                val isCurrent = i == weeks.lastIndex
                val lbl = measurer.measure(
                    w.start.format(shortDate),
                    TextStyle(color = if (isCurrent) c.ink else c.muted, fontSize = 10.sp, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal),
                )
                drawText(lbl, topLeft = Offset(x + (barW - lbl.size.width) / 2f, chartH + 4.dp.toPx()))
                val v = w.average
                if (v == null) {
                    drawRoundRect(
                        c.faint,
                        Offset(x, chartH - 18.dp.toPx()),
                        Size(barW, 18.dp.toPx()),
                        CornerRadius(10.dp.toPx()),
                        style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))),
                    )
                    return@forEachIndexed
                }
                val h = ((v - lo) / (hi - lo) * chartH).toFloat().coerceAtLeast(14.dp.toPx()) * reveal
                val col = when {
                    isCurrent -> c.primary.accent
                    w.lostKg == null -> c.muted.copy(alpha = 0.55f)
                    w.lostKg!! > 0 -> c.vitality.accent
                    else -> c.metabolism.accent
                }
                drawRoundRect(
                    Brush.verticalGradient(listOf(col, col.copy(alpha = 0.55f)), chartH - h, chartH),
                    Offset(x, chartH - h),
                    Size(barW, h),
                    CornerRadius(12.dp.toPx()),
                )
            }
        }
    }
}

// ---------- Scale: Expressive Analog Tape Dial ----------

@Composable
fun ScaleDial(kg: Double?, rest: Double, accent: Color = LocalGrav.current.primary.accent, modifier: Modifier = Modifier) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val anim = remember { Animatable(rest.toFloat()) }
    LaunchedEffect(kg, rest) {
        val target = (kg ?: rest).toFloat()
        if (reduced) anim.snapTo(target)
        else anim.animateTo(target, androidx.compose.animation.core.spring(dampingRatio = 0.56f, stiffness = 100f))
    }
    val measurer = rememberTextMeasurer()
    val active = kg != null
    val alphaFace by animateFloatAsState(if (active) 1f else 0.44f, label = "dialAlpha")

    Canvas(modifier.fillMaxWidth().height(190.dp).clearAndSetSemantics { }) {
        val v = anim.value.toDouble()
        val radius = size.width * 0.78f
        val ctr = Offset(size.width / 2f, radius + 26.dp.toPx())
        val degPerKg = 3.2
        val tickCol = c.ink.copy(alpha = alphaFace)
        var k = floor(v - 24)
        while (k <= v + 24) {
            val deg = (k - v) * degPerKg
            if (abs(deg) <= 64) {
                val major = abs(k % 5) < 1e-6
                val half = abs(k % 1) < 1e-6
                val len = when {
                    major -> 26.dp.toPx()
                    half -> 15.dp.toPx()
                    else -> 9.dp.toPx()
                }
                val a = Math.toRadians(deg - 90)
                val o = Offset(ctr.x + (radius * cos(a)).toFloat(), ctr.y + (radius * sin(a)).toFloat())
                val i2 = Offset(ctr.x + ((radius - len) * cos(a)).toFloat(), ctr.y + ((radius - len) * sin(a)).toFloat())
                val fade = (1f - (abs(deg) / 64f).toFloat()).coerceIn(0f, 1f)
                drawLine(
                    tickCol.copy(alpha = tickCol.alpha * (0.25f + 0.75f * fade)),
                    o,
                    i2,
                    (if (major) 2.6 else 1.4).dp.toPx(),
                    StrokeCap.Round,
                )
                if (major) {
                    val t = measurer.measure(
                        k.toInt().toString(),
                        TextStyle(
                            color = tickCol.copy(alpha = tickCol.alpha * (0.3f + 0.7f * fade)),
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    val lr = radius - 46.dp.toPx()
                    val lp = Offset(ctr.x + (lr * cos(a)).toFloat(), ctr.y + (lr * sin(a)).toFloat())
                    rotate(deg.toFloat(), lp) {
                        drawText(t, topLeft = Offset(lp.x - t.size.width / 2f, lp.y - t.size.height / 2f))
                    }
                }
            }
            k += 0.5
        }
        // Fixed expressive indicator needle
        val top = Offset(ctr.x, ctr.y - radius - 6.dp.toPx())
        drawLine(accent, top, Offset(ctr.x, size.height), 3.4.dp.toPx(), StrokeCap.Round)
        drawCircle(accent, 6.dp.toPx(), top)
        drawCircle(c.card, 2.5.dp.toPx(), top)
    }
}
