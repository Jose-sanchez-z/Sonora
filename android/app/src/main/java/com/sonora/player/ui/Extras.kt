@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
)

package com.sonora.player.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.sonora.player.data.*
import com.sonora.player.domain.*
import com.sonora.player.player.*
import java.text.DateFormat
import java.util.Date

private val buttonIcons: Map<PlayerButton, ImageVector> =
    mapOf(
        PlayerButton.EQUALIZER to Icons.Rounded.GraphicEq,
        PlayerButton.TIMER to Icons.Rounded.Timer,
        PlayerButton.LYRICS to Icons.Rounded.Lyrics,
        PlayerButton.SHARE to Icons.Rounded.Share,
        PlayerButton.QUEUE to Icons.Rounded.QueueMusic,
        PlayerButton.VOICE to Icons.Rounded.Mic,
        PlayerButton.CAR to Icons.Rounded.DirectionsCar,
        PlayerButton.ALARM to Icons.Rounded.Alarm,
    )

fun PlayerButton.icon(): ImageVector = buttonIcons[this] ?: Icons.Rounded.MusicNote

@Composable
fun PlayerButtonsScreen(a: Actions) {
    val app = a.app
    var buttons by remember { mutableStateOf(decodePlayerButtons(a.prefs["playerButtons"])) }
    fun apply(next: List<PlayerButton>) {
        val clean = next.distinct()
        buttons = clean
        app.set("playerButtons", encodePlayerButtons(clean))
    }
    fun move(index: Int, delta: Int) {
        val target = index + delta
        if (index !in buttons.indices || target !in buttons.indices) return
        val next = buttons.toMutableList()
        val item = next.removeAt(index)
        next.add(target, item)
        apply(next)
    }
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 30.dp)
    ) {
        Text(
            "Elige qué botones aparecen bajo los controles del reproductor y en qué orden.",
            color = muted,
        )
        Heading("Botones visibles")
        if (buttons.isEmpty()) Label("No hay botones visibles. Activa alguno abajo.", true)
        buttons.forEachIndexed { index, button ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(button.icon(), null, Modifier.size(24.dp), tint = accent)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) { Label(button.label) }
                IconButton({ move(index, -1) }, enabled = index > 0) {
                    Icon(Icons.Rounded.ArrowUpward, "Subir ${button.label}")
                }
                IconButton({ move(index, 1) }, enabled = index < buttons.lastIndex) {
                    Icon(Icons.Rounded.ArrowDownward, "Bajar ${button.label}")
                }
                Switch(true, { apply(buttons - button) })
            }
        }
        Heading("Disponibles")
        val available = PlayerButton.entries.filter { it !in buttons }
        if (available.isEmpty()) Label("Todos los botones están visibles.", true)
        available.forEach { button ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(button.icon(), null, Modifier.size(24.dp), tint = muted)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) { Label(button.label) }
                Switch(false, { apply(buttons + button) })
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton({ apply(defaultPlayerButtons) }, Modifier.fillMaxWidth()) {
            Text("Restablecer botones")
        }
    }
}

