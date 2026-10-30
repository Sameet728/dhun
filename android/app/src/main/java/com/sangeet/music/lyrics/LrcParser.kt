package com.sangeet.music.lyrics

/**
 * Minimal LRC parser. LRCLIB stores community-submitted timestamps, so files
 * vary: some use `[mm:ss.xx]`, some `[mm:ss:xx]`, some put several stamps on a
 * single line, and a few carry an `[offset:...]` adjustment. Anything that is
 * not a timestamp (title/artist metadata) is ignored instead of being shown as
 * a lyric line.
 */
private val TIMESTAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
private val OFFSET_TAG = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)

private const val MAX_LINES = 1500
private const val MAX_LINE_CHARS = 400

fun parseLrc(raw: String?): List<SyncedLyricLine> {
    if (raw.isNullOrBlank()) return emptyList()

    val offsetMs = OFFSET_TAG.find(raw)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    val lines = mutableListOf<SyncedLyricLine>()
    val seen = HashSet<Pair<Long, String>>()

    raw.lineSequence().forEach { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty()) return@forEach

        val stamps = TIMESTAMP.findAll(line).toList()
        if (stamps.isEmpty()) return@forEach

        val text = TIMESTAMP.replace(line, " ")
            .trim()
            .take(MAX_LINE_CHARS)
        if (text.isEmpty()) return@forEach

        for (stamp in stamps) {
            val minutes = stamp.groupValues[1].toLongOrNull() ?: continue
            val seconds = stamp.groupValues[2].toLongOrNull() ?: continue
            if (seconds > 59) continue

            val fractionRaw = stamp.groupValues[3]
            val fractionMs = when (fractionRaw.length) {
                0 -> 0L
                1 -> fractionRaw.toLongOrNull()?.times(100) ?: 0L
                2 -> fractionRaw.toLongOrNull()?.times(10) ?: 0L
                else -> fractionRaw.take(3).padEnd(3, '0').toLongOrNull() ?: 0L
            }

            val timeMs = (minutes * 60 + seconds) * 1000L + fractionMs + offsetMs
            if (timeMs < 0) continue
            if (seen.add(timeMs to text)) {
                lines.add(SyncedLyricLine(timeMs, text))
            }
        }
    }

    return lines.sortedBy { it.timeMs }.take(MAX_LINES)
}

/**
 * Index of the last line whose timestamp is at or before [positionMs].
 * Returns -1 while the track is still before the first line.
 */
fun activeLineIndex(lines: List<SyncedLyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    var low = 0
    var high = lines.size - 1
    var result = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (lines[mid].timeMs <= positionMs) {
            result = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return result
}
