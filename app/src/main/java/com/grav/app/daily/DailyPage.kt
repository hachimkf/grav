package com.grav.app.daily

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** Scroll position survives tab switches for the life of the process. */
private object WorkoutsMemory { var scroll = 0 }

/**
 * The Workouts destination. [today] comes from the app shell and also rolls over at local midnight while
 * this page is open.
 */
@Composable
fun DailyPage(today: LocalDate, padding: PaddingValues) {
    val context = LocalContext.current
    val store = remember { DailyPrefs(context) }
    val log = remember { MoveLog(context) }
    val moves = remember { DailyContent.moves(context) }
    DisposableEffect(Unit) { onDispose { log.close() } }

    var date by remember { mutableStateOf(today) }
    LaunchedEffect(today) { if (today > date) date = today }
    LaunchedEffect(date) {
        val wait = Duration.between(LocalDateTime.now(), date.plusDays(1).atStartOfDay()).toMillis().coerceAtLeast(1000)
        delay(wait + 500)
        date = LocalDate.now()
    }

    var playing by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val scroll = rememberScrollState(WorkoutsMemory.scroll)
    DisposableEffect(Unit) { onDispose { WorkoutsMemory.scroll = scroll.value } }

    WorkoutsScreen(date, store, log, moves, padding, scroll, refresh, onPlay = { playing = true })

    if (playing) {
        val prefs = remember { store.movePrefs() }
        val day = remember(date) { store.today(date, prefs) }
        val session = remember(day) { MovePlanner.build(day, prefs, moves) }
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
        ) {
            SessionPlayer(session, day, moves, store, log, onClose = { playing = false; refresh++ })
        }
    }
}
