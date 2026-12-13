package com.grav.app.daily

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.grav.app.PageTitle
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Scroll positions survive tab switches for the life of the process; the window choice is persisted. */
private object DailyMemory {
    val scroll = intArrayOf(0, 0)
}

/**
 * The Daily destination: one tab with two windows, Move and Dinner. [today] comes from the app shell and also
 * rolls over at local midnight while this page is open.
 */
@Composable
fun DailyPage(today: LocalDate, padding: PaddingValues) {
    val context = LocalContext.current
    val store = remember { DailyPrefs(context) }
    val log = remember { MoveLog(context) }
    val moves = remember { DailyContent.moves(context) }
    val dinners = remember { DailyContent.dinners(context) }
    DisposableEffect(Unit) { onDispose { log.close() } }

    var date by remember { mutableStateOf(today) }
    LaunchedEffect(today) { if (today > date) date = today }
    LaunchedEffect(date) {
        val wait = Duration.between(LocalDateTime.now(), date.plusDays(1).atStartOfDay()).toMillis().coerceAtLeast(1000)
        delay(wait + 500)
        date = LocalDate.now()
    }

    var window by rememberSaveable { mutableIntStateOf(store.window) }
    var playing by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }

    key(window) {
        val scroll = rememberScrollState(DailyMemory.scroll[window])
        DisposableEffect(Unit) { onDispose { DailyMemory.scroll[window] = scroll.value } }
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PageTitle("Daily", date.format(DateTimeFormatter.ofPattern("EEEE d MMMM")))
            Segmented(listOf("Move", "Dinner"), window, { DailyMemory.scroll[window] = scroll.value; window = it; store.window = it })
            if (window == 0) MoveWindow(date, store, log, moves, onPlay = { _, _ -> playing = true }, refresh = refresh)
            else DinnerWindow(date, store, dinners)
        }
    }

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
