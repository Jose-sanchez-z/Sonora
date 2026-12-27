package com.sonora.player.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.sonora.player.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun CandidateArtwork(url: String, modifier: Modifier) {
    val art by
        produceState<ImageBitmap?>(null, url) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                            val bytes = CoverSearch.thumbnail(url)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        }
                        .getOrNull()
                }
        }
    Box(
        modifier.background(panel, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Image(
                art!!,
                contentDescription = "Carátula",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text("♪", color = muted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoverSearchSheet(
    song: Song,
    close: () -> Unit,
    chosen: (DownloadedCover, CoverCandidate) -> Unit,
) {
    var query by rememberSaveable {
        mutableStateOf(listOf(song.title, song.artist).filter(String::isNotBlank).joinToString(" "))
    }
    var results by remember { mutableStateOf(emptyList<CoverCandidate>()) }
    var message by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<CoverCandidate?>(null) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val ready = !searching && !downloading

    fun search() {
        if (!ready || query.isBlank()) return
        focus.clearFocus()
        results = emptyList()
        message = ""
        searching = true
        scope.launch {
            try {
                results = CoverSearch.search(query)
                if (results.isEmpty()) message = "Sin carátulas para esa búsqueda. Prueba con otro texto."
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "No se pudo consultar iTunes. Revisa tu conexión e inténtalo de nuevo."
            } finally {
                searching = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!downloading) close() },
        sheetState =
            rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { !downloading },
            ),
        containerColor = panel,
    ) {
        LazyColumn(
            Modifier.fillMaxWidth().imePadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Heading("Buscar carátula")
                    Spacer(Modifier.weight(1f))
                    TextButton(close, enabled = !downloading) { Text("Cerrar") }
                }
                Text(
                    "La búsqueda solo se inicia al pulsar Buscar. Se envían el título y el artista a iTunes. Nada se guarda hasta que confirmes una carátula y aceptes la escritura del archivo.",
                    color = muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item {
                OutlinedTextField(
                    query,
                    {
                        query = it
                        results = emptyList()
                        message = ""
                    },
                    Modifier.fillMaxWidth(),
                    enabled = ready,
                    singleLine = true,
                    shape = round,
                    label = { Text("Título, artista o álbum") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                )
            }
            item {
                Button(::search, Modifier.fillMaxWidth(), enabled = ready && query.isNotBlank()) {
                    Text(if (searching) "Buscando…" else if (downloading) "Descargando…" else "Buscar")
                }
                if (message.isNotEmpty())
                    Text(message, color = muted, modifier = Modifier.padding(vertical = 10.dp))
            }
            items(results, key = { it.id }) { candidate ->
                HorizontalDivider()
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(enabled = ready) { pending = candidate }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CandidateArtwork(candidate.thumbnailUrl, Modifier.size(64.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Label(candidate.album.ifBlank { candidate.title.ifBlank { "Sin título" } })
                        Label(candidate.artist.ifBlank { "Sin artista" }, true)
                        if (candidate.title.isNotBlank() && candidate.album.isNotBlank())
                            Label(candidate.title, true, accent)
                    }
                }
            }
        }
    }

    pending?.let { candidate ->
        AlertDialog(
            onDismissRequest = { if (!downloading) pending = null },
            title = { Text("¿Usar esta carátula?") },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CandidateArtwork(candidate.thumbnailUrl, Modifier.size(84.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Label(candidate.album.ifBlank { candidate.title })
                            Label(candidate.artist, true)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Se descargará y se mostrará como vista previa. Todavía no se modificará el archivo: después pulsa Guardar cambios permanentes y acepta el permiso de Android."
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !downloading,
                    onClick = {
                        downloading = true
                        message = ""
                        scope.launch {
                            try {
                                val cover = CoverSearch.download(candidate)
                                pending = null
                                chosen(cover, candidate)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                message = "No se pudo descargar la carátula. Prueba con otra."
                                pending = null
                            } finally {
                                downloading = false
                            }
                        }
                    },
                ) {
                    Text(if (downloading) "Descargando…" else "Usar carátula")
                }
            },
            dismissButton = {
                TextButton({ pending = null }, enabled = !downloading) { Text("Cancelar") }
            },
        )
    }
}
