package com.sangeet.music.recommendation

import com.sangeet.music.model.Song
import com.sangeet.music.model.isLikelyNonMusic
import com.sangeet.music.model.primaryArtist
import com.sangeet.music.model.recordingKey

/** Why a track never reached the listener. Recorded so a shortfall can be explained. */
enum class Rejection(val reason: String) {
    CURRENT("already playing"),
    QUEUED("already in your queue"),
    BLOCKED("you skipped it twice"),
    DUPLICATE("another version of a track already chosen"),
    NON_MUSIC("not a song"),
    UNPLAYABLE("too long to be a track"),
    LANGUAGE("outside your languages"),
    OFFLINE("not downloaded")
}

/**
 * Hard rules, applied before any score is consulted.
 *
 * These are the promises Dhun must not break for the sake of a fuller queue:
 * a blocked track stays blocked, the playing track is never recommended back to
 * the listener, and a strict language rule is not quietly out-scored.
 */
data class Guardrails(
    val currentTrackId: String = "",
    val reservedIds: Set<String> = emptySet(),
    val blockedIds: Set<String> = emptySet(),
    val forbiddenTitleKeys: Set<String> = emptySet(),
    val forbiddenArtistKeys: Set<String> = emptySet(),
    val offlineOnly: Boolean = false,
    val isAvailableOffline: (Song) -> Boolean = { false }
)

/** How much repetition one run may contain. */
data class SelectionPolicy(
    val maxPerArtist: Int = 2,
    val maxPerAlbum: Int = 1,
    /** One retrieval route may not own the whole run. */
    val maxSharePerRoute: Float = 0.65f,
    /** Keep same-artist picks off each other's shoulder. */
    val spreadByArtist: Boolean = true
)

data class Selection(
    val chosen: List<ScoredTrack> = emptyList(),
    val rejected: Map<String, Rejection> = emptyMap(),
    val notes: List<String> = emptyList(),
    val explorationUsed: Int = 0
) {
    val songs: List<Song> get() = chosen.map { it.song }
}

/**
 * Applies the gates, then picks a run that is varied as well as good.
 *
 * Ranking and selection are deliberately separate: scoring alone hands back five
 * tracks by one artist with three versions of the same song, so the selector may
 * pass over a higher score to keep a run listenable — and says so when it runs
 * short instead of padding with junk.
 */
object TrackSelector {
    private const val MAX_TRACK_SECONDS = 30 * 60L

    fun gate(candidate: ScoredTrack, guardrails: Guardrails): Rejection? {
        val song = candidate.song
        if (song.id.isBlank() || song.id == guardrails.currentTrackId) return Rejection.CURRENT
        if (song.id in guardrails.reservedIds) return Rejection.QUEUED
        if (song.id in guardrails.blockedIds) return Rejection.BLOCKED
        if (recordingKey(song) in guardrails.forbiddenTitleKeys) return Rejection.DUPLICATE
        if (isLikelyNonMusic(song.title) || isLikelyNonMusic(song.artist)) return Rejection.NON_MUSIC
        if (song.durationSeconds > MAX_TRACK_SECONDS) return Rejection.UNPLAYABLE
        if (guardrails.offlineOnly && !guardrails.isAvailableOffline(song)) return Rejection.OFFLINE
        return null
    }

