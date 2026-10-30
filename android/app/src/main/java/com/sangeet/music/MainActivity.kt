package com.sangeet.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import coil.Coil
import com.sangeet.music.collection.CollectionEngine
import com.sangeet.music.data.AppSettingsStore
import com.sangeet.music.data.LibraryStore
import com.sangeet.music.data.SearchHistoryStore
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.download.DownloadNotifier
import com.sangeet.music.image.ImageLoaderProvider
import com.sangeet.music.lyrics.LyricsRepository
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.ui.SangeetApp
import com.sangeet.music.ui.components.LocalGlassEnabled
import com.sangeet.music.ui.theme.DarkSangeetColors
import com.sangeet.music.ui.theme.LightSangeetColors
import com.sangeet.music.ui.theme.SangeetTheme
import com.sangeet.music.ui.theme.ThemeManager

class MainActivity : ComponentActivity() {

    companion object {
        /** Sent by the download notification so a tap lands on the Downloads tab. */
        const val ACTION_OPEN_DOWNLOADS = "com.sangeet.music.action.OPEN_DOWNLOADS"
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleActionIntent(intent)

        ThemeManager.init(this)
        val isDark = ThemeManager.resolveIsDark(this)
        val background = if (isDark) DarkSangeetColors.background else LightSangeetColors.background
        window.setBackgroundDrawable(
            ColorDrawable(
                Color.argb(
                    (background.alpha * 255).toInt(),
                    (background.red * 255).toInt(),
                    (background.green * 255).toInt(),
                    (background.blue * 255).toInt()
                )
            )
        )

        Coil.setImageLoader(ImageLoaderProvider.get(this))
        AppSettingsStore.init(this)
        PlayerManager.init(this)
        LibraryStore.init(this)
        CollectionEngine.init(this)
        SearchHistoryStore.init(this)
        LyricsRepository.init(this)
        LyricsRepository.prefetch(
            PlayerManager.favoriteSongs.value + DownloadManager.downloads.value.map { it.song }
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val glassEnabled by AppSettingsStore.glassEffects.collectAsState()
            CompositionLocalProvider(LocalGlassEnabled provides glassEnabled) {
                SangeetTheme {
                    SangeetApp()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleActionIntent(intent)
    }

    private fun handleActionIntent(intent: Intent?) {
        if (intent?.action == ACTION_OPEN_DOWNLOADS) DownloadNotifier.markDownloadsRequested()
    }

    override fun onDestroy() {
        super.onDestroy()
        // The player belongs to the process and the media service, not this
        // activity; leaving the app must never tear down playback.
        PlayerManager.persistQueueState()
    }
}
