package com.example.mazdamfd.launcher

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle

/** Package of the installed Google Maps app, whose home screen widgets we host. */
const val MAPS_PACKAGE = "com.google.android.apps.maps"

/**
 * Hosts one app widget from the installed Google Maps app (best: "Traffic nearby", a live map around
 * the car) in the left panel. The chosen widget id is remembered, so this is a one time setup.
 *
 * Flow: [mapsProviders] -> [bind] (Android may ask "Allow Mazda MFD Home to create widgets?")
 * -> the widget's own setup screen if it has one -> shown.
 */
class MapsWidgetHost(private val activity: Activity) {
    val host = AppWidgetHost(activity, HOST_ID)
    val manager: AppWidgetManager = AppWidgetManager.getInstance(activity)
    private val prefs = activity.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    /** Widget id in use, or -1. Cleared automatically if Maps was removed or updated away the widget. */
    var widgetId: Int
        get() {
            val id = prefs.getInt(KEY, -1)
            return if (id != -1 && manager.getAppWidgetInfo(id) == null) { forget(); -1 } else id
        }
        private set(v) { prefs.edit().putInt(KEY, v).apply() }

    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    /** Google Maps widgets on this device, "Traffic nearby" style map widgets first. */
    fun mapsProviders(): List<AppWidgetProviderInfo> =
        manager.installedProviders
            .filter { it.provider.packageName == MAPS_PACKAGE }
            .sortedByDescending { it.loadLabel(activity.packageManager).contains("traffic", ignoreCase = true) }

    private var pendingId = -1

    /** Step 1: allocate and bind. Returns true if the widget is ready now (no prompts needed). */
    fun bind(provider: AppWidgetProviderInfo): Boolean {
        val id = host.allocateAppWidgetId()
        pendingId = id
        return if (manager.bindAppWidgetIdIfAllowed(id, provider.provider)) {
            configureOrFinish(id)
        } else {
            // asks the user once: "Allow Mazda MFD Home to create widgets and access their data?"
            @Suppress("DEPRECATION")
            activity.startActivityForResult(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider),
                REQ_BIND,
            )
            false
        }
    }

    private fun configureOrFinish(id: Int): Boolean {
        if (info(id)?.configure != null) {
            runCatching { host.startAppWidgetConfigureActivityForResult(activity, id, 0, REQ_CONFIGURE, null) }
                .onFailure { finish(id) }
            return false
        }
        finish(id)
        return true
    }

    private fun finish(id: Int) {
        val old = prefs.getInt(KEY, -1)
        if (old != -1 && old != id) host.deleteAppWidgetId(old)
        widgetId = id
        pendingId = -1
    }

    /** Forward Activity.onActivityResult here. Returns true when the widget became ready. */
    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        val id = pendingId
        if (id == -1 || (requestCode != REQ_BIND && requestCode != REQ_CONFIGURE)) return false
        if (resultCode != Activity.RESULT_OK) { host.deleteAppWidgetId(id); pendingId = -1; return false }
        return if (requestCode == REQ_BIND) configureOrFinish(id) else { finish(id); true }
    }

    fun forget() {
        val id = prefs.getInt(KEY, -1)
        if (id != -1) runCatching { host.deleteAppWidgetId(id) }
        prefs.edit().remove(KEY).apply()
    }

    /** Tells the widget how big the panel is (in dp) so Maps renders the right amount of map. */
    fun setSize(id: Int, widthDp: Int, heightDp: Int) {
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
        }
        runCatching { manager.updateAppWidgetOptions(id, opts) }
    }

    companion object {
        private const val HOST_ID = 0x4D46   // "MF"
        private const val KEY = "mapsWidgetId"
        const val REQ_BIND = 4101
        const val REQ_CONFIGURE = 4102
    }
}
