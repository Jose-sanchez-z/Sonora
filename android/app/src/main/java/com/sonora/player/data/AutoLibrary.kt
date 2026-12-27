package com.sonora.player.data

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

/** Builds the Android Auto browse tree from the local Room library. */
object AutoLibrary {
    const val ROOT = "sonora:root"
    const val SONGS = "sonora:songs"
    const val ALBUMS = "sonora:albums"
    const val ARTISTS = "sonora:artists"
    const val PLAYLISTS = "sonora:playlists"
    private const val SONG_PREFIX = "sonora:song:"
    private const val ALBUM_PREFIX = "sonora:album:"
    private const val ARTIST_PREFIX = "sonora:artist:"
    private const val PLAYLIST_PREFIX = "sonora:playlist:"
    private const val FAVORITES = "sonora:favorites"
    private const val UNKNOWN_ARTIST = "Artista desconocido"
    private const val UNKNOWN_ALBUM = "Sin álbum"

    fun songId(mediaId: String): String? =
        mediaId.removePrefix(SONG_PREFIX).takeIf {
            mediaId.startsWith(SONG_PREFIX) && it.isNotBlank()
        }

    private fun folder(id: String, title: String, mediaType: Int): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(mediaType)
                    .build()
            )
            .build()

    fun root(): MediaItem =
        folder(ROOT, "Sonora", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    fun categories(): List<MediaItem> =
        listOf(
            folder(SONGS, "Canciones", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
            folder(ALBUMS, "Álbumes", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
            folder(ARTISTS, "Artistas", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
            folder(PLAYLISTS, "Listas", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
        )

    fun playable(song: Song): MediaItem =
        MediaItem.Builder()
            .setMediaId(SONG_PREFIX + song.id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setDurationMs(song.duration.takeIf { it > 0 })
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()

    private fun albumItem(album: String) =
        folder(ALBUM_PREFIX + album, album, MediaMetadata.MEDIA_TYPE_ALBUM)

    private fun artistItem(artist: String) =
        folder(ARTIST_PREFIX + artist, artist, MediaMetadata.MEDIA_TYPE_ARTIST)

    private fun playlistItem(name: String) =
        folder(PLAYLIST_PREFIX + name, name, MediaMetadata.MEDIA_TYPE_PLAYLIST)

    private fun favoritesItem() =
        folder(FAVORITES, "Favoritas", MediaMetadata.MEDIA_TYPE_PLAYLIST)

    fun children(
        parentId: String,
        songs: List<Song>,
        playlists: List<Playlist>,
        people: Map<String, Personal>,
    ): List<MediaItem> {
        val available = songs.filter { it.available }
        return when {
            parentId == ROOT -> categories()
            parentId == SONGS -> available.map(::playable)
            parentId == ALBUMS ->
                available
                    .map { it.album.ifBlank { UNKNOWN_ALBUM } }
                    .distinct()
                    .sortedBy { it.lowercase() }
                    .map(::albumItem)
            parentId == ARTISTS ->
                available
                    .map { it.artist.ifBlank { UNKNOWN_ARTIST } }
                    .distinct()
                    .sortedBy { it.lowercase() }
                    .map(::artistItem)
            parentId == PLAYLISTS ->
                listOf(favoritesItem()) +
                    playlists.sortedBy { it.name.lowercase() }.map { playlistItem(it.name) }
            parentId == FAVORITES ->
                available.filter { people[it.id]?.favorite == true }.map(::playable)
            parentId.startsWith(ALBUM_PREFIX) -> {
                val album = parentId.removePrefix(ALBUM_PREFIX)
                available.filter { it.album.ifBlank { UNKNOWN_ALBUM } == album }.map(::playable)
            }
            parentId.startsWith(ARTIST_PREFIX) -> {
                val artist = parentId.removePrefix(ARTIST_PREFIX)
                available.filter { it.artist.ifBlank { UNKNOWN_ARTIST } == artist }.map(::playable)
            }
            parentId.startsWith(PLAYLIST_PREFIX) -> {
                val name = parentId.removePrefix(PLAYLIST_PREFIX)
                val ids = playlists.firstOrNull { it.name == name }?.ids().orEmpty()
                val byId = available.associateBy { it.id }
                ids.mapNotNull { byId[it] }.map(::playable)
            }
            else -> emptyList()
        }
    }

    fun item(
        id: String,
        songs: List<Song>,
        playlists: List<Playlist>,
        people: Map<String, Personal>,
    ): MediaItem? {
        val available = songs.filter { it.available }
        return when {
            id == ROOT -> root()
            id == SONGS -> categories().firstOrNull { it.mediaId == SONGS }
            id == ALBUMS -> categories().firstOrNull { it.mediaId == ALBUMS }
            id == ARTISTS -> categories().firstOrNull { it.mediaId == ARTISTS }
            id == PLAYLISTS -> categories().firstOrNull { it.mediaId == PLAYLISTS }
            id == FAVORITES -> favoritesItem()
            id.startsWith(ALBUM_PREFIX) -> albumItem(id.removePrefix(ALBUM_PREFIX))
            id.startsWith(ARTIST_PREFIX) -> artistItem(id.removePrefix(ARTIST_PREFIX))
            id.startsWith(PLAYLIST_PREFIX) -> {
                val name = id.removePrefix(PLAYLIST_PREFIX)
                playlistItem(name).takeIf { p -> playlists.any { it.name == name } }
            }
            id.startsWith(SONG_PREFIX) -> {
                val songId = songId(id)
                available.firstOrNull { it.id == songId }?.let(::playable)
            }
            else -> null
        }
    }

    fun search(songs: List<Song>, query: String): List<MediaItem> {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        return songs
            .asSequence()
            .filter { it.available }
            .filter { song ->
                val haystack =
                    (song.title + " " + song.artist + " " + song.album).lowercase()
                tokens.all { haystack.contains(it) }
            }
            .take(50)
            .map(::playable)
            .toList()
    }
}
