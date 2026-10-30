package com.sangeet.music.collection

import android.content.Context
import android.content.SharedPreferences
import com.sangeet.music.api.InnerTubeClient
import com.sangeet.music.download.NetworkMonitor
import com.sangeet.music.model.Song
import com.sangeet.music.model.musicOnly
import com.sangeet.music.model.recordingKey
import com.sangeet.music.model.songFromJson
import com.sangeet.music.model.toJsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class CollectionState(
    val tracks: List<Song> = emptyList(),
    val isLoading: Boolean = false,
    val loadedAt: Long = 0L,
    /** True once every query for this collection has been pulled at full depth. */
    val isComplete: Boolean = false,
    /** Nothing to show and no network to fetch it with. */
    val unavailable: Boolean = false,
    /** A pull ran on a live connection and the source handed back no songs. */
    val sourceEmpty: Boolean = false
)

/**
 * Fills editorial collections from live search.
 *
 * A search response always carries its whole page (~30 rows, roughly 15 of them
 * songs) whatever we ask the parser to keep, so a card costs a single cheap query
 * for artwork while an opened collection reads every query at full depth. Cards the
 * listener can already see are then filled one at a time in the background, which is
 * what lets a tile state a real track count instead of the preview's four.
 */
object CollectionEngine {

    const val PREVIEW_SIZE = 4

    private const val PREVIEW_TTL_MS = 6 * 60 * 60_000L
    private const val FULL_TTL_MS = 25 * 60_000L
    private const val QUERY_BATCH = 3
    private const val QUERY_PAGE = 30
    private const val WARM_UP_GAP_MS = 700L
    private const val MAX_WARM_UPS = 24
    private const val EMPTY_RETRY_MS = 1_800L
    private const val CACHE_KEY = "tracks"
    private const val CACHE_MAX = 120

    private val states = ConcurrentHashMap<String, MutableStateFlow<CollectionState>>()
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val queued = ConcurrentHashMap.newKeySet<String>()
    private val requests = Channel<String>(Channel.UNLIMITED)
    private val warmUps = AtomicInteger()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    /** Lets a collection open with the list it held last time, before any network call. */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    init {
        scope.launch {
            for (collectionId in requests) {
                queued.remove(collectionId)
                val collection = ChartCollections.byId(collectionId) ?: continue
                delay(WARM_UP_GAP_MS)
                load(collection)
            }
        }
    }

    fun observe(collectionId: String): StateFlow<CollectionState> = mutable(collectionId)

    private fun mutable(collectionId: String): MutableStateFlow<CollectionState> =
        states.computeIfAbsent(collectionId) { MutableStateFlow(CollectionState()) }

    fun snapshot(collectionId: String): CollectionState = states[collectionId]?.value ?: CollectionState()

    suspend fun ensurePreview(collection: ChartCollection) {
        val flow = mutable(collection.id)
        if (flow.value.tracks.size >= PREVIEW_SIZE && isFresh(flow.value, PREVIEW_TTL_MS)) return
        withCollectionLock(collection.id) {
            hydrate(collection.id, flow)
            val current = flow.value
            if (current.tracks.size >= PREVIEW_SIZE && isFresh(current, PREVIEW_TTL_MS)) return@withCollectionLock
            if (current.tracks.isNotEmpty()) return@withCollectionLock
            if (!NetworkMonitor.isOnlineNow()) {
                flow.value = current.copy(unavailable = true)
                return@withCollectionLock
            }
            flow.value = current.copy(isLoading = true, unavailable = false, sourceEmpty = false)
            val tracks = gatherPreview(collection)
            flow.value = current.copy(
                tracks = tracks,
                isLoading = false,
                loadedAt = if (tracks.isNotEmpty()) System.currentTimeMillis() else 0L,
                unavailable = tracks.isEmpty() && !NetworkMonitor.isOnlineNow(),
                sourceEmpty = tracks.isEmpty() && NetworkMonitor.isOnlineNow()
            )
            if (tracks.isNotEmpty()) scope.launch { writeCache(collection.id, tracks) }
        }
    }

    suspend fun load(collection: ChartCollection, force: Boolean = false) {
        val flow = mutable(collection.id)
        withCollectionLock(collection.id) {
            hydrate(collection.id, flow)
            val current = flow.value
            if (current.isComplete && !force) return@withCollectionLock
            if (!NetworkMonitor.isOnlineNow()) {
                flow.value = current.copy(unavailable = current.tracks.isEmpty())
                return@withCollectionLock
            }
            flow.value = current.copy(isLoading = true, unavailable = false, sourceEmpty = false)
            val held = LinkedHashMap<String, Song>()
            val recordings = HashSet<String>()
            collection.queries.chunked(QUERY_BATCH).forEach { batch ->
                if (held.size >= collection.targetTracks) return@forEach
                merge(held, recordings, pull(batch, QUERY_PAGE))
                if (held.isNotEmpty()) publish(flow, held, collection.targetTracks)
            }
            if (held.isEmpty()) retryOnce(collection, held, recordings, flow)
            val tracks = held.values.take(collection.targetTracks).toList()
            val keep = if (tracks.isEmpty()) current.tracks else tracks
            val online = NetworkMonitor.isOnlineNow()
            flow.value = CollectionState(
                tracks = keep,
                loadedAt = if (keep.isNotEmpty()) System.currentTimeMillis() else current.loadedAt,
                isComplete = keep.isNotEmpty(),
                unavailable = keep.isEmpty() && !online,
                sourceEmpty = keep.isEmpty() && online
            )
            if (tracks.isNotEmpty()) scope.launch { writeCache(collection.id, tracks) }
        }
    }

