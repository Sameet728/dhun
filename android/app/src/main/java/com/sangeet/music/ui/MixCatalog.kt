package com.sangeet.music.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalMovies
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.collection.ChartCollection
import com.sangeet.music.collection.CollectionEngine
import com.sangeet.music.collection.CollectionGroup
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.ui.components.AlbumCoverArtwork
import com.sangeet.music.ui.components.liquidGlassOverlay
import com.sangeet.music.ui.components.rememberGlassPressScale
import com.sangeet.music.ui.components.rememberReducedMotion
import com.sangeet.music.ui.theme.LocalSangeetColors

/**
 * A one-tap mix. [query] is what actually reaches the catalogue and [mood] is
 * the session mood it retunes Home to when started — nothing here claims a
 * hosted playlist or a fixed track list.
 *
 * [icon] is not decoration for a coloured panel: it is what the tile falls back
 * to while its covers are still arriving, or when there is no connection to
 * fetch them with.
 */
data class MixTile(
    val name: String,
    val subtitle: String,
    val query: String,
    val icon: ImageVector,
    val mood: String? = null
)

object MixCatalog {

    /** Moment mixes — short, energy-shaped, placed on Home as one-tap blocks. */
    val momentMixes: List<MixTile> = listOf(
        MixTile(
            "Focus",
            "Deep work, low distraction",
            "focus study instrumental songs",
            Icons.Rounded.CenterFocusStrong,
            "Focus & Study"
        ),
        MixTile(
            "Workout",
            "Fast, high-energy tracks",
            "workout gym energetic songs",
            Icons.Rounded.FitnessCenter,
            "Energetic & Workout"
        ),
        MixTile(
            "Late Night",
            "Slow, after-hours listening",
            "late night chill songs",
            Icons.Rounded.NightlightRound,
            "Late Night Vibes"
        ),
        MixTile(
            "Chill",
            "Easy acoustic and lo-fi",
            "chill relaxing acoustic songs",
            Icons.Rounded.Spa,
            "Chill & Relax"
        ),
        MixTile(
            "Party",
            "Dance-floor favourites",
            "party dance anthems",
            Icons.Rounded.Celebration,
            "Party & Dance"
        )
    )

    /** Genre mixes — broader, shown on Albums next to the collections they neighbour. */
    val genreMixes: List<MixTile> = listOf(
        MixTile(
            "Bollywood Mix",
            "Latest Hindi hits and melodies",
            "bollywood hits songs",
            Icons.Rounded.LocalMovies
        ),
        MixTile(
            "Punjabi Wave",
            "Bhangra, pop and chart favourites",
            "punjabi top songs",
            Icons.Rounded.Audiotrack
        ),
        MixTile(
            "Chill & Lo-Fi",
            "Relaxing beats for focus and unwind",
            "lofi chill hop songs",
            Icons.Rounded.Waves,
            "Chill & Relax"
        ),
        MixTile(
            "Acoustic Melodies",
            "Unplugged and calming acoustic tracks",
            "acoustic unplugged songs",
            Icons.Rounded.MusicNote,
            "Chill & Relax"
        ),
        MixTile(
            "Club & Dance",
            "High-energy festival and dance tracks",
            "edm festival dance songs",
            Icons.Rounded.Celebration,
            "Party & Dance"
        ),
        MixTile(
            "Global Pop",
            "Pop songs from around the world",
            "global pop hits songs",
            Icons.Rounded.Public
        )
    )
}

/**
 * The four covers a tile wears are the first four songs its own query returns,
 * so the art is the same music the tap plays. Cached under the query, the same
 * way the search category tiles cache theirs.
 */
private fun mixCollection(tile: MixTile): ChartCollection = ChartCollection(
    id = "mix_" + tile.query.lowercase().replace(Regex("[^a-z0-9]+"), "_"),
    title = tile.name,
    subtitle = tile.subtitle,
    group = CollectionGroup.MOODS,
    queries = listOf(tile.query),
    targetTracks = CollectionEngine.PREVIEW_SIZE
)

@Composable
fun MixTileCard(
    tile: MixTile,
    isStarting: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.96f)
    val reducedMotion = rememberReducedMotion()
    val shape = RoundedCornerShape(20.dp)
    val collection = remember(tile) { mixCollection(tile) }
    val state by CollectionEngine.observe(collection.id).collectAsState()

    LaunchedEffect(collection.id) {
        CollectionEngine.ensurePreview(collection)
    }

    val artworks = remember(state.tracks) {
        state.tracks.take(CollectionEngine.PREVIEW_SIZE).map { DownloadManager.artworkModel(it) }
    }

    Box(
        modifier = modifier
            .width(164.dp)
            .height(104.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(12.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.30f))
            .clip(shape)
            .background(palette.surfaceVariant)
            // A light edge-lit glass rim over the covers — a full specular wash
            // would fog the photographs the tile is now built around.
            .liquidGlassOverlay(shape, palette.isDark, gloss = 0.5f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !isStarting,
                onClick = onClick
            )
    ) {
        if (artworks.isEmpty()) {
            // Nothing to show yet — the mood's own glyph holds the tile on a
            // neutral surface instead of an invented colour.
            Box(
                modifier = Modifier.matchParentSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = tile.icon,
                    contentDescription = null,
                    tint = palette.textSecondary.copy(alpha = 0.55f),
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = artworks.isNotEmpty(),
            enter = fadeIn(tween(if (reducedMotion) 0 else 420)),
            exit = fadeOut(tween(if (reducedMotion) 0 else 160)),
            modifier = Modifier.matchParentSize()
        ) {
            AlbumCoverArtwork(
                artworks = artworks,
                isLiked = false,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 20.dp
            )
        }

        // Covers are photographs of somebody else's choosing, so the label sits
        // on a black scrim rather than on the art itself.
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.10f),
                        0.34f to Color.Transparent,
                        0.62f to Color.Black.copy(alpha = 0.28f),
                        1f to Color.Black.copy(alpha = 0.74f)
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, end = 34.dp, bottom = 11.dp)
        ) {
            Text(
                text = tile.name,
                color = Color.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = tile.subtitle,
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 11.dp, bottom = 11.dp)
                .size(27.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f))
                .border(0.6.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                .liquidGlassOverlay(CircleShape, palette.isDark, gloss = 0.8f),
            contentAlignment = Alignment.Center
        ) {
            if (isStarting) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(13.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Start ${tile.name} mix",
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}
