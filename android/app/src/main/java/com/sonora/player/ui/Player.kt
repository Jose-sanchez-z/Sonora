@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
)

package com.sonora.player.ui

import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import com.sonora.player.*
import com.sonora.player.data.*
import com.sonora.player.domain.*
import com.sonora.player.player.*
import com.sonora.player.util.*
import kotlin.math.*
import kotlinx.coroutines.*

@Composable
fun Modifier.swipe(a: Actions, mini: Boolean): Modifier {
    val actions by rememberUpdatedState(a)
    return pointerInput(mini) {
        var x = 0f
        var y = 0f
        detectDragGestures(
            onDragStart = {
                x = 0f
                y = 0f
            },
            onDragEnd = {
                when {
                    abs(x) > abs(y) && abs(x) > 55.dp.toPx() ->
                        actions.player?.skip(if (x < 0) 1 else -1)
                    y > 65.dp.toPx() && !mini -> actions.back()
                    y < -55.dp.toPx() && mini -> actions.navigate("Reproductor")
                }
            },
        ) { change, amount ->
            change.consume()
            x += amount.x
            y += amount.y
        }
    }
}

@Composable
fun Mini(a: Actions, s: Song) {
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(round)
            .background(lerp(panel, accent, .16f))
            .swipe(a, true)
            .clickable { a.navigate("Reproductor") }
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(s, Modifier.size(48.dp))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Label(s.title)
                Label(s.artist, true)
            }
            IconTap(
                if (a.personal(s).favorite) Icons.Rounded.Favorite
                else Icons.Rounded.FavoriteBorder,
                "Favorita",
                accent,
            ) {
                a.fav(s)
            }
            IconTap(
                if (a.state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                "Pausa o reproducción",
            ) {
                a.player?.toggle()
            }
            IconTap(Icons.Rounded.SkipNext, "Siguiente") { a.player?.skip(1) }
            IconTap(Icons.Rounded.QueueMusic, "Cola") { a.navigate("Cola") }
        }
        Progress(a, s)
    }
}

