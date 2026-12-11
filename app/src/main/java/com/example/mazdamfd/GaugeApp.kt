package com.example.mazdamfd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

private data class Pick(val device: BluetoothDevice, val ble: Boolean)

private fun neededPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 31)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

private fun Context.hasPermissions() = neededPermissions().all {
    ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
}

/**
 * The whole gauge app (MFD rows, buttons and the adapter picker) as one composable,
 * so it can run full screen in MainActivity or inside the launcher's top right panel.
 * Customize Gauges is left to the caller via [onCustomize], so the launcher can show it full screen.
 */
@SuppressLint("MissingPermission")
@Composable
fun GaugeApp(vm: MfdViewModel, onCustomize: () -> Unit) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    var showPicker by remember { mutableStateOf(false) }
    var paired by remember { mutableStateOf(listOf<Pick>()) }
    var found by remember { mutableStateOf(listOf<Pick>()) }
    var scanning by remember { mutableStateOf(false) }

    val adapter: BluetoothAdapter? = remember {
        context.getSystemService(BluetoothManager::class.java)?.adapter
    }

    val scanCallback = remember {
        object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val d = result.device
                if (d.name != null && found.none { it.device.address == d.address }) {
                    found = found + Pick(d, true)
                }
            }
        }
    }

    fun stopScan() {
        if (scanning) {
            try { adapter?.bluetoothLeScanner?.stopScan(scanCallback) } catch (_: Exception) {}
            scanning = false
        }
    }

    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner ?: return
        found = emptyList()
        scanning = true
        try { scanner.startScan(scanCallback) } catch (_: Exception) { scanning = false }
    }

    fun openPicker() {
        paired = adapter?.bondedDevices?.map {
            Pick(it, ble = it.type == BluetoothDevice.DEVICE_TYPE_LE)
        } ?: emptyList()
        showPicker = true
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result -> if (result.values.all { it }) openPicker() }

    fun onMenu() {
        if (context.hasPermissions()) openPicker() else permLauncher.launch(neededPermissions())
    }

    LaunchedEffect(scanning) {
        if (scanning) {
            delay(15_000)
            stopScan()
        }
    }

    MfdScreen(
        state = state,
        onDisp = { vm.startDemo() },
        onReturn = { vm.disconnect() },
        onMenu = { onMenu() },
        onCustomize = onCustomize,
        onMode = { vm.toggleUnits() },
    )

    if (showPicker) {
        Dialog(onDismissRequest = { stopScan(); showPicker = false }) {
            Column(Modifier.background(Color(0xFF1A1A1A)).padding(16.dp)) {
                Text("Pick your OBD-II adapter", color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (scanning) "Scanning for BLE adapters..." else "Scan for BLE adapter (vLinker, Vgate iCar)",
                    color = Color(0xFFE5141C),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (scanning) stopScan() else startScan() }
                        .padding(vertical = 10.dp),
                )
                if (paired.isEmpty() && found.isEmpty()) {
                    Text(
                        "Nothing yet. For a BLE adapter like the vLinker BT4.0, turn the ignition on, don't pair it in Android settings, and tap Scan. Classic adapters must be paired first (PIN 1234 or 0000).",
                        color = Color.LightGray, fontSize = 13.sp,
                    )
                }
                LazyColumn {
                    items(found + paired) { p ->
                        Text(
                            "${if (p.ble) "BLE  " else "BT   "}${p.device.name ?: "Unknown"}  ${p.device.address}",
                            color = Color.White,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    stopScan()
                                    showPicker = false
                                    vm.connect(context, p.device, p.ble)
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}
