package com.sangeet.music.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * Drives the dock (nav bar + mini player) directly from scroll distance.
 *
 * [progress] runs from 0 (fully open) to 1 (fully tucked away) and tracks the
 * finger continuously instead of flipping a boolean at a threshold: scrolling
 * down folds the dock away, scrolling up unfolds it, and stopping halfway
 * leaves it halfway folded. Only distance the list actually consumed counts,
 * so a short list or overscroll can never tuck the dock away. Reaching the top
 * always restores it.
 */
class NavScrollState(density: Density) {
    private val collapseDistancePx = with(density) { 150.dp.toPx() }

    var progress by mutableFloatStateOf(0f)
        private set

    fun reset() {
        progress = 0f
    }

    fun connection(isAtTop: () -> Boolean): NestedScrollConnection =
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Upward travel unfolds immediately, before the list consumes it.
                if (available.y > 0f) {
                    if (isAtTop()) {
                        reset()
                    } else {
                        progress = (progress - available.y / collapseDistancePx).coerceIn(0f, 1f)
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (consumed.y < 0f) {
                    progress = (progress + (-consumed.y) / collapseDistancePx).coerceIn(0f, 1f)
                }
                return Offset.Zero
            }
        }
}

@Composable
fun rememberNavScrollConnection(
    navScrollState: NavScrollState,
    isAtTop: () -> Boolean
): NestedScrollConnection {
    val atTop by remember { derivedStateOf(isAtTop) }
    // Stops restore the dock even when the upward gesture ran out of list to consume.
    LaunchedEffect(atTop) {
        if (atTop) navScrollState.reset()
    }
    return remember(navScrollState) { navScrollState.connection { atTop } }
}
