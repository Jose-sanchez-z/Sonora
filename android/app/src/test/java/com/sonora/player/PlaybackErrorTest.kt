package com.sonora.player

import androidx.media3.common.PlaybackException
import com.sonora.player.player.PlaybackService
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackErrorTest {
    @Test
    fun omitePistaConErrorSiHaySiguienteYDentroDelLimite() {
        assertTrue(
            PlaybackService.debeSaltarTrasError(
                codigoError = PlaybackException.ERROR_CODE_DECODING_FAILED,
                haySiguiente = true,
                erroresSeguidos = 1,
            )
        )
        assertTrue(
            PlaybackService.debeSaltarTrasError(
                codigoError = PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                haySiguiente = true,
                erroresSeguidos = 3,
            )
        )
    }

    @Test
    fun noOmiteSiNoHaySiguienteOSiSeSuperaElLimite() {
        assertFalse(
            PlaybackService.debeSaltarTrasError(
                codigoError = PlaybackException.ERROR_CODE_DECODING_FAILED,
                haySiguiente = false,
                erroresSeguidos = 1,
            )
        )
        assertFalse(
            PlaybackService.debeSaltarTrasError(
                codigoError = PlaybackException.ERROR_CODE_DECODING_FAILED,
                haySiguiente = true,
                erroresSeguidos = 4,
            )
        )
    }

    @Test
    fun noOmiteSiFaltaElPermisoDeLectura() {
        assertFalse(
            PlaybackService.debeSaltarTrasError(
                codigoError = PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
                haySiguiente = true,
                erroresSeguidos = 1,
            )
        )
    }

    @Test
    fun mensajesDistinguenPermisoFormatoYAcceso() {
        val sinPermiso =
            PlaybackService.mensajeErrorReproduccion(
                "Canción",
                PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
                PlaybackException.getErrorCodeName(
                    PlaybackException.ERROR_CODE_IO_NO_PERMISSION
                ),
            )
        val formato =
            PlaybackService.mensajeErrorReproduccion(
                "Canción",
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                PlaybackException.getErrorCodeName(
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
                ),
            )
        val acceso =
            PlaybackService.mensajeErrorReproduccion(
                "Canción",
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                PlaybackException.getErrorCodeName(
                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                ),
            )
        assertTrue(sinPermiso.contains("Sin permiso"))
        assertTrue(sinPermiso.contains("ERROR_CODE_IO_NO_PERMISSION"))
        assertTrue(formato.contains("formato no es compatible"))
        assertTrue(formato.contains("ERROR_CODE_DECODING_FORMAT_UNSUPPORTED"))
        assertTrue(acceso.contains("Comprueba el acceso al archivo"))
        assertTrue(acceso.contains("ERROR_CODE_IO_UNSPECIFIED"))
        assertTrue(acceso.contains("Canción"))
        val omitida = PlaybackService.mensajePistaOmitida("Canción", "ERROR_CODE_DECODING_FAILED")
        assertTrue(omitida.contains("Se pasa a la siguiente"))
        assertTrue(omitida.contains("ERROR_CODE_DECODING_FAILED"))
    }

    @Test
    fun trazaIncluyeExcepcionCausaYLineasDePila() {
        val causa = IllegalArgumentException("valor invalido")
        val error = IllegalStateException("fallo de prueba", causa)
        val traza = PlaybackService.formatearTraza(error)
        assertTrue(traza.contains("java.lang.IllegalStateException: fallo de prueba"))
        assertTrue(traza.contains("Causado por: java.lang.IllegalArgumentException: valor invalido"))
        assertTrue(traza.contains("PlaybackErrorTest.trazaIncluyeExcepcionCausaYLineasDePila"))
        assertTrue(traza.contains("    at "))
    }
}
