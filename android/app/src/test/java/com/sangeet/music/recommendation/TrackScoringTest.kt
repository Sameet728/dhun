package com.sangeet.music.recommendation

import com.sangeet.music.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackScoringTest {

    private val hindi = LanguageSignal("Hindi", SignalSource.SOURCE_TAG, 1f)

    private fun score(
        song: Song,
        retrieval: Retrieval,
        signals: TrackSignals,
        intent: ListeningIntent,
        preferences: LanguagePreferences,
        listener: ListenerState
    ) = CandidateScorer.score(song, retrieval, signals, intent, preferences, listener)

    @Test
    fun `no evidence means no claim, not a guessed score`() {
        val scored = score(
            song = Song("x", "Track", "Artist"),
            retrieval = Retrieval.Library,
            signals = TrackSignals(trackId = "x"),
            intent = ListeningIntent.EMPTY,
            preferences = LanguagePreferences(prioritized = emptyList()),
            listener = ListenerState.EMPTY
        )
        assertTrue(scored.terms.isEmpty())
        assertEquals(0f, scored.total, 0.001f)
    }

    /**
     * A listener with enough history that every term the engine can fill is
     * filled: matching mood, learned mood and track affinity all at full weight.
     */
    private fun warmListener(trackId: String) = ListenerState(
        taste = TasteProfile(
            moodWeights = mapOf(Mood.CALM.label to 1f),
            trackAffinity = mapOf(trackId to 1f),
            sampleSize = TasteProfile.COLD_START_SAMPLES
        )
    )

    @Test
    fun `silence about mood costs nothing that a match earns`() {
        val intent = ListeningIntent(moods = listOf(Mood.CALM))
        val preferences = LanguagePreferences(prioritized = listOf("Hindi"))
        val song = Song("a", "Kesariya", "Arijit Singh")
        val listener = warmListener("a")
        val proven = TrackSignals(trackId = "a", languages = listOf(hindi))
        val calm = proven.copy(
            moods = listOf(MoodSignal(Mood.CALM, SignalSource.SOURCE_TAG, 1f))
        )
        val matched = score(song, Retrieval.Library, calm, intent, preferences, listener)
        val silent = score(song, Retrieval.Library, proven, intent, preferences, listener)
        assertNull(silent.term("mood"))
        assertEquals(1f, matched.term("mood")?.value ?: -1f, 0.001f)
        assertEquals(matched.total, silent.total, 0.001f)
    }

    @Test
    fun `a proven clash is punished where silence is not`() {
        val intent = ListeningIntent(moods = listOf(Mood.CALM))
        val preferences = LanguagePreferences(prioritized = listOf("Hindi"))
        val song = Song("b", "Kesariya", "Arijit Singh")
        val party = score(
            song,
            Retrieval.Library,
            TrackSignals(
                trackId = "b",
                languages = listOf(hindi),
                moods = listOf(MoodSignal(Mood.PARTY, SignalSource.SOURCE_TAG, 1f))
            ),
            intent,
            preferences,
            ListenerState.EMPTY
        )
        val mood = party.term("mood")
        assertEquals(0f, mood?.value ?: -1f, 0.001f)
        assertEquals("off-mood for this session", mood?.evidence)

        val silent = score(
            song,
            Retrieval.Library,
            TrackSignals(trackId = "b", languages = listOf(hindi)),
            intent,
            preferences,
            ListenerState.EMPTY
        )
        assertNull(silent.term("mood"))
        assertTrue(silent.total > party.total)
    }

    @Test
    fun `the seed radio session is the strongest similarity the source offers`() {
        val seed = Song("seed", "Pal", "Jubin Nautiyal")
        val intent = ListeningIntent(seed = seed)
        val preferences = LanguagePreferences(prioritized = listOf("Hindi"))
        val candidate = Song("c", "Raabta", "Arijit Singh")
        val signals = TrackSignals(trackId = "c", languages = listOf(hindi))

        val fromRadio = score(
            candidate,
            Retrieval.Radio(seedId = "seed", filterLabel = "Romance"),
            signals,
            intent,
            preferences,
            ListenerState.EMPTY
        )
        val fromSearch = score(
            candidate,
            Retrieval.Search("romantic hindi songs"),
            signals,
            intent,
            preferences,
            ListenerState.EMPTY
        )
        assertEquals(1f, fromRadio.term("similarity")?.value ?: -1f, 0.001f)
        assertTrue((fromSearch.term("similarity")?.value ?: 1f) < 1f)
    }

    @Test
    fun `a heard track is worth less novelty than an unseen one`() {
        val preferences = LanguagePreferences(prioritized = listOf("Hindi"))
        val signals = TrackSignals(trackId = "d", languages = listOf(hindi))
        val song = Song("d", "Kesariya", "Arijit Singh")
        val unseen = ListenerState(heardIds = setOf("some other track"))
        val heard = ListenerState(heardIds = setOf("d"))
        val fresh = score(
            song, Retrieval.Library, signals, ListeningIntent.EMPTY, preferences, unseen
        )
        val replay = score(
            song, Retrieval.Library, signals, ListeningIntent.EMPTY, preferences, heard
        )
        assertEquals(1f, fresh.term("discovery")?.value ?: -1f, 0.001f)
        assertEquals(0.45f, replay.term("discovery")?.value ?: -1f, 0.001f)
        assertTrue(fresh.total > replay.total)
    }

    @Test
    fun `recently played is treated as more stale than merely heard`() {
        val preferences = LanguagePreferences(prioritized = listOf("Hindi"))
        val signals = TrackSignals(trackId = "d", languages = listOf(hindi))
        val song = Song("d", "Kesariya", "Arijit Singh")
        val recent = ListenerState(heardIds = setOf("d"), recentIds = setOf("d"))
        val scored = score(song, Retrieval.Library, signals, ListeningIntent.EMPTY, preferences, recent)
        assertEquals(0.1f, scored.term("discovery")?.value ?: -1f, 0.001f)
    }

    @Test
    fun `play counts nudge on a log scale and cannot dominate`() {
        val viral = Song("v", "Kesariya", "Arijit Singh", playCount = 1_000_000_000L)
        val modest = Song("m", "Kesariya", "Arijit Singh", playCount = 1_000L)
        val signals = TrackSignals(trackId = "v", languages = listOf(hindi))
        val preferences = LanguagePreferences(prioritized = listOf("Hindi"))
        val viralScore = score(viral, Retrieval.Library, signals, ListeningIntent.EMPTY, preferences, ListenerState.EMPTY)
        val modestScore = score(modest, Retrieval.Library, signals, ListeningIntent.EMPTY, preferences, ListenerState.EMPTY)
        val gap = viralScore.total - modestScore.total
        assertTrue(gap > 0f)
        // Six orders of magnitude of plays move a ranking less than one real
        // language claim, or the engine would hand back the same four hits.
        assertTrue(gap < CandidateScorer.Weight.LANGUAGE)
        assertEquals(9f / 10f, viralScore.term("popularity")?.value ?: -1f, 0.01f)
    }

    @Test
    fun `a viral play count does not outrank a mood clash`() {
        val intent = ListeningIntent(moods = listOf(Mood.CALM))
        val preferences = LanguagePreferences(prioritized = listOf("Hindi"))
        val clash = score(
            Song("p", "London Thumadar", "Mika Singh", playCount = 2_000_000_000L),
            Retrieval.Library,
            TrackSignals(
                trackId = "p",
                languages = listOf(hindi),
                moods = listOf(MoodSignal(Mood.PARTY, SignalSource.SOURCE_TAG, 1f))
            ),
            intent,
            preferences,
            ListenerState.EMPTY
        )
        val match = score(
            Song("q", "Kesariya", "Arijit Singh", playCount = 1_000L),
            Retrieval.Library,
            TrackSignals(
                trackId = "q",
                languages = listOf(hindi),
                moods = listOf(MoodSignal(Mood.CALM, SignalSource.SOURCE_TAG, 1f))
            ),
            intent,
            preferences,
            ListenerState.EMPTY
        )
        assertTrue(match.total > clash.total)
    }
}
