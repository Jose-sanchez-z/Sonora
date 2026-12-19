package com.sonora.player.domain

import org.junit.Assert.*
import org.junit.Test

class MusicTest {
    private val queue =
        listOf(
            Entry("a", "mix", 0),
            Entry("a", "mix", 1, true),
            Entry("b", "mix", 2),
            Entry("c", "mix", 3),
        )

    @Test
    fun repeatedSongHasDistinctEntries() {
        assertNotEquals(queue[0].key, queue[1].key)
        assertEquals(2, queue.priorityEnd(0))
    }

    @Test
    fun movingFromSourcePromotesEntryWithoutChangingCurrentKey() {
        val changed = queue.reordered(0, 3, 1)
        assertSame(queue[0], changed[0])
        assertEquals(queue[3].key, changed[1].key)
        assertEquals(3, changed.priorityEnd(0))
        assertSame(queue, queue.reordered(0, 2, 0))
    }

    @Test
    fun movingBackToAutomaticSection() {
        val changed = queue.reordered(0, 1, 3)
        assertEquals(1, changed.priorityEnd(0))
        assertFalse(changed[3].manual)
    }

    @Test
    fun invalidDestinationsIgnored() {
        assertSame(queue, queue.reordered(0, 4, 2))
        assertSame(queue, queue.reordered(0, 0, 1))
    }

    @Test
    fun lrcSupportsRepeatedAndFractionalTimestamps() {
        val lines = parseLyrics("[offset:100]\n[00:02.2][00:01.23]Sol\n[00:01.101]Luz")
        assertEquals(listOf(1001L, 1130L, 2100L), lines.map { it.ms })
        assertEquals(lines, parseLyrics(lines.joinToString("\n") { it.lrc() }))
    }

    @Test
    fun plainLyricsStayUntimed() {
        assertEquals(listOf(Line(-1, "Uno"), Line(-1, "Dos")), parseLyrics("Uno\nDos"))
    }

    @Test
    fun nameValidationDoesNotChangeExtensions() {
        for (name in
            listOf(
                "abc",
                "../Canción.mp3",
                ".oculto.mp3",
                "a.flac",
                "a/b.mp3",
                "a:b.mp3",
                "a\n.mp3",
            )) assertThrows(IllegalArgumentException::class.java) { fileName("audio.mp3", name) }
        assertEquals("Mi canción.MP3", fileName("audio.mp3", "Mi canción.MP3"))
    }

    @Test
    fun exclusionsWinAndMatchWholeSegments() {
        assertFalse(matchesFolder("Music/WhatsApp/Voice", "Music", "WhatsApp"))
        assertTrue(matchesFolder("Music/WhatsApp2", "Music;DCIM", "WhatsApp"))
        assertFalse(matchesFolder("Music2", "Music", ""))
    }
}
