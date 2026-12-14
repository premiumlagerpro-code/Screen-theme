package com.example.mazdamfd.launcher

import android.Manifest
import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.mapsforge.MapsForgeTileProvider
import org.osmdroid.mapsforge.MapsForgeTileSource
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.util.SimpleRegisterReceiver
import java.io.File
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

/** Inverts map tile colors (white streets on a dark map) for the black schemes. */
private val INVERT = ColorMatrixColorFilter(floatArrayOf(
    -1f, 0f, 0f, 0f, 255f,
    0f, -1f, 0f, 0f, 255f,
    0f, 0f, -1f, 0f, 255f,
    0f, 0f, 0f, 1f, 0f,
))

/** Handle to the map so the panel's buttons can re-centre it. */
class MapHandle { var recenter: () -> Unit = {} }

private fun hasLocation(ctx: Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Folder with offline maps (Mapsforge .map files), inside the app's own storage. */
private fun mapsDir(ctx: Context) = File(ctx.filesDir, "maps").apply { mkdirs() }
private fun offlineMaps(ctx: Context) = mapsDir(ctx).listFiles { f -> f.name.endsWith(".map", true) }?.toList().orEmpty()

private fun online(ctx: Context): Boolean {
    val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

private var forgeReady = false

/** Offline vector map from .map files if there are any, else OpenStreetMap tiles from the internet. */
private fun useMaps(ctx: Context, map: MapView) {
    val files = offlineMaps(ctx)
    if (files.isNotEmpty()) {
        runCatching {
            if (!forgeReady) { MapsForgeTileSource.createInstance(ctx.applicationContext as Application); forgeReady = true }
            val source = MapsForgeTileSource.createFromFiles(files.toTypedArray())
            map.tileProvider = MapsForgeTileProvider(SimpleRegisterReceiver(ctx), source, null)
            map.setTileSource(source)
            return
        }
    }
    map.tileProvider = MapTileProviderBasic(ctx, TileSourceFactory.MAPNIK)
    map.setTileSource(TileSourceFactory.MAPNIK)
}

/**
 * Map inside the left panel. Uses an offline map (Mapsforge .map file, e.g. croatia.map, loaded once with
 * the MAP FILE button) when there is one, so it works without internet; otherwise OpenStreetMap tiles online.
 * Shows and follows your position once location access is allowed. [dark] inverts the map colors.
 */
@Composable
fun OsmMap(modifier: Modifier, dark: Boolean, handle: MapHandle) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var located by remember { mutableStateOf(hasLocation(ctx)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { located = it }
    LaunchedEffect(Unit) { if (!located) ask.launch(Manifest.permission.ACCESS_FINE_LOCATION) }
    var offline by remember { mutableStateOf(offlineMaps(ctx).map { it.name }) }
    var note by remember { mutableStateOf<String?>(null) }

    val map = remember {
        Configuration.getInstance().apply {
            load(ctx, ctx.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
            // the OpenStreetMap tile servers refuse apps without a real name; cache in the app's own storage
            userAgentValue = "MazdaMFDHome/1.0 (Android car head unit theme)"
            osmdroidBasePath = File(ctx.filesDir, "osmdroid").apply { mkdirs() }
            osmdroidTileCache = File(ctx.cacheDir, "osmdroid-tiles").apply { mkdirs() }
        }
        MapView(ctx).apply {
            useMaps(ctx, this)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            controller.setZoom(7.0)
            controller.setCenter(GeoPoint(45.1, 15.2))      // overview until the first position fix
        }
    }
    LaunchedEffect(offline) {
        while (true) {
            note = when {
                offline.isNotEmpty() -> null
                !online(ctx) -> "No internet: tap MAP FILE to load an offline map"
                else -> null
            }
            delay(5000)
        }
    }
    // MAP FILE: pick a Mapsforge .map file (e.g. croatia.map) once; it is copied into the app and used offline
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        note = "Copying map..."
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val name = (uri.lastPathSegment?.substringAfterLast('/') ?: "map").substringBeforeLast('.') + ".map"
                    ctx.contentResolver.openInputStream(uri)!!.use { input ->
                        File(mapsDir(ctx), name).outputStream().use { input.copyTo(it, 1 shl 16) }
                    }
                }.isSuccess
            }
            if (ok) { useMaps(ctx, map); map.invalidate(); offline = offlineMaps(ctx).map { it.name } }
            note = if (ok) null else "Couldn't read that file. Use a Mapsforge .map file."
        }
    }
    val me = remember(located) {
        if (!located) null else MyLocationNewOverlay(GpsMyLocationProvider(ctx), map).apply {
            enableMyLocation(); enableFollowLocation()
            runOnFirstFix { map.post { map.controller.setZoom(16.0); myLocation?.let { map.controller.animateTo(it) } } }
        }
    }
    DisposableEffect(me) {
        me?.let { map.overlays.add(it) }
        handle.recenter = { me?.let { it.enableFollowLocation(); it.myLocation?.let { p -> map.controller.animateTo(p) } } }
        onDispose { me?.let { it.disableMyLocation(); map.overlays.remove(it) } }
    }
    // pause / resume with the home screen, release when it goes away
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> { map.onResume(); me?.enableMyLocation() }
                Lifecycle.Event.ON_PAUSE -> { map.onPause(); me?.disableMyLocation() }
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); map.onDetach() }
    }
    Box(modifier) {
        AndroidView({ map }, Modifier.fillMaxSize(), update = {
            it.overlayManager.tilesOverlay.setColorFilter(if (dark) INVERT else null)
            it.invalidate()
        })
        // MAP FILE (top left): load / replace the offline map
        Text(if (offline.isEmpty()) "MAP FILE" else "OFFLINE MAP", color = Color.White, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp).background(Color(0xCC000000))
                .border(1.dp, Color(0xFFD8D8D8)).clickable { pick.launch(arrayOf("*/*")) }
                .padding(horizontal = 8.dp, vertical = 5.dp))
        note?.let {
            Text(it, color = Color.White, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center)
                .background(Color(0xCC000000)).padding(10.dp))
        }
    }
}
