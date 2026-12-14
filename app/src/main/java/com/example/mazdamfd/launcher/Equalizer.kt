package com.example.mazdamfd.launcher

import android.Manifest
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.random.Random

const val EQ_BANDS = 20
const val EQ_ROWS = 5

/**
 * Spectrum of whatever the head unit is playing, from Android's Visualizer on the output mix (session 0).
 * Needs the RECORD_AUDIO permission (Android names it "Microphone", although nothing is recorded).
 * Some head units block the output mix; then [active] stays false and the display animates instead.
 */
class AudioSpectrum {
    private var viz: Visualizer? = null
    var levels by mutableStateOf(FloatArray(EQ_BANDS))
        private set
    var active by mutableStateOf(false)
        private set

    fun start(session: Int = 0) {
        if (viz != null) return
        active = runCatching {
            val v = Visualizer(session)
            v.enabled = false
            v.captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vis: Visualizer?, wave: ByteArray?, rate: Int) {}
                override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, rate: Int) { fft?.let { levels = bands(it, levels) } }
            }, Visualizer.getMaxCaptureRate() / 2, false, true)
            v.enabled = true
            viz = v
            true
        }.getOrDefault(false)
    }

    fun stop() { viz?.runCatching { enabled = false; release() }; viz = null; active = false }

    /** Log-spaced bands from the FFT bytes (re/im pairs), 0..1, with a falling peak. */
    private fun bands(fft: ByteArray, old: FloatArray): FloatArray {
        val bins = fft.size / 2
        val out = FloatArray(EQ_BANDS)
        for (b in 0 until EQ_BANDS) {
            val from = max(1, (bins.toDouble().pow(b / EQ_BANDS.toDouble())).toInt())
            val to = max(from + 1, (bins.toDouble().pow((b + 1) / EQ_BANDS.toDouble())).toInt()).coerceAtMost(bins)
            var m = 0.0
            for (i in from until to) m = max(m, hypot(fft[2 * i].toDouble(), fft[2 * i + 1].toDouble()))
            val v = (ln(1 + m) / ln(128.0)).toFloat().coerceIn(0f, 1f)
            out[b] = max(v, old[b] * 0.82f)
        }
        return out
    }
}

/**
 * Stacked-square equalizer for the radio's upper LCD. Lit squares use [color]; unlit ones show faintly,
 * like segments of a real LCD.
 */
@Composable
fun SquareEqualizer(modifier: Modifier, color: Color, playing: Boolean, permissionGranted: Boolean, sessionId: Int = 0) {
    val spectrum = remember { AudioSpectrum() }
    // sessionId: the radio's MP3 player in music mode, 0 (everything the head unit plays) otherwise
    DisposableEffect(permissionGranted, sessionId) {
        if (permissionGranted) spectrum.start(sessionId)
        onDispose { spectrum.stop() }
    }
    // fallback when the output mix can't be read: a music-like animation while something plays
    var fake by remember { mutableStateOf(FloatArray(EQ_BANDS)) }
    LaunchedEffect(spectrum.active, playing) {
        if (spectrum.active) return@LaunchedEffect
        while (true) {
            fake = FloatArray(EQ_BANDS) { i ->
                if (!playing) fake[i] * 0.7f
                else (fake[i] * 0.55f + Random.nextFloat() * (1f - i / (EQ_BANDS * 1.6f)) * 0.6f).coerceIn(0f, 1f)
            }
            delay(90)
        }
    }
    val levels = if (spectrum.active) spectrum.levels else fake
    Canvas(modifier) {
        val colW = size.width / EQ_BANDS
        val rowH = size.height / EQ_ROWS
        val gapX = colW * 0.22f; val gapY = rowH * 0.22f
        val sq = Size(colW - gapX, rowH - gapY)
        for (b in 0 until EQ_BANDS) {
            val lit = (levels[b] * EQ_ROWS + 0.35f).toInt().coerceIn(0, EQ_ROWS)
            for (r in 0 until EQ_ROWS) {
                val on = r < lit
                drawRect(if (on) color else color.copy(alpha = 0.12f),
                    Offset(b * colW + gapX / 2, size.height - (r + 1) * rowH + gapY / 2), sq)
            }
        }
    }
}

fun hasAudioPermission(ctx: android.content.Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
