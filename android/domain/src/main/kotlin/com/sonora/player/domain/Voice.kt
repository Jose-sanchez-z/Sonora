package com.sonora.player.domain

import java.text.Normalizer
import java.util.Locale
import kotlin.math.max

sealed interface VoiceCommand {
    data class Play(val query: String) : VoiceCommand

    data object Pause : VoiceCommand

    data object Resume : VoiceCommand

    data object Next : VoiceCommand

    data object Previous : VoiceCommand

    data object Shuffle : VoiceCommand

    data object Unknown : VoiceCommand
}

private val accents = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")
private val voiceStopwords =
    setOf(
        "el",
        "la",
        "los",
        "las",
        "un",
        "una",
        "unos",
        "unas",
        "de",
        "del",
        "al",
        "a",
        "y",
        "en",
        "por",
        "para",
        "que",
        "me",
        "mi",
        "mis",
        "canción",
        "cancion",
        "canciones",
        "tema",
        "temas",
        "musica",
        "música",
        "pista",
        "pistas",
        "sonora",
    )

fun normalizeVoiceText(value: String): String =
    Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(accents, "")
        .replace(separators, " ")
        .trim()

private fun words(value: String) =
    normalizeVoiceText(value).split(' ').filter { it.isNotBlank() }

private fun isShufflePhrase(value: String) = value in setOf(
    "aleatorio",
    "aleatoria",
    "modo aleatorio",
    "mezcla",
    "mezclar",
    "shuffle",
    "al azar",
)

private fun isNextPhrase(value: String) = value in setOf(
    "siguiente",
    "siguiente cancion",
    "otra cancion",
    "otra",
    "cambia de cancion",
    "cambiar cancion",
    "salta",
    "saltar",
    "next",
)

private fun isPreviousPhrase(value: String) = value in setOf(
    "anterior",
    "cancion anterior",
    "regresa",
    "regresar",
    "atras",
    "volver",
    "previous",
)

private fun isPausePhrase(value: String) = value in setOf(
    "pausa",
    "pausar",
    "detente",
    "detener",
    "deten la musica",
    "para",
    "parar",
    "stop",
    "silencio",
    "pausa la musica",
)

private fun isResumePhrase(value: String) = value in setOf(
    "reanuda",
    "reanudar",
    "continuar",
    "continua",
    "sigue",
    "seguir",
    "resume",
    "play",
)

fun parseVoiceCommand(raw: String): VoiceCommand {
    val text = normalizeVoiceText(raw)
    if (text.isBlank()) return VoiceCommand.Unknown
    when {
        isPausePhrase(text) -> return VoiceCommand.Pause
        isResumePhrase(text) -> return VoiceCommand.Resume
        isNextPhrase(text) -> return VoiceCommand.Next
        isPreviousPhrase(text) -> return VoiceCommand.Previous
        isShufflePhrase(text) -> return VoiceCommand.Shuffle
    }
    val prefixes =
        listOf(
            "quiero escuchar",
            "me gustaria escuchar",
            "me gustaria oir",
            "ponme",
            "pon",
            "reproduce",
            "reproducir",
            "toca",
            "tocar",
            "busca",
            "buscar",
            "escuchar",
            "oir",
            "play",
        )
    var query = text
    val prefix = prefixes.firstOrNull { query == it || query.startsWith("$it ") }
    if (prefix != null) {
        query = query.removePrefix(prefix).trim()
        if (query.isBlank()) return VoiceCommand.Resume
        when {
            isShufflePhrase(query) -> return VoiceCommand.Shuffle
            isPausePhrase(query) -> return VoiceCommand.Pause
            isResumePhrase(query) -> return VoiceCommand.Resume
            isNextPhrase(query) -> return VoiceCommand.Next
            isPreviousPhrase(query) -> return VoiceCommand.Previous
        }
    }
    if (query.isBlank()) return VoiceCommand.Unknown
    return VoiceCommand.Play(query)
}

fun voiceMatchScore(query: String, title: String, artist: String, album: String): Int {
    val normalizedQuery = normalizeVoiceText(query)
    if (normalizedQuery.isBlank()) return 0
    val queryWords = words(query)
    val significant = queryWords.filterNot { it in voiceStopwords }.ifEmpty { queryWords }
    if (significant.isEmpty()) return 0
    val titleNorm = normalizeVoiceText(title)
    val artistNorm = normalizeVoiceText(artist)
    val albumNorm = normalizeVoiceText(album)
    if (titleNorm.isBlank() && artistNorm.isBlank() && albumNorm.isBlank()) return 0

    val titleWords = words(title)
    val artistWords = words(artist)
    val albumWords = words(album)
    val allWords = titleWords + artistWords + albumWords
    if (allWords.isEmpty()) return 0

    if (normalizedQuery == titleNorm && titleNorm.isNotBlank()) return 1200
    if (normalizedQuery == artistNorm && artistNorm.isNotBlank()) return 850
    if (normalizedQuery == albumNorm && albumNorm.isNotBlank()) return 700

    val titleHits = significant.count { it in titleWords }
    val artistHits = significant.count { it in artistWords }
    val albumHits = significant.count { it in albumWords }
    val allHits = significant.count { it in allWords }
    if (allHits == 0) return 0
    val titleScore = run {
        var score = 0
        if (titleNorm.isNotBlank()) {
            when {
                titleNorm.contains(normalizedQuery) && normalizedQuery.length >= 3 ->
                    score += 320 + normalizedQuery.length
                normalizedQuery.contains(titleNorm) && titleNorm.length >= 3 ->
                    score += 250 + titleNorm.length
            }
        }
        score += (140.0 * titleHits / significant.size).toInt()
        score += (70.0 * artistHits / significant.size).toInt()
        score += (35.0 * albumHits / significant.size).toInt()
        if (allHits == significant.size) score += 90
        score + max(0, allHits - significant.count { it in titleWords }) * 2
    }
    return titleScore
}

fun <T> findVoiceSong(
    query: String,
    candidates: List<T>,
    title: (T) -> String,
    artist: (T) -> String,
    album: (T) -> String,
): T? {
    if (normalizeVoiceText(query).isBlank()) return null
    var best: T? = null
    var bestScore = 0
    for (candidate in candidates) {
        val score = voiceMatchScore(query, title(candidate), artist(candidate), album(candidate))
        if (score > bestScore) {
            best = candidate
            bestScore = score
        }
    }
    return best?.takeIf { bestScore > 0 }
}
