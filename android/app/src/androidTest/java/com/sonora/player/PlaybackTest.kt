package com.sonora.player

import android.content.ComponentName
import androidx.media3.common.Player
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
        val second = java.io.File(app.cacheDir, "queue-second.mp3")
        file.copyTo(second, overwrite = true)
        val other = song.copy(id = "other", uri = android.net.Uri.fromFile(second).toString())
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
                service.start(List(925) { if (it % 2 == 0) song else other }, 0, "Prueba")
                service.nextUp(8)
                service.seek(10000)
            }
            val active =
                withTimeout(120000) { service.state.first { it.playing && it.position >= 10200 } }
            var interrupted = false
            val listener =
                object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (!isPlaying) interrupted = true
                    }

                    override fun onPositionDiscontinuity(
                        oldPosition: Player.PositionInfo,
                        newPosition: Player.PositionInfo,
                        reason: Int,
                    ) {
                        interrupted = true
                    }
                }
            val started =
                withContext(Dispatchers.Main) {
                    service.sessions.single().player.addListener(listener)
                    val time = android.os.SystemClock.elapsedRealtime()
                    service.shuffle()
                    time
                }
            val shuffled = withTimeout(60000) { service.state.first { it.shuffle } }
            android.util.Log.i(
                "PlaybackTest",
                "Shuffle ms = " + (android.os.SystemClock.elapsedRealtime() - started),
            )
            assertEquals(active.entries.take(2), shuffled.entries.take(2))
            assertNotEquals(active.entries.drop(2), shuffled.entries.drop(2))
            assertEquals(active.entries.toSet(), shuffled.entries.toSet())
            assertEquals(925, shuffled.entries.map { it.key }.distinct().size)
            assertTrue(shuffled.playing)
            assertTrue(shuffled.position >= active.position)
            withContext(Dispatchers.Main) {
                val player = service.sessions.single().player
                assertTrue(player.shuffleModeEnabled)
                val timeline = player.currentTimeline
                var physical = player.currentMediaItemIndex
                shuffled.entries.forEach { entry ->
                    assertEquals(entry.key, player.getMediaItemAt(physical).mediaId)
                    physical = timeline.getNextWindowIndex(physical, Player.REPEAT_MODE_OFF, true)
                }
                assertEquals(-1, physical)
                service.shuffle()
            }
            val restored = withTimeout(60000) { service.state.first { !it.shuffle } }
            assertEquals(active.entries, restored.entries)
            assertTrue(restored.playing)
            assertTrue(restored.position >= shuffled.position)
            withContext(Dispatchers.Main) {
                val player = service.sessions.single().player
                player.removeListener(listener)
                assertFalse(interrupted)
                assertFalse(player.shuffleModeEnabled)
                val before = service.state.value
                assertEquals(active.current, before.current)
                service.move(2, 1)
                assertEquals(before.entries[2].copy(manual = true), service.state.value.entries[1])
                service.remove(2)
                val after = service.state.value
                assertEquals(924, after.entries.size)
                assertEquals(before.current, after.current)
                assertTrue(after.playing)
                assertTrue(after.position >= before.position)
            }
            val progressed =
                withTimeout(60000) { service.state.first { it.position > restored.position + 500 } }
            assertEquals(active.current, progressed.current)
            withContext(Dispatchers.Main) { controller.pause() }
            Unit
        } finally {
            withContext(Dispatchers.Main) { MediaController.releaseFuture(future) }
            second.delete()
            file.delete()
        }
    }
}
