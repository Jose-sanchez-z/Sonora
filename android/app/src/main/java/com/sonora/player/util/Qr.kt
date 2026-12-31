package com.sonora.player.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun generarQrBitmap(contenido: String, tamano: Int = 760): Bitmap? {
    val matriz =
        runCatching {
            val opciones =
                mapOf(
                    EncodeHintType.MARGIN to 1,
                    EncodeHintType.CHARACTER_SET to "UTF-8",
                    EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
                )
            QRCodeWriter().encode(contenido, BarcodeFormat.QR_CODE, tamano, tamano, opciones)
        }
            .getOrNull() ?: return null
    val ancho = matriz.width
    val alto = matriz.height
    val pixeles = IntArray(ancho * alto)
    for (y in 0 until alto) {
        val offset = y * ancho
        for (x in 0 until ancho) {
            pixeles[offset + x] = if (matriz[x, y]) Color.BLACK else Color.WHITE
        }
    }
    return Bitmap.createBitmap(pixeles, ancho, alto, Bitmap.Config.ARGB_8888)
}

/** Genera una imagen nueva en segundo plano y la comparte como PNG. */
suspend fun Context.compartirQrPlaylist(
    contenido: String,
    archivo: String,
    titulo: String,
) {
    val bitmap =
        withContext(Dispatchers.IO) { generarQrBitmap(contenido) }
            ?: error("No se pudo generar el código QR.")
    compartirTarjetaPng(bitmap, archivo, titulo)
}
