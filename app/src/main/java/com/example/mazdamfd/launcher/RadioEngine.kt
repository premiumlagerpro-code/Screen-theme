package com.example.mazdamfd.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

enum class RadioMode { RADIO, MUSIC }

/** Frequencies in kHz. FM steps 0.1 MHz, AM steps 9 kHz (European spacing). */
enum class Band(val label: String, val min: Int, val max: Int, val step: Int, val start: Int) {
    FM("FM", 87500, 108000, 100, 98500),
    AM("AM", 531, 1602, 9, 999);

    fun format(f: Int) = if (this == FM) "%d.%d".format(f / 1000, (f % 1000) / 100) + " MHZ" else "$f KHZ"
}

/**
 * The radio on the faceplate: an aerial radio mode (drives the head unit's own tuner app, see [HeadUnitTuner])
 * and a music mode (plays MP3 files from the head unit's storage itself).
 * All state is Compose state, so the LCD and buttons update by themselves. Settings and presets are saved.
 */
class RadioEngine(private val ctx: Context, private val tuner: HeadUnitTuner) {
    private val prefs = ctx.getSharedPreferences("radio", Context.MODE_PRIVATE)
    private val am = ctx.getSystemService(AudioManager::class.java)

    var mode by mutableStateOf(runCatching { RadioMode.valueOf(prefs.getString("mode", "MUSIC")!!) }.getOrDefault(RadioMode.MUSIC))
        private set
    /** EJECT: false = radio switched off (radio mode) or music paused (music mode). */
    var on by mutableStateOf(false)
        private set

    // ---- aerial radio ----
    var band by mutableStateOf(runCatching { Band.valueOf(prefs.getString("band", "FM")!!) }.getOrDefault(Band.FM))
        private set
    var freq by mutableStateOf(prefs.getInt("freq_${band.name}", band.start))
        private set
    val stationName: String? get() = tuner.stationName

    // ---- music ----
    var folders by mutableStateOf<List<MusicFolder>>(emptyList())
        private set
    var folder by mutableStateOf<MusicFolder?>(null)
        private set
    var index by mutableStateOf(0)
        private set
    var playing by mutableStateOf(false)
        private set
    /** Audio session of the MP3 player, for the equalizer (0 = whole output mix). */
    var audioSession by mutableStateOf(0)
        private set
    private var player: MediaPlayer? = null
    val song: Song? get() = folder?.songs?.getOrNull(index)

    /** Text for the lower LCD line. */
    val lcdText: String get() = when (mode) {
        RadioMode.RADIO -> when {
            !on -> "RADIO OFF"
            tuner.status != null -> tuner.status!!
            !tuner.canTune -> stationName ?: "${band.label} RADIO"          // radio app picks the frequency itself
            else -> "${band.label} ${band.format(freq)}" + (stationName?.let { "  $it" } ?: "")
        }
        RadioMode.MUSIC -> song?.let { (if (playing) "" else "PAUSE  ") + it.title } ?: "MUSIC - PRESS LIST"
    }

    // ---------------------------------------------------------------- controls
    /** SRC: aerial radio <-> music. */
    fun toggleSource() {
        if (mode == RadioMode.RADIO) { tuner.stop(); mode = RadioMode.MUSIC; on = song != null; if (on) resume() }
        else { pauseMusic(); mode = RadioMode.RADIO; on = true; tuner.start(band, freq) }
        prefs.edit().putString("mode", mode.name).apply()
    }

    /** BAND / DIM: AM <-> FM, aerial radio mode only. */
    fun toggleBand() {
        if (mode != RadioMode.RADIO) return
        band = if (band == Band.FM) Band.AM else Band.FM
        freq = prefs.getInt("freq_${band.name}", band.start)
        prefs.edit().putString("band", band.name).apply()
        if (on) tuner.tune(band, freq)
    }

    /** |<< >>|: one frequency step (radio) or previous / next song in the folder (music). */
    fun step(dir: Int) {
        when (mode) {
            RadioMode.RADIO -> {
                if (on && !tuner.canTune) { tuner.seek(dir); return }
                var f = freq + dir * band.step
                if (f > band.max) f = band.min
                if (f < band.min) f = band.max
                freq = f
                prefs.edit().putInt("freq_${band.name}", f).apply()
                if (on) tuner.tune(band, f)
            }
            RadioMode.MUSIC -> folder?.let { fo -> if (fo.songs.isNotEmpty()) play(fo, Math.floorMod(index + dir, fo.songs.size)) }
        }
    }

