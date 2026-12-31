@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
)

package com.sonora.player.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.player.data.*
import kotlin.math.roundToInt

enum class CategoriaAjuste(
    val titulo: String,
    val icono: ImageVector,
    val pagina: String,
) {
    APARIENCIA("Apariencia", Icons.Rounded.Star, "Ajustes · Apariencia"),
    REPRODUCCION("Reproducción", Icons.Rounded.PlayArrow, "Ajustes · Reproducción"),
    SONIDO("Sonido", Icons.Rounded.GraphicEq, "Ajustes · Sonido"),
    BIBLIOTECA("Biblioteca", Icons.Rounded.LibraryMusic, "Ajustes · Biblioteca"),
    RESPALDO("Respaldo", Icons.Rounded.Share, "Ajustes · Respaldo"),
    ACERCA_DE("Acerca de", Icons.Rounded.Info, "Ajustes · Acerca de");

    companion object {
        fun desdePagina(pagina: String): CategoriaAjuste? =
            entries.firstOrNull { it.pagina == pagina }
    }
}

data class ElementoBuscadorAjuste(
    val titulo: String,
    val descripcion: String,
    val categoria: CategoriaAjuste,
    val palabrasClave: List<String>,
    val avanzarEnAvanzado: Boolean = false,
)

object IndiceBuscadorAjustes {
    val elementos: List<ElementoBuscadorAjuste> = listOf(
        ElementoBuscadorAjuste(
            "Tema y color de acento",
            "Verde Spotify, Carmesí, Violeta, Cian, Ámbar o Automático",
            CategoriaAjuste.APARIENCIA,
            listOf("tema", "color", "apariencia", "spotify", "violeta", "auto", "carátula"),
        ),
        ElementoBuscadorAjuste(
            "Personalizar botones del reproductor",
            "Elige los controles visibles en la pantalla de reproducción",
            CategoriaAjuste.APARIENCIA,
            listOf("botones", "controles", "reproductor", "interfaz"),
            avanzarEnAvanzado = true,
        ),
        ElementoBuscadorAjuste(
            "Velocidad de reproducción",
            "Ajusta la velocidad entre 0.5x y 2.0x",
            CategoriaAjuste.REPRODUCCION,
            listOf("velocidad", "speed", "rápido", "lento"),
        ),
        ElementoBuscadorAjuste(
            "Crossfade y transición",
            "Mezcla suave entre pistas (0 para gapless)",
            CategoriaAjuste.REPRODUCCION,
            listOf("crossfade", "transición", "gapless", "fade", "mezcla"),
        ),
        ElementoBuscadorAjuste(
            "Saltar silencios",
            "Omite pausas largas sin sonido",
            CategoriaAjuste.REPRODUCCION,
            listOf("silencios", "pausas", "skip"),
        ),
        ElementoBuscadorAjuste(
            "Modo carro",
            "Controles grandes para conducir",
            CategoriaAjuste.REPRODUCCION,
            listOf("carro", "auto", "conducir", "botones grandes"),
        ),
        ElementoBuscadorAjuste(
            "Control por voz",
            "Comandos de reproducción con voz",
            CategoriaAjuste.REPRODUCCION,
            listOf("voz", "micrófono", "comandos"),
        ),
        ElementoBuscadorAjuste(
            "Despertador musical",
            "Alarma con subida gradual de volumen",
            CategoriaAjuste.REPRODUCCION,
            listOf("despertador", "alarma", "mañana"),
        ),
        ElementoBuscadorAjuste(
            "Ecualizador por dispositivo",
            "Perfiles para audífonos, parlante, carro o general",
            CategoriaAjuste.SONIDO,
            listOf("ecualizador", "eq", "frecuencias", "bandas", "graves", "espacialidad", "audífonos", "parlante"),
        ),
        ElementoBuscadorAjuste(
            "Tono (pitch)",
            "Cambia el tono sin alterar la velocidad",
            CategoriaAjuste.SONIDO,
            listOf("tono", "pitch", "afinación"),
        ),
        ElementoBuscadorAjuste(
            "ReplayGain y normalización",
            "Desactivado, Pista, Álbum o Suave",
            CategoriaAjuste.SONIDO,
            listOf("replaygain", "normalización", "volumen", "ganancia"),
        ),
        ElementoBuscadorAjuste(
            "Restablecer ajustes de sonido",
            "Vuelve el ecualizador, tono y efectos a valores iniciales",
            CategoriaAjuste.SONIDO,
            listOf("restablecer", "reiniciar", "reset", "sonido"),
            avanzarEnAvanzado = true,
        ),
        ElementoBuscadorAjuste(
            "Volver a escanear",
            "Actualiza el catálogo de audio del dispositivo",
            CategoriaAjuste.BIBLIOTECA,
            listOf("escanear", "actualizar", "biblioteca", "sincronizar"),
        ),
        ElementoBuscadorAjuste(
            "Carpeta de letras LRC y TXT",
            "Vincula letras guardadas en tu dispositivo",
            CategoriaAjuste.BIBLIOTECA,
            listOf("letras", "lrc", "txt", "carpeta"),
        ),
        ElementoBuscadorAjuste(
            "Organizar nombres y etiquetas",
            "Renombra archivos y corrige metadatos en lote",
            CategoriaAjuste.BIBLIOTECA,
            listOf("organizar", "etiquetas", "nombres", "lote", "metadatos"),
        ),
        ElementoBuscadorAjuste(
            "Canciones ocultas",
            "Gestiona las pistas ocultadas de tu biblioteca",
            CategoriaAjuste.BIBLIOTECA,
            listOf("ocultas", "escondidas"),
        ),
        ElementoBuscadorAjuste(
            "Detector de duplicados",
            "Encuentra canciones repetidas",
            CategoriaAjuste.BIBLIOTECA,
            listOf("duplicados", "repetidas"),
        ),
        ElementoBuscadorAjuste(
            "Limpiar canciones no disponibles",
            "Retira entradas cuyos archivos ya no existen",
            CategoriaAjuste.BIBLIOTECA,
            listOf("limpiar", "ausentes", "no disponibles"),
        ),
        ElementoBuscadorAjuste(
            "Filtros de escaneo",
            "Duración mínima, carpetas incluidas y excluidas",
            CategoriaAjuste.BIBLIOTECA,
            listOf("filtros", "duración", "mínima", "carpetas", "incluir", "excluir", "whatsapp"),
            avanzarEnAvanzado = true,
        ),
        ElementoBuscadorAjuste(
            "Guardar copia JSON",
            "Exporta tu biblioteca, listas y letras",
            CategoriaAjuste.RESPALDO,
            listOf("guardar", "copia", "json", "exportar", "respaldo", "backup"),
        ),
        ElementoBuscadorAjuste(
            "Importar JSON, TXT, M3U o M3U8",
            "Restaura respaldos o listas externas",
            CategoriaAjuste.RESPALDO,
            listOf("importar", "restaurar", "m3u", "m3u8", "txt", "json"),
        ),
        ElementoBuscadorAjuste(
            "Respaldo automático",
            "Programa copias periódicas en una carpeta",
            CategoriaAjuste.RESPALDO,
            listOf("automático", "programado", "carpeta", "diario", "semanal"),
        ),
        ElementoBuscadorAjuste(
            "Información de Sonora",
            "Versión 2.0.0 · Reproducción sin conexión",
            CategoriaAjuste.ACERCA_DE,
            listOf("acerca", "versión", "sonora", "información", "bienvenida"),
        ),
    )

