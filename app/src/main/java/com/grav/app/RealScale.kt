package com.grav.app

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.Locale

private const val FootAspect = 207f / 520f

/** What the scale's hidden display is doing. */
enum class ScaleDisplay { Off, Live, Measuring, Locked }

private val Ink = Color(0xFF39404B)          // lit LED seen through white glass
private val Ghost = Color(0x0A000000)        // unlit segments, barely visible
private val Pad = listOf(Color(0xFFE6E7E9), Color(0xFFD3D5D8))

/**
 * A white glass bathroom scale drawn in code: rounded glass body with a thick translucent edge, four
 * electrode pads with a reflection, and a seven-segment display in the middle that shows [kg].
 */
@Composable
fun RealScale(kg: Double?, display: ScaleDisplay, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val lit by animateFloatAsState(if (display == ScaleDisplay.Off || kg == null) 0f else 1f, tween(if (reduced) 0 else 280), label = "lit")
    val blinkT = rememberInfiniteTransition(label = "blink")
    val blink by blinkT.animateFloat(1f, 0.25f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "blinkA")
    val alpha = lit * if (display == ScaleDisplay.Measuring && !reduced) blink else 1f
    val text = kg?.let { String.format(Locale.US, "%.2f", it) } ?: "0.00"
    val shape = RoundedCornerShape(percent = 13)

    Canvas(
        modifier
            .aspectRatio(1f)
            .shadow(22.dp, shape, ambientColor = Color(0x33000000), spotColor = Color(0x40000000))
            .semantics { contentDescription = if (kg != null && display != ScaleDisplay.Off) "Scale shows $text kilograms" else "Scale display off" }
    ) {
        val w = size.width
        val r = w * 0.13f
        // Glass body: bright top-left to soft grey bottom-right.
        drawRoundRect(
            Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF4F5F6), Color(0xFFEDEEF0)), Offset.Zero, Offset(w, w)),
            cornerRadius = CornerRadius(r),
        )
        // Translucent glass edge: a slightly darker rim, then a bright inner bevel line.
        drawRoundRect(Color(0xFFDDDFE2), cornerRadius = CornerRadius(r), style = Stroke(w * 0.006f))
        val inset = w * 0.022f
        drawRoundRect(
            Brush.linearGradient(listOf(Color.White, Color(0xFFE3E5E8)), Offset.Zero, Offset(w, w)),
            topLeft = Offset(inset, inset), size = Size(w - 2 * inset, w - 2 * inset),
            cornerRadius = CornerRadius(r - inset), style = Stroke(w * 0.012f),
        )
        drawRoundRect(
            Color(0x14000000), topLeft = Offset(inset * 1.6f, inset * 1.6f), size = Size(w - 3.2f * inset, w - 3.2f * inset),
            cornerRadius = CornerRadius(r - inset * 1.6f), style = Stroke(w * 0.002f),
        )

        // Four electrodes.
        val pr = w * 0.163f
        listOf(Offset(0.235f, 0.235f), Offset(0.765f, 0.235f), Offset(0.235f, 0.765f), Offset(0.765f, 0.765f)).forEach { o ->
            val center = Offset(o.x * w, o.y * w)
            drawCircle(Brush.linearGradient(Pad, center - Offset(pr, pr), center + Offset(pr, pr)), pr, center)
            drawCircle(Color(0x12000000), pr, center, style = Stroke(w * 0.003f))
            // Diagonal glass reflection across the pad.
            val band = Path().apply {
                moveTo(center.x + pr * 0.05f, center.y - pr * 1.1f)
                lineTo(center.x + pr * 1.1f, center.y - pr * 1.1f)
                lineTo(center.x + pr * 1.1f, center.y + pr * 0.05f)
                close()
            }
            clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, pr)) }) {
                drawPath(band, Color.White.copy(alpha = 0.32f))
            }
        }

        // Soft sheen across the whole top surface.
        drawRoundRect(
            Brush.linearGradient(
                0f to Color.Transparent, 0.48f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.35f), 0.62f to Color.Transparent,
                start = Offset(0f, w), end = Offset(w, 0f),
            ),
            cornerRadius = CornerRadius(r),
        )

        drawSegmentDisplay(text, alpha)
    }
}

// Segments: a top, b upper-right, c lower-right, d bottom, e lower-left, f upper-left, g middle.
private val DigitSegments = mapOf(
    '0' to "abcdef", '1' to "bc", '2' to "abged", '3' to "abgcd", '4' to "fgbc",
    '5' to "afgcd", '6' to "afgedc", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg", '-' to "g",
)

