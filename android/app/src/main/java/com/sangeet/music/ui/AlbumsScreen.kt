package com.sangeet.music.ui

import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sangeet.music.collection.ChartCollection
import com.sangeet.music.collection.ChartCollections
import com.sangeet.music.collection.CollectionEngine
import com.sangeet.music.collection.CollectionGroup
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.download.NetworkMonitor
import com.sangeet.music.image.rememberBlurredArtwork
import com.sangeet.music.model.Song
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.player.QueueOrigin
import com.sangeet.music.recommendation.RecommendationEngine
import com.sangeet.music.ui.components.AMSectionHeader
import com.sangeet.music.ui.components.AMTopBar
import com.sangeet.music.ui.components.AlbumCoverArtwork
import com.sangeet.music.ui.components.GlassFilterChip
import com.sangeet.music.ui.components.GlassTone
import com.sangeet.music.ui.components.NavScrollState
import com.sangeet.music.ui.components.appGlass
import com.sangeet.music.ui.components.rememberGlassPressScale
import com.sangeet.music.ui.components.rememberNavScrollConnection
import com.sangeet.music.ui.components.rememberReducedMotion
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors
import kotlinx.coroutines.launch

private val railGroups = listOf(
    CollectionGroup.CHARTS,
    CollectionGroup.MOODS,
    CollectionGroup.BOLLYWOOD,
    CollectionGroup.PUNJABI,
    CollectionGroup.ENGLISH,
    CollectionGroup.LANGUAGES,
    CollectionGroup.DECADES
)

