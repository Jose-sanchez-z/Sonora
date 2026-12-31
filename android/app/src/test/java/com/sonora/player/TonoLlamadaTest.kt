package com.sonora.player

import com.sonora.player.data.cabeceraWav
import com.sonora.player.data.validarRangoTono
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TonoLlamadaTest {
    @Test
    fun validarRangoRespetaLimitesMinimoYMaximo() {
        val (inicio1, fin1) = validarRangoTono(0L, 60_000L, 180_000L)
        assertEquals(0L, inicio1)
        assertEquals(45_000L, fin1)

        val (inicio2, fin2) = validarRangoTono(10_000L, 10_200L, 180_000L)
        assertEquals(10_000L, inicio2)
        assertEquals(11_000L, fin2)

        val (inicio3, fin3) = validarRangoTono(90_000L, 95_000L, 100_000L)
        assertEquals(90_000L, inicio3)
        assertEquals(95_000L, fin3)
    }

    @Test
    fun cabeceraWavTiene44BytesYFirmaValida() {
        val header = cabeceraWav(tamanoDatos = 1_000, frecuencia = 44_100, canales = 2)
        assertEquals(44, header.size)
        assertEquals("RIFF", String(header.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WAVE", String(header.copyOfRange(8, 12), Charsets.US_ASCII))
        assertEquals("fmt ", String(header.copyOfRange(12, 16), Charsets.US_ASCII))
        assertEquals("data", String(header.copyOfRange(36, 40), Charsets.US_ASCII))
        assertTrue(header[20].toInt() == 1) // PCM
    }
}
