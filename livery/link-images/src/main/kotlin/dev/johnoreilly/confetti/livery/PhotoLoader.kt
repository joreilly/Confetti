package dev.johnoreilly.confetti.livery

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import ee.schimke.livery.client.FetchResult
import ee.schimke.livery.client.KtorFetcher
import ee.schimke.livery.client.RedirectingFetcher
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/**
 * Speakers' photos, as large as a picture shows them. They are whatever a speaker uploaded, so
 * what could take a small server down is refused: too many bytes, or too many pixels to decode.
 */
class PhotoLoader(private val fetcher: RedirectingFetcher = KtorFetcher()) {
    /** One photo decoded at a time: a large one takes [MAX_PIXELS] × 4 bytes until it is scaled down. */
    private val decoding = Mutex()

    suspend fun load(url: String): ImageBitmap? {
        val answer = fetcher.get(url, etag = null, maxBytes = MAX_BYTES) { it.startsWith("https://") } as? FetchResult.Ok ?: return null
        return decoding.withLock { withContext(Dispatchers.Default) { runCatching { decode(answer.bytes.toByteArray()) }.getOrNull() } }
    }

    internal fun decode(bytes: ByteArray): ImageBitmap? {
        val size = Data.makeFromBytes(bytes).use { data -> Codec.makeFromData(data).use { it.width.toLong() to it.height.toLong() } }
        val (width, height) = size
        if (width * height > MAX_PIXELS) return null
        return Image.makeFromEncoded(bytes).use { image ->
            val scale = (SIDE.toFloat() / max(width, height)).coerceAtMost(1f)
            if (scale == 1f) return image.toComposeImageBitmap()
            val w = (image.width * scale).roundToInt().coerceAtLeast(1)
            val h = (image.height * scale).roundToInt().coerceAtLeast(1)
            Surface.makeRasterN32Premul(w, h).use { surface ->
                surface.canvas.drawImageRect(
                    image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()),
                    SamplingMode.MITCHELL, null, true,
                )
                surface.makeImageSnapshot().use { it.toComposeImageBitmap() }
            }
        }
    }

    companion object {
        /** Twice what the picture draws a photo at. */
        const val SIDE = 512
        const val MAX_BYTES = 10_000_000L
        const val MAX_PIXELS = 25_000_000L
    }
}
