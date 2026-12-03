package com.grav.app

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid

/** Activity-visible scan only. No background service, network access, or GATT pairing. */
class ScaleBleScanner(context: Context, private val onPacket: (String, ScalePacket) -> Unit, private val onStatus: (String) -> Unit,
                      private val onTimeout: (() -> Unit)? = null) {
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var scanner: android.bluetooth.le.BluetoothLeScanner? = null
    private var running = false
    private val uuid = ParcelUuid.fromString("0000181b-0000-1000-8000-00805f9b34fb")
    private val timeout = Runnable { stop(); onTimeout?.invoke() ?: onStatus("No finalized reading yet. Wake your scale and try again.") }
    private val callback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!running) return
            val packet = result.scanRecord?.getServiceData(uuid)?.let(XiaomiScaleParser::parse) ?: return
            handler.post { if (running) onPacket(result.device.address, packet) }
        }
        override fun onScanFailed(errorCode: Int) {
            handler.post { stop(); onStatus("Bluetooth scan failed ($errorCode). Try again.") }
        }
    }
    val isRunning get() = running
    @SuppressLint("MissingPermission")
    fun start() {
        if (running) return
        stop()
        try {
            val adapter = manager?.adapter
            if (adapter == null) { onStatus("This device does not support Bluetooth LE."); return }
            if (!adapter.isEnabled) { onStatus("Turn on Bluetooth in Android settings, then try again."); return }
            scanner = adapter.bluetoothLeScanner
            if (scanner == null) { onStatus("Bluetooth is unavailable. Try again."); return }
            running = true
            scanner?.startScan(listOf(ScanFilter.Builder().setServiceData(uuid, byteArrayOf()).build()), ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
            onStatus("Scanning. Step on your scale and hold still.")
            handler.postDelayed(timeout, 45_000)
        } catch (_: SecurityException) { running = false; onStatus("Bluetooth permission is required. Allow it in Android app settings.") }
          catch (_: IllegalStateException) { running = false; onStatus("Bluetooth was turned off. Turn it on and try again.") }
    }
    @SuppressLint("MissingPermission")
    fun stop() {
        running = false
        handler.removeCallbacks(timeout)
        try { scanner?.stopScan(callback) } catch (_: SecurityException) { } catch (_: IllegalStateException) { }
        scanner = null
    }
}
