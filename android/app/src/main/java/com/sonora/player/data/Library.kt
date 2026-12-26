package com.sonora.player.data

import androidx.room.*
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Entity(indices = [Index("uri", unique = true), Index("volume", "storeId"), Index("title")])
data class Song(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val volume: String,
    val storeId: Long,
    val generation: Long,
    val title: String,
    val artist: String,
    val album: String,
    val folder: String,
    val name: String,
    val duration: Long,
    val size: Long,
    val added: Long,
    val genre: String = "",
    val year: Int = 0,
    val available: Boolean = true,
)

@Entity
data class Personal(
    @PrimaryKey val id: String,
    val favorite: Boolean = false,
    val hidden: Boolean = false,
    val moods: String = "",
    val offset: Long = 0,
    val plays: Int = 0,
    val listened: Long = 0,
    val last: Long = 0,
    val legacy: String = "",
    @ColumnInfo(defaultValue = "0") val lastPosition: Long = 0,
)

@Entity(primaryKeys = ["batchId", "songId"])
data class RenameHistory(
    val batchId: String,
    val songId: String,
    val timestamp: Long,
    val oldName: String,
    val newName: String,
    val oldTitle: String,
    val newTitle: String,
    val oldArtist: String,
    val newArtist: String,
    val oldAlbum: String,
    val newAlbum: String,
)

@Entity data class Lyrics(@PrimaryKey val id: String, val body: String, val edited: Boolean)

@Entity data class Playlist(@PrimaryKey val name: String, val entries: String)

@Entity(
    foreignKeys =
        [
            ForeignKey(
                entity = Playlist::class,
                parentColumns = ["name"],
                childColumns = ["name"],
                onUpdate = ForeignKey.CASCADE,
                onDelete = ForeignKey.CASCADE,
            )
        ]
)
class PlaylistCover(@PrimaryKey val name: String, val jpeg: ByteArray)

// Smart playlists have no Playlist row and may share a title with a saved playlist.
@Entity class SmartCover(@PrimaryKey val id: String, val jpeg: ByteArray)

@Entity
data class CursorMark(@PrimaryKey val volume: String, val version: String, val generation: Long)

@Entity data class Snapshot(@PrimaryKey val id: Int = 1, val json: String)

@Entity
data class Listen(
    @PrimaryKey(autoGenerate = true) val row: Long = 0,
    val song: String,
    val time: Long,
    val ms: Long,
)

@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity
data class SearchIndex(val id: String, val words: String)

@Dao
interface Library {
    @Insert suspend fun record(row: RenameHistory)

    @Delete suspend fun undo(row: RenameHistory)

    @Query("SELECT * FROM RenameHistory ORDER BY timestamp DESC")
    fun renames(): Flow<List<RenameHistory>>

    @Query("DELETE FROM SearchIndex WHERE rowid IN (SELECT rowid FROM Song WHERE available=0)")
    suspend fun purgeIndex()

    @Query("DELETE FROM Song WHERE available=0") suspend fun purgeMissing(): Int

    @Transaction
    suspend fun cleanMissing(): Int {
        purgeIndex()
        return purgeMissing()
    }

    @Query("SELECT * FROM Song WHERE available ORDER BY title COLLATE NOCASE")
    fun songs(): Flow<List<Song>>

    @Query("SELECT * FROM Song") suspend fun catalog(): List<Song>

    @Query("SELECT * FROM Song WHERE id=:id") suspend fun song(id: String): Song?

    @Query("SELECT * FROM Song WHERE uri=:uri") suspend fun at(uri: String): Song?

    @Query("SELECT * FROM Song WHERE available AND duration <= 0")
    suspend fun incomplete(): List<Song>

    @Query("SELECT * FROM Song WHERE volume=:volume AND available")
    suspend fun volume(volume: String): List<Song>

    @Query("UPDATE Song SET available=0 WHERE volume=:volume AND available")
    suspend fun offline(volume: String)

    @Query("UPDATE Song SET available=0 WHERE id=:id") suspend fun missing(id: String)

    @Upsert suspend fun save(song: Song)

    @Upsert suspend fun save(mark: CursorMark)

    @Query("SELECT * FROM CursorMark") suspend fun marks(): List<CursorMark>

