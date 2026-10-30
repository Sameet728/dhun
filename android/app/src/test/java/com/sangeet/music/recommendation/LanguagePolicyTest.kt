package com.sangeet.music.recommendation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagePolicyTest {

    private fun devanagari() = TrackSignals(
        trackId = "t",
        languages = listOf(
            LanguageSignal("Hindi", SignalSource.SCRIPT, 0.6f),
            LanguageSignal("Marathi", SignalSource.SCRIPT, 0.5f),
            LanguageSignal("Bhojpuri", SignalSource.SCRIPT, 0.4f)
        )
    )

    @Test
    fun `a shared script resolves when the listener chose only one of them`() {
        val verdict = LanguagePolicy.decide(
            devanagari(),
            LanguagePreferences(prioritized = listOf("Hindi"), strict = true),
            explorationUsed = 0,
            explorationBudget = 0
        )
        assertEquals(LanguagePolicy.Verdict.PREFERRED, verdict)
    }

    @Test
    fun `a shared script stays a coin flip when two chosen languages share it`() {
        val verdict = LanguagePolicy.decide(
            devanagari(),
            LanguagePreferences(prioritized = listOf("Hindi", "Marathi"), strict = true),
            explorationUsed = 0,
            explorationBudget = 0
        )
        assertEquals(LanguagePolicy.Verdict.REJECTED, verdict)
    }

    @Test
    fun `flexible mode allows what it cannot place`() {
        val unlabelled = TrackSignals(trackId = "u")
        assertEquals(
            LanguagePolicy.Verdict.FOREIGN,
            LanguagePolicy.decide(
                unlabelled,
                LanguagePreferences(prioritized = listOf("Hindi")),
                explorationUsed = 0,
                explorationBudget = 0
            )
        )
    }

    @Test
    fun `strict mode spends its exploration budget before refusing`() {
        val english = TrackSignals(
            trackId = "e",
            languages = listOf(LanguageSignal("English", SignalSource.SOURCE_TAG, 1f))
        )
        val preferences = LanguagePreferences(prioritized = listOf("Hindi"), strict = true)
        assertEquals(
            LanguagePolicy.Verdict.FOREIGN,
            LanguagePolicy.decide(english, preferences, explorationUsed = 0, explorationBudget = 1)
        )
        assertEquals(
            LanguagePolicy.Verdict.REJECTED,
            LanguagePolicy.decide(english, preferences, explorationUsed = 1, explorationBudget = 1)
        )
    }

    @Test
    fun `a query dhun typed is not evidence a hard rule can enforce`() {
        val fromQueryOnly = TrackSignals(
            trackId = "q",
            languages = listOf(
                LanguageSignal("Hindi", SignalSource.QUERY_INTENT, SignalSource.QUERY_INTENT.reliability)
            )
        )
        val preferences = LanguagePreferences(prioritized = listOf("Hindi"), strict = true)
        assertEquals(
            LanguagePolicy.Verdict.REJECTED,
            LanguagePolicy.decide(fromQueryOnly, preferences, explorationUsed = 0, explorationBudget = 0)
        )
        // With a granted slot it enters, but only as a foreign pick, never as a
        // track the catalogue placed in the listener's language.
        assertEquals(
            LanguagePolicy.Verdict.FOREIGN,
            LanguagePolicy.decide(fromQueryOnly, preferences, explorationUsed = 0, explorationBudget = 3)
        )
    }

    @Test
    fun `exploration slots scale with the run and cap at thirty percent`() {
        assertEquals(0, LanguagePreferences(prioritized = listOf("Hindi")).explorationSlotsFor(10))
        assertEquals(2, LanguagePreferences(explorationPercent = 25).explorationSlotsFor(10))
        assertEquals(3, LanguagePreferences(explorationPercent = 99).explorationSlotsFor(10))
    }

    @Test
    fun `an earlier language in the list is worth more`() {
        val preferences = LanguagePreferences(prioritized = listOf("Hindi", "Punjabi", "English"))
        assertTrue(preferences.weightOf("Hindi") > preferences.weightOf("English"))
        assertEquals(0f, preferences.weightOf("Tamil"), 0.001f)
    }
}
