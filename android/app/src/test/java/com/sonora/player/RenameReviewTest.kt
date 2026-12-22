package com.sonora.player

import com.sonora.player.data.*
import com.sonora.player.domain.Proposal
import org.junit.Assert.*
import org.junit.Test

class RenameReviewTest {
    private val plan =
        (1..70).associate { i ->
            Song(
                "$i",
                "uri$i",
                "primary",
                i.toLong(),
                1,
                "Sol $i",
                "Ana",
                "",
                "Music/",
                "$i.mp3",
                90000,
                100,
                1,
            ) to Proposal("Ana - Sol $i.mp3", "Sol $i", "Ana", "", false)
        }

    @Test
    fun noAutomaticSelectionEvenForSeventyConfidentSuggestions() {
        val approved = mutableMapOf<Song, Proposal>()
        fun selected() = RenameReview(plan, approved).chosen
        assertTrue(selected().isEmpty())
        val first = plan.keys.first()
        val last = plan.keys.last()
        approved[first] = plan.getValue(first)
        assertEquals(setOf(first), selected().keys)
        approved[last] = plan.getValue(last)
        assertEquals(setOf(first, last), selected().keys)
        approved.remove(first)
        assertEquals(setOf(last), selected().keys)
        approved.clear()
        assertTrue(selected().isEmpty())
    }

    @Test
    fun approvalCannotTransferToChangedContentOrAnOccupiedName() {
        val song = plan.keys.first()
        val p = plan.getValue(song)
        val approved = mapOf(song to p)
        assertTrue(RenameReview(mapOf(song.copy(generation = 2) to p), approved).chosen.isEmpty())
        assertTrue(RenameReview(mapOf(song to p.copy(title = "Otra")), approved).chosen.isEmpty())
        val other = plan.keys.last().copy(name = p.name.uppercase())
        val occupied = RenameReview(plan + (other to p), approved)
        assertTrue(occupied.conflict(song, p))
        assertTrue(occupied.chosen.isEmpty())
        val manual = p.copy(ambiguous = true)
        val updated = plan + (song to manual)
        assertEquals(setOf(song), RenameReview(updated, mapOf(song to manual)).chosen.keys)
    }
}
