package com.sonora.player

import com.sonora.player.data.*
import com.sonora.player.domain.*
import org.junit.Assert.*
import org.junit.Test

class ClassifyTest {
    @Test
    fun serializaEtiquetasYUsaPorDefectoSiNoHayDatosValidos() {
        assertEquals(DEFAULT_CLASSIFY_TAGS, decodeClassifyTags(null).map { it.name })
        assertEquals(DEFAULT_CLASSIFY_TAGS, decodeClassifyTags("no es json").map { it.name })
        assertEquals(DEFAULT_CLASSIFY_TAGS, decodeClassifyTags("[]").map { it.name })

        val tags =
            listOf(
                ClassifyTag("Rock", hidden = true, uses = 4),
                ClassifyTag("Reguetón", uses = 2),
            )
        val restored = decodeClassifyTags(encodeClassifyTags(tags))
        assertEquals(tags, restored)
        val duplicates = decodeClassifyTags("""[{"name":"Vallenato"},{"name":"vallenato"}]""")
        assertEquals(listOf("Vallenato"), duplicates.map { it.name })
    }

    @Test
    fun creaPlaylistSoloAlAsignarYReutilizaSinDuplicarCancionesNiListas() {
        val existing = playlist("Regueton", listOf("otra"))
        val changes =
            classifyPlaylistChanges(
                playlists = listOf(existing),
                songId = "s1",
                tagNames = listOf("Reguetón", "Vallenato", "Vallenato"),
            )
        assertEquals(2, changes.size)
        assertEquals("Regueton", changes[0].name)
        assertEquals(listOf("otra", "s1"), changes[0].ids())
        assertEquals("Vallenato", changes[1].name)
        assertEquals(listOf("s1"), changes[1].ids())

        val again =
            classifyPlaylistChanges(
                playlists = listOf(changes[0], changes[1]),
                songId = "s1",
                tagNames = listOf("REGUETON", "vallenato"),
            )
        assertTrue(again.isEmpty())

        val addedSecond =
            classifyPlaylistChanges(
                playlists = listOf(changes[0], changes[1]),
                songId = "s2",
                tagNames = listOf("Vallenato"),
            )
        assertEquals(1, addedSecond.size)
        assertEquals(listOf("s1", "s2"), addedSecond.single().ids())
        assertTrue(classifyPlaylistChanges(emptyList(), "s1", emptyList()).isEmpty())
        assertTrue(classifyPlaylistChanges(emptyList(), "", listOf("Rock")).isEmpty())
    }
}
