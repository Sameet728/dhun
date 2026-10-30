package com.sangeet.music.api

import com.sangeet.music.model.Song
import com.sangeet.music.model.cleanArtistName
import com.sangeet.music.model.parseDurationSeconds
import org.json.JSONArray
import org.json.JSONObject

/**
 * A mood, language or era filter the source attached to a radio session.
 * [playlistId] and [params] are replayed verbatim, so Dhun never invents a
 * token it was not given.
 */
data class RadioFilter(
    val label: String,
    val playlistId: String,
    val params: String
)

/**
 * An album the catalogue actually named. [kind] and [year] are whatever the
 * source printed in its own byline ("Album", "Single", 2023) and [trackCount]
 * is how many tracks it claims — every one of them 0 or empty when the row did
 * not say, so the UI can never claim more than the source gave.
 */
data class AlbumHit(
    val id: String,
    val title: String,
    val artist: String = "",
    val kind: String = "",
    val year: Int = 0,
    val trackCount: Int = 0,
    val thumbnailUrl: String = ""
)

/** One text run from a byline, with the channel or album page it points at. */
internal data class BylineCell(
    val text: String,
    val browseId: String = "",
    val pageType: String = ""
)

/**
 * Turns InnerTube cells into track metadata.
 *
 * Search and radio responses carry album names, album ids, release years,
 * artist channel ids and real play counts inside the same byline strings the
 * app used to flatten into "artist". This keeps every fragment as what it is
 * and never fills a gap it did not find: an absent year stays 0, an absent
 * count stays 0.
 *
 * Pure org.json, so these rules are unit-testable off the device.
 */
internal object InnerTubeParser {
    private val RESULT_TYPES = listOf("Song", "Video", "Live", "Album", "Artist", "Playlist", "Episode")
    private val UNPLAYABLE_TYPES = setOf("Album", "Artist", "Playlist", "Episode")
    private val SEPARATOR = Regex("""\s*•\s*""")
    private val MULTI_ARTIST = Regex("""\s*(?:,|&|\band\b)\s*""", RegexOption.IGNORE_CASE)
    private val YEAR = Regex("""^(19|20)\d{2}$""")
    private val COUNT = Regex("""^([\d][\d,.]*)\s*([kmbKMB])?\s*(plays?|views?|likes?)$""")
    private val SONG_COUNT = Regex("""([\d,.]+)\s*songs?\b""", RegexOption.IGNORE_CASE)
    private val ALBUM_ID_PREFIX = "MPREb_"

    data class Byline(
        val artistNames: List<String> = emptyList(),
        val artistIds: List<String> = emptyList(),
        val albumName: String = "",
        val albumId: String = "",
        val releaseYear: Int = 0,
        val playCount: Long = 0,
        val viewCount: Long = 0,
        val durationSeconds: Long = 0,
        val resultType: String = ""
    )

    fun radioFilters(root: JSONObject): List<RadioFilter> {
        val seen = HashSet<String>()
        return renderers(root, "chipCloudChipRenderer").mapNotNull { chip ->
            val label = chip.optJSONObject("text")?.optJSONArray("runs")?.joinText()?.trim().orEmpty()
            if (label.isEmpty() || label.equals("Save", ignoreCase = true)) return@mapNotNull null
            val endpoint = chip.optJSONObject("navigationEndpoint")
                ?.optJSONObject("queueUpdateCommand")
                ?.optJSONObject("fetchContentsCommand")
                ?.optJSONObject("watchEndpoint") ?: return@mapNotNull null
            val playlistId = endpoint.optString("playlistId")
            val params = endpoint.optString("params")
            if (playlistId.isEmpty() || params.isEmpty()) return@mapNotNull null
            if (!seen.add(playlistId)) return@mapNotNull null
            RadioFilter(label, playlistId, params)
        }
    }

