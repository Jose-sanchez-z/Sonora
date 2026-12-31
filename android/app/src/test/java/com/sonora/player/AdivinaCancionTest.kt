package com.sonora.player

import com.sonora.player.data.Song
import com.sonora.player.ui.DURACION_FRAGMENTO_ADIVINA_MS
import com.sonora.player.ui.crearRondaAdivina
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdivinaCancionTest {
    private fun cancion(id: String, duracion: Long = 180_000L) =
        Song(
            id,
            "content://test/$id",
            "primary",
            1L,
            1L,
            "Canción $id",
            "Artista $id",
            "Álbum",
            "",
            "$id.mp3",
            duracion,
            1000L,
            1L,
        )

    @Test
    fun requiereAlMenosCuatroCancionesElegibles() {
        val tres = listOf(cancion("1"), cancion("2"), cancion("3"))
        assertNull(crearRondaAdivina(tres))
    }

    @Test
    fun rondaGeneraCuatroOpcionesDistintasEIncluyeLaCorrecta() {
        val lista = (1..8).map { cancion(it.toString()) }
        val ronda = crearRondaAdivina(lista, random = Random(42))
        assertNotNull(ronda)
        ronda!!
        assertEquals(4, ronda.opciones.size)
        assertEquals(4, ronda.opciones.map { it.id }.distinct().size)
        assertTrue(ronda.opciones.any { it.id == ronda.correcta.id })
        assertEquals(DURACION_FRAGMENTO_ADIVINA_MS, ronda.finMs - ronda.inicioMs)
        assertTrue(ronda.inicioMs >= 0L)
        assertTrue(ronda.finMs <= ronda.correcta.duration)
    }
}
