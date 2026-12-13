package com.grav.app

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** A Material 3 Expressive tonal palette role (accent + soft container + crisp on-container ink). */
@Immutable
data class ExpressiveTone(
    val accent: Color,
    val container: Color,
    val onContainer: Color,
)

/**
 * GRAV Material 3 Expressive color tokens inspired by Google Health:
 * soft tinted surfaces, bold expressive tonal containers per body metric, and crisp legible ink.
 */
@Immutable
data class GravColors(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val cardTonal: Color,
    val cardHigh: Color,
    val ink: Color,
    val muted: Color,
    val faint: Color,
    val track: Color,
    val primary: ExpressiveTone,
    val vitality: ExpressiveTone,
    val fat: ExpressiveTone,
    val muscle: ExpressiveTone,
    val water: ExpressiveTone,
    val metabolism: ExpressiveTone,
    val bone: ExpressiveTone,
    val danger: Color,
) {
    fun forCategory(cat: MetricCategory): ExpressiveTone = when (cat) {
        MetricCategory.Weight -> primary
        MetricCategory.Fat -> fat
        MetricCategory.Muscle -> muscle
        MetricCategory.Water -> water
        MetricCategory.Metabolism -> metabolism
        MetricCategory.Bone -> bone
        MetricCategory.Vitality -> vitality
    }

    fun forZone(zone: MetricZone): ExpressiveTone = when (zone) {
        MetricZone.Optimal -> vitality
        MetricZone.Low -> primary
        MetricZone.Elevated -> metabolism
        MetricZone.High -> fat
    }

    /** High-contrast foreground ink for solid accent pills/badges in both light and dark modes. */
    val onAccent: Color get() = Color.White
}

// Dot-matrix monochrome language: warm grey canvas, white tiles, black ink, one signal orange.
// Metric tones stay distinct but quiet (ink-led), so orange is reserved for "your progress".
private val Signal = Color(0xFFFF5A1F)

val LightGrav = GravColors(
    dark = false,
    bg = Color(0xFFE9E9E6),
    card = Color(0xFFF8F8F6),
    cardTonal = Color(0xFFEFEFEC),
    cardHigh = Color(0xFFE2E2DF),
    ink = Color(0xFF111111),
    muted = Color(0xFF7D7D7A),
    faint = Color(0xFFD9D9D5),
    track = Color(0xFFE1E1DD),
    primary = ExpressiveTone(Signal, Color(0xFFFFE4D9), Color(0xFF4A1400)),
    vitality = ExpressiveTone(Signal, Color(0xFFFFE4D9), Color(0xFF4A1400)),
    fat = ExpressiveTone(Color(0xFF2B2B2B), Color(0xFFE6E6E3), Color(0xFF111111)),
    muscle = ExpressiveTone(Color(0xFF3D3D3D), Color(0xFFE6E6E3), Color(0xFF111111)),
    water = ExpressiveTone(Color(0xFF5A5A58), Color(0xFFE6E6E3), Color(0xFF111111)),
    metabolism = ExpressiveTone(Color(0xFF111111), Color(0xFFE2E2DF), Color(0xFF111111)),
    bone = ExpressiveTone(Color(0xFF6B6B68), Color(0xFFE6E6E3), Color(0xFF111111)),
    danger = Color(0xFFD7261E),
)

val DarkGrav = GravColors(
    dark = true,
    bg = Color(0xFF000000),
    card = Color(0xFF141414),
    cardTonal = Color(0xFF1D1D1D),
    cardHigh = Color(0xFF262626),
    ink = Color(0xFFF2F2F0),
    muted = Color(0xFF8E8E8B),
    faint = Color(0xFF2A2A2A),
    track = Color(0xFF262626),
    primary = ExpressiveTone(Signal, Color(0xFF3A1606), Color(0xFFFFE4D9)),
    vitality = ExpressiveTone(Signal, Color(0xFF3A1606), Color(0xFFFFE4D9)),
    fat = ExpressiveTone(Color(0xFFE6E6E3), Color(0xFF242424), Color(0xFFF2F2F0)),
    muscle = ExpressiveTone(Color(0xFFCFCFCC), Color(0xFF242424), Color(0xFFF2F2F0)),
    water = ExpressiveTone(Color(0xFFB0B0AD), Color(0xFF242424), Color(0xFFF2F2F0)),
    metabolism = ExpressiveTone(Color(0xFFF2F2F0), Color(0xFF2A2A2A), Color(0xFFF2F2F0)),
    bone = ExpressiveTone(Color(0xFF9A9A97), Color(0xFF242424), Color(0xFFF2F2F0)),
    danger = Color(0xFFFF5A52),
)

