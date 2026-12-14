package com.example.mazdamfd

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Color schemes of the theme and the gauge. The first color is the background, the second is the accent
 * (gauge bars, clock, dock icons, highlights). Only one scheme is active at a time; the choice is saved.
 */
enum class ThemeScheme(
    val label: String,
    val bg: Color,
    val accent: Color,
    val ink: Color,      // text and icon color on the background
    val line: Color,     // cell outlines
    val bgRes: Int,      // launcher artwork for this scheme
    val iconsRes: Int,
    val chipBg: Color = Color(0xFF2A2A2A),   // DEMO ON and other small buttons
    val chipFg: Color = Color(0xFFBBBBBB),
    val chipLine: Color = Color(0xFF555555),
    val navFg: Color = accent,               // NAVIGATE button
    val navBg: Color = Color.Transparent,
    val navLine: Color = navFg,
    val lcd: Color = accent,                 // radio LCD text, clock and equalizer
    val muted: Color = Color(0xFF9A9A9A),    // secondary text
) {
    BLUE("BLUE", Color.Black, Color(0xFF66C8CC), Color.White, Color(0xFFD8D8D8),
        R.drawable.theme_bg, R.drawable.theme_icons),
    RED("RED", Color.Black, Color(0xFFFF1A12), Color.White, Color(0xFFD8D8D8),
        R.drawable.theme_bg_red, R.drawable.theme_icons_red),
    YELLOW("RRT4", Color(0xFFF5C400), Color.Black, Color.Black, Color.Black,
        R.drawable.theme_bg_yellow, R.drawable.theme_icons_yellow, lcd = Color(0xFFF5C400)),
    VIOLET("VIOLET", Color.Black, Color(0xFFA66BFF), Color.White, Color(0xFFD8D8D8),
        R.drawable.theme_bg_violet, R.drawable.theme_icons_violet),
    GREEN("GREEN", Color.Black, Color(0xFF3CE070), Color.White, Color(0xFFD8D8D8),
        R.drawable.theme_bg_green, R.drawable.theme_icons_green),
    ORANGE("ORANGE", Color.Black, Color(0xFFFF8C1A), Color.White, Color(0xFFD8D8D8),
        R.drawable.theme_bg_orange, R.drawable.theme_icons_orange),
    PS1("PS1", Color(0xFF9299A9), Color(0xFFF69DC8), Color.Black, Color.Black,
        R.drawable.theme_bg_ps1, R.drawable.theme_icons_ps1,
        chipBg = Color.Black, chipFg = Color(0xFF9299A9), chipLine = Color.Black,
        navFg = Color(0xFF9299A9), navBg = Color.Black, navLine = Color.Black, lcd = Color(0xFF6BE4DF), muted = Color(0xFF3E4458));
}

object Schemes {
    private const val PREFS = "car_theme"
    private const val KEY = "scheme"

    /** The active scheme. Composables that read it redraw when it changes. */
    var current by mutableStateOf(ThemeScheme.BLUE)
        private set

    fun load(ctx: Context) {
        val name = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        current = ThemeScheme.entries.firstOrNull { it.name == name } ?: ThemeScheme.BLUE
    }

    fun select(ctx: Context, scheme: ThemeScheme) {
        current = scheme
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, scheme.name).apply()
    }
}
