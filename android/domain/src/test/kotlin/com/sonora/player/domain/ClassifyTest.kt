package com.sonora.player.domain

import org.junit.Assert.*
import org.junit.Test

class ClassifyTest {
    @Test
    fun etiquetasPorDefectoIncluyenTodasLasCategoriasPedidas() {
        assertEquals(
            listOf(
                "Vallenato",
                "Reguetón",
                "Salsa",
                "Merengue",
                "Bachata",
                "Cumbia",
                "Champeta",
                "Popular",
                "Ranchera",
                "Llanera",
                "Pop",
                "Rock",
                "Balada",
                "Rap / Hip hop",
                "Trap",
                "Dancehall",
                "Electrónica",
                "Cristiana",
                "Clásica",
            ),
            DEFAULT_CLASSIFY_TAGS,
        )
        assertEquals(19, defaultClassifyTags().size)
    }

    @Test
    fun agregarYRenombrarEvitaDuplicadosIgnorandoMayusculasYTildes() {
        val tags = defaultClassifyTags()
        assertNull(addClassifyTag(tags, "vallenato"))
        assertNull(addClassifyTag(tags, "  ELECTRONICA "))
        assertNull(addClassifyTag(tags, "  "))
        val added = addClassifyTag(tags, "  Reggae   clásico ")!!
        assertEquals("Reggae clásico", added.last().name)
        assertNull(addClassifyTag(added, "reggae clasico"))

        val renamed = renameClassifyTag(added, "Rock", "Rock en español")!!
        assertEquals("Rock en español", renamed.first { it.name.startsWith("Rock") }.name)
        assertNull(renameClassifyTag(renamed, "Pop", "rock en espanol"))
        assertNull(renameClassifyTag(renamed, "No existe", "Otra"))
    }

    @Test
    fun ocultarYOrdenarPorUsoPriorizaLasMasUsadas() {
        var tags = defaultClassifyTags()
        tags = markClassifyTagsUsed(tags, listOf("Rock", "Rock", "Cumbia"))
        tags = markClassifyTagsUsed(tags, listOf("rock"))
        assertEquals(2, tags.first { it.name == "Rock" }.uses)
        assertEquals(1, tags.first { it.name == "Cumbia" }.uses)
        val visible = visibleClassifyTags(tags)
        assertEquals(listOf("Rock", "Cumbia", "Vallenato"), visible.take(3).map { it.name })

        tags = toggleClassifyTagHidden(tags, "Rock")
        assertTrue(tags.first { it.name == "Rock" }.hidden)
        assertFalse(visibleClassifyTags(tags).any { it.name == "Rock" })
        assertEquals("Rock", orderedClassifyTags(tags).last().name)
        tags = toggleClassifyTagHidden(tags, "rock")
        assertTrue(visibleClassifyTags(tags).any { it.name == "Rock" })
    }
}
