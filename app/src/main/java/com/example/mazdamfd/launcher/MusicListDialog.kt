package com.example.mazdamfd.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.mazdamfd.ThemeScheme

/**
 * LIST (music mode): a small window with the folders that contain MP3 files. Tapping a folder shows its
 * songs; tapping a song closes the window and starts playing it.
 */
@Composable
fun MusicListDialog(radio: RadioEngine, scheme: ThemeScheme, onClose: () -> Unit) {
    var open by remember { mutableStateOf<MusicFolder?>(null) }
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.width(420.dp).background(scheme.bg).border(2.dp, scheme.line).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val f = open
                if (f != null) Text("‹ ", color = scheme.accent, fontSize = 22.sp, modifier = Modifier.clickable { open = null })
                Text(f?.name ?: "MUSIC FOLDERS", color = scheme.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                // songs: BACK (top right, above the scrollbar) returns to the folder list
                if (f != null) Text("BACK", color = scheme.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 10.dp).border(2.dp, scheme.accent).clickable { open = null }
                        .padding(horizontal = 12.dp, vertical = 6.dp))
                Text("✕", color = scheme.ink, fontSize = 18.sp, modifier = Modifier.clickable(onClick = onClose).padding(start = 12.dp))
            }
            // 5 rows visible (44 dp each); more scroll, with a thin scrollbar on the right
            val listState = remember(open) { LazyListState() }   // folders and songs each start at the top
            val count = open?.songs?.size ?: radio.folders.size.coerceAtLeast(1)
            Box(Modifier.padding(top = 8.dp)) {
            LazyColumn(Modifier.heightIn(max = ROW * 5).padding(end = 14.dp), state = listState) {
                val f = open
                if (f == null) {
                    if (radio.folders.isEmpty()) item {
                        Text("No MP3 files found. Copy music into any folder on the head unit (for example Music).",
                            color = CarTheme.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
                    }
                    items(radio.folders) { fo ->
                        Row(Modifier.fillMaxWidth().height(ROW).clickable { open = fo }, verticalAlignment = Alignment.CenterVertically) {
                            FolderIcon(scheme.accent)
                            Text(fo.name, color = scheme.ink, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${fo.songs.size}", color = CarTheme.Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                } else {
                    items(f.songs.size) { i ->
                        val song = f.songs[i]
                        val current = radio.folder?.path == f.path && radio.index == i
                        Row(Modifier.fillMaxWidth().height(ROW).clickable { onClose(); radio.play(f, i) }, verticalAlignment = Alignment.CenterVertically) {
                            NoteIcon(scheme.accent)
                            Text(song.title, color = if (current) scheme.accent else scheme.ink, fontSize = 15.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (song.durationMs > 0) Text(duration(song.durationMs), color = CarTheme.Muted, fontSize = 13.sp,
                                modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
            if (count > 5) Canvas(Modifier.align(Alignment.TopEnd).width(3.dp).height(ROW * 5)) {
                val visible = 5f / count
                val first = listState.firstVisibleItemIndex + listState.firstVisibleItemScrollOffset / ROW.toPx()
                val top = (first / count) * size.height
                drawRect(scheme.ink.copy(alpha = 0.25f))
                drawRect(scheme.accent, Offset(0f, top), Size(size.width, size.height * visible))
            }
            }
        }
    }
}

/** 3:41 / 1:02:05 */
private fun duration(ms: Long): String {
    val t = ms / 1000; val h = t / 3600; val m = (t % 3600) / 60; val sec = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

private val ROW = 44.dp

/** Small folder outline in front of folder names. */
@Composable
private fun FolderIcon(color: Color) = Canvas(Modifier.padding(end = 10.dp).size(20.dp, 16.dp)) {
    val w = size.width; val h = size.height
    val p = Path().apply {
        moveTo(0f, h * 0.15f); lineTo(w * 0.38f, h * 0.15f); lineTo(w * 0.48f, h * 0.3f)
        lineTo(w, h * 0.3f); lineTo(w, h); lineTo(0f, h); close()
    }
    drawPath(p, color)
    drawRect(Color.Black.copy(alpha = 0.35f), Offset(0f, h * 0.42f), Size(w, h * 0.06f))
}

/** Small music note in front of song names. */
@Composable
private fun NoteIcon(color: Color) = Canvas(Modifier.padding(end = 10.dp).size(20.dp, 18.dp)) {
    val w = size.width; val h = size.height
    drawRect(color, Offset(w * 0.55f, 0f), Size(w * 0.11f, h * 0.78f))                      // stem
    drawPath(Path().apply { moveTo(w * 0.55f, 0f); lineTo(w * 0.95f, h * 0.18f); lineTo(w * 0.95f, h * 0.36f)
        lineTo(w * 0.66f, h * 0.22f); close() }, color)                                       // flag
    drawOval(color, Offset(w * 0.18f, h * 0.62f), Size(w * 0.48f, h * 0.36f))                 // head
}
