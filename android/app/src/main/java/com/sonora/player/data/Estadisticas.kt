package com.sonora.player.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

data class ResumenMensual(
    val tituloMes: String,
    val tiempoMs: Long,
    val cancionesDistintas: Int,
    val topCancion: Song?,
    val topArtista: String?,
    val topAlbum: String?,
    val topGenero: String?,
)

fun rangoHaceUnAno(
    hoy: LocalDate = LocalDate.now(),
    margenDias: Long = 7,
    zona: ZoneId = ZoneId.systemDefault(),
): Pair<Long, Long> {
    val centro = hoy.minusYears(1)
    val inicio = centro.minusDays(margenDias).atStartOfDay(zona).toInstant().toEpochMilli()
    val fin = centro.plusDays(margenDias + 1).atStartOfDay(zona).toInstant().toEpochMilli() - 1L
    return inicio to fin
}

fun cancionesDeRecuerdos(
    historial: List<Listen>,
    disponibles: List<Song>,
    limite: Int = 10,
): List<Song> {
    val porId = disponibles.associateBy { it.id }
    return historial
        .filter { it.ms > 0L && it.song in porId }
        .groupBy { it.song }
        .entries
        .sortedByDescending { (_, registros) -> registros.sumOf { it.ms } }
        .take(limite)
        .mapNotNull { porId[it.key] }
}

fun rangoMes(mes: YearMonth, zona: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
    val inicio = mes.atDay(1).atStartOfDay(zona).toInstant().toEpochMilli()
    val fin = mes.plusMonths(1).atDay(1).atStartOfDay(zona).toInstant().toEpochMilli() - 1L
    return inicio to fin
}

fun calcularResumenMensual(
    mes: YearMonth,
    historial: List<Listen>,
    canciones: Map<String, Song>,
): ResumenMensual {
    val nombreMes =
        mes.month.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es")).replaceFirstChar {
            it.titlecase(Locale.forLanguageTag("es"))
        }
    val titulo = "$nombreMes ${mes.year}"
    val validos = historial.filter { it.ms > 0L }
    val tiempoMs = validos.sumOf { it.ms }
    val distintas = validos.map { it.song }.distinct().size

    fun mejorPor(selector: (Song) -> String?): String? =
        validos
            .groupBy { canciones[it.song]?.let(selector)?.ifBlank { null } }
            .filterKeys { it != null }
            .maxByOrNull { (_, registros) -> registros.sumOf { it.ms } }
            ?.key

    val topId =
        validos
            .filter { it.song in canciones }
            .groupBy { it.song }
            .maxByOrNull { (_, registros) -> registros.sumOf { it.ms } }
            ?.key

    return ResumenMensual(
        tituloMes = titulo,
        tiempoMs = tiempoMs,
        cancionesDistintas = distintas,
        topCancion = topId?.let(canciones::get),
        topArtista = mejorPor { it.artist },
        topAlbum = mejorPor { it.album },
        topGenero = mejorPor { it.genre },
    )
}

data class Logro(
    val titulo: String,
    val detalle: String,
    val actual: Int,
    val meta: Int,
) {
    val logrado: Boolean
        get() = actual >= meta
}

fun rachaMaximaDias(historial: List<Listen>, zona: ZoneId = ZoneId.systemDefault()): Int {
    val dias =
        historial
            .filter { it.ms > 0L }
            .map { Instant.ofEpochMilli(it.time).atZone(zona).toLocalDate() }
            .distinct()
            .sorted()
    if (dias.isEmpty()) return 0
    var maxima = 1
    var actual = 1
    for (i in 1 until dias.size) {
        if (dias[i] == dias[i - 1].plusDays(1)) {
            actual++
            if (actual > maxima) maxima = actual
        } else {
            actual = 1
        }
    }
    return maxima
}

fun rachaActualDias(
    historial: List<Listen>,
    hoy: LocalDate = LocalDate.now(),
    zona: ZoneId = ZoneId.systemDefault(),
): Int {
    val dias =
        historial
            .filter { it.ms > 0L }
            .map { Instant.ofEpochMilli(it.time).atZone(zona).toLocalDate() }
            .toSet()
    var cursor =
        when {
            hoy in dias -> hoy
            hoy.minusDays(1) in dias -> hoy.minusDays(1)
            else -> return 0
        }
    var conteo = 0
    while (cursor in dias) {
        conteo++
        cursor = cursor.minusDays(1)
    }
    return conteo
}

fun calcularLogros(
    personas: Collection<Personal>,
    historial: List<Listen>,
    zona: ZoneId = ZoneId.systemDefault(),
): List<Logro> {
    val reproducciones = personas.sumOf { it.plays }
    val favoritas = personas.count { it.favorite }
    val horas = (personas.sumOf { it.listened } / 3_600_000L).toInt()
    val racha = rachaMaximaDias(historial, zona)
    return listOf(
        Logro("Primera escucha", "Reproduce 1 canción", reproducciones, 1),
        Logro("En ritmo", "100 reproducciones totales", reproducciones, 100),
        Logro("Incansable", "500 reproducciones totales", reproducciones, 500),
        Logro("Constancia", "3 días seguidos escuchando", racha, 3),
        Logro("Semana musical", "7 días seguidos escuchando", racha, 7),
        Logro("Hábito de oro", "30 días seguidos escuchando", racha, 30),
        Logro("Coleccionista", "10 canciones favoritas", favoritas, 10),
        Logro("Melómano", "10 horas de escucha", horas, 10),
    )
}