    fun buscar(consulta: String): List<ElementoBuscadorAjuste> {
        val termino = consulta.trim().lowercase()
        if (termino.isEmpty()) return emptyList()
        return elementos.filter { item ->
            item.titulo.lowercase().contains(termino) ||
                item.descripcion.lowercase().contains(termino) ||
                item.categoria.titulo.lowercase().contains(termino) ||
                item.palabrasClave.any { it.lowercase().contains(termino) }
        }
    }
}

internal fun resumenCategoria(
    categoria: CategoriaAjuste,
    prefs: Map<String, String>,
    cantidadCanciones: Int,
    perfilEqActivo: String = "parlante",
): String =
    when (categoria) {
        CategoriaAjuste.APARIENCIA -> {
            val clave = prefs["theme"] ?: "spotify"
            themes[clave]?.first ?: "Verde Spotify"
        }
        CategoriaAjuste.REPRODUCCION -> {
            val velocidad = prefs["speed"]?.toFloatOrNull()?.takeIf(Float::isFinite) ?: 1f
            val fade = prefs["fade"]?.toIntOrNull() ?: 0
            val silencios = prefs["skipSilence"] == "true"
            buildList {
                add(java.lang.String.format(java.util.Locale.US, "%.1fx", velocidad))
                add(if (fade > 0) "Crossfade $fade s" else "Sin crossfade")
                if (silencios) add("Saltar silencios")
            }.joinToString(" · ")
        }
        CategoriaAjuste.SONIDO -> {
            val nombrePerfil =
                when (perfilEqActivo) {
                    "audifonos" -> "Audífonos"
                    "carro" -> "Carro"
                    else -> "Parlante"
                }
            val preset = prefs["preset"] ?: "Flat"
            val gain = prefs["gain"] ?: "Desactivado"
            if (gain != "Desactivado") "$nombrePerfil · $preset · ReplayGain: $gain"
            else "$nombrePerfil · $preset"
        }
        CategoriaAjuste.BIBLIOTECA -> {
            val minimo = prefs["minimum"]?.toIntOrNull() ?: 30
            "$cantidadCanciones pistas · Mín. $minimo s"
        }
        CategoriaAjuste.RESPALDO -> {
            val carpeta = prefs["backupTree"]
            val dias = prefs["backupDays"]?.toIntOrNull() ?: 0
            when {
                carpeta == null || dias == 0 -> "Sin respaldo automático"
                dias == 1 -> "Respaldo diario"
                dias == 3 -> "Cada 3 días"
                dias == 7 -> "Respaldo semanal"
                else -> "Cada $dias días"
            }
        }
        CategoriaAjuste.ACERCA_DE -> "Sonora 2.0.0 · Sin conexión"
    }

