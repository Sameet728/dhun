package com.sangeet.music.data

import com.sangeet.music.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryStoreTest {

    private fun song(id: String, title: String = "Song $id") = Song(
        id = id,
        title = title,
        artist = "Artist",
        durationSeconds = 210,
        thumbnailUrl = "https://img/$id.jpg",
        streamUrl = ""
    )

    @Test
    fun `album and catalog round trip`() {
        val catalog = listOf(song("a"), song("b")).associateBy { it.id }
        val restoredCatalog = LibraryStore.parseCatalog(LibraryStore.serializeCatalog(catalog))
        assertEquals(catalog, restoredCatalog)

        val album = Album(
            id = "album_1",
            name = "Night drive",
            songIds = listOf("a", "b"),
            createdAt = 123L,
            coverSongId = "b"
        )
        val restored = LibraryStore.parseAlbums(LibraryStore.serializeAlbums(listOf(album)))
        assertEquals(1, restored?.size)
        val decoded = restored!!.first()
        assertEquals("album_1", decoded.id)
        assertEquals("Night drive", decoded.name)
        assertEquals(listOf("a", "b"), decoded.songIds)
        assertEquals(123L, decoded.createdAt)
        assertEquals("b", decoded.coverSongId)
    }

    @Test
    fun `corrupt payloads are rejected instead of crashing`() {
        assertNull(LibraryStore.parseAlbums("{\"not\":\"an array\""))
        assertNull(LibraryStore.parseCatalog("definitely not json"))
        assertTrue(LibraryStore.parseAlbums(null)!!.isEmpty())
        assertTrue(LibraryStore.parseCatalog("")!!.isEmpty())
    }

    @Test
    fun `duplicate liked and nameless albums are dropped`() {
        val first = Album("album_1", "One", listOf("a", "a", "b"), 1L, null)
        val duplicateId = Album("album_1", "Duplicate", listOf("c"), 2L, null)
        val liked = Album(LibraryStore.LIKED_ALBUM_ID, "Liked", listOf("a"), 3L, null)
        val nameless = Album("album_2", "   ", listOf("b"), 4L, null)

        val parsed = LibraryStore.parseAlbums(
            LibraryStore.serializeAlbums(listOf(first, duplicateId, liked, nameless))
        )!!

        assertEquals(1, parsed.size)
        assertEquals("One", parsed[0].name)
        assertEquals(listOf("a", "b"), parsed[0].songIds)
    }

    @Test
    fun `missing song ids resolve in album order`() {
        val catalog = mapOf("a" to song("a"), "c" to song("c"))
        val album = Album(
            id = "album_1",
            name = "Mix",
            songIds = listOf("a", "gone", "c"),
            createdAt = 0L,
            coverSongId = null
        )

        assertEquals(
            listOf("a", "c"),
            LibraryStore.resolveAlbumSongs(album, catalog).map { it.id }
        )
    }

    @Test
    fun `catalog parsing skips entries without id or title`() {
        val raw = """
            [
              {"id":"a","title":"First","artist":"X"},
              {"id":"","title":"No id"},
              {"id":"c"},
              {"id":"b","title":"Second","artist":"Y"}
            ]
        """.trimIndent()

        val parsed = LibraryStore.parseCatalog(raw)!!
        assertEquals(setOf("a", "b"), parsed.keys)
        assertEquals("First", parsed["a"]?.title)
    }

    @Test
    fun `library id list keeps order and survives a bad write`() {
        val ids = LibraryStore.parseAddedSongs("""["b","a","b","c"]""")!!
        assertEquals(listOf("b", "a", "c"), ids)

        assertEquals(emptyList<String>(), LibraryStore.parseAddedSongs(""))
        assertNull(LibraryStore.parseAddedSongs("{ not json"))
    }
}
