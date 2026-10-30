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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.sangeet.music.collection.ChartCollection
import com.sangeet.music.collection.CollectionEngine
import com.sangeet.music.data.LibraryStore
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.download.NetworkMonitor
import com.sangeet.music.image.rememberArtworkPalette
import com.sangeet.music.model.Song
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.player.QueueOrigin
import com.sangeet.music.ui.components.AMSongRow
import com.sangeet.music.ui.components.AlbumCoverArtwork
import com.sangeet.music.ui.components.GlassIconButton
import com.sangeet.music.ui.components.GlassTone
import com.sangeet.music.ui.components.appGlass
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors
import kotlinx.coroutines.launch

@Composable
fun CollectionDetailScreen(
    collection: ChartCollection,
    onBack: () -> Unit,
    onExpandPlayer: () -> Unit,
    onOptionsClick: (Song) -> Unit
) {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val state by CollectionEngine.observe(collection.id).collectAsState()
    val songs = state.tracks

    val favoriteIds by PlayerManager.favoriteSongIds.collectAsState()
    val downloadedIds by DownloadManager.downloadedIds.collectAsState()
    val addedIds by LibraryStore.addedSongIds.collectAsState()
    val currentSong by PlayerManager.currentSong.collectAsState()
    val isPlaying by PlayerManager.isPlaying.collectAsState()

    var isPreparing by remember(collection.id) { mutableStateOf(false) }

    val coverSong = songs.firstOrNull()
    val libraryCount = songs.count { it.id in addedIds }
    val artPalette = rememberArtworkPalette(coverSong, palette.isDark)
    val artworks = remember(songs) { songs.take(4).map { DownloadManager.artworkModel(it) } }

    LaunchedEffect(collection.id) {
        CollectionEngine.load(collection)
    }

    fun startPlayback(queue: List<Song>, startAt: Song? = null) {
        if (queue.isEmpty()) return
        PlayerManager.playSong(startAt ?: queue.first(), queue, QueueOrigin.PLAYLIST)
        onBack()
        onExpandPlayer()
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
            item(key = "collectionTopBar") {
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
                        text = collection.group.label.uppercase(),
                        modifier = Modifier.weight(1f),
                        color = palette.textTertiary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    GlassIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Reload this collection",
                        onClick = {
                            scope.launch { CollectionEngine.refresh(collection) }
                        },
                        size = 44.dp,
                        iconSize = 20.dp,
                        tint = palette.textPrimary,
                        tone = GlassTone.UltraThin,
                        elevation = 0.dp
                    )
                }
            }

            item(key = "collectionHero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AlbumCoverArtwork(
                        artworks = artworks,
                        isLiked = false,
                        modifier = Modifier
                            .size(214.dp)
                            .shadow(20.dp, RoundedCornerShape(24.dp), clip = false),
                        cornerRadius = 24.dp
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = collection.title,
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
                    Text(
                        text = collection.subtitle,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 36.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.6.dp,
                                color = AMAccent
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                        }
                        Text(
                            text = when {
                                songs.isEmpty() && state.isLoading -> "Picking up live results…"
                                songs.isEmpty() && state.unavailable -> "Needs a connection"
                                songs.isEmpty() && state.sourceEmpty ->
                                    "The source handed back nothing — pull to refresh"
                                songs.isEmpty() -> "Nothing loaded yet"
                                else -> "${songs.size} tracks · pulled live" +
                                    if (state.isLoading) " · loading" else ""
                            },
                            color = palette.textTertiary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            item(key = "collectionActions") {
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
                            .clickable(enabled = hasSongs && !isPreparing) {
                                isPreparing = true
                                scope.launch {
                                    CollectionEngine.load(collection)
                                    val queue = CollectionEngine.snapshot(collection.id).tracks
                                    isPreparing = false
                                    if (queue.isNotEmpty()) {
                                        startPlayback(queue)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Dhun couldn't load this collection just now",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isPreparing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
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

                    if (hasSongs) {
                        GlassIconButton(
                            icon = Icons.Rounded.LibraryMusic,
                            contentDescription = "Add every loaded track in this collection to your library",
                            onClick = {
                                val added = LibraryStore.addToLibrary(songs)
                                Toast.makeText(
                                    context,
                                    if (added > 0) "$added added to your library"
                                    else "These tracks are already in your library",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            size = 48.dp,
                            iconSize = 22.dp,
                            tint = if (libraryCount > 0) AMAccent else palette.textSecondary,
                            tone = GlassTone.Thin,
                            elevation = 0.dp
                        )
                        GlassIconButton(
                            icon = Icons.Rounded.Download,
                            contentDescription = "Download every loaded track in this collection",
                            onClick = {
                                val queued = DownloadManager.enqueueAll(songs)
                                Toast.makeText(
                                    context,
                                    if (queued > 0) "$queued added to downloads"
                                    else "These tracks are already queued or saved",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            size = 48.dp,
                            iconSize = 22.dp,
                            tint = AMAccent,
                            tone = GlassTone.Thin,
                            elevation = 0.dp
                        )
                    }
                }
            }

            if (songs.isEmpty()) {
                item(key = "collectionEmpty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = when {
                                state.isLoading ->
                                    "Fetching this collection from YouTube Music search. " +
                                        "Give it a couple of seconds."
                                !NetworkMonitor.isOnlineNow() ->
                                    "You're offline. Charts are filled from live search, so connect " +
                                        "and pull to refresh."
                                else ->
                                    "Nothing came back for this collection. Pull it again with the " +
                                        "refresh button up top."
                            },
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center
                        )
                        if (!state.isLoading) {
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
                                    .clickable {
                                        scope.launch { CollectionEngine.refresh(collection) }
                                    }
                                    .padding(horizontal = 18.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = AMAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Try again",
                                    color = AMAccent,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "collectionSongHeader") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = collection.title,
                            color = palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${songs.size} tracks",
                            color = palette.textTertiary,
                            fontSize = 11.sp
                        )
                    }
                }

                itemsIndexed(songs, key = { _, song -> "collectionSong_${song.id}" }) { index, song ->
                    AMSongRow(
                        song = song,
                        isCurrentSong = currentSong?.id == song.id,
                        isPlaying = isPlaying,
                        isFavorite = favoriteIds.contains(song.id),
                        isDownloaded = downloadedIds.contains(song.id),
                        index = index + 1,
                        onPlay = { startPlayback(songs, startAt = song) },
                        onFavoriteToggle = { PlayerManager.toggleFavorite(song) },
                        onOptionsClick = { onOptionsClick(song) }
                    )
                }
            }

            item(key = "collectionFooterNote") {
                Text(
                    text = "This is an editorial collection built from live search results, " +
                        "not an official chart. Counts can shift every time Dhun refreshes it.",
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                )
            }
        }
    }
}
