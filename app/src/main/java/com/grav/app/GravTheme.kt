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
    val onAccent: Color get() = if (dark) Color(0xFF08101C) else Color.White
}

val LightGrav = GravColors(
    dark = false,
    bg = Color(0xFFF3F6FC),
    card = Color(0xFFFFFFFF),
    cardTonal = Color(0xFFEAF0FA),
    cardHigh = Color(0xFFDEE7F6),
    ink = Color(0xFF101828),
    muted = Color(0xFF56637A),
    faint = Color(0xFFDCE4F2),
    track = Color(0xFFE0E7F4),
    primary = ExpressiveTone(Color(0xFF1A63EB), Color(0xFFD9E6FF), Color(0xFF001C4D)),
    vitality = ExpressiveTone(Color(0xFF0B8754), Color(0xFFC9F2DD), Color(0xFF002B17)),
    fat = ExpressiveTone(Color(0xFFD64F33), Color(0xFFFFE0D6), Color(0xFF4C1104)),
    muscle = ExpressiveTone(Color(0xFF6B46E0), Color(0xFFEAE0FF), Color(0xFF210769)),
    water = ExpressiveTone(Color(0xFF007D99), Color(0xFFC8F0F8), Color(0xFF002A34)),
    metabolism = ExpressiveTone(Color(0xFFC06A00), Color(0xFFFFE8C4), Color(0xFF3E1F00)),
    bone = ExpressiveTone(Color(0xFFC23570), Color(0xFFFFDAE8), Color(0xFF4A0523)),
    danger = Color(0xFFD93025),
)

val DarkGrav = GravColors(
    dark = true,
    bg = Color(0xFF0D1118),
    card = Color(0xFF151C27),
    cardTonal = Color(0xFF1C2535),
    cardHigh = Color(0xFF253044),
    ink = Color(0xFFF2F5FB),
    muted = Color(0xFF9AA6BE),
    faint = Color(0xFF283347),
    track = Color(0xFF232D40),
    primary = ExpressiveTone(Color(0xFF7EB0FF), Color(0xFF162D54), Color(0xFFD9E6FF)),
    vitality = ExpressiveTone(Color(0xFF5BE0A0), Color(0xFF0E3424), Color(0xFFC9F2DD)),
    fat = ExpressiveTone(Color(0xFFFF9880), Color(0xFF461D14), Color(0xFFFFE0D6)),
    muscle = ExpressiveTone(Color(0xFFBDA6FF), Color(0xFF2B1C54), Color(0xFFEAE0FF)),
    water = ExpressiveTone(Color(0xFF5ADCF0), Color(0xFF0B333E), Color(0xFFC8F0F8)),
    metabolism = ExpressiveTone(Color(0xFFFFBE5C), Color(0xFF3F270A), Color(0xFFFFE8C4)),
    bone = ExpressiveTone(Color(0xFFFF8DB8), Color(0xFF45142A), Color(0xFFFFDAE8)),
    danger = Color(0xFFFF6B63),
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
    headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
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
        onPrimary = Color(0xFF00215A),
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
