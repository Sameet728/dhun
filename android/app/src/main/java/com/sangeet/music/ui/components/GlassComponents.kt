package com.sangeet.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.model.Song
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors

// ──────────────────────────────────────────────────────────────────────────────
// GlassBox — reusable liquid-glass card
// ──────────────────────────────────────────────────────────────────────────────
@Composable
fun GlassBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    elevation: Dp = 8.dp,
    tone: GlassTone = GlassTone.Thin,
    tint: Color = Color.Transparent,
    content: @Composable () -> Unit
) {
    val palette = LocalSangeetColors.current
    Box(
        modifier = modifier.appGlass(
            shape = RoundedCornerShape(cornerRadius),
            isDark = palette.isDark,
            tone = tone,
            tint = tint,
            elevation = elevation
        )
    ) {
        content()
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// CategoryChip — pill-shaped filter built on the shared glass chip
// ──────────────────────────────────────────────────────────────────────────────
@Composable
fun CategoryChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    GlassFilterChip(text = text, selected = isSelected, onClick = onClick)
}

// ──────────────────────────────────────────────────────────────────────────────
// SongListItem — glass list row with press animation + playing indicator
// ──────────────────────────────────────────────────────────────────────────────
@Composable
fun SongListItem(
    song: Song,
    isCurrentSong: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interactionSource, pressedScale = 0.975f)

    val bgAlpha by animateColorAsState(
        targetValue = if (isCurrentSong) AMAccent.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(280, easing = FastOutSlowInEasing),
        label = "rowBg"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(bgAlpha)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .shadow(8.dp, RoundedCornerShape(13.dp), clip = false)
                .clip(RoundedCornerShape(13.dp))
                .liquidGlassOverlay(RoundedCornerShape(13.dp), palette.isDark, gloss = 0.18f)
        ) {
            AsyncImage(
                model = DownloadManager.artworkModel(song),
                contentDescription = song.title,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop
            )
            if (isCurrentSong) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .border(1.5.dp, AMAccent.copy(alpha = 0.85f), RoundedCornerShape(13.dp))
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (isCurrentSong) AMAccent else palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                letterSpacing = (-0.2).sp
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

        if (isCurrentSong) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = if (isPlaying) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = AMAccent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
