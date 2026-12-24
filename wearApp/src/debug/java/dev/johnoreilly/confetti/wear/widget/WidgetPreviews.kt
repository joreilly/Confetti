package dev.johnoreilly.confetti.wear.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.remote.core.CoreDocument
import androidx.compose.remote.core.RemoteComposeBuffer
import androidx.compose.remote.creation.compose.capture.toCoreProfile
import androidx.compose.remote.player.core.RemoteDocument
import androidx.compose.remote.player.view.RemoteComposePlayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.glance.wear.GlanceWearProfiles
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.tooling.preview.RectangularLargeWidgetPreviewParams
import androidx.glance.wear.tooling.preview.RectangularSmallWidgetPreviewParams
import androidx.glance.wear.tooling.preview.RoundLargeWidgetPreviewParams
import androidx.glance.wear.tooling.preview.RoundSmallWidgetPreviewParams
import androidx.glance.wear.tooling.preview.SquircleLargeWidgetPreviewParams
import androidx.glance.wear.tooling.preview.SquircleSmallWidgetPreviewParams
import androidx.glance.wear.GlanceWearWidget
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.widgetPreviewSession
import dev.johnoreilly.confetti.livery.widgetPreviewStyling
import dev.johnoreilly.confetti.wear.complication.Previews
import dev.johnoreilly.confetti.wear.sdui.widget.NextSessionWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryNowNextSmallWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryNowNextLargeWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryCountdownWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryVenueSmallWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryVenueLargeWidget
import dev.johnoreilly.confetti.wear.sdui.widget.speakerPhotoImages
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import okhttp3.OkHttpClient
import kotlinx.coroutines.runBlocking

/** The widgets on the preview conference morning ([Previews]): 10:20 on day one, one bookmark. */
private val fixture = ConferenceSnapshotSource { ConferenceSnapshotSource.Result.Ready(Previews.snapshot) }

/**
 * The fixture speakers' real photos, bundled in this source set's `res/raw` (as the app's own
 * previews use them), matched by their Sessionize image id; anyone else has no photo.
 */
private val bundledPhotos = SpeakerPhotos { context, urls ->
    urls.mapNotNull { url ->
        val name = when {
            "HkquSQhsfczBGkrABwVTBc" in url -> "preview_speaker_john"
            "UiWeCMZDxPejrFsozKmLYr" in url -> "preview_speaker_martin"
            else -> return@mapNotNull null
        }
        val id = context.resources.getIdentifier(name, "raw", context.packageName)
        // Null when the checkout has only the LFS pointer: the preview then shows no avatar.
        val bitmap = context.resources.openRawResource(id).use { BitmapFactory.decodeStream(it) }
            ?: return@mapNotNull null
        url to bitmap.circleCrop(SpeakerPhotos.SIZE_PX).asImageBitmap()
    }.toMap()
}

@Preview
@Composable
fun NowNextSmallPreview(@PreviewParameter(RoundSmallWidgetPreviewParams::class) params: WearWidgetParams) =
    ConferencePreview(params, PreviewCard.NowNextSmall)

@Preview
@Composable
fun NowNextLargePreview(@PreviewParameter(RoundLargeWidgetPreviewParams::class) params: WearWidgetParams) =
    ConferencePreview(params, PreviewCard.NowNextLarge)

@Preview
@Composable
fun CountdownPreview(@PreviewParameter(RoundSmallWidgetPreviewParams::class) params: WearWidgetParams) =
    ConferencePreview(params, PreviewCard.Countdown)

@Preview
@Composable
fun VenueSmallPreview(@PreviewParameter(RoundSmallWidgetPreviewParams::class) params: WearWidgetParams) =
    ConferencePreview(params, PreviewCard.VenueSmall)

@Preview
@Composable
fun VenueLargePreview(@PreviewParameter(RoundLargeWidgetPreviewParams::class) params: WearWidgetParams) =
    ConferencePreview(params, PreviewCard.VenueLarge)

@Preview
@Composable
fun NowNextNoConferencePreview(@PreviewParameter(RoundSmallWidgetPreviewParams::class) params: WearWidgetParams) =
    ConferencePreview(params, PreviewCard.NowNextSmall, missing = true)

private enum class PreviewCard { NowNextSmall, NowNextLarge, Countdown, VenueSmall, VenueLarge }

