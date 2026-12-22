package com.sonora.player.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import com.sonora.player.data.*

@Composable
fun SelectionActions(a: Actions, songs: List<Song>, playlistSource: String?, close: () -> Unit) {
    var dialog by rememberSaveable { mutableStateOf("") }
    val pick =
        rememberLauncherForActivityResult(OpenDocument()) { cover ->
            if (cover != null && songs.isNotEmpty()) {
                a.batch(Batch(songs.map { Edit(it, it, cover) }))
                close()
            }
        }
    Row(Modifier.fillMaxWidth().background(panel, round).horizontalScroll(rememberScrollState())) {
        if (playlistSource != null) {
            for (shuffle in listOf(false, true)) {
                IconButton(
                    onClick = {
                        a.player?.start(songs, 0, playlistSource, shuffle)
                        close()
                    },
                    enabled = songs.isNotEmpty() && a.player != null,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = accent),
                ) {
                    Icon(
                        if (shuffle) Icons.Rounded.Shuffle else Icons.Rounded.PlayArrow,
                        if (shuffle) "Mezclar seleccionadas" else "Reproducir seleccionadas",
                    )
                }
            }
        }
        listOf(
                "Reproducir siguiente",
                "Añadir a la cola",
                "Añadir a playlist",
                "Editar en lote",
                "Cambiar carátula",
                "Eliminar del dispositivo",
            )
            .forEachIndexed { i, label ->
                TextButton(
                    {
                        when (i) {
                            0,
                            1 -> {
                                a.player?.addMany(songs, i == 0)
                                close()
                            }
                            4 -> pick.launch(arrayOf("image/jpeg", "image/png"))
                            else -> dialog = label
                        }
                    },
                    enabled = songs.isNotEmpty() && (i > 1 || a.player != null),
                ) {
                    Text(label)
                }
            }
    }
    when (dialog) {
        "Añadir a playlist" ->
            AddDialog(a, songs) {
                dialog = ""
                close()
            }
        "Editar en lote" ->
            BatchFields(songs.size, { dialog = "" }) { artist, album, genre, year, moods ->
                val edits =
                    songs.map { s ->
                        Edit(
                            s,
                            s.copy(
                                artist = artist.ifBlank { s.artist },
                                album = album.ifBlank { s.album },
                                genre = genre.ifBlank { s.genre },
                                year = year.toIntOrNull() ?: s.year,
                            ),
                        )
                    }
                a.batch(Batch(edits, moods.takeIf { it.isNotBlank() }))
                dialog = ""
                close()
            }
        "Eliminar del dispositivo" ->
            AlertDialog(
                onDismissRequest = { dialog = "" },
                title = { Text(dialog) },
                text = {
                    Text("Se eliminarán " + songs.size + " archivos de audio del dispositivo.")
                },
                confirmButton = {
                    TextButton({
                        a.deleteMany(songs)
                        dialog = ""
                        close()
                    }) {
                        Text("Continuar")
                    }
                },
                dismissButton = { TextButton({ dialog = "" }) { Text("Cancelar") } },
            )
    }
}

@Composable
private fun BatchFields(
    count: Int,
    dismiss: () -> Unit,
    save: (String, String, String, String, String) -> Unit,
) {
    val labels = listOf("Artista", "Álbum", "Género", "Año", "Etiquetas separadas por coma")
    var values by rememberSaveable { mutableStateOf(List(5) { "" }) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Editar $count canciones") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Deja en blanco los campos que quieras conservar. Las etiquetas nuevas sustituyen a las anteriores."
                )
                labels.forEachIndexed { i, label ->
                    Field(label, values[i]) { v ->
                        values =
                            values.toMutableList().apply {
                                this[i] = if (i == 3) v.filter(Char::isDigit).take(4) else v
                            }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                {
                    val v = values.map(String::trim)
                    save(v[0], v[1], v[2], v[3], v[4])
                },
                enabled =
                    values.any(String::isNotBlank) && (values[3].isEmpty() || values[3].toInt() > 0),
            ) {
                Text("Aplicar")
            }
        },
        dismissButton = { TextButton(dismiss) { Text("Cancelar") } },
    )
}
