package com.example.mazdamfd

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One row on the MFD. [pid] is the standard OBD-II mode 01 PID (hex string, e.g. "05").
 * A null [pid] means the car publishes no such reading, so the row always shows "---".
 * [decode] turns the raw data bytes into a display value. A null value is shown as "---".
 */
data class GaugeDef(
    val label: String,
    val icon: GaugeIcon,
    val pid: String?,
    val unit: String,
    val min: Float,
    val max: Float,
    val decimals: Int,
    val decode: (IntArray) -> Float?,
)

/** The main screen has room for this many gauge rows; Customize Gauges never lets more be ticked on. */
const val MAX_GAUGES = 7

enum class GaugeIcon { VOLTAGE, SPEED, RPM, OIL_TEMP, WATER_TEMP, ACCEL, INTAKE_TEMP }

/**
 * What a stock Mazda 6 GG actually exposes on the generic OBD-II port.
 *
 * VOLTAGE: control module (battery) voltage, PID 42, shown from 9 to 16 V. It is read by the ECU,
 * so it can differ slightly from the voltage at the battery terminals.
 *
 * OIL-TEMP (PID 5C) is optional in the standard and many Mazda ECUs of this era do not answer it,
 * in which case that row also shows "---".
 *
 * ACCELERATION is the accelerator/throttle opening in % (PID 11).
 */
object Gauges {
    val all = listOf(
        GaugeDef("VOLTAGE", GaugeIcon.VOLTAGE, "42", "V", 9f, 16f, 1) { b ->
            if (b.size >= 2) (b[0] * 256 + b[1]) / 1000f else null
        },
        GaugeDef("SPEED", GaugeIcon.SPEED, "0D", "km/h", 0f, 240f, 0) { b ->
            b.getOrNull(0)?.toFloat()
        },
        GaugeDef("RPM", GaugeIcon.RPM, "0C", "rpm", 0f, 7000f, 0) { b ->
            if (b.size >= 2) (b[0] * 256 + b[1]) / 4f else null
        },
        GaugeDef("OIL-TEMP", GaugeIcon.OIL_TEMP, "5C", "°C", 40f, 160f, 0) { b ->
            b.getOrNull(0)?.let { it - 40f }
        },
        GaugeDef("W-TEMP", GaugeIcon.WATER_TEMP, "05", "°C", 40f, 150f, 0) { b ->
            b.getOrNull(0)?.let { it - 40f }
        },
        GaugeDef("ACCELERATION", GaugeIcon.ACCEL, "11", "%", 0f, 100f, 1) { b ->
            b.getOrNull(0)?.let { it * 100f / 255f }
        },
        GaugeDef("INT-TEMP", GaugeIcon.INTAKE_TEMP, "0F", "°C", -20f, 80f, 0) { b ->
            b.getOrNull(0)?.let { it - 40f }
        },
    )
}

/** ELM327 client. Works over any [ObdTransport] (classic Bluetooth or Bluetooth LE). */
class ObdClient(private val transport: ObdTransport) {
    /** One command at a time: the gauge loop and the diagnostic page share the adapter. */
    private val lock = Mutex()
    private suspend fun request(cmd: String, timeoutMs: Long = 2500) = lock.withLock { transport.request(cmd, timeoutMs) }

    suspend fun connect() {
        transport.open()
        // reset, echo off, linefeeds off, spaces off, headers off, auto protocol
        request("ATZ", 4000)
        for (cmd in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) {
            request(cmd)
        }
        // warm up protocol detection (Mazda 6 GG uses ISO 15765-4 CAN 11bit/500k)
        request("0100", 8000)
    }

    fun close() = transport.close()

    /** Returns the decoded value for this gauge, or null if the car doesn't support it. */
    suspend fun read(g: GaugeDef): Float? {
        val pid = g.pid ?: return null
        val bytes = parse(request("01$pid"), pid) ?: return null
        return g.decode(bytes)
    }

    /** Check engine light state and number of stored codes (PID 01 01), or null if unanswered. */
    suspend fun milStatus(): Pair<Boolean, Int>? {
        val b = parse(request("0101"), "01") ?: return null
        val a = b.getOrNull(0) ?: return null
        return (a and 0x80 != 0) to (a and 0x7F)
    }

    /**
     * Reads trouble codes. [mode] "03" = stored (confirmed), "07" = pending, "0A" = permanent.
     * Returns codes like "P0301"; empty if none; null if the car doesn't answer that mode.
     */
    suspend fun readDtcs(mode: String): List<String>? {
        val reply = request(mode, 6000)
        return Dtc.parseReply(reply, mode)
    }

    /** Mode 04: clears stored codes, freeze frame and readiness monitors, and turns the check engine light off. */
    suspend fun clearDtcs(): Boolean {
        val reply = request("04", 6000).replace("\r", "").replace("\n", "").replace(" ", "").uppercase()
        return reply.contains("44")
    }

    /** Extracts data bytes from a reply like "410C1AF8" (spaces off). */
    private fun parse(reply: String, pid: String): IntArray? {
        val clean = reply.replace("\r", "").replace("\n", "").replace(" ", "").uppercase()
        if (clean.contains("NODATA") || clean.contains("?") || clean.contains("ERROR")) return null
        val marker = "41$pid"
        val i = clean.indexOf(marker)
        if (i < 0) return null
        val hex = clean.substring(i + marker.length)
        val n = hex.length / 2
        if (n == 0) return null
        return IntArray(n) { hex.substring(it * 2, it * 2 + 2).toIntOrNull(16) ?: return null }
    }
}
