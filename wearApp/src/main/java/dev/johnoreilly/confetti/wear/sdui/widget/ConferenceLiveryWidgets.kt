package dev.johnoreilly.confetti.wear.sdui.widget

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import dev.johnoreilly.confetti.wear.widget.SpeakerPhotos
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetData
import dev.johnoreilly.confetti.livery.ConfettiContract
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.ContractData
import dev.johnoreilly.confetti.livery.CountdownCard
import dev.johnoreilly.confetti.livery.CountdownContract
import dev.johnoreilly.confetti.livery.NowNextCard
import dev.johnoreilly.confetti.livery.NowNextContract
import dev.johnoreilly.confetti.livery.NowNextSession
import dev.johnoreilly.confetti.livery.VenueCard
import dev.johnoreilly.confetti.livery.VenueContract
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import dev.johnoreilly.confetti.wear.widget.ConferenceSnapshot
import dev.johnoreilly.confetti.wear.widget.ConferenceSnapshotSource
import dev.johnoreilly.confetti.wear.widget.CountdownWidget
import dev.johnoreilly.confetti.wear.widget.DirectionsActivity
import dev.johnoreilly.confetti.wear.widget.SlotOffsets
import dev.johnoreilly.confetti.wear.widget.SlotStepReceiver
import dev.johnoreilly.confetti.wear.widget.WidgetColors
import dev.johnoreilly.confetti.wear.widget.WidgetRefreshWorker
import dev.johnoreilly.confetti.wear.widget.deviceMinuteOfDay
import dev.johnoreilly.confetti.wear.widget.hhmm
import dev.johnoreilly.confetti.wear.widget.messageWidget
import dev.johnoreilly.confetti.wear.widget.openApp
import dev.johnoreilly.confetti.wear.widget.speakerPhotoUrl
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.client.ImageResolver
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.instantiate.WidgetTap
import ee.schimke.livery.widgets.wear.LiveryWearWidget
import ee.schimke.livery.widgets.wear.WearWidgetSlot
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.ConcurrentHashMap

/** The app image key a speaker photo at [url] is bound as (see [speakerPhotoImages]). */
private const val SPEAKER_PHOTO = "speaker-photo/"

/** [url]'s speaker photo as an app image value. */
fun speakerPhotoRef(url: String): String = "app:$SPEAKER_PHOTO$url"

/**
 * The Livery app image loader for [speakerPhotoRef]s: the watch's own [SpeakerPhotos] crop
 * (small and round, as the app's widget draws it), as a PNG. A photo it can't get draws clear, so
 * the design's placeholder shows rather than the widget falling back.
 */
