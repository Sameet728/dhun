package com.sangeet.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.DhunLinks
import com.sangeet.music.R
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.ui.Screen
import com.sangeet.music.ui.settings.SettingsPage
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors

// ──────────────────────────────────────────────────────────────────────────────
// Sidebar navigation drawer
// ──────────────────────────────────────────────────────────────────────────────
@Composable
fun AMNavDrawerContent(
    currentScreen: Screen,
    onNavigate: (Screen) -> Unit,
    onOpenLikedSongs: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: (SettingsPage) -> Unit,
    onCloseDrawer: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val uriHandler = LocalUriHandler.current
    val favoriteSongs by PlayerManager.favoriteSongs.collectAsState()
    val downloads by DownloadManager.downloads.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(310.dp)
            .appGlass(
                shape = RoundedCornerShape(topEnd = 30.dp, bottomEnd = 30.dp),
                isDark = palette.isDark,
                tone = GlassTone.UltraThick,
                tint = palette.accentFill.copy(alpha = 0.05f),
                elevation = 18.dp
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    onCloseDrawer()
                    onOpenSettings(SettingsPage.ROOT)
                }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.ic_dhun_logo),
                contentDescription = "Dhun",
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = "Dhun",
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Your music, in motion",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            thickness = 0.5.dp,
            color = palette.separator
        )

        Text(
            text = "DHUN",
            color = palette.textTertiary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )

        DrawerItem(
            icon = Icons.Rounded.Headphones,
            label = "Library",
            isSelected = currentScreen == Screen.LIBRARY
        ) {
            onNavigate(Screen.LIBRARY)
            onCloseDrawer()
        }
        DrawerItem(
            icon = Icons.Rounded.Album,
            label = "Albums & Charts",
            isSelected = currentScreen == Screen.ALBUMS
        ) {
            onNavigate(Screen.ALBUMS)
            onCloseDrawer()
        }
        DrawerItem(
            icon = Icons.Rounded.Favorite,
            label = "Liked Songs",
            badge = favoriteSongs.size.toString().takeIf { favoriteSongs.isNotEmpty() }
        ) {
            onOpenLikedSongs()
            onCloseDrawer()
        }
        DrawerItem(
            icon = Icons.Rounded.Download,
            label = "Downloads",
            badge = downloads.size.toString().takeIf { downloads.isNotEmpty() }
        ) {
            onOpenDownloads()
            onCloseDrawer()
        }
        DrawerItem(icon = Icons.Rounded.Timer, label = "Sleep timer") {
            onCloseDrawer()
            onOpenSettings(SettingsPage.MUSIC)
        }
        DrawerItem(icon = Icons.Rounded.Settings, label = "Settings") {
            onCloseDrawer()
            onOpenSettings(SettingsPage.ROOT)
        }
        DrawerItem(icon = Icons.Rounded.Info, label = "About") {
            onCloseDrawer()
            onOpenSettings(SettingsPage.ABOUT)
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                text = "Dhun · 1.0.0",
                color = palette.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "No account needed · data stays on this device",
                color = palette.textTertiary,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Made by Sameet Pisal",
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .clickable { openExternal(uriHandler, DhunLinks.WEBSITE) }
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                CreditLink(
                    label = "sameetpisal.online",
                    onClick = { openExternal(uriHandler, DhunLinks.WEBSITE) }
                )
                Text(
                    text = "·",
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
                CreditLink(
                    label = "GitHub",
                    onClick = { openExternal(uriHandler, DhunLinks.GITHUB) }
                )
            }
        }
    }
}

@Composable
private fun CreditLink(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Text(
        text = label,
        color = AMAccent,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

/**
 * A credit is not worth a crash: a device with no browser for this link simply
 * does nothing.
 */
private fun openExternal(uriHandler: androidx.compose.ui.platform.UriHandler, url: String) {
    runCatching { uriHandler.openUri(url) }
}

@Composable
private fun DrawerItem(
    icon: ImageVector,
    label: String,
    badge: String? = null,
    isSelected: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val shape = RoundedCornerShape(14.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.975f)
    val fill by animateColorAsState(
        targetValue = if (isSelected) AMAccent.copy(alpha = 0.18f) else Color.Transparent,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "drawerItemFill"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(fill)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 0.7.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (palette.isDark) 0.34f else 0.85f),
                                AMAccent.copy(alpha = 0.20f)
                            )
                        ),
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isSelected) AMAccent else palette.textSecondary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            color = if (isSelected) AMAccent else palette.textPrimary,
            fontSize = 15.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (badge != null) {
            Box(
                modifier = Modifier
                    .appGlass(
                        shape = RoundedCornerShape(10.dp),
                        isDark = palette.isDark,
                        tone = GlassTone.UltraThin,
                        tint = AMAccent.copy(alpha = 0.10f),
                        elevation = 0.dp
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badge,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
