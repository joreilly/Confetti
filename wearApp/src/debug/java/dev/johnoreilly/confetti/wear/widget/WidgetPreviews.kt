package dev.johnoreilly.confetti.wear.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.tooling.preview.RoundLargeWidgetPreviewParams
import androidx.glance.wear.tooling.preview.RoundSmallWidgetPreviewParams
import androidx.glance.wear.tooling.preview.WearWidgetPreview
import dev.johnoreilly.confetti.wear.complication.Previews

/** The widgets on the preview conference morning ([Previews]): 10:20 on day one, one bookmark. */
private val fixture = ConferenceSnapshotSource { ConferenceSnapshotSource.Result.Ready(Previews.snapshot) }

@Preview
@Composable
fun NowNextSmallPreview(@PreviewParameter(RoundSmallWidgetPreviewParams::class) params: WearWidgetParams) =
    WearWidgetPreview(NowNextSmallWidget(fixture), params)

@Preview
@Composable
fun NowNextLargePreview(@PreviewParameter(RoundLargeWidgetPreviewParams::class) params: WearWidgetParams) =
    WearWidgetPreview(NowNextLargeWidget(fixture), params)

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
        NowNextSmallWidget { ConferenceSnapshotSource.Result.Missing(NoSnapshot.NoConference) },
        params,
    )
