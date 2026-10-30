package com.sangeet.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.image.ArtworkPalette
import com.sangeet.music.image.rememberArtworkPalette
import com.sangeet.music.image.rememberBlurredArtwork
import com.sangeet.music.lyrics.LyricsContent
import com.sangeet.music.lyrics.LyricsLoad
import com.sangeet.music.lyrics.LyricsRepository
import com.sangeet.music.lyrics.LyricsSource
import com.sangeet.music.lyrics.SyncedLyricLine
import com.sangeet.music.lyrics.activeLineIndex
import com.sangeet.music.model.Song
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.player.QueueOrigin
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp

private const val MANUAL_SCROLL_PAUSE_MS = 3000L

/** Lyric lines glide to the centre on this time constant: soft, never bouncy. */
private const val GLIDE_TAU_MS = 170f

/** One frame of easing is capped so a stalled frame can't queue a huge jump. */
private const val MAX_FRAME_STEP_MS = 48f

/** Distance from the centre at which a line counts as arrived. */
private const val GLIDE_SETTLE_PX = 1.2f

/** Lyrics sit between two invisible edge lines so the first and last can centre. */
private const val TOP_EDGE_ITEMS = 1

@Composable
fun LyricsScreen(song: Song, onDismiss: () -> Unit) {
    val palette = LocalSangeetColors.current
    val artwork = rememberArtworkPalette(song, palette.isDark)
    val reducedMotion = rememberReducedMotion()
    var attempt by remember(song.id) { mutableIntStateOf(0) }
    var state by remember(song.id) { mutableStateOf<LyricsLoad?>(null) }

    val currentSong by PlayerManager.currentSong.collectAsState()
    val isCurrentSong = currentSong?.id == song.id

    LaunchedEffect(song.id, attempt) {
        state = null
        val liveDuration = if (PlayerManager.currentSong.value?.id == song.id) {
            (PlayerManager.durationMs.value / 1000L).takeIf { it > 0 }
        } else {
            null
        }
        state = LyricsRepository.load(
            song = song,
            durationSeconds = liveDuration ?: song.durationSeconds.takeIf { it > 0 }
        )
    }

    val loaded = state as? LyricsLoad.Loaded
    val badge = when (loaded?.content) {
        is LyricsContent.Synced -> "SYNCED"
        is LyricsContent.Plain -> "PLAIN"
        is LyricsContent.Instrumental -> "INSTRUMENTAL"
        null -> null
    }
    val syncedBadge = loaded?.content is LyricsContent.Synced
    val footer = loaded?.let(::lyricsFooter)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            ) { }
    ) {
        LyricsBackdrop(song = song, artwork = artwork)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            LyricsHeader(
                song = song,
                badge = badge,
                syncedBadge = syncedBadge,
                fromCache = loaded?.fromCache == true,
                onDismiss = onDismiss
            )

            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = state,
                    transitionSpec = {
                        fadeIn(tween(if (reducedMotion) 0 else 320)) togetherWith
                            fadeOut(tween(if (reducedMotion) 0 else 180))
                    },
                    label = "lyricsState"
                ) { current ->
                    when (current) {
                        null -> LyricsLoading()
                        is LyricsLoad.Loaded -> when (val content = current.content) {
                            is LyricsContent.Synced -> SyncedLyricsView(
                                lines = content.lines,
                                isCurrentSong = isCurrentSong,
                                glowColor = artwork.accent,
                                onSeek = { PlayerManager.seekTo(it) },
                                onPlaySong = {
                                    PlayerManager.playSong(song, listOf(song), QueueOrigin.LIBRARY)
                                }
                            )
                            is LyricsContent.Plain -> PlainLyricsView(content.text)
                            is LyricsContent.Instrumental -> LyricsMessage(
                                icon = Icons.Rounded.MusicNote,
                                title = "This track is instrumental",
                                body = "LRCLIB marks this recording as having no vocals.",
                                actionLabel = null,
                                onAction = null
                            )
                        }
                        LyricsLoad.NotFound -> LyricsMessage(
                            icon = Icons.Rounded.Lyrics,
                            title = "Lyrics aren't available for this track",
                            body = "LRCLIB and lyrics.ovh don't index every song. Nothing was invented to fill the gap.",
                            actionLabel = "Try again",
                            onAction = { attempt++ }
                        )
                        LyricsLoad.OfflineNoCache -> LyricsMessage(
                            icon = Icons.Rounded.CloudOff,
                            title = "Lyrics aren't saved offline",
                            body = "Connect to the internet once and these lyrics will be cached on this device.",
                            actionLabel = "Try again",
                            onAction = { attempt++ }
                        )
                    }
                }
            }

            if (isCurrentSong) {
                LyricsPlaybackControls()
            }

            if (footer != null) {
                Text(
                    text = footer,
                    color = palette.textTertiary.copy(alpha = 0.72f),
                    fontSize = 9.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 6.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Artwork-driven backdrop
// ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun LyricsBackdrop(song: Song, artwork: ArtworkPalette) {
    val palette = LocalSangeetColors.current
    val isDark = palette.isDark
    val blurred = rememberBlurredArtwork(song)
    val reducedMotion = rememberReducedMotion()
    val presence by animateFloatAsState(
        targetValue = if (blurred != null) 1f else 0f,
        animationSpec = tween(if (reducedMotion) 0 else 640),
        label = "lyricsArtPresence"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Crossfade(
            targetState = blurred,
            animationSpec = tween(if (reducedMotion) 0 else 640),
            label = "lyricsArtwork"
        ) { bitmap ->
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.30f
                            scaleY = 1.30f
                            // The cover is the page, so it keeps most of itself;
                            // only the lyric band is veiled, and only lightly.
                            alpha = (if (isDark) 0.88f else 0.76f) * presence
                        }
                )
            } else {
                Box(modifier = Modifier.fillMaxSize())
            }
        }

        // Colour bloom pulled from the cover so every track tints its own page.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to artwork.top.copy(alpha = if (isDark) 0.55f else 0.42f),
                        0.30f to artwork.accent.copy(alpha = if (isDark) 0.34f else 0.26f),
                        0.62f to artwork.mid.copy(alpha = if (isDark) 0.26f else 0.20f),
                        1f to artwork.bottom.copy(alpha = if (isDark) 0.40f else 0.32f)
                    )
                )
        )

        // Readability veil: enough lift under the lines to keep them crisp,
        // lighter than the theme wash this page used to bury the art under.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to palette.background.copy(alpha = if (isDark) 0.44f else 0.32f),
                        0.22f to palette.background.copy(alpha = if (isDark) 0.54f else 0.42f),
                        0.50f to palette.background.copy(alpha = if (isDark) 0.66f else 0.54f),
                        0.78f to palette.background.copy(alpha = if (isDark) 0.76f else 0.64f),
                        1f to palette.background.copy(alpha = if (isDark) 0.90f else 0.84f)
                    )
                )
        )
    }
}

