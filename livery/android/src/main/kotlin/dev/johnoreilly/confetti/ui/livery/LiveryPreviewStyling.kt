package dev.johnoreilly.confetti.ui.livery

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.preview.previewPhotoJpegs
import ee.schimke.composeai.rcplayer.compose.RcDisplay
import ee.schimke.composeai.rcplayer.protocol.RcBitmapData
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.compose.rememberLiveryDisplay
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Livery for a preview of [conference]: the bundled catalogs, with everything its cards draw in
 * memory before the first frame, so a preview is the same picture every time.
 *
 * A renderer captures a preview without waiting for work on other threads. A card that was still
 * being planned drew Confetti's own row, and a speaker's photo still on its way drew the
 * placeholder, on some runs and not others. Here nothing uses the network (the preview speakers'
 * photos come from [previewPhotoJpegs], any other image is missing), and composition waits for the rest.
 */
@Composable
fun rememberPreviewLiveryStyling(conference: String): LiveryStyling {
    val context = LocalContext.current
    val display = rememberLiveryDisplay()
    return remember(context, conference, display) { previewLiveryStyling(context, conference, display) }
}

private fun previewLiveryStyling(context: Context, conference: String, display: RcDisplay): LiveryStyling {
    val photoUrls = previewPhotoJpegs().keys
    val styling = confettiLiveryStyling(context, previewLiveryHttpClient(), refresh = false)
    val catalog = styling.catalog(conference) ?: return styling
    val resources = catalog.resources
    resources.display = display
    runBlocking {
        catalog.awaitWarm(conference)
        for (template in resources.warmCatalog(catalog.planner, previewQueries(catalog, conference))) {
            // Counts as drawn already, so its first card doesn't wait for a crash marker to be written.
            catalog.repository.crashGuard.drawn(template.entry.sha256)
            // Each photo at each size the design draws one: what a card's own image looks up.
            val images = resources.imageLoader { Bindings.EMPTY }
            resources.document(template).operations.filterIsInstance<RcBitmapData>()
                .filter { it.encoding == RcBitmapData.ENCODING_URL }
                .forEach { bitmap ->
                    for (url in photoUrls) images.load(bitmap.copy(data = url.encodeToByteArray()))
                }
        }
    }
    return styling
}

/**
 * What a Livery preview fetches with: the preview speakers' photos ([previewPhotoJpegs]), and 404
 * for everything else, without a connection.
 */
fun previewLiveryHttpClient(): HttpClient {
    val photos = previewPhotoJpegs()
    return liveryHttpClient(OkHttpClient.Builder().addInterceptor { chain ->
        val photo = photos[chain.request().url.toString()]
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
            .code(if (photo != null) 200 else 404).message(if (photo != null) "OK" else "Not Found")
            .body((photo ?: ByteArray(0)).toResponseBody("image/jpeg".toMediaType())).build()
    }.build())
}
