package com.sonora.player.data

import com.sonora.player.domain.BPM_MAXIMO
import com.sonora.player.domain.BPM_MINIMO
import com.sonora.player.domain.promedioBpm

data class ProgresoRitmo(
    val actual: Int,
    val total: Int,
    val cancion: String,
)

fun Ritmo.esVigente(cancion: Song): Boolean =
    manual || generation == cancion.generation

fun Song.pendienteRitmo(ritmo: Ritmo?): Boolean =
    ritmo == null || (!ritmo.manual && ritmo.generation != generation)

fun List<Song>.pendientesRitmo(ritmos: Map<String, Ritmo>): List<Song> =
    distinctBy { it.id }.filter { it.pendienteRitmo(ritmos[it.id]) }

fun Song.bpmConocido(ritmos: Map<String, Ritmo>): Int? =
    ritmos[id]?.takeIf { it.esVigente(this) }?.bpm?.takeIf { it in BPM_MINIMO..BPM_MAXIMO }

fun List<Song>.bpmPromedio(ritmos: Map<String, Ritmo>): Int? =
    mapNotNull { it.bpmConocido(ritmos) }.promedioBpm()
