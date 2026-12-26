@file:OptIn(ExperimentalCoilApi::class)

package dev.johnoreilly.confetti.wear.work

import android.content.Context
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import dev.johnoreilly.confetti.work.PhotoCache

/** The cache of the watch's own image loader (Coil 2), which its screens and widgets use. */
class WearPhotoCache(private val context: Context, private val imageLoader: ImageLoader) : PhotoCache {
    override fun contains(url: String): Boolean =
        imageLoader.diskCache?.openSnapshot(url)?.use { true } ?: false

    override suspend fun fetch(url: String): Boolean = imageLoader.execute(
        ImageRequest.Builder(context)
            .data(url)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()
    ) is SuccessResult
}
