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
import kotlinx.coroutines.delay

/** GRAV design tokens. Calm blue, with pastel sky / lilac / sage companions. */
@Immutable
data class GravColors(
    val dark: Boolean,
    val paper: Color, val surface: Color, val ink: Color, val muted: Color,
    val blue: Color, val onBlue: Color,
    val sky: Color, val lilac: Color, val sage: Color,
    val skyAccent: Color, val lilacAccent: Color, val sageAccent: Color,
    val track: Color, val knob: Color,
    val gradientTop: Color, val gradientMid: Color,
    val navContainer: Color, val navIcon: Color,
)

val LightGrav = GravColors(
    dark = false,
    paper = Color(0xFFF4F7FB), surface = Color.White, ink = Color(0xFF1C2430), muted = Color(0xFF5A6876),
    blue = Color(0xFF2F7FE6), onBlue = Color.White,
    sky = Color(0xFFDCEBF7), lilac = Color(0xFFE8E2F6), sage = Color(0xFFE1ECDA),
    skyAccent = Color(0xFF3D8AE8), lilacAccent = Color(0xFF8B79C9), sageAccent = Color(0xFF5F9A64),
    track = Color(0xFFE7EDF4), knob = Color.White,
    gradientTop = Color(0xFF3A8CEB), gradientMid = Color(0xFFA3CBF4),
    navContainer = Color.White, navIcon = Color(0xFF6B7F95),
)

// Dark: near-black charcoal surfaces, one vivid blue, soft blue glow (user's dark reference).
val DarkGrav = GravColors(
    dark = true,
    paper = Color(0xFF131417), surface = Color(0xFF1F2024), ink = Color(0xFFF3F4F6), muted = Color(0xFF8E9199),
    blue = Color(0xFF2F6BFF), onBlue = Color.White,
    sky = Color(0xFF1F2024), lilac = Color(0xFF1F2024), sage = Color(0xFF1F2024),
    skyAccent = Color(0xFF2F6BFF), lilacAccent = Color(0xFF5B8CFF), sageAccent = Color(0xFF8DB0FF),
    track = Color(0xFF2C2E33), knob = Color(0xFFF3F4F6),
    gradientTop = Color(0xFF1A3F9E), gradientMid = Color(0xFF16213F),
    navContainer = Color(0xFF1F2024), navIcon = Color(0xFF8E9199),
)

val LocalGrav = staticCompositionLocalOf { LightGrav }

@Composable
fun GravTheme(content: @Composable () -> Unit) {
    val c = if (isSystemInDarkTheme()) DarkGrav else LightGrav
    val scheme = if (c.dark) darkColorScheme(
        primary = c.blue, onPrimary = c.onBlue, background = c.paper, onBackground = c.ink,
        surface = c.surface, onSurface = c.ink, onSurfaceVariant = c.muted, surfaceContainerHigh = c.surface,
        surfaceContainerHighest = c.track, outline = c.muted,
    ) else lightColorScheme(
        primary = c.blue, onPrimary = c.onBlue, background = c.paper, onBackground = c.ink,
        surface = c.surface, onSurface = c.ink, onSurfaceVariant = c.muted, surfaceContainerHigh = c.surface,
        surfaceContainerHighest = c.track, outline = c.muted,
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
