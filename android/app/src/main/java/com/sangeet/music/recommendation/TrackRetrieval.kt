package com.sangeet.music.recommendation

import android.util.Log
import com.sangeet.music.api.InnerTubeClient
import com.sangeet.music.api.RadioFilter
import com.sangeet.music.api.RadioSession
import com.sangeet.music.model.Song
import com.sangeet.music.model.musicOnly
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/**
 * One batch of tracks plus what the source said about the batch as a whole.
 *
 * [sessionLabels] is the evidence that lets a track claim a mood it never
 * stated itself: a response narrowed by the "Romance" chip is the catalogue
 * asserting it, which a search Dhun typed itself never does.
 */
data class RetrievedBatch(
    val retrieval: Retrieval,
    val tracks: List<Song>,
    val sessionLabels: List<String> = emptyList()
)

/**
 * Talks to the catalogue and remembers what it said.
 *
 * Every pool here is a real response, cached so a long listening session reuses
 * one radio fetch instead of hammering the endpoint. Nothing is synthesised when
 * a call fails: the pool comes back empty and the engine reports the shortfall.
 */
object TrackRetrieval {
    private const val TAG = "TrackRetrieval"
    private const val RADIO_TTL_MS = 20 * 60_000L
    private const val SEARCH_TTL_MS = 15 * 60_000L
    private const val POOL_SIZE = 50
    private const val MAX_CACHE_ENTRIES = 96

    private data class Entry(val value: Any, val expiresAtMs: Long)

    private val cache = ConcurrentHashMap<String, Entry>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun radio(seed: Song): RadioSession = guarded("radio:${seed.id}", RADIO_TTL_MS) {
        runCatching { InnerTubeClient.radio(seed.id) }.getOrDefault(RadioSession(seed.id, emptyList(), emptyList()))
    }

    suspend fun radioThrough(seed: Song, filter: RadioFilter): List<Song> =
        guarded("radiof:${seed.id}:${filter.label}", RADIO_TTL_MS) {
            runCatching { InnerTubeClient.radio(seed.id, filter) }
                .getOrDefault(emptyList())
                .musicOnly()
                .distinctBy { it.id }
        }

    suspend fun search(query: String): List<Song> = guarded("search:$query", SEARCH_TTL_MS) {
        runCatching { InnerTubeClient.search(query, POOL_SIZE) }
            .getOrDefault(emptyList())
            .musicOnly()
            .distinctBy { it.id }
    }

    suspend fun albumTracks(albumId: String): List<Song> = guarded("album:$albumId", RADIO_TTL_MS) {
        runCatching { InnerTubeClient.albumTracks(albumId, POOL_SIZE) }
            .getOrDefault(emptyList())
    }

    /** Radio for a seed, plus the filter route the source offers for this intent. */
    suspend fun radioBatch(seed: Song, intent: ListeningIntent, preferences: LanguagePreferences): List<RetrievedBatch> {
        val session = radio(seed)
        if (session.tracks.isEmpty() && session.filters.isEmpty()) return emptyList()
        val unfiltered = RetrievedBatch(Retrieval.Radio(seed.id, ""), session.tracks)
        val filter = chooseFilter(session.filters, intent, preferences) ?: return listOf(unfiltered)
        val narrowed = radioThrough(seed, filter)
        if (narrowed.isEmpty()) return listOf(unfiltered)
        val filteredBatch = RetrievedBatch(
            retrieval = Retrieval.Radio(seed.id, filter.label),
            tracks = narrowed,
            sessionLabels = listOf(filter.label)
        )
        // The narrowed list is the better evidence, but the open session adds
        // breadth the chip alone cannot.
        return listOf(filteredBatch, unfiltered)
    }

    /**
     * Picks the chip that best serves the current intent.
     *
     * A language chip wins under strict mode because it is the only route that
     * can prove a track's language; otherwise the mood chip the source actually
     * offers takes priority, since a mood Dhun typed is a weaker claim than a
     * mood the catalogue filtered on.
     */
    fun chooseFilter(
        filters: List<RadioFilter>,
        intent: ListeningIntent,
        preferences: LanguagePreferences
    ): RadioFilter? {
        if (filters.isEmpty()) return null
        fun forLanguage(language: String): RadioFilter? =
            filters.firstOrNull { SignalClassifier.languageOfLabel(it.label) == language }

        if (preferences.strict) {
            preferences.prioritized.firstOrNull()?.let { forLanguage(it) }?.let { return it }
        }
        intent.moods.forEach { mood ->
            filters.firstOrNull { Mood.fromSourceLabel(it.label) == mood }?.let { return it }
        }
        preferences.prioritized.firstOrNull()?.let { forLanguage(it) }?.let { return it }
        return filters.firstOrNull { Mood.fromSourceLabel(it.label) != null }
            ?: filters.firstOrNull { SignalClassifier.languageOfLabel(it.label) != null }
    }

    private suspend fun <T : Any> guarded(key: String, ttlMs: Long, fetch: suspend () -> T): T {
        read<T>(key)?.let { return it }
        if (locks.size > MAX_CACHE_ENTRIES) locks.clear()
        val mutex = locks.getOrPut(key) { Mutex() }
        return mutex.withLock {
            read<T>(key)?.let { return@withLock it }
            val value = fetch()
            if (cache.size > MAX_CACHE_ENTRIES) cache.clear()
            // An empty response is usually a transient failure; caching it for
            // twenty minutes would starve the engine for the whole session.
            if (!isEmptyResult(value)) {
                cache[key] = Entry(value, System.currentTimeMillis() + ttlMs)
            } else {
                Log.w(TAG, "Empty response for $key")
            }
            value
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> read(key: String): T? {
        val entry = cache[key] ?: return null
        if (entry.expiresAtMs < System.currentTimeMillis()) {
            cache.remove(key)
            return null
        }
        return entry.value as T
    }

    private fun isEmptyResult(value: Any?): Boolean = when (value) {
        null -> true
        is List<*> -> value.isEmpty()
        is RadioSession -> value.isEmpty
        else -> false
    }

    fun invalidateAll() {
        cache.clear()
        locks.clear()
    }
}
