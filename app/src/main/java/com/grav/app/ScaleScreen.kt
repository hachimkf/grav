package com.grav.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private enum class Phase { Starting, NeedPermission, Searching, Receiving, MeasuringBia, Saved, Error }

/**
 * Live Xiaomi Mi Body Composition Scale 2 tab.
 * Supports two-stage BLE capture:
 * 1) Weight stabilizes first -> enters MeasuringBia while user stands barefoot on the 4 ITO electrodes.
 * 2) When BIA impedance arrives (or after a 3.5s grace window if weighed with socks), saves the reading
 *    and seamlessly attaches impedance if a late BIA packet arrives before stepping off.
 */
@Composable
fun ScaleScreen(
    readings: List<Reading>,
    profile: UserProfile,
    contentPadding: PaddingValues,
    onSave: (kg: Double, timestamp: Long, impedance: Int?, onInserted: (Long) -> Unit) -> Unit,
    onAttachImpedance: (id: Long, impedance: Int) -> Unit,
    onUndo: (Long) -> Unit,
    onManual: () -> Unit,
) {
    val c = LocalGrav.current
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("scale", Context.MODE_PRIVATE) }
    var boundAddress by remember { mutableStateOf(preferences.getString("address", null)) }
    var phase by remember { mutableStateOf(Phase.Starting) }
    var errorText by remember { mutableStateOf("") }
    var live by remember { mutableStateOf<ScalePacket?>(null) }
    var address by remember { mutableStateOf<String?>(null) }
    var armed by remember { mutableStateOf(true) }
    var pendingStableKg by remember { mutableStateOf<Double?>(null) }
    var pendingDevice by remember { mutableStateOf<String?>(null) }
    var savedId by remember { mutableStateOf<Long?>(null) }
    var savedKg by remember { mutableStateOf<Double?>(null) }
    var savedImpedance by remember { mutableStateOf<Int?>(null) }
    var savedAt by remember { mutableLongStateOf(0L) }
    var visible by remember { mutableStateOf(true) }

    fun commitSave(device: String, kg: Double, impedance: Int?) {
        val now = System.currentTimeMillis()
        if (boundAddress == null) {
            preferences.edit { putString("address", device) }
            boundAddress = device
        }
        savedKg = kg
        savedImpedance = impedance
        savedAt = now
        savedId = null
        pendingStableKg = null
        armed = false
        phase = Phase.Saved
        onSave(kg, now, impedance) { id -> savedId = id }
    }

    // Grace period after weight stabilizes: wait up to 3.5s for Xiaomi Scale 2 BIA impedance packet,
    // then save weight-only (still upgrades in-place if impedance arrives shortly after).
    LaunchedEffect(phase, pendingStableKg) {
        val kg = pendingStableKg
        val dev = pendingDevice
        if (phase == Phase.MeasuringBia && kg != null && dev != null && armed) {
            delay(3500)
            if (phase == Phase.MeasuringBia && armed && pendingStableKg == kg) {
                commitSave(dev, kg, null)
            }
        }
    }

    fun handle(device: String, p: ScalePacket) {
        if (boundAddress != null && device != boundAddress) return
        if (address != null && address != device) return
        address = device
        live = p
        when {
            p.loadRemoved -> {
                // If user stepped off during BIA grace window, save the stabilized weight right away.
                if (phase == Phase.MeasuringBia && armed && pendingStableKg != null) {
                    commitSave(device, pendingStableKg!!, null)
                }
                armed = true
                pendingStableKg = null
                if (phase != Phase.Saved) phase = Phase.Searching
            }
            p.stable && validWeight(p.kg) -> {
                val imp = p.impedance?.takeIf(::validImpedance)
                // Case 1: Already saved weight-only moments ago; attach incoming BIA impedance in-place!
                val recentlySaved = savedKg != null && abs(savedKg!! - p.kg) < 0.15 && System.currentTimeMillis() - savedAt < 25_000
                if (!armed && recentlySaved && savedImpedance == null && imp != null && savedId != null) {
                    savedImpedance = imp
                    onAttachImpedance(savedId!!, imp)
                    return
                }
                val repeat = savedKg != null && abs(savedKg!! - p.kg) < 0.15 && System.currentTimeMillis() - savedAt < 90_000
                if (armed && !repeat) {
                    if (imp != null) {
                        commitSave(device, p.kg, imp)
                    } else {
                        pendingStableKg = p.kg
                        pendingDevice = device
                        phase = Phase.MeasuringBia
                    }
                }
            }
            else -> {
                if (savedKg != null && abs(savedKg!! - p.kg) > 0.3) armed = true
                if (armed) {
                    pendingStableKg = null
                    phase = Phase.Receiving
                }
            }
        }
    }

    val scanner = remember {
        lateinit var s: ScaleBleScanner
        s = ScaleBleScanner(
            context,
            onPacket = { device, p -> handle(device, p) },
            onStatus = { msg ->
                if (msg.startsWith("Scanning")) {
                    if (phase != Phase.Saved && phase != Phase.MeasuringBia) phase = Phase.Searching
                } else {
                    errorText = msg
                    phase = Phase.Error
                }
            },
            onTimeout = { if (visible) s.start() },
        )
        s
    }

    val permissions = if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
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

    val shownKg = live?.takeUnless { it.loadRemoved }?.kg ?: pendingStableKg
    val rest = readings.firstOrNull()?.kg ?: 70.0
    val (pillText, pillTone, pulsing) = when (phase) {
        Phase.Starting, Phase.Searching -> Triple(stringResource(R.string.scale_searching), c.primary, true)
        Phase.Receiving -> Triple(stringResource(R.string.scale_receiving), c.metabolism, true)
        Phase.MeasuringBia -> Triple(stringResource(R.string.scale_measuring_bia), c.muscle, true)
        Phase.Saved -> Triple(stringResource(R.string.scale_saved), c.vitality, false)
        Phase.NeedPermission -> Triple(stringResource(R.string.scale_permission), c.metabolism, false)
        Phase.Error -> Triple(stringResource(R.string.scale_unavailable), c.fat, false)
    }
    val hint = when (phase) {
        Phase.Starting, Phase.Searching -> stringResource(R.string.scale_hint_search)
        Phase.Receiving -> stringResource(R.string.scale_hint_receiving)
        Phase.MeasuringBia -> stringResource(R.string.scale_hint_bia)
        Phase.Saved -> if (savedImpedance != null) stringResource(R.string.scale_hint_saved_bia) else stringResource(R.string.scale_hint_saved)
        Phase.NeedPermission -> stringResource(R.string.scale_hint_permission)
        Phase.Error -> errorText
    }
    val savedComposition = remember(savedKg, savedImpedance, profile) {
        val w = savedKg
        val imp = savedImpedance
        if (w != null && imp != null) computeBodyComposition(w, imp, profile) else null
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.nav_scale), style = MaterialTheme.typography.headlineLarge, color = c.ink)
                Text("Xiaomi Body Composition Scale 2", color = c.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            StatusPill(pillText, pillTone.accent, pillTone.container, pulsing)
        }

        Widget(containerColor = c.card, contentColor = c.ink, cornerRadius = 32.dp) {
            ScaleDial(shownKg, rest, accent = pillTone.accent)
            Column(
                Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ValueText(shownKg?.let { kg2(it) } ?: "—", "KG", size = 54.sp, color = c.ink)
                if (phase == Phase.MeasuringBia) {
                    Spacer(Modifier.height(10.dp))
                    WavyLinearProgress(
                        progress = 0.72f,
                        color = c.muscle.accent,
                        trackColor = c.muscle.container,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(hint, color = c.muted, fontSize = 14.sp, textAlign = TextAlign.Center)
                address?.let {
                    Spacer(Modifier.height(6.dp))
                    StatusPill(
                        text = stringResource(
                            R.string.scale_device,
                            it.takeLast(5),
                            stringResource(if (boundAddress == it) R.string.scale_saved_device else R.string.scale_new_device),
                        ),
                        color = c.muted,
                        containerColor = c.cardTonal,
                        showDot = false,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = phase == Phase.Saved && savedKg != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Widget(containerColor = c.vitality.container, contentColor = c.vitality.onContainer, cornerRadius = 28.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        WidgetLabel(stringResource(R.string.scale_saved_label), c.vitality.accent)
                        ValueText(savedKg?.let { kg2(it) } ?: "", "KG", size = 28.sp, color = c.vitality.onContainer)
                        val timeText = Instant.ofEpochMilli(savedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
                        Text(
                            savedImpedance?.let { "$timeText · BIA $it Ω captured" } ?: "$timeText · Weight only",
                            color = c.vitality.onContainer.copy(alpha = 0.76f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            onUndo(savedAt)
                            savedKg = null; savedImpedance = null; savedId = null
                            armed = true; phase = Phase.Searching
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = c.vitality.onContainer.copy(alpha = 0.12f),
                            contentColor = c.vitality.onContainer,
                        ),
                    ) {
                        Text(stringResource(R.string.undo), fontWeight = FontWeight.Bold)
                    }
                }
                if (savedComposition != null) {
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        QuickStatPill("Fat", "${kg1(savedComposition.bodyFatPct)}%", c.vitality.onContainer)
                        QuickStatPill("Muscle", "${kg1(savedComposition.skeletalMuscleKg)} kg", c.vitality.onContainer)
                        QuickStatPill("Water", "${kg1(savedComposition.bodyWaterPct)}%", c.vitality.onContainer)
                        QuickStatPill("Score", "${savedComposition.bodyScore}", c.vitality.onContainer)
                    }
                }
            }
        }

        when (phase) {
            Phase.NeedPermission -> Button(
                onClick = { launcher.launch(permissions) },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = CircleShape,
            ) { Text(stringResource(R.string.scale_allow), fontWeight = FontWeight.Bold) }
            Phase.Error -> Button(
                onClick = { phase = Phase.Searching; begin() },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = CircleShape,
            ) { Text(stringResource(R.string.scale_retry), fontWeight = FontWeight.Bold) }
            else -> Unit
        }

        FilledTonalButton(
            onClick = onManual,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = CircleShape,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = c.cardTonal, contentColor = c.ink),
        ) {
            Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.enter_manually), fontWeight = FontWeight.Bold)
        }

        Widget(containerColor = c.cardTonal, contentColor = c.ink, cornerRadius = 24.dp, padding = 16.dp) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(38.dp).clip(cloverShape()).background(c.primary.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Sensors, null, tint = c.primary.accent, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Barefoot BIA sensor tip", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.ink)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.scale_footnote),
                        color = c.muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickStatPill(label: String, value: String, ink: Color) {
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ink.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, fontSize = 10.sp, color = ink.copy(alpha = 0.72f), fontWeight = FontWeight.SemiBold)
        Text(value, fontSize = 13.sp, color = ink, fontWeight = FontWeight.ExtraBold, style = Tabular)
    }
}
