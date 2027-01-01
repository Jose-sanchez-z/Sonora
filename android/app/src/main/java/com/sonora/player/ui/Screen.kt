@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
)

package com.sonora.player.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.*
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import com.sonora.player.*
import com.sonora.player.data.*
import com.sonora.player.domain.*
import com.sonora.player.player.*
import com.sonora.player.util.*
import kotlin.math.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

val themes =
    linkedMapOf(
        "spotify" to ("Verde Spotify" to Color(0xFF1ED760)),
        "crimson" to ("Rojo Carmesí" to Color(0xFFFF405C)),
        "violet" to ("Violeta Eléctrico" to Color(0xFFA879FF)),
        "cyan" to ("Cian Oceánico" to Color(0xFF20D6E7)),
        "amber" to ("Ámbar Dorado" to Color(0xFFFFB52E)),
        "auto" to ("Automático" to Color(0xFF1ED760)),
    )
val accent: Color
    @Composable get() = MaterialTheme.colorScheme.primary
val muted = Color(0xffafb3bd)
val panel = Color(0xff1b1d22)
val ink = Color(0xff090a0c)
val round = RoundedCornerShape(18.dp)

class Actions(
    val vm: MusicModel,
    val player: PlaybackService?,
    private val liveState: State<SessionState>,
    val state: SessionState,
    val songs: List<Song>,
    val people: Map<String, Personal>,
    val prefs: Map<String, String>,
    val lists: List<Playlist>,
    val navigate: (String) -> Unit,
    val back: () -> Unit,
    val menu: (Song) -> Unit,
    val request: (Edit) -> Unit,
    val deleteMany: (List<Song>) -> Unit,
    val batch: (Batch) -> Unit,
    val write: (String, suspend () -> String) -> Unit,
    val read: () -> Unit,
    val tree: () -> Unit,
    val snack: SnackbarHostState,
) {
    fun delete(s: Song) = deleteMany(listOf(s))

    val position
        get() = liveState.value.position

    val app
        get() = vm.app

    fun personal(s: Song) = people[s.id] ?: Personal(s.id)

    fun fav(s: Song) {
        vm.update(s.id) { it.copy(favorite = !it.favorite) }
    }
}

@Composable
fun IconTap(icon: ImageVector, label: String, color: Color = Color.White, run: () -> Unit) {
    IconButton(onClick = run) { Icon(icon, label, tint = color) }
}

@Composable
fun Label(text: String, small: Boolean = false, color: Color = if (small) muted else Color.White) {
    Text(
        text,
        color = color,
        fontSize = if (small) 13.sp else 16.sp,
        fontWeight = if (small) FontWeight.Normal else FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Heading(text: String) {
    Text(
        text,
        modifier = Modifier.padding(vertical = 12.dp),
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
fun Chips(values: List<String>, selected: String = "", choose: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        values.forEach { value ->
            val active = selected == value
            Box(
                Modifier.clip(CircleShape)
                    .background(if (active) accent else panel)
                    .clickable { choose(value) }
                    .padding(horizontal = 15.dp, vertical = 10.dp)
            ) {
                Label(value, true, if (active) ink else Color.White)
            }
        }
    }
}

@Composable
fun Cover(s: Song, modifier: Modifier) {
    val c = LocalContext.current
    val file by produceState<java.io.File?>(null, s.uri, s.generation) { value = c.art(s) }
    val tint = Color.hsv((s.album.ifBlank { s.title }.hashCode() and 0xffff) % 360f, .54f, .64f)
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(tint, tint.copy(alpha = .2f)))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.MusicNote,
            null,
            Modifier.fillMaxSize(.42f),
            tint = Color.White.copy(alpha = .8f),
        )
        file?.let {
            AsyncImage(
                it,
                null,
                Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        }
    }
}

@Composable
fun SongRow(
    s: Song,
    active: Boolean,
    modifier: Modifier = Modifier,
    click: () -> Unit,
    more: () -> Unit,
    longClick: () -> Unit = more,
    end: @Composable () -> Unit = { IconTap(Icons.Rounded.MoreVert, "Opciones", muted, more) },
) {
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = click, onLongClick = longClick)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(s, Modifier.size(54.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Label(s.title, color = if (active) accent else Color.White)
            Label(s.artist.ifBlank { s.name }, true)
        }
        Label(s.duration.clock(), true)
        end()
    }
}

@Composable
fun Prompt(title: String, initial: String = "", save: (String) -> Unit, close: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true) },
        confirmButton = {
            TextButton(
                {
                    save(text.trim())
                    close()
                },
                enabled = text.isNotBlank(),
            ) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(close) { Text("Cancelar") } },
    )
}

