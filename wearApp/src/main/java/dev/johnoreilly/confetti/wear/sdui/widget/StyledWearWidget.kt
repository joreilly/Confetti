package dev.johnoreilly.confetti.wear.sdui.widget

import android.content.Context
import android.util.Log
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import ee.schimke.composeai.rcplayer.compose.RcComposeTextRasterizer
import ee.schimke.composeai.rcplayer.compose.RcTypefaceLoader
import ee.schimke.composeai.rcplayer.edit.hasCustomFamily
import ee.schimke.livery.client.RenderPlan
import ee.schimke.livery.instantiate.WidgetTextImages
import ee.schimke.livery.widgets.wear.LiveryWearWidget
import ee.schimke.livery.widgets.wear.WearWidgetSlot
import kotlinx.coroutines.CancellationException

/**
 * A Livery widget whose labels in a catalog's own font are drawn as images: the watch's text
 * renderer has no catalog fonts. Only a template gets this. The app's line of text and Livery's
 * "update your watch" prompt stay text, which the oldest renderer can draw.
 */
abstract class StyledWearWidget : LiveryWearWidget() {
    /** The catalogs this widget draws from. */
    protected abstract fun styling(context: Context): LiveryStyling

    /** Whether [slot]'s single-line labels are drawn as images too, to fit their ellipsis. */
    protected open fun fitSingleLine(slot: WearWidgetSlot): Boolean = false

    final override suspend fun textImages(context: Context, slot: WearWidgetSlot, plan: RenderPlan): WidgetTextImages? {
        val fit = fitSingleLine(slot)
        val template = plan.template
        if (!fit && template.assets.none { it.font != null }) return null
        // From the template, not from what this widget last planned: one service can be drawing a
        // preview and a placed widget at once.
        val catalog = styling(context).catalogs[template.design?.tags?.get(ConferenceSeries.TAG)] ?: return null
        val loader = try {
            catalog.resources.typefaces(template)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("StyledWearWidget", "Catalog fonts unavailable", e)
            RcTypefaceLoader.Default
        }
        val width = (slot.frame.widthDp - 2 * slot.frame.horizontalPaddingDp - 4f).coerceAtLeast(1f)
        return WidgetTextImages(RcComposeTextRasterizer(context, loader), wrapWidthDp = { width }) { style ->
            // Glance's baseline TextLayout clips even with Ellipsis set.
            style.hasCustomFamily() || (fit && style.maxLines == 1)
        }
    }
}
