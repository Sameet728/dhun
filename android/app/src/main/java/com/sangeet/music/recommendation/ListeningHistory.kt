package com.sangeet.music.recommendation

import android.content.Context
import android.content.SharedPreferences
import com.sangeet.music.model.Song
import com.sangeet.music.model.primaryArtist
import com.sangeet.music.model.songFromJson
import com.sangeet.music.model.toJsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class EventKind {
    /** Playback began. Says nothing about taste on its own. */
    STARTED,

    /** The listener stayed long enough for it to mean something. */
    WATCHED,

    /** Reached the end, or close enough to count. */
    COMPLETED,

    /** Skipped deliberately, before the track had a chance. */
    SKIPPED,

    /** Explicit thumbs-up equivalent. */
    LIKED,
    UNLIKED,

    /** "Play next" and queue adds are intent, so they carry their own weight. */
    PLAY_NEXT,
    QUEUED
}

/**
 * One recorded moment.
 *
 * [watchedMs] is elapsed listening time, not the position reached: seeking from
 * 0:10 to 3:00 must not look like two and a half minutes of interest.
 */
data class ListeningEvent(
    val trackId: String,
    val song: Song,
    val atMs: Long,
    val kind: EventKind,
    val watchedMs: Long,
    val totalMs: Long
) {
    val completion: Float
        get() = when {
            totalMs <= 0L -> 0f
            else -> (watchedMs.toFloat() / totalMs).coerceIn(0f, 1f)
        }
}

/** What the raw log adds up to for one track. */
data class TrackStats(
    val starts: Int = 0,
    val meaningful: Int = 0,
    val completes: Int = 0,
    val skips: Int = 0,
    val likes: Int = 0,
    val lastWatchedAtMs: Long = 0,
    val bestCompletion: Float = 0f,
    val repeatedSameDay: Int = 0
) {
    /** Two intentional skips in a short window is a preference, not an accident. */
    val isBlocked: Boolean
        get() = skips >= BLOCK_AFTER_SKIPS && likes == 0 && completes == 0

    val affinity: Float
        get() = completes * 1f + meaningful * 0.6f + likes * 1.5f + repeatedSameDay * 0.4f -
            skips * 0.7f

    companion object {
        const val BLOCK_AFTER_SKIPS = 2
    }
}

/**
 * Long-term taste, decayed by age.
 *
 * One strange evening should not redefine the listener, so weights fall off
 * with time and a single session can only nudge the profile.
 */
data class TasteProfile(
    val languageWeights: Map<String, Float> = emptyMap(),
    val artistWeights: Map<String, Float> = emptyMap(),
    val albumWeights: Map<String, Float> = emptyMap(),
    val moodWeights: Map<String, Float> = emptyMap(),
    val energyWeights: Map<String, Float> = emptyMap(),
    val trackAffinity: Map<String, Float> = emptyMap(),
    val discoveryShare: Float = 0f,
    val sampleSize: Int = 0
) {
    val isColdStart: Boolean get() = sampleSize < COLD_START_SAMPLES

    fun languageWeight(language: String): Float =
        languageWeights.entries.filter { it.key.equals(language, true) }
            .maxOfOrNull { it.value } ?: 0f

    fun artistWeight(artist: String): Float = artistWeights[artist.normalizeName()] ?: 0f

    fun moodWeight(mood: Mood): Float = moodWeights[mood.label] ?: 0f

    fun energyWeight(energy: Energy): Float = energyWeights[energy.label] ?: 0f

    companion object {
        const val COLD_START_SAMPLES = 6
        val EMPTY = TasteProfile()
    }
}

/**
 * The listener's own playback record.
 *
 * Replaces the old "recorded at start, counted as taste" behaviour: starting a
 * track is not the same as wanting it, and a skip is not automatically a
 * dislike until it repeats.
 */
object ListeningHistory {
    private const val PREFS_NAME = "sangeet_recommendations"
    private const val KEY_EVENTS = "listening_events_v1"
    private const val MAX_EVENTS = 400

    /** Shorter than this and the listener has not really heard the track. */
    private const val MIN_MEANINGFUL_MS = 30_000L

    /** Below this the interaction is treated as accidental, not negative. */
    private const val ACCIDENTAL_MS = 2_000L
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val RECENCY_HALF_LIFE_DAYS = 14f

    private var prefs: SharedPreferences? = null

    private val _events = MutableStateFlow<List<ListeningEvent>>(emptyList())
    val events = _events.asStateFlow()