@Composable
fun AlbumsScreen(
    onMenuClick: () -> Unit,
    onHomeClick: () -> Unit,
    onSearchClick: () -> Unit,
    onExpandPlayer: () -> Unit,
    onOpenCollection: (ChartCollection) -> Unit,
    navScrollState: NavScrollState
) {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val navConnection = rememberNavScrollConnection(navScrollState) {
        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
    }
    var selectedGroup by remember { mutableStateOf<CollectionGroup?>(null) }
    var isPreparingHero by remember { mutableStateOf(false) }
    var startingMix by remember { mutableStateOf<String?>(null) }

    // Discover's genre mixes land here: same live catalogue as the collections,
    // but one tap starts the queue instead of opening a page.
    fun startMix(tile: MixTile) {
        if (startingMix != null) return
        startingMix = tile.name
        scope.launch {
            if (tile.mood != null) RecommendationEngine.setMood(tile.mood)
            val outcome = runCatching { RecommendationEngine.mix(tile.query, count = 20) }
            outcome.exceptionOrNull()?.let { Log.w("DhunAlbums", "Mix '${tile.name}' failed", it) }
            val mix = outcome.getOrNull()
            if (mix != null && mix.songs.isNotEmpty()) {
                PlayerManager.playSong(mix.songs.first(), mix.songs, QueueOrigin.MIX)
                onExpandPlayer()
            } else {
                val note = mix?.notes?.firstOrNull()
                    ?: "Couldn't start this mix. Check your connection."
                Toast.makeText(context, note, Toast.LENGTH_SHORT).show()
            }
            startingMix = null
        }
    }

    val hero = ChartCollections.hero
    val heroState by CollectionEngine.observe(hero.id).collectAsState()

    LaunchedEffect(hero.id) {
        CollectionEngine.ensurePreview(hero)
        CollectionEngine.warmUp(hero)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(navConnection),
        contentPadding = PaddingValues(bottom = 190.dp)
    ) {
        item {
            AMTopBar(
                title = "Albums",
                onMenuClick = onMenuClick,
                onHomeClick = onHomeClick,
                onSearchClick = onSearchClick,
                onTitleClick = { scope.launch { listState.animateScrollToItem(0) } }
            )
        }

        item {
            Text(
                text = "Charts and collections, filled from live results each time you open one.",
                color = palette.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
        }

        item {
            ChartHeroCard(
                collection = hero,
                preview = heroState.tracks,
                isLoading = heroState.isLoading || isPreparingHero,
                onPlay = {
                    isPreparingHero = true
                    scope.launch {
                        CollectionEngine.load(hero)
                        val tracks = CollectionEngine.snapshot(hero.id).tracks
                        isPreparingHero = false
                        if (tracks.isNotEmpty()) {
                            PlayerManager.playSong(tracks.first(), tracks, QueueOrigin.PLAYLIST)
                            onExpandPlayer()
                        }
                    }
                },
                onOpen = { onOpenCollection(hero) }
            )
            Spacer(modifier = Modifier.height(26.dp))
        }

        item {
            AMSectionHeader(title = "Quick mixes")
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "One tap builds a live queue from these searches and starts it. A mix with a mood " +
                    "also retunes your Home feed.",
                color = palette.textTertiary,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(MixCatalog.genreMixes, key = { it.name }) { tile ->
                    MixTileCard(
                        tile = tile,
                        isStarting = startingMix == tile.name,
                        onClick = { startMix(tile) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(26.dp))
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassFilterChip(
                    text = "All",
                    selected = selectedGroup == null,
                    onClick = { selectedGroup = null }
                )
                railGroups.forEach { group ->
                    GlassFilterChip(
                        text = group.label,
                        selected = selectedGroup == group,
                        onClick = { selectedGroup = group }
                    )
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        val groups = selectedGroup?.let { listOf(it) } ?: railGroups
        groups.forEach { group ->
            val collections = ChartCollections.inGroup(group)
            if (collections.isNotEmpty()) {
                item(key = "rail_$group") {
                    CollectionRail(
                        title = group.label,
                        collections = collections,
                        onOpen = onOpenCollection
                    )
                    Spacer(modifier = Modifier.height(26.dp))
                }
            }
        }

        item {
            Text(
                text = "Track counts and artwork come from the results Dhun can reach right now — " +
                    "these are editorial collections, not licensed chart positions.",
                color = palette.textTertiary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            if (!NetworkMonitor.isOnlineNow()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Offline — showing only what these collections already hold.",
                        color = palette.textTertiary,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartHeroCard(
    collection: ChartCollection,
    preview: List<Song>,
    isLoading: Boolean,
    onPlay: () -> Unit,
    onOpen: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val shape = RoundedCornerShape(26.dp)
    val backdrop = preview.firstOrNull()
    val blurred = rememberBlurredArtwork(backdrop)
    val artworks = remember(preview) { preview.take(4).map { DownloadManager.artworkModel(it) } }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(244.dp)
            .shadow(
                elevation = 18.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.32f),
                spotColor = palette.accentFill.copy(alpha = 0.22f)
            )
            .clip(shape)
            .background(palette.surfaceVariant)
            .clickable(onClick = onOpen)
    ) {
        if (backdrop != null && blurred != null) {
            AsyncImage(
                model = DownloadManager.highResArtworkModel(backdrop),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.12f
                        scaleY = 1.12f
                        alpha = 0.6f
                    }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to palette.accentFill.copy(alpha = 0.34f),
                        0.42f to Color.Black.copy(alpha = 0.60f),
                        1f to Color.Black.copy(alpha = 0.90f)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .appGlass(
                    shape = shape,
                    isDark = true,
                    tone = GlassTone.UltraThin,
                    tint = Color.Transparent,
                    elevation = 0.dp
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(0.7.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "LIVE CHART",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = if (preview.isNotEmpty()) "${preview.size} picked up" else "Warming up",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(verticalAlignment = Alignment.Bottom) {
                AlbumCoverArtwork(
                    artworks = artworks,
                    isLiked = false,
                    modifier = Modifier
                        .size(78.dp)
                        .shadow(10.dp, RoundedCornerShape(16.dp), clip = false),
                    cornerRadius = 16.dp
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = collection.title,
                        color = Color.White,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = collection.subtitle,
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroActionButton(
                    label = if (isLoading) "Loading" else "Play",
                    isLoading = isLoading,
                    emphasized = true,
                    onClick = onPlay
                )
                HeroActionButton(
                    label = "Open",
                    isLoading = false,
                    emphasized = false,
                    onClick = onOpen
                )
            }
        }
    }
}

@Composable
private fun HeroActionButton(
    label: String,
    isLoading: Boolean,
    emphasized: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val shape = CircleShape
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.95f)

    Row(
        modifier = Modifier
            .height(46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (emphasized) {
                    Modifier
                        .shadow(
                            elevation = 12.dp,
                            shape = shape,
                            clip = false,
                            ambientColor = palette.accentFill.copy(alpha = 0.40f),
                            spotColor = palette.accentFill.copy(alpha = 0.30f)
                        )
                        .clip(shape)
                        .background(Brush.horizontalGradient(palette.accentGradient))
                } else {
                    Modifier.appGlass(
                        shape = shape,
                        isDark = true,
                        tone = GlassTone.Regular,
                        tint = Color.White.copy(alpha = 0.06f),
                        elevation = 0.dp
                    )
                }
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !isLoading,
                onClick = onClick
            )
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = if (emphasized) Color.White else AMAccent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
        } else if (emphasized) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            color = if (emphasized) Color.White else palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun CollectionRail(
    title: String,
    collections: List<ChartCollection>,
    onOpen: (ChartCollection) -> Unit
) {
    Column {
        AMSectionHeader(title = title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(collections, key = { it.id }) { collection ->
                CollectionTile(collection = collection, onOpen = onOpen)
            }
        }
    }
}

@Composable
private fun CollectionTile(
    collection: ChartCollection,
    onOpen: (ChartCollection) -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.96f)
    val reducedMotion = rememberReducedMotion()
    val state by CollectionEngine.observe(collection.id).collectAsState()

    LaunchedEffect(collection.id) {
        CollectionEngine.ensurePreview(collection)
        CollectionEngine.warmUp(collection)
    }

    val artworks = remember(state.tracks) {
        state.tracks.take(4).map { DownloadManager.artworkModel(it) }
    }
    val hasArtwork = state.tracks.isNotEmpty()
    val shimmer = rememberInfiniteTransition(label = "tileShimmer")
    val shimmerAlpha by shimmer.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (reducedMotion) 0 else 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tileShimmerAlpha"
    )

    Column(
        modifier = Modifier
            .width(140.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = { onOpen(collection) }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .shadow(9.dp, RoundedCornerShape(20.dp), clip = false)
                .clip(RoundedCornerShape(20.dp))
                .background(placeholderBrush(collection.id, palette.accentGradient))
        ) {
            AnimatedContent(
                targetState = hasArtwork,
                transitionSpec = {
                    fadeIn(tween(if (reducedMotion) 0 else 320)) togetherWith
                        fadeOut(tween(if (reducedMotion) 0 else 160))
                },
                label = "tileCover"
            ) { ready ->
                if (ready) {
                    AlbumCoverArtwork(
                        artworks = artworks,
                        isLiked = false,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 20.dp
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = if (reducedMotion) 1f else shimmerAlpha },
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = Color.White.copy(alpha = 0.85f),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.52f to Color.Black.copy(alpha = 0.10f),
                            1f to Color.Black.copy(alpha = 0.78f)
                        )
                    )
            )

            Text(
                text = collection.title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    state.tracks.isEmpty() -> when {
                        state.isLoading -> "Loading…"
                        state.unavailable -> "Needs connection"
                        state.sourceEmpty -> "Tap to retry"
                        else -> "Tap to load"
                    }
                    !state.isComplete -> "Filling…"
                    else -> "${state.tracks.size} tracks"
                },
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier.size(15.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = collection.subtitle,
            color = palette.textTertiary,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun placeholderBrush(collectionId: String, gradient: List<Color>): Brush {
    val rotation = collectionId.hashCode().let { (it % gradient.size + gradient.size) % gradient.size }
    val ordered = buildList {
        for (index in gradient.indices) {
            add(gradient[(rotation + index) % gradient.size])
        }
    }
    return Brush.linearGradient(ordered)
}
