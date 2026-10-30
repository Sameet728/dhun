package com.sangeet.music.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sangeet.music.data.LibraryStore
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.download.DownloadStatus
import com.sangeet.music.download.NetworkMonitor
import com.sangeet.music.model.Song
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.player.QueueActionResult
import com.sangeet.music.player.QueueOrigin
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongOptionsMenuSheet(
    song: Song,
    onDismiss: () -> Unit,
    onSearchArtist: (String) -> Unit,
    onAddToAlbum: ((Song) -> Unit)? = null,
    removeFromAlbumId: String? = null,
    removeFromAlbumName: String? = null
) {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val favoriteIds by PlayerManager.favoriteSongIds.collectAsState()
    val addedIds by LibraryStore.addedSongIds.collectAsState()
    val downloadedIds by DownloadManager.downloadedIds.collectAsState()
    val downloadStates by DownloadManager.downloadStates.collectAsState()
    val isFav = favoriteIds.contains(song.id)
    val inLibrary = addedIds.contains(song.id)
    val isDownloaded = downloadedIds.contains(song.id)
    val downloadState = downloadStates[song.id]
    val downloadProgress = downloadState?.progress
    val downloadPercent = downloadProgress
        ?.takeIf { it >= 0f }
        ?.let { (it * 100).coerceIn(0f, 100f).toInt() }
    val sourceLabel = when {
        isDownloaded -> "Downloaded · Plays without internet"
        downloadState?.status == DownloadStatus.DOWNLOADING ->
            downloadPercent?.let { "Downloading · $it%" } ?: "Downloading…"
        downloadState?.status == DownloadStatus.QUEUED -> "Waiting to download"
        downloadState?.status == DownloadStatus.FAILED && downloadState.canAutoRetry ->
            "Waiting for an internet connection"
        downloadState?.status == DownloadStatus.FAILED -> "Download failed"
        else -> "Streams over the internet"
    }
    val sheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        contentColor = palette.textPrimary,
        scrimColor = Color.Black.copy(alpha = if (palette.isDark) 0.34f else 0.18f),
        tonalElevation = 0.dp,
        shape = sheetShape,
        dragHandle = {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .appGlass(
                    shape = sheetShape,
                    isDark = palette.isDark,
                    tone = GlassTone.UltraThick,
                    tint = palette.surface.copy(alpha = 0.08f),
                    elevation = 0.dp
                )
                .padding(bottom = 24.dp)
        ) {
            GlassDragHandle(modifier = Modifier.align(Alignment.CenterHorizontally))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = DownloadManager.artworkModel(song),
                    contentDescription = null,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .liquidGlassOverlay(RoundedCornerShape(10.dp), palette.isDark, gloss = 0.18f),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = song.artist,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = sourceLabel,
                        color = if (isDownloaded) AMAccent else palette.textTertiary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                GlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close song options",
                    onClick = onDismiss,
                    size = 40.dp,
                    iconSize = 18.dp,
                    tint = palette.textSecondary,
                    tone = GlassTone.UltraThin,
                    elevation = 0.dp
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                thickness = 0.5.dp,
                color = palette.separator
            )

            MenuActionItem(
                icon = Icons.Rounded.PlayArrow,
                title = "Play Now",
                tint = AMAccent,
                onClick = {
                    PlayerManager.playNow(song)
                    Toast.makeText(context, "Playing now", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            )

            MenuActionItem(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                title = "Play Next",
                onClick = {
                    val message = when (PlayerManager.playNextSong(song)) {
                        QueueActionResult.MOVED -> "Moved to play next"
                        QueueActionResult.ADDED -> "Will play next"
                        QueueActionResult.STARTED_PLAYBACK -> "Playing now"
                        QueueActionResult.ALREADY_IN_QUEUE -> "Already playing"
                    }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            )

            MenuActionItem(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                title = "Add to Queue",
                onClick = {
                    val message = when (PlayerManager.addToQueue(song)) {
                        QueueActionResult.ADDED -> "Added to queue"
                        QueueActionResult.STARTED_PLAYBACK -> "Playing now"
                        QueueActionResult.ALREADY_IN_QUEUE -> "Already in queue"
                        QueueActionResult.MOVED -> "Moved in queue"
                    }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            )

            MenuActionItem(
                icon = if (inLibrary) Icons.Rounded.CheckCircle else Icons.Rounded.LibraryMusic,
                title = if (inLibrary) "Remove from Library" else "Add to Library",
                tint = if (inLibrary) AMAccent else null,
                subtitle = if (inLibrary) {
                    "Kept in Library › Songs · tap to take it out"
                } else {
                    "Keeps this song in Library › Songs"
                },
                onClick = {
                    val added = LibraryStore.toggleLibrary(song)
                    Toast.makeText(
                        context,
                        if (added) "Added to your library" else "Removed from your library",
                        Toast.LENGTH_SHORT
                    ).show()
                    onDismiss()
                }
            )

            if (onAddToAlbum != null) {
                MenuActionItem(
                    icon = Icons.Rounded.LibraryAdd,
                    title = "Add to album",
                    subtitle = "Collect this song in one of your albums",
                    onClick = {
                        onAddToAlbum(song)
                        onDismiss()
                    }
                )
            }

            if (removeFromAlbumId != null) {
                MenuActionItem(
                    icon = Icons.Rounded.RemoveCircleOutline,
                    title = removeFromAlbumName?.let { "Remove from \"$it\"" } ?: "Remove from album",
                    subtitle = "The song stays in your library",
                    onClick = {
                        LibraryStore.removeSong(removeFromAlbumId, song.id)
                        Toast.makeText(context, "Removed from album", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                )
            }

            when {
                isDownloaded -> MenuActionItem(
                    icon = Icons.Rounded.DownloadDone,
                    title = "Remove Download",
                    tint = AMAccent,
                    subtitle = "Frees this song from device storage",
                    onClick = {
                        DownloadManager.removeDownload(song.id)
                        Toast.makeText(context, "Download removed", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                )
                downloadState?.status == DownloadStatus.QUEUED ||
                    downloadState?.status == DownloadStatus.DOWNLOADING -> MenuActionItem(
                    icon = Icons.Rounded.Download,
                    title = sourceLabel,
                    tint = AMAccent,
                    subtitle = "Tap to cancel",
                    progress = downloadProgress,
                    onClick = {
                        DownloadManager.cancelDownload(song.id)
                        Toast.makeText(context, "Download cancelled", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                )
                downloadState?.status == DownloadStatus.FAILED -> MenuActionItem(
                    icon = Icons.Rounded.Refresh,
                    title = "Retry Download",
                    tint = AMAccent,
                    subtitle = downloadState.message ?: "Download failed",
                    onClick = {
                        DownloadManager.enqueue(song)
                        Toast.makeText(context, "Retrying download", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                )
                else -> MenuActionItem(
                    icon = Icons.Rounded.DownloadForOffline,
                    title = "Download for Offline",
                    tint = AMAccent,
                    subtitle = "Stored on this device · plays without internet",
                    onClick = {
                        DownloadManager.enqueue(song)
                        val message = if (NetworkMonitor.isOnlineNow()) {
                            "Download started"
                        } else {
                            "Queued · will download when you're back online"
                        }
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                )
            }

            MenuActionItem(
                icon = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                title = if (isFav) "Remove from Favorites" else "Add to Favorites",
                tint = if (isFav) AMAccent else null,
                onClick = {
                    PlayerManager.toggleFavorite(song)
                    val msg = if (!isFav) "Added to Favorite Songs" else "Removed from Favorites"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            )

            MenuActionItem(
                icon = Icons.Rounded.Radio,
                title = "Start a similar-songs mix",
                onClick = {
                    // Play the tapped song at once and let the radio queue fill
                    // Up Next from it, instead of blocking start on a lookup.
                    PlayerManager.playSong(song, listOf(song), QueueOrigin.RADIO)
                    Toast.makeText(context, "Radio started from ${song.title}", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            )

            MenuActionItem(
                icon = Icons.Rounded.Person,
                title = "View Artist (${song.artist.split(",").firstOrNull() ?: song.artist})",
                onClick = {
                    val cleanArtist = song.artist.split(",").firstOrNull()?.trim() ?: song.artist
                    onSearchArtist(cleanArtist)
                    onDismiss()
                }
            )

            MenuActionItem(
                icon = Icons.Rounded.Share,
                title = "Share Song",
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, song.title)
                        putExtra(Intent.EXTRA_TEXT, "Listening to \"${song.title}\" by ${song.artist} on Dhun")
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share song via"))
                    onDismiss()
                }
            )
        }
    }
}

@Composable
private fun MenuActionItem(
    icon: ImageVector,
    title: String,
    tint: Color? = null,
    subtitle: String? = null,
    progress: Float? = null,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val contentColor = tint ?: palette.textPrimary
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.985f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .heightIn(min = 50.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .appGlass(
                    shape = CircleShape,
                    isDark = palette.isDark,
                    tone = GlassTone.Thin,
                    tint = contentColor.copy(alpha = 0.10f),
                    elevation = 0.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp)
        ) {
            Text(
                text = title,
                color = contentColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = contentColor.copy(alpha = 0.58f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (progress != null) {
                Spacer(modifier = Modifier.height(6.dp))
                val barModifier = Modifier
                    .width(132.dp)
                    .height(2.5.dp)
                    .clip(CircleShape)
                if (progress >= 0f) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = barModifier,
                        color = AMAccent,
                        trackColor = palette.surfaceVariant
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = barModifier,
                        color = AMAccent,
                        trackColor = palette.surfaceVariant
                    )
                }
            }
        }
    }
}
