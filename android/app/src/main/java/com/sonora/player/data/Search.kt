package com.sonora.player.data

import com.sonora.player.domain.IndexedSearchSong
import com.sonora.player.domain.SearchSong
import com.sonora.player.domain.indexed
import com.sonora.player.domain.searchIndexed

/** Searchable library snapshot built from visible songs and their local lyrics. */
class SongSearchCatalog(songs: List<Song>, lyrics: Map<String, String>) {
    private val byId = songs.associateBy { it.id }
    private val entries: List<IndexedSearchSong> =
        songs.map { song ->
            SearchSong(
                    id = song.id,
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    lyrics = lyrics[song.id].orEmpty(),
                )
                .indexed()
        }

    fun search(query: String): SongSearchResults {
        val result = searchIndexed(query, entries)
        return SongSearchResults(
            metadata = result.metadata.mapNotNull { byId[it.id] },
            lyrics = result.lyrics.mapNotNull { byId[it.id] },
        )
    }
}

data class SongSearchResults(
    val metadata: List<Song>,
    val lyrics: List<Song>,
)

fun buildSearchCatalog(songs: List<Song>, lyrics: Map<String, String>) =
    SongSearchCatalog(songs, lyrics)