    /** One `musicResponsiveListItemRenderer` row, or null when unusable. */
    fun searchRow(row: JSONObject): Song? {
        val columns = row.optJSONArray("flexColumns") ?: return null
        val title = columns.optJSONObject(0)?.flexColumnRuns()?.joinText()?.trim().orEmpty()
        if (title.isEmpty()) return null

        val cells = ArrayList<BylineCell>()
        for (index in 1 until columns.length()) {
            // Each flex column is its own cell group; without a break marker the
            // last artist of one column swallows the plays cell of the next.
            if (cells.isNotEmpty()) cells += BylineCell(" • ")
            columns.optJSONObject(index)?.flexColumnRuns()?.let { cells.addAll(it.toCells()) }
        }
        val videoId = row.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
            .ifEmpty {
                row.optJSONObject("overlay")
                    ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                    ?.optJSONObject("content")
                    ?.optJSONObject("musicPlayButtonRenderer")
                    ?.optJSONObject("playNavigationEndpoint")
                    ?.optJSONObject("watchEndpoint")
                    ?.optString("videoId")
                    .orEmpty()
            }
        if (videoId.isEmpty()) return null

        val parsed = byline(cells)
        if (parsed.resultType in UNPLAYABLE_TYPES) return null

        return Song(
            id = videoId,
            title = title,
            artist = parsed.artistNames.joinToString(", ").ifEmpty { "Unknown" },
            durationSeconds = parsed.durationSeconds,
            thumbnailUrl = thumbnailOf(row),
            albumName = parsed.albumName,
            albumId = parsed.albumId,
            artistIds = parsed.artistIds,
            releaseYear = parsed.releaseYear,
            playCount = parsed.playCount,
            musicVideoType = musicVideoTypeOf(row),
            resultType = parsed.resultType
        )
    }

    /**
     * One album row of the "Albums" search slice. Album rows navigate to a
     * browse page instead of a video, so they carry no video id and [searchRow]
     * can never return them.
     */
    fun albumRow(row: JSONObject): AlbumHit? {
        val browse = row.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            ?: return null
        val id = browse.optString("browseId")
        val pageType = browse
            .optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType")
            .orEmpty()
        if (!id.startsWith(ALBUM_ID_PREFIX) && !pageType.contains("ALBUM")) return null

        val columns = row.optJSONArray("flexColumns") ?: return null
        val title = columns.optJSONObject(0)?.flexColumnRuns()?.joinText()?.trim().orEmpty()
        if (title.isEmpty()) return null

        val cells = ArrayList<BylineCell>()
        for (index in 1 until columns.length()) {
            if (cells.isNotEmpty()) cells += BylineCell(" • ")
            columns.optJSONObject(index)?.flexColumnRuns()?.let { cells.addAll(it.toCells()) }
        }
        val parsed = byline(cells)
        return AlbumHit(
            id = id,
            title = title,
            artist = parsed.artistNames.joinToString(", "),
            kind = parsed.resultType,
            year = parsed.releaseYear,
            thumbnailUrl = thumbnailOf(row)
        )
    }

    /**
     * The header of an album browse page. It answers with a different renderer
     * than the rows below it: the name, the artist line, "Album • 2023" and
     * "17 songs • 1 hour, 5 minutes" all sit in their own runs.
     */
    fun albumHeader(header: JSONObject, albumId: String): AlbumHit {
        val title = header.optJSONObject("title")?.optJSONArray("runs")?.joinText()?.trim().orEmpty()
        val meta = byline(header.optJSONObject("subtitle")?.optJSONArray("runs")?.toCells().orEmpty())
        val strapline = byline(
            header.optJSONObject("straplineTextOne")?.optJSONArray("runs")?.toCells().orEmpty()
        )
        val second = header.optJSONObject("secondSubtitle")?.optJSONArray("runs")?.joinText().orEmpty()
        return AlbumHit(
            id = albumId,
            title = title,
            artist = strapline.artistNames.joinToString(", ").ifEmpty { meta.artistNames.joinToString(", ") },
            kind = meta.resultType,
            year = meta.releaseYear,
            trackCount = SONG_COUNT.find(second)?.groupValues?.get(1)
                ?.replace(",", "")?.toDoubleOrNull()?.toInt() ?: 0,
            thumbnailUrl = thumbnailOf(header)
        )
    }

