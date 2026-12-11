package com.example.mazdamfd.launcher

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.mazdamfd.R

/** Theme colours, same as the HTML mockup. */
object CarTheme {
    val Red = Color(0xFFFF1A12)
    val RedGlow = Color(0x8CFF1A12)
    val White = Color.White
    val Muted = Color(0xFFB9B9B9)
}

/** Callbacks of the music panel. Each returns false if no music app took the command. */
class MusicActions(
    val playPause: () -> Boolean,
    val next: () -> Boolean,
    val previous: () -> Boolean,
    val openApp: () -> Unit,
    val grantAccess: () -> Unit,
)

/**
 * The 1280x720 home screen. Artwork comes from two images rendered from the mockup:
 *  - theme_bg: starfield, panels, skyline, music panel frame
 *  - theme_icons: dock + nav icons on transparent background
 * Live content and touch targets are layered on top in 1280x720 design pixels,
 * scaled to whatever the screen really is.
 *
 * @param mapsPanel Left panel (484 x 540 design px): the hosted Google Maps widget.
 * @param gauge The CAN bus gauge (GaugeApp), top right panel (709 x 373 design px).
 * @param music Now playing info from the music app, bottom right panel.
 */
@Composable
fun LauncherScreen(
    onDock: (DockSlot) -> Unit,
    onDockLongPress: (DockSlot) -> Unit,
    mapsPanel: @Composable () -> Unit,
    gauge: @Composable () -> Unit,
    music: NowPlaying,
    musicActions: MusicActions,
) {
    val ctx = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val s = maxWidth.value / 1280f               // design px -> dp
        fun px(v: Int): Dp = (v * s).dp
        fun fs(v: Int): TextUnit = (v * s).sp

        Image(painterResource(R.drawable.theme_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)

        // ---- status bar clock ----
        var now by remember { mutableStateOf(Date()) }
        LaunchedEffect(Unit) { while (true) { now = Date(); delay(1000) } }
        Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(now), Modifier.offset(px(1150), px(10)),
            style = TextStyle(color = CarTheme.Red, fontSize = fs(30), shadow = Shadow(CarTheme.RedGlow, blurRadius = 16f * s)))

        // ---- left panel: Google Maps widget ----
        Box(Modifier.offset(px(23), px(78)).size(px(484), px(540)).clip(RoundedCornerShape(px(7)))) {
            mapsPanel()
        }

        // ---- gauge slot (top right panel) ----
        // The gauge always lays out as if it had 709 x 373 dp, then is scaled to the real panel size,
        // so its rows and text keep their proportions on any head unit density.
        BoxWithConstraints(Modifier.offset(px(532), px(78)).size(px(709), px(373)).clip(RoundedCornerShape(px(7)))) {
            val slotDensity = Density(constraints.maxWidth / GAUGE_W, fontScale = 1f)
            CompositionLocalProvider(LocalDensity provides slotDensity) { gauge() }
        }

        // ---- music panel (live from the playing app) ----
        val art = music.art
        if (art != null) {
            val bmp = remember(art) { art.asImageBitmap() }
            Image(bmp, null, Modifier.offset(px(593), px(508)).size(px(80)).clip(CircleShape), contentScale = ContentScale.Crop)
        } else {
            // red centre label of the vinyl with a note, like the mockup
            Canvas(Modifier.offset(px(618), px(533)).size(px(30))) {
                drawCircle(CarTheme.Red)
                val w = size.width
                drawLine(Color.White, Offset(w * .62f, w * .22f), Offset(w * .62f, w * .68f), w * .08f, StrokeCap.Round)
                drawCircle(Color.White, w * .13f, Offset(w * .5f, w * .7f))
            }
        }
        val title = when {
            !music.hasAccess -> "Tap to show music"
            music.title.isNullOrBlank() -> "Music"
            else -> music.title
        }
        val sub = when {
            !music.hasAccess -> "Allow notification access"
            music.title.isNullOrBlank() -> "Nothing playing"
            else -> listOfNotNull(music.artist, music.appName).joinToString(" · ")
        }
        Text(title, Modifier.offset(px(730), px(516)).width(px(200)), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = CarTheme.White, fontSize = fs(21)))
        Text(sub, Modifier.offset(px(730), px(550)).width(px(200)), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = CarTheme.Muted, fontSize = fs(15)))
        // play / pause symbol on the red button
        Canvas(Modifier.offset(px(1046), px(530)).size(px(34))) {
            val w = size.width
            val stroke = Stroke(width = w * .08f, cap = StrokeCap.Round)
            if (music.playing) {
                drawLine(Color.White, Offset(w * .35f, w * .2f), Offset(w * .35f, w * .8f), w * .1f, StrokeCap.Round)
                drawLine(Color.White, Offset(w * .65f, w * .2f), Offset(w * .65f, w * .8f), w * .1f, StrokeCap.Round)
            } else {
                drawPath(Path().apply { moveTo(w * .35f, w * .17f); lineTo(w * .73f, w * .5f); lineTo(w * .35f, w * .83f) },
                    Color.White, style = stroke)
            }
        }
        val needAccess = !music.hasAccess
        Hit(px(571), px(486), px(360), px(120)) { if (needAccess) musicActions.grantAccess() else musicActions.openApp() }
        Hit(px(930), px(520), px(56), px(56)) { if (!musicActions.previous()) ctx.mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        Hit(px(1018), px(502), px(90), px(90)) { if (!musicActions.playPause()) ctx.mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        Hit(px(1138), px(520), px(56), px(56)) { if (!musicActions.next()) ctx.mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }

        // ---- icon layer + dock touch targets ----
        Image(painterResource(R.drawable.theme_icons), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        val dockY = px(632); val dock = px(76)
        // the five red icons, left to right; long-press one to pick a different app for it
        val dockX = listOf(50, 266, 484, 702, 919)
        DockSlot.entries.forEachIndexed { i, slot ->
            Hit(px(dockX[i]), dockY, dock, dock, onLongClick = { onDockLongPress(slot) }) { onDock(slot) }
        }
        Hit(px(1136), dockY, dock, dock) { ctx.startSafe(Intent(Settings.ACTION_SETTINGS)) }             // Cube: settings
    }
}

/** Virtual width (dp) the gauge is laid out at inside the panel. */
private const val GAUGE_W = 709f

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Hit(x: Dp, y: Dp, w: Dp, h: Dp, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) = Box(
    Modifier.offset(x, y).size(w, h)
        .combinedClickable(remember { MutableInteractionSource() }, indication = null,
            onLongClick = onLongClick, onClick = onClick)
)

private fun Context.startSafe(i: Intent) = runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

private fun Context.mediaKey(code: Int) {
    val am = getSystemService(AudioManager::class.java)
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}
