package com.grav.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
