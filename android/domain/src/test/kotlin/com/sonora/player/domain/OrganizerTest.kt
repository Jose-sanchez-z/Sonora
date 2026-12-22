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

    @Test
    fun artistInDownloadedTitleIsNotRepeated() {
        val artist = "Adolescent's Orquesta"
        val input = "Adolescent_s Orquesta - Virgen (Letra Oficial)(M4A_128K).m4a"
        val p = Organizer().propose(input, "$artist - Virgen (Letra Oficial)", artist, artist)
        assertEquals("Virgen", p.title)
        assertEquals("$artist - Virgen.m4a", p.name)
        assertEquals(
            "Virgen - $artist.m4a",
            Organizer(Template.TITLE)
                .propose(input, "Virgen – Adolescent’s Orquesta", artist, "")
                .name,
        )
        assertEquals(
            "Ana - Sol.mp3",
            Organizer().propose("clip.mp3", "Ana - Ana - Sol", "Ana", "").name,
        )
        assertEquals(
            "Ana - Ana María.mp3",
            Organizer().propose("clip.mp3", "Ana María", "Ana", "").name,
        )
    }

    @Test
    fun proposalsAreUsableWithoutDamagingTags() {
        val input = "Afuera - Caifanes __ Letra(M4A_128K).m4a"
        val p = Organizer().propose(input, "Afuera - Caifanes // Letra", "TraduccionesVHS", "")
        assertEquals("Afuera - Caifanes", p.title)
        assertTrue(p.ambiguous)
        assertEquals(p.name, fileName(input, p.name))
        val title = "¿Vienes? / Esta noche: " + "🎶".repeat(80)
        val long = Organizer().propose("music.mp3", title, "AC/DC", "")
        assertEquals(title, long.title)
        assertEquals("AC/DC", long.artist)
        assertEquals(long.name, fileName("music.mp3", long.name))
        assertFalse(long.name.contains('\uFFFD'))
        assertTrue(long.name.endsWith(".mp3"))
    }

    @Test
    fun resolveOnlyRealConflictsInTheSameFolder() {
        val names =
            NameReservations(
                listOf(
                    NameTarget("1", "Music/", "a.mp3", "Sol.mp3"),
                    NameTarget("2", "Music/", "SOL.MP3", "SOL.MP3"),
                    NameTarget("3", "Music/", "b.mp3", "Sol (2).mp3"),
                    NameTarget("4", "Other/", "Sol (3).mp3", "Sol (3).mp3"),
                )
            )
        assertTrue(names.taken("1", "music/", "Sol.mp3"))
        assertFalse(names.taken("1", "Music/", "a.mp3"))
        assertEquals("Sol (3).mp3", names.alternative("1", "Music/", "Sol.mp3"))
    }
}
