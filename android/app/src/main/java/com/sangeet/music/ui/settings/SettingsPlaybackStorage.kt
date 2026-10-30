package com.sangeet.music.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.lyrics.LyricsRepository
import com.sangeet.music.player.AudioDeviceHelper
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun SettingsPlaybackStoragePage(onManageDownloads: () -> Unit) {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val audioOutput = remember { AudioDeviceHelper.getCurrentAudioDeviceName(context) }
    val downloads by DownloadManager.downloads.collectAsState()
    val totalBytes = remember(downloads) { DownloadManager.totalBytes() }
    val scope = rememberCoroutineScope()

    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as PowerManager
    }
    var batteryUnrestricted by remember {
        mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryUnrestricted =
                    powerManager.isIgnoringBatteryOptimizations(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var lyricsCount by remember { mutableIntStateOf(0) }
    var lyricsBytes by remember { mutableLongStateOf(0L) }
    var lyricsStatsVersion by remember { mutableIntStateOf(0) }

    LaunchedEffect(lyricsStatsVersion) {
        val stats = withContext(Dispatchers.IO) { LyricsRepository.cacheStats() }
        lyricsCount = stats.first
        lyricsBytes = stats.second
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)
    ) {
        item {
            SettingsSectionTitle("PLAYBACK")
            SettingsCard(contentPadding = PaddingValues(vertical = 2.dp)) {
                InfoRow(title = "Audio output", value = audioOutput)
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = palette.separator
                )
                InfoRow(title = "Background playback", value = "Notification, lock screen & background")
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = palette.separator
                )
                InfoRow(title = "Downloaded songs", value = downloads.size.toString())
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = palette.separator
                )
                InfoRow(title = "Storage used", value = formatBytes(totalBytes))
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = palette.separator
                )
                SettingsRootRow(
                    icon = Icons.Rounded.BatteryFull,
                    title = "Battery optimization",
                    summary = if (batteryUnrestricted) {
                        "Unrestricted · Android can leave Dhun running"
                    } else {
                        "Optimized · Android may pause background playback"
                    },
                    onClick = { openBatteryOptimizationSettings(context) }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "If playback stops while Dhun is not on screen, open battery settings and set Dhun to Unrestricted.",
                color = palette.textTertiary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
        }

        item {
            SettingsSectionTitle("DOWNLOADS")
            SettingsCard(contentPadding = PaddingValues(vertical = 2.dp)) {
                SettingsRootRow(
                    icon = Icons.Rounded.Download,
                    title = "Manage downloads",
                    summary = if (downloads.isEmpty()) {
                        "Nothing downloaded yet"
                    } else {
                        "${downloads.size} songs · ${formatBytes(totalBytes)} on this device"
                    },
                    onClick = onManageDownloads
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Downloads are stored on this device and play without a connection. Removing them frees the space shown above.",
                color = palette.textTertiary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
        }

        item {
            SettingsSectionTitle("LYRICS")
            SettingsCard(contentPadding = PaddingValues(vertical = 2.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(palette.accentFill.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = AMAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lyrics cache",
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (lyricsCount == 0) {
                                "No lyrics saved yet"
                            } else {
                                "$lyricsCount songs · ${formatBytes(lyricsBytes)} on this device"
                            },
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    TextButton(
                        enabled = lyricsCount > 0,
                        onClick = {
                            scope.launch {
                                LyricsRepository.clearCache()
                                val stats = withContext(Dispatchers.IO) {
                                    LyricsRepository.cacheStats()
                                }
                                lyricsCount = stats.first
                                lyricsBytes = stats.second
                                Toast.makeText(
                                    context,
                                    "Lyrics cache cleared",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    ) {
                        Text(
                            text = "Clear",
                            color = if (lyricsCount > 0) AMAccent else palette.textTertiary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Opened lyrics are cached on this device, so tracks you have already looked up work offline. Clearing frees the space shown above.",
                color = palette.textTertiary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

private fun openBatteryOptimizationSettings(context: Context) {
    val candidates = listOf(
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
    )
    for (intent in candidates) {
        try {
            context.startActivity(intent)
            return
        } catch (_: Exception) {
            // Some OEMs hide the battery-optimization list; try the app page.
        }
    }
    Toast.makeText(context, "Could not open battery settings", Toast.LENGTH_SHORT).show()
}

internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val megabytes = bytes / (1024.0 * 1024.0)
    return if (megabytes >= 1024.0) {
        String.format(Locale.US, "%.1f GB", megabytes / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", megabytes)
    }
}
