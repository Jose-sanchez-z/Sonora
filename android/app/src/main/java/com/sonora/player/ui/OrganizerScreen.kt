package com.sonora.player.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.player.data.*
import com.sonora.player.domain.*
import java.text.DateFormat
import java.util.*
import kotlinx.coroutines.*

private fun Song.target(p: Proposal) =
    copy(name = p.name, title = p.title, artist = p.artist, album = p.album)

private val Song.directory
    get() = "$volume/$folder"

@Composable
fun OrganizerScreen(a: Actions) {
    var tab by rememberSaveable { mutableStateOf("Propuestas") }
    Column(Modifier.fillMaxSize()) {
        Chips(listOf("Propuestas", "Historial de renombrados"), tab) { tab = it }
        if (tab == "Propuestas") Suggestions(a) else RenameLog(a)
    }
}

@Composable
private fun Suggestions(a: Actions) {
    val template = Template.entries.find { it.name == a.prefs["template"] } ?: Template.ARTIST
    val noise = a.prefs["noise"] ?: DEFAULT_NOISE
    var draft by rememberSaveable(noise) { mutableStateOf(noise) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val progress by a.vm.progress.collectAsStateWithLifecycle()
    val songs = if (progress == null) a.songs else emptyList()
    val proposals by
        produceState<Map<Song, Proposal>>(emptyMap(), songs, template, noise) {
            value = emptyMap()
            value =
                withContext(Dispatchers.Default) {
                    val cleaner = Organizer(template, noise)
                    songs.associateWith { cleaner.propose(it.name, it.title, it.artist, it.album) }
                }
        }
    val overrides = remember(template, noise) { mutableStateMapOf<Song, Proposal>() }
    val decisions = remember(template, noise) { mutableStateMapOf<Song, Boolean>() }
    var editing by remember { mutableStateOf<Song?>(null) }
    val plan =
        remember(proposals, overrides.toMap()) {
            proposals + overrides.filterKeys { it in proposals }
        }
    val proposed = remember(plan) { plan.filter { (s, p) -> s != s.target(p) } }
    fun valid(s: Song, p: Proposal) =
        p.title.isNotBlank() && runCatching { fileName(s.name, p.name) }.isSuccess
    fun requested(s: Song, p: Proposal) = (decisions[s] ?: !p.ambiguous) && valid(s, p)
    // Reserve existing files and only the destinations actually requested by this batch.
    val names =
        remember(plan, decisions.toMap()) {
            NameReservations(
                plan.map { (s, p) ->
                    NameTarget(s.id, s.directory, s.name, if (requested(s, p)) p.name else s.name)
                }
            )
        }
    fun conflict(s: Song, p: Proposal) = names.taken(s.id, s.directory, p.name)
    val chosen =
        remember(proposed, names) {
            proposed.filter { (s, p) -> requested(s, p) && !conflict(s, p) }
        }
    val shown = remember(proposed) { proposed.keys.toList() }
    TextButton({ settings = !settings }) {
        Text("Plantilla y limpieza  " + if (settings) "▲" else "▼")
    }
    if (settings) {
        AlertDialog(
            onDismissRequest = { settings = false },
            title = { Text("Formato del archivo") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Template.entries.forEach { option ->
                        TextButton({ a.app.set("template", option.name) }) {
                            Text((if (template == option) "✓ " else "") + option.label)
                        }
                    }
                    OutlinedTextField(
                        draft,
                        { draft = it },
                        label = { Text("Quitar términos separados por coma") },
                    )
                    TextButton({ draft = DEFAULT_NOISE }) { Text("Restablecer limpieza") }
                }
            },
            confirmButton = {
                TextButton({
                    a.app.set("noise", draft)
                    settings = false
                }) {
                    Text("Listo")
                }
            },
        )
    }
    Button(
        {
            val batch = UUID.randomUUID().toString()
            a.batch(Batch(chosen.map { (s, p) -> Edit(s, s.target(p), batchId = batch) }))
        },
        Modifier.fillMaxWidth(),
        enabled = chosen.isNotEmpty() && plan.keys.toList() == songs,
    ) {
        Text("Aplicar seleccionadas (" + chosen.size + ")")
    }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 10.dp),
    ) {
        item {
            Text(
                when {
                    proposals.isEmpty() && songs.isNotEmpty() -> "Analizando…"
                    shown.isEmpty() -> "No hay cambios pendientes."
                    else ->
                        "Las propuestas dudosas requieren revisión. Nueva plantilla o limpieza reinicia la selección."
                },
                color = muted,
            )
        }
        items(shown, key = { it.id }) { s ->
            val p = plan.getValue(s)
            val occupied = conflict(s, p)
            Column(
                Modifier.fillMaxWidth()
                    .background(if (occupied) Color(0xff572534) else panel, round)
                    .padding(14.dp)
            ) {
                Label(s.folder, true)
                Text("Antes · " + s.name)
                Text(s.title + "  /  " + s.artist + "  /  " + s.album, color = muted)
                Spacer(Modifier.height(8.dp))
                Text("Después · " + p.name, color = accent)
                Text(p.title + "  /  " + p.artist + "  /  " + p.album)
                when {
                    occupied ->
                        Text(
                            "Nombre en uso. Pulsa Aceptar para revisar un nombre libre.",
                            color = Color(0xffffb0b0),
                        )
                    !valid(s, p) ->
                        Text("Revisa el título, la extensión o los caracteres del nombre.")
                    p.ambiguous -> Text("Dudosa · revisa el orden", color = Color(0xffffcf79))
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    val on = s in chosen
                    FilterChip(
                        on,
                        { if (occupied || !valid(s, p)) editing = s else decisions[s] = !on },
                        { Text(if (on) "✓ Aceptada" else "Aceptar") },
                        colors =
                            FilterChipDefaults.filterChipColors(
                                labelColor = Color.White,
                                containerColor = accent.copy(alpha = .14f),
                                selectedContainerColor = accent,
                                selectedLabelColor = ink,
                            ),
                    )
                    TextButton({ decisions[s] = false }) { Text("Rechazar") }
                    TextButton({ editing = s }) { Text("Editar") }
                }
            }
        }
    }
    editing?.let { s ->
        val initial = plan[s] ?: return@let
        val occupied = conflict(s, initial)
        var p by
            remember(s) {
                mutableStateOf(
                    if (occupied)
                        initial.copy(name = names.alternative(s.id, s.directory, initial.name))
                    else initial
                )
            }
        val error =
            when {
                p.title.isBlank() -> "Escribe el título de la canción."
                !valid(s, p) -> "Revisa la extensión, los caracteres y la longitud del nombre."
                conflict(s, p) ->
                    "Ya existe un archivo o una propuesta con ese nombre en la carpeta."
                else -> null
            }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Ajustar propuesta") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (occupied)
                        Text(
                            "El nombre propuesto ya está en uso. Revisa la alternativa antes de aceptarla."
                        )
                    Field("Archivo con extensión", p.name) { p = p.copy(name = it) }
                    Field("Título", p.title) { p = p.copy(title = it) }
                    Field("Artista", p.artist) { p = p.copy(artist = it) }
                    Field("Álbum", p.album) { p = p.copy(album = it) }
                    if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(
                    {
                        overrides[s] = p.copy(name = p.name.trim(), ambiguous = false)
                        decisions[s] = true
                        editing = null
                    },
                    enabled = error == null,
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = { TextButton({ editing = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun RenameLog(a: Actions) {
    val rows by remember { a.vm.db.renames() }.collectAsStateWithLifecycle(emptyList())
    val songs = remember(a.songs) { a.songs.associateBy { it.id } }
    LazyColumn {
        if (rows.isEmpty()) item { Heading("Sin renombrados") }
        rows
            .groupBy { it.batchId }
            .forEach { (id, batch) ->
                item(key = id) {
                    Heading(DateFormat.getDateTimeInstance().format(Date(batch.first().timestamp)))
                    Button({
                        val edits =
                            batch.mapNotNull { row ->
                                songs[row.songId]?.let {
                                    runCatching { row.reverse(it) }.getOrNull()
                                }
                            }
                        if (edits.size != batch.size)
                            a.vm.message(
                                "Hay archivos ausentes o modificados después. No se sobrescribirá el lote."
                            )
                        else a.batch(Batch(edits))
                    }) {
                        Text("Deshacer lote (" + batch.size + ")")
                    }
                }
                items(batch) { row ->
                    Text(row.oldName + " → " + row.newName, Modifier.padding(vertical = 6.dp))
                }
            }
    }
}
