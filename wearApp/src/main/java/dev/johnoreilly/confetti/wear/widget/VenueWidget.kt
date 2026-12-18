package dev.johnoreilly.confetti.wear.widget

import android.content.Context
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteText
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.clip
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.fillMaxWidth
import androidx.compose.remote.creation.compose.modifier.height
import androidx.compose.remote.creation.compose.modifier.padding
import androidx.compose.remote.creation.compose.shapes.RemoteRoundedCornerShape
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.state.rsp
import androidx.compose.remote.creation.compose.text.RemoteFontWeight
import androidx.compose.remote.creation.compose.text.RemoteTextAlign
import androidx.compose.remote.creation.compose.text.RemoteTextOverflow
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.core.WearWidgetParams
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/**
 * The conference venue, and directions to it: a tap opens the watch's maps app on the venue
 * ([DirectionsActivity] falls back to the phone). Small: the venue's name. Large: its name and
 * address over a Directions button.
 */
abstract class VenueWidget(
    /** A fixed conference for previews; the watch's cache otherwise. */
    private val fixed: ConferenceSnapshotSource? = null,
) : GlanceWearWidget(), KoinComponent {
    private val source: ConferenceSnapshotSource by lazy { fixed ?: get() }

    override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData {
        val snapshot = when (val result = source.load()) {
            is ConferenceSnapshotSource.Result.Ready -> result.snapshot
            is ConferenceSnapshotSource.Result.Missing ->
                return messageWidget(WidgetColors.Default, result.reason.message) { it.openApp("conferences", 0) }
        }
        val colors = WidgetColors.of(snapshot.themeColor)
        val venue = snapshot.venue
            ?: return messageWidget(colors, "No venue for ${snapshot.name} yet") { it.openApp("home/${snapshot.id}", 3) }
        return venueDocument(snapshot.id, venue, colors, small = params.isSmall)
    }

    companion object {
        fun venueDocument(
            conference: String,
            venue: ConferenceSnapshot.Venue,
            colors: WidgetColors,
            small: Boolean,
        ): WearWidgetData = WearWidgetDocument(colors.containerBrush) {
            val directions = rememberPendingIntentAction { DirectionsActivity.intent(it, conference) }
            if (small) {
                LabelledValue("Directions", venue.name, colors, onClick = { DirectionsActivity.intent(it, conference) }, valueSize = 15)
            } else RemoteColumn(
                RemoteModifier.fillMaxSize(),
                verticalArrangement = RemoteArrangement.Center,
                horizontalAlignment = RemoteAlignment.CenterHorizontally,
            ) {
                RemoteText(
                    venue.name.rs, color = RemoteColor(colors.onSurface), fontSize = 15.rsp,
                    fontWeight = RemoteFontWeight.Bold, textAlign = RemoteTextAlign.Center,
                    maxLines = 1, overflow = RemoteTextOverflow.Ellipsis,
                )
                venue.address?.takeIf { it.isNotBlank() }?.let { address ->
                    RemoteText(
                        address.rs, color = RemoteColor(colors.onSurfaceVariant), fontSize = 11.rsp,
                        textAlign = RemoteTextAlign.Center, maxLines = 2, overflow = RemoteTextOverflow.Ellipsis,
                    )
                }
                RemoteBox(
                    RemoteModifier.padding(top = 6.rdp).fillMaxWidth().height(36.rdp)
                        .clip(RemoteRoundedCornerShape(18.rdp))
                        .background(RemoteColor(colors.primary))
                        .clickable(directions),
                    contentAlignment = RemoteAlignment.Center,
                ) {
                    RemoteText(
                        "Directions".rs, color = RemoteColor(colors.container),
                        fontSize = 13.rsp, fontWeight = RemoteFontWeight.Bold,
                    )
                }
            }
        }

        suspend fun updateAll(context: Context) {
            VenueSmallWidget().triggerUpdateAll(context)
            VenueLargeWidget().triggerUpdateAll(context)
        }
    }
}

class VenueSmallWidget(fixed: ConferenceSnapshotSource? = null) : VenueWidget(fixed)

class VenueLargeWidget(fixed: ConferenceSnapshotSource? = null) : VenueWidget(fixed)

@AssociateWithGlanceWearWidget(VenueSmallWidget::class)
class VenueSmallWidgetService : GlanceWearWidgetService() {
    override val widget = VenueSmallWidget()
}

@AssociateWithGlanceWearWidget(VenueLargeWidget::class)
class VenueLargeWidgetService : GlanceWearWidgetService() {
    override val widget = VenueLargeWidget()
}
