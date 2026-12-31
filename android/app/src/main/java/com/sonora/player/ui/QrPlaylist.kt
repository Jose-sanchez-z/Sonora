package com.sonora.player.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.sonora.player.data.*
import com.sonora.player.domain.clock
import com.sonora.player.util.compartirQrPlaylist
import com.sonora.player.util.generarQrBitmap

@Composable
fun PantallaCompartirQr(a: Actions) {
    val compartida = a.vm.playlistQr.value
    if (compartida == null) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Text("No hay una playlist seleccionada.")
            Spacer(Modifier.height(12.dp))
            Button(onClick = a.back) { Text("Volver") }
        }
        return
    }
    val fragmentos = remember(compartida) { crearFragmentosPlaylistQr(compartida.titulo, compartida.canciones) }
    var indice by rememberSaveable(compartida.titulo, fragmentos.size) { mutableIntStateOf(0) }
    val posicion = indice.coerceIn(0, fragmentos.lastIndex)
    val fragmento = fragmentos[posicion]
    val codigo = remember(fragmento) { codificarFragmentoQr(fragmento) }
    val bitmap = remember(codigo) { generarQrBitmap(codigo) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Heading(compartida.titulo)
        Label(
            if (fragmentos.size == 1) "${compartida.canciones.size} canciones en un solo QR"
            else "${compartida.canciones.size} canciones en ${fragmentos.size} códigos QR",
            true,
        )
        Spacer(Modifier.height(8.dp))
        if (fragmentos.size > 1) {
            Label(
                "Código ${posicion + 1} de ${fragmentos.size} · ${fragmento.canciones.size} canciones",
                false,
                accent,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (bitmap != null) {
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val lado = minOf(maxWidth * .82f, 330.dp)
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription =
                        "Código QR ${posicion + 1} de ${fragmentos.size} de la playlist ${compartida.titulo}",
                    modifier =
                        Modifier.size(lado)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White),
                    contentScale = ContentScale.Fit,
                )
            }
        } else {
            Text(
                "No se pudo generar el código QR.",
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp,
            )
        }
        if (fragmentos.size > 1) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { indice = (posicion - 1).coerceAtLeast(0) },
                    enabled = posicion > 0,
                ) {
                    Text("Anterior")
                }
                Text(
                    "${posicion + 1} / ${fragmentos.size}",
                    Modifier.padding(horizontal = 16.dp),
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedButton(
                    onClick = { indice = (posicion + 1).coerceAtMost(fragmentos.lastIndex) },
                    enabled = posicion < fragmentos.lastIndex,
                ) {
                    Text("Siguiente")
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Muestra o comparte todos los códigos; la otra persona debe escanearlos hasta completar la playlist.",
                color = muted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                a.vm.task {
                    a.app.compartirQrPlaylist(
                        contenido = codigo,
                        archivo = "sonora-qr-${posicion + 1}-${fragmentos.size}.png",
                        titulo = "Compartir ${compartida.titulo}",
                    )
                }
            },
            enabled = bitmap != null,
        ) {
            Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (fragmentos.size == 1) "Compartir QR" else "Compartir este QR")
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "El QR solo contiene el título de la playlist y los datos de cada canción: título, artista y duración. No incluye archivos de audio.",
            color = muted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