    /** One `playlistPanelVideoRenderer` row from a radio response. */
    fun radioRow(row: JSONObject): Song? {
        val title = row.optJSONObject("title")?.optJSONArray("runs")?.joinText()?.trim().orEmpty()
        if (title.isEmpty()) return null
        val videoId = row.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            .orEmpty()
        if (videoId.isEmpty()) return null

        val cells = row.optJSONObject("longBylineText")?.optJSONArray("runs")?.toCells() ?: emptyList()
        val parsed = byline(cells)
        val duration = row.optJSONObject("lengthText")
            ?.optJSONArray("runs")
            ?.joinText()
            ?.trim()
            ?.let { parseDurationSeconds(it) }
            ?: 0L

        return Song(
            id = videoId,
            title = title,
            artist = parsed.artistNames.joinToString(", ").ifEmpty { "Unknown" },
            durationSeconds = duration,
            thumbnailUrl = thumbnailOf(row),
            albumName = parsed.albumName,
            albumId = parsed.albumId,
            artistIds = parsed.artistIds,
            releaseYear = parsed.releaseYear,
            playCount = parsed.playCount,
            musicVideoType = musicVideoTypeOf(row),
            resultType = parsed.resultType
        )
    }

    /**
     * Splits a byline into artist, album, year, count and duration fragments.
     * Runs tagged with an artist or album page always win; untagged text is
     * classified by shape, so "2013" is never read as an artist name.
     */
    internal fun byline(cells: List<BylineCell>): Byline {
        val state = MutableByline()
        for (fragment in segments(cells)) {
            val albumCell = fragment.firstOrNull { it.isAlbumPage() }
            val artistCells = fragment.filter { it.isArtistPage() }
            if (artistCells.isNotEmpty() || albumCell != null) {
                artistCells.forEach { cell ->
                    addArtists(cell.text, state.artists)
                    if (cell.browseId.isNotEmpty() && cell.browseId !in state.artistIds) {
                        state.artistIds += cell.browseId
                    }
                }
                if (albumCell != null && state.albumName.isEmpty()) {
                    state.albumName = albumCell.text.trim()
                    state.albumId = albumCell.browseId
                }
                continue
            }
            val text = fragment.joinToString("") { it.text }.trim()
            if (text.isNotEmpty()) state.classify(text, fragment.any { it.browseId.isNotEmpty() })
        }
        return Byline(
            artistNames = state.artists.toList(),
            artistIds = state.artistIds.toList(),
            albumName = state.albumName,
            albumId = state.albumId,
            releaseYear = state.year,
            playCount = state.plays,
            viewCount = state.views,
            durationSeconds = state.duration,
            resultType = state.resultType
        )
    }

    private class MutableByline {
        val artists = mutableListOf<String>()
        val artistIds = mutableListOf<String>()
        var albumName = ""
        var albumId = ""
        var year = 0
        var plays = 0L
        var views = 0L
        var duration = 0L
        var resultType = ""

        /** Shape decides: counts, years and durations can never become artist names. */
        fun classify(text: String, hasTaggedId: Boolean) {
            val count = COUNT.matchEntire(text)
            val seconds = if (count == null && !YEAR.matches(text)) parseDurationSeconds(text) else null
            when {
                count != null -> {
                    val value = scaledCount(count)
                    val metric = count.groupValues[3]
                    when {
                        plays == 0L && metric.contains("play", true) -> plays = value
                        views == 0L && metric.contains("view", true) -> views = value
                    }
                }

                YEAR.matches(text) -> if (year == 0) year = text.toInt()
                seconds != null -> if (duration == 0L) duration = seconds
                resultType.isEmpty() && RESULT_TYPES.any { it.equals(text, true) } ->
                    resultType = RESULT_TYPES.first { it.equals(text, true) }

                artists.isEmpty() && albumName.isEmpty() -> addArtists(text, artists)
                albumName.isEmpty() && hasTaggedId -> albumName = text
            }
        }
    }

