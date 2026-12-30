package com.sonora.player.player

import androidx.media3.common.*
import com.sonora.player.data.*
import com.sonora.player.domain.*
import org.json.*

/** In-memory snapshot; [timeline] preserves Media3's shuffled source order across restores. */
data class QueueSnapshot(val session: SessionState, val timeline: List<String>)

data class SessionState(
    val entries: List<Entry> = emptyList(),
    val index: Int = -1,
    val position: Long = 0,
    val playing: Boolean = false,
    val repeat: Int = 0,
    val shuffle: Boolean = false,
    val a: Long? = null,
    val b: Long? = null,
    val sleep: String = "",
    // The actual MediaItem can outlive a Room refresh. Never serialize this in snapshots.
    val activeSong: Song? = null,
) {
    val current
        get() = entries.getOrNull(index)

    // Shuffle changes the playback order, but each entry retains its original row.
    fun matchesHome(rows: List<Song>): Boolean =
        current != null &&
            entries.size == rows.size &&
            entries.all { it.source == "Inicio" && rows.getOrNull(it.order)?.id == it.song }

    fun nowPlaying(library: Map<String, Song>): Song? {
        val id = current?.song ?: return activeSong
        return library[id] ?: activeSong?.takeIf { it.id == id }
    }

    fun encode() =
        JSONObject()
            .put(
                "queue",
                JSONArray().apply {
                    entries.forEach {
                        put(JSONArray(listOf(it.song, it.source, it.order, it.manual, it.key)))
                    }
                },
            )
            .put("index", index)
            .put("position", position)
            .put("repeat", repeat)
            .put("shuffle", shuffle)
            .toString()
}

fun decode(text: String): SessionState {
    val json = JSONObject(text)
    val array = json.getJSONArray("queue")
    val keys = mutableSetOf<String>()
    val items =
        List(array.length()) {
            val e = array.getJSONArray(it)
            val key =
                e.optString(4).takeIf { it.isNotBlank() && keys.add(it) }
                    ?: java.util.UUID.randomUUID().toString().also(keys::add)
            Entry(e.getString(0), e.getString(1), e.getInt(2), e.getBoolean(3), key)
        }
    return SessionState(
        items,
        json.getInt("index"),
        json.getLong("position"),
        repeat = json.optInt("repeat").coerceIn(0, 2),
        shuffle = json.optBoolean("shuffle"),
    )
}

fun Song.item(entry: Entry, art: String? = null) =
    MediaItem.Builder()
        .setMediaId(entry.key)
        .setTag(this)
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(art?.let { android.net.Uri.fromFile(java.io.File(it)) })
                .build()
        )
        .build()
