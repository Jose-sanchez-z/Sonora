@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
)

package com.sonora.player.ui

import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.player.*
import com.sonora.player.data.*
import com.sonora.player.domain.*
import com.sonora.player.player.*
import com.sonora.player.util.*
import kotlin.math.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@Composable
fun Menu(a: Actions, s: Song, close: () -> Unit, edit: () -> Unit, add: () -> Unit) {
    val p = a.personal(s)
    val colorTarjeta = accent.toArgb()
    var mood by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = close, containerColor = panel) {
        Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
            Label(s.title)
            Label(s.name, true)
            val options =
                linkedMapOf<String, () -> Unit>(
                    "Reproducir siguiente" to { a.player?.add(s, true) },
                    "Añadir a la cola" to { a.player?.add(s, false) },
                    (if (p.favorite) "Quitar de favoritos" else "Marcar favorita") to { a.fav(s) },
                    "Compartir tarjeta" to {
                        a.vm.task { a.app.compartirSonandoAhora(s, colorTarjeta) }
                    },
                    "Añadir a playlist" to add,
                    "Crear tono o alarma" to { a.navigate("Tono · ${s.id}") },
                    "Editar archivo" to edit,
                    "Ver artista" to { a.navigate("Artistas · " + s.artist) },
                    "Ver álbum" to { a.navigate("Álbumes · " + s.album) },
                    (if (p.hidden) "Mostrar" else "Ocultar sin borrar") to
                        {
                            a.vm.update(s.id) { it.copy(hidden = !it.hidden) }
                        },
                    "Eliminar del dispositivo" to { a.delete(s) },
                )
            TextButton({ mood = true }) {
                Text("Etiquetas · ${p.moods.ifBlank { "Gym, Camino, Noche…" }}")
            }
            options.forEach { (name, action) ->
                Text(
                    name,
                    Modifier.fillMaxWidth()
                        .clickable {
                            close()
                            action()
                        }
                        .padding(vertical = 13.dp),
                    color = if (name.startsWith("Eliminar")) Color(0xffff7676) else Color.White,
                )
            }
        }
    }
    if (mood)
        Prompt(
            "Etiquetas separadas por coma",
            p.moods,
            { v -> a.vm.update(s.id) { it.copy(moods = v) } },
        ) {
            mood = false
            close()
        }
}

@Composable
fun AddDialog(a: Actions, songs: List<Song>, close: () -> Unit) {
    var create by remember { mutableStateOf(false) }
    fun save(name: String) {
        val ids = a.lists.find { it.name == name }?.ids().orEmpty()
        a.vm.task { a.vm.db.save(playlist(name, ids + songs.map { it.id })) }
        close()
    }
    if (create) Prompt("Nueva playlist", "", ::save, close)
    else
        AlertDialog(
            onDismissRequest = close,
            title = { Text("Añadir a playlist") },
            text = {
                LazyColumn {
                    items(a.lists) { list -> TextButton({ save(list.name) }) { Text(list.name) } }
                }
            },
            confirmButton = { TextButton({ create = true }) { Text("Crear playlist") } },
        )
}

