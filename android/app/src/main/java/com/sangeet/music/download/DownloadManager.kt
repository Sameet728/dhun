package com.sangeet.music.download

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import com.sangeet.music.api.InnerTubeClient
import com.sangeet.music.data.AppSettingsStore
import com.sangeet.music.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

enum class DownloadStatus { QUEUED, DOWNLOADING, FAILED }

data class DownloadState(
    val status: DownloadStatus,
    val progress: Float = 0f,
    val bytes: Long = 0L,
    val message: String? = null,
    val canAutoRetry: Boolean = false
)

data class DownloadedSong(
    val song: Song,
    val fileName: String,
    val artFileName: String?,
    val bytes: Long,
    val savedAt: Long,
    val remoteThumbnailUrl: String
)

/**
 * Downloads the audio-only stream that playback already uses into app storage,
 * then lets the player prefer that file when it exists. Stream URLs from the
 * music source expire, so only the bytes are kept — never the URL.
 */
object DownloadManager {
    private const val TAG = "DhunDownloads"
    private const val PREFS_NAME = "dhun_downloads"
    private const val KEY_DOWNLOADED = "downloaded_v1"
    private const val KEY_PENDING = "pending_v1"
    private const val MAX_PARALLEL = 2
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(MAX_PARALLEL)
    private val lock = Any()

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private var prefs: SharedPreferences? = null
    private var downloadDir: File? = null
    private var artDir: File? = null

    private val activeJobs = mutableMapOf<String, Job>()
    private val pending = LinkedHashMap<String, Song>()
    private val failedSongs = mutableMapOf<String, Song>()

    private val _downloads = MutableStateFlow<List<DownloadedSong>>(emptyList())
    val downloads = _downloads.asStateFlow()

    private val _downloadedIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedIds = _downloadedIds.asStateFlow()

    private val _states = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloadStates = _states.asStateFlow()

    // Immutable indexes rebuilt only when the download list changes, so list rows
    // never scan the whole library or stat files during composition.
    @Volatile
    private var entryById: Map<String, DownloadedSong> = emptyMap()

    @Volatile
    private var audioFileById: Map<String, File> = emptyMap()