@Composable
fun PantallaAjustes(a: Actions) {
    var consulta by rememberSaveable { mutableStateOf("") }
    val perfilActivo =
        a.player?.eqProfile?.collectAsState(initial = "parlante")?.value ?: "parlante"
    val resultados = remember(consulta) { IndiceBuscadorAjustes.buscar(consulta) }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BuscadorAjustes(consulta) { consulta = it }

        AnimatedContent(
            targetState = consulta.isNotBlank(),
            transitionSpec = {
                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
            },
            label = "Resultados buscador ajustes",
        ) { buscando ->
            if (buscando) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (resultados.isEmpty()) {
                        Box(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(panel)
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Label("No se encontraron ajustes para \"$consulta\"", true)
                        }
                    } else {
                        Label("${resultados.size} resultado(s)", true)
                        resultados.forEach { item ->
                            FilaResultadoBusqueda(item) {
                                a.navigate(item.categoria.pagina)
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CategoriaAjuste.entries.forEach { categoria ->
                        val resumen =
                            resumenCategoria(
                                categoria = categoria,
                                prefs = a.prefs,
                                cantidadCanciones = a.songs.size,
                                perfilEqActivo = perfilActivo,
                            )
                        TarjetaCategoriaAjuste(
                            categoria = categoria,
                            resumen = resumen,
                        ) {
                            a.navigate(categoria.pagina)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuscadorAjustes(valor: String, alCambiar: (String) -> Unit) {
    OutlinedTextField(
        value = valor,
        onValueChange = alCambiar,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(20.dp),
        placeholder = { Text("Buscar ajuste…", color = muted) },
        leadingIcon = { Icon(Icons.Rounded.Search, "Buscar", tint = muted) },
        trailingIcon = {
            if (valor.isNotEmpty()) {
                IconButton(onClick = { alCambiar("") }) {
                    Icon(Icons.Rounded.Close, "Limpiar", tint = muted)
                }
            }
        },
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedContainerColor = panel,
                unfocusedContainerColor = panel,
                focusedBorderColor = accent,
                unfocusedBorderColor = Color.Transparent,
            ),
    )
}

@Composable
private fun TarjetaCategoriaAjuste(
    categoria: CategoriaAjuste,
    resumen: String,
    alPulsar: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(panel)
            .clickable(onClick = alPulsar)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(categoria.icono, null, tint = accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                categoria.titulo,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                resumen,
                color = muted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Rounded.KeyboardArrowRight, null, tint = muted)
    }
}

@Composable
private fun FilaResultadoBusqueda(item: ElementoBuscadorAjuste, alPulsar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(panel)
            .clickable(onClick = alPulsar)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(CircleShape).background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(item.categoria.icono, null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Label(item.titulo)
            Label("${item.categoria.titulo} · ${item.descripcion}", true)
        }
        Icon(Icons.Rounded.KeyboardArrowRight, null, tint = muted)
    }
}

@Composable
internal fun SeccionAjustesCard(
    titulo: String? = null,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (titulo != null) {
            Text(
                titulo,
                color = accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp, top = 6.dp),
            )
        }
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(panel)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun FilaAccionAjuste(
    icono: ImageVector,
    titulo: String,
    subtitulo: String? = null,
    alPulsar: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = alPulsar)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, tint = accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Label(titulo)
            if (!subtitulo.isNullOrBlank()) Label(subtitulo, true)
        }
        Icon(Icons.Rounded.KeyboardArrowRight, null, tint = muted)
    }
}

@Composable
internal fun SeccionAvanzadaPlegable(
    titulo: String = "Opciones avanzadas",
    inicialAbierta: Boolean = false,
    content: @Composable () -> Unit,
) {
    var abierta by rememberSaveable { mutableStateOf(inicialAbierta) }
    val rotacion by animateFloatAsState(if (abierta) 180f else 0f, label = "Flecha avanzada")
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(panel)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth()
                .clickable { abierta = !abierta }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Build, null, tint = muted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                titulo,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                if (abierta) "Contraer" else "Expandir",
                tint = muted,
                modifier = Modifier.rotate(rotacion),
            )
        }
        AnimatedVisibility(
            visible = abierta,
            enter = expandVertically(tween(240, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(140)),
        ) {
            Column(
                Modifier.padding(top = 8.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun DeslizadorAjuste(
    nombre: String,
    valor: Float,
    rango: ClosedFloatingPointRange<Float>,
    formato: (Float) -> String = { java.lang.String.format(java.util.Locale.US, "%.2f", it) },
    guardar: (Float) -> Unit,
) {
    var arrastrando by remember { mutableStateOf<Float?>(null) }
    val actual = (arrastrando ?: valor).coerceIn(rango)
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(nombre)
            Label(formato(actual), true, accent)
        }
        Slider(
            value = actual,
            onValueChange = { arrastrando = it },
            valueRange = rango,
            onValueChangeFinished = {
                arrastrando?.let(guardar)
                arrastrando = null
            },
        )
    }
}

@Composable
fun PantallaCategoriaAjuste(a: Actions, categoria: CategoriaAjuste) {
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when (categoria) {
            CategoriaAjuste.APARIENCIA -> ContenidoApariencia(a)
            CategoriaAjuste.REPRODUCCION -> ContenidoReproduccion(a)
            CategoriaAjuste.SONIDO -> ContenidoSonido(a)
            CategoriaAjuste.BIBLIOTECA -> ContenidoBiblioteca(a)
            CategoriaAjuste.RESPALDO -> ContenidoRespaldo(a)
            CategoriaAjuste.ACERCA_DE -> ContenidoAcercaDe(a)
        }
    }
}

@Composable
private fun ContenidoApariencia(a: Actions) {
    val temaActual = a.prefs["theme"] ?: "spotify"
    SeccionAjustesCard("Tema y color de acento") {
        themes.forEach { (clave, item) ->
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { a.app.set("theme", clave) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(26.dp).background(item.second, CircleShape))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Label(item.first)
                    if (clave == "auto") {
                        Label("Toma el color dominante de la carátula", true)
                    }
                }
                if (temaActual == clave) {
                    Icon(Icons.Rounded.Check, "Seleccionado", tint = accent)
                }
            }
        }
    }
    SeccionAvanzadaPlegable {
        FilaAccionAjuste(
            Icons.Rounded.Settings,
            "Personalizar botones del reproductor",
            "Elige qué controles mostrar",
        ) {
            a.navigate("Botones del reproductor")
        }
    }
}

