@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
)

package com.sonora.player.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.sonora.player.*
import com.sonora.player.data.*
import com.sonora.player.domain.*
import com.sonora.player.player.*
import com.sonora.player.util.*
import kotlin.math.*
import kotlinx.coroutines.*
import org.json.JSONObject

@Composable
internal fun Field(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(
        value,
        change,
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        singleLine = true,
        label = { Text(label) },
        shape = RoundedCornerShape(14.dp),
    )
}

@Composable
fun Editor(a: Actions, s: Song) {
    var title by rememberSaveable { mutableStateOf(s.title) }
    var artist by rememberSaveable { mutableStateOf(s.artist) }
    var album by rememberSaveable { mutableStateOf(s.album) }
    var genre by rememberSaveable { mutableStateOf(s.genre) }
    var year by rememberSaveable { mutableStateOf(if (s.year == 0) "" else s.year.toString()) }
    var name by rememberSaveable { mutableStateOf(s.name) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    var remoteCover by remember { mutableStateOf<DownloadedCover?>(null) }
    var remoteLabel by remember { mutableStateOf("") }
    var searchCover by remember { mutableStateOf(false) }
    val pick =
        rememberLauncherForActivityResult(GetContent()) {
            cover = it
            if (it != null) remoteCover = null
        }
    val legacy = a.personal(s).legacy
    val backup by
        produceState(false, s.id) {
            value = withContext(Dispatchers.IO) { a.app.recovery(s).exists() }
        }
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(bottom = 32.dp)
    ) {
        Label(s.folder + s.name, true)
        if (backup)
            Button({ a.request(Edit(s, s, recover = true)) }) { Text("Recuperar copia original") }
        if (legacy.isNotBlank())
            TextButton({
                runCatching { JSONObject(legacy) }
                    .getOrNull()
                    ?.let {
                        title = it.optString("title", title)
                        artist = it.optString("artist", artist)
                        album = it.optString("album", album)
                    }
            }) {
                Text("Revisar etiquetas de la versión anterior")
            }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val remoteImage =
                remember(remoteCover) {
                    remoteCover?.bytes?.let {
                        runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
                    }
                }
            when {
                remoteImage != null ->
                    Image(
                        remoteImage.asImageBitmap(),
                        contentDescription = "Carátula elegida",
                        modifier = Modifier.size(78.dp),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                cover == null -> Cover(s, Modifier.size(78.dp))
                else -> AsyncImage(cover, null, Modifier.size(78.dp))
            }
            Column(Modifier.padding(start = 8.dp)) {
                TextButton({ pick.launch("image/*") }) { Text("Cambiar carátula") }
                TextButton({ searchCover = true }) { Text("Buscar carátula en internet") }
                if (remoteCover != null)
                    TextButton({ remoteCover = null }) { Text("Quitar carátula elegida", color = muted) }
            }
        }
        if (remoteCover != null) Label("Carátula elegida: $remoteLabel", true, accent)
        Field("Título", title) { title = it }
        Field("Artista", artist) { artist = it }
        Field("Álbum", album) { album = it }
        Field("Género", genre) { genre = it }
        Field("Año", year) { year = it.filter(Char::isDigit).take(4) }
        Heading("Archivo físico")
        Field("Nombre con extensión", name) { name = it }
        Chips(
            listOf("Artista - Título", "Título - Artista", "Artista - Álbum - Título", "Original")
        ) {
            name =
                if (it == "Original") s.name
                else
                    it.replace("Artista", artist).replace("Título", title).replace("Álbum", album) +
                        "." +
                        s.name.substringAfterLast('.')
        }
        val target =
            s.copy(
                title = title.trim(),
                artist = artist.trim(),
                album = album.trim(),
                name = name.trim(),
                genre = genre.trim(),
                year = year.toIntOrNull() ?: 0,
            )
        val edit =
            Edit(
                s,
                target,
                cover,
                coverBytes = remoteCover?.bytes,
                coverMime = remoteCover?.mime,
            )
        val valid = runCatching { fileName(s.name, name) }.isSuccess && title.isNotBlank()
        Text(
            when {
                !valid -> "Revisa el título, el nombre y la extensión"
                edit.rewrite && s.id == a.state.current?.song ->
                    "Las etiquetas se escribirán cuando cambies de pista."
                else -> "Android solicitará permiso para modificar el original."
            },
            Modifier.padding(vertical = 14.dp),
            color = muted,
        )
        Button(
            { a.request(edit) },
            Modifier.fillMaxWidth(),
            enabled =
                valid && (target != s || cover != null || remoteCover != null) && !backup,
        ) {
            Text("Guardar cambios permanentes")
        }
    }
    if (searchCover)
        CoverSearchSheet(
            s,
            close = { searchCover = false },
        ) { downloaded, candidate ->
            remoteCover = downloaded
            cover = null
            remoteLabel =
                listOf(candidate.album, candidate.artist)
                    .filter(String::isNotBlank)
                    .joinToString(" · ")
                    .ifBlank { candidate.title }
            searchCover = false
        }
}