@Composable
private fun SongsHeader(
    a: Actions,
    rows: List<Song>,
    sort: HomeSort,
    selecting: Boolean,
    homeQueue: Boolean,
) {
    val canPlay = rows.isNotEmpty() && a.player != null
    val pause = homeQueue && a.state.playing
    var expanded by remember { mutableStateOf(false) }
    fun select(value: HomeSort) {
        expanded = false
        a.app.set(HomeSort.KEY, value.encode())
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 300.dp * LocalDensity.current.fontScale
        Row(
            Modifier.fillMaxWidth().padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Canciones",
                Modifier.weight(1f),
                fontSize = if (compact) 18.sp else 21.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!selecting) {
                IconButton(
                    onClick = {
                        if (homeQueue) a.player?.toggle() else a.player?.start(rows, 0, "Inicio")
                    },
                    enabled = canPlay,
                ) {
                    Box(
                        Modifier.size(36.dp)
                            .background(if (canPlay) accent else panel, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (pause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (pause) "Pausar"
                            else if (homeQueue) "Reanudar" else "Reproducir todo",
                            tint = if (canPlay) ink else muted,
                        )
                    }
                }
                IconButton(
                    onClick = { a.player?.start(rows, 0, "Inicio", random = true) },
                    enabled = canPlay,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = accent),
                ) {
                    Icon(Icons.Rounded.Shuffle, "Reproducir todo en aleatorio")
                }
            }
            Box {
                TextButton(
                    { expanded = true },
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp),
                ) {
                    Icon(
                        if (sort.descending) Icons.Rounded.ArrowDownward
                        else Icons.Rounded.ArrowUpward,
                        "Ordenar por " +
                            sort.field.label +
                            if (sort.descending) " descendente" else " ascendente",
                        Modifier.size(18.dp),
                    )
                    if (!compact) {
                        Spacer(Modifier.width(4.dp))
                        Text(if (sort.field == SongField.ADDED) "Fecha" else sort.field.label)
                    }
                }
                DropdownMenu(expanded, { expanded = false }, containerColor = panel) {
                    SongField.entries.forEach { field ->
                        DropdownMenuItem(
                            text = { Text(field.label) },
                            onClick = {
                                select(if (field == sort.field) sort else HomeSort(field))
                            },
                            leadingIcon = { RadioButton(field == sort.field, onClick = null) },
                        )
                    }
                    HorizontalDivider()
                    val date = sort.field == SongField.ADDED
                    listOf(false, true).forEach { down ->
                        val direction = if (down) "Descendente ↓" else "Ascendente ↑"
                        val detail =
                            if (date) {
                                if (down) "Recientes primero" else "Antiguas primero"
                            } else if (down) "Z–A" else "A–Z"
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(direction)
                                    Label(detail, true)
                                }
                            },
                            onClick = { select(sort.copy(descending = down)) },
                            leadingIcon = { RadioButton(down == sort.descending, onClick = null) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TarjetaBiblioteca(
    icono: ImageVector,
    texto: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .clip(round)
            .background(panel)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            texto,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OrdenBiblioteca(orden: String, cambiar: (String) -> Unit) {
    val opciones = listOf("Título", "Artista", "Fecha", "Duración", "Reproducciones")
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { expanded = true },
            contentPadding = PaddingValues(horizontal = 4.dp),
            modifier = Modifier.defaultMinSize(minWidth = 48.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
        ) {
            Icon(
                Icons.Rounded.ArrowDownward,
                "Ordenar por $orden",
                Modifier.size(18.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(orden)
        }
        DropdownMenu(expanded, { expanded = false }, containerColor = panel) {
            opciones.forEach { opcion ->
                DropdownMenuItem(
                    text = { Text(opcion) },
                    onClick = {
                        expanded = false
                        cambiar(opcion)
                    },
                    leadingIcon = { RadioButton(opcion == orden, onClick = null) },
                )
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    a: Actions,
    s: Song,
    selecting: Boolean,
    checked: Boolean,
    toggle: () -> Unit,
) {
    SongRow(
        s,
        a.state.current?.song == s.id,
        click = { if (selecting) toggle() else a.player?.playSearchResult(s) },
        more = { a.menu(s) },
        longClick = toggle,
    ) {
        if (selecting) Checkbox(checked, { toggle() })
        else IconTap(Icons.Rounded.MoreVert, "Opciones", muted) { a.menu(s) }
    }
}

@Composable
fun LibraryScreen(a: Actions, page: String) {
    val vm = a.vm
    val query by vm.query.collectAsStateWithLifecycle()
    val lyrics by remember { vm.db.lyricBodies() }.collectAsStateWithLifecycle(emptyList())
    val lyricsById = remember(lyrics) { lyrics.associate { it.id to it.body } }
    val lyricIds = remember(lyrics) { lyrics.map { it.id } }
    val withLyrics = remember(lyricIds) { lyricIds.toSet() }
    val scope = rememberCoroutineScope()
    val groups = listOf("Canciones", "Playlists", "Carpetas", "Álbumes", "Artistas", "Etiquetas")
    val smart = SmartPlaylist.forPage(page)
    var category by vm.category
    val homeSort = remember(a.prefs[HomeSort.KEY]) { HomeSort.decode(a.prefs[HomeSort.KEY]) }
    var sort by rememberSaveable { mutableStateOf("Título") }
    var filter by rememberSaveable(page) { mutableStateOf("Todas") }
    var create by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val type = page.substringBefore(" · ")
    val detail = page.substringAfter(" · ", "")
    val list = a.lists.find { type == "Playlists" && it.name == detail }
    val playlistTitle = smart?.title ?: list?.name
    val visible =
        remember(a.songs, a.people, a.prefs) { a.songs.visibles(a.people, a.prefs) }
    val searchCatalog = remember(visible, lyricsById) { buildSearchCatalog(visible, lyricsById) }
    val search =
        remember(searchCatalog, query, filter, withLyrics, a.people) {
            if (query.isBlank()) SongSearchResults(emptyList(), emptyList())
            else {
                fun keep(song: Song) =
                    when (filter) {
                        "Con letra" -> song.id in withLyrics
                        "Sin letra" -> song.id !in withLyrics
                        "Favoritas" -> a.people[song.id]?.favorite == true
                        else -> true
                    }
                val raw = searchCatalog.search(query)
                SongSearchResults(raw.metadata.filter(::keep), raw.lyrics.filter(::keep))
            }
        }
    var playlistOrder by rememberSaveable(page) { mutableStateOf(PlaylistOrder.MANUAL) }
    var rename by rememberSaveable(page) { mutableStateOf(false) }
    var coverTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var smartTarget by rememberSaveable { mutableStateOf<SmartPlaylist?>(null) }
    val coverPicker =
        rememberLauncherForActivityResult(OpenDocument()) { uri ->
            val target = coverTarget
            val group = smartTarget
            coverTarget = null
            smartTarget = null
            if (uri != null && target != null)
                vm.task {
                    val jpeg =
                        try {
                            a.app.readPlaylistCover(uri)
                        } catch (_: java.io.IOException) {
                            error("No se pudo leer la imagen. Prueba con otra carátula.")
                        }
                    if (group == null) vm.db.save(PlaylistCover(target, jpeg))
                    else vm.db.save(SmartCover(group.name, jpeg))
                }
        }
    fun pickCover() {
        coverTarget = playlistTitle
        smartTarget = smart
        coverPicker.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
    }
    val playlistSongs =
        remember(visible, a.lists, category, type, detail) {
            if (type == "Playlists" || category == "Playlists" && type == "Biblioteca") {
                val map = visible.associateBy { it.id }
                a.lists
                    .filter { type == "Biblioteca" || it.name == detail }
                    .associate { it.name to it.ids().mapNotNull(map::get) }
            } else emptyMap()
        }
    val tracks =
        remember(smart, visible, a.songs, a.people, lyricIds, playlistSongs, detail) {
            smart?.tracks(visible, a.songs, a.people, lyricIds) ?: playlistSongs[detail].orEmpty()
        }
    val grouped =
        remember(visible, category, a.lists) {
            when (category) {
                "Playlists" -> a.lists.associate { it.name to it.ids().size }
                "Carpetas" -> visible.groupingBy { it.folder }.eachCount()
                "Álbumes" -> visible.groupingBy { it.album }.eachCount()
                "Artistas" -> visible.groupingBy { it.artist }.eachCount()
                "Etiquetas" -> visible.contarEtiquetas(a.people).toMap()
                else -> emptyMap()
            }.toSortedMap()
        }
    var exact by remember { mutableStateOf<Set<String>?>(null) }
    val rows =
        remember(
            visible,
            a.people,
            page,
            sort,
            homeSort,
            playlistOrder,
            tracks,
            search,
            query,
            list,
            lyricIds,
            exact,
        ) {
            if (playlistTitle != null) return@remember playlistOrder.sort?.sorted(tracks) ?: tracks
            val ordered =
                when (sort) {
                    "Duración" -> visible.sortedByDescending { it.duration }
                    "Fecha" -> visible.sortedByDescending { it.added }
                    "Artista" -> visible.sortedBy { it.artist }
                    "Reproducciones" -> visible.sortedByDescending { a.personal(it).plays }
                    else -> visible
                }
            when (type) {
                "Inicio" -> homeSort.sorted(visible)
                "Buscar" -> search.metadata + search.lyrics
                "Mi Mix" -> SmartPlaylist.MOST_PLAYED.tracks(visible, a.songs, a.people, lyricIds)
                "Playlists" -> emptyList()
                "Carpetas" -> ordered.filter { it.folder == detail }
                "Álbumes" -> ordered.filter { it.album == detail }
                "Artistas" -> ordered.filter { it.artist == detail }
                "Etiquetas" -> ordered.conEtiqueta(detail, a.people)
                "Duplicados" ->
                    if (exact != null) ordered.filter { it.id in exact!! }
                    else
                        visible
                            .groupBy { it.title.lowercase() to it.artist.lowercase() }
                            .values
                            .filter { it.size > 1 }
                            .flatten()
                else -> ordered
            }
        }
    val homeQueue =
        page == "Inicio" &&
            remember(a.state.entries, a.state.current, rows) { a.state.matchesHome(rows) }
    var missing by remember(page) { mutableStateOf<List<Song>?>(null) }
    missing?.let { MissingLyrics(a, it) { missing = null } }
    val groupedPage = page == "Biblioteca" && category != "Canciones"
    val scroll = rememberLazyListState()
    LaunchedEffect(page, category) { scroll.scrollToItem(0) }
    var selection by rememberSaveable(page, category) { mutableStateOf<List<String>?>(null) }
    val selecting = selection != null
    val ids = remember(selection) { selection.orEmpty().toSet() }
    val selected = remember(rows, ids) { rows.filter { it.id in ids }.distinctBy { it.id } }
    fun toggle(song: Song) {
        selection = if (song.id in ids) (ids - song.id).toList() else (ids + song.id).toList()
    }
    BackHandler(selecting) { selection = null }
    Column(Modifier.fillMaxSize()) {
        if ((type == "Playlists" || smart != null) && !selecting) {
            if (playlistTitle != null)
                PlaylistToolbar(
                    a,
                    playlistTitle,
                    smart,
                    rows,
                    playlistOrder,
                    { order ->
                        playlistOrder = order
                        scope.launch { scroll.scrollToItem(0) }
                    },
                    { rename = true },
                    ::pickCover,
                    {
                        vm.playlistQr.value =
                            PlaylistQrCompartida(playlistTitle, rows.aCancionesQr())
                        a.navigate("Compartir por QR")
                    },
                    { confirm = true },
                    { selection = emptyList() },
                )
            else TextButton(onClick = a.back) { Text("Volver a la biblioteca") }
        }
        if (selecting)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Label("✓ " + selected.size, color = accent)
                Spacer(Modifier.weight(1f))
                val all = rows.all { it.id in ids }
                TextButton({
                    selection = if (all) emptyList() else rows.map { it.id }.distinct()
                }) {
                    Text(if (all) "Deseleccionar" else "Seleccionar todas")
                }
                TextButton({ selection = null }) { Text("Cancelar") }
            }
        LazyColumn(
            state = scroll,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 26.dp),
        ) {
            if (page == "Buscar")
                item {
                    OutlinedTextField(
                        query,
                        { vm.query.value = it },
                        Modifier.fillMaxWidth(),
                        shape = round,
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = muted) },
                        placeholder = { Text("Canciones, artistas, letras…") },
                        singleLine = true,
                    )
                }
            if (page == "Buscar" && query.isNotBlank())
                item {
                    Spacer(Modifier.height(10.dp))
                    Chips(listOf("Todas", "Con letra", "Sin letra", "Favoritas"), filter) {
                        filter = it
                        selection = null
                    }
                }
            if (page == "Biblioteca")
                item {
                    Chips(groups, category) { category = it }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TarjetaBiblioteca(
                            Icons.Rounded.QueueMusic,
                            "Clasificar canciones",
                            Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            a.navigate("Clasificar canciones")
                        }
                        TarjetaBiblioteca(
                            Icons.Rounded.MusicNote,
                            "Adivina la canción",
                            Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            a.navigate("Adivina la canción")
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            if (playlistTitle != null && !selecting)
                item {
                    PlaylistHeader(
                        a,
                        playlistTitle,
                        smart,
                        tracks,
                        rows,
                        { rename = true },
                        ::pickCover,
                    )
                }
            if (page == "Mi Mix") item { Summary(a) }
            if (page == "Inicio" || page == "Mi Mix")
                item {
                    val recent =
                        remember(visible) {
                            visible.sortedByDescending { a.personal(it).last }.take(10)
                        }
                    if (recent.isNotEmpty() && page == "Inicio") {
                        Heading(
                            if (a.personal(recent.first()).last > 0) "Vuelve a escuchar"
                            else "Tu colección"
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(recent) { s ->
                                Column(
                                    Modifier.width(142.dp)
                                        .combinedClickable(
                                            onLongClick = { toggle(s) },
                                            onClick = {
                                                if (selecting) toggle(s)
                                                else
                                                    a.player?.start(rows, rows.indexOf(s), "Inicio")
                                            },
                                        )
                                ) {
                                    Cover(s, Modifier.size(142.dp))
                                    Spacer(Modifier.height(6.dp))
                                    Label(s.title)
                                    Label(s.artist, true)
                                }
                            }
                        }
                    }
                    Heading("Hecho para ti")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val groups = SmartPlaylist.entries.map { it.title }
                        (if (page == "Inicio") groups.take(4) else groups + "Duplicados").forEach {
                            name ->
                            Row(
                                Modifier.clip(round)
                                    .background(panel)
                                    .clickable { a.navigate(name) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (name == "Favoritas") Icons.Rounded.Favorite
                                    else Icons.Rounded.GraphicEq,
                                    null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Label(name, true, Color.White)
                            }
                        }
                    }
                    if (page == "Inicio") SeccionRecuerdos(a, visible, mostrarSiVacio = false)
                    if (page == "Mi Mix") {
                        SeccionRecuerdos(a, visible, mostrarSiVacio = true)
                        SeccionMezclaRitmo(a, visible)
                        MezclaEstadoAnimo(a, visible)
                        SeccionResumenMensual(a)
                        SeccionLogros(a)
                    }
                    if (page == "Inicio") SongsHeader(a, rows, homeSort, selecting, homeQueue)
                    else Heading("Tu top")
                }
            if (
                page == "Inicio" &&
                    !selecting &&
                    !homeQueue &&
                    (a.state.entries.isEmpty() || !a.state.playing && a.state.current != null)
            )
                item {
                    TextButton({ a.player?.resumeSession() }, enabled = a.player != null) {
                        Text("Reanudar última sesión")
                    }
                }
            if (
                !selecting &&
                    rows.isNotEmpty() &&
                    type in listOf("Álbumes", "Artistas", "Carpetas", "Etiquetas")
            )
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton({ a.player?.start(rows, 0, page) }) {
                            Text("Reproducir todo")
                        }
                        OutlinedButton({ a.player?.start(rows, 0, page, random = true) }) {
                            Text("Aleatorio")
                        }
                    }
                }
            if (groupedPage) {
                if (category == "Playlists")
                    item {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton({ create = true }) { Text("+ Nueva playlist") }
                            Spacer(Modifier.weight(1f))
                            TextButton({ a.navigate("Escanear playlist") }) { Text("Escanear QR") }
                        }
                    }
                items(grouped.keys.toList(), key = { "group:$category:$it" }) { key ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { a.navigate("$category · $key") }
                            .padding(vertical = if (category == "Playlists") 8.dp else 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (category == "Playlists")
                            PlaylistArt(
                                a,
                                key,
                                playlistSongs[key].orEmpty(),
                                Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)),
                            )
                        else Icon(Icons.Rounded.LibraryMusic, null, tint = accent)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Label(key.ifBlank { "Sin identificar" })
                        }
                        Label(grouped[key].toString(), true)
                    }
                }
            } else {
                if (page == "Duplicados")
                    item {
                        Text(
                            if (exact == null) "Posibles coincidencias por título y artista"
                            else "Archivos idénticos verificados por SHA-256"
                        )
                        TextButton({
                            scope.launch {
                                vm.message("Comparando archivos…")
                                exact =
                                    withContext(Dispatchers.IO) {
                                        visible
                                            .groupBy { it.size }
                                            .values
                                            .filter { it.size > 1 }
                                            .flatMap { sameSize ->
                                                sameSize
                                                    .groupBy {
                                                        runCatching {
                                                                a.app.contentResolver
                                                                    .openInputStream(it.location)
                                                                    ?.digest()
                                                            }
                                                            .getOrNull()
                                                    }
                                                    .filter { it.key != null && it.value.size > 1 }
                                                    .values
                                                    .flatten()
                                                    .map { it.id }
                                            }
                                            .toSet()
                                    }
                            }
                        }) {
                            Text("Verificar contenido exacto")
                        }
                    }
                if (page == "Biblioteca")
                    item {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            OrdenBiblioteca(sort) { sort = it }
                        }
                    }
                if (type == "Buscar") {
                    if (rows.isEmpty())
                        item {
                            Column(
                                Modifier.fillMaxWidth()
                                    .fillParentMaxHeight(0.7f)
                                    .padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Search,
                                    null,
                                    Modifier.size(56.dp),
                                    tint = muted,
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    if (query.isBlank()) "Busca en la música y en las letras locales"
                                    else "No se encontraron canciones. Prueba con otras palabras.",
                                    color = muted,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    else {
                        items(search.metadata, key = { "search:${it.id}" }) { s ->
                            SearchResultRow(a, s, selecting, s.id in ids, { toggle(s) })
                        }
                        if (search.lyrics.isNotEmpty()) {
                            item { Heading("En la letra") }
                            items(search.lyrics, key = { "lyrics:${it.id}" }) { s ->
                                SearchResultRow(a, s, selecting, s.id in ids, { toggle(s) })
                            }
                        }
                    }
                } else {
                    if (page == "Sin letra" && rows.isNotEmpty())
                        item { TextButton({ missing = rows }) { Text("Buscar faltantes") } }
                    if (rows.isEmpty())
                        item {
                            Text(
                                if (list != null && list.ids().isEmpty())
                                    "Usa «Añadir a playlist» en el menú de una canción para empezar."
                                else "No hay canciones aquí. Revisa los filtros en Ajustes.",
                                Modifier.padding(vertical = 24.dp),
                                color = muted,
                            )
                        }
                    itemsIndexed(rows) { i, s ->
                        Column {
                            SongRow(
                                s,
                                a.state.current?.song == s.id,
                                click = {
                                    if (selecting) toggle(s) else a.player?.start(rows, i, page)
                                },
                                more = { a.menu(s) },
                                longClick = { toggle(s) },
                            ) {
                                if (selecting) Checkbox(s.id in ids, { toggle(s) })
                                else if (list != null)
                                    PlaylistSongMenu(a, list, rows, i, playlistOrder)
                                else IconTap(Icons.Rounded.MoreVert, "Opciones", muted) { a.menu(s) }
                            }
                            if (page == "Duplicados")
                                Text(
                                    s.folder + s.name + " · " + s.size / 1024 + " KB",
                                    color = muted,
                                    fontSize = 12.sp,
                                )
                        }
                    }
                }
            }
        }
        if (selecting)
            SelectionActions(a, selected, page.takeIf { playlistTitle != null }) {
                selection = null
            }
    }
    if (create)
        Prompt(
            "Nueva playlist",
            "",
            { name ->
                if (a.lists.none { it.name == name })
                    vm.task { vm.db.save(playlist(name, emptyList())) }
                else vm.message("Esa lista ya existe")
            },
        ) {
            create = false
        }
    if (rename && list != null)
        Prompt(
            "Renombrar playlist",
            list.name,
            { next ->
                if (next != list.name)
                    vm.task {
                        if (vm.db.renamePlaylist(list.name, next) == 0)
                            vm.message("Ya existe una playlist con ese nombre.")
                        else
                            withContext(Dispatchers.Main) {
                                val pos = vm.stack.indexOfLast { it == page }
                                if (pos >= 0) vm.stack[pos] = "Playlists · $next"
                            }
                    }
            },
        ) {
            rename = false
        }
    if (confirm && list != null)
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("¿Eliminar esta lista?") },
            confirmButton = {
                TextButton({
                    vm.task { vm.db.delete(list) }
                    confirm = false
                    a.back()
                }) {
                    Text("Eliminar")
                }
            },
        )
}

