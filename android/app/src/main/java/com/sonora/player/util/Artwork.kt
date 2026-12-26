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

internal fun dibujarLineaAjustada(
    canvas: Canvas,
    paint: Paint,
    text: String,
    x: Float,
    base: Float,
    size: Float,
    width: Float,
) {
    paint.textSize = size
    val medido = paint.measureText(text)
    if (medido > width && medido > 0f) paint.textSize *= width / medido
    canvas.drawText(text, x, base, paint)
}

internal fun fondoDegradado(canvas: Canvas, paint: Paint, ancho: Int, alto: Int, tint: Int) {
    paint.shader =
        LinearGradient(
            0f,
            0f,
            ancho * 0.82f,
            alto.toFloat(),
            tint,
            Color.rgb(10, 11, 15),
            Shader.TileMode.CLAMP,
        )
    canvas.drawPaint(paint)
    paint.shader = null
    paint.color = 0x80000000.toInt()
    canvas.drawRoundRect(48f, 52f, ancho - 48f, alto - 52f, 46f, 46f, paint)
}

internal suspend fun Context.compartirTarjetaPng(
    bitmap: Bitmap,
    archivo: String,
    titulo: String,
) {
    val uri =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(cacheDir, "cards").apply { mkdirs() }
                val out = File(dir, archivo)
                out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                androidx.core.content.FileProvider.getUriForFile(
                    this@compartirTarjetaPng,
                    "$packageName.cards",
                    out,
                )
            } finally {
                bitmap.recycle()
            }
        }
    val send =
        android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    startActivity(
        android.content.Intent.createChooser(send, titulo)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

suspend fun Context.shareCard(song: Song, lines: List<String>, tint: Int, height: Int) {
    val bitmap =
        withContext(Dispatchers.IO) {
            val imagen = Bitmap.createBitmap(1080, height, Bitmap.Config.ARGB_8888)
            val c = Canvas(imagen)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            fondoDegradado(c, p, 1080, height, tint)
            val y = height / 2f - 330
            art(song)
                ?.let { BitmapFactory.decodeFile(it.path) }
                ?.let { portada ->
                    try {
                        c.drawBitmap(portada, null, RectF(108f, y, 292f, y + 184), p)
                    } finally {
                        portada.recycle()
                    }
                }
            p.color = Color.WHITE
            p.typeface = Typeface.DEFAULT_BOLD
            dibujarLineaAjustada(c, p, song.title, 330f, y + 82, 52f, 620f)
            dibujarLineaAjustada(c, p, song.artist, 330f, y + 148, 38f, 620f)
            lines.take(3).forEachIndexed { i, s ->
                dibujarLineaAjustada(c, p, s, 108f, y + 355 + 102 * i, 72f, 864f)
            }
            dibujarLineaAjustada(c, p, "SONORA   /   LETRAS", 108f, height - 126f, 30f, 864f)
            imagen
        }
    compartirTarjetaPng(bitmap, "sonora.png", "Compartir letra")
}

suspend fun Context.compartirSonandoAhora(song: Song, tint: Int) {
    val ancho = 1080
    val alto = 1350
    val bitmap =
        withContext(Dispatchers.IO) {
            val imagen = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
            val c = Canvas(imagen)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            fondoDegradado(c, p, ancho, alto, tint)
            val marco = RectF(150f, 130f, 930f, 910f)
            val recorte = Path().apply { addRoundRect(marco, 40f, 40f, Path.Direction.CW) }
            val portada = art(song)?.let { BitmapFactory.decodeFile(it.path) }
            c.save()
            c.clipPath(recorte)
            if (portada != null) {
                try {
                    c.drawBitmap(portada, null, marco, p)
                } finally {
                    portada.recycle()
                }
            } else {
                val tono = ((song.album.ifBlank { song.title }.hashCode() and 0xffff) % 360).toFloat()
                p.shader =
                    LinearGradient(
                        marco.left,
                        marco.top,
                        marco.right,
                        marco.bottom,
                        Color.HSVToColor(floatArrayOf(tono, 0.54f, 0.64f)),
                        Color.HSVToColor(floatArrayOf(tono, 0.54f, 0.22f)),
                        Shader.TileMode.CLAMP,
                    )
                c.drawRect(marco, p)
                p.shader = null
                p.color = 0xCCFFFFFF.toInt()
                p.textSize = 260f
                p.textAlign = Paint.Align.CENTER
                c.drawText("♪", marco.centerX(), marco.centerY() + 90f, p)
                p.textAlign = Paint.Align.LEFT
            }
            c.restore()
            p.typeface = Typeface.DEFAULT_BOLD
            p.color = tint
            dibujarLineaAjustada(c, p, "SONANDO AHORA", 150f, 995f, 30f, 780f)
            p.color = Color.WHITE
            dibujarLineaAjustada(c, p, song.title, 150f, 1075f, 64f, 780f)
            p.color = Color.rgb(200, 204, 214)
            p.typeface = Typeface.DEFAULT
            dibujarLineaAjustada(c, p, song.artist.ifBlank { "Artista desconocido" }, 150f, 1135f, 40f, 780f)
            if (song.album.isNotBlank()) {
                p.color = Color.rgb(155, 160, 172)
                dibujarLineaAjustada(c, p, song.album, 150f, 1185f, 30f, 780f)
            }
            p.color = Color.WHITE
            p.typeface = Typeface.DEFAULT_BOLD
            dibujarLineaAjustada(c, p, "SONORA", 150f, alto - 96f, 28f, 780f)
            imagen
        }
    compartirTarjetaPng(bitmap, "ahora.png", "Compartir Sonando ahora")
}

suspend fun Context.compartirResumenMensual(resumen: ResumenMensual, tint: Int) {
    val ancho = 1080
    val alto = 1350
    val bitmap =
        withContext(Dispatchers.IO) {
            val imagen = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
            val c = Canvas(imagen)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            fondoDegradado(c, p, ancho, alto, tint)
            p.typeface = Typeface.DEFAULT_BOLD
            p.color = tint
            dibujarLineaAjustada(c, p, "RESUMEN MENSUAL", 108f, 156f, 32f, 864f)
            p.color = Color.WHITE
            dibujarLineaAjustada(c, p, resumen.tituloMes, 108f, 232f, 68f, 864f)

            val horas = resumen.tiempoMs / 3_600_000L
            val minutos = (resumen.tiempoMs / 60_000L) % 60L
            p.color = tint
            dibujarLineaAjustada(c, p, "$horas h $minutos min", 108f, 360f, 84f, 864f)
            p.color = Color.rgb(200, 204, 214)
            p.typeface = Typeface.DEFAULT
            dibujarLineaAjustada(
                c,
                p,
                "${resumen.cancionesDistintas} canciones escuchadas",
                108f,
                420f,
                38f,
                864f,
            )

            val top = resumen.topCancion
            if (top != null) {
                val marco = RectF(108f, 490f, 308f, 690f)
                val portada = art(top)?.let { BitmapFactory.decodeFile(it.path) }
                if (portada != null) {
                    val recorte = Path().apply { addRoundRect(marco, 26f, 26f, Path.Direction.CW) }
                    c.save()
                    c.clipPath(recorte)
                    try {
                        c.drawBitmap(portada, null, marco, p)
                    } finally {
                        portada.recycle()
                    }
                    c.restore()
                }
                val inicioTexto = if (portada != null) 340f else 108f
                val anchoTexto = ancho - inicioTexto - 108f
                p.color = Color.rgb(175, 179, 189)
                p.typeface = Typeface.DEFAULT_BOLD
                dibujarLineaAjustada(c, p, "CANCIÓN DESTACADA", inicioTexto, 550f, 26f, anchoTexto)
                p.color = Color.WHITE
                dibujarLineaAjustada(c, p, top.title, inicioTexto, 616f, 52f, anchoTexto)
                p.color = Color.rgb(200, 204, 214)
                p.typeface = Typeface.DEFAULT
                dibujarLineaAjustada(c, p, top.artist, inicioTexto, 668f, 36f, anchoTexto)
            }

            var y = 800f
            val filas =
                listOfNotNull(
                    resumen.topArtista?.let { "Artista principal" to it },
                    resumen.topAlbum?.let { "Álbum principal" to it },
                    resumen.topGenero?.let { "Género principal" to it },
                )
            for ((etiqueta, valor) in filas) {
                p.color = Color.rgb(175, 179, 189)
                p.typeface = Typeface.DEFAULT
                dibujarLineaAjustada(c, p, etiqueta, 108f, y, 28f, 864f)
                p.color = Color.WHITE
                p.typeface = Typeface.DEFAULT_BOLD
                dibujarLineaAjustada(c, p, valor, 108f, y + 54f, 48f, 864f)
                y += 130f
            }

            p.color = Color.WHITE
            p.typeface = Typeface.DEFAULT_BOLD
            dibujarLineaAjustada(c, p, "SONORA   /   MI MIX", 108f, alto - 96f, 28f, 864f)
            imagen
        }
    compartirTarjetaPng(bitmap, "resumen.png", "Compartir resumen mensual")
}
