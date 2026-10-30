package com.sangeet.music.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioFormatSelectorTest {

    private fun stream(bitrate: Int, suffix: String = "$bitrate") =
        AudioStream(url = "https://example.invalid/$suffix", mimeType = "audio/webm", bitrate = bitrate)

    private val formats = listOf(stream(48), stream(128), stream(160), stream(256))

    @Test
    fun emptyFormatsReturnsNull() {
        assertNull(selectAudioFormat(emptyList(), targetKbps = null))
        assertNull(selectAudioFormat(emptyList(), targetKbps = 128))
    }

    @Test
    fun nullTargetPicksHighestBitrate() {
        assertEquals(256, selectAudioFormat(formats, targetKbps = null)?.bitrate)
    }

    @Test
    fun dataSaverPicksLowestBitrate() {
        assertEquals(48, selectAudioFormat(formats, targetKbps = 0)?.bitrate)
    }

    @Test
    fun balancedPicksClosestTo128() {
        assertEquals(128, selectAudioFormat(formats, targetKbps = 128)?.bitrate)
    }

    @Test
    fun targetBetweenFormatsPicksClosest() {
        assertEquals(128, selectAudioFormat(formats, targetKbps = 100)?.bitrate)
        assertEquals(160, selectAudioFormat(formats, targetKbps = 150)?.bitrate)
    }

    @Test
    fun tieBreaksTowardLowerBitrate() {
        // 80 is 16 kbps away from both 64 and 96; the lower bitrate wins the tie.
        assertEquals(64, selectAudioFormat(listOf(stream(64), stream(96)), targetKbps = 80)?.bitrate)
        assertEquals(64, selectAudioFormat(listOf(stream(64), stream(96)), targetKbps = 0)?.bitrate)
    }

    @Test
    fun singleFormatIsAlwaysReturned() {
        val single = listOf(stream(192))
        assertEquals(192, selectAudioFormat(single, targetKbps = null)?.bitrate)
        assertEquals(192, selectAudioFormat(single, targetKbps = 0)?.bitrate)
        assertEquals(192, selectAudioFormat(single, targetKbps = 320)?.bitrate)
    }
}
