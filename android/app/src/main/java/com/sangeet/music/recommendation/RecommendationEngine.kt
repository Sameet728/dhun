package com.sangeet.music.recommendation

import android.content.Context
import android.content.SharedPreferences
import com.sangeet.music.model.Song
import com.sangeet.music.model.cleanArtistName
import com.sangeet.music.model.primaryArtist
import com.sangeet.music.model.recordingKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

data class HistoryItem(
    val song: Song,
    val playCount: Int,
    val timestamp: Long
)

data class ArtistShelf(
    val name: String,
    val artworkUrl: String,
    val playCount: Int
)

data class HomeFeed(
    val continueListening: List<Song> = emptyList(),
    val madeForYou: List<Song> = emptyList(),
    val topPicks: List<Song> = emptyList(),
    val becauseYouListened: Pair<String, List<Song>>? = null,
    val topArtists: List<ArtistShelf> = emptyList(),
    val freshFinds: List<Song> = emptyList(),
    val trending: List<Song> = emptyList(),
    val heavyRotation: List<Song> = emptyList(),
    val forgottenFavorites: List<Song> = emptyList(),
    val isPersonalized: Boolean = false
)

/**
 * An answer from the engine plus the case for it.
 *
 * [reason] is built from a term that really fired and [notes] carries any
 * shortfall, so a screen can say "only four tracks matched" instead of quietly
 * showing eight.
 */
data class Recommendation(
    val songs: List<Song>,
    val reason: String,
    val notes: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = songs.isEmpty()
}

/**
 * The single place that decides what Dhun plays next.
 *
 * Retrieval, evidence, scoring and selection live in their own files; this
 * object assembles the listener's current context and hands back a run that
 * respects the hard rules. Every entry point goes through the same pipeline, so
 * the home feed, a mix and the auto-queue cannot disagree about what the
 * listener asked for.
 */
object RecommendationEngine {
    private const val PREFS_NAME = "sangeet_recommendations"
    private const val KEY_HISTORY = "history_json"
    private const val KEY_SELECTED_MOOD = "selected_mood"
    private const val KEY_LEGACY_MIGRATED = "legacy_history_migrated_v1"
    private const val CACHE_TTL_MS = 4 * 60 * 1000L
    private const val SIMILAR_TTL_MS = 15 * 60 * 1000L
    private const val RECENT_WINDOW_MS = 7L * 24 * 60 * 60 * 1000

    const val MOOD_AUTO = "Auto (Time of Day)"

    val MOODS = listOf(
        MOOD_AUTO, "Chill & Relax", "Energetic & Workout",
        "Romantic Melodies", "Late Night Vibes", "Focus & Study", "Party & Dance"
    )

    val AVAILABLE_LANGUAGES: List<String> get() = MusicLanguages.all

    private var prefs: SharedPreferences? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeMood = MutableStateFlow(MOOD_AUTO)
    val activeMood = _activeMood.asStateFlow()

    private val _selectedLanguages = MutableStateFlow(setOf("Hindi", "Punjabi", "English"))
    val selectedLanguages = _selectedLanguages.asStateFlow()

    private val _languageFocus = MutableStateFlow(true)
    val languageFocus = _languageFocus.asStateFlow()

    /** Ordered list, strict mode and exploration share this one source of truth. */
    val languagePreferences = LanguagePreferencesStore.preferences

    fun setLanguagePriority(languages: List<String>) {
        LanguagePreferencesStore.setPrioritized(languages)
        invalidateFeed()
    }

    fun moveLanguage(language: String, delta: Int) {
        LanguagePreferencesStore.move(language, delta)
        invalidateFeed()
    }

    fun setStrictLanguageMode(enabled: Boolean) {
        LanguagePreferencesStore.setStrict(enabled)
        invalidateFeed()
    }

    fun setExplorationPercent(percent: Int) {
        LanguagePreferencesStore.setExplorationPercent(percent)
        invalidateFeed()
    }

