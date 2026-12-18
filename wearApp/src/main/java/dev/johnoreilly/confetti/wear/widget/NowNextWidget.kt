package dev.johnoreilly.confetti.wear.widget

import androidx.compose.remote.creation.compose.capture.toRemoteImageVector
import android.app.PendingIntent
import android.content.Context
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteImage
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.remote.creation.compose.shapes.RemoteCircleShape
import androidx.compose.remote.creation.compose.vector.RemoteVectorPainter
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.remote.creation.compose.layout.RemoteText
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.fillMaxHeight
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.fillMaxWidth
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.clip
import androidx.compose.remote.creation.compose.modifier.padding
import androidx.compose.remote.creation.compose.modifier.size
import androidx.compose.remote.creation.compose.modifier.width
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.RemoteImageBitmap
import androidx.compose.remote.creation.compose.state.RemoteString
import androidx.compose.remote.creation.compose.state.RemoteTimeVariables
import androidx.compose.remote.creation.compose.state.max
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.state.rsp
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.remote.creation.compose.text.RemoteFontWeight
import androidx.compose.remote.creation.compose.text.RemoteTextOverflow
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.core.WearWidgetParams
import dev.johnoreilly.confetti.fragment.SessionDetails
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/**
 * What's on now, and next, at the selected conference: one time slot of the agenda, with ‹ and ›
 * to step back and forward through the day's slots ([SlotStepReceiver]). Bookmarked sessions are
 * listed first and starred. Before a slot starts, "in N min" counts down on the watch itself (the
 * document reads the watch's clock), so the widget needn't be redrawn every minute; it is redrawn
 * as each slot starts or ends ([WidgetRefreshWorker]).
 *
 * Small: the slot's time and its first session. Large: up to three sessions, each opening its
 * details; the slot's heading opens that day's agenda.
 */
abstract class NowNextWidget(
    /** A fixed conference for previews; the watch's cache otherwise. */
    private val fixed: ConferenceSnapshotSource? = null,
    /** Fixed speaker photos for previews; the app's image loader otherwise. */
    private val fixedPhotos: SpeakerPhotos? = null,
) : GlanceWearWidget(), KoinComponent {
    private val source: ConferenceSnapshotSource by lazy { fixed ?: get() }
    private val photos: SpeakerPhotos by lazy { fixedPhotos ?: get() }

    override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData {
        val snapshot = when (val result = source.load()) {
            is ConferenceSnapshotSource.Result.Ready -> result.snapshot
            is ConferenceSnapshotSource.Result.Missing ->
                return messageWidget(WidgetColors.Default, result.reason.message) { it.openApp("conferences", 0) }
        }
        val colors = WidgetColors.of(snapshot.themeColor)
        val instance = params.instanceId.id
        val offsets = SlotOffsets(context)
        val positioned = snapshot.slots.at(snapshot.now, offsets.get(instance))
            ?: return messageWidget(colors, "No sessions yet") { it.openApp("home/${snapshot.id}", 0) }

        // Keep the stored offset inside the agenda, so › at the last slot doesn't pile up steps
        // that ‹ must then undo.
        val effective = positioned.index - snapshot.slots.currentIndex(snapshot.now)
        if (effective != offsets.get(instance)) offsets.set(instance, effective)

        WidgetRefreshWorker.scheduleNextBoundary(context, snapshot)

        val urls = NowNextContent.shown(snapshot, positioned, params).mapNotNull { it.speakerPhotoUrl }
        val loaded = runCatching { photos.load(context, urls) }.getOrDefault(emptyMap())

        return NowNextContent(snapshot, positioned, colors, instance, photos = loaded).document(params)
    }

    companion object {
        suspend fun updateAll(context: Context) {
            NowNextSmallWidget().triggerUpdateAll(context)
            NowNextLargeWidget().triggerUpdateAll(context)
        }
    }
}

