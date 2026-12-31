package com.sonora.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.sonora.player.data.Song
import com.sonora.player.data.location
import kotlin.random.Random
import kotlinx.coroutines.delay

internal const val DURACION_FRAGMENTO_ADIVINA_MS = 10_000L

internal data class RondaAdivina(
    val correcta: Song,
    val opciones: List<Song>,
    val inicioMs: Long,
    val finMs: Long,
)

internal fun crearRondaAdivina(
    canciones: List<Song>,
    usadas: Set<String> = emptySet(),
    random: Random = Random.Default,
): RondaAdivina? {
    val elegibles = canciones.filter { it.available && it.duration >= DURACION_FRAGMENTO_ADIVINA_MS }
    if (elegibles.size < 4) return null
    val pool = elegibles.filterNot { it.id in usadas }.ifEmpty { elegibles }
    val correcta = pool.random(random)
    val distractores =
        elegibles.filter { it.id != correcta.id }.shuffled(random).take(3)
    val opciones = (distractores + correcta).shuffled(random)
    val margenInicio = (correcta.duration * 0.15).toLong()
    val margenFin = (correcta.duration * 0.65).toLong().coerceAtLeast(margenInicio)
    val maxInicio = (correcta.duration - DURACION_FRAGMENTO_ADIVINA_MS).coerceAtLeast(0L)
    val limiteSuperior = minOf(margenFin, maxInicio).coerceAtLeast(minOf(margenInicio, maxInicio))
    val inicio =
        if (limiteSuperior > minOf(margenInicio, maxInicio)) {
            random.nextLong(minOf(margenInicio, maxInicio), limiteSuperior + 1)
        } else {
            minOf(margenInicio, maxInicio)
        }
    return RondaAdivina(
        correcta = correcta,
        opciones = opciones,
        inicioMs = inicio,
        finMs = inicio + DURACION_FRAGMENTO_ADIVINA_MS,
    )
}

@Composable
fun PantallaAdivinaCancion(a: Actions) {
    val contexto = LocalContext.current
    val visibles = remember(a.songs) { a.songs.filter { it.available } }
    var usadas by remember { mutableStateOf<Set<String>>(emptySet()) }
    var ronda by remember { mutableStateOf(crearRondaAdivina(visibles)) }
    var elegida by remember { mutableStateOf<String?>(null) }
    var puntaje by remember { mutableIntStateOf(0) }
    var racha by remember { mutableIntStateOf(0) }
    var jugadas by remember { mutableIntStateOf(0) }
    var reproduciendo by remember { mutableStateOf(false) }

    val reproductorJuego = remember { ExoPlayer.Builder(contexto).build() }

    DisposableEffect(reproductorJuego) {
        onDispose { reproductorJuego.release() }
    }

    fun reproducirFragmento(actual: RondaAdivina) {
        if (a.state.playing) a.player?.toggle()
        reproductorJuego.setMediaItem(MediaItem.fromUri(actual.correcta.location))
        reproductorJuego.prepare()
        reproductorJuego.seekTo(actual.inicioMs)
        reproductorJuego.play()
        reproduciendo = true
    }

    LaunchedEffect(reproduciendo, ronda) {
        val actual = ronda ?: return@LaunchedEffect
        if (!reproduciendo) return@LaunchedEffect
        while (reproduciendo) {
            if (reproductorJuego.currentPosition >= actual.finMs) {
                reproductorJuego.pause()
                reproduciendo = false
                break
            }
            delay(100)
        }
    }

    fun siguienteRonda() {
        reproductorJuego.pause()
        reproduciendo = false
        val siguienteUsadas =
            if (ronda != null) usadas + ronda!!.correcta.id else usadas
        val nueva = crearRondaAdivina(visibles, siguienteUsadas)
        usadas = if (siguienteUsadas.size >= visibles.size) emptySet() else siguienteUsadas
        ronda = nueva
        elegida = null
        if (nueva != null) reproducirFragmento(nueva)
    }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val actual = ronda
        if (actual == null) {
            SeccionAjustesCard("Biblioteca insuficiente") {
                Label("Necesitas al menos 4 canciones de más de 10 segundos para jugar.", true)
            }
            return
        }

        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(panel)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$puntaje", color = accent, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Label("Puntaje", true)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$racha", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Label("Racha", true)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$jugadas", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Label("Rondas", true)
            }
        }

        SeccionAjustesCard("Escucha el fragmento") {
            Label("No altera tu cola, historial ni estadísticas.", true)
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = {
                    if (reproduciendo) {
                        reproductorJuego.pause()
                        reproduciendo = false
                    } else {
                        reproducirFragmento(actual)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(
                    if (reproduciendo) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    null,
                )
                Spacer(Modifier.width(8.dp))
                Text(if (reproduciendo) "Pausar fragmento" else "Reproducir 10 segundos")
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            actual.opciones.forEach { opcion ->
                val esCorrecta = opcion.id == actual.correcta.id
                val fueElegida = elegida == opcion.id
                val colorFondo =
                    when {
                        elegida == null -> panel
                        esCorrecta -> accent.copy(alpha = 0.24f)
                        fueElegida -> Color(0xFFFF5E6C).copy(alpha = 0.22f)
                        else -> panel.copy(alpha = 0.6f)
                    }
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(colorFondo)
                        .clickable(enabled = elegida == null) {
                            elegida = opcion.id
                            jugadas++
                            if (esCorrecta) {
                                puntaje += 10 + (racha * 2)
                                racha++
                            } else {
                                racha = 0
                            }
                            reproductorJuego.pause()
                            reproduciendo = false
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Label(opcion.title)
                        Label(opcion.artist.ifBlank { opcion.name }, true)
                    }
                    if (elegida != null && esCorrecta) {
                        Icon(Icons.Rounded.Check, "Correcta", tint = accent)
                    } else if (elegida != null && fueElegida) {
                        Icon(Icons.Rounded.Close, "Incorrecta", tint = Color(0xFFFF5E6C))
                    }
                }
            }
        }

        if (elegida != null) {
            Button(
                onClick = { siguienteRonda() },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("Siguiente ronda")
            }
        }

        OutlinedButton(
            onClick = {
                puntaje = 0
                racha = 0
                jugadas = 0
                usadas = emptySet()
                siguienteRonda()
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Reiniciar puntaje")
        }
    }
}
