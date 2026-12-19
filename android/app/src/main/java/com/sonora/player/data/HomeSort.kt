package com.sonora.player.data

import java.text.Collator
import java.util.Locale

enum class SongField(val label: String) {
    TITLE("Título"),
    ADDED("Fecha de agregado"),
    ARTIST("Artista"),
}

data class HomeSort(
    val field: SongField = SongField.TITLE,
    val descending: Boolean = field == SongField.ADDED,
) {
    fun encode() = field.name + if (descending) "_DESC" else "_ASC"

    companion object {
        const val KEY = "homeSort"

        fun decode(value: String?): HomeSort {
            val field =
                SongField.entries.find { it.name == value?.substringBefore('_') }
                    ?: return HomeSort()
            return when (value?.substringAfter('_')) {
                "DESC" -> HomeSort(field, true)
                "ASC" -> HomeSort(field, false)
                else -> HomeSort()
            }
        }
    }

    fun sorted(songs: List<Song>): List<Song> {
        val collator =
            Collator.getInstance(Locale.forLanguageTag("es")).apply { strength = Collator.PRIMARY }
        val title = compareBy<Song, String>(collator) { it.title }
        val primary =
            when (field) {
                SongField.TITLE -> title
                SongField.ADDED -> compareBy<Song> { it.added }
                SongField.ARTIST -> compareBy<Song, String>(collator) { it.artist }
            }
        val directed = if (descending) primary.reversed() else primary
        val ordered = if (field == SongField.TITLE) directed else directed.then(title)
        return songs.sortedWith(ordered.thenBy { it.id })
    }
}
