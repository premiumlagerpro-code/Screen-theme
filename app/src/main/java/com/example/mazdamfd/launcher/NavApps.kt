package com.example.mazdamfd.launcher

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings

/** Package of the installed Google Maps app. */
const val MAPS_PACKAGE = "com.google.android.apps.maps"

data class NavApp(val packageName: String, val label: String, val icon: Drawable)

/**
 * The navigation app shown in the left panel: Google Maps, Waze, or any other installed navigation app.
 *
 * Android does not let a home screen draw another app inside itself, so the chosen app is opened in a
 * window sized and placed exactly over the left panel. That needs freeform windows, which most
 * Android head units have but keep switched off (see [freeformEnabled]). Without them the app opens
 * full screen, and Home brings you back to the theme.
 */
class NavApps(private val context: Context) {
    private val pm = context.packageManager
    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    /** Navigation apps installed on this head unit, Google Maps and Waze first. */
    fun installed(): List<NavApp> {
        val pkgs = LinkedHashSet<String>()
        KNOWN.forEach { if (pm.getLaunchIntentForPackage(it) != null) pkgs += it }
        // anything that can open a map location or start navigation
        for (uri in listOf("geo:0,0?q=home", "google.navigation:q=home", "waze://?q=home")) {
            pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(uri)), 0)
                .forEach { pkgs += it.activityInfo.packageName }
        }
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MAPS), 0)
            .forEach { pkgs += it.activityInfo.packageName }
        return pkgs
            .filter { it != context.packageName && pm.getLaunchIntentForPackage(it) != null }
            .filter { it !in NOT_NAV }
            .mapNotNull { pkg ->
                runCatching {
                    val ai = pm.getApplicationInfo(pkg, 0)
                    NavApp(pkg, pm.getApplicationLabel(ai).toString(), pm.getApplicationIcon(ai))
                }.getOrNull()
            }
    }

    var chosen: String?
        get() = prefs.getString(KEY, null)?.takeIf { pm.getLaunchIntentForPackage(it) != null }
        set(v) { prefs.edit().putString(KEY, v).apply() }

    fun chosenApp(): NavApp? = chosen?.let { pkg ->
        runCatching {
            val ai = pm.getApplicationInfo(pkg, 0)
            NavApp(pkg, pm.getApplicationLabel(ai).toString(), pm.getApplicationIcon(ai))
        }.getOrNull()
    }

    /** True if the head unit has freeform windows switched on, so the app can sit inside the panel. */
    fun freeformEnabled(): Boolean =
        pm.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT) ||
            Settings.Global.getInt(context.contentResolver, "enable_freeform_support", 0) != 0

    /**
     * Opens [pkg] in a window covering [bounds] (screen pixels of the left panel).
     * Returns true if it was asked to open in the panel, false if it opened full screen.
     */
    fun openInPanel(pkg: String, bounds: Rect?): Boolean {
        val intent = pm.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return false
        if (bounds == null || bounds.isEmpty || !freeformEnabled()) {
            runCatching { context.startActivity(intent) }
            return false
        }
        val opts = ActivityOptions.makeBasic().setLaunchBounds(bounds)
        // Ask for a freeform window (hidden API, ignored where it isn't allowed; the bounds alone
        // already give a freeform window on most head units).
        runCatching {
            ActivityOptions::class.java.getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
                .invoke(opts, WINDOWING_MODE_FREEFORM)
        }
        return runCatching { context.startActivity(intent, opts.toBundle()) }.isSuccess
    }

    companion object {
        private const val KEY = "navApp"
        private const val WINDOWING_MODE_FREEFORM = 5
        val KNOWN = listOf(
            MAPS_PACKAGE,                       // Google Maps
            "com.waze",                         // Waze
            "com.google.android.apps.mapslite", // Google Maps Go
            "com.sygic.aura",                   // Sygic
            "net.osmand", "net.osmand.plus",    // OsmAnd
            "com.generalmagic.magicearth",      // Magic Earth
            "com.here.app.maps",                // HERE WeGo
            "com.tomtom.gplay.navapp",          // TomTom GO
            "ru.yandex.yandexnavi",             // Yandex Navigator
            "cz.aponia.bor3",                   // Mapy.cz
            "com.mapfactor.navigator",          // MapFactor
            "com.nng.igo.primong.igoworld",     // iGO
        )
        /** Apps that answer geo: links but aren't navigation apps. */
        private val NOT_NAV = setOf(
            "com.android.chrome", "com.google.android.googlequicksearchbox", "com.android.browser",
            "com.google.android.apps.photos", "org.mozilla.firefox",
        )
    }
}
