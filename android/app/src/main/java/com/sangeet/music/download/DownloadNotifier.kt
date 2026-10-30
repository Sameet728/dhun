package com.sangeet.music.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.sangeet.music.MainActivity
import com.sangeet.music.R
import com.sangeet.music.ui.theme.ThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A download keeps running long after the screen goes off, so the shade carries
 * the live percentage instead of leaving the listener to guess whether anything
 * began. One aggregate notification covers the batch: per-song rows would turn a
 * bulk download into a wall of noise.
 */
object DownloadNotifier {

    private const val CHANNEL_ID = "dhun_download_channel"
    private const val PROGRESS_ID = 2001
    private const val RESULT_ID = 2002
    private const val MIN_UPDATE_MS = 700L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Bumped when the notification is tapped, so the app can land on Downloads. */
    private val _openDownloads = MutableStateFlow(0)
    val openDownloads = _openDownloads.asStateFlow()

    private var context: Context? = null
    private var manager: NotificationManagerCompat? = null

    private var lastSignature = ""
    private var lastPostedAt = 0L
    private var trackedIds: Set<String> = emptySet()
    private var batchTotal = 0
    private var batchDone = 0
    private var isProgressShown = false

    fun init(context: Context) {
        if (this.context != null) return
        val app = context.applicationContext
        this.context = app
        manager = NotificationManagerCompat.from(app)
        createChannel(app)
        scope.launch {
            DownloadManager.downloadStates.collect { render(it) }
        }
    }

    /** Called when the activity opens through a download notification. */
    fun markDownloadsRequested() {
        _openDownloads.update { it + 1 }
    }

    private fun render(states: Map<String, DownloadState>) {
        val app = context ?: return
        val active = states.filterValues { it.status == DownloadStatus.DOWNLOADING }
        val queued = states.filterValues { it.status == DownloadStatus.QUEUED }
        val failed = states.filterValues { it.status == DownloadStatus.FAILED }
        val inFlight = active.keys + queued.keys

        if (inFlight.isEmpty()) {
            finish(failed.size)
            trackedIds = emptySet()
            return
        }
        if (trackedIds.isEmpty()) {
            batchTotal = inFlight.size
            batchDone = 0
        } else {
            batchDone += (trackedIds - inFlight).count { DownloadManager.isDownloaded(it) }
            batchTotal = maxOf(batchTotal, batchDone + inFlight.size)
        }
        trackedIds = inFlight

        val leadId = active.maxByOrNull { it.value.progress }?.key ?: queued.keys.first()
        val leadState = states.getValue(leadId)
        val doneFraction = (batchDone + active.values.sumOf {
            it.progress.coerceIn(0f, 1f).toDouble()
        }) / batchTotal.coerceAtLeast(1)
        val percent = (doneFraction * 100).toInt().coerceIn(0, 99)
        val leadPercent = (leadState.progress.coerceIn(0f, 1f) * 100).toInt()

        val signature = "$percent|$batchDone|$batchTotal|$leadId|$leadPercent|${active.size}|${queued.size}"
        val now = System.currentTimeMillis()
        if (signature == lastSignature || now - lastPostedAt < MIN_UPDATE_MS) return
        lastSignature = signature
        lastPostedAt = now

        val waitingOffline = active.isEmpty() && !NetworkMonitor.isOnlineNow()
        val title = if (active.isEmpty()) "Preparing downloads" else "Downloading · $percent%"
        val body = when {
            waitingOffline -> "Waiting for an internet connection"
            active.isEmpty() -> "Getting the audio ready for ${queued.size} songs"
            else -> buildString {
                append(DownloadManager.titleFor(leadId) ?: "Saving this song")
                if (active.size > 1) append(" · +${active.size - 1} more")
                append(" — $leadPercent%")
            }
        }

        showProgress(
            builder(app, title, body)
                .setProgress(100, percent, active.isEmpty())
                .setSubText("$batchDone of $batchTotal done")
                .setOngoing(true)
                .build()
        )
    }

    private fun finish(failedCount: Int) {
        val app = context ?: return
        val done = batchDone
        val wasShowing = isProgressShown
        batchTotal = 0
        batchDone = 0
        lastSignature = ""
        if (wasShowing) {
            manager?.cancel(PROGRESS_ID)
            isProgressShown = false
        }
        if (!wasShowing || (done == 0 && failedCount == 0)) return
        val body = when {
            done > 0 && failedCount > 0 -> "$done downloaded · $failedCount failed"
            done > 0 -> "Downloaded ${if (done == 1) "1 song" else "$done songs"}"
            else -> "$failedCount downloads failed"
        }
        show(
            RESULT_ID,
            builder(
                app,
                if (failedCount > 0) "Downloads finished with problems" else "Downloads finished",
                body
            )
                .setOngoing(false)
                .setAutoCancel(true)
                .build()
        )
    }

    private fun showProgress(notification: Notification) {
        show(PROGRESS_ID, notification)
        isProgressShown = true
    }

    private fun show(id: Int, notification: Notification) {
        val manager = manager ?: return
        if (!manager.areNotificationsEnabled()) return
        runCatching { manager.notify(id, notification) }
    }

    private fun builder(app: Context, title: String, body: String): NotificationCompat.Builder =
        NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dhun)
            .setColor(ThemeManager.accent.value.fill.toArgb())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(
                PendingIntent.getActivity(
                    app,
                    40,
                    Intent(app, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        action = MainActivity.ACTION_OPEN_DOWNLOADS
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

    private fun createChannel(app: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Downloads",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live progress while songs are saved for offline listening"
            setShowBadge(false)
            setSound(null, null)
        }
        (app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(channel)
    }
}
