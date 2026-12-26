package com.sonora.player

import com.sonora.player.data.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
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

    @Test
    fun logrosYRachasSeCalculanCorrectamente() {
        val zona = ZoneOffset.UTC
        val base = LocalDate.of(2026, 12, 20)
        fun escucha(diasDespues: Long, ms: Long = 10_000L): Listen =
            Listen(
                song = "1",
                time = base.plusDays(diasDespues).atStartOfDay(zona).toInstant().toEpochMilli(),
                ms = ms,
            )
        val historial =
            listOf(
                escucha(0),
                escucha(0),
                escucha(1),
                escucha(2),
                escucha(4),
                escucha(5),
                escucha(6),
                escucha(7),
                escucha(8),
                escucha(9),
                escucha(10),
            )
        assertEquals(7, rachaMaximaDias(historial, zona))
        assertEquals(7, rachaActualDias(historial, base.plusDays(10), zona))
        assertEquals(0, rachaActualDias(historial, base.plusDays(12), zona))

        val personas =
            List(10) { i ->
                Personal(
                    id = "$i",
                    favorite = true,
                    plays = 10,
                    listened = 3_600_000L,
                )
            }
        val logros = calcularLogros(personas, historial, zona).associateBy { it.titulo }
        assertTrue(logros.getValue("Primera escucha").logrado)
        assertTrue(logros.getValue("En ritmo").logrado)
        assertFalse(logros.getValue("Incansable").logrado)
        assertTrue(logros.getValue("Semana musical").logrado)
        assertFalse(logros.getValue("Hábito de oro").logrado)
        assertTrue(logros.getValue("Coleccionista").logrado)
        assertTrue(logros.getValue("Melómano").logrado)
    }

    @Test
    fun resumenMensualAgrupaPorTiempoEscuchado() {
        val mes = YearMonth.of(2026, 11)
        val (desde, hasta) = rangoMes(mes, ZoneOffset.UTC)
        assertTrue(hasta > desde)
        val c1 = cancion("1", "Aurora").copy(artist = "Ana", album = "Luz", genre = "Pop")
        val c2 = cancion("2", "Brisa").copy(artist = "Luis", album = "Mar", genre = "Rock")
        val canciones = mapOf("1" to c1, "2" to c2)
        val historial =
            listOf(
                Listen(song = "1", time = desde + 1000L, ms = 180_000L),
                Listen(song = "1", time = desde + 2000L, ms = 120_000L),
                Listen(song = "2", time = desde + 3000L, ms = 60_000L),
            )
        val resumen = calcularResumenMensual(mes, historial, canciones)
        assertEquals("Noviembre 2026", resumen.tituloMes)
        assertEquals(360_000L, resumen.tiempoMs)
        assertEquals(2, resumen.cancionesDistintas)
        assertEquals("Aurora", resumen.topCancion?.title)
        assertEquals("Ana", resumen.topArtista)
        assertEquals("Luz", resumen.topAlbum)
        assertEquals("Pop", resumen.topGenero)
    }

    @Test
    fun recuerdosOrdenaPorTiempoYOmiteNoDisponibles() {
        val hoy = LocalDate.of(2026, 12, 26)
        val (desde, hasta) = rangoHaceUnAno(hoy, margenDias = 7, zona = ZoneOffset.UTC)
        val centro = hoy.minusYears(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        assertTrue(centro in desde..hasta)
        val disponibles = listOf(cancion("1", "Uno"), cancion("2", "Dos"))
        val historial =
            listOf(
                Listen(song = "2", time = centro, ms = 120_000L),
                Listen(song = "1", time = centro, ms = 60_000L),
                Listen(song = "borrada", time = centro, ms = 999_000L),
            )
        assertEquals(
            listOf("2", "1"),
            cancionesDeRecuerdos(historial, disponibles).map { it.id },
        )
    }
}
