package com.sangeet.music.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.sangeet.music.MainActivity
import com.sangeet.music.R
import com.sangeet.music.data.AppSettingsStore
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.image.ImageLoaderProvider
import com.sangeet.music.model.Song
import com.sangeet.music.ui.theme.ThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PlaybackService : Service() {

    companion object {
        const val CHANNEL_ID = "sangeet_media_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_PLAY = "com.sangeet.music.ACTION_PLAY"
        const val ACTION_PAUSE = "com.sangeet.music.ACTION_PAUSE"
        const val ACTION_NEXT = "com.sangeet.music.ACTION_NEXT"
        const val ACTION_PREV = "com.sangeet.music.ACTION_PREV"
        const val ACTION_STOP = "com.sangeet.music.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, PlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PlaybackService::class.java))
        }
    }

    private var mediaSession: MediaSessionCompat? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var artworkJob: Job? = null
    private var lastArtworkSongId: String? = null
    private var lastArtworkUrl: String? = null
    private var cachedArtwork: Bitmap? = null
    private var lastQueueIds: List<String> = emptyList()
    private var lastMetadataDuration: Long = -1L
    private var lastNotificationSignature: String? = null

    override fun onCreate() {
        super.onCreate()
        // A sticky restart can happen without MainActivity ever being created.
        AppSettingsStore.init(applicationContext)
        PlayerManager.init(applicationContext)
        createNotificationChannel()

        mediaSession = MediaSessionCompat(this, "DhunMediaSession").apply {
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            isActive = true
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = PlayerManager.play()
                override fun onPause() = PlayerManager.pause()
                override fun onSkipToNext() = PlayerManager.playNext()
                override fun onSkipToPrevious() = PlayerManager.playPrevious()
                override fun onSeekTo(pos: Long) = PlayerManager.seekTo(pos)
                override fun onStop() {
                    PlayerManager.pause()
                }
            })
        }

        scope.launch {
            PlayerManager.currentSong.collect { song ->
                updateArtworkFor(song)
                updateMetadata(song)
                publishNotification(song)
            }
        }
        scope.launch {
            PlayerManager.isPlaying.collect { playing ->
                publishPlaybackState(playing)
                publishNotification(PlayerManager.currentSong.value)
            }
        }
        scope.launch {
            PlayerManager.queue.collect {
                publishQueue()
                publishPlaybackState(PlayerManager.isPlaying.value)
            }
        }
        scope.launch {
            PlayerManager.isLoading.collect {
                publishPlaybackState(PlayerManager.isPlaying.value)
            }
        }
        scope.launch {
            PlayerManager.durationMs.collect { duration ->
                val song = PlayerManager.currentSong.value ?: return@collect
                if (duration > 0 && duration != lastMetadataDuration) {
                    lastMetadataDuration = duration
                    updateMetadata(song)
                }
            }
        }
        scope.launch {
            PlayerManager.seekEvents.collect {
                publishPlaybackState(PlayerManager.isPlaying.value)
            }
        }
        scope.launch {
            PlayerManager.playbackSpeed.collect {
                publishPlaybackState(PlayerManager.isPlaying.value)
            }
        }
        // Some OEM media UIs read the position without extrapolating it, so a
        // single state stamp would leave elapsed time frozen at the start.
        scope.launch {
            while (true) {
                if (PlayerManager.isPlaying.value) {
                    publishPlaybackState(isPlaying = true)
                }
                delay(1_000L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null && PlayerManager.currentSong.value == null) {
            // Sticky restart with nothing to restore: do not sit in the
            // foreground pretending to play.
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_PLAY -> PlayerManager.play()
            ACTION_PAUSE -> PlayerManager.pause()
            ACTION_NEXT -> PlayerManager.playNext()
            ACTION_PREV -> PlayerManager.playPrevious()
            ACTION_STOP -> {
                PlayerManager.pause()
                PlayerManager.persistQueueState()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        publishPlaybackState(PlayerManager.isPlaying.value)
        publishNotification(PlayerManager.currentSong.value)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping Dhun out of recents must not stop playback.
        PlayerManager.persistQueueState()
        super.onTaskRemoved(rootIntent)
    }

    private fun updateArtworkFor(song: Song?) {
        if (song == null) return
        val artworkModel = DownloadManager.highResArtworkModel(song)
        val artworkKey = artworkModel.toString()
        if (song.id == lastArtworkSongId && artworkKey == lastArtworkUrl) return
        lastArtworkSongId = song.id
        lastArtworkUrl = artworkKey
        cachedArtwork = null
        if (artworkKey.isEmpty()) {
            cachedArtwork = null
            updateMetadata(song)
            publishNotification(song)
            return
        }
        artworkJob?.cancel()
        artworkJob = scope.launch(Dispatchers.IO) {
            try {
                val loader = ImageLoaderProvider.get(this@PlaybackService)
                val request = ImageRequest.Builder(this@PlaybackService)
                    .data(artworkModel)
                    .allowHardware(false)
                    .build()
                val result = (loader.execute(request) as? SuccessResult)?.drawable
                val bitmap = (result as? BitmapDrawable)?.bitmap
                if (bitmap != null && lastArtworkSongId == song.id) {
                    cachedArtwork = bitmap
                    launch(Dispatchers.Main) {
                        updateMetadata(song)
                        publishNotification(song)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun updateMetadata(song: Song?) {
        val session = mediaSession ?: return
        if (song == null) {
            session.setMetadata(null)
            return
        }
        val duration = when {
            PlayerManager.durationMs.value > 0 -> PlayerManager.durationMs.value
            else -> song.durationSeconds * 1000L
        }
        val builder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, song.id)
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, song.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, song.artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, "Dhun")
            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, song.title)
            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, song.artist)
            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_DESCRIPTION, "Dhun")
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration.coerceAtLeast(0L))
        cachedArtwork?.let {
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it)
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, it)
        }
        session.setMetadata(builder.build())
    }

    private fun publishQueue() {
        val session = mediaSession ?: return
        val queue = PlayerManager.queue.value
        if (queue.isEmpty()) {
            session.setQueue(null)
            lastQueueIds = emptyList()
            return
        }
        val currentId = PlayerManager.currentSong.value?.id
        val items = queue.mapIndexed { index, song ->
            val description = MediaDescriptionCompat.Builder()
                .setMediaId("$index:${song.id}")
                .setTitle(song.title)
                .setSubtitle(song.artist)
                .setDescription("Dhun")
                .build()
            MediaSessionCompat.QueueItem(description, (index + 1).toLong())
        }
        // Avoid rebuilding the queue on every progress tick.
        val ids = queue.map { it.id } + listOfNotNull(currentId)
        if (ids != lastQueueIds) {
            lastQueueIds = ids
            session.setQueue(items)
            session.setQueueTitle("Up Next")
        }
    }

    private fun publishPlaybackState(isPlaying: Boolean) {
        val session = mediaSession ?: return
        val position = PlayerManager.currentPositionMs()
        val bufferedPosition = PlayerManager.bufferedPositionMs().coerceAtLeast(position)
        val state = when {
            PlayerManager.isLoading.value -> PlaybackStateCompat.STATE_BUFFERING
            isPlaying -> PlaybackStateCompat.STATE_PLAYING
            else -> PlaybackStateCompat.STATE_PAUSED
        }
        val builder = PlaybackStateCompat.Builder()
            .setState(
                state,
                position,
                if (isPlaying) PlayerManager.playbackSpeed.value else 0.0f,
                SystemClock.elapsedRealtime()
            )
            .setBufferedPosition(bufferedPosition)
            .setActions(
                PlaybackStateCompat.ACTION_PLAY or
                    PlaybackStateCompat.ACTION_PAUSE or
                    PlaybackStateCompat.ACTION_PLAY_PAUSE or
                    PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                    PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackStateCompat.ACTION_SEEK_TO or
                    PlaybackStateCompat.ACTION_STOP
            )
        session.setPlaybackState(builder.build())
    }

    private fun publishNotification(song: Song?) {
        val isPlaying = PlayerManager.isPlaying.value
        val duration = PlayerManager.durationMs.value
        val signature = buildString {
            append(song?.id ?: "-")
            append('|').append(isPlaying)
            append('|').append(System.identityHashCode(cachedArtwork))
            append('|').append(duration / 15_000L)
        }
        if (signature == lastNotificationSignature) return
        lastNotificationSignature = signature

        if (song == null) {
            val fallback = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_dhun)
                .setColor(ThemeManager.accent.value.fill.toArgb())
                .setContentTitle("Dhun")
                .setContentText("Ready to play")
                .setOngoing(false)
                .setOnlyAlertOnce(true)
                .build()
            startForeground(NOTIFICATION_ID, fallback)
            return
        }

        val openAppPendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val prevIntent = PendingIntent.getService(
            this, 1, Intent(this, PlaybackService::class.java).apply { action = ACTION_PREV },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val playIntent = PendingIntent.getService(
            this, 2,
            Intent(this, PlaybackService::class.java).apply { action = if (isPlaying) ACTION_PAUSE else ACTION_PLAY },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val nextIntent = PendingIntent.getService(
            this, 3, Intent(this, PlaybackService::class.java).apply { action = ACTION_NEXT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val playIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dhun)
            .setColor(ThemeManager.accent.value.fill.toArgb())
            .setContentTitle(song.title)
            .setContentText(song.artist)
            .setSubText("Dhun")
            .setContentIntent(openAppPendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setOngoing(isPlaying)
            .addAction(android.R.drawable.ic_media_previous, "Previous", prevIntent)
            .addAction(playIcon, if (isPlaying) "Pause" else "Play", playIntent)
            .addAction(android.R.drawable.ic_media_next, "Next", nextIntent)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession?.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )

        cachedArtwork?.let { builder.setLargeIcon(it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }

        startForeground(NOTIFICATION_ID, builder.build())
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Music playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Playback controls and current song information"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        PlayerManager.persistQueueState()
        scope.coroutineContext.cancel()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}
