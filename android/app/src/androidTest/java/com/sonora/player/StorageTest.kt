package com.sonora.player

import android.content.ContentValues
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media as Audio
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.platform.app.InstrumentationRegistry
import com.sonora.player.data.*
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
            resolver.query(uri, arrayOf(Audio.DISPLAY_NAME), null, null, null)!!.use {
                assertTrue(it.moveToFirst())
                assertEquals(next.name, it.getString(0))
            }
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(app, uri)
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
            assertEquals(song.id, app.db.at(uri.toString())!!.id)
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
