package com.sonora.player.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class LyricsResult(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long?,
    val synced: Boolean,
    val body: String,
)

object Lrclib {
    internal fun url(title: String, artist: String): URL {
        require(title.isNotBlank())
        fun encode(value: String) = URLEncoder.encode(value.trim(), "UTF-8")
        val query =
            "track_name=" +
                encode(title) +
                if (artist.isBlank()) "" else "&artist_name=" + encode(artist)
        return URL("https://lrclib.net/api/search?$query")
    }

    fun ranked(results: List<LyricsResult>, duration: Long): List<LyricsResult> =
        results.sortedBy { row ->
            row.durationMs?.let { kotlin.math.abs(it - duration) } ?: Long.MAX_VALUE
        }

    suspend fun search(title: String, artist: String, duration: Long): List<LyricsResult> =
        withContext(Dispatchers.IO) {
            val connection = url(title, artist).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 8000
                connection.readTimeout = 12000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty(
                    "User-Agent",
                    "Sonora/2.0 (https://github.com/Jose-sanchez-z/Sonora)",
                )
                if (connection.responseCode != HttpURLConnection.HTTP_OK)
                    throw IOException("LRCLIB HTTP " + connection.responseCode)
                connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                    ranked(parse(it.readText()), duration)
                }
            } finally {
                connection.disconnect()
            }
        }

    internal fun parse(json: String): List<LyricsResult> {
        val rows = JSONArray(json)
        fun JSONObject.text(key: String) = (opt(key) as? String)?.trim().orEmpty()
        return buildList {
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val timed = row.text("syncedLyrics")
                val body = timed.ifBlank { row.text("plainLyrics") }
                if (body.isBlank()) continue
                add(
                    LyricsResult(
                        row.text("trackName").ifBlank { row.text("name") },
                        row.text("artistName"),
                        row.text("albumName"),
                        row.optDouble("duration")
                            .takeIf { it.isFinite() && it >= 0 }
                            ?.let { (it * 1000).toLong() },
                        timed.isNotEmpty(),
                        body,
                    )
                )
            }
        }
    }
}

fun LyricsResult.matchesDuration(ms: Long) =
    durationMs != null && kotlin.math.abs(durationMs - ms) <= 2000
