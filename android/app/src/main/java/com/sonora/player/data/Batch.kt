package com.sonora.player.data

import com.sonora.player.Sonora
import kotlinx.coroutines.CancellationException

data class Batch(val edits: List<Edit>, val moods: String? = null)

data class BatchResult(val count: Int, val errors: List<String>)

fun RenameHistory.reverse(s: Song): Edit {
    require(
        songId == s.id &&
            newName == s.name &&
            newTitle == s.title &&
            newArtist == s.artist &&
            newAlbum == s.album
    ) {
        "La canción cambió desde el renombrado"
    }
    return Edit(
        s,
        s.copy(name = oldName, title = oldTitle, artist = oldArtist, album = oldAlbum),
        undo = this,
    )
}

suspend fun Sonora.applyBatch(batch: Batch, progress: (Int) -> Unit): BatchResult {
    val errors = mutableListOf<String>()
    var count = 0
    batch.edits.forEachIndexed { index, edit ->
        val s = edit.before
        try {
            if (edit.rewrite || edit.after.name != s.name) {
                fun busy(id: String) = playback.value?.inUse(id) == true
                check(!busy(s.id)) { "En reproducción. Reintenta al cambiar de pista." }
                commit(edit, ::busy)
            }
            batch.moods?.let { moods -> change(s.id) { it.copy(moods = moods) } }
            count++
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errors += s.name + " · " + (e.localizedMessage ?: "No se pudo modificar")
        }
        progress(index + 1)
    }
    return BatchResult(count, errors)
}
