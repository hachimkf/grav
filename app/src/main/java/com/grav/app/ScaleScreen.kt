package com.grav.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private enum class Phase { Starting, NeedPermission, Searching, Receiving, Saved, Error }

/**
 * Live scale tab. Opening it starts a visible-only BLE scan; leaving it (or backgrounding the app) stops it.
 * A stable kg reading is saved automatically once per weigh-in, with Undo. The next save needs the user to
 * step off (load removed) or a clearly new weight, so repeated broadcasts never create duplicates.
 * Nothing is shown as captured until the scale has actually sent a packet.
 */
@Composable
fun ScaleScreen(readings: List<Reading>, contentPadding: PaddingValues, onSave: (Double, Long) -> Unit, onUndo: (Long) -> Unit, onManual: () -> Unit) {
    val c = LocalGrav.current
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("scale", Context.MODE_PRIVATE) }
    var boundAddress by remember { mutableStateOf(preferences.getString("address", null)) }
    var phase by remember { mutableStateOf(Phase.Starting) }
    var errorText by remember { mutableStateOf("") }
    var live by remember { mutableStateOf<ScalePacket?>(null) }
    var address by remember { mutableStateOf<String?>(null) }
    var armed by remember { mutableStateOf(true) }
    var savedKg by remember { mutableStateOf<Double?>(null) }
    var savedAt by remember { mutableLongStateOf(0L) }
    var visible by remember { mutableStateOf(true) }

    fun handle(device: String, p: ScalePacket) {
        if (boundAddress != null && device != boundAddress) return
        if (address != null && address != device) return
        address = device
        live = p
        when {
            p.loadRemoved -> { armed = true; if (phase != Phase.Saved) phase = Phase.Searching }
            p.stable && validWeight(p.kg) -> {
                val repeat = savedKg != null && abs(savedKg!! - p.kg) < .15 && System.currentTimeMillis() - savedAt < 90_000
                if (armed && !repeat) {
                    val now = System.currentTimeMillis()
                    onSave(p.kg, now)
                    if (boundAddress == null) { preferences.edit { putString("address", device) }; boundAddress = device }
                    savedKg = p.kg; savedAt = now; armed = false; phase = Phase.Saved
                }
            }
            else -> {
                // A clearly different moving weight means a new weigh-in even if "load removed" was missed.
                if (savedKg != null && abs(savedKg!! - p.kg) > .3) armed = true
                if (armed) phase = Phase.Receiving
            }
        }
    }
    val scanner = remember {
        lateinit var s: ScaleBleScanner
        // A scan times out after 45 s; while this tab is on screen it simply starts again.
        s = ScaleBleScanner(context,
            onPacket = { device, p -> handle(device, p) },
            onStatus = { msg -> if (msg.startsWith("Scanning")) { if (phase != Phase.Saved) phase = Phase.Searching } else { errorText = msg; phase = Phase.Error } },
            onTimeout = { if (visible) s.start() })
        s
    }
    val permissions = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    fun granted() = permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (permissions.all { result[it] == true }) scanner.start() else phase = Phase.NeedPermission
    }
    fun begin() { if (granted()) scanner.start() else launcher.launch(permissions) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(scanner, lifecycle) {
        visible = true
        begin()
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> { visible = false; scanner.stop() }
                Lifecycle.Event.ON_START -> { visible = true; if (granted()) scanner.start() }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { visible = false; scanner.stop(); lifecycle.removeObserver(observer) }
    }

    val shownKg = live?.takeUnless { it.loadRemoved }?.kg
    val rest = readings.firstOrNull()?.kg ?: 70.0
    val (pillText, pillColor, pulsing) = when (phase) {
        Phase.Starting, Phase.Searching -> Triple(stringResource(R.string.scale_searching), c.blue, true)
        Phase.Receiving -> Triple(stringResource(R.string.scale_receiving), c.yellow, true)
        Phase.Saved -> Triple(stringResource(R.string.scale_saved), c.green, false)
        Phase.NeedPermission -> Triple(stringResource(R.string.scale_permission), c.orange, false)
        Phase.Error -> Triple(stringResource(R.string.scale_unavailable), c.red, false)
    }
    val hint = when (phase) {
        Phase.Starting, Phase.Searching -> stringResource(R.string.scale_hint_search)
        Phase.Receiving -> stringResource(R.string.scale_hint_receiving)
        Phase.Saved -> stringResource(R.string.scale_hint_saved)
        Phase.NeedPermission -> stringResource(R.string.scale_hint_permission)
        Phase.Error -> errorText
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.nav_scale), Modifier.weight(1f), fontSize = 32.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
            StatusPill(pillText, pillColor, pulsing)
        }
        Widget {
            ScaleDial(shownKg, rest)
            Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                ValueText(shownKg?.let { kg2(it) } ?: "—", "kg", size = 56.sp)
                Spacer(Modifier.height(4.dp))
                Text(hint, color = c.muted, fontSize = 14.sp, textAlign = TextAlign.Center)
                address?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.scale_device, it.takeLast(5), stringResource(if (boundAddress == it) R.string.scale_saved_device else R.string.scale_new_device)),
                        color = c.muted, fontSize = 12.sp)
                }
            }
        }
        AnimatedVisibility(phase == Phase.Saved && savedKg != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Widget {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        WidgetLabel(stringResource(R.string.scale_saved_label), c.green)
                        ValueText(savedKg?.let { kg2(it) } ?: "", "kg", size = 26.sp)
                        Text(Instant.ofEpochMilli(savedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")), color = c.muted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { onUndo(savedAt); savedKg = null; armed = true; phase = Phase.Searching }) { Text(stringResource(R.string.undo)) }
                }
            }
        }
        when (phase) {
            Phase.NeedPermission -> Button(onClick = { launcher.launch(permissions) }, Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.bg)) { Text(stringResource(R.string.scale_allow)) }
            Phase.Error -> Button(onClick = { phase = Phase.Searching; begin() }, Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.bg)) { Text(stringResource(R.string.scale_retry)) }
            else -> Unit
        }
        OutlinedButton(onClick = onManual, Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.enter_manually), color = c.ink) }
        Text(stringResource(R.string.scale_footnote), color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }
}
