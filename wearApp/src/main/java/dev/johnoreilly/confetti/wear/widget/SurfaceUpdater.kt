package dev.johnoreilly.confetti.wear.widget

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.johnoreilly.confetti.wear.complication.CountdownComplicationService
import dev.johnoreilly.confetti.wear.complication.NextSessionComplicationService
import dev.johnoreilly.confetti.wear.complication.NowNextComplicationService
import dev.johnoreilly.confetti.wear.complication.VenueComplicationService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import java.util.concurrent.TimeUnit
import kotlin.time.Clock

/**
 * Redraws what Confetti puts outside the app (the widgets and complications) after what they show
 * changes: a bookmark, the selected conference, a schedule refresh. The sduiDebug build adds its
 * Livery widgets.
 */
open class SurfaceUpdater(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    open fun updateAll() {
        scope.launch { updateAllNow() }
    }

    /** Every widget and complication, now: what [updateAll] launches, and the slot refresh runs. */
    suspend fun updateAllNow() {
        updateComplications(context)
        updateWidgets(context)
        runCatching { updateVariantWidgets(context) }.onFailure { Log.w(TAG, "Widget update failed", it) }
    }

    /** The Now/Next widgets, after a step back or forward: the build's own, whichever draws them. */
    open suspend fun updateNowNext(context: Context) {
        NowNextWidget.updateAll(context)
    }

    /** A build variant's own widgets (sduiDebug: its Livery widgets). */
    protected open suspend fun updateVariantWidgets(context: Context) {}

    companion object {
        private const val TAG = "SurfaceUpdater"

        val complications = listOf(
            NextSessionComplicationService::class.java,
            NowNextComplicationService::class.java,
            CountdownComplicationService::class.java,
            VenueComplicationService::class.java,
        )

        fun updateComplications(context: Context) = complications.forEach {
            ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, it)).requestUpdateAll()
        }

        suspend fun updateWidgets(context: Context) {
            // Glance Wear needs API 30; older watches don't host widgets.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
            // One widget failing to draw (too large for the binder, say) mustn't stop the rest.
            for (update in listOf(NowNextWidget::updateAll, CountdownWidget::updateAll, VenueWidget::updateAll)) {
                runCatching { update(context) }.onFailure { Log.w(TAG, "Widget update failed", it) }
            }
        }
    }
}

/**
 * Redraws the time-driven surfaces (Now/Next, the countdown, their complications) when the agenda
 * moves on: at the next slot start or end, and at midnight for the day count.
 */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    override suspend fun doWork(): Result {
        // The app's updater, so a build variant's own widgets move on with the agenda too.
        val updater = runCatching { get<SurfaceUpdater>() }.getOrNull()
        if (updater != null) {
            updater.updateAllNow()
        } else {
            SurfaceUpdater.updateComplications(applicationContext)
            SurfaceUpdater.updateWidgets(applicationContext)
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "widget-slot-refresh"

        /** Schedules one redraw at the next boundary after [snapshot]'s now, replacing any earlier one. */
        fun scheduleNextBoundary(context: Context, snapshot: ConferenceSnapshot, clock: Clock = Clock.System) {
            val boundary = nextBoundary(snapshot.slots, snapshot.now) ?: return
            val delayMs = snapshot.epochSecond(boundary) * 1000 - clock.now().toEpochMilliseconds()
            if (delayMs <= 0) return
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    NAME,
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                        // A few seconds late, so the slot has started when the widgets redraw.
                        .setInitialDelay(delayMs + 5_000, TimeUnit.MILLISECONDS)
                        .build(),
                )
            }.onFailure { Log.w("WidgetRefreshWorker", "Couldn't schedule a refresh", it) }
        }

        /** The first slot start or end after [now]. */
        fun nextBoundary(slots: TimeSlots, now: LocalDateTime): LocalDateTime? =
            slots.slots.asSequence().flatMap { sequenceOf(it.start, it.end) }.filter { it > now }.minOrNull()
    }
}