@Composable
private fun LyricsHeader(
    song: Song,
    badge: String?,
    syncedBadge: Boolean,
    fromCache: Boolean,
    onDismiss: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val artShape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassIconButton(
            icon = Icons.Rounded.KeyboardArrowDown,
            contentDescription = "Close lyrics",
            onClick = onDismiss,
            size = 42.dp,
            iconSize = 24.dp,
            tint = palette.textPrimary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(52.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = artShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.28f),
                    spotColor = Color.Black.copy(alpha = 0.22f)
                )
                .clip(artShape)
                .background(palette.surface.copy(alpha = if (palette.isDark) 0.72f else 0.55f))
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(20.dp)
            )
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(DownloadManager.artworkModel(song))
                    .crossfade(260)
                    .build(),
                contentDescription = "Artwork for ${song.title}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = if (palette.isDark) 0.18f else 0.55f),
                        shape = artShape
                    )
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = song.title,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = song.artist,
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (badge != null) {
                Spacer(modifier = Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LyricsBadge(text = badge, accent = syncedBadge)
                    if (fromCache) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Saved offline",
                            color = palette.textTertiary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Synced lyrics
// ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun SyncedLyricsView(
    lines: List<SyncedLyricLine>,
    isCurrentSong: Boolean,
    glowColor: Color,
    onSeek: (Long) -> Unit,
    onPlaySong: () -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val progress = PlayerManager.progressMs.collectAsState()
    var lastUserScrollAt by remember { mutableLongStateOf(0L) }

    val activeIndexState = remember(lines, isCurrentSong) {
        derivedStateOf {
            if (isCurrentSong) activeLineIndex(lines, progress.value) else -1
        }
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex =
            activeIndexState.value.coerceAtLeast(0) + TOP_EDGE_ITEMS
    )

    LaunchedEffect(listState, lines, isCurrentSong, reducedMotion) {
        if (!isCurrentSong || lines.isEmpty()) return@LaunchedEffect
        snapshotFlow { activeIndexState.value }
            .distinctUntilChanged()
            .collect { index ->
                if (index < 0) return@collect
                val stillReading =
                    MANUAL_SCROLL_PAUSE_MS - (System.currentTimeMillis() - lastUserScrollAt)
                if (stillReading > 0) delay(stillReading)
                // The line has usually moved on while the hand was down, so the
                // glide targets wherever playback actually got to.
                val live = activeIndexState.value
                if (live < 0 || !isActive) return@collect
                try {
                    glideLineToCentre(listState, live, reducedMotion) {
                        System.currentTimeMillis() - lastUserScrollAt < 350L
                    }
                } catch (_: Exception) {
                    // A touch pre-empts the glide by taking the scroll. Only the
                    // effect's own cancellation should end the watch.
                    if (!isActive) return@collect
                }
            }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Two invisible edge lines replace the old half-screen content padding:
        // the first and last lyric can still reach the centre, and every item
        // offset now shares one coordinate space with the viewport bounds.
        val edge = maxHeight * 0.46f
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(lines) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.any { it.pressed }) {
                                lastUserScrollAt = System.currentTimeMillis()
                            }
                        }
                    }
                }
        ) {
            item(key = "lyricsTopEdge", contentType = "edge") {
                Spacer(modifier = Modifier.height(edge))
            }
            itemsIndexed(
                items = lines,
                key = { index, line -> "${line.timeMs}_$index" }
            ) { index, line ->
                SyncedLyricRow(
                    line = line,
                    index = index,
                    activeIndex = activeIndexState,
                    follow = isCurrentSong,
                    seekable = isCurrentSong,
                    glowColor = glowColor,
                    onSeek = onSeek
                )
            }
            item(key = "lyricsBottomEdge", contentType = "edge") {
                Spacer(modifier = Modifier.height(edge))
            }
        }

        // A Boolean with hysteresis, not a raw distance: the pill would
        // otherwise recompose on every frame of a scroll.
        val driftThresholdPx = with(LocalDensity.current) { 110.dp.toPx() }
        val drifted by remember(driftThresholdPx) {
            derivedStateOf {
                val active = activeIndexState.value
                val delta = abs(listState.centredDeltaPx(active + TOP_EDGE_ITEMS) ?: 0f)
                active >= 0 && delta > driftThresholdPx
            }
        }
        Box(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)) {
            AnimatedContent(
                targetState = if (isCurrentSong) {
                    if (drifted) LyricsDockState.Resume else LyricsDockState.None
                } else {
                    LyricsDockState.Play
                },
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(tween(200)) + slideInVertically(tween(220)) { it }) togetherWith
                            (fadeOut(tween(120)) + slideOutVertically(tween(160)) { it })
                    }
                },
                label = "lyricsDock"
            ) { dock ->
                when (dock) {
                    LyricsDockState.None -> Spacer(modifier = Modifier.height(40.dp))
                    LyricsDockState.Play -> LyricsDockButton(
                        label = "Play to follow along",
                        onClick = onPlaySong
                    )
                    LyricsDockState.Resume -> LyricsDockButton(
                        label = "Back to the current line",
                        onClick = {
                            lastUserScrollAt = 0L
                            scope.launch {
                                glideLineToCentre(
                                    listState,
                                    activeIndexState.value.coerceAtLeast(0),
                                    reducedMotion
                                ) { false }
                            }
                        }
                    )
                }
            }
        }
    }
}

