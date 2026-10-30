package com.sangeet.music.model

import java.util.Calendar
import java.util.Locale

private val VIEW_COUNT = Regex(
    """^\d[\d,.]*\s*[kmb]?\s*views?$""",
    RegexOption.IGNORE_CASE
)

private val DATE_TOKEN = Regex(
    """^(?:(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\s+\d{1,2}(?:,?\s*\d{4})?|\d{1,2}\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*(?:\s+\d{4})?|\d{4})$""",
    RegexOption.IGNORE_CASE
)

private val DURATION_TOKEN = Regex("""^\d{1,2}:\d{2}(?::\d{2})?$""")

private val NON_MUSIC_TITLE = Regex(
    """\b(trailer|teaser|reaction|review|interview|making of|behind the scenes|podcast|episode|unboxing|vlog|gameplay|walkthrough|full movie|movie clip|expectations?)\b""",
    RegexOption.IGNORE_CASE
)

fun isViewCountToken(raw: String): Boolean = VIEW_COUNT.matches(raw.trim())

/**
 * Parses `mm:ss` or `h:mm:ss` search-result tokens into seconds. Returns null
 * for anything that is not a plausible duration.
 */
fun parseDurationSeconds(raw: String): Long? {
    val trimmed = raw.trim()
    if (!DURATION_TOKEN.matches(trimmed)) return null
    val parts = trimmed.split(":").map { it.toLongOrNull() ?: return null }
    if (parts.last() > 59) return null
    val seconds = when (parts.size) {
        2 -> parts[0] * 60 + parts[1]
        3 -> {
            if (parts[1] > 59) return null
            parts[0] * 3600 + parts[1] * 60 + parts[2]
        }
        else -> return null
    }
    return seconds.takeIf { it > 0 }
}

fun cleanArtistName(raw: String): String {
    val parts = raw.split(",")
        .map { it.trim() }
        .filter {
            it.isNotEmpty() &&
                !isViewCountToken(it) &&
                !DATE_TOKEN.matches(it) &&
                !DURATION_TOKEN.matches(it)
        }
    return parts.joinToString(", ").ifEmpty { "Unknown" }
}

fun isLikelyNonMusic(title: String): Boolean = NON_MUSIC_TITLE.containsMatchIn(title)

fun List<Song>.musicOnly(): List<Song> =
    filterNot { isLikelyNonMusic(it.title) || isLikelyNonMusic(it.artist) }

private val TITLE_BRACKETS = Regex("""[\(\[].*?[\)\]]""")
private val TITLE_FEATURING = Regex("""\b(feat|ft|featuring)\.?\s+.*$""")
private val TITLE_VERSION_NOISE = Regex(
    """\b(eclipsa audio|slowed|reverb|remix|lofi|lo-fi|lyrical|lyric video|audio|video|8d|sped up|nightcore|instrumental|karaoke|cover)\b"""
)
private val TITLE_NON_ALNUM = Regex("""[^a-z0-9]+""")

/**
 * Normalized title used to spot the same recording under different video ids.
 *
 * The source returns a music video, a lyric video, an "Eclipsa audio" and a
 * slowed + reverb upload for one song, each with its own id. Without this key a
 * queue can play four copies of the same track and a shelf can look full while
 * repeating itself.
 */
fun recordingKey(song: Song): String {
    val title = song.title.lowercase()
        .substringBefore('|')
        .replace(TITLE_BRACKETS, " ")
        .replace(TITLE_FEATURING, " ")
        .replace(TITLE_VERSION_NOISE, " ")
        .replace(TITLE_NON_ALNUM, " ")
        .trim()
    return title.ifEmpty { song.id }
}

/** Primary credited artist, normalized for grouping. */
fun primaryArtist(song: Song): String =
    song.artist.split(",").firstOrNull()?.trim().orEmpty()
        .ifEmpty { "Unknown" }
        .lowercase()

/**
 * What the source actually stated about this track, as a one-line badge.
 *
 * Browse rows used to alternate "Popular now" and "New release" by row position,
 * which told the listener nothing. This says only what the catalogue really said
 * about this specific track, and falls back to the credit when it said nothing.
 */
fun Song.evidenceTag(): String = when {
    releaseYear >= currentYear() - 1 -> "New release · $releaseYear"
    playCount > 0L -> "${compactCount(playCount)} plays"
    isOfficialAudio -> "Official audio"
    resultType.isNotBlank() -> resultType
    else -> primaryArtist(this)
}

fun compactCount(value: Long): String = when {
    value >= 1_000_000_000L -> formatOne(value / 1_000_000_000.0) + "B"
    value >= 1_000_000L -> formatOne(value / 1_000_000.0) + "M"
    value >= 1_000L -> formatOne(value / 1_000.0) + "K"
    else -> value.toString()
}

private fun formatOne(value: Double): String = String.format(Locale.US, "%.1f", value)

private fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)