    fun select(
        candidates: List<ScoredTrack>,
        count: Int,
        preferences: LanguagePreferences,
        guardrails: Guardrails = Guardrails(),
        policy: SelectionPolicy = SelectionPolicy()
    ): Selection {
        if (count <= 0) return Selection()
        val ranked = candidates
            .map { it to gate(it, guardrails) }
            .sortedWith(
                compareByDescending<Pair<ScoredTrack, Rejection?>> { it.first.total }
                    .thenBy { it.first.song.id }
            )

        val routeCap = (count * policy.maxSharePerRoute).toInt().coerceAtLeast(1)
        val explorationBudget = preferences.explorationSlotsFor(count)
        val perArtist = HashMap<String, Int>()
        val perAlbum = HashMap<String, Int>()
        val perRoute = HashMap<String, Int>()
        val takenTitles = HashSet<String>()
        val chosenIds = HashSet<String>()
        val rejected = LinkedHashMap<String, Rejection>()
        val chosen = ArrayList<ScoredTrack>(minOf(count, candidates.size))
        var explorationUsed = 0

        fun take(respectBudget: Boolean) {
            for ((candidate, rejection) in ranked) {
                if (chosen.size >= count) return
                val song = candidate.song
                if (song.id in chosenIds) continue
                if (rejection != null) {
                    rejected.putIfAbsent(song.id, rejection)
                    continue
                }
                val titleKey = recordingKey(song)
                if (titleKey in takenTitles) {
                    if (respectBudget) rejected.putIfAbsent(song.id, Rejection.DUPLICATE)
                    continue
                }
                val artistKey = primaryArtist(song)
                if (artistKey in guardrails.forbiddenArtistKeys) continue
                if ((perArtist[artistKey] ?: 0) >= policy.maxPerArtist) continue
                if (song.albumName.isNotBlank() &&
                    (perAlbum[song.albumName] ?: 0) >= policy.maxPerAlbum
                ) {
                    continue
                }
                val route = routeKey(candidate.retrieval)
                if ((perRoute[route] ?: 0) >= routeCap) continue

                val verdict = LanguagePolicy.decide(
                    candidate.signals,
                    preferences,
                    explorationUsed,
                    if (respectBudget) explorationBudget else Int.MAX_VALUE
                )
                if (verdict == LanguagePolicy.Verdict.REJECTED) {
                    rejected.putIfAbsent(song.id, Rejection.LANGUAGE)
                    continue
                }
                // Outside the budget, foreign-language tracks wait for the second
                // pass instead of pushing the listener's own languages aside.
                if (verdict == LanguagePolicy.Verdict.FOREIGN &&
                    respectBudget &&
                    explorationUsed >= explorationBudget
                ) {
                    if (preferences.strict) rejected.putIfAbsent(song.id, Rejection.LANGUAGE)
                    continue
                }
                if (verdict == LanguagePolicy.Verdict.FOREIGN) explorationUsed++

                chosen += candidate
                chosenIds += song.id
                takenTitles += titleKey
                perArtist.merge(artistKey, 1, Int::plus)
                perRoute.merge(route, 1, Int::plus)
                if (song.albumName.isNotBlank()) perAlbum.merge(song.albumName, 1, Int::plus)
            }
        }

        take(respectBudget = true)
        // "Mostly my languages" is not "only my languages": outside a strict rule,
        // a short run finishes on the second pass rather than showing three rows.
        var filledByExploration = false
        if (chosen.size < count && !preferences.strict) {
            val before = chosen.size
            take(respectBudget = false)
            filledByExploration = chosen.size > before
        }

        val ordered = if (policy.spreadByArtist) spread(chosen) else chosen
        return Selection(
            chosen = ordered,
            rejected = rejected,
            notes = notesFor(
                candidates, ordered, count, preferences, rejected, filledByExploration
            ),
            explorationUsed = explorationUsed
        )
    }

    /** Grouping key for the per-route cap: one radio seed is one route. */
    private fun routeKey(retrieval: Retrieval): String = when (retrieval) {
        is Retrieval.Radio -> "radio:${retrieval.seedId}:${retrieval.filterLabel}"
        is Retrieval.Search -> "search:${retrieval.query}"
        is Retrieval.Collection -> "collection:${retrieval.collectionId}"
        Retrieval.Library -> "library"
    }

    /**
     * Two picks from one artist should not sit back to back. Reorders chosen
     * tracks only, so the ranking itself is untouched.
     */
    private fun spread(chosen: List<ScoredTrack>): List<ScoredTrack> {
        if (chosen.size < 2) return chosen
        val out = ArrayList<ScoredTrack>(chosen.size)
        val pool = chosen.toMutableList()
        while (pool.isNotEmpty()) {
            val last = out.lastOrNull()?.song?.let(::primaryArtist)
            val index = if (last == null || primaryArtist(pool.first().song) != last) {
                0
            } else {
                pool.indexOfFirst { primaryArtist(it.song) != last }.coerceAtLeast(0)
            }
            out += pool.removeAt(index)
        }
        return out
    }

    /**
     * Explains a thin run by what was actually refused, so the UI can say "only
     * four tracks matched" rather than hiding the gap with filler.
     */
    private fun notesFor(
        candidates: List<ScoredTrack>,
        chosen: List<ScoredTrack>,
        count: Int,
        preferences: LanguagePreferences,
        rejected: Map<String, Rejection>,
        filledByExploration: Boolean
    ): List<String> {
        if (chosen.size >= count && !filledByExploration) return emptyList()
        if (candidates.isEmpty()) return listOf("The source returned nothing for this mix.")
        val notes = mutableListOf<String>()
        if (chosen.size < count) {
            notes += "Only ${chosen.size} of $count tracks could be offered."
        }
        val refused = rejected.values.count { it == Rejection.LANGUAGE }
        if (refused > 0 && preferences.strict) {
            notes += "$refused sat outside ${preferences.prioritized.joinToString()} and strict mode was on."
        }
        if (filledByExploration) {
            notes += "Your languages ran out, so the rest came from outside them."
        }
        return notes
    }
}