@Composable
fun Settings(a: Actions) {
    val app = a.app
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(bottom = 30.dp)
    ) {
        Heading("Apariencia")
        themes.forEach { (key, item) ->
            Row(
                Modifier.fillMaxWidth()
                    .clickable { app.set("theme", key) }
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(24.dp).background(item.second, CircleShape))
                Spacer(Modifier.width(12.dp))
                Label(item.first)
                if ((a.prefs["theme"] ?: "spotify") == key)
                    Icon(Icons.Rounded.Check, "Seleccionado", tint = accent)
            }
        }
        Heading("Reproducción")
        TextButton({ a.navigate("Ecualizador") }) {
            Text("Ecualizador, velocidad, silencios y transiciones")
        }
        Heading("Controles")
        TextButton({ a.navigate("Botones del reproductor") }) {
            Text("Personalizar botones del reproductor")
        }
        TextButton({ a.navigate("Modo carro") }) { Text("Modo carro con botones grandes") }
        TextButton({ a.navigate("Control por voz") }) { Text("Control por voz") }
        TextButton({ a.navigate("Despertador") }) { Text("Despertador musical") }
        Heading("Biblioteca")
        Maintenance(a)
        var minimum by rememberSaveable { mutableStateOf(a.prefs["minimum"] ?: "30") }
        var include by rememberSaveable { mutableStateOf(a.prefs["include"].orEmpty()) }
        var exclude by rememberSaveable { mutableStateOf(a.prefs["exclude"].orEmpty()) }
        Field("Duración mínima en segundos", minimum) { minimum = it.filter(Char::isDigit).take(5) }
        Field("Incluir carpetas · separa con ;", include) { include = it }
        Field("Excluir carpetas · separa con ;", exclude) { exclude = it }
        Chips(listOf("WhatsApp", "Notifications", "Ringtones", "Recordings")) {
            exclude = listOf(exclude, it).filter(String::isNotBlank).joinToString(";")
        }
        Button({
            app.set("minimum", minimum.ifBlank { "30" })
            app.set("include", include)
            app.set("exclude", exclude)
            a.vm.message("Filtros aplicados")
        }) {
            Text("Aplicar filtros")
        }
        TextButton({ a.vm.sync(true) }) { Text("Volver a escanear") }
        TextButton(a.tree) { Text("Elegir carpeta de letras LRC y TXT") }
        TextButton({ a.navigate("Ocultas") }) { Text("Canciones ocultas") }
        TextButton({ a.navigate("Duplicados") }) { Text("Detector de duplicados") }
        Heading("Tus datos")
        TextButton({ a.write("Sonora.json") { app.backup(a.player?.state?.value ?: a.state) } }) {
            Text("Guardar copia JSON")
        }
        TextButton(a.read) { Text("Importar JSON, TXT, M3U o M3U8") }
        BackupOptions(a)
        Text(
            "Los respaldos incluyen tu organización y letras. Conserva los audios originales por separado.",
            color = muted,
        )
        Label("Sonora 2.0.0 · Sin conexión", true)
    }
}

@Composable
private fun Knob(
    name: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    save: (Float) -> Unit,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    Label("$name   " + ("%.2f".format(dragging ?: value)))
    Slider(
        (dragging ?: value).coerceIn(range),
        { dragging = it },
        valueRange = range,
        onValueChangeFinished = {
            dragging?.let(save)
            dragging = null
        },
    )
}

private val perfilesEq =
    linkedMapOf(
        "audifonos" to "Audífonos",
        "parlante" to "Parlante",
        "carro" to "Carro",
    )

