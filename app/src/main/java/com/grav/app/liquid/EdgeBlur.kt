package com.grav.app.liquid

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Edge blur from GRAV's sibling app Mintline: content drawn by [glassSource] is recorded into a
 * GraphicsLayer and re-drawn, blurred and alpha-masked, at the top and bottom screen edges so
 * scrolling content dissolves under the status bar and the floating nav bar.
 * Below Android 12 (no RenderEffect) only the soft scrim is drawn.
 */
@Stable
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

/** Marks the content that glass surfaces should refract. */
fun Modifier.glassSource(backdrop: GlassBackdrop): Modifier = this
    .onGloballyPositioned { backdrop.origin = it.positionInRoot() }
    .drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }

private val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Progressive "gradient blur" for screen edges: the backdrop is blurred and
 * faded in with a vertical alpha mask, then a soft background-coloured scrim
 * sits on top so headers and the nav bar stay legible over busy content.
 *
 * @param fromTop true for the status-bar edge (strongest at the top),
 *                false for the bottom edge behind the nav bar.
 */
fun Modifier.edgeBlur(
    fromTop: Boolean,
    backdrop: GlassBackdrop? = null,
    blurRadius: Dp = 18.dp,
    scrimColor: Color,
    scrimAlpha: Float = 0.75f,
): Modifier = composed {
    val source = backdrop ?: LocalGlassBackdrop.current
    val layer = rememberGraphicsLayer()
    var position by remember { mutableStateOf(Offset.Zero) }
    val blurPx = with(LocalDensity.current) { blurRadius.toPx() }
    val effect = remember(blurPx) {
        if (supportsBlur) androidx.compose.ui.graphics.BlurEffect(blurPx, blurPx, androidx.compose.ui.graphics.TileMode.Clamp) else null
    }
    this
        .onGloballyPositioned { position = it.positionInRoot() }
        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithCache {
            val mask = Brush.verticalGradient(
                if (fromTop) listOf(Color.Black, Color.Black, Color.Transparent)
                else listOf(Color.Transparent, Color.Black, Color.Black)
            )
            val scrim = Brush.verticalGradient(
                if (fromTop) listOf(scrimColor.copy(alpha = scrimAlpha), scrimColor.copy(alpha = 0f))
                else listOf(scrimColor.copy(alpha = 0f), scrimColor.copy(alpha = scrimAlpha))
            )
            onDrawBehind {
                if (effect != null && source != null) {
                    layer.renderEffect = effect
                    layer.record {
                        translate(source.origin.x - position.x, source.origin.y - position.y) {
                            drawLayer(source.layer)
                        }
                    }
                    drawLayer(layer)
                    drawRect(mask, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                }
                drawRect(scrim)
            }
        }
}
