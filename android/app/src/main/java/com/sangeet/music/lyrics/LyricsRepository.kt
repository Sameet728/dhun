package com.sangeet.music.lyrics

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.sangeet.music.api.LyricsClient
import com.sangeet.music.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Lyrics pipeline: LRCLIB (synced when the community has it, otherwise plain),
 * then lyrics.ovh, then an honest miss. Results are cached on disk so the same
 * song opens instantly and works offline. No timestamps are ever invented.
 */
object LyricsRepository {
    private const val TAG = "DhunLyrics"
    private const val LRCLIB_BASE = "https://lrclib.net/api"
    private const val USER_AGENT = "Dhun/1.0 (Android)"

    internal const val CACHE_VERSION = 1
    private const val CACHE_SUBDIR = "lyrics/v1"
    private const val MAX_CACHE_FILES = 100
    private const val MAX_CACHE_BYTES = 2L * 1024 * 1024
    private const val MEMORY_CACHE_SIZE = 20
    private const val MISS_CACHE_SIZE = 32
    private const val NEGATIVE_TTL_MS = 10 * 60 * 1000L
    private const val THROTTLE_MS = 700L
    private const val PREFETCH_DELAY_MS = 1200L
    private const val PREFETCH_LIMIT = 50
    private const val MIN_SEARCH_SCORE = 70

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .build()

    private val memoryCache = SimpleLru<String, CachedLyrics>(MEMORY_CACHE_SIZE)
    private val misses = SimpleLru<String, Long>(MISS_CACHE_SIZE)
    private val songLocks = ConcurrentHashMap<String, Mutex>()
    private val throttleLock = Mutex()
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var lastRequestAt = 0L
    private var appContext: Context? = null
    private var cacheDirectory: File? = null

