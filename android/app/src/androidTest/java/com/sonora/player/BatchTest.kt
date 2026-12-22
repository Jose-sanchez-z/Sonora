package com.sonora.player

import android.content.ContentValues
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media as Audio
import androidx.test.platform.app.InstrumentationRegistry
import com.sonora.player.data.*
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BatchTest {
    @Test
    fun editsAreRecordedAndReversible() = runBlocking {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val app = instrument.targetContext.applicationContext as Sonora
        if (!app.readable())
            instrument.uiAutomation.grantRuntimePermission(app.packageName, audioPermission)
        val resolver = app.contentResolver
        val batchId = UUID.randomUUID().toString()
        val uris = mutableListOf<android.net.Uri>()
        try {
            repeat(2) { index ->
                val uri =
                    checkNotNull(
                        resolver.insert(
                            Audio.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                            ContentValues().apply {
                                put(Audio.DISPLAY_NAME, "$batchId-$index.mp3")
                                put(Audio.RELATIVE_PATH, "Music/SonoraTest/")
                                put(Audio.MIME_TYPE, "audio/mpeg")
                                put(Audio.IS_PENDING, 1)
                            },
                        )
                    )
                uris += uri
                instrument.context.assets.open("prueba.mp3").use { input ->
                    resolver.openOutputStream(uri)!!.use { input.copyTo(it) }
                }
                resolver.update(uri, ContentValues().apply { put(Audio.IS_PENDING, 0) }, null, null)
            }
            app.scan(true)
            val original = uris.map { checkNotNull(app.db.at(it.toString())) }
            val edits =
                original.mapIndexed { i, s ->
                    Edit(
                        s,
                        s.copy(
                            name = "Sol - " + s.name,
                            title = "Sol $i",
                            artist = "Ana",
                            album = "Luna",
                        ),
                        batchId = batchId,
                    )
                }
            val result = app.applyBatch(Batch(edits, "Noche")) {}
            assertTrue(result.errors.toString(), result.errors.isEmpty())
            assertEquals(2, result.count)
            app.scan(true)
            val log = app.db.renames().first().filter { it.batchId == batchId }
            assertEquals(2, log.size)
            val undo = log.map { it.reverse(checkNotNull(app.db.song(it.songId))) }
            val reverted = app.applyBatch(Batch(undo)) {}
            assertTrue(reverted.errors.toString(), reverted.errors.isEmpty())
            assertFalse(app.db.renames().first().any { it.batchId == batchId })
            app.scan(true)
            for (s in original) {
                val now = checkNotNull(app.db.song(s.id))
                assertEquals(s.name, now.name)
                assertEquals(s.title, now.title)
                assertEquals(s.artist, now.artist)
                assertEquals("Noche", app.db.person(s.id)?.moods)
            }
        } finally {
            uris.forEach { resolver.delete(it, null, null) }
        }
    }
}