@Composable
private fun MezclaEstadoAnimo(a: Actions, visible: List<Song>) {
    val etiquetas = remember(visible, a.people) { visible.contarEtiquetas(a.people) }
    Heading("Mezcla por estado de ánimo")
    if (etiquetas.isEmpty()) {
        Text(
            "Añade etiquetas desde el menú de una canción (Gym, Camino, Noche…) para crear mezclas.",
            color = muted,
            fontSize = 13.sp,
        )
        return
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        etiquetas.forEach { (nombre, cantidad) ->
            Row(
                Modifier.clip(round)
                    .background(panel)
                    .clickable {
                        val canciones = visible.conEtiqueta(nombre, a.people)
                        if (canciones.isNotEmpty()) {
                            a.player?.start(canciones, 0, "Etiquetas · $nombre", random = true)
                            a.navigate("Reproductor")
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Shuffle, null, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Label("$nombre · $cantidad", true, Color.White)
            }
        }
    }
}

@Composable
private fun SeccionRecuerdos(a: Actions, visible: List<Song>, mostrarSiVacio: Boolean) {
    val (desde, hasta) = remember { rangoHaceUnAno() }
    val historial by
        remember(desde, hasta) { a.vm.db.historialEntre(desde, hasta).flowOn(Dispatchers.Default) }
            .collectAsStateWithLifecycle(emptyList())
    val recuerdos = remember(historial, visible) { cancionesDeRecuerdos(historial, visible) }
    if (recuerdos.isEmpty() && !mostrarSiVacio) return
    Heading("Hace un año escuchabas…")
    if (recuerdos.isEmpty()) {
        Text(
            "Cuando tengas escuchas de hace un año aparecerán tus recuerdos aquí.",
            color = muted,
            fontSize = 13.sp,
        )
        return
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        itemsIndexed(recuerdos, key = { _, s -> "recuerdo:${s.id}" }) { indice, s ->
            Column(
                Modifier.width(136.dp).clickable {
                    a.player?.start(recuerdos, indice, "Recuerdos")
                }
            ) {
                Cover(s, Modifier.size(136.dp))
                Spacer(Modifier.height(6.dp))
                Label(s.title)
                Label(s.artist, true)
            }
        }
    }
}

@Composable
private fun SeccionResumenMensual(a: Actions) {
    val mesActual = remember { java.time.YearMonth.now() }
    var mesSeleccionado by remember { mutableStateOf(mesActual) }
    val (desde, hasta) = remember(mesSeleccionado) { rangoMes(mesSeleccionado) }
    val historial by
        remember(desde, hasta) { a.vm.db.historialEntre(desde, hasta).flowOn(Dispatchers.Default) }
            .collectAsStateWithLifecycle(emptyList())
    val porId = remember(a.songs) { a.songs.associateBy { it.id } }
    val resumen =
        remember(mesSeleccionado, historial, porId) {
            calcularResumenMensual(mesSeleccionado, historial, porId)
        }
    val colorTarjeta = accent.toArgb()
    Heading("Resumen mensual")
    Column(
        Modifier.fillMaxWidth()
            .clip(round)
            .background(panel)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconTap(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Mes anterior") {
                mesSeleccionado = mesSeleccionado.minusMonths(1)
            }
            Label(resumen.tituloMes)
            IconButton(
                onClick = { mesSeleccionado = mesSeleccionado.plusMonths(1) },
                enabled = mesSeleccionado.isBefore(mesActual),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    "Mes siguiente",
                    tint = if (mesSeleccionado.isBefore(mesActual)) Color.White else muted.copy(alpha = 0.35f),
                )
            }
        }
        if (resumen.tiempoMs <= 0L) {
            Text(
                "Aún no hay escuchas registradas en este mes.",
                color = muted,
                fontSize = 13.sp,
            )
        } else {
            val horas = resumen.tiempoMs / 3_600_000L
            val minutos = (resumen.tiempoMs / 60_000L) % 60L
            Text(
                "$horas h $minutos min",
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                color = accent,
            )
            Label("${resumen.cancionesDistintas} canciones escuchadas", true)
            resumen.topCancion?.let { Label("Top canción · ${it.title}") }
            resumen.topArtista?.let { Label("Top artista · $it", true) }
            resumen.topAlbum?.let { Label("Top álbum · $it", true) }
            resumen.topGenero?.let { Label("Top género · $it", true) }
            Spacer(Modifier.height(4.dp))
            FilledTonalButton(
                onClick = { a.vm.task { a.app.compartirResumenMensual(resumen, colorTarjeta) } },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Compartir resumen")
            }
        }
    }
}

