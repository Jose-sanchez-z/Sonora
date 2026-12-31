package com.sonora.player.domain

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt

enum class ZonaRitmo(val etiqueta: String, val detalle: String) {
    LENTO("Lento", "Menos de 90 BPM"),
    MODERADO("Moderado", "90 a 119 BPM"),
    RAPIDO("Rápido", "120 a 149 BPM"),
    INTENSO("Intenso", "150 BPM o más");

    companion object {
        fun de(bpm: Int): ZonaRitmo =
            when {
                bpm < 90 -> LENTO
                bpm < 120 -> MODERADO
                bpm < 150 -> RAPIDO
                else -> INTENSO
            }
    }
}

const val BPM_MINIMO = 30
const val BPM_MAXIMO = 300

/**
 * Estima el ritmo a partir de una envolvente de energía (RMS) muestreada a
 * [fotogramasPorSegundo]. Se usa autocorrelación del incremento de energía y una
 * preferencia suave por tempos cercanos a 130 BPM para evitar ambigüedades.
 */
fun estimarBpm(energia: FloatArray, fotogramasPorSegundo: Float = 50f): Int? {
    if (fotogramasPorSegundo <= 0f || energia.size < fotogramasPorSegundo * 6f) return null
    val limpia = FloatArray(energia.size) { i ->
        energia[i].takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    }
    val pico = limpia.maxOrNull() ?: return null
    if (pico <= 1e-6f) return null

    // El incremento positivo resalta los ataques y elimina variaciones lentas.
    val ataque = FloatArray(limpia.size)
    for (i in 1 until limpia.size) {
        ataque[i] = max(0f, limpia[i] - limpia[i - 1])
    }
    val media = ataque.average().toFloat()
    for (i in ataque.indices) ataque[i] = max(0f, ataque[i] - media * 0.5f)
    val maxAtaque = ataque.maxOrNull() ?: return null
    if (maxAtaque <= 1e-6f) return null

    val minimo = 50
    val maximo = 210
    var mejorBpm = 0
    var mejorPuntaje = 0.0
    for (bpm in minimo..maximo) {
        val retardo = fotogramasPorSegundo * 60f / bpm
        val correlacion = correlacionAtaque(ataque, retardo)
        if (correlacion <= 0.0) continue
        // Armónicos: un patrón regular también correlaciona al doble del periodo.
        val armonico = correlacionAtaque(ataque, retardo * 2f)
        val puntajeBase = correlacion + 0.35 * armonico
        val octavas = ln(bpm / 130f) / ln(2f)
        val preferencia = exp(-0.5 * (octavas / 1.1) * (octavas / 1.1))
        val puntaje = puntajeBase * preferencia
        if (puntaje > mejorPuntaje) {
            mejorPuntaje = puntaje
            mejorBpm = bpm
        }
    }
    if (mejorPuntaje <= 1e-9) return null
    return mejorBpm.coerceIn(BPM_MINIMO, BPM_MAXIMO)
}

private fun correlacionAtaque(ataque: FloatArray, retardo: Float): Double {
    val inicio = retardo.toInt()
    if (inicio + 2 >= ataque.size) return 0.0
    val entero = retardo.toInt()
    val fraccion = retardo - entero
    var suma = 0.0
    var pares = 0
    var i = 0
    while (i + entero + 1 < ataque.size) {
        val siguiente = ataque[i + entero] * (1f - fraccion) + ataque[i + entero + 1] * fraccion
        suma += ataque[i] * siguiente
        pares++
        i++
    }
    return if (pares > 0) suma / pares else 0.0
}

/** Redondea y valida un BPM dentro del rango permitido. */
fun normalizarBpm(valor: Int): Int? =
    valor.takeIf { it in BPM_MINIMO..BPM_MAXIMO }?.let { it.coerceIn(BPM_MINIMO, BPM_MAXIMO) }

fun List<Int>.promedioBpm(): Int? =
    takeIf { it.isNotEmpty() }?.let { valores ->
        (valores.sum().toDouble() / valores.size).roundToInt().coerceIn(BPM_MINIMO, BPM_MAXIMO)
    }

fun diferenciaBpm(a: Int, b: Int): Int = abs(a - b)
