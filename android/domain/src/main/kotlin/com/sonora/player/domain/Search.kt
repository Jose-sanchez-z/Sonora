package com.sonora.player.domain

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

private val combiningMarks = Regex("\\p{M}+")
private val nonAlphanumeric = Regex("[^\\p{L}\\p{N}]+")

/** Case-, accent- and punctuation-insensitive text used for local search. */
fun normalizeSearch(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(combiningMarks, "")
        .lowercase(Locale.ROOT)
        .replace(nonAlphanumeric, " ")
        .trim()

data class SearchSong(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val lyrics: String = "",
)

/** A song with its searchable fields already normalized, so typing only scans tokens. */
data class IndexedSearchSong(
    val song: SearchSong,
    val title: String,
    val artist: String,
    val album: String,
    val lyrics: String,
)

fun SearchSong.indexed(): IndexedSearchSong =
    IndexedSearchSong(
        this,
        normalizeSearch(title),
        normalizeSearch(artist),
        normalizeSearch(album),
        normalizeSearch(lyrics),
    )

data class SearchResults(
    val metadata: List<SearchSong>,
    val lyrics: List<SearchSong>,
)

fun searchSongs(query: String, songs: List<SearchSong>): SearchResults =
    searchIndexed(query, songs.map(SearchSong::indexed))

fun searchIndexed(query: String, songs: List<IndexedSearchSong>): SearchResults {
    val normalized = normalizeSearch(query)
    if (normalized.isEmpty()) return SearchResults(emptyList(), emptyList())
    val tokens = normalized.split(' ').filter(String::isNotEmpty)
    val required = requiredTokens(tokens.size)
    val metadata = mutableListOf<Ranked>()
    val lyrics = mutableListOf<Ranked>()
    for (entry in songs) {
        val title = entry.title
        val artist = entry.artist
        val album = entry.album
        val titleMatched = matchedTokens(tokens, title, fuzzy = true)
        val artistMatched = matchedTokens(tokens, artist, fuzzy = true)
        val albumMatched = matchedTokens(tokens, album, fuzzy = false)
        val metadataMatched = titleMatched + artistMatched + albumMatched
        val ranked =
            when {
                title == normalized -> Ranked(entry.song, 0, 0, tokens.size, title, artist)
                metadataMatched.size >= required && titleMatched.isNotEmpty() ->
                    Ranked(
                        entry.song,
                        1,
                        titleRank(normalized, title, titleMatched.size, tokens.size),
                        metadataMatched.size,
                        title,
                        artist,
                    )
                metadataMatched.size >= required && artistMatched.isNotEmpty() ->
                    Ranked(entry.song, 2, 0, metadataMatched.size, title, artist)
                metadataMatched.size >= required && albumMatched.isNotEmpty() ->
                    Ranked(entry.song, 3, 0, metadataMatched.size, title, artist)
                entry.lyrics.isNotEmpty() && matchesLyrics(tokens, entry.lyrics) ->
                    Ranked(
                        entry.song,
                        4,
                        if (entry.lyrics.contains(normalized)) 0 else 1,
                        tokens.size,
                        title,
                        artist,
                    )
                else -> null
            } ?: continue
        if (ranked.category == 4) lyrics += ranked else metadata += ranked
    }
    val order =
        compareBy<Ranked>(
            { it.category },
            { it.rank },
            { -it.matched },
            { it.title },
            { it.artist },
            { it.song.id },
        )
    return SearchResults(
        metadata.sortedWith(order).map { it.song },
        lyrics.sortedWith(order).map { it.song },
    )
}

private data class Ranked(
    val song: SearchSong,
    val category: Int,
    val rank: Int,
    val matched: Int,
    val title: String,
    val artist: String,
)

private fun requiredTokens(count: Int): Int = (count * 3 + 3) / 4

private fun titleRank(query: String, title: String, matched: Int, total: Int): Int =
    when {
        title.startsWith(query) -> 0
        matched == total -> 1
        else -> 2
    }

private fun matchedTokens(tokens: List<String>, field: String, fuzzy: Boolean): Set<Int> {
    if (field.isEmpty() || tokens.isEmpty()) return emptySet()
    val words = field.split(' ').filter(String::isNotEmpty)
    if (words.isEmpty()) return emptySet()
    val used = BooleanArray(words.size)
    val matched = mutableSetOf<Int>()
    for (index in tokens.indices.sortedByDescending { tokens[it].length }) {
        val word = words.indices.firstOrNull { !used[it] && tokenMatches(tokens[index], words[it], fuzzy) }
        if (word != null) {
            used[word] = true
            matched += index
        }
    }
    return matched
}

private fun tokenMatches(query: String, word: String, fuzzy: Boolean): Boolean {
    if (word.startsWith(query)) return true
    if (!fuzzy || query.length < 4) return false
    val allowed = if (query.length >= 8) 2 else 1
    if (abs(query.length - word.length) > allowed) return false
    return damerau(query, word) <= allowed
}

private fun matchesLyrics(tokens: List<String>, lyrics: String): Boolean =
    tokens.all { lyrics.contains(it) }

/** Optimal string alignment distance; swaps of adjacent letters count as one typo. */
private fun damerau(a: String, b: String): Int {
    if (a == b) return 0
    val d = Array(a.length + 1) { IntArray(b.length + 1) }
    for (i in 0..a.length) d[i][0] = i
    for (j in 0..b.length) d[0][j] = j
    for (i in 1..a.length) {
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            var value = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                value = minOf(value, d[i - 2][j - 2] + 1)
            }
            d[i][j] = value
        }
    }
    return d[a.length][b.length]
}
