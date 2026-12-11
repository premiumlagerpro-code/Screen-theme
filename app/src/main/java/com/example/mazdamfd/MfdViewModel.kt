package com.example.mazdamfd

import android.app.Application
import android.bluetooth.BluetoothDevice
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

data class MfdState(
    val values: Map<String, Float?> = emptyMap(),
    val status: String = "NOT CONNECTED",
    val demo: Boolean = true,
    val fahrenheit: Boolean = false,
    /** Labels of gauges the user has switched off in Customize Gauges. */
    val hidden: Set<String> = emptySet(),
)

class MfdViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("mfd", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        MfdState(hidden = loadHidden())
    )
    val state: StateFlow<MfdState> = _state

    private fun loadHidden(): Set<String> {
        val saved = prefs.getStringSet("hidden", emptySet())?.toSet() ?: emptySet()
        // at least one gauge must stay on, and no more than MAX_GAUGES
        val shown = Gauges.all.count { it.label !in saved }
        return if (shown < 1 || shown > MAX_GAUGES) emptySet() else saved
    }

    private var client: ObdClient? = null
    private var job: Job? = null

    init { startDemo() }

    fun startDemo() {
        stop()
        _state.value = _state.value.copy(demo = true, status = "DEMO")
        job = viewModelScope.launch {
            var t = 0f
            while (true) {
                val s = (sin(t) + 1f) / 2f
                val m = mapOf(
                    "VOLTAGE" to (12.2f + 2.2f * s),
                    "SPEED" to (240f * s),
                    "RPM" to (900f + 5500f * s),
                    "OIL-TEMP" to 96f,
                    "W-TEMP" to 90f,
                    "ACCELERATION" to (5f + 90f * s),
                    "INT-TEMP" to 34f,
                )
                _state.value = _state.value.copy(values = m)
                t += (2 * PI / 120).toFloat()
                delay(50)
            }
        }
    }

    fun connect(context: Context, device: BluetoothDevice, ble: Boolean) {
        stop()
        _state.value = _state.value.copy(demo = false, status = "CONNECTING...", values = emptyMap())
        job = viewModelScope.launch {
            val transport = if (ble) BleTransport(context.applicationContext, device) else ClassicTransport(device)
            val c = ObdClient(transport)
            client = c
            try {
                c.connect()
                _state.value = _state.value.copy(status = "CONNECTED")
                while (true) {
                    val m = HashMap<String, Float?>()
                    val visible = Gauges.all.filter { it.label !in _state.value.hidden }
                    if (visible.isEmpty()) delay(200)
                    for (g in visible) {
                        m[g.label] = c.read(g)
                    }
                    _state.value = _state.value.copy(values = m)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(status = "ERROR: ${e.message ?: "connection lost"}")
            } finally {
                c.close()
            }
        }
    }

    fun disconnect() {
        stop()
        _state.value = _state.value.copy(demo = false, status = "NOT CONNECTED", values = emptyMap())
    }

    /** Shows or hides one gauge on the main screen and remembers the choice. */
    fun setGaugeVisible(label: String, visible: Boolean) {
        val hidden = if (visible) _state.value.hidden - label else _state.value.hidden + label
        _state.value = _state.value.copy(hidden = hidden)
        prefs.edit().putStringSet("hidden", HashSet(hidden)).apply()
    }

    fun toggleUnits() {
        _state.value = _state.value.copy(fahrenheit = !_state.value.fahrenheit)
    }

    private fun stop() {
        job?.cancel()
        job = null
        client?.close()
        client = null
    }

    override fun onCleared() {
        stop()
    }
}
