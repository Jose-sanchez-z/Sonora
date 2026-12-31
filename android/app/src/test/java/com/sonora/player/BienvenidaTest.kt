package com.sonora.player

import com.sonora.player.ui.CLAVE_BIENVENIDA_VISTA
import com.sonora.player.ui.PasoBienvenida
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BienvenidaTest {
    @Test
    fun bienvenidaTieneCuatroPasosEnOrden() {
        val pasos = PasoBienvenida.entries
        assertEquals(4, pasos.size)
        assertEquals(PasoBienvenida.PERMISO, pasos[0])
        assertEquals(PasoBienvenida.TEMA, pasos[1])
        assertEquals(PasoBienvenida.GESTOS, pasos[2])
        assertEquals(PasoBienvenida.ETIQUETAS, pasos[3])
        assertTrue(CLAVE_BIENVENIDA_VISTA.isNotBlank())
        assertTrue(pasos.all { it.titulo.isNotBlank() && it.descripcion.isNotBlank() })
    }
}