val LocalGrav = staticCompositionLocalOf { LightGrav }

/** Tabular figures so live and animated numbers never jitter. */
val Tabular = TextStyle(fontFeatureSettings = "tnum")

/** Material 3 Expressive grouped-card item corners (outer 24dp, inner 8dp). */
fun groupedItemShape(index: Int, count: Int): RoundedCornerShape = when {
    count <= 1 -> RoundedCornerShape(26.dp)
    index == 0 -> RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
    index == count - 1 -> RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 26.dp, bottomEnd = 26.dp)
    else -> RoundedCornerShape(8.dp)
}

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val ExpressiveTypography = Typography(
    displayLarge = TextStyle(fontSize = 56.sp, lineHeight = 62.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp),
    displayMedium = TextStyle(fontSize = 42.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
)

@Composable
fun GravTheme(content: @Composable () -> Unit) {
    val c = if (isSystemInDarkTheme()) DarkGrav else LightGrav
    val scheme = if (c.dark) darkColorScheme(
        primary = c.primary.accent,
        onPrimary = Color.White,
        primaryContainer = c.primary.container,
        onPrimaryContainer = c.primary.onContainer,
        secondary = c.vitality.accent,
        onSecondary = Color(0xFF00321B),
        secondaryContainer = c.vitality.container,
        onSecondaryContainer = c.vitality.onContainer,
        tertiary = c.muscle.accent,
        onTertiary = Color(0xFF210868),
        tertiaryContainer = c.muscle.container,
        onTertiaryContainer = c.muscle.onContainer,
        background = c.bg,
        onBackground = c.ink,
        surface = c.card,
        onSurface = c.ink,
        onSurfaceVariant = c.muted,
        surfaceContainerLowest = c.bg,
        surfaceContainerLow = c.card,
        surfaceContainer = c.cardTonal,
        surfaceContainerHigh = c.cardHigh,
        surfaceContainerHighest = c.track,
        outline = c.muted,
        outlineVariant = c.faint,
        error = c.danger,
        scrim = Color.Black,
    ) else lightColorScheme(
        primary = c.primary.accent,
        onPrimary = Color.White,
        primaryContainer = c.primary.container,
        onPrimaryContainer = c.primary.onContainer,
        secondary = c.vitality.accent,
        onSecondary = Color.White,
        secondaryContainer = c.vitality.container,
        onSecondaryContainer = c.vitality.onContainer,
        tertiary = c.muscle.accent,
        onTertiary = Color.White,
        tertiaryContainer = c.muscle.container,
        onTertiaryContainer = c.muscle.onContainer,
        background = c.bg,
        onBackground = c.ink,
        surface = c.card,
        onSurface = c.ink,
        onSurfaceVariant = c.muted,
        surfaceContainerLowest = c.card,
        surfaceContainerLow = c.card,
        surfaceContainer = c.cardTonal,
        surfaceContainerHigh = c.cardHigh,
        surfaceContainerHighest = c.track,
        outline = c.muted,
        outlineVariant = c.faint,
        error = c.danger,
        scrim = Color.Black,
    )
    CompositionLocalProvider(LocalGrav provides c) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = ExpressiveShapes,
            typography = ExpressiveTypography,
            content = content,
        )
    }
}

/** True when the user switched off animations (Developer options / Accessibility "Remove animations"). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** M3 Expressive spring physics: energetic overshoot when bouncy, smooth spatial settle otherwise. */
fun <T> gravSpring(reduced: Boolean, bouncy: Boolean = false): AnimationSpec<T> =
    if (reduced) snap() else spring(
        dampingRatio = if (bouncy) 0.58f else 0.78f,
        stiffness = if (bouncy) Spring.StiffnessMediumLow else 220f,
    )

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
