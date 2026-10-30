package com.sangeet.music.api

import com.sangeet.music.model.Song

/**
 * How much of a search result set can honestly be revealed past the first page.
 *
 * The search endpoint answers with a fixed set of rows and no continuation
 * token, so there is no "next page" to request. The only deeper water is the
 * filter chips the same response carries, and of those only Songs and Videos
 * hold rows this app can play. A "view more" page therefore walks those slices
 * once each and merges them into what is already on screen; when they run out
 * the catalogue has nothing more for the query and the UI says so rather than
 * inventing rows.
 */
object SearchSlices {

    /** Tracks revealed by one "view more" tap. */
    const val PAGE_SIZE = 10

    /** Rows of the "Songs" chip: the default page plus roughly 18 more tracks. */
    const val SONGS = "EgWKAQIIAWoQEAQQAxAFEAkQChAVEA4QEA=="

    /** Rows of the "Videos" chip: official videos, most of them absent above. */
    const val VIDEOS = "EgWKAQIQAWoQEAQQAxAFEAkQChAVEA4QEA=="

    /**
     * Rows of the "Albums" chip. Category queries ("party", "lofi") return far
     * more compilations than the mixed page shows, because its rows are almost
     * all singles. This is the token the source's own chip carries, read from a
     * live results header and replayed verbatim.
     */
    const val ALBUMS = "EgWKAQIYAWoSEA4QAxAQEAQQCRAFEAoQFRAR"

    /** The slices still worth asking for once the unfiltered page is in hand. */
    val afterFirstPage: List<String> = listOf(SONGS, VIDEOS)

    /**
     * Appends [incoming] to [existing] and drops anything already on screen.
     * The same recording reappears in a later slice under a different video id
     * — a song cut down to a lyric video — so title and artist identify a
     * track as well as the id does.
     */
    fun merge(existing: List<Song>, incoming: List<Song>): List<Song> {
        val seen = HashSet<String>()
        existing.forEach { seen.addAll(keysOf(it)) }
        val out = existing.toMutableList()
        incoming.forEach { song ->
            val keys = keysOf(song)
            if (keys.any { it in seen }) return@forEach
            seen.addAll(keys)
            out.add(song)
        }
        return out
    }

    private fun keysOf(song: Song): List<String> {
        val keys = ArrayList<String>(2)
        if (song.id.isNotBlank()) keys.add("id:" + song.id)
        val title = song.title.trim().lowercase()
        if (title.isNotEmpty()) keys.add("track:$title/${song.artist.trim().lowercase()}")
        return keys
    }
}
