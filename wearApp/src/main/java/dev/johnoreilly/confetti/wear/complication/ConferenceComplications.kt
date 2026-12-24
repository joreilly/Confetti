package dev.johnoreilly.confetti.wear.complication

import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.CountDownTimeReference
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.MonochromaticImageComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.SmallImage
import androidx.wear.watchface.complications.data.SmallImageComplicationData
import androidx.wear.watchface.complications.data.SmallImageType
import androidx.wear.watchface.complications.data.TimeDifferenceComplicationText
import androidx.wear.watchface.complications.data.TimeDifferenceStyle
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import androidx.compose.ui.graphics.asAndroidBitmap
import dev.johnoreilly.confetti.R
import dev.johnoreilly.confetti.di.graph
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.wear.di.ComplicationGraph
import dev.johnoreilly.confetti.wear.di.ConferenceSnapshotGraph
import dev.johnoreilly.confetti.wear.widget.ConferencePhase
import dev.johnoreilly.confetti.wear.widget.ConferenceSnapshot
import dev.johnoreilly.confetti.wear.widget.ConferenceSnapshotSource
import dev.johnoreilly.confetti.wear.widget.countdownText
import dev.johnoreilly.confetti.wear.widget.DirectionsActivity
import dev.johnoreilly.confetti.wear.widget.SpeakerPhotos
import dev.johnoreilly.confetti.wear.widget.TimeSlot
import dev.johnoreilly.confetti.wear.widget.speakerPhotoUrl
import dev.johnoreilly.confetti.wear.widget.hhmm
import dev.johnoreilly.confetti.wear.widget.openApp
import java.time.Instant

/**
 * The conference complications share the widgets' snapshot of the watch's cache
 * ([ConferenceSnapshotSource]): each turns it into [ComplicationData] for the requested type, or
 * says why it can't in a "Confetti" short text that opens the app.
 */
abstract class ConferenceComplicationService : SuspendingComplicationDataSourceService() {
    private val source: ConferenceSnapshotSource by lazy { graph<ConferenceSnapshotGraph>().conferenceSnapshots }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? =
        when (val result = source.load()) {
            is ConferenceSnapshotSource.Result.Ready -> renderRequest(result.snapshot, request.complicationType)
            is ConferenceSnapshotSource.Result.Missing -> fallback(request.complicationType, result.reason.message)
        }

    /** For a live request: [render], after any loading it needs (the preview can't wait on it). */
    protected open suspend fun renderRequest(snapshot: ConferenceSnapshot, type: ComplicationType): ComplicationData? =
        render(snapshot, type)

    abstract fun render(snapshot: ConferenceSnapshot, type: ComplicationType): ComplicationData?

    override fun getPreviewData(type: ComplicationType): ComplicationData? = render(Previews.snapshot, type)

    protected fun text(value: String): ComplicationText = PlainComplicationText.Builder(value).build()

    protected fun icon(res: Int) = MonochromaticImage.Builder(Icon.createWithResource(this, res)).build()

    private fun fallback(type: ComplicationType, message: String): ComplicationData? = when (type) {
        ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text("Confetti"), text(message))
            .setTapAction(openApp("conferences", 0)).build()
        ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(message), text(message))
            .setTapAction(openApp("conferences", 0)).build()
        else -> NoDataComplicationData()
    }
}

/**
 * Days until the conference: "12d" (or "Day 2" during it) as short text, the countdown sentence as
 * long text, and the conference's days as a ranged value (how far through it today is).
 */
class CountdownComplicationService : ConferenceComplicationService() {
    override fun render(snapshot: ConferenceSnapshot, type: ComplicationType): ComplicationData? {
        val phase = snapshot.phase
        val tap = openApp("home/${snapshot.id}", 2)
        val (label, value) = countdownText(snapshot.name, phase)
        val short = when (phase) {
            is ConferencePhase.Before -> "${phase.days}d"
            is ConferencePhase.During -> "Day ${phase.day}"
            ConferencePhase.After, null -> "—"
        }
        val description = text("$label $value")
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text(short), description)
                .setTitle(text(snapshot.name.take(10)))
                .setMonochromaticImage(icon(R.drawable.ic_complication_event))
                .setTapAction(tap).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(value), description)
                .setTitle(text(label))
                .setMonochromaticImage(icon(R.drawable.ic_complication_event))
                .setTapAction(tap).build()
            ComplicationType.RANGED_VALUE -> {
                val days = snapshot.days.size.coerceAtLeast(1)
                val progress = when (phase) {
                    is ConferencePhase.During -> phase.day.toFloat()
                    ConferencePhase.After -> days.toFloat()
                    else -> 0f
                }
                RangedValueComplicationData.Builder(progress, 0f, days.toFloat(), description)
                    .setText(text(short))
                    .setMonochromaticImage(icon(R.drawable.ic_complication_event))
                    .setTapAction(tap).build()
            }
            else -> null
        }
    }
}

/**
 * The next time slot: when it starts, counting down on the watch face ("12 min") without Confetti
 * waking, and what's in it (your bookmark if you have one there).
 */
