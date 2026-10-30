package com.sangeet.music.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * These URL shapes were read off the source: a `googleusercontent` thumbnail serves
 * any size asked of it, while a `ytimg` frame only serves its named rungs — a custom
 * size appended to one of those answers 404.
 */
class ArtworkUrlsTest {

    private val videoId = "y6nQQFafqkk"
    private val yt3 = "https://yt3.googleusercontent.com/FO8iQ5KR3oeDb4h8tA58LiVvkKou=w720-h720-l90-rj"

    @Test
    fun `a googleusercontent thumbnail is asked for the size the view needs`() {
        assertEquals(
            "https://yt3.googleusercontent.com/FO8iQ5KR3oeDb4h8tA58LiVvkKou=w1280-h1280-l90-rj",
            ArtworkUrls.upgrade(yt3, videoId, size = 1280)
        )
    }

    @Test
    fun `a square request keeps the crop flags the source URL carried`() {
        val upgraded = ArtworkUrls.upgrade(
            "https://yt3.googleusercontent.com/abc=s100-c", videoId, size = 720
        )
        assertEquals("https://yt3.googleusercontent.com/abc=s720-c", upgraded)
    }

    @Test
    fun `a video frame moves up to the highest rung instead of being resized`() {
        assertEquals(
            "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg",
            ArtworkUrls.upgrade("https://i.ytimg.com/vi/$videoId/hqdefault.jpg", videoId, 1280)
        )
        assertEquals(
            "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg",
            ArtworkUrls.upgrade("https://i.ytimg.com/vi/$videoId/mqdefault.jpg", videoId)
        )
    }

    @Test
    fun `no custom size is ever asked of a ytimg rung`() {
        val upgraded = ArtworkUrls.upgrade(
            "https://i.ytimg.com/vi/$videoId/sddefault.jpg", videoId, size = 1280
        )
        assertFalse(upgraded, upgraded.contains("=w"))
        assertFalse(upgraded, upgraded.contains("=s"))
    }

    @Test
    fun `a signed frame keeps the signature it was served with`() {
        val signed = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg?sqp=-oaymwEW&rs=AMzJL3k"
        assertEquals(
            "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg?sqp=-oaymwEW&rs=AMzJL3k",
            ArtworkUrls.upgrade(signed, videoId)
        )
    }

    @Test
    fun `a song with no thumbnail at all still gets its own frame`() {
        assertEquals(
            "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg",
            ArtworkUrls.upgrade("", videoId)
        )
    }

    @Test
    fun `the ladder walks down from the rung asked for and drops the signature`() {
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/$videoId/hq720.jpg",
                "https://i.ytimg.com/vi/$videoId/sddefault.jpg",
                "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                "https://i.ytimg.com/vi/$videoId/mqdefault.jpg",
                "https://i.ytimg.com/vi/$videoId/default.jpg"
            ),
            ArtworkUrls.rungFallbacks(
                "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg?sqp=-oaymwEW&rs=AMzJL3k"
            )
        )
    }

    @Test
    fun `the smallest rung has nowhere left to fall back to`() {
        assertTrue(
            ArtworkUrls.rungFallbacks("https://i.ytimg.com/vi/$videoId/default.jpg").isEmpty()
        )
    }

    @Test
    fun `a resizable source url has no ladder`() {
        assertTrue(ArtworkUrls.rungFallbacks(yt3).isEmpty())
    }
}