@Composable
private fun SeccionLogros(a: Actions) {
    val historial by
        remember { a.vm.db.history(0L).flowOn(Dispatchers.Default) }
            .collectAsStateWithLifecycle(emptyList())
    val logros =
        remember(a.people, historial) { calcularLogros(a.people.values, historial) }
    val conseguidos = logros.count { it.logrado }
    val rachaHoy = remember(historial) { rachaActualDias(historial) }
    Heading("Logros personales · $conseguidos/${logros.size}")
    if (rachaHoy > 0) Label("Racha actual: $rachaHoy ${if (rachaHoy == 1) "día" else "días"}", true)
    Spacer(Modifier.height(6.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        logros.forEach { logro ->
            val progreso = (logro.actual.toFloat() / logro.meta.coerceAtLeast(1)).coerceIn(0f, 1f)
            Row(
                Modifier.fillMaxWidth()
                    .clip(round)
                    .background(if (logro.logrado) accent.copy(alpha = 0.16f) else panel)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (logro.logrado) Icons.Rounded.CheckCircle else Icons.Rounded.Star,
                    null,
                    tint = if (logro.logrado) accent else muted,
                    modifier = Modifier.size(24.dp),
                )
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Label(logro.titulo, color = if (logro.logrado) Color.White else muted)
                    Label(logro.detalle, true)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progreso },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        color = if (logro.logrado) accent else muted,
                        trackColor = Color.White.copy(alpha = 0.12f),
                    )
                }
                Label("${logro.actual.coerceAtMost(logro.meta)}/${logro.meta}", true)
            }
        }
    }
}

