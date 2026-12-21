package dev.johnoreilly.confetti.wear.widget

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.tooling.preview.RoundLargeWidgetPreviewParams
import androidx.glance.wear.tooling.preview.RoundSmallWidgetPreviewParams
import androidx.glance.wear.tooling.preview.WearWidgetPreview
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.widgetPreviewSession
import dev.johnoreilly.confetti.livery.widgetPreviewStyling
import dev.johnoreilly.confetti.wear.complication.Previews
import dev.johnoreilly.confetti.wear.sdui.widget.NextSessionWidget
import ee.schimke.composeai.rcwidget.launcher.RcAdaptiveRemoteDocumentPlayer
import ee.schimke.livery.widgets.wear.LiveryWearWidget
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
    WearWidgetPreview(NowNextSmallWidget(fixture, bundledPhotos), params)

@Preview
@Composable
fun NowNextLargePreview(@PreviewParameter(RoundLargeWidgetPreviewParams::class) params: WearWidgetParams) =
    WearWidgetPreview(NowNextLargeWidget(fixture, bundledPhotos), params)

@Preview
@Composable
fun CountdownPreview(@PreviewParameter(RoundSmallWidgetPreviewParams::class) params: WearWidgetParams) =
    WearWidgetPreview(CountdownWidget(fixture), params)

@Preview
@Composable
fun VenueSmallPreview(@PreviewParameter(RoundSmallWidgetPreviewParams::class) params: WearWidgetParams) =
    WearWidgetPreview(VenueSmallWidget(fixture), params)

@Preview
@Composable
fun VenueLargePreview(@PreviewParameter(RoundLargeWidgetPreviewParams::class) params: WearWidgetParams) =
    WearWidgetPreview(VenueLargeWidget(fixture), params)

@Preview
@Composable
fun NowNextNoConferencePreview(@PreviewParameter(RoundSmallWidgetPreviewParams::class) params: WearWidgetParams) =
    WearWidgetPreview(
        NowNextSmallWidget(fixed = { ConferenceSnapshotSource.Result.Missing(NoSnapshot.NoConference) }),
        params,
    )

@Preview
@Composable
fun NextSessionSmallPreview(@PreviewParameter(RoundSmallWidgetPreviewParams::class) params: WearWidgetParams) =
    NextSessionPreview(params)

@Preview
@Composable
fun NextSessionLargePreview(@PreviewParameter(RoundLargeWidgetPreviewParams::class) params: WearWidgetParams) =
    NextSessionPreview(params)

@Composable
private fun NextSessionPreview(params: WearWidgetParams) {
    val context = LocalContext.current
    val frame = LiveryWearWidget.frameOf(params)
    val document = remember(context, params) {
        val widget = object : NextSessionWidget() {
            override val styling = widgetPreviewStyling(context)
            override val sessions = NextSessionSource { widgetPreviewSession() }
        }
        runBlocking {
            widget.provideWidgetData(context, params).captureRawContent(context, params, true).rcDocument
        }
    }
    // Glance captures the inner dimensions in the header. Prime the player at the host's
    // full size before the preview takes its first frame, including both curved ends.
    RcAdaptiveRemoteDocumentPlayer(document, Modifier.size(frame.outerWidthDp.dp, frame.outerHeightDp.dp))
}
