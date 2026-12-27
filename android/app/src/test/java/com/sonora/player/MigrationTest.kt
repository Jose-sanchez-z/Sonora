package com.sonora.player

import com.sonora.player.data.*
import com.sonora.player.domain.Entry
import com.sonora.player.player.*
import org.junit.Assert.*
import org.junit.Test

class MigrationTest {
    val song =
        Song(
            "new",
            "content://media/external/audio/media/3",
            "external",
            3,
            20,
            "Sol",
            "Ana",
            "Día",
            "Music/",
            "Sol.mp3",
            121000,
            345,
            11,
        )
    val json =
        """{"version":1,"lists":[{"name":"Mis temas","ids":["old","old","gone"]}],
      "tracks":[{"id":"old","name":"Sol.mp3","duration":121,"favorite":true,"offset":0.25,
        "edits":{"title":"Nuevo"},"lyric":"Hola"},{"id":"gone","name":"gone.aac"}],
      "settings":{"bands":[1,2,3,4,5],"short":true}}"""

    @Test
    fun legacyPreservesDuplicatesAndConvertsSeconds() {
        val plan = preview(json, listOf(song), "")
        assertEquals(listOf("new", "new"), plan.lists.single().ids())
        assertEquals(250L, plan.people.single().first.offset)
        assertTrue(plan.people.single().first.favorite)
        assertEquals("Hola", plan.people.single().second?.body)
        assertEquals(1, plan.missing)
        assertEquals("1,2,3,4,5", plan.prefs["bands"])
    }

    @Test
    fun ambiguousEntriesDoNotLink() {
        val result = preview(json, listOf(song, song.copy(id = "new2", folder = "Otro/")), "")
        assertEquals(2, result.missing)
    }

    @Test
    fun playlistFormatsRoundTrip() {
        val songs = listOf(song, song)
        for (m3u in listOf(true, false)) assertEquals(
            listOf("new", "new"),
            preview(songs.export(m3u), listOf(song), "Mi lista").lists.single().ids(),
        )
    }

    @Test
    fun sessionRoundTripPreservesEntryIdentity() {
        val s =
            SessionState(
                listOf(Entry("s", "Cola", 0), Entry("s", "Cola", 1, true)),
                1,
                14900,
                repeat = 2,
                shuffle = true,
            )
        assertEquals(s, decode(s.encode()))
    }

    @Test
    fun esquema5AgregaVelocidadEnPersonal() {
        val archivo = java.io.File("schemas/com.sonora.player.data.Store/5.json")
        assertTrue("Falta el esquema Room v5", archivo.exists())
        val esquema = org.json.JSONObject(archivo.readText())
        assertEquals(5, esquema.getJSONObject("database").getInt("version"))
        val entidades = esquema.getJSONObject("database").getJSONArray("entities")
        val personal =
            (0 until entidades.length())
                .map { entidades.getJSONObject(it) }
                .first { it.getString("tableName") == "Personal" }
        val campos = personal.getJSONArray("fields")
        val velocidad =
            (0 until campos.length())
                .map { campos.getJSONObject(it) }
                .firstOrNull { it.getString("columnName") == "velocidad" }
        assertNotNull("Falta columna velocidad en Personal", velocidad)
        assertEquals("0", velocidad?.optString("defaultValue"))
    }

    @Test
    fun esquema6AgregaRecorteMarcasOndaYPerfilesEq() {
        val archivo = java.io.File("schemas/com.sonora.player.data.Store/6.json")
        assertTrue("Falta el esquema Room v6", archivo.exists())
        val esquema = org.json.JSONObject(archivo.readText())
        val database = esquema.getJSONObject("database")
        assertEquals(6, database.getInt("version"))
        val entidades = database.getJSONArray("entities")
        val tablas =
            (0 until entidades.length()).map { entidades.getJSONObject(it) }
        fun tabla(nombre: String) = tablas.firstOrNull { it.getString("tableName") == nombre }
        fun campos(nombre: String): Map<String, org.json.JSONObject> {
            val t = tabla(nombre) ?: throw AssertionError("Falta tabla $nombre")
            val array = t.getJSONArray("fields")
            return (0 until array.length()).associate { i ->
                val campo = array.getJSONObject(i)
                campo.getString("columnName") to campo
            }
        }
        val personal = campos("Personal")
        assertEquals("0", personal["trimStart"]?.optString("defaultValue"))
        assertEquals("0", personal["trimEnd"]?.optString("defaultValue"))
        for (t in listOf("Bookmark", "Waveform", "DeviceEq")) {
            assertNotNull("Falta tabla $t en esquema v6", tabla(t))
        }
        val bookmark = campos("Bookmark")
        assertTrue(bookmark.keys.containsAll(listOf("songId", "position", "label", "created")))
        val waveform = campos("Waveform")
        assertTrue(waveform.keys.containsAll(listOf("songId", "generation", "samples")))
        val device = campos("DeviceEq")
        assertTrue(
            device.keys.containsAll(listOf("device", "preset", "bands", "bass", "space"))
        )
        assertEquals("'Flat'", device["preset"]?.optString("defaultValue"))
        assertEquals("'0,0,0,0,0'", device["bands"]?.optString("defaultValue"))
    }
}
