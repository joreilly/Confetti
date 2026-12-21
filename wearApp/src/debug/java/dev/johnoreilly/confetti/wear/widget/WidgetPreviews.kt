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
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.tooling.preview.RectangularLargeWidgetPreviewParams
import androidx.glance.wear.tooling.preview.RectangularSmallWidgetPreviewParams
import androidx.glance.wear.tooling.preview.RoundLargeWidgetPreviewParams
import androidx.glance.wear.tooling.preview.RoundSmallWidgetPreviewParams
import androidx.glance.wear.tooling.preview.SquircleLargeWidgetPreviewParams
import androidx.glance.wear.tooling.preview.SquircleSmallWidgetPreviewParams
import androidx.glance.wear.tooling.preview.WearWidgetPreview
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.widgetPreviewSession
import dev.johnoreilly.confetti.livery.widgetPreviewStyling
import dev.johnoreilly.confetti.wear.complication.Previews
import dev.johnoreilly.confetti.wear.sdui.widget.NextSessionWidget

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
    val widget = remember(context) {
        object : NextSessionWidget() {
            override val styling = widgetPreviewStyling(context)
            override val sessions = NextSessionSource { widgetPreviewSession() }
        }
    }
    // Match Glance's capture canvas. The template already applies the host insets inside it.
    WearWidgetPreview(widget, params, Modifier.size(params.widthDp.dp, params.heightDp.dp))
}
