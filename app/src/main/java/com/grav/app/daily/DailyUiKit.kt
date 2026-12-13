package com.grav.app.daily

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.grav.app.LocalGrav
import com.grav.app.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Pill chip in the app's style: ink when selected, card otherwise. */
@Composable
internal fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = LocalGrav.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (selected) c.ink else c.card,
        contentColor = if (selected) c.bg else if (enabled) c.ink else c.muted,
        modifier = modifier,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** Two-option segmented switch (Move | Dinner). */
@Composable
internal fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalGrav.current
    Row(
        modifier
            .fillMaxWidth()
            .background(c.card, CircleShape)
            .padding(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Surface(
                onClick = { onSelect(i) },
                shape = CircleShape,
                color = if (on) c.ink else c.card,
                contentColor = if (on) c.bg else c.ink,
                modifier = Modifier.weight(1f),
            ) {
                Text(label, Modifier.padding(vertical = 10.dp), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun rememberAssetBitmap(path: String?): ImageBitmap? {
    val context = LocalContext.current
    val state = produceState<ImageBitmap?>(null, path) {
        value = if (path == null) null else withContext(Dispatchers.IO) {
            runCatching { context.assets.open(path).use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
        }
    }
    return state.value
}

/**
 * Looping frame demonstration, tinted with the theme ink. It only animates while [play] is true, the screen is
 * resumed (paused offscreen / in background) and reduced motion is off; otherwise it shows one still frame.
 * Draws nothing when the move has no media: callers show [NoMediaNote] and the written steps instead.
 */
@Composable
internal fun ExerciseAnimation(exercise: Exercise, play: Boolean, modifier: Modifier = Modifier) {
    val c = LocalGrav.current
    val reduced = rememberReducedMotion()
    val lifecycle = LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val frames = exercise.frames.map { rememberAssetBitmap(it) }
    if (exercise.frames.isEmpty()) return
    val sequence = exercise.sequence.ifEmpty { exercise.frames.indices.toList() }
    val still = sequence.getOrElse(sequence.size / 2) { 0 }
    var step by remember(exercise.id) { mutableIntStateOf(0) }
    val animate = play && !reduced && lifecycle.value.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(exercise.id, animate) {
        while (animate) {
            delay(exercise.frameMs.toLong())
            step = (step + 1) % sequence.size
        }
    }
    val index = if (animate) sequence[step] else still
    frames.getOrNull(index)?.let { bmp ->
        Image(
            bmp,
            contentDescription = "${exercise.name} demonstration",
            colorFilter = ColorFilter.tint(c.ink),
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    }
}

internal fun hasMedia(e: Exercise) = e.frames.isNotEmpty()

@Composable
internal fun NoMediaNote(modifier: Modifier = Modifier) {
    val c = LocalGrav.current
    Box(
        modifier.background(c.cardTonal, RoundedCornerShape(24.dp)).padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("No demonstration for this move. Follow the steps below.", color = c.muted, fontSize = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

internal fun mmss(seconds: Int): String = "%02d:%02d".format(seconds / 60, seconds % 60)
