package com.sangeet.music.api

/**
 * The two shapes artwork arrives in, and how to ask each for a bigger copy.
 *
 * A `googleusercontent` URL carries its size in a trailing `=w-h` directive and will
 * serve any resolution from the original upload, so the directive is rewritten. A
 * `ytimg` video frame is fixed to named rungs — asking one for a custom size answers
 * 404 — so the rung itself moves up to the highest one the source may hold, and the
 * ladder below it is what a load falls back through when that rung is absent.
 */
object ArtworkUrls {

    private val THUMB_WH = Regex("""=w\d+-h\d+""")
    private val THUMB_SIZE = Regex("""=s\d+""")
    private val THUMB_RUNG = Regex(
        """/vi/([\w-]{11})/(?:default|[0-3]|mqdefault|mq[123]|hqdefault|hq[123]|hq720|sddefault|sd[123])\.jpg"""
    )
    private val YTIMG_RUNG = Regex(
        """/vi/([\w-]{11})/(maxresdefault|hq720|sddefault|hqdefault|mqdefault|default)\.jpg"""
    )
    private val RUNG_LADDER =
        listOf("maxresdefault", "hq720", "sddefault", "hqdefault", "mqdefault", "default")

    fun upgrade(rawUrl: String, videoId: String, size: Int = 720): String {
        if (rawUrl.isEmpty()) return "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg"
        val sized = rawUrl
            .replace(THUMB_WH, "=w$size-h$size")
            .replace(THUMB_SIZE, "=s$size")
        return THUMB_RUNG.replace(sized) { match -> "/vi/${match.groupValues[1]}/maxresdefault.jpg" }
    }

    /**
     * Smaller copies of one video frame, largest first. The signed query a rung
     * carries belongs to that rung, so the fallbacks drop it and ask for the plain
     * file instead.
     */
    fun rungFallbacks(url: String): List<String> {
        val match = YTIMG_RUNG.find(url) ?: return emptyList()
        val videoId = match.groupValues[1]
        val index = RUNG_LADDER.indexOf(match.groupValues[2])
        if (index < 0 || index == RUNG_LADDER.lastIndex) return emptyList()
        return RUNG_LADDER.drop(index + 1).map { "https://i.ytimg.com/vi/$videoId/$it.jpg" }
    }
}
