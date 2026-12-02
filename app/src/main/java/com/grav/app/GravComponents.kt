package com.grav.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val Tabular get() = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")

/**
 * Icon-only floating navigation: a compact pill with a blue indicator that springs between tabs,
 * and a separate round add button. Every icon keeps a spoken label for TalkBack and UI tests.
 */
@Composable
fun GravNavBar(icons: List<Pair<ImageVector, String>>, selected: Int, onSelect: (Int) -> Unit,
               addLabel: String, addEnabled: Boolean, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val item = 52.dp
    val indicator by animateDpAsState(item * selected, gravSpring(reduced, bouncy = true), label = "navIndicator")
    // Soft fade so scrolled content recedes behind the floating bar instead of colliding with it.
    Row(modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(c.paper.copy(alpha = 0f), c.paper.copy(alpha = .94f), c.paper)))
        .navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        val barShape = if (c.dark) RoundedCornerShape(22.dp) else CircleShape
        val pillShape = if (c.dark) RoundedCornerShape(16.dp) else CircleShape
        Surface(shape = barShape, color = c.navContainer, shadowElevation = if (c.dark) 0.dp else 12.dp,
            border = if (c.dark) BorderStroke(1.dp, Color.White.copy(alpha = .07f)) else null) {
            Box(Modifier.padding(6.dp)) {
                Box(Modifier.offset { IntOffset(indicator.roundToPx(), 0) }.size(item).background(c.blue, pillShape))
                Row {
                    icons.forEachIndexed { index, (icon, label) ->
                        val active = index == selected
                        val tint by animateColorAsState(if (active) c.onBlue else c.navIcon, label = "navTint")
                        val scale by animateFloatAsState(if (active) 1.1f else 1f, gravSpring(reduced, bouncy = true), label = "navScale")
                        Box(Modifier.size(item).clip(pillShape)
                            .selectable(selected = active, role = Role.Tab, onClick = { onSelect(index) })
                            .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp).graphicsLayer { scaleX = scale; scaleY = scale })
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Surface(onClick = onAdd, enabled = addEnabled, shape = if (c.dark) RoundedCornerShape(22.dp) else CircleShape, color = c.blue, shadowElevation = if (c.dark) 0.dp else 12.dp,
            modifier = Modifier.size(64.dp).semantics { contentDescription = addLabel }) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, null, tint = c.onBlue, modifier = Modifier.size(28.dp)) }
        }
    }
}

