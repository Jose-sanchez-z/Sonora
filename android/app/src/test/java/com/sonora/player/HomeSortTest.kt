package com.sonora.player

import com.sonora.player.data.*
import org.junit.Assert.*
import org.junit.Test

class HomeSortTest {
    private val base =
        Song("a", "content://a", "external", 1, 1, "Árbol", "Zoé", "", "", "a.mp3", 60000, 1, 5)
    private val rows =
        listOf(
            base,
            base.copy(id = "b", title = "Zorro", artist = "Bruno", added = 10),
            base.copy(id = "c", title = "Luna", artist = "Ana", added = 1),
        )

    @Test
    fun allSortsSurvivePreferenceRoundTrip() {
        val expected =
            mapOf(SongField.TITLE to "acb", SongField.ARTIST to "cba", SongField.ADDED to "cab")
        for ((field, ids) in expected) {
            for (descending in listOf(false, true)) {
                val sort = HomeSort(field, descending)
                val stored = HomeSort.decode(sort.encode())
                assertEquals(sort, stored)
                assertEquals(
                    if (descending) ids.reversed() else ids,
                    stored.sorted(rows).joinToString("") { it.id },
                )
            }
        }
        assertEquals(HomeSort(), HomeSort.decode(null))
        assertEquals(HomeSort(), HomeSort.decode("INVALID"))
        assertEquals("b", HomeSort(SongField.ADDED).sorted(rows).first().id)
    }
}