@Composable
private fun ContenidoReproduccion(a: Actions) {
    val app = a.app
    fun valorFloat(clave: String, defecto: Float) =
        a.prefs[clave]?.toFloatOrNull()?.takeIf(Float::isFinite) ?: defecto

    SeccionAjustesCard("Velocidad y transición") {
        DeslizadorAjuste(
            "Velocidad",
            valorFloat("speed", 1f),
            .5f..2f,
            { java.lang.String.format(java.util.Locale.US, "%.2fx", it) },
        ) {
            app.set("speed", it)
        }
        DeslizadorAjuste(
            "Crossfade · 0 para gapless",
            valorFloat("fade", 0f),
            0f..12f,
            { if (it.roundToInt() == 0) "Gapless" else "${it.roundToInt()} s" },
        ) {
            app.set("fade", it.roundToInt())
        }
        val saltarSilencios = a.prefs["skipSilence"] == "true"
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Label("Saltar silencios")
                Label("Omite pausas largas sin sonido", true)
            }
            Switch(saltarSilencios, { app.set("skipSilence", it) })
        }
    }

    SeccionAjustesCard("Controles") {
        FilaAccionAjuste(
            Icons.Rounded.DirectionsCar,
            "Modo carro",
            "Botones grandes para conducir",
        ) {
            a.navigate("Modo carro")
        }
        FilaAccionAjuste(
            Icons.Rounded.Mic,
            "Control por voz",
            "Comandos de reproducción",
        ) {
            a.navigate("Control por voz")
        }
        FilaAccionAjuste(
            Icons.Rounded.Alarm,
            "Despertador musical",
            "Alarma con subida gradual",
        ) {
            a.navigate("Despertador")
        }
    }
}

