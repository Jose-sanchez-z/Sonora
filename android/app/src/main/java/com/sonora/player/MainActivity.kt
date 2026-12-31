package com.sonora.player

import android.content.ComponentName
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.*
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.sonora.player.data.*
import com.sonora.player.domain.BPM_MAXIMO
import com.sonora.player.domain.BPM_MINIMO
import com.sonora.player.domain.normalizarBpm
import com.sonora.player.player.*
import com.sonora.player.ui.SonoraScreen
import com.sonora.player.util.calcularBpm
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class MainActivity : ComponentActivity() {
    companion object {
        const val OPEN_PLAYER = "com.sonora.player.OPEN_PLAYER"
        const val PLAY_SHUFFLE = "com.sonora.player.ACTION_SHUFFLE"
        const val OPEN_FAVORITES = "com.sonora.player.ACTION_FAVORITES"
    }

    private val vm by viewModels<MusicModel>()
    private var controller: ListenableFuture<MediaController>? = null

    private fun connect() {
        if (isDestroyed || isFinishing) return
        controller?.let {
            if (!it.isDone || runCatching { it.get().isConnected }.getOrDefault(false)) return
            MediaController.releaseFuture(it)
        }
        val connection =
            MediaController.Builder(
                    this,
                    SessionToken(this, ComponentName(this, PlaybackService::class.java)),
                )
                .buildAsync()
        controller = connection
        connection.addListener(
            {
                if (controller === connection && runCatching { connection.get() }.isFailure) {
                    vm.message("No se pudo abrir la sesión de audio")
                }
            },
            mainExecutor,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
        )
        // A restored Activity may have saved state but a fresh ViewModel after process death.
        if (!vm.initialIntentHandled) {
            vm.initialIntentHandled = true
            handleIntent(intent)
        }
        setContent { SonoraScreen(vm) }
        window.decorView.doOnPreDraw { view -> view.post { connect() } }
    }

    private fun volumeKey(code: Int) =
        code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val mark = vm.volumeMarker
        if (mark != null && volumeKey(keyCode)) {
            if (event.repeatCount == 0) mark()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (vm.volumeMarker != null && volumeKey(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        connect()
    }

    private fun handleIntent(intent: Intent) {
        when (intent.action) {
            OPEN_PLAYER ->
                if (vm.stack.last() != "Reproductor") vm.stack.add("Reproductor")
            OPEN_FAVORITES ->
                if (vm.stack.last() != SmartPlaylist.FAVORITES.title) {
                    vm.stack.add(SmartPlaylist.FAVORITES.title)
                }
            PLAY_SHUFFLE -> vm.iniciarAleatorioDesdeAcceso()
        }
    }

    override fun onResume() {
        super.onResume()
        if (controller != null) connect()
        vm.sync()
    }

    override fun onDestroy() {
        val connection = controller
        controller = null
        if (connection != null) MediaController.releaseFuture(connection)
        super.onDestroy()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MusicModel(val app: Sonora) : AndroidViewModel(app) {
    var initialIntentHandled = false
    val category = androidx.compose.runtime.mutableStateOf("Canciones")
    val stack = androidx.compose.runtime.mutableStateListOf("Inicio")
    val playlistQr = androidx.compose.runtime.mutableStateOf<PlaylistQrCompartida?>(null)

    constructor(application: android.app.Application) : this(application as Sonora)

    val db = app.db
    val songs = db.songs().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val people =
        db.people()
            .map { all -> all.associateBy { it.id } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val ritmos =
        db.ritmos()
            .map { all -> all.associateBy { it.songId } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val ritmoProgreso = MutableStateFlow<ProgresoRitmo?>(null)
    private var ritmoJob: Job? = null
    val query = MutableStateFlow("")
    val allowed = MutableStateFlow(app.readable())
    val scanning = MutableStateFlow(false)
    var volumeMarker: (() -> Unit)? = null
    var batch: Batch? = null
    val progress = MutableStateFlow<String?>(null)
    val report = MutableStateFlow<BatchResult?>(null)

    fun applyBatch() {
        val request = batch ?: return
        batch = null
        progress.value = "Preparando cambios…"
        task {
            try {
                report.value =
                    app.applyBatch(request) {
                        progress.value = "Procesando $it de " + request.edits.size
                    }
            } finally {
                progress.value = null
            }
        }
    }

    val pending = MutableStateFlow<Edit?>(null)
    val preview = MutableStateFlow<Restore?>(null)
    var export: (suspend () -> String)? = null

    private var job: Job? = null
    private var lyricsJob: Job? = null
    private val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                sync(delayMs = 600)
            }
        }

    init {
        app.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            true,
            observer,
        )
    }

    override fun onCleared() {
        app.contentResolver.unregisterContentObserver(observer)
    }

    fun message(msg: String) {
        app.messages.tryEmit(msg)
    }

    fun task(block: suspend () -> Unit) =
        viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: SecurityException) {
                message("Acceso denegado. Comprueba los permisos de lectura o escritura.")
            } catch (error: Exception) {
                message(error.localizedMessage ?: "No se pudo completar la operación")
            }
        }

    fun sync(full: Boolean = false, delayMs: Long = 0) {
        allowed.value = app.readable()
        if (!allowed.value) return
        job?.cancel()
        job = task {
            delay(delayMs)
            scanning.value = true
            try {
                app.scan(full)
                if (lyricsJob?.isActive != true)
                    lyricsJob = task {
                        app.indexLyrics(app.settings.value["tree"]?.let(Uri::parse))
                    }
            } finally {
                scanning.value = false
            }
        }
    }

    private var accesoAleatorioJob: Job? = null

    fun iniciarAleatorioDesdeAcceso() {
        accesoAleatorioJob?.cancel()
        accesoAleatorioJob =
            viewModelScope.launch {
                if (!app.readable()) {
                    message("Permite el acceso a tu música para reproducir")
                    return@launch
                }
                val personas =
                    withContext(Dispatchers.IO) { app.db.people().first().associateBy { it.id } }
                val ajustes =
                    withContext(Dispatchers.IO) {
                        app.preferences.data
                            .first()
                            .asMap()
                            .entries
                            .associate { it.key.name to it.value.toString() }
                    }
                val lista =
                    withTimeoutOrNull(8000L) { songs.first { it.isNotEmpty() } }
                        ?.visibles(personas, ajustes)
                        .orEmpty()
                if (lista.isEmpty()) {
                    message("No hay canciones disponibles")
                    return@launch
                }
                val servicio =
                    withTimeoutOrNull(8000L) { app.playback.filterNotNull().first() }
                        ?: run {
                            message("No se pudo iniciar la reproducción")
                            return@launch
                        }
                servicio.start(lista, 0, "Inicio", random = true)
                if (stack.last() != "Reproductor") stack.add("Reproductor")
            }
    }

    fun update(id: String, edit: (Personal) -> Personal) = task { app.change(id, edit) }

    fun analizarRitmo(canciones: List<Song>) {
        if (ritmoJob?.isActive == true) return
        ritmoJob =
            task {
                try {
                    val existentes = db.ritmosLista().associateBy { it.songId }
                    val pendientes = canciones.distinctBy { it.id }.pendientesRitmo(existentes)
                    if (pendientes.isEmpty()) {
                        message("Todas las canciones ya tienen BPM.")
                        return@task
                    }
                    var detectadas = 0
                    for ((indice, cancion) in pendientes.withIndex()) {
                        ritmoProgreso.value =
                            ProgresoRitmo(
                                actual = indice + 1,
                                total = pendientes.size,
                                cancion = cancion.title.ifBlank { cancion.name },
                            )
                        val bpm = runCatching { app.calcularBpm(cancion) }.getOrNull()
                        if (bpm != null) {
                            val actual = db.ritmo(cancion.id)
                            if (actual?.manual != true) {
                                db.saveRitmo(
                                    Ritmo(
                                        songId = cancion.id,
                                        generation = cancion.generation,
                                        bpm = bpm,
                                        manual = false,
                                    )
                                )
                                detectadas++
                            }
                        }
                    }
                    message(
                        if (detectadas == 0) "No se pudo detectar el BPM en estas canciones."
                        else "BPM detectado en $detectadas de ${pendientes.size} canciones."
                    )
                } finally {
                    ritmoProgreso.value = null
                }
            }
    }

    fun corregirRitmo(cancion: Song, valor: Int) {
        val bpm = normalizarBpm(valor)
        if (bpm == null) {
            message("El BPM debe estar entre $BPM_MINIMO y $BPM_MAXIMO.")
            return
        }
        task {
            db.saveRitmo(
                Ritmo(
                    songId = cancion.id,
                    generation = cancion.generation,
                    bpm = bpm,
                    manual = true,
                )
            )
            message("BPM corregido a $bpm.")
        }
    }

    fun saveEdit() {
        val edit = pending.value ?: return
        pending.value = null
        app.scope.launch {
            runCatching {
                    val id = edit.before.id
                    val service = app.playback.value
                    if (edit.rewrite && service?.inUse(id) == true) {
                        message("Edición pendiente hasta cambiar de pista. Mantén Sonora abierta.")
                        app.playback
                            .flatMapLatest { it?.state ?: flowOf(SessionState()) }
                            .first { app.playback.value?.inUse(id) != true }
                    }
                    message(app.commit(edit) { app.playback.value?.inUse(it) == true })
                }
                .onFailure { message(it.localizedMessage ?: "No se pudo modificar el archivo") }
        }
    }

    fun read(uri: Uri) = task {
        val text =
            checkNotNull(app.contentResolver.openInputStream(uri)).bufferedReader().use {
                it.readText()
            }
        preview.value =
            preview(
                text,
                songs.value,
                uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
                    ?: "Importada",
            )
    }

    fun write(uri: Uri) = task {
        val text = checkNotNull(export).invoke()
        checkNotNull(app.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use {
            it.write(text)
        }
        message("Archivo exportado")
    }

    fun restore(plan: Restore) = task {
        app.applyRestore(plan)
        withContext(Dispatchers.Main) { plan.session?.let { app.playback.value?.restore(it) } }
        message("Importación completada")
    }
}
