package com.sonora.player

import com.sonora.player.data.*
import com.sonora.player.domain.Entry
import com.sonora.player.player.SessionState
import java.util.Base64
import org.json.*
import org.junit.Assert.*
import org.junit.Test

class SmartPlaylistTest {
    private val a =
        Song("a", "uri", "primary", 1, 1, "Sol", "Ana", "", "Music/", "Sol.mp3", 90000, 100, 1)
    private val b = a.copy(id = "b", title = "Luna", added = 3)
    private val c = a.copy(id = "c", title = "Mar", added = 2)
    private val hidden = a.copy(id = "hidden")
    private val visible = listOf(a, b, c)
    private val people =
        mapOf(
            a.id to Personal(a.id, favorite = true, plays = 1, last = 4000000000L),
            b.id to Personal(b.id, plays = 32, last = 1L),
            hidden.id to Personal(hidden.id, hidden = true, favorite = true, plays = 80),
        )

    @Test
    fun dynamicRowsAreFilteredBeforeSortingOrStartingPlayback() {
        fun rows(title: String) =
            SmartPlaylist.forPage(title)!!.tracks(
                visible,
                visible + hidden,
                people,
                listOf(b.id),
                5000000000L,
            )
        assertEquals(listOf(a), rows("Favoritas"))
        assertEquals(listOf(b, a), rows("Más escuchadas"))
        assertEquals(listOf(a, b), rows("Recientes"))
        assertEquals(listOf(c), rows("Nunca reproducidas"))
        assertEquals(listOf(b, c, a), rows("Añadidas recientemente"))
        assertEquals(listOf(b), rows("Olvidadas"))
        assertEquals(listOf(b), rows("Con letra"))
        assertEquals(listOf(a, c), rows("Sin letra"))
        assertEquals(listOf(hidden), rows("Ocultas"))
        assertEquals(listOf(b, a), PlaylistOrder.TITLE.sort!!.sorted(rows("Recientes")))
        assertNull(SmartPlaylist.forPage("Playlists · Favoritas"))
        assertNull(SmartPlaylist.forPage("Mi Mix"))
        assertTrue(
            SmartPlaylist.FAVORITES.tracks(visible, visible, emptyMap(), emptyList()).isEmpty()
        )
    }

    @Test
    fun playPauseRecognizesOnlyTheMatchingHomeQueueIncludingShuffle() {
        val entries = visible.mapIndexed { index, song -> Entry(song.id, "Inicio", index) }
        val state = SessionState(entries, index = 1, playing = true)
        assertTrue(state.matchesHome(visible))
        assertTrue(
            state
                .copy(entries = entries.reversed(), playing = false, shuffle = true)
                .matchesHome(visible)
        )
        assertFalse(
            state.copy(entries = entries.map { it.copy(source = "Favoritas") }).matchesHome(visible)
        )
        assertFalse(state.matchesHome(visible.reversed()))
        assertFalse(state.matchesHome(listOf(a)))
        assertFalse(SessionState().matchesHome(emptyList()))
    }

    @Test
    fun backupSeparatesSmartAndSavedPlaylistCovers() {
        val jpeg = byteArrayOf(-1, -40, 1, 2, 3, -1, -39)
        val json =
            JSONObject()
                .put("version", 2)
                .put("tracks", JSONArray())
                .put("settings", JSONObject())
                .put("session", SessionState().encode())
                .put(
                    "lists",
                    JSONArray().put(JSONObject().put("name", "Favoritas").put("ids", JSONArray())),
                )
                .put(
                    "smartCovers",
                    JSONObject()
                        .put("FAVORITES", Base64.getEncoder().encodeToString(jpeg))
                        .put("UNPLAYED", "bad"),
                )
        val plan = preview(json.toString(), emptyList(), "")
        assertTrue(plan.covers.isEmpty())
        assertEquals("FAVORITES", plan.smartCovers.single().id)
        assertArrayEquals(jpeg, plan.smartCovers.single().jpeg)
    }
}