fun speakerPhotoImages(context: Context, photos: SpeakerPhotos): suspend (String, Int, Int) -> ByteString? = { key, _, _ ->
    key.removePrefix(SPEAKER_PHOTO).takeIf { key.startsWith(SPEAKER_PHOTO) }?.let { url ->
        val bitmap = runCatching { photos.load(context, listOf(url))[url] }.getOrNull()
        val png = bitmap?.asAndroidBitmap()?.let { b ->
            ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
        (png ?: CLEAR_PNG).toByteString()
    }
}

/** A 1×1 transparent PNG. */
private val CLEAR_PNG = android.util.Base64.decode(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAC0lEQVR4nGNgAAIAAAUAAXpeqz8AAAAASUVORK5CYII=", android.util.Base64.DEFAULT,
)

/**
 * The app's conference widgets (Now & Next, the countdown, the venue) drawn from the conference
 * series' Livery catalog instead of the app's own documents: the same data, from the same
 * snapshot of the watch's cache, bound to the series' design for the contract (Confetti's base
 * design, or droidcon's or KotlinConf's override), in its dark pack.
 *
 * Offered in place of the app's while Livery is on ([LiveryWidgetComponents]).
 * What a tap does is the app's, as in its own widgets: each contract action maps to the same
 * intent, keyed by what this instance last drew.
 */
abstract class ConferenceLiveryWidget(private val contract: ConfettiContract) : LiveryWearWidget(), KoinComponent {
    private val styling: LiveryStyling by inject()
    private val source: ConferenceSnapshotSource by inject()

    /** What this widget binds for [snapshot], or why it has nothing (a line for its fallback). */
    protected abstract suspend fun data(context: Context, slot: WearWidgetSlot, snapshot: ConferenceSnapshot): Bound

    /** What [action] opens, from what instance [instanceId] last drew ([Drawn]). */
    protected abstract fun tap(context: Context, instanceId: Int, drawn: Drawn?, action: String): PendingIntent?

    sealed interface Bound {
        data class Card(val data: ContractData, val drawn: Drawn) : Bound
        data class Message(val text: String) : Bound
    }

    /** What an instance drew, for its taps: the conference, and the sessions or day it showed. */
    data class Drawn(val conference: String, val sessions: List<String> = emptyList(), val day: String? = null)

    override suspend fun plan(context: Context, slot: WearWidgetSlot): PlanResult {
        val snapshot = when (val result = source.load()) {
            is ConferenceSnapshotSource.Result.Ready -> result.snapshot
            is ConferenceSnapshotSource.Result.Missing -> return PlanResult.Fallback(message(result.reason.message))
        }
        val bound = when (val b = data(context, slot, snapshot)) {
            is Bound.Message -> return PlanResult.Fallback(message(b.text))
            is Bound.Card -> b
        }
        val catalog = styling.catalog(snapshot.id) ?: return PlanResult.Fallback("no catalog for ${snapshot.id}")
        drawn[slot.instanceId] = bound.drawn
        // The series' design for this contract and container, as the app's own slots ask (by series tag).
        val query = TemplateQuery(
            contract.ref, slot.caps,
            widthDp = slot.frame.widthDp.toInt(), heightDp = slot.frame.heightDp.toInt(),
            tags = mapOf(ConferenceSeries.TAG to catalog.series), minor = contract.minor,
            facts = ConferenceSeries.facts(snapshot.id, ConferenceSeries.WATCH),
        )
        return catalog.planner.forAppData(
            query, bound.data.toJson(),
            // A widget's theme is baked in: the series' dark pack, as a watch is dark.
            extra = catalog.theme(dark = true)() ?: Bindings.EMPTY,
        )
    }

    // Every catalog shares the app's image rules (Now & Next's speaker photos).
    override fun images(context: Context): ImageResolver =
        styling.catalogs.values.firstNotNullOf { it.imageResolver }

    override fun tapIntent(context: Context, instanceId: Int, index: Int, tap: WidgetTap): PendingIntent =
        tap(context, instanceId, drawn[instanceId], tap.action)
            ?: context.openApp("conferences", instanceId * 100 + index)

    override fun fallback(context: Context, slot: WearWidgetSlot, reason: String): WearWidgetData {
        // A line of the widget's own is shown as is; Livery's own reasons (no template, a refused
        // binding) aren't for the wrist.
        val text = reason.removePrefix(MESSAGE).takeIf { reason.startsWith(MESSAGE) } ?: "Open Confetti"
        return messageWidget(WidgetColors.Default, text) { it.openApp("conferences", slot.instanceId) }
    }

    companion object {
        private const val MESSAGE = "message:"
        private fun message(text: String) = "$MESSAGE$text"

        /** Each widget instance's last drawn data: what its taps open. */
        private val drawn = ConcurrentHashMap<Int, Drawn>()

        suspend fun updateNowNext(context: Context) {
            LiveryNowNextSmallWidget().triggerUpdateAll(context)
            LiveryNowNextLargeWidget().triggerUpdateAll(context)
        }

        suspend fun updateAll(context: Context) {
            updateNowNext(context)
            LiveryCountdownWidget().triggerUpdateAll(context)
            LiveryVenueSmallWidget().triggerUpdateAll(context)
            LiveryVenueLargeWidget().triggerUpdateAll(context)
        }
    }
}

/**
 * Now & Next: the slot this instance is stepped to ([SlotOffsets], as the app's own widget keeps
 * it), its sessions bookmarked first with their first speaker's photo. The design decides how many
 * it draws (up to three); the rest are counted in "more".
 */
abstract class LiveryNowNextWidget : ConferenceLiveryWidget(NowNextContract) {
    override suspend fun data(context: Context, slot: WearWidgetSlot, snapshot: ConferenceSnapshot): Bound {
        val offsets = SlotOffsets(context)
        val instance = slot.instanceId
        val positioned = snapshot.slots.at(snapshot.now, offsets.get(instance))
            ?: return Bound.Message("No sessions yet")
        // Keep the stored offset inside the agenda, as the app's own widget does.
        val effective = positioned.index - snapshot.slots.currentIndex(snapshot.now)
        if (effective != offsets.get(instance)) offsets.set(instance, effective)
        WidgetRefreshWorker.scheduleNextBoundary(context, snapshot)

        val sessions = snapshot.bookmarkedFirst(positioned.slot)
        val card = NowNextCard(
            label = positioned.label.text,
            time = positioned.slot.start.hhmm(),
            // The design counts down to it on the watch ("in 12 min"), as the app's widget does.
            startMinute = snapshot.deviceMinuteOfDay(positioned.slot.start),
            hasPrevious = positioned.hasPrevious,
            hasNext = positioned.hasNext,
            sessions = sessions.map { s ->
                NowNextSession(
                    title = if (s.id in snapshot.bookmarks) "★ ${s.title}" else s.title,
                    room = s.room?.name,
                    speakers = s.speakers.joinToString { it.sessionSpeakerDetails.name },
                    // The watch's own small, round crop (SpeakerPhotos), as the app's widget draws:
                    // a speaker's full photo would take a widget past its size budget.
                    photo = s.speakerPhotoUrl?.let { speakerPhotoRef(it) },
                )
            },
        )
        return Bound.Card(card, Drawn(snapshot.id, sessions.map { it.id }, positioned.slot.start.date.toString()))
    }

    override fun tap(context: Context, instanceId: Int, drawn: Drawn?, action: String): PendingIntent? {
        val c = NowNextContract
        return when (action) {
            c.previous.name -> SlotStepReceiver.intent(context, instanceId, -1)
            c.next.name -> SlotStepReceiver.intent(context, instanceId, +1)
            c.agenda.name -> drawn?.let { context.openApp("sessions/${it.conference}/${it.day}", instanceId * 10 + 1) }
            else -> {
                val index = c.open.indexOfFirst { it.name == action }
                val session = drawn?.sessions?.getOrNull(index) ?: return null
                context.openApp("session/${drawn.conference}/$session", session.hashCode())
            }
        }
    }
}

/** Days until the conference, or which day of it this is: the app's own countdown text. */
open class LiveryCountdownWidget : ConferenceLiveryWidget(CountdownContract) {
    override suspend fun data(context: Context, slot: WearWidgetSlot, snapshot: ConferenceSnapshot): Bound {
        val (name, value) = CountdownWidget.countdownText(snapshot.name, snapshot.phase)
        return Bound.Card(CountdownCard(name, value), Drawn(snapshot.id))
    }

    override fun tap(context: Context, instanceId: Int, drawn: Drawn?, action: String): PendingIntent? =
        drawn?.let { context.openApp("home/${it.conference}", 2) }
}

/** The venue: a tap opens the watch's maps on it ([DirectionsActivity] falls back to the phone). */
abstract class LiveryVenueWidget : ConferenceLiveryWidget(VenueContract) {
    override suspend fun data(context: Context, slot: WearWidgetSlot, snapshot: ConferenceSnapshot): Bound {
        val venue = snapshot.venue ?: return Bound.Message("No venue for ${snapshot.name} yet")
        return Bound.Card(VenueCard(venue.name, venue.address), Drawn(snapshot.id))
    }

    override fun tap(context: Context, instanceId: Int, drawn: Drawn?, action: String): PendingIntent? =
        drawn?.let { DirectionsActivity.intent(context, it.conference) }
}

open class LiveryNowNextSmallWidget : LiveryNowNextWidget()

open class LiveryNowNextLargeWidget : LiveryNowNextWidget()

open class LiveryVenueSmallWidget : LiveryVenueWidget()

open class LiveryVenueLargeWidget : LiveryVenueWidget()

@AssociateWithGlanceWearWidget(LiveryNowNextSmallWidget::class)
class LiveryNowNextSmallWidgetService : GlanceWearWidgetService() {
    override val widget = LiveryNowNextSmallWidget()
}

@AssociateWithGlanceWearWidget(LiveryNowNextLargeWidget::class)
class LiveryNowNextLargeWidgetService : GlanceWearWidgetService() {
    override val widget = LiveryNowNextLargeWidget()
}

@AssociateWithGlanceWearWidget(LiveryCountdownWidget::class)
class LiveryCountdownWidgetService : GlanceWearWidgetService() {
    override val widget = LiveryCountdownWidget()
}

@AssociateWithGlanceWearWidget(LiveryVenueSmallWidget::class)
class LiveryVenueSmallWidgetService : GlanceWearWidgetService() {
    override val widget = LiveryVenueSmallWidget()
}

@AssociateWithGlanceWearWidget(LiveryVenueLargeWidget::class)
class LiveryVenueLargeWidgetService : GlanceWearWidgetService() {
    override val widget = LiveryVenueLargeWidget()
}
