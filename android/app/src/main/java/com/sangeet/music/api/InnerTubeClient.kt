package com.sangeet.music.api

import android.util.Log
import android.util.LruCache
import com.sangeet.music.model.Song
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSource
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object InnerTubeClient {
    private const val TAG = "InnerTubeClient"

    private const val FALLBACK_STS = 20745
    private const val VISITOR_CACHE_TTL_MS = 30 * 60_000L
    private const val STREAM_CACHE_TTL_MS = 20 * 60_000L
    private const val STREAM_CACHE_MAX_TTL_MS = 5 * 60 * 60_000L
    private const val MAX_WATCH_SCAN_BYTES = 1_200_000L

    /** Token the source itself uses for an unfiltered radio session. */
    private const val RADIO_PARAMS = "wAEB"

    private const val SEARCH_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private const val WATCH_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
    private const val PLAYER_USER_AGENT =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"

    private val VISITOR_DATA_PATTERN = Regex("\"VISITOR_DATA\":\"([^\"]+)\"")
    private val STS_PATTERN = Regex("\"STS\":(\\d+)")
    private val URL_EXPIRE_PATTERN = Regex("[?&]expire=(\\d+)")

    private data class VisitorSession(
        val visitorData: String,
        val sts: Int,
        val fetchedAtMs: Long
    )

    private data class CachedStream(val stream: AudioStream, val expiresAtMs: Long)

    private val streamCache = object : LruCache<String, CachedStream>(48) {}
    private val streamMutex = Mutex()
    private val streamRequests = mutableMapOf<String, CompletableDeferred<AudioStream?>>()
    private val streamScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var visitorSession: VisitorSession? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private fun buildContext(): JSONObject = JSONObject().apply {
        put("client", JSONObject().apply {
            put("clientName", "WEB_REMIX")
            put("clientVersion", "1.20240101.01.00")
            put("hl", "en")
            put("gl", "IN")
        })
    }

    /**
     * One page of search rows. [params] selects a filter chip from the results
     * header (see [SearchSlices]); leaving it null asks for the default mixed page.
     */
    suspend fun search(query: String, limit: Int = 20, params: String? = null): List<Song> =
        withContext(Dispatchers.IO) {
            val bodyStr = executeSearch(query, params) ?: return@withContext emptyList()
            val songs = parseSearchResults(bodyStr, limit)
            if (songs.isEmpty()) Log.w(TAG, "Search \"$query\" returned no songs")
            songs
        }

    /**
     * Album pages the source's own "Albums" filter holds for [query]. A category
     * word like "party" or "lofi" is mostly compilations in the catalogue, and the
     * mixed page shows almost none of them, so this asks the filter directly
     * instead of guessing at albums from the song rows.
     */
    suspend fun searchAlbums(query: String, limit: Int = 12): List<AlbumHit> =
        withContext(Dispatchers.IO) {
            val bodyStr = executeSearch(query, SearchSlices.ALBUMS) ?: return@withContext emptyList()
            runCatching {
                InnerTubeParser
                    .renderers(JSONObject(bodyStr), "musicResponsiveListItemRenderer")
                    .mapNotNull(InnerTubeParser::albumRow)
                    .distinctBy { it.id }
                    .map { hit ->
                        if (hit.thumbnailUrl.isBlank()) {
                            hit
                        } else {
                            hit.copy(thumbnailUrl = upgradeThumbnail(hit.thumbnailUrl, hit.id))
                        }
                    }
                    .take(limit)
            }.getOrElse {
                Log.e(TAG, "Album search parse error: ${it.message}", it)
                emptyList()
            }
        }

    /** Blocking search call shared by the song and album slices. Call on the IO dispatcher. */
    private fun executeSearch(query: String, params: String?): String? {
        if (query.isBlank()) return null
        return try {
            val requestBodyJson = JSONObject().apply {
                put("context", buildContext())
                put("query", query)
                if (!params.isNullOrBlank()) put("params", params)
            }
            val request = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/search?alt=json")
                .header("User-Agent", SEARCH_USER_AGENT)
                .header("Referer", "https://music.youtube.com/")
                .post(requestBodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Search \"$query\" refused with HTTP ${response.code}")
                    null
                } else {
                    response.body?.string()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Search error: ${e.message}", e)
            null
        }
    }

    /**
     * The source's own similarity list for a track, plus the mood, language and
     * era filters it offers on top of that session.
     *
     * This is the difference between guessing at "similar" from title keywords
     * and asking the catalogue what it considers similar. Returns an empty
     * session when the track has no radio, which callers must handle honestly.
     */
    suspend fun radio(videoId: String): RadioSession =
        radioRequest(videoId, radioPlaylistId(videoId), RADIO_PARAMS)

    /** Radio narrowed by a filter token the previous radio response handed back. */
    suspend fun radio(videoId: String, filter: RadioFilter): List<Song> =
        radioRequest(videoId, filter.playlistId, filter.params).tracks

    private suspend fun radioRequest(
        videoId: String,
        playlistId: String,
        params: String
    ): RadioSession = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("context", buildContext())
                put("videoId", videoId)
                put("playlistId", playlistId)
                put("params", params)
                put("isAudioOnly", true)
            }
            val request = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/next?alt=json")
                .header("User-Agent", SEARCH_USER_AGENT)
                .header("Referer", "https://music.youtube.com/")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext RadioSession(videoId, emptyList(), emptyList())
                val root = JSONObject(response.body?.string() ?: return@withContext RadioSession(videoId, emptyList(), emptyList()))
                val tracks = InnerTubeParser.renderers(root, "playlistPanelVideoRenderer")
                    .mapNotNull(InnerTubeParser::radioRow)
                    .distinctBy { it.id }
                    .map(::withHighResArtwork)
                RadioSession(videoId, tracks, InnerTubeParser.radioFilters(root))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Radio error: ${e.message}", e)
            RadioSession(videoId, emptyList(), emptyList())
        }
    }

    /**
     * An album page as the catalogue describes it: the header it prints (name,
     * artist, kind, year, how many tracks it claims) plus the real track rows
     * under it. Never invents either half — null means the page did not answer.
     */
    data class AlbumPage(val album: AlbumHit, val tracks: List<Song>)

    suspend fun albumPage(albumId: String, limit: Int = 100): AlbumPage? =
        withContext(Dispatchers.IO) {
            if (!albumId.startsWith("MPREb_")) return@withContext null
            try {
                val body = JSONObject().apply {
                    put("context", buildContext())
                    put("browseId", albumId)
                }
                val request = Request.Builder()
                    .url("https://music.youtube.com/youtubei/v1/browse?alt=json")
                    .header("User-Agent", SEARCH_USER_AGENT)
                    .header("Referer", "https://music.youtube.com/")
                    .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val root = JSONObject(response.body?.string() ?: return@use null)
                    val tracks = InnerTubeParser
                        .renderers(root, "musicResponsiveListItemRenderer")
                        .mapNotNull(InnerTubeParser::searchRow)
                        .distinctBy { it.id }
                        .map(::withHighResArtwork)
                        .take(limit)
                    val header = InnerTubeParser
                        .renderers(root, "musicResponsiveHeaderRenderer")
                        .firstOrNull()
                        ?.let { InnerTubeParser.albumHeader(it, albumId) }
                    if (header == null && tracks.isEmpty()) return@use null
                    AlbumPage(
                        album = header ?: AlbumHit(
                            id = albumId,
                            title = tracks.firstOrNull()?.albumName.orEmpty()
                        ),
                        tracks = tracks
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Album browse error: ${e.message}", e)
                null
            }
        }

    /** Real track rows for an album page, without the header. */
    suspend fun albumTracks(albumId: String, limit: Int = 24): List<Song> =
        albumPage(albumId, limit)?.tracks.orEmpty()

    /** Tokens the source uses for its auto-generated radio playlist of a track. */
    internal fun radioPlaylistId(videoId: String): String = "RDAMVM$videoId"

    /** Search and radio thumbnails arrive small; artwork quality stays high. */
    private fun withHighResArtwork(song: Song): Song =
        song.copy(thumbnailUrl = upgradeThumbnail(song.thumbnailUrl, song.id))

    suspend fun getSearchSuggestions(input: String, limit: Int = 8): List<String> =
        withContext(Dispatchers.IO) {
            val clean = input.trim()
            if (clean.isEmpty()) return@withContext emptyList()
            try {
                val requestBodyJson = JSONObject().apply {
                    put("context", buildContext())
                    put("input", clean)
                }

                val request = Request.Builder()
                    .url("https://music.youtube.com/youtubei/v1/music/get_search_suggestions?alt=json")
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                    .header("Referer", "https://music.youtube.com/")
                    .post(requestBodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext emptyList()
                    val bodyStr = response.body?.string() ?: return@withContext emptyList()
                    parseSuggestions(bodyStr, limit)
                }
            } catch (e: Exception) {
                // Suggestions are an enhancement; a failed call must not
                // interrupt typing or live search.
                Log.w(TAG, "Suggestions error: ${e.message}")
                emptyList()
            }
        }

    private fun parseSuggestions(jsonStr: String, limit: Int): List<String> {
        val suggestions = LinkedHashSet<String>()
        try {
            collectSuggestionNodes(JSONObject(jsonStr).opt("contents"), suggestions)
        } catch (e: Exception) {
            Log.e(TAG, "Suggestion parse error: ${e.message}", e)
        }
        return suggestions.take(limit)
    }

    private fun collectSuggestionNodes(node: Any?, out: MutableSet<String>) {
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("searchSuggestionRenderer")
                if (renderer != null) {
                    val runs = renderer.optJSONObject("suggestion")?.optJSONArray("runs")
                    if (runs != null) {
                        val text = buildString {
                            for (i in 0 until runs.length()) {
                                append(runs.optJSONObject(i)?.optString("text").orEmpty())
                            }
                        }.trim()
                        if (text.isNotEmpty()) out.add(text)
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectSuggestionNodes(node.opt(keys.next()), out)
                }
            }
            is org.json.JSONArray -> {
                for (i in 0 until node.length()) {
                    collectSuggestionNodes(node.opt(i), out)
                }
            }
        }
    }

    private fun parseSearchResults(jsonStr: String, limit: Int): List<Song> {
        return try {
            InnerTubeParser.renderers(JSONObject(jsonStr), "musicResponsiveListItemRenderer")
                .mapNotNull(InnerTubeParser::searchRow)
                .distinctBy { it.id }
                .map(::withHighResArtwork)
                .take(limit)
        } catch (e: Exception) {
            Log.e(TAG, "Parse error: ${e.message}", e)
            emptyList()
        }
    }

    suspend fun resolveStreamUrl(videoId: String, targetKbps: Int? = null): String? =
        resolveAudioStream(videoId, targetKbps)?.url

    /**
     * Resolves the playable audio URL for [videoId]. Results are cached until
     * shortly before the source URL expires, and concurrent callers share a
     * single network request so a tap plus a prefetch never resolves twice.
     */
    suspend fun resolveAudioStream(videoId: String, targetKbps: Int? = null): AudioStream? {
        if (videoId.isBlank()) return null
        val key = streamKey(videoId, targetKbps)
        streamCache.get(key)?.let { cached ->
            if (cached.expiresAtMs > System.currentTimeMillis()) return cached.stream
            streamCache.remove(key)
        }

        val request = streamMutex.withLock {
            streamRequests[key] ?: CompletableDeferred<AudioStream?>().also { pending ->
                streamRequests[key] = pending
                streamScope.launch {
                    val stream = try {
                        fetchAudioStream(videoId, targetKbps)
                    } catch (e: Exception) {
                        Log.e(TAG, "Stream resolution error: ${e.message}", e)
                        null
                    }
                    if (stream != null) {
                        streamCache.put(key, CachedStream(stream, streamExpiryMs(stream.url)))
                    }
                    streamMutex.withLock { streamRequests.remove(key) }
                    pending.complete(stream)
                }
            }
        }
        return request.await()
    }

    /** Warms the stream cache for an upcoming track without blocking playback. */
    fun prefetchAudioStream(videoId: String, targetKbps: Int? = null) {
        if (videoId.isBlank()) return
        val cached = streamCache.get(streamKey(videoId, targetKbps))
        if (cached != null && cached.expiresAtMs > System.currentTimeMillis()) return
        streamScope.launch { resolveAudioStream(videoId, targetKbps) }
    }

    /** Drops cached URLs for a track after one fails, so a retry re-resolves. */
    fun invalidateStream(videoId: String) {
        if (videoId.isBlank()) return
        val prefix = "$videoId|"
        streamCache.snapshot().keys
            .filter { it.startsWith(prefix) }
            .forEach(streamCache::remove)
    }

    private fun streamKey(videoId: String, targetKbps: Int?): String =
        "$videoId|${targetKbps ?: -1}"

    private fun streamExpiryMs(url: String): Long {
        val now = System.currentTimeMillis()
        val expiresAt = URL_EXPIRE_PATTERN.find(url)
            ?.groupValues?.get(1)?.toLongOrNull()
            ?.times(1_000L)
        val ttl = if (expiresAt != null) expiresAt - now - 60_000L else STREAM_CACHE_TTL_MS
        return now + ttl.coerceIn(60_000L, STREAM_CACHE_MAX_TTL_MS)
    }

    private suspend fun fetchAudioStream(videoId: String, targetKbps: Int?): AudioStream? =
        withContext(Dispatchers.IO) {
            val cachedSession = visitorSession?.takeIf {
                System.currentTimeMillis() - it.fetchedAtMs < VISITOR_CACHE_TTL_MS
            }
            if (cachedSession != null) {
                requestPlayerResponse(videoId, cachedSession, targetKbps)?.let { return@withContext it }
                // A stale visitor identity can yield an empty player response.
                visitorSession = null
            }

            val freshSession = loadVisitorSession(videoId)
            if (freshSession != null) {
                visitorSession = freshSession
                requestPlayerResponse(videoId, freshSession, targetKbps)?.let { return@withContext it }
            }

            // The watch page can fail behind a consent wall; the player
            // endpoint still often answers with default parameters.
            requestPlayerResponse(videoId, VisitorSession("", FALLBACK_STS, 0L), targetKbps)
        }

    private fun loadVisitorSession(videoId: String): VisitorSession? {
        return try {
            val request = Request.Builder()
                .url("https://www.youtube.com/watch?v=$videoId")
                .header("User-Agent", WATCH_USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val source = response.body?.source() ?: return null
                readVisitorSession(source)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Watch page error: ${e.message}")
            null
        }
    }

    /**
     * Scans the watch page in chunks and stops as soon as the two tokens are
     * found. The page runs past a megabyte, but both tokens sit in its head,
     * so reading the whole body only added startup latency.
     */
    private fun readVisitorSession(source: BufferedSource): VisitorSession? {
        val chunk = ByteArray(64 * 1024)
        val window = StringBuilder()
        var visitorData = ""
        var sts: Int? = null
        var scanned = 0L
        while (scanned < MAX_WATCH_SCAN_BYTES) {
            val read = source.read(chunk, 0, chunk.size)
            if (read < 0) break
            scanned += read
            window.append(String(chunk, 0, read, Charsets.UTF_8))
            if (visitorData.isEmpty()) {
                VISITOR_DATA_PATTERN.find(window)?.let { visitorData = it.groupValues[1] }
            }
            if (sts == null) {
                STS_PATTERN.find(window)?.let { sts = it.groupValues[1].toIntOrNull() }
            }
            if (visitorData.isNotEmpty() && sts != null) break
            if (window.length > 1_024) window.delete(0, window.length - 1_024)
        }
        if (visitorData.isEmpty()) return null
        return VisitorSession(visitorData, sts ?: FALLBACK_STS, System.currentTimeMillis())
    }

    private fun requestPlayerResponse(
        videoId: String,
        session: VisitorSession,
        targetKbps: Int?
    ): AudioStream? {
        return try {
            val clientObj = JSONObject().apply {
                put("clientName", "VISIONOS")
                put("clientVersion", "1.02")
                put("deviceMake", "Apple")
                put("deviceModel", "RealityDevice17,1")
                put("userAgent", PLAYER_USER_AGENT)
                put("osName", "visionOS")
                put("osVersion", "26.5.23O471")
                put("hl", "en")
                put("timeZone", "UTC")
                put("utcOffsetMinutes", 0)
                if (session.visitorData.isNotEmpty()) {
                    put("visitorData", session.visitorData)
                }
            }

            val playbackCtx = JSONObject().apply {
                put("contentPlaybackContext", JSONObject().apply {
                    put("html5Preference", "HTML5_PREF_WANTS")
                    put("signatureTimestamp", session.sts)
                })
            }

            val bodyJson = JSONObject().apply {
                put("context", JSONObject().apply { put("client", clientObj) })
                put("videoId", videoId)
                put("playbackContext", playbackCtx)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }

            val playerReqBuilder = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player")
                .header("Content-Type", "application/json")
                .header("X-YouTube-Client-Name", "101")
                .header("X-YouTube-Client-Version", "1.02")
                .header("Origin", "https://www.youtube.com")
                .header("User-Agent", PLAYER_USER_AGENT)

            if (session.visitorData.isNotEmpty()) {
                playerReqBuilder.header("X-Goog-Visitor-Id", session.visitorData)
            }

            val playerReq = playerReqBuilder
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(playerReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val root = JSONObject(resp.body?.string().orEmpty())
                val adaptiveFormats = root.optJSONObject("streamingData")
                    ?.optJSONArray("adaptiveFormats") ?: return null
                val audioFormats = mutableListOf<AudioStream>()
                for (i in 0 until adaptiveFormats.length()) {
                    val fmt = adaptiveFormats.getJSONObject(i)
                    val mime = fmt.optString("mimeType", "")
                    val url = fmt.optString("url", "")
                    if (mime.startsWith("audio/") && url.isNotEmpty()) {
                        // InnerTube reports bits per second; the selector and
                        // the quality setting both work in kbps.
                        audioFormats += AudioStream(url, mime, fmt.optInt("bitrate", 0) / 1000)
                    }
                }
                val selected = selectAudioFormat(audioFormats, targetKbps)
                if (selected != null) {
                    Log.d(
                        TAG,
                        "Resolved stream for video $videoId (bitrate=${selected.bitrate}kbps, target=${targetKbps ?: "best"})"
                    )
                }
                selected
            }
        } catch (e: Exception) {
            Log.e(TAG, "Player response error: ${e.message}", e)
            null
        }
    }

    /**
     * The largest copy of a track's artwork the source will serve. See [ArtworkUrls]
     * for why the two thumbnail shapes are asked for differently.
     */
    fun upgradeThumbnail(rawUrl: String, videoId: String, size: Int = 720): String =
        ArtworkUrls.upgrade(rawUrl, videoId, size)
}

/**
 * What the source says about one track: the similar list it would play next,
 * and the filters it considers true of that track (language, mood, era).
 */
data class RadioSession(
    val seedId: String,
    val tracks: List<Song>,
    val filters: List<RadioFilter>
) {
    val isEmpty: Boolean get() = tracks.isEmpty() && filters.isEmpty()

    fun filterFor(label: String): RadioFilter? =
        filters.firstOrNull { it.label.equals(label, ignoreCase = true) }
}
