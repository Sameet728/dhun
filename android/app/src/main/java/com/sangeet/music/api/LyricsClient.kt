package com.sangeet.music.api

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Lyrics come from the free lyrics.ovh catalogue. There is no time-synced
 * timeline available there, so lyrics are presented as full text rather than
 * pretending to follow the playhead.
 */
object LyricsClient {
    private const val TAG = "LyricsClient"
    private const val BASE_URL = "https://api.lyrics.ovh/v1"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetch(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val cleanArtist = artist.split(",").firstOrNull()?.trim().orEmpty()
        if (cleanArtist.isEmpty() || title.isBlank()) return@withContext null

        val titles = listOf(cleanSongTitle(title), title.trim()).distinct()
        for (candidate in titles) {
            val lyrics = request(cleanArtist, candidate)
            if (lyrics != null) return@withContext lyrics
        }
        null
    }

    private fun request(artist: String, title: String): String? {
        return try {
            val url = "$BASE_URL/${encode(artist)}/${encode(title)}"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Dhun/1.0 (Android)")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val lyrics = JSONObject(body).optString("lyrics", "")
                    .replace("\r\n", "\n")
                    .trim()
                lyrics.ifEmpty { null }
            }
        } catch (e: Exception) {
            Log.d(TAG, "No lyrics for $artist - $title: ${e.message}")
            null
        }
    }

    private fun cleanSongTitle(raw: String): String {
        return raw
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\[[^]]*]"), " ")
            .replace(
                Regex(
                    "(?i)\\b(official|lyric|lyrical|video|audio|visualizer|remaster(ed)?|" +
                        "full song|hd|4k|feat\\.?|ft\\.?|with lyrics)\\b"
                ),
                " "
            )
            .substringBefore("|")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
