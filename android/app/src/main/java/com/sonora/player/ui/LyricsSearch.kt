package com.sonora.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.sonora.player.Sonora
import com.sonora.player.data.*
import com.sonora.player.domain.clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSearch(app: Sonora, song: Song, close: () -> Unit, saved: (String) -> Unit) {
    var title by rememberSaveable { mutableStateOf(song.title) }
    var artist by rememberSaveable { mutableStateOf(song.artist) }
    var results by remember { mutableStateOf(emptyList<LyricsResult>()) }
    var message by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ready = !saving && !searching
    fun reset() {
        results = emptyList()
        message = ""
    }

    ModalBottomSheet(
        onDismissRequest = close,
        sheetState =
            rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { !saving },
            ),
        containerColor = panel,
    ) {
        val focus = LocalFocusManager.current
        fun search() {
            if (!ready || title.isBlank()) return
            focus.clearFocus()
            reset()
            searching = true
            scope.launch {
                try {
                    results = Lrclib.search(title, artist)
                    if (results.isEmpty())
                        message = "Sin letras disponibles. Prueba con otro título o sin artista."
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    message =
                        "No se pudo consultar LRCLIB. Revisa tu conexión e inténtalo de nuevo."
                } finally {
                    searching = false
                }
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().imePadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Heading("Buscar letra")
                    Spacer(Modifier.weight(1f))
                    TextButton(close, enabled = !saving) { Text("Cerrar") }
                }
                Text(
                    "Al buscar se envían estos datos a LRCLIB.",
                    color = muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item {
                OutlinedTextField(
                    title,
                    {
                        title = it
                        reset()
                    },
                    Modifier.fillMaxWidth(),
                    enabled = ready,
                    singleLine = true,
                    shape = round,
                    label = { Text("Título") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
            }
            item {
                OutlinedTextField(
                    artist,
                    {
                        artist = it
                        reset()
                    },
                    Modifier.fillMaxWidth(),
                    enabled = ready,
                    singleLine = true,
                    shape = round,
                    label = { Text("Artista (opcional)") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                )
            }
            item {
                Button(::search, Modifier.fillMaxWidth(), enabled = ready && title.isNotBlank()) {
                    Text(if (searching) "Buscando…" else if (saving) "Guardando…" else "Buscar")
                }
                if (message.isNotEmpty())
                    Text(message, color = muted, modifier = Modifier.padding(vertical = 10.dp))
            }
            items(results) { result ->
                HorizontalDivider()
                Column(
                    Modifier.fillMaxWidth()
                        .clickable(enabled = ready) {
                            saving = true
                            scope.launch {
                                try {
                                    app.saveLyrics(Lyrics(song.id, result.body, true))
                                    saved(result.body)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    message = "No se pudo guardar la letra. Vuelve a intentarlo."
                                } finally {
                                    saving = false
                                }
                            }
                        }
                        .padding(vertical = 12.dp)
                ) {
                    Label(result.title.ifBlank { "Sin título" })
                    Label(
                        result.artist.ifBlank { "Sin artista" } +
                            " · " +
                            result.album.ifBlank { "Sin álbum" },
                        true,
                    )
                    val kind = if (result.synced) "Sincronizada (.lrc)" else "Texto plano"
                    Label((result.durationMs?.clock() ?: "–:––") + "  ·  " + kind, true, accent)
                }
            }
        }
    }
}
