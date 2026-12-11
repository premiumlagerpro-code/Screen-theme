package com.example.mazdamfd.launcher

import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.widget.Toast
import android.content.pm.ResolveInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mazdamfd.CustomizeScreen
import com.example.mazdamfd.GaugeApp
import com.example.mazdamfd.MfdViewModel

/**
 * Black / red / white car home screen with the Mazda MFD gauge in the top right panel.
 * Registered with the HOME category: after install, press Home and pick "Mazda MFD Home", then "Always".
 */
class LauncherActivity : ComponentActivity() {
    private val vm: MfdViewModel by viewModels()
    private lateinit var maps: MapsWidgetHost
    private lateinit var media: MediaWatcher
    private lateinit var dock: DockApps
    /** Bumped whenever the Maps widget changes, so the panel recomposes. */
    private val mapsVersion = mutableStateOf(0)

    override fun onStart() { super.onStart(); maps.host.startListening() }
    override fun onStop() { super.onStop(); runCatching { maps.host.stopListening() } }
    override fun onResume() { super.onResume(); media.start() }      // re-checks access after Settings
    override fun onDestroy() { super.onDestroy(); media.stop() }

    @Deprecated("AppWidget bind / configure screens still report back here")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (maps.onActivityResult(requestCode, resultCode)) mapsVersion.value++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        maps = MapsWidgetHost(this)
        media = MediaWatcher(applicationContext)
        dock = DockApps(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())          // the theme draws its own status bar
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            val nowPlaying by media.state.collectAsStateWithLifecycle()
            var drawer by remember { mutableStateOf(false) }
            var pickFor by remember { mutableStateOf<DockSlot?>(null) }   // choosing the app for a dock icon
            var customize by remember { mutableStateOf(false) }

            LauncherScreen(
                onDock = { slot ->
                    when {
                        slot == DockSlot.ALL_APPS -> drawer = true
                        !dock.open(slot) -> {          // app not found on this head unit yet: let the user pick it
                            Toast.makeText(this, "Pick your ${slot.label} app (long-press the icon to change it later)", Toast.LENGTH_LONG).show()
                            pickFor = slot
                        }
                    }
                    Unit
                },
                onDockLongPress = { slot -> if (slot != DockSlot.ALL_APPS) pickFor = slot },
                mapsPanel = { MapsPanel(maps, mapsVersion.value, onChanged = { mapsVersion.value++ }) },
                gauge = { GaugeApp(vm, onCustomize = { customize = true }) },
                music = nowPlaying,
                musicActions = MusicActions(
                    playPause = media::playPause, next = media::next, previous = media::previous,
                    openApp = media::openApp, grantAccess = media::openAccessSettings,
                ),
            )
            if (customize) {
                BackHandler { customize = false }
                CustomizeScreen(
                    hidden = state.hidden,
                    onToggle = { label, visible -> vm.setGaugeVisible(label, visible) },
                    onBack = { customize = false },
                )
            }
            if (drawer) {
                BackHandler { drawer = false }
                AppDrawer(title = null, onPick = null, onClose = { drawer = false })
            }
            pickFor?.let { slot ->
                BackHandler { pickFor = null }
                AppDrawer(
                    title = "Choose the app for the ${slot.label} icon",
                    onPick = { pkg -> dock.choose(slot, pkg); pickFor = null; dock.open(slot) },
                    onClose = { pickFor = null },
                )
            }
        }
    }
}

/** The "all apps" menu. With [onPick] set, tapping an app chooses it (for a dock icon) instead of opening it. */
@Composable
private fun AppDrawer(title: String?, onPick: ((String) -> Unit)?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val apps = remember {
        val pm = ctx.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
    }
    LazyVerticalGrid(
        GridCells.Fixed(8),
        Modifier.fillMaxSize().background(Color(0xF2000000)).clickable(onClick = onClose),
        contentPadding = PaddingValues(32.dp),
    ) {
        if (title != null) item(span = { GridItemSpan(maxLineSpan) }) {
            Text(title, color = Color(0xFFFF1A12), fontSize = 20.sp, modifier = Modifier.padding(12.dp))
        }
        items(apps) { app: ResolveInfo ->
            val pm = ctx.packageManager
            Column(
                Modifier.padding(12.dp).clickable {
                    if (onPick != null) { onPick(app.activityInfo.packageName); return@clickable }
                    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setClassName(app.activityInfo.packageName, app.activityInfo.name)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { ctx.startActivity(i) }
                    onClose()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(app.loadIcon(pm).toBitmap(96, 96).asImageBitmap(), null, Modifier.size(64.dp))
                Text(app.loadLabel(pm).toString(), color = Color.White, fontSize = 13.sp,
                    textAlign = TextAlign.Center, maxLines = 2)
            }
        }
    }
}

/**
 * Left panel. Shows the hosted Google Maps widget; until one is chosen, a "tap to add" placeholder.
 * Long-press the small "MAP" tab in the panel's top left corner to choose a different Maps widget.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MapsPanel(maps: MapsWidgetHost, version: Int, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val id = remember(version) { maps.widgetId }
    var choices by remember { mutableStateOf<List<AppWidgetProviderInfo>?>(null) }

    fun choose() {
        val list = maps.mapsProviders()
        when {
            list.isEmpty() -> Toast.makeText(ctx, "Google Maps has no widgets on this device. Update Google Maps.", Toast.LENGTH_LONG).show()
            list.size == 1 -> if (maps.bind(list[0])) onChanged()
            else -> choices = list
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0B0B0B))) {
        val wDp = maxWidth.value.toInt(); val hDp = maxHeight.value.toInt()
        if (id != -1) {
            key(id) {
                val info = remember(id) { maps.info(id) }
                AndroidView(
                    factory = { c -> maps.host.createView(c, id, info).apply { setPadding(0, 0, 0, 0) } },
                    update = { maps.setSize(id, wDp, hDp) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // small tab to swap or re-add the widget (the widget itself takes all other touches)
            Box(Modifier.align(Alignment.TopStart).size(44.dp)
                .combinedClickable(onClick = {}, onLongClick = { maps.forget(); onChanged(); choose() }))
        } else {
            Column(Modifier.fillMaxSize().clickable { choose() },
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("GOOGLE MAPS", color = Color.White, fontSize = 19.sp)
                Text("Tap to add the Maps \"Traffic nearby\" widget", color = Color(0xFFB9B9B9), fontSize = 13.sp)
            }
        }
    }

    choices?.let { list ->
        Dialog(onDismissRequest = { choices = null }) {
            Column(Modifier.background(Color(0xFF1A1A1A)).padding(16.dp)) {
                Text("Pick a Google Maps widget", color = Color.White, fontSize = 16.sp)
                for (p in list) {
                    Text(p.loadLabel(ctx.packageManager), color = Color.White, fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().clickable {
                            choices = null
                            if (maps.bind(p)) onChanged()
                        }.padding(vertical = 12.dp))
                }
            }
        }
    }
}
