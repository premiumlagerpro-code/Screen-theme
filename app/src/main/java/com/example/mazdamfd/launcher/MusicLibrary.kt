package com.example.mazdamfd.launcher

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File

data class Song(val uri: Uri, val title: String, val file: String, val durationMs: Long = 0)
data class MusicFolder(val path: String, val name: String, val songs: List<Song>)

/** MP3 files in the head unit's storage, grouped by folder (from Android's media index). */
object MusicLibrary {
    fun scan(ctx: Context): List<MusicFolder> = runCatching {
        val coll = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                   else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        @Suppress("DEPRECATION")
        val cols = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.MIME_TYPE, MediaStore.Audio.Media.DURATION)
        val songs = mutableListOf<Pair<String, Song>>()
        ctx.contentResolver.query(coll, cols, null, null, MediaStore.Audio.Media.DISPLAY_NAME)?.use { c ->
            val id = c.getColumnIndexOrThrow(cols[0]); val ti = c.getColumnIndexOrThrow(cols[1])
            val dn = c.getColumnIndexOrThrow(cols[2]); val da = c.getColumnIndexOrThrow(cols[3]); val mi = c.getColumnIndexOrThrow(cols[4]); val du = c.getColumnIndexOrThrow(cols[5])
            while (c.moveToNext()) {
                val name = c.getString(dn) ?: continue
                val mime = c.getString(mi) ?: ""
                if (!name.endsWith(".mp3", true) && mime != "audio/mpeg") continue
                val path = c.getString(da) ?: name
                val folder = File(path).parent ?: "/"
                val title = c.getString(ti)?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.')
                songs += folder to Song(ContentUris.withAppendedId(coll, c.getLong(id)), title, name, c.getLong(du))
            }
        }
        songs.groupBy({ it.first }, { it.second })
            .map { (path, list) -> MusicFolder(path, File(path).name.ifBlank { path }, list.sortedBy { it.file.lowercase() }) }
            .sortedBy { it.name.lowercase() }
    }.getOrDefault(emptyList())

    /** The permission needed to read music files on this Android version. */
    val permission: String =
        if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO
        else android.Manifest.permission.READ_EXTERNAL_STORAGE
}
