package com.sangeet.music.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.api.InnerTubeClient
import com.sangeet.music.data.LibraryStore
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.image.rememberArtworkPalette
import com.sangeet.music.model.Song
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.player.QueueOrigin
import com.sangeet.music.ui.components.AlbumCoverArtwork
import com.sangeet.music.ui.components.AlbumDeleteDialog
import com.sangeet.music.ui.components.AlbumNameDialog
import com.sangeet.music.ui.components.AMSongRow
import com.sangeet.music.ui.components.GlassIconButton
import com.sangeet.music.ui.components.GlassTone
import com.sangeet.music.ui.components.SongPickerSheet
import com.sangeet.music.ui.components.appGlass
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors

/** Tracks asked for when an album is opened straight from the catalogue. */
private const val CATALOGUE_TRACK_LIMIT = 100

@Composable
fun AlbumDetailScreen(
    albumId: String,
    onBack: () -> Unit,
    onExpandPlayer: () -> Unit,
    onOptionsClick: (Song) -> Unit
) {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val isLiked = LibraryStore.isLikedAlbum(albumId)
    val albums by LibraryStore.albums.collectAsState()
    val catalog by LibraryStore.catalog.collectAsState()
    val favoriteSongs by PlayerManager.favoriteSongs.collectAsState()
    val favoriteIds by PlayerManager.favoriteSongIds.collectAsState()
    val downloadedIds by DownloadManager.downloadedIds.collectAsState()
    val currentSong by PlayerManager.currentSong.collectAsState()
    val isPlaying by PlayerManager.isPlaying.collectAsState()

    val manualAlbum = albums.firstOrNull { it.id == albumId }
    // An album opened from search is not stored on this device, so its own
    // catalogue page answers for it: the header the source prints and the real
    // tracks filed under it.
    val isCatalogue = !isLiked && manualAlbum == null
    var catalogue by remember { mutableStateOf<InnerTubeClient.AlbumPage?>(null) }
    var catalogueFailed by remember { mutableStateOf(false) }
    var savedAlbumId by remember(albumId) { mutableStateOf<String?>(null) }

    LaunchedEffect(albumId, isCatalogue) {
        if (!isCatalogue) return@LaunchedEffect
        catalogue = null
        catalogueFailed = false
        val page = InnerTubeClient.albumPage(albumId, limit = CATALOGUE_TRACK_LIMIT)
        catalogue = page
        catalogueFailed = page == null || page.tracks.isEmpty()
    }

    val songs = remember(isLiked, manualAlbum, favoriteSongs, catalog, catalogue) {
        when {
            isLiked -> favoriteSongs
            manualAlbum != null -> manualAlbum.songIds.mapNotNull { catalog[it] }
            else -> catalogue?.tracks.orEmpty()
        }
    }
    val albumName = when {
        isLiked -> "Liked Songs"
        manualAlbum != null -> manualAlbum.name
        else -> catalogue?.album?.title?.takeIf { it.isNotBlank() } ?: "Album"
    }
    val coverSong = songs.firstOrNull()
    val artPalette = rememberArtworkPalette(coverSong, palette.isDark)
    val artworks = remember(songs, catalogue) {
        songs.take(4)
            .map { DownloadManager.artworkModel(it) }
            .ifEmpty { listOfNotNull(catalogue?.album?.thumbnailUrl?.takeIf { it.isNotBlank() }) }
    }

    var menuOpen by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    fun startPlayback(queue: List<Song>, startAt: Song? = null) {
        if (queue.isEmpty()) return
        PlayerManager.playSong(startAt ?: queue.first(), queue, QueueOrigin.ALBUM)
        onBack()
        onExpandPlayer()
    }

    fun saveToLibrary() {
        if (savedAlbumId != null || songs.isEmpty()) return
        val created = LibraryStore.createAlbum(albumName)
        if (created == null) {
            Toast.makeText(context, "That name is too short to save.", Toast.LENGTH_SHORT).show()
            return
        }
        val added = LibraryStore.addSongs(created.id, songs)
        savedAlbumId = created.id
        Toast.makeText(
            context,
            if (added > 0) "Saved to your library · $added songs" else "Saved to your library",
            Toast.LENGTH_SHORT
        ).show()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(artPalette.top, artPalette.mid, palette.background)
                )
            )
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 48.dp)
        ) {
            item(key = "albumTopBar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack,
                        size = 44.dp,
                        iconSize = 20.dp,
                        tint = palette.textPrimary,
                        tone = GlassTone.UltraThin,
                        elevation = 0.dp
                    )
                    Text(
                        text = if (isLiked) "LIKED SONGS" else "ALBUM",
                        modifier = Modifier.weight(1f),
                        color = palette.textTertiary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (manualAlbum != null) {
                        Box {
                            GlassIconButton(
                                icon = Icons.Rounded.MoreVert,
                                contentDescription = "Album options",
                                onClick = { menuOpen = true },
                                size = 44.dp,
                                iconSize = 20.dp,
                                tint = palette.textPrimary,
                                tone = GlassTone.UltraThin,
                                elevation = 0.dp
                            )
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Rename album",
                                            color = palette.textPrimary,
                                            fontSize = 14.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = null,
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        showRename = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Delete album",
                                            color = AMAccent,
                                            fontSize = 14.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = AMAccent,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        showDelete = true
                                    }
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.width(44.dp))
                    }
                }
            }

            item(key = "albumHero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AlbumCoverArtwork(
                        artworks = artworks,
                        isLiked = isLiked,
                        modifier = Modifier
                            .size(214.dp)
                            .shadow(20.dp, RoundedCornerShape(24.dp), clip = false),
                        cornerRadius = 24.dp
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = albumName,
                        color = palette.textPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    val meta = catalogue?.album
                    Text(
                        text = when {
                            songs.isEmpty() && isLiked -> "Songs you heart will appear here"
                            isCatalogue && meta == null && !catalogueFailed ->
                                "Loading from the catalogue…"
                            isCatalogue && catalogueFailed ->
                                "The catalogue did not answer for this album. Check your connection."
                            songs.isEmpty() -> "Empty album"
                            isCatalogue && songs.size == 1 -> "1 song · live from the catalogue"
                            isCatalogue -> "${songs.size} songs · live from the catalogue"
                            songs.size == 1 -> "1 song · stored on this device"
                            else -> "${songs.size} songs · stored on this device"
                        },
                        color = palette.textSecondary,
                        fontSize = 13.sp
                    )
                    val byline = listOfNotNull(
                        meta?.artist?.takeIf { it.isNotBlank() },
                        meta?.kind?.takeIf { it.isNotBlank() },
                        meta?.year?.takeIf { it > 0 }?.toString()
                    ).joinToString(" · ")
                    if (byline.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = byline,
                            color = palette.textTertiary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 28.dp)
                        )
                    }
                }
            }

            item(key = "albumActions") {
                val hasSongs = songs.isNotEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(
                                if (hasSongs) {
                                    Brush.horizontalGradient(palette.accentGradient)
                                } else {
                                    Brush.horizontalGradient(
                                        listOf(palette.surfaceVariant, palette.surfaceVariant)
                                    )
                                }
                            )
                            .clickable(enabled = hasSongs) { startPlayback(songs) }
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = if (hasSongs) Color.White else palette.textTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Play",
                            color = if (hasSongs) Color.White else palette.textTertiary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .appGlass(
                                shape = CircleShape,
                                isDark = palette.isDark,
                                tone = GlassTone.Thin,
                                tint = palette.surface.copy(alpha = 0.05f),
                                elevation = 0.dp
                            )
                            .clickable(enabled = hasSongs) {
                                startPlayback(songs.shuffled())
                            }
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = if (hasSongs) palette.textPrimary else palette.textTertiary,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Shuffle",
                            color = if (hasSongs) palette.textPrimary else palette.textTertiary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (manualAlbum != null && !isLiked) {
                        GlassIconButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "Add songs to this album",
                            onClick = { showPicker = true },
                            size = 48.dp,
                            iconSize = 22.dp,
                            tint = AMAccent,
                            tone = GlassTone.Thin,
                            elevation = 0.dp
                        )
                    } else if (isCatalogue) {
                        val saved = savedAlbumId != null
                        GlassIconButton(
                            icon = if (saved) Icons.Rounded.Check else Icons.Rounded.BookmarkAdd,
                            contentDescription = if (saved) {
                                "Saved to your library"
                            } else {
                                "Save this album to your library"
                            },
                            onClick = { saveToLibrary() },
                            size = 48.dp,
                            iconSize = 22.dp,
                            tint = when {
                                saved -> palette.textTertiary
                                hasSongs -> AMAccent
                                else -> palette.textTertiary.copy(alpha = 0.5f)
                            },
                            tone = GlassTone.Thin,
                            elevation = 0.dp
                        )
                    }
                }
            }

            if (songs.isEmpty()) {
                item(key = "albumEmpty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = when {
                                isLiked -> {
                                    "Tap the heart on any song and it lands here, ready to play as one collection."
                                }
                                isCatalogue && !catalogueFailed -> {
                                    "Fetching this album from the catalogue…"
                                }
                                isCatalogue -> {
                                    "The catalogue has no tracks for this album right now. Check your connection and open it again."
                                }
                                else -> {
                                    "This album has no songs yet. Add favorites, downloads or recent tracks."
                                }
                            },
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center
                        )
                        if (!isLiked && !isCatalogue) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .appGlass(
                                        shape = CircleShape,
                                        isDark = palette.isDark,
                                        tone = GlassTone.Thin,
                                        tint = AMAccent.copy(alpha = 0.10f),
                                        elevation = 0.dp
                                    )
                                    .clickable { showPicker = true }
                                    .padding(horizontal = 18.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = AMAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Add songs",
                                    color = AMAccent,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "albumSongHeader") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isLiked) "Liked songs" else "Track list",
                            color = palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isCatalogue) {
                            Text(
                                text = "Tap ⋯ to remove",
                                color = palette.textTertiary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                itemsIndexed(songs, key = { _, song -> "albumSong_${song.id}" }) { _, song ->
                    AMSongRow(
                        song = song,
                        isCurrentSong = currentSong?.id == song.id,
                        isPlaying = isPlaying,
                        isFavorite = favoriteIds.contains(song.id),
                        isDownloaded = downloadedIds.contains(song.id),
                        onPlay = { startPlayback(songs, startAt = song) },
                        onFavoriteToggle = { PlayerManager.toggleFavorite(song) },
                        onOptionsClick = { onOptionsClick(song) }
                    )
                }

                item(key = "albumFooterNote") {
                    Text(
                        text = when {
                            isLiked -> "Liked songs are saved only on this device."
                            isCatalogue && savedAlbumId == null ->
                                "This album comes from the live catalogue each time you open it. Save it to keep the tracks on this device."
                            isCatalogue ->
                                "Saved to your library. The track list still comes from the live catalogue."
                            else ->
                                "Albums are local collections. Removing a song from an album never deletes it from your library."
                        },
                        color = palette.textTertiary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                    )
                }
            }
        }
    }

    if (showPicker && manualAlbum != null) {
        SongPickerSheet(
            albumId = manualAlbum.id,
            albumName = manualAlbum.name,
            existingIds = manualAlbum.songIds.toSet(),
            onDismiss = { showPicker = false }
        )
    }

    if (showRename && manualAlbum != null) {
        AlbumNameDialog(
            title = "Rename album",
            confirmLabel = "Save",
            initialName = manualAlbum.name,
            onDismiss = { showRename = false },
            onConfirm = { name ->
                if (LibraryStore.renameAlbum(manualAlbum.id, name)) {
                    Toast.makeText(context, "Album renamed", Toast.LENGTH_SHORT).show()
                }
                showRename = false
            }
        )
    }

    if (showDelete && manualAlbum != null) {
        AlbumDeleteDialog(
            albumName = manualAlbum.name,
            onDismiss = { showDelete = false },
            onConfirm = {
                LibraryStore.deleteAlbum(manualAlbum.id)
                Toast.makeText(context, "Album deleted", Toast.LENGTH_SHORT).show()
                showDelete = false
                onBack()
            }
        )
    }
}
