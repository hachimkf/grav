package com.grav.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Dot-matrix language: numbers are drawn as 5×7 LED dots (no font file needed), dials are rings of
 * dots with four hairline ticks, and one signal orange marks progress. Everything else is ink on grey.
 */

private val Glyphs: Map<Char, List<String>> = mapOf(
    '0' to listOf(".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."),
    '1' to listOf("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
    '2' to listOf(".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"),
    '3' to listOf("####.", "....#", "....#", ".###.", "....#", "....#", "####."),
    '4' to listOf("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
    '5' to listOf("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
    '6' to listOf("..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."),
    '7' to listOf("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
    '8' to listOf(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
    '9' to listOf(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."),
    '-' to listOf(".....", ".....", ".....", "#####", ".....", ".....", "....."),
    '+' to listOf(".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."),
    ':' to listOf(".", ".", "#", ".", "#", ".", "."),
    '.' to listOf(".", ".", ".", ".", ".", ".", "#"),
    ',' to listOf(".", ".", ".", ".", ".", "#", "#"),
    '%' to listOf("##...", "##..#", "...#.", "..#..", ".#...", "#..##", "...##"),
    ' ' to listOf("..", "..", "..", "..", "..", "..", ".."),
)

private fun glyph(ch: Char): List<String> = Glyphs[if (ch == '−') '-' else ch] ?: Glyphs.getValue(' ')

/** Width in dots of [text], including one-dot gaps between glyphs. */
private fun dotColumns(text: String): Int = text.sumOf { glyph(it)[0].length } + (text.length - 1).coerceAtLeast(0)

/**
 * Draws [text] as a 5×7 dot-matrix display. [pitch] is the distance between dot centres.
 * [unlit] draws the off pixels faintly, like a real LED panel; leave it transparent for a clean look.
 */
@Composable
fun DotText(
    text: String,
    pitch: Dp = 5.dp,
    color: Color = LocalGrav.current.ink,
    unlit: Color = Color.Transparent,
    modifier: Modifier = Modifier,
) {
    val cols = dotColumns(text)
    Canvas(
        modifier
            .size(pitch * cols, pitch * 7)
            .semantics { contentDescription = text.replace('-', '−') }
    ) {
        val p = pitch.toPx()
        val r = p * 0.36f
        var x0 = 0f
        text.forEach { ch ->
            val g = glyph(ch)
            g.forEachIndexed { row, line ->
                line.forEachIndexed { col, px ->
                    val on = px == '#'
                    if (on || unlit.alpha > 0f) {
                        drawCircle(if (on) color else unlit, r, Offset(x0 + col * p + p / 2, row * p + p / 2))
                    }
                }
            }
            x0 += (g[0].length + 1) * p
        }
    }
}

/**
 * Ring of [dots] small dots with four hairline ticks (12/3/6/9), as on the reference timer face.
 * The first [lit] dots (clockwise from 12) are drawn in [accent]; [marks] lights extra dot indices
 * (for example days with a weigh-in) in [markColor].
 */
@Composable
fun DottedDial(
    progress: Float,
    modifier: Modifier = Modifier,
    dots: Int = 60,
    accent: Color = LocalGrav.current.primary.accent,
    marks: Set<Int> = emptySet(),
    markColor: Color = LocalGrav.current.ink,
    ticks: Boolean = true,
) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), gravSpring(reduced), label = "dial")
    Canvas(modifier) {
        val radius = size.minDimension / 2f - 6.dp.toPx()
        val center = Offset(size.width / 2f, size.height / 2f)
        val litCount = shown * dots
        for (i in 0 until dots) {
            val a = (i.toFloat() / dots) * 2f * PI.toFloat() - PI.toFloat() / 2f
            val pos = Offset(center.x + cos(a) * radius, center.y + sin(a) * radius)
            val lit = i < litCount
            val col = when {
                i in marks -> markColor
                lit -> accent
                else -> c.muted.copy(alpha = 0.55f)
            }
            val r = if (lit || i in marks) 2.6.dp.toPx() else 1.5.dp.toPx()
            drawCircle(col, r, pos)
        }
        if (ticks) {
            val inner = radius - 22.dp.toPx()
            val outer = radius - 12.dp.toPx()
            for (k in 0 until 4) {
                val a = k * (PI.toFloat() / 2f) - PI.toFloat() / 2f
                drawLine(
                    c.ink,
                    Offset(center.x + cos(a) * inner, center.y + sin(a) * inner),
                    Offset(center.x + cos(a) * outer, center.y + sin(a) * outer),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/** Round control like the reference timer's × / ❚❚ buttons: white chip, or filled signal orange. */
@Composable
fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 48.dp,
) {
    val c = LocalGrav.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (filled) c.primary.accent else c.card,
        contentColor = if (filled) Color.White else c.ink,
        shadowElevation = if (filled || c.dark) 0.dp else 2.dp,
        modifier = modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, label, modifier = Modifier.size(size * 0.42f), tint = if (enabled) (if (filled) Color.White else c.ink) else c.muted)
        }
    }
}

/** Tiny signal dot used as a live / due indicator. */
@Composable
fun SignalDot(modifier: Modifier = Modifier, color: Color = LocalGrav.current.primary.accent) {
    Box(modifier.size(7.dp).background(color, CircleShape))
}
