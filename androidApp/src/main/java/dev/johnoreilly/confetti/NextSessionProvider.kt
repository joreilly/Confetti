package dev.johnoreilly.confetti

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.DevOptionArms
import dev.johnoreilly.confetti.livery.FirebaseSduiArms
import dev.johnoreilly.confetti.livery.NextSession
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.SduiExperiment
import dev.johnoreilly.confetti.livery.formFactor
import dev.johnoreilly.confetti.livery.widgetPlan
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import dev.johnoreilly.confetti.ui.livery.toSessionCard
import ee.schimke.livery.client.ImageResolver
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.client.RenderPlan
import ee.schimke.livery.instantiate.WidgetTap
import ee.schimke.livery.widgets.launcher.LiveryLauncherWidgetProvider
import ee.schimke.livery.widgets.launcher.WidgetSlot
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

internal fun NextSession.Session.launcherDescription(): String {
    val card = session.toSessionCard(now, isBookmarked = true)
    val status = if (card.live) "Now" else "Next"
    return listOfNotNull(status, card.time, card.title, card.room, card.speakers).filter { it.isNotBlank() }.joinToString(", ")
}

open class NextSessionProvider : LiveryLauncherWidgetProvider(), KoinComponent {
    private val styling: LiveryStyling by inject()
    private val arms: FirebaseSduiArms by inject()
    private val sessions: NextSessionSource by inject()

    // Livery serializes planning and tap creation. The resulting PendingIntent retains the
    // session URI even after the receiver and the process are gone.
    private var destination: Uri? = null

    private var description: String? = null

    override suspend fun plan(context: Context, slot: WidgetSlot): PlanResult {
        destination = null
        description = null
        val next = when (val result = sessions.next()) {
            is NextSession.Nothing -> return PlanResult.Fallback(result.reason)
            is NextSession.Session -> result
        }
        val series = ConferenceSeries.of(next.conference) ?: ConferenceSeries.BASE
        if (DevOptionArms(arms).arm(series) != SduiExperiment.LIVERY) return PlanResult.Fallback("disabled")
        destination = Uri.parse("https://confetti-app.dev/conference").buildUpon()
            .appendPath(next.conference).appendPath("session").appendPath(next.session.id).build()
        description = next.launcherDescription()
        return next.widgetPlan(styling, slot.caps, slot.widthDp, slot.heightDp, formFactor(context))
    }

    override fun snapshotDescription(context: Context, slot: WidgetSlot, plan: RenderPlan) = description

    override fun images(context: Context): ImageResolver =
        styling.catalogs.values.firstNotNullOf { it.imageResolver }

    private fun open(context: Context, widgetId: Int, uri: Uri?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
        if (uri != null) intent.setAction(Intent.ACTION_VIEW).setData(uri)
        return PendingIntent.getActivity(
            context, widgetId, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    override fun tapIntent(context: Context, widgetId: Int, actionId: Int, action: String) =
        open(context, widgetId, destination.takeIf { action == "open" })

    override suspend fun onTap(context: Context, widgetId: Int, tap: WidgetTap) = Unit

    override fun fallback(context: Context, widgetId: Int, reason: String): RemoteViews {
        val message = when (reason) {
            NextSession.NO_CONFERENCE -> R.string.widget_choose_conference
            NextSession.SIGNED_OUT -> R.string.widget_sign_in
            NextSession.NOTHING_AHEAD -> R.string.widget_no_bookmarks
            else -> R.string.widget_open
        }
        return RemoteViews(context.packageName, R.layout.next_session).apply {
            setTextViewText(R.id.widget_message, context.getString(message))
            setOnClickPendingIntent(R.id.widget_message, open(context, widgetId, null))
        }
    }
}