    @Volatile
    private var artFileById: Map<String, File> = emptyMap()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            NetworkMonitor.init(context)
            prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val base = File(context.filesDir, "downloads")
            downloadDir = base.apply { mkdirs() }
            artDir = File(base, "art").apply { mkdirs() }
            loadDownloadedLocked()
            loadPendingLocked()
            initialized = true
            DownloadNotifier.init(context)
        }
        resumePending()
        // A download paused by a dropped connection resumes the moment the
        // device is back online, without the user hunting for a retry button.
        scope.launch {
            NetworkMonitor.isOnline.collect { online ->
                if (online) retryRecoverableFailures()
            }
        }
    }

    fun enqueue(song: Song): Boolean = enqueueAll(listOf(song)) > 0

    /** Returns how many songs were newly added to the download queue. */
    fun enqueueAll(songs: List<Song>): Int {
        if (!initialized || songs.isEmpty()) return 0
        val toStart = mutableListOf<Song>()
        synchronized(lock) {
            songs.distinctBy { it.id }.forEach { song ->
                if (song.id.isBlank()) return@forEach
                if (_downloadedIds.value.contains(song.id)) {
                    pending.remove(song.id)
                    return@forEach
                }
                val status = _states.value[song.id]?.status
                if (status == DownloadStatus.QUEUED || status == DownloadStatus.DOWNLOADING) {
                    return@forEach
                }
                pending[song.id] = song
                failedSongs.remove(song.id)
                _states.update { it + (song.id to DownloadState(DownloadStatus.QUEUED)) }
                toStart += song
            }
            persistPendingLocked()
        }
        toStart.forEach { song ->
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    gate.withPermit {
                        if (_states.value[song.id]?.status == DownloadStatus.QUEUED) {
                            performDownload(song)
                        }
                    }
                } finally {
                    synchronized(lock) {
                        if (activeJobs[song.id] === coroutineContext[Job]) {
                            activeJobs.remove(song.id)
                        }
                    }
                }
            }
            synchronized(lock) { activeJobs[song.id] = job }
            job.start()
        }
        return toStart.size
    }

    fun cancelDownload(songId: String) {
        val job = synchronized(lock) {
            failedSongs.remove(songId)
            _states.update { it - songId }
            activeJobs.remove(songId)
        }
        job?.cancel()
        removePending(songId)
        downloadDir?.let { File(it, "${safeId(songId)}.part").delete() }
    }

    fun removeDownload(songId: String) {
        cancelDownload(songId)
        synchronized(lock) {
            val entry = _downloads.value.firstOrNull { it.song.id == songId } ?: return
            downloadDir?.let { File(it, entry.fileName).delete() }
            entry.artFileName?.let { name -> artDir?.let { File(it, name).delete() } }
            val updated = _downloads.value.filterNot { it.song.id == songId }
            publishLocked(updated)
        }
    }

    fun isDownloaded(songId: String): Boolean = entryById.containsKey(songId)

    fun localFileFor(songId: String): File? {
        val file = audioFileById[songId] ?: return null
        return file.takeIf { it.exists() && it.length() > 0 }
    }

    fun localArtworkFileFor(songId: String): File? = artFileById[songId]

    /**
     * Artwork for a song that is already downloaded comes from local storage so
     * the player, queue and notification keep their image without a network.
     */
    fun artworkModel(song: Song): Any {
        val local = artFileById[song.id]
        if (local != null) return local
        return InnerTubeClient.upgradeThumbnail(song.thumbnailUrl, song.id, 720)
    }

    fun highResArtworkModel(song: Song): Any {
        val local = artFileById[song.id]
        if (local != null) return local
        return InnerTubeClient.upgradeThumbnail(song.thumbnailUrl, song.id, 1280)
    }

    fun localArtworkUriFor(songId: String): String? =
        artFileById[songId]?.let { Uri.fromFile(it).toString() }

    fun stateFor(songId: String): DownloadState? = _states.value[songId]

    /** Title of a song the download queue knows about, for the progress notification. */
    fun titleFor(songId: String): String? {
        synchronized(lock) {
            return (pending[songId] ?: failedSongs[songId] ?: entryById[songId]?.song)?.title
        }
    }

    fun totalBytes(): Long = _downloads.value.sumOf { it.bytes }

    private fun resumePending() {
        val songs = synchronized(lock) {
            pending.values.toList().filterNot { _downloadedIds.value.contains(it.id) }
        }
        if (songs.isNotEmpty()) enqueueAll(songs)
    }

    private suspend fun performDownload(song: Song) {
        val dir = downloadDir ?: return
        if (!NetworkMonitor.isOnlineNow()) {
            fail(song, "Waiting for an internet connection.", canAutoRetry = true)
            return
        }
        _states.update { it + (song.id to DownloadState(DownloadStatus.DOWNLOADING, 0f)) }
        val partFile = File(dir, "${safeId(song.id)}.part")
        var finalFile: File? = null
        try {
            val stream = InnerTubeClient.resolveAudioStream(
                song.id,
                AppSettingsStore.audioQuality.value.targetKbps
            )
            if (stream == null) {
                fail(song, "This song could not be prepared. Try again.")
                return
            }
            val target = File(dir, "${safeId(song.id)}.${extensionFor(stream.mimeType, stream.url)}")
            val request = Request.Builder()
                .url(stream.url)
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    fail(song, "The music source rejected the download (${response.code}).")
                    return
                }
                val body = response.body
                if (body == null) {
                    fail(song, "The music source returned an empty file.")
                    return
                }
                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.startsWith("text/", ignoreCase = true) ||
                    contentType.contains("html", ignoreCase = true)
                ) {
                    fail(song, "The music source sent a web page instead of audio.")
                    return
                }
                val total = body.contentLength()
                val usable = dir.usableSpace
                if (total > 0 && usable > 0 && usable < total + 8L * 1024 * 1024) {
                    fail(song, "Not enough free storage for this song.")
                    return
                }
                var written = 0L
                var lastReport = 0L
                partFile.outputStream().use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            written += read
                            val now = System.currentTimeMillis()
                            if (now - lastReport >= 250L) {
                                lastReport = now
                                reportProgress(song.id, written, total)
                            }
                        }
                    }
                }
                if (written < 512) {
                    partFile.delete()
                    fail(song, "The downloaded file was empty.")
                    return
                }
                target.delete()
                if (!partFile.renameTo(target)) {
                    partFile.copyTo(target, overwrite = true)
                    partFile.delete()
                }
                finalFile = target
            }

            val completed = finalFile
            if (completed == null) {
                fail(song, "The download could not be saved.")
                return
            }
            val artName = fetchArtwork(song)
            val entry = DownloadedSong(
                song = song,
                fileName = completed.name,
                artFileName = artName,
                bytes = completed.length(),
                savedAt = System.currentTimeMillis(),
                remoteThumbnailUrl = song.thumbnailUrl.takeIf { it.startsWith("http") }.orEmpty()
            )
            publishDownload(entry)
            removePending(song.id)
            synchronized(lock) { failedSongs.remove(song.id) }
            _states.update { it - song.id }
        } catch (e: CancellationException) {
            partFile.delete()
            if (_states.value[song.id] == null) finalFile?.delete()
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Download failed for ${song.id}", e)
            partFile.delete()
            finalFile?.delete()
            val retryable = e is java.io.IOException
            fail(
                song,
                if (retryable) "Connection lost. Retrying when online." else friendlyMessage(e),
                canAutoRetry = retryable
            )
        }
    }

    private fun retryRecoverableFailures() {
        if (!NetworkMonitor.isOnlineNow()) return
        val recoverable = synchronized(lock) {
            _states.value.entries
                .filter { it.value.status == DownloadStatus.FAILED && it.value.canAutoRetry }
                .mapNotNull { failedSongs[it.key] }
        }
        if (recoverable.isNotEmpty()) enqueueAll(recoverable)
    }

    private fun fetchArtwork(song: Song): String? {
        if (!song.thumbnailUrl.startsWith("http")) return null
        val url = InnerTubeClient.upgradeThumbnail(song.thumbnailUrl, song.id, 1280)
        return try {
            val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                val name = "${safeId(song.id)}.jpg"
                val target = File(artDir, name)
                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        input.copyTo(output, 64 * 1024)
                    }
                }
                if (target.length() > 0) name else {
                    target.delete()
                    null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Artwork download failed for ${song.id}: ${e.message}")
            null
        }
    }

    private fun fail(song: Song, message: String, canAutoRetry: Boolean = false) {
        val recorded = synchronized(lock) {
            val state = _states.value[song.id]
            if (state?.status == DownloadStatus.QUEUED || state?.status == DownloadStatus.DOWNLOADING) {
                _states.update {
                    it + (song.id to DownloadState(
                        status = DownloadStatus.FAILED,
                        message = message,
                        canAutoRetry = canAutoRetry
                    ))
                }
                failedSongs[song.id] = song
                true
            } else {
                false
            }
        }
        if (recorded) {
            // Retryable failures stay in the persisted pending list so the next
            // launch (or reconnect) can pick them up again without user action.
            if (!canAutoRetry) removePending(song.id)
        } else {
            synchronized(lock) { failedSongs.remove(song.id) }
        }
    }

    private fun reportProgress(songId: String, written: Long, total: Long) {
        val progress = if (total > 0) (written.toFloat() / total).coerceIn(0f, 1f) else -1f
        _states.update { current ->
            val state = current[songId]
            if (state?.status == DownloadStatus.DOWNLOADING) {
                current + (songId to DownloadState(DownloadStatus.DOWNLOADING, progress, written))
            } else {
                current
            }
        }
    }

    private fun publishDownload(entry: DownloadedSong) {
        synchronized(lock) {
            val existing = _downloads.value.firstOrNull { it.song.id == entry.song.id }
            if (existing != null) {
                if (existing.fileName != entry.fileName) {
                    downloadDir?.let { File(it, existing.fileName).delete() }
                }
                existing.artFileName?.let { old ->
                    if (old != entry.artFileName) artDir?.let { File(it, old).delete() }
                }
            }
            val updated = listOf(entry) + _downloads.value.filterNot { it.song.id == entry.song.id }
            publishLocked(updated)
        }
    }

    private fun publishLocked(entries: List<DownloadedSong>) {
        indexLocked(entries)
        persistDownloadedLocked()
    }

    private fun indexLocked(entries: List<DownloadedSong>) {
        val entriesById = LinkedHashMap<String, DownloadedSong>(entries.size)
        val audioById = HashMap<String, File>(entries.size)
        val artById = HashMap<String, File>()
        val dir = downloadDir
        val artRoot = artDir
        entries.forEach { entry ->
            entriesById[entry.song.id] = entry
            if (dir != null) {
                val audio = File(dir, entry.fileName)
                if (audio.exists() && audio.length() > 0) {
                    audioById[entry.song.id] = audio
                }
            }
            val artName = entry.artFileName
            if (artRoot != null && artName != null) {
                val art = File(artRoot, artName)
                if (art.exists() && art.length() > 0) {
                    artById[entry.song.id] = art
                }
            }
        }
        entryById = entriesById
        audioFileById = audioById
        artFileById = artById
        _downloads.value = entries
        _downloadedIds.value = entriesById.keys.toSet()
    }

    private fun removePending(songId: String) {
        synchronized(lock) {
            if (pending.remove(songId) != null) persistPendingLocked()
        }
    }

    private fun loadDownloadedLocked() {
        val raw = prefs?.getString(KEY_DOWNLOADED, null) ?: return
        try {
            val array = JSONArray(raw)
            val loaded = mutableListOf<DownloadedSong>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optString("id")
                val fileName = obj.optString("fileName")
                if (id.isBlank() || fileName.isBlank()) continue
                val audio = downloadDir?.let { File(it, fileName) } ?: continue
                if (!audio.exists() || audio.length() <= 0) continue
                val artName = obj.optString("artFileName").takeIf { it.isNotBlank() }
                val art = artName?.let { name -> artDir?.let { File(it, name) } }
                    ?.takeIf { it.exists() && it.length() > 0 }
                val song = Song(
                    id = id,
                    title = obj.optString("title", "Unknown"),
                    artist = obj.optString("artist", "Unknown"),
                    durationSeconds = obj.optLong("durationSeconds", 0L),
                    thumbnailUrl = obj.optString("thumbnailUrl", "")
                )
                loaded += DownloadedSong(
                    song = song,
                    fileName = fileName,
                    artFileName = if (art != null) artName else null,
                    bytes = audio.length(),
                    savedAt = obj.optLong("savedAt", 0L),
                    remoteThumbnailUrl = obj.optString("thumbnailUrl", "")
                )
            }
            val sorted = loaded.sortedByDescending { it.savedAt }
            indexLocked(sorted)
            pruneOrphansLocked(sorted)
            persistDownloadedLocked()
        } catch (e: Exception) {
            Log.w(TAG, "Could not restore downloads", e)
        }
    }

    private fun loadPendingLocked() {
        val raw = prefs?.getString(KEY_PENDING, null) ?: return
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optString("id")
                val title = obj.optString("title")
                if (id.isBlank() || title.isBlank()) continue
                if (_downloadedIds.value.contains(id)) continue
                pending[id] = Song(
                    id = id,
                    title = title,
                    artist = obj.optString("artist", "Unknown"),
                    durationSeconds = obj.optLong("durationSeconds", 0L),
                    thumbnailUrl = obj.optString("thumbnailUrl", "")
                )
            }
            persistPendingLocked()
        } catch (e: Exception) {
            Log.w(TAG, "Could not restore pending downloads", e)
        }
    }

    private fun pruneOrphansLocked(entries: List<DownloadedSong>) {
        val audioNames = entries.map { it.fileName }.toSet()
        val artNames = entries.mapNotNull { it.artFileName }.toSet()
        downloadDir?.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in audioNames) file.delete()
        }
        artDir?.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in artNames) file.delete()
        }
    }

    private fun persistDownloadedLocked() {
        val array = JSONArray()
        _downloads.value.forEach { entry ->
            array.put(JSONObject().apply {
                put("id", entry.song.id)
                put("title", entry.song.title)
                put("artist", entry.song.artist)
                put("durationSeconds", entry.song.durationSeconds)
                put("thumbnailUrl", entry.remoteThumbnailUrl)
                put("fileName", entry.fileName)
                put("artFileName", entry.artFileName ?: "")
                put("bytes", entry.bytes)
                put("savedAt", entry.savedAt)
            })
        }
        prefs?.edit()?.putString(KEY_DOWNLOADED, array.toString())?.apply()
    }

    private fun persistPendingLocked() {
        val array = JSONArray()
        pending.values.forEach { song ->
            array.put(JSONObject().apply {
                put("id", song.id)
                put("title", song.title)
                put("artist", song.artist)
                put("durationSeconds", song.durationSeconds)
                put("thumbnailUrl", song.thumbnailUrl)
            })
        }
        prefs?.edit()?.putString(KEY_PENDING, array.toString())?.apply()
    }

    private fun safeId(songId: String): String =
        songId.replace(Regex("[^A-Za-z0-9_-]"), "_")

    private fun extensionFor(mimeType: String, url: String): String {
        val mime = mimeType.substringBefore(';').lowercase()
        return when {
            mime.contains("webm") -> "webm"
            mime.contains("mp4") || mime.contains("m4a") -> "m4a"
            mime.contains("mpeg") -> "mp3"
            url.contains("mime=audio%2Fwebm", ignoreCase = true) -> "webm"
            else -> "m4a"
        }
    }

    private fun friendlyMessage(error: Exception): String = when (error) {
        is java.io.IOException -> "Connection lost. Tap to retry."
        is SecurityException -> "Storage access was denied."
        else -> "Download failed. Tap to retry."
    }
}
