package com.sonora.player

import android.Manifest.permission
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import androidx.room.withTransaction
import com.sonora.player.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

val Context.preferences by preferencesDataStore("sonora")
val audioPermission
    get() =
        if (Build.VERSION.SDK_INT >= 33) permission.READ_MEDIA_AUDIO
        else permission.READ_EXTERNAL_STORAGE

fun Context.readable() = checkSelfPermission(audioPermission) == PackageManager.PERMISSION_GRANTED

data class ErrorReproduccion(val detalle: String, val traza: String)

class Sonora : Application() {
    @Volatile
    var inForeground = false
        private set

    private var startedActivities = 0

    val playback = MutableStateFlow<com.sonora.player.player.PlaybackService?>(null)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 12)
    val errorReproduccion = MutableStateFlow<ErrorReproduccion?>(null)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val store by lazy { Room.databaseBuilder(this, Store::class.java, "music.db").build() }
    val db by lazy { store.library() }
    val settings by lazy {
        preferences.data
            .map { prefs -> prefs.asMap().entries.associate { it.key.name to it.value.toString() } }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())
    }

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: android.app.Activity) {
                    startedActivities++
                    inForeground = startedActivities > 0
                }

                override fun onActivityStopped(activity: android.app.Activity) {
                    startedActivities = (startedActivities - 1).coerceAtLeast(0)
                    inForeground = startedActivities > 0
                }

                override fun onActivityCreated(
                    activity: android.app.Activity,
                    savedInstanceState: android.os.Bundle?,
                ) {}

                override fun onActivityResumed(activity: android.app.Activity) {}

                override fun onActivityPaused(activity: android.app.Activity) {}

                override fun onActivitySaveInstanceState(
                    activity: android.app.Activity,
                    outState: android.os.Bundle,
                ) {}

                override fun onActivityDestroyed(activity: android.app.Activity) {}
            }
        )
    }

    fun set(key: String, value: Any) =
        scope.launch { preferences.edit { it[stringPreferencesKey(key)] = value.toString() } }

    suspend fun change(id: String, edit: (Personal) -> Personal) =
        store.withTransaction {
            val before = db.person(id) ?: Personal(id)
            val next = edit(before)
            db.save(next)
            if (before.moods != next.moods) db.song(id)?.let { db.refresh(it) }
        }

    suspend fun saveLyrics(value: Lyrics) =
        store.withTransaction {
            db.save(value)
            db.song(value.id)?.let { db.refresh(it) }
        }
}
