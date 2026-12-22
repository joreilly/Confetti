package dev.johnoreilly.confetti.wear.sdui.widget

import android.content.Context
import android.util.Log
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.core.WearWidgetRawContent
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import ee.schimke.composeai.rcplayer.compose.RcComposeTextRasterizer
import ee.schimke.composeai.rcplayer.compose.RcTypefaceLoader
import ee.schimke.composeai.rcplayer.edit.RcDisplay
import ee.schimke.composeai.rcplayer.edit.RcTargetProfiles
import ee.schimke.composeai.rcplayer.edit.hasCustomFamily
import ee.schimke.composeai.rcplayer.edit.styledTextAsImages
import ee.schimke.composeai.rcplayer.protocol.RcDocumentCodec
import ee.schimke.composeai.rcplayer.protocol.RcWireLimits
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.widgets.wear.LiveryWearWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

/** Resolve catalog fonts while Livery plans cache-only, then draw labels once bindings are static. */
abstract class StyledWearWidget : LiveryWearWidget() {
    // Plan and capture are separate callbacks. Keep fonts local to each request, even when the
    // same service is rendering a preview and a placed widget concurrently.
    private class Fonts : AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<Fonts>
        var loader: RcTypefaceLoader? = null
        var fitSingleLine = false
    }

    protected suspend fun PlanResult.withFonts(
        catalog: LiveryStyling.SeriesCatalog?,
        fitSingleLine: Boolean = false,
    ): PlanResult {
        val request = coroutineContext[Fonts] ?: return this
        if (this !is PlanResult.Ready || catalog == null) return this
        request.fitSingleLine = fitSingleLine
        if (fitSingleLine || plan.template.assets.any { it.font != null }) {
            request.loader = try {
                catalog.resources.typefaces(plan.template)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("StyledWearWidget", "Catalog fonts unavailable", e)
                RcTypefaceLoader.Default
            }
        }
        return this
    }

    final override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData {
        val fonts = Fonts()
        val frame = params.canvasFrame()
        val data = withContext(fonts) { super.provideWidgetData(context, frame) }
        val loader = fonts.loader ?: return data
        return object : WearWidgetData {
            override suspend fun captureRawContent(
                context: Context, params: WearWidgetParams, isInspectionMode: Boolean,
            ): WearWidgetRawContent {
                val raw = data.captureRawContent(context, params, isInspectionMode)
                return withContext(Dispatchers.Default) {
                    try {
                        val resources = context.resources
                        val display = RcDisplay(resources.displayMetrics.density, resources.configuration.fontScale)
                        val document = RcDocumentCodec.decode(raw.rcDocument, RcWireLimits())
                        val width = (frame.widthDp - 2 * frame.horizontalPaddingDp - 4f).coerceAtLeast(1f)
                        val result = document.styledTextAsImages(
                            RcTargetProfiles.WEAR_WIDGETS, RcComposeTextRasterizer(context, loader), display,
                            wrapWidth = { width },
                        ) { style ->
                            // Glance's baseline TextLayout clips even with Ellipsis set.
                            style.hasCustomFamily() || (fonts.fitSingleLine && style.maxLines == 1)
                        }
                        if (result.images.isEmpty()) return@withContext raw
                        val bytes = RcDocumentCodec.encode(result.document)
                        if (bytes.size > documentMaxBytes) return@withContext raw
                        WearWidgetRawContent(bytes, raw.extras, raw.widgetTitle)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("StyledWearWidget", "Using the host's text renderer", e)
                        raw
                    }
                }
            }
        }
    }
}

// Compatibility tiles report the inner rectangle but paint the document over the outer frame.
@Suppress("RestrictedApi")
internal fun WearWidgetParams.canvasFrame(): WearWidgetParams {
    if (containerType != ContainerInfo.CONTAINER_TYPE_TILE_COMPAT) return this
    val frame = LiveryWearWidget.frameOf(this)
    return WearWidgetParams(
        instanceId, containerType, frame.outerWidthDp, frame.outerHeightDp,
        horizontalPaddingDp, verticalPaddingDp, cornerRadiusDp, rendererVersion,
    )
}