class NowNextComplicationService : ConferenceComplicationService() {
    private val photos: SpeakerPhotos by lazy { graph<ComplicationGraph>().speakerPhotos }

    /** Loads the speaker photo of the session it will show, for the types that can draw one. */
    override suspend fun renderRequest(snapshot: ConferenceSnapshot, type: ComplicationType): ComplicationData? {
        val url = if (type in PHOTO_TYPES) pick(snapshot)?.speakerPhotoUrl else null
        val photo = url?.let { runCatching { photos.load(this, listOf(it))[it] }.getOrNull() }
        return render(snapshot, type, photo?.asAndroidBitmap())
    }

    override fun render(snapshot: ConferenceSnapshot, type: ComplicationType): ComplicationData? =
        render(snapshot, type, photo = null)

    /** The next slot's session it shows: a bookmarked one if there is one. */
    private fun pick(snapshot: ConferenceSnapshot): SessionDetails? =
        snapshot.slots.next(snapshot.now)?.let { snapshot.bookmarkedFirst(it).firstOrNull() }

    fun render(snapshot: ConferenceSnapshot, type: ComplicationType, photo: Bitmap?): ComplicationData? {
        val next: TimeSlot = snapshot.slots.next(snapshot.now)
            ?: run {
                val finished = text(getString(R.string.slot_finished))
                return when (type) {
                    ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text(getString(R.string.slot_done)), finished)
                        .setTitle(text(getString(R.string.slot_next))).setTapAction(openApp("home/${snapshot.id}", 4)).build()
                    ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(finished, finished)
                        .setTapAction(openApp("home/${snapshot.id}", 4)).build()
                    ComplicationType.SMALL_IMAGE -> NoDataComplicationData()
                    else -> null
                }
            }
        val start = Instant.ofEpochSecond(snapshot.epochSecond(next.start))
        val pick = snapshot.bookmarkedFirst(next).first()
        val speakerPhoto = photo?.let { SmallImage.Builder(Icon.createWithBitmap(it), SmallImageType.PHOTO).build() }
        val tap: PendingIntent = if (pick.id in snapshot.bookmarks) {
            openApp("session/${snapshot.id}/${pick.id}", 5)
        } else {
            openApp("sessions/${snapshot.id}/${next.start.date}", 5)
        }
        val countdown = TimeDifferenceComplicationText.Builder(TimeDifferenceStyle.SHORT_SINGLE_UNIT, CountDownTimeReference(start))
            .setMinimumTimeUnit(java.util.concurrent.TimeUnit.MINUTES)
            .build()
        val description = text(getString(R.string.slot_next_description, next.start.hhmm(), pick.title))
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(countdown, description)
                .setTitle(text(next.start.hhmm()))
                .setTapAction(tap).build()
            ComplicationType.LONG_TEXT -> {
                val title = if (pick.id in snapshot.bookmarks) "★ ${pick.title}" else pick.title
                val more = next.sessions.size - 1
                LongTextComplicationData.Builder(text(title), description)
                    .setTitle(
                        TimeDifferenceComplicationText.Builder(TimeDifferenceStyle.SHORT_SINGLE_UNIT, CountDownTimeReference(start))
                            .setMinimumTimeUnit(java.util.concurrent.TimeUnit.MINUTES)
                            .setText("${next.start.hhmm()} · ^1${if (more > 0) " · +$more" else ""}")
                            .build(),
                    )
                    .setMonochromaticImage(icon(R.drawable.ic_complication_schedule))
                    .apply { speakerPhoto?.let { setSmallImage(it) } }
                    .setTapAction(tap).build()
            }
            ComplicationType.SMALL_IMAGE -> speakerPhoto
                ?.let { SmallImageComplicationData.Builder(it, description).setTapAction(tap).build() }
                ?: NoDataComplicationData()
            else -> null
        }
    }

    private companion object {
        val PHOTO_TYPES = setOf(ComplicationType.LONG_TEXT, ComplicationType.SMALL_IMAGE)
    }
}

/** The venue: its name, and a tap for directions to it. */
class VenueComplicationService : ConferenceComplicationService() {
    override fun render(snapshot: ConferenceSnapshot, type: ComplicationType): ComplicationData? {
        val venue = snapshot.venue ?: return NoDataComplicationData()
        val tap = DirectionsActivity.intent(this, snapshot.id)
        val description = text("Directions to ${venue.name}")
        return when (type) {
            ComplicationType.MONOCHROMATIC_IMAGE ->
                MonochromaticImageComplicationData.Builder(icon(R.drawable.ic_complication_place), description)
                    .setTapAction(tap).build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text(venue.name.take(7)), description)
                .setMonochromaticImage(icon(R.drawable.ic_complication_place))
                .setTapAction(tap).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(text(venue.name), description)
                .setTitle(text("Directions"))
                .setMonochromaticImage(icon(R.drawable.ic_complication_place))
                .setTapAction(tap).build()
            else -> null
        }
    }
}
