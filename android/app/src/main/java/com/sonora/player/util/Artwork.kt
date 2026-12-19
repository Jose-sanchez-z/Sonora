package com.sonora.player.util

import android.content.Context
import android.graphics.*
import android.util.Size
import com.sonora.player.data.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private val permits = Semaphore(3)

suspend fun Context.art(song: Song): File? =
    withContext(Dispatchers.IO) {
        val dir = File(cacheDir, "covers").apply { mkdirs() }
        val file = File(dir, "${song.id}-${song.generation}.jpg")
        permits.withPermit {
            if (!file.exists())
                runCatching {
                        val image =
                            contentResolver.loadThumbnail(song.location, Size(768, 768), null)
                        val temp = File.createTempFile("art", null, dir)
                        temp.outputStream().use {
                            image.compress(Bitmap.CompressFormat.JPEG, 90, it)
                        }
                        temp.renameTo(file)
                    }
                    .onFailure { file.createNewFile() }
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
