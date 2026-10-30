package com.sangeet.music.recommendation

import com.sangeet.music.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalClassifierTest {

    private fun song(id: String, title: String, artist: String = "Artist") =
        Song(id = id, title = title, artist = artist)

    @Test
    fun `a source filter chip is retrieval evidence`() {
        val signals = SignalClassifier.forCandidate(
            song("a", "Kesariya"),
            Retrieval.Radio(seedId = "seed", filterLabel = "Chill"),
            emptyList()
        )
        val calm = signals.moods.first { it.mood == Mood.CALM }
        assertEquals(SignalSource.RETRIEVAL_CONTEXT, calm.source)
        assertEquals(0.85f, calm.score, 0.001f)
        assertEquals(Energy.LOW, signals.energy?.energy)
    }

    @Test
    fun `a label stated about the track outranks the session chip`() {
        val signals = SignalClassifier.forCandidate(
            song("b", "O Re Saathi"),
            Retrieval.Radio("seed", "Romance"),
            listOf("romantic")
        )
        val romantic = signals.moods.first { it.mood == Mood.ROMANTIC }
        assertEquals(SignalSource.SOURCE_TAG, romantic.source)
    }

    @Test
    fun `what dhun searched for is intent, never a source statement`() {
        val signals = SignalClassifier.forCandidate(
            song("c", "Blinding Lights"),
            Retrieval.Search("chill english songs", intentMood = Mood.CALM, intentLanguage = "English"),
            emptyList()
        )
        assertTrue(signals.moods.all { it.source == SignalSource.QUERY_INTENT })
        assertTrue(signals.languages.all { it.source == SignalSource.QUERY_INTENT })
        assertFalse(signals.languages.first().canGate)
        assertNull(signals.energy)
    }

    @Test
    fun `devanagari is shared so no single language may claim it`() {
        val signals = SignalClassifier.forCandidate(
            song("d", "तुम ही हो"),
            Retrieval.Library,
            emptyList()
        )
        val script = signals.languages.filter { it.source == SignalSource.SCRIPT }
        assertEquals(listOf("Hindi", "Marathi", "Bhojpuri"), script.map { it.language })
        assertTrue(script.all { it.score < TrackSignals.STRICT_GATE_MIN })
    }

    @Test
    fun `gurmukhi names one language`() {
        val signals = SignalClassifier.forCandidate(
            song("e", "ਲਾਹੋਰਾ"),
            Retrieval.Library,
            emptyList()
        )
        val punjabi = signals.languages.first { it.language == "Punjabi" }
        assertEquals(SignalSource.SCRIPT, punjabi.source)
        assertTrue(punjabi.score >= TrackSignals.STRICT_GATE_MIN)
    }

    @Test
    fun `an unrecognised filter label is dropped instead of guessed`() {
        val signals = SignalClassifier.forCandidate(
            song("f", "Some Track"),
            Retrieval.Radio("seed", "Viral 2026 mashup"),
            emptyList()
        )
        assertTrue(signals.moods.isEmpty())
        assertNull(signals.energy)
    }
}
