package com.sonora.player.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.sonora.player.data.*
import com.sonora.player.util.art
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@Composable
internal fun PlaylistArt(a: Actions, name: String, songs: List<Song>, modifier: Modifier) =
    key(name) {
        val image by
            produceState<Any?>(null, songs) {
                a.vm.db.playlistCover(name).collectLatest { custom ->
                    value =
                        custom?.jpeg
                            ?: withContext(Dispatchers.IO) {
                                songs.firstNotNullOfOrNull { a.app.art(it) }
                            }
                }
            }
        Box(
            modifier.background(Brush.linearGradient(listOf(lerp(panel, accent, .55f), panel))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.LibraryMusic, null, Modifier.fillMaxSize(.42f), tint = Color.White)
            image?.let {
                AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }

@Composable
internal fun PlaylistToolbar(
    a: Actions,
    list: Playlist,
    rows: List<Song>,
    order: PlaylistOrder,
    sort: (PlaylistOrder) -> Unit,
    rename: () -> Unit,
    pick: () -> Unit,
    delete: () -> Unit,
) {
    var sorting by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.background(Color.White.copy(alpha = .07f), CircleShape)) {
            IconTap(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", run = a.back)
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.background(Color.White.copy(alpha = .07f), CircleShape)) {
            Box {
                val color = if (order == PlaylistOrder.MANUAL) Color.White else accent
                IconButton(
                    onClick = { sorting = true },
                    modifier =
                        Modifier.semantics {
                            contentDescription = "Ordenar playlist"
                            stateDescription = order.label
                        },
                ) {
                    Canvas(Modifier.size(24.dp)) {
                        fun line(x: Int, y: Int, x2: Int, y2: Int) {
                            val u = size.width / 24
                            drawLine(
                                color,
                                Offset(x * u, y * u),
                                Offset(x2 * u, y2 * u),
                                2 * u,
                                StrokeCap.Round,
                            )
                        }
                        line(2, 5, 13, 5)
                        line(2, 11, 10, 11)
                        line(2, 17, 7, 17)
                        line(18, 4, 18, 20)
                        line(14, 16, 18, 20)
                        line(22, 16, 18, 20)
                    }
                }
                DropdownMenu(sorting, { sorting = false }, containerColor = panel) {
                    PlaylistOrder.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            leadingIcon = { RadioButton(order == option, null) },
                            onClick = {
                                sort(option)
                                sorting = false
                            },
                        )
                    }
                }
            }
            Box {
                IconTap(Icons.Rounded.MoreVert, "Opciones de playlist") { more = true }
                DropdownMenu(more, { more = false }, containerColor = panel) {
                    @Composable
                    fun Option(title: String, action: () -> Unit) {
                        DropdownMenuItem(
                            text = { Text(title) },
                            onClick = {
                                more = false
                                action()
                            },
                        )
                    }
                    Option("Renombrar playlist", rename)
                    Option("Elegir carátula", pick)
                    Option("Usar carátula automática") {
                        a.vm.task { a.vm.db.clearCover(list.name) }
                    }
                    HorizontalDivider()
                    Option("Exportar TXT") { a.write(list.name + ".txt") { rows.export(false) } }
                    Option("Exportar M3U") { a.write(list.name + ".m3u") { rows.export(true) } }
                    HorizontalDivider()
                    Option("Eliminar playlist", delete)
                }
            }
        }
    }
}

@Composable
internal fun PlaylistHeader(
    a: Actions,
    list: Playlist,
    tracks: List<Song>,
    rows: List<Song>,
    rename: () -> Unit,
    pick: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(minOf(210.dp, maxWidth * .44f))
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClickLabel = "Elegir carátula", onClick = pick)
            ) {
                PlaylistArt(a, list.name, tracks, Modifier.fillMaxSize())
                Icon(
                    Icons.Rounded.Edit,
                    "Cambiar carátula",
                    Modifier.align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = .62f), CircleShape)
                        .padding(7.dp)
                        .size(16.dp),
                    tint = Color.White,
                )
            }
        }
        Row(
            Modifier.padding(top = 8.dp)
                .clip(round)
                .clickable(onClickLabel = "Renombrar playlist", onClick = rename)
                .heightIn(min = 46.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                list.name,
                Modifier.weight(1f, fill = false),
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.Edit, "Renombrar playlist", Modifier.size(19.dp), tint = muted)
        }
        Label(if (rows.size == 1) "1 canción" else "${rows.size} canciones", true)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (random in listOf(false, true)) {
                Button(
                    { a.player?.start(rows, 0, "Playlists · " + list.name, random) },
                    Modifier.weight(1f).heightIn(min = 52.dp),
                    enabled = rows.isNotEmpty() && a.player != null,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = lerp(panel, Color.White, .045f),
                            contentColor = accent,
                        ),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                ) {
                    Icon(
                        if (random) Icons.Rounded.Shuffle else Icons.Rounded.PlayArrow,
                        null,
                        Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (random) "Aleatorio" else "Reproducir", textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun PlaylistSongMenu(
    a: Actions,
    list: Playlist,
    rows: List<Song>,
    index: Int,
    order: PlaylistOrder,
) {
    var expanded by remember(list, rows, index) { mutableStateOf(false) }
    fun change(delta: Int) {
        expanded = false
        a.vm.task {
            val next = list.changeEntry(rows, index, delta)
            if (a.vm.db.updatePlaylist(list.name, list.entries, next) == 0)
                a.vm.message("La playlist cambió. Inténtalo de nuevo.")
        }
    }
    Box {
        IconTap(Icons.Rounded.MoreVert, "Opciones de canción", muted) { expanded = true }
        DropdownMenu(expanded, { expanded = false }, containerColor = panel) {
            DropdownMenuItem(
                text = { Text("Opciones de canción") },
                onClick = {
                    expanded = false
                    a.menu(rows[index])
                },
            )
            if (order == PlaylistOrder.MANUAL) {
                DropdownMenuItem(
                    text = { Text("Subir") },
                    onClick = { change(-1) },
                    enabled = index > 0,
                    leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) },
                )
                DropdownMenuItem(
                    text = { Text("Bajar") },
                    onClick = { change(1) },
                    enabled = index < rows.lastIndex,
                    leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                )
            }
            DropdownMenuItem(text = { Text("Quitar de la playlist") }, onClick = { change(0) })
        }
    }
}
