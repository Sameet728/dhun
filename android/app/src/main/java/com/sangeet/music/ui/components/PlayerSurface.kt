package com.sangeet.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Airplay
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.image.rememberArtworkPalette
import com.sangeet.music.image.rememberBlurredArtwork
import com.sangeet.music.model.Song
import com.sangeet.music.player.AudioDeviceHelper
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.AMAccentFill
import com.sangeet.music.ui.theme.LocalSangeetColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A single surface that is both the mini player and the full Now Playing screen.
 * Its height, position, artwork, typography and background are all derived from
 * [expansion], so a finger drag continuously morphs one layout into the other.
 */
@Composable
fun NowPlayingSurface(
    song: Song?,
    isPlaying: Boolean,
    isLoading: Boolean,
    expansion: Animatable<Float, *>,
    dockProgress: () -> Float,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onOptionsClick: (Song) -> Unit,
    onLyricsClick: (Song) -> Unit,
    onQueueClick: () -> Unit
) {
    if (song == null) return

    val palette = LocalSangeetColors.current
    val isDark = palette.isDark
    val glassEnabled = LocalGlassEnabled.current
    val reducedMotion = rememberReducedMotion()
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val isShuffle by PlayerManager.isShuffle.collectAsState()
    val repeatMode by PlayerManager.repeatMode.collectAsState()
    val favoriteIds by PlayerManager.favoriteSongIds.collectAsState()
    val queue by PlayerManager.queue.collectAsState()
    val currentIndex by PlayerManager.currentIndex.collectAsState()
    val playbackSpeed by PlayerManager.playbackSpeed.collectAsState()
    var speedSheetOpen by remember { mutableStateOf(false) }
    val upNextCount = (queue.size - currentIndex - 1).coerceAtLeast(0)

    val artwork = rememberArtworkPalette(song, isDark)
    val blurredArtwork = rememberBlurredArtwork(song)
    val backdropPresence by animateFloatAsState(
        targetValue = if (blurredArtwork != null) 1f else 0f,
        animationSpec = tween(if (reducedMotion) 0 else 500),
        label = "backdropPresence"
    )
    val fadeSpec = tween<Color>(if (reducedMotion) 0 else 400)
    val gradientTop by animateColorAsState(artwork.top, fadeSpec, label = "artTop")
    val gradientMid by animateColorAsState(artwork.mid, fadeSpec, label = "artMid")
    val gradientBottom by animateColorAsState(artwork.bottom, fadeSpec, label = "artBottom")

    val audioDeviceName by produceState(
        initialValue = AudioDeviceHelper.getCurrentAudioDeviceName(context)
    ) {
        snapshotFlow { expansion.value > 0.5f }.collectLatest { expanded ->
            if (!expanded) return@collectLatest
            while (true) {
                val name = AudioDeviceHelper.getCurrentAudioDeviceName(context)
                if (name != value) value = name
                delay(4_000L)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val p = expansion.value.coerceIn(0f, 1f)
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

        val navHeight = 56.dp
        val navMargin = 10.dp
        val miniHeight = 68.dp
        val collapsedBottom = screenHeight - navInset - navHeight - navMargin - 8.dp
        val collapsedTop = collapsedBottom - miniHeight
        val surfaceTop = lerp(collapsedTop, 0.dp, p)
        val surfaceHeight = lerp(collapsedBottom, screenHeight, p) - surfaceTop
        val dragRangePx = with(density) { collapsedTop.toPx() }.coerceAtLeast(1f)
        val shapeRadius = lerp(24.dp, 0.dp, smoothstep(0.15f, 0.9f, p))
        val shape = RoundedCornerShape(shapeRadius)

        val fullAlpha = smoothstep(0.24f, 0.64f, p)
        val contentAlpha = smoothstep(0.34f, 0.78f, p)

        // Square hero art, capped by width, height and an absolute 340dp.
        val artMax = with(density) {
            minOf(
                (screenWidth - 56.dp).toPx(),
                340.dp.toPx(),
                (screenHeight - 470.dp).toPx().coerceAtLeast(170.dp.toPx())
            ).coerceAtLeast(160.dp.toPx()).toDp()
        }
        val artEase = smoothstep(0.02f, 0.82f, p)
        val artSize = lerp(52.dp, artMax, artEase)
        val artTopFull = statusInset + 64.dp
        val artX = lerp(10.dp, (screenWidth - artSize) / 2, smoothstep(0f, 0.72f, p))
        val surfaceInset = lerp(14.dp, 0.dp, smoothstep(0f, 0.24f, p))
        val artY = lerp(8.dp, artTopFull, smoothstep(0f, 0.72f, p))
        val artShape = RoundedCornerShape(lerp(10.dp, 22.dp, p))

        val headerHeight = lerp(miniHeight, statusInset + 60.dp, smoothstep(0.1f, 0.8f, p))
        val infoTop = artTopFull + artMax + 18.dp
        // The mini bar drops into the strip the nav bar gives up while scrolling.
        val miniDockShift = navHeight + navMargin + 4.dp

        // A short pull is enough to commit: the surface follows the finger 1:1,
        // then a 32dp travel (or a gentle flick) finishes the animation.
        var dragDistancePx by remember { mutableFloatStateOf(0f) }
        val dragCommitPx = with(density) { 32.dp.toPx() }
        val dragModifier = Modifier.draggable(
            orientation = Orientation.Vertical,
            state = rememberDraggableState { delta ->
                dragDistancePx += delta
                // Unconfined so the new value lands in the same event instead of
                // waiting on a main-thread dispatch: the surface tracks the
                // finger with no frame of lag behind it.
                scope.launch(Dispatchers.Unconfined) {
                    expansion.snapTo(
                        (expansion.value - delta / dragRangePx).coerceIn(0f, 1f)
                    )
                }
            },
            onDragStarted = {
                dragDistancePx = 0f
                scope.launch { expansion.stop() }
            },
            onDragStopped = { velocity ->
                val target = when {
                    velocity > 520f -> 0f
                    velocity < -520f -> 1f
                    dragDistancePx > dragCommitPx -> 0f
                    dragDistancePx < -dragCommitPx -> 1f
                    else -> if (expansion.value > 0.5f) 1f else 0f
                }
                val initialVelocity = (-velocity / dragRangePx).coerceIn(-8f, 8f)
                scope.launch {
                    expansion.animateTo(
                        targetValue = target,
                        animationSpec = spring(
                            dampingRatio = if (target > expansion.value) 0.88f else 0.92f,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        initialVelocity = initialVelocity
                    )
                }
            }
        )

        // Each part of the surface fades on its own window of the gesture. The
        // lambdas read the animation value in the layer phase, so a drag frame
        // costs a layer update rather than a recomposition of the content below.
        val backdropAlphaOf = remember(expansion) {
            { smoothstep(0.24f, 0.64f, expansion.value.coerceIn(0f, 1f)) }
        }
        val miniAlphaOf = remember(expansion) {
            { 1f - smoothstep(0.06f, 0.32f, expansion.value.coerceIn(0f, 1f)) }
        }
        val fullHeaderAlphaOf = remember(expansion) {
            { smoothstep(0.24f, 0.64f, expansion.value.coerceIn(0f, 1f)) }
        }
        val contentAlphaOf = remember(expansion) {
            { smoothstep(0.34f, 0.78f, expansion.value.coerceIn(0f, 1f)) }
        }
        val openSpeedSheet = remember { { speedSheetOpen = true } }
        // The hero box animates from 52dp to artMax, so letting Coil pick its decode
        // size from the layout makes it decode for whichever size composed first —
        // the collapsed strip — and the expanded player then scales that up. Pin the
        // decode to the largest the box ever reaches.
        val heroDecodePx = remember(density, artMax) { with(density) { artMax.roundToPx() } }
        val heroRequest = remember(song.id, context, heroDecodePx) {
            ImageRequest.Builder(context)
                .data(DownloadManager.highResArtworkModel(song))
                .size(heroDecodePx)
                .crossfade(320)
                .build()
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset {
                    IntOffset(0, with(density) { surfaceTop.toPx().roundToInt() })
                }
                .height(surfaceHeight)
                .graphicsLayer {
                    translationY = dockProgress().coerceIn(0f, 1f) *
                        miniDockShift.toPx() * (1f - smoothstep(0f, 0.55f, p))
                }
                .padding(horizontal = surfaceInset)
                .then(dragModifier)
                .shadow(
                    elevation = 10.dp + 12.dp * p,
                    shape = shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.28f),
                    spotColor = Color.Black.copy(alpha = 0.24f)
                )
                .clip(shape)
                .background(
                    if (glassEnabled) {
                        palette.surface.copy(alpha = 0.86f + 0.12f * p)
                    } else {
                        palette.surface
                    }
                )
                .then(
                    if (glassEnabled) {
                        Modifier.liquidGlassOverlay(
                            shape = shape,
                            isDark = isDark,
                            gloss = (1f - p) * 0.45f,
                            borderWidth = 0.8.dp
                        )
                    } else {
                        Modifier.border(0.8.dp, palette.separator, shape)
                    }
                )
        ) {
            // Artwork-derived backdrop: one cached, pre-blurred bitmap rather
            // than a live blur, with the animated palette wash above it to keep
            // titles readable. Fades in with the expansion so the collapsed bar
            // keeps its quiet glass surface.
            PlayerBackdrop(
                artwork = blurredArtwork,
                presence = backdropPresence,
                top = gradientTop,
                mid = gradientMid,
                bottom = gradientBottom,
                isDark = isDark,
                reducedMotion = reducedMotion,
                alphaOf = backdropAlphaOf
            )

            // Consume taps on empty player space so the screen behind it cannot
            // receive phantom clicks while the surface is expanded.
            if (p > 0.5f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { }
                )
            }

            // Artwork is one continuous element: thumbnail becomes the hero.
            Box(
                modifier = Modifier
                    .offset(x = artX, y = artY)
                    .size(artSize)
                    .shadow(
                        elevation = if (p > 0.4f) 22.dp else 8.dp,
                        shape = artShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.30f),
                        spotColor = Color.Black.copy(alpha = 0.22f)
                    )
                    .clip(artShape)
                    .clickable(
                        enabled = p < 0.03f,
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { onExpand() }
            ) {
                AsyncImage(
                    model = heroRequest,
                    contentDescription = song.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(
                            width = 0.5.dp,
                            color = Color.White.copy(alpha = if (isDark) 0.16f else 0.55f),
                            shape = artShape
                        )
                )
            }

            // Header: mini row when collapsed, player header when expanded.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(headerHeight)
                    .clickable(
                        enabled = p < 0.03f,
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { onExpand() }
            ) {
                MiniPlayerContent(
                    song = song,
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    alphaOf = miniAlphaOf,
                    onTogglePlay = onTogglePlay,
                    onNext = onNext
                )

                if (fullAlpha > 0.02f) {
                    ExpandedPlayerHeader(
                        song = song,
                        alphaOf = fullHeaderAlphaOf,
                        topInset = statusInset + 4.dp,
                        onCollapse = onCollapse,
                        onOptionsClick = onOptionsClick
                    )
                }
            }

            // Full player: title, scrubber, transport, utilities, up next.
            if (contentAlpha > 0.01f) {
                FullPlayerContent(
                    song = song,
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    isFavorite = favoriteIds.contains(song.id),
                    isShuffle = isShuffle,
                    repeatMode = repeatMode,
                    audioDeviceName = audioDeviceName,
                    playbackSpeed = playbackSpeed,
                    upNextCount = upNextCount,
                    nextSong = queue.getOrNull(currentIndex + 1),
                    topInset = infoTop,
                    bottomInset = navInset + 8.dp,
                    alphaOf = contentAlphaOf,
                    openSpeedSheet = openSpeedSheet,
                    onTogglePlay = onTogglePlay,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onOptionsClick = onOptionsClick,
                    onLyricsClick = onLyricsClick,
                    onQueueClick = onQueueClick
                )
            }

            // Slider-only volume is intentionally not shown: hardware/volume keys
            // control the active audio stream; the output selector remains available.
        }
    }

    if (speedSheetOpen) {
        PlaybackSpeedSheet(
            currentSpeed = playbackSpeed,
            onDismiss = { speedSheetOpen = false }
        )
    }
}

@Composable
private fun PlayerScrubber(
    songId: String,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSangeetColors.current
    val accent = AMAccent
    val progressMs by PlayerManager.progressMs.collectAsState()
    val durationMs by PlayerManager.durationMs.collectAsState()
    var scrubFraction by remember(songId) { mutableFloatStateOf(-1f) }
    val enabled = durationMs > 0
    val liveFraction = if (enabled) {
        (progressMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val fraction = if (scrubFraction >= 0f) scrubFraction else liveFraction
    val thumbScale by animateFloatAsState(
        targetValue = if (scrubFraction >= 0f) 1.25f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "scrubThumb"
    )
    val shownMs = (fraction * durationMs).toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .semantics {
                    contentDescription = "Playback position"
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress { target ->
                        if (!enabled) return@setProgress false
                        onSeek((target.coerceIn(0f, 1f) * durationMs).toLong())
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
                        scrubFraction.takeIf { it >= 0f }?.let { onSeek((it * durationMs).toLong()) }
                        scrubFraction = -1f
                    }
                }
        ) {
            val centerY = size.height / 2f
            val trackHeight = 3.dp.toPx()
            val corner = CornerRadius(trackHeight / 2f)
            val width = size.width
            val activeWidth = (width * fraction).coerceIn(0f, width)
            drawRoundRect(
                color = palette.textTertiary.copy(alpha = 0.24f),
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
                color = accent.copy(alpha = 0.20f),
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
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
                text = "-" + formatPlaybackTime((durationMs - shownMs).coerceAtLeast(0L)),
                color = palette.textTertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp
            )
        }
    }
}

@Composable
private fun PlainIconAction(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.9f)
    Box(
        modifier = Modifier
            .size(44.dp)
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
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun TransportToggle(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.9f)

    Box(
        modifier = Modifier
            .size(44.dp)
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
            tint = if (active) AMAccent else palette.textTertiary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun TransportSkip(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.9f)

    Box(
        modifier = Modifier
            .size(48.dp)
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
            tint = palette.textPrimary,
            modifier = Modifier.size(30.dp)
        )
    }
}

@Composable
private fun PlayButton(
    isPlaying: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.92f)

    Box(
        modifier = Modifier
            .size(64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 14.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = palette.accentFill.copy(alpha = 0.30f),
                spotColor = palette.accentGradient[2].copy(alpha = 0.24f)
            )
            .clip(CircleShape)
            .background(Brush.linearGradient(palette.accentGradient))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.size(26.dp),
                strokeWidth = 2.5.dp
            )
        } else {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
private fun RowScope.UtilityButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    badge: Int = 0,
    active: Boolean = false,
    contentDescription: String = label
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.94f)
    val tint = if (active) AMAccent else palette.textSecondary

    Column(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            if (badge > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 8.dp, y = (-4).dp)
                        .clip(CircleShape)
                        .background(AMAccentFill)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badge.toString(),
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun UpNextRow(
    nextSong: Song?,
    upNextCount: Int,
    isShuffle: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val shape = RoundedCornerShape(16.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.98f)

    val line = when {
        isShuffle && upNextCount > 0 -> "Shuffle is on · $upNextCount waiting"
        nextSong != null -> "${nextSong.title} · ${nextSong.artist}"
        else -> "End of the queue"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .border(0.75.dp, palette.glassBorder, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (nextSong != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .border(0.5.dp, palette.glassBorder, RoundedCornerShape(9.dp))
            ) {
                AsyncImage(
                    model = DownloadManager.artworkModel(nextSong),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            Spacer(modifier = Modifier.width(11.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "UP NEXT",
                color = palette.textTertiary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = line,
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
            contentDescription = "Open queue",
            tint = palette.textTertiary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun MiniPlayerContent(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    alphaOf: () -> Float,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val progressMs by PlayerManager.progressMs.collectAsState()
    val durationMs by PlayerManager.durationMs.collectAsState()
    val progress = if (durationMs > 0) {
        (progressMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .graphicsLayer {
                val alpha = alphaOf()
                this.alpha = alpha
                val hidden = 1f - alpha
                scaleX = 1f - 0.03f * hidden
                scaleY = scaleX
                translationY = -4.dp.toPx() * hidden
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(start = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.width(62.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = palette.textPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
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
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .shadow(
                        elevation = 8.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = AMAccent.copy(alpha = 0.45f),
                        spotColor = AMAccent.copy(alpha = 0.35f)
                    )
                    .clip(CircleShape)
                    .background(Brush.linearGradient(palette.accentGradient))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onTogglePlay
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onNext
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = palette.textPrimary.copy(alpha = 0.82f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, bottom = 7.dp)
                .height(2.5.dp)
                .clip(CircleShape)
                .background(palette.textTertiary.copy(alpha = 0.14f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(palette.accentGradient)
                    )
            )
        }
    }
}

/**
 * Artwork-derived backdrop: one cached, pre-blurred bitmap rather than a live
 * blur, under an animated palette wash that keeps titles readable. Alpha is
 * read in the layer phase so a drag frame never recomposes it.
 */
@Composable
private fun PlayerBackdrop(
    artwork: ImageBitmap?,
    presence: Float,
    top: Color,
    mid: Color,
    bottom: Color,
    isDark: Boolean,
    reducedMotion: Boolean,
    alphaOf: () -> Float
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = alphaOf() }
    ) {
        Crossfade(
            targetState = artwork,
            animationSpec = tween(if (reducedMotion) 0 else 480),
            label = "backdropArt"
        ) { art ->
            if (art != null) {
                Image(
                    bitmap = art,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.08f
                            scaleY = 1.08f
                            alpha = (if (isDark) 0.72f else 0.30f) * presence
                        },
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(modifier = Modifier.fillMaxSize())
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to top.copy(alpha = 1f - 0.55f * presence),
                        0.45f to mid.copy(alpha = 1f - 0.60f * presence),
                        0.78f to bottom.copy(alpha = 1f - 0.10f * presence),
                        1f to bottom
                    )
                )
        )
    }
}

@Composable
private fun ExpandedPlayerHeader(
    song: Song,
    alphaOf: () -> Float,
    topInset: Dp,
    onCollapse: () -> Unit,
    onOptionsClick: (Song) -> Unit
) {
    val palette = LocalSangeetColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = topInset)
            .graphicsLayer {
                val a = alphaOf()
                alpha = a
                translationY = (1f - a) * -8.dp.toPx()
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlainIconAction(
            icon = Icons.Rounded.KeyboardArrowDown,
            contentDescription = "Collapse player",
            tint = palette.textPrimary,
            onClick = onCollapse
        )
        Text(
            text = "NOW PLAYING",
            color = palette.textTertiary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        PlainIconAction(
            icon = Icons.Rounded.MoreVert,
            contentDescription = "More options",
            tint = palette.textPrimary,
            onClick = { onOptionsClick(song) }
        )
    }
}

/**
 * The expanded player's scrollable body: title, scrubber, transport, utilities
 * and up-next. Its own alpha is read in the layer phase, so the drag only
 * updates a transform on an already-composed subtree.
 */
@Composable
private fun FullPlayerContent(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    isFavorite: Boolean,
    isShuffle: Boolean,
    repeatMode: Int,
    audioDeviceName: String,
    playbackSpeed: Float,
    upNextCount: Int,
    nextSong: Song?,
    topInset: Dp,
    bottomInset: Dp,
    alphaOf: () -> Float,
    openSpeedSheet: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onOptionsClick: (Song) -> Unit,
    onLyricsClick: (Song) -> Unit,
    onQueueClick: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalSangeetColors.current
    val reducedMotion = rememberReducedMotion()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .graphicsLayer {
                val a = alphaOf()
                alpha = a
                translationY = (1f - a) * 18.dp.toPx()
            }
    ) {
        Spacer(modifier = Modifier.height(topInset))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(bottom = bottomInset),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedContent(
                    targetState = song,
                    transitionSpec = {
                        val ms = if (reducedMotion) 0 else 240
                        fadeIn(tween(ms)) togetherWith fadeOut(tween(if (reducedMotion) 0 else 110))
                    },
                    label = "nowPlayingText"
                ) { activeSong ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeSong.title,
                                color = palette.textPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.6).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = activeSong.artist,
                                color = palette.textSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        LikeButton(
                            checked = isFavorite,
                            onToggle = { PlayerManager.toggleFavorite(activeSong) },
                            size = 44.dp,
                            iconSize = 23.dp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                PlayerScrubber(
                    songId = song.id,
                    onSeek = onSeek,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TransportToggle(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = if (isShuffle) "Shuffle on" else "Shuffle off",
                    active = isShuffle,
                    onClick = { PlayerManager.toggleShuffle() }
                )
                TransportSkip(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    onClick = onPrevious
                )
                PlayButton(
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    onClick = onTogglePlay
                )
                TransportSkip(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    onClick = onNext
                )
                TransportToggle(
                    icon = if (repeatMode == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = when (repeatMode) {
                        0 -> "Repeat off"
                        1 -> "Repeat all"
                        else -> "Repeat one"
                    },
                    active = repeatMode > 0,
                    onClick = { PlayerManager.toggleRepeat() }
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                UtilityButton(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    label = "Lyrics",
                    onClick = { onLyricsClick(song) }
                )
                UtilityButton(
                    icon = if (audioDeviceName.contains("Speaker", ignoreCase = true)) {
                        Icons.Rounded.Airplay
                    } else {
                        Icons.Rounded.Headphones
                    },
                    label = "Output",
                    onClick = { AudioDeviceHelper.openAudioOutputSwitcher(context) }
                )
                UtilityButton(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "Queue",
                    onClick = onQueueClick,
                    badge = upNextCount
                )
                UtilityButton(
                    icon = Icons.Rounded.Speed,
                    label = if (playbackSpeed == 1f) "Speed" else formatPlaybackSpeed(playbackSpeed),
                    contentDescription = "Playback speed, ${formatPlaybackSpeed(playbackSpeed)}",
                    active = playbackSpeed != 1f,
                    onClick = openSpeedSheet
                )
            }

            UpNextRow(
                nextSong = nextSong,
                upNextCount = upNextCount,
                isShuffle = isShuffle,
                onClick = onQueueClick
            )
        }
    }
}

private fun smoothstep(edge0: Float, edge1: Float, value: Float): Float {
    if (edge0 == edge1) return if (value < edge0) 0f else 1f
    val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun formatPlaybackTime(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSec / 60
    val seconds = totalSec % 60
    return "%d:%02d".format(minutes, seconds)
}
