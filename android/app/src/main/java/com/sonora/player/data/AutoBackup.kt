package com.sonora.player.data

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.datastore.preferences.core.*
import androidx.documentfile.provider.DocumentFile
import androidx.work.*
import com.sonora.player.*
import com.sonora.player.player.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

private const val WORK = "sonora-backup"
private val directoryKey = stringPreferencesKey("backupTree")
private val intervalKey = stringPreferencesKey("backupDays")

suspend fun Sonora.configureBackup(days: Int, tree: Uri? = null) {
    val config =
        preferences.edit {
            if (tree != null) {
                it[directoryKey] = tree.toString()
                it.remove(stringPreferencesKey("lastBackup"))
            }
            it[intervalKey] = days.toString()
        }
    val manager = WorkManager.getInstance(this)
    if (days == 0 || config[directoryKey] == null) manager.cancelUniqueWork(WORK)
    else
        manager.enqueueUniquePeriodicWork(
            WORK,
            ExistingPeriodicWorkPolicy.REPLACE,
            PeriodicWorkRequestBuilder<AutoBackup>(days.toLong(), TimeUnit.DAYS).build(),
        )
}

private val autoName = Regex("Sonora-auto-[0-9]{4}-[0-9]{2}-[0-9]{2}-[0-9]{6}-[0-9]{3}[.]json")

internal fun expiredBackups(names: List<String>) =
    names.filter(autoName::matches).sortedDescending().drop(5).toSet()

class AutoBackup(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val app = applicationContext as Sonora
            val config = app.preferences.data.first()
            val path = config[directoryKey] ?: return@withContext Result.success()
            if (config[intervalKey] !in listOf("1", "3", "7")) return@withContext Result.success()
            try {
                val tree = checkNotNull(DocumentFile.fromTreeUri(app, path.toUri()))
                val state =
                    app.playback.value?.state?.value?.takeIf { it.current != null }
                        ?: app.db.snapshot()?.let(::decode)
                        ?: SessionState()
                val json = app.backup(state)
                val stamp =
                    LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss-SSS"))
                val doc =
                    checkNotNull(tree.createFile("application/json", "Sonora-auto-$stamp.json"))
                try {
                    checkNotNull(app.contentResolver.openOutputStream(doc.uri, "wt"))
                        .bufferedWriter()
                        .use { it.write(json) }
                    check(
                        checkNotNull(app.contentResolver.openInputStream(doc.uri))
                            .bufferedReader()
                            .use { it.readText() } == json
                    )
                } catch (e: Exception) {
                    doc.delete()
                    throw e
                }
                ensureActive()
                val files = tree.listFiles().filter { it.isFile }.associateBy { it.name.orEmpty() }
                val expired = expiredBackups(files.keys.toList())
                for (name in expired) check(files.getValue(name).delete())
                app.set("lastBackup", "Última copia · " + stamp.take(10)).join()
                Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.set(
                        "lastBackup",
                        "Falló la copia. Revisa el espacio y el permiso de la carpeta.",
                    )
                    .join()
                Result.retry()
            }
        }
}