@Composable
private fun ConferencePreview(params: WearWidgetParams, card: PreviewCard, missing: Boolean = false) {
    val context = LocalContext.current
    val widget = remember(context, missing, card) {
        val catalog = confettiLiveryStyling(
            context, liveryHttpClient(OkHttpClient()), refresh = false, appImages = speakerPhotoImages(context, bundledPhotos),
        )
        val snapshot = if (missing) ConferenceSnapshotSource {
            ConferenceSnapshotSource.Result.Missing(NoSnapshot.NoConference)
        } else fixture
        when (card) {
            PreviewCard.NowNextSmall -> object : LiveryNowNextSmallWidget() {
                override fun styling(context: Context) = catalog
                override fun source(context: Context) = snapshot
            }
            PreviewCard.NowNextLarge -> object : LiveryNowNextLargeWidget() {
                override fun styling(context: Context) = catalog
                override fun source(context: Context) = snapshot
            }
            PreviewCard.Countdown -> object : LiveryCountdownWidget() {
                override fun styling(context: Context) = catalog
                override fun source(context: Context) = snapshot
            }
            PreviewCard.VenueSmall -> object : LiveryVenueSmallWidget() {
                override fun styling(context: Context) = catalog
                override fun source(context: Context) = snapshot
            }
            PreviewCard.VenueLarge -> object : LiveryVenueLargeWidget() {
                override fun styling(context: Context) = catalog
                override fun source(context: Context) = snapshot
            }
        }
    }
    WidgetImage(params) { renderWidgetPreview(context, params, widget) }
}

class SessionSmallParams : PreviewParameterProvider<WearWidgetParams> {
    override val values = RoundSmallWidgetPreviewParams().values +
        SquircleSmallWidgetPreviewParams().values + RectangularSmallWidgetPreviewParams().values
}

class SessionLargeParams : PreviewParameterProvider<WearWidgetParams> {
    override val values = RoundLargeWidgetPreviewParams().values +
        SquircleLargeWidgetPreviewParams().values + RectangularLargeWidgetPreviewParams().values
}

@Preview
@Composable
fun NextSessionSmallPreview(@PreviewParameter(SessionSmallParams::class) params: WearWidgetParams) =
    NextSessionPreview(params)

@Preview
@Composable
fun NextSessionLargePreview(@PreviewParameter(SessionLargeParams::class) params: WearWidgetParams) =
    NextSessionPreview(params)

@Composable
private fun NextSessionPreview(params: WearWidgetParams) {
    val context = LocalContext.current
    WidgetImage(params) { renderSessionPreview(context, params) }
}

@Composable
private fun WidgetImage(params: WearWidgetParams, render: () -> Bitmap) {
    val bitmap = remember(params, render) { render().asImageBitmap() }
    val frame = if (LocalInspectionMode.current) Modifier else Modifier.fillMaxSize()
    Box(frame, contentAlignment = Alignment.Center) {
        Image(bitmap, contentDescription = null, modifier = Modifier.size(params.widthDp.dp, params.heightDp.dp))
    }
}

@Suppress("RestrictedApi", "RestrictedApiAndroidX")
internal fun renderSessionPreview(context: Context, params: WearWidgetParams): Bitmap {
    val widget = object : NextSessionWidget() {
        override fun styling(context: Context) = widgetPreviewStyling(context)
        override fun sessions(context: Context) = NextSessionSource { widgetPreviewSession() }
    }
    return renderWidgetPreview(context, params, widget)
}

@Suppress("RestrictedApi", "RestrictedApiAndroidX")
internal fun renderWidgetPreview(context: Context, params: WearWidgetParams, widget: GlanceWearWidget): Bitmap {
    val density = context.resources.displayMetrics.density
    val bytes = runBlocking {
        widget.provideWidgetData(context, params).captureRawContent(context, params, true).rcDocument
    }
    // Decode the actual widget with the same operation set used to capture it.
    val profile = GlanceWearProfiles.createWearWidgetsProfile(params).toCoreProfile()
    val buffer = RemoteComposeBuffer.fromInputStream(bytes.inputStream())
    buffer.setVersion(profile.apiLevel, profile.operationsProfiles, profile.supportedOperations)
    val document = CoreDocument().apply { initFromBuffer(buffer) }
    val player = RemoteComposePlayer(context)
    player.setDocument(RemoteDocument(document))

    // Match WearWidgetDocument's capture dimensions. The template handles the safe insets.
    val width = (params.widthDp * density).toInt()
    val height = (params.heightDp * density).toInt()
    val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    player.measure(
        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
    )
    player.layout(0, 0, width, height)
    player.draw(Canvas(result))
    return result
}
