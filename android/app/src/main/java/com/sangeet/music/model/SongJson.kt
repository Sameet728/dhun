package com.sangeet.music.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * The single place a [Song] crosses into storage.
 *
 * History, the saved queue and the library catalogue each used to own their
 * own field list, and one of them quietly dropped duration — so a restored
 * track showed no length. Serializing here keeps every stored snapshot able to
 * carry the full catalogue record, and old payloads still load because each
 * field falls back to a default.
 */
fun Song.toJsonObject(): JSONObject = JSONObject().apply {
    put("id", id)
    put("title", title)
    put("artist", artist)
    put("durationSeconds", durationSeconds)
    put("thumbnailUrl", thumbnailUrl)
    put("streamUrl", streamUrl)
    if (albumName.isNotEmpty()) put("albumName", albumName)
    if (albumId.isNotEmpty()) put("albumId", albumId)
    if (artistIds.isNotEmpty()) put("artistIds", JSONArray(artistIds))
    if (releaseYear > 0) put("releaseYear", releaseYear)
    if (playCount > 0) put("playCount", playCount)
    if (musicVideoType.isNotEmpty()) put("musicVideoType", musicVideoType)
    if (resultType.isNotEmpty()) put("resultType", resultType)
}

fun songFromJson(obj: JSONObject): Song? {
    val id = obj.optString("id").trim()
    val title = obj.optString("title").trim()
    if (id.isEmpty() || title.isEmpty()) return null
    return Song(
        id = id,
        title = title,
        artist = cleanArtistName(obj.optString("artist", "Unknown")),
        durationSeconds = obj.optLong("durationSeconds", 0L).coerceIn(0L, 86_400L),
        thumbnailUrl = obj.optString("thumbnailUrl", ""),
        streamUrl = obj.optString("streamUrl", ""),
        albumName = obj.optString("albumName", "").trim(),
        albumId = obj.optString("albumId", "").trim(),
        artistIds = obj.optJSONArray("artistIds").stringValues(),
        releaseYear = obj.optInt("releaseYear", 0).coerceIn(0, 2100),
        playCount = obj.optLong("playCount", 0L).coerceAtLeast(0L),
        musicVideoType = obj.optString("musicVideoType", "").trim(),
        resultType = obj.optString("resultType", "").trim()
    )
}

private fun JSONArray?.stringValues(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { optString(it).trim() }.filter { it.isNotEmpty() }
}
