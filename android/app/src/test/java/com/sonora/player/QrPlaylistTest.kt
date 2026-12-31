package com.sonora.player

import com.sonora.player.data.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class QrPlaylistTest {
    private fun cancion(
        id: String,
        titulo: String,
        artista: String,
        duracion: Long = 180_000L,
    ) =
        Song(
            id = id,
            uri = "content://media/external/audio/media/$id",
            volume = "external",
            storeId = id.hashCode().toLong(),
            generation = 1L,
            title = titulo,
            artist = artista,
            album = "Álbum",
            folder = "Music/",
            name = "$id.mp3",
            duration = duracion,
            size = 2048L,
            added = 1000L,
        )

    @Test
    fun fragmentaYReconstruyeLaPlaylistCompleta() {
        val canciones =
            (1..60).map {
                CancionQr(
                    titulo = "Canción número $it",
                    artista = "Artista ${it % 7}",
                    duracionMs = 150_000L + it * 137L,
                )
            }
        val fragmentos = crearFragmentosPlaylistQr("Mis favoritas", canciones)
        assertTrue("La playlist larga debe dividirse en varios QR", fragmentos.size > 1)
        assertEquals((1..fragmentos.size).toList(), fragmentos.map { it.indice })
        assertTrue(
            fragmentos.all { it.total == fragmentos.size && it.titulo == "Mis favoritas" }
        )
        val codificados = fragmentos.map { codificarFragmentoQr(it) }
        assertTrue(
            codificados.all {
                it.toByteArray(Charsets.UTF_8).size <= MAX_BYTES_QR_PLAYLIST
            }
        )
        val decodificados = codificados.mapNotNull { decodificarFragmentoQr(it) }
        assertEquals(fragmentos, decodificados)
        assertEquals(canciones, unirFragmentosQr(decodificados.reversed())?.canciones)
        assertEquals(canciones, fragmentos.flatMap { it.canciones })
    }

    @Test
    fun unaPlaylistCortaOcupaUnSoloQr() {
        val vacia = crearFragmentosPlaylistQr("Vacía", emptyList())
        assertEquals(1, vacia.size)
        assertTrue(vacia.single().canciones.isEmpty())
        assertEquals(vacia.single(), decodificarFragmentoQr(codificarFragmentoQr(vacia.single())))

        val corta = crearFragmentosPlaylistQr("Corta", listOf(CancionQr("Tema", "Ana", 120_000L)))
        assertEquals(1, corta.single().total)
        assertEquals(1, corta.single().canciones.size)
    }

    @Test
    fun elQrSoloIncluyeTituloArtistaYDuracion() {
        val cancion = cancion("x", "Sol", "Ana", 123_456L)
        val fragmento =
            crearFragmentosPlaylistQr("Lista", listOf(cancion.aCancionQr())).single()
        val raw = codificarFragmentoQr(fragmento)
        val json = JSONObject(raw)
        assertEquals(setOf("v", "t", "i", "n", "s"), json.keys().asSequence().toSet())
        val fila = json.getJSONArray("s").getJSONArray(0)
        assertEquals(3, fila.length())
        assertEquals("Sol", fila.getString(0))
        assertEquals("Ana", fila.getString(1))
        assertEquals(123_456L, fila.getLong(2))
        assertFalse(raw.contains(cancion.uri))
        assertFalse(raw.contains(cancion.name))
        assertFalse(raw.lowercase().contains("audio"))
    }

    @Test
    fun rechazaFragmentosInvalidosOIncompletos() {
        assertNull(decodificarFragmentoQr("no es json"))
        assertNull(decodificarFragmentoQr(" ".repeat(8_001) + "{}"))
        assertNull(decodificarFragmentoQr("""{"v":2,"t":"X","i":1,"n":1,"s":[]}"""))
        assertNull(decodificarFragmentoQr("""{"v":1,"t":"X","i":0,"n":1,"s":[]}"""))
        assertNull(decodificarFragmentoQr("""{"v":1,"t":"X","i":2,"n":1,"s":[]}"""))
        assertNull(decodificarFragmentoQr("""{"v":1,"t":"X","i":1,"n":1}"""))
        assertNull(decodificarFragmentoQr("""{"v":1,"t":"X","i":1,"n":1,"s":[["","Ana",1]]}"""))
        assertNull(decodificarFragmentoQr("""{"v":1,"t":"","i":1,"n":1,"s":[]}"""))

        val fragmentos =
            crearFragmentosPlaylistQr(
                "Larga",
                (1..100).map { CancionQr("Tema $it", "Artista", 180_000L + it) },
            )
        assertTrue(fragmentos.size > 1)
        assertNull(unirFragmentosQr(emptyList()))
        assertNull(unirFragmentosQr(fragmentos.drop(1)))
        assertNull(
            unirFragmentosQr(
                fragmentos.mapIndexed { indice, fragmento ->
                    if (indice == 0) fragmento.copy(titulo = "Otra") else fragmento
                }
            )
        )
        assertNull(unirFragmentosQr(fragmentos.map { it.copy(total = it.total + 1) }))
        assertEquals(
            fragmentos.flatMap { it.canciones },
            unirFragmentosQr(fragmentos.shuffled())?.canciones,
        )
    }

    @Test
    fun clasificaCancionesDisponiblesYFaltantesEnLaBiblioteca() {
        val local =
            listOf(
                cancion("1", "Canción de prueba", "Ana", 180_000L),
                cancion("2", "Otra", "Luis", 200_000L),
                cancion("3", "Sin artista", "", 150_000L),
            )
        val playlist =
            crearFragmentosPlaylistQr(
                "Lista compartida",
                listOf(
                    CancionQr("cancion de prueba", "ANA", 181_500L),
                    CancionQr("Otra", "Luis", 203_000L),
                    CancionQr("Otra", "Luis", 200_000L),
                    CancionQr("Sin artista", "Alguien", 150_000L),
                    CancionQr("Inexistente", "Nadie", 0L),
                ),
            ).single()
        val resultado = resultadoPlaylistQr(playlist, local)
        assertEquals("Lista compartida", resultado.titulo)
        assertEquals(listOf("1", "2", "3"), resultado.disponibles.map { it.id })
        assertEquals(
            listOf("Otra" to 203_000L, "Inexistente" to 0L),
            resultado.faltantes.map { it.titulo to it.duracionMs },
        )
    }
}
