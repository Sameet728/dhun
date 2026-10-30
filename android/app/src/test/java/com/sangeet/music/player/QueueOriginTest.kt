package com.sangeet.music.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The auto-queue exists so the music never stops: whatever list the listener
 * started from, the tail keeps being filled with what the engine judges similar.
 */
class QueueOriginTest {

    @Test
    fun `every origin keeps the queue going`() {
        QueueOrigin.entries.forEach { origin ->
            assertTrue("$origin would go silent", origin.continuous)
        }
    }
}

class EndlessQueueTrimTest {

    @Test
    fun `a queue under the ceiling keeps its played tracks`() {
        assertEquals(0, PlayerManager.playedHeadTrimDrop(size = 120, current = 60))
    }

    @Test
    fun `overflow beyond the ceiling is dropped from the played head`() {
        val drop = PlayerManager.playedHeadTrimDrop(size = 260, current = 200)
        assertEquals(20, drop)
    }

    @Test
    fun `the playhead never moves out from under the playing song`() {
        val drop = PlayerManager.playedHeadTrimDrop(size = 1_000, current = 5)
        assertEquals(0, drop)
    }

    @Test
    fun `recent history stays reachable from the previous button`() {
        val drop = PlayerManager.playedHeadTrimDrop(size = 260, current = 18)
        assertEquals(6, drop)
    }
}

/**
 * What a long session may offer again decides whether the queue is truly endless:
 * reserving every played track eventually starves the source pools and silences
 * the music, so only the upcoming tail and the most recent listens are off limits.
 */
class EndlessQueueReservationTest {

    private val ids = (0 until 240).map { "song$it" }

    @Test
    fun `everything ahead of the playhead stays reserved`() {
        val reserved = PlayerManager.reservedForTail(ids, current = 100)
        (101 until 240).forEach { assertTrue("song$it", reserved.contains("song$it")) }
    }

    @Test
    fun `the last few listens are held back so nothing repeats at once`() {
        val reserved = PlayerManager.reservedForTail(ids, current = 100)
        (90 until 100).forEach { assertTrue("song$it", reserved.contains("song$it")) }
    }

    @Test
    fun `a track from early in a long session can come back`() {
        val reserved = PlayerManager.reservedForTail(ids, current = 200)
        assertFalse("starving the pool would end the queue", reserved.contains("song0"))
        assertFalse(reserved.contains("song150"))
    }

    @Test
    fun `the start of a session reserves the whole list`() {
        val short = ids.take(8)
        assertEquals(short.toSet(), PlayerManager.reservedForTail(short, current = 0))
    }
}
