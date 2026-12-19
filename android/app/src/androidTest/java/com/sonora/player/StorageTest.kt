package com.sonora.player

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media as Audio
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.platform.app.InstrumentationRegistry
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import com.sonora.player.data.*
import com.sonora.player.util.art
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class StorageTest {
    @Test
    fun homeOrderIsStoredInDataStore() = runBlocking {
        val app =
            InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Sonora
        val key = stringPreferencesKey(HomeSort.KEY)
        val before = app.preferences.data.first()[key]
        try {
            val choice = HomeSort(SongField.ADDED, false)
            app.set(HomeSort.KEY, choice.encode()).join()
            assertEquals(choice, HomeSort.decode(app.preferences.data.first()[key]))
        } finally {
            app.preferences.edit { prefs ->
                if (before == null) prefs.remove(key) else prefs[key] = before
            }
        }
    }

    private fun picture(color: Int, type: String): Picture {
        val buffer = ByteArrayOutputStream()
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, buffer))
        return Picture(buffer.toByteArray(), type, type, "image/png")
    }

    @Test
    fun permanentEditAndIndex() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as Sonora
        if (!app.readable())
            instrumentation.uiAutomation.grantRuntimePermission(app.packageName, audioPermission)
        val resolver = app.contentResolver
        val uuid = java.util.UUID.randomUUID().toString()
        val uri =
            checkNotNull(
                resolver.insert(
                    Audio.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                    ContentValues().apply {
                        put(Audio.DISPLAY_NAME, "$uuid.mp3")
                        put(Audio.RELATIVE_PATH, "Music/SonoraTest/")
                        put(Audio.MIME_TYPE, "audio/mpeg")
                        put(Audio.IS_PENDING, 1)
                    },
                )
            )
        try {
            instrumentation.context.assets.open("prueba.mp3").use { source ->
                resolver.openOutputStream(uri)!!.use { source.copyTo(it) }
            }
            val front = picture(Color.RED, "Front Cover")
            val back = picture(Color.BLUE, "Back Cover")
            fun fd(mode: String) = checkNotNull(resolver.openFileDescriptor(uri, mode)).detachFd()
            assertTrue(TagLib.savePictures(fd("rw"), arrayOf(front, back)))
            val originalPictures = TagLib.getPictures(fd("r"))
            assertEquals(2, originalPictures.size)
            assertArrayEquals(front.data, TagLib.getFrontCover(fd("r"))?.data)
            resolver.update(uri, ContentValues().apply { put(Audio.IS_PENDING, 0) }, null, null)
            app.scan(true)
            val song = checkNotNull(app.db.at(uri.toString()))
            val next =
                song.copy(
                    title = "Música del sol",
                    artist = "Ana",
                    album = "Día",
                    name = "Sol-$uuid.mp3",
                )
            app.change(song.id) { it.copy(favorite = true) }
            app.commit(Edit(song, next)) { false }
            assertArrayEquals(originalPictures, TagLib.getPictures(fd("r")))
            resolver.query(uri, arrayOf(Audio.DISPLAY_NAME), null, null, null)!!.use {
                assertTrue(it.moveToFirst())
                assertEquals(next.name, it.getString(0))
            }
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(app, uri)
                assertArrayEquals(front.data, reader.embeddedPicture)
                assertEquals(
                    next.title,
                    reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                )
                assertEquals(
                    next.artist,
                    reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                )
                assertEquals(
                    next.album,
                    reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                )
            } finally {
                reader.release()
            }
            app.scan()
            val edited = checkNotNull(app.db.at(uri.toString()))
            assertEquals(song.id, edited.id)
            // A failed MediaStore thumbnail request used to leave this empty sentinel forever.
            val cached = File(app.cacheDir, "covers/${edited.id}-${edited.generation}.jpg")
            cached.parentFile!!.mkdirs()
            cached.writeBytes(byteArrayOf())
            val cover = checkNotNull(app.art(edited)) { "Missing artwork after edit" }
            val pixel = BitmapFactory.decodeFile(cover.path).getPixel(0, 0)
            assertTrue(Color.red(pixel) > 240 && Color.blue(pixel) < 10)
            val renamed = edited.copy(name = "Nuevo-$uuid.mp3")
            app.commit(Edit(edited, renamed)) { false }
            assertArrayEquals(originalPictures, TagLib.getPictures(fd("r")))
            val stored = checkNotNull(app.db.at(uri.toString()))
            assertEquals(renamed.name, stored.name)
            val renamedCover = checkNotNull(app.art(stored))
            assertArrayEquals(cover.readBytes(), renamedCover.readBytes())
            cover.delete()
            renamedCover.delete()
            // Only an explicit replacement may change the front, never the back.
            val replacement = File(app.cacheDir, "cards/$uuid.png")
            val local = File(app.cacheDir, "$uuid.mp3")
            try {
                replacement.parentFile!!.mkdirs()
                val green = picture(Color.GREEN, "Front Cover")
                replacement.writeBytes(green.data)
                val image = FileProvider.getUriForFile(app, app.packageName + ".cards", replacement)
                app.scan()
                val current = checkNotNull(app.db.at(uri.toString()))
                app.commit(Edit(current, current, image)) { false }
                assertArrayEquals(green.data, TagLib.getFrontCover(fd("r"))?.data)
                assertEquals(
                    back,
                    TagLib.getPictures(fd("r")).single { it.pictureType == "Back Cover" },
                )
                // A private file has no MediaStore thumbnail. Decode the new embedded front.
                checkNotNull(resolver.openInputStream(uri)).use { input ->
                    local.outputStream().use { input.copyTo(it) }
                }
                val privateSong = current.copy(id = uuid, uri = Uri.fromFile(local).toString())
                val embedded = checkNotNull(app.art(privateSong))
                val color = BitmapFactory.decodeFile(embedded.path).getPixel(0, 0)
                assertTrue(Color.green(color) > 240 && Color.red(color) < 10)
                embedded.delete()
            } finally {
                local.delete()
                replacement.delete()
            }
            assertTrue(app.db.person(song.id)!!.favorite)
            val chosen =
                Lrclib.parse(
                        """[{"syncedLyrics":"[00:01.20]En la montaña","plainLyrics":"En la montaña"}]"""
                    )
                    .single()
            app.saveLyrics(Lyrics(song.id, chosen.body, true))
            assertEquals(Lyrics(song.id, "[00:01.20]En la montaña", true), app.db.lyrics(song.id))
            assertTrue(song.id in app.db.find("montana*").first())
        } finally {
            resolver.delete(uri, null, null)
        }
    }
}
