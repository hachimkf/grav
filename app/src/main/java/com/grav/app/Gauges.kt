package com.grav.app

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * Watch-face gauges: thick round-capped arcs with colour gradients, a bright knob at the tip, segmented
 * day rings and stacked rings. Angles follow Compose: 0° = 3 o'clock, clockwise.
 */

/** Big bold numeral used inside gauges and tiles (tabular so values don't jitter). */
@Composable
fun GaugeNumber(text: String, modifier: Modifier = Modifier, size: TextUnit = 40.sp, color: Color = LocalGrav.current.ink) {
    // Plain numbers count up on each entrance; times (mm:ss) and placeholders are shown as they are.
    val m = remember(text) { if (':' in text) null else Regex("^([−+-]?)(\\d+(?:\\.(\\d+))?)(.*)$").find(text) }
    val f = rememberEntrance(delayMs = 160, stiffness = 50f, damping = 1f)
    val shown = if (m == null || f >= 0.999f) text else {
        val (sign, num, dec, rest) = m.destructured
        val decimals = dec.length
        val v = num.toDouble() * f
        sign + (if (decimals == 0) v.toLong().toString() else String.format(java.util.Locale.US, "%.${decimals}f", v)) + rest
    }
    Text(
        shown,
        modifier = modifier,
        color = color,
        maxLines = 1,
        style = TextStyle(
            fontSize = size,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.03f * size.value).sp,
            lineHeight = size * 1.05f,
            fontFeatureSettings = "tnum",
        ),
    )
}

/**
 * Increments every time the app comes to the foreground. Widgets, gauges and numbers replay their entrance
 * when it changes (and on first composition), then follow later value changes smoothly.
 */
val LocalEntrance = compositionLocalOf { 0 }

/** 0→1 entrance progress that restarts whenever [LocalEntrance] changes; 1 immediately under reduced motion. */
@Composable
fun rememberEntrance(delayMs: Long = 0, stiffness: Float = 140f, damping: Float = 0.8f): Float {
    val reduced = rememberReducedMotion()
    val gen = LocalEntrance.current
    val a = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(gen, reduced) {
        if (reduced) { a.snapTo(1f); return@LaunchedEffect }
        a.snapTo(0f)
        delay(delayMs)
        a.animateTo(1f, spring(dampingRatio = damping, stiffness = stiffness))
    }
    return a.value
}

/** Gauge value: sweeps up from 0 on each entrance, then springs to new targets. */
@Composable
private fun animatedProgress(target: Float): Float {
    val reduced = rememberReducedMotion()
    val gen = LocalEntrance.current
    val goal = target.coerceIn(0f, 1f)
    val a = remember { Animatable(if (reduced) goal else 0f) }
    var lastGen by remember { mutableIntStateOf(Int.MIN_VALUE) }
    LaunchedEffect(gen, goal, reduced) {
        if (reduced) { a.snapTo(goal); lastGen = gen; return@LaunchedEffect }
        if (gen != lastGen) { lastGen = gen; a.snapTo(0f); delay(160) }
        a.animateTo(goal, spring(dampingRatio = 0.86f, stiffness = 60f))
    }
    return a.value
}

/**
 * Card entrance: rises 28dp, fades and scales in. Delay follows the card's position on screen so cards
 * settle top to bottom.
 */
fun Modifier.entranceMotion(): Modifier = composed {
    val reduced = rememberReducedMotion()
    val gen = LocalEntrance.current
    val density = LocalDensity.current
    val screenH = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val a = remember { Animatable(if (reduced) 1f else 0f) }
    var y by remember { mutableFloatStateOf(Float.NaN) }
    LaunchedEffect(gen, reduced, y.isNaN()) {
        if (reduced) { a.snapTo(1f); return@LaunchedEffect }
        if (y.isNaN()) return@LaunchedEffect
        a.snapTo(0f)
        delay((y.coerceIn(0f, screenH) / screenH * 320f).toLong())
        a.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 190f))
    }
    val rise = with(density) { 28.dp.toPx() }
    this
        .onGloballyPositioned { if (y.isNaN()) y = it.positionInWindow().y }
        .graphicsLayer {
            val v = a.value
            alpha = v.coerceIn(0f, 1f)
            translationY = (1f - v) * rise
            val s = 0.94f + 0.06f * v
            scaleX = s; scaleY = s
        }
}

/** Draws one gradient arc of [sweep] degrees from [start]. Colours run along the arc, not across it. */
internal fun DrawScope.gradientArc(colors: List<Color>, start: Float, sweep: Float, strokePx: Float, cap: StrokeCap = StrokeCap.Round) {
    if (sweep <= 0.01f) return
    val inset = strokePx / 2
    val arcSize = Size(size.width - strokePx, size.height - strokePx)
    val radius = arcSize.width / 2
    // Rotate so the gradient starts where the arc starts; leave room for the round cap so it doesn't wrap colours.
    val capDeg = if (cap == StrokeCap.Round) Math.toDegrees((inset / radius).toDouble()).toFloat() else 0f
    val stops = if (colors.size == 1) listOf(colors[0], colors[0]) else colors
    val span = ((sweep + capDeg * 2) / 360f).coerceAtMost(1f)
    val brush = Brush.sweepGradient(
        *stops.mapIndexed { i, col -> (i.toFloat() / (stops.size - 1)) * span to col }.toTypedArray(),
        center = center,
    )
    rotate(start - capDeg) {
        drawArc(brush, capDeg, sweep, false, Offset(inset, inset), arcSize, style = Stroke(strokePx, cap = cap))
    }
}

