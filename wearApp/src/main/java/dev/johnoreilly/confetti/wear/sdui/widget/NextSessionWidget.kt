package dev.johnoreilly.confetti.wear.sdui.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetData
import dev.johnoreilly.confetti.di.graph
import dev.johnoreilly.confetti.livery.BookmarkedNextSession
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.NextSession
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.widgetPlan
import dev.johnoreilly.confetti.sdui.NextSessionWidgetGraph
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import ee.schimke.livery.client.ImageResolver
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.instantiate.WidgetTap
import ee.schimke.livery.widgets.wear.WearWidgetSlot
import dev.johnoreilly.confetti.wear.widget.messageWidget
import dev.johnoreilly.confetti.wear.widget.openApp
import java.util.concurrent.ConcurrentHashMap

/**
 * The next session the user bookmarked (or the one on now), as a Glance Wear widget drawn from its
 * conference series' Livery catalog: the series' session design's `wear:small` or `wear:large`
 * template, in its dark pack. A tap opens the session.
 *
 * It draws only what is on the watch already (Livery never waits on the network for a widget): the
 * bookmarks from Apollo's cache, the templates from the APK's bundled catalogs or a refreshed copy.
 * With nothing to show (no conference, signed out, nothing bookmarked ahead) it draws a line of
 * text saying so. The session comes from [NextSessionSource] (the user's bookmarks, [BookmarkedNextSession]).
 *
 * Glance Wear's picker offers one container type per service, so each container has its own
 * subclass and service ([NextSessionSmallWidget], [NextSessionLargeWidget]); the template is
 * chosen per render from the container the watch reports.
 */
abstract class NextSessionWidget : StyledWearWidget() {
    override fun styling(context: Context): LiveryStyling = context.graph<NextSessionWidgetGraph>().liveryStyling
    protected open fun sessions(context: Context): NextSessionSource =
        context.graph<NextSessionWidgetGraph>().nextSession

    override suspend fun plan(context: Context, slot: WearWidgetSlot): PlanResult {
        val next = when (val n = sessions(context).next()) {
            is NextSession.Session -> n
            is NextSession.Nothing -> return PlanResult.Fallback(n.reason)
        }
        shown[slot.instanceId] = next.conference to next.session.id
        // Keep the complete title for accessibility. The image pass fits only the visible label.
        return next.widgetPlan(
            styling(context), slot.caps, slot.frame.widthDp.toInt(), slot.frame.heightDp.toInt(), ConferenceSeries.WATCH,
        )
    }

    override fun fitSingleLine(slot: WearWidgetSlot) = slot.caps.container == WearWidgetSlot.CONTAINER_SMALL

    // The session design draws no images; every catalog shares the app's image rules.
    override fun images(context: Context): ImageResolver =
        styling(context).catalogs.values.firstNotNullOf { it.imageResolver }

    override fun tapIntent(context: Context, instanceId: Int, index: Int, tap: WidgetTap): PendingIntent {
        // The session contract's one widget tap is `open`, which takes no arguments: the widget
        // knows which session it drew.
        val uri = shown[instanceId]?.let { (conference, session) -> "confetti://confetti/session/$conference/$session" }
            ?: "confetti://confetti/conferences"
        return PendingIntent.getActivity(
            context, instanceId * 100 + index,
            Intent(Intent.ACTION_VIEW, uri.toUri()).setPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    override fun fallback(context: Context, slot: WearWidgetSlot, reason: String): WearWidgetData {
        val text = when (reason) {
            NextSession.NO_CONFERENCE -> "Choose a conference"
            NextSession.SIGNED_OUT -> "Sign in for bookmarks"
            NextSession.NOTHING_AHEAD -> "No upcoming bookmarks"
            else -> "Open Confetti"
        }
        return messageWidget(text) { it.openApp("conferences", slot.instanceId) }
    }

    companion object {
        /** Each widget instance's last drawn session (conference, id): what its tap opens. */
        private val shown = ConcurrentHashMap<Int, Pair<String, String>>()

        /** Redraws every placed widget: after a bookmark changes. */
        suspend fun updateAll(context: Context) {
            NextSessionSmallWidget().triggerUpdateAll(context)
            NextSessionLargeWidget().triggerUpdateAll(context)
        }
    }
}

class NextSessionSmallWidget : NextSessionWidget() {
    // The tile picker requests TILE_COMPAT for both services, which Livery maps to large.
    override fun capabilities(context: Context, container: String) =
        super.capabilities(context, WearWidgetSlot.CONTAINER_SMALL)
}

class NextSessionLargeWidget : NextSessionWidget()

@AssociateWithGlanceWearWidget(NextSessionSmallWidget::class)
class NextSessionSmallWidgetService : GlanceWearWidgetService() {
    override val widget = NextSessionSmallWidget()
}

@AssociateWithGlanceWearWidget(NextSessionLargeWidget::class)
class NextSessionLargeWidgetService : GlanceWearWidgetService() {
    override val widget = NextSessionLargeWidget()
}
