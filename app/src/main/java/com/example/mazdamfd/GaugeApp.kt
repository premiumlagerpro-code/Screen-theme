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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.saveable.rememberSaveable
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

private enum class GaugePage { GAUGES, CUSTOMIZE, DIAG }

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
 * Customize Gauges and OBD DIAG open as pages inside the same area, and BACK returns to the gauges.
 */
@SuppressLint("MissingPermission")
@Composable
fun GaugeApp(vm: MfdViewModel) {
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

    var page by rememberSaveable { mutableStateOf(GaugePage.GAUGES) }
    BackHandler(enabled = page != GaugePage.GAUGES) { page = GaugePage.GAUGES }

    when (page) {
        GaugePage.GAUGES -> MfdScreen(
            state = state,
            onDisp = { vm.startDemo() },
            onReturn = { vm.disconnect() },
            onMenu = { onMenu() },
            onCustomize = { page = GaugePage.CUSTOMIZE },
            onDiag = { page = GaugePage.DIAG },
            onMode = { vm.toggleUnits() },
        )
        GaugePage.CUSTOMIZE -> CustomizeScreen(
            hidden = state.hidden,
            onToggle = { label, visible -> vm.setGaugeVisible(label, visible) },
            onBack = { page = GaugePage.GAUGES },
        )
        GaugePage.DIAG -> DiagScreen(vm, onBack = { page = GaugePage.GAUGES })
    }

    if (showPicker) {
        Dialog(onDismissRequest = { stopScan(); showPicker = false }) {
            Column(Modifier.background(Bg).padding(16.dp)) {
                Text("Pick your OBD-II adapter", color = Ink, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (scanning) "Scanning for BLE adapters..." else "Scan for BLE adapter (vLinker, Vgate iCar)",
                    color = Red,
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
                            color = Ink,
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
