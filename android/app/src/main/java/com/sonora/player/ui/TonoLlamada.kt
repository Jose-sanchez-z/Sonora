package com.sonora.player.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.sonora.player.data.Song
import com.sonora.player.data.guardarFragmentoComoTono
import com.sonora.player.data.location
import com.sonora.player.data.validarRangoTono
import com.sonora.player.domain.clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaTonoLlamada(a: Actions, cancion: Song) {
    val contexto = LocalContext.current
    val scope = rememberCoroutineScope()
    val duracionTotal = cancion.duration.coerceAtLeast(1_000L)
    val topeInicial = minOf(30_000L, duracionTotal)

    var inicioMs by rememberSaveable(cancion.id) { mutableStateOf(0L) }
    var finMs by rememberSaveable(cancion.id) { mutableStateOf(topeInicial) }
    var esAlarma by rememberSaveable(cancion.id) { mutableStateOf(false) }
    var reproduciendoPreview by remember { mutableStateOf(false) }
    var guardando by remember { mutableStateOf(false) }

    val reproductorPreview = remember(cancion.id) {
        ExoPlayer.Builder(contexto).build().apply {
            setMediaItem(MediaItem.fromUri(cancion.location))
            prepare()
        }
    }

    DisposableEffect(reproductorPreview) {
        onDispose { reproductorPreview.release() }
    }

    LaunchedEffect(reproduciendoPreview, inicioMs, finMs) {
        if (!reproduciendoPreview) return@LaunchedEffect
        while (reproduciendoPreview) {
            if (reproductorPreview.currentPosition >= finMs) {
                reproductorPreview.pause()
                reproduciendoPreview = false
                break
            }
            delay(100)
        }
    }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(panel)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(cancion, Modifier.size(64.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Label(cancion.title)
                Label(cancion.artist.ifBlank { cancion.name }, true)
                Label("Duración total: ${duracionTotal.clock()}", true)
            }
        }

        SeccionAjustesCard("Fragmento seleccionado") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Label("Inicio: ${inicioMs.clock()}", true)
                Label("Fin: ${finMs.clock()}", true)
            }
            RangeSlider(
                value = inicioMs.toFloat()..finMs.toFloat(),
                onValueChange = { rango ->
                    val (nuevoInicio, nuevoFin) =
                        validarRangoTono(
                            rango.start.toLong(),
                            rango.endInclusive.toLong(),
                            duracionTotal,
                        )
                    inicioMs = nuevoInicio
                    finMs = nuevoFin
                },
                valueRange = 0f..duracionTotal.toFloat(),
            )
            Label(
                "Duración del recorte: ${(finMs - inicioMs).clock()} (máx. 45 s)",
                true,
                accent,
            )
        }

        OutlinedButton(
            onClick = {
                if (reproduciendoPreview) {
                    reproductorPreview.pause()
                    reproduciendoPreview = false
                } else {
                    reproductorPreview.seekTo(inicioMs)
                    reproductorPreview.play()
                    reproduciendoPreview = true
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(
                if (reproduciendoPreview) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                null,
            )
            Spacer(Modifier.width(8.dp))
            Text(if (reproduciendoPreview) "Detener vista previa" else "Escuchar vista previa")
        }

        SeccionAjustesCard("Guardar como") {
            Chips(
                listOf("Tono de llamada", "Alarma"),
                if (esAlarma) "Alarma" else "Tono de llamada",
            ) { eleccion ->
                esAlarma = eleccion == "Alarma"
            }
            Text(
                "La canción original no se modifica. Se creará un archivo independiente.",
                color = muted,
                fontSize = 13.sp,
            )
        }

        Button(
            onClick = {
                if (!Settings.System.canWrite(contexto)) {
                    a.vm.message("Concede permiso para modificar ajustes del sistema y vuelve a pulsar")
                    val intent =
                        Intent(
                            Settings.ACTION_MANAGE_WRITE_SETTINGS,
                            Uri.parse("package:${contexto.packageName}"),
                        )
                    runCatching { contexto.startActivity(intent) }
                    return@Button
                }
                guardando = true
                reproductorPreview.pause()
                reproduciendoPreview = false
                scope.launch {
                    val resultado =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                guardarFragmentoComoTono(
                                    contexto,
                                    cancion,
                                    inicioMs,
                                    finMs,
                                    esAlarma,
                                )
                            }
                        }
                    guardando = false
                    resultado
                        .onSuccess {
                            a.vm.message(
                                if (esAlarma) "Alarma guardada y activada"
                                else "Tono de llamada guardado y activado"
                            )
                        }
                        .onFailure {
                            a.vm.message(it.localizedMessage ?: "No se pudo guardar el tono")
                        }
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            enabled = !guardando,
        ) {
            if (guardando) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Guardando…")
            } else {
                Text(if (esAlarma) "Guardar como alarma" else "Guardar como tono")
            }
        }
    }
}
