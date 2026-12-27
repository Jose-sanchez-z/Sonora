package com.sonora.player.data

import androidx.datastore.preferences.core.*
import androidx.room.withTransaction
import com.sonora.player.Sonora
import com.sonora.player.domain.trackMatches
import com.sonora.player.player.*
import com.sonora.player.preferences
import java.util.Base64
import kotlinx.coroutines.flow.first
import org.json.*

private val localKeys = setOf("tree", "backupTree", "backupDays", "lastBackup")

fun JSONArray.strings() = List(length()) { getString(it) }

fun Playlist.ids() = JSONArray(entries).strings()

fun playlist(name: String, ids: List<String>) = Playlist(name.trim(), JSONArray(ids).toString())

fun List<Song>.export(m3u: Boolean) =
    if (m3u)
        "#EXTM3U\n" +
            joinToString("\n") {
                "#EXTINF:${it.duration/1000},${it.artist} - ${it.title}\n${it.folder}${it.name}"
            }
    else joinToString("\n") { "${it.artist} - ${it.title}" }

fun List<Song>.matchLine(raw: String): Song? {
    val path = raw.trim().replace('\\', '/')
    return singleOrNull {
        path == "${it.artist} - ${it.title}" || path.endsWith(it.folder + it.name, true)
    } ?: singleOrNull { it.name.equals(path.substringAfterLast('/'), true) }
}

suspend fun Sonora.backup(state: SessionState): String {
    val tracks = JSONArray()
    val people = db.people().first().associateBy { it.id }
    val marksBySong = db.allBookmarks().groupBy { it.songId }
    for (s in db.catalog()) {
        val p = people[s.id] ?: Personal(s.id)
        val lyric = db.lyrics(s.id)
        val marks = JSONArray()
        marksBySong[s.id].orEmpty().forEach { mark ->
            marks.put(JSONArray(listOf(mark.position, mark.label, mark.created)))
        }
        tracks.put(
            JSONObject()
                .put("id", s.id)
                .put("name", s.name)
                .put("folder", s.folder)
                .put("artist", s.artist)
                .put("title", s.title)
                .put("album", s.album)
                .put("duration", s.duration)
                .put("favorite", p.favorite)
                .put("hidden", p.hidden)
                .put("moods", p.moods)
                .put("offset", p.offset)
                .put("plays", p.plays)
                .put("last", p.last)
                .put("lastPosition", p.lastPosition)
                .put("velocidad", p.velocidad)
                .put("trimStart", p.trimStart)
                .put("trimEnd", p.trimEnd)
                .put("bookmarks", marks)
                .put("listened", p.listened)
                .put("lyric", lyric?.body)
                .put("edited", lyric?.edited)
                .put("legacy", p.legacy)
        )
    }
    val lists = JSONArray()
    db.playlists().first().forEach {
        val row = JSONObject().put("name", it.name).put("ids", JSONArray(it.entries))
        db.playlistCover(it.name).first()?.let { cover ->
            row.put("cover", Base64.getEncoder().encodeToString(cover.jpeg))
        }
        lists.put(row)
    }
    val smartCovers = JSONObject()
    db.smartCovers().forEach { smartCovers.put(it.id, Base64.getEncoder().encodeToString(it.jpeg)) }
    val history = JSONArray()
    db.history(0).first().forEach { history.put(JSONArray(listOf(it.song, it.time, it.ms))) }
    val eqDevices = JSONArray()
    db.eqDeviceList().forEach { eq ->
        eqDevices.put(
            JSONObject()
                .put("device", eq.device)
                .put("preset", eq.preset)
                .put("bands", eq.bands)
                .put("bass", eq.bass)
                .put("space", eq.space)
        )
    }
    return JSONObject()
        .put("version", 2)
        .put("tracks", tracks)
        .put("lists", lists)
        .put("smartCovers", smartCovers)
        .put("history", history)
        .put("eqDevices", eqDevices)
        .put(
            "settings",
            JSONObject(
                preferences.data.first().asMap().entries.associate {
                    it.key.name to it.value.toString()
                } - localKeys
            ),
        )
        .put("session", state.encode())
        .toString()
}

