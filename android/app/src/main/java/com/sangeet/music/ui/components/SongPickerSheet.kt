package com.sangeet.music.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sangeet.music.api.InnerTubeClient
import com.sangeet.music.data.LibraryStore
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.download.NetworkMonitor
import com.sangeet.music.model.Song
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.recommendation.RecommendationEngine
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongPickerSheet(
    albumId: String,
    albumName: String,
    existingIds: Set<String>,
    onDismiss: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val favorites by PlayerManager.favoriteSongs.collectAsState()
    val downloads by DownloadManager.downloads.collectAsState()
    val history by RecommendationEngine.recentHistory.collectAsState()
    val isOnline by NetworkMonitor.isOnline.collectAsState()
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Map<String, Song>>(emptyMap()) }
    var remoteSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchedFor by remember { mutableStateOf("") }
    val sheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)

    val localPool = remember(favorites, downloads, history) {
        (favorites + downloads.map { it.song } + history.map { it.song })
            .distinctBy { it.id }
    }
    val needle = query.trim()

    // Library rows only match songs already hearted, downloaded or played, so a
    // typed query needs the live catalogue too or most songs stay unreachable here.
    LaunchedEffect(needle, isOnline) {
        if (needle.isEmpty()) {
            remoteSongs = emptyList()
            searchedFor = ""
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(280)
        if (query.trim() != needle) return@LaunchedEffect
        if (!isOnline) {
            remoteSongs = emptyList()
            searchedFor = needle
            isSearching = false
            return@LaunchedEffect
        }
        val found = runCatching { InnerTubeClient.search(needle, limit = 30) }
            .getOrDefault(emptyList())
            .filter { it.title.isNotBlank() }
            .distinctBy { it.id }
        if (query.trim() != needle) return@LaunchedEffect
        remoteSongs = found
        searchedFor = needle
        isSearching = false
    }

    val localMatches = remember(needle, localPool) {
        if (needle.isEmpty()) {
            localPool
        } else {
            localPool.filter {
                it.title.contains(needle, ignoreCase = true) ||
                    it.artist.contains(needle, ignoreCase = true) ||
                    it.albumName.contains(needle, ignoreCase = true)
            }
        }
    }
    val remoteMatches = remember(remoteSongs, localMatches) {
        val localIds = localMatches.mapTo(mutableSetOf()) { it.id }
        remoteSongs.filterNot { it.id in localIds }
    }
    val visibleCount = localMatches.size + remoteMatches.size
    // Selections outlive the list they came from, so songs stay chosen across searches.
    val selectedSongs = remember(selected) { selected.values.toList() }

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
                .fillMaxHeight(0.9f)
                .appGlass(
                    shape = sheetShape,
                    isDark = palette.isDark,
                    tone = GlassTone.UltraThick,
                    tint = palette.surface.copy(alpha = 0.08f),
                    elevation = 0.dp
                )
        ) {
            GlassDragHandle(modifier = Modifier.align(Alignment.CenterHorizontally))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add songs",
                        color = palette.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = albumName,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                GlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close song picker",
                    onClick = onDismiss,
                    size = 40.dp,
                    iconSize = 18.dp,
                    tint = palette.textSecondary,
                    tone = GlassTone.UltraThin,
                    elevation = 0.dp
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                singleLine = true,
                shape = CircleShape,
                placeholder = {
                    Text(
                        text = "Search all songs",
                        color = palette.textTertiary,
                        fontSize = 14.sp
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = palette.textTertiary,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable { query = "" }
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    focusedBorderColor = AMAccent.copy(alpha = 0.65f),
                    unfocusedBorderColor = palette.separator,
                    cursorColor = AMAccent
                )
            )

            if (visibleCount == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSearching && needle.isNotEmpty()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = AMAccent,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Searching all songs…",
                                color = palette.textTertiary,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        Text(
                            text = when {
                                needle.isEmpty() && localPool.isEmpty() ->
                                    "Heart or download a song first, then add it here."
                                needle.isEmpty() -> "Type below to search every song."
                                !isOnline ->
                                    "You're offline. Nothing in your library matches \"$needle\"."
                                else -> "No songs match \"$needle\"."
                            },
                            color = palette.textTertiary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (localMatches.isNotEmpty()) {
                        item(key = "pick_lib_header", contentType = "header") {
                            PickerSectionLabel("In your library")
                        }
                        items(
                            localMatches,
                            key = { "pick_${it.id}" },
                            contentType = { "song" }
                        ) { song ->
                            val picked = song.id in selected
                            PickerSongRow(
                                song = song,
                                selected = picked,
                                added = song.id in existingIds,
                                onClick = {
                                    selected = if (picked) {
                                        selected - song.id
                                    } else {
                                        selected + (song.id to song)
                                    }
                                }
                            )
                        }
                    }

                    if (needle.isNotEmpty() && remoteMatches.isNotEmpty()) {
                        item(key = "pick_cat_header", contentType = "header") {
                            PickerSectionLabel("From YouTube Music")
                        }
                        items(
                            remoteMatches,
                            key = { "pick_${it.id}" },
                            contentType = { "song" }
                        ) { song ->
                            val picked = song.id in selected
                            PickerSongRow(
                                song = song,
                                selected = picked,
                                added = song.id in existingIds,
                                onClick = {
                                    selected = if (picked) {
                                        selected - song.id
                                    } else {
                                        selected + (song.id to song)
                                    }
                                }
                            )
                        }
                    }

                    if (needle.isNotEmpty()) {
                        if (isSearching) {
                            item(key = "pick_searching", contentType = "label") {
                                PickerFootnote("Searching all songs…")
                            }
                        } else if (!isOnline) {
                            item(key = "pick_offline_note", contentType = "label") {
                                PickerFootnote("You're offline — only your library can match here.")
                            }
                        } else if (searchedFor == needle && remoteMatches.isEmpty()) {
                            item(key = "pick_cat_empty", contentType = "label") {
                                PickerFootnote("No song in the catalogue matches \"$needle\".")
                            }
                        }
                    } else {
                        item(key = "pick_hint", contentType = "label") {
                            PickerFootnote(
                                "This is only what you've hearted, downloaded or recently played. " +
                                    "Search above to add any song."
                            )
                        }
                    }
                }
            }

            val enabled = selectedSongs.isNotEmpty()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .clip(CircleShape)
                    .background(
                        if (enabled) {
                            Brush.horizontalGradient(palette.accentGradient)
                        } else {
                            Brush.horizontalGradient(
                                listOf(palette.surfaceVariant, palette.surfaceVariant)
                            )
                        }
                    )
                    .clickable(enabled = enabled) {
                        val added = LibraryStore.addSongs(albumId, selectedSongs)
                        val message = when {
                            added == 1 -> "Added 1 song to \"$albumName\""
                            added > 1 -> "Added $added songs to \"$albumName\""
                            else -> "Those songs are already in this album"
                        }
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                    .heightIn(min = 50.dp)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when {
                        !enabled -> "Select songs to add"
                        selectedSongs.size == 1 -> "Add 1 song"
                        else -> "Add ${selectedSongs.size} songs"
                    },
                    color = if (enabled) Color.White else palette.textTertiary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun PickerSectionLabel(text: String) {
    val palette = LocalSangeetColors.current
    Text(
        text = text.uppercase(),
        color = palette.textTertiary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.1.sp,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp)
    )
}

@Composable
private fun PickerFootnote(text: String) {
    val palette = LocalSangeetColors.current
    Text(
        text = text,
        color = palette.textTertiary,
        fontSize = 12.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    )
}

@Composable
private fun PickerSongRow(
    song: Song,
    selected: Boolean,
    added: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !added, onClick = onClick)
            .background(
                if (selected) AMAccent.copy(alpha = 0.08f) else Color.Transparent
            )
            .heightIn(min = 60.dp)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceVariant)
        ) {
            AsyncImage(
                model = DownloadManager.artworkModel(song),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (added) palette.textTertiary else palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = song.artist,
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        if (added) {
            Text(
                text = "In album",
                color = palette.textTertiary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        } else {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                contentDescription = if (selected) "Selected" else "Select ${song.title}",
                tint = if (selected) AMAccent else palette.textTertiary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
