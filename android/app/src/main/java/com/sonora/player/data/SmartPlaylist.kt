package com.sonora.player.data

import com.sonora.player.domain.matchesFolder

fun List<Song>.visibles(people: Map<String, Personal>, prefs: Map<String, String>): List<Song> {
    val minima = (prefs["minimum"]?.toIntOrNull() ?: 30) * 1000L
    val incluir = prefs["include"].orEmpty()
    val excluir = prefs["exclude"].orEmpty()
    return filter { cancion ->
        people[cancion.id]?.hidden != true &&
            cancion.duration >= minima &&
            matchesFolder(cancion.folder, incluir, excluir)
    }
}

enum class SmartPlaylist(val title: String) {
    FAVORITES("Favoritas"),
    MOST_PLAYED("Más escuchadas"),
    RECENT("Recientes"),
    UNPLAYED("Nunca reproducidas"),
    ADDED("Añadidas recientemente"),
    FORGOTTEN("Olvidadas"),
    WITH_LYRICS("Con letra"),
    WITHOUT_LYRICS("Sin letra"),
    HIDDEN("Ocultas");

    companion object {
        fun forPage(page: String) = entries.firstOrNull { it.title == page }
    }

    fun tracks(
        visible: List<Song>,
        library: List<Song>,
        people: Map<String, Personal>,
        lyricIds: List<String>,
        now: Long = System.currentTimeMillis(),
    ): List<Song> {
        fun plays(song: Song) = people[song.id]?.plays ?: 0
        fun last(song: Song) = people[song.id]?.last ?: 0L
        return when (this) {
            FAVORITES -> visible.filter { people[it.id]?.favorite == true }
            MOST_PLAYED -> visible.filter { plays(it) > 0 }.sortedByDescending(::plays)
            RECENT -> visible.filter { last(it) > 0 }.sortedByDescending(::last)
            UNPLAYED -> visible.filter { plays(it) == 0 }
            ADDED -> visible.sortedByDescending { it.added }.take(100)
            FORGOTTEN -> visible.filter { last(it) in 1 until now - 2592000000L }
            WITH_LYRICS,
            WITHOUT_LYRICS -> {
                val ids = lyricIds.toSet()
                visible.filter { (it.id in ids) == (this == WITH_LYRICS) }
            }
            HIDDEN -> library.filter { people[it.id]?.hidden == true }
        }
    }
}
