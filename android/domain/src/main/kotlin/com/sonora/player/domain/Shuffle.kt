package com.sonora.player.domain

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

data class PlayStat(val plays: Int = 0, val listened: Long = 0, val last: Long = 0L)

private const val DAY_MS = 86_400_000.0

/**
 * Peso relativo para el aleatorio inteligente: favorece canciones poco escuchadas
 * u olvidadas y reduce la probabilidad de repetir las más recientes o frecuentes.
 */
fun shuffleWeight(stat: PlayStat?, now: Long): Double {
    if (stat == null) return 2.0
    val plays = max(0, stat.plays)
    val days =
        if (stat.last <= 0L) Double.POSITIVE_INFINITY
        else max(0.0, (now - stat.last) / DAY_MS)
    val forgotten =
        when {
            stat.last <= 0L -> 4.0
            days >= 90 -> 3.5
            days >= 30 -> 2.8
            days >= 7 -> 1.8
            days >= 2 -> 1.1
            days >= 0.5 -> 0.5
            else -> 0.12
        }
    val repetitions = 1.0 / (1.0 + ln(1.0 + plays))
    return (forgotten * repetitions).coerceAtLeast(0.02)
}

/**
 * Ordena aleatoriamente con pesos usando muestreo sin reemplazo. Evita colocar
 * dos canciones iguales seguidas cuando existen alternativas.
 */
fun <T> smartShuffle(
    items: List<T>,
    key: (T) -> String,
    stats: Map<String, PlayStat>,
    now: Long,
    random: Random = Random.Default,
    avoidFirst: String? = null,
): List<T> {
    if (items.size < 2) return items
    val remaining = items.toMutableList()
    val result = ArrayList<T>(items.size)
    var previous = avoidFirst
    while (remaining.isNotEmpty()) {
        val candidates =
            if (remaining.size > 1) remaining.filter { key(it) != previous } else remaining
        val pool = candidates.ifEmpty { remaining }
        val weights = DoubleArray(pool.size) { shuffleWeight(stats[key(pool[it])], now) }
        val total = weights.sum()
        var pick = if (total.isFinite() && total > 0.0) random.nextDouble() * total else 0.0
        var chosen = pool.lastIndex
        for (i in weights.indices) {
            pick -= weights[i]
            if (pick <= 0.0) {
                chosen = i
                break
            }
        }
        val item = pool[chosen]
        result.add(item)
        remaining.removeAt(remaining.indexOf(item))
        previous = key(item)
    }
    return result
}

/** Convierte valores RMS (o energía) en 0..127 bytes listos para dibujar la onda. */
fun normalizeWaveform(values: FloatArray): ByteArray {
    if (values.isEmpty()) return ByteArray(0)
    val peak = values.maxOrNull()?.takeIf { it.isFinite() && it > 0f } ?: 1f
    return ByteArray(values.size) { i ->
        val energy = values[i].takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
        val scaled = sqrt((energy / peak).coerceIn(0f, 1f)) * 126f + 1f
        scaled.toInt().coerceIn(0, 127).toByte()
    }
}
