package com.sonora.player.domain

import org.junit.Assert.*
import org.junit.Test

class OrganizerTest {
    @Test
    fun mixedLinesSurvive() {
        val raw = "Intro\n[00:02.45]Sol\nLuna\n[00:03.780]Mar\nFin"
        val lines = parseLyrics(raw)
        assertEquals(listOf(-1L, 2450L, -1L, 3780L, -1L), lines.map { it.ms })
        assertEquals(lines, parseLyrics(lines.joinToString("\n") { it.lrc() }))
        assertEquals("[00:02.45]Sol", lines[1].lrc(true))
    }

    @Test
    fun namesAndTemplates() {
        val p =
            Organizer()
                .propose(
                    "Ana_-_Luna (Official Video) [MP3] 320kbps.mp3",
                    "Luna [Lyrics]",
                    "Ana",
                    "Disco HD",
                )
        assertEquals(Proposal("Ana - Luna.mp3", "Luna", "Ana", "Disco", false), p)
        assertEquals(
            "Luna - Ana.flac",
            Organizer(Template.TITLE).propose("Ana - Luna.flac", "", "", "").name,
        )
        assertEquals(
            "Ana - Disco - Luna.mp3",
            Organizer(Template.ALBUM, "Demo").propose("Ana - Luna [Demo].mp3", "", "", "Disco").name,
        )
    }

    @Test
    fun uncertain() {
        for (name in listOf("Luna.mp3", "Ana - Luna - Sol.mp3", "Ana - Sol.mp3")) assertTrue(
            Organizer().propose(name, "Luna", "Ana", "").ambiguous
        )
    }

    @Test
    fun collisions() {
        val a = NameTarget("1", "music", "a.mp3", "Sol.mp3")
        val b = NameTarget("2", "music", "b.mp3", "sol.MP3")
        assertEquals(setOf("1", "2"), nameConflicts(listOf(a, b)))
        assertEquals(
            setOf("1", "2"),
            nameConflicts(listOf(a, b.copy(current = "sol.mp3", proposed = "y.mp3"))),
        )
        assertTrue(nameConflicts(listOf(a, b.copy(directory = "other"))).isEmpty())
    }
}
