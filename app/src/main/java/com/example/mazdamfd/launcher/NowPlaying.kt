package com.example.mazdamfd.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Android only lets an app read other apps' media sessions (song, artist, cover, play state) if the user
 * gives it Notification access. This empty listener is what the user switches on in
 * Settings > Apps > Special access > Notification access > Mazda MFD.
 */
class MediaListener : NotificationListenerService()

data class NowPlaying(
    val hasAccess: Boolean = false,
    val title: String? = null,
    val artist: String? = null,
    val appName: String? = null,
    val art: Bitmap? = null,
    val playing: Boolean = false,
)

/**
 * Follows whichever music app is playing (Spotify, YouTube Music, the head unit's player, ...)
 * through its media session and exposes it as [state]. Also sends play / pause / skip to that app.
 */
class MediaWatcher(private val context: Context) {
    private val _state = MutableStateFlow(NowPlaying())
    val state: StateFlow<NowPlaying> = _state

    private val msm = context.getSystemService(MediaSessionManager::class.java)
    private val listener = ComponentName(context, MediaListener::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var started = false

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            // another session may have started playing; re-pick the active one
            pick(runCatching { msm.getActiveSessions(listener) }.getOrDefault(emptyList()))
        }
        override fun onSessionDestroyed() = pick(runCatching { msm.getActiveSessions(listener) }.getOrDefault(emptyList()))
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list ?: emptyList()) }

    fun hasAccess() = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /** Call on resume; safe to call again (e.g. after the user granted access). */
    fun start() {
        if (!hasAccess()) { _state.value = NowPlaying(hasAccess = false); return }
        if (!started) {
            try {
                msm.addOnActiveSessionsChangedListener(sessionsChanged, listener, main)
                started = true
            } catch (_: SecurityException) { _state.value = NowPlaying(hasAccess = false); return }
        }
        pick(runCatching { msm.getActiveSessions(listener) }.getOrDefault(emptyList()))
    }

    fun stop() {
        if (started) runCatching { msm.removeOnActiveSessionsChangedListener(sessionsChanged) }
        started = false
        controller?.unregisterCallback(callback)
        controller = null
    }

    private fun pick(sessions: List<MediaController>) {
        // prefer the session that is playing, else the most recent one (the list is ordered by priority)
        val best = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions.firstOrNull()
        if (best?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = best
            best?.registerCallback(callback, main)
        }
        publish()
    }

    private fun publish() {
        val c = controller
        if (c == null) { _state.value = NowPlaying(hasAccess = true); return }
        val m = c.metadata
        val pm = context.packageManager
        val appName = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(c.packageName, 0)).toString() }.getOrNull()
        _state.value = NowPlaying(
            hasAccess = true,
            title = m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            appName = appName,
            art = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
            playing = c.playbackState?.state == PlaybackState.STATE_PLAYING,
        )
    }

    /** True if a music app took the command; false means the caller should fall back (e.g. open the music app). */
    fun playPause(): Boolean {
        val c = controller ?: return false
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
        return true
    }
    fun next(): Boolean = controller?.transportControls?.skipToNext()?.let { true } ?: false
    fun previous(): Boolean = controller?.transportControls?.skipToPrevious()?.let { true } ?: false

    /** Opens the playing app, or the default music app if nothing is playing. */
    fun openApp() {
        val i = controller?.sessionActivity
        if (i != null) { runCatching { i.send() }; return }
        val pm = context.packageManager
        val default = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
        val launch = controller?.packageName?.let { pm.getLaunchIntentForPackage(it) }
            ?: default.takeIf { it.resolveActivity(pm) != null }
            ?: MUSIC_APPS.firstNotNullOfOrNull { pm.getLaunchIntentForPackage(it) }
            ?: return
        runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    companion object {
        /** Head unit and popular music players, tried when Android has no default music app set. */
        val MUSIC_APPS = listOf(
            "com.syu.music", "com.microntek.music", "com.ts.music", "com.android.music", "com.tw.music",
            "com.spotify.music", "com.google.android.apps.youtube.music", "com.maxmpz.audioplayer",
            "com.deezer.android.app", "com.google.android.music",
        )
    }

    fun openAccessSettings() {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
