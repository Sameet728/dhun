package com.sangeet.music.api

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Fixtures are trimmed from live YouTube Music search and radio payloads, so
 * these assert what the source really sends rather than what we assume.
 */
class InnerTubeParserTest {

    private val searchRow = JSONObject(
        """
        {
          "playlistItemData": { "videoId": "fsiPzT50ZiM" },
          "thumbnail": {
            "musicThumbnailRenderer": {
              "thumbnail": { "thumbnails": [ { "url": "https://i.ytimg.com/vi/fsiPzT50ZiM=h100" } ] }
            }
          },
          "flexColumns": [
            {
              "musicResponsiveListItemFlexColumnRenderer": {
                "text": { "runs": [ { "text": "Tum Hi Ho",
                  "navigationEndpoint": { "watchEndpoint": { "videoId": "fsiPzT50ZiM",
                    "watchEndpointMusicSupportedConfigs": { "watchEndpointMusicConfig": {
                      "musicVideoType": "MUSIC_VIDEO_TYPE_ATV" } } } } } ] }
              }
            },
            {
              "musicResponsiveListItemFlexColumnRenderer": {
                "text": { "runs": [
                  { "text": "Song" },
                  { "text": " • " },
                  { "text": "Arijit Singh", "navigationEndpoint": { "browseEndpoint": {
                    "browseId": "UCDxKh1gFWeYsqePvgVzmPoQ",
                    "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": {
                      "pageType": "MUSIC_PAGE_TYPE_ARTIST" } } } } }
                ] }
              }
            },
            {
              "musicResponsiveListItemFlexColumnRenderer": {
                "text": { "runs": [ { "text": "1.2B plays" } ] }
              }
            }
          ]
        }
        """.trimIndent()
    )

    private val radioRow = JSONObject(
        """
        {
          "title": { "runs": [ { "text": "Chahun Main Ya Naa" } ] },
          "lengthText": { "runs": [ { "text": "5:05" } ] },
          "navigationEndpoint": { "watchEndpoint": { "videoId": "NPC-9hYbkLE" } },
          "thumbnail": { "thumbnails": [ { "url": "https://yt3.example.com/art=w60-h60" } ] },
          "longBylineText": { "runs": [
            { "text": "Palak Muchhal", "navigationEndpoint": { "browseEndpoint": {
              "browseId": "UCE2Nm1Ep8Dz4vwnOc6xXqBQ",
              "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": {
                "pageType": "MUSIC_PAGE_TYPE_ARTIST" } } } } },
            { "text": " & " },
            { "text": "Arijit Singh", "navigationEndpoint": { "browseEndpoint": {
              "browseId": "UCDxKh1gFWeYsqePvgVzmPoQ",
              "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": {
                "pageType": "MUSIC_PAGE_TYPE_ARTIST" } } } } },
            { "text": " • " },
            { "text": "Aashiqui 2", "navigationEndpoint": { "browseEndpoint": {
              "browseId": "MPREb_E4GfUXfDfhy",
              "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": {
                "pageType": "MUSIC_PAGE_TYPE_ALBUM" } } } } },
            { "text": " • " },
            { "text": "2013" }
          ] }
        }
        """.trimIndent()
    )

    @Test
    fun `search row keeps plays artist id and official-audio flag`() {
        val song = InnerTubeParser.searchRow(searchRow)!!
        assertEquals("fsiPzT50ZiM", song.id)
        assertEquals("Tum Hi Ho", song.title)
        assertEquals("Arijit Singh", song.artist)
        assertEquals(listOf("UCDxKh1gFWeYsqePvgVzmPoQ"), song.artistIds)
        assertEquals(1_200_000_000L, song.playCount)
        assertEquals("Song", song.resultType)
        assertEquals("ATV", song.musicVideoType)
    }

    @Test
    fun `radio row splits credited artists album and year`() {
        val song = InnerTubeParser.radioRow(radioRow)!!
        assertEquals("NPC-9hYbkLE", song.id)
        assertEquals(listOf("Palak Muchhal", "Arijit Singh"), song.artist.split(", "))
        assertEquals(305L, song.durationSeconds)
        assertEquals("Aashiqui 2", song.albumName)
        assertEquals("MPREb_E4GfUXfDfhy", song.albumId)
        assertEquals(2013, song.releaseYear)
        assertEquals(
            listOf("UCE2Nm1Ep8Dz4vwnOc6xXqBQ", "UCDxKh1gFWeYsqePvgVzmPoQ"),
            song.artistIds
        )
    }

    @Test
    fun `a year never becomes an artist name`() {
        val cells = listOf(
            BylineCell("Arijit Singh"),
            BylineCell(" • "),
            BylineCell("2013")
        )
        val parsed = InnerTubeParser.byline(cells)
        assertEquals(listOf("Arijit Singh"), parsed.artistNames)
        assertEquals(2013, parsed.releaseYear)
    }

    @Test
    fun `counts of every unit parse without swallowing the track`() {
        assertEquals(439_000_000L, InnerTubeParser.byline(listOf(BylineCell("439M plays"))).playCount)
        assertEquals(503_000_000L, InnerTubeParser.byline(listOf(BylineCell("503M views"))).viewCount)
        assertEquals(
            1_234L,
            InnerTubeParser.byline(listOf(BylineCell("1,234 views"))).viewCount
        )
    }

    @Test
    fun `album and artist rows are not offered as playable songs`() {
        val albumRow = JSONObject(
            """
            {
              "playlistItemData": { "videoId": "abc" },
              "flexColumns": [
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Aashiqui 2" } ] } } },
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Album" } ] } } }
              ]
            }
            """.trimIndent()
        )
        assertNull(InnerTubeParser.searchRow(albumRow))
    }

