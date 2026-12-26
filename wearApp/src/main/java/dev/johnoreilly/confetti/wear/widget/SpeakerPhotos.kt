package dev.johnoreilly.confetti.wear.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.wear.components.wearPhotoUrl
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** The photo of a session's first speaker, as the app shows it on the watch; null without one. */
val SessionDetails.speakerPhotoUrl: String?
    get() = speakers.firstOrNull()?.sessionSpeakerDetails?.wearPhotoUrl

/**
 * Speaker photos for a widget, by URL: small circles, embedded in the widget's document (the host
 * draws the document; it can't fetch images itself). A photo that can't be had in time is left out,
 * and the widget shows the session without it.
 */
fun interface SpeakerPhotos {
    suspend fun load(context: Context, urls: Collection<String>): Map<String, ImageBitmap>

    companion object {
        /** Twice the largest avatar the widgets draw (28dp), so it stays sharp on dense screens. */
        const val SIZE_PX = 64

        val None = SpeakerPhotos { _, _ -> emptyMap() }
    }
}

/**
 * Loads through the app's Coil [ImageLoader], whose disk cache the schedule refresh fills with these
 * same URLs ([wearPhotoUrl]), so a cached photo costs no network.
 */
class CoilSpeakerPhotos(private val imageLoader: ImageLoader) : SpeakerPhotos {
    override suspend fun load(context: Context, urls: Collection<String>): Map<String, ImageBitmap> =
        coroutineScope {
            urls.distinct()
                .map { url -> async { url to withTimeoutOrNull(TIMEOUT_MS) { fetch(context, url) } } }
                .awaitAll()
                .mapNotNull { (url, bitmap) -> bitmap?.let { url to it } }
                .toMap()
        }

    private suspend fun fetch(context: Context, url: String): ImageBitmap? {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(SpeakerPhotos.SIZE_PX)
            .allowHardware(false)
            .build()
        val result = imageLoader.execute(request) as? SuccessResult ?: return null
        return result.image.toBitmap().circleCrop(SpeakerPhotos.SIZE_PX).asImageBitmap()
    }

    private companion object {
        const val TIMEOUT_MS = 4_000L
    }
}

/** This bitmap centre-cropped to a [size]-pixel circle, transparent outside it. */
fun Bitmap.circleCrop(size: Int): Bitmap {
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val scale = size / minOf(width, height).toFloat()
    val shader = BitmapShader(this, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(
            Matrix().apply {
                setScale(scale, scale)
                postTranslate((size - width * scale) / 2f, (size - height * scale) / 2f)
            }
        )
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
    Canvas(out).drawCircle(size / 2f, size / 2f, size / 2f, paint)
    return out
}