fun PantallaEscanearQr(a: Actions) {
    val visibles = remember(a.songs, a.people, a.prefs) { a.songs.visibles(a.people, a.prefs) }
    var fragmentos by remember { mutableStateOf<Map<Int, FragmentoPlaylistQr>>(emptyMap()) }
    var error by remember { mutableStateOf<String?>(null) }
    val lector =
        rememberLauncherForActivityResult(ScanContract()) { resultado ->
            val contenido = resultado.contents
            if (contenido != null) {
                val fragmento = decodificarFragmentoQr(contenido)
                if (fragmento == null) {
                    error = "Este código no contiene una playlist válida de Sonora."
                } else {
                    val base = fragmentos.values.firstOrNull()
                    if (base != null &&
                        (base.titulo != fragmento.titulo || base.total != fragmento.total)
                    ) {
                        error =
                            "Este QR pertenece a otra playlist. Pulsa \"Empezar de nuevo\" para escanearla."
                    } else {
                        error = null
                        fragmentos = fragmentos + (fragmento.indice to fragmento)
                    }
                }
            }
        }
    fun escanear() {
        val opciones =
            ScanOptions()
                .setDesiredBarcodeFormats(BarcodeFormat.QR_CODE.name)
                .setPrompt("Apunta al QR de la playlist")
                .setBeepEnabled(false)
                .setOrientationLocked(false)
        lector.launch(opciones)
    }
    val completa = remember(fragmentos) { unirFragmentosQr(fragmentos.values) }
    val resultado =
        remember(completa, visibles) { completa?.let { resultadoPlaylistQr(it, visibles) } }

    if (resultado == null) {
        val base = fragmentos.values.firstOrNull()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
        ) {
            Heading("Escanear playlist por QR")
            Text(
                "Escanea el código QR que te compartieron. Si la playlist está dividida en varios códigos, escanéalos todos.",
                color = muted,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(12.dp))
            if (base != null) {
                Column(
                    Modifier.fillMaxWidth().background(panel, round).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Label(base.titulo, color = Color.White)
                    Text(
                        "Fragmentos escaneados: ${fragmentos.size} de ${base.total}",
                        color = accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    LinearProgressIndicator(
                        progress = {
                            if (base.total > 0) fragmentos.size.toFloat() / base.total else 0f
                        },
                        modifier = Modifier.fillMaxWidth().height(5.dp),
                        color = accent,
                        trackColor = Color.White.copy(alpha = .12f),
                    )
                    Text(
                        "Vuelve a pulsar el botón para escanear el siguiente código.",
                        color = muted,
                        fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            error?.let {
                Text(
                    it,
                    color = Color(0xFFFF7676),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            Button(onClick = ::escanear, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (fragmentos.isEmpty()) "Escanear QR" else "Escanear otro fragmento"
                )
            }
            if (fragmentos.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        fragmentos = emptyMap()
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Empezar de nuevo")
                }
            }
        }
    } else {
        val datos = resultado
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            item {
                Column {
                    Text(
                        "Playlist encontrada",
                        color = accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Heading(datos.titulo)
                    Text(
                        "${datos.disponibles.size} disponibles · ${datos.faltantes.size} faltantes",
                        color = muted,
                        fontSize = 13.sp,
                    )
                    if (datos.disponibles.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                a.player?.start(
                                    datos.disponibles,
                                    0,
                                    "QR · ${datos.titulo}",
                                )
                                a.navigate("Reproductor")
                            },
                            enabled = a.player != null,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reproducir disponibles")
                        }
                    }
                }
            }
            if (datos.disponibles.isNotEmpty()) {
                item { Heading("Disponibles (${datos.disponibles.size})") }
                itemsIndexed(datos.disponibles, key = { indice, s -> "disponible:$indice:${s.id}" }) {
                    indice,
                    cancion ->
                    SongRow(
                        cancion,
                        a.state.current?.song == cancion.id,
                        click = {
                            a.player?.start(
                                datos.disponibles,
                                indice,
                                "QR · ${datos.titulo}",
                            )
                        },
                        more = { a.menu(cancion) },
                    )
                }
            }
            if (datos.faltantes.isNotEmpty()) {
                item {
                    Column {
                        Heading("Faltantes (${datos.faltantes.size})")
                        Text(
                            "Estas canciones no están en tu biblioteca.",
                            color = muted,
                            fontSize = 13.sp,
                        )
                    }
                }
                itemsIndexed(datos.faltantes, key = { indice, c -> "falta:$indice:${c.titulo}:${c.artista}" }) {
                    _,
                    cancion ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(44.dp)
                                .background(panel, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.MusicNote,
                                null,
                                Modifier.size(22.dp),
                                tint = muted,
                            )
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Label(cancion.titulo)
                            Label(cancion.artista.ifBlank { "Artista desconocido" }, true)
                        }
                        if (cancion.duracionMs > 0) {
                            Label(cancion.duracionMs.clock(), true)
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(16.dp))
                OutlinedButton(
                    onClick = {
                        fragmentos = emptyMap()
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Escanear otra playlist")
                }
            }
        }
    }
}