private fun DrawScope.drawSegmentDisplay(text: String, alpha: Float) {
    val w = size.width
    val h = w * 0.118f            // digit height
    val dw = h * 0.52f            // digit width
    val gap = h * 0.30f           // between digits
    val dotW = h * 0.22f
    val stroke = h * 0.085f
    val digits = text.filter { it != '.' }
    val total = digits.length * dw + (digits.length - 1) * gap + dotW + h * 0.42f
    var x = (w - total) / 2
    val top = w / 2 - h / 2

    fun segs(x0: Float, on: String, color: Color) {
        val x1 = x0 + dw
        val y0 = top; val y1 = top + h; val ym = top + h / 2
        val j = stroke * 0.9f
        val lines = mapOf(
            'a' to (Offset(x0 + j, y0) to Offset(x1 - j, y0)),
            'b' to (Offset(x1, y0 + j) to Offset(x1, ym - j)),
            'c' to (Offset(x1, ym + j) to Offset(x1, y1 - j)),
            'd' to (Offset(x0 + j, y1) to Offset(x1 - j, y1)),
            'e' to (Offset(x0, ym + j) to Offset(x0, y1 - j)),
            'f' to (Offset(x0, y0 + j) to Offset(x0, ym - j)),
            'g' to (Offset(x0 + j, ym) to Offset(x1 - j, ym)),
        )
        on.forEach { s -> lines[s]?.let { (p, q) -> drawLine(color, p, q, stroke, StrokeCap.Round) } }
    }

    var i = 0
    while (i < text.length) {
        val ch = text[i]
        if (ch == '.') { i++; continue }
        segs(x, "abcdefg", Ghost)
        if (alpha > 0f) {
            // Glow first (wide, faint), then the sharp segment.
            segs(x, DigitSegments[ch] ?: "", Ink.copy(alpha = 0.10f * alpha))
            segs(x, DigitSegments[ch] ?: "", Ink.copy(alpha = alpha))
        }
        x += dw
        if (text.getOrNull(i + 1) == '.') {
            val c = Offset(x + dotW * 0.75f, top + h)
            drawCircle(Ghost, stroke * 0.7f, c)
            if (alpha > 0f) drawCircle(Ink.copy(alpha = alpha), stroke * 0.7f, c)
            x += dotW
        }
        x += gap
        i++
    }
    // Small "kg" unit at the baseline.
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = h * 0.34f
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
    paint.color = Ghost.toArgb()
    drawContext.canvas.nativeCanvas.drawText("kg", x - gap * 0.4f, top + h, paint)
    if (alpha > 0f) {
        paint.color = Ink.copy(alpha = alpha).toArgb()
        drawContext.canvas.nativeCanvas.drawText("kg", x - gap * 0.4f, top + h, paint)
    }
}

/**
 * Picture tip for "step on barefoot": a small scale and two bare feet (the user's footprint artwork, in the
 * signal orange) that step down onto the metal pads, hold while the pads glow, and lift again.
 * Shows the feet resting on the pads when reduced motion is on.
 */
@Composable
fun BarefootTip(modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val t = rememberInfiniteTransition(label = "feet")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2800)), label = "feetPhase")
    // 0–0.3 step down, 0.3–0.8 stand (pads glow), 0.8–1 lift away. Right foot follows the left slightly.
    fun down(p: Float) = when {
        p < 0.3f -> p / 0.3f
        p < 0.8f -> 1f
        else -> 1f - (p - 0.8f) / 0.2f
    }.coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) }
    val left = if (reduced) 1f else down(phase)
    val right = if (reduced) 1f else down((phase - 0.06f + 1f) % 1f)
    val glow = if (reduced) 1f else if (phase in 0.34f..0.8f) 1f else 0f
    val c = LocalGrav.current
    val orange = c.spectrum.orange

    BoxWithConstraints(modifier.aspectRatio(1f).semantics { contentDescription = "Step on with bare feet, each foot on two metal pads" }) {
        val w = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val px = size.width
            val r = px * 0.13f
            drawRoundRect(Color(0xFFF7F8F9), cornerRadius = CornerRadius(r))
            drawRoundRect(Color(0xFFDDDFE2), cornerRadius = CornerRadius(r), style = Stroke(px * 0.012f))
            val pr = px * 0.15f
            listOf(Offset(0.25f, 0.25f), Offset(0.75f, 0.25f), Offset(0.25f, 0.75f), Offset(0.75f, 0.75f)).forEach { o ->
                val center = Offset(o.x * px, o.y * px)
                drawCircle(Color(0xFFD8DADD), pr, center)
                if (glow > 0f) drawCircle(orange.copy(alpha = 0.45f * glow), pr * 1.14f, center, style = Stroke(px * 0.022f))
            }
        }
        // Each foot spans its front and back pad, toes up.
        val footH = w * 0.84f
        val footW = footH * (FootAspect)
        listOf(Triple(R.drawable.foot_left, 0.25f, left), Triple(R.drawable.foot_right, 0.75f, right)).forEach { (res, fx, d) ->
            Image(
                painterResource(res),
                contentDescription = null,
                colorFilter = ColorFilter.tint(orange),
                modifier = Modifier
                    .size(footW, footH)
                    .offset(x = w * fx - footW / 2, y = (w - footH) / 2)
                    .graphicsLayer {
                        val lift = 1f - d
                        // Coming down from above (closer to the viewer): larger, higher, faded.
                        val s = 1f + lift * 0.22f
                        scaleX = s; scaleY = s
                        translationY = -lift * size.height * 0.16f
                        alpha = 0.25f + 0.75f * d
                    },
            )
        }
    }
}
