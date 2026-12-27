package com.sonora.player

import com.sonora.player.data.*
import com.sonora.player.player.SessionState
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class Phase2BackupTest {
    private val cancion =
        Song(
            id = "song-1",
            uri = "content://media/external/audio/media/1",
            volume = "external",
            storeId = 1,
            generation = 1,
            title = "Audio largo",
            artist = "Artista",
            album = "Álbum",
            folder = "Music/",
            name = "largo.mp3",
            duration = 100_000,
            size = 2048,
            added = 1000,
        )

    private fun track() =
        JSONObject()
            .put("id", cancion.id)
            .put("name", cancion.name)
            .put("folder", cancion.folder)
            .put("title", cancion.title)
            .put("artist", cancion.artist)
            .put("album", cancion.album)
            .put("duration", cancion.duration)

    private fun backup(track: JSONObject) =
        JSONObject()
            .put("version", 2)
            .put("tracks", JSONArray().put(track))
            .put("lists", JSONArray())
            .put("settings", JSONObject())
            .put("session", SessionState().encode())
            .toString()

    @Test
    fun respaldoImportaRecortesMarcasVelocidadYPerfilesEq() {
        val equipos =
            JSONArray()
                .put(
                    JSONObject()
                        .put("device", "audifonos")
                        .put("preset", "Rock")
                        .put("bands", "1,2,3,4,5")
                        .put("bass", 200)
                        .put("space", 100)
                )
                .put(JSONObject().put("device", "unknown").put("preset", "Flat"))
        val marks =
            JSONArray()
                .put(JSONArray(listOf(3000L, "Coro", 111L)))
                .put(JSONArray(listOf(cancion.duration + 5000L, "Fuera", 222L)))
        val row =
            track()
                .put("trimStart", 1500L)
                .put("trimEnd", 6500L)
                .put("velocidad", 1.25)
                .put("bookmarks", marks)
        val text = JSONObject(backup(row)).put("eqDevices", equipos).toString()

        val plan = preview(text, listOf(cancion), "respaldo.json")
        val persona = plan.people.single().first
        assertEquals(1500L, persona.trimStart)
        assertEquals(6500L, persona.trimEnd)
        assertEquals(1.25f, persona.velocidad, 0.0001f)
        assertEquals(listOf(3000L, cancion.duration), plan.bookmarks.map { it.position })
        assertEquals("Coro", plan.bookmarks.first().label)
        assertEquals(111L, plan.bookmarks.first().created)
        assertEquals("Fuera", plan.bookmarks.last().label)
        val eq = plan.eqDevices.single()
        assertEquals("audifonos", eq.device)
        assertEquals("Rock", eq.preset)
        assertEquals("1.0,2.0,3.0,4.0,5.0", eq.bands)
        assertEquals(200, eq.bass)
        assertEquals(100, eq.space)
    }

    @Test
    fun respaldoV2AnteriorMantieneValoresPorDefecto() {
        val plan = preview(backup(track()), listOf(cancion), "respaldo.json")
        val persona = plan.people.single().first
        assertEquals(0L, persona.trimStart)
        assertEquals(0L, persona.trimEnd)
        assertEquals(0f, persona.velocidad, 0.0001f)
        assertTrue(plan.bookmarks.isEmpty())
        assertTrue(plan.eqDevices.isEmpty())
    }

    @Test
    fun recorteInvalidoSeDescarta() {
        val row = track().put("trimStart", 5000L).put("trimEnd", 4000L)
        val plan = preview(backup(row), listOf(cancion), "respaldo.json")
        val persona = plan.people.single().first
        assertEquals(5000L, persona.trimStart)
        assertEquals(0L, persona.trimEnd)
    }
}
