package com.sonora.player.domain

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class ShuffleTest {
    private val now = 2_000_000_000_000L
    private val day = 86_400_000L

    @Test
    fun pesosFavorecenOlvidadasYPenalizanRecientes() {
        val olvidada = PlayStat(plays = 1, last = now - 120 * day)
        val nunca = PlayStat(plays = 0, last = 0L)
        val reciente = PlayStat(plays = 40, last = now - 60_000L)
        val wNunca = shuffleWeight(nunca, now)
        val wOlvidada = shuffleWeight(olvidada, now)
        val wReciente = shuffleWeight(reciente, now)
        assertTrue(wNunca > wOlvidada)
        assertTrue(wOlvidada > 1.0)
        assertTrue(wReciente < 0.05)
        assertTrue(wReciente < wOlvidada / 20)
    }

    @Test
    fun ordenInteligenteConservaElementosYEvitaRepeticionesInmediatas() {
        val unicos = List(40) { "s$it" }
        val stats =
            unicos.associateWith { id ->
                when {
                    id == "s0" -> PlayStat(plays = 100, last = now - 1_000L)
                    id == "s5" -> PlayStat(plays = 1, last = now - 120 * day)
                    else -> PlayStat(plays = 0, last = 0L)
                }
            }
        repeat(20) { seed ->
            val ordered = smartShuffle(unicos, { it }, stats, now, Random(seed), avoidFirst = "s0")
            assertEquals(unicos.size, ordered.size)
            assertEquals(unicos.toSet(), ordered.toSet())
            assertNotEquals("s0", ordered.first())
            ordered.zipWithNext().forEach { (a, b) ->
                assertNotEquals("No debe repetir la misma canción seguida", a, b)
            }
            assertEquals(
                ordered,
                smartShuffle(unicos, { it }, stats, now, Random(seed), avoidFirst = "s0"),
            )
        }
        val conDuplicados = unicos + listOf("s0", "s0", "s5")
        val repetido = smartShuffle(conDuplicados, { it }, stats, now, Random(7))
        assertEquals(repetido.groupingBy { it }.eachCount(), conDuplicados.groupingBy { it }.eachCount())

        val semillas = 0 until 40
        val posicionOlvidada =
            semillas
                .map { seed ->
                    smartShuffle(unicos, { it }, stats, now, Random(seed))
                        .indexOf("s5")
                }
                .average()
        val posicionReciente =
            semillas
                .map { seed ->
                    smartShuffle(unicos, { it }, stats, now, Random(seed))
                        .indexOf("s0")
                }
                .average()
        assertTrue(
            "La canción olvidada debe aparecer antes que la reciente",
            posicionOlvidada < posicionReciente - 5,
        )
    }

    @Test
    fun normalizacionDeOndaQuedaEnRango() {
        assertTrue(normalizeWaveform(FloatArray(0)).isEmpty())
        val samples = normalizeWaveform(floatArrayOf(0f, 0.25f, 1f, 4f, -1f, Float.NaN))
        assertEquals(6, samples.size)
        samples.forEach { value ->
            val unsigned = value.toInt() and 0xff
            assertTrue("Valor fuera de rango: $unsigned", unsigned in 0..127)
        }
        val max = samples.maxOf { it.toInt() and 0xff }
        assertEquals(127, max)
    }
}
