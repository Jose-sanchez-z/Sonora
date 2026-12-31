package com.sonora.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class VisualizadorTest {
    private fun pcmBuffer(samples: ShortArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { buffer.putShort(it) }
        buffer.flip()
        return buffer
    }

    @Test
    fun visualizadorSoloCalculaCuandoEstaActivoYSinAlterarElAudio() {
        val processor = PlaybackAudioProcessor()
        processor.configure(AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val input = ShortArray(2_400) { i -> (sin(i * 0.1) * 16_000).toInt().toShort() }
        processor.queueInput(pcmBuffer(input))
        assertTrue(processor.nivelesVisualizador.all { it == 0f })

        processor.setVisualizadorActivo(true)
        processor.queueInput(pcmBuffer(input))
        val out = processor.output
        val copied = ShortArray(out.remaining() / 2)
        for (i in copied.indices) copied[i] = out.getShort()
        assertArrayEquals(input, copied)
        assertEquals(24, processor.nivelesVisualizador.size)
        assertTrue(processor.nivelesVisualizador.any { it > 0.1f })

        processor.setVisualizadorActivo(false)
        assertTrue(processor.nivelesVisualizador.all { it == 0f })
    }
}
