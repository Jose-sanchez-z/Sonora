package com.sonora.player.domain

import org.junit.Assert.*
import org.junit.Test

class SearchTest {
    private fun song(
        id: String,
        title: String,
        artist: String = "Otro",
        album: String = "Disco",
        lyrics: String = "",
    ) = SearchSong(id, title, artist, album, lyrics)

    @Test
    fun ordenaTituloExactoParcialArtistaAlbumYLetrasAlFinal() {
        val songs =
            listOf(
                song("lyrics", "Otra cosa", "Nadie", "Nada", "la persona de mi vida"),
                song("album", "Tema X", "Nadie", "La persona de mi vida"),
                song("artist", "Tema Y", "La persona de mi vida"),
                song("partial", "Persona de mi vida", "Nadie"),
                song("exact", "La persona de mi vida", "Nadie"),
            )
        val result = searchSongs("La persona de mi vida", songs)
        assertEquals(
            listOf("exact", "partial", "artist", "album"),
            result.metadata.map { it.id },
        )
        assertEquals(listOf("lyrics"), result.lyrics.map { it.id })
    }

    @Test
    fun ignoraMayusculasTildesYErroresPequenosEnTituloYArtista() {
        val songs =
            listOf(
                song("corazon", "Corazón", "Shakira"),
                song("otra", "Otra canción", "Ana"),
            )
        assertEquals(listOf("corazon"), searchSongs("CORAZON", songs).metadata.map { it.id })
        assertEquals(listOf("corazon"), searchSongs("corason", songs).metadata.map { it.id })
        assertEquals(listOf("corazon"), searchSongs("shakria", songs).metadata.map { it.id })
        assertEquals(listOf("corazon"), searchSongs("shakira corason", songs).metadata.map { it.id })
        assertTrue(searchSongs("", songs).metadata.isEmpty())
    }

    @Test
    fun noDuplicaCoincidenciasDeLetraQueYaEstanEnMetadatos() {
        val songs =
            listOf(
                song("both", "Luna", "Ana", "Noche", "luna llena"),
                song("lyrics", "Sol", "Ana", "Día", "bajo la luna"),
            )
        val result = searchSongs("luna", songs)
        assertEquals(listOf("both"), result.metadata.map { it.id })
        assertEquals(listOf("lyrics"), result.lyrics.map { it.id })
    }
}
