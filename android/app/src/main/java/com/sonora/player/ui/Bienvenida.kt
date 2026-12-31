package com.sonora.player.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

const val CLAVE_BIENVENIDA_VISTA = "bienvenidaVista"

enum class PasoBienvenida(
    val titulo: String,
    val descripcion: String,
    val icono: ImageVector,
) {
    PERMISO(
        "Tu música, sin conexión",
        "Permite que Sonora lea los archivos de audio de tu dispositivo. Todo se queda en tu teléfono.",
        Icons.Rounded.LibraryMusic,
    ),
    TEMA(
        "Elige tu estilo",
        "Selecciona un color de acento o deja que Sonora lo adapte automáticamente a cada carátula.",
        Icons.Rounded.Star,
    ),
    GESTOS(
        "Control rápido con gestos",
        "Aprovecha gestos sencillos para moverte por tu música sin interrupciones.",
        Icons.Rounded.PlayArrow,
    ),
    ETIQUETAS(
        "Organiza con etiquetas",
        "Clasifica tus canciones por estado de ánimo, crea listas inteligentes y guarda tus letras.",
        Icons.Rounded.Edit,
    ),
}

@Composable
fun PantallaBienvenida(
    a: Actions,
    permisoConcedido: Boolean,
    pedirPermiso: () -> Unit,
    alTerminar: () -> Unit,
) {
    var pasoActual by rememberSaveable { mutableIntStateOf(0) }
    val pasos = PasoBienvenida.entries
    val ultimoPaso = pasoActual == pasos.lastIndex

    Column(
        Modifier.fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label("Paso ${pasoActual + 1} de ${pasos.size}", true)
            TextButton(onClick = {
                a.app.set(CLAVE_BIENVENIDA_VISTA, "true")
                alTerminar()
            }) {
                Text("Omitir", color = muted)
            }
        }

        AnimatedContent(
            targetState = pasos[pasoActual],
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val adelante = targetState.ordinal >= initialState.ordinal
                (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) {
                    if (adelante) it / 3 else -it / 3
                } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) {
                        if (adelante) -it / 3 else it / 3
                    } + fadeOut(tween(180)))
            },
            label = "Transición paso bienvenida",
        ) { paso ->
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier.size(68.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(paso.icono, null, tint = accent, modifier = Modifier.size(36.dp))
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    paso.titulo,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    paso.descripcion,
                    color = muted,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )
                Spacer(Modifier.height(24.dp))

                when (paso) {
                    PasoBienvenida.PERMISO -> {
                        if (permisoConcedido) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(panel)
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Check, null, tint = accent)
                                Spacer(Modifier.width(12.dp))
                                Label("Permiso de música concedido")
                            }
                        } else {
                            Button(
                                onClick = pedirPermiso,
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text("Permitir acceso a mi música")
                            }
                        }
                    }

                    PasoBienvenida.TEMA -> {
                        val temaActual = a.prefs["theme"] ?: "spotify"
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(panel)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            themes.forEach { (clave, item) ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { a.app.set("theme", clave) }
                                        .padding(horizontal = 6.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.size(24.dp).background(item.second, CircleShape))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Label(item.first)
                                        if (clave == "auto") {
                                            Label("Usa el color de la carátula activa", true)
                                        }
                                    }
                                    if (temaActual == clave) {
                                        Icon(Icons.Rounded.Check, "Seleccionado", tint = accent)
                                    }
                                }
                            }
                        }
                    }

                    PasoBienvenida.GESTOS -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TarjetaConsejoBienvenida(
                                "Arrastra la carátula",
                                "Gira el vinilo o mueve la barra para adelantar o retroceder.",
                            )
                            TarjetaConsejoBienvenida(
                                "Mantén pulsada una canción",
                                "Abre selección múltiple para añadir a listas, ocultar o editar.",
                            )
                            TarjetaConsejoBienvenida(
                                "Botones de volumen",
                                "Al sincronizar letras, los botones de volumen marcan cada línea.",
                            )
                        }
                    }

                    PasoBienvenida.ETIQUETAS -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TarjetaConsejoBienvenida(
                                "Clasificación rápida",
                                "Añade etiquetas de ánimo o momento desde Clasificar canciones.",
                            )
                            TarjetaConsejoBienvenida(
                                "Mezclas y listas inteligentes",
                                "Sonora agrupa tus favoritas, recientes y estados de ánimo al instante.",
                            )
                            TarjetaConsejoBienvenida(
                                "Respaldo seguro",
                                "Tus listas, etiquetas y letras se exportan en un solo archivo JSON.",
                            )
                        }
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            pasos.indices.forEach { i ->
                val activo = i == pasoActual
                val ancho by animateDpAsState(if (activo) 24.dp else 8.dp, label = "Indicador paso")
                Box(
                    Modifier.padding(horizontal = 4.dp)
                        .height(8.dp)
                        .width(ancho)
                        .clip(CircleShape)
                        .background(if (activo) accent else panel)
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (pasoActual > 0) {
                OutlinedButton(
                    onClick = { pasoActual-- },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("Atrás")
                }
            }
            Button(
                onClick = {
                    if (ultimoPaso) {
                        a.app.set(CLAVE_BIENVENIDA_VISTA, "true")
                        alTerminar()
                    } else {
                        pasoActual++
                    }
                },
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(if (ultimoPaso) "Empezar" else "Siguiente")
            }
        }
    }
}

@Composable
private fun TarjetaConsejoBienvenida(titulo: String, descripcion: String) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(panel)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Label(titulo)
        Text(descripcion, color = muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}
