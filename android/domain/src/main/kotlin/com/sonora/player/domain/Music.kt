package com.sonora.player.domain

import java.util.UUID
import kotlin.math.abs

data class Entry(
    val song: String,
    val source: String,
    val order: Int,
    val manual: Boolean = false,
    val key: String = UUID.randomUUID().toString(),
)

fun List<Entry>.reordered(active: Int, from: Int, to: Int): List<Entry> {
    if (from !in indices || to !in indices || minOf(from, to) <= active || from == to) return this
    val result = toMutableList()
    val moved = result.removeAt(from)
    result.add(to, moved.copy(manual = this[to].manual))
    return result
}

fun List<Entry>.priorityEnd(active: Int): Int =
    (active + 1 until size).firstOrNull { !this[it].manual } ?: size

data class Line(val ms: Long, val text: String)

private val timestamp = Regex("""\[(\d+):(\d{2})(?:[.:](\d{1,3}))?]""")
private val offset = Regex("""\[offset:([+-]?\d+)]""", RegexOption.IGNORE_CASE)

fun parseLyrics(raw: String): List<Line> {
    val shift = offset.find(raw)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    val lines =
        raw.lineSequence()
            .flatMap { line ->
                val words = timestamp.replace(line, "").trim()
                if (!timestamp.containsMatchIn(line)) {
                    return@flatMap if (words.isEmpty() || offset.matches(words)) emptySequence()
                    else sequenceOf(Line(-1, words))
                }
                timestamp.findAll(line).mapNotNull {
                    val (m, s, f) = it.destructured
                    val minutes = m.toIntOrNull() ?: return@mapNotNull null
                    Line(
                        (minutes * 60000L + s.toInt() * 1000 + f.padEnd(3, '0').toInt() - shift)
                            .coerceAtLeast(0),
                        words,
                    )
                }
            }
            .toList()
    return if (lines.any { it.ms < 0 }) lines else lines.sortedBy(Line::ms)
}

fun Long.clock(): String = "%d:%02d".format(java.util.Locale.ROOT, this / 60000, this / 1000 % 60)

fun Line.lrc(hundredths: Boolean = false) =
    if (ms < 0) text
    else
        "[${ms.clock().padStart(5,'0')}.${(ms % 1000).toString().padStart(3,'0').take(if (hundredths) 2 else 3)}]$text"

fun fileName(original: String, proposed: String): String {
    val name = proposed.trim()
    require(
        name.isNotBlank() &&
            !name.startsWith('.') &&
            name.toByteArray().size <= 255 &&
            name.none { it in "/\\:*?\"<>|" || it.isISOControl() }
    ) {
        "Nombre de archivo inválido"
    }
    require(name.substringAfterLast('.', "").equals(original.substringAfterLast('.', ""), true)) {
        "Conserva la extensión original"
    }
    return name
}

fun matchesFolder(path: String, included: String, excluded: String): Boolean {
    fun rules(s: String) = s.split(';').map { it.trim().trim('/') }.filter { it.isNotEmpty() }
    fun match(rule: String) = ("/" + path.trim('/') + "/").contains("/$rule/", true)
    return (rules(included).isEmpty() || rules(included).any(::match)) &&
        rules(excluded).none(::match)
}

fun trackMatches(name: String, duration: Long, target: String, targetMs: Long) =
    name.isNotBlank() && name.equals(target, true) && abs(duration - targetMs) < 2000

val presets =
    linkedMapOf(
        "Flat" to listOf(0, 0, 0, 0, 0),
        "Vallenato" to listOf(3, 1, 2, 4, 3),
        "Reggaetón" to listOf(6, 3, -2, 2, 4),
        "Rock" to listOf(5, 2, -2, 3, 5),
        "Pop" to listOf(1, 3, 4, 2, 1),
        "Salsa" to listOf(3, 2, 0, 4, 5),
        "Bachata" to listOf(2, 1, 2, 3, 4),
        "Electrónica" to listOf(5, 2, 0, 2, 5),
        "Hip Hop" to listOf(6, 4, 1, 2, 2),
        "Acústico" to listOf(2, 1, 2, 2, 3),
        "Vocal" to listOf(-2, 1, 5, 4, 0),
        "Graves intensos" to listOf(7, 4, 0, 0, 0),
    )
