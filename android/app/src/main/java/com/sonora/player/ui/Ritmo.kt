@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.sonora.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.player.data.*
import com.sonora.player.domain.BPM_MAXIMO
import com.sonora.player.domain.BPM_MINIMO
import com.sonora.player.domain.ZonaRitmo
import com.sonora.player.domain.normalizarBpm

@Composable
fun SeccionMezclaRitmo(a: Actions, visible: List<Song>) {
    val ritmos by a.vm.ritmos.collectAsStateWithLifecycle()
    val progreso by a.vm.ritmoProgreso.collectAsStateWithLifecycle()
    val analizadas =
        remember(visible, ritmos) {
            visible.mapNotNull { cancion ->
                cancion.bpmConocido(ritmos)?.let { bpm -> cancion to bpm }
            }
        }
    val pendientes =
        remember(visible, ritmos) { visible.pendientesRitmo(ritmos).size }
    var corregir by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<Pair<Song, Int>?>(null) }

    Heading("Mezcla por ritmo (BPM)")
    Text(
        "Analiza el ritmo de tus canciones para mezclar temas con tempos parecidos. " +
            "El cálculo se hace una sola vez por canción, en segundo plano y solo cuando lo inicias.",
        color = muted,
        fontSize = 13.sp,
    )
    Spacer(Modifier.height(8.dp))
    progreso?.let { estado ->
        Column(
            Modifier.fillMaxWidth()
                .background(panel, round)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Label(
                "Analizando ${estado.actual} de ${estado.total}: ${estado.cancion}",
                true,
                Color.White,
            )
            LinearProgressIndicator(
                progress = {
                    if (estado.total > 0) estado.actual.toFloat() / estado.total else 0f
                },
                modifier = Modifier.fillMaxWidth().height(5.dp),
                color = accent,
                trackColor = Color.White.copy(alpha = 0.12f),
            )
            Text(
                "Puedes seguir usando Sonora mientras termina el análisis.",
                color = muted,
                fontSize = 12.sp,
            )
        }
    } ?: Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = { a.vm.analizarRitmo(visible) },
            enabled = pendientes > 0,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                when {
                    pendientes == 0 -> "BPM analizado"
                    pendientes == visible.size -> "Analizar ritmo"
                    else -> "Analizar ritmo ($pendientes)"
                }
            )
        }
        if (analizadas.isNotEmpty()) {
            OutlinedButton(onClick = { corregir = true }) {
                Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Corregir")
            }
        }
    }

    if (analizadas.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ZonaRitmo.entries.forEach { zona ->
                val canciones =
                    analizadas
                        .filter { (_, bpm) -> ZonaRitmo.de(bpm) == zona }
                        .sortedBy { (_, bpm) -> bpm }
                if (canciones.isNotEmpty()) {
                    Row(
                        Modifier.clip(round)
                            .background(panel)
                            .clickable {
                                a.player?.start(
                                    canciones.map { it.first },
                                    0,
                                    "Ritmo · ${zona.etiqueta}",
                                )
                                a.navigate("Reproductor")
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Label("${zona.etiqueta} · ${canciones.size}", true, Color.White)
                            Label(zona.detalle, true)
                        }
                    }
                }
            }
        }
    } else if (progreso == null) {
        Spacer(Modifier.height(6.dp))
        Text(
            "Aún no hay canciones con BPM analizado.",
            color = muted,
            fontSize = 12.sp,
        )
    }

    if (corregir) {
        AlertDialog(
            onDismissRequest = { corregir = false },
            title = { Text("BPM de las canciones") },
            text = {
                if (analizadas.isEmpty()) {
                    Text("No hay canciones analizadas.")
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(analizadas, key = { it.first.id }) { (cancion, bpm) ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                    Label(
                                        cancion.title.ifBlank { cancion.name },
                                        color = Color.White,
                                    )
                                    Label(
                                        cancion.artist.ifBlank { "Artista desconocido" },
                                        true,
                                    )
                                }
                                Text(
                                    "$bpm BPM",
                                    color = accent,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                IconButton(onClick = { editando = cancion to bpm }) {
                                    Icon(Icons.Rounded.Edit, "Corregir BPM de ${cancion.title}")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton({ corregir = false }) { Text("Cerrar") } },
        )
    }

    editando?.let { (cancion, bpmActual) ->
        DialogoCorregirBpm(
            cancion = cancion,
            bpmActual = bpmActual,
            guardar = { valor ->
                a.vm.corregirRitmo(cancion, valor)
                editando = null
            },
            cerrar = { editando = null },
        )
    }
}

@Composable
private fun DialogoCorregirBpm(
    cancion: Song,
    bpmActual: Int,
    guardar: (Int) -> Unit,
    cerrar: () -> Unit,
) {
    var texto by rememberSaveable(cancion.id, bpmActual) { mutableStateOf(bpmActual.toString()) }
    val valor = texto.toIntOrNull()
    val valido = valor != null && normalizarBpm(valor) != null
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text("Corregir BPM") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(cancion.title.ifBlank { cancion.name })
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it.filter(Char::isDigit).take(3) },
                    singleLine = true,
                    label = { Text("BPM ($BPM_MINIMO a $BPM_MAXIMO)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = texto.isNotEmpty() && !valido,
                )
                if (texto.isNotEmpty() && !valido) {
                    Text(
                        "Escribe un valor entre $BPM_MINIMO y $BPM_MAXIMO.",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (valido) guardar(valor!!) },
                enabled = valido,
            ) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(cerrar) { Text("Cancelar") } },
    )
}