/** The Now/Next widget's document for one slot: pure, so previews and tests draw it from fixtures. */
class NowNextContent(
    private val snapshot: ConferenceSnapshot,
    private val positioned: TimeSlots.Positioned,
    private val colors: WidgetColors,
    private val instance: Int,
    /** The watch's own time zone, which its clock (and so the live countdown) runs in. */
    private val deviceZone: TimeZone = TimeZone.currentSystemDefault(),
    /** Speaker photos by [speakerPhotoUrl]; a session without one is drawn without an avatar. */
    private val photos: Map<String, ImageBitmap> = emptyMap(),
) {
    private val slot = positioned.slot
    private val sessions = snapshot.bookmarkedFirst(slot)

    fun document(params: WearWidgetParams): WearWidgetData = WearWidgetDocument(colors.containerBrush) {
        // The chevrons sit out in the host's padding, overlaid on the text rather than beside it;
        // the text is inset only by the part of a chevron's tap target still inside the content,
        // so the two never overlap and taps go to one or the other.
        val shift = params.stepButtonShift()
        RemoteBox(RemoteModifier.fillMaxSize()) {
            RemoteColumn(
                RemoteModifier.fillMaxSize().padding(horizontal = (STEP_BUTTON_WIDTH - shift).coerceAtLeast(2f).rdp),
                verticalArrangement = RemoteArrangement.Center,
            ) {
                Heading()
                if (params.isSmall) {
                    SmallBody()
                } else {
                    LargeBody()
                }
            }
            RemoteRow(
                RemoteModifier.fillMaxSize(),
                horizontalArrangement = RemoteArrangement.SpaceBetween,
                verticalAlignment = RemoteAlignment.CenterVertically,
            ) {
                StepButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, positioned.hasPrevious, colors, "Earlier sessions", -shift) {
                    SlotStepReceiver.intent(it, instance, -1)
                }
                StepButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, positioned.hasNext, colors, "Later sessions", shift) {
                    SlotStepReceiver.intent(it, instance, +1)
                }
            }
        }
    }

    /** "NOW 10:30" or "NEXT 11:15 · in 12 min": opens the day's agenda. */
    @RemoteComposable
    @Composable
    private fun Heading() {
        RemoteText(
            heading(),
            RemoteModifier.fillMaxWidth().clickable(rememberPendingIntentAction { dayAgenda(it) }),
            color = RemoteColor(colors.primary),
            fontSize = 12.rsp,
            fontWeight = RemoteFontWeight.Bold,
            maxLines = 1,
            overflow = RemoteTextOverflow.Ellipsis,
        )
    }

    @RemoteComposable
    @Composable
    private fun SmallBody() {
        val first = sessions.firstOrNull() ?: return
        WithAvatar(first, SMALL_AVATAR, RemoteModifier.fillMaxWidth().clickable(rememberPendingIntentAction { openSession(it, first) })) {
            RemoteText(
                title(first).rs,
                color = RemoteColor(colors.onSurface),
                fontSize = 14.rsp,
                fontWeight = RemoteFontWeight.Bold,
                maxLines = 1,
                overflow = RemoteTextOverflow.Ellipsis,
            )
            RemoteText(
                subtitle(first, more = sessions.size - 1).rs,
                color = RemoteColor(colors.onSurfaceVariant),
                fontSize = 11.rsp,
                maxLines = 1,
                overflow = RemoteTextOverflow.Ellipsis,
            )
        }
    }

    /**
     * [content] in a column, after the session's first speaker's photo. When none of the shown
     * sessions has a photo the column takes the whole row; when only some do, the others get a
     * placeholder so the rows' text lines up.
     */
    @RemoteComposable
    @Composable
    private fun WithAvatar(
        session: SessionDetails,
        size: Float,
        modifier: RemoteModifier,
        content: @RemoteComposable @Composable () -> Unit,
    ) {
        val photo = session.speakerPhotoUrl?.let { photos[it] }
        RemoteRow(modifier, verticalAlignment = RemoteAlignment.CenterVertically) {
            if (photo != null) {
                RemoteImage(
                    RemoteImageBitmap(photo),
                    session.speakers.firstOrNull()?.sessionSpeakerDetails?.name.orEmpty().rs,
                    RemoteModifier.size(size.rdp),
                )
            } else if (photos.isNotEmpty()) {
                RemoteBox(
                    RemoteModifier.size(size.rdp).clip(RemoteCircleShape).background(RemoteColor(colors.surface)),
                    contentAlignment = RemoteAlignment.Center,
                ) {
                    RemoteBox(
                        RemoteModifier.size((size * 0.6f).rdp)
                            .background(RemoteVectorPainter(Icons.Rounded.Person.toRemoteImageVector(), RemoteColor(colors.onSurfaceVariant))),
                    )
                }
            }
            if (photo != null || photos.isNotEmpty()) RemoteBox(RemoteModifier.width(5.rdp)) {}
            RemoteColumn(RemoteModifier.weight(RemoteFloat(1f))) { content() }
        }
    }

    @RemoteComposable
    @Composable
    private fun LargeBody() {
        val shown = sessions.take(LARGE_ROWS)
        shown.forEach { session ->
            WithAvatar(
                session,
                LARGE_AVATAR,
                RemoteModifier.fillMaxWidth().padding(top = 2.rdp)
                    .clickable(rememberPendingIntentAction { openSession(it, session) }),
            ) {
                RemoteText(
                    title(session).rs,
                    color = RemoteColor(colors.onSurface),
                    fontSize = 13.rsp,
                    fontWeight = RemoteFontWeight.Bold,
                    maxLines = 1,
                    overflow = RemoteTextOverflow.Ellipsis,
                )
                RemoteText(
                    session.room?.name.orEmpty().rs,
                    color = RemoteColor(colors.onSurfaceVariant),
                    fontSize = 11.rsp,
                    maxLines = 1,
                    overflow = RemoteTextOverflow.Ellipsis,
                )
            }
        }
        val more = sessions.size - shown.size
        if (more > 0) {
            RemoteText(
                "+$more more".rs,
                RemoteModifier.padding(top = 2.rdp).clickable(rememberPendingIntentAction { dayAgenda(it) }),
                color = RemoteColor(colors.primary),
                fontSize = 11.rsp,
            )
        }
    }

    private fun heading(): RemoteString {
        val label = positioned.label.text.uppercase()
        val time = slot.start.hhmm()
        val base = "$label $time"
        val countdown = liveMinutesUntil(slot.start) ?: return base.rs
        return "$base · in ".rs + countdown + " min".rs
    }

    /**
     * Minutes until [start], counted down by the watch from its own clock — or null when the slot
     * has started or isn't later today on the watch, where a fixed heading reads better.
     */
    private fun liveMinutesUntil(start: LocalDateTime): RemoteString? {
        val minute = snapshot.deviceMinuteOfDay(start, deviceZone) ?: return null
        val startMinute = RemoteFloat(minute.toFloat())
        val left = max(startMinute - RemoteTimeVariables.minuteOfDay.toRemoteFloat(), RemoteFloat(0f))
        return left.toRemoteInt().toRemoteString()
    }

    private fun title(session: SessionDetails): String =
        if (session.id in snapshot.bookmarks) "★ ${session.title}" else session.title

    private fun subtitle(session: SessionDetails, more: Int): String = listOfNotNull(
        session.room?.name,
        if (more > 0) "+$more more" else null,
    ).joinToString(" · ")

    private fun dayAgenda(context: Context): PendingIntent =
        context.openApp("sessions/${snapshot.id}/${slot.start.date}", instance * 10 + 1)

    private fun openSession(context: Context, session: SessionDetails): PendingIntent =
        context.openApp("session/${snapshot.id}/${session.id}", session.id.hashCode())

    companion object {
        const val LARGE_ROWS = 3
        private const val SMALL_AVATAR = 26f
        private const val LARGE_AVATAR = 24f

        /** The sessions the widget will draw for [positioned], whose speaker photos it needs. */
        fun shown(snapshot: ConferenceSnapshot, positioned: TimeSlots.Positioned, params: WearWidgetParams) =
            snapshot.bookmarkedFirst(positioned.slot).take(if (params.isSmall) 1 else LARGE_ROWS)
    }
}

