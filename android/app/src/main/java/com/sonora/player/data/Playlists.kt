package com.sonora.player.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.ByteArrayOutputStream

const val MAX_PLAYLIST_COVER_BYTES = 512 * 1024

// Store a bounded local copy so the playlist never depends on the gallery URI.
fun Context.readPlaylistCover(uri: Uri): ByteArray {
    val bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) {
            decoder,
            info,
            _ ->
            val (width, height) = info.size.width to info.size.height
            val factor = 640.0 / maxOf(width, height)
            if (factor < 1)
                decoder.setTargetSize(
                    (width * factor).toInt().coerceAtLeast(1),
                    (height * factor).toInt().coerceAtLeast(1),
                )
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    return try {
        val output = ByteArrayOutputStream()
        check(
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output) &&
                output.size() in 1..MAX_PLAYLIST_COVER_BYTES
        ) {
            "No se pudo guardar la carátula"
        }
        output.toByteArray()
    } finally {
        bitmap.recycle()
    }
}

enum class PlaylistOrder(val label: String, val sort: HomeSort? = null) {
    MANUAL("Orden de la playlist"),
    TITLE("Título · A–Z", HomeSort()),
    REVERSE("Título · Z–A", HomeSort(descending = true)),
    ARTIST("Artista · A–Z", HomeSort(SongField.ARTIST)),
    NEWEST("Más recientes", HomeSort(SongField.ADDED)),
}

// Keep the original occurrence of each entry, even for repeats and filtered tracks.
fun Playlist.changeEntry(visible: List<Song>, index: Int, delta: Int): String {
    val song = visible[index]
    val ids = ids().toMutableList()
    val occurrence = visible.take(index).count { it.id == song.id }
    val source = ids.indices.filter { ids[it] == song.id }[occurrence]
    if (delta == 0) ids.removeAt(source)
    else {
        require(delta == 1 || delta == -1)
        val target = visible[index + delta].id
        val destination =
            if (delta < 0) ids.subList(0, source).lastIndexOf(target)
            else (source + 1 until ids.size).first { ids[it] == target }
        require(destination >= 0)
        java.util.Collections.swap(ids, source, destination)
    }
    return playlist(name, ids).entries
}
