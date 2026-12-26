package com.sonora.player

import com.sonora.player.data.*
import org.junit.Assert.*
import org.junit.Test

class MezclaYEstadisticasTest {
    private fun cancion(id: String, titulo: String = id) =
        Song(
            id = id,
            uri = "content://audio/$id",
            volume = "external",
            storeId = id.hashCode().toLong(),
            generation = 1L,
            title = titulo,
            artist = "Artista",
            album = "Álbum",
            folder = "Music/",
            name = "$id.mp3",
            duration = 180_000L,
            size = 1024L,
            added = 1000L,
        )

    @Test
    fun etiquetasNormalizaMayusculasYDuplicados() {
        val canciones = listOf(cancion("1"), cancion("2"), cancion("3"))
        val personas =
            mapOf(
                "1" to Personal("1", moods = "Gym, gym, Noche "),
                "2" to Personal("2", moods = "gym, Camino"),
                "3" to Personal("3", moods = ""),
            )
        assertEquals(
            listOf("Gym" to 2, "Camino" to 1, "Noche" to 1),
            canciones.contarEtiquetas(personas),
        )
        assertEquals(listOf("1", "2"), canciones.conEtiqueta("GYM", personas).map { it.id })
        assertEquals(listOf("1"), canciones.conEtiqueta("noche", personas).map { it.id })
    }
}