    private val _recentHistory = MutableStateFlow<List<HistoryItem>>(emptyList())
    val recentHistory = _recentHistory.asStateFlow()

    private data class CachedFeed(val key: String, val timestamp: Long, val feed: HomeFeed)
    private data class CachedSimilar(val timestamp: Long, val songs: List<Song>)

    private var cachedFeed: CachedFeed? = null
    private val similarCache = ConcurrentHashMap<String, CachedSimilar>()

    private val calmTitle = Regex(
        """\b(lofi|lo-fi|slowed|reverb|calm|relax(ing|ed)?|sleep|ambient|acoustic|unplugged|piano|instrumental|rain|meditat\w*|peaceful|ballad)\b""",
        RegexOption.IGNORE_CASE
    )

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        LanguagePreferencesStore.init(context)
        ListeningHistory.init(context)
        migrateLegacyHistory()
        _activeMood.value = prefs?.getString(KEY_SELECTED_MOOD, MOOD_AUTO) ?: MOOD_AUTO

        scope.launch {
            ListeningHistory.events.collect { events ->
                _recentHistory.value = events
                    .fold(linkedMapOf<String, HistoryItem>()) { acc, event ->
                        val previous = acc[event.trackId]
                        val count = if (event.kind == EventKind.STARTED) {
                            (previous?.playCount ?: 0) + 1
                        } else {
                            previous?.playCount ?: 0
                        }
                        acc[event.trackId] = HistoryItem(
                            song = event.song,
                            playCount = count,
                            timestamp = maxOf(previous?.timestamp ?: 0L, event.atMs)
                        )
                        acc
                    }
                    .values
                    .sortedByDescending { it.timestamp }
                    .take(80)
            }
        }
        scope.launch {
            LanguagePreferencesStore.preferences.collect { next ->
                _selectedLanguages.value = next.prioritized.toSet()
                _languageFocus.value = next.explorationPercent == 0
            }
        }
    }

    /**
     * Old builds kept a flattened play log with no engagement detail. Those
     * tracks really were heard, so they seed the "already heard" sets — but they
     * arrive as starts, never as taste, which is the whole point of the rewrite.
     */
    private fun migrateLegacyHistory() {
        val store = prefs ?: return
        if (store.getBoolean(KEY_LEGACY_MIGRATED, false)) return
        val raw = store.getString(KEY_HISTORY, null)
        if (raw != null) {
            runCatching {
                val array = JSONArray(raw)
                for (index in 0 until array.length()) {
                    val obj = array.optJSONObject(index) ?: continue
                    val song = Song(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        artist = cleanArtistName(obj.optString("artist", "Unknown")),
                        thumbnailUrl = obj.optString("thumbnailUrl")
                    )
                    if (song.id.isBlank() || song.title.isBlank()) continue
                    ListeningHistory.record(
                        song = song,
                        kind = EventKind.STARTED,
                        watchedMs = 0L,
                        totalMs = song.durationSeconds * 1000L,
                        atMs = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                }
            }
        }
        store.edit()
            .remove(KEY_HISTORY)
            .putBoolean(KEY_LEGACY_MIGRATED, true)
            .apply()
    }

    // region settings

    fun setLanguages(languages: Set<String>) {
        val current = LanguagePreferencesStore.preferences.value.prioritized
        val ordered = current.filter { it in languages } +
            MusicLanguages.all.filter { it in languages && it !in current }
        LanguagePreferencesStore.setPrioritized(ordered.distinct())
        invalidateFeed()
    }

    fun setMood(mood: String) {
        if (_activeMood.value == mood) return
        _activeMood.value = mood
        prefs?.edit()?.putString(KEY_SELECTED_MOOD, mood)?.apply()
        invalidateFeed()
    }

    fun invalidateFeed() {
        cachedFeed = null
    }

    // endregion

    // region listening events

    /** A start is recorded as a start: it proves hearing, never taste. */
    fun recordSongPlayed(song: Song) {
        ListeningHistory.record(song, EventKind.STARTED, 0L, song.durationSeconds * 1000L)
    }

    fun recordSkip(song: Song, watchedMs: Long) {
        ListeningHistory.record(song, EventKind.SKIPPED, watchedMs, song.durationSeconds * 1000L)
    }

    fun recordListen(song: Song, watchedMs: Long, completed: Boolean) {
        ListeningHistory.record(
            song = song,
            kind = if (completed) EventKind.COMPLETED else EventKind.WATCHED,
            watchedMs = watchedMs,
            totalMs = (song.durationSeconds * 1000L).coerceAtLeast(watchedMs)
        )
    }

    fun recordAction(song: Song, kind: EventKind) {
        ListeningHistory.record(song, kind, 0L, song.durationSeconds * 1000L)
    }

    fun clearHistory() {
        ListeningHistory.clear()
        _recentHistory.value = emptyList()
        invalidateFeed()
    }

    // endregion

    // region context

    fun getGreeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Good night"
    }

    fun getCurrentContextMood(): String = if (_activeMood.value != MOOD_AUTO) {
        _activeMood.value
    } else {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..10 -> "Morning Energy"
            in 11..16 -> "Afternoon Focus"
            in 17..20 -> "Evening Chill"
            else -> "Late Night Vibes"
        }
    }

    private fun moodProfile(label: String): Pair<List<Mood>, Energy?> = when (label) {
        "Chill & Relax", "Evening Chill" -> listOf(Mood.CALM) to Energy.LOW
        "Late Night Vibes" -> listOf(Mood.CALM, Mood.NOSTALGIC) to Energy.LOW
        "Energetic & Workout" -> listOf(Mood.ENERGETIC, Mood.PARTY) to Energy.HIGH
        "Morning Energy" -> listOf(Mood.MOTIVATIONAL) to Energy.MEDIUM
        "Romantic Melodies" -> listOf(Mood.ROMANTIC) to Energy.LOW
        "Focus & Study", "Afternoon Focus" -> listOf(Mood.FOCUS) to Energy.LOW
        "Party & Dance" -> listOf(Mood.PARTY, Mood.ENERGETIC) to Energy.HIGH
        else -> emptyList<Mood>() to null
    }

    private fun currentIntent(seed: Song?, preferNew: Boolean = false): ListeningIntent {
        val (moods, energy) = moodProfile(getCurrentContextMood())
        // A clearly calm seed must not drag party rows in, even when the chosen
        // mood says otherwise.
        val seedCalm = seed?.let { calmTitle.containsMatchIn(it.title) } == true
        return ListeningIntent(
            moods = if (seedCalm && moods.isEmpty()) listOf(Mood.CALM) else moods,
            energy = if (seedCalm) Energy.LOW else energy,
            seed = seed,
            preferNewReleases = preferNew,
            currentYear = Calendar.getInstance().get(Calendar.YEAR)
        )
    }

    private fun listenerState(): ListenerState {
        val byId = ListeningHistory.recent().associateBy { it.id }
        val cache = HashMap<String, TrackSignals>()
        val taste = ListeningHistory.profile { id ->
            cache.getOrPut(id) {
                byId[id]?.let { SignalClassifier.forCandidate(it, Retrieval.Library, emptyList()) }
                    ?: TrackSignals.EMPTY
            }
        }
        val events = ListeningHistory.events.value
        val now = System.currentTimeMillis()
        return ListenerState(
            taste = taste,
            heardIds = events.mapTo(HashSet()) { it.trackId },
            recentIds = events.filter { now - it.atMs < RECENT_WINDOW_MS }
                .mapTo(HashSet()) { it.trackId },
            blockedIds = ListeningHistory.blockedTrackIds()
        )
    }

    private fun preferences(): LanguagePreferences = LanguagePreferencesStore.preferences.value

    // endregion

    // region pipeline

    private fun scoreBatch(
        batch: RetrievedBatch,
        intent: ListeningIntent,
        listener: ListenerState,
        preferences: LanguagePreferences
    ): List<ScoredTrack> = batch.tracks.map { song ->
        val signals = SignalClassifier.forCandidate(song, batch.retrieval, batch.sessionLabels)
        CandidateScorer.score(song, batch.retrieval, signals, intent, preferences, listener)
    }

    /**
     * The call the playback path needs: what should follow [seed].
     *
     * The tail comes from the source's own radio for the playing track, narrowed
     * by whichever filter chip matches the listener's mood and languages, so
     * continuing playback follows the same evidence that started it instead of a
     * keyword guess.
     */
    suspend fun nextTracks(
        seed: Song?,
        reservedIds: Set<String> = emptySet(),
        count: Int = 8
    ): Recommendation = withContext(Dispatchers.IO) {
        val intent = currentIntent(seed)
        val prefsNow = preferences()
        val listener = listenerState()
        val batches = if (seed != null) {
            TrackRetrieval.radioBatch(seed, intent, prefsNow)
                .ifEmpty { listOf(searchBatch(seedSimilarQuery(seed), intent, "")) }
        } else {
            moodBatches(intent, prefsNow)
        }
        val candidates = batches.flatMap { scoreBatch(it, intent, listener, prefsNow) }
        val selection = TrackSelector.select(
            candidates,
            count,
            prefsNow,
            Guardrails(
                currentTrackId = seed?.id.orEmpty(),
                reservedIds = reservedIds,
                blockedIds = listener.blockedIds
            )
        )
        Recommendation(selection.songs, explain(selection, seed), selection.notes)
    }

    /**
     * A named mix, built through the same pipeline as everything else.
     *
     * [seed] adds the source's radio for a track on top of the query pool, so a
     * mix started from a song is anchored in real similarity rather than only in
     * the words Dhun typed.
     */
    suspend fun mix(query: String, count: Int = 20, seed: Song? = null): Recommendation =
        withContext(Dispatchers.IO) {
            val intent = currentIntent(seed)
            val prefsNow = preferences()
            val listener = listenerState()
            val language = SignalClassifier.languageOfLabel(query).orEmpty()
            val batches = buildList {
                add(searchBatch(query, intent, language))
                if (seed != null) addAll(TrackRetrieval.radioBatch(seed, intent, prefsNow))
            }
            val candidates = batches.flatMap { scoreBatch(it, intent, listener, prefsNow) }
            val selection = TrackSelector.select(
                candidates,
                count,
                prefsNow,
                Guardrails(
                    currentTrackId = seed?.id.orEmpty(),
                    reservedIds = listener.blockedIds,
                    blockedIds = listener.blockedIds
                )
            )
            Recommendation(selection.songs, explain(selection, seed), selection.notes)
        }

    /** Radio-plus-filter run for an explicit track, e.g. "start a similar mix". */
    suspend fun moreLike(seed: Song, count: Int = 8): Recommendation = withContext(Dispatchers.IO) {
        similarCache[seed.id]?.takeIf {
            System.currentTimeMillis() - it.timestamp < SIMILAR_TTL_MS
        }?.let { cached ->
            return@withContext Recommendation(cached.songs, "Because you played ${seed.title}")
        }
        val result = nextTracks(seed, emptySet(), count)
        if (result.songs.isNotEmpty()) {
            if (similarCache.size > 24) similarCache.clear()
            similarCache[seed.id] = CachedSimilar(System.currentTimeMillis(), result.songs)
        }
        result
    }

    private suspend fun searchBatch(
        query: String,
        intent: ListeningIntent,
        language: String
    ): RetrievedBatch = RetrievedBatch(
        retrieval = Retrieval.Search(query, intent.moods.firstOrNull(), language),
        tracks = TrackRetrieval.search(query)
    )

    /**
     * Mood pools are Dhun's own asking, so they rank as QUERY_INTENT only. The
     * engine still prefers radio evidence wherever the source offers it, which is
     * why these pools never out-score a filtered radio session.
     */
    private suspend fun moodBatches(
        intent: ListeningIntent,
        preferences: LanguagePreferences,
        qualifier: String = ""
    ): List<RetrievedBatch> {
        val moodWord = intent.moods.firstOrNull()?.label?.lowercase() ?: "popular"
        return preferences.prioritized.take(2).ifEmpty { listOf("") }.map { language ->
            val query = buildString {
                if (qualifier.isNotEmpty()) append(qualifier).append(' ')
                if (language.isNotEmpty()) append(language).append(' ')
                append(moodWord).append(" songs")
                if (intent.preferNewReleases) append(' ').append(intent.currentYear)
            }
            searchBatch(query, intent, language)
        }
    }

    private fun seedSimilarQuery(seed: Song): String {
        val artist = primaryArtist(seed)
        return if (artist == "Unknown") {
            "${seed.title} songs"
        } else {
            "$artist ${seed.title} similar songs"
        }
    }

    private fun explain(selection: Selection, seed: Song?): String {
        val top = selection.chosen.firstOrNull()
            ?: return selection.notes.firstOrNull() ?: "No verified match yet"
        val evidence = top.term("similarity")?.takeIf { it.value >= 0.6f }?.evidence
            ?: top.term("mood")?.takeIf { it.value >= 0.5f }?.evidence
            ?: top.term("language")?.evidence
            ?: "found beside ${top.song.resultType.lowercase().ifEmpty { "your listening" }}"
        val head = if (seed != null) "Built from ${seed.title}" else "Tuned to ${getCurrentContextMood()}"
        return "$head · $evidence"
    }

    // endregion

    // region home feed

    /**
     * Every shelf gets its own retrieval pool, so a full "Made for you" cannot
     * leave "Trending" picking over the same rows. Cross-shelf repeats are still
     * impossible: each pick adds its recording key to a shared set.
     */
    suspend fun loadHomeFeed(
        favorites: List<Song>,
        currentSong: Song? = null
    ): HomeFeed = withContext(Dispatchers.IO) {
        val listener = listenerState()
        val prefsNow = preferences()
        val intent = currentIntent(currentSong)
        val key = feedKey(favorites, currentSong?.id, prefsNow)
        cachedFeed?.takeIf {
            it.key == key && System.currentTimeMillis() - it.timestamp < CACHE_TTL_MS
        }?.let { return@withContext it.feed }

        val seed = currentSong ?: _recentHistory.value.firstOrNull()?.song
        val freshIntent = currentIntent(currentSong, preferNew = true)
        val artistName = listener.taste.artistWeights.keys.firstOrNull()

        val pools = coroutineScope {
            val radio = async {
                if (seed == null) emptyList() else TrackRetrieval.radioBatch(seed, intent, prefsNow)
            }
            val mood = async { moodBatches(intent, prefsNow) }
            val trending = async { moodBatches(intent, prefsNow, qualifier = "trending") }
            val fresh = async { moodBatches(freshIntent, prefsNow, qualifier = "new") }
            val artist = async {
                if (artistName == null) emptyList()
                else listOf(searchBatch("$artistName songs", currentIntent(null), ""))
            }
            mapOf(
                "radio" to radio.await(),
                "mood" to mood.await(),
                "trending" to trending.await(),
                "fresh" to fresh.await(),
                "artist" to artist.await()
            )
        }

        val used = HashSet<String>()
        currentSong?.let { used += recordingKey(it) }

        fun pick(
            pool: List<RetrievedBatch>,
            forIntent: ListeningIntent,
            count: Int
        ): List<Song> {
            val candidates = pool.flatMap { scoreBatch(it, forIntent, listener, prefsNow) }
            val selection = TrackSelector.select(
                candidates,
                count,
                prefsNow,
                Guardrails(
                    currentTrackId = currentSong?.id.orEmpty(),
                    reservedIds = listener.blockedIds,
                    blockedIds = listener.blockedIds,
                    forbiddenTitleKeys = used
                )
            )
            selection.songs.forEach { used += recordingKey(it) }
            return selection.songs
        }

        val madeForYou = pick(pools.getValue("radio") + pools.getValue("mood"), intent, 10)
        val topPicks = pick(pools.getValue("mood"), intent, 8)
        val trending = pick(pools.getValue("trending"), intent, 10)
        val freshFinds = pick(pools.getValue("fresh"), freshIntent, 10)
        val artistSongs = pick(pools.getValue("artist"), currentIntent(null), 8)

        val history = _recentHistory.value
        val continueListening = history.asSequence()
            .map { it.song }
            .filter { it.id != currentSong?.id }
            .distinctBy { it.id }
            .take(6)
            .toList()
        val heavyRotation = history.filter { it.playCount > 1 }
            .sortedByDescending { it.playCount }
            .map { it.song }
            .distinctBy { it.id }
            .take(8)

        val recentIds = history.take(10).map { it.song.id }.toSet()
        val forgotten = favorites
            .filter { it.id !in recentIds && it.id !in listener.blockedIds }
            .distinctBy { recordingKey(it) }
            .take(8)

        val creditedArtist = pools.getValue("artist").firstOrNull()
            ?.tracks?.firstOrNull()
            ?.let { primaryArtist(it) }
            ?.takeIf { artistSongs.size >= 2 }

        val feed = HomeFeed(
            continueListening = continueListening,
            madeForYou = madeForYou,
            topPicks = topPicks,
            becauseYouListened = creditedArtist?.let { it to artistSongs },
            topArtists = rankArtists(listener.taste, history),
            freshFinds = freshFinds,
            trending = trending,
            heavyRotation = heavyRotation,
            forgottenFavorites = forgotten,
            isPersonalized = history.isNotEmpty() || favorites.isNotEmpty()
        )
        cachedFeed = CachedFeed(key, System.currentTimeMillis(), feed)
        feed
    }

    private fun rankArtists(taste: TasteProfile, history: List<HistoryItem>): List<ArtistShelf> {
        if (taste.artistWeights.isEmpty()) return emptyList()
        val displayOf = HashMap<String, String>()
        val artworkOf = HashMap<String, String>()
        history.forEach { item ->
            val key = primaryArtist(item.song)
            if (key == "unknown") return@forEach
            displayOf.putIfAbsent(key, item.song.artist.split(",").first().trim())
            artworkOf.putIfAbsent(key, item.song.thumbnailUrl)
        }
        return taste.artistWeights.entries
            .filter { it.value > 0f }
            .sortedByDescending { it.value }
            .map { (key, _) ->
                ArtistShelf(
                    name = displayOf[key] ?: key.replaceFirstChar { it.uppercase() },
                    artworkUrl = artworkOf[key].orEmpty(),
                    playCount = history.count { primaryArtist(it.song) == key }
                )
            }
            .take(6)
    }

    private fun feedKey(
        favorites: List<Song>,
        currentSongId: String?,
        preferences: LanguagePreferences
    ): String = listOf(
        getCurrentContextMood(),
        preferences.prioritized.joinToString(","),
        preferences.strict.toString(),
        preferences.explorationPercent.toString(),
        _recentHistory.value.take(4).joinToString("|") { "${it.song.id}:${it.playCount}" },
        favorites.take(4).joinToString("|") { it.id },
        currentSongId.orEmpty()
    ).joinToString("::")

    /**
     * A Browse lane, run through the same gates as everything else.
     *
     * The lane owns the mood for this list: picking "Chill" while the session
     * mood says Party means the listener asked for calm here, so the lane wins
     * and the calm evidence decides what may appear.
     */
    suspend fun browse(laneName: String, count: Int = 20): Recommendation = withContext(Dispatchers.IO) {
        val lane = browseLaneTable[laneName]
        val base = lane?.first ?: laneName.lowercase()
        val current = currentIntent(null)
        val intent = current.copy(
            moods = listOfNotNull(lane?.second).ifEmpty { current.moods },
            preferNewReleases = laneName == "New Music"
        )
        val prefsNow = preferences()
        val language = prefsNow.prioritized.joinToString(" ")
        val query = if (language.isEmpty()) base else "$base $language"
        val batch = searchBatch(query, intent, prefsNow.prioritized.firstOrNull().orEmpty())
        val listener = listenerState()
        val candidates = scoreBatch(batch, intent, listener, prefsNow)
        val selection = TrackSelector.select(
            candidates,
            count,
            prefsNow,
            Guardrails(reservedIds = listener.blockedIds, blockedIds = listener.blockedIds)
        )
        Recommendation(selection.songs, "Browsing $laneName", selection.notes)
    }

    /**
     * The featured mix: the listener's current intent, with no query written by
     * a screen.
     */
    suspend fun todaysMix(count: Int = 20): Recommendation = withContext(Dispatchers.IO) {
        val prefsNow = preferences()
        val listener = listenerState()
        val intent = currentIntent(null)
        val batches = moodBatches(intent, prefsNow)
        val candidates = batches.flatMap { scoreBatch(it, intent, listener, prefsNow) }
        val selection = TrackSelector.select(
            candidates,
            count,
            prefsNow,
            Guardrails(reservedIds = listener.blockedIds, blockedIds = listener.blockedIds)
        )
        Recommendation(
            songs = selection.songs,
            reason = "Tuned to ${getCurrentContextMood()}",
            notes = selection.notes
        )
    }

    /**
     * Discovery's fresh-and-trending row: two retrievals, one decision.
     *
     * The screen used to write these queries itself and drop tracks by title.
     * Both pools now come back with their own evidence, are scored under the
     * intent that retrieved them, and are deduped by the selector, so a
     * re-release cannot occupy the new slot and the trending one at once.
     */
    suspend fun freshAndTrending(count: Int = 12): Recommendation = withContext(Dispatchers.IO) {
        val prefsNow = preferences()
        val listener = listenerState()
        val base = currentIntent(null)
        val freshIntent = base.copy(preferNewReleases = true)
        val candidates = coroutineScope {
            val fresh = async { moodBatches(freshIntent, prefsNow, qualifier = "new") }
            val trending = async { moodBatches(base, prefsNow, qualifier = "trending") }
            val freshBatches = fresh.await()
            val trendingBatches = trending.await()
            freshBatches.flatMap { scoreBatch(it, freshIntent, listener, prefsNow) } +
                trendingBatches.flatMap { scoreBatch(it, base, listener, prefsNow) }
        }
        val selection = TrackSelector.select(
            candidates,
            count,
            prefsNow,
            Guardrails(reservedIds = listener.blockedIds, blockedIds = listener.blockedIds)
        )
        val languageNote = prefsNow.prioritized.take(2).joinToString(", ")
        Recommendation(
            songs = selection.songs,
            reason = if (languageNote.isEmpty()) {
                "New and trending across the catalogue"
            } else {
                "New and trending in $languageNote"
            },
            notes = selection.notes
        )
    }

    /** The lanes Browse offers, so the chip list and the queries cannot drift. */    val browseLanes: List<String> get() = browseLaneTable.keys.toList()

    private val browseLaneTable: Map<String, Pair<String, Mood?>> = mapOf(
        "Top 100" to ("top 100 hits" to null),
        "New Music" to ("new music releases" to null),
        "Bollywood" to ("latest bollywood hits" to null),
        "Punjabi" to ("latest punjabi hits" to null),
        "Pop" to ("global pop hits" to null),
        "Hip-Hop" to ("hip hop rap hits" to null),
        "Chill" to ("lofi chill beats" to Mood.CALM),
        "Romantic" to ("romantic love songs" to Mood.ROMANTIC)
    )

    // endregion
}
