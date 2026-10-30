package com.sangeet.music.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.data.AppSettingsStore
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.ui.components.GlassIconButton
import com.sangeet.music.ui.components.GlassTone
import com.sangeet.music.ui.components.appGlass
import com.sangeet.music.ui.components.rememberReducedMotion
import com.sangeet.music.ui.theme.AppThemeMode
import com.sangeet.music.ui.theme.LocalSangeetColors
import com.sangeet.music.ui.theme.ThemeManager

enum class SettingsPage { ROOT, APPEARANCE, MUSIC, PLAYBACK, ABOUT }

@Composable
fun AMSettingsSheet(
    initialPage: SettingsPage = SettingsPage.ROOT,
    onDismiss: () -> Unit,
    onManageDownloads: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val reducedMotion = rememberReducedMotion()
    var page by remember { mutableStateOf(initialPage) }

    BackHandler {
        if (page != SettingsPage.ROOT) page = SettingsPage.ROOT else onDismiss()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .appGlass(
                shape = RectangleShape,
                isDark = palette.isDark,
                tone = GlassTone.UltraThick,
                tint = palette.accentFill.copy(alpha = 0.07f),
                elevation = 0.dp
            )
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.accentFill.copy(alpha = if (palette.isDark) 0.26f else 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.12f, 0f),
                        radius = size.width * 0.9f
                    ),
                    radius = size.width * 0.9f,
                    center = Offset(size.width * 0.12f, 0f)
                )
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (palette.isDark) 0.30f else 0.85f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(0f, 0.5.dp.toPx()),
                    end = Offset(size.width, 0.5.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (page != SettingsPage.ROOT) {
                GlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = { page = SettingsPage.ROOT },
                    size = 44.dp,
                    iconSize = 20.dp,
                    tint = palette.textPrimary
                )
                Spacer(modifier = Modifier.width(12.dp))
            }
            Text(
                text = if (page == SettingsPage.ROOT) "Settings" else page.title(),
                color = palette.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                modifier = Modifier.weight(1f)
            )
            GlassIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Close settings",
                onClick = onDismiss,
                size = 44.dp,
                iconSize = 20.dp,
                tint = palette.textPrimary
            )
        }

        AnimatedContent(
            targetState = page,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 14 }) togetherWith
                        (fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { -it / 14 })
                }
            },
            label = "settingsPage"
        ) { current ->
            when (current) {
                SettingsPage.ROOT -> SettingsRootPage(onOpen = { page = it })
                SettingsPage.APPEARANCE -> SettingsAppearancePage()
                SettingsPage.MUSIC -> SettingsMusicPage()
                SettingsPage.PLAYBACK -> SettingsPlaybackStoragePage(
                    onManageDownloads = {
                        onManageDownloads()
                    }
                )
                SettingsPage.ABOUT -> SettingsAboutPage()
            }
        }
    }
}

@Composable
private fun SettingsRootPage(onOpen: (SettingsPage) -> Unit) {
    val palette = LocalSangeetColors.current
    val themeMode by ThemeManager.themeMode.collectAsState()
    val accent by ThemeManager.accent.collectAsState()
    val glassEffects by AppSettingsStore.glassEffects.collectAsState()
    val quality by AppSettingsStore.audioQuality.collectAsState()
    val sleepTimerMinutes by PlayerManager.sleepTimerMinutes.collectAsState()
    val downloads by DownloadManager.downloads.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)
    ) {
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(com.sangeet.music.R.drawable.ic_dhun_logo),
                        contentDescription = "Dhun",
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Dhun",
                            color = palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Your music, in motion",
                            color = palette.textSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "On-device · no account",
                            color = palette.textTertiary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            SettingsSectionTitle("SETTINGS")
            SettingsCard(contentPadding = PaddingValues(vertical = 2.dp)) {
                SettingsRootRow(
                    icon = Icons.Rounded.Palette,
                    title = "Appearance",
                    summary = buildString {
                        append(themeMode.label())
                        append(" · ")
                        append(accent.label)
                        if (!glassEffects) append(" · Glass off")
                    },
                    onClick = { onOpen(SettingsPage.APPEARANCE) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = palette.separator
                )
                SettingsRootRow(
                    icon = Icons.Rounded.LibraryMusic,
                    title = "Music",
                    summary = buildString {
                        append(quality.label)
                        append(" · ")
                        append(if (sleepTimerMinutes == 0) "Sleep off" else "Sleep ${sleepTimerMinutes} min")
                    },
                    onClick = { onOpen(SettingsPage.MUSIC) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = palette.separator
                )
                SettingsRootRow(
                    icon = Icons.Rounded.Headphones,
                    title = "Playback & Downloads",
                    summary = if (downloads.isEmpty()) {
                        "Audio output, background playback, storage"
                    } else {
                        "${downloads.size} downloaded · ${formatBytes(DownloadManager.totalBytes())}"
                    },
                    onClick = { onOpen(SettingsPage.PLAYBACK) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = palette.separator
                )
                SettingsRootRow(
                    icon = Icons.Rounded.Info,
                    title = "About",
                    summary = "Privacy, sources and credits",
                    onClick = { onOpen(SettingsPage.ABOUT) }
                )
            }
            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

private fun SettingsPage.title(): String = when (this) {
    SettingsPage.ROOT -> "Settings"
    SettingsPage.APPEARANCE -> "Appearance"
    SettingsPage.MUSIC -> "Music"
    SettingsPage.PLAYBACK -> "Playback & Downloads"
    SettingsPage.ABOUT -> "About"
}

private fun AppThemeMode.label(): String = when (this) {
    AppThemeMode.SYSTEM -> "System"
    AppThemeMode.LIGHT -> "Light"
    AppThemeMode.DARK -> "Dark"
}
