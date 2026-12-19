package com.sonora.player

import android.content.ComponentName
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.platform.app.InstrumentationRegistry
import com.sonora.player.data.Song
import com.sonora.player.player.PlaybackService
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class PlaybackTest {
    @Test
    fun queueEditsKeepThePlayingEntryAndPosition() = runBlocking {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val app = instrument.targetContext.applicationContext as Sonora
        val file = java.io.File(app.cacheDir, "queue-test.mp3")
        instrument.context.assets.open("silence.mp3").use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        val song =
            Song(
                "test",
                android.net.Uri.fromFile(file).toString(),
                "private",
                1,
                1,
                "Prueba",
                "Sonora",
                "Pruebas",
                "",
                file.name,
                90000,
                file.length(),
                1,
            )
        val future =
            withContext(Dispatchers.Main) {
                MediaController.Builder(
                        app,
                        SessionToken(app, ComponentName(app, PlaybackService::class.java)),
                    )
                    .buildAsync()
            }
        try {
            val controller = future.get(120, TimeUnit.SECONDS)
            val service = withTimeout(120000) { app.playback.filterNotNull().first() }
            withContext(Dispatchers.Main) {
                service.start(listOf(song, song, song), 0, "Prueba")
                service.seek(10000)
            }
            val active =
                withTimeout(120000) { service.state.first { it.playing && it.position >= 10200 } }
            withContext(Dispatchers.Main) {
                val before = service.state.value
                assertEquals(3, before.entries.map { it.key }.distinct().size)
                assertEquals(active.current, before.current)
                service.move(2, 1)
                assertEquals(before.entries[2], service.state.value.entries[1])
                service.remove(2)
                val after = service.state.value
                assertEquals(2, after.entries.size)
                assertEquals(before.current, after.current)
                assertTrue(after.playing)
                assertTrue(after.position >= before.position)
            }
            val progressed =
                withTimeout(60000) { service.state.first { it.position > active.position + 500 } }
            assertEquals(active.current, progressed.current)
            withContext(Dispatchers.Main) { controller.pause() }
            Unit
        } finally {
            withContext(Dispatchers.Main) { MediaController.releaseFuture(future) }
            file.delete()
        }
    }
}
