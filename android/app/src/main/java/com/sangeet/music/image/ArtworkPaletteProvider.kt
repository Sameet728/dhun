package com.sangeet.music.image

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.model.Song
import com.sangeet.music.ui.theme.LocalSangeetColors
import com.sangeet.music.ui.theme.SangeetColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Colours lifted from the current artwork. Only three stops are exposed so the
 * player can tint its background without hard-coding a gradient per song.
 */
data class ArtworkPalette(
    val top: Color,
    val mid: Color,
    val bottom: Color,
    val accent: Color
) {
    companion object {
        fun fallback(colors: SangeetColors, isDark: Boolean): ArtworkPalette {
            val gradient = colors.accentGradient
            val top = if (isDark) {
                mix(gradient[2], Color.Black, 0.72f)
            } else {
                mix(gradient[0], Color.White, 0.84f)
            }
            return ArtworkPalette(
                top = top,
                mid = mix(top, colors.background, 0.58f),
                bottom = colors.background,
                accent = colors.primaryAccent
            )
        }
    }
}

object ArtworkPaletteProvider {

    private val cache = object : LruCache<String, ArtworkPalette>(32) {}

    fun peek(key: String): ArtworkPalette? = cache.get(key)

    /**
     * Loads a 96px copy of the artwork off the main thread, extracts a small
     * palette and sanitises it so text stays readable. Always returns a usable
     * value: the accent palette is the fallback when art is missing or flat.
     */
    suspend fun load(
        context: Context,
        song: Song,
        fallback: ArtworkPalette,
        key: String
    ): ArtworkPalette = withContext(Dispatchers.IO) {
        cache.get(key)?.let { return@withContext it }

        val bitmap = try {
            val request = ImageRequest.Builder(context)
                // The 544px list artwork is already in Coil's disk cache, so
                // palette extraction rarely costs a network request.
                .data(DownloadManager.artworkModel(song))
                .size(96, 96)
                .allowHardware(false)
                .build()
            val result = ImageLoaderProvider.get(context).execute(request)
            ((result as? SuccessResult)?.drawable)?.toBitmapOrNull()
        } catch (_: Exception) {
            null
        }

        val palette = bitmap?.let {
            try {
                Palette.from(it)
                    .maximumColorCount(12)
                    .generate()
                    .toArtworkPalette(fallback)
            } catch (_: Exception) {
                fallback
            }
        } ?: fallback

        cache.put(key, palette)
        palette
    }

    private fun Palette.toArtworkPalette(fallback: ArtworkPalette): ArtworkPalette {
        val source = vibrantSwatch?.rgb?.let(::Color)
            ?: dominantSwatch?.rgb?.let(::Color)
            ?: mutedSwatch?.rgb?.let(::Color)
            ?: return fallback

        val isDark = fallback.bottom.luminance() < 0.5f
        // Artwork often carries saturated pinks and blues; anchoring the top
        // stop near black (dark) or white (light) keeps titles legible.
        val top = if (isDark) {
            mix(source, Color.Black, 0.70f).clampLuminance(max = 0.24f)
        } else {
            mix(source, Color.White, 0.82f).clampLuminance(min = 0.82f)
        }
        return ArtworkPalette(
            top = top,
            mid = mix(top, fallback.bottom, 0.55f),
            bottom = fallback.bottom,
            accent = if (isDark) {
                mix(source, Color.White, 0.28f)
            } else {
                mix(source, Color.Black, 0.18f)
            }
        )
    }
}

private fun Drawable.toBitmapOrNull() = try {
    toBitmap(width = 96, height = 96)
} catch (_: Exception) {
    null
}

private fun Color.clampLuminance(min: Float = 0f, max: Float = 1f): Color {
    val lum = luminance()
    return when {
        lum < min -> {
            val t = ((min - lum) / (1f - lum).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
            mix(this, Color.White, t)
        }
        lum > max -> {
            val t = ((lum - max) / lum.coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
            mix(this, Color.Black, t)
        }
        else -> this
    }
}

internal fun mix(from: Color, to: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * t,
        green = from.green + (to.green - from.green) * t,
        blue = from.blue + (to.blue - from.blue) * t,
        alpha = 1f
    )
}

/**
 * Reads the artwork palette for [song], falling back to the live accent palette
 * until the bitmap is decoded. Colour changes happen once per song switch.
 */
@Composable
fun rememberArtworkPalette(song: Song?, isDark: Boolean): ArtworkPalette {
    val colors = LocalSangeetColors.current
    val context = LocalContext.current
    val fallback = remember(colors, isDark) { ArtworkPalette.fallback(colors, isDark) }
    val key = song?.let { "${it.id}|${it.thumbnailUrl}|$isDark" }
    var palette by remember(key) {
        mutableStateOf(key?.let { ArtworkPaletteProvider.peek(it) } ?: fallback)
    }

    LaunchedEffect(key) {
        if (song == null || key == null) {
            palette = fallback
            return@LaunchedEffect
        }
        palette = ArtworkPaletteProvider.load(context, song, fallback, key)
    }

    return palette
}