@Composable
fun Equalizer(a: Actions) {
    val app = a.app
    val perfilActivo =
        a.player?.eqProfile?.collectAsState(initial = "parlante")?.value ?: "parlante"
    val perfiles by
        remember(a.vm) { a.vm.db.eqDevices() }.collectAsState(initial = emptyList())
    var seleccionado by rememberSaveable { mutableStateOf("") }
    val actual = seleccionado.ifBlank { perfilActivo }
    val esGeneral = actual !in perfilesEq
    val fila = perfiles.firstOrNull { it.device == actual }
    var borrador by remember(actual) { mutableStateOf(fila) }
    LaunchedEffect(fila) { borrador = fila }
    val perfil = borrador
    val valores =
        (if (esGeneral) a.prefs["bands"] else perfil?.bands ?: a.prefs["bands"])
            ?.split(',')
            ?.map { it.toFloatOrNull()?.takeIf(Float::isFinite) ?: 0f }
            ?.takeIf { it.size == 5 } ?: List(5) { 0f }
    val presetActual =
        if (esGeneral) a.prefs["preset"] ?: "Flat" else perfil?.preset ?: "Flat"
    fun valorGlobal(k: String, default: Float = 0f) =
        a.prefs[k]?.toFloatOrNull()?.takeIf(Float::isFinite) ?: default
    val graves =
        if (esGeneral) valorGlobal("bass")
        else (perfil?.bass ?: valorGlobal("bass").roundToInt()).toFloat()
    val espacial =
        if (esGeneral) valorGlobal("space")
        else (perfil?.space ?: valorGlobal("space").roundToInt()).toFloat()
    fun guardarPerfil(transform: (DeviceEq) -> DeviceEq) {
        val base =
            perfil
                ?: DeviceEq(
                    device = actual,
                    preset = a.prefs["preset"] ?: "Flat",
                    bands =
                        a.prefs["bands"]?.takeIf { b -> b.split(',').size == 5 }
                            ?: "0,0,0,0,0",
                    bass = valorGlobal("bass").roundToInt().coerceIn(0, 1000),
                    space = valorGlobal("space").roundToInt().coerceIn(0, 1000),
                )
        val siguiente = transform(base)
        borrador = siguiente
        a.vm.task { a.vm.db.saveEqDevice(siguiente) }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 30.dp)) {
        Heading("Ecualizador por dispositivo")
        val nombres = perfilesEq.values.toList() + "General"
        val nombreSeleccionado =
            perfilesEq[actual] ?: if (esGeneral) "General" else perfilesEq.values.first()
        Chips(nombres, nombreSeleccionado) { nombre ->
            seleccionado = perfilesEq.entries.firstOrNull { it.value == nombre }?.key ?: "general"
        }
        Label(
            "Perfil activo según la salida de audio: ${perfilesEq[perfilActivo] ?: "Parlante"}",
            true,
            accent,
        )
        if (!esGeneral) {
            if (perfil == null)
                Label("Sin perfil guardado: usa los ajustes generales", true)
            else
                TextButton({
                    borrador = null
                    a.vm.task { a.vm.db.clearEqDevice(actual) }
                }) {
                    Text("Usar ajustes generales en ${perfilesEq[actual]}", color = accent)
                }
        }
        Chips(presets.keys.toList() + "Personalizado", presetActual) { name ->
            val nextBands =
                presets[name]?.joinToString(",") ?: a.prefs["custom"] ?: "0,0,0,0,0"
            if (esGeneral) {
                app.set("preset", name)
                app.set("bands", nextBands)
            } else {
                guardarPerfil { it.copy(preset = name, bands = nextBands) }
            }
        }
        Heading("Frecuencias")
        valores.forEachIndexed { i, v ->
            Knob(listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")[i], v, -12f..12f) { value
                ->
                val next = valores.toMutableList().apply { set(i, value) }.joinToString(",")
                if (esGeneral) {
                    app.set("bands", next)
                    app.set("custom", next)
                    app.set("preset", "Personalizado")
                } else {
                    guardarPerfil { it.copy(bands = next, preset = "Personalizado") }
                }
            }
        }
        if (a.player?.hasBass == true)
            Knob("Graves", graves, 0f..1000f) { value ->
                if (esGeneral) app.set("bass", value.toInt())
                else guardarPerfil { it.copy(bass = value.roundToInt().coerceIn(0, 1000)) }
            }
        if (a.player?.hasSpace == true)
            Knob("Espacialidad", espacial, 0f..1000f) { value ->
                if (esGeneral) app.set("space", value.toInt())
                else guardarPerfil { it.copy(space = value.roundToInt().coerceIn(0, 1000)) }
            }
        Heading("Velocidad y tono")
        Knob("Velocidad", valorGlobal("speed", 1f), .5f..2f) { app.set("speed", it) }
        Knob("Tono", valorGlobal("pitch", 1f), .5f..2f) { app.set("pitch", it) }
        Heading("ReplayGain")
        Chips(listOf("Desactivado", "Pista", "Álbum", "Suave"), a.prefs["gain"] ?: "Desactivado") {
            app.set("gain", it)
        }
        Heading("Transición")
        Knob("Crossfade · 0 para gapless", valorGlobal("fade"), 0f..12f) {
            app.set("fade", it.roundToInt())
        }
        val saltarSilencios = a.prefs["skipSilence"] == "true"
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Label("Saltar silencios")
                Label("Omite pausas largas sin sonido", true)
            }
            Switch(saltarSilencios, { app.set("skipSilence", it) })
        }
        TextButton({
            for (k in listOf("speed", "pitch")) app.set(k, 1)
            app.set("preset", "Flat")
            app.set("gain", "Desactivado")
            app.set("skipSilence", false)
            for (k in listOf("fade", "bass", "space")) app.set(k, 0)
            if (esGeneral) app.set("bands", "0,0,0,0,0")
            else guardarPerfil {
                it.copy(preset = "Flat", bands = "0,0,0,0,0", bass = 0, space = 0)
            }
        }) {
            Text("Restablecer")
        }
    }
}

