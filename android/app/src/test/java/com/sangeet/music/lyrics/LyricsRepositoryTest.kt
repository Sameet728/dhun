package com.sangeet.music.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsRepositoryTest {

    @Test
    fun `scores an exact match highest`() {
        val candidate = LyricsSearchCandidate(
            trackName = "Midnight City",
            artistName = "M83",
            durationSeconds = 243L,
            hasSynced = true
        )

        val score = scoreLyricsCandidate(
            candidate = candidate,
            title = "Midnight City",
            artist = "M83",
            durationSeconds = 244L
        )

        assertEquals(160, score)
    }

    @Test
    fun `accepts title containment with artist match`() {
        val candidate = LyricsSearchCandidate(
            trackName = "Midnight City Remix",
            artistName = "M83",
            durationSeconds = 0L,
            hasSynced = false
        )

        val score = scoreLyricsCandidate(
            candidate = candidate,
            title = "Midnight City",
            artist = "M83",
            durationSeconds = 243L
        )

        assertEquals(70, score)
    }

    @Test
    fun `rejects unrelated titles`() {
        val candidate = LyricsSearchCandidate(
            trackName = "Completely Different",
            artistName = "M83",
            durationSeconds = 243L,
            hasSynced = true
        )

        assertEquals(
            0,
            scoreLyricsCandidate(candidate, "Midnight City", "M83", 243L)
        )
    }

    @Test
    fun `normalizes punctuation and video noise`() {
        assertEquals(
            "midnight city",
            normalizeLyricsText("Midnight City (Official Video)")
        )
        assertEquals(
            "hum hum",
            normalizeLyricsText("HUM. & HUM [Lyrics]")
        )
        assertEquals(
            "tum hi ho",
            normalizeLyricsText("Tum Hi Ho (feat. Arijit Singh)")
        )
    }

    @Test
    fun `serializes and restores synced lyrics`() {
        val cached = CachedLyrics(
            source = LyricsSource.LRCLIB,
            fetchedAt = 1_700_000_000_000L,
            instrumental = false,
            syncedLines = listOf(
                SyncedLyricLine(1_000L, "first"),
                SyncedLyricLine(4_500L, "second")
            ),
            plainText = "first\nsecond"
        )

        val restored = LyricsRepository.parseCache(LyricsRepository.serializeCache(cached))

        assertNotNull(restored)
        assertEquals(LyricsSource.LRCLIB, restored?.source)
        assertEquals(1_700_000_000_000L, restored?.fetchedAt)
        assertEquals(cached.syncedLines, restored?.syncedLines)
        assertEquals("first\nsecond", restored?.plainText)
    }

    @Test
    fun `serializes and restores plain lyrics`() {
        val cached = CachedLyrics(
            source = LyricsSource.LYRICS_OVH,
            fetchedAt = 42L,
            instrumental = false,
            syncedLines = emptyList(),
            plainText = "Just words"
        )

        val restored = LyricsRepository.parseCache(LyricsRepository.serializeCache(cached))

        assertNotNull(restored)
        assertEquals(LyricsSource.LYRICS_OVH, restored?.source)
        assertEquals("Just words", restored?.plainText)
        assertEquals(0, restored?.syncedLines?.size)
    }

    @Test
    fun `serializes instrumental records without text`() {
        val cached = CachedLyrics(
            source = LyricsSource.LRCLIB,
            fetchedAt = 7L,
            instrumental = true,
            syncedLines = emptyList(),
            plainText = ""
        )

        val restored = LyricsRepository.parseCache(LyricsRepository.serializeCache(cached))

        assertEquals(true, restored?.instrumental)
        assertEquals(LyricsContent.Instrumental(LyricsSource.LRCLIB), restored?.toContent())
    }

    @Test
    fun `rejects corrupt or stale cache payloads`() {
        assertNull(LyricsRepository.parseCache(null))
        assertNull(LyricsRepository.parseCache(""))
        assertNull(LyricsRepository.parseCache("not json"))
        assertNull(
            LyricsRepository.parseCache(
                """{"version":99,"source":"LRCLIB","plain":"text"}"""
            )
        )
        assertNull(
            LyricsRepository.parseCache(
                """{"version":1,"source":"LRCLIB","instrumental":false}"""
            )
        )
    }
}