    suspend fun refresh(collection: ChartCollection) = load(collection, force = true)

    fun invalidate(collectionId: String) {
        states[collectionId]?.value = CollectionState()
    }

    /**
     * Queues a background fill for a card the listener is looking at. Serial, so a
     * rail of cards trickles in rather than firing every query at once, and unmetered
     * only, because a page of search results is a heavy payload to spend on mobile data.
     */
    fun warmUp(collection: ChartCollection) {
        val state = snapshot(collection.id)
        if (state.isComplete || state.sourceEmpty) return
        if (warmUps.get() >= MAX_WARM_UPS) return
        if (!NetworkMonitor.isOnlineNow() || !NetworkMonitor.isUnmeteredNow()) return
        if (!queued.add(collection.id)) return
        warmUps.incrementAndGet()
        runCatching { requests.trySend(collection.id) }
    }

    private suspend fun gatherPreview(collection: ChartCollection): List<Song> {
        val held = LinkedHashMap<String, Song>()
        val recordings = HashSet<String>()
        for (query in collection.queries.take(2)) {
            merge(held, recordings, pull(listOf(query), QUERY_PAGE))
            if (held.size >= PREVIEW_SIZE) break
        }
        return held.values.take(PREVIEW_SIZE).toList()
    }

    /**
     * A refused or empty page is usually a momentary one, so an empty-handed pull
     * asks again after a pause rather than leaving the card at zero songs.
     */
    private suspend fun retryOnce(
        collection: ChartCollection,
        held: MutableMap<String, Song>,
        recordings: MutableSet<String>,
        flow: MutableStateFlow<CollectionState>
    ) {
        val query = collection.queries.firstOrNull() ?: return
        if (!NetworkMonitor.isOnlineNow()) return
        delay(EMPTY_RETRY_MS)
        merge(held, recordings, pull(listOf(query), QUERY_PAGE))
        if (held.isNotEmpty()) publish(flow, held, collection.targetTracks)
    }

    /** One batched pass over [queries], keeping only rows the source marks as songs. */
    private suspend fun pull(queries: List<String>, perQuery: Int): List<Song> =
        coroutineScope {
            queries
                .chunked(QUERY_BATCH)
                .flatMap { batch ->
                    batch.map { query ->
                        async {
                            runCatching { InnerTubeClient.search(query, limit = perQuery) }
                                .getOrNull()
                                .orEmpty()
                        }
                    }.awaitAll()
                }
                .flatten()
                .musicOnly()
        }

    /** Adds unseen songs, once per video and once per recording across versions. */
    private fun merge(
        held: MutableMap<String, Song>,
        recordings: MutableSet<String>,
        rows: List<Song>
    ) {
        for (song in rows) {
            if (song.id.isBlank()) continue
            if (!recordings.add(recordingKey(song))) continue
            if (!held.containsKey(song.id)) held[song.id] = song
        }
    }

    private fun publish(
        flow: MutableStateFlow<CollectionState>,
        held: Map<String, Song>,
        limit: Int
    ) {
        val partial = held.values.take(limit).toList()
        flow.value = flow.value.copy(
            tracks = partial,
            isLoading = true,
            loadedAt = System.currentTimeMillis(),
            isComplete = false,
            unavailable = false,
            sourceEmpty = false
        )
    }

    private fun isFresh(state: CollectionState, ttlMs: Long): Boolean =
        state.loadedAt > 0L && System.currentTimeMillis() - state.loadedAt < ttlMs

    /**
     * Restores the list this collection held last time, off the main thread and only
     * while nothing is showing. A cached list is never marked complete, so the live
     * pull still runs and replaces it; the cache exists so the screen is never blank
     * and an offline or failed open still reads as the same collection.
     */
    private suspend fun hydrate(collectionId: String, flow: MutableStateFlow<CollectionState>) {
        if (appContext == null) return
        if (flow.value.tracks.isNotEmpty()) return
        val cached = readCache(collectionId)
        if (cached.isEmpty()) return
        flow.value = flow.value.copy(
            tracks = cached,
            isLoading = true,
            loadedAt = System.currentTimeMillis(),
            unavailable = false,
            sourceEmpty = false
        )
    }

    private suspend fun writeCache(collectionId: String, tracks: List<Song>) {
        val songs = tracks.take(CACHE_MAX)
        withContext(Dispatchers.IO) {
            val store = storeFor(collectionId) ?: return@withContext
            val json = JSONArray().apply { songs.forEach { put(it.toJsonObject()) } }.toString()
            store.edit().putString(CACHE_KEY, json).apply()
        }
    }

    private suspend fun readCache(collectionId: String): List<Song> =
        withContext(Dispatchers.IO) {
            // A card that scrolls into view hydrates from its own preferences file:
            // opening it touches disk and parsing up to CACHE_MAX tracks is real
            // work, so none of it may run on the thread drawing the card.
            val store = storeFor(collectionId) ?: return@withContext emptyList()
            parseTracks(store.getString(CACHE_KEY, null))
        }

    private fun storeFor(collectionId: String): SharedPreferences? =
        appContext?.getSharedPreferences("dhun_collection_$collectionId", Context.MODE_PRIVATE)

    internal fun parseTracks(raw: String?): List<Song> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val songs = LinkedHashMap<String, Song>()
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val song = songFromJson(obj) ?: continue
                songs[song.id] = song
            }
            songs.values.toList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun withCollectionLock(collectionId: String, block: suspend () -> Unit) {
        locks.computeIfAbsent(collectionId) { Mutex() }.withLock { block() }
    }
}