    @Query("DELETE FROM CursorMark WHERE volume=:volume") suspend fun forget(volume: String)

    @Query("SELECT * FROM Personal") fun people(): Flow<List<Personal>>

    @Query("SELECT * FROM Personal WHERE id=:id") suspend fun person(id: String): Personal?

    @Upsert suspend fun save(value: Personal)

    @Query("SELECT * FROM Lyrics WHERE id=:id") suspend fun lyrics(id: String): Lyrics?

    @Query("SELECT id FROM Lyrics WHERE body != ''") fun withLyrics(): Flow<List<String>>

    @Upsert suspend fun save(value: Lyrics)

    @Query("SELECT * FROM Playlist ORDER BY name COLLATE NOCASE")
    fun playlists(): Flow<List<Playlist>>

    @Upsert suspend fun save(value: Playlist)

    @Delete suspend fun delete(value: Playlist)

    @Query(
        "UPDATE Playlist SET name=:newName WHERE name=:oldName AND NOT EXISTS (SELECT 1 FROM Playlist WHERE name=:newName COLLATE NOCASE AND name<>:oldName)"
    )
    suspend fun renamePlaylist(oldName: String, newName: String): Int

    @Query("SELECT * FROM PlaylistCover WHERE name=:name")
    fun playlistCover(name: String): Flow<PlaylistCover?>

    @Upsert suspend fun save(cover: PlaylistCover)

    @Query("SELECT * FROM SmartCover WHERE id=:id") fun smartCover(id: String): Flow<SmartCover?>

    @Query("SELECT * FROM SmartCover") suspend fun smartCovers(): List<SmartCover>

    @Upsert suspend fun save(cover: SmartCover)

    @Query("DELETE FROM SmartCover WHERE id=:id") suspend fun clearSmartCover(id: String)

    @Query("DELETE FROM PlaylistCover WHERE name=:name") suspend fun clearCover(name: String)

    @Query("UPDATE Playlist SET entries=:replacement WHERE name=:name AND entries=:previous")
    suspend fun updatePlaylist(name: String, previous: String, replacement: String): Int

    @Upsert suspend fun save(snapshot: Snapshot)

    @Query("SELECT json FROM Snapshot WHERE id=1") suspend fun snapshot(): String?

    @Insert suspend fun listen(value: Listen)

    @Query("SELECT * FROM Listen WHERE time>=:since ORDER BY time DESC")
    fun history(since: Long): Flow<List<Listen>>

    @Query("SELECT * FROM Listen WHERE time BETWEEN :desde AND :hasta ORDER BY time DESC")
    fun historialEntre(desde: Long, hasta: Long): Flow<List<Listen>>

    @Insert suspend fun index(value: SearchIndex)

    @Query("DELETE FROM SearchIndex WHERE rowid=(SELECT rowid FROM Song WHERE id=:id)")
    suspend fun removeIndex(id: String)

    @Query("INSERT INTO SearchIndex(rowid,id,words) SELECT rowid,id,:words FROM Song WHERE id=:id")
    suspend fun putIndex(id: String, words: String)

    @Query("SELECT id FROM SearchIndex WHERE words MATCH :words")
    fun find(words: String): Flow<List<String>>

    @Transaction
    suspend fun refresh(song: Song) {
        save(song)
        removeIndex(song.id)
        putIndex(
            song.id,
            listOf(
                    song.title,
                    song.artist,
                    song.album,
                    song.name,
                    song.folder,
                    song.genre,
                    person(song.id)?.moods.orEmpty(),
                    lyrics(song.id)?.body.orEmpty(),
                )
                .joinToString(" "),
        )
    }
}

@Database(
    entities =
        [
            Song::class,
            RenameHistory::class,
            Personal::class,
            Lyrics::class,
            Playlist::class,
            PlaylistCover::class,
            SmartCover::class,
            CursorMark::class,
            Snapshot::class,
            Listen::class,
            SearchIndex::class,
        ],
    version = 4,
    autoMigrations =
        [
            AutoMigration(from = 1, to = 2),
            AutoMigration(from = 2, to = 3),
            AutoMigration(from = 3, to = 4),
        ],
)
abstract class Store : RoomDatabase() {
    abstract fun library(): Library
}
