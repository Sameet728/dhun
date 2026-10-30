package com.sangeet.music.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongTextTest {

    @Test
    fun `parses minute second durations`() {
        assertEquals(225L, parseDurationSeconds("3:45"))
        assertEquals(754L, parseDurationSeconds("12:34"))
        assertEquals(59L, parseDurationSeconds("0:59"))
    }

    @Test
    fun `parses hour durations`() {
        assertEquals(3_723L, parseDurationSeconds("1:02:03"))
    }

    @Test
    fun `rejects invalid durations`() {
        assertNull(parseDurationSeconds(""))
        assertNull(parseDurationSeconds("0:00"))
        assertNull(parseDurationSeconds("3:99"))
        assertNull(parseDurationSeconds("1:99:00"))
        assertNull(parseDurationSeconds("2024"))
        assertNull(parseDurationSeconds("1,234"))
        assertNull(parseDurationSeconds("views"))
        assertNull(parseDurationSeconds("3:45:00:00"))
    }
}