@Composable
fun SonoraScreen(vm: MusicModel) {
    val app = vm.app
    val all by vm.songs.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val lists by remember { vm.db.playlists() }.collectAsStateWithLifecycle(emptyList())
    val prefs by app.settings.collectAsStateWithLifecycle()
    val bienvenidaVista by
        produceState<Boolean?>(null, app) {
            value =
                app.preferences.data.first()[stringPreferencesKey(CLAVE_BIENVENIDA_VISTA)] == "true"
        }
    var cerrarBienvenidaInicial by rememberSaveable { mutableStateOf(false) }
    val mostrarBienvenidaInicial = bienvenidaVista == false && !cerrarBienvenidaInicial
    val allowed by vm.allowed.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val service by app.playback.collectAsStateWithLifecycle()
    val liveState =
        service?.state?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(SessionState()) }
    // Only the scrubber, progress bars and lyric view need continuous clock updates.
    val state by remember(liveState) { derivedStateOf { liveState.value.copy(position = 0) } }
    val byId = remember(all) { all.associateBy { it.id } }
    val playing = state.nowPlaying(byId)
    val stack = vm.stack
    val page = stack.last()
    val playlistPage = page.startsWith("Playlists · ") || SmartPlaylist.forPage(page) != null
    val back = {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
        Unit
    }
    val go: (String) -> Unit = { if (it != page) stack.add(it) }
    BackHandler(stack.size > 1, onBack = back)
    var menu by remember { mutableStateOf<Song?>(null) }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    var addTo by remember { mutableStateOf<Song?>(null) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(app) { app.messages.collect { launch { snack.showSnackbar(it) } } }
    val request = rememberLauncherForActivityResult(RequestPermission()) { vm.sync() }
    val read = rememberLauncherForActivityResult(OpenDocument()) { it?.let(vm::read) }
    val write = rememberLauncherForActivityResult(CreateDocument("*/*")) { it?.let(vm::write) }
    val tree =
        rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
            if (uri != null)
                vm.task {
                    app.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                    app.set("tree", uri)
                    vm.message("${app.indexLyrics(uri)} letras vinculadas")
                }
        }
    val consent =
        rememberLauncherForActivityResult(StartIntentSenderForResult()) {
            if (it.resultCode == Activity.RESULT_OK) {
                vm.saveEdit()
                back()
            } else {
                vm.pending.value = null
                vm.message("Permiso rechazado. No se modificó el archivo.")
            }
        }
    val batchConsent =
        rememberLauncherForActivityResult(StartIntentSenderForResult()) {
            if (it.resultCode == Activity.RESULT_OK) vm.applyBatch()
            else {
                vm.batch = null
                vm.message("Permiso rechazado. No se modificó el lote.")
            }
        }
    val deleteConsent =
        rememberLauncherForActivityResult(StartIntentSenderForResult()) {
            if (it.resultCode == Activity.RESULT_OK) vm.sync(true)
            else vm.message("Eliminación cancelada")
        }
    val a =
        Actions(
            vm,
            service,
            liveState,
            state,
            all,
            people,
            prefs,
            lists,
            go,
            back,
            { menu = it },
            { edit ->
                vm.pending.value = edit
                runCatching {
                        val pending =
                            MediaStore.createWriteRequest(
                                app.contentResolver,
                                listOf(edit.before.location),
                            )
                        consent.launch(IntentSenderRequest.Builder(pending).build())
                    }
                    .onFailure { vm.message("Archivo sin permiso de escritura") }
            },
            { s ->
                runCatching {
                        deleteConsent.launch(
                            IntentSenderRequest.Builder(
                                    MediaStore.createDeleteRequest(
                                        app.contentResolver,
                                        s.map { it.location }.distinct(),
                                    )
                                )
                                .build()
                        )
                    }
                    .onFailure { vm.message("No se pudo solicitar la eliminación") }
            },
            { request ->
                vm.batch = request
                val uris =
                    request.edits
                        .filter { it.rewrite || it.before.name != it.after.name }
                        .map { it.before.location }
                        .distinct()
                if (uris.isEmpty()) vm.applyBatch()
                else
                    runCatching {
                            val permission =
                                MediaStore.createWriteRequest(app.contentResolver, uris)
                            batchConsent.launch(IntentSenderRequest.Builder(permission).build())
                        }
                        .onFailure {
                            vm.batch = null
                            vm.message("No se pudo pedir permiso. Prueba con menos canciones.")
                        }
            },
            { name, body ->
                vm.export = body
                write.launch(name)
            },
            { read.launch(arrayOf("*/*")) },
            { tree.launch(null) },
            snack,
        )

    val theme = prefs["theme"] ?: "spotify"
    val base = themes[theme]?.second ?: themes.getValue("spotify").second
    val tint by
        produceState(base, theme, playing?.id, playing?.generation) {
            value = base
            if (theme == "auto" && playing != null)
                value =
                    withContext(Dispatchers.IO) {
                        val bitmap =
                            app.art(playing)?.let {
                                android.graphics.BitmapFactory.decodeFile(it.path)
                            } ?: return@withContext base
                        val color =
                            Color(Palette.from(bitmap).generate().getDominantColor(base.toArgb()))
                        if (color.luminance() < .32f) lerp(color, Color.White, .52f) else color
                    }
        }
    val primary by animateColorAsState(tint, label = "Carátula")
    MaterialTheme(
        colorScheme =
            darkColorScheme(
                primary = primary,
                onPrimary = ink,
                background = ink,
                surface = panel,
                onSurface = Color.White,
            )
    ) {
        val tabs =
            mapOf(
                "Inicio" to Icons.Rounded.Home,
                "Buscar" to Icons.Rounded.Search,
                "Biblioteca" to Icons.Rounded.LibraryMusic,
                "Mi Mix" to Icons.Rounded.BarChart,
            )
        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            containerColor = ink,
            bottomBar = {
                val mostrarMini = playing != null && (playlistPage || page in tabs)
                Column(Modifier.navigationBarsPadding().background(ink)) {
                    AnimatedVisibility(
                        visible = mostrarMini,
                        enter =
                            slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it } +
                                fadeIn(tween(220)),
                        exit =
                            slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it } +
                                fadeOut(tween(180)),
                    ) {
                        if (playing != null) {
                            Box(Modifier.padding(vertical = if (playlistPage) 6.dp else 0.dp)) {
                                Mini(a, playing)
                            }
                        }
                    }
                    if (page in tabs) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            tabs.forEach { (name, icon) ->
                                val color = if (page == name) primary else muted
                                Column(
                                    Modifier.weight(1f)
                                        .clickable {
                                            stack.clear()
                                            stack.add(name)
                                        }
                                        .padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(icon, null, tint = color)
                                    Text(name, color = color, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            },
        ) { padding ->
            val opacidadFondo by
                animateFloatAsState(
                    if (page == "Reproductor" || page == "Letras") .29f
                    else if (playlistPage) .17f else .09f,
                    animationSpec = tween(280),
                    label = "Fondo",
                )
            Column(
                Modifier.fillMaxSize()
                    .padding(padding)
                    .background(
                        Brush.verticalGradient(
                            listOf(primary.copy(alpha = opacidadFondo), ink)
                        )
                    )
                    .padding(horizontal = 18.dp)
            ) {
                if (!playlistPage && !mostrarBienvenidaInicial && page != "Bienvenida")
                    Row(
                        Modifier.fillMaxWidth().height(68.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (page !in tabs)
                            IconTap(
                                if (page == "Reproductor") Icons.Rounded.KeyboardArrowDown
                                else Icons.AutoMirrored.Rounded.ArrowBack,
                                "Volver",
                                run = back,
                            )
                        Text(
                            when {
                                page == "Inicio" -> "Sonora"
                                page.startsWith("Tono · ") -> "Tono o alarma"
                                else -> page
                            },
                            Modifier.weight(1f),
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-.8).sp,
                            maxLines = 1,
                        )
                        if (scanning)
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        if (page in tabs)
                            IconTap(Icons.Rounded.Settings, "Ajustes") { go("Ajustes") }
                        else if (playing != null)
                            IconTap(Icons.Rounded.MoreVert, "Opciones") { menu = playing }
                    }
                AnimatedContent(
                    targetState = if (mostrarBienvenidaInicial) "Bienvenida" else page,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        when {
                            targetState == "Reproductor" ->
                                (slideInVertically(tween(320, easing = FastOutSlowInEasing)) {
                                    it / 2
                                } + fadeIn(tween(260))) togetherWith fadeOut(tween(180))
                            initialState == "Reproductor" ->
                                fadeIn(tween(240)) togetherWith
                                    (slideOutVertically(tween(280, easing = FastOutSlowInEasing)) {
                                        it / 2
                                    } + fadeOut(tween(220)))
                            else -> fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        }.using(sizeTransform = null)
                    },
                    label = "Transición pantalla",
                ) { pagina ->
                    when {
                        pagina == "Bienvenida" ->
                            PantallaBienvenida(
                                a = a,
                                permisoConcedido = allowed,
                                pedirPermiso = { request.launch(audioPermission) },
                                alTerminar = {
                                    cerrarBienvenidaInicial = true
                                    if (page == "Bienvenida") back()
                                },
                            )
                        !allowed && pagina != "Ajustes" && CategoriaAjuste.desdePagina(pagina) == null ->
                            Column(
                                Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    null,
                                    Modifier.size(88.dp),
                                    tint = primary,
                                )
                                Heading("Toda tu música, sin conexión")
                                Text(
                                    "Permite que Sonora lea los archivos de audio de este dispositivo.",
                                    color = muted,
                                )
                                Button(
                                    { request.launch(audioPermission) },
                                    Modifier.padding(vertical = 20.dp),
                                ) {
                                    Text("Acceder a mi música")
                                }
                            }
                        pagina == "Organizar" -> OrganizerScreen(a)
                        pagina == "Clasificar canciones" -> ClassifyScreen(a)
                        pagina == "Adivina la canción" -> PantallaAdivinaCancion(a)
                        pagina == "Ajustes" -> PantallaAjustes(a)
                        CategoriaAjuste.desdePagina(pagina) != null ->
                            PantallaCategoriaAjuste(a, CategoriaAjuste.desdePagina(pagina)!!)
                        pagina == "Editar archivo" ->
                            byId[editor]?.let { Editor(a, it) } ?: Text("Archivo no disponible")
                        pagina.startsWith("Tono · ") ->
                            byId[pagina.removePrefix("Tono · ")]?.let {
                                PantallaTonoLlamada(a, it)
                            } ?: Text("Canción no disponible")
                        pagina == "Ecualizador" -> Equalizer(a)
                        pagina == "Botones del reproductor" -> PlayerButtonsScreen(a)
                        pagina == "Despertador" -> AlarmScreen(a)
                        pagina == "Control por voz" -> VoiceScreen(a)
                        pagina == "Modo carro" -> CarModeScreen(a)
                        pagina == "Cola" -> QueueScreen(a, byId)
                        pagina == "Reproductor" -> {
                            when {
                                playing != null -> PlayerScreen(a, playing)
                                service == null ->
                                    Box(
                                        Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                else ->
                                    Column {
                                        Text("No hay una canción activa.")
                                        TextButton(onClick = back) { Text("Volver") }
                                    }
                            }
                        }
                        pagina == "Letras" && playing != null ->
                            key(playing.id) { LyricsScreen(a, playing) }
                        pagina == "Visualizador" && playing != null ->
                            PantallaVisualizador(a, playing)
                        pagina == "Karaoke" && playing != null ->
                            PantallaKaraoke(a, playing)
                        pagina == "Compartir por QR" -> PantallaCompartirQr(a)
                        pagina == "Escanear playlist" -> PantallaEscanearQr(a)
                        else -> LibraryScreen(a, pagina)
                    }
                }
            }
        }
        menu?.let { s ->
            Menu(
                a,
                s,
                { menu = null },
                {
                    editor = s.id
                    go("Editar archivo")
                },
                { addTo = s },
            )
        }
        addTo?.let { s -> AddDialog(a, listOf(s)) { addTo = null } }
        val errorReproduccion by app.errorReproduccion.collectAsStateWithLifecycle()
        errorReproduccion?.let { error ->
            val context = LocalContext.current
            AlertDialog(
                onDismissRequest = { app.errorReproduccion.value = null },
                title = { Text("Error de reproducción") },
                text = {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        Text(error.detalle, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(10.dp))
                        SelectionContainer {
                            Text(
                                error.traza,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton({ app.errorReproduccion.value = null }) { Text("Cerrar") }
                },
                dismissButton = {
                    TextButton({
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText("Error de reproducción", error.traza)
                        )
                    }) {
                        Text("Copiar traza")
                    }
                },
            )
        }
        val progress by vm.progress.collectAsStateWithLifecycle()
        val report by vm.report.collectAsStateWithLifecycle()
        progress?.let {
            AlertDialog(
                onDismissRequest = {},
                title = { Text(it) },
                text = { LinearProgressIndicator() },
                confirmButton = {},
            )
        }
        report?.let { result ->
            AlertDialog(
                onDismissRequest = { vm.report.value = null },
                title = {
                    Text("Aplicadas · " + result.count + "   Omitidas · " + result.errors.size)
                },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        result.errors.forEach { Text(it) }
                    }
                },
                confirmButton = { TextButton({ vm.report.value = null }) { Text("Cerrar") } },
            )
        }
        val plan by vm.preview.collectAsStateWithLifecycle()
        plan?.let { p ->
            AlertDialog(
                onDismissRequest = { vm.preview.value = null },
                title = { Text("Revisar importación") },
                text = {
                    Text(
                        "${p.people.size} pistas vinculadas · ${p.lists.size} listas · ${p.missing} sin vincular. Se reemplazarán los ajustes y datos personales incluidos. Las listas existentes se conservan."
                    )
                },
                confirmButton = {
                    TextButton({
                        vm.preview.value = null
                        vm.restore(p)
                    }) {
                        Text("Importar")
                    }
                },
                dismissButton = { TextButton({ vm.preview.value = null }) { Text("Cancelar") } },
            )
        }
    }
}
