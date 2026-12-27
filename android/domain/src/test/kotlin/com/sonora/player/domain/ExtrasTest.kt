package com.sonora.player.domain

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class ExtrasTest {
    @Test
    fun vozReconoceComandosYNormalizaAcentos() {
        assertEquals(VoiceCommand.Pause, parseVoiceCommand("Pausa la música"))
        assertEquals(VoiceCommand.Resume, parseVoiceCommand("continuar"))
        assertEquals(VoiceCommand.Next, parseVoiceCommand("otra canción"))
        assertEquals(VoiceCommand.Previous, parseVoiceCommand("canción anterior"))
        assertEquals(VoiceCommand.Shuffle, parseVoiceCommand("modo aleatorio"))
        assertEquals(VoiceCommand.Play("sol"), parseVoiceCommand("Reproduce Sol"))
        assertEquals(VoiceCommand.Play("cancion"), parseVoiceCommand("cancion"))
        assertEquals(VoiceCommand.Unknown, parseVoiceCommand("   "))
    }

    @Test
    fun vozEncuentraCancionPorTituloArtistaYAlbum() {
        data class Track(val title: String, val artist: String, val album: String)
        val tracks =
            listOf(
                Track("Sol de invierno", "Ana", "Día"),
                Track("Canción del mar", "Luis", "Verano"),
                Track("Noche", "Ana", "Día"),
            )
        fun find(query: String) =
            findVoiceSong(query, tracks, { it.title }, { it.artist }, { it.album })
        assertEquals("Sol de invierno", find("reproduce sol de invierno")?.title)
        assertEquals("Canción del mar", find("canción del mar")?.title)
        assertEquals("Noche", find("noche ana")?.title)
        assertNull(find("una canción que no existe"))
        assertTrue(voiceMatchScore("sol", "Sol de invierno", "Ana", "Día") > 0)
    }

    @Test
    fun proximaAlarmaEsFuturaYRespetaZonaHoraria() {
        val zone = ZoneId.of("America/Bogota")
        val now = ZonedDateTime.of(2026, 3, 10, 6, 30, 0, 0, zone).toInstant().toEpochMilli()
        val sameDay = nextAlarmTime(7, 0, now, zone)
        val nextDay = nextAlarmTime(6, 0, now, zone)
        assertEquals(
            ZonedDateTime.of(2026, 3, 10, 7, 0, 0, 0, zone).toInstant().toEpochMilli(),
            sameDay,
        )
        assertEquals(
            ZonedDateTime.of(2026, 3, 11, 6, 0, 0, 0, zone).toInstant().toEpochMilli(),
            nextDay,
        )
        assertTrue(nextDay > now)
    }

    @Test
    fun volumenGradualEmpiezaBajoSubeYTerminaAlMaximo() {
        val start = gradualAlarmVolume(0, 60_000)
        val middle = gradualAlarmVolume(30_000, 60_000)
        val end = gradualAlarmVolume(60_000, 60_000)
        val late = gradualAlarmVolume(90_000, 60_000)
        assertTrue(start in 0.01f..0.05f)
        assertTrue(middle > start && middle < end)
        assertEquals(1f, end, 0.0001f)
        assertEquals(1f, late, 0.0001f)
        assertEquals(1f, gradualAlarmVolume(0, 0), 0.0001f)
    }

    @Test
    fun botonesPersonalizablesConservanOrdenYValidanEntradas() {
        assertEquals(defaultPlayerButtons, decodePlayerButtons(null))
        assertTrue(decodePlayerButtons("").isEmpty())
        val decoded = decodePlayerButtons("voice,queue,voice,desconocido,car")
        assertEquals(
            listOf(PlayerButton.VOICE, PlayerButton.QUEUE, PlayerButton.CAR),
            decoded,
        )
        assertEquals(decoded, decodePlayerButtons(encodePlayerButtons(decoded)))
    }
}
