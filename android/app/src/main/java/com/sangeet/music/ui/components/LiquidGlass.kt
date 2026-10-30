package com.sangeet.music.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.ui.theme.LocalSangeetColors

/**
 * When false, [appGlass] draws a plain surface with a hairline border instead
 * of the translucent stack. Low-level [liquidGlass] stays available for
 * surfaces that must always be glass.
 */
val LocalGlassEnabled = staticCompositionLocalOf { true }

@Composable
fun Modifier.appGlass(
    shape: Shape,
    isDark: Boolean,
    tone: GlassTone = GlassTone.Regular,
    tint: Color = Color.Transparent,
    elevation: Dp = 10.dp
): Modifier {
    if (LocalGlassEnabled.current) {
        return liquidGlass(shape, isDark, tone, tint, elevation)
    }
    val palette = LocalSangeetColors.current
    return this
        .clip(shape)
        .background(palette.surface)
        .border(0.8.dp, palette.separator, shape)
}

/**
 * Opacity ladder for the liquid-glass stack. Dark mode builds translucency from
 * a deep base plus white catch-light; light mode from a milky white base.
 */
enum class GlassTone(
    val darkBase: Float,
    val darkTop: Float,
    val darkBottom: Float,
    val lightBase: Float,
    val lightTop: Float,
    val lightBottom: Float
) {
    UltraThin(0.40f, 0.08f, 0.02f, 0.34f, 0.40f, 0.10f),
    Thin(0.52f, 0.10f, 0.03f, 0.48f, 0.50f, 0.18f),
    Regular(0.64f, 0.12f, 0.04f, 0.58f, 0.58f, 0.26f),
    Thick(0.74f, 0.14f, 0.05f, 0.68f, 0.66f, 0.36f),
    UltraThick(0.84f, 0.16f, 0.06f, 0.78f, 0.74f, 0.46f)
}

private fun Shape.pathFor(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): Pair<Path, Float> {
    val outline = createOutline(size, layoutDirection, density)
    val path = Path()
    val corner = when (outline) {
        is Outline.Rectangle -> {
            path.addRect(outline.rect)
            0f
        }
        is Outline.Rounded -> {
            path.addRoundRect(outline.roundRect)
            outline.roundRect.topLeftCornerRadius.x
        }
        is Outline.Generic -> {
            path.addPath(outline.path)
            0f
        }
    }
    return path to corner
}

private fun glassBorderBrush(isDark: Boolean): Brush = if (isDark) DarkBorder else LightBorder

private val DarkBorder: Brush by lazy {
    Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.55f),
            Color.White.copy(alpha = 0.16f),
            Color.Black.copy(alpha = 0.18f)
        )
    )
}

private val LightBorder: Brush by lazy {
    Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.95f),
            Color.White.copy(alpha = 0.38f),
            Color.Black.copy(alpha = 0.08f)
        )
    )
}

private fun glassSpecularBrush(isDark: Boolean, width: Float, height: Float, strength: Float): Brush =
    Brush.linearGradient(
        0f to Color.White.copy(alpha = (if (isDark) 0.12f else 0.34f) * strength),
        0.3f to Color.White.copy(alpha = (if (isDark) 0.035f else 0.10f) * strength),
        0.56f to Color.Transparent,
        1f to Color.White.copy(alpha = (if (isDark) 0.025f else 0.05f) * strength),
        start = Offset.Zero,
        end = Offset(width * 1.05f, height * 0.95f)
    )

private fun glassRimBrush(isDark: Boolean): Brush = if (isDark) DarkRim else LightRim

private val DarkRim: Brush by lazy {
    Brush.horizontalGradient(
        0f to Color.Transparent,
        0.18f to Color.White.copy(alpha = 0.48f),
        0.82f to Color.White.copy(alpha = 0.48f),
        1f to Color.Transparent
    )
}

private val LightRim: Brush by lazy {
    Brush.horizontalGradient(
        0f to Color.Transparent,
        0.18f to Color.White.copy(alpha = 0.85f),
        0.82f to Color.White.copy(alpha = 0.85f),
        1f to Color.Transparent
    )
}

/**
 * Frosted, edge-lit glass that draws *behind* its content. Use for pills, cards,
 * bars and sheets. On Android 12+ the calling overlay blurs the app behind it;
 * this modifier supplies the translucent stack, specular sweep and rim.
 */
fun Modifier.liquidGlass(
    shape: Shape,
    isDark: Boolean,
    tone: GlassTone = GlassTone.Regular,
    tint: Color = Color.Transparent,
    elevation: Dp = 10.dp
): Modifier {
    val shadowed = if (elevation > 0.dp) {
        shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.28f),
            spotColor = Color.Black.copy(alpha = 0.20f)
        )
    } else {
        this
    }
    return shadowed
        .clip(shape)
        .drawWithCache {
            val width = size.width
            val height = size.height
            val stroke = 1.dp.toPx()
            val (path, corner) = shape.pathFor(size, layoutDirection, this)
            val base = if (isDark) {
                Color(0xFF05080F).copy(alpha = tone.darkBase)
            } else {
                Color.White.copy(alpha = tone.lightBase)
            }
            val top = if (isDark) tone.darkTop else tone.lightTop
            val bottom = if (isDark) tone.darkBottom else tone.lightBottom
            val fill = Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = top),
                    Color.White.copy(alpha = top * 0.55f),
                    Color.White.copy(alpha = bottom)
                )
            )
            val border = glassBorderBrush(isDark)
            val specular = glassSpecularBrush(isDark, width, height, 1f)
            val rim = glassRimBrush(isDark)
            val shade = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.Black.copy(alpha = if (isDark) 0.16f else 0.045f)
                ),
                startY = height * 0.66f,
                endY = height
            )

            onDrawBehind {
                drawPath(path, base)
                if (tint.alpha > 0f) drawPath(path, tint)
                drawPath(path, fill)
                drawPath(path, specular)
                // Filling the shape with the shade brush lands the same pixels as
                // clipping a rect to it, without the offscreen buffer that clip
                // forces — which the dock and every card were paying per frame.
                drawPath(path, shade)
                drawPath(path, border, style = Stroke(stroke))
                if (corner > 2f && corner * 2f < width) {
                    drawLine(
                        brush = rim,
                        start = Offset(corner, stroke * 0.5f),
                        end = Offset(width - corner, stroke * 0.5f),
                        strokeWidth = stroke
                    )
                }
            }
        }
}