    private fun scaledCount(match: MatchResult): Long {
        val digits = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return 0L
        val scale = when (match.groupValues[2].uppercase()) {
            "K" -> 1_000.0
            "M" -> 1_000_000.0
            "B" -> 1_000_000_000.0
            else -> 1.0
        }
        val value = digits * scale
        return if (value.isFinite() && value >= 0) value.toLong() else 0L
    }

    private fun segments(cells: List<BylineCell>): List<List<BylineCell>> {
        val out = mutableListOf<List<BylineCell>>()
        var current = mutableListOf<BylineCell>()
        for (cell in cells) {
            val parts = cell.text.split(SEPARATOR)
            if (parts.size == 1) {
                current += cell
                continue
            }
            if (parts.first().isNotBlank()) current += cell.copy(text = parts.first())
            if (current.isNotEmpty()) {
                out += current.toList()
                current = mutableListOf()
            }
            if (parts.last().isNotBlank()) current += cell.copy(text = parts.last())
        }
        if (current.isNotEmpty()) out += current
        return out
    }

    private fun addArtists(raw: String, into: MutableList<String>) {
        MULTI_ARTIST.split(raw).forEach { part ->
            val name = cleanArtistName(part).trim()
            if (name.isNotEmpty() && !name.equals("Unknown", true) && name !in into) into += name
        }
    }

    private fun BylineCell.isArtistPage(): Boolean =
        pageType.contains("ARTIST") || (browseId.startsWith("UC") && !isAlbumPage())

    private fun BylineCell.isAlbumPage(): Boolean =
        pageType.contains("ALBUM") || browseId.startsWith("MPREb_")

    private fun JSONArray.joinText(): String = buildString {
        for (index in 0 until length()) append(optJSONObject(index)?.optString("text").orEmpty())
    }

    private fun JSONArray.toCells(): List<BylineCell> = (0 until length()).mapNotNull { index ->
        val run = optJSONObject(index) ?: return@mapNotNull null
        val browse = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
        BylineCell(
            text = run.optString("text"),
            browseId = browse?.optString("browseId").orEmpty(),
            pageType = browse
                ?.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
                .orEmpty()
        )
    }

    private fun JSONObject.flexColumnRuns(): JSONArray? =
        optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")

    private fun thumbnailOf(row: JSONObject): String {
        val nested = row.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumbs = nested ?: row.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        if (thumbs == null || thumbs.length() == 0) return ""
        return thumbs.getJSONObject(thumbs.length() - 1).optString("url", "")
    }

    private fun musicVideoTypeOf(row: JSONObject): String {
        val endpoints = listOfNotNull(
            row.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint"),
            row.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint"),
            row.optJSONArray("flexColumns")?.optJSONObject(0)?.flexColumnRuns()?.let { runs ->
                (0 until runs.length())
                    .mapNotNull { runs.optJSONObject(it)?.optJSONObject("navigationEndpoint") }
                    .firstOrNull()
                    ?.optJSONObject("watchEndpoint")
            }
        )
        endpoints.forEach { endpoint ->
            val type = endpoint
                .optJSONObject("watchEndpointMusicSupportedConfigs")
                ?.optJSONObject("watchEndpointMusicConfig")
                ?.optString("musicVideoType")
                .orEmpty()
            if (type.isNotEmpty()) return type.removePrefix("MUSIC_VIDEO_TYPE_")
        }
        return ""
    }

    /** Depth-first collection: InnerTube nests the same renderer at varying depths. */
    fun renderers(root: JSONObject, typeName: String): List<JSONObject> {
        val found = mutableListOf<JSONObject>()
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    node.optJSONObject(typeName)?.let { found += it }
                    val keys = node.keys()
                    while (keys.hasNext()) walk(node.opt(keys.next()))
                }

                is JSONArray -> for (index in 0 until node.length()) walk(node.opt(index))
            }
        }
        walk(root)
        return found
    }

}
