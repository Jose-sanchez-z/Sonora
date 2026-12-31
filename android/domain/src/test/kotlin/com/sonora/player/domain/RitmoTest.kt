package com.sonora.player.domain

import kotlin.math.abs
import kotlin.math.exp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RitmoTest {
    private fun envolventeConPulsos(bpm: Int, segundos: Int = 30, fps: Float = 50f): FloatArray {
        val total = (fps * segundos).toInt()
        val datos = FloatArray(total)
        val intervalo = fps * 60f / bpm
        var tiempo = 0.25f
        while (tiempo < segundos) {
            val centro = (tiempo * fps).toInt()
            for (d in -2..2) {
                val i = centro + d
                if (i in datos.indices) {
                    datos[i] += exp(-0.5 * (d / 0.8) * (d / 0.8)).toFloat()
                }
            }
            tiempo += intervalo / fps
        }
        return datos
    }

    @Test
    fun estimaTemposComunesDesdeLaEnvolventeDeEnergia() {
        for (bpm in listOf(80, 100, 120, 140, 160)) {
            val estimado = estimarBpm(envolventeConPulsos(bpm))
            assertNotNull("Sin resultado para $bpm BPM", estimado)
            assertTrue(
                "Esperaba cerca de $bpm BPM, obtuve $estimado",
                abs(estimado!! - bpm) <= 2,
            )
        }
    }

    @Test
    fun ignoraSilenciosYEnvolventesUniformes() {
        assertNull(estimarBpm(FloatArray(0)))
        assertNull(estimarBpm(FloatArray(2_000)))
        assertNull(estimarBpm(FloatArray(2_000) { 0.5f }))
        assertNull(estimarBpm(FloatArray(40) { 0.5f }))
    }

    @Test
    fun zonasYNormalizacionDeBpmSonCoherentes() {
        assertEquals(ZonaRitmo.LENTO, ZonaRitmo.de(89))
        assertEquals(ZonaRitmo.MODERADO, ZonaRitmo.de(90))
        assertEquals(ZonaRitmo.RAPIDO, ZonaRitmo.de(120))
        assertEquals(ZonaRitmo.INTENSO, ZonaRitmo.de(150))
        assertEquals(120, normalizarBpm(120))
        assertNull(normalizarBpm(29))
        assertNull(normalizarBpm(301))
        assertEquals(110, listOf(100, 110, 120).promedioBpm())
        assertNull(emptyList<Int>().promedioBpm())
        assertEquals(10, diferenciaBpm(100, 110))
    }
}
