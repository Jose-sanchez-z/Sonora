@file:Suppress("DEPRECATION")

package com.sonora.player.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Virtualizer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock.elapsedRealtime
import android.util.Log
import android.view.KeyEvent
import androidx.media3.common.*
import androidx.media3.exoplayer.*
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.*
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.session.*
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.sonora.player.*
import com.sonora.player.data.*
import com.sonora.player.domain.*
import com.sonora.player.util.art
import com.sonora.player.widget.refreshWidget
import kotlin.math.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackService : MediaLibraryService(), Player.Listener {
    companion object {
        private const val TAG = "PlaybackService"
        private const val MAX_SALTOS_POR_ERROR = 3
        const val ACTION_ALARM = "com.sonora.player.action.ALARM"
        const val EXTRA_ALARM_RAMP = "alarm_ramp_seconds"

        internal fun tickDelayMs(
            playing: Boolean,
            foreground: Boolean,
            loopActive: Boolean,
            crossfadeActive: Boolean,
        ): Long =
            if (playing && (foreground || loopActive || crossfadeActive)) 100L else 500L

        internal fun debeSaltarTrasError(
            codigoError: Int,
            haySiguiente: Boolean,
            erroresSeguidos: Int,
        ): Boolean =
            haySiguiente &&
                erroresSeguidos <= MAX_SALTOS_POR_ERROR &&
                codigoError != PlaybackException.ERROR_CODE_IO_NO_PERMISSION

        internal fun formatearTraza(error: Throwable): String {
            val texto = StringBuilder()
            val vistos = mutableSetOf<Throwable>()
            var actual: Throwable? = error
            var nivel = 0
            while (actual != null && vistos.add(actual)) {
                if (nivel > 0) texto.append("Causado por: ")
                texto.append(actual.javaClass.name)
                val mensaje = actual.localizedMessage ?: actual.message
                if (!mensaje.isNullOrBlank()) texto.append(": ").append(mensaje)
                texto.append('\n')
                actual.stackTrace.forEach { texto.append("    at ").append(it).append('\n') }
                actual = actual.cause
                nivel++
            }
            return texto.toString().trimEnd()
        }

        internal fun mensajePistaOmitida(nombre: String, nombreCodigo: String): String =
            "No se puede reproducir «${nombre.ifBlank { "la pista" }}» ($nombreCodigo). " +
                "Se pasa a la siguiente."

        internal fun mensajeErrorReproduccion(
            nombre: String,
            codigoError: Int,
            nombreCodigo: String,
        ): String {
            val pista = nombre.ifBlank { "esta pista" }
            val mensaje =
                when (codigoError) {
                    PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                        "Sin permiso para leer la música. Concede acceso a tus archivos."
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                        "No se encuentra el archivo de «$pista». Puede que se haya movido o eliminado."
                    PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
                    PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
                        "No se puede reproducir «$pista»: el formato no es compatible o el " +
                            "archivo está dañado."
                    else ->
                        "No se puede reproducir «$pista». Comprueba el acceso al archivo."
                }
            return "$mensaje (código: $nombreCodigo)"
        }
    }

    private val app
        get() = application as Sonora

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var session: MediaLibrarySession
    private lateinit var main: ExoPlayer
    private val eq = PlaybackAudioProcessor()
    private val secondEq = PlaybackAudioProcessor()
    private var bass: BassBoost? = null
    private var spatial: Virtualizer? = null
    private var overlap: ExoPlayer? = null
    private val gain = 1f
    private var fade: Job? = null
    private var sleepAt = 0L
    private var sleepEnd = false
    private var sleepQueue = false
    private var heard = 0L
    private var pending = 0L
    private var counted = false
    private var lastTick = 0L
    private var lastPersist = 0L
    private var persist: Job? = null
    private var shuffling: Job? = null
    private val positions = mutableMapOf<String, Long>()
    private val velocidades = mutableMapOf<String, Float>()
    private val personas = mutableMapOf<String, Personal>()
    private val perfilesEq = mutableMapOf<String, DeviceEq>()
    private var songs = emptyMap<String, Song>()
    private var queue = QueueLayout(emptyList())
    private var audioManager: AudioManager? = null
    private var audioCallback: AudioDeviceCallback? = null
    private var listo = false
    private var despertarPendiente = false
    private var alarmActive = false
    private var alarmStart = 0L
    private var alarmRampMs = 60_000L
    private var alarmPendingSeconds = -1
    private var erroresReproduccion = 0
    private val list
        get() = queue.entries

    val state = MutableStateFlow(SessionState())
    val eqProfile = MutableStateFlow("parlante")
    private val index
        get() = queue.logicalIndex(main.currentMediaItem?.mediaId)

    private val current
        get() = list.getOrNull(index)

    private val options
        get() = app.settings.value

    private fun player(processor: PlaybackAudioProcessor, role: String = "main"): ExoPlayer {
        val factory =
            object : DefaultRenderersFactory(this) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): AudioSink =
                    DefaultAudioSink.Builder(context)
                        .setAudioProcessors(arrayOf(processor))
                        .build()
            }
        return ExoPlayer.Builder(this, factory).build().also { exo ->
            exo.addAnalyticsListener(
                object : AnalyticsListener {
                    override fun onAudioUnderrun(
                        eventTime: AnalyticsListener.EventTime,
                        bufferSize: Int,
                        bufferSizeMs: Long,
                        elapsedSinceLastFeedMs: Long,
                    ) {
                        val s = state.value
                        val songId = exo.currentMediaItem?.mediaId ?: "-"
                        Log.w(
                            TAG,
                            "onAudioUnderrun player=$role song=$songId posMs=${exo.currentPosition} " +
                                "bufferBytes=$bufferSize bufferMs=$bufferSizeMs " +
                                "elapsedSinceLastFeedMs=$elapsedSinceLastFeedMs " +
                                "speed=${exo.playbackParameters.speed} " +
                                "skipSilence=${exo.skipSilenceEnabled} " +
                                "loopAB=${s.b != null} crossfade=${overlap != null} " +
                                "fg=${app.inForeground} eqProfile=${eqProfile.value}",
                        )
                    }
                }
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        main = player(eq, "main")
        main.setAudioAttributes(AudioAttributes.DEFAULT, true)
        main.setHandleAudioBecomingNoisy(true)
        main.setWakeMode(C.WAKE_MODE_LOCAL)
        audioManager = getSystemService(AudioManager::class.java)
        val deviceCallback =
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    actualizarPerfilAudio()
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                    actualizarPerfilAudio()
                }
            }
        audioCallback = deviceCallback
        runCatching {
            audioManager?.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        }
        actualizarPerfilAudio()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this).apply {
                setSmallIcon(com.sonora.player.R.drawable.ic_stat_sonora)
            }
        )
        // Compose and the widget read the queue directly from state. Keep the in-app
        // controllers from serializing a second copy of a large timeline over Binder.
        val callback =
            object : MediaLibraryService.MediaLibrarySession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): MediaSession.ConnectionResult {
                    val result = super.onConnect(session, controller)
                    if (controller.packageName != packageName || !result.isAccepted) return result
                    val commands =
                        result.availablePlayerCommands
                            .buildUpon()
                            .remove(Player.COMMAND_GET_TIMELINE)
                            .build()
                    return MediaSession.ConnectionResult.accept(
                        result.availableSessionCommands,
                        commands,
                    )
                }

                private fun <T : Any> libraryFuture(
                    block: suspend () -> LibraryResult<T>,
                ): ListenableFuture<LibraryResult<T>> {
                    val future = SettableFuture.create<LibraryResult<T>>()
                    scope.launch {
                        try {
                            future.set(block())
                        } catch (e: CancellationException) {
                            future.setException(e)
                        } catch (_: Exception) {
                            future.set(
                                LibraryResult.ofError<T>(SessionError.ERROR_UNKNOWN)
                            )
                        }
                    }
                    return future
                }

                private suspend fun autoData():
                    Triple<List<Song>, List<Playlist>, Map<String, Personal>> =
                    Triple(
                        app.db.catalog(),
                        app.db.playlists().first(),
                        app.db.people().first().associateBy { it.id },
                    )

                override fun onGetLibraryRoot(
                    session: MediaLibrarySession,
                    browser: MediaSession.ControllerInfo,
                    params: MediaLibraryService.LibraryParams?,
                ): ListenableFuture<LibraryResult<MediaItem>> =
                    libraryFuture { LibraryResult.ofItem(AutoLibrary.root(), params) }

                override fun onGetItem(
                    session: MediaLibrarySession,
                    browser: MediaSession.ControllerInfo,
                    mediaId: String,
                ): ListenableFuture<LibraryResult<MediaItem>> =
                    libraryFuture {
                        val (songs, playlists, people) = autoData()
                        val item = AutoLibrary.item(mediaId, songs, playlists, people)
                        if (item != null) LibraryResult.ofItem(item, null)
                        else LibraryResult.ofError<MediaItem>(SessionError.ERROR_BAD_VALUE)
                    }

                override fun onGetChildren(
                    session: MediaLibrarySession,
                    browser: MediaSession.ControllerInfo,
                    parentId: String,
                    page: Int,
                    pageSize: Int,
                    params: MediaLibraryService.LibraryParams?,
                ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
                    libraryFuture {
                        val (songs, playlists, people) = autoData()
                        val all = AutoLibrary.children(parentId, songs, playlists, people)
                        val start = page.coerceAtLeast(0)
                        val end =
                            if (pageSize > 0) (start + pageSize).coerceAtMost(all.size)
                            else all.size
                        val slice =
                            if (start >= all.size) emptyList() else all.subList(start, end)
                        LibraryResult.ofItemList(ImmutableList.copyOf(slice), params)
                    }

                override fun onSearch(
                    session: MediaLibrarySession,
                    browser: MediaSession.ControllerInfo,
                    query: String,
                    params: MediaLibraryService.LibraryParams?,
                ): ListenableFuture<LibraryResult<Void>> =
                    libraryFuture {
                        val songs = app.db.catalog()
                        val results = AutoLibrary.search(songs, query)
                        session.notifySearchResultChanged(
                            browser,
                            query,
                            results.size,
                            params,
                        )
                        LibraryResult.ofVoid(params)
                    }

                override fun onGetSearchResult(
                    session: MediaLibrarySession,
                    browser: MediaSession.ControllerInfo,
                    query: String,
                    page: Int,
                    pageSize: Int,
                    params: MediaLibraryService.LibraryParams?,
                ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
                    libraryFuture {
                        val all = AutoLibrary.search(app.db.catalog(), query)
                        val start = page.coerceAtLeast(0)
                        val end =
                            if (pageSize > 0) (start + pageSize).coerceAtMost(all.size)
                            else all.size
                        val slice =
                            if (start >= all.size) emptyList() else all.subList(start, end)
                        LibraryResult.ofItemList(ImmutableList.copyOf(slice), params)
                    }

                private suspend fun resolveAutoSongs(items: List<MediaItem>): List<Song> =
                    items.mapNotNull { item ->
                        val id =
                            AutoLibrary.songId(item.mediaId)
                                ?: item.mediaId.takeIf { songs.containsKey(it) }
                                ?: return@mapNotNull null
                        songs[id] ?: app.db.song(id)
                    }

                override fun onSetMediaItems(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: List<MediaItem>,
                    startIndex: Int,
                    startPositionMs: Long,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val future =
                        SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                    scope.launch {
                        try {
                            val rows = resolveAutoSongs(mediaItems)
                            if (rows.isEmpty()) {
                                future.set(
                                    MediaSession.MediaItemsWithStartPosition(
                                        emptyList(),
                                        0,
                                        0L,
                                    )
                                )
                                return@launch
                            }
                            songs = songs + rows.associateBy { it.id }
                            val entries =
                                rows.mapIndexed { i, s -> Entry(s.id, "Android Auto", i) }
                            applyLayout(QueueLayout(entries))
                            state.value = SessionState(shuffle = false)
                            val resolved =
                                rows.mapIndexed { i, s -> s.item(entries[i]) }
                            val index =
                                if (startIndex in resolved.indices) startIndex else 0
                            future.set(
                                MediaSession.MediaItemsWithStartPosition(
                                    resolved,
                                    index,
                                    startPositionMs.coerceAtLeast(0L),
                                )
                            )
                        } catch (t: Throwable) {
                            future.setException(t)
                        }
                    }
                    return future
                }

                override fun onAddMediaItems(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: List<MediaItem>,
                ): ListenableFuture<List<MediaItem>> {
                    val future = SettableFuture.create<List<MediaItem>>()
                    scope.launch {
                        try {
                            val rows = resolveAutoSongs(mediaItems)
                            if (rows.isEmpty()) {
                                future.set(emptyList())
                                return@launch
                            }
                            songs = songs + rows.associateBy { it.id }
                            val base = list.size
                            val additions =
                                rows.mapIndexed { i, s ->
                                    Entry(s.id, "Android Auto", base + i)
                                }
                            val entries = list + additions
                            val timeline = queue.sources + additions.map { it.key }
                            applyLayout(QueueLayout(entries, timeline))
                            state.value = state.value.copy(entries = queue.entries)
                            future.set(
                                rows.mapIndexed { i, s -> s.item(additions[i]) }
                            )
                        } catch (t: Throwable) {
                            future.setException(t)
                        }
                    }
                    return future
                }

                override fun onPlaybackResumption(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val future =
                        SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                    scope.launch {
                        try {
                            val restored =
                                list.mapNotNull { entry ->
                                    songs[entry.song]?.let { song -> song to entry }
                                }
                            if (restored.isEmpty()) {
                                future.set(
                                    MediaSession.MediaItemsWithStartPosition(
                                        emptyList(),
                                        0,
                                        0L,
                                    )
                                )
                                return@launch
                            }
                            val resolved =
                                restored.map { (song, entry) -> song.item(entry) }
                            val index = index.coerceIn(0, resolved.lastIndex)
                            future.set(
                                MediaSession.MediaItemsWithStartPosition(
                                    resolved,
                                    index,
                                    state.value.position.coerceAtLeast(0L),
                                )
                            )
                        } catch (t: Throwable) {
                            future.setException(t)
                        }
                    }
                    return future
                }
            }
        // Resolve the current song from the live session, even if the track changes before the tap.
        val openPlayer =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java)
                    .setAction(MainActivity.OPEN_PLAYER)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        session =
            MediaLibrarySession.Builder(this, main, callback)
                .setSessionActivity(openPlayer)
                .build()
        main.addListener(this)
        scope.launch {
            app.db.people().first().forEach {
                personas[it.id] = it
                if (it.lastPosition > 0) positions[it.id] = it.lastPosition
                if (it.velocidad in 0.5f..2f) velocidades[it.id] = it.velocidad
            }
            val saved = app.db.snapshot()?.let { runCatching { decode(it) }.getOrNull() }
            songs = app.db.songs().first().associateBy { it.id }
            if (saved != null && readable()) restore(saved)
            app.playback.value = this@PlaybackService
            listo = true
            if (alarmPendingSeconds > 0) {
                val seconds = alarmPendingSeconds
                alarmPendingSeconds = -1
                startAlarm(seconds)
            }
            if (despertarPendiente) {
                despertarPendiente = false
                val cancion = songs[current?.song]
                if (current != null) {
                    if (
                        main.playbackState == Player.STATE_ENDED ||
                            main.playbackState == Player.STATE_IDLE
                    ) {
                        val start = if (cancion != null) inicioRecorte(cancion) else 0L
                        val itemIndex = main.currentMediaItemIndex
                        if (itemIndex >= 0) main.seekTo(itemIndex, start)
                        else main.seekTo(start)
                    }
                    if (main.playbackState == Player.STATE_IDLE) main.prepare()
                    main.play()
                }
            }
            launch { app.settings.collect { configure() } }
            launch {
                app.db.people().collect { lista ->
                    personas.clear()
                    velocidades.clear()
                    lista.forEach { persona ->
                        personas[persona.id] = persona
                        if (persona.velocidad in 0.5f..2f) velocidades[persona.id] = persona.velocidad
                    }
                    ajustarRecorteActual()
                    aplicarVelocidadYTono()
                }
            }
            launch {
                app.db.eqDevices().collect { lista ->
                    perfilesEq.clear()
                    lista.forEach { perfilesEq[it.device] = it }
                    configure()
                }
            }
            launch {
                app.db.songs().collect { updated ->
                    val old = songs
                    songs = updated.associateBy { it.id }
                    if (
                        list.isEmpty() &&
                            old.isEmpty() &&
                            songs.isNotEmpty() &&
                            saved != null &&
                            readable()
                    )
                        restore(saved)
                    list.forEachIndexed { i, entry ->
                        val song = songs[entry.song] ?: return@forEachIndexed
                        if (old[song.id] != song) {
                            main.replaceMediaItem(queue.sourceIndex(i), song.item(entry))
                            if (i == index) artwork()
                        }
                    }
                }
            }
            while (isActive) {
                tick()
                delay(
                    tickDelayMs(
                        playing = main.isPlaying,
                        foreground = app.inForeground,
                        loopActive = state.value.b != null,
                        crossfadeActive = overlap != null,
                    )
                )
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        val pkg = controllerInfo.packageName
        val allowedPackages =
            setOf(
                packageName,
                "android.media.session.MediaController",
                "androidx.media3.session.MediaSessionService",
                "androidx.media3.session.MediaLibraryService",
                "com.google.android.projection.gearhead",
                "com.google.android.projection.gearhead.legacy",
                "com.google.android.gms",
                "com.android.systemui",
            )
        return session.takeIf { controllerInfo.isTrusted || pkg in allowedPackages }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_ALARM) {
            val ramp = intent.getIntExtra(EXTRA_ALARM_RAMP, 60).coerceIn(5, 600)
            if (!listo) alarmPendingSeconds = ramp else startAlarm(ramp)
        }
        if (intent?.action == Intent.ACTION_MEDIA_BUTTON) {
            val event = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
            val reanuda =
                event != null &&
                    (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP) &&
                    event.keyCode in
                        setOf(
                            KeyEvent.KEYCODE_MEDIA_PLAY,
                            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                            KeyEvent.KEYCODE_HEADSETHOOK,
                        )
            if (reanuda) {
                if (!listo || current == null) despertarPendiente = true
                else {
                    val song = songs[current?.song]
                    val (start, end) = song?.let(::recorte) ?: (0L to Long.MAX_VALUE)
                    val pausadoAlFinal =
                        song != null &&
                            end > start &&
                            !main.isPlaying &&
                            main.currentPosition >= end - 50
                    if (main.playbackState == Player.STATE_ENDED || pausadoAlFinal) {
                        val itemIndex = main.currentMediaItemIndex
                        if (itemIndex >= 0) main.seekTo(itemIndex, start) else main.seekTo(start)
                    }
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    fun restore(saved: SessionState) {
        main.pause()
        clearOverlap()
        val filtered = saved.entries.filter { it.song in songs }
        if (filtered.isEmpty()) return
        val i = filtered.indexOf(saved.current)
        applyLayout(QueueLayout(filtered))
        state.value = saved.copy(entries = filtered)
        main.repeatMode = saved.repeat
        val song = list.getOrNull(i)?.song?.let { songs[it] }
        val position = if (i < 0) 0L else if (song != null) posicionAjustada(song, saved.position) else saved.position
        main.setMediaItems(
            list.map { songs.getValue(it.song).item(it) },
            i.coerceAtLeast(0),
            position,
        )
        main.prepare()
        publish(true)
    }

    fun captureSession(): QueueSnapshot =
        QueueSnapshot(
            state.value.copy(
                entries = list,
                index = index,
                position = main.currentPosition.coerceAtLeast(0L),
                playing = main.isPlaying,
            ),
            queue.sources,
        )

    fun restoreSession(saved: QueueSnapshot, resume: Boolean) {
        val session = saved.session
        savePosition(current?.song, main.currentPosition)
        main.pause()
        clearOverlap()
        shuffling?.cancel()
        val filtered = session.entries.filter { it.song in songs }
        if (filtered.isEmpty()) {
            main.stop()
            main.clearMediaItems()
            applyLayout(QueueLayout(emptyList()))
            state.value = SessionState(repeat = session.repeat, shuffle = session.shuffle)
            val empty = state.value.encode()
            app.scope.launch { app.db.save(Snapshot(json = empty)) }
            return
        }
        val currentEntry = session.current
        val at =
            currentEntry?.let { target ->
                filtered.indexOfFirst { it.key == target.key }.takeIf { it >= 0 }
                    ?: filtered.indexOf(target)
            } ?: -1
        val keys = filtered.map { it.key }.toSet()
        val timeline = saved.timeline.filter { it in keys }.distinct()
        val layout =
            if (timeline.size == filtered.size && keys.containsAll(timeline)) {
                QueueLayout(filtered, timeline)
            } else {
                QueueLayout(filtered)
            }
        val ordered = layout.sources.map { key -> filtered.first { it.key == key } }
        state.value = session.copy(entries = filtered, index = at, playing = false, activeSong = null)
        main.repeatMode = session.repeat
        val song = filtered.getOrNull(at)?.song?.let { songs[it] }
        val position =
            if (at < 0) 0L
            else if (song != null) posicionAjustada(song, session.position)
            else session.position
        main.setMediaItems(
            ordered.map { songs.getValue(it.song).item(it) },
            if (at < 0) 0 else layout.sourceIndex(at),
            position,
        )
        applyLayout(layout)
        main.prepare()
        if (resume && at >= 0) main.play() else main.pause()
        publish(true)
    }

    private fun publish(write: Boolean = false, shuffle: Boolean = state.value.shuffle) {
        val next =
            state.value.copy(
                entries = list,
                index = index,
                activeSong = main.currentMediaItem?.localConfiguration?.tag as? Song,
                playing = main.isPlaying,
                position = main.currentPosition,
                repeat = main.repeatMode,
                shuffle = shuffle,
            )
        state.value = next
        if (write && next.current != null) {
            savePosition(next.current?.song, next.position)
            lastPersist = elapsedRealtime()
            persist?.cancel()
            persist = app.scope.launch { app.db.save(Snapshot(json = next.encode())) }
        }
    }

    private fun savePosition(id: String?, ms: Long) {
        val song = songs[id] ?: return
        if (song.duration <= AUDIO_LARGO_MS) return
        val end = finRecorte(song)
        val value = if (ms >= end - 1000) 0L else ms.coerceAtLeast(0)
        if (positions[song.id] == value) return
        positions[song.id] = value
        app.scope.launch { app.change(song.id) { it.copy(lastPosition = value) } }
    }

    private fun recorte(song: Song): Pair<Long, Long> {
        val max = if (song.duration > 0) song.duration else Long.MAX_VALUE
        val person = personas[song.id]
        val start = (person?.trimStart ?: 0L).coerceIn(0L, max)
        val rawEnd = person?.trimEnd ?: 0L
        val end = if (rawEnd > start) rawEnd.coerceAtMost(max) else max
        return start to end
    }

    private fun inicioRecorte(song: Song) = recorte(song).first

    private fun finRecorte(song: Song) = recorte(song).second

    private fun posicionAjustada(song: Song, ms: Long): Long {
        val (start, end) = recorte(song)
        if (ms < start) return start
        if (ms >= end) return start
        return ms
    }

    private fun resumeAt(song: Song): Long {
        val (start, end) = recorte(song)
        if (song.duration > AUDIO_LARGO_MS) {
            val saved = positions[song.id]
            if (saved != null && saved > 0 && saved < end) return saved.coerceAtLeast(start)
        }
        return start
    }

    private fun ajustarRecorteActual() {
        val song = songs[current?.song] ?: return
        val (start, end) = recorte(song)
        val pos = main.currentPosition
        if (pos < start || pos >= end) {
            val target = if (end <= start) start else pos.coerceIn(start, end - 1)
            main.seekTo(target)
        }
    }

    fun resumeSession() {
        scope.launch {
            if (current == null) {
                val saved = app.db.snapshot()?.let { runCatching { decode(it) }.getOrNull() }
                if (current == null && saved != null) restore(saved)
            }
            if (current == null) app.messages.tryEmit("No hay una sesión disponible")
            else if (!main.playWhenReady || main.playbackState == Player.STATE_ENDED) toggle()
        }
    }

    private fun estadisticas(): Map<String, PlayStat> =
        personas.mapValues { (_, p) -> PlayStat(p.plays, p.listened, p.last) }

    fun start(rows: List<Song>, at: Int, source: String, random: Boolean = false) {
        if (at !in rows.indices) return
        erroresReproduccion = 0
        savePosition(current?.song, main.currentPosition)
        clearOverlap()
        songs = songs + rows.associateBy { it.id }
        val indices =
            if (random)
                smartShuffle(
                    rows.indices.toList(),
                    { rows[it].id },
                    estadisticas(),
                    System.currentTimeMillis(),
                )
            else rows.indices.toList()
        val start = if (random) 0 else at
        applyLayout(QueueLayout(indices.map { i -> Entry(rows[i].id, source, i) }))
        state.value = SessionState(shuffle = random)
        main.setMediaItems(
            indices.mapIndexed { i, sourceIndex -> rows[sourceIndex].item(list[i]) },
            start,
            resumeAt(rows[indices[start]]),
        )
        main.prepare()
        main.play()
        publish(true)
    }

    fun playSearchResult(song: Song) {
        if (index !in list.indices) {
            start(listOf(song), 0, "Búsqueda")
            return
        }
        savePosition(current?.song, main.currentPosition)
        clearOverlap()
        songs = songs + (song.id to song)
        val active = index
        val entry = Entry(song.id, "Búsqueda", list[active].order)
        val (entries, sources) = insertPreservingQueueOrder(list, queue.sources, active, entry)
        main.addMediaItem(active, song.item(entry))
        applyLayout(QueueLayout(entries, sources))
        main.seekTo(queue.sourceIndex(active), resumeAt(song))
        if (main.playbackState == Player.STATE_IDLE) main.prepare()
        main.play()
        publish(true)
    }

    fun addMany(rows: List<Song>, first: Boolean) {
        if (rows.isEmpty()) return
        if (index < 0) return start(rows, 0, "Biblioteca")
        val at = if (first) index + 1 else list.priorityEnd(index)
        songs = songs + rows.associateBy { it.id }
        val additions =
            rows.mapIndexed { i, s -> Entry(s.id, "Añadidas manualmente", list.size + i, true) }
        val entries = list.toMutableList().apply { addAll(at, additions) }
        val sources = queue.sources.toMutableList().apply { addAll(at, additions.map { it.key }) }
        main.addMediaItems(at, rows.mapIndexed { i, s -> s.item(additions[i]) })
        applyLayout(QueueLayout(entries, sources))
        publish(true)
    }

    fun add(song: Song, first: Boolean) {
        if (index < 0) return start(listOf(song), 0, "Biblioteca")
        songs = songs + (song.id to song)
        insert(
            Entry(song.id, "Añadidas manualmente", list.size, true),
            if (first) index + 1 else list.priorityEnd(index),
        )
    }

    private fun applyLayout(layout: QueueLayout) {
        queue = layout
        val order = layout.permutation
        if (order != null) main.setShuffleOrder(DefaultShuffleOrder(order, elapsedRealtime()))
        // An explicit permutation can still be needed after unshuffling to preserve history.
        main.shuffleModeEnabled = order != null
    }

    fun insert(entry: Entry, where: Int) {
        val song = songs[entry.song] ?: return
        if (index !in list.indices || queue.logicalIndex(entry.key) >= 0) return
        val i = where.coerceIn(index + 1, list.size)
        val entries = list.toMutableList().apply { add(i, entry) }
        val sources = queue.sources.toMutableList().apply { add(i, entry.key) }
        main.addMediaItem(i, song.item(entry))
        applyLayout(QueueLayout(entries, sources))
        publish(true)
    }

    private fun moveEntry(entries: List<Entry>, from: Int, to: Int) {
        if (queue.permutation == null) {
            main.moveMediaItem(from, to)
            queue = QueueLayout(entries)
        } else {
            applyLayout(QueueLayout(entries, queue.sources))
        }
        publish(true)
    }

    fun move(from: Int, to: Int) {
        val changed = list.reordered(index, from, to)
        if (changed !== list) moveEntry(changed, from, to)
    }

    fun nextUp(i: Int) {
        val target = index + 1
        if (i !in target until list.size) return
        val entries =
            list.toMutableList().apply {
                val item = removeAt(i)
                add(target, item.copy(manual = true))
            }
        moveEntry(entries, i, target)
    }

    fun remove(i: Int) {
        if (i in index + 1 until list.size) removeRange(i, i + 1)
    }

    fun clear(manualOnly: Boolean) {
        removeRange(index + 1, if (manualOnly) list.priorityEnd(index) else list.size)
    }

    private fun removeRange(start: Int, end: Int) {
        if (start >= end || start <= index || end > list.size) return
        val entries = list.take(start) + list.drop(end)
        val sources = queue.sources.toMutableList()
        // Remove contiguous runs from the end so earlier source indices remain valid.
        val removed = (start until end).map(queue::sourceIndex).sortedDescending()
        var i = 0
        while (i < removed.size) {
            val until = removed[i] + 1
            while (i < removed.lastIndex && removed[i + 1] == removed[i] - 1) i++
            val from = removed[i++]
            sources.subList(from, until).clear()
            main.removeMediaItems(from, until)
        }
        applyLayout(QueueLayout(entries, sources))
        publish(true)
    }

    fun shuffle() {
        if (shuffling?.isActive == true) {
            shuffling?.cancel()
            return
        }
        val before = queue
        val active = index
        if (active !in list.indices || list.size != main.mediaItemCount) return
        val enabled = !state.value.shuffle
        shuffling =
            scope.launch {
                val stats = estadisticas()
                val now = System.currentTimeMillis()
                val next =
                    withContext(Dispatchers.Default) {
                        before.toggle(active, enabled, stats = stats, now = now)
                    }
                // Never apply a stale permutation after a skip, drag or new playlist.
                if (before !== queue || active != index || list.size != main.mediaItemCount)
                    return@launch
                if (
                    overlap != null &&
                        list.getOrNull(active + 1) != next.entries.getOrNull(active + 1)
                )
                    clearOverlap()
                if (next !== before) applyLayout(next)
                publish(write = true, shuffle = enabled)
            }
    }

    fun repeatMode() {
        main.repeatMode = (main.repeatMode + 1) % 3
        publish(true)
    }

    fun jump(i: Int) {
        if (i in list.indices) {
            val song = songs[list[i].song]
            main.seekTo(queue.sourceIndex(i), if (song != null) resumeAt(song) else 0L)
            main.play()
        }
    }

    fun seek(ms: Long) {
        clearOverlap()
        val song = songs[current?.song]
        val target =
            if (song != null) {
                val (start, end) = recorte(song)
                if (end <= start) start else ms.coerceIn(start, end)
            } else ms.coerceAtLeast(0)
        main.seekTo(target)
    }

    fun skip(delta: Int) {
        if (delta > 0) main.seekToNext() else main.seekToPreviousMediaItem()
    }

    private fun startAlarm(seconds: Int) {
        val rampMs = seconds.coerceIn(5, 600) * 1000L
        scope.launch {
            if (!listo) {
                alarmPendingSeconds = seconds
                return@launch
            }
            val all = app.db.songs().first().filter { it.available }
            val people = app.db.people().first().associateBy { it.id }
            val favorites = all.filter { people[it.id]?.favorite == true }
            val rows = favorites.ifEmpty { all }
            if (rows.isEmpty()) {
                app.messages.tryEmit("No hay música para el despertador")
                return@launch
            }
            fade?.cancel()
            sleep(0)
            clearOverlap()
            alarmStart = elapsedRealtime()
            alarmRampMs = rampMs
            start(rows, 0, "Despertador", random = true)
            alarmActive = true
            main.volume = 0f
            app.messages.tryEmit("Despertador")
        }
    }

    fun toggle() {
        fade?.cancel()
        clearOverlap()
        val pause = main.isPlaying
        if (pause && alarmActive) alarmActive = false
        if (!pause) {
            val song = songs[current?.song]
            if (song != null) {
                val (start, end) = recorte(song)
                if (end > start && main.currentPosition >= end - 50) {
                    val itemIndex = main.currentMediaItemIndex
                    if (itemIndex >= 0) main.seekTo(itemIndex, start) else main.seekTo(start)
                }
            }
            if (main.playbackState == Player.STATE_ENDED) {
                val start = if (song != null) inicioRecorte(song) else 0L
                val itemIndex = main.currentMediaItemIndex
                if (itemIndex >= 0) main.seekTo(itemIndex, start) else main.seekTo(start)
            }
            if (main.playbackState == Player.STATE_IDLE) main.prepare()
            main.volume = 0f
            main.play()
        }
        fade =
            scope.launch {
                for (i in 1..10) {
                    delay(20)
                    main.volume = gain * (if (pause) 10 - i else i) / 10f
                }
                if (pause) main.pause()
            }
    }

    fun loop() {
        val s = state.value
        state.value =
            when {
                s.a == null -> s.copy(a = main.currentPosition)
                s.b == null && main.currentPosition > s.a + 250 -> s.copy(b = main.currentPosition)
                else -> s.copy(a = null, b = null)
            }
    }

    fun sleep(minutes: Int) {
        sleepEnd = minutes == -1
        sleepQueue = minutes == -2
        if (sleepQueue) main.repeatMode = Player.REPEAT_MODE_OFF
        main.pauseAtEndOfMediaItems = sleepEnd
        if (minutes == 0 && overlap == null) main.volume = gain
        sleepAt = if (minutes > 0) elapsedRealtime() + minutes * 60000L else 0
        state.value =
            state.value.copy(
                sleep =
                    when {
                        sleepEnd -> "Fin de pista"
                        sleepQueue -> "Fin de cola"
                        minutes > 0 -> "$minutes min"
                        else -> ""
                    }
            )
    }

    private fun velocidadEfectiva(song: Song?): Float {
        val global =
            options["speed"]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(.5f, 2f) ?: 1f
        if (song != null && song.duration > AUDIO_LARGO_MS) {
            return velocidades[song.id]?.takeIf { it.isFinite() && it in 0.5f..2f } ?: global
        }
        return global
    }

    private fun aplicarVelocidadYTono() {
        val cancion = songs[current?.song]
        val parametros =
            PlaybackParameters(
                velocidadEfectiva(cancion),
                options["pitch"]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(.5f, 2f) ?: 1f,
            )
        main.playbackParameters = parametros
        overlap?.playbackParameters = parametros
    }

    private fun configure() {
        val perfil = perfilesEq[eqProfile.value]
        val bands =
            (perfil?.bands ?: options["bands"])?.split(',')?.map {
                it.toDoubleOrNull()?.takeIf { v -> v.isFinite() }?.coerceIn(-12.0, 12.0) ?: 0.0
            }
        val values = bands?.takeIf { it.size == 5 }?.toDoubleArray() ?: DoubleArray(5)
        eq.setBands(values)
        secondEq.setBands(values)
        val saltarSilencios = options["skipSilence"] == "true"
        main.skipSilenceEnabled = saltarSilencios
        overlap?.skipSilenceEnabled = saltarSilencios
        aplicarVelocidadYTono()
        fun strength(key: String): Int = (options[key]?.toIntOrNull() ?: 0).coerceIn(0, 1000)
        val bassStrength = (perfil?.bass ?: strength("bass")).coerceIn(0, 1000).toShort()
        val spaceStrength = (perfil?.space ?: strength("space")).coerceIn(0, 1000).toShort()
        runCatching {
            bass?.apply {
                setStrength(bassStrength)
                enabled = bassStrength > 0
            }
        }
        runCatching {
            spatial?.apply {
                setStrength(spaceStrength)
                enabled = spaceStrength > 0
            }
        }
        normalize()
    }

    private fun clasificarDispositivo(device: AudioDeviceInfo): String {
        val nombre = runCatching { device.productName }.getOrNull()?.toString().orEmpty().lowercase()
        if (
            listOf("car", "auto", "coche", "vehic", "vehicle", "manos libres", "handsfree")
                .any { nombre.contains(it) }
        )
            return "carro"
        if (
            listOf("headphone", "headset", "earbud", "buds", "airpods", "auricular", "audifono", "audífono", "in-ear")
                .any { nombre.contains(it) }
        )
            return "audifonos"
        if (
            listOf("speaker", "parlante", "soundbar", "altavoz", "jbl", "flip", "charge", "party", "boom", "home")
                .any { nombre.contains(it) }
        )
            return "parlante"
        return when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET -> "audifonos"
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_AUX_LINE,
            AudioDeviceInfo.TYPE_TELEPHONY,
            AudioDeviceInfo.TYPE_IP -> "parlante"
            else -> "parlante"
        }
    }

    private fun esAltavozInterno(device: AudioDeviceInfo) =
        device.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
            device.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE ||
            device.type == AudioDeviceInfo.TYPE_TELEPHONY

    private fun actualizarPerfilAudio() {
        val manager = audioManager ?: return
        val devices =
            runCatching { manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
                .getOrDefault(emptyArray<AudioDeviceInfo>())
        val carro = devices.firstOrNull { clasificarDispositivo(it) == "carro" }
        val auriculares =
            devices.firstOrNull {
                !esAltavozInterno(it) && clasificarDispositivo(it) == "audifonos"
            }
        val externo = devices.firstOrNull { !esAltavozInterno(it) }
        val elegido =
            carro
                ?: auriculares
                ?: externo
                ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                ?: devices.firstOrNull()
        val key = elegido?.let(::clasificarDispositivo) ?: "parlante"
        if (eqProfile.value != key) {
            eqProfile.value = key
            configure()
        }
    }

    val hasBass
        get() = bass != null

    val hasSpace
        get() = spatial != null

    val nivelesVisualizador: FloatArray
        get() = eq.nivelesVisualizador

    fun setVisualizadorActivo(activo: Boolean) {
        eq.setVisualizadorActivo(activo)
    }

    val karaokeActivo: Boolean
        get() = eq.isKaraokeActivo

    fun setKaraokeActivo(activo: Boolean) {
        eq.setKaraoke(activo)
    }

    override fun onAudioSessionIdChanged(audioSessionId: Int) {
        bass?.release()
        spatial?.release()
        bass = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        spatial = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
        configure()
    }

    private fun normalize() {
        val song = songs[current?.song] ?: return
        val mode = options["gain"]
        scope.launch {
            val db =
                if (mode == "Pista" || mode == "Álbum")
                    withContext(Dispatchers.IO) {
                        runCatching {
                                val tags = app.properties(song)
                                val value =
                                    (if (mode == "Álbum") tags?.get("REPLAYGAIN_ALBUM_GAIN")
                                    else null) ?: tags?.get("REPLAYGAIN_TRACK_GAIN")
                                value?.firstOrNull()?.substringBefore(" ")?.toFloatOrNull()
                            }
                            .getOrNull()
                    }
                else null
            if (current?.song != song.id || options["gain"] != mode) return@launch
            eq.setNormalization(
                db?.toDouble() ?: 0.0,
                mode == "Suave" || (db == null && mode in listOf("Pista", "Álbum")),
            )
            secondEq.setNormalization(0.0, mode == "Suave")
            if (overlap == null && fade?.isActive != true && !alarmActive) main.volume = gain
        }
    }

    private fun artwork() {
        val e = current ?: return
        val song = songs[e.song] ?: return
        scope.launch {
            val file = art(song)
            if (current == e && songs[e.song] == song && file != null)
                main.replaceMediaItem(queue.sourceIndex(index), song.item(e, file.path))
        }
    }

    private fun flush() {
        val id = state.value.current?.song ?: return
        val ms = pending
        if (ms <= 0) return
        pending = 0
        val now = System.currentTimeMillis()
        val count = !counted && heard >= min(30000L, (songs[id]?.duration ?: 60000L) / 2)
        if (count) counted = true
        app.scope.launch {
            app.change(id) {
                it.copy(
                    plays = it.plays + if (count) 1 else 0,
                    listened = it.listened + ms,
                    last = now,
                )
            }
            app.db.listen(Listen(song = id, time = now, ms = ms))
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        val old = state.value.current ?: return
        if (
            old.key == oldPosition.mediaItem?.mediaId && old.key != newPosition.mediaItem?.mediaId
        ) {
            savePosition(
                old.song,
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) 0
                else oldPosition.positionMs,
            )
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        flush()
        heard = 0
        counted = false
        lastTick = 0
        val bridge = overlap
        if (
            bridge == null &&
                (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        ) {
            songs[current?.song]?.let { song ->
                val initial = resumeAt(song)
                if (initial > 0 && main.currentPosition < initial) main.seekTo(initial)
            }
        }
        if (
            bridge != null &&
                bridge.currentMediaItem?.mediaId == mediaItem?.mediaId &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
        )
            main.seekTo(bridge.currentPosition)
        clearOverlap()
        state.value = state.value.copy(a = null, b = null)
        aplicarVelocidadYTono()
        publish(true)
        normalize()
        artwork()
        app.refreshWidget()
        actualizarMosaico()
    }

    override fun onPlayerError(error: PlaybackException) {
        val cancion = songs[current?.song]
        val nombre = cancion?.title?.ifBlank { cancion.name }.orEmpty()
        Log.e(
            TAG,
            "Error de reproducción code=${error.errorCodeName} song=${cancion?.id} " +
                "title=$nombre",
            error,
        )
        erroresReproduccion++
        clearOverlap()
        val esPermiso =
            error.errorCode == PlaybackException.ERROR_CODE_IO_NO_PERMISSION ||
                generateSequence<Throwable>(error.cause) { it.cause }.any {
                    it is SecurityException
                }
        val indiceSiguiente = main.nextMediaItemIndex
        val haySiguiente =
            indiceSiguiente != C.INDEX_UNSET &&
                indiceSiguiente != main.currentMediaItemIndex
        if (
            !esPermiso &&
                debeSaltarTrasError(error.errorCode, haySiguiente, erroresReproduccion)
        ) {
            app.messages.tryEmit(mensajePistaOmitida(nombre, error.errorCodeName))
            main.seekTo(indiceSiguiente, 0L)
            main.prepare()
            main.play()
            publish(true)
            return
        }
        erroresReproduccion = 0
        val detalle =
            mensajeErrorReproduccion(
                nombre,
                if (esPermiso) PlaybackException.ERROR_CODE_IO_NO_PERMISSION else error.errorCode,
                error.errorCodeName,
            )
        app.errorReproduccion.value = ErrorReproduccion(detalle, formatearTraza(error))
        app.messages.tryEmit(detalle)
        main.pause()
        publish(true)
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) {
            erroresReproduccion = 0
            app.errorReproduccion.value = null
        }
        if (!isPlaying) {
            if (alarmActive) alarmActive = false
            flush()
            clearOverlap()
        }
        lastTick = 0
        publish(true)
        app.refreshWidget()
        actualizarMosaico()
    }

    private fun actualizarMosaico() {
        runCatching {
            android.service.quicksettings.TileService.requestListeningState(
                this,
                android.content.ComponentName(this, PlaybackTileService::class.java),
            )
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (
            sleepEnd &&
                !playWhenReady &&
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM
        )
            sleep(0)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) {
            state.value = state.value.copy(playing = false)
            if (sleepEnd || sleepQueue) sleep(0)
        }
    }

    private fun clearOverlap() {
        overlap?.release()
        overlap = null
        main.volume = gain
    }

    fun inUse(id: String) =
        state.value.let {
            it.current?.song == id ||
                it.entries.getOrNull(it.index + 1)?.song == id && overlap != null
        }

    private fun tick() {
        val now = elapsedRealtime()
        val s = state.value
        val cancion = songs[current?.song]
        val fin = cancion?.let(::finRecorte) ?: Long.MAX_VALUE
        val duracion =
            main.duration.takeIf { it > 0 }
                ?: cancion?.duration?.takeIf { it > 0 }
                ?: fin
        val endMs = minOf(duracion, fin)
        val posicion = main.currentPosition
        val remaining = endMs - posicion
        if (sleepAt > 0 && now >= sleepAt) {
            main.pause()
            sleep(0)
        }
        if (cancion != null && main.isPlaying) {
            val (start, end) = recorte(cancion)
            if (fin < duracion && posicion >= end) {
                if (main.repeatMode == Player.REPEAT_MODE_ONE) {
                    main.seekTo(start)
                } else {
                    val next = main.nextMediaItemIndex
                    if (next >= 0) {
                        val item = main.getMediaItemAt(next)
                        val bridge = overlap
                        val nextSong = item.localConfiguration?.tag as? Song
                        val initial =
                            if (
                                bridge != null &&
                                    bridge.currentMediaItem?.mediaId == item.mediaId
                            )
                                bridge.currentPosition
                            else if (nextSong != null) resumeAt(nextSong) else 0L
                        main.seekTo(next, initial)
                    } else {
                        main.pause()
                        main.seekTo(end)
                        if (sleepEnd || sleepQueue) sleep(0)
                        publish(true)
                    }
                }
                lastTick = elapsedRealtime()
                return
            }
            if (posicion < start) {
                main.seekTo(start)
                lastTick = elapsedRealtime()
                return
            }
        }
        if (
            (sleepEnd || (sleepQueue && !main.hasNextMediaItem())) &&
                remaining in 1..3000 &&
                main.isPlaying
        )
            main.volume = remaining / 3000f
        if (!main.isPlaying) {
            publish()
            return
        }
        val ms = if (lastTick == 0L) 0L else (now - lastTick).coerceAtMost(1000)
        lastTick = now
        pending += ms
        heard += ms
        if (pending >= 10000) flush()
        if (s.b != null && main.currentPosition >= s.b) seek(s.a ?: 0)
        val length = (options["fade"]?.toLongOrNull() ?: 0).coerceIn(0, 12) * 1000
        val next = main.nextMediaItemIndex
        if (sleepAt > 0 && sleepAt - now in 0..5000) {
            if (overlap != null) clearOverlap()
            main.volume = gain * (sleepAt - now) / 5000f
        } else if (
            !sleepEnd &&
                !alarmActive &&
                s.b == null &&
                next >= 0 &&
                remaining in 1..length &&
                main.repeatMode != Player.REPEAT_MODE_ONE &&
                fade?.isActive != true
        ) {
            val item = main.getMediaItemAt(next)
            if (overlap?.currentMediaItem?.mediaId != item.mediaId) {
                clearOverlap()
                val nextSong = item.localConfiguration?.tag as? Song
                val initial = if (nextSong != null) resumeAt(nextSong) else 0L
                overlap =
                    player(secondEq, "overlap").apply {
                        setMediaItem(item)
                        if (initial > 0) seekTo(initial)
                        volume = 0f
                        playbackParameters = main.playbackParameters
                        skipSilenceEnabled = main.skipSilenceEnabled
                        prepare()
                        play()
                    }
            }
            overlap
                ?.takeIf { it.isPlaying }
                ?.let {
                    val t = (1f - remaining.toFloat() / length).coerceIn(0f, 1f)
                    main.volume = gain * (1 - t)
                    it.volume = t
                }
        } else if (overlap != null) clearOverlap()
        if (
            alarmActive &&
                main.isPlaying &&
                fade?.isActive != true &&
                overlap == null &&
                sleepAt == 0L &&
                !sleepEnd &&
                s.b == null
        ) {
            main.volume = gain * gradualAlarmVolume(now - alarmStart, alarmRampMs)
        }
        publish(now - lastPersist > 5000)
    }

    override fun onDestroy() {
        flush()
        publish(true)
        app.playback.compareAndSet(this, null)
        scope.cancel()
        main.removeListener(this)
        audioCallback?.let { callback ->
            runCatching { audioManager?.unregisterAudioDeviceCallback(callback) }
        }
        audioCallback = null
        clearOverlap()
        eq.setVisualizadorActivo(false)
        eq.setKaraoke(false)
        bass?.release()
        spatial?.release()
        session.release()
        main.release()
        super.onDestroy()
    }
}
