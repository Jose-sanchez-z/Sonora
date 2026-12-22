package com.sonora.player.domain

enum class Template(val label: String) {
    ARTIST("{Artista} - {Título}"),
    TITLE("{Título} - {Artista}"),
    ALBUM("{Artista} - {Álbum} - {Título}"),
}

const val DEFAULT_NOISE =
    "Official Video, Official Audio, Official Music Video, Lyric Video, Lyrics, Letras, 320kbps, HD, 4K, MP3"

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

    private fun clean(raw: String): String {
        val text = raw.replace('_', ' ').replace(spaces, " ")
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
        val t = clean(title).takeUnless { it.equals(base, true) }.orEmpty()
        val b = clean(album)
        val reversed =
            parts.size == 2 && (parts.last().equals(a, true) || parts.first().equals(t, true))
        val inferredArtist =
            if (parts.size != 2) "" else if (reversed) parts.last() else parts.first()
        val inferredTitle =
            if (parts.size != 2) base else if (reversed) parts.first() else parts.last()
        val outArtist = a.ifBlank { inferredArtist }
        val outTitle = t.ifBlank { inferredTitle }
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
                Template.ALBUM -> listOf(outArtist, b, outTitle)
            }
        val target =
            fields.filter { it.isNotBlank() }.joinToString(" - ") +
                "." +
                name.substringAfterLast('.')
        return Proposal(
            target,
            outTitle,
            outArtist,
            b,
            doubtful || runCatching { fileName(name, target) }.isFailure,
        )
    }
}

data class NameTarget(
    val id: String,
    val directory: String,
    val current: String,
    val proposed: String,
)

fun nameConflicts(rows: List<NameTarget>): Set<String> {
    val owners = mutableMapOf<Pair<String, String>, MutableSet<String>>()
    for (row in rows) for (name in listOf(row.current, row.proposed)) {
        owners
            .getOrPut(row.directory.lowercase() to name.lowercase()) { mutableSetOf() }
            .add(row.id)
    }
    return owners.values.filter { it.size > 1 }.flatten().toSet()
}
