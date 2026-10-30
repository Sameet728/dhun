package com.sangeet.music.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Heart toggle with a single 280ms burst. The animation is finite and its
 * state is read in the layer/draw phase, so liking never recomposes a list.
 */
@Composable
fun LikeButton(
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp
) {
    val palette = LocalSangeetColors.current
    val view = LocalView.current
    val reducedMotion = rememberReducedMotion()
    val interaction = remember { MutableInteractionSource() }
    val pressScale = rememberGlassPressScale(interaction, pressedScale = 0.9f)
    val burst = remember { Animatable(1f) }
    var wasChecked by remember { mutableStateOf(checked) }

    LaunchedEffect(checked) {
        if (checked != wasChecked) {
            if (checked) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (!reducedMotion) {
                    burst.snapTo(0f)
                    burst.animateTo(1f, tween(durationMillis = 280, easing = LinearEasing))
                }
            }
            wasChecked = checked
        }
    }

    val tint by animateColorAsState(
        targetValue = if (checked) AMAccent else palette.textSecondary,
        animationSpec = tween(if (reducedMotion) 0 else 180),
        label = "likeTint"
    )
    val accent = AMAccent

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val t = burst.value
                val bump = if (t < 1f) 0.28f * sin(PI * t).toFloat() else 0f
                scaleX = pressScale * (1f + bump)
                scaleY = pressScale * (1f + bump)
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onToggle
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val t = burst.value
            if (t < 1f) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val ringRadius = this.size.minDimension * (0.24f + 0.22f * t)
                val dotRadius = 2.dp.toPx() * (1f - 0.45f * t)
                val alpha = (1f - t).coerceIn(0f, 1f)
                repeat(6) { index ->
                    val angle = (PI / 3.0) * index - PI / 2.0
                    drawCircle(
                        color = accent.copy(alpha = alpha),
                        radius = dotRadius,
                        center = Offset(
                            center.x + (cos(angle) * ringRadius).toFloat(),
                            center.y + (sin(angle) * ringRadius).toFloat()
                        )
                    )
                }
            }
        }
        Icon(
            imageVector = if (checked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (checked) "Remove from favorites" else "Add to favorites",
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}
