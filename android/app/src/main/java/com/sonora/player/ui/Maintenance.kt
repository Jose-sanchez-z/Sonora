package com.sonora.player.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.sonora.player.data.*
import kotlinx.coroutines.sync.withLock

@Composable
fun Maintenance(a: Actions, mostrarOrganizar: Boolean = true) {
    var clean by remember { mutableStateOf(false) }
    if (mostrarOrganizar) TextButton({ a.navigate("Organizar") }) { Text("Organizar nombres y etiquetas") }
    TextButton({ clean = true }) { Text("Limpiar canciones no disponibles") }
    if (clean)
        AlertDialog(
            onDismissRequest = { clean = false },
            title = { Text("Limpiar biblioteca") },
            text = {
                Text(
                    "Conecta tus tarjetas de memoria antes de continuar. Se quitarán del catálogo las pistas ausentes. Los archivos del dispositivo se conservarán."
                )
            },
            confirmButton = {
                TextButton({
                    clean = false
                    a.vm.task {
                        a.app.scan(true)
                        val count = libraryLock.withLock { a.vm.db.cleanMissing() }
                        a.vm.message("Pistas retiradas · $count")
                    }
                }) {
                    Text("Limpiar")
                }
            },
            dismissButton = { TextButton({ clean = false }) { Text("Cancelar") } },
        )
}

@Composable
fun BackupOptions(a: Actions) {
    val folder = a.prefs["backupTree"]
    val days = a.prefs["backupDays"]?.toIntOrNull() ?: 0
    val picker =
        rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
            if (uri != null)
                a.vm.task {
                    a.app.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                    check(DocumentFile.fromTreeUri(a.app, uri)?.canWrite() == true) {
                        "La carpeta es de solo lectura"
                    }
                    a.app.configureBackup(days, uri)
                }
        }
    Heading("Respaldo automático")
    TextButton({ picker.launch(folder?.toUri()) }) {
        Text(if (folder == null) "Elegir carpeta de respaldo" else "Cambiar carpeta de respaldo")
    }
    if (folder != null) {
        Label(folder.toUri().lastPathSegment.orEmpty(), true)
        val options =
            linkedMapOf(0 to "Desactivado", 1 to "Diario", 3 to "Cada 3 días", 7 to "Semanal")
        Chips(options.values.toList(), options[days].orEmpty()) { value ->
            a.vm.task { a.app.configureBackup(options.entries.first { it.value == value }.key) }
        }
        Text("Se conservan las cinco últimas copias automáticas verificadas.", color = muted)
        a.prefs["lastBackup"]?.let { Text(it, color = muted) }
    }
}
