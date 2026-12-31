package com.sonora.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class KaraokeTest {
    private fun pcmEstereo(izquierda: Short, derecha: Short, frames: Int = 100): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
        repeat(frames) {
            buffer.putShort(izquierda)
            buffer.putShort(derecha)
        }
        buffer.flip()
        return buffer
    }

    private fun pcmMono(muestra: Short, frames: Int = 100): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(frames * 2).order(ByteOrder.nativeOrder())
        repeat(frames) { buffer.putShort(muestra) }
        buffer.flip()
        return buffer
    }

    @Test
    fun atenuaVozCentradaYPreservaInformacionEstereo() {
        val processor = PlaybackAudioProcessor()
        processor.configure(AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.setKaraoke(true)
        processor.flush()

        // Señal centrada (L == R): voz típica
        processor.queueInput(pcmEstereo(10_000, 10_000))
        val salidaCentro = processor.output
        val muestraCentro = abs(salidaCentro.getShort().toInt())
        assertTrue("Se esperaba atenuación fuerte en centro, quedó $muestraCentro", muestraCentro < 2_000)

        // Señal lateral (L == -R): instrumentos estéreo
        processor.queueInput(pcmEstereo(10_000, -10_000))
        val salidaLado = processor.output
        val muestraLado = abs(salidaLado.getShort().toInt())
        assertTrue("Se esperaba preservar señal estéreo lateral, quedó $muestraLado", muestraLado > 9_000)
    }

    @Test
    fun alDesactivarKaraokeLaSenalCentralVuelveIntacta() {
        val processor = PlaybackAudioProcessor()
        processor.configure(AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.setKaraoke(true)
        processor.flush()
        processor.queueInput(pcmEstereo(10_000, 10_000))
        val atenuada = abs(processor.output.getShort().toInt())
        assertTrue(atenuada < 2_000)

        processor.setKaraoke(false)
        processor.queueInput(pcmEstereo(10_000, 10_000))
        val salida = processor.output
        assertEquals(10_000, salida.getShort().toInt())
        assertEquals(10_000, salida.getShort().toInt())
    }

    @Test
    fun audioMonoNoSeAtenuaNiSeDesplaza() {
        val processor = PlaybackAudioProcessor()
        processor.configure(AudioFormat(44_100, 1, C.ENCODING_PCM_16BIT))
        processor.setKaraoke(true)
        processor.flush()
        processor.queueInput(pcmMono(12_000))
        val salida = processor.output
        repeat(100) { assertEquals(12_000, salida.getShort().toInt()) }
    }
}
