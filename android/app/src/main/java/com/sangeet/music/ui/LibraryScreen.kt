package com.sangeet.music.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.data.Album
import com.sangeet.music.data.LibraryStore
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.download.DownloadStatus
import com.sangeet.music.download.NetworkMonitor
import com.sangeet.music.model.Song
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.player.QueueOrigin
import com.sangeet.music.recommendation.RecommendationEngine
import com.sangeet.music.ui.components.AMSectionHeader
import com.sangeet.music.ui.components.AMSongRow
import com.sangeet.music.ui.components.AMTopBar
import com.sangeet.music.ui.components.AlbumCard
import com.sangeet.music.ui.components.AlbumNameDialog
import com.sangeet.music.ui.components.GlassBox
import com.sangeet.music.ui.components.GlassTone
import com.sangeet.music.ui.components.NavScrollState
import com.sangeet.music.ui.components.appGlass
import com.sangeet.music.ui.components.rememberGlassPressScale
import com.sangeet.music.ui.components.rememberNavScrollConnection
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors
import kotlinx.coroutines.launch
import java.util.Locale

enum class LibraryTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    DOWNLOADS("Downloads"),
    RECENT("Recent")
}

@Composable
fun LibraryScreen(
    onMenuClick: () -> Unit,
    onHomeClick: () -> Unit,
    onSearchClick: () -> Unit,
    onExpandPlayer: () -> Unit,
    onOptionsClick: ((Song) -> Unit)? = null,
    navScrollState: NavScrollState,
    selectedTab: LibraryTab,
    onTabSelected: (LibraryTab) -> Unit,
    onOpenAlbum: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val currentSong by PlayerManager.currentSong.collectAsState()
    val isPlaying by PlayerManager.isPlaying.collectAsState()
    val favoriteIds by PlayerManager.favoriteSongIds.collectAsState()
    val favoriteSongs by PlayerManager.favoriteSongs.collectAsState()
    val history by RecommendationEngine.recentHistory.collectAsState()
    val downloads by DownloadManager.downloads.collectAsState()
    val downloadedIds by DownloadManager.downloadedIds.collectAsState()
    val isOnline by NetworkMonitor.isOnline.collectAsState()
    val albums by LibraryStore.albums.collectAsState()
    val catalog by LibraryStore.catalog.collectAsState()
    val addedIds by LibraryStore.addedSongIds.collectAsState()

    val listState = rememberLazyListState()
    val navConnection = rememberNavScrollConnection(navScrollState) {
        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
    }
    val downloadedSongs = remember(downloads) { downloads.map { it.song } }
    val storedBytes = remember(downloads) { downloads.sumOf { it.bytes } }
    val recent = remember(history) { history.take(25) }
    val historySongs = remember(history) { history.map { it.song } }
    val manualAlbumSongs = remember(albums, catalog) {
        albums.flatMap { album -> album.songIds.mapNotNull { catalog[it] } }
            .distinctBy { it.id }
    }
    val addedSongs = remember(addedIds, catalog) {
        addedIds.mapNotNull { catalog[it] }
    }
    val allSongs = remember(addedSongs, favoriteSongs, downloadedSongs, manualAlbumSongs) {
        (addedSongs + favoriteSongs + downloadedSongs + manualAlbumSongs).distinctBy { it.id }
    }
    val likedArtworks = remember(favoriteSongs) {
        favoriteSongs.take(4).map { DownloadManager.artworkModel(it) }
    }
    var showCreateAlbum by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTab) {
        if (listState.firstVisibleItemIndex > 1) listState.scrollToItem(1)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(navConnection),
        contentPadding = PaddingValues(bottom = 190.dp)
    ) {
        item(key = "topbar") {
            AMTopBar(
                title = "Library",
                onMenuClick = onMenuClick,
                onHomeClick = onHomeClick,
                onSearchClick = onSearchClick,
                onTitleClick = { scope.launch { listState.animateScrollToItem(0) } }
            )
        }

        item(key = "libraryTabs") {
            LibraryTabBar(selected = selectedTab, onSelect = onTabSelected)
        }

        when (selectedTab) {
            LibraryTab.SONGS -> {
                if (favoriteSongs.isNotEmpty()) {
                    item(key = "favoritesDownloadCard") {
                        FavoritesDownloadCard(
                            favorites = favoriteSongs,
                            downloadedIds = downloadedIds
                        )
                    }
                }

                if (allSongs.isEmpty()) {
                    item(key = "songsEmpty") {
                        LibraryEmptyState(
                            icon = Icons.Rounded.FavoriteBorder,
                            title = "Your library starts with a heart",
                            body = "Add a song to your library, heart or download one, or create an album of your own.",
                            actionLabel = "Find music",
                            onAction = onSearchClick
                        )
                    }
                } else {
                    item(key = "songsHeader") {
                        AMSectionHeader(
                            title = "Songs · ${allSongs.size}",
                            action = "Play all",
                            onActionClick = {
                                PlayerManager.playSong(allSongs.first(), allSongs, QueueOrigin.LIBRARY)
                                onExpandPlayer()
                            }
                        )
                    }
                    itemsIndexed(allSongs, key = { _, song -> "song_${song.id}" }) { _, song ->
                        AMSongRow(
                            song = song,
                            isCurrentSong = currentSong?.id == song.id,
                            isPlaying = isPlaying,
                            isFavorite = favoriteIds.contains(song.id),
                            isDownloaded = downloadedIds.contains(song.id),
                            onPlay = {
                                PlayerManager.playSong(song, allSongs, QueueOrigin.LIBRARY)
                                onExpandPlayer()
                            },
                            onFavoriteToggle = { PlayerManager.toggleFavorite(song) },
                            onOptionsClick = { onOptionsClick?.invoke(song) }
                        )
                    }
                    item(key = "songsNote") {
                        LibraryNote("Songs you add to your library, favorites, downloads and album songs live together here.")
                    }
                }
            }

            LibraryTab.ALBUMS -> {
                item(key = "albumsHeader") {
                    AMSectionHeader(
                        title = "Your albums",
                        action = "New album",
                        onActionClick = { showCreateAlbum = true }
                    )
                }

                val cells = buildList<AlbumCell> {
                    add(AlbumCell.Liked)
                    albums.forEach { add(AlbumCell.Manual(it)) }
                    add(AlbumCell.Create)
                }
                cells.chunked(2).forEachIndexed { rowIndex, row ->
                    item(key = "albumGridRow_$rowIndex") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            row.forEach { cell ->
                                when (cell) {
                                    AlbumCell.Liked -> AlbumCard(
                                        name = "Liked Songs",
                                        count = favoriteSongs.size,
                                        artworks = likedArtworks,
                                        isLiked = true,
                                        onClick = { onOpenAlbum(LibraryStore.LIKED_ALBUM_ID) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    AlbumCell.Create -> CreateAlbumCard(
                                        modifier = Modifier.weight(1f),
                                        onClick = { showCreateAlbum = true }
                                    )
                                    is AlbumCell.Manual -> {
                                        val albumSongs = cell.album.songIds
                                            .take(4)
                                            .mapNotNull { catalog[it] }
                                        AlbumCard(
                                            name = cell.album.name,
                                            count = cell.album.songIds.count { catalog.containsKey(it) },
                                            artworks = albumSongs.map { DownloadManager.artworkModel(it) },
                                            isLiked = false,
                                            onClick = { onOpenAlbum(cell.album.id) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                item(key = "albumsNote") {
                    LibraryNote("Albums are collections on this device. Your favorites, downloads and history stay independent.")
                }
            }

            LibraryTab.DOWNLOADS -> {
                if (downloads.isEmpty()) {
                    item(key = "downloadsEmpty") {
                        LibraryEmptyState(
                            icon = Icons.Rounded.DownloadForOffline,
                            title = "No downloads yet",
                            body = "Download a song from its ⋯ menu and it plays here without internet.",
                            actionLabel = "Find music",
                            onAction = onSearchClick
                        )
                    }
                } else {
                    item(key = "downloadsHeader") {
                        AMSectionHeader(
                            title = "Downloads · ${downloads.size}",
                            action = "Play all",
                            onActionClick = {
                                PlayerManager.playSong(downloadedSongs.first(), downloadedSongs, QueueOrigin.LIBRARY)
                                onExpandPlayer()
                            }
                        )
                    }

                    if (!isOnline) {
                        item(key = "offlineNotice") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 4.dp)
                                    .appGlass(
                                        shape = CircleShape,
                                        isDark = palette.isDark,
                                        tone = GlassTone.UltraThin,
                                        tint = AMAccent.copy(alpha = 0.08f),
                                        elevation = 0.dp
                                    )
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = AMAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "You're offline — downloaded songs still play normally.",
                                    color = palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    items(downloads, key = { "download_${it.song.id}" }) { entry ->
                        AMSongRow(
                            song = entry.song,
                            isCurrentSong = currentSong?.id == entry.song.id,
                            isPlaying = isPlaying,
                            isFavorite = favoriteIds.contains(entry.song.id),
                            isDownloaded = true,
                            onPlay = {
                                PlayerManager.playSong(entry.song, downloadedSongs, QueueOrigin.LIBRARY)
                                onExpandPlayer()
                            },
                            onFavoriteToggle = { PlayerManager.toggleFavorite(entry.song) },
                            onOptionsClick = { onOptionsClick?.invoke(entry.song) }
                        )
                    }

                    item(key = "downloadsNote") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadDone,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${formatStorage(storedBytes)} stored in Dhun · plays without internet",
                                color = palette.textTertiary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            LibraryTab.RECENT -> {
                if (recent.isEmpty()) {
                    item(key = "recentEmpty") {
                        LibraryEmptyState(
                            icon = Icons.Rounded.History,
                            title = "Nothing played yet",
                            body = "Tracks you play appear here automatically, so you can pick up where you left off.",
                            actionLabel = "Find music",
                            onAction = onSearchClick
                        )
                    }
                } else {
                    item(key = "recentHeader") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recently played",
                                color = palette.textPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp
                            )
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .appGlass(
                                        shape = CircleShape,
                                        isDark = palette.isDark,
                                        tone = GlassTone.UltraThin,
                                        tint = AMAccent.copy(alpha = 0.08f),
                                        elevation = 0.dp
                                    )
                                    .clickable { RecommendationEngine.clearHistory() }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Clear",
                                    color = AMAccent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    items(recent, key = { "history_${it.song.id}" }) { item ->
                        AMSongRow(
                            song = item.song,
                            isCurrentSong = currentSong?.id == item.song.id,
                            isPlaying = isPlaying,
                            isFavorite = favoriteIds.contains(item.song.id),
                            isDownloaded = downloadedIds.contains(item.song.id),
                            onPlay = {
                                PlayerManager.playSong(item.song, historySongs, QueueOrigin.HISTORY)
                                onExpandPlayer()
                            },
                            onFavoriteToggle = { PlayerManager.toggleFavorite(item.song) },
                            onOptionsClick = { onOptionsClick?.invoke(item.song) }
                        )
                    }

                    item(key = "recentNote") {
                        LibraryNote("Play history is stored only on this device.")
                    }
                }
            }
        }
    }

    if (showCreateAlbum) {
        AlbumNameDialog(
            title = "New album",
            confirmLabel = "Create",
            onDismiss = { showCreateAlbum = false },
            onConfirm = { name ->
                val album = LibraryStore.createAlbum(name)
                showCreateAlbum = false
                if (album != null) {
                    Toast.makeText(context, "Created \"${album.name}\"", Toast.LENGTH_SHORT).show()
                    onOpenAlbum(album.id)
                }
            }
        )
    }
}

private sealed interface AlbumCell {
    data object Liked : AlbumCell
    data class Manual(val album: Album) : AlbumCell
    data object Create : AlbumCell
}

@Composable
private fun LibraryTabBar(
    selected: LibraryTab,
    onSelect: (LibraryTab) -> Unit
) {
    val palette = LocalSangeetColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .appGlass(
                shape = shape,
                isDark = palette.isDark,
                tone = GlassTone.Thin,
                tint = palette.surface.copy(alpha = 0.05f),
                elevation = 0.dp
            )
            .padding(4.dp)
    ) {
        LibraryTab.entries.forEach { tab ->
            val active = tab == selected
            val segmentShape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(segmentShape)
                    .background(if (active) AMAccent.copy(alpha = 0.16f) else Color.Transparent)
                    .then(
                        if (active) {
                            Modifier.border(
                                width = 0.7.dp,
                                color = AMAccent.copy(alpha = 0.35f),
                                shape = segmentShape
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onSelect(tab) }
                    .heightIn(min = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tab.label,
                    color = if (active) AMAccent else palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CreateAlbumCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.97f)
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .appGlass(
                    shape = RoundedCornerShape(18.dp),
                    isDark = palette.isDark,
                    tone = GlassTone.Thin,
                    tint = AMAccent.copy(alpha = 0.05f),
                    elevation = 0.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .appGlass(
                        shape = CircleShape,
                        isDark = palette.isDark,
                        tone = GlassTone.Thin,
                        tint = AMAccent.copy(alpha = 0.12f),
                        elevation = 0.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = AMAccent,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(9.dp))
        Text(
            text = "New album",
            color = palette.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Create a collection",
            color = palette.textSecondary,
            fontSize = 12.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun LibraryNote(text: String) {
    val palette = LocalSangeetColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            color = palette.textTertiary,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun LibraryEmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val palette = LocalSangeetColors.current
    GlassBox(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        cornerRadius = 26.dp,
        tone = GlassTone.Thin
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .appGlass(
                        shape = CircleShape,
                        isDark = palette.isDark,
                        tone = GlassTone.Thin,
                        tint = AMAccent.copy(alpha = 0.10f),
                        elevation = 0.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AMAccent,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = body,
                color = palette.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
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
                    .clickable(onClick = onAction)
                    .padding(horizontal = 18.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = actionLabel,
                    color = AMAccent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun FavoritesDownloadCard(
    favorites: List<Song>,
    downloadedIds: Set<String>
) {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val states by DownloadManager.downloadStates.collectAsState()
    val pending = favorites.count { !downloadedIds.contains(it.id) }
    val active = favorites.mapNotNull { states[it.id] }
        .filter { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING }
    val knownProgress = active.map { it.progress }.filter { it >= 0f }
    val overallPercent = if (knownProgress.isNotEmpty()) {
        (knownProgress.average() * 100).toInt().coerceIn(0, 100)
    } else {
        null
    }
    val allDownloaded = pending == 0
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.985f)

    val subtitle = when {
        allDownloaded -> "${favorites.size} song${if (favorites.size == 1) "" else "s"} saved on this device and ready offline."
        active.isNotEmpty() && overallPercent != null ->
            "Downloading ${active.size} of ${favorites.size} · $overallPercent%"
        active.isNotEmpty() -> "Downloading ${active.size} of ${favorites.size}…"
        else -> "$pending of ${favorites.size} not saved yet · tap to download for offline listening."
    }

    GlassBox(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !allDownloaded,
                onClick = {
                    val missing = favorites.filterNot { downloadedIds.contains(it.id) }
                    val added = DownloadManager.enqueueAll(missing)
                    val message = when {
                        added > 0 && NetworkMonitor.isOnlineNow() ->
                            "Downloading $added song${if (added == 1) "" else "s"}"
                        added > 0 ->
                            "Queued $added song${if (added == 1) "" else "s"} · downloads when online"
                        active.isNotEmpty() -> "Favorites are already downloading"
                        else -> "All favorites are downloaded"
                    }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            ),
        cornerRadius = 22.dp,
        tone = GlassTone.Thin,
        tint = if (allDownloaded) AMAccent.copy(alpha = 0.05f) else palette.surface.copy(alpha = 0.04f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .appGlass(
                        shape = CircleShape,
                        isDark = palette.isDark,
                        tone = GlassTone.Thin,
                        tint = AMAccent.copy(alpha = 0.12f),
                        elevation = 0.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (allDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                    contentDescription = null,
                    tint = AMAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (allDownloaded) "Favorites available offline" else "Download all favorites",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                if (active.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (overallPercent != null) {
                        LinearProgressIndicator(
                            progress = { overallPercent / 100f },
                            modifier = Modifier
                                .width(150.dp)
                                .height(2.5.dp)
                                .clip(CircleShape),
                            color = AMAccent,
                            trackColor = palette.surfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .width(150.dp)
                                .height(2.5.dp)
                                .clip(CircleShape),
                            color = AMAccent,
                            trackColor = palette.surfaceVariant
                        )
                    }
                }
            }
            if (!allDownloaded) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = AMAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun formatStorage(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> String.format(Locale.US, "%.2f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> String.format(Locale.US, "%.0f KB", bytes / 1_000.0)
    else -> "$bytes B"
}
