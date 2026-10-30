package com.sangeet.music.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.ui.Screen
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors

private data class NavItem(
    val screen: Screen,
    val icon: ImageVector,
    val label: String
)

// Four destinations, because Browse and Discover now live inside Home and
// Albums. Anything more and the lens has no room to carry a word.
private val navItems = listOf(
    NavItem(Screen.LISTEN_NOW, Icons.Rounded.Home, "Home"),
    NavItem(Screen.ALBUMS, Icons.Rounded.Album, "Albums"),
    NavItem(Screen.LIBRARY, Icons.Rounded.LibraryMusic, "Library"),
    NavItem(Screen.SEARCH, Icons.Rounded.Search, "Search")
)

private val dockHeight = 56.dp
private val lensWidth = 88.dp
private val lensHeight = 40.dp

/**
 * Floating glass dock with one accent lens that slides between destinations and
 * carries the selected destination's name. Scroll folding and the player
 * retreat stay in the layer phase, so a scroll never recomposes the dock.
 */
@Composable
fun FloatingNavBar(
    currentScreen: Screen,
    expansion: () -> Float,
    dockProgress: () -> Float,
    imeVisible: Boolean,
    modifier: Modifier = Modifier,
    onScreenSelected: (Screen) -> Unit
) {
    val palette = LocalSangeetColors.current
    val view = LocalView.current
    val reducedMotion = rememberReducedMotion()
    val imeAlpha by animateFloatAsState(
        targetValue = if (imeVisible) 0f else 1f,
        animationSpec = tween(if (reducedMotion) 0 else 160),
        label = "navIme"
    )
    val reachable by remember {
        derivedStateOf { dockProgress() < 0.94f && expansion() < 0.25f }
    }
    val enabled = reachable && !imeVisible
    val selectedIndex = navItems.indexOfFirst { it.screen == currentScreen }.coerceAtLeast(0)
    val lensPosition by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "navLens"
    )

    val shape = RoundedCornerShape(dockHeight / 2)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
            .height(dockHeight)
            .graphicsLayer {
                val p = dockProgress().coerceIn(0f, 1f)
                val compact = navSmoothstep(0f, 0.42f, p)
                val retreat = navSmoothstep(0.18f, 1f, p)
                val playerRetreat = navSmoothstep(0.12f, 0.5f, expansion())
                alpha = (imeAlpha * (1f - playerRetreat) *
                    (1f - navSmoothstep(0.72f, 1f, p))).coerceIn(0f, 1f)
                scaleX = 1f - 0.16f * compact
                scaleY = 1f - 0.16f * compact
                translationY = retreat * 118.dp.toPx() + playerRetreat * 96.dp.toPx()
            }
            .appGlass(
                shape = shape,
                isDark = palette.isDark,
                tone = GlassTone.UltraThick,
                tint = AMAccent.copy(alpha = 0.05f),
                elevation = 16.dp
            )
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val slotWidth = maxWidth / navItems.size
            // Narrow phones give each slot under 88dp; the lens then shrinks to
            // stay inside its slot instead of bleeding past the dock edge.
            val lensSize = minOf(lensWidth, slotWidth - 6.dp)
            val lensShape = RoundedCornerShape(lensHeight / 2)
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (slotWidth * (lensPosition + 0.5f) - lensSize / 2).roundToPx(),
                            y = ((dockHeight - lensHeight) / 2).roundToPx()
                        )
                    }
                    .size(lensSize, lensHeight)
                    .shadow(
                        elevation = 12.dp,
                        shape = lensShape,
                        clip = false,
                        ambientColor = AMAccent.copy(alpha = 0.42f),
                        spotColor = AMAccent.copy(alpha = 0.34f)
                    )
                    .clip(lensShape)
                    .background(Brush.linearGradient(palette.accentGradient))
                    .border(0.7.dp, Color.White.copy(alpha = 0.22f), lensShape)
                    .liquidGlassOverlay(lensShape, palette.isDark, gloss = 0.55f, borderWidth = 0.7.dp)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                navItems.forEach { item ->
                    NavDestination(
                        item = item,
                        selected = item.screen == currentScreen,
                        enabled = enabled,
                        reducedMotion = reducedMotion,
                        onClick = {
                            if (enabled && item.screen != currentScreen) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onScreenSelected(item.screen)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavDestination(
    item: NavItem,
    selected: Boolean,
    enabled: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val tint by animateColorAsState(
        targetValue = if (selected) Color.White else palette.textSecondary.copy(alpha = 0.80f),
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMedium),
        label = "navTint"
    )
    // The word waits for the lens to arrive, then fades in; on departure it
    // leaves quickly so the dock never shows two labels mid-travel.
    val labelAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            tween(
                durationMillis = if (selected) 170 else 90,
                delayMillis = if (selected) 100 else 0
            )
        },
        label = "navLabel"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.94f,
        animationSpec = if (reducedMotion) tween(0) else spring(
            dampingRatio = 0.62f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "navIconScale"
    )
    val interaction = remember { MutableInteractionSource() }
    val pressScale = rememberGlassPressScale(interaction, pressedScale = 0.93f)

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                enabled = enabled,
                indication = null,
                interactionSource = interaction,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = tint,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
            if (labelAlpha > 0.001f) {
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = item.label,
                    modifier = Modifier.graphicsLayer { alpha = labelAlpha },
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.1).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}

private fun navSmoothstep(edge0: Float, edge1: Float, value: Float): Float {
    val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
