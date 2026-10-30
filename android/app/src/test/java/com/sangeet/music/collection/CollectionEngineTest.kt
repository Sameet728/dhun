package com.sangeet.music.collection

import com.sangeet.music.model.Song
import com.sangeet.music.model.songFromJson
import com.sangeet.music.model.toJsonObject
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A saved track list is what a collection shows before the network answers, so a
 * corrupt payload must degrade to "nothing cached" rather than a blank album.
 */
class CollectionEngineTest {

    private fun payload(vararg titles: String): String = JSONArray().apply {
        titles.forEach { title ->
            put(Song(id = "vid_$title", title = title, artist = "Artist").toJsonObject())
        }
    }.toString()

    @Test
    fun `cached tracks keep their order`() {
        val tracks = CollectionEngine.parseTracks(payload("one", "two", "three"))
        assertEquals(listOf("one", "two", "three"), tracks.map { it.title })
    }

    @Test
    fun `a repeated id is stored once and keeps the fresher row`() {
        val raw = JSONArray().apply {
            put(Song(id = "same", title = "First", artist = "A", durationSeconds = 100L).toJsonObject())
            put(Song(id = "same", title = "First", artist = "A", durationSeconds = 240L).toJsonObject())
            put(Song(id = "other", title = "Second", artist = "B").toJsonObject())
        }.toString()
        val tracks = CollectionEngine.parseTracks(raw)
        assertEquals(listOf("First", "Second"), tracks.map { it.title })
        assertEquals(240L, tracks.first { it.id == "same" }.durationSeconds)
    }

    @Test
    fun `missing and malformed payloads read as no cache`() {
        assertTrue(CollectionEngine.parseTracks(null).isEmpty())
        assertTrue(CollectionEngine.parseTracks("   ").isEmpty())
        assertTrue(CollectionEngine.parseTracks("not json at all").isEmpty())
        assertTrue(CollectionEngine.parseTracks("""{"id":"a"}""").isEmpty())
    }

    @Test
    fun `rows the source never completed are skipped, not crashed on`() {
        val raw = """
            [{"id":"a","title":"Kept","artist":"A"},{"nope":1},{"id":"","title":"No id"},
             {"id":"b","title":"","artist":"B"}]
        """.trimIndent()
        assertEquals(listOf("Kept"), CollectionEngine.parseTracks(raw).map { it.title })
    }

    @Test
    fun `a round trip preserves the fields a track needs to play`() {
        val song = Song(
            id = "abc123",
            title = "Kesariya",
            artist = "Arijit Singh",
            durationSeconds = 267L,
            thumbnailUrl = "https://example.com/art.jpg",
            albumName = "Brahmastra",
            releaseYear = 2022,
            musicVideoType = "ATV",
            resultType = "Song"
        )
        assertEquals(song, songFromJson(song.toJsonObject()))
    }

    @Test
    fun `a payload without a title is not a song`() {
        assertNull(
            songFromJson(
                org.json.JSONObject().apply {
                    put("id", "abc")
                    put("artist", "A")
                }
            )
        )
    }
}
