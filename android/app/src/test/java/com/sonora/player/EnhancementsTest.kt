package com.sonora.player

import com.sonora.player.data.*
import org.junit.Assert.*
import org.junit.Test

class EnhancementsTest {
    @Test
    fun rankingIncludesBothEdges() {
        val rows =
            listOf(null, 13000L, 8000L, 12000L, 10001L).map {
                LyricsResult("A", "B", "", it, false, "C")
            }
        val ranked = Lrclib.ranked(rows, 10000)
        assertEquals(listOf(10001L, 8000L, 12000L, 13000L, null), ranked.map { it.durationMs })
        assertEquals(3, ranked.count { it.matchesDuration(10000) })
    }

    @Test
    fun rotateOnlyGeneratedFiles() {
        val dates = (1..7).map { "Sonora-auto-2026-01-0$it-120000-000.json" }
        assertEquals(
            dates.take(2).toSet(),
            expiredBackups(
                dates.reversed() + listOf("Sonora.json", "Sonora-auto-manual.json", "otra.txt")
            ),
        )
    }

    @Test
    fun undoPreservesUnrelatedTagsAndChecksLaterEdits() {
        val row =
            RenameHistory(
                "batch",
                "1",
                1,
                "before.mp3",
                "after.mp3",
                "Antes",
                "Ahora",
                "Ana",
                "Mía",
                "Sol",
                "Luna",
            )
        val s =
            Song(
                "1",
                "uri",
                "volume",
                1,
                1,
                "Ahora",
                "Mía",
                "Luna",
                "Music/",
                "after.mp3",
                120000,
                123,
                1,
                "Rock",
            )
        assertEquals(
            s.copy(name = "before.mp3", title = "Antes", artist = "Ana", album = "Sol"),
            row.reverse(s).after,
        )
        assertThrows(IllegalArgumentException::class.java) { row.reverse(s.copy(title = "Otro")) }
    }
}
