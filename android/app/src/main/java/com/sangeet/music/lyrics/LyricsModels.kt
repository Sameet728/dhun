package com.sangeet.music.lyrics

import androidx.compose.runtime.Immutable

@Immutable
data class SyncedLyricLine(
    val timeMs: Long,
    val text: String
)

enum class LyricsSource(val displayName: String) {
    LRCLIB("LRCLIB"),
    LYRICS_OVH("lyrics.ovh")
}

sealed interface LyricsContent {
    data class Synced(
        val lines: List<SyncedLyricLine>,
        val source: LyricsSource
    ) : LyricsContent

    data class Plain(
        val text: String,
        val source: LyricsSource
    ) : LyricsContent

    data class Instrumental(val source: LyricsSource) : LyricsContent
}

sealed interface LyricsLoad {
    data class Loaded(
        val content: LyricsContent,
        val fromCache: Boolean,
        val fetchedAt: Long
    ) : LyricsLoad

    data object NotFound : LyricsLoad
    data object OfflineNoCache : LyricsLoad
}
