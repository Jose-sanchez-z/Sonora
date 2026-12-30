package com.sonora.player

import com.sonora.player.data.Song
import com.sonora.player.data.buildSearchCatalog
import org.junit.Assert.*
import org.junit.Test

class SearchTest {
    private fun song(id: String, title: String, folder: String = "Music/") =
        Song(
            id = id,
            uri = "content://media/external/audio/media/$id",
            volume = "external",
            storeId = 1,
            generation = 1,
            title = title,
            artist = "Ana",
            album = "Día",
            folder = folder,
            name = "$title.mp3",
            duration = 120_000,
            size = 1024,
            added = 1000,
        )

    @Test
    fun ignoraCarpetasYNombreDeArchivoYBuscaSoloEnLetrasAlFinal() {
        val songs =
            listOf(
                song("folder", "Sol", folder = "Rock/Persona/"),
                song("lyrics", "Luna"),
                song("title", "La persona de mi vida"),
            )
        val catalog =
            buildSearchCatalog(songs, mapOf("lyrics" to "Habla de una persona especial"))
        val result = catalog.search("persona")
        assertEquals(listOf("title"), result.metadata.map { it.id })
        assertEquals(listOf("lyrics"), result.lyrics.map { it.id })
        assertTrue(catalog.search("rock").metadata.isEmpty())
        assertTrue(catalog.search("rock").lyrics.isEmpty())
    }
}
