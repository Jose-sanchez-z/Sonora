package com.sonora.player.domain

enum class Template(val label: String) {
    ARTIST("{Artista} - {Título}"),
    TITLE("{Título} - {Artista}"),
    ALBUM("{Artista} - {Álbum} - {Título}"),
}

const val DEFAULT_NOISE =
    "Official Video, Official Audio, Official Music Video, Lyric Video, Lyrics, Letra Oficial, Letras, 320kbps, HD, 4K, MP3"

data class Proposal(
    val name: String,
    val title: String,
    val artist: String,
    val album: String,
    val ambiguous: Boolean,
)

class Organizer(val template: Template = Template.ARTIST, noise: String = DEFAULT_NOISE) {
    private val tokens =
        noise
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) }
    private val junk = Regex("""(?i)(?<![\p{L}\p{N}])(?:$tokens)(?![\p{L}\p{N}])""")
    private val empty = Regex("""\(\s*\)|\[\s*]""")
    private val spaces = Regex("""\s+""")
    private val separators = Regex("""\s+[-–—]\s+""")

    private val encoding =
        Regex("""(?i)\s*[\[(](?:MP3|M4A|AAC|OPUS|WEBM)\s*\d{2,4}\s*K(?:BPS)?[\])]\s*$""")
    private val lyricsSuffix = Regex("""(?i)\s*//+\s*letras?\s*$""")

    private val punctuation = Regex("""['’\u0060\s]+""")

    private fun artistKey(text: String) = text.lowercase().replace(punctuation, "")

    // Only remove complete artist credits delimited by a dash, never a title substring.
    private fun withoutArtist(text: String, artist: String): String {
        if (artist.isBlank()) return text
        val key = artistKey(artist)
        var result = text
        while (true) {
            val rest =
                separators.findAll(result).firstNotNullOfOrNull { dash ->
                    val left = result.substring(0, dash.range.first)
                    val right = result.substring(dash.range.last + 1)
                    when {
                        artistKey(left) == key -> right
                        artistKey(right) == key -> left
                        else -> null
                    }
                } ?: return result
            result = rest
        }
    }

    private fun clean(raw: String): String {
        val text =
            raw.replace('_', ' ')
                .replace(spaces, " ")
                .replace(encoding, "")
                .replace(lyricsSuffix, "")
        return (if (tokens.isEmpty()) text else text.replace(junk, ""))
            .replace(empty, "")
            .replace(spaces, " ")
            .trim()
            .trim('-', '–', '—')
            .trim()
    }

    fun propose(name: String, title: String, artist: String, album: String): Proposal {
        val base = clean(name.substringBeforeLast('.'))
        val parts = base.split(separators)
        val a = clean(artist)
        val t = withoutArtist(clean(title), a).takeUnless { it.equals(base, true) }.orEmpty()
        val b = clean(album)
        val reversed =
            parts.size == 2 && (parts.last().equals(a, true) || parts.first().equals(t, true))
        val inferredArtist =
            if (parts.size != 2) "" else if (reversed) parts.last() else parts.first()
        val inferredTitle =
            if (parts.size != 2) base else if (reversed) parts.first() else parts.last()
        val outArtist = a.ifBlank { inferredArtist }
        val outTitle = withoutArtist(t.ifBlank { inferredTitle }, outArtist)
        val doubtful =
            parts.size != 2 ||
                !outArtist.equals(inferredArtist, true) ||
                !outTitle.equals(inferredTitle, true) ||
                outArtist.isBlank() ||
                outTitle.isBlank() ||
                (template == Template.ALBUM && b.isEmpty())
        val fields =
            when (template) {
                Template.ARTIST -> listOf(outArtist, outTitle)
                Template.TITLE -> listOf(outTitle, outArtist)
                Template.ALBUM ->
                    listOf(
                        outArtist,
                        b.takeUnless { it.equals(outArtist, true) }.orEmpty(),
                        outTitle,
                    )
            }
        val stem = fields.filter { it.isNotBlank() }.joinToString(" - ")
        val target = safeName(stem, name)
        return Proposal(
            target,
            outTitle,
            outArtist,
            b,
            doubtful ||
                target != stem + "." + name.substringAfterLast('.') ||
                runCatching { fileName(name, target) }.isFailure,
        )
    }
}

data class NameTarget(
    val id: String,
    val directory: String,
    val current: String,
    val proposed: String,
)

// Only physical filenames have these restrictions. Leave punctuation in tags intact.
private val illegal = Regex("""[/\\:*?"<>|\p{Cc}]+""")
private val whitespace = Regex("""\s+""")

private fun safeName(stem: String, original: String, suffix: String = ""): String {
    val ending = suffix + "." + original.substringAfterLast('.')
    val limit = 255 - ending.toByteArray().size
    val clean = stem.replace(illegal, " ").replace(whitespace, " ").trim(' ', '.')
    var end = 0
    var bytes = 0
    while (end < clean.length) {
        val cp = clean.codePointAt(end)
        bytes +=
            when {
                cp <= 0x7f -> 1
                cp <= 0x7ff -> 2
                cp <= 0xffff -> 3
                else -> 4
            }
        if (bytes > limit) break
        end += Character.charCount(cp)
    }
    return clean.take(end).trimEnd(' ', '.') + ending
}

class NameReservations(rows: List<NameTarget>) {
    private val owners = mutableMapOf<Pair<String, String>, MutableSet<String>>()

    init {
        for (row in rows) for (name in listOf(row.current, row.proposed)) {
            owners
                .getOrPut(row.directory.lowercase() to name.lowercase()) { mutableSetOf() }
                .add(row.id)
        }
    }

    fun taken(id: String, directory: String, name: String): Boolean =
        owners[directory.lowercase() to name.trim().lowercase()].orEmpty().any { it != id }

    fun alternative(id: String, directory: String, name: String): String {
        val stem = name.substringBeforeLast('.')
        return generateSequence(2) { it + 1 }
            .map { safeName(stem, name, " ($it)") }
            .first { !taken(id, directory, it) }
    }

    fun conflicts(): Set<String> = owners.values.filter { it.size > 1 }.flatten().toSet()
}

fun nameConflicts(rows: List<NameTarget>): Set<String> = NameReservations(rows).conflicts()
