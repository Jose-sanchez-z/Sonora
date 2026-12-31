package com.sonora.player.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.palette.graphics.Palette
import com.sonora.player.data.Song
import com.sonora.player.util.art
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun PantallaVisualizador(a: Actions, cancion: Song) {
    val cicloVida = LocalLifecycleOwner.current.lifecycle
    val player = a.player
    val colorBase = accent
    var visible by remember { mutableStateOf(cicloVida.currentState.isAtLeast(Lifecycle.State.STARTED)) }

    DisposableEffect(cicloVida, player) {
        val observer = LifecycleEventObserver { _, evento ->
            when (evento) {
                Lifecycle.Event.ON_START -> {
                    visible = true
                    player?.setVisualizadorActivo(true)
                }
                Lifecycle.Event.ON_STOP -> {
                    visible = false
                    player?.setVisualizadorActivo(false)
                }
                else -> Unit
            }
        }
        cicloVida.addObserver(observer)
        if (visible) player?.setVisualizadorActivo(true)
        onDispose {
            cicloVida.removeObserver(observer)
            player?.setVisualizadorActivo(false)
        }
    }

    val coloresCaratula by
        produceState(
            initialValue = listOf(colorBase, colorBase.copy(alpha = 0.5f)),
            cancion.id,
            cancion.generation,
            colorBase,
        ) {
            value =
                withContext(Dispatchers.IO) {
                    val bitmap =
                        a.app.art(cancion)?.let { BitmapFactory.decodeFile(it.path) }
                            ?: return@withContext listOf(colorBase, colorBase.copy(alpha = 0.45f))
                    val paleta = Palette.from(bitmap).generate()
                    val primario =
                        Color(
                            paleta.getVibrantColor(
                                paleta.getDominantColor(colorBase.toArgb())
                            )
                        )
                    val secundario =
                        Color(
                            paleta.getLightVibrantColor(
                                paleta.getMutedColor(colorBase.copy(alpha = 0.55f).toArgb())
                            )
                        )
                    listOf(primario, secundario)
                }
        }

    var niveles by remember { mutableStateOf(FloatArray(24)) }
    LaunchedEffect(visible, player) {
        if (!visible || player == null) return@LaunchedEffect
        while (visible) {
            niveles = player.nivelesVisualizador.copyOf()
            delay(40)
        }
    }

    Column(
        Modifier.fillMaxSize().padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        Cover(cancion, Modifier.size(160.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(cancion.title)
            Label(cancion.artist.ifBlank { cancion.name }, true)
        }

        val pincel = Brush.verticalGradient(coloresCaratula)
        Canvas(
            Modifier.fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(panel)
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            val cantidad = niveles.size.coerceAtLeast(1)
            val espacio = size.width / cantidad
            val anchoBarra = (espacio * 0.62f).coerceAtLeast(4f)
            val radio = CornerRadius(anchoBarra / 2f, anchoBarra / 2f)
            for (i in 0 until cantidad) {
                val energia = niveles[i].coerceIn(0.05f, 1f)
                val alto = size.height * energia
                val x = i * espacio + (espacio - anchoBarra) / 2f
                val y = size.height - alto
                drawRoundRect(
                    brush = pincel,
                    topLeft = Offset(x, y),
                    size = Size(anchoBarra, alto),
                    cornerRadius = radio,
                )
            }
        }

        Button(
            onClick = { player?.toggle() },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(
                if (a.state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                null,
            )
            Spacer(Modifier.width(8.dp))
            Text(if (a.state.playing) "Pausar" else "Reproducir")
        }
        Label("Usa el audio del reproductor (sin micrófono) y solo corre en pantalla.", true)
    }
}
