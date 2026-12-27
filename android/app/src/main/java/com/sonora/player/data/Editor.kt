package com.sonora.player.data

import android.content.ContentValues
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore.Audio.Media as Audio
import androidx.room.withTransaction
import com.kyant.taglib.*
import com.sonora.player.Sonora
import com.sonora.player.domain.fileName
import com.sonora.player.util.reuseCover
import java.io.*
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock

data class Edit(
    val before: Song,
    val after: Song,
    val cover: Uri? = null,
    val recover: Boolean = false,
    val batchId: String? = null,
    val undo: RenameHistory? = null,
    val coverBytes: ByteArray? = null,
    val coverMime: String? = null,
) {
    val rewrite
        get() =
            recover ||
                cover != null ||
                coverBytes != null ||
                before.copy(name = after.name) != after
}

fun InputStream.digest(): String = use {
    val md = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(65536)
    while (true) {
        val count = it.read(buffer)
        if (count < 0) break
        md.update(buffer, 0, count)
    }
    md.digest().joinToString("") { b -> "%02x".format(b) }
}

private fun File.fd(write: Boolean = false) =
    ParcelFileDescriptor.open(
            this,
            if (write) ParcelFileDescriptor.MODE_READ_WRITE else ParcelFileDescriptor.MODE_READ_ONLY,
        )
        .detachFd()

private fun Sonora.prepare(file: File, edit: Edit) {
    // Snapshot every image before writing text tags. Some formats rebuild the tag block.
    val original = checkNotNull(TagLib.getMetadata(file.fd(), true)) { "Formato incompatible" }
    val tags = original.propertyMap
    val target = edit.after
    val fields =
        mapOf(
            "TITLE" to target.title,
            "ARTIST" to target.artist,
            "ALBUM" to target.album,
            "GENRE" to target.genre,
            "DATE" to target.year.takeIf { it > 0 }?.toString().orEmpty(),
        )
    for ((key, value) in fields) {
        if (value.isBlank()) tags.remove(key)
        else if (tags[key]?.firstOrNull() != value) tags[key] = arrayOf(value)
    }
    check(TagLib.savePropertyMap(file.fd(true), tags)) { "No se pudieron escribir las etiquetas" }
    fun frontCover(bytes: ByteArray, mime: String): Array<Picture> {
        require(mime == "image/jpeg" || mime == "image/png") { "Usa una imagen JPEG o PNG" }
        require(bytes.size in 1..8_000_000) { "La imagen debe ocupar menos de 8 MB" }
        val other = original.pictures.filter { it.pictureType != "Front Cover" }
        return arrayOf(Picture(bytes, "", "Front Cover", mime), *other.toTypedArray())
    }
    val expected =
        when {
            edit.coverBytes != null -> {
                val bytes = edit.coverBytes
                val mime =
                    edit.coverMime
                        ?: CoverSearch.detectImageMime(bytes)
                        ?: error("Usa una imagen JPEG o PNG")
                frontCover(bytes, mime)
            }
            edit.cover != null -> {
                val uri = edit.cover!!
                val mime = contentResolver.getType(uri)
                require(mime == "image/jpeg" || mime == "image/png") {
                    "Usa una imagen JPEG o PNG"
                }
                val bytes =
                    checkNotNull(contentResolver.openInputStream(uri)).use { input ->
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (out.size() <= 8_000_000) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                        }
                        out.toByteArray()
                    }
                frontCover(bytes, mime)
            }
            else -> original.pictures
        }
    // Work only on the staged copy. Never rename or overwrite the source if art is lost.
    if (expected.isNotEmpty() && !expected.contentEquals(TagLib.getPictures(file.fd()))) {
        check(
            TagLib.savePictures(file.fd(true), expected) &&
                expected.contentEquals(TagLib.getPictures(file.fd()))
        ) {
            "No se pudo conservar la carátula. El archivo original sigue intacto."
        }
    }
    val read = checkNotNull(TagLib.getMetadata(file.fd(), false)).propertyMap
    check(fields.all { (key, v) -> read[key]?.firstOrNull().orEmpty() == v }) {
        "El formato no conserva los campos solicitados"
    }
    check((TagLib.getAudioProperties(file.fd())?.length ?: 0) > 0) {
        "La copia de audio no es válida"
    }
}

fun Sonora.recovery(song: Song) = File(filesDir, "${song.id}.original")

private fun Sonora.writeVerified(uri: Uri, source: File) {
    val expected = source.inputStream().digest()
    source.inputStream().use { input ->
        val fd = checkNotNull(contentResolver.openFileDescriptor(uri, "rwt"))
        ParcelFileDescriptor.AutoCloseOutputStream(fd).use { out ->
            input.copyTo(out)
            out.flush()
            out.fd.sync()
        }
    }
    check(checkNotNull(contentResolver.openInputStream(uri)).digest() == expected) {
        "Falló la verificación de escritura"
    }
}

