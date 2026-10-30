package com.sangeet.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.model.Song
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.AMAccentFill
import com.sangeet.music.ui.theme.AMSeparator
import com.sangeet.music.ui.theme.AMSurface
import com.sangeet.music.ui.theme.AMSurface2
import com.sangeet.music.ui.theme.LocalSangeetColors
import com.sangeet.music.ui.theme.TextPrimary
import com.sangeet.music.ui.theme.TextSecondary
import com.sangeet.music.ui.theme.TextTertiary

// ──────────────────────────────────────────────────────────────────────────────
// Apple Music Standard Top Bar
// ──────────────────────────────────────────────────────────────────────────────
@Composable
fun AMTopBar(
    title: String,
    onMenuClick: () -> Unit,
    onHomeClick: () -> Unit,
    onSearchClick: (() -> Unit)?,
    onTitleClick: (() -> Unit)? = null
) {
    val palette = LocalSangeetColors.current
    val titleInteraction = remember { MutableInteractionSource() }
    val isPlaying by PlayerManager.isPlaying.collectAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassIconButton(
            icon = Icons.Rounded.Menu,
            contentDescription = "Open menu",
            onClick = onMenuClick,
            size = 44.dp,
            iconSize = 20.dp,
            tint = palette.textPrimary
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .clickable(
                    indication = null,
                    interactionSource = titleInteraction,
                    onClick = onHomeClick
                )
        ) {
            Image(
                painter = painterResource(com.sangeet.music.R.drawable.ic_dhun_logo),
                contentDescription = "Dhun home",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        indication = null,
                        interactionSource = titleInteraction,
                        onClick = { onTitleClick?.invoke() ?: onHomeClick() }
                    )
                    .padding(vertical = 8.dp),
                color = palette.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isPlaying) {
                Spacer(modifier = Modifier.width(9.dp))
                NowPlayingBars(color = AMAccent)
            }
        }
        if (onSearchClick != null) {
            Spacer(modifier = Modifier.width(8.dp))
            GlassIconButton(
                icon = Icons.Rounded.Search,
                contentDescription = "Search",
                onClick = onSearchClick,
                size = 44.dp,
                iconSize = 20.dp,
                tint = palette.textPrimary
            )
        }
    }
}

/**
 * Four bars that pump beside the wordmark while a track is playing.
 *
 * The player publishes no amplitude, so this is a rhythm the chrome keeps to
 * itself: it says something is playing, it does not claim to read the audio.
 */
@Composable
fun NowPlayingBars(
    color: Color,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "nowPlayingBars")
    val levels = BEAT_PATTERNS.mapIndexed { index, beat ->
        transition.animateFloat(
            initialValue = beat.rest,
            targetValue = beat.peak,
            animationSpec = infiniteRepeatable(
                // The punch is in the timings: a short climb to the peak, a long
                // slide back down, and four bars that never step in place.
                animation = keyframes {
                    durationMillis = beat.durationMs
                    beat.peak at beat.peakAtMs
                    beat.valley at beat.valleyAtMs
                    beat.lift at beat.liftAtMs
                    beat.rest at beat.durationMs
                },
                repeatMode = RepeatMode.Restart
            ),
            label = "nowPlayingBar$index"
        )
    }

    Canvas(
        modifier
            .size(width = 18.dp, height = 16.dp)
            .semantics { contentDescription = "Now playing" }
    ) {
        val slot = size.width / levels.size
        val bar = slot * 0.52f
        val radius = CornerRadius(bar / 2f)
        levels.forEachIndexed { index, level ->
            val fraction = if (reducedMotion) 0.45f + index * 0.12f else level.value
            val height = (size.height * fraction).coerceAtLeast(bar)
            drawRoundRect(
                color = color,
                topLeft = Offset(
                    x = slot * index + (slot - bar) / 2f,
                    y = size.height - height
                ),
                size = Size(bar, height),
                cornerRadius = radius
            )
        }
    }
}

