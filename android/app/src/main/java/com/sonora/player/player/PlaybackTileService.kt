package com.sonora.player.player

import android.content.ComponentName
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.sonora.player.R
import com.sonora.player.Sonora
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class PlaybackTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val app
        get() = application as Sonora

    override fun onStartListening() {
        super.onStartListening()
        scope.launch { actualizarMosaico() }
    }

    override fun onClick() {
        super.onClick()
        scope.launch { alternarReproduccion() }
    }

    private suspend fun alternarReproduccion() {
        val futuro =
            runCatching {
                    MediaController.Builder(
                            this,
                            SessionToken(this, ComponentName(this, PlaybackService::class.java)),
                        )
                        .buildAsync()
                }
                .getOrNull() ?: return
        try {
            runCatching { withContext(Dispatchers.IO) { futuro.get(8, TimeUnit.SECONDS) } }
            val servicio =
                withTimeoutOrNull(5000L) { app.playback.filterNotNull().first() } ?: return
            if (servicio.state.value.current == null) servicio.resumeSession()
            else servicio.toggle()
            delay(250)
            actualizarMosaico()
        } finally {
            MediaController.releaseFuture(futuro)
        }
    }

    private suspend fun actualizarMosaico() {
        val mosaico = qsTile ?: return
        val estado =
            app.playback.value?.state?.value
                ?: withContext(Dispatchers.IO) {
                    app.db.snapshot()?.let { runCatching { decode(it) }.getOrNull() }
                }
        val cancion =
            estado?.current?.song?.let { id ->
                withContext(Dispatchers.IO) { app.db.song(id) }
            }
        val sonando = estado?.playing == true
        mosaico.icon = Icon.createWithResource(this, R.drawable.ic_stat_sonora)
        mosaico.label = if (sonando) "Pausar" else "Reproducir"
        mosaico.subtitle = cancion?.title ?: "Sonora"
        mosaico.state =
            when {
                cancion == null -> Tile.STATE_INACTIVE
                sonando -> Tile.STATE_ACTIVE
                else -> Tile.STATE_INACTIVE
            }
        mosaico.updateTile()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
