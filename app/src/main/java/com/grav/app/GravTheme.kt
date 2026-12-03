package com.grav.app

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.delay

/**
 * GRAV tokens: a pure black (dark) or pure white (light) canvas, quiet grey widget cards,
 * and one bright accent per widget, in the spirit of watch complications.
 */
@Immutable
data class GravColors(
    val dark: Boolean,
    val bg: Color, val card: Color, val cardHigh: Color,
    val ink: Color, val muted: Color, val faint: Color, val track: Color,
    val blue: Color, val green: Color, val lime: Color, val cyan: Color,
    val yellow: Color, val orange: Color, val pink: Color, val purple: Color, val red: Color,
)

val DarkGrav = GravColors(
    dark = true,
    bg = Color(0xFF000000), card = Color(0xFF111113), cardHigh = Color(0xFF1C1C1F),
    ink = Color(0xFFFFFFFF), muted = Color(0xFF8E8E93), faint = Color(0xFF2C2C2E), track = Color(0xFF242428),
    blue = Color(0xFF3D8BFF), green = Color(0xFF30D158), lime = Color(0xFFD4F25A), cyan = Color(0xFF3FE0D0),
    yellow = Color(0xFFFFD60A), orange = Color(0xFFFF9F0A), pink = Color(0xFFFF7A8A), purple = Color(0xFFA78BFA), red = Color(0xFFFF453A),
)

val LightGrav = GravColors(
    dark = false,
    bg = Color(0xFFFFFFFF), card = Color(0xFFF3F3F6), cardHigh = Color(0xFFE9E9EE),
    ink = Color(0xFF000000), muted = Color(0xFF6C6C72), faint = Color(0xFFE2E2E7), track = Color(0xFFE3E3E8),
    blue = Color(0xFF0A6CFF), green = Color(0xFF1FA64A), lime = Color(0xFF7FA30A), cyan = Color(0xFF00A09B),
    yellow = Color(0xFFD29A00), orange = Color(0xFFEF7600), pink = Color(0xFFE5486C), purple = Color(0xFF7C5CE6), red = Color(0xFFE0352B),
)

val LocalGrav = staticCompositionLocalOf { DarkGrav }

/** Tabular figures so live and animated numbers never jitter. */
val Tabular = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun GravTheme(content: @Composable () -> Unit) {
    val c = if (isSystemInDarkTheme()) DarkGrav else LightGrav
    val scheme = if (c.dark) darkColorScheme(
        primary = c.blue, onPrimary = Color.White, background = c.bg, onBackground = c.ink,
        surface = c.card, onSurface = c.ink, onSurfaceVariant = c.muted, surfaceContainerHigh = c.cardHigh,
        surfaceContainerHighest = c.track, outline = c.muted, error = c.red, scrim = Color.Black,
    ) else lightColorScheme(
        primary = c.blue, onPrimary = Color.White, background = c.bg, onBackground = c.ink,
        surface = c.card, onSurface = c.ink, onSurfaceVariant = c.muted, surfaceContainerHigh = Color.White,
        surfaceContainerHighest = c.track, outline = c.muted, error = c.red, scrim = Color.Black,
    )
    CompositionLocalProvider(LocalGrav provides c) { MaterialTheme(colorScheme = scheme, content = content) }
}

/** True when the user switched off animations (Developer options / Accessibility "Remove animations"). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

fun <T> gravSpring(reduced: Boolean, bouncy: Boolean = false): AnimationSpec<T> =
    if (reduced) snap() else spring(dampingRatio = if (bouncy) 0.62f else 0.86f, stiffness = if (bouncy) Spring.StiffnessMediumLow else 70f)

/** Animates from 0 on first show, then smoothly between later targets. Snaps under reduced motion. */
@Composable
fun animatedFraction(target: Float, reduced: Boolean, delayMs: Long = 0): Float {
    val anim = remember { Animatable(if (reduced) target else 0f) }
    LaunchedEffect(target, reduced) {
        if (reduced) anim.snapTo(target)
        else {
            if (anim.value == 0f && delayMs > 0) delay(delayMs)
            anim.animateTo(target, gravSpring(false))
        }
    }
    return anim.value
}
