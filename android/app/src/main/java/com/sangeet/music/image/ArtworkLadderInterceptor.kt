package com.sangeet.music.image

import coil.intercept.Interceptor
import coil.request.ErrorResult
import coil.request.ImageResult
import coil.request.SuccessResult
import com.sangeet.music.api.ArtworkUrls
import java.util.concurrent.CancellationException

/**
 * Artwork is asked for at the largest thumbnail rung the source publishes, and only
 * videos with an HD frame carry the top one — the rest answer 404. Rather than leave
 * the player, queue or notification without an image, step down the ladder until a
 * rung exists.
 */
class ArtworkLadderInterceptor : Interceptor {

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val data = request.data as? String
        val ladder = if (data == null) emptyList() else ArtworkUrls.rungFallbacks(data)
        if (ladder.isEmpty()) return chain.proceed(request)

        var failure: Throwable? = null
        var last: ImageResult? = null
        for (url in listOf(data) + ladder) {
            val result = try {
                chain.proceed(request.newBuilder().data(url).build())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (thrown: Throwable) {
                failure = thrown
                null
            }
            when (result) {
                is SuccessResult -> return result
                is ErrorResult -> last = result
                else -> Unit
            }
        }
        return last ?: throw (failure ?: IllegalStateException("No artwork rung loaded"))
    }
}
