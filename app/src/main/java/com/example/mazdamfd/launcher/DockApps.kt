package com.example.mazdamfd.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo

/** The red app icons of the dock, left to right after EXIT THEME. ALL_APPS opens the launcher's own app menu. */
enum class DockSlot(val label: String, val packages: List<String>, val keywords: List<String>) {
    MAPS("Google Maps", listOf(MAPS_PACKAGE), listOf("maps", "navigation", "navi")),
    PHONE(
        "Phone",
        // the head unit's Bluetooth phone app (FYT/SYU, MTCD/MTCE, TopWay, TS10/TS18 and similar)
        listOf("com.syu.bt", "com.microntek.bluetooth", "com.android.bluetooth.phone", "com.ts.bt",
            "com.zxw.bluetooth", "com.zjinnova.bt", "com.tw.bt", "com.android.dialer"),
        listOf("bluetooth", "bt phone", "phone", "bt"),
    ),
    ALL_APPS("All apps", emptyList(), emptyList()),
    THEME(
        "Theme",
        listOf("com.syu.theme", "com.microntek.theme", "com.ts.theme", "com.android.wallpaper.livepicker"),
        listOf("theme", "skin", "ui style", "wallpaper"),
    ),
    RADIO(
        "Radio",
        listOf("com.syu.radio", "com.microntek.radio", "com.android.fmradio", "com.ts.radio", "com.tw.radio",
            "com.zxw.radio", "com.android.radio"),
        listOf("radio", "fm"),
    ),
}

/**
 * Finds the app behind each dock icon: the app the user picked (long-press an icon), else a known
 * head unit package, else an installed app whose name matches. Returns null if nothing fits,
 * and the launcher then asks the user to pick one.
 */
class DockApps(private val context: Context) {
    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
    private val pm = context.packageManager

    private fun launchables(): List<ResolveInfo> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)

    fun choose(slot: DockSlot, packageName: String) = prefs.edit().putString("dock_${slot.name}", packageName).apply()

    fun resolve(slot: DockSlot): Intent? {
        prefs.getString("dock_${slot.name}", null)?.let { pkg -> pm.getLaunchIntentForPackage(pkg)?.let { return it } }
        for (pkg in slot.packages) pm.getLaunchIntentForPackage(pkg)?.let { return it }
        val apps = launchables().filter { it.activityInfo.packageName != context.packageName }
        for (kw in slot.keywords) {
            val hit = apps.firstOrNull { it.loadLabel(pm).toString().equals(kw, ignoreCase = true) }
                // short keywords like "bt" / "fm" only match whole names, to avoid false hits
                ?: if (kw.length >= 4) apps.firstOrNull { it.loadLabel(pm).toString().contains(kw, ignoreCase = true) } else null
            if (hit != null) return pm.getLaunchIntentForPackage(hit.activityInfo.packageName)
        }
        return null
    }

    /** Opens the slot's app. Returns false if no app is known yet (caller shows the picker). */
    fun open(slot: DockSlot): Boolean {
        val i = resolve(slot) ?: return false
        return runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
}