/** Pastel widget card with an icon chip and title, holding a dial. */
@Composable
fun DialCard(color: Color, icon: ImageVector, title: String, modifier: Modifier = Modifier, glow: Boolean = false, onClick: (() -> Unit)? = null,
             content: @Composable ColumnScope.() -> Unit) {
    val c = LocalGrav.current
    Surface(modifier, shape = RoundedCornerShape(28.dp), color = color) {
        Column(Modifier
            .then(if (glow && c.dark) Modifier.drawBehind {
                drawRect(Brush.linearGradient(listOf(color, c.gradientTop), start = Offset.Zero, end = Offset(size.width, size.height)))
                drawRect(Brush.radialGradient(listOf(c.blue.copy(alpha = .55f), Color.Transparent), center = Offset(size.width * .7f, size.height * .75f), radius = size.width * .8f))
            } else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).background(c.surface.copy(alpha = if (c.dark) .5f else .8f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = c.ink, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(title, color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2)
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/**
 * Clock-face week dial: seven segments, Monday at 12 o'clock, filled for days that have a reading.
 * [logged] holds day indexes 0..6; [today] highlights the current day when the week is live.
 */
@Composable
fun WeekDial(logged: Set<Int>, today: Int?, accent: Color, centre: String, caption: String, description: String, size: Dp = 124.dp) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val reveal = animatedFraction(1f, reduced, 80)
    val track = c.surface.copy(alpha = if (c.dark) .35f else .75f)
    val tick = c.ink.copy(alpha = .22f)
    Box(Modifier.size(size).clearAndSetSemantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 11.dp.toPx()
            val inset = stroke / 2 + 1.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val gap = 7f
            val sweep = 360f / 7f - gap
            for (day in 0..6) {
                val start = -90f + day * (360f / 7f) + gap / 2
                drawArc(track, start, sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                val shown = (reveal * 7f - day).coerceIn(0f, 1f)
                if (day in logged && shown > 0f) drawArc(accent, start, sweep * shown, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                if (day == today) {
                    val mid = Math.toRadians((start + sweep / 2).toDouble())
                    val r = this.size.minDimension / 2 - stroke / 2 - 1.dp.toPx()
                    drawCircle(c.knob, 3.2.dp.toPx(), Offset(center.x + (r * cos(mid)).toFloat(), center.y + (r * sin(mid)).toFloat()))
                }
            }
            // Inner minute ring, like a watch bezel.
            val outer = this.size.minDimension / 2 - stroke - 5.dp.toPx()
            for (i in 0 until 28) {
                val a = 2 * PI * i / 28 - PI / 2
                val len = if (i % 4 == 0) 5.dp.toPx() else 2.5.dp.toPx()
                drawLine(tick, Offset(center.x + (outer * cos(a)).toFloat(), center.y + (outer * sin(a)).toFloat()),
                    Offset(center.x + ((outer - len) * cos(a)).toFloat(), center.y + ((outer - len) * sin(a)).toFloat()), 1.2.dp.toPx(), StrokeCap.Round)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centre, color = c.ink, fontSize = 26.sp, fontWeight = FontWeight.Light, style = Tabular)
            Text(caption, color = c.muted, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

/**
 * Stopwatch-style change dial. One full lap equals [lapKg]; the arc sweeps to |change| with a knob at its tip.
 * A null [kg] draws only the bezel so missing comparisons stay visibly missing.
 */
@Composable
fun ChangeDial(kg: Double?, accent: Color, centre: String, caption: String, description: String, lapKg: Double = 1.0, size: Dp = 124.dp) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val target = kg?.let { (kotlin.math.abs(it) / lapKg).coerceIn(0.0, 1.0).toFloat() } ?: 0f
    val progress = animatedFraction(target, reduced, 160)
    val track = c.surface.copy(alpha = if (c.dark) .35f else .75f)
    val tick = c.ink.copy(alpha = .28f)
    Box(Modifier.size(size).clearAndSetSemantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            val inset = stroke / 2 + 4.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            if (kg != null && progress > 0f) {
                drawArc(Brush.sweepGradient(listOf(accent.copy(alpha = .45f), accent), center), -90f, 360f * progress, false,
                    Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                val a = Math.toRadians((-90.0 + 360.0 * progress))
                val r = arcSize.width / 2
                val tip = Offset(center.x + (r * cos(a)).toFloat(), center.y + (r * sin(a)).toFloat())
                drawCircle(c.knob, stroke * .85f, tip)
                drawCircle(accent, stroke * .38f, tip)
            }
            val ring = this.size.minDimension / 2 - stroke - 7.dp.toPx()
            for (i in 0 until 60) {
                val a = 2 * PI * i / 60 - PI / 2
                val major = i % 5 == 0
                val len = if (major) 5.dp.toPx() else 2.5.dp.toPx()
                drawLine(if (major) tick else tick.copy(alpha = tick.alpha * .6f),
                    Offset(center.x + (ring * cos(a)).toFloat(), center.y + (ring * sin(a)).toFloat()),
                    Offset(center.x + ((ring - len) * cos(a)).toFloat(), center.y + ((ring - len) * sin(a)).toFloat()),
                    (if (major) 1.6 else 1.0).dp.toPx(), StrokeCap.Round)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centre, color = c.ink, fontSize = 26.sp, fontWeight = FontWeight.Light, style = Tabular)
            Text(caption, color = c.muted, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

/**
 * Large display slider (read-only): a tall rounded track whose fill springs to [fraction] with a white knob.
 * A null fraction leaves the track empty.
 */
@Composable
fun PillSlider(label: String, value: String, fraction: Float?, fill: Color, startLabel: String?, endLabel: String?,
               description: String, delayMs: Long = 0, onClick: (() -> Unit)? = null) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val f = animatedFraction(fraction ?: 0f, reduced, delayMs)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .clearAndSetSemantics { contentDescription = description }
        .padding(horizontal = 6.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(label, Modifier.weight(1f), color = c.muted, fontSize = 13.sp)
            Text(value, color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.Normal, style = Tabular)
        }
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(c.track)) {
            if (fraction != null) {
                val width = maxOf(maxHeight, maxWidth * f)
                Box(Modifier.width(width).fillMaxHeight().clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(fill.copy(alpha = .5f), fill))))
                Box(Modifier.offset(x = width - maxHeight).size(maxHeight).padding(5.dp)
                    .shadow(3.dp, CircleShape).background(c.knob, CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(8.dp).background(fill, CircleShape))
                }
            }
        }
        if (startLabel != null || endLabel != null) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(startLabel.orEmpty(), Modifier.weight(1f), color = c.muted, fontSize = 11.sp, style = Tabular)
                Text(endLabel.orEmpty(), color = c.muted, fontSize = 11.sp, style = Tabular)
            }
        }
    }
}