@Suppress("DEPRECATION")
suspend fun Sonora.commit(edit: Edit, busy: (String) -> Boolean): String =
    withContext(Dispatchers.IO) {
        libraryLock.withLock {
            val old = edit.before
            val uri = old.location
            val name = fileName(old.name, edit.after.name)
            fun actual() =
                checkNotNull(
                        contentResolver.query(
                            uri,
                            arrayOf(
                                Audio.DISPLAY_NAME,
                                Audio.GENERATION_MODIFIED,
                                Audio.DATA,
                                Audio.SIZE,
                            ),
                            null,
                            null,
                            null,
                        )
                    )
                    .use {
                        check(it.moveToFirst()) { "El archivo ya no está disponible" }
                        Pair(
                            old.copy(
                                name = it.getString(0),
                                generation = it.getLong(1),
                                size = it.getLong(3),
                            ),
                            it.getString(2),
                        )
                    }
            val baseline = actual().first
            require(baseline == old || edit.recover) {
                "El archivo cambió. Vuelve a abrir el editor"
            }
            if (name != old.name) {
                contentResolver
                    .query(
                        Audio.getContentUri(old.volume),
                        arrayOf(Audio._ID),
                        "relative_path=? AND _display_name=? COLLATE NOCASE AND _id<>?",
                        arrayOf(old.folder, name, old.storeId.toString()),
                        null,
                    )
                    ?.use { require(!it.moveToFirst()) { "Ya existe un archivo con ese nombre" } }
            }
            // Closing a writable descriptor launches an asynchronous scan of its path.
            // Rename first so that no scan can restore the old path in MediaStore.
            suspend fun moveBeforeWrite() {
                if (old.name == name) return
                val count =
                    contentResolver.update(
                        uri,
                        ContentValues().apply { put(Audio.DISPLAY_NAME, name) },
                        null,
                        null,
                    )
                val stored = actual().first
                if (count != 1 || stored.name != name) {
                    db.refresh(stored)
                    error("No se pudo renombrar. Nombre real: ${stored.name}")
                }
                db.refresh(stored)
            }
            val backup = recovery(old)
            if (edit.recover) {
                check(!busy(old.id) && backup.exists()) { "Cambia de pista antes de recuperar" }
                writeVerified(uri, backup)
                backup.delete()
            } else if (edit.rewrite) {
                check(!backup.exists()) { "Recupera primero el original pendiente" }
                require(filesDir.usableSpace > 2 * old.size + 20_000_000) { "Espacio insuficiente" }
                val staged = File(cacheDir, "edited-${old.id}.${old.name.substringAfterLast('.')}")
                val original = File(filesDir, "${old.id}.copy")
                try {
                    checkNotNull(contentResolver.openInputStream(uri)).use { input ->
                        original.outputStream().use { out ->
                            input.copyTo(out)
                            out.fd.sync()
                        }
                    }
                    check(original.length() == old.size)
                    original.copyTo(staged, overwrite = true)
                    prepare(staged, edit)
                    check(
                        actual().first == old &&
                            original.inputStream().digest() ==
                                checkNotNull(contentResolver.openInputStream(uri)).digest()
                    ) {
                        "Archivo modificado externamente"
                    }
                    check(!busy(old.id)) {
                        "Archivo en reproducción, vuelve a intentarlo al cambiar de pista"
                    }
                    moveBeforeWrite()
                    check(!busy(old.id)) {
                        "La pista está en uso. No se reescribieron las etiquetas"
                    }
                    check(original.renameTo(backup))
                    try {
                        writeVerified(uri, staged)
                    } catch (error: Exception) {
                        if (runCatching { writeVerified(uri, backup) }.isSuccess) backup.delete()
                        else error("Escritura interrumpida. Recupera el original desde el editor")
                        if (name != old.name)
                            error(
                                "Se renombró el archivo, pero se restauraron sus etiquetas originales"
                            )
                        throw error
                    }
                    backup.delete()
                } finally {
                    staged.delete()
                    original.delete()
                }
            } else {
                moveBeforeWrite()
            }
            val (result, path) = actual()
            val confirmed =
                if (edit.recover) result
                else
                    edit.after.copy(
                        name = result.name,
                        generation = result.generation,
                        size = result.size,
                    )
            if (!edit.recover && edit.cover == null && edit.coverBytes == null)
                reuseCover(old, confirmed)
            store.withTransaction {
                db.refresh(confirmed)
                edit.batchId?.let {
                    db.record(
                        RenameHistory(
                            it,
                            old.id,
                            System.currentTimeMillis(),
                            old.name,
                            confirmed.name,
                            old.title,
                            confirmed.title,
                            old.artist,
                            confirmed.artist,
                            old.album,
                            confirmed.album,
                        )
                    )
                }
                edit.undo?.let { db.undo(it) }
            }
            if (!path.isNullOrBlank())
                MediaScannerConnection.scanFile(this@commit, arrayOf(path), null, null)
            when {
                edit.recover -> "Archivo original recuperado. Actualizando índice…"
                result.name != name ->
                    if (edit.rewrite) "Etiquetas guardadas. Nombre real: ${result.name}"
                    else "No se pudo renombrar el archivo"
                else -> "Cambios verificados en el archivo"
            }
        }
    }