/**
 * Arc gauge: a quiet track plus a gradient arc filled to [progress], with an optional white knob at the tip.
 * [mirror] flips it horizontally (for right-hand side arcs that fill upward).
 */
@Composable
fun ArcGauge(
    progress: Float,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    stroke: Dp = 14.dp,
    startAngle: Float = 135f,
    sweep: Float = 270f,
    track: Color = LocalGrav.current.track,
    knob: Boolean = true,
    mirror: Boolean = false,
    ticks: Int = 0,
) {
    val p = animatedProgress(progress)
    val c = LocalGrav.current
    Canvas(modifier) {
        val s = stroke.toPx()
        scale(if (mirror) -1f else 1f, 1f) {
            val inset = s / 2
            val arcSize = Size(size.width - s, size.height - s)
            drawArc(track, startAngle, sweep, false, Offset(inset, inset), arcSize, style = Stroke(s, cap = StrokeCap.Round))
            if (ticks > 0) {
                val r = min(size.width, size.height) / 2 - s * 1.9f
                repeat(ticks + 1) { i ->
                    val a = Math.toRadians((startAngle + sweep * i / ticks).toDouble())
                    drawCircle(c.muted.copy(alpha = 0.45f), s * 0.11f, center + Offset((r * cos(a)).toFloat(), (r * sin(a)).toFloat()))
                }
            }
            gradientArc(colors, startAngle, sweep * p, s)
            if (knob && p > 0.001f) {
                val r = arcSize.width / 2
                val a = Math.toRadians((startAngle + sweep * p).toDouble())
                val tip = center + Offset((r * cos(a)).toFloat(), (r * sin(a)).toFloat())
                drawCircle(colors.last(), s * 0.62f, tip)
                drawCircle(Color.White, s * 0.36f, tip)
            }
        }
    }
}

/**
 * Ring split into equal segments (e.g. the 7 days of a week). Each segment gets its own colour list
 * (gradient) or null for an empty track segment. [labels] are drawn inside each segment's centre.
 */
@Composable
fun SegmentRing(
    segments: List<List<Color>?>,
    modifier: Modifier = Modifier,
    stroke: Dp = 16.dp,
    gapDegrees: Float = 4f,
    startAngle: Float = -90f,
    labels: List<String> = emptyList(),
    labelColors: List<Color> = emptyList(),
    highlight: Int = -1,
) {
    val c = LocalGrav.current
    val n = segments.size.coerceAtLeast(1)
    val reveal = rememberEntrance(delayMs = 80, stiffness = 70f, damping = 1f)
    Canvas(modifier) {
        val s = stroke.toPx()
        val each = 360f / n
        val inset = s / 2
        val arcSize = Size(size.width - s, size.height - s)
        segments.forEachIndexed { i, cols ->
            // Segments draw in one after another as the ring is revealed.
            val local = (reveal * n - i).coerceIn(0f, 1f)
            if (local <= 0f) return@forEachIndexed
            val start = startAngle + i * each + gapDegrees / 2
            val sweep = (each - gapDegrees) * local
            if (cols == null) {
                drawArc(c.track, start, sweep, false, Offset(inset, inset), arcSize, style = Stroke(s, cap = StrokeCap.Butt))
            } else gradientArc(cols, start, sweep, s, StrokeCap.Butt)
        }
        if (highlight in segments.indices) {
            val r = arcSize.width / 2 + s * 0.95f
            val a = Math.toRadians((startAngle + (highlight + 0.5f) * each).toDouble())
            drawCircle(c.ink, s * 0.18f, center + Offset((r * cos(a)).toFloat(), (r * sin(a)).toFloat()))
        }
        if (labels.isNotEmpty()) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = s * 0.62f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val r = arcSize.width / 2
            labels.forEachIndexed { i, label ->
                val a = Math.toRadians((startAngle + (i + 0.5f) * each).toDouble())
                paint.color = (labelColors.getOrNull(i) ?: c.muted).toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    center.x + (r * cos(a)).toFloat(),
                    center.y + (r * sin(a)).toFloat() + paint.textSize * 0.36f,
                    paint,
                )
            }
        }
    }
}

/** Concentric full rings, outermost first (like an activity face). Values are 0..1. */
@Composable
fun RingStack(rings: List<Pair<Float, List<Color>>>, modifier: Modifier = Modifier, stroke: Dp = 12.dp, gap: Dp = 4.dp) {
    Box(modifier) {
        rings.forEachIndexed { i, (value, colors) ->
            ArcGauge(
                progress = value,
                colors = colors,
                stroke = stroke,
                startAngle = -90f,
                sweep = 360f,
                knob = false,
                modifier = Modifier.fillMaxSize().padding((stroke + gap) * i),
            )
        }
    }
}
