package com.sonora.player.util

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.sonora.player.Sonora
import com.sonora.player.data.Song
import com.sonora.player.data.location
import com.sonora.player.domain.estimarBpm
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val RITMO_FOTOGRAMAS_POR_SEGUNDO = 50
private const val RITMO_SEGUNDOS_MAXIMOS = 90

/**
 * Decodifica una canción en segundo plano, obtiene su envolvente de energía y
 * estima el BPM. No guarda el resultado: el llamador decide si ya existía un
 * análisis vigente antes de invocar esta función.
 */
suspend fun Sonora.calcularBpm(cancion: Song): Int? =
    withContext(Dispatchers.IO) {
        val energia =
            decodificarEnergiaRitmo(this@calcularBpm, cancion.location)
                ?: return@withContext null
        estimarBpm(energia, RITMO_FOTOGRAMAS_POR_SEGUNDO.toFloat())
    }

private fun MediaFormat.intOr(key: String, fallback: Int): Int =
    if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(fallback) else fallback

private fun MediaFormat.longOr(key: String, fallback: Long): Long =
    if (containsKey(key)) runCatching { getLong(key) }.getOrDefault(fallback) else fallback

private fun decodificarEnergiaRitmo(context: Context, uri: Uri): FloatArray? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(context, uri, null)
        var track = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val candidate = extractor.getTrackFormat(i)
            val mime = candidate.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                track = i
                format = candidate
                break
            }
        }
        if (track < 0 || format == null) return null
        extractor.selectTrack(track)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
        var sampleRate = format.intOr(MediaFormat.KEY_SAMPLE_RATE, 44_100).coerceAtLeast(1)
        var channels = format.intOr(MediaFormat.KEY_CHANNEL_COUNT, 1).coerceAtLeast(1)
        var encoding =
            format.intOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        var framesPorBloque = max(1, sampleRate / RITMO_FOTOGRAMAS_POR_SEGUNDO)
        val totalBloques = RITMO_FOTOGRAMAS_POR_SEGUNDO * RITMO_SEGUNDOS_MAXIMOS
        val sumas = DoubleArray(totalBloques)
        val cuentas = IntArray(totalBloques)

        val decoder = MediaCodec.createDecoderByType(mime)
        codec = decoder
        decoder.configure(format, null, null, 0)
        decoder.start()

        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var frame = 0L
        while (!outputDone) {
            if (!inputDone) {
                val inputIndex = decoder.dequeueInputBuffer(10_000L)
                if (inputIndex >= 0) {
                    val input = decoder.getInputBuffer(inputIndex)
                    if (input == null) {
                        inputDone = true
                    } else {
                        val size = extractor.readSampleData(input, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(
                                inputIndex,
                                0,
                                size,
                                extractor.sampleTime.coerceAtLeast(0L),
                                0,
                            )
                            extractor.advance()
                        }
                    }
                }
            }
            val outIndex = decoder.dequeueOutputBuffer(info, 10_000L)
            when {
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val out = decoder.outputFormat
                    val nuevoSampleRate =
                        out.intOr(MediaFormat.KEY_SAMPLE_RATE, sampleRate).coerceAtLeast(1)
                    val nuevosCanales =
                        out.intOr(MediaFormat.KEY_CHANNEL_COUNT, channels).coerceAtLeast(1)
                    if (nuevoSampleRate != sampleRate || nuevosCanales != channels) {
                        sampleRate = nuevoSampleRate
                        channels = nuevosCanales
                        framesPorBloque =
                            max(1, sampleRate / RITMO_FOTOGRAMAS_POR_SEGUNDO)
                        // Si cambia el formato de salida, reiniciamos la envolvente para
                        // no mezclar marcos con distinta frecuencia de muestreo.
                        sumas.fill(0.0)
                        cuentas.fill(0)
                        frame = 0L
                    }
                    encoding = out.intOr(MediaFormat.KEY_PCM_ENCODING, encoding)
                }
                outIndex >= 0 -> {
                    if (info.size > 0) {
                        val buffer = decoder.getOutputBuffer(outIndex)
                        if (buffer != null) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            buffer.order(ByteOrder.LITTLE_ENDIAN)
                            frame =
                                acumularEnergia(
                                    buffer,
                                    encoding,
                                    channels,
                                    sumas,
                                    cuentas,
                                    frame,
                                    framesPorBloque,
                                    totalBloques,
                                )
                        }
                    }
                    decoder.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                }
            }
            if (frame >= totalBloques.toLong() * framesPorBloque) outputDone = true
        }
        val energia =
            FloatArray(totalBloques) { i ->
                if (cuentas[i] > 0) sqrt(sumas[i] / cuentas[i]).toFloat() else 0f
            }
        val fin = energia.indexOfLast { it > 1e-7f }
        if (fin < RITMO_FOTOGRAMAS_POR_SEGUNDO * 6) return null
        return energia.copyOf(fin + 1)
    } catch (_: Exception) {
        return null
    } finally {
        codec?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        extractor.release()
    }
}

private fun acumularEnergia(
    buffer: ByteBuffer,
    encoding: Int,
    channels: Int,
    sumas: DoubleArray,
    cuentas: IntArray,
    inicioFrame: Long,
    framesPorBloque: Int,
    totalBloques: Int,
): Long {
    val bytesPorMuestra =
        when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> 4
            AudioFormat.ENCODING_PCM_8BIT -> 1
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
            else -> 2
        }
    val bytesPorMarco = bytesPorMuestra * channels
    if (bytesPorMarco <= 0) return inicioFrame
    var indice = buffer.position()
    val limite = buffer.limit()
    var frame = inicioFrame
    while (indice + bytesPorMarco <= limite) {
        val bloque = (frame / framesPorBloque).toInt()
        if (bloque >= totalBloques) break
        var suma = 0.0
        for (canal in 0 until channels) {
            val pos = indice + canal * bytesPorMuestra
            val muestra =
                when (bytesPorMuestra) {
                    1 -> ((buffer.get(pos).toInt() and 0xff) - 128) / 128f
                    3 -> {
                        val a = buffer.get(pos).toInt() and 0xff
                        val b = buffer.get(pos + 1).toInt() and 0xff
                        val c = buffer.get(pos + 2).toInt() and 0xff
                        val valor = a or (b shl 8) or (c shl 16)
                        val conSigno =
                            if (valor and 0x800000 != 0) valor or 0xff000000.toInt() else valor
                        conSigno / 8388608f
                    }
                    4 -> buffer.getFloat(pos).coerceIn(-1f, 1f)
                    else -> {
                        val lo = buffer.get(pos).toInt() and 0xff
                        val hi = buffer.get(pos + 1).toInt()
                        val valor = (hi shl 8) or lo
                        valor / 32768f
                    }
                }
            suma += muestra.toDouble() * muestra
        }
        sumas[bloque] += suma / channels
        cuentas[bloque]++
        frame++
        indice += bytesPorMarco
    }
    return frame
}