    private var statsCache: Map<String, TrackStats>? = null

    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var persistJob: Job? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _events.value = read(prefs!!)
        statsCache = null
    }

    /**
     * Called once per actual playback, with the time the listener spent on the
     * track that just ended or was left.
     */
    fun record(
        song: Song,
        kind: EventKind,
        watchedMs: Long,
        totalMs: Long,
        atMs: Long = System.currentTimeMillis()
    ) {
        if (song.id.isBlank()) return
        if (kind == EventKind.WATCHED && watchedMs < MIN_MEANINGFUL_MS) return
        if (kind == EventKind.SKIPPED && watchedMs < ACCIDENTAL_MS) return
        val event = ListeningEvent(song.id, song, atMs, kind, watchedMs.coerceAtLeast(0L), totalMs.coerceAtLeast(0L))
        _events.value = (listOf(event) + _events.value).take(MAX_EVENTS)
        statsCache = null
        persist()
    }

    fun statsFor(trackId: String): TrackStats = stats()[trackId] ?: TrackStats()

    fun stats(): Map<String, TrackStats> {
        statsCache?.let { return it }
        val now = System.currentTimeMillis()
        val out = HashMap<String, TrackStats>()
        val dayCounts = HashMap<String, MutableSet<String>>()
        for (event in _events.value) {
            val current = out[event.trackId] ?: TrackStats()
            val day = (event.atMs / DAY_MS).toString()
            val days = dayCounts.getOrPut(event.trackId) { mutableSetOf() }
            val repeat = if (event.kind == EventKind.STARTED && !days.add(day) &&
                now - event.atMs < 30 * DAY_MS
            ) {
                1
            } else {
                0
            }
            out[event.trackId] = current.copy(
                starts = current.starts + if (event.kind == EventKind.STARTED) 1 else 0,
                meaningful = current.meaningful + if (event.kind == EventKind.WATCHED) 1 else 0,
                completes = current.completes + if (event.kind == EventKind.COMPLETED) 1 else 0,
                skips = current.skips + if (event.kind == EventKind.SKIPPED) 1 else 0,
                likes = when (event.kind) {
                    EventKind.LIKED -> current.likes + 1
                    EventKind.UNLIKED -> (current.likes - 1).coerceAtLeast(0)
                    else -> current.likes
                },
                lastWatchedAtMs = maxOf(current.lastWatchedAtMs, event.atMs),
                bestCompletion = maxOf(current.bestCompletion, event.completion),
                repeatedSameDay = current.repeatedSameDay + repeat
            )
        }
        statsCache = out
        return out
    }

    /**
     * Tracks blocked on repeated intentional skips. A track the listener liked
     * or finished at least once is never blocked: two skips after a full listen
     * is a mood, not a rejection.
     */
    fun blockedTrackIds(): Set<String> =
        stats().filterValues { it.isBlocked }.keys

    fun skipCounts(): Map<String, Int> =
        stats().mapValues { it.value.skips }.filterValues { it > 0 }

    /**
     * Most recent distinct tracks, newest first.
     *
     * The backing list is never sized by the caller: a "give me everything"
     * limit of [Int.MAX_VALUE] once asked ART for an 8 GB array and took the
     * feed down with it, so the retained log is the real ceiling.
     */
    fun recent(limit: Int = MAX_EVENTS): List<Song> {
        val seen = LinkedHashSet<String>()
        val out = ArrayList<Song>(minOf(limit.coerceAtLeast(0), MAX_EVENTS))
        for (event in _events.value.sortedByDescending { it.atMs }) {
            if (seen.add(event.trackId)) out += event.song
            if (out.size >= limit) break
        }
        return out
    }

    fun lastPlayedAt(trackId: String): Long = stats()[trackId]?.lastWatchedAtMs ?: 0L

    fun clear() {
        _events.value = emptyList()
        statsCache = null
        prefs?.edit()?.remove(KEY_EVENTS)?.apply()
    }

    /**
     * Aggregates the log into taste. [signalsFor] supplies each track's
     * language and mood, so a track with no evidence contributes nothing to
     * those dimensions instead of polluting them.
     */
    fun profile(signalsFor: (String) -> TrackSignals): TasteProfile {
        val events = _events.value
        if (events.isEmpty()) return TasteProfile.EMPTY
        val now = System.currentTimeMillis()
        val languages = HashMap<String, Float>()
        val artists = HashMap<String, Float>()
        val albums = HashMap<String, Float>()
        val moods = HashMap<String, Float>()
        val energies = HashMap<String, Float>()
        val byTrack = stats()

        var positiveSignals = 0
        var discoveries = 0
        // The log is newest-first, so the earliest event per track is found by
        // walking it oldest-first.
        val firstLanding = HashMap<String, Long>()
        events.sortedBy { it.atMs }.forEach { event ->
            if (event.kind == EventKind.WATCHED || event.kind == EventKind.COMPLETED) {
                firstLanding.putIfAbsent(event.trackId, event.atMs)
            }
        }

        for (event in events) {
            val weight = recencyWeight(now, event.atMs) * event.positiveWeight()
            if (weight <= 0f) continue
            positiveSignals++
            val song = event.song
            artists.merge(primaryArtist(song).normalizeName(), weight, Float::plus)
            if (song.albumName.isNotBlank()) {
                albums.merge(song.albumName.normalizeName(), weight, Float::plus)
            }
            val signals = signalsFor(event.trackId)
            signals.languages.filter { it.isKnown }.forEach { signal ->
                languages.merge(signal.language, weight * signal.score, Float::plus)
            }
            signals.moods.forEach { signal ->
                moods.merge(signal.mood.label, weight * signal.score, Float::plus)
            }
            signals.energy?.let { signal ->
                energies.merge(signal.energy.label, weight * signal.score, Float::plus)
            }
            // A discovery is the first time a track actually landed, so hearing
            // an old favourite again never inflates the new-music share.
            if (firstLanding[event.trackId] == event.atMs) discoveries++
        }

        val perTrack = byTrack.mapValues { (_, stats) ->
            stats.affinity * recencyWeight(now, stats.lastWatchedAtMs)
        }.filterValues { it > 0f }

        return TasteProfile(
            languageWeights = languages.normalized(),
            artistWeights = artists.normalized(),
            albumWeights = albums.normalized(),
            moodWeights = moods.normalized(),
            energyWeights = energies.normalized(),
            trackAffinity = perTrack.normalized(),
            discoveryShare = if (positiveSignals == 0) 0f else discoveries.toFloat() / positiveSignals,
            sampleSize = byTrack.values.count { it.meaningful + it.completes + it.likes > 0 }
        )
    }

    /** Half the influence every two weeks; an old favourite still counts. */
    private fun recencyWeight(now: Long, atMs: Long): Float {
        if (atMs <= 0L) return 0f
        val ageDays = (now - atMs).toFloat() / DAY_MS
        return Math.pow(0.5, (ageDays / RECENCY_HALF_LIFE_DAYS).toDouble()).toFloat()
    }

    private fun ListeningEvent.positiveWeight(): Float = when (kind) {
        EventKind.COMPLETED -> 1f
        EventKind.WATCHED -> 0.8f
        EventKind.LIKED -> 1.5f
        EventKind.PLAY_NEXT -> 1.2f
        EventKind.QUEUED -> 0.8f
        EventKind.STARTED -> if (watchedMs >= MIN_MEANINGFUL_MS) 0.4f else 0f
        EventKind.SKIPPED -> -0.4f
        EventKind.UNLIKED -> -1f
    }

    private fun Map<String, Float>.normalized(): Map<String, Float> {
        if (isEmpty()) return emptyMap()
        val max = values.maxOrNull() ?: return emptyMap()
        if (max <= 0f) return emptyMap()
        return mapValues { it.value / max }
    }

    private fun persist() {
        val store = prefs ?: return
        val events = _events.value
        persistJob?.cancel()
        // The whole history is up to MAX_EVENTS song objects, which is tens of
        // milliseconds of JSON work. It used to run on the thread that draws the
        // page, so a track ending in the middle of a scroll cost a visible hitch.
        persistJob = persistScope.launch {
            val array = JSONArray()
            events.forEach { event ->
                array.put(
                    JSONObject().apply {
                        put("kind", event.kind.name)
                        put("atMs", event.atMs)
                        put("watchedMs", event.watchedMs)
                        put("totalMs", event.totalMs)
                        put("song", event.song.toJsonObject())
                    }
                )
            }
            store.edit().putString(KEY_EVENTS, array.toString()).apply()
        }
    }

    private fun read(store: SharedPreferences): List<ListeningEvent> {
        val raw = store.getString(KEY_EVENTS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val song = obj.optJSONObject("song")?.let(::songFromJson) ?: return@mapNotNull null
                val kind = runCatching { EventKind.valueOf(obj.optString("kind")) }.getOrNull()
                    ?: return@mapNotNull null
                ListeningEvent(
                    trackId = song.id,
                    song = song,
                    atMs = obj.optLong("atMs", 0L),
                    kind = kind,
                    watchedMs = obj.optLong("watchedMs", 0L),
                    totalMs = obj.optLong("totalMs", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

internal fun String.normalizeName(): String =
    trim().lowercase().replace(Regex("""\s+"""), " ")
