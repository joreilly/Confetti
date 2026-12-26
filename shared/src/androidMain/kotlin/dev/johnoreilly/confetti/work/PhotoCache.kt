package dev.johnoreilly.confetti.work

import android.content.Context
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult

/**
 * Where [RefreshWorker] saves photos to be shown offline. It has to be the disk cache of the image
 * loader the app's screens use, or they never find them.
 */
interface PhotoCache {
    /** Whether the photo at [url] is already saved. */
    fun contains(url: String): Boolean

    /** Downloads and saves the photo at [url]; false when that failed. */
    suspend fun fetch(url: String): Boolean
}

/** The cache of Coil 3's singleton, which the shared Compose screens load their photos with. */
class SharedScreensPhotoCache(private val context: Context) : PhotoCache {
    private val imageLoader get() = SingletonImageLoader.get(context)

    override fun contains(url: String): Boolean =
        imageLoader.diskCache?.openSnapshot(url)?.use { true } ?: false

    override suspend fun fetch(url: String): Boolean = imageLoader.execute(
        ImageRequest.Builder(context)
            .data(url)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()
    ) is SuccessResult
}
