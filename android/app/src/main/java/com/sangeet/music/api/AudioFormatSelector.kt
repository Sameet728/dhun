package com.sangeet.music.api

import kotlin.math.abs

data class AudioStream(
    val url: String,
    val mimeType: String,
    val bitrate: Int
)

/**
 * Picks the stream that matches the user's quality choice. Selection only —
 * formats are never transcoded or invented.
 */
fun selectAudioFormat(
    formats: List<AudioStream>,
    targetKbps: Int?
): AudioStream? {
    if (formats.isEmpty()) return null
    if (targetKbps == null) return formats.maxByOrNull { it.bitrate }
    return formats.minWithOrNull(
        compareBy<AudioStream> { abs(it.bitrate - targetKbps) }.thenBy { it.bitrate }
    )
}
