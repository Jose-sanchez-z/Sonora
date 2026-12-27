package com.sonora.player.util

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.sonora.player.Sonora
import com.sonora.player.data.Song
import com.sonora.player.data.Waveform
import com.sonora.player.data.location
import com.sonora.player.domain.normalizeWaveform
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val WAVEFORM_BUCKETS = 160
private val waveformLocks = ConcurrentHashMap<String, Mutex>()

/**
 * Obtiene la forma de onda de una canción. Se decodifica una sola vez y se guarda
 * en la tabla Waveform asociada a la generación del archivo; si el archivo cambia,
 * se vuelve a calcular.
 */
suspend fun Sonora.waveform(song: Song): ByteArray? =
    withContext(Dispatchers.IO) {
        val cacheKey = "${song.id}:${song.generation}"
        val lock = waveformLocks.getOrPut(cacheKey) { Mutex() }
        lock.withLock {
            db.waveform(song.id)
                ?.takeIf { it.generation == song.generation && it.samples.isNotEmpty() }
                ?.let { return@withLock it.samples }
            val samples = decodeWaveform(song.location, song.duration, WAVEFORM_BUCKETS) ?: return@withLock null
            if (samples.isNotEmpty()) {
                runsCatching { db.saveWaveform(Waveform(song.id, song.generation, samples)) }
            }
            samples
        }
    }

private inline fun runsCatching(block: () -> Unit) {
    runCatching(block)
}

private fun MediaFormat.intOr(key: String, fallback: Int): Int =
    if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(fallback) else fallback

private fun MediaFormat.longOr(key: String, fallback: Long): Long =
    if (containsKey(key)) runCatching { getLong(key) }.getOrDefault(fallback) else fallback

private fun Context.decodeWaveform(uri: Uri, durationMs: Long, buckets: Int): ByteArray? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(this, uri, null)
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
        val sampleRate = format.intOr(MediaFormat.KEY_SAMPLE_RATE, 44_100).coerceAtLeast(1)
        var channels = format.intOr(MediaFormat.KEY_CHANNEL_COUNT, 1).coerceAtLeast(1)
        var encoding = format.intOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        val totalMs =
            durationMs.takeIf { it > 0 }
                ?: (format.longOr(MediaFormat.KEY_DURATION, 0L) / 1000L)
        val estimatedSamples = max(1L, sampleRate.toLong() * max(1L, totalMs) / 1000L)
        val samplesPerBucket = max(1L, estimatedSamples / buckets)
        val energy = FloatArray(buckets)
        val framesPerBucket = LongArray(buckets)

        val decoder = MediaCodec.createDecoderByType(mime)
        codec = decoder
        decoder.configure(format, null, null, 0)
        decoder.start()

        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var frames = 0L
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
                    channels = out.intOr(MediaFormat.KEY_CHANNEL_COUNT, channels).coerceAtLeast(1)
                    encoding = out.intOr(MediaFormat.KEY_PCM_ENCODING, encoding)
                }
                outIndex >= 0 -> {
                    if (info.size > 0) {
                        val buffer = decoder.getOutputBuffer(outIndex)
                        if (buffer != null) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            buffer.order(ByteOrder.LITTLE_ENDIAN)
                            frames =
                                accumulatePcm(
                                    buffer,
                                    encoding,
                                    channels,
                                    energy,
                                    framesPerBucket,
                                    frames,
                                    samplesPerBucket,
                                    buckets,
                                )
                        }
                    }
                    decoder.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
        }
        val values =
            FloatArray(buckets) { i ->
                if (framesPerBucket[i] > 0) energy[i] / framesPerBucket[i] else 0f
            }
        return normalizeWaveform(values).takeIf { nonZero(it) }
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

private fun nonZero(samples: ByteArray) = samples.any { it.toInt() and 0xff > 1 }

private fun accumulatePcm(
    buffer: ByteBuffer,
    encoding: Int,
    channels: Int,
    energy: FloatArray,
    framesPerBucket: LongArray,
    startFrame: Long,
    samplesPerBucket: Long,
    buckets: Int,
): Long {
    val bytesPerSample =
        when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> 4
            AudioFormat.ENCODING_PCM_8BIT -> 1
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
            else -> 2
        }
    val frameBytes = bytesPerSample * channels
    if (frameBytes <= 0) return startFrame
    var index = buffer.position()
    val limit = buffer.limit()
    var frame = startFrame
    while (index + frameBytes <= limit) {
        var sum = 0f
        for (channel in 0 until channels) {
            val sample =
                when (bytesPerSample) {
                    1 -> {
                        val value = (buffer.get(index + channel).toInt() and 0xff) - 128
                        value / 128f
                    }
                    3 -> {
                        val a = buffer.get(index + channel * 3).toInt() and 0xff
                        val b = buffer.get(index + channel * 3 + 1).toInt() and 0xff
                        val c = buffer.get(index + channel * 3 + 2).toInt() and 0xff
                        val value = a or (b shl 8) or (c shl 16)
                        val signed = if (value and 0x800000 != 0) value or 0xff000000.toInt() else value
                        signed / 8388608f
                    }
                    4 -> buffer.getFloat(index + channel * 4).coerceIn(-1f, 1f)
                    else -> {
                        val lo = buffer.get(index + channel * 2).toInt() and 0xff
                        val hi = buffer.get(index + channel * 2 + 1).toInt()
                        val value = (hi shl 8) or lo
                        value / 32768f
                    }
                }
            sum += sample * sample
        }
        val bucket = (frame / samplesPerBucket).coerceAtMost((buckets - 1).toLong()).toInt()
        energy[bucket] += sum / channels
        framesPerBucket[bucket]++
        frame++
        index += frameBytes
    }
    return frame
}
