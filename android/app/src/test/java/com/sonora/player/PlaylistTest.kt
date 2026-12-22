package com.sonora.player

import com.sonora.player.data.*
import com.sonora.player.player.SessionState
import java.util.Base64
import org.json.*
import org.junit.Assert.*
import org.junit.Test

class PlaylistTest {
    private val a =
        Song("a", "uri", "primary", 1, 1, "Ángel", "Sol", "", "Music/", "a.mp3", 90000, 100, 10)
    private val b = a.copy(id = "b", title = "Río", artist = "Ana", added = 20)
    private val songs = listOf(a, b, a)
    private val list = playlist("Joyitas", listOf("a", "hidden", "b", "a"))

    @Test
    fun movesSkipHiddenTracksAndPreserveRepeatedIds() {
        assertEquals(
            listOf("b", "hidden", "a", "a"),
            list.copy(entries = list.changeEntry(songs, 0, 1)).ids(),
        )
        assertEquals(
            listOf("a", "hidden", "a", "b"),
            list.copy(entries = list.changeEntry(songs, 2, -1)).ids(),
        )
        assertEquals(
            listOf("a", "hidden", "b"),
            list.copy(entries = list.changeEntry(songs, 2, 0)).ids(),
        )
        assertEquals(listOf("a", "hidden", "b", "a"), list.ids())
    }

    @Test
    fun sortingIsNonDestructiveAndRemovingUsesTheDisplayedOccurrence() {
        val sorted = PlaylistOrder.TITLE.sort!!.sorted(songs)
        assertEquals(listOf(a, a, b), sorted)
        assertEquals(
            listOf("a", "hidden", "b"),
            list.copy(entries = list.changeEntry(sorted, 1, 0)).ids(),
        )
        for (order in
            listOf(PlaylistOrder.REVERSE, PlaylistOrder.ARTIST, PlaylistOrder.NEWEST)) assertEquals(
            listOf(b, a, a),
            order.sort!!.sorted(songs),
        )
        assertNull(PlaylistOrder.MANUAL.sort)
        assertEquals(listOf("a", "hidden", "b", "a"), list.ids())
    }

    @Test
    fun restoreKeepsOptionalArtworkAssociatedWithItsPlaylist() {
        val jpeg = byteArrayOf(-1, -40, 1, 2, 3, -1, -39)
        val json =
            JSONObject()
                .put("version", 2)
                .put("session", SessionState().encode())
                .put("settings", JSONObject())
                .put("tracks", JSONArray())
                .put(
                    "lists",
                    JSONArray().apply {
                        put(JSONObject().put("name", "Clásicos").put("ids", JSONArray()))
                        put(
                            JSONObject()
                                .put("name", "Joyitas")
                                .put("ids", JSONArray())
                                .put("cover", Base64.getEncoder().encodeToString(jpeg))
                        )
                        put(
                            JSONObject()
                                .put("name", "Otra")
                                .put("ids", JSONArray())
                                .put("cover", "***")
                        )
                    },
                )
        val plan = preview(json.toString(), emptyList(), "")
        assertEquals(3, plan.lists.size)
        assertEquals(setOf(1), plan.covers.keys)
        assertArrayEquals(jpeg, plan.covers[1])
    }
}
