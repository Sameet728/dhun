package com.sangeet.music.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.AMAccentFill
import com.sangeet.music.ui.theme.LocalSangeetColors
import java.util.Locale

val playbackSpeedOptions = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

fun formatPlaybackSpeed(speed: Float): String {
    val text = if (speed == speed.toInt().toFloat()) {
        speed.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.')
    }
    return "$text×"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSpeedSheet(
    currentSpeed: Float,
    onDismiss: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val view = LocalView.current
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
                .appGlass(
                    shape = sheetShape,
                    isDark = palette.isDark,
                    tone = GlassTone.UltraThick,
                    tint = palette.surface.copy(alpha = if (palette.isDark) 0.82f else 0.90f),
                    elevation = 0.dp
                )
                .padding(bottom = 22.dp)
        ) {
            GlassDragHandle(modifier = Modifier.align(Alignment.CenterHorizontally))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(
                            elevation = 10.dp,
                            shape = CircleShape,
                            clip = false,
                            ambientColor = AMAccentFill.copy(alpha = 0.35f),
                            spotColor = AMAccentFill.copy(alpha = 0.28f)
                        )
                        .clip(CircleShape)
                        .background(Brush.linearGradient(palette.accentGradient)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Playback speed",
                        color = palette.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Keeps the pitch · changes only the tempo",
                        color = palette.textTertiary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = formatPlaybackSpeed(currentSpeed),
                    color = AMAccent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            val rows = playbackSpeedOptions.chunked(3)
            rows.forEachIndexed { rowIndex, speeds ->
                Spacer(modifier = Modifier.height(if (rowIndex == 0) 6.dp else 10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    speeds.forEach { speed ->
                        SpeedChip(
                            speed = speed,
                            selected = speed == currentSpeed,
                            modifier = Modifier.weight(1f),
                            onSelect = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                PlayerManager.setPlaybackSpeed(speed)
                                onDismiss()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Saved for next time",
                color = palette.textTertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    }
}

@Composable
private fun SpeedChip(
    speed: Float,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "speedChipScale"
    )
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (selected) {
                    Modifier
                        .shadow(
                            elevation = 12.dp,
                            shape = shape,
                            clip = false,
                            ambientColor = AMAccentFill.copy(alpha = 0.40f),
                            spotColor = AMAccentFill.copy(alpha = 0.30f)
                        )
                        .clip(shape)
                        .background(Brush.linearGradient(palette.accentGradient))
                } else {
                    Modifier.appGlass(
                        shape = shape,
                        isDark = palette.isDark,
                        tone = GlassTone.Thin,
                        tint = palette.accentFill.copy(alpha = 0.03f),
                        elevation = 0.dp
                    )
                }
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onSelect
            )
            .height(56.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = formatPlaybackSpeed(speed),
            color = if (selected) Color.White else palette.textPrimary,
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = (-0.2).sp
        )
    }
}
