package com.sonora.player

import com.sonora.player.data.Song
import com.sonora.player.domain.Entry
import com.sonora.player.player.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class QueueLayoutTest {
    private val rows = List(925) { Entry("song" + (it % 7), "Inicio", it, it in 4..5, "key$it") }

    @Test
    fun stableTimelineAndManualPriorityAcrossLargeShuffles() {
        val original = QueueLayout(rows)
        repeat(50) { seed ->
            val mixed = original.toggle(3, true, Random(seed))
            assertSame(original.sources, mixed.sources)
            assertEquals(rows.take(6), mixed.entries.take(6))
            assertNotEquals(rows[6], mixed.entries[6])
            assertEquals(rows.size, mixed.entries.map { it.key }.toSet().size)
            mixed.entries.forEachIndexed { i, item ->
                assertEquals(i, mixed.logicalIndex(item.key))
                assertEquals(item, rows[mixed.sourceIndex(i)])
            }
            val restored = mixed.toggle(3, false)
            assertEquals(rows, restored.entries)
            assertNull(restored.permutation)
            val advanced = mixed.toggle(19, false)
            assertEquals(mixed.entries.take(20), advanced.entries.take(20))
            assertEquals(mixed.entries.drop(20).sortedBy { it.order }, advanced.entries.drop(20))
            assertEquals(mixed.sourceIndex(19), advanced.sourceIndex(19))
        }
    }

    @Test
    fun insertingASearchResultBeforeTheCurrentTrackPreservesShuffledOrder() {
        val original = QueueLayout(rows.take(8))
        val mixed = original.toggle(1, true, Random(7))
        val entry = Entry("buscada", "Búsqueda", rows[1].order, key = "buscada-key")
        val (entries, sources) =
            insertPreservingQueueOrder(mixed.entries, mixed.sources, 1, entry)
        assertEquals(mixed.entries.take(1) + entry + mixed.entries.drop(1), entries)
        assertEquals(mixed.sources.take(1) + entry.key + mixed.sources.drop(1), sources)
        val inserted = QueueLayout(entries, sources)
        assertEquals(1, inserted.logicalIndex(entry.key))
        inserted.entries.forEachIndexed { row, item ->
            assertEquals(item.key, inserted.sources[inserted.sourceIndex(row)])
        }
    }

    @Test
    fun invalidOrEmptyRangesLeaveTheQueueAlone() {
        val queue = QueueLayout(rows)
        for (i in listOf(-1, 923, 924, 925)) assertSame(queue, queue.toggle(i, true))
        assertEquals(-1, queue.logicalIndex("gone"))
    }

    @Test
    fun duplicateSavedKeysGetUniqueIdentities() {
        val duplicate = rows.first()
        val restored =
            decode(SessionState(entries = listOf(duplicate, duplicate), index = 1).encode())
        assertEquals(2, restored.entries.map { it.key }.distinct().size)
        assertEquals(duplicate.song, restored.current?.song)
    }

    @Test
    fun currentItemSurvivesAnEmptyCatalogButNeverLeaksToTheNextRow() {
        val track =
            Song(
                "song0",
                "uri",
                "primary",
                1,
                1,
                "Sol",
                "Ana",
                "Día",
                "Music/",
                "Sol.mp3",
                50000,
                200,
                1,
            )
        val state = SessionState(rows, index = 0, playing = true, activeSong = track)
        assertEquals(track, state.nowPlaying(emptyMap()))
        assertEquals(track, state.copy(playing = false).nowPlaying(emptyMap()))
        assertEquals(track, state.copy(index = -1).nowPlaying(emptyMap()))
        val updated = track.copy(title = "Luna")
        assertEquals(updated, state.nowPlaying(mapOf(track.id to updated)))
        assertNull(state.copy(index = 1).nowPlaying(emptyMap()))
        assertNull(decode(state.encode()).nowPlaying(emptyMap()))
    }
}
