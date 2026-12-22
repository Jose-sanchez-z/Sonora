package com.sonora.player

import android.app.NotificationManager
import android.content.ContentValues
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media as Audio
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.sonora.player.data.scan
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class NotificationTest {
    @Test
    fun tappingNotificationShowsCurrentSongWithoutRestarting() = runBlocking {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val app = instrument.targetContext.applicationContext as Sonora
        if (!app.readable())
            instrument.uiAutomation.grantRuntimePermission(app.packageName, audioPermission)
        val resolver = app.contentResolver
        val uri =
            checkNotNull(
                resolver.insert(
                    Audio.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                    ContentValues().apply {
                        put(Audio.DISPLAY_NAME, UUID.randomUUID().toString() + ".mp3")
                        put(Audio.RELATIVE_PATH, "Music/SonoraTest/")
                        put(Audio.MIME_TYPE, "audio/mpeg")
                        put(Audio.IS_PENDING, 1)
                    },
                )
            )
        try {
            instrument.context.assets.open("silence.mp3").use { source ->
                resolver.openOutputStream(uri)!!.use { source.copyTo(it) }
            }
            resolver.update(uri, ContentValues().apply { put(Audio.IS_PENDING, 0) }, null, null)
            app.scan(true)
            val song = checkNotNull(app.db.at(uri.toString()))
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val service = withTimeout(120000) { app.playback.filterNotNull().first() }
                val activity =
                    withContext(Dispatchers.Main) {
                        service.start(listOf(song), 0, "Inicio")
                        service.seek(10000)
                        checkNotNull(service.sessions.single().sessionActivity)
                    }
                val before =
                    withTimeout(120000) {
                        service.state.first { it.playing && it.position >= 10000 }
                    }
                val manager = app.getSystemService(NotificationManager::class.java)
                withTimeout(60000) {
                    while (
                        manager.activeNotifications.none {
                            it.notification.contentIntent == activity
                        }
                    ) delay(200)
                }
                lateinit var vm: MusicModel
                scenario.onActivity { vm = ViewModelProvider(it)[MusicModel::class.java] }
                withTimeout(60000) { vm.songs.first { songs -> songs.any { it.id == song.id } } }
                repeat(2) {
                    activity.send()
                    withTimeout(60000) {
                        while (
                            !withContext(Dispatchers.Main) { vm.stack.last() == "Reproductor" }
                        ) delay(100)
                    }
                }
                scenario.onActivity {
                    assertSame(vm, ViewModelProvider(it)[MusicModel::class.java])
                    assertEquals(listOf("Inicio", "Reproductor"), vm.stack.toList())
                    val after = service.state.value
                    assertEquals(before.current, after.current)
                    assertTrue(after.position >= before.position)
                    assertTrue(after.playing)
                    // The notification and mini player must also work before Room emits any rows.
                    assertEquals(song.id, after.nowPlaying(emptyMap())?.id)
                    it.onBackPressedDispatcher.onBackPressed()
                    assertEquals(listOf("Inicio"), vm.stack.toList())
                    assertEquals(song.id, service.state.value.nowPlaying(emptyMap())?.id)
                    assertTrue(service.state.value.playing)
                    service.sessions.single().player.pause()
                }
            }
            Unit
        } finally {
            resolver.delete(uri, null, null)
        }
    }
}