@Composable
fun AlarmScreen(a: Actions) {
    val app = a.app
    val context = LocalContext.current
    var hour by rememberSaveable {
        mutableStateOf(
            (a.prefs[AlarmScheduler.KEY_HOUR] ?: "7").padStart(2, '0').take(2)
        )
    }
    var minute by rememberSaveable {
        mutableStateOf(
            (a.prefs[AlarmScheduler.KEY_MINUTE] ?: "0").padStart(2, '0').take(2)
        )
    }
    var ramp by rememberSaveable {
        mutableStateOf((a.prefs[AlarmScheduler.KEY_RAMP] ?: "60").toIntOrNull() ?: 60)
    }
    var enabled by rememberSaveable {
        mutableStateOf(a.prefs[AlarmScheduler.KEY_ENABLED] == "true")
    }
    var status by remember { mutableStateOf("") }
    val h = hour.toIntOrNull()
    val m = minute.toIntOrNull()
    val valid = h != null && m != null && h in 0..23 && m in 0..59
    val exact = AlarmScheduler.canScheduleExact(context)
    val next =
        if (valid && enabled)
            nextAlarmTime(
                h!!.coerceIn(0, 23),
                m!!.coerceIn(0, 59),
                System.currentTimeMillis(),
            )
        else null
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(bottom = 30.dp)
    ) {
        Text(
            "El despertador reproduce tus favoritas (o toda tu biblioteca si no hay favoritas) en aleatorio. El volumen empieza muy bajo y sube poco a poco.",
            color = muted,
        )
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Label("Activar despertador")
                Label("Se repite cada día a la hora elegida", true)
            }
            Switch(enabled, { enabled = it })
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                hour,
                { hour = it.filter(Char::isDigit).take(2) },
                Modifier.weight(1f),
                singleLine = true,
                shape = round,
                label = { Text("Hora (0-23)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedTextField(
                minute,
                { minute = it.filter(Char::isDigit).take(2) },
                Modifier.weight(1f),
                singleLine = true,
                shape = round,
                label = { Text("Minuto") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        if (!valid) Label("Escribe una hora entre 0 y 23 y minutos entre 0 y 59.", true)
        Heading("Volumen gradual")
        Chips(listOf("15", "30", "60", "120", "300"), ramp.toString()) {
            ramp = it.toInt()
        }
        Label("Subida del volumen en $ramp segundos", true, accent)
        if (next != null)
            Label(
                "Próxima alarma: " +
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(Date(next)),
                true,
                accent,
            )
        if (!exact) {
            Text(
                "Android 12 o superior puede requerir permiso especial para alarmas exactas. Sin él, el despertador se programará con hora aproximada.",
                color = muted,
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton({
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:${context.packageName}"),
                        )
                    )
                }
            }) {
                Text("Permitir alarmas exactas")
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            {
                if (!valid) return@Button
                val safeHour = h!!.coerceIn(0, 23)
                val safeMinute = m!!.coerceIn(0, 59)
                app.set(AlarmScheduler.KEY_HOUR, safeHour.toString())
                app.set(AlarmScheduler.KEY_MINUTE, safeMinute.toString())
                app.set(AlarmScheduler.KEY_RAMP, ramp)
                app.set(AlarmScheduler.KEY_ENABLED, enabled)
                if (enabled) {
                    val at =
                        AlarmScheduler.schedule(
                            context,
                            safeHour,
                            safeMinute,
                            ramp,
                        )
                    val whenText =
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                            .format(Date(at))
                    status =
                        if (AlarmScheduler.canScheduleExact(context))
                            "Despertador programado para $whenText"
                        else "Despertador programado (hora aproximada) para $whenText"
                } else {
                    AlarmScheduler.cancel(context)
                    status = "Despertador desactivado"
                }
                a.vm.message(status)
            },
            Modifier.fillMaxWidth().height(54.dp),
            enabled = valid,
        ) {
            Text(if (enabled) "Guardar y activar despertador" else "Guardar y desactivar")
        }
        if (status.isNotEmpty())
            Text(status, Modifier.padding(vertical = 10.dp), color = accent)
        OutlinedButton(
            {
                runCatching {
                    val service =
                        Intent(context, PlaybackService::class.java)
                            .setAction(PlaybackService.ACTION_ALARM)
                            .putExtra(PlaybackService.EXTRA_ALARM_RAMP, 15)
                    context.startForegroundService(service)
                    status = "Probando despertador con subida de 15 segundos"
                }.onFailure {
                    status = "No se pudo iniciar la prueba del despertador"
                }
            },
            Modifier.fillMaxWidth().padding(top = 16.dp),
        ) {
            Text("Probar ahora (15 s de subida)")
        }
    }
}

internal fun executeVoiceCommand(a: Actions, raw: String): String {
    val p = a.player ?: return "El reproductor todavía no está listo."
    return when (val command = parseVoiceCommand(raw)) {
        VoiceCommand.Pause -> {
            if (a.state.playing) p.toggle()
            "Pausa"
        }
        VoiceCommand.Resume -> {
            if (!a.state.playing) p.toggle()
            "Reproduciendo"
        }
        VoiceCommand.Next -> {
            p.skip(1)
            "Siguiente canción"
        }
        VoiceCommand.Previous -> {
            p.skip(-1)
            "Canción anterior"
        }
        VoiceCommand.Shuffle -> {
            if (!a.state.shuffle) p.shuffle()
            "Modo aleatorio activado"
        }
        is VoiceCommand.Play -> {
            val visible =
                a.songs.visibles(a.people, a.prefs).ifEmpty { a.songs }
            val match =
                findVoiceSong(
                    command.query,
                    visible,
                    { it.title },
                    { it.artist },
                    { it.album },
                )
            if (match == null) {
                "No encontré «${command.query}» en tu biblioteca."
            } else {
                val index = visible.indexOf(match).coerceAtLeast(0)
                p.start(visible, index, "Voz")
                "Reproduciendo: ${match.title} · ${match.artist}"
            }
        }
        VoiceCommand.Unknown ->
            "No entendí el comando. Prueba «Reproduce …», «Pausa» o «Siguiente»."
    }
}

