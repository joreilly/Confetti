package dev.johnoreilly.confetti.wear.widget

import android.content.Context
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.core.WearWidgetParams
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/**
 * Days until the selected conference: "12 days" before it, "Day 2 of 3" during it. Tapping opens
 * the conference in Confetti. Small container only: one number doesn't need more room.
 */
class CountdownWidget(
    /** A fixed conference for previews; the watch's cache otherwise. */
    private val fixed: ConferenceSnapshotSource? = null,
) : GlanceWearWidget(), KoinComponent {
    private val source: ConferenceSnapshotSource by lazy { fixed ?: get() }

    override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData =
        when (val result = source.load()) {
            is ConferenceSnapshotSource.Result.Missing ->
                messageWidget(WidgetColors.Default, result.reason.message) { it.openApp("conferences", 0) }
            is ConferenceSnapshotSource.Result.Ready -> countdownDocument(result.snapshot)
        }

    companion object {
        fun countdownDocument(snapshot: ConferenceSnapshot): WearWidgetData {
            val colors = WidgetColors.of(snapshot.themeColor)
            val (label, value) = countdownText(snapshot.name, snapshot.phase)
            return WearWidgetDocument(colors.containerBrush) {
                LabelledValue(label, value, colors, onClick = { it.openApp("home/${snapshot.id}", 2) }, valueSize = 20)
            }
        }

        /** The widget's label and value (and the complication's long text, joined). */
        fun countdownText(name: String, phase: ConferencePhase?): Pair<String, String> = when (phase) {
            null -> name to "Dates to be announced"
            is ConferencePhase.Before -> when (phase.days) {
                1 -> name to "Tomorrow"
                else -> name to "in ${phase.days} days"
            }
            is ConferencePhase.During -> name to "Day ${phase.day} of ${phase.of}"
            ConferencePhase.After -> name to "See you next time"
        }

        suspend fun updateAll(context: Context) = CountdownWidget().triggerUpdateAll(context)
    }
}

@AssociateWithGlanceWearWidget(CountdownWidget::class)
class CountdownWidgetService : GlanceWearWidgetService() {
    override val widget = CountdownWidget()
}
