package com.sangeet.music.recommendation

import com.sangeet.music.model.Song
import com.sangeet.music.model.primaryArtist
import com.sangeet.music.model.recordingKey
import kotlin.math.abs
import kotlin.math.log10

/**
 * One named factor behind a score.
 *
 * The breakdown travels with the candidate so the UI can say why a track is
 * here in terms of evidence that actually exists, instead of a label invented at
 * render time.
 */
data class ScoreTerm(
    val name: String,
    val weight: Float,
    val value: Float,
    val evidence: String
) {
    val contribution: Float get() = weight * value
}

/** A candidate together with everything the engine can prove about it. */
data class ScoredTrack(
    val song: Song,
    val retrieval: Retrieval,
    val signals: TrackSignals,
    val total: Float,
    val terms: List<ScoreTerm>,
    val languageVerdict: LanguagePolicy.Verdict
) {
    /** The single strongest real reason this track made the cut. */
    val primaryReason: ScoreTerm?
        get() = terms.filter { it.value > 0.05f }.maxByOrNull { it.contribution }

    val titleKey: String get() = recordingKey(song)

    val artistKey: String get() = primaryArtist(song)

    fun term(name: String): ScoreTerm? = terms.firstOrNull { it.name == name }
}

/** What the listener wants right now, in engine terms rather than shelf copy. */
data class ListeningIntent(
    val moods: List<Mood> = emptyList(),
    val energy: Energy? = null,
    val seed: Song? = null,
    val preferNewReleases: Boolean = false,
    val currentYear: Int = 0
) {
    val hasMood: Boolean get() = moods.isNotEmpty()

    companion object {
        val EMPTY = ListeningIntent()
    }
}

/** What Dhun already knows the listener has heard. */
data class ListenerState(
    val taste: TasteProfile = TasteProfile.EMPTY,
    val heardIds: Set<String> = emptySet(),
    val recentIds: Set<String> = emptySet(),
    val blockedIds: Set<String> = emptySet()
) {
    companion object {
        val EMPTY = ListenerState()
    }
}

/**
 * Turns evidence into a ranking.
 *
 * Two rules make this behave differently from the old keyword filter. A
 * dimension with no evidence is dropped and its weight redistributed, so a track
 * the source never described is not punished for a gap nobody can see. And the
 * weights live here alone, so one listener context always produces one ordering
 * and the tests can pin it down.
 */
object CandidateScorer {
    object Weight {
        const val LANGUAGE = 0.20f
        const val MOOD = 0.18f
        const val SEED_SIMILARITY = 0.20f
        const val ARTIST_AFFINITY = 0.12f
        const val ENGAGEMENT = 0.10f
        const val DISCOVERY = 0.08f
        const val ENERGY = 0.05f
        const val RELEASE_RECENCY = 0.04f
        const val POPULARITY = 0.03f
    }

    fun score(
        song: Song,
        retrieval: Retrieval,
        signals: TrackSignals,
        intent: ListeningIntent,
        preferences: LanguagePreferences,
        listener: ListenerState
    ): ScoredTrack {
        val resolved = LanguagePolicy.resolve(signals, preferences)
        val verdict = LanguagePolicy.decide(resolved, preferences, 0, 0)
        val terms = listOfNotNull(
            languageTerm(resolved, preferences),
            moodTerm(resolved, intent, listener),
            energyTerm(resolved, intent),
            seedTerm(song, retrieval, intent),
            artistTerm(song, retrieval, listener),
            engagementTerm(song, listener),
            discoveryTerm(song, listener),
            releaseTerm(song, intent),
            popularityTerm(song)
        )
        val weightSum = terms.sumOf { it.weight.toDouble() }.toFloat()
        val total = if (weightSum <= 0f) 0f
        else terms.sumOf { it.contribution.toDouble() }.toFloat() / weightSum
        return ScoredTrack(song, retrieval, resolved, total, terms, verdict)
    }

    private fun languageTerm(
        signals: TrackSignals,
        preferences: LanguagePreferences
    ): ScoreTerm? {
        if (preferences.prioritized.isEmpty()) return null
        val best = LanguagePolicy.bestAllowedSignal(signals, preferences)
            ?: return ScoreTerm("language", Weight.LANGUAGE, 0.1f, "outside your languages")
        val position = preferences.weightOf(best.language)
        val value = (0.45f + 0.55f * position).coerceIn(0f, 1f)
        return ScoreTerm(
            "language",
            Weight.LANGUAGE,
            value,
            "${best.language}, ${best.source.name.lowercase()}"
        )
    }