    @Volatile
    private var prefetchStarted = false

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        cacheDirectory = File(app.filesDir, CACHE_SUBDIR)
    }

    suspend fun load(song: Song, durationSeconds: Long? = null): LyricsLoad = withContext(Dispatchers.IO) {
        memoryCache.get(song.id)?.toLoad(fromCache = true)?.let { return@withContext it }

        readCacheFile(song.id)?.let { cached ->
            memoryCache.put(song.id, cached)
            cached.toLoad(fromCache = true)?.let { return@withContext it }
        }

        val context = appContext
        if (context == null || !isOnline(context)) {
            return@withContext LyricsLoad.OfflineNoCache
        }

        val missedAt = misses.get(song.id)
        if (missedAt != null && System.currentTimeMillis() - missedAt < NEGATIVE_TTL_MS) {
            return@withContext LyricsLoad.NotFound
        }

        val lock = songLocks.computeIfAbsent(song.id) { Mutex() }
        lock.withLock {
            memoryCache.get(song.id)?.toLoad(fromCache = true)?.let { return@withLock it }
            readCacheFile(song.id)?.let { cached ->
                memoryCache.put(song.id, cached)
                cached.toLoad(fromCache = true)?.let { return@withLock it }
            }

            val resolved = fetchFresh(song, resolveDuration(song, durationSeconds))
            val content = resolved?.toContent()
            if (resolved == null || content == null) {
                misses.put(song.id, System.currentTimeMillis())
                LyricsLoad.NotFound
            } else {
                misses.remove(song.id)
                memoryCache.put(song.id, resolved)
                writeCacheFile(song.id, resolved)
                LyricsLoad.Loaded(
                    content = content,
                    fromCache = false,
                    fetchedAt = resolved.fetchedAt
                )
            }
        }
    }

    /**
     * Warms the cache for saved music on unmetered Wi-Fi. Bounded to
     * [PREFETCH_LIMIT] songs per process and one request every 1.2 s; stops as
     * soon as the network is no longer Wi-Fi.
     */
    fun prefetch(songs: List<Song>) {
        val context = appContext ?: return
        if (prefetchStarted) return
        prefetchStarted = true
        if (!isUnmeteredWifi(context)) return

        prefetchScope.launch {
            var attempted = 0
            for (song in songs.distinctBy { it.id }) {
                if (attempted >= PREFETCH_LIMIT) break
                if (!isUnmeteredWifi(context)) break
                if (memoryCache.get(song.id) != null) continue
                if (cacheFile(song.id)?.exists() == true) continue

                attempted++
                load(song)
                delay(PREFETCH_DELAY_MS)
            }
        }
    }

    fun cacheStats(): Pair<Int, Long> {
        val files = cacheFiles() ?: return 0 to 0L
        return files.size to files.sumOf { it.length() }
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        memoryCache.clear()
        misses.clear()
        cacheFiles()?.forEach { runCatching { it.delete() } }
    }

    private fun resolveDuration(song: Song, provided: Long?): Long? {
        val candidate = provided?.takeIf { it in 1L..86400L }
            ?: song.durationSeconds.takeIf { it in 1L..86400L }
        return candidate
    }

    private suspend fun fetchFresh(song: Song, durationSeconds: Long?): CachedLyrics? {
        val title = cleanQueryTitle(song.title)
        if (title.isBlank()) return null
        val artist = cleanQueryArtist(song.artist)

        val lrclib = lrclibGet(title, artist, durationSeconds)
            ?: lrclibSearch(title, artist, durationSeconds)
        if (lrclib != null) return lrclib

        val fallback = LyricsClient.fetch(song.title, song.artist)
        if (!fallback.isNullOrBlank()) {
            return CachedLyrics(
                source = LyricsSource.LYRICS_OVH,
                fetchedAt = System.currentTimeMillis(),
                instrumental = false,
                syncedLines = emptyList(),
                plainText = fallback
            )
        }
        return null
    }

    private suspend fun lrclibGet(
        title: String,
        artist: String,
        durationSeconds: Long?
    ): CachedLyrics? {
        if (artist.isBlank()) return null
        val url = buildString {
            append(LRCLIB_BASE).append("/get?artist_name=").append(encode(artist))
            append("&track_name=").append(encode(title))
            if (durationSeconds != null) append("&duration=").append(durationSeconds)
        }
        val body = requestBody(url) ?: return null
        return try {
            JSONObject(body).toCachedLyrics()
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun lrclibSearch(
        title: String,
        artist: String,
        durationSeconds: Long?
    ): CachedLyrics? {
        val url = buildString {
            append(LRCLIB_BASE).append("/search?")
            if (artist.isBlank()) {
                append("q=").append(encode(title))
            } else {
                append("track_name=").append(encode(title))
                append("&artist_name=").append(encode(artist))
            }
        }
        val body = requestBody(url) ?: return null
        val results = try {
            JSONArray(body)
        } catch (_: Exception) {
            return null
        }
        if (results.length() == 0) return null

        var best: JSONObject? = null
        var bestScore = 0
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val instrumental = item.optBoolean("instrumental", false)
            val synced = item.optString("syncedLyrics")
            val plain = item.optString("plainLyrics")
            if (!instrumental && synced.isBlank() && plain.isBlank()) continue

            val candidate = LyricsSearchCandidate(
                trackName = item.optString("trackName"),
                artistName = item.optString("artistName"),
                durationSeconds = item.optLong("duration", 0L),
                hasSynced = synced.isNotBlank()
            )
            val score = scoreLyricsCandidate(candidate, title, artist, durationSeconds)
            if (score > bestScore) {
                bestScore = score
                best = item
            }
        }

        if (best == null || bestScore < MIN_SEARCH_SCORE) return null
        return best.toCachedLyrics()
    }

    private fun JSONObject.toCachedLyrics(): CachedLyrics? {
        val instrumental = optBoolean("instrumental", false)
        val synced = parseLrc(optString("syncedLyrics"))
        val plain = optString("plainLyrics").trim()
        if (!instrumental && synced.isEmpty() && plain.isEmpty()) return null
        return CachedLyrics(
            source = LyricsSource.LRCLIB,
            fetchedAt = System.currentTimeMillis(),
            instrumental = instrumental,
            syncedLines = synced,
            plainText = plain
        )
    }

    /**
     * Single global throttle plus one retry for 5xx/IO errors. 429 responses
     * honor `Retry-After` (capped at 5 s) before retrying once.
     */
    private suspend fun requestBody(url: String): String? {
        var attempt = 0
        while (attempt < 2) {
            throttle()
            val request = try {
                Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
            } catch (_: Exception) {
                return null
            }

            var retryDelayMs: Long
            try {
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) return response.body?.string()
                    if (response.code == 404) return null
                    if (response.code == 429 || response.code in 500..599) {
                        val headerSeconds = response.header("Retry-After")
                            ?.toLongOrNull()
                            ?.coerceIn(1, 5)
                        retryDelayMs = if (response.code == 429) {
                            (headerSeconds ?: 2L) * 1000L
                        } else {
                            800L
                        }
                    } else {
                        return null
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Lyrics request failed: ${e.message}")
                retryDelayMs = 600L
            }

            attempt++
            if (attempt >= 2 || retryDelayMs < 0) return null
            delay(retryDelayMs)
        }
        return null
    }

    private suspend fun throttle() {
        throttleLock.withLock {
            val waitMs = THROTTLE_MS - (System.currentTimeMillis() - lastRequestAt)
            if (waitMs > 0) delay(waitMs)
            lastRequestAt = System.currentTimeMillis()
        }
    }

    private fun readCacheFile(songId: String): CachedLyrics? {
        val file = cacheFile(songId) ?: return null
        if (!file.exists()) return null
        val cached = try {
            parseCache(file.readText())
        } catch (_: Exception) {
            null
        }
        if (cached == null) {
            runCatching { file.delete() }
            return null
        }
        runCatching { file.setLastModified(System.currentTimeMillis()) }
        return cached
    }

    private fun writeCacheFile(songId: String, cached: CachedLyrics) {
        val directory = cacheDirectory ?: return
        val file = cacheFile(songId) ?: return
        try {
            if (!directory.exists()) directory.mkdirs()
            val temp = File(directory, "${file.name}.tmp")
            temp.writeText(serializeCache(cached))
            if (!temp.renameTo(file)) {
                file.writeText(temp.readText())
                temp.delete()
            }
            pruneCache(directory)
        } catch (e: Exception) {
            Log.w(TAG, "Could not cache lyrics: ${e.message}")
        }
    }

    private fun cacheFile(songId: String): File? {
        val directory = cacheDirectory ?: return null
        val safe = songId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(64)
        if (safe.isEmpty()) return null
        return File(directory, "$safe.json")
    }

    private fun cacheFiles(): Array<File>? {
        val directory = cacheDirectory ?: return null
        return directory.listFiles { file -> file.isFile && file.name.endsWith(".json") }
    }

    private fun pruneCache(directory: File) {
        val files = directory
            .listFiles { file -> file.isFile && file.name.endsWith(".json") }
            ?.sortedBy { it.lastModified() }
            ?: return
        var totalBytes = files.sumOf { it.length() }
        var count = files.size
        for (file in files) {
            if (count <= MAX_CACHE_FILES && totalBytes <= MAX_CACHE_BYTES) break
            val length = file.length()
            if (file.delete()) {
                count--
                totalBytes -= length
            }
        }
    }

    private fun isOnline(context: Context): Boolean {
        return try {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = manager.activeNetwork ?: return false
            val capabilities = manager.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    private fun isUnmeteredWifi(context: Context): Boolean {
        return try {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = manager.activeNetwork ?: return false
            val capabilities = manager.getNetworkCapabilities(network) ?: return false
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        } catch (_: Exception) {
            false
        }
    }

    internal fun serializeCache(cached: CachedLyrics): String {
        return JSONObject().apply {
            put("version", CACHE_VERSION)
            put("source", cached.source.name)
            put("fetchedAt", cached.fetchedAt)
            put("instrumental", cached.instrumental)
            if (cached.syncedLines.isNotEmpty()) {
                put(
                    "lines",
                    JSONArray().apply {
                        cached.syncedLines.forEach { line ->
                            put(
                                JSONObject().apply {
                                    put("timeMs", line.timeMs)
                                    put("text", line.text)
                                }
                            )
                        }
                    }
                )
            }
            if (cached.plainText.isNotBlank()) put("plain", cached.plainText)
        }.toString()
    }

    internal fun parseCache(raw: String?): CachedLyrics? {
        if (raw.isNullOrBlank()) return null
        return try {
            val json = JSONObject(raw)
            if (json.optInt("version", -1) != CACHE_VERSION) return null
            val source = runCatching {
                LyricsSource.valueOf(json.optString("source"))
            }.getOrNull() ?: return null

            val lines = mutableListOf<SyncedLyricLine>()
            val array = json.optJSONArray("lines")
            if (array != null) {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val text = item.optString("text").trim()
                    val timeMs = item.optLong("timeMs", -1L)
                    if (text.isNotEmpty() && timeMs >= 0) {
                        lines.add(SyncedLyricLine(timeMs, text))
                    }
                }
            }

            val plain = json.optString("plain").trim()
            val instrumental = json.optBoolean("instrumental", false)
            val fetchedAt = json.optLong("fetchedAt", 0L)
            if (!instrumental && lines.isEmpty() && plain.isEmpty()) return null

            CachedLyrics(
                source = source,
                fetchedAt = fetchedAt,
                instrumental = instrumental,
                syncedLines = lines.sortedBy { it.timeMs },
                plainText = plain
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun cleanQueryTitle(raw: String): String =
        raw.replace(PAREN_GROUP, " ")
            .replace(BRACKET_GROUP, " ")
            .replace(TITLE_NOISE, " ")
            .substringBefore("|")
            .replace(WHITESPACE, " ")
            .trim()

    private fun cleanQueryArtist(raw: String): String {
        val first = raw.split(",").firstOrNull()?.trim().orEmpty()
        val cleaned = first.replace(WHITESPACE, " ").trim()
        return if (cleaned.equals("unknown", ignoreCase = true)) "" else cleaned
    }
}

internal data class LyricsSearchCandidate(
    val trackName: String,
    val artistName: String,
    val durationSeconds: Long,
    val hasSynced: Boolean
)

internal fun scoreLyricsCandidate(
    candidate: LyricsSearchCandidate,
    title: String,
    artist: String,
    durationSeconds: Long?
): Int {
    val wantedTitle = normalizeLyricsText(title)
    val candidateTitle = normalizeLyricsText(candidate.trackName)
    if (wantedTitle.isEmpty() || candidateTitle.isEmpty()) return 0

    var score =
        if (candidateTitle == wantedTitle) 100
        else if (candidateTitle.contains(wantedTitle) || wantedTitle.contains(candidateTitle)) 40
        else return 0

    val wantedArtist = normalizeLyricsText(artist)
    val candidateArtist = normalizeLyricsText(candidate.artistName)
    if (wantedArtist.isNotEmpty() && candidateArtist.isNotEmpty() &&
        (candidateArtist.contains(wantedArtist) || wantedArtist.contains(candidateArtist))
    ) {
        score += 30
    }

    if (durationSeconds != null && durationSeconds > 0 &&
        candidate.durationSeconds > 0 &&
        abs(candidate.durationSeconds - durationSeconds) <= 3
    ) {
        score += 20
    }

    if (candidate.hasSynced) score += 10
    return score
}

internal fun normalizeLyricsText(raw: String): String =
    raw.lowercase(Locale.ROOT)
        .replace(PAREN_GROUP, " ")
        .replace(BRACKET_GROUP, " ")
        .replace(TITLE_NOISE, " ")
        .replace(NON_ALPHANUMERIC, " ")
        .replace(WHITESPACE, " ")
        .trim()

internal data class CachedLyrics(
    val source: LyricsSource,
    val fetchedAt: Long,
    val instrumental: Boolean,
    val syncedLines: List<SyncedLyricLine>,
    val plainText: String
) {
    fun toContent(): LyricsContent? = when {
        instrumental -> LyricsContent.Instrumental(source)
        syncedLines.isNotEmpty() -> LyricsContent.Synced(syncedLines, source)
        plainText.isNotBlank() -> LyricsContent.Plain(plainText, source)
        else -> null
    }

    fun toLoad(fromCache: Boolean): LyricsLoad.Loaded? {
        val content = toContent() ?: return null
        return LyricsLoad.Loaded(
            content = content,
            fromCache = fromCache,
            fetchedAt = fetchedAt
        )
    }
}

private class SimpleLru<K, V>(private val maxSize: Int) {
    private val map = object : LinkedHashMap<K, V>(maxSize, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean =
            size > maxSize
    }

    @Synchronized
    fun get(key: K): V? = map[key]

    @Synchronized
    fun put(key: K, value: V) {
        map[key] = value
    }

    @Synchronized
    fun remove(key: K) {
        map.remove(key)
    }

    @Synchronized
    fun clear() {
        map.clear()
    }
}

private val PAREN_GROUP = Regex("""\([^)]*\)""")
private val BRACKET_GROUP = Regex("""\[[^]]*]""")
private val TITLE_NOISE = Regex(
    """\b(official|lyric|lyrics|lyrical|video|audio|visuali[sz]er|remaster(?:ed)?|hd|4k|full song|with lyrics|feat\.?|ft\.?|featuring)\b""",
    RegexOption.IGNORE_CASE
)
private val WHITESPACE = Regex("""\s+""")
private val NON_ALPHANUMERIC = Regex("""[^\p{L}\p{N}]+""")