@Composable
fun Summary(a: Actions) {
    var days by remember { mutableIntStateOf(7) }
    Chips(listOf("7 días", "30 días", "365 días"), "$days días") {
        days = it.substringBefore(' ').toInt()
    }
    val history by
        remember(days) { a.vm.db.history(System.currentTimeMillis() - days * 86400000L) }
            .collectAsStateWithLifecycle(emptyList())
    val map = remember(a.songs) { a.songs.associateBy { it.id } }
    val listened = history.sumOf { it.ms }
    Column(
        Modifier.padding(vertical = 14.dp)
            .fillMaxWidth()
            .clip(round)
            .background(accent.copy(alpha = .15f))
            .padding(18.dp)
    ) {
        Text(
            "${listened/3600000} h ${listened/60000%60} min",
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            color = accent,
        )
        Label("Tiempo escuchado · ${history.map {it.song}.distinct().size} canciones", true)
        Label("${a.people.values.sumOf {it.plays}} reproducciones en total", true)
        val daysOfWeek =
            history.groupBy {
                java.time.Instant.ofEpochMilli(it.time)
                    .atZone(java.time.ZoneId.systemDefault())
                    .dayOfWeek
                    .value
            }
        val values = (1..7).map { daysOfWeek[it].orEmpty().sumOf { it.ms } }
        Row(Modifier.height(96.dp), verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { i, v ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.width(18.dp)
                            .height((3 + 60f * v / (values.max().coerceAtLeast(1))).dp)
                            .background(accent, round)
                    )
                    Label("LMXJVSD"[i].toString(), true)
                }
            }
        }
        for ((title, field) in
            listOf("Artista" to Song::artist, "Álbum" to Song::album, "Género" to Song::genre)) {
            val top =
                history
                    .groupBy { map[it.song]?.let(field)?.ifBlank { null } }
                    .filterKeys { it != null }
                    .maxByOrNull { it.value.sumOf { l -> l.ms } }
                    ?.key
            if (top != null) Label("$title · $top")
        }
    }
}