/**
 * [start], a time at the conference, as a minute of the watch's own day in [deviceZone] (the one
 * its clock runs in): what a widget counts down to from that clock. Null when [start] has passed
 * or isn't later today on the watch, where a fixed time reads better than a countdown.
 */
fun ConferenceSnapshot.deviceMinuteOfDay(start: LocalDateTime, deviceZone: TimeZone = TimeZone.currentSystemDefault()): Int? {
    if (start <= now) return null
    val local = start.toInstant(timeZone).toLocalDateTime(deviceZone)
    val deviceNow = now.toInstant(timeZone).toLocalDateTime(deviceZone)
    if (local.date != deviceNow.date) return null
    return local.hour * 60 + local.minute
}

internal fun LocalDateTime.hhmm(): String =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

class NowNextSmallWidget(fixed: ConferenceSnapshotSource? = null, photos: SpeakerPhotos? = null) :
    NowNextWidget(fixed, photos)

class NowNextLargeWidget(fixed: ConferenceSnapshotSource? = null, photos: SpeakerPhotos? = null) :
    NowNextWidget(fixed, photos)

@AssociateWithGlanceWearWidget(NowNextSmallWidget::class)
class NowNextSmallWidgetService : GlanceWearWidgetService() {
    override val widget = NowNextSmallWidget()
}

@AssociateWithGlanceWearWidget(NowNextLargeWidget::class)
class NowNextLargeWidgetService : GlanceWearWidgetService() {
    override val widget = NowNextLargeWidget()
}
