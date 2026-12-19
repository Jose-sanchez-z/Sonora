package com.sonora.player.util

import android.content.Context
import android.graphics.*
import android.util.Size
import com.kyant.taglib.TagLib
import com.sonora.player.data.*
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private val permits = Semaphore(3)

private const val COVER_SIZE = 768

private fun Context.cachedCover(song: Song) =
    File(cacheDir, "covers/${song.id}-${song.generation}.jpg")

// Keep the displayed thumbnail across a MediaStore generation change, including
// album art supplied by Android that isn't embedded in the track.
internal fun Context.reuseCover(before: Song, after: Song) {
    if (before.generation == after.generation) return
    val previous = cachedCover(before)
    if (previous.length() > 0) {
        // Atomic, without copying the image. Cache eviction must never fail the edit.
        runCatching { Files.createLink(cachedCover(after).toPath(), previous.toPath()) }
    }
}

private fun Context.embeddedCover(song: Song): Bitmap? {
    val fd = contentResolver.openFileDescriptor(song.location, "r") ?: return null
    val bytes = TagLib.getFrontCover(fd.detachFd())?.data ?: return null
    return ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) {
        decoder,
        info,
        _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val size = info.size
        val scale = maxOf(size.width, size.height) / COVER_SIZE.toDouble()
        if (scale > 1)
            decoder.setTargetSize(
                (size.width / scale).toInt().coerceAtLeast(1),
                (size.height / scale).toInt().coerceAtLeast(1),
            )
    }
}

suspend fun Context.art(song: Song): File? =
    withContext(Dispatchers.IO) {
        val file = cachedCover(song)
        val dir = file.parentFile!!.apply { mkdirs() }
        permits.withPermit {
            if (file.length() > 0) return@withPermit file
            // MediaStore may still be scanning after a rename or a metadata update.
            // Retry legacy empty entries and never cache a failed lookup as a file.
            try {
                val image =
                    try {
                        contentResolver.loadThumbnail(
                            song.location,
                            Size(COVER_SIZE, COVER_SIZE),
                            null,
                        )
                    } catch (_: Exception) {
                        null
                    } ?: embeddedCover(song) ?: return@withPermit null
                val temp = File.createTempFile("art", null, dir)
                try {
                    val written =
                        temp.outputStream().use {
                            image.compress(Bitmap.CompressFormat.JPEG, 90, it)
                        }
                    if (written && temp.length() > 0) temp.renameTo(file)
                } finally {
                    temp.delete()
                }
            } catch (_: Exception) {
                // Missing or unreadable artwork can be retried on the next request.
            }
            file.takeIf { it.length() > 0 }
        }
    }

suspend fun Context.shareCard(song: Song, lines: List<String>, tint: Int, height: Int) {
    val uri =
        withContext(Dispatchers.IO) {
            val bitmap = Bitmap.createBitmap(1080, height, Bitmap.Config.ARGB_8888)
            val c = Canvas(bitmap)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            p.shader =
                LinearGradient(
                    0f,
                    0f,
                    880f,
                    height.toFloat(),
                    tint,
                    Color.rgb(10, 11, 15),
                    Shader.TileMode.CLAMP,
                )
            c.drawPaint(p)
            p.shader = null
            p.color = 0x80000000.toInt()
            c.drawRoundRect(48f, 52f, 1032f, height - 52f, 46f, 46f, p)
            val y = height / 2f - 330
            art(song)
                ?.let { BitmapFactory.decodeFile(it.path) }
                ?.let { c.drawBitmap(it, null, RectF(108f, y, 292f, y + 184), p) }
            p.color = Color.WHITE
            p.typeface = Typeface.DEFAULT_BOLD
            fun line(text: String, x: Float, base: Float, size: Float, width: Float) {
                p.textSize = size
                if (p.measureText(text) > width) p.textSize *= width / p.measureText(text)
                c.drawText(text, x, base, p)
            }
            line(song.title, 330f, y + 82, 52f, 620f)
            line(song.artist, 330f, y + 148, 38f, 620f)
            lines.take(3).forEachIndexed { i, s -> line(s, 108f, y + 355 + 102 * i, 72f, 864f) }
            line("SONORA   /   LETRAS", 108f, height - 126f, 30f, 864f)
            val dir = File(cacheDir, "cards").apply { mkdirs() }
            val out = File(dir, "sonora.png")
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            androidx.core.content.FileProvider.getUriForFile(
                this@shareCard,
                "$packageName.cards",
                out,
            )
        }
    val send =
        android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    startActivity(
        android.content.Intent.createChooser(send, "Compartir letra")
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}