data class Restore(
    val people: List<Pair<Personal, Lyrics?>>,
    val lists: List<Playlist>,
    val prefs: Map<String, String>,
    val history: List<Listen>,
    val session: SessionState?,
    val missing: Int,
    val covers: Map<Int, ByteArray> = emptyMap(),
    val smartCovers: List<SmartCover> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val eqDevices: List<DeviceEq> = emptyList(),
)

private fun decodeCover(cover: String): ByteArray? {
    if (cover.isBlank() || cover.length > 700000) return null
    return runCatching { Base64.getDecoder().decode(cover) }
        .getOrNull()
        ?.takeIf {
            it.size in 4..MAX_PLAYLIST_COVER_BYTES &&
                it[0] == 0xff.toByte() &&
                it[1] == 0xd8.toByte()
        }
}

fun preview(text: String, songs: List<Song>, name: String): Restore {
    if (!text.trimStart().startsWith("{")) {
        val lines = text.lines().filter { it.isNotBlank() && !it.startsWith("#") }
        val ids = lines.mapNotNull { songs.matchLine(it)?.id }
        require(ids.isNotEmpty()) { "No se encontraron canciones coincidentes" }
        return Restore(
            emptyList(),
            listOf(playlist(name, ids)),
            emptyMap(),
            emptyList(),
            null,
            lines.size - ids.size,
        )
    }
    val j = JSONObject(text)
    val version = j.getInt("version")
    require(version in 1..2) { "Versión de respaldo desconocida" }
    val lookup = songs.associateBy { it.id }
    val byName = songs.groupBy { it.name.lowercase() }
    val rows = j.getJSONArray("tracks")
    val mapping = mutableMapOf<String, String>()
    val people = mutableListOf<Pair<Personal, Lyrics?>>()
    val bookmarks = mutableListOf<Bookmark>()
    for (i in 0 until rows.length()) {
        val t = rows.getJSONObject(i)
        val old = t.getString("id")
        val ms = (t.optDouble("duration", 0.0) * if (version == 1) 1000 else 1).toLong()
        val possible =
            byName[t.optString("name").lowercase()].orEmpty().filter {
                trackMatches(it.name, it.duration, t.optString("name"), ms)
            }
        val song =
            lookup[old]
                ?: possible.singleOrNull { it.folder == t.optString("folder") }
                ?: possible.singleOrNull()
                ?: songs.singleOrNull {
                    it.title == t.optString("title") &&
                        it.artist == t.optString("artist") &&
                        it.album == t.optString("album")
                }
                ?: continue
        mapping[old] = song.id
        val maxMs = song.duration.coerceAtLeast(0)
        val trimStart = t.optLong("trimStart").coerceIn(0L, maxMs)
        val rawTrimEnd = t.optLong("trimEnd")
        val trimEnd =
            if (rawTrimEnd > trimStart) {
                if (maxMs > 0) rawTrimEnd.coerceAtMost(maxMs) else rawTrimEnd
            } else 0L
        val person =
            Personal(
                song.id,
                t.optBoolean("favorite"),
                t.optBoolean("hidden"),
                t.optString("moods"),
                (t.optDouble("offset", 0.0) * if (version == 1) 1000 else 1).toLong(),
                t.optInt("plays"),
                t.optLong("listened"),
                t.optLong("last"),
                t.optJSONObject("edits")?.toString() ?: t.optString("legacy"),
                t.optLong("lastPosition").coerceAtLeast(0),
                t.optDouble("velocidad", 0.0)
                    .toFloat()
                    .takeIf { it.isFinite() && it in 0f..2f } ?: 0f,
                trimStart,
                trimEnd,
            )
        people +=
            person to
                if (t.has("lyric"))
                    Lyrics(song.id, t.getString("lyric"), t.optBoolean("edited", true))
                else null
        val marks = t.optJSONArray("bookmarks")
        if (marks != null) {
            for (m in 0 until marks.length()) {
                val row = marks.optJSONArray(m) ?: continue
                val rawPosition = row.optLong(0).coerceAtLeast(0)
                bookmarks +=
                    Bookmark(
                        songId = song.id,
                        position = if (maxMs > 0) rawPosition.coerceAtMost(maxMs) else rawPosition,
                        label = row.optString(1),
                        created = row.optLong(2).coerceAtLeast(0),
                    )
            }
        }
    }
    val lists = j.getJSONArray("lists")
    val covers = mutableMapOf<Int, ByteArray>()
    val imported =
        List(lists.length()) { i ->
            val l = lists.getJSONObject(i)
            decodeCover(l.optString("cover"))?.let { covers[i] = it }
            playlist(l.getString("name"), l.getJSONArray("ids").strings().mapNotNull(mapping::get))
        }
    val smart = j.optJSONObject("smartCovers")
    val smartCovers =
        SmartPlaylist.entries.mapNotNull { group ->
            decodeCover(smart?.optString(group.name).orEmpty())?.let { SmartCover(group.name, it) }
        }
    val settings = j.getJSONObject("settings")
    val prefs =
        if (version == 1)
            mapOf(
                "bands" to settings.getJSONArray("bands").join(","),
                "fade" to settings.optInt("fade").toString(),
                "minimum" to if (settings.optBoolean("short")) "30" else "0",
                "theme" to settings.optString("theme", "spotify"),
            )
        else
            settings
                .keys()
                .asSequence()
                .filter { it !in localKeys }
                .associateWith { settings.getString(it) }
    val log = j.optJSONArray("history") ?: JSONArray()
    val history =
        (0 until log.length()).mapNotNull { i ->
            val row = log.getJSONArray(i)
            mapping[row.getString(0)]?.let {
                Listen(song = it, time = row.getLong(1), ms = row.getLong(2))
            }
        }
    val session =
        if (version == 2)
            decode(j.getString("session")).let { s ->
                val items = s.entries.mapNotNull { e -> mapping[e.song]?.let { e.copy(song = it) } }
                s.copy(entries = items, index = items.indexOfFirst { it.key == s.current?.key })
            }
        else null
    val eqJson = j.optJSONArray("eqDevices") ?: JSONArray()
    val eqDevices =
        (0 until eqJson.length()).mapNotNull { i ->
            val e = eqJson.optJSONObject(i) ?: return@mapNotNull null
            val device = e.optString("device")
            if (device !in setOf("audifonos", "parlante", "carro")) return@mapNotNull null
            val bands =
                e.optString("bands")
                    .split(',')
                    .mapNotNull { it.toDoubleOrNull()?.takeIf(Double::isFinite) }
                    .takeIf { it.size == 5 }
                    ?.joinToString(",") { it.coerceIn(-12.0, 12.0).toString() }
                    ?: "0,0,0,0,0"
            DeviceEq(
                device = device,
                preset = e.optString("preset", "Flat").ifBlank { "Flat" }.take(40),
                bands = bands,
                bass = e.optInt("bass").coerceIn(0, 1000),
                space = e.optInt("space").coerceIn(0, 1000),
            )
        }
    return Restore(
        people,
        imported,
        prefs,
        history,
        session,
        rows.length() - mapping.size,
        covers,
        smartCovers,
        bookmarks,
        eqDevices,
    )
}

suspend fun Sonora.applyRestore(plan: Restore) {
    val names = db.playlists().first().map { it.name }.toMutableSet()
    val seen = db.history(0).first().map { it.copy(row = 0) }.toHashSet()
    store.withTransaction {
        for ((p, l) in plan.people) {
            db.save(p)
            l?.let { db.save(it) }
            db.song(p.id)?.let { db.refresh(it) }
        }
        plan.bookmarks.forEach { db.saveBookmark(it) }
        plan.eqDevices.forEach { db.saveEqDevice(it) }
        for ((i, list) in plan.lists.withIndex()) {
            var name = list.name
            var n = 2
            while (!names.add(name)) name = "${list.name} (${n++})"
            db.save(list.copy(name = name))
            plan.covers[i]?.let { db.save(PlaylistCover(name, it)) }
        }
        plan.smartCovers.forEach { db.save(it) }
        plan.history.filter { seen.add(it) }.forEach { db.listen(it) }
    }
    preferences.edit { prefs ->
        plan.prefs.forEach { (k, v) -> prefs[stringPreferencesKey(k)] = v }
    }
}
