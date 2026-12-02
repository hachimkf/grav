package com.grav.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale

@Composable
fun ScaleDialog(onDismiss: () -> Unit, onSave: (Double, Long) -> Unit) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("scale", Context.MODE_PRIVATE) }
    val boundAddress = remember { preferences.getString("address", null) }
    var address by remember { mutableStateOf<String?>(null) }
    var packet by remember { mutableStateOf<ScalePacket?>(null) }
    var status by remember { mutableStateOf("Set your scale to kilograms. Step on to wake it, then start scanning.") }
    var receivedAt by remember { mutableLongStateOf(0L) }
    var consumed by remember { mutableStateOf(false) }
    val scanner = remember {
        ScaleBleScanner(context, onPacket = { device, incoming ->
            if ((boundAddress == null || device == boundAddress) && (address == null || address == device)) {
                address = device
                packet = incoming
                receivedAt = System.currentTimeMillis()
                status = when { incoming.loadRemoved -> "Step on the scale again."; incoming.stable -> "Weight stabilized. Check the value before saving."; else -> "Receiving your weight. Hold still." }
            }
        }, onStatus = { status = it })
    }
    val permissions = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (permissions.all { result[it] == true }) scanner.start() else status = "Allow Bluetooth permissions in Android app settings to use your scale. You can still add a weight manually."
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(scanner, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) { scanner.stop(); packet = null; status = "Scan paused. Start scanning to continue." } }
        lifecycle.addObserver(observer)
        onDispose { scanner.stop(); lifecycle.removeObserver(observer) }
    }
    // Expire finalized broadcasts instead of saving an old preview minutes later.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); now = System.currentTimeMillis() } }
    val canSave = !consumed && packet?.let { it.stable && !it.loadRemoved && validWeight(it.kg) } == true && now - receivedAt < 30_000
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Weigh with your scale") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(status)
            Text(packet?.takeUnless { it.loadRemoved }?.let { String.format(Locale.getDefault(), "%.2f kg", it.kg) } ?: "— kg", fontSize = 48.sp)
            address?.let { Text("Scale ending ${it.takeLast(5)} · ${if (boundAddress != null) "Saved scale" else "New scale"}", fontSize = 12.sp) }
            Text("Weight capture only in this version. Body composition estimates are not calculated.", fontSize = 12.sp)
            OutlinedButton(onClick = {
                packet = null; address = null
                if (permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) scanner.start() else launcher.launch(permissions)
            }) { Text("Start scanning") }
        }
    }, confirmButton = { Button(enabled = canSave, onClick = {
        if (!consumed && canSave) {
            consumed = true; scanner.stop()
            // Device binding is local and only occurs after explicit confirmation of a reading.
            preferences.edit().putString("address", address).apply()
            onSave(packet!!.kg, receivedAt)
        }
    }) { Text("Save reading") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
