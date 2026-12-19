package com.sonora.player

import com.sonora.player.data.*
import com.sonora.player.domain.Entry
import com.sonora.player.player.*
import org.junit.Assert.*
import org.junit.Test

class MigrationTest {
    val song =
        Song(
            "new",
            "content://media/external/audio/media/3",
            "external",
            3,
            20,
            "Sol",
            "Ana",
            "Día",
            "Music/",
            "Sol.mp3",
            121000,
            345,
            11,
        )
    val json =
        """{"version":1,"lists":[{"name":"Mis temas","ids":["old","old","gone"]}],
      "tracks":[{"id":"old","name":"Sol.mp3","duration":121,"favorite":true,"offset":0.25,
        "edits":{"title":"Nuevo"},"lyric":"Hola"},{"id":"gone","name":"gone.aac"}],
      "settings":{"bands":[1,2,3,4,5],"short":true}}"""

    @Test
    fun legacyPreservesDuplicatesAndConvertsSeconds() {
        val plan = preview(json, listOf(song), "")
        assertEquals(listOf("new", "new"), plan.lists.single().ids())
        assertEquals(250L, plan.people.single().first.offset)
        assertTrue(plan.people.single().first.favorite)
        assertEquals("Hola", plan.people.single().second?.body)
        assertEquals(1, plan.missing)
        assertEquals("1,2,3,4,5", plan.prefs["bands"])
    }

    @Test
    fun ambiguousEntriesDoNotLink() {
        val result = preview(json, listOf(song, song.copy(id = "new2", folder = "Otro/")), "")
        assertEquals(2, result.missing)
    }

    @Test
    fun playlistFormatsRoundTrip() {
        val songs = listOf(song, song)
        for (m3u in listOf(true, false)) assertEquals(
            listOf("new", "new"),
            preview(songs.export(m3u), listOf(song), "Mi lista").lists.single().ids(),
        )
    }

    @Test
    fun sessionRoundTripPreservesEntryIdentity() {
        val s =
            SessionState(
                listOf(Entry("s", "Cola", 0), Entry("s", "Cola", 1, true)),
                1,
                14900,
                repeat = 2,
                shuffle = true,
            )
        assertEquals(s, decode(s.encode()))
    }
}