@Composable
private fun ContenidoSonido(a: Actions) {
    val app = a.app
    val perfilActivo =
        a.player?.eqProfile?.collectAsState(initial = "parlante")?.value ?: "parlante"
    val perfiles by remember(a.vm) { a.vm.db.eqDevices() }.collectAsState(initial = emptyList())
    val nombresPerfiles =
        linkedMapOf("audifonos" to "Audífonos", "parlante" to "Parlante", "carro" to "Carro")
    val nombreActivo = nombresPerfiles[perfilActivo] ?: "Parlante"
    val presetActual = a.prefs["preset"] ?: "Flat"
    val gainActual = a.prefs["gain"] ?: "Desactivado"
    val tonoActual = a.prefs["pitch"]?.toFloatOrNull()?.takeIf(Float::isFinite) ?: 1f

    SeccionAjustesCard("Ecualizador") {
        FilaAccionAjuste(
            Icons.Rounded.GraphicEq,
            "Ecualizador por dispositivo",
            "Perfil activo: $nombreActivo · $presetActual (${perfiles.size} guardado(s))",
        ) {
            a.navigate("Ecualizador")
        }
    }

    SeccionAjustesCard("ReplayGain y tono") {
        Label("Normalización de volumen")
        Chips(listOf("Desactivado", "Pista", "Álbum", "Suave"), gainActual) {
            app.set("gain", it)
        }
        Spacer(Modifier.height(4.dp))
        DeslizadorAjuste(
            "Tono (pitch)",
            tonoActual,
            .5f..2f,
            { java.lang.String.format(java.util.Locale.US, "%.2f", it) },
        ) {
            app.set("pitch", it)
        }
    }

    SeccionAvanzadaPlegable {
        TextButton({
            for (k in listOf("speed", "pitch")) app.set(k, 1)
            app.set("preset", "Flat")
            app.set("gain", "Desactivado")
            app.set("skipSilence", false)
            app.set("bands", "0,0,0,0,0")
            for (k in listOf("fade", "bass", "space")) app.set(k, 0)
            a.vm.message("Ajustes de sonido restablecidos")
        }) {
            Icon(Icons.Rounded.Refresh, null, tint = accent)
            Spacer(Modifier.width(8.dp))
            Text("Restablecer ajustes de sonido", color = accent)
        }
    }
}

