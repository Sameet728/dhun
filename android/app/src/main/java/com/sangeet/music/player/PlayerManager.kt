package com.sangeet.music.player

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.sangeet.music.api.InnerTubeClient
import com.sangeet.music.data.AppSettingsStore
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.download.NetworkMonitor
import com.sangeet.music.model.Song
import com.sangeet.music.model.toJsonObject
import com.sangeet.music.model.songFromJson as modelSongFromJson
import com.sangeet.music.recommendation.EventKind
import com.sangeet.music.recommendation.RecommendationEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class QueueActionResult { ADDED, MOVED, ALREADY_IN_QUEUE, STARTED_PLAYBACK }

/**
 * What kind of list the listener just played from.
 *
 * Every origin keeps the music going: an album, playlist or library plays the
 * tracks it was given in their own order first, then hands over to whatever the
 * engine judges similar to the current song. Going silent because a body of
 * work ran out is the failure this queue exists to prevent.
 */
enum class QueueOrigin(val continuous: Boolean) {
    ALBUM(true),
    PLAYLIST(true),
    LIBRARY(true),
    HISTORY(true),
    MIX(true),
    RADIO(true),
    SEARCH(true)
}

object PlayerManager {
    private const val TAG = "DhunPlayer"
    private const val PREFS_NAME = "sangeet_player"
    private const val KEY_FAVORITES = "favorite_songs"
    private const val KEY_QUEUE = "queue_v1"
    private const val KEY_PLAYBACK_SPEED = "playback_speed"
    private const val MIN_PLAYBACK_SPEED = 0.5f
    private const val MAX_PLAYBACK_SPEED = 2.0f
    private const val QUEUE_SAVE_INTERVAL_MS = 5_000L
    private const val HTTP_CONNECT_TIMEOUT_MS = 5_000
    private const val HTTP_READ_TIMEOUT_MS = 15_000
    private const val AUTO_QUEUE_BATCH = 12
    private const val AUTO_QUEUE_THRESHOLD = 5
    private const val AUTO_QUEUE_RETRY_BASE_MS = 2_500L
    private const val AUTO_QUEUE_RETRY_MAX_MS = 20_000L
    private const val MAX_QUEUE_ITEMS = 240
    private const val QUEUE_HISTORY_KEEP = 12
    private const val MIN_MEANINGFUL_LISTEN_MS = 30_000L
    private const val ACCIDENTAL_TOUCH_MS = 2_000L
    private const val COMPLETION_RATIO = 0.92f

    private var exoPlayer: ExoPlayer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _currentSong = MutableStateFlow<Song?>(null)
    val currentSong = _currentSong.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _progressMs = MutableStateFlow(0L)
    val progressMs = _progressMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs = _durationMs.asStateFlow()

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue = _queue.asStateFlow()

    /** True when the current session is expected to keep going past this track. */
    val isContinuousQueue: Boolean get() = queueOrigin.continuous

    private val _currentIndex = MutableStateFlow(-1)
    val currentIndex = _currentIndex.asStateFlow()

    private val _favoriteSongIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteSongIds = _favoriteSongIds.asStateFlow()

    private val _favoriteSongs = MutableStateFlow<List<Song>>(emptyList())
    val favoriteSongs = _favoriteSongs.asStateFlow()

    private val _isShuffle = MutableStateFlow(false)
    val isShuffle = _isShuffle.asStateFlow()

    private val _repeatMode = MutableStateFlow(0) // 0 = off, 1 = repeat all, 2 = repeat one
    val repeatMode = _repeatMode.asStateFlow()

    private val _volume = MutableStateFlow(1.0f)
    val volume = _volume.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed = _playbackSpeed.asStateFlow()

    private val _sleepTimerMinutes = MutableStateFlow(0)
    val sleepTimerMinutes = _sleepTimerMinutes.asStateFlow()

    private val _seekEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val seekEvents = _seekEvents.asSharedFlow()

    private val playlist = mutableListOf<Song>()
    private val shuffleHistory = ArrayDeque<Int>()
    private var sleepTimerJob: Job? = null
    private var sleepPendingAtTrackEnd = false
    private var loadJob: Job? = null
    private var loadGeneration = 0
    private var errorRetries = 0
    private var playingLocal = false
    private var resumePending = false
    private var restoredPositionMs = 0L
    private var lastQueueSaveAt = 0L

    private var queueOrigin = QueueOrigin.PLAYLIST
    private var autoQueueJob: Job? = null
    private var autoQueueRetryAtMs = 0L
    private var autoQueueFailureStreak = 0

    /** Wall-clock listening on the current track, scaled by playback speed. */
    private var watchedMs = 0L
    private var lastTickAtMs = 0L
    private var pendingFinalize = false

    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null

