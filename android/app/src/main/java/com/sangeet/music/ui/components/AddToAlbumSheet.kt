package com.sangeet.music.ui.components

import android.widget.Toast
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.data.LibraryStore
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.model.Song
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToAlbumSheet(
    song: Song,
    onDismiss: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val albums by LibraryStore.albums.collectAsState()
    val catalog by LibraryStore.catalog.collectAsState()
    var showCreateDialog by remember { mutableStateOf(false) }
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
                .padding(bottom = 20.dp)
        ) {
            GlassDragHandle(modifier = Modifier.align(Alignment.CenterHorizontally))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp, top = 2.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add to album",
                        color = palette.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = song.title,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                GlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close add to album",
                    onClick = onDismiss,
                    size = 40.dp,
                    iconSize = 18.dp,
                    tint = palette.textSecondary,
                    tone = GlassTone.UltraThin,
                    elevation = 0.dp
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
            ) {
                item(key = "createAlbum") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCreateDialog = true }
                            .heightIn(min = 64.dp)
                            .padding(horizontal = 20.dp, vertical = 8.dp),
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
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = AMAccent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "New album",
                                color = AMAccent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Create a collection and add this song",
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                items(albums, key = { "albumPick_${it.id}" }) { album ->
                    val albumSongs = remember(album, catalog) {
                        album.songIds.take(4).mapNotNull { catalog[it] }
                    }
                    val added = song.id in album.songIds
                    AlbumPickRow(
                        name = album.name,
                        subtitle = when {
                            added -> "Already in this album"
                            album.songIds.size == 1 -> "1 song · tap to add"
                            else -> "${album.songIds.size} songs · tap to add"
                        },
                        artworks = albumSongs.map { DownloadManager.artworkModel(it) },
                        isLiked = false,
                        onClick = {
                            if (added) {
                                Toast.makeText(
                                    context,
                                    "Already in \"${album.name}\"",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                val count = LibraryStore.addSongs(album.id, listOf(song))
                                val message = if (count > 0) {
                                    "Added to \"${album.name}\""
                                } else {
                                    "Couldn't add this song"
                                }
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                if (count > 0) onDismiss()
                            }
                        }
                    )
                }

                if (albums.isEmpty()) {
                    item(key = "albumsEmptyNote") {
                        Text(
                            text = "No albums yet. Create your first one above.",
                            color = palette.textTertiary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlbumNameDialog(
            title = "New album",
            confirmLabel = "Create & add",
            initialName = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                val album = LibraryStore.createAlbum(name) ?: return@AlbumNameDialog
                LibraryStore.addSongs(album.id, listOf(song))
                Toast.makeText(
                    context,
                    "Created \"${album.name}\" and added the song",
                    Toast.LENGTH_SHORT
                ).show()
                showCreateDialog = false
                onDismiss()
            }
        )
    }
}