private class BeatPattern(
    val durationMs: Int,
    val rest: Float,
    val peak: Float,
    val peakAtMs: Int,
    val valley: Float,
    val valleyAtMs: Int,
    val lift: Float,
    val liftAtMs: Int
)

/** Four bars, four different pulses, so the group never reads as a loop. */
private val BEAT_PATTERNS = listOf(
    BeatPattern(durationMs = 560, rest = 0.42f, peak = 1.00f, peakAtMs = 70, valley = 0.28f, valleyAtMs = 290, lift = 0.74f, liftAtMs = 400),
    BeatPattern(durationMs = 720, rest = 0.28f, peak = 0.88f, peakAtMs = 110, valley = 0.20f, valleyAtMs = 430, lift = 0.60f, liftAtMs = 560),
    BeatPattern(durationMs = 480, rest = 0.62f, peak = 0.96f, peakAtMs = 60, valley = 0.32f, valleyAtMs = 230, lift = 0.82f, liftAtMs = 350),
    BeatPattern(durationMs = 640, rest = 0.36f, peak = 0.92f, peakAtMs = 95, valley = 0.24f, valleyAtMs = 370, lift = 0.66f, liftAtMs = 500)
)

// ──────────────────────────────────────────────────────────────────────────────
// Apple Music Section Header
// ──────────────────────────────────────────────────────────────────────────────
@Composable
fun AMSectionHeader(
    title: String,
    action: String? = null,
    onDownloadClick: (() -> Unit)? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (onDownloadClick != null) {
            val palette = LocalSangeetColors.current
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .appGlass(
                        shape = CircleShape,
                        isDark = palette.isDark,
                        tone = GlassTone.UltraThin,
                        tint = AMAccent.copy(alpha = 0.08f),
                        elevation = 0.dp
                    )
                    .clickable(onClick = onDownloadClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download all songs in this section",
                    tint = AMAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        if (action != null) {
            val palette = LocalSangeetColors.current
            val interaction = remember { MutableInteractionSource() }
            val scale = rememberGlassPressScale(interaction, pressedScale = 0.95f)
            val shape = RoundedCornerShape(22.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(shape)
                    .appGlass(
                        shape = shape,
                        isDark = palette.isDark,
                        tone = GlassTone.UltraThin,
                        tint = AMAccent.copy(alpha = 0.08f),
                        elevation = 0.dp
                    )
                    .clickable(
                        indication = null,
                        interactionSource = interaction,
                        onClick = { onActionClick?.invoke() }
                    )
                    .heightIn(min = 44.dp)
                    .padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp)
            ) {
                Text(
                    text = action,
                    color = AMAccent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = AMAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Apple Music Song Row
// ──────────────────────────────────────────────────────────────────────────────
@Composable
fun AMSongRow(
    song: Song,
    isCurrentSong: Boolean = false,
    isPlaying: Boolean = false,
    isFavorite: Boolean = false,
    isDownloaded: Boolean = false,
    index: Int? = null,
    onPlay: () -> Unit,
    onFavoriteToggle: (() -> Unit)? = null,
    onOptionsClick: (() -> Unit)? = null
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.985f)
    val rowShape = RoundedCornerShape(16.dp)
    val rowTint by animateColorAsState(
        targetValue = if (isCurrentSong) AMAccent.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "songRowTint"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(rowShape)
            .background(rowTint)
            .then(
                if (isCurrentSong) {
                    Modifier.border(
                        width = 0.6.dp,
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color.White.copy(alpha = if (palette.isDark) 0.20f else 0.70f),
                                AMAccent.copy(alpha = 0.24f),
                                Color.Transparent
                            )
                        ),
                        shape = rowShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onPlay
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Optional index number (for Charts)
        if (index != null) {
            Text(
                text = "$index",
                color = if (isCurrentSong) AMAccent else TextTertiary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(26.dp)
            )
        }

        // Album Art with a glass bezel
        Box(
            modifier = Modifier
                .size(50.dp)
                .shadow(7.dp, RoundedCornerShape(11.dp), clip = false)
                .clip(RoundedCornerShape(11.dp))
                .background(AMSurface2)
                .liquidGlassOverlay(RoundedCornerShape(11.dp), palette.isDark, gloss = 0.18f)
        ) {
            AsyncImage(
                model = DownloadManager.artworkModel(song),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            // Equalizer animation overlay if current song is playing
            if (isCurrentSong && isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x77000000)),
                    contentAlignment = Alignment.Center
                ) {
                    EqualizerWaveBars()
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        // Title and Artist
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (isCurrentSong) AMAccent else TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = song.artist,
                    color = TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isDownloaded) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Downloaded and available offline",
                        tint = AMAccent,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        // Favorite Toggle
        if (onFavoriteToggle != null) {
            LikeButton(
                checked = isFavorite,
                onToggle = onFavoriteToggle,
                size = 44.dp,
                iconSize = 20.dp
            )
        }

        // More Options
        if (onOptionsClick != null) {
            IconButton(
                onClick = onOptionsClick,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options for ${song.title}",
                    tint = TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    // Hairline divider
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (index != null) 110.dp else 84.dp, end = 20.dp)
            .height(0.5.dp)
            .background(AMSeparator.copy(alpha = 0.5f))
    )
}

// ──────────────────────────────────────────────────────────────────────────────
// Animated Equalizer Bars
// ──────────────────────────────────────────────────────────────────────────────
@Composable
fun EqualizerWaveBars(barColor: Color = TextPrimary) {
    val reducedMotion = rememberReducedMotion()
    val h1: State<Float>
    val h2: State<Float>
    val h3: State<Float>
    if (reducedMotion) {
        h1 = remember { mutableStateOf(0.55f) }
        h2 = remember { mutableStateOf(0.7f) }
        h3 = remember { mutableStateOf(0.45f) }
    } else {
        val transition = rememberInfiniteTransition(label = "eq")
        h1 = transition.animateFloat(
            initialValue = 0.3f, targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "h1"
        )
        h2 = transition.animateFloat(
            initialValue = 0.8f, targetValue = 0.2f,
            animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "h2"
        )
        h3 = transition.animateFloat(
            initialValue = 0.4f, targetValue = 0.9f,
            animationSpec = infiniteRepeatable(tween(350, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "h3"
        )
    }

    Canvas(
        modifier = Modifier
            .width(13.dp)
            .height(16.dp)
    ) {
        val barWidth = 3.dp.toPx()
        val gap = 2.dp.toPx()
        val heights = floatArrayOf(h1.value, h2.value, h3.value)
        heights.forEachIndexed { index, fraction ->
            val barHeight = size.height * fraction.coerceIn(0.15f, 1f)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(index * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f)
            )
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Apple Music Featured Hero Card (Large carousel card)
// ──────────────────────────────────────────────────────────────────────────────
@Composable
fun AMFeaturedCard(
    tag: String,
    title: String,
    subtitle: String,
    thumbnailUrl: Any,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.97f)
    val artShape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .width(260.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                indication = null,
                interactionSource = interaction,
                onClick = onClick
            )
    ) {
        Text(
            text = tag.uppercase(),
            color = AMAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            color = TextSecondary,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.35f)
                .shadow(12.dp, artShape, clip = false)
                .clip(artShape)
                .background(AMSurface2)
                .liquidGlassOverlay(artShape, palette.isDark, gloss = 0.22f)
        ) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            // Gradient scrim at bottom
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0x99000000))
                        )
                    )
            )

            // Floating Play badge at bottom right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .size(40.dp)
                    .shadow(8.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(AMAccentFill)
                    .liquidGlassOverlay(CircleShape, palette.isDark, gloss = 0.9f),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play $title",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Apple Music Category / Genre Card
// ──────────────────────────────────────────────────────────────────────────────
@Composable
fun AMCategoryCard(
    title: String,
    gradientColors: List<Color>,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.97f)
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(90.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(10.dp, shape, clip = false)
            .clip(shape)
            .background(Brush.linearGradient(gradientColors))
            .liquidGlassOverlay(shape, palette.isDark, gloss = 0.9f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(16.dp)
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart)
        )
    }
}
