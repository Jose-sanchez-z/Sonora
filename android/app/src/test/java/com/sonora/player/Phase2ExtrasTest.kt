package com.sonora.player

import androidx.media3.common.MediaMetadata
import com.sonora.player.data.AutoLibrary
import com.sonora.player.data.CoverSearch
import com.sonora.player.data.Personal
import com.sonora.player.data.Song
import com.sonora.player.data.ids
import com.sonora.player.data.playlist
import org.junit.Assert.*
import org.junit.Test

class Phase2ExtrasTest {
    private fun song(
        id: String,
        title: String,
        artist: String = "Ana",
        album: String = "Día",
        available: Boolean = true,
    ) = Song(
        id = id,
        uri = "content://media/external/audio/media/$id",
        volume = "external",
        storeId = 1,
        generation = 1,
        title = title,
        artist = artist,
        album = album,
        folder = "Music/",
        name = "$title.mp3",
        duration = 120_000,
        size = 1024,
        added = 1000,
        available = available,
    )

    @Test
    fun buscaCaratulasYValidaImagenesDescargadas() {
        val url = CoverSearch.url("Ana Día").toString()
        assertTrue(url.startsWith("https://itunes.apple.com/search?"))
        assertTrue(url.contains("entity=song"))

        val json =
            """
            {"results":[
              {"trackId":1,"trackName":"Sol","artistName":"Ana","collectionName":"Día",
               "artworkUrl100":"http://is1.mzstatic.com/image/100x100bb.jpg"},
              {"trackId":1,"trackName":"Duplicado","artistName":"Ana","collectionName":"Día",
               "artworkUrl100":"http://is1.mzstatic.com/image/100x100bb.jpg"},
              {"trackId":2,"artistName":"Sin portada"},
              {"trackId":3,"artistName":"Luis","collectionName":"Verano",
               "artworkUrl60":"https://is1.mzstatic.com/image/100x100bb.jpg"}
            ]}
            """
        val candidates = CoverSearch.parse(json)
        assertEquals(2, candidates.size)
        assertEquals("Sol", candidates[0].title)
        assertEquals("https://is1.mzstatic.com/image/600x600bb.jpg", candidates[0].artworkUrl)
        assertEquals("https://is1.mzstatic.com/image/100x100bb.jpg", candidates[0].thumbnailUrl)
        assertTrue(candidates[1].title.isBlank())
        assertEquals("Luis", candidates[1].artist)

        assertTrue(CoverSearch.parse("{}").isEmpty())
        assertEquals(
            "image/jpeg",
            CoverSearch.detectImageMime(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())),
        )
        assertEquals(
            "image/png",
            CoverSearch.detectImageMime(
                byteArrayOf(
                    0x89.toByte(),
                    0x50,
                    0x4E,
                    0x47,
                    0x0D,
                    0x0A,
                    0x1A,
                    0x0A,
                )
            ),
        )
        assertNull(CoverSearch.detectImageMime("GIF89a".toByteArray()))
        assertNull(CoverSearch.detectImageMime(byteArrayOf()))
    }

    @Test
    fun bibliotecaAndroidAutoExponeCategoriasYElementosReproducibles() {
        val songs =
            listOf(
                song("1", "Sol", album = "Día"),
                song("2", "Noche", album = "Día"),
                song("3", "Mar", artist = "Luis", album = "Verano"),
                song("4", "Oculta", available = false),
            )
        val playlists = listOf(playlist("Favoritas", listOf("2", "3", "4")))
        val people =
            mapOf(
                "2" to Personal("2", favorite = true),
                "4" to Personal("4", favorite = true),
            )

        val root = AutoLibrary.root()
        assertEquals(AutoLibrary.ROOT, root.mediaId)
        assertTrue(root.mediaMetadata.isBrowsable == true)

        val categories = AutoLibrary.children(AutoLibrary.ROOT, songs, playlists, people)
        assertEquals(
            listOf(
                AutoLibrary.SONGS,
                AutoLibrary.ALBUMS,
                AutoLibrary.ARTISTS,
                AutoLibrary.PLAYLISTS,
            ),
            categories.map { it.mediaId },
        )

        val allSongs = AutoLibrary.children(AutoLibrary.SONGS, songs, playlists, people)
        assertEquals(3, allSongs.size)
        assertTrue(allSongs.all { it.mediaMetadata.isPlayable == true })
        assertEquals("1", AutoLibrary.songId(allSongs.first().mediaId))
        assertEquals(MediaMetadata.MEDIA_TYPE_MUSIC, allSongs.first().mediaMetadata.mediaType)

        val albums = AutoLibrary.children(AutoLibrary.ALBUMS, songs, playlists, people)
        assertEquals(listOf("Día", "Verano"), albums.map { it.mediaMetadata.title.toString() })
        assertEquals(
            listOf("1", "2"),
            AutoLibrary.children(albums.first().mediaId, songs, playlists, people).map {
                AutoLibrary.songId(it.mediaId)
            },
        )

        val artists = AutoLibrary.children(AutoLibrary.ARTISTS, songs, playlists, people)
        assertEquals(listOf("Ana", "Luis"), artists.map { it.mediaMetadata.title.toString() })
        assertEquals(
            listOf("3"),
            AutoLibrary.children(artists.last().mediaId, songs, playlists, people).map {
                AutoLibrary.songId(it.mediaId)
            },
        )

        val lists = AutoLibrary.children(AutoLibrary.PLAYLISTS, songs, playlists, people)
        assertEquals(2, lists.size)
        assertEquals("Favoritas", lists[0].mediaMetadata.title.toString())
        assertEquals(
            listOf("2"),
            AutoLibrary.children("sonora:favorites", songs, playlists, people).map {
                AutoLibrary.songId(it.mediaId)
            },
        )
        assertEquals(
            listOf("2", "3"),
            AutoLibrary.children(lists[1].mediaId, songs, playlists, people).map {
                AutoLibrary.songId(it.mediaId)
            },
        )

        assertEquals(
            listOf("1"),
            AutoLibrary.search(songs, "ana sol").map { AutoLibrary.songId(it.mediaId) },
        )
        assertEquals(
            listOf("1", "2"),
            AutoLibrary.search(songs, "Ana").map { AutoLibrary.songId(it.mediaId) },
        )
        assertEquals(
            listOf("3"),
            AutoLibrary.search(songs, "Luis").map { AutoLibrary.songId(it.mediaId) },
        )
        assertTrue(AutoLibrary.search(songs, "ana mar").isEmpty())
        assertTrue(AutoLibrary.search(songs, "  ").isEmpty())
        assertNotNull(AutoLibrary.item("sonora:song:3", songs, playlists, people))
        assertNull(AutoLibrary.item("sonora:song:4", songs, playlists, people))
        assertNull(AutoLibrary.item("desconocido", songs, playlists, people))
        assertNull(AutoLibrary.songId("otro:id"))
        assertEquals(listOf("2", "3"), playlist("Favoritas", listOf("2", "3")).ids())
    }
}
