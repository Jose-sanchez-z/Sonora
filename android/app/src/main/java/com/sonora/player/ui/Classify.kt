@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
)

package com.sonora.player.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.sonora.player.data.*
import com.sonora.player.domain.*
import com.sonora.player.player.*

@Composable
fun ClassifyScreen(a: Actions) {
    var tags by remember { mutableStateOf(decodeClassifyTags(a.prefs["classifyTags"])) }
    val visible =
        remember(a.songs, a.people, a.prefs["minimum"], a.prefs["include"], a.prefs["exclude"]) {
            a.songs.visibles(a.people, a.prefs)
        }
    var index by rememberSaveable {
        mutableIntStateOf(a.prefs["classifyIndex"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0)
    }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var manager by remember { mutableStateOf(false) }
    var newTag by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ClassifyTag?>(null) }
    var started by remember { mutableStateOf(false) }
    var queueStarted by remember { mutableStateOf(false) }
    var previous by remember { mutableStateOf<QueueSnapshot?>(null) }
    var wasPlaying by remember { mutableStateOf(false) }

    fun persistTags(next: List<ClassifyTag>) {
        tags = next
        a.app.set("classifyTags", encodeClassifyTags(next))
    }

    fun saveProgress(value: Int) {
        a.app.set("classifyIndex", value.coerceAtLeast(0).toString())
    }

    fun addTag(name: String) {
        val next = addClassifyTag(tags, name)
        if (next == null) a.vm.message("Ya existe una etiqueta con ese nombre.")
        else persistTags(next)
    }

    fun renameTag(tag: ClassifyTag, rawName: String) {
        val next = renameClassifyTag(tags, tag.name, rawName)
        if (next == null) {
            a.vm.message("Ya existe una etiqueta con ese nombre.")
            return
        }
        val newName = cleanTagName(rawName)
        val oldList = a.lists.firstOrNull { sameClassifyName(it.name, tag.name) }
        val conflict =
            a.lists.firstOrNull {
                sameClassifyName(it.name, newName) && !sameClassifyName(it.name, tag.name)
            }
        if (oldList != null && conflict != null) {
            a.vm.message("Ya existe una playlist con ese nombre.")
            return
        }
        persistTags(next)
        selected =
            selected
                .map { if (sameClassifyName(it, tag.name)) newName else it }
                .toSet()
        if (oldList != null && oldList.name != newName) {
            a.vm.task { a.vm.db.renamePlaylist(oldList.name, newName) }
        }
    }

    fun toggleHidden(tag: ClassifyTag) {
        val next = toggleClassifyTagHidden(tags, tag.name)
        persistTags(next)
        if (!tag.hidden) {
            selected = selected.filterNot { sameClassifyName(it, tag.name) }.toSet()
        }
    }

    fun step(delta: Int, applyTags: Boolean) {
        val song = visible.getOrNull(index) ?: return
        if (applyTags && selected.isNotEmpty()) {
            val names = selected.toList()
            persistTags(markClassifyTagsUsed(tags, names))
            a.vm.task { a.app.addSongToClassifyPlaylists(song.id, names) }
        }
        val next = (index + delta).coerceIn(0, visible.size)
        index = next
        selected = emptySet()
        saveProgress(next)
        if (next in visible.indices) {
            if (queueStarted) a.player?.jump(next)
            else {
                queueStarted = true
                a.player?.start(visible, next, "Clasificar canciones")
            }
        }
    }

    LaunchedEffect(Unit) {
        val player = a.player
        if (player != null) {
            val captured = player.captureSession()
            previous = captured
            wasPlaying = captured.session.playing
        }
        started = true
    }
    LaunchedEffect(started, visible.isNotEmpty(), queueStarted) {
        if (started && !queueStarted && visible.isNotEmpty() && index < visible.size) {
            queueStarted = true
            a.player?.start(visible, index, "Clasificar canciones")
        }
    }
    val currentSongId = a.state.current?.song
    LaunchedEffect(currentSongId, started, queueStarted) {
        if (!started || !queueStarted || currentSongId == null || visible.isEmpty()) {
            return@LaunchedEffect
        }
        if (a.state.entries.none { it.source == "Clasificar canciones" }) return@LaunchedEffect
        val found = visible.indexOfFirst { it.id == currentSongId }
        if (found in visible.indices && found != index) {
            index = found
            selected = emptySet()
            saveProgress(found)
        }
    }
    LaunchedEffect(index) { saveProgress(index) }
    val latestIndex by rememberUpdatedState(index)
    val latestPrevious by rememberUpdatedState(previous)
    val latestWasPlaying by rememberUpdatedState(wasPlaying)
    DisposableEffect(Unit) {
        onDispose {
            saveProgress(latestIndex)
            val player = a.player ?: return@onDispose
            latestPrevious?.let { player.restoreSession(it, latestWasPlaying) }
        }
    }

    val current = visible.getOrNull(index)
    if (visible.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "No hay canciones disponibles para clasificar. Revisa los filtros en Ajustes.",
                color = muted,
                textAlign = TextAlign.Center,
            )
        }
    } else if (current == null) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(64.dp), tint = accent)
            Heading("Has clasificado todas las canciones")
            Text(
                "${visible.size} de ${visible.size} canciones revisadas.",
                color = muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Button({
                index = 0
                selected = emptySet()
                saveProgress(0)
                queueStarted = true
                a.player?.start(visible, 0, "Clasificar canciones")
            }) {
                Text("Empezar de nuevo")
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${index + 1} de ${visible.size}",
                    color = accent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton({ manager = true }) { Text("Administrar etiquetas") }
            }
            LinearProgressIndicator(
                progress = { (index + 1).toFloat() / visible.size },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                color = accent,
                trackColor = Color.White.copy(alpha = 0.12f),
            )
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(10.dp))
                Cover(
                    current,
                    Modifier.size(176.dp)
                        .clip(round)
                        .clickable(onClickLabel = "Reproducir canción") { a.player?.jump(index) },
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    current.title.ifBlank { current.name },
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    current.artist.ifBlank { "Artista desconocido" } +
                        if (current.album.isNotBlank()) " · " + current.album else "",
                    color = muted,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { step(-1, applyTags = false) },
                        modifier = Modifier.weight(1f),
                        enabled = index > 0,
                    ) {
                        Icon(
                            Icons.Rounded.SkipPrevious,
                            null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Anterior")
                    }
                    Button(
                        onClick = { step(1, applyTags = true) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Siguiente")
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.SkipNext, null, modifier = Modifier.size(19.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Etiquetas",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton({ newTag = true }) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Nueva etiqueta")
                    }
                }
                val shownTags = visibleClassifyTags(tags)
                if (shownTags.isEmpty()) {
                    Text(
                        "No hay etiquetas visibles. Crea una nueva o muestra alguna desde Administrar etiquetas.",
                        color = muted,
                        fontSize = 13.sp,
                    )
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    shownTags.forEach { tag ->
                        val active = tag.name in selected
                        Box(
                            Modifier.clip(CircleShape)
                                .background(if (active) accent else panel)
                                .clickable {
                                    selected =
                                        if (active) selected - tag.name else selected + tag.name
                                }
                                .padding(horizontal = 15.dp, vertical = 10.dp)
                        ) {
                            Label(tag.name, true, if (active) ink else Color.White)
                        }
                    }
                }
            }
        }
    }

    if (manager) {
        ManageTagsDialog(
            tags = tags,
            add = {
                manager = false
                newTag = true
            },
            rename = { tag ->
                manager = false
                renameTarget = tag
            },
            toggleHidden = ::toggleHidden,
            close = { manager = false },
        )
    }
    if (newTag) Prompt("Nueva etiqueta", "", ::addTag) { newTag = false }
    renameTarget?.let { tag ->
        Prompt("Renombrar etiqueta", tag.name, { name -> renameTag(tag, name) }) {
            renameTarget = null
        }
    }
}

@Composable
private fun ManageTagsDialog(
    tags: List<ClassifyTag>,
    add: () -> Unit,
    rename: (ClassifyTag) -> Unit,
    toggleHidden: (ClassifyTag) -> Unit,
    close: () -> Unit,
) {
    val ordered = remember(tags) { orderedClassifyTags(tags) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Administrar etiquetas") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(ordered, key = { it.name }) { tag ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Label(
                                tag.name + if (tag.hidden) " · oculta" else "",
                                color = if (tag.hidden) muted else Color.White,
                            )
                            if (tag.uses > 0) Label("${tag.uses} usos", true)
                        }
                        TextButton({ rename(tag) }) { Text("Renombrar") }
                        TextButton({ toggleHidden(tag) }) {
                            Text(if (tag.hidden) "Mostrar" else "Ocultar")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ close() }) { Text("Listo") } },
        dismissButton = { TextButton({ add() }) { Text("Nueva etiqueta") } },
    )
}
