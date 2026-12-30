package com.sonora.player.data

import com.sonora.player.Sonora
import com.sonora.player.domain.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.*

private val classifyWrite = Mutex()

fun encodeClassifyTags(tags: List<ClassifyTag>): String {
    val array = JSONArray()
    tags.forEach { tag ->
        array.put(
            JSONObject()
                .put("name", tag.name)
                .put("hidden", tag.hidden)
                .put("uses", tag.uses)
        )
    }
    return array.toString()
}

fun decodeClassifyTags(raw: String?): List<ClassifyTag> {
    if (raw.isNullOrBlank()) return defaultClassifyTags()
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return defaultClassifyTags()
    val result = mutableListOf<ClassifyTag>()
    val seen = mutableSetOf<String>()
    for (i in 0 until array.length()) {
        val item = array.optJSONObject(i) ?: continue
        val name = cleanTagName(item.optString("name"))
        val key = normalizeSearch(name)
        if (name.isEmpty() || !seen.add(key)) continue
        result +=
            ClassifyTag(
                name = name,
                hidden = item.optBoolean("hidden"),
                uses = item.optInt("uses").coerceAtLeast(0),
            )
    }
    return result.ifEmpty { defaultClassifyTags() }
}

/**
 * Returns only the playlists that need to be saved when assigning a song to tags.
 * Existing playlists are reused ignoring case and accents, and songs are never repeated.
 */
fun classifyPlaylistChanges(
    playlists: List<Playlist>,
    songId: String,
    tagNames: List<String>,
): List<Playlist> {
    if (songId.isBlank()) return emptyList()
    val byName = playlists.associateBy { normalizeSearch(it.name) }.toMutableMap()
    val changes = mutableListOf<Playlist>()
    for (raw in tagNames) {
        val name = cleanTagName(raw)
        if (name.isEmpty()) continue
        val key = normalizeSearch(name)
        if (key.isEmpty()) continue
        val existing = byName[key]
        if (existing != null) {
            val ids = existing.ids()
            if (songId !in ids) {
                val updated = playlist(existing.name, ids + songId)
                byName[key] = updated
                changes += updated
            }
        } else {
            val created = playlist(name, listOf(songId))
            byName[key] = created
            changes += created
        }
    }
    return changes
}

suspend fun Sonora.addSongToClassifyPlaylists(songId: String, tagNames: List<String>) {
    if (tagNames.isEmpty()) return
    classifyWrite.withLock {
        val changes = classifyPlaylistChanges(db.playlists().first(), songId, tagNames)
        changes.forEach { db.save(it) }
    }
}
