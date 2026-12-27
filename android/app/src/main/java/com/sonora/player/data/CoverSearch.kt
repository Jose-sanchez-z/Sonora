package com.sonora.player.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class CoverCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String,
    val thumbnailUrl: String,
)

data class DownloadedCover(val bytes: ByteArray, val mime: String)

object CoverSearch {
    private const val MAX_IMAGE_BYTES = 8_000_000
    private const val USER_AGENT = "Sonora/2.0 (https://github.com/Jose-sanchez-z/Sonora)"

    internal fun url(query: String): URL {
        require(query.isNotBlank())
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return URL(
            "https://itunes.apple.com/search?term=$encoded&entity=song&limit=20&media=music"
        )
    }

    internal fun upgradeArtwork(url: String): String {
        val secure = if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url
        return secure.replace("100x100bb", "600x600bb")
    }

    internal fun parse(json: String): List<CoverCandidate> {
        val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
        fun JSONObject.text(key: String) = (opt(key) as? String)?.trim().orEmpty()
        return buildList {
            for (i in 0 until results.length()) {
                val row = results.optJSONObject(i) ?: continue
                val thumbnail = row.text("artworkUrl100").ifBlank { row.text("artworkUrl60") }
                if (thumbnail.isBlank()) continue
                val id =
                    row.optLong("trackId")
                        .takeIf { it > 0 }
                        ?.toString()
                        ?: row.optLong("collectionId").takeIf { it > 0 }?.toString()
                        ?: "cover-$i"
                if (any { it.id == id }) continue
                add(
                    CoverCandidate(
                        id = id,
                        title = row.text("trackName"),
                        artist = row.text("artistName"),
                        album = row.text("collectionName"),
                        artworkUrl = upgradeArtwork(thumbnail),
                        thumbnailUrl = upgradeArtwork(thumbnail).replace("600x600bb", "100x100bb"),
                    )
                )
            }
        }
    }

    internal fun detectImageMime(bytes: ByteArray): String? {
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        )
            return "image/jpeg"
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        )
            return "image/png"
        return null
    }

    private suspend fun bytes(url: String, limit: Int = MAX_IMAGE_BYTES): ByteArray =
        withContext(Dispatchers.IO) {
            val parsed = URL(url)
            require(parsed.protocol == "https" || parsed.protocol == "http") { "Dirección no válida" }
            val connection = parsed.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 8000
                connection.readTimeout = 15000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("Accept", "image/jpeg,image/png;q=0.9,*/*;q=0.5")
                connection.setRequestProperty("User-Agent", USER_AGENT)
                if (connection.responseCode != HttpURLConnection.HTTP_OK)
                    throw IOException("HTTP " + connection.responseCode)
                val out = ByteArrayOutputStream()
                connection.inputStream.use { input ->
                    val buffer = ByteArray(16384)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (out.size() + count > limit) throw IOException("Imagen demasiado grande")
                        out.write(buffer, 0, count)
                    }
                }
                out.toByteArray()
            } finally {
                connection.disconnect()
            }
        }

    suspend fun search(query: String): List<CoverCandidate> =
        withContext(Dispatchers.IO) {
            val connection = url(query).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 8000
                connection.readTimeout = 12000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("User-Agent", USER_AGENT)
                if (connection.responseCode != HttpURLConnection.HTTP_OK)
                    throw IOException("iTunes HTTP " + connection.responseCode)
                connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                    parse(it.readText())
                }
            } finally {
                connection.disconnect()
            }
        }

    suspend fun download(candidate: CoverCandidate): DownloadedCover {
        val data = bytes(candidate.artworkUrl, MAX_IMAGE_BYTES)
        require(data.isNotEmpty()) { "La carátula está vacía" }
        val mime = detectImageMime(data) ?: error("La imagen descargada no es JPEG ni PNG")
        return DownloadedCover(data, mime)
    }

    suspend fun thumbnail(url: String): ByteArray =
        bytes(url, 1_500_000).also { require(it.isNotEmpty()) }
}
