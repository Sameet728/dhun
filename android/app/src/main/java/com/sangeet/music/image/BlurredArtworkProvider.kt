package com.sangeet.music.image

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Blurred artwork for the player backdrop. The blur runs once per song on a
 * 112px copy and is cached, so every frame after that is a plain image draw —
 * no RenderEffect and no per-frame blur cost.
 */
object BlurredArtworkProvider {
    private const val SAMPLE_SIZE = 112
    private const val BLUR_RADIUS = 7
    private const val BLUR_PASSES = 3

    private val cache = object : LruCache<String, ImageBitmap>(12) {}

    fun peek(key: String): ImageBitmap? = cache.get(key)

    suspend fun load(context: Context, song: Song, key: String): ImageBitmap? =
        withContext(Dispatchers.IO) {
            cache.get(key)?.let { return@withContext it }

            val bitmap = try {
                val request = ImageRequest.Builder(context)
                    .data(DownloadManager.artworkModel(song))
                    .size(SAMPLE_SIZE, SAMPLE_SIZE)
                    .allowHardware(false)
                    .build()
                val result = ImageLoaderProvider.get(context).execute(request)
                (result as? SuccessResult)?.drawable?.toBitmap(SAMPLE_SIZE, SAMPLE_SIZE)
            } catch (_: Exception) {
                null
            } ?: return@withContext null

            val image = blur(bitmap).asImageBitmap()
            cache.put(key, image)
            image
        }

    private fun blur(source: Bitmap): Bitmap {
        val width = source.width.coerceAtLeast(1)
        val height = source.height.coerceAtLeast(1)
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val scratch = IntArray(width * height)
        repeat(BLUR_PASSES) {
            blurRows(pixels, scratch, width, height)
            blurColumns(scratch, pixels, width, height)
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun blurRows(src: IntArray, dst: IntArray, width: Int, height: Int) {
        val radius = BLUR_RADIUS
        val count = radius * 2 + 1
        for (y in 0 until height) {
            val row = y * width
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val color = src[row + i.coerceIn(0, width - 1)]
                r += (color ushr 16) and 0xFF
                g += (color ushr 8) and 0xFF
                b += color and 0xFF
            }
            for (x in 0 until width) {
                dst[row + x] = (0xFF shl 24) or
                    ((r / count) shl 16) or
                    ((g / count) shl 8) or
                    (b / count)
                val outgoing = src[row + (x - radius).coerceAtLeast(0)]
                val incoming = src[row + (x + radius + 1).coerceAtMost(width - 1)]
                r += ((incoming ushr 16) and 0xFF) - ((outgoing ushr 16) and 0xFF)
                g += ((incoming ushr 8) and 0xFF) - ((outgoing ushr 8) and 0xFF)
                b += (incoming and 0xFF) - (outgoing and 0xFF)
            }
        }
    }

    private fun blurColumns(src: IntArray, dst: IntArray, width: Int, height: Int) {
        val radius = BLUR_RADIUS
        val count = radius * 2 + 1
        for (x in 0 until width) {
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val color = src[i.coerceIn(0, height - 1) * width + x]
                r += (color ushr 16) and 0xFF
                g += (color ushr 8) and 0xFF
                b += color and 0xFF
            }
            for (y in 0 until height) {
                dst[y * width + x] = (0xFF shl 24) or
                    ((r / count) shl 16) or
                    ((g / count) shl 8) or
                    (b / count)
                val outgoing = src[(y - radius).coerceAtLeast(0) * width + x]
                val incoming = src[(y + radius + 1).coerceAtMost(height - 1) * width + x]
                r += ((incoming ushr 16) and 0xFF) - ((outgoing ushr 16) and 0xFF)
                g += ((incoming ushr 8) and 0xFF) - ((outgoing ushr 8) and 0xFF)
                b += (incoming and 0xFF) - (outgoing and 0xFF)
            }
        }
    }
}

/**
 * Reads the cached blurred backdrop for [song], decoded off the main thread.
 * Returns null until the art is available; the palette wash is the fallback.
 */
@Composable
fun rememberBlurredArtwork(song: Song?): ImageBitmap? {
    val context = LocalContext.current
    val key = song?.let { "${it.id}|${it.thumbnailUrl}" }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(key) {
        if (song == null || key == null) {
            image = null
            return@LaunchedEffect
        }
        // Keep the previous backdrop on screen while the next song's blur is
        // decoded, instead of flashing the bare palette in between.
        BlurredArtworkProvider.peek(key)?.let { image = it }
        image = BlurredArtworkProvider.load(context, song, key)
    }

    return image
}