@Composable
private fun Progress(a: Actions, s: Song) {
    LinearProgressIndicator(
        progress = { (a.position.toFloat() / s.duration.coerceAtLeast(1)).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(3.dp),
        trackColor = Color.White.copy(alpha = .14f),
    )
}

@Composable
private fun PlayerProgress(a: Actions, s: Song, drag: Float?, setDrag: (Float?) -> Unit) {
    val samples by
        produceState<ByteArray?>(null, s.id, s.generation) {
            value =
                withContext(Dispatchers.Default) {
                    runCatching { a.app.waveform(s) }.getOrNull()
                }
        }
    val length = s.duration.coerceAtLeast(1).toFloat()
    val bars = samples
    if (bars == null || bars.isEmpty()) {
        Slider(
            drag ?: a.position.toFloat().coerceIn(0f, length),
            setDrag,
            valueRange = 0f..length,
            onValueChangeFinished = {
                drag?.let { a.player?.seek(it.toLong()) }
                setDrag(null)
            },
        )
        return
    }
    val current = drag ?: a.position.toFloat().coerceIn(0f, length)
    val progress = (current / length).coerceIn(0f, 1f)
    val player = a.player
    val accentColor = accent
    val mutedColor = muted
    Canvas(
        Modifier.fillMaxWidth()
            .height(58.dp)
            .padding(vertical = 8.dp)
            .pointerInput(s.id, s.duration) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun at(x: Float): Float =
                        ((x / size.width).coerceIn(0f, 1f) * length)
                    var target = at(down.position.x)
                    setDrag(target)
                    val slop =
                        awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                            change.consume()
                            target = at(change.position.x)
                            setDrag(target)
                        }
                    if (slop != null) {
                        horizontalDrag(slop.id) { change ->
                            change.consume()
                            target = at(change.position.x)
                            setDrag(target)
                        }
                    }
                    setDrag(null)
                    player?.seek(target.toLong())
                }
            }
    ) {
        val count = bars.size
        val step = size.width / count.coerceAtLeast(1)
        val barWidth = (step * .55f).coerceAtLeast(1.5f)
        val centerY = size.height / 2f
        for (i in 0 until count) {
            val value = (bars[i].toInt() and 0xff) / 127f
            val h = (size.height * (.12f + .88f * value)).coerceAtLeast(2f)
            val x = (i + .5f) * step
            val played = (i + .5f) / count <= progress
            drawLine(
                color = if (played) accentColor else mutedColor.copy(alpha = .5f),
                start = Offset(x, centerY - h / 2f),
                end = Offset(x, centerY + h / 2f),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
        val marker = progress * size.width
        drawLine(
            color = accentColor,
            start = Offset(marker, 0f),
            end = Offset(marker, size.height),
            strokeWidth = 2.dp.toPx(),
        )
    }
}

@Composable
private fun Controls(a: Actions) {
    val p = a.player ?: return
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        IconTap(Icons.Rounded.Shuffle, "Aleatorio", if (a.state.shuffle) accent else muted) {
            p.shuffle()
        }
        IconTap(Icons.Rounded.SkipPrevious, "Anterior") { p.skip(-1) }
        FilledIconButton({ p.toggle() }, Modifier.size(66.dp)) {
            Icon(
                if (a.state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                "Pausa o reproducción",
                Modifier.size(38.dp),
            )
        }
        IconTap(Icons.Rounded.SkipNext, "Siguiente") { p.skip(1) }
        IconTap(
            if (a.state.repeat == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            "Repetición",
            if (a.state.repeat != 0) accent else muted,
        ) {
            p.repeatMode()
        }
    }
}

private val velocidadesRapidas = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

private fun textoVelocidad(valor: Float): String =
    when {
        abs(valor - 1f) < 0.005f -> "1x"
        abs(valor - 2f) < 0.005f -> "2x"
        else -> ("%.2f".format(java.util.Locale.ROOT, valor)).trimEnd('0').trimEnd('.') + "x"
    }

@Composable
fun PlayerScreen(a: Actions, s: Song) {
    val p = a.player ?: return
    val haptic = LocalHapticFeedback.current
    val accionesActuales by rememberUpdatedState(a)
    val cancionActual by rememberUpdatedState(s)
    var timer by remember { mutableStateOf(false) }
    var minutes by remember { mutableStateOf(false) }
    var mostrarVelocidad by remember { mutableStateOf(false) }
    val modoVinilo = a.prefs["vinyl"] == "true"
    var pulsoFavorita by remember { mutableIntStateOf(0) }
    var corazonLleno by remember { mutableStateOf(true) }
    val escalaCorazon = remember { Animatable(0f) }
    val opacidadCorazon = remember { Animatable(0f) }
    LaunchedEffect(pulsoFavorita) {
        if (pulsoFavorita > 0) {
            escalaCorazon.snapTo(0.6f)
            opacidadCorazon.snapTo(1f)
            launch {
                escalaCorazon.animateTo(
                    1.15f,
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                )
            }
            delay(300)
            opacidadCorazon.animateTo(0f, tween(350))
        }
    }
    val esAudioLargo = s.duration > AUDIO_LARGO_MS
    val velocidadGlobal =
        a.prefs["speed"]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0.5f, 2f) ?: 1f
    val velocidadPropia = a.personal(s).velocidad.takeIf { it.isFinite() && it in 0.5f..2f }
    val velocidadActual = if (esAudioLargo) velocidadPropia ?: velocidadGlobal else velocidadGlobal
    val etiquetaVelocidad = textoVelocidad(velocidadActual)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val modificadorBase =
            Modifier.widthIn(max = 430.dp)
                .fillMaxWidth(.94f)
                .aspectRatio(1f)
        Box(
            (if (modoVinilo) modificadorBase else modificadorBase.swipe(a, false))
                .pointerInput(s.id) {
                    detectTapGestures(
                        onDoubleTap = {
                            val siguiente = !accionesActuales.personal(cancionActual).favorite
                            accionesActuales.fav(cancionActual)
                            corazonLleno = siguiente
                            pulsoFavorita++
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            if (modoVinilo) {
                CaratulaVinilo(s, a.state.playing, a.position, { destino -> p.seek(destino) })
            } else {
                Cover(s, Modifier.fillMaxSize())
            }
            if (opacidadCorazon.value > 0f) {
                Icon(
                    if (corazonLleno) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = accent,
                    modifier =
                        Modifier.size(96.dp).graphicsLayer {
                            scaleX = escalaCorazon.value
                            scaleY = escalaCorazon.value
                            alpha = opacidadCorazon.value
                        },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    s.title,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    s.artist,
                    Modifier.clickable { a.navigate("Artistas · " + s.artist) },
                    color = muted,
                )
                if (s.album.isNotBlank())
                    Text(
                        s.album,
                        Modifier.clickable { a.navigate("Álbumes · " + s.album) },
                        fontSize = 12.sp,
                        color = muted,
                    )
            }
            IconTap(
                if (a.personal(s).favorite) Icons.Rounded.Favorite
                else Icons.Rounded.FavoriteBorder,
                "Favorita",
                accent,
            ) {
                a.fav(s)
            }
        }
        var drag by remember(s.id) { mutableStateOf<Float?>(null) }
        PlayerProgress(a, s, drag) { drag = it }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label((drag?.toLong() ?: a.position).clock(), true)
            Label(s.duration.clock(), true)
        }
        Controls(a)
        val colorTarjeta = accent.toArgb()
        val botones = decodePlayerButtons(a.prefs["playerButtons"])
        if (botones.isNotEmpty())
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                botones.forEach { button ->
                    IconTap(button.icon(), button.label) {
                        when (button) {
                            PlayerButton.EQUALIZER -> a.navigate("Ecualizador")
                            PlayerButton.TIMER -> timer = !timer
                            PlayerButton.LYRICS -> a.navigate("Letras")
                            PlayerButton.SHARE ->
                                a.vm.task { a.app.compartirSonandoAhora(s, colorTarjeta) }
                            PlayerButton.QUEUE -> a.navigate("Cola")
                            PlayerButton.VOICE -> a.navigate("Control por voz")
                            PlayerButton.CAR -> a.navigate("Modo carro")
                            PlayerButton.ALARM -> a.navigate("Despertador")
                        }
                    }
                }
            }
        if (timer)
            Chips(
                listOf(
                    "5",
                    "10",
                    "15",
                    "30",
                    "45",
                    "60",
                    "Otro",
                    "Fin de pista",
                    "Fin de cola",
                    "Cancelar",
                )
            ) {
                if (it == "Otro") minutes = true
                else
                    p.sleep(
                        it.toIntOrNull()
                            ?: when (it) {
                                "Cancelar" -> 0
                                "Fin de cola" -> -2
                                else -> -1
                            }
                    )
                timer = false
            }
        if (minutes)
            Prompt("Minutos", "30", { p.sleep(it.toIntOrNull()?.coerceIn(1, 1440) ?: 0) }) {
                minutes = false
            }
        if (a.state.sleep.isNotBlank()) Label("Apagado · " + a.state.sleep, true)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton({ p.loop() }) {
                Text(
                    when {
                        a.state.b != null -> "Desactivar A–B"
                        a.state.a != null -> "Marcar B"
                        else -> "Bucle A–B · Marcar A"
                    }
                )
            }
            TextButton({ mostrarVelocidad = !mostrarVelocidad }) {
                Text(
                    etiquetaVelocidad,
                    color = if (abs(velocidadActual - 1f) > 0.005f) accent else muted,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            TextButton({ a.app.set("vinyl", !modoVinilo) }) {
                Text(
                    if (modoVinilo) "Vinilo" else "Portada",
                    color = if (modoVinilo) accent else muted,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (mostrarVelocidad) {
            val opciones =
                velocidadesRapidas.map(::textoVelocidad) +
                    if (esAudioLargo && velocidadPropia != null) listOf("Global") else emptyList()
            Chips(opciones, etiquetaVelocidad) { elegida ->
                if (elegida == "Global") {
                    a.vm.update(s.id) { it.copy(velocidad = 0f) }
                } else {
                    val valor = elegida.removeSuffix("x").toFloatOrNull() ?: 1f
                    if (esAudioLargo) a.vm.update(s.id) { it.copy(velocidad = valor) }
                    else a.app.set("speed", valor)
                }
                mostrarVelocidad = false
            }
            if (esAudioLargo) {
                Label(
                    if (velocidadPropia != null) "Velocidad guardada para este audio"
                    else "Se recordará para este audio largo",
                    true,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        val personaActual = a.personal(s)
        val duracionSegura = s.duration.coerceAtLeast(0)
        val recorteInicio = personaActual.trimStart.coerceIn(0L, duracionSegura)
        val recorteFin =
            personaActual.trimEnd
                .takeIf { it > recorteInicio }
                ?.let { if (duracionSegura > 0) it.coerceAtMost(duracionSegura) else it }
                ?: 0L
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton({
                val pos = a.position.coerceIn(0L, duracionSegura)
                a.vm.update(s.id) { actual ->
                    val fin = actual.trimEnd.takeIf { it > pos } ?: 0L
                    actual.copy(trimStart = pos, trimEnd = fin)
                }
            }) {
                Text("Inicio aquí")
            }
            TextButton({
                val inicio = recorteInicio
                val pos =
                    if (duracionSegura > inicio)
                        a.position.coerceIn(inicio + 1, duracionSegura)
                    else inicio
                a.vm.update(s.id) { it.copy(trimEnd = pos) }
            }) {
                Text("Final aquí")
            }
            if (recorteInicio > 0 || recorteFin > 0)
                TextButton({ a.vm.update(s.id) { it.copy(trimStart = 0, trimEnd = 0) } }) {
                    Text("Quitar recorte", color = accent)
                }
        }
        if (recorteInicio > 0 || recorteFin > 0) {
            val finVisible = recorteFin.takeIf { it > 0 } ?: s.duration
            Label("Recorte · ${recorteInicio.clock()} – ${finVisible.clock()}", true, accent)
        }
        if (esAudioLargo) {
            val marcas by
                remember(s.id) { a.vm.db.bookmarks(s.id) }.collectAsState(initial = emptyList())
            var marcarEn by remember(s.id) { mutableStateOf<Long?>(null) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Heading("Marcas")
                Spacer(Modifier.width(10.dp))
                TextButton({ marcarEn = a.position.coerceIn(0L, duracionSegura) }) {
                    Text("Añadir en ${a.position.clock()}")
                }
            }
            marcas.forEach { marca ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ p.seek(marca.position) }, Modifier.weight(1f)) {
                        Text(
                            "${marca.position.clock()} · ${marca.label.ifBlank { "Marca" }}",
                            color = Color.White,
                        )
                    }
                    TextButton({
                        a.vm.task { a.vm.db.removeBookmark(s.id, marca.position) }
                    }) {
                        Text("Quitar", color = muted)
                    }
                }
            }
            if (marcas.isEmpty()) Label("Sin marcas todavía", true)
            marcarEn?.let { posicion ->
                Prompt(
                    "Nombre de la marca",
                    "Marca en ${posicion.clock()}",
                    { label ->
                        a.vm.task {
                            a.vm.db.saveBookmark(
                                Bookmark(
                                    songId = s.id,
                                    position = posicion,
                                    label = label,
                                    created = System.currentTimeMillis(),
                                )
                            )
                        }
                        marcarEn = null
                    },
                ) { marcarEn = null }
            }
        }
        val lines by
            produceState(emptyList<Line>(), s.id) {
                value = parseLyrics(a.vm.db.lyrics(s.id)?.body.orEmpty())
            }
        Column(
            Modifier.fillMaxWidth()
                .clip(round)
                .background(accent.copy(alpha = .23f))
                .clickable { a.navigate("Letras") }
                .padding(20.dp)
        ) {
            Heading("Letras  ↗")
            if (lines.isEmpty()) Label("Añadir letra local")
            else {
                val at =
                    lines
                        .indexOfLast { it.ms >= 0 && it.ms <= a.position - a.personal(s).offset }
                        .coerceAtLeast(0)
                lines.drop(at).take(3).forEachIndexed { i, l ->
                    Text(
                        l.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = if (i == 0) Color.White else muted,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = { a.navigate("Visualizador") },
                modifier = Modifier.weight(1f),
                shape = round,
            ) {
                Icon(Icons.Rounded.GraphicEq, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Visualizador")
            }
            OutlinedButton(
                onClick = { a.navigate("Karaoke") },
                modifier = Modifier.weight(1f),
                shape = round,
            ) {
                Icon(Icons.Rounded.Mic, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Karaoke")
            }
        }
    }
}

@Composable
private fun CaratulaVinilo(
    s: Song,
    sonando: Boolean,
    posicion: Long,
    irA: (Long) -> Unit,
) {
    val duracion = s.duration.coerceAtLeast(1L)
    val posicionActual by rememberUpdatedState(posicion)
    val buscar by rememberUpdatedState(irA)
    var angulo by remember(s.id) { mutableFloatStateOf(0f) }
    var vistaPrevia by remember(s.id) { mutableStateOf<Long?>(null) }
    var arrastrando by remember { mutableStateOf(false) }

    LaunchedEffect(s.id, sonando, arrastrando) {
        if (!sonando || arrastrando) return@LaunchedEffect
        var ultimo = withFrameNanos { it }
        while (true) {
            val ahora = withFrameNanos { it }
            val segundos = (ahora - ultimo) / 1_000_000_000f
            ultimo = ahora
            angulo = (angulo + segundos * 24f) % 360f
        }
    }

    Box(
        Modifier.fillMaxSize()
            .padding(8.dp)
            .pointerInput(s.id, duracion) {
                var objetivo = 0L
                detectHorizontalDragGestures(
                    onDragStart = {
                        arrastrando = true
                        objetivo = posicionActual
                        vistaPrevia = objetivo
                    },
                    onDragCancel = {
                        arrastrando = false
                        vistaPrevia = null
                    },
                    onDragEnd = {
                        arrastrando = false
                        vistaPrevia = null
                        buscar(objetivo)
                    },
                ) { change, dx ->
                    change.consume()
                    val deltaMs = (dx * 120f).toLong()
                    objetivo = (objetivo + deltaMs).coerceIn(0L, duracion)
                    vistaPrevia = objetivo
                    angulo = (angulo + dx * 0.6f) % 360f
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { rotationZ = angulo }
                .clip(CircleShape)
                .background(Color(0xFF121316)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val radioMaximo = size.minDimension / 2f
                for (i in 1..10) {
                    val fraccion = 0.66f + i * 0.03f
                    drawCircle(
                        color = Color.White.copy(alpha = if (i % 2 == 0) 0.05f else 0.025f),
                        radius = radioMaximo * fraccion,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f),
                    )
                }
            }
            Cover(s, Modifier.fillMaxSize(0.62f).clip(CircleShape))
            Box(
                Modifier.size(20.dp)
                    .clip(CircleShape)
                    .background(ink)
                    .border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            )
        }
        vistaPrevia?.let { ms ->
            Box(
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .clip(CircleShape)
                    .background(ink.copy(alpha = 0.85f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Label("${ms.clock()} / ${duracion.clock()}", true, accent)
            }
        }
    }
}

@Composable
fun QueueScreen(a: Actions, byId: Map<String, Song>) {
    val p = a.player ?: return
    val s = a.state
    val current = s.nowPlaying(byId) ?: return
    if (s.current == null) {
        Heading("Sonando ahora")
        SongRow(current, true, click = { a.navigate("Reproductor") }, more = { a.menu(current) })
        return
    }
    val scroll = rememberLazyListState()
    var save by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val now by rememberUpdatedState(s)
    val future = remember(s.entries, s.index) { s.entries.drop(s.index + 1) }
    val boundary = s.entries.priorityEnd(s.index)
    Column(Modifier.fillMaxSize()) {
        Chips(listOf("◎ Actual", "Guardar playlist", "Limpiar próximos", "Limpiar manuales")) {
            when (it) {
                "◎ Actual" -> scope.launch { scroll.animateScrollToItem(0) }
                "Guardar playlist" -> save = true
                else -> p.clear(it.endsWith("manuales"))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(s.shuffle, { p.shuffle() }, { Text("Aleatorio") })
            FilterChip(
                s.repeat != 0,
                { p.repeatMode() },
                { Text(listOf("Repetir", "Una", "Todas")[s.repeat]) },
            )
            Label(if (future.size == 1) "1 próxima" else "${future.size} próximas", true)
        }
        LazyColumn(Modifier.weight(1f), state = scroll) {
            item("current") {
                Heading("Sonando ahora")
                Column(Modifier.clip(round).background(accent.copy(alpha = .16f)).padding(14.dp)) {
                    SongRow(
                        current,
                        true,
                        click = { a.navigate("Reproductor") },
                        more = { a.menu(current) },
                    ) {
                        val transition = rememberInfiniteTransition(label = "Ritmo")
                        Row(
                            Modifier.padding(start = 8.dp).height(28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            repeat(4) { i ->
                                val h by
                                    transition.animateFloat(
                                        5f,
                                        22f,
                                        infiniteRepeatable(tween(260 + 71 * i), RepeatMode.Reverse),
                                        label = "Banda",
                                    )
                                Box(
                                    Modifier.padding(horizontal = 1.dp)
                                        .width(3.dp)
                                        .height(if (s.playing) h.dp else 6.dp)
                                        .background(accent, round)
                                )
                            }
                        }
                    }
                    Progress(a, current)
                }
            }
            itemsIndexed(future, key = { _, e -> "entry:" + e.key }) { j, e ->
                val i = s.index + 1 + j
                val song = byId[e.song] ?: return@itemsIndexed
                var lift by remember { mutableStateOf(false) }
                var y by remember { mutableFloatStateOf(0f) }
                var x by remember { mutableFloatStateOf(0f) }
                if (i == s.index + 1 && e.manual) Heading("A continuación · Manual")
                if (i == boundary) Heading("Desde " + e.source.substringAfter(" · "))
                Box(
                    Modifier.fillMaxWidth()
                        .zIndex(if (lift) 1f else 0f)
                        .background(
                            if (x < 0) Color(0xff8d2739)
                            else if (x > 0) Color(0xff176442) else Color.Transparent,
                            round,
                        )
                ) {
                    if (x != 0f)
                        Text(
                            if (x < 0) "Quitar" else "Siguiente",
                            Modifier.align(
                                    if (x < 0) Alignment.CenterEnd else Alignment.CenterStart
                                )
                                .padding(12.dp),
                        )
                    SongRow(
                        song,
                        false,
                        Modifier.graphicsLayer {
                                translationY = y
                                translationX = x
                                shadowElevation = if (lift) 14f else 0f
                                shape = round
                            }
                            .background(if (lift) panel else ink, round)
                            .pointerInput(e.key) {
                                detectHorizontalDragGestures(
                                    onDragCancel = { x = 0f },
                                    onDragEnd = {
                                        val pos = now.entries.indexOfFirst { it.key == e.key }
                                        if (pos > now.index) {
                                            if (x > 76.dp.toPx()) p.nextUp(pos)
                                            if (x < -76.dp.toPx()) {
                                                p.remove(pos)
                                                scope.launch {
                                                    if (
                                                        a.snack.showSnackbar(
                                                            "Se quitó de la cola",
                                                            "Deshacer",
                                                            duration = SnackbarDuration.Short,
                                                        ) == SnackbarResult.ActionPerformed
                                                    )
                                                        p.insert(e, pos)
                                                }
                                            }
                                        }
                                        x = 0f
                                    },
                                ) { change, dx ->
                                    change.consume()
                                    x += dx
                                }
                            },
                        click = {
                            val pos = now.entries.indexOfFirst { it.key == e.key }
                            if (pos > now.index) p.jump(pos)
                        },
                        more = { a.menu(song) },
                    ) {
                        Icon(
                            Icons.Rounded.DragHandle,
                            "Arrastrar",
                            Modifier.size(48.dp)
                                .pointerInput(e.key) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            lift = true
                                            haptic.performHapticFeedback(
                                                HapticFeedbackType.LongPress
                                            )
                                        },
                                        onDragCancel = {
                                            lift = false
                                            y = 0f
                                        },
                                        onDragEnd = {
                                            lift = false
                                            y = 0f
                                        },
                                    ) { change, dy ->
                                        change.consume()
                                        y += dy
                                        val pos = now.entries.indexOfFirst { it.key == e.key }
                                        val step = 68.dp.toPx()
                                        if (abs(y) > step * .65f) {
                                            val dir = if (y > 0) 1 else -1
                                            if (pos + dir in now.index + 1 until now.entries.size) {
                                                p.move(pos, pos + dir)
                                                y -= dir * step
                                                val visible = scroll.layoutInfo.visibleItemsInfo
                                                if (
                                                    pos - now.index + dir >=
                                                        (visible.lastOrNull()?.index ?: 0) ||
                                                        pos - now.index + dir <=
                                                            scroll.firstVisibleItemIndex
                                                )
                                                    scope.launch { scroll.scrollBy(dir * step) }
                                            }
                                        }
                                    }
                                }
                                .padding(12.dp),
                            tint = muted,
                        )
                    }
                }
            }
        }
        Controls(a)
    }
    if (save)
        Prompt(
            "Guardar cola",
            "",
            { name ->
                if (a.lists.none { it.name == name })
                    a.vm.task {
                        a.vm.db.save(playlist(name, s.entries.drop(s.index).map { it.song }))
                    }
                else a.vm.message("Ya existe esa playlist")
            },
        ) {
            save = false
        }
}