@Composable
fun VoiceScreen(a: Actions) {
    var transcript by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var manual by rememberSaveable { mutableStateOf("") }
    val launcher =
        rememberLauncherForActivityResult(StartActivityForResult()) { activityResult ->
            if (activityResult.resultCode == Activity.RESULT_OK) {
                val text =
                    activityResult.data
                        ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                        ?.firstOrNull()
                        .orEmpty()
                if (text.isNotBlank()) {
                    transcript = text
                    result = executeVoiceCommand(a, text)
                } else {
                    result = "No se reconoció ninguna frase."
                }
            } else {
                result = "Reconocimiento cancelado."
            }
        }
    fun listen() {
        val intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Di una canción o un comando")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
        try {
            launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            result =
                "No hay reconocimiento de voz disponible en este dispositivo. Escribe el comando abajo."
        }
    }
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(bottom = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Di el título, artista o álbum de una canción de tu biblioteca, o un comando de reproducción. La búsqueda se hace en tus canciones guardadas, sin conexión.",
            color = muted,
        )
        Spacer(Modifier.height(22.dp))
        FilledIconButton({ listen() }, Modifier.size(104.dp)) {
            Icon(Icons.Rounded.Mic, "Hablar", Modifier.size(52.dp))
        }
        Spacer(Modifier.height(10.dp))
        Label("Toca el micrófono y habla", true)
        if (transcript.isNotBlank()) {
            Spacer(Modifier.height(18.dp))
            Label("Tú dijiste", true)
            Text(
                "«$transcript»",
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (result.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(result, Modifier.fillMaxWidth(), color = accent, fontSize = 18.sp)
        }
        Spacer(Modifier.height(22.dp))
        Label("O escribe un comando", true)
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                manual,
                { manual = it },
                Modifier.weight(1f),
                singleLine = true,
                shape = round,
                placeholder = { Text("Reproduce Sol de invierno") },
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                {
                    val text = manual.trim()
                    if (text.isNotEmpty()) {
                        transcript = text
                        result = executeVoiceCommand(a, text)
                    }
                },
                enabled = manual.isNotBlank(),
            ) {
                Text("Ejecutar")
            }
        }
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth().clip(round).background(panel).padding(16.dp)) {
            Label("Ejemplos", true, accent)
            Text("Reproduce nombre de la canción", color = muted)
            Text("Reproduce canciones de Ana", color = muted)
            Text("Pausa · Continuar · Siguiente · Anterior · Aleatorio", color = muted)
        }
    }
}

@Composable
fun CarModeScreen(a: Actions) {
    val view = LocalView.current
    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }
    val byId = remember(a.songs) { a.songs.associateBy { it.id } }
    val song = a.state.nowPlaying(byId)
    val p = a.player
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        if (p == null) {
            CircularProgressIndicator()
            Label("Preparando el reproductor…", true)
            return@Column
        }
        if (song == null) {
            Spacer(Modifier.height(24.dp))
            Icon(
                Icons.Rounded.DirectionsCar,
                null,
                Modifier.size(96.dp),
                tint = accent,
            )
            Text(
                "No hay una canción activa",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Elige música de tu biblioteca para usar el modo carro.",
                color = muted,
            )
            Button(
                { a.navigate("Biblioteca") },
                Modifier.fillMaxWidth().height(68.dp),
            ) {
                Text("Abrir biblioteca", fontSize = 20.sp)
            }
            OutlinedButton(
                { a.navigate("Control por voz") },
                Modifier.fillMaxWidth().height(68.dp),
            ) {
                Text("Control por voz", fontSize = 20.sp)
            }
            return@Column
        }
        Spacer(Modifier.height(4.dp))
        Cover(song, Modifier.size(190.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                song.title,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artist,
                fontSize = 18.sp,
                color = muted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val duration = song.duration.coerceAtLeast(1L).toFloat()
        var drag by remember(song.id) { mutableStateOf<Float?>(null) }
        Column(Modifier.fillMaxWidth()) {
            Slider(
                (drag ?: a.position.toFloat()).coerceIn(0f, duration),
                { drag = it },
                Modifier.fillMaxWidth().height(48.dp),
                valueRange = 0f..duration,
                onValueChangeFinished = {
                    drag?.let { p.seek(it.toLong()) }
                    drag = null
                },
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Label((drag?.toLong() ?: a.position).clock(), true)
                Label(song.duration.clock(), true)
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton({ p.skip(-1) }, Modifier.size(84.dp)) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    "Anterior",
                    Modifier.size(46.dp),
                )
            }
            FilledIconButton({ p.toggle() }, Modifier.size(124.dp)) {
                Icon(
                    if (a.state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    "Pausa o reproducción",
                    Modifier.size(66.dp),
                )
            }
            FilledTonalIconButton({ p.skip(1) }, Modifier.size(84.dp)) {
                Icon(Icons.Rounded.SkipNext, "Siguiente", Modifier.size(46.dp))
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                {
                    p.seek((a.position - 15000L).coerceIn(0L, song.duration))
                },
                Modifier.weight(1f).height(68.dp),
            ) {
                Text("−15 s", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                {
                    p.seek((a.position + 15000L).coerceIn(0L, song.duration))
                },
                Modifier.weight(1f).height(68.dp),
            ) {
                Text("+15 s", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                { a.navigate("Biblioteca") },
                Modifier.weight(1f).height(64.dp),
            ) {
                Text("Biblioteca", fontSize = 17.sp)
            }
            OutlinedButton(
                { a.navigate("Control por voz") },
                Modifier.weight(1f).height(64.dp),
            ) {
                Text("Voz", fontSize = 17.sp)
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                { a.navigate("Cola") },
                Modifier.weight(1f).height(64.dp),
            ) {
                Text("Cola", fontSize = 17.sp)
            }
            OutlinedButton(
                { a.back() },
                Modifier.weight(1f).height(64.dp),
            ) {
                Text("Salir", fontSize = 17.sp)
            }
        }
    }
}
