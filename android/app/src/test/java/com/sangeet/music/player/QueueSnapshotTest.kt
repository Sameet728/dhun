package com.sangeet.music.player

import com.sangeet.music.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class QueueSnapshotTest {

    private val songs = listOf(
        Song("a1", "First", "Artist One", 210L, "https://art/1.jpg"),
        Song("b2", "Second", "Artist Two", 180L, "https://art/2.jpg"),
        Song("c3", "Third", "Artist Three", 240L)
    )

    @Test
    fun `round trips queue, position, shuffle and repeat`() {
        val raw = serializeQueueSnapshot(
            songs = songs,
            index = 2,
            positionMs = 42_500L,
            shuffle = true,
            repeatMode = 2
        )

        val snapshot = parseQueueSnapshot(raw)

        assertNotNull(snapshot)
        assertEquals(songs, snapshot?.songs)
        assertEquals(2, snapshot?.index)
        assertEquals(42_500L, snapshot?.positionMs)
        assertEquals(true, snapshot?.shuffle)
        assertEquals(2, snapshot?.repeatMode)
    }

    @Test
    fun `clamps out of range values`() {
        val raw = serializeQueueSnapshot(
            songs = songs,
            index = 99,
            positionMs = -500L,
            shuffle = false,
            repeatMode = 9
        )

        val snapshot = parseQueueSnapshot(raw)

        assertEquals(2, snapshot?.index)
        assertEquals(0L, snapshot?.positionMs)
        assertEquals(2, snapshot?.repeatMode)
        assertFalse(snapshot?.shuffle ?: true)
    }

    @Test
    fun `skips invalid songs and duplicate ids`() {
        val raw = """
            {
              "version": 1,
              "songs": [
                {"id": "a1", "title": "First", "artist": "A"},
                {"id": "a1", "title": "Duplicate", "artist": "A"},
                {"id": "", "title": "No id"},
                {"id": "b2", "title": ""},
                {"id": "c3", "title": "Third", "durationSeconds": 300}
              ],
              "index": 4,
              "positionMs": 5000,
              "shuffle": false,
              "repeat": 1
            }
        """.trimIndent()

        val snapshot = parseQueueSnapshot(raw)

        assertEquals(2, snapshot?.songs?.size)
        assertEquals(listOf("a1", "c3"), snapshot?.songs?.map { it.id })
        assertEquals(1, snapshot?.index)
        assertEquals(300L, snapshot?.songs?.last()?.durationSeconds)
    }

    @Test
    fun `rejects empty, corrupt and stale snapshots`() {
        assertNull(parseQueueSnapshot(null))
        assertNull(parseQueueSnapshot(""))
        assertNull(parseQueueSnapshot("not json"))
        assertNull(parseQueueSnapshot("""{"version":1,"songs":[]}"""))
        assertNull(parseQueueSnapshot("""{"version":99,"songs":[{"id":"a","title":"A"}]}"""))
        assertNull(parseQueueSnapshot("""{"version":1}"""))
    }
}
