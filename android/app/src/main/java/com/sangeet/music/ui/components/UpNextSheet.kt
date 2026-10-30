package com.sangeet.music.ui.components

import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.download.DownloadStatus
import com.sangeet.music.download.NetworkMonitor
import com.sangeet.music.model.Song
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors
import android.view.View

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun UpNextSheet(onDismiss: () -> Unit) {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val queue by PlayerManager.queue.collectAsState()
    val currentIndex by PlayerManager.currentIndex.collectAsState()
    val currentSong by PlayerManager.currentSong.collectAsState()
    val isPlaying by PlayerManager.isPlaying.collectAsState()
    val downloadedIds by DownloadManager.downloadedIds.collectAsState()
    val downloadStates by DownloadManager.downloadStates.collectAsState()

    val upNext = remember(queue, currentIndex) {
        if (currentIndex >= 0) queue.drop(currentIndex + 1) else queue
    }
    val activeDownloads = queue.count { song ->
        val status = downloadStates[song.id]?.status
        status == DownloadStatus.QUEUED || status == DownloadStatus.DOWNLOADING
    }
    val density = LocalDensity.current
    val view = LocalView.current
    val reducedMotion = rememberReducedMotion()
    val defaultRowHeightPx = with(density) { 68.dp.toPx() }
    val drag = remember { QueueDragState() }

    val rowKeys = remember(upNext) {
        val seen = HashMap<String, Int>()
        upNext.map { song ->
            val occurrence = (seen[song.id] ?: 0) + 1
            seen[song.id] = occurrence
            "${song.id}#$occurrence"
        }
    }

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
                .fillMaxHeight(0.84f)
                .appGlass(
                    shape = sheetShape,
                    isDark = palette.isDark,
                    tone = GlassTone.UltraThick,
                    // Queue rows sit over a busy player; keep the panel solid
                    // enough that titles and artwork stay crisp.
                    tint = palette.surface.copy(alpha = if (palette.isDark) 0.78f else 0.88f),
                    elevation = 0.dp
                )
                .padding(bottom = 16.dp)
        ) {
            GlassDragHandle(modifier = Modifier.align(Alignment.CenterHorizontally))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Queue",
                        color = palette.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp
                    )
                    Text(
                        text = when {
                            upNext.isEmpty() -> "Nothing upcoming"
                            activeDownloads > 0 -> "${upNext.size} up next · $activeDownloads downloading"
                            else -> "${upNext.size} song${if (upNext.size == 1) "" else "s"} up next"
                        },
                        color = palette.textSecondary,
                        fontSize = 13.sp
                    )
                }
                if (queue.isNotEmpty()) {
                    GlassIconButton(
                        icon = Icons.Rounded.Download,
                        contentDescription = "Download queue",
                        onClick = {
                            val added = DownloadManager.enqueueAll(queue)
                            val message = when {
                                added > 0 && NetworkMonitor.isOnlineNow() ->
                                    "Downloading $added song${if (added == 1) "" else "s"}"
                                added > 0 ->
                                    "Queued $added song${if (added == 1) "" else "s"} · downloads when online"
                                queue.all { downloadedIds.contains(it.id) } -> "Every queue song is downloaded"
                                else -> "Queue downloads already in progress"
                            }
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        },
                        size = 40.dp,
                        iconSize = 18.dp,
                        tint = AMAccent,
                        tone = GlassTone.UltraThin,
                        tintColor = AMAccent.copy(alpha = 0.10f),
                        elevation = 0.dp
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                }
                if (upNext.isNotEmpty()) {
                    TextButton(onClick = { PlayerManager.clearQueue() }) {
                        Text("Clear", color = AMAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (currentSong != null) {
                Text(
                    text = "NOW PLAYING",
                    color = palette.textTertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .appGlass(
                            shape = RoundedCornerShape(18.dp),
                            isDark = palette.isDark,
                            tone = GlassTone.Regular,
                            tint = AMAccent.copy(alpha = 0.08f),
                            elevation = 0.dp
                        )
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = DownloadManager.artworkModel(currentSong!!),
                        contentDescription = null,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .liquidGlassOverlay(RoundedCornerShape(10.dp), palette.isDark, gloss = 0.15f),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentSong!!.title,
                            color = AMAccent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = currentSong!!.artist,
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isPlaying) {
                        Spacer(modifier = Modifier.width(6.dp))
                        EqualizerWaveBars()
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    IconButton(
                        onClick = { PlayerManager.togglePlayPause() },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                thickness = 0.5.dp,
                color = palette.separator
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "UP NEXT",
                    color = palette.textTertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp
                )
                if (upNext.size > 1) {
                    Text(
                        text = "Drag the handle to reorder",
                        color = palette.textTertiary,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (upNext.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassBox(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 24.dp,
                        tone = GlassTone.Thin
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp, vertical = 30.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Nothing up next",
                                color = palette.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = "Play an album or use a song's menu to add it to the queue.",
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        bottom = 20.dp
                    )
                ) {
                    itemsIndexed(upNext, key = { index, _ -> rowKeys[index] }) { relativeIndex, song ->
                        val absoluteIndex = currentIndex + 1 + relativeIndex
                        val rowKey = rowKeys[relativeIndex]
                        val isDragging = drag.activeKey == rowKey
                        QueueRow(
                            song = song,
                            position = relativeIndex + 1,
                            isDragging = isDragging,
                            drag = drag,
                            shiftModifier = if (isDragging || reducedMotion) {
                                Modifier
                            } else {
                                Modifier.animateItemPlacement()
                            },
                            onClick = { PlayerManager.playQueueIndex(absoluteIndex) },
                            onRemove = { PlayerManager.removeQueueIndex(absoluteIndex) },
                            dragHandleModifier = Modifier.queueDragHandle(
                                rowKey = rowKey,
                                drag = drag,
                                defaultRowHeightPx = defaultRowHeightPx,
                                view = view
                            )                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueRow(
    song: Song,
    position: Int,
    isDragging: Boolean,
    drag: QueueDragState,
    shiftModifier: Modifier,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    dragHandleModifier: Modifier
) {
    val palette = LocalSangeetColors.current
    val accent = AMAccent
    val reducedMotion = rememberReducedMotion()
    val rowShape = RoundedCornerShape(16.dp)
    val lift by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "queueRowLift"
    )
    // 1:1 with the finger while held; springs the rest of the way home on release.
    val travel by animateFloatAsState(
        targetValue = if (isDragging) drag.offsetPx else 0f,
        animationSpec = when {
            isDragging || reducedMotion -> tween(0)
            else -> spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium)
        },
        label = "queueRowTravel"
    )

    Box(
        modifier = shiftModifier
            .onSizeChanged { size ->
                if (size.height > 0) drag.rowHeightPx = size.height.toFloat()
            }
            .zIndex(if (isDragging || lift > 0.001f) 1f else 0f)
            .graphicsLayer {
                shape = rowShape
                clip = false
                translationY = travel
                val scale = 1f + 0.035f * lift
                scaleX = scale
                scaleY = scale
                shadowElevation = 16.dp.toPx() * lift
                ambientShadowColor = Color.Black.copy(alpha = 0.45f)
                spotShadowColor = accent.copy(alpha = 0.30f)
            }
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = lift }
                .appGlass(
                    shape = rowShape,
                    isDark = palette.isDark,
                    tone = GlassTone.Regular,
                    tint = accent.copy(alpha = 0.10f),
                    elevation = 0.dp
                )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(vertical = 2.dp)
                .clickable(onClick = onClick)
                .padding(start = 8.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = DownloadManager.artworkModel(song),
                contentDescription = null,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .liquidGlassOverlay(RoundedCornerShape(9.dp), palette.isDark, gloss = 0.15f),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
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
            }
            Text(
                text = "$position",
                color = palette.textTertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Box(
                modifier = dragHandleModifier
                    .size(44.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Reorder ${song.title}",
                    tint = if (isDragging) AMAccent else palette.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove ${song.title} from queue",
                    tint = palette.textTertiary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

/**
 * Live drag state for one queue row. The offset lives in a float state that is
 * only read inside a graphicsLayer block, so a drag frame updates the layer
 * instead of recomposing the sheet.
 */
private class QueueDragState {
    var activeKey: String? by mutableStateOf(null)
    var offsetPx: Float by mutableFloatStateOf(0f)
    var rowHeightPx: Float by mutableFloatStateOf(0f)

    fun pitch(defaultPx: Float): Float =
        if (rowHeightPx > 0f) rowHeightPx else defaultPx

    fun reset() {
        activeKey = null
        offsetPx = 0f
    }
}

private fun List<Song>.indexOfOccurrence(id: String, occurrence: Int): Int {
    var seen = 0
    for (index in indices) {
        if (this[index].id == id) {
            seen++
            if (seen == occurrence) return index
        }
    }
    return -1
}

private fun Modifier.queueDragHandle(
    rowKey: String,
    drag: QueueDragState,
    defaultRowHeightPx: Float,
    view: View
): Modifier {
    val songId = rowKey.substringBeforeLast('#')
    val occurrence = rowKey.substringAfterLast('#').toIntOrNull() ?: 1
    return this.pointerInput(rowKey) {
        detectDragGestures(
            onDragStart = {
                drag.activeKey = rowKey
                drag.offsetPx = 0f
                view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
            },
            onDrag = { change, dragAmount ->
                change.consume()
                val pitch = drag.pitch(defaultRowHeightPx)
                val next = drag.offsetPx + dragAmount.y
                val queue = PlayerManager.queue.value
                val current = PlayerManager.currentIndex.value
                val lastRelative = queue.size - current - 2
                if (current < 0 || lastRelative < 1) {
                    drag.offsetPx = next.coerceIn(-pitch, pitch)
                    return@detectDragGestures
                }
                val fromRelative = queue.subList(current + 1, queue.size)
                    .indexOfOccurrence(songId, occurrence)
                if (fromRelative < 0) {
                    drag.reset()
                    return@detectDragGestures
                }
                val steps = (next / pitch).toInt()
                val toRelative = (fromRelative + steps).coerceIn(0, lastRelative)
                val moved = toRelative - fromRelative
                if (moved != 0) {
                    PlayerManager.moveQueueItem(current + 1 + fromRelative, current + 1 + toRelative)
                    drag.offsetPx = next - moved * pitch
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                } else {
                    val atEnd = steps > 0 && fromRelative >= lastRelative
                    val atStart = steps < 0 && fromRelative <= 0
                    drag.offsetPx = when {
                        atEnd -> pitch * 0.5f
                        atStart -> -pitch * 0.5f
                        else -> next
                    }
                }
            },
            onDragEnd = {
                view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
                drag.reset()
                PlayerManager.persistQueueState()
            },
            onDragCancel = {
                drag.reset()
                PlayerManager.persistQueueState()
            }
        )
    }
}