/**
 * Glass rim and specular gloss drawn *over* content. For artwork, gradient
 * cards and mini-player surfaces where a fill would hide the material.
 */
fun Modifier.liquidGlassOverlay(
    shape: Shape,
    isDark: Boolean,
    gloss: Float = 1f,
    borderWidth: Dp = 1.dp
): Modifier = clip(shape).drawWithCache {
    val width = size.width
    val height = size.height
    val stroke = borderWidth.toPx()
    val (path, corner) = shape.pathFor(size, layoutDirection, this)
    val border = glassBorderBrush(isDark)
    val specular = glassSpecularBrush(isDark, width, height, gloss)
    val rim = glassRimBrush(isDark)

    onDrawWithContent {
        drawContent()
        drawPath(path, specular)
        drawPath(path, border, style = Stroke(stroke))
        if (corner > 2f && corner * 2f < width) {
            drawLine(
                brush = rim,
                start = Offset(corner, stroke * 0.5f),
                end = Offset(width - corner, stroke * 0.5f),
                strokeWidth = stroke
            )
        }
    }
}

/**
 * Static atmospheric wash. A flat background makes glass invisible; these soft
 * accent pools give every translucent surface something to refract.
 */
@Composable
fun LiquidGlassBackdrop(modifier: Modifier = Modifier) {
    val palette = LocalSangeetColors.current
    val isDark = palette.isDark
    val gradient = palette.accentGradient
    val base = palette.background
    Box(
        modifier = modifier
            .fillMaxSize()
            // The whole app sits on this one full-screen wash, so the four
            // gradients are built once per size instead of once per frame —
            // rebuilding them is what made every page transition stutter.
            .drawWithCache {
                val width = size.width
                val height = size.height
                val first = Brush.radialGradient(
                    listOf(
                        gradient[0].copy(alpha = if (isDark) 0.42f else 0.20f),
                        Color.Transparent
                    ),
                    center = Offset(width * 0.08f, height * 0.03f),
                    radius = width * 0.95f
                )
                val second = Brush.radialGradient(
                    listOf(
                        gradient[2].copy(alpha = if (isDark) 0.16f else 0.13f),
                        Color.Transparent
                    ),
                    center = Offset(width * 0.98f, height * 0.34f),
                    radius = width * 0.72f
                )
                val third = Brush.radialGradient(
                    listOf(
                        gradient[1].copy(alpha = if (isDark) 0.28f else 0.15f),
                        Color.Transparent
                    ),
                    center = Offset(width * 0.52f, height * 1.02f),
                    radius = width * 0.95f
                )
                val veil = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (isDark) 0.02f else 0.20f),
                        Color.Transparent,
                        Color.Black.copy(alpha = if (isDark) 0.26f else 0.035f)
                    )
                )
                onDrawBehind {
                    drawRect(base)
                    drawCircle(first, radius = width * 0.95f, center = Offset(width * 0.08f, height * 0.03f))
                    drawCircle(second, radius = width * 0.72f, center = Offset(width * 0.98f, height * 0.34f))
                    drawCircle(third, radius = width * 0.95f, center = Offset(width * 0.52f, height * 1.02f))
                    drawRect(veil)
                }
            }
    )
}

@Composable
fun rememberGlassPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f
): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glassPress"
    ).value
}

/**
 * Accent-tinted glass pill used for filters, moods and recent searches.
 */
@Composable
fun GlassFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.94f)
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (selected) {
                    Modifier
                        .shadow(
                            elevation = 9.dp,
                            shape = shape,
                            clip = false,
                            ambientColor = palette.accentFill.copy(alpha = 0.30f),
                            spotColor = palette.accentGradient[2].copy(alpha = 0.22f)
                        )
                        .clip(shape)
                        .background(
                            Brush.linearGradient(palette.accentGradient)
                        )
                        .liquidGlassOverlay(shape, palette.isDark, gloss = 0.9f)
                } else {
                    Modifier.liquidGlass(
                        shape = shape,
                        isDark = palette.isDark,
                        tone = GlassTone.Thin,
                        tint = palette.surface.copy(alpha = 0.10f),
                        elevation = 0.dp
                    )
                }
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else palette.textSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    tint: Color = LocalSangeetColors.current.textPrimary,
    tone: GlassTone = GlassTone.Thin,
    tintColor: Color = Color.Transparent,
    elevation: Dp = 8.dp
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.92f)
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidGlass(
                shape = CircleShape,
                isDark = palette.isDark,
                tone = tone,
                tint = tintColor,
                elevation = elevation
            )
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
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun GlassDragHandle(modifier: Modifier = Modifier) {
    val palette = LocalSangeetColors.current
    Box(
        modifier = modifier
            .padding(vertical = 10.dp)
            .size(width = 40.dp, height = 4.dp)
            .clip(CircleShape)
            .background(
                if (palette.isDark) Color.White.copy(alpha = 0.34f)
                else Color.Black.copy(alpha = 0.16f)
            )
    )
}