private enum class LyricsDockState { None, Play, Resume }

@Composable
private fun LyricsDockButton(label: String, onClick: () -> Unit) {
    val palette = LocalSangeetColors.current
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.94f)
    val shape = RoundedCornerShape(50)

    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(10.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.28f))
            .appGlass(
                shape = shape,
                isDark = palette.isDark,
                tone = GlassTone.Regular,
                tint = AMAccent.copy(alpha = 0.10f),
                elevation = 0.dp
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 15.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (label.startsWith("Play")) {
                Icons.Rounded.PlayArrow
            } else {
                Icons.Rounded.Lyrics
            },
            contentDescription = null,
            tint = AMAccent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * Eases [lineIndex] to the vertical centre, one frame at a time.
 *
 * `animateScrollToItem` flings with a bouncy default spec and always tops the
 * line at the padding edge, which reads as a step once per line. Moving a fixed
 * fraction of the remaining distance per frame has no bounce and no landing.
 */
private suspend fun glideLineToCentre(
    state: LazyListState,
    lineIndex: Int,
    instant: Boolean,
    heldByUser: () -> Boolean
) {
    val itemIndex = lineIndex + TOP_EDGE_ITEMS
    if (instant) {
        val info = state.layoutInfo
        val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2f
        val height = info.visibleItemsInfo.firstOrNull { it.index == itemIndex }?.size ?: 0
        state.scrollToItem(itemIndex, (centre - height / 2f).toInt().coerceAtLeast(0))
        return
    }

    var previousFrameNs = 0L
    var lastDelta = Float.NaN
    var stalledFrames = 0
    repeat(240) {
        // Checked before anything moves: a finger on the list always wins.
        if (heldByUser()) return
        val frameNs = withFrameNanos { it }
        val elapsedMs = if (previousFrameNs == 0L) {
            16f
        } else {
            ((frameNs - previousFrameNs) / 1_000_000f).coerceAtMost(MAX_FRAME_STEP_MS)
        }
        previousFrameNs = frameNs

        val delta = state.centredDeltaPx(itemIndex)
        when {
            delta == null -> state.scrollToItem(itemIndex)
            abs(delta) < GLIDE_SETTLE_PX -> return
            else -> {
                // A frame of easing is expected to close roughly a tenth of the
                // gap. When it closes nothing the list is against its end or a
                // gesture won the scroll, and pushing further is pointless.
                val progressed = lastDelta.isNaN() || abs(delta) < abs(lastDelta) * 0.95f
                stalledFrames = if (progressed) 0 else stalledFrames + 1
                lastDelta = delta
                if (stalledFrames >= 3) return
                val step = delta * (1f - exp(-elapsedMs / GLIDE_TAU_MS))
                state.scroll(MutatePriority.Default) { scrollBy(step) }
            }
        }
    }
}

/** Signed distance from the middle of the box, or null while the line is off screen. */
private fun LazyListState.centredDeltaPx(itemIndex: Int): Float? {
    val info: LazyListLayoutInfo = layoutInfo
    if (info.viewportEndOffset <= info.viewportStartOffset) return null
    val item = info.visibleItemsInfo.firstOrNull { it.index == itemIndex } ?: return null
    val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    return item.offset + item.size / 2f - centre
}

@Composable
private fun SyncedLyricRow(
    line: SyncedLyricLine,
    index: Int,
    activeIndex: State<Int>,
    follow: Boolean,
    seekable: Boolean,
    glowColor: Color,
    onSeek: (Long) -> Unit
) {
    val palette = LocalSangeetColors.current
    val reducedMotion = rememberReducedMotion()
    val distanceState = remember(activeIndex, index) {
        derivedStateOf {
            val current = activeIndex.value
            when {
                // Instrumental intro: nothing has been reached yet, so the line
                // that is about to arrive stays legible instead of matching the
                // rest of the page at 26%.
                current < 0 -> if (index == 0) 2 else 5
                else -> abs(index - current)
            }
        }
    }
    val isActive = follow && distanceState.value == 0

    // Nothing plays this track, so nothing is "the current line" — every line is
    // simply readable. Before this, a song opened from Home rendered every line
    // at 26% and the page looked broken.
    val targetAlpha = when {
        !follow -> 0.92f
        distanceState.value == 0 -> 1f
        distanceState.value == 1 -> 0.62f
        distanceState.value == 2 -> 0.46f
        distanceState.value == 3 -> 0.34f
        else -> 0.26f
    }
    val lineAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(if (reducedMotion) 0 else 320),
        label = "lyricAlpha"
    )
    // Weight never changes: a discrete Medium→Bold swap reflows the glyphs in
    // the middle of the transition, which is the one jump this line had left.
    val lineScale by animateFloatAsState(
        targetValue = if (isActive) 1.06f else 1f,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.85f, stiffness = 260f)
        },
        label = "lyricScale"
    )
    val lineColor by animateColorAsState(
        targetValue = when {
            !follow -> palette.textPrimary
            isActive -> palette.textPrimary
            else -> palette.textSecondary
        },
        animationSpec = tween(if (reducedMotion) 0 else 320),
        label = "lyricColor"
    )
    // Stays in the tree and fades out; it used to be composed only while active,
    // so the halo blinked off the instant a line lost focus.
    val glowAlpha by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(
            when {
                reducedMotion -> 0
                isActive -> 420
                else -> 620
            }
        ),
        label = "lyricGlow"
    )

    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay((index.coerceAtMost(12) * 24L))
        appeared = true
    }
    val appear by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(if (reducedMotion) 0 else 420),
        label = "lyricAppear"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = seekable) { onSeek(line.timeMs) }
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        if (glowAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(92.dp)
                    .graphicsLayer { alpha = glowAlpha }
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                glowColor.copy(alpha = 0.20f),
                                glowColor.copy(alpha = 0.06f),
                                Color.Transparent
                            )
                        ),
                        shape = RoundedCornerShape(50)
                    )
            )
        }
        Text(
            text = line.text,
            color = lineColor,
            fontSize = 21.sp,
            lineHeight = 31.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 38.dp)
                .graphicsLayer {
                    val a = appear * lineAlpha
                    alpha = a
                    scaleX = lineScale
                    scaleY = lineScale
                    translationY = (1f - appear) * 14.dp.toPx()
                }
        )
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Playback controls
// ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun LyricsPlaybackControls() {
    val palette = LocalSangeetColors.current
    val isPlaying by PlayerManager.isPlaying.collectAsState()
    val isLoading by PlayerManager.isLoading.collectAsState()
    val shape = RoundedCornerShape(28.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .appGlass(
                shape = shape,
                isDark = palette.isDark,
                tone = GlassTone.Thick,
                tint = palette.surface.copy(alpha = if (palette.isDark) 0.42f else 0.52f),
                elevation = 16.dp
            )
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        LyricsSeekBar()

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            LyricsControlButton(
                icon = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous",
                onClick = { PlayerManager.playPrevious(userInitiated = true) }
            )
            Spacer(modifier = Modifier.width(24.dp))
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .shadow(
                        elevation = 12.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = AMAccent.copy(alpha = 0.45f),
                        spotColor = AMAccent.copy(alpha = 0.35f)
                    )
                    .clip(CircleShape)
                    .background(Brush.linearGradient(palette.accentGradient))
                    .clickable(
                        indication = null,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        onClick = { PlayerManager.togglePlayPause() }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White,
                        strokeWidth = 2.2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(24.dp))
            LyricsControlButton(
                icon = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                onClick = { PlayerManager.playNext(userInitiated = true) }
            )
        }
    }
}