@Composable
private fun ContenidoBiblioteca(a: Actions) {
    val app = a.app
    SeccionAjustesCard("Gestión") {
        FilaAccionAjuste(
            Icons.Rounded.Refresh,
            "Volver a escanear",
            "${a.songs.size} canciones en catálogo",
        ) {
            a.vm.sync(true)
        }
        FilaAccionAjuste(
            Icons.Rounded.Lyrics,
            "Elegir carpeta de letras LRC y TXT",
            if (a.prefs["tree"].isNullOrBlank()) "Sin carpeta vinculada" else "Carpeta vinculada",
            alPulsar = a.tree,
        )
        FilaAccionAjuste(
            Icons.Rounded.Edit,
            "Organizar nombres y etiquetas",
            "Renombrado y edición en lote",
        ) {
            a.navigate("Organizar")
        }
        FilaAccionAjuste(
            Icons.Rounded.List,
            "Canciones ocultas",
            "Mostrar u ocultar pistas",
        ) {
            a.navigate("Ocultas")
        }
        FilaAccionAjuste(
            Icons.Rounded.QueueMusic,
            "Detector de duplicados",
            "Revisar archivos repetidos",
        ) {
            a.navigate("Duplicados")
        }
    }

    SeccionAjustesCard("Mantenimiento") {
        Maintenance(a, mostrarOrganizar = false)
    }

    SeccionAvanzadaPlegable("Filtros de escaneo (avanzado)") {
        var minimum by rememberSaveable { mutableStateOf(a.prefs["minimum"] ?: "30") }
        var include by rememberSaveable { mutableStateOf(a.prefs["include"].orEmpty()) }
        var exclude by rememberSaveable { mutableStateOf(a.prefs["exclude"].orEmpty()) }
        Field("Duración mínima en segundos", minimum) { minimum = it.filter(Char::isDigit).take(5) }
        Field("Incluir carpetas · separa con ;", include) { include = it }
        Field("Excluir carpetas · separa con ;", exclude) { exclude = it }
        Chips(listOf("WhatsApp", "Notifications", "Ringtones", "Recordings")) {
            exclude = listOf(exclude, it).filter(String::isNotBlank).joinToString(";")
        }
        Button(
            {
                app.set("minimum", minimum.ifBlank { "30" })
                app.set("include", include)
                app.set("exclude", exclude)
                a.vm.message("Filtros aplicados")
            },
            Modifier.fillMaxWidth(),
        ) {
            Text("Aplicar filtros")
        }
    }
}

@Composable
private fun ContenidoRespaldo(a: Actions) {
    val app = a.app
    SeccionAjustesCard("Copia manual") {
        FilaAccionAjuste(
            Icons.Rounded.Share,
            "Guardar copia JSON",
            "Exporta listas, ajustes y letras",
        ) {
            a.write("Sonora.json") { app.backup(a.player?.state?.value ?: a.state) }
        }
        FilaAccionAjuste(
            Icons.Rounded.Add,
            "Importar JSON, TXT, M3U o M3U8",
            "Restaura tus datos o listas",
            alPulsar = a.read,
        )
    }
    SeccionAjustesCard("Respaldo automático") {
        BackupOptions(a)
    }
    Text(
        "Los respaldos incluyen tu organización y letras. Conserva los audios originales por separado.",
        color = muted,
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun ContenidoAcercaDe(a: Actions) {
    SeccionAjustesCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.GraphicEq, null, tint = accent, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Label("Sonora 2.0.0")
                Label("Reproductor de música sin conexión", true)
            }
        }
    }
    SeccionAjustesCard("Ayuda") {
        FilaAccionAjuste(
            Icons.Rounded.Star,
            "Ver bienvenida de nuevo",
            "Repasa permiso, tema, gestos y etiquetas",
        ) {
            a.navigate("Bienvenida")
        }
    }
}
