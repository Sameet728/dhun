package com.sangeet.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors

/**
 * Album cover: a single image for Liked Songs, a 2x2 mosaic for manual albums,
 * and an honest tinted placeholder when there is no artwork yet.
 */
@Composable
fun AlbumCoverArtwork(
    artworks: List<Any>,
    isLiked: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp
) {
    val palette = LocalSangeetColors.current
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(palette.surfaceVariant)
    ) {
        when {
            isLiked && artworks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(palette.accentGradient)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.fillMaxSize(0.34f)
                    )
                }
            }
            artworks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.accentFill.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = AMAccent.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxSize(0.32f)
                    )
                }
            }
            artworks.size == 1 -> {
                AsyncImage(
                    model = artworks.first(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f)) {
                        MosaicCell(artworks.getOrNull(0), Modifier.weight(1f).fillMaxHeight())
                        MosaicCell(artworks.getOrNull(1), Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(modifier = Modifier.weight(1f)) {
                        MosaicCell(artworks.getOrNull(2), Modifier.weight(1f).fillMaxHeight())
                        MosaicCell(artworks.getOrNull(3), Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }

        if (isLiked && artworks.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .border(0.5.dp, palette.glassBorder, shape)
        )
    }
}

@Composable
private fun MosaicCell(model: Any?, modifier: Modifier) {
    val palette = LocalSangeetColors.current
    Box(
        modifier = modifier.background(
            if (model == null) palette.accentFill.copy(alpha = 0.06f) else Color.Transparent
        )
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
fun AlbumCard(
    name: String,
    count: Int,
    artworks: List<Any>,
    isLiked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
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
        AlbumCoverArtwork(
            artworks = artworks,
            isLiked = isLiked,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .shadow(10.dp, RoundedCornerShape(18.dp), clip = false)
        )
        Spacer(modifier = Modifier.height(9.dp))
        Text(
            text = name,
            color = palette.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = if (count == 1) "1 song" else "$count songs",
            color = palette.textSecondary,
            fontSize = 12.sp,
            maxLines = 1
        )
    }
}

@Composable
fun AlbumNameDialog(
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    initialName: String = ""
) {
    val palette = LocalSangeetColors.current
    var name by remember { mutableStateOf(initialName) }
    val maxLength = 40

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { value ->
                    if (value.length <= maxLength) name = value
                },
                singleLine = true,
                label = { Text("Album name") },
                supportingText = { Text("${name.length}/$maxLength") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = name.isNotBlank()
            ) {
                Text(confirmLabel, color = AMAccent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.textSecondary)
            }
        }
    )
}

@Composable
fun AlbumDeleteDialog(
    albumName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val palette = LocalSangeetColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = { Text("Delete album?", fontSize = 20.sp, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                text = "\"$albumName\" will be removed from this device. Songs stay in your library, favorites and downloads.",
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Delete", color = AMAccent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.textSecondary)
            }
        }
    )
}

/** Shared row for album pickers. */
@Composable
fun AlbumPickRow(
    name: String,
    subtitle: String,
    artworks: List<Any>,
    isLiked: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        AlbumCoverArtwork(
            artworks = artworks,
            isLiked = isLiked,
            modifier = Modifier.size(46.dp),
            cornerRadius = 10.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
    }
}
