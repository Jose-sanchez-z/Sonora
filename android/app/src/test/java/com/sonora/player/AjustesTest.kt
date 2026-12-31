package com.sonora.player

import com.sonora.player.ui.CategoriaAjuste
import com.sonora.player.ui.IndiceBuscadorAjustes
import com.sonora.player.ui.resumenCategoria
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AjustesTest {
    @Test
    fun buscadorEncuentraAjustesPorTituloYPalabraClave() {
        val porEq = IndiceBuscadorAjustes.buscar("eq")
        assertTrue(porEq.any { it.categoria == CategoriaAjuste.SONIDO })

        val porCrossfade = IndiceBuscadorAjustes.buscar("crossfade")
        assertTrue(porCrossfade.any { it.categoria == CategoriaAjuste.REPRODUCCION })

        val porBackup = IndiceBuscadorAjustes.buscar("backup")
        assertTrue(porBackup.any { it.categoria == CategoriaAjuste.RESPALDO })

        assertTrue(IndiceBuscadorAjustes.buscar("   ").isEmpty())
    }

    @Test
    fun resumenesReflejanElEstadoActualDeLasPreferencias() {
        val prefs =
            mapOf(
                "theme" to "crimson",
                "speed" to "1.5",
                "fade" to "4",
                "skipSilence" to "true",
                "preset" to "Bass Boost",
                "gain" to "Pista",
                "minimum" to "45",
                "backupTree" to "content://backup",
                "backupDays" to "3",
            )
        assertEquals(
            "Rojo Carmesí",
            resumenCategoria(CategoriaAjuste.APARIENCIA, prefs, 120),
        )
        assertEquals(
            "1.5x · Crossfade 4 s · Saltar silencios",
            resumenCategoria(CategoriaAjuste.REPRODUCCION, prefs, 120),
        )
        assertEquals(
            "Audífonos · Bass Boost · ReplayGain: Pista",
            resumenCategoria(CategoriaAjuste.SONIDO, prefs, 120, "audifonos"),
        )
        assertEquals(
            "120 pistas · Mín. 45 s",
            resumenCategoria(CategoriaAjuste.BIBLIOTECA, prefs, 120),
        )
        assertEquals(
            "Cada 3 días",
            resumenCategoria(CategoriaAjuste.RESPALDO, prefs, 120),
        )
        assertEquals(
            "Sonora 2.0.0 · Sin conexión",
            resumenCategoria(CategoriaAjuste.ACERCA_DE, prefs, 120),
        )
    }
}
