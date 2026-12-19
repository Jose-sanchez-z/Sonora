package com.sonora.player

import com.sonora.player.data.Lrclib
import com.sonora.player.domain.parseLyrics
import org.junit.Assert.*
import org.junit.Test

class LrclibTest {
    @Test
    fun encodesEditableFieldsAndAllowsMissingArtist() {
        assertEquals(
            "https://lrclib.net/api/search?track_name=Sol+%26+Luna&artist_name=Zo%C3%A9%2B",
            Lrclib.url(" Sol & Luna ", "Zoé+").toString(),
        )
        assertEquals("track_name=Prueba", Lrclib.url("Prueba", "  ").query)
    }

    @Test
    fun choosesSyncedLyricsOrPlainAndSkipsEmptyResults() {
        val lyrics =
            Lrclib.parse(
                """[
            {"trackName":"Sol","artistName":"Ana","albumName":"Día","duration":123.5,
             "syncedLyrics":"[00:02.00]Mañana","plainLyrics":"Mañana"},
            {"name":"Luna","syncedLyrics":null,"plainLyrics":"Noche","duration":null},
            {"syncedLyrics":" ", "plainLyrics":null,"instrumental":true},null
        ]"""
            )
        assertEquals(2, lyrics.size)
        val timed = lyrics.first()
        assertEquals("Sol", timed.title)
        assertEquals("Ana", timed.artist)
        assertEquals("Día", timed.album)
        assertEquals(123500L, timed.durationMs)
        assertTrue(timed.synced)
        assertEquals(2000L, parseLyrics(timed.body).single().ms)
        val plain = lyrics.last()
        assertFalse(plain.synced)
        assertNull(plain.durationMs)
        assertEquals("Noche", plain.body)
        assertEquals(-1L, parseLyrics(plain.body).single().ms)
        assertTrue(Lrclib.parse("[]").isEmpty())
    }
}
