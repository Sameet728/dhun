package com.sangeet.music.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun `sorts timestamps and keeps their text`() {
        val lines = parseLrc(
            """
            [00:20.00]Second line
            [00:05.50]First line
            [00:32.10]Third line
            """.trimIndent()
        )

        assertEquals(3, lines.size)
        assertEquals(5_500L, lines[0].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals(20_000L, lines[1].timeMs)
        assertEquals(32_100L, lines[2].timeMs)
    }

    @Test
    fun `expands multiple timestamps on one line`() {
        val lines = parseLrc("[00:10.00][01:00.00]Chorus")

        assertEquals(2, lines.size)
        assertEquals(listOf(10_000L, 60_000L), lines.map { it.timeMs })
        assertTrue(lines.all { it.text == "Chorus" })
    }

    @Test
    fun `accepts colon fractions and three digit milliseconds`() {
        val lines = parseLrc(
            """
            [00:01:50]Colon fraction
            [00:02.123]Milliseconds
            [00:03]No fraction
            """.trimIndent()
        )

        assertEquals(3, lines.size)
        assertEquals(1_500L, lines[0].timeMs)
        assertEquals(2_123L, lines[1].timeMs)
        assertEquals(3_000L, lines[2].timeMs)
    }

    @Test
    fun `applies offset and drops negative timestamps`() {
        val lines = parseLrc(
            """
            [offset:-500]
            [00:00.20]Too early
            [00:02.00]Adjusted
            """.trimIndent()
        )

        assertEquals(1, lines.size)
        assertEquals(1_500L, lines[0].timeMs)
    }

    @Test
    fun `ignores metadata blank and duplicate lines`() {
        val lines = parseLrc(
            """
            [ar:Some Artist]
            [ti:Some Song]
            [offset:0]

            [00:10.00]Keep me
            [00:10.00]Keep me
            [00:12.00]
            [00:15.00]Keep me too
            """.trimIndent()
        )

        assertEquals(2, lines.size)
        assertEquals(listOf("Keep me", "Keep me too"), lines.map { it.text })
    }

    @Test
    fun `caps pathological files`() {
        val raw = buildString {
            repeat(2_000) { index ->
                append("[")
                append(String.format("%02d:%02d.00", index / 60, index % 60))
                append("]Line ")
                append(index)
                append("\n")
            }
        }

        assertEquals(1_500, parseLrc(raw).size)
    }

    @Test
    fun `activeLineIndex follows playback position`() {
        val lines = listOf(
            SyncedLyricLine(1_000L, "one"),
            SyncedLyricLine(5_000L, "two"),
            SyncedLyricLine(9_000L, "three")
        )

        assertEquals(-1, activeLineIndex(lines, 0L))
        assertEquals(-1, activeLineIndex(lines, 999L))
        assertEquals(0, activeLineIndex(lines, 1_000L))
        assertEquals(0, activeLineIndex(lines, 4_999L))
        assertEquals(1, activeLineIndex(lines, 6_000L))
        assertEquals(2, activeLineIndex(lines, 60_000L))
        assertEquals(-1, activeLineIndex(emptyList(), 10_000L))
    }
}
