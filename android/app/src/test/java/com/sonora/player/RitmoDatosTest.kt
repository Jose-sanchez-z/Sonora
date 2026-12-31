package com.sonora.player

import com.sonora.player.data.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RitmoDatosTest {
    private fun cancion(id: String, generation: Long = 1L) =
        Song(
            id = id,
            uri = "content://audio/$id",
            volume = "external",
            storeId = id.hashCode().toLong(),
            generation = generation,
            title = "Canción $id",
            artist = "Artista",
            album = "Álbum",
            folder = "Music/",
            name = "$id.mp3",
            duration = 180_000L,
            size = 1024L,
            added = 1000L,
        )

    @Test
    fun soloEstanPendientesLasCancionesSinRitmoVigente() {
        val a = cancion("a")
        val b = cancion("b")
        val c = cancion("c")
        val d = cancion("d", generation = 2L)
        val ritmos =
            mapOf(
                a.id to Ritmo(a.id, generation = 1L, bpm = 120),
                b.id to Ritmo(b.id, generation = 1L, bpm = 95, manual = true),
                d.id to Ritmo(d.id, generation = 1L, bpm = 128),
            )
        assertEquals(listOf("c", "d"), listOf(a, b, c, d).pendientesRitmo(ritmos).map { it.id })
        assertEquals(120, a.bpmConocido(ritmos))
        assertEquals(95, b.bpmConocido(ritmos))
        assertEquals(95, b.copy(generation = 9L).bpmConocido(ritmos))
        assertNull(d.bpmConocido(ritmos))
        assertEquals(108, listOf(a, b, d).bpmPromedio(ritmos))
    }

    @Test
    fun esquema7AgregaTablaRitmo() {
        val archivo = java.io.File("schemas/com.sonora.player.data.Store/7.json")
        assertTrue("Falta el esquema Room v7", archivo.exists())
        val esquema = JSONObject(archivo.readText())
        val database = esquema.getJSONObject("database")
        assertEquals(7, database.getInt("version"))
        val entidades = database.getJSONArray("entities")
        val tablas =
            (0 until entidades.length()).map { entidades.getJSONObject(it) }
        val ritmo = tablas.firstOrNull { it.getString("tableName") == "Ritmo" }
        assertNotNull("Falta la tabla Ritmo en el esquema v7", ritmo)
        val campos = ritmo!!.getJSONArray("fields")
        val nombres =
            (0 until campos.length()).map { campos.getJSONObject(it).getString("columnName") }
        assertTrue(nombres.containsAll(listOf("songId", "generation", "bpm", "manual")))
    }
}
