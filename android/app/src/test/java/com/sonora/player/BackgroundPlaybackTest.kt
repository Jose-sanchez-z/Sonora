package com.sonora.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.sonora.player.player.PlaybackService
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class BackgroundPlaybackTest {
    private fun pcmBuffer(samples: ShortArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { buffer.putShort(it) }
        buffer.flip()
        return buffer
    }

    private fun readSamples(buffer: ByteBuffer): ShortArray {
        val out = ShortArray(buffer.remaining() / 2)
        for (i in out.indices) out[i] = buffer.getShort()
        return out
    }

    @Test
    fun tickDelayUses500msInBackgroundExceptLoopOrCrossfade() {
        assertEquals(
            100L,
            PlaybackService.tickDelayMs(
                playing = true,
                foreground = true,
                loopActive = false,
                crossfadeActive = false,
            ),
        )
        assertEquals(
            500L,
            PlaybackService.tickDelayMs(
                playing = true,
                foreground = false,
                loopActive = false,
                crossfadeActive = false,
            ),
        )
        assertEquals(
            100L,
            PlaybackService.tickDelayMs(
                playing = true,
                foreground = false,
                loopActive = true,
                crossfadeActive = false,
            ),
        )
        assertEquals(
            100L,
            PlaybackService.tickDelayMs(
                playing = true,
                foreground = false,
                loopActive = false,
                crossfadeActive = true,
            ),
        )
        assertEquals(
            500L,
            PlaybackService.tickDelayMs(
                playing = false,
                foreground = true,
                loopActive = true,
                crossfadeActive = true,
            ),
        )
    }

    @Test
    fun flatEqWithoutNormalizationCopiesSamplesBitForBit() {
        val processor = PlaybackAudioProcessor()
        processor.configure(AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val input = ShortArray(200) { i -> (sin(i * 0.1) * 12_000).toInt().toShort() }
        processor.queueInput(pcmBuffer(input))
        val output = readSamples(processor.output)

        assertArrayEquals(input, output)
    }

    @Test
    fun flatEqPreservesReplayGainNormalization() {
        val processor = PlaybackAudioProcessor()
        processor.configure(AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.setNormalization(-6.0, false)
        processor.flush()

        val input = ShortArray(200) { 10_000 }
        processor.queueInput(pcmBuffer(input))
        val output = readSamples(processor.output)

        val expected = 5_012.0
        assertTrue(
            "Expected attenuated sample near $expected but got ${output.last()}",
            abs(output.last() - expected) < 10.0,
        )
    }

    @Test
    fun flatEqPreservesAutoLevelNormalization() {
        val processor = PlaybackAudioProcessor()
        processor.configure(AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.setNormalization(0.0, true)
        processor.flush()

        val input = ShortArray(44_100) { i -> (if ((i / 2) % 2 == 0) 20_000 else -20_000).toShort() }
        processor.queueInput(pcmBuffer(input))
        val output = readSamples(processor.output)

        assertTrue(
            "Expected auto-level to attenuate loud signal, got ${abs(output.last().toInt())}",
            abs(output.last().toInt()) < 15_000,
        )
    }

    @Test
    fun togglingEqActiveToFlatResetsWithoutErrors() {
        val processor = PlaybackAudioProcessor()
        processor.configure(AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val input = ShortArray(200) { i -> (sin(i * 0.2) * 8_000).toInt().toShort() }
        processor.setBands(doubleArrayOf(6.0, 0.0, -3.0, 0.0, 4.0))
        processor.queueInput(pcmBuffer(input))
        val eqOut = readSamples(processor.output)
        assertEquals(input.size, eqOut.size)

        processor.setBands(DoubleArray(5))
        processor.queueInput(pcmBuffer(input))
        val flatOut = readSamples(processor.output)
        assertArrayEquals(input, flatOut)
    }
}
