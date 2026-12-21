package dev.johnoreilly.confetti.wear.sdui.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteText
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.ui.graphics.Color
import androidx.core.net.toUri
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetBrush
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.color
import dev.johnoreilly.confetti.livery.BookmarkedNextSession
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.NextSession
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.widgetPlan
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import dev.johnoreilly.confetti.ui.livery.toSessionCard
import ee.schimke.composeai.rcwidget.RcWearContainerType
import ee.schimke.composeai.rcwidget.RcWearFrame
import ee.schimke.livery.client.ImageResolver
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.instantiate.WidgetTap
import ee.schimke.livery.widgets.wear.LiveryWearWidget
import ee.schimke.livery.widgets.wear.WearWidgetSlot
import java.util.concurrent.ConcurrentHashMap
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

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
abstract class NextSessionWidget : LiveryWearWidget(), KoinComponent {
    protected open val styling: LiveryStyling by inject()
    protected open val sessions: NextSessionSource by inject()

    override suspend fun plan(context: Context, slot: WearWidgetSlot): PlanResult {
        val next = when (val n = sessions.next()) {
            is NextSession.Session -> n
            is NextSession.Nothing -> return PlanResult.Fallback(n.reason)
        }
        shown[slot.instanceId] = next.conference to next.session.id
        val frame = if (slot.caps.container == WearWidgetSlot.CONTAINER_SMALL) {
            slot.frame.copy(type = RcWearContainerType.SMALL)
        } else slot.frame
        return next.fitSmallTitle(context, frame).widgetPlan(
            styling, slot.caps, slot.frame.widthDp.toInt(), slot.frame.heightDp.toInt(), ConferenceSeries.WATCH,
        )
    }

    // The session design draws no images; every catalog shares the app's image rules.
    override fun images(context: Context): ImageResolver =
        styling.catalogs.values.firstNotNullOf { it.imageResolver }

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
            NextSession.NO_CONFERENCE -> "Choose a conference in Confetti"
            NextSession.SIGNED_OUT -> "Sign in to Confetti to see your bookmarks"
            NextSession.NOTHING_AHEAD -> "No bookmarked sessions coming up"
            else -> "Open Confetti"
        }
        return WearWidgetDocument(WearWidgetBrush.color(RemoteColor(Color(0xFF202124)))) {
            RemoteBox(RemoteModifier.fillMaxSize(), contentAlignment = RemoteAlignment.Center) {
                RemoteText(text.rs, color = RemoteColor(Color.White))
            }
        }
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

// Glance's baseline TextLayout clips single-line overflow even with Ellipsis set.
// Fit only the Wear binding, leaving the session, launcher and multiline titles intact.
internal fun NextSession.Session.fitSmallTitle(context: Context, frame: RcWearFrame): NextSession.Session {
    if (frame.type != RcWearContainerType.SMALL) return this
    val compact = frame.heightDp - 2 * frame.verticalPaddingDp < 34f
    val metrics = context.resources.displayMetrics
    val paint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_SP, if (compact) 12f else 14f, metrics,
        )
    }
    val prefix = if (compact) session.toSessionCard(now, isBookmarked = true).time + " · " else ""
    val width = (frame.widthDp - 2 * frame.horizontalPaddingDp - 4f) * metrics.density
    val title = TextUtils.ellipsize(
        session.title, paint, (width - paint.measureText(prefix)).coerceAtLeast(0f), TextUtils.TruncateAt.END,
    )
    return copy(session = session.copy(title = title.toString()))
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
