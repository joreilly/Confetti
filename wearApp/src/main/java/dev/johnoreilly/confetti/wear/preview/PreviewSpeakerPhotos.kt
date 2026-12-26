@file:OptIn(ExperimentalCoilApi::class)

package dev.johnoreilly.confetti.wear.preview

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import coil.compose.LocalImageLoader
import coil.test.FakeImageLoaderEngine

/**
 * Gives [content] an image loader that answers the preview speakers' photo URLs from the debug
 * build's `res/raw`, so a preview draws what the app does once a photo has loaded.
 *
 * `compose-preview` runs Coil's requests for real, without a network, so a preview without this
 * draws the app's error icon. Any other URL still fails that way.
 */
@Composable
fun PreviewSpeakerPhotos(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val imageLoader = remember(context) { previewImageLoader(context) }
    @Suppress("DEPRECATION")
    CompositionLocalProvider(LocalImageLoader provides imageLoader, content = content)
}

private fun previewImageLoader(context: Context): ImageLoader {
    val photos = FakeImageLoaderEngine.Builder()
    previewSpeakerPhotos.forEach { (imageId, resourceName) ->
        rawDrawable(context, resourceName)?.let { photo ->
            photos.intercept({ imageId in it.toString() }, photo)
        }
    }
    return ImageLoader.Builder(context).components { add(photos.build()) }.build()
}

/** Sessionize's image ids, which every size of a photo's URL contains, and their `res/raw` files. */
private val previewSpeakerPhotos = mapOf(
    "HkquSQhsfczBGkrABwVTBc" to "preview_speaker_john",
    "UiWeCMZDxPejrFsozKmLYr" to "preview_speaker_martin",
)

/** Looked up by name, as only the debug build has these resources. */
private fun rawDrawable(context: Context, name: String): Drawable? {
    val id = context.resources.getIdentifier(name, "raw", context.packageName)
    if (id == 0) return null
    return context.resources.openRawResource(id).use { Drawable.createFromStream(it, name) }
}
