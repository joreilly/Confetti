package dev.johnoreilly.confetti.wear.widget

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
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
import androidx.glance.wear.tooling.preview.WearWidgetPreview
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.widgetPreviewSession
import dev.johnoreilly.confetti.livery.widgetPreviewStyling
import dev.johnoreilly.confetti.wear.complication.Previews
import dev.johnoreilly.confetti.wear.sdui.widget.NextSessionWidget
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

@Suppress("RestrictedApi", "RestrictedApiAndroidX")
@Composable
private fun NextSessionPreview(params: WearWidgetParams) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val bitmap = remember(context, params, density) {
        val widget = object : NextSessionWidget() {
            override val styling = widgetPreviewStyling(context)
            override val sessions = NextSessionSource { widgetPreviewSession() }
        }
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
        fun drawFrame() {
            player.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
            )
            player.layout(0, 0, width, height)
            player.draw(object : Canvas(result) {
                @Suppress("DEPRECATION")
                override fun drawText(text: String, x: Float, y: Float, paint: android.graphics.Paint) {
                    System.err.println("Session label $text $x $y $matrix $clipBounds")
                    super.drawText(text, x, y, paint)
                }
            })
        }

        // RemoteComposeView creates its paint context on first draw. A detached preview
        // needs an explicit second layout, including the inner view, to measure the text.
        drawFrame()
        result.eraseColor(android.graphics.Color.TRANSPARENT)
        document.invalidateMeasure()
        player.forcePreviewLayout()
        drawFrame()
        System.err.println("Session frame ${width}x$height " + document.displayHierarchy())
        result.asImageBitmap()
    }
    // Keep tooling renders at the widget size. On a watch, centre the preview clear of the round corners.
    val frame = if (LocalInspectionMode.current) Modifier else Modifier.fillMaxSize()
    Box(frame, contentAlignment = Alignment.Center) {
        Image(bitmap, contentDescription = null, modifier = Modifier.size(params.widthDp.dp, params.heightDp.dp))
    }
}

private fun View.forcePreviewLayout() {
    forceLayout()
    if (this is ViewGroup) {
        for (index in 0 until childCount) getChildAt(index).forcePreviewLayout()
    }
}