    /** Preset buttons 1-6 (aerial radio only): short tap recalls, 2 s hold saves. Returns a message or null. */
    fun recall(slot: Int): String? {
        if (mode != RadioMode.RADIO) return null
        val saved = prefs.getString("preset_$slot", null) ?: return "PRESET $slot IS EMPTY - HOLD 2 S TO SAVE"
        val (b, f) = saved.split(':').let { Band.valueOf(it[0]) to it[1].toInt() }
        band = b; freq = f; on = true
        prefs.edit().putString("band", b.name).putInt("freq_${b.name}", f).apply()
        tuner.tune(b, f)
        return null
    }

    fun save(slot: Int): String? {
        if (mode != RadioMode.RADIO) return null
        prefs.edit().putString("preset_$slot", "${band.name}:$freq").apply()
        return "Saved ${band.label} ${band.format(freq)} to preset $slot"
    }

    /** EJECT: pause / resume music, or switch the radio off / on. */
    fun eject() {
        when (mode) {
            RadioMode.MUSIC -> if (playing) pauseMusic() else resume()
            RadioMode.RADIO -> { on = !on; if (on) tuner.start(band, freq) else tuner.stop() }
        }
    }

    // ---------------------------------------------------------------- music
    fun rescan() { folders = MusicLibrary.scan(ctx) }

    /** Plays song [i] of [fo] and remembers it. */
    fun play(fo: MusicFolder, i: Int) {
        if (mode != RadioMode.MUSIC) { tuner.stop(); mode = RadioMode.MUSIC; prefs.edit().putString("mode", mode.name).apply() }
        folder = fo; index = i; on = true
        prefs.edit().putString("folder", fo.path).putInt("index", i).apply()
        val s = fo.songs.getOrNull(i) ?: return
        player?.release()
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setDataSource(ctx, s.uri)
                setOnCompletionListener { step(+1) }
                setOnErrorListener { _, _, _ -> step(+1); true }
                prepare()
            }
        }.getOrNull()
        audioSession = player?.audioSessionId ?: 0
        if (player != null) resume() else playing = false
    }

    private fun resume() {
        val p = player ?: run { song?.let { s -> folder?.let { play(it, index) } }; return }
        if (!requestFocus()) return
        p.start(); playing = true; on = true
        PlaybackService.keepAlive(ctx, true)
    }

    private fun pauseMusic() {
        player?.takeIf { it.isPlaying }?.pause()
        playing = false
        if (mode == RadioMode.MUSIC) on = false
        PlaybackService.keepAlive(ctx, false)
    }

    /** Restores the last folder and song (paused) once the music permission is there. */
    fun restore() {
        if (folders.isEmpty()) rescan()
        val path = prefs.getString("folder", null) ?: return
        val fo = folders.firstOrNull { it.path == path } ?: return
        folder = fo; index = prefs.getInt("index", 0).coerceIn(0, (fo.songs.size - 1).coerceAtLeast(0))
    }

    fun release() { player?.release(); player = null; playing = false; PlaybackService.keepAlive(ctx, false) }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pauseMusic()
    }
    private fun requestFocus(): Boolean =
        (if (Build.VERSION.SDK_INT >= 26) am.requestAudioFocus(
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener(focusListener).build())
        else @Suppress("DEPRECATION") am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)) ==
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    fun hasMusicPermission() =
        ContextCompat.checkSelfPermission(ctx, MusicLibrary.permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
}

/**
 * The aerial tuner belongs to the head unit, and Android only lets system apps drive it directly
 * (android.hardware.radio needs a privileged permission). So this talks to the head unit's own radio app
 * (the one picked for the dock's radio icon) through its media session: it asks it to tune to a frequency,
 * starts and stops it, and reads the station name it publishes. Needs Notification access, like the music panel.
 * How much works depends on the radio app; most head unit radio apps support play / stop / next / previous.
 */
