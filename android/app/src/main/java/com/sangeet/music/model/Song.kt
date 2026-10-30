package com.sangeet.music.model

import androidx.compose.runtime.Immutable

/**
 * One playable track as the catalogue actually describes it.
 *
 * Every field here is read straight from a source response; nothing is guessed.
 * A zero or blank value means the source did not supply that field, and the
 * recommendation layers must treat it as missing rather than as a known fact.
 * Derived signals (language, mood, energy) live in TrackProfile, which records
 * how each was obtained and with what confidence.
 */
@Immutable
data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val durationSeconds: Long = 0,
    val thumbnailUrl: String = "",
    val streamUrl: String = "",
    val albumName: String = "",
    val albumId: String = "",
    /** Channel ids of the credited artists, in credit order. Real, from the source. */
    val artistIds: List<String> = emptyList(),
    /** Four-digit release year, or 0 when the source did not state one. */
    val releaseYear: Int = 0,
    /** "1.2B plays" style count, or 0 when the source reported none. */
    val playCount: Long = 0,
    /** ATV (official audio), OMV (official music video), LIVE or blank. */
    val musicVideoType: String = "",
    /** Row kind the source labelled this result with: Song, Video, Live… */
    val resultType: String = ""
) {
    val primaryArtistId: String get() = artistIds.firstOrNull().orEmpty()

    val isOfficialAudio: Boolean get() = musicVideoType.equals("ATV", ignoreCase = true)
}
