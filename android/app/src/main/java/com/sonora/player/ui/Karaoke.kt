package com.sonora.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.player.data.Song
import com.sonora.player.domain.Line
import com.sonora.player.domain.parseLyrics

@Composable
fun PantallaKaraoke(a: Actions, cancion: Song) {
    val player = a.player
    var atenuarVoz by remember { mutableStateOf(true) }

    DisposableEffect(player, atenuarVoz) {
        player?.setKaraokeActivo(atenuarVoz)
        onDispose { player?.setKaraokeActivo(false) }
    }

    val lineas by
        produceState(emptyList<Line>(), cancion.id) {
            value = parseLyrics(a.vm.db.lyrics(cancion.id)?.body.orEmpty())
        }
    val offset = a.personal(cancion).offset
    val indiceActivo =
        lineas
            .indexOfLast { it.ms >= 0 && it.ms <= a.position - offset }
            .coerceAtLeast(0)
    val estadoLista = rememberLazyListState()

    LaunchedEffect(indiceActivo, lineas.size) {
        if (lineas.isNotEmpty()) {
            estadoLista.animateScrollToItem((indiceActivo - 1).coerceAtLeast(0))
        }
    }

    Column(
        Modifier.fillMaxSize().padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(panel)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label("Atenuar voz (estéreo)")
                    Label("Reduce la voz centrada en pistas estéreo", true)
                }
                Switch(atenuarVoz, { atenuarVoz = it })
            }
            Text(
                "Aviso: el resultado varía según la canción y su mezcla original.",
                color = accent,
                fontSize = 12.sp,
            )
        }

        if (lineas.isEmpty()) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label("Esta canción aún no tiene letra")
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { a.navigate("Letras") }) {
                    Text("Añadir o buscar letra")
                }
            }
        } else {
            LazyColumn(
                state = estadoLista,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(lineas) { i, linea ->
                    val esActual = i == indiceActivo
                    Text(
                        linea.text,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        textAlign = TextAlign.Center,
                        fontSize = if (esActual) 28.sp else 19.sp,
                        lineHeight = if (esActual) 34.sp else 25.sp,
                        fontWeight = if (esActual) FontWeight.Black else FontWeight.SemiBold,
                        color = if (esActual) Color.White else muted.copy(alpha = 0.65f),
                    )
                }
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
    }
}
