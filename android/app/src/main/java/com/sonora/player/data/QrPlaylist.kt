package com.sonora.player.data

import com.sonora.player.domain.normalizeSearch
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

const val MAX_BYTES_QR_PLAYLIST = 1800
private const val VERSION_QR_PLAYLIST = 1
private const val MAX_CARACTERES_QR = 120
private const val MAX_CANCIONES_QR = 500
private const val MAX_LONGITUD_QR = 8_000

data class CancionQr(
    val titulo: String,
    val artista: String,
    val duracionMs: Long,
)

data class PlaylistQrCompartida(
    val titulo: String,
    val canciones: List<CancionQr>,
)

data class FragmentoPlaylistQr(
    val titulo: String,
    val indice: Int,
    val total: Int,
    val canciones: List<CancionQr>,
)

data class ResultadoPlaylistQr(
    val titulo: String,
    val disponibles: List<Song>,
    val faltantes: List<CancionQr>,
)

private fun String.campoQr(maximo: Int = MAX_CARACTERES_QR): String = trim().take(maximo)

fun Song.aCancionQr(): CancionQr =
    CancionQr(
        titulo = title.ifBlank { name }.campoQr(),
        artista = artist.campoQr(),
        duracionMs = duration.coerceAtLeast(0L),
    )

fun List<Song>.aCancionesQr(): List<CancionQr> = map { it.aCancionQr() }

/**
 * Divide la playlist en fragmentos que quepan en un QR. Cada fragmento es
 * autocontenido (título, índice, total y canciones) y solo incluye metadatos.
 */
fun crearFragmentosPlaylistQr(
    titulo: String,
    canciones: List<CancionQr>,
    maxBytes: Int = MAX_BYTES_QR_PLAYLIST,
): List<FragmentoPlaylistQr> {
    require(maxBytes > 0) { "El tamaño máximo del QR debe ser positivo" }
    val tituloLimpio = titulo.campoQr().ifBlank { "Playlist" }
    val filas =
        canciones.map { cancion ->
            CancionQr(
                titulo = cancion.titulo.campoQr().ifBlank { "Sin título" },
                artista = cancion.artista.campoQr(),
                duracionMs = cancion.duracionMs.coerceAtLeast(0L),
            )
        }
    if (filas.isEmpty()) return listOf(FragmentoPlaylistQr(tituloLimpio, 1, 1, emptyList()))

    // Se mide con índices y total de 4 dígitos para que el tamaño real nunca supere el límite.
    val grupos = mutableListOf<List<CancionQr>>()
    var actual = mutableListOf<CancionQr>()
    for (cancion in filas) {
        actual.add(cancion)
        val prueba = FragmentoPlaylistQr(tituloLimpio, 9999, 9999, actual)
        val tamano = codificarFragmentoQr(prueba).toByteArray(Charsets.UTF_8).size
        if (tamano > maxBytes && actual.size > 1) {
            actual.removeAt(actual.lastIndex)
            grupos += actual.toList()
            actual = mutableListOf(cancion)
        }
    }
    if (actual.isNotEmpty()) grupos += actual.toList()
    return grupos.mapIndexed { indice, grupo ->
        FragmentoPlaylistQr(
            titulo = tituloLimpio,
            indice = indice + 1,
            total = grupos.size,
            canciones = grupo,
        )
    }
}

fun codificarFragmentoQr(fragmento: FragmentoPlaylistQr): String {
    val canciones = JSONArray()
    fragmento.canciones.forEach { cancion ->
        canciones.put(
            JSONArray().put(cancion.titulo).put(cancion.artista).put(cancion.duracionMs)
        )
    }
    return JSONObject()
        .put("v", VERSION_QR_PLAYLIST)
        .put("t", fragmento.titulo)
        .put("i", fragmento.indice)
        .put("n", fragmento.total)
        .put("s", canciones)
        .toString()
}

fun decodificarFragmentoQr(raw: String): FragmentoPlaylistQr? {
    if (raw.length > MAX_LONGITUD_QR) return null
    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    if (json.optInt("v", 0) != VERSION_QR_PLAYLIST) return null
    val titulo = json.optString("t").campoQr().takeIf { it.isNotEmpty() } ?: return null
    val total = json.optInt("n", 0)
    val indice = json.optInt("i", 0)
    if (total !in 1..9999 || indice !in 1..total) return null
    val cancionesJson = json.optJSONArray("s") ?: return null
    if (cancionesJson.length() > MAX_CANCIONES_QR) return null
    val canciones = mutableListOf<CancionQr>()
    for (i in 0 until cancionesJson.length()) {
        val fila = cancionesJson.optJSONArray(i) ?: return null
        if (fila.length() < 3) return null
        val tituloCancion = fila.optString(0).campoQr()
        if (tituloCancion.isEmpty()) return null
        canciones +=
            CancionQr(
                titulo = tituloCancion,
                artista = fila.optString(1).campoQr(),
                duracionMs = fila.optLong(2).coerceAtLeast(0L),
            )
    }
    return FragmentoPlaylistQr(
        titulo = titulo,
        indice = indice,
        total = total,
        canciones = canciones,
    )
}

/** Devuelve la playlist completa solo si están todos los fragmentos y son coherentes. */
fun unirFragmentosQr(fragmentos: Collection<FragmentoPlaylistQr>): FragmentoPlaylistQr? {
    if (fragmentos.isEmpty()) return null
    val base = fragmentos.first()
    if (fragmentos.any { it.total != base.total || it.titulo != base.titulo }) return null
    val porIndice = fragmentos.associateBy { it.indice }
    if (porIndice.size != base.total || porIndice.keys != (1..base.total).toSet()) return null
    val canciones = mutableListOf<CancionQr>()
    for (indice in 1..base.total) canciones += porIndice.getValue(indice).canciones
    return FragmentoPlaylistQr(base.titulo, 1, 1, canciones)
}

fun coincideCancionQr(compartida: CancionQr, local: CancionQr): Boolean {
    if (compartida.titulo.isBlank() || local.titulo.isBlank()) return false
    if (normalizeSearch(compartida.titulo) != normalizeSearch(local.titulo)) return false
    val artistasCompatibles =
        compartida.artista.isBlank() ||
            local.artista.isBlank() ||
            normalizeSearch(compartida.artista) == normalizeSearch(local.artista)
    if (!artistasCompatibles) return false
    val duracionCompatible =
        compartida.duracionMs <= 0L ||
            local.duracionMs <= 0L ||
            abs(compartida.duracionMs - local.duracionMs) <= 2_000L
    return duracionCompatible
}

fun resultadoPlaylistQr(
    playlist: FragmentoPlaylistQr,
    cancionesDisponibles: List<Song>,
): ResultadoPlaylistQr {
    val locales = cancionesDisponibles.map { it to it.aCancionQr() }
    val disponibles = mutableListOf<Song>()
    val faltantes = mutableListOf<CancionQr>()
    for (compartida in playlist.canciones) {
        val encontrada = locales.firstOrNull { (_, local) -> coincideCancionQr(compartida, local) }
        if (encontrada != null) disponibles += encontrada.first else faltantes += compartida
    }
    return ResultadoPlaylistQr(playlist.titulo, disponibles, faltantes)
}