    @androidx.annotation.OptIn(UnstableApi::class)
    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        RecommendationEngine.init(context)
        DownloadManager.init(context)
        loadFavorites()
        _playbackSpeed.value = prefs
            ?.getFloat(KEY_PLAYBACK_SPEED, 1.0f)
            ?.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)
            ?: 1.0f
        if (exoPlayer != null) return
        restoreQueueState()
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(HTTP_CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(HTTP_READ_TIMEOUT_MS)
            .setAllowCrossProtocolRedirects(true)
        val dataSourceFactory = DefaultDataSource.Factory(context.applicationContext, httpDataSourceFactory)
        // Start after half a second of audio, then keep pulling up to ten
        // minutes ahead so a later seek usually lands in already-fetched data.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, 10 * 60_000, 500, 800)
            .setTargetBufferBytes(32 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        exoPlayer = ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true
                )
                setHandleAudioBecomingNoisy(true)
                // Keeps network audio alive with the screen off and the CPU idle.
                setWakeMode(C.WAKE_MODE_NETWORK)
                setPlaybackSpeed(_playbackSpeed.value)
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) {
                        _isPlaying.value = playing
                        if (playing) {
                            _isLoading.value = false
                            errorRetries = 0
                        } else {
                            saveQueueState()
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        when (playbackState) {
                            Player.STATE_BUFFERING -> _isLoading.value = true
                            Player.STATE_READY -> {
                                _isLoading.value = false
                                errorRetries = 0
                                _durationMs.value = durationOrZero()
                                prefetchUpcomingTrack()
                            }
                            Player.STATE_ENDED -> handleTrackEnded()
                            Player.STATE_IDLE -> _isLoading.value = false
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "Playback error: ${error.errorCodeName}", error)
                        _isLoading.value = false
                        val song = _currentSong.value ?: return
                        if (playingLocal) {
                            // A damaged local file must not take playback down while
                            // the network is available: retry this track as a stream.
                            playingLocal = false
                            errorRetries = 1
                            if (NetworkMonitor.isOnlineNow()) {
                                loadAndPlay(song, startPositionMs = _progressMs.value, forceNetwork = true)
                            }
                            return
                        }
                        if (!NetworkMonitor.isOnlineNow()) {
                            // The stream died with no connection left. Keep the
                            // session alive by moving to a downloaded track.
                            nextOfflineIndex(auto = false)?.let { next ->
                                recordShuffleHistory(_currentIndex.value)
                                playQueueIndex(next)
                            }
                            return
                        }
                        if (errorRetries >= 1) return
                        errorRetries++
                        // Stream URLs expire; drop the cached one and resolve from the current position.
                        InnerTubeClient.invalidateStream(song.id)
                        loadAndPlay(song, startPositionMs = _progressMs.value, forceNetwork = true)
                    }
                })
            }

        scope.launch {
            while (isActive) {
                exoPlayer?.let { player ->
                    if (player.isPlaying) {
                        _progressMs.value = player.currentPosition.coerceAtLeast(0L)
                        _durationMs.value = durationOrZero()
                        val now = System.currentTimeMillis()
                        accumulateWatchedTime(now)
                        if (now - lastQueueSaveAt >= QUEUE_SAVE_INTERVAL_MS) {
                            lastQueueSaveAt = now
                            saveQueueState()
                        }
                        topUpQueueIfNeeded()
                    } else {
                        lastTickAtMs = 0L
                        // A track that ended with an empty tail is a retry, not a
                        // dead end: keep asking until the engine has something.
                        if (player.playbackState == Player.STATE_ENDED) topUpQueueIfNeeded()
                    }
                }
                delay(250)
            }
        }
    }

    fun playSong(
        song: Song,
        songList: List<Song> = emptyList(),
        origin: QueueOrigin = QueueOrigin.PLAYLIST
    ) {
        queueOrigin = origin
        autoQueueRetryAtMs = 0L
        autoQueueFailureStreak = 0
        if (songList.isNotEmpty()) {
            playlist.clear()
            playlist.addAll(songList)
            val index = playlist.indexOfFirst { it.id == song.id }
            if (index >= 0) {
                _currentIndex.value = index
            } else {
                playlist.add(0, song)
                _currentIndex.value = 0
            }
        } else {
            val existing = playlist.indexOfFirst { it.id == song.id }
            if (existing >= 0) {
                _currentIndex.value = existing
            } else {
                playlist.add(song)
                _currentIndex.value = playlist.lastIndex
            }
        }
        _queue.value = playlist.toList()
        loadAndPlay(song)
    }

    fun playQueueIndex(index: Int) {
        val song = playlist.getOrNull(index) ?: return
        _currentIndex.value = index
        loadAndPlay(song)
    }

    fun playNow(song: Song) {
        val current = _currentIndex.value
        val existing = playlist.indexOfFirst { it.id == song.id }
        when {
            existing >= 0 -> _currentIndex.value = existing
            current in playlist.indices -> {
                val insertAt = (current + 1).coerceIn(0, playlist.size)
                playlist.add(insertAt, song)
                _currentIndex.value = insertAt
            }
            else -> {
                playlist.add(song)
                _currentIndex.value = playlist.lastIndex
            }
        }
        _queue.value = playlist.toList()
        loadAndPlay(song)
    }

    fun addToQueue(song: Song): QueueActionResult {
        if (playlist.any { it.id == song.id }) return QueueActionResult.ALREADY_IN_QUEUE
        RecommendationEngine.recordAction(song, EventKind.QUEUED)
        playlist.add(song)
        if (_currentIndex.value !in playlist.indices) {
            _currentIndex.value = playlist.lastIndex
            _queue.value = playlist.toList()
            loadAndPlay(song)
            return QueueActionResult.STARTED_PLAYBACK
        }
        _queue.value = playlist.toList()
        saveQueueState()
        return QueueActionResult.ADDED
    }

    fun playNextSong(song: Song): QueueActionResult {
        val current = _currentIndex.value
        val existing = playlist.indexOfFirst { it.id == song.id }
        if (existing >= 0) {
            if (existing == current) return QueueActionResult.ALREADY_IN_QUEUE
            val item = playlist.removeAt(existing)
            var adjustedCurrent = current
            if (existing < current) adjustedCurrent -= 1
            val insertAt = (adjustedCurrent + 1).coerceIn(0, playlist.size)
            playlist.add(insertAt, item)
            if (current >= 0) _currentIndex.value = adjustedCurrent
            _queue.value = playlist.toList()
            saveQueueState()
            return QueueActionResult.MOVED
        }
        if (current in playlist.indices) {
            RecommendationEngine.recordAction(song, EventKind.PLAY_NEXT)
            playlist.add(current + 1, song)
            _queue.value = playlist.toList()
            saveQueueState()
            return QueueActionResult.ADDED
        }
        playlist.add(song)
        _currentIndex.value = playlist.lastIndex
        _queue.value = playlist.toList()
        loadAndPlay(song)
        return QueueActionResult.STARTED_PLAYBACK
    }

    fun removeQueueIndex(index: Int) {
        if (index !in playlist.indices) return
        val current = _currentIndex.value
        if (index == current) return
        playlist.removeAt(index)
        if (index < current) _currentIndex.value = current - 1
        shuffleHistory.clear()
        _queue.value = playlist.toList()
        saveQueueState()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in playlist.indices || toIndex !in playlist.indices || fromIndex == toIndex) return
        val current = _currentIndex.value
        val item = playlist.removeAt(fromIndex)
        playlist.add(toIndex, item)
        // Keep the playing track anchored to the same song, not the same slot.
        _currentIndex.value = when {
            current == fromIndex -> toIndex
            fromIndex < current && toIndex >= current -> current - 1
            fromIndex > current && toIndex <= current -> current + 1
            else -> current
        }
        shuffleHistory.clear()
        _queue.value = playlist.toList()
        saveQueueStateSoon()
    }

    fun clearQueue() {
        val current = _currentSong.value ?: return
        playlist.clear()
        playlist.add(current)
        _currentIndex.value = 0
        shuffleHistory.clear()
        _queue.value = playlist.toList()
        saveQueueState()
    }

    fun play() {
        sleepPendingAtTrackEnd = false
        if (resumePending) {
            val song = _currentSong.value
            if (song != null) {
                resumePending = false
                loadAndPlay(song, startPositionMs = restoredPositionMs)
                return
            }
        }
        exoPlayer?.play()
    }

    fun pause() {
        exoPlayer?.pause()
    }

    /** Changes tempo without altering pitch, and remembers the choice app-wide. */
    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)
        if (clamped == _playbackSpeed.value) return
        _playbackSpeed.value = clamped
        exoPlayer?.setPlaybackSpeed(clamped)
        prefs?.edit()?.putFloat(KEY_PLAYBACK_SPEED, clamped)?.apply()
    }

    fun togglePlayPause() {
        sleepPendingAtTrackEnd = false
        if (resumePending) {
            play()
            return
        }
        exoPlayer?.let { player -> if (player.isPlaying) player.pause() else player.play() }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        if (resumePending) {
            restoredPositionMs = clamped
        } else {
            exoPlayer?.seekTo(clamped)
        }
        _progressMs.value = clamped
        _seekEvents.tryEmit(Unit)
        saveQueueState()
    }

    /**
     * A user-initiated skip is not recorded as a skip here: leaving a track after
     * minutes of listening is a preference, and finalizePlayback already knows
     * how long the listener actually stayed.
     */
    fun playNext(userInitiated: Boolean = false) {
        if (playlist.isEmpty()) return
        val next = if (NetworkMonitor.isOnlineNow()) {
            nextIndex(auto = false)
        } else {
            nextOfflineIndex(auto = false)
        } ?: return
        recordShuffleHistory(_currentIndex.value)
        playQueueIndex(next)
    }

    // Auto-advance honours shuffle and repeat: one unplayed random track per
    // pass, stop at the end when repeat is off, wrap when repeat-all is on.
    // A user-initiated skip always wraps so the button never goes dead.
    private fun nextIndex(auto: Boolean): Int? {
        if (playlist.isEmpty()) return null
        val current = _currentIndex.value
        if (current !in playlist.indices) return 0
        if (_isShuffle.value && playlist.size > 1) {
            val unplayed = playlist.indices.filter { it != current && it !in shuffleHistory }
            if (unplayed.isNotEmpty()) return unplayed.randomOrNull()
            return if (!auto || _repeatMode.value == 1) {
                playlist.indices.filter { it != current }.randomOrNull()
            } else {
                null
            }
        }
        if (current < playlist.lastIndex) return current + 1
        return when {
            !auto -> 0
            _repeatMode.value == 1 -> 0
            else -> null
        }
    }

    /**
     * Offline queues can mix downloaded and stream-only songs. Auto-advance and
     * the next button walk past stream-only entries instead of stalling on a
     * track that cannot be fetched without a connection.
     */
    private fun nextOfflineIndex(auto: Boolean): Int? {
        if (playlist.isEmpty()) return null
        val current = _currentIndex.value
        val downloaded = playlist.indices.filter {
            it != current && DownloadManager.isDownloaded(playlist[it].id)
        }
        if (downloaded.isEmpty()) return null
        if (_isShuffle.value) {
            val unplayed = downloaded.filter { it !in shuffleHistory }
            if (unplayed.isNotEmpty()) return unplayed.randomOrNull()
            return if (!auto || _repeatMode.value == 1) downloaded.randomOrNull() else null
        }
        val after = downloaded.filter { it > current }.minOrNull()
        if (after != null) return after
        return if (!auto || _repeatMode.value == 1) downloaded.minOrNull() else null
    }

    private fun previousOfflineIndex(): Int? {
        if (playlist.isEmpty()) return null
        val current = _currentIndex.value
        if (_isShuffle.value) {
            while (shuffleHistory.isNotEmpty()) {
                val candidate = shuffleHistory.removeLast()
                if (candidate in playlist.indices &&
                    candidate != current &&
                    DownloadManager.isDownloaded(playlist[candidate].id)
                ) {
                    return candidate
                }
            }
            return playlist.indices
                .filter { it != current && DownloadManager.isDownloaded(playlist[it].id) }
                .randomOrNull()
        }
        val downloaded = playlist.indices.filter { DownloadManager.isDownloaded(playlist[it].id) }
        return downloaded.filter { it < current }.maxOrNull()
            ?: downloaded.filter { it != current }.maxOrNull()
    }

    fun playPrevious(userInitiated: Boolean = false) {
        if (playlist.isEmpty()) return
        if (userInitiated && _progressMs.value > 4_000) {
            seekTo(0L)
            return
        }
        if (!NetworkMonitor.isOnlineNow()) {
            previousOfflineIndex()?.let { playQueueIndex(it) }
            return
        }
        val previous = if (_isShuffle.value) {
            var index: Int? = null
            while (shuffleHistory.isNotEmpty() && index == null) {
                val candidate = shuffleHistory.removeLast()
                if (candidate in playlist.indices) index = candidate
            }
            index ?: playlist.indices.filter { it != _currentIndex.value }.randomOrNull()
        } else {
            if (_currentIndex.value - 1 < 0) playlist.lastIndex else _currentIndex.value - 1
        }
        if (previous != null) playQueueIndex(previous)
    }

    fun toggleShuffle() {
        _isShuffle.value = !_isShuffle.value
        shuffleHistory.clear()
        saveQueueState()
    }

    fun toggleRepeat() {
        _repeatMode.value = (_repeatMode.value + 1) % 3
        saveQueueState()
    }

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        _volume.value = clamped
        exoPlayer?.volume = clamped
    }

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepPendingAtTrackEnd = false
        if (minutes <= 0) {
            _sleepTimerMinutes.value = 0
            return
        }
        _sleepTimerMinutes.value = minutes
        sleepTimerJob = scope.launch {
            delay(minutes * 60_000L)
            if (AppSettingsStore.sleepTimerEndsAtTrack.value &&
                _currentSong.value != null &&
                _isPlaying.value
            ) {
                sleepPendingAtTrackEnd = true
            } else if (_isPlaying.value) {
                pause()
            }
            _sleepTimerMinutes.value = 0
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepPendingAtTrackEnd = false
        _sleepTimerMinutes.value = 0
    }

    fun toggleFavorite(song: Song) {
        val currentSet = _favoriteSongIds.value.toMutableSet()
        val currentList = _favoriteSongs.value.toMutableList()
        if (currentSet.contains(song.id)) {
            currentSet.remove(song.id)
            currentList.removeAll { it.id == song.id }
            RecommendationEngine.recordAction(song, EventKind.UNLIKED)
        } else {
            currentSet.add(song.id)
            currentList.add(0, song)
            RecommendationEngine.recordAction(song, EventKind.LIKED)
        }
        _favoriteSongIds.value = currentSet
        _favoriteSongs.value = currentList
        saveFavorites(currentList)
    }

    fun isFavorite(songId: String): Boolean = _favoriteSongIds.value.contains(songId)

    fun currentPositionMs(): Long = if (resumePending) {
        restoredPositionMs
    } else {
        exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: _progressMs.value
    }

    fun bufferedPositionMs(): Long {
        val buffered = exoPlayer?.bufferedPosition ?: return 0L
        return if (buffered > 0 && buffered != C.TIME_UNSET) buffered else 0L
    }

    fun persistQueueState() {
        queueSaveJob?.cancel()
        queueSaveJob = null
        saveQueueState(async = false)
    }

    fun isActuallyPlaying(): Boolean = exoPlayer?.isPlaying == true

    private fun handleTrackEnded() {
        finalizePlayback(endedNaturally = true)
        if (sleepPendingAtTrackEnd) {
            sleepPendingAtTrackEnd = false
            pause()
            _isPlaying.value = false
            return
        }
        if (_repeatMode.value == 2) {
            seekTo(0L)
            exoPlayer?.play()
            return
        }
        val online = NetworkMonitor.isOnlineNow()
        val next = if (online) {
            nextIndex(auto = true)
        } else {
            nextOfflineIndex(auto = true)
        }
        if (next == null) {
            // Reaching the end of a session queue is not the end of the music:
            // extend it from the same evidence the session started with, instead
            // of going silent mid-listen.
            if (queueOrigin.continuous && online && autoQueueJob?.isActive != true) {
                requestAutoQueueTail(atTrackEnd = true)
                return
            }
            if (queueOrigin.continuous && !online) {
                // Downloads are finite, so the endless promise offline is the loop:
                // wrap to the earliest track that can still be played.
                val wrapped = nextOfflineIndex(auto = false)
                if (wrapped != null) {
                    recordShuffleHistory(_currentIndex.value)
                    playQueueIndex(wrapped)
                    return
                }
            }
            _isPlaying.value = false
            return
        }
        recordShuffleHistory(_currentIndex.value)
        playQueueIndex(next)
    }

    private fun accumulateWatchedTime(now: Long) {
        val previous = lastTickAtMs
        lastTickAtMs = now
        if (previous <= 0L) return
        // A frozen or backgrounded process can report a huge gap; count it as one
        // tick, or a paused screen would look like a full listen.
        val elapsedMs = (now - previous).coerceIn(0L, 1_000L)
        watchedMs += (elapsedMs * _playbackSpeed.value).toLong()
    }

    /**
     * Records what the listener actually did with the track that just finished.
     *
     * Only real elapsed listening counts, so seeking to the end no longer looks
     * like taste and a two-second tap no longer looks like a rejection.
     */
    private fun finalizePlayback(endedNaturally: Boolean) {
        if (!pendingFinalize) return
        pendingFinalize = false
        val song = _currentSong.value ?: return
        val total = (durationOrZero().takeIf { it > 0L } ?: song.durationSeconds * 1000L)
            .coerceAtLeast(1L)
        val heard = if (endedNaturally) total else watchedMs
        when {
            endedNaturally || heard >= total * COMPLETION_RATIO ->
                RecommendationEngine.recordListen(song, heard, completed = true)

            heard >= MIN_MEANINGFUL_LISTEN_MS ->
                RecommendationEngine.recordListen(song, heard, completed = false)

            heard >= ACCIDENTAL_TOUCH_MS ->
                RecommendationEngine.recordSkip(song, heard)
        }
        watchedMs = 0L
        lastTickAtMs = 0L
    }

    /** Keeps a session queue ahead of the listener instead of ending at the wall. */
    private fun topUpQueueIfNeeded() {
        if (!queueOrigin.continuous) return
        if (_repeatMode.value == 2) return
        val index = _currentIndex.value
        if (index !in playlist.indices) return
        if (playlist.size - 1 - index >= AUTO_QUEUE_THRESHOLD) return
        if (!NetworkMonitor.isOnlineNow()) {
            topUpOfflineTail(index)
            return
        }
        if (autoQueueJob?.isActive == true) return
        if (System.currentTimeMillis() < autoQueueRetryAtMs) return
        requestAutoQueueTail()
    }

    /**
     * Offline, the only honest endless queue is the listener's own downloaded
     * music. Filling the tail from it keeps the session going until the source is
     * reachable again instead of stopping at the end of what happens to be queued.
     */
    private fun topUpOfflineTail(index: Int) {
        val reserved = reservedForTail(playlist.map { it.id }, index)
        val pool = DownloadManager.downloads.value
            .map { it.song }
            .filterNot { it.id in reserved }
            .shuffled()
        if (pool.isEmpty()) return
        playlist.addAll(pool.take(AUTO_QUEUE_BATCH))
        trimPlayedHead()
        _queue.value = playlist.toList()
        saveQueueState()
    }

    private fun requestAutoQueueTail(atTrackEnd: Boolean = false) {
        val seed = _currentSong.value ?: return
        val index = _currentIndex.value
        if (index !in playlist.indices) return
        if (playlist[index].id != seed.id) return
        autoQueueJob = scope.launch {
            // Reserving the whole playlist is what starved an endless queue: the
            // source pools are finite, so a long session would run out of legal
            // candidates and fall silent. Only what is still ahead of the
            // listener — plus what it just heard — must stay out of the next batch.
            val reserved = reservedForTail(playlist.map { it.id }, index)
            val seeds: List<Song?> = buildList {
                add(seed)
                alternateSeed(seed)?.let { add(it) }
                // No seed at all asks the engine for the mood station, which draws
                // on different pools than the track that just ran dry.
                add(null)
            }
            var tail: List<Song> = emptyList()
            for (candidate in seeds) {
                tail = fetchTail(candidate, reserved)
                if (tail.isNotEmpty()) break
            }
            if (tail.isEmpty()) {
                // Say so and back off briefly rather than padding the queue with
                // junk; a short wait keeps a long session from stalling audibly.
                autoQueueFailureStreak++
                val shift = (autoQueueFailureStreak - 1).coerceAtMost(3)
                val backoff = (AUTO_QUEUE_RETRY_BASE_MS shl shift).coerceAtMost(AUTO_QUEUE_RETRY_MAX_MS)
                autoQueueRetryAtMs = System.currentTimeMillis() + backoff
                if (atTrackEnd) _isPlaying.value = false
                return@launch
            }
            autoQueueFailureStreak = 0
            autoQueueRetryAtMs = 0L
            // The listener may have moved on while the engine was working; a tail
            // built for the old track must not be forced onto the new one.
            if (_currentSong.value?.id != seed.id) return@launch
            playlist.addAll(tail)
            trimPlayedHead()
            _queue.value = playlist.toList()
            saveQueueState()
            val stillEnded = exoPlayer?.playbackState == Player.STATE_ENDED
            if (stillEnded) {
                recordShuffleHistory(_currentIndex.value)
                playQueueIndex((playlist.size - tail.size).coerceAtLeast(0))
            }
        }
    }

    private suspend fun fetchTail(seed: Song?, reserved: Set<String>): List<Song> {
        val batch = RecommendationEngine.nextTracks(seed, reserved, AUTO_QUEUE_BATCH)
        if (batch.songs.isEmpty()) {
            batch.notes.firstOrNull()?.let { Log.i(TAG, "Auto-queue: $it") }
            return emptyList()
        }
        return batch.songs
    }

    /**
     * Taste evidence for a second attempt: a hearted song, or one the listener
     * already moved past. The engine builds a real station from it, so a fallback
     * batch is still recommendation-grade rather than filler.
     */
    private fun alternateSeed(seed: Song): Song? {
        _favoriteSongs.value.lastOrNull { it.id != seed.id }?.let { return it }
        val played = if (_currentIndex.value > 0) playlist.subList(0, _currentIndex.value) else emptyList()
        return played.lastOrNull { it.id != seed.id }
    }

    /**
     * Ids the next batch may not repeat: everything still ahead of the playhead
     * and the last [QUEUE_HISTORY_KEEP] tracks, so a song never comes straight
     * back. Anything older is fair game, exactly like the source's own radio.
     */
    internal fun reservedForTail(
        ids: List<String>,
        current: Int,
        historyKeep: Int = QUEUE_HISTORY_KEEP
    ): Set<String> {
        val from = (current - historyKeep).coerceAtLeast(0)
        if (from >= ids.size) return emptySet()
        return ids.drop(from).toHashSet()
    }

    /**
     * An endless queue has no natural ceiling, so the played part is dropped
     * before the list grows past what the listener will ever scroll back to. The
     * whole queue is written to disk every few seconds, so an unbounded list
     * would turn that save into the cost of a long session.
     */
    private fun trimPlayedHead() {
        val drop = playedHeadTrimDrop(playlist.size, _currentIndex.value)
        if (drop <= 0) return
        val current = _currentIndex.value
        repeat(drop) { playlist.removeAt(0) }
        _currentIndex.value = current - drop
        val shifted = shuffleHistory.map { it - drop }.filter { it in playlist.indices }
        shuffleHistory.clear()
        shuffleHistory.addAll(shifted)
    }

    /**
     * How many already-played tracks may go. Nothing is ever dropped from in
     * front of the playhead, and the last [QUEUE_HISTORY_KEEP] tracks stay so the
     * previous button still has somewhere to go.
     */
    internal fun playedHeadTrimDrop(
        size: Int,
        current: Int,
        maxItems: Int = MAX_QUEUE_ITEMS,
        historyKeep: Int = QUEUE_HISTORY_KEEP
    ): Int {
        val droppable = (current - historyKeep).coerceAtLeast(0)
        return (size - maxItems).coerceAtMost(droppable).coerceAtLeast(0)
    }

    private fun recordShuffleHistory(index: Int) {
        if (index < 0) return
        shuffleHistory.addLast(index)
        while (shuffleHistory.size > 50) shuffleHistory.removeFirst()
    }

    private fun loadAndPlay(song: Song, startPositionMs: Long = 0L, forceNetwork: Boolean = false) {
        appContext?.let { PlaybackService.start(it) }
        // A retry of the same track is not a new listen; only a real change of
        // track closes out the previous one.
        val previous = _currentSong.value
        if (previous != null && previous.id != song.id) finalizePlayback(endedNaturally = false)
        RecommendationEngine.recordSongPlayed(song)
        pendingFinalize = true
        watchedMs = 0L
        lastTickAtMs = 0L

        resumePending = false
        restoredPositionMs = 0L
        _currentSong.value = song
        _isLoading.value = true
        _progressMs.value = startPositionMs
        _durationMs.value = song.durationSeconds * 1000L
        // Do not leave the previous track audible while the next one is prepared.
        exoPlayer?.pause()

        loadJob?.cancel()
        val generation = ++loadGeneration

        val localFile = if (forceNetwork) null else DownloadManager.localFileFor(song.id)
        if (localFile != null) {
            playingLocal = true
            errorRetries = 0
            exoPlayer?.let { player ->
                val mediaItem = MediaItem.Builder()
                    .setMediaId(song.id)
                    .setUri(Uri.fromFile(localFile))
                    .build()
                player.setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
                player.prepare()
                player.play()
            }
            saveQueueState()
            return
        }

        playingLocal = false
        if (!NetworkMonitor.isOnlineNow()) {
            Log.w(TAG, "Offline and ${song.title} is not downloaded")
            exoPlayer?.stop()
            _isLoading.value = false
            saveQueueState()
            appContext?.let { context ->
                Toast.makeText(
                    context,
                    "Not downloaded. Connect to the internet, or play a downloaded song from Library.",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }

        loadJob = scope.launch(Dispatchers.IO) {
            val directStreamUrl = InnerTubeClient.resolveStreamUrl(
                song.id,
                AppSettingsStore.audioQuality.value.targetKbps
            )
            launch(Dispatchers.Main) main@{
                if (generation != loadGeneration || _currentSong.value?.id != song.id) return@main
                if (directStreamUrl != null) {
                    exoPlayer?.let { player ->
                        val mediaItem = MediaItem.Builder()
                            .setMediaId(song.id)
                            .setUri(directStreamUrl)
                            .build()
                        player.setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
                        player.prepare()
                        player.play()
                        saveQueueState()
                    }
                } else {
                    Log.e(TAG, "Failed to resolve stream URL for ${song.title}")
                    exoPlayer?.stop()
                    _isLoading.value = false
                    saveQueueState()
                }
            }
        }
    }

    private fun durationOrZero(): Long {
        val duration = exoPlayer?.duration ?: 0L
        return if (duration > 0 && duration != C.TIME_UNSET) duration else 0L
    }

    /**
     * Resolves the next queued stream while the current track plays, so tapping
     * next starts immediately instead of waiting on a fresh player response.
     */
    private fun prefetchUpcomingTrack() {
        if (_isShuffle.value || !NetworkMonitor.isOnlineNow()) return
        val next = playlist.getOrNull(_currentIndex.value + 1) ?: return
        if (DownloadManager.localFileFor(next.id) != null) return
        InnerTubeClient.prefetchAudioStream(next.id, AppSettingsStore.audioQuality.value.targetKbps)
    }

    private var queueSaveJob: Job? = null
    private var queueWriteJob: Job? = null
    private var favoritesWriteJob: Job? = null

    /**
     * Reordering crosses one boundary per row, so a single flick can fire a
     * dozen writes. Coalescing keeps the main thread free while the drag runs.
     */
    private fun saveQueueStateSoon() {
        queueSaveJob?.cancel()
        queueSaveJob = scope.launch {
            delay(240)
            queueSaveJob = null
            saveQueueState()
        }
    }

    /**
     * The snapshot is a full JSON render of the queue, and on a long session that
     * is hundreds of songs — far too much to build on the main thread every five
     * seconds or after every auto-queue top-up. Reading the state costs one list
     * copy; serialising it runs on IO, where a newer request replaces an older one.
     * [async] = false is the flush path used when playback stops, where the write
     * must land before the process is allowed to forget the queue.
     */
    private fun saveQueueState(async: Boolean = true) {
        val preferences = prefs ?: return
        queueWriteJob?.cancel()
        queueWriteJob = null
        if (playlist.isEmpty()) {
            preferences.edit().remove(KEY_QUEUE).apply()
            return
        }
        val songs = playlist.toList()
        val index = _currentIndex.value
        val positionMs = if (resumePending) restoredPositionMs else _progressMs.value
        val shuffle = _isShuffle.value
        val repeatMode = _repeatMode.value
        if (!async) {
            preferences.edit()
                .putString(
                    KEY_QUEUE,
                    serializeQueueSnapshot(songs, index, positionMs, shuffle, repeatMode)
                )
                .apply()
            return
        }
        queueWriteJob = scope.launch(Dispatchers.IO) {
            val snapshot = serializeQueueSnapshot(
                songs = songs,
                index = index,
                positionMs = positionMs,
                shuffle = shuffle,
                repeatMode = repeatMode
            )
            preferences.edit().putString(KEY_QUEUE, snapshot).apply()
        }
    }

    /**
     * Restores the last queue paused at the saved position. ExoPlayer stays
     * untouched until the user presses play, so launching Dhun never autoplays
     * or resolves a stream in the background.
     */
    private fun restoreQueueState() {
        val raw = prefs?.getString(KEY_QUEUE, null) ?: return
        val snapshot = parseQueueSnapshot(raw)
        if (snapshot == null) {
            prefs?.edit()?.remove(KEY_QUEUE)?.apply()
            return
        }

        playlist.clear()
        playlist.addAll(snapshot.songs)
        _currentIndex.value = snapshot.index
        _queue.value = playlist.toList()
        _isShuffle.value = snapshot.shuffle
        _repeatMode.value = snapshot.repeatMode

        val song = playlist[snapshot.index]
        _currentSong.value = song
        _isPlaying.value = false
        _isLoading.value = false
        _progressMs.value = snapshot.positionMs
        _durationMs.value = song.durationSeconds * 1000L
        restoredPositionMs = snapshot.positionMs
        resumePending = true
    }

    private fun saveFavorites(songs: List<Song>) {
        val preferences = prefs ?: return
        favoritesWriteJob?.cancel()
        // The liked list is rewritten whole, and a heart is pressed while the page
        // is live on screen, so this JSON stays off the thread that draws it.
        favoritesWriteJob = scope.launch(Dispatchers.IO) {
            val array = JSONArray()
            songs.forEach { song -> array.put(songToJson(song)) }
            preferences.edit().putString(KEY_FAVORITES, array.toString()).apply()
        }
    }

    private fun loadFavorites() {
        val raw = prefs?.getString(KEY_FAVORITES, null) ?: return
        try {
            val array = JSONArray(raw)
            val list = mutableListOf<Song>()
            for (i in 0 until array.length()) {
                val song = array.optJSONObject(i)?.let(::songFromJson) ?: continue
                list.add(song)
            }
            _favoriteSongs.value = list
            _favoriteSongIds.value = list.map { it.id }.toSet()
        } catch (e: Exception) {
            Log.w(TAG, "Could not restore favorites", e)
        }
    }

    fun release() {
        // Leaving mid-track by closing the app is still information about the
        // track, so it is recorded before the player disappears.
        finalizePlayback(endedNaturally = false)
        autoQueueJob?.cancel()
        saveQueueState()
        loadJob?.cancel()
        sleepTimerJob?.cancel()
        exoPlayer?.release()
        exoPlayer = null
    }
}

internal data class QueueSnapshot(
    val songs: List<Song>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeatMode: Int
)

internal const val QUEUE_SNAPSHOT_VERSION = 1
private const val MAX_QUEUE_SONGS = 500
private const val MAX_QUEUE_POSITION_MS = 24L * 60 * 60 * 1000

internal fun songToJson(song: Song): JSONObject = song.toJsonObject()

internal fun songFromJson(obj: JSONObject): Song? = modelSongFromJson(obj)

internal fun serializeQueueSnapshot(
    songs: List<Song>,
    index: Int,
    positionMs: Long,
    shuffle: Boolean,
    repeatMode: Int
): String {
    val array = JSONArray()
    songs.take(MAX_QUEUE_SONGS).forEach { song -> array.put(songToJson(song)) }
    return JSONObject().apply {
        put("version", QUEUE_SNAPSHOT_VERSION)
        put("songs", array)
        put("index", index)
        put("positionMs", positionMs.coerceIn(0L, MAX_QUEUE_POSITION_MS))
        put("shuffle", shuffle)
        put("repeat", repeatMode.coerceIn(0, 2))
    }.toString()
}

internal fun parseQueueSnapshot(raw: String?): QueueSnapshot? {
    if (raw.isNullOrBlank()) return null
    return try {
        val json = JSONObject(raw)
        if (json.optInt("version", -1) != QUEUE_SNAPSHOT_VERSION) return null
        val array = json.optJSONArray("songs") ?: return null

        val songs = mutableListOf<Song>()
        val seen = HashSet<String>()
        for (i in 0 until array.length()) {
            val song = array.optJSONObject(i)?.let(::songFromJson) ?: continue
            if (seen.add(song.id)) songs.add(song)
            if (songs.size >= MAX_QUEUE_SONGS) break
        }
        if (songs.isEmpty()) return null

        QueueSnapshot(
            songs = songs,
            index = json.optInt("index", 0).coerceIn(0, songs.lastIndex),
            positionMs = json.optLong("positionMs", 0L)
                .coerceIn(0L, MAX_QUEUE_POSITION_MS),
            shuffle = json.optBoolean("shuffle", false),
            repeatMode = json.optInt("repeat", 0).coerceIn(0, 2)
        )
    } catch (_: Exception) {
        null
    }
}