@Composable
private fun LyricsControlButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.9f)
    Box(
        modifier = Modifier
            .size(46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.textPrimary.copy(alpha = 0.88f),
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
private fun LyricsSeekBar() {
    val palette = LocalSangeetColors.current
    val accent = AMAccent
    val progressMs by PlayerManager.progressMs.collectAsState()
    val durationMs by PlayerManager.durationMs.collectAsState()
    var scrubFraction by remember { mutableFloatStateOf(-1f) }
    val enabled = durationMs > 0
    val liveFraction = if (enabled) {
        (progressMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val fraction = if (scrubFraction >= 0f) scrubFraction else liveFraction
    val thumbScale by animateFloatAsState(
        targetValue = if (scrubFraction >= 0f) 1.35f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "lyricsThumb"
    )
    val shownMs = (fraction * durationMs).toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .semantics {
                    contentDescription = "Playback position"
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress { target ->
                        if (!enabled) return@setProgress false
                        PlayerManager.seekTo((target.coerceIn(0f, 1f) * durationMs).toLong())
                        true
                    }
                }
                .pointerInput(enabled, durationMs) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        scrubFraction = (down.position.x / width).coerceIn(0f, 1f)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            scrubFraction = (change.position.x / width).coerceIn(0f, 1f)
                            change.consume()
                        }
                        scrubFraction.takeIf { it >= 0f }?.let {
                            PlayerManager.seekTo((it * durationMs).toLong())
                        }
                        scrubFraction = -1f
                    }
                }
        ) {
            val centerY = size.height / 2f
            val trackHeight = 3.5.dp.toPx()
            val corner = CornerRadius(trackHeight / 2f)
            val width = size.width
            val activeWidth = (width * fraction).coerceIn(0f, width)
            drawRoundRect(
                color = palette.textTertiary.copy(alpha = 0.22f),
                topLeft = Offset(0f, centerY - trackHeight / 2f),
                size = Size(width, trackHeight),
                cornerRadius = corner
            )
            if (activeWidth > 0.5f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(palette.accentGradient),
                    topLeft = Offset(0f, centerY - trackHeight / 2f),
                    size = Size(activeWidth, trackHeight),
                    cornerRadius = corner
                )
            }
            val thumbRadius = 6.dp.toPx() * thumbScale
            val thumbX = (width * fraction).coerceIn(thumbRadius, width - thumbRadius)
            drawCircle(
                color = accent.copy(alpha = 0.22f),
                radius = thumbRadius + 5.dp.toPx(),
                center = Offset(thumbX, centerY)
            )
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = Offset(thumbX, centerY)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatPlaybackTime(shownMs),
                color = palette.textTertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp
            )
            Text(
                text = formatPlaybackTime(durationMs.coerceAtLeast(0L)),
                color = palette.textTertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp
            )
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Plain text, messages, loading
// ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun PlainLyricsView(text: String) {
    val palette = LocalSangeetColors.current
    val lines = remember(text) {
        text.replace("\r\n", "\n").split('\n')
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 30.dp, vertical = 24.dp)
    ) {
        itemsIndexed(
            items = lines,
            key = { index, _ -> index }
        ) { _, line ->
            if (line.isBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
            } else {
                Text(
                    text = line,
                    color = palette.textSecondary,
                    fontSize = 19.sp,
                    lineHeight = 29.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun LyricsLoading() {
    val palette = LocalSangeetColors.current
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = AMAccent, strokeWidth = 2.5.dp)
            Spacer(modifier = Modifier.height(14.dp))
            Text("Finding the words…", color = palette.textSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun LyricsMessage(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String?,
    onAction: (() -> Unit)?
) {
    val palette = LocalSangeetColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(palette.accentFill.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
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
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(10.dp))
                TextButton(onClick = onAction) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = AMAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = actionLabel,
                        color = AMAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsBadge(text: String, accent: Boolean) {
    val palette = LocalSangeetColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (accent) {
                    palette.accentFill.copy(alpha = 0.16f)
                } else {
                    palette.surfaceElevated.copy(alpha = 0.55f)
                }
            )
            .border(
                width = 0.5.dp,
                color = if (accent) AMAccent.copy(alpha = 0.35f) else palette.separator,
                shape = RoundedCornerShape(50)
            )
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = if (accent) AMAccent else palette.textSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp
        )
    }
}

private fun lyricsFooter(loaded: LyricsLoad.Loaded): String {
    val base = when (val content = loaded.content) {
        is LyricsContent.Synced -> when (content.source) {
            LyricsSource.LRCLIB -> "Synced lyrics via LRCLIB"
            LyricsSource.LYRICS_OVH -> "Lyrics via lyrics.ovh"
        }
        is LyricsContent.Plain -> when (content.source) {
            LyricsSource.LRCLIB -> "Lyrics via LRCLIB · not time-synced"
            LyricsSource.LYRICS_OVH -> "Lyrics via lyrics.ovh · not time-synced"
        }
        is LyricsContent.Instrumental -> "Marked instrumental by ${content.source.displayName}"
    }
    return if (loaded.fromCache) "$base · saved on this device" else base
}