class HeadUnitTuner(
    private val ctx: Context,
    private val radioPackage: () -> String?,
    /** Brings the theme back to the front after the radio app was opened to power up the tuner. */
    private val bringBack: () -> Unit,
) {
    private val msm = ctx.getSystemService(MediaSessionManager::class.java)
    private val listener = ComponentName(ctx, MediaListener::class.java)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var controller: MediaController? = null
    var stationName by mutableStateOf<String?>(null)
        private set
    /** Why the radio can't play right now (shown on the LCD), or null when it's fine. */
    var status by mutableStateOf<String?>(null)
        private set
    /** True when the radio app accepts an exact frequency; otherwise |<< >>| seek to the next station. */
    var canTune by mutableStateOf(true)
        private set

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { stationName = nameOf(metadata) }
    }

    private fun nameOf(m: MediaMetadata?): String? =
        (m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: m?.getString(MediaMetadata.METADATA_KEY_TITLE))
            ?.trim()?.takeIf { it.isNotEmpty() }

    private fun hasAccess() = androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    private fun session(): MediaController? {
        val pkg = radioPackage() ?: return null
        val c = runCatching { msm.getActiveSessions(listener) }.getOrDefault(emptyList()).firstOrNull { it.packageName == pkg }
        if (c?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = c
            c?.registerCallback(callback)
            stationName = nameOf(c?.metadata)
        }
        if (c != null) canTune = (c.playbackState?.actions ?: 0L) and android.media.session.PlaybackState.ACTION_PLAY_FROM_SEARCH != 0L
        return c
    }

    /** Sends a media key straight to the radio app (works even before it has a session). */
    private fun key(code: Int) {
        val pkg = radioPackage() ?: return
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val t = SystemClock.uptimeMillis()
            runCatching { ctx.sendBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg)
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(t, t, action, code, 0))) }
        }
    }

    /**
     * Switches the aerial radio on. On most head units the tuner only powers up when their radio app runs,
     * so if it isn't running yet, the radio app is opened for 2 seconds and the theme comes back on top.
     */
    fun start(band: Band, freq: Int) {
        val pkg = radioPackage()
        status = when {
            pkg == null -> "NO RADIO APP - TAP DAB TO PICK IT"
            !hasAccess() -> "ALLOW NOTIFICATION ACCESS - TAP DISP"
            else -> null
        }
        if (status != null) return
        val c = session()
        if (c != null) { c.transportControls.play(); tune(band, freq); return }
        // not running: open it so the tuner powers up, then come back
        status = "STARTING RADIO"
        val launch = ctx.packageManager.getLaunchIntentForPackage(pkg!!)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launch != null) runCatching { ctx.startActivity(launch) } else key(KeyEvent.KEYCODE_MEDIA_PLAY)
        main.postDelayed({
            bringBack()
            key(KeyEvent.KEYCODE_MEDIA_PLAY)
            main.postDelayed({
                val again = session()
                status = if (again == null) "NO SIGNAL FROM RADIO APP - OPEN IT WITH DAB" else null
                if (again != null) { again.transportControls.play(); tune(band, freq) }
            }, 1500)
        }, 2000)
    }

    fun stop() {
        stationName = null; status = null
        main.removeCallbacksAndMessages(null)
        val c = session()
        if (c != null) c.transportControls.pause() else key(KeyEvent.KEYCODE_MEDIA_PAUSE)
    }

    /** Asks the radio app for [band] [freq] by search query ("FM 98.5"), the way car radio apps accept it. */
    fun tune(band: Band, freq: Int) {
        val c = session() ?: return
        if (!canTune) return
        stationName = null
        val q = if (band == Band.FM) "FM %d.%d".format(freq / 1000, (freq % 1000) / 100) else "AM $freq"
        runCatching { c.transportControls.playFromSearch(q, Bundle().apply {
            putString("android.intent.extra.focus", "vnd.android.cursor.item/radio")
            putString("band", band.label); putInt("frequency", freq)
        }) }
    }

    /** Radio apps without exact tuning: seek to the next / previous station. */
    fun seek(dir: Int) {
        val c = session()
        if (c != null) { if (dir > 0) c.transportControls.skipToNext() else c.transportControls.skipToPrevious() }
        else key(if (dir > 0) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }
}
