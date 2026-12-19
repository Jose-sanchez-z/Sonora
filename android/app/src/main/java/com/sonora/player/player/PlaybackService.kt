@file:Suppress("DEPRECATION")

package com.sonora.player.player

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Virtualizer
import android.os.SystemClock.elapsedRealtime
import androidx.media3.common.*
import androidx.media3.exoplayer.*
import androidx.media3.exoplayer.audio.*
import androidx.media3.session.*
import com.sonora.player.*
import com.sonora.player.data.*
import com.sonora.player.domain.*
import com.sonora.player.util.art
import com.sonora.player.widget.refreshWidget
import kotlin.math.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackService : MediaSessionService(), Player.Listener {
    private val app
        get() = application as Sonora

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var session: MediaSession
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
    private var songs = emptyMap<String, Song>()
    private var list = emptyList<Entry>()
    val state = MutableStateFlow(SessionState())
    private val index
        get() = if (main.mediaItemCount == 0) -1 else main.currentMediaItemIndex

    private val current
        get() = list.getOrNull(index)

    private val options
        get() = app.settings.value

    private fun player(processor: PlaybackAudioProcessor): ExoPlayer {
        val factory =
            object : DefaultRenderersFactory(this) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): AudioSink =
                    DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(processor)).build()
            }
        return ExoPlayer.Builder(this, factory).build()
    }

    override fun onCreate() {
        super.onCreate()
        main = player(eq)
        main.setAudioAttributes(AudioAttributes.DEFAULT, true)
        main.setHandleAudioBecomingNoisy(true)
        main.setWakeMode(C.WAKE_MODE_LOCAL)
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this).apply {
                setSmallIcon(com.sonora.player.R.drawable.ic_stat_sonora)
            }
        )
        session = MediaSession.Builder(this, main).build()
        main.addListener(this)
        scope.launch {
            val saved = app.db.snapshot()?.let { runCatching { decode(it) }.getOrNull() }
            songs = app.db.songs().first().associateBy { it.id }
            if (saved != null && readable()) restore(saved)
            app.playback.value = this@PlaybackService
            launch { app.settings.collect { configure() } }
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
                            main.replaceMediaItem(i, song.item(entry))
                            if (i == index) artwork()
                        }
                    }
                }
            }
            while (isActive) {
                tick()
                delay(if (main.isPlaying) 100 else 500)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        session.takeIf { controllerInfo.isTrusted || controllerInfo.packageName == packageName }

    fun restore(saved: SessionState) {
        main.pause()
        clearOverlap()
        val filtered = saved.entries.filter { it.song in songs }
        if (filtered.isEmpty()) return
        val i = filtered.indexOf(saved.current)
        list = filtered
        state.value = saved.copy(entries = filtered)
        main.repeatMode = saved.repeat
        main.setMediaItems(
            list.map { songs.getValue(it.song).item(it) },
            i.coerceAtLeast(0),
            if (i < 0) 0 else saved.position,
        )
        main.prepare()
        publish(true)
    }

    private fun publish(write: Boolean = false) {
        val next =
            state.value.copy(
                entries = list,
                index = index,
                playing = main.isPlaying,
                position = main.currentPosition,
                repeat = main.repeatMode,
            )
        state.value = next
        if (write) {
            lastPersist = elapsedRealtime()
            persist?.cancel()
            persist = app.scope.launch { app.db.save(Snapshot(json = next.encode())) }
        }
    }

    fun start(rows: List<Song>, at: Int, source: String) {
        if (at !in rows.indices) return
        clearOverlap()
        songs = songs + rows.associateBy { it.id }
        list = rows.mapIndexed { i, s -> Entry(s.id, source, i) }
        state.value = SessionState()
        main.setMediaItems(rows.mapIndexed { i, s -> s.item(list[i]) }, at, 0)
        main.prepare()
        main.play()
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

    fun insert(entry: Entry, where: Int) {
        val song = songs[entry.song] ?: return
        val i = where.coerceIn(index + 1, list.size)
        list = list.toMutableList().apply { add(i, entry) }
        main.addMediaItem(i, song.item(entry))
        publish(true)
    }

    fun move(from: Int, to: Int) {
        val changed = list.reordered(index, from, to)
        if (changed === list) return
        list = changed
        main.moveMediaItem(from, to)
        publish(true)
    }

    fun nextUp(i: Int) {
        if (i !in index + 1 until list.size) return
        val item = list[i].copy(manual = true)
        list =
            list.toMutableList().apply {
                removeAt(i)
                add(index + 1, item)
            }
        main.moveMediaItem(i, index + 1)
        publish(true)
    }

    fun remove(i: Int) {
        if (i !in index + 1 until list.size) return
        list = list.toMutableList().apply { removeAt(i) }
        main.removeMediaItem(i)
        publish(true)
    }

    fun clear(manualOnly: Boolean) {
        val end = if (manualOnly) list.priorityEnd(index) else list.size
        list = list.take(index + 1) + list.drop(end)
        main.removeMediaItems(index + 1, end)
        publish(true)
    }

    fun shuffle() {
        val start = list.priorityEnd(index)
        val on = !state.value.shuffle
        val suffix = list.drop(start)
        val desired = list.take(start) + if (on) suffix.shuffled() else suffix.sortedBy { it.order }
        val order = list.toMutableList()
        for (i in start until desired.size) {
            if (order[i] == desired[i]) continue
            val old = order.indexOf(desired[i])
            order.add(i, order.removeAt(old))
            main.moveMediaItem(old, i)
        }
        list = desired
        state.value = state.value.copy(shuffle = on)
        publish(true)
    }

    fun repeatMode() {
        main.repeatMode = (main.repeatMode + 1) % 3
        publish(true)
    }

    fun jump(i: Int) {
        if (i in list.indices) {
            main.seekTo(i, 0)
            main.play()
        }
    }

    fun seek(ms: Long) {
        clearOverlap()
        main.seekTo(ms.coerceAtLeast(0))
    }

    fun skip(delta: Int) {
        if (delta > 0) main.seekToNext() else main.seekToPreviousMediaItem()
    }

    fun toggle() {
        fade?.cancel()
        clearOverlap()
        val pause = main.isPlaying
        if (!pause) {
            if (main.playbackState == Player.STATE_ENDED) main.seekTo(0, 0)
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

    private fun configure() {
        val bands =
            options["bands"]?.split(',')?.map {
                it.toDoubleOrNull()?.takeIf { v -> v.isFinite() }?.coerceIn(-12.0, 12.0) ?: 0.0
            }
        val values = bands?.takeIf { it.size == 5 }?.toDoubleArray() ?: DoubleArray(5)
        eq.setBands(values)
        secondEq.setBands(values)
        main.playbackParameters =
            PlaybackParameters(
                options["speed"]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(.5f, 2f)
                    ?: 1f,
                options["pitch"]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(.5f, 2f) ?: 1f,
            )
        fun strength(key: String) = (options[key]?.toIntOrNull() ?: 0).coerceIn(0, 1000).toShort()
        runCatching {
            bass?.apply {
                setStrength(strength("bass"))
                enabled = strength("bass") > 0
            }
        }
        runCatching {
            spatial?.apply {
                setStrength(strength("space"))
                enabled = strength("space") > 0
            }
        }
        normalize()
    }

    val hasBass
        get() = bass != null

    val hasSpace
        get() = spatial != null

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
            if (overlap == null && fade?.isActive != true) main.volume = gain
        }
    }

    private fun artwork() {
        val e = current ?: return
        val song = songs[e.song] ?: return
        scope.launch {
            val file = art(song)
            if (current == e && songs[e.song] == song && file != null)
                main.replaceMediaItem(index, song.item(e, file.path))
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

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        flush()
        heard = 0
        counted = false
        lastTick = 0
        val bridge = overlap
        if (
            bridge != null &&
                bridge.currentMediaItem?.mediaId == mediaItem?.mediaId &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
        )
            main.seekTo(bridge.currentPosition)
        clearOverlap()
        state.value = state.value.copy(a = null, b = null)
        publish(true)
        normalize()
        artwork()
        app.refreshWidget()
    }

    override fun onPlayerError(error: PlaybackException) {
        app.messages.tryEmit("No se puede reproducir la pista. Comprueba el acceso al archivo.")
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (!isPlaying) {
            flush()
            clearOverlap()
        }
        lastTick = 0
        publish(true)
        app.refreshWidget()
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
        val remaining = main.duration - main.currentPosition
        val s = state.value
        if (sleepAt > 0 && now >= sleepAt) {
            main.pause()
            sleep(0)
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
        val ms = if (lastTick == 0L) 0L else (now - lastTick).coerceAtMost(500)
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
                s.b == null &&
                next >= 0 &&
                remaining in 1..length &&
                main.repeatMode != Player.REPEAT_MODE_ONE &&
                fade?.isActive != true
        ) {
            val item = main.getMediaItemAt(next)
            if (overlap?.currentMediaItem?.mediaId != item.mediaId) {
                clearOverlap()
                overlap =
                    player(secondEq).apply {
                        setMediaItem(item)
                        volume = 0f
                        playbackParameters = main.playbackParameters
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
        publish(now - lastPersist > 5000)
    }

    override fun onDestroy() {
        flush()
        publish(true)
        app.playback.value = null
        scope.cancel()
        main.removeListener(this)
        clearOverlap()
        bass?.release()
        spatial?.release()
        session.release()
        main.release()
        super.onDestroy()
    }
}
