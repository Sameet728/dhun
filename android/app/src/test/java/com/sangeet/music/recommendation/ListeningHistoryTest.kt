package com.sangeet.music.recommendation

import com.sangeet.music.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ListeningHistoryTest {

    private fun song(id: String) = Song(id = id, title = "Track $id", artist = "Artist $id")

    @Before
    fun clearLog() {
        ListeningHistory.clear()
    }

    @Test
    fun `an open ended recent limit does not pre-size a giant array`() {
        // Asking for "everything" used to size the backing list by the limit
        // itself, so ART tried to allocate gigabytes and the feed came back as
        // "check your connection".
        repeat(3) { index ->
            ListeningHistory.record(
                song("t$index"), EventKind.COMPLETED, 200_000L, 200_000L, atMs = 1_000L * index
            )
        }
        assertEquals(3, ListeningHistory.recent(Int.MAX_VALUE).size)
        assertEquals(3, ListeningHistory.recent().size)
    }

    @Test
    fun `recent returns the newest distinct track first`() {
        repeat(3) { index ->
            ListeningHistory.record(
                song(if (index == 2) "old" else "track$index"),
                EventKind.COMPLETED,
                200_000L,
                200_000L,
                atMs = 1_000L * index
            )
        }
        assertEquals(listOf("old", "track1", "track0"), ListeningHistory.recent(5).map { it.id })
    }

    @Test
    fun `taste stays cold until the listener has really heard a few tracks`() {
        assertTrue(ListeningHistory.profile { TrackSignals.EMPTY }.isColdStart)
        repeat(TasteProfile.COLD_START_SAMPLES) { index ->
            ListeningHistory.record(
                song("t$index"), EventKind.COMPLETED, 200_000L, 200_000L, atMs = 1_000L * index
            )
        }
        val profile = ListeningHistory.profile { TrackSignals.EMPTY }
        assertEquals(TasteProfile.COLD_START_SAMPLES, profile.sampleSize)
        assertTrue(!profile.isColdStart)
    }

    @Test
    fun `a track with no evidence adds no language to the taste profile`() {
        ListeningHistory.record(
            song("t"), EventKind.COMPLETED, 200_000L, 200_000L, atMs = System.currentTimeMillis()
        )
        val profile = ListeningHistory.profile { TrackSignals.EMPTY }
        assertTrue(profile.languageWeights.isEmpty())
        assertTrue(profile.moodWeights.isEmpty())
    }
}