    @Test
    fun `an albums filter row reads as an album page`() {
        // Trimmed from a live "Albums" filter response for the query "party".
        val row = JSONObject(
            """
            {
              "navigationEndpoint": { "browseEndpoint": {
                "browseId": "MPREb_f164ouVfKLO",
                "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": {
                  "pageType": "MUSIC_PAGE_TYPE_ALBUM" } } } },
              "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [
                { "url": "https://yt3.googleusercontent.com/art=w60-h60-l90-rj" },
                { "url": "https://yt3.googleusercontent.com/art=w544-h544-l90-rj" } ] } } },
              "flexColumns": [
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                  { "text": "2010s Party Hits" } ] } } },
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                  { "text": "Album" }, { "text": " • " },
                  { "text": "Various Artists" }, { "text": " • " },
                  { "text": "2023" } ] } } }
              ]
            }
            """.trimIndent()
        )
        val album = InnerTubeParser.albumRow(row)
        assertEquals("MPREb_f164ouVfKLO", album?.id)
        assertEquals("2010s Party Hits", album?.title)
        assertEquals("Various Artists", album?.artist)
        assertEquals("Album", album?.kind)
        assertEquals(2023, album?.year)
        // The row said nothing about how many tracks it holds.
        assertEquals(0, album?.trackCount)
        assertEquals("https://yt3.googleusercontent.com/art=w544-h544-l90-rj", album?.thumbnailUrl)
    }

    @Test
    fun `every artist of a compilation byline survives`() {
        val row = JSONObject(
            """
            {
              "navigationEndpoint": { "browseEndpoint": {
                "browseId": "MPREb_multi",
                "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": {
                  "pageType": "MUSIC_PAGE_TYPE_ALBUM" } } } },
              "flexColumns": [
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                  { "text": "Marathi DJ Party Mix" } ] } } },
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                  { "text": "Album" }, { "text": " • " },
                  { "text": "Ajay-Atul", "navigationEndpoint": { "browseEndpoint": {
                    "browseId": "UCydVTh4ercN", "browseEndpointContextSupportedConfigs": {
                      "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ARTIST" } } } } },
                  { "text": ", " },
                  { "text": "Avadhoot Gupte", "navigationEndpoint": { "browseEndpoint": {
                    "browseId": "UCG23kuLBdi0", "browseEndpointContextSupportedConfigs": {
                      "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ARTIST" } } } } },
                  { "text": " • " }, { "text": "2026" } ] } } }
              ]
            }
            """.trimIndent()
        )
        val album = InnerTubeParser.albumRow(row)
        assertEquals("Ajay-Atul, Avadhoot Gupte", album?.artist)
        assertEquals(2026, album?.year)
    }

    @Test
    fun `a row without an album page is not an album`() {
        val songRow = JSONObject(
            """
            {
              "navigationEndpoint": { "watchEndpoint": { "videoId": "fsiPzT50ZiM" } },
              "flexColumns": [
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                  { "text": "Tum Hi Ho" } ] } } }
              ]
            }
            """.trimIndent()
        )
        assertNull(InnerTubeParser.albumRow(songRow))
    }

    @Test
    fun `an album header reports only what the source printed`() {
        // Trimmed from a live browse response for MPREb_f164ouVfKLO.
        val header = JSONObject(
            """
            {
              "title": { "runs": [ { "text": "2010s Party Hits" } ] },
              "subtitle": { "runs": [ { "text": "Album" }, { "text": " • " }, { "text": "2023" } ] },
              "straplineTextOne": { "runs": [ { "text": "Various Artists" } ] },
              "secondSubtitle": { "runs": [
                { "text": "17 songs" }, { "text": " • " }, { "text": "1 hour, 5 minutes" } ] },
              "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [
                { "url": "https://yt3.googleusercontent.com/art=w120-h120-l90-rj" },
                { "url": "https://yt3.googleusercontent.com/art=w544-h544-l90-rj" } ] } } }
            }
            """.trimIndent()
        )
        val album = InnerTubeParser.albumHeader(header, "MPREb_f164ouVfKLO")
        assertEquals("2010s Party Hits", album.title)
        assertEquals("Various Artists", album.artist)
        assertEquals("Album", album.kind)
        assertEquals(2023, album.year)
        assertEquals(17, album.trackCount)
        assertEquals("https://yt3.googleusercontent.com/art=w544-h544-l90-rj", album.thumbnailUrl)
    }

    @Test
    fun `radio filter tokens are read verbatim from the chip`() {
        val root = JSONObject(
            """
            { "contents": { "x": { "chipCloudChipRenderer": {
              "text": { "runs": [ { "text": "Romance" } ] },
              "navigationEndpoint": { "queueUpdateCommand": { "fetchContentsCommand": {
                "watchEndpoint": { "playlistId": "RDATmdvfsiPzT50ZiM", "params": "ggU4Q2hK" }
              } } }
            } } } }
            """.trimIndent()
        )
        val filters = InnerTubeParser.radioFilters(root)
        assertEquals(1, filters.size)
        assertEquals("Romance", filters[0].label)
        assertEquals("RDATmdvfsiPzT50ZiM", filters[0].playlistId)
        assertEquals("ggU4Q2hK", filters[0].params)
    }

    @Test
    fun `the save chip is never treated as a filter`() {
        val root = JSONObject(
            """
            { "chipCloudChipRenderer": {
              "text": { "runs": [ { "text": "Save" } ] },
              "navigationEndpoint": { "queueUpdateCommand": { "fetchContentsCommand": {
                "watchEndpoint": { "playlistId": "X", "params": "Y" }
              } } }
            } }
            """.trimIndent()
        )
        assertEquals(0, InnerTubeParser.radioFilters(root).size)
    }
}
