package com.sangeet.music.api

import com.sangeet.music.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The search endpoint hands back a fixed set of rows with no continuation token,
 * so the only real "next page" is another filter chip of the same query. These
 * tests pin the shape of that walk and the de-duplication it depends on.
 */
class SearchSlicesTest {

    private fun song(
        id: String,
        title: String,
        artist: String,
        duration: Long = 200L
    ) = Song(id = id, title = title, artist = artist, durationSeconds = duration)

    @Test
    fun `a page reveals ten songs`() {
        assertEquals(10, SearchSlices.PAGE_SIZE)
    }

    @Test
    fun `only the two filters that carry playable rows are queued`() {
        assertEquals(listOf(SearchSlices.SONGS, SearchSlices.VIDEOS), SearchSlices.afterFirstPage)
        assertTrue(SearchSlices.afterFirstPage.none { it.isBlank() })
    }

    @Test
    fun `a song that reappears in the next slice is not shown twice`() {
        val first = listOf(song("aaaa", "Channa", "Pritam", 210L))
        val next = listOf(song("aaaa", "Channa", "Pritam", 210L), song("bbbb", "Akh Jute", "Asees", 190L))
        assertEquals(listOf("aaaa", "bbbb"), SearchSlices.merge(first, next).map { it.id })
    }

    @Test
    fun `the same recording under a different video id still counts as one song`() {
        val first = listOf(song("aaaa", "Tum Hi Ho", "Arijit Singh"))
        val next = listOf(song("zzzz", "Tum Hi Ho", "Arijit Singh"))
        assertEquals(listOf("aaaa"), SearchSlices.merge(first, next).map { it.id })
    }

    @Test
    fun `credits are compared without case or spacing`() {
        val first = listOf(song("aaaa", "  Channa Ve ", "Vikor PRABHAKAR"))
        val next = listOf(song("bbbb", "channa ve", "Vikor Prabhakar"))
        assertEquals(listOf("aaaa"), SearchSlices.merge(first, next).map { it.id })
    }

    @Test
    fun `the first slice keeps its order and later ones only append`() {
        val first = listOf(song("a1", "One", "X"), song("a2", "Two", "X"))
        val next = listOf(song("b9", "Nine", "Y"), song("a1", "One", "X"))
        assertEquals(listOf("a1", "a2", "b9"), SearchSlices.merge(first, next).map { it.id })
    }

    @Test
    fun `rows with nothing to compare are kept rather than merged away`() {
        val first = listOf(song("", "", ""))
        val next = listOf(song("", "", ""), song("c3", "", ""))
        assertEquals(3, SearchSlices.merge(first, next).size)
    }

    @Test
    fun `merging never mutates the page already on screen`() {
        val first = mutableListOf(song("a1", "One", "X"))
        val next = listOf(song("b2", "Two", "Y"))
        val merged = SearchSlices.merge(first, next)
        assertEquals(listOf("a1", "b2"), merged.map { it.id })
        assertEquals(listOf("a1"), first.map { it.id })
    }
}
