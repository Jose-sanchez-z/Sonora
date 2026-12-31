package com.sonora.player.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.RingtoneManager
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal fun validarRangoTono(
    inicioMs: Long,
    finMs: Long,
    duracionMs: Long,
    minimoMs: Long = 1_000L,
    maximoMs: Long = 45_000L,
): Pair<Long, Long> {
    val duracion = duracionMs.coerceAtLeast(minimoMs)
    val inicio = inicioMs.coerceIn(0L, (duracion - minimoMs).coerceAtLeast(0L))
    val tope = (inicio + maximoMs).coerceAtMost(duracion)
    val fin = finMs.coerceIn((inicio + minimoMs).coerceAtMost(duracion), tope)
    return inicio to fin
}

internal fun cabeceraWav(
    tamanoDatos: Int,
    frecuencia: Int,
    canales: Int,
    bitsPorMuestra: Int = 16,
): ByteArray {
    val bytesPorSegundo = frecuencia * canales * (bitsPorMuestra / 8)
    val alineacionBloque = canales * (bitsPorMuestra / 8)
    return ByteBuffer.allocate(44)
        .order(ByteOrder.LITTLE_ENDIAN)
        .apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + tamanoDatos)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(canales.toShort())
            putInt(frecuencia)
            putInt(bytesPorSegundo)
            putShort(alineacionBloque.toShort())
            putShort(bitsPorMuestra.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(tamanoDatos)
        }
        .array()
}

private fun nombreArchivoSeguro(titulo: String, esAlarma: Boolean): String {
    val base =
        titulo
            .replace(Regex("[^a-zA-Z0-9áéíóúÁÉÍÓÚñÑ_-]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "sonora_audio" }
    val sufijo = if (esAlarma) "alarma" else "tono"
    return "${base}_${sufijo}_${System.currentTimeMillis()}.wav"
}

/**
 * Decodifica el fragmento [inicioMs, finMs] a PCM WAV y lo guarda en Ringtones o Alarms
 * sin modificar jamás la canción original.
 */
fun guardarFragmentoComoTono(
    context: Context,
    cancion: Song,
    inicioMs: Long,
    finMs: Long,
    esAlarma: Boolean,
): Uri {
    val (inicio, fin) = validarRangoTono(inicioMs, finMs, cancion.duration)
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(context, cancion.location, null)
        var pista = -1
        var formato: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                pista = i
                formato = f
                break
            }
        }
        check(pista >= 0 && formato != null) { "No se encontró pista de audio" }
        val mime = checkNotNull(formato.getString(MediaFormat.KEY_MIME))
        var frecuencia = formato.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var canales = formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

        extractor.selectTrack(pista)
        val inicioUs = inicio * 1_000L
        val finUs = fin * 1_000L
        extractor.seekTo(inicioUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

        codec = MediaCodec.createDecoderByType(mime)
        codec.configure(formato, null, null, 0)
        codec.start()

        val pcm = ByteArrayOutputStream()
        val info = MediaCodec.BufferInfo()
        var finEntrada = false
        var finSalida = false
        var terminoRango = false
        val maxBytes = (frecuencia * canales * 2L * 46L).toInt()

        while (!finSalida && !terminoRango && pcm.size() < maxBytes) {
            if (!finEntrada) {
                val indiceEntrada = codec.dequeueInputBuffer(10_000)
                if (indiceEntrada >= 0) {
                    val buffer = codec.getInputBuffer(indiceEntrada)
                    val leidos = if (buffer != null) extractor.readSampleData(buffer, 0) else -1
                    if (leidos < 0) {
                        codec.queueInputBuffer(
                            indiceEntrada,
                            0,
                            0,
                            0,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                        )
                        finEntrada = true
                    } else {
                        val tiempoUs = extractor.sampleTime
                        codec.queueInputBuffer(indiceEntrada, 0, leidos, tiempoUs, 0)
                        extractor.advance()
                        if (tiempoUs > finUs + 250_000L) finEntrada = true
                    }
                }
            }
            val indiceSalida = codec.dequeueOutputBuffer(info, 10_000)
            when {
                indiceSalida == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val nuevo = codec.outputFormat
                    if (nuevo.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        frecuencia = nuevo.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (nuevo.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        canales = nuevo.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                }
                indiceSalida >= 0 -> {
                    val out = codec.getOutputBuffer(indiceSalida)
                    if (out != null && info.size > 0 && info.presentationTimeUs >= inicioUs) {
                        if (info.presentationTimeUs >= finUs) {
                            terminoRango = true
                        } else {
                            out.position(info.offset)
                            out.limit(info.offset + info.size)
                            val bloque = ByteArray(info.size)
                            out.get(bloque)
                            pcm.write(bloque)
                        }
                    }
                    codec.releaseOutputBuffer(indiceSalida, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) finSalida = true
                }
            }
        }

        val datosPcm = pcm.toByteArray()
        check(datosPcm.isNotEmpty()) { "No se pudo extraer audio de ese rango" }

        val nombre = nombreArchivoSeguro(cancion.title, esAlarma)
        val valores =
            ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, nombre)
                put(MediaStore.Audio.Media.TITLE, "${cancion.title} (${if (esAlarma) "Alarma" else "Tono"})")
                put(MediaStore.Audio.Media.ARTIST, cancion.artist)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(
                    MediaStore.Audio.Media.RELATIVE_PATH,
                    if (esAlarma) Environment.DIRECTORY_ALARMS else Environment.DIRECTORY_RINGTONES,
                )
                put(MediaStore.Audio.Media.IS_RINGTONE, !esAlarma)
                put(MediaStore.Audio.Media.IS_ALARM, esAlarma)
                put(MediaStore.Audio.Media.IS_MUSIC, false)
            }
        val destino =
            checkNotNull(
                context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, valores)
            ) {
                "No se pudo crear el archivo de tono"
            }
        context.contentResolver.openOutputStream(destino)?.use { salida ->
            salida.write(cabeceraWav(datosPcm.size, frecuencia, canales))
            salida.write(datosPcm)
        } ?: error("No se pudo escribir el tono")

        RingtoneManager.setActualDefaultRingtoneUri(
            context,
            if (esAlarma) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_RINGTONE,
            destino,
        )
        return destino
    } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor.release() }
    }
}
