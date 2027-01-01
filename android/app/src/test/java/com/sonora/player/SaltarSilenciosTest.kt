package com.sonora.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.ToInt16PcmAudioProcessor
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.google.common.collect.ImmutableList
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random
import org.junit.Test

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class SaltarSilenciosTest {
    private val formato = AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)

    private fun pcm(aleatorio: Random, frames: Int): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
        val silencio = aleatorio.nextInt(3) == 0
        repeat(frames) {
            val muestra = if (silencio) 0 else (aleatorio.nextInt(-12000, 12000)).toShort()
            buffer.putShort(muestra)
            buffer.putShort(muestra)
        }
        buffer.flip()
        return buffer
    }

    private fun drenar(pipeline: AudioProcessingPipeline) {
        while (true) {
            val salida = pipeline.getOutput()
            if (!salida.hasRemaining()) break
            salida.position(salida.limit())
        }
    }

    private fun drenarHastaFin(pipeline: AudioProcessingPipeline) {
        pipeline.queueEndOfStream()
        var pasos = 0
        while (!pipeline.isEnded() && pasos < 10000) {
            val salida = pipeline.getOutput()
            salida.position(salida.limit())
            pasos++
        }
        if (!pipeline.isEnded()) error("La cadena no termina tras ${pasos} pasos")
    }

    @Test
    fun pideSalidaAntesDelPrimerBufferConSaltarSilenciosApagadoYEncendido() {
        listOf(false, true).forEach { activar ->
            val procesador = PlaybackAudioProcessor()
            val cadena =
                DefaultAudioSink.DefaultAudioProcessorChain(*arrayOf<AudioProcessor>(procesador))
            val processors = ImmutableList.builder<AudioProcessor>()
            processors.add(ToInt16PcmAudioProcessor())
            processors.addAll(cadena.audioProcessors.asList())
            val pipeline = AudioProcessingPipeline(processors.build())
            cadena.applySkipSilenceEnabled(activar)
            pipeline.configure(formato)
            pipeline.flush()
            // DefaultAudioSink consulta la salida de la cadena antes de encolar el primer búfer.
            drenar(pipeline)
            pipeline.queueInput(pcm(Random(1), 1024))
            drenar(pipeline)
            drenarHastaFin(pipeline)
        }
    }

    @Test
    fun alternarSaltarSilenciosEntreFormatosDistintos() {
        val aleatorio = Random(7)
        val procesador = PlaybackAudioProcessor()
        val cadena =
            DefaultAudioSink.DefaultAudioProcessorChain(*arrayOf<AudioProcessor>(procesador))
        val processors = ImmutableList.builder<AudioProcessor>()
        processors.add(ToInt16PcmAudioProcessor())
        processors.addAll(cadena.audioProcessors.asList())
        val pipeline = AudioProcessingPipeline(processors.build())
        val formatos =
            listOf(
                AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT),
                AudioFormat(48_000, 1, C.ENCODING_PCM_16BIT),
                AudioFormat(44_100, 1, C.ENCODING_PCM_16BIT),
                AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT),
            )
        formatos.forEachIndexed { indice, formato ->
            cadena.applySkipSilenceEnabled(indice % 2 == 0)
            pipeline.configure(formato)
            pipeline.flush()
            repeat(20) {
                val frames = aleatorio.nextInt(1, 4096)
                val canales = formato.channelCount
                val buffer =
                    ByteBuffer.allocateDirect(frames * canales * 2).order(ByteOrder.nativeOrder())
                val silencio = aleatorio.nextInt(3) == 0
                repeat(frames * canales) {
                    buffer.putShort(if (silencio) 0 else aleatorio.nextInt(-12000, 12000).toShort())
                }
                buffer.flip()
                pipeline.queueInput(buffer)
                drenar(pipeline)
            }
            drenarHastaFin(pipeline)
        }
    }

    @Test
    fun alternarSaltarSilenciosConCadenaCompleta() {
        val aleatorio = Random(42)
        val procesador = PlaybackAudioProcessor()
        val cadena =
            DefaultAudioSink.DefaultAudioProcessorChain(*arrayOf<AudioProcessor>(procesador))
        val processors = ImmutableList.builder<AudioProcessor>()
        processors.add(ToInt16PcmAudioProcessor())
        processors.addAll(cadena.audioProcessors.asList())
        val pipeline = AudioProcessingPipeline(processors.build())
        pipeline.configure(formato)
        cadena.applySkipSilenceEnabled(false)
        pipeline.flush()

        repeat(80) { iteracion ->
            if (iteracion % 7 == 0) {
                val activar = iteracion % 14 == 0
                cadena.applySkipSilenceEnabled(activar)
                pipeline.flush()
            }
            if (iteracion % 11 == 0) {
                procesador.setBands(doubleArrayOf(3.0, -2.0, 0.0, 4.0, -1.0))
            }
            if (iteracion % 13 == 0) {
                procesador.setKaraoke(iteracion % 26 == 0)
            }
            if (iteracion % 17 == 0) {
                procesador.setVisualizadorActivo(iteracion % 34 == 0)
            }
            if (iteracion % 19 == 0) {
                procesador.setNormalization(if (iteracion % 38 == 0) 0.0 else 4.0, iteracion % 38 == 0)
            }
            val frames = aleatorio.nextInt(1, 4096)
            pipeline.queueInput(pcm(aleatorio, frames))
            drenar(pipeline)
        }
        pipeline.queueEndOfStream()
        drenar(pipeline)
    }
}
