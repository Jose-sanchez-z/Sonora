package com.sonora.player.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media as Audio
import androidx.documentfile.provider.DocumentFile
import androidx.room.withTransaction
import com.kyant.taglib.TagLib
import com.sonora.player.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

val libraryLock = Mutex()
val Song.location: Uri
    get() = Uri.parse(uri)

private val columns =
    arrayOf(
        Audio._ID,
        Audio.GENERATION_MODIFIED,
        Audio.TITLE,
        Audio.ARTIST,
        Audio.ALBUM,
        Audio.RELATIVE_PATH,
        Audio.DISPLAY_NAME,
        Audio.DURATION,
        Audio.SIZE,
        Audio.DATE_ADDED,
        Audio.GENRE,
        Audio.YEAR,
    )

suspend fun Sonora.scan(full: Boolean = false) =
    withContext(Dispatchers.IO) {
        libraryLock.withLock {
            check(readable()) { "Concede acceso a tu música" }
            val volumes = MediaStore.getExternalVolumeNames(this@scan)
            val marks = db.marks()
            marks
                .filterNot { it.volume in volumes }
                .forEach {
                    db.offline(it.volume)
                    db.forget(it.volume)
                }
            for (volume in volumes) {
                val base = Audio.getContentUri(volume)
                val version = MediaStore.getVersion(this@scan, volume) ?: continue
                val end = MediaStore.getGeneration(this@scan, volume)
                val mark = marks.find { it.volume == volume && it.version == version }
                val start =
                    if (full || mark == null || mark.generation > end) -1 else mark.generation
                if (start == end) continue
                val changes = mutableListOf<Song>()
                val where =
                    "generation_modified > ? AND generation_modified <= ? AND is_pending=0 AND is_trashed=0"
                checkNotNull(
                        contentResolver.query(base, columns, where, arrayOf("$start", "$end"), null)
                    )
                    .use { c ->
                        fun text(i: Int) =
                            c.getString(i)?.takeUnless { it == "<unknown>" }.orEmpty()
                        while (c.moveToNext()) {
                            val uri = ContentUris.withAppendedId(base, c.getLong(0)).toString()
                            val previous = db.at(uri)
                            changes +=
                                Song(
                                    previous?.id ?: java.util.UUID.randomUUID().toString(),
                                    uri,
                                    volume,
                                    c.getLong(0),
                                    c.getLong(1),
                                    text(2).ifBlank { text(6).substringBeforeLast('.') },
                                    text(3),
                                    text(4),
                                    text(5),
                                    text(6),
                                    c.getLong(7),
                                    c.getLong(8),
                                    c.getLong(9),
                                    text(10),
                                    c.getInt(11),
                                )
                        }
                    }
                changes.chunked(150).forEach { batch ->
                    store.withTransaction { batch.forEach { db.refresh(it) } }
                }
                // Deleted rows have no generation to query. Only reconcile numeric IDs.
                val present = hashSetOf<Long>()
                checkNotNull(
                        contentResolver.query(
                            base,
                            arrayOf(Audio._ID),
                            "is_pending=0 AND is_trashed=0",
                            null,
                            null,
                        )
                    )
                    .use { while (it.moveToNext()) present.add(it.getLong(0)) }
                if (version == MediaStore.getVersion(this@scan, volume) && readable()) {
                    store.withTransaction {
                        db.volume(volume)
                            .filterNot { it.storeId in present }
                            .forEach { db.missing(it.id) }
                        db.save(CursorMark(volume, version, end))
                    }
                }
            }
            // A provider may publish a row before extracting the duration. Resolve those
            // entries from the file before applying the minimum-duration filter.
            for (song in db.incomplete()) {
                ensureActive()
                val enriched =
                    runCatching {
                            val length =
                                contentResolver.openFileDescriptor(song.location, "r")?.let {
                                    TagLib.getAudioProperties(it.detachFd())?.length?.toLong()
                                } ?: return@runCatching null
                            if (length <= 0) return@runCatching null
                            val tags = properties(song)
                            fun tag(key: String, fallback: String) =
                                tags?.get(key)?.firstOrNull()?.takeIf { it.isNotBlank() }
                                    ?: fallback
                            song.copy(
                                duration = length,
                                title = tag("TITLE", song.title),
                                artist = tag("ARTIST", song.artist),
                                album = tag("ALBUM", song.album),
                            )
                        }
                        .getOrNull()
                if (enriched != null) db.refresh(enriched)
            }
        }
    }

fun Sonora.properties(song: Song) =
    contentResolver.openFileDescriptor(song.location, "r")?.let {
        TagLib.getMetadata(it.detachFd(), false)?.propertyMap
    }

suspend fun Sonora.indexLyrics(tree: Uri? = null): Int =
    withContext(Dispatchers.IO) {
        val paths = mutableMapOf<String, MutableList<DocumentFile>>()
        fun visit(dir: DocumentFile, depth: Int) {
            if (depth > 24) return
            dir.listFiles().forEach { file ->
                val name = file.name.orEmpty()
                if (file.isDirectory) visit(file, depth + 1)
                else if (name.substringAfterLast('.').lowercase() in setOf("lrc", "txt"))
                    paths
                        .getOrPut(name.substringBeforeLast('.').lowercase()) { mutableListOf() }
                        .add(file)
            }
        }
        if (tree != null) visit(checkNotNull(DocumentFile.fromTreeUri(this@indexLyrics, tree)), 0)
        var n = 0
        for (song in db.catalog().filter { it.available }) {
            ensureActive()
            val old = db.lyrics(song.id)
            if (old?.edited == true || (old != null && tree == null)) continue
            val candidates = paths[song.name.substringBeforeLast('.').lowercase()].orEmpty()
            val pair =
                candidates
                    .filter { it.name!!.endsWith(".lrc", true) }
                    .ifEmpty { candidates }
                    .singleOrNull()
            val body =
                runCatching {
                        if (pair != null && pair.length() < 2_000_000)
                            contentResolver.openInputStream(pair.uri)?.bufferedReader()?.use {
                                it.readText()
                            }
                        else if (old == null)
                            properties(song)?.get("LYRICS")?.firstOrNull().orEmpty()
                        else null
                    }
                    .getOrNull() ?: continue
            if (body.isNotBlank()) n++
            store.withTransaction {
                if (db.lyrics(song.id)?.edited != true) saveLyrics(Lyrics(song.id, body, false))
            }
        }
        n
    }