@Composable
fun LyricsScreen(a: Actions, s: Song) {
    val p = a.player ?: return
    var raw by remember { mutableStateOf("") }
    var searching by rememberSaveable(s.id) { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var sync by remember { mutableStateOf(false) }
    var mark by remember { mutableIntStateOf(0) }
    var card by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(emptyList<Line>()) }
    val selected = remember { mutableStateListOf<Int>() }
    LaunchedEffect(s.id) { raw = a.vm.db.lyrics(s.id)?.body.orEmpty() }
    val lines = if (sync) working else remember(raw) { parseLyrics(raw) }
    var export by remember { mutableStateOf(false) }
    var volume by remember { mutableStateOf(false) }
    val undo = remember { mutableStateListOf<Pair<Int, Line>>() }
    val offset = a.personal(s).offset
    fun changeTime(time: Long, advance: Boolean) {
        if (mark !in working.indices) return
        undo.add(mark to working[mark])
        working =
            working.toMutableList().also {
                it[mark] = it[mark].copy(ms = time.coerceIn(0, s.duration.coerceAtLeast(0)))
            }
        if (advance) mark++
    }
    fun stamp() = changeTime(p.state.value.position - offset, true)
    val latestStamp by rememberUpdatedState { stamp() }
    DisposableEffect(sync, volume) {
        if (sync && volume) a.vm.volumeMarker = { latestStamp() }
        onDispose { a.vm.volumeMarker = null }
    }
    if (export) {
        var short by remember { mutableStateOf(a.prefs["lrcPrecision"] == "2") }
        AlertDialog(
            onDismissRequest = { export = false },
            title = { Text("Precisión de LRC") },
            text = {
                Chips(
                    listOf("Milisegundos", "Centésimas"),
                    if (short) "Centésimas" else "Milisegundos",
                ) {
                    short = it == "Centésimas"
                }
            },
            confirmButton = {
                TextButton({
                    a.app.set("lrcPrecision", if (short) "2" else "3")
                    val body = lines.joinToString("\n") { it.lrc(short) }
                    a.write(s.name.substringBeforeLast('.') + ".lrc") { body }
                    export = false
                }) {
                    Text("Exportar")
                }
            },
            dismissButton = { TextButton({ export = false }) { Text("Cancelar") } },
        )
    }
    val active = lines.indexOfLast { it.ms >= 0 && it.ms <= a.position - offset }
    val scroll = rememberLazyListState()
    LaunchedEffect(active, sync, mark, lines) {
        if (!editing && !card && lines.isNotEmpty())
            scroll.animateScrollToItem(((if (sync) mark else active) - 2).coerceIn(lines.indices))
    }
    if (searching)
        LyricsSearch(a.app, s, close = { searching = false }) { body ->
            raw = body
            searching = false
        }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(s.title)
                Label("Desfase $offset ms · ${a.position.clock()}", true)
            }
            if (!editing && !sync && !card)
                TextButton({ searching = true }) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Buscar letra")
                }
        }
        if (editing) {
            Label("Sin marca · " + lines.count { it.ms < 0 }, true)
            OutlinedTextField(
                raw,
                { raw = it },
                Modifier.fillMaxWidth().weight(1f),
                placeholder = { Text("Pega o escribe la letra aquí") },
            )
        } else
            LazyColumn(Modifier.weight(1f), state = scroll) {
                if (lines.isEmpty())
                    item {
                        Heading("Añade una letra o elige una carpeta de archivos LRC en Ajustes.")
                    }
                itemsIndexed(lines) { i, l ->
                    Text(
                        (if (!sync) ""
                        else if (l.ms < 0) "○  " else l.lrc().substringBefore("]") + "]  ") +
                            l.text,
                        Modifier.fillMaxWidth()
                            .alpha(if (l.ms < 0 && !card && (!sync || i != mark)) .72f else 1f)
                            .clickable {
                                when {
                                    card ->
                                        if (i in selected) selected.remove(i)
                                        else if (selected.size < 3) selected.add(i)
                                    sync -> mark = i
                                    l.ms >= 0 -> p.seek(l.ms + offset)
                                    else -> Unit
                                }
                            }
                            .padding(vertical = 12.dp),
                        fontWeight = FontWeight.Bold,
                        fontSize = 23.sp,
                        color =
                            if (
                                when {
                                    card -> i in selected
                                    sync -> i == mark
                                    else -> i == active
                                }
                            )
                                accent
                            else muted,
                    )
                }
            }
        if (card) {
            Label("Elige 2 o 3 líneas y un formato", true)
            val tint = accent.toArgb()
            Chips(listOf("Historia", "Cuadrada", "Vertical", "Cerrar")) { name ->
                if (name == "Cerrar") {
                    card = false
                    selected.clear()
                } else if (selected.size < 2) a.vm.message("Elige al menos dos líneas")
                else {
                    val words = selected.sorted().map { lines[it].text }
                    a.vm.task {
                        a.app.shareCard(
                            s,
                            words,
                            tint,
                            when (name) {
                                "Historia" -> 1920
                                "Cuadrada" -> 1080
                                else -> 1350
                            },
                        )
                    }
                }
            }
        } else {
            if (sync) {
                val ms = working.getOrNull(mark)?.ms ?: -1L
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton({ p.seek(p.state.value.position - 3000) }) { Text("−3 s") }
                    TextButton(
                        {
                            val (i, line) = undo.removeAt(undo.lastIndex)
                            working = working.toMutableList().also { it[i] = line }
                            mark = i
                        },
                        enabled = undo.isNotEmpty(),
                    ) {
                        Text("Deshacer marca")
                    }
                    for (delta in listOf(-100L, 100L)) TextButton(
                        { changeTime(ms + delta, false) },
                        enabled = ms >= 0,
                    ) {
                        Text(if (delta < 0) "−0,1 s" else "+0,1 s")
                    }
                    FilterChip(volume, { volume = !volume }, { Text("Marcar con volumen") })
                }
                Button(
                    { stamp() },
                    Modifier.fillMaxWidth().height(56.dp),
                    enabled = mark in working.indices,
                ) {
                    Text(
                        if (mark in working.indices)
                            "Marcar línea " + (mark + 1) + " / " + working.size
                        else "Final de la letra"
                    )
                }
            }
            Chips(
                if (editing || sync) listOf("Guardar", "Cancelar")
                else listOf("Editar", "Sincronizar", "−100 ms", "+100 ms", "Compartir", "Exportar")
            ) {
                when (it) {
                    "Editar" -> editing = true
                    "Guardar" -> {
                        val body = if (sync) working.joinToString("\n") { it.lrc() } else raw
                        raw = body
                        a.vm.task { a.app.saveLyrics(Lyrics(s.id, body, true)) }
                        editing = false
                        sync = false
                    }
                    "Cancelar" -> {
                        a.vm.task { raw = a.vm.db.lyrics(s.id)?.body.orEmpty() }
                        editing = false
                        sync = false
                    }
                    "Sincronizar" ->
                        if (lines.isNotEmpty()) {
                            working = lines
                            undo.clear()
                            volume = false
                            mark = lines.indexOfFirst { it.ms < 0 }.coerceAtLeast(0)
                            sync = true
                        }
                    "Compartir" -> card = true
                    "Exportar" -> export = true
                    else -> {
                        val delta = if (it.startsWith("+")) 100 else -100
                        a.vm.update(s.id) { v -> v.copy(offset = v.offset + delta) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconTap(
                if (a.state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                "Pausa o reproducción",
            ) {
                p.toggle()
            }
            Slider(
                a.position.toFloat().coerceIn(0f, s.duration.coerceAtLeast(1).toFloat()),
                { p.seek(it.toLong()) },
                valueRange = 0f..s.duration.coerceAtLeast(1).toFloat(),
            )
        }
    }
}