    /**
     * A track the source proved is off-mood scores zero — that is what keeps
     * party titles out of a calm queue. A track with no mood statement drops the
     * term instead, because silence is not evidence of a mismatch.
     */
    private fun moodTerm(
        signals: TrackSignals,
        intent: ListeningIntent,
        listener: ListenerState
    ): ScoreTerm? {
        if (!intent.hasMood || signals.moods.isEmpty()) return null
        val wanted = signals.moods.filter { it.mood in intent.moods }
        val direct = wanted.maxOfOrNull { it.score } ?: 0f
        val learned = intent.moods.maxOfOrNull { listener.taste.moodWeight(it) } ?: 0f
        val value = (0.8f * direct + 0.2f * learned).coerceIn(0f, 1f)
        val label = wanted.maxByOrNull { it.score }
        return ScoreTerm(
            "mood",
            Weight.MOOD,
            value,
            label?.let { "${it.mood.label}, ${it.source.name.lowercase()}" }
                ?: "off-mood for this session"
        )
    }

    private fun energyTerm(signals: TrackSignals, intent: ListeningIntent): ScoreTerm? {
        val wanted = intent.energy ?: return null
        val owned = signals.energy ?: return null
        val gap = abs(owned.energy.ordinal - wanted.ordinal)
        val value = when (gap) {
            0 -> owned.score
            1 -> owned.score * 0.45f
            else -> 0f
        }
        return ScoreTerm("energy", Weight.ENERGY, value, "${owned.energy.label} vs ${wanted.label}")
    }

    /**
     * Similarity is measured by the source, not by Dhun: appearing in the seed's
     * own radio session is the strongest claim the catalogue will make.
     */
    private fun seedTerm(song: Song, retrieval: Retrieval, intent: ListeningIntent): ScoreTerm? {
        val seed = intent.seed ?: return null
        val fromSeedRadio = retrieval is Retrieval.Radio && retrieval.seedId == seed.id
        val seedArtist = primaryArtist(seed)
        val sameArtist = seedArtist != "Unknown" && song.artist.contains(seedArtist, ignoreCase = true)
        val sameAlbum = song.albumId.isNotBlank() && song.albumId == seed.albumId
        val value = when {
            fromSeedRadio -> 1f
            sameAlbum -> 0.7f
            sameArtist -> 0.6f
            else -> 0.15f
        }
        val evidence = when {
            fromSeedRadio -> "in the radio of ${seed.title}"
            sameAlbum -> "same album as ${seed.title}"
            sameArtist -> "same artist as ${seed.title}"
            else -> "found beside your seed"
        }
        return ScoreTerm("similarity", Weight.SEED_SIMILARITY, value, evidence)
    }

    private fun artistTerm(song: Song, retrieval: Retrieval, listener: ListenerState): ScoreTerm? {
        if (retrieval is Retrieval.Library) return null
        if (listener.taste.isColdStart) return null
        if (song.artist.isBlank()) return null
        val weight = listener.taste.artistWeight(primaryArtist(song))
        return ScoreTerm("artist", Weight.ARTIST_AFFINITY, weight, "from your listening history")
    }

    private fun engagementTerm(song: Song, listener: ListenerState): ScoreTerm? {
        if (listener.taste.isColdStart) return null
        val affinity = (listener.taste.trackAffinity[song.id] ?: 0f).coerceIn(0f, 1f)
        return ScoreTerm(
            "engagement",
            Weight.ENGAGEMENT,
            affinity,
            if (affinity > 0.5f) "you keep coming back to this" else "little history here"
        )
    }

    /**
     * Novelty carries weight on its own: a queue that only ever replays the same
     * ten tracks is not a recommendation engine.
     */
    private fun discoveryTerm(song: Song, listener: ListenerState): ScoreTerm? {
        if (listener.heardIds.isEmpty()) return null
        val value = when {
            song.id in listener.recentIds -> 0.1f
            song.id in listener.heardIds -> 0.45f
            else -> 1f
        }
        return ScoreTerm(
            "discovery",
            Weight.DISCOVERY,
            value,
            if (value == 1f) "new to you" else "already heard"
        )
    }

    private fun releaseTerm(song: Song, intent: ListeningIntent): ScoreTerm? {
        if (song.releaseYear <= 0 || intent.currentYear <= 0) return null
        val ageYears = (intent.currentYear - song.releaseYear).toFloat().coerceAtLeast(0f)
        val recency = (1f - ageYears / 25f).coerceIn(0f, 1f)
        val value = if (intent.preferNewReleases) recency else 0.35f + 0.3f * recency
        return ScoreTerm("release", Weight.RELEASE_RECENCY, value, song.releaseYear.toString())
    }

    /**
     * Play counts are real, so they may nudge an order — on a log scale only, or
     * the engine would hand back the same four viral songs every time.
     */
    private fun popularityTerm(song: Song): ScoreTerm? {
        if (song.playCount <= 0L) return null
        val value = (log10(song.playCount.toFloat() + 1f) / 10f).coerceIn(0f, 1f)
        return ScoreTerm("popularity", Weight.POPULARITY, value, "${song.playCount} plays")
    }
}
