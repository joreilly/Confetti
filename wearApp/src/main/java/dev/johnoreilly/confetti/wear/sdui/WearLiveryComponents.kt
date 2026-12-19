package dev.johnoreilly.confetti.wear.sdui

import androidx.compose.runtime.Composable
import dev.johnoreilly.confetti.wear.components.NativeWearComponents
import dev.johnoreilly.confetti.livery.SlotTracker
import dev.johnoreilly.confetti.livery.SduiTracking
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.wear.compose.material3.SurfaceTransformation
import dev.johnoreilly.confetti.wear.components.LocalSlotAppliesItemTransformation
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.SduiArms
import dev.johnoreilly.confetti.livery.SduiExperiment
import dev.johnoreilly.confetti.livery.SectionCard
import dev.johnoreilly.confetti.livery.SessionContract
import dev.johnoreilly.confetti.ui.livery.ConferenceSlot
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import dev.johnoreilly.confetti.ui.livery.LocalSlotsDark
import dev.johnoreilly.confetti.ui.livery.toSessionCard
import dev.johnoreilly.confetti.ui.livery.toSessionHeaderCard
import dev.johnoreilly.confetti.ui.livery.toSpeakerHeaderCard
import dev.johnoreilly.confetti.wear.components.WearComponents
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime

/**
 * Each conference's Wear designs as the watch's [WearComponents]: Livery slots asking only for the
 * series' `device=wear` designs (its Wear variants, drawn with Wear's Remote Material 3), in its
 * dark theme pack (a watch is dark). A phone design is never a fallback on the watch: where the
 * series has no Wear design for a slot, [native] (Confetti's own composable) draws.
 */
class WearLiveryComponents(
    private val styling: LiveryStyling,
    private val native: WearComponents,
    /** Where each catalog's re-warming runs: the app's. */
    private val scope: CoroutineScope,
) : WearComponents {
    @Composable
    override fun SessionCard(
        conference: String,
        session: SessionDetails,
        currentTime: LocalDateTime?,
        isBookmarked: Boolean,
        onOpen: () -> Unit,
        onToggleBookmark: (() -> Unit)?,
        modifier: Modifier,
        transformation: SurfaceTransformation?,
        native: @Composable (SlotTracker) -> Unit,
    ) = Wear {
        ConferenceSlot(
            styling = styling,
            conference = conference,
            // No bookmark button where this card can't bookmark (onToggleBookmark is null).
            data = session.toSessionCard(currentTime, isBookmarked).copy(bookmarkable = onToggleBookmark != null),
            modifier = modifier.transformedBy(transformation),
            identity = session.id,
            specific = WEAR,
            seriesDefault = false,
            actions = mapOf(
                SessionContract.open to { _ -> onOpen() },
                SessionContract.bookmark to { _ -> onToggleBookmark?.invoke() },
            ),
            // Where the series has no Wear design: Confetti's card, its taps reported through the
            // slot's tracker (design_id=native, exp_sdui=livery), as the phone's rows are.
        ) { tracker -> InSlot { native(tracker) } }
    }

    @Composable
    override fun SectionHeader(
        conference: String,
        text: String,
        modifier: Modifier,
        transformation: SurfaceTransformation?,
        native: @Composable () -> Unit,
    ) = Wear {
        ConferenceSlot(
            styling, conference, SectionCard(text), modifier.transformedBy(transformation),
            identity = text, specific = WEAR, seriesDefault = false,
        ) { _ -> InSlot { native() } }
    }

    @Composable
    override fun SessionHeader(conference: String, session: SessionDetails, modifier: Modifier, native: @Composable () -> Unit) = Wear {
        // The watch has no venue map: the room is text, never a link.
        ConferenceSlot(
            styling, conference, session.toSessionHeaderCard(roomLink = false), modifier,
            identity = session.id, specific = WEAR, seriesDefault = false,
        ) { _ -> native() }
    }

    @Composable
    override fun SpeakerHeader(conference: String, speaker: SpeakerDetails, modifier: Modifier, native: @Composable () -> Unit) = Wear {
        ConferenceSlot(
            styling, conference, speaker.toSpeakerHeaderCard(), modifier,
            identity = speaker.id, specific = WEAR, seriesDefault = false,
        ) { _ -> native() }
    }

    /** The series whose catalogs are re-warmed on each revision (a refresh, a new catalog). */
    private val watched = ConcurrentHashMap.newKeySet<String>()

    /**
     * Warms the conference's catalog ([LiveryStyling.SeriesCatalog.awaitWarm]), as the phone's
     * splash does, and from then on re-warms it on each new revision, as the phone's theme does
     * ([LiveryStyling.SeriesCatalog.watchDesigns]): a refreshed catalog's cards and pages still
     * draw their designs on their first frames.
     */
    override suspend fun prepare(conference: String) {
        val catalog = styling.catalog(conference) ?: return
        if (watched.add(catalog.series)) scope.launch { catalog.watchDesigns(conference) }
        catalog.awaitWarm(conference)
    }

    /** The slots in the series' dark pack: a watch has no phone `MaterialTheme` to judge it from. */
    @Composable
    private fun Wear(content: @Composable () -> Unit) = CompositionLocalProvider(LocalSlotsDark provides true, content = content)

    /** Confetti's own composable as a slot's fallback: the slot has laid out and transformed the item. */
    @Composable
    private fun InSlot(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalSlotAppliesItemTransformation provides true, content = content)

    /**
     * The list's scroll transformation on a slot, as Wear's own cards take it: the container's
     * scale, slide and fade, then the content's fade. Without it a design keeps its full size at
     * the screen's edges while the item's height shrinks, and spills over its neighbours. A design
     * paints its own background, so there's no container painter to morph.
     */
    private fun Modifier.transformedBy(transformation: SurfaceTransformation?): Modifier =
        if (transformation == null) this
        else this
            .graphicsLayer { with(transformation) { applyContainerTransformation() } }
            .graphicsLayer { with(transformation) { applyContentTransformation() } }

    private companion object {
        /** A watch's designs: tagged for the device, beside their series. */
        val WEAR = listOf(mapOf("device" to "wear"))
    }
}

/**
 * Per conference, the implementation its arm of the sdui experiment names, as the phone's
 * SduiComponents (Remote Config's `livery_enabled`, the same for every conference).
 */
class WearSduiComponents(
    private val arms: SduiArms,
    private val native: WearComponents,
    /**
     * What a livery conference draws with once [notPreparedInTime]: Confetti's own composables,
     * reporting under the livery arm with [SduiTracking.FELL_BACK], as the phone's do.
     */
    private val fellBack: WearComponents = native,
    livery: () -> WearComponents,
) : WearComponents {
    private val liveryLazy = lazy(livery)

    /** Whether the Livery side has been built (tests: the native arm must never build it). */
    val liveryStarted: Boolean get() = liveryLazy.isInitialized()

    /**
     * Conferences whose designs weren't ready when the app stopped waiting to show their home:
     * Confetti's own composables draw them until the app is next started. Snapshot state, so
     * anything already composed redraws.
     */
    private val notPrepared = mutableStateSetOf<String>()

    private fun pick(conference: String): WearComponents {
        val series = ConferenceSeries.of(conference) ?: ConferenceSeries.BASE
        return when {
            (arms.arm(series) ?: SduiExperiment.LIVERY) != SduiExperiment.LIVERY -> native
            conference in notPrepared -> fellBack
            else -> liveryLazy.value
        }
    }

    override fun notPreparedInTime(conference: String) {
        notPrepared += conference
    }

    @Composable
    override fun SessionCard(
        conference: String,
        session: SessionDetails,
        currentTime: LocalDateTime?,
        isBookmarked: Boolean,
        onOpen: () -> Unit,
        onToggleBookmark: (() -> Unit)?,
        modifier: Modifier,
        transformation: SurfaceTransformation?,
        native: @Composable (SlotTracker) -> Unit,
    ) = pick(conference).SessionCard(conference, session, currentTime, isBookmarked, onOpen, onToggleBookmark, modifier, transformation, native)

    override suspend fun prepare(conference: String) = pick(conference).prepare(conference)

    @Composable
    override fun SectionHeader(
        conference: String,
        text: String,
        modifier: Modifier,
        transformation: SurfaceTransformation?,
        native: @Composable () -> Unit,
    ) = pick(conference).SectionHeader(conference, text, modifier, transformation, native)

    @Composable
    override fun SessionHeader(conference: String, session: SessionDetails, modifier: Modifier, native: @Composable () -> Unit) =
        pick(conference).SessionHeader(conference, session, modifier, native)

    @Composable
    override fun SpeakerHeader(conference: String, speaker: SpeakerDetails, modifier: Modifier, native: @Composable () -> Unit) =
        pick(conference).SpeakerHeader(conference, speaker, modifier, native)
}

/**
 * Confetti's own composables, each session card reporting its impression and taps as the
 * experiment's events (`livery_impression`, `livery_action`, `design_id=native`, `exp_sdui=<arm>`),
 * as the phone's [dev.johnoreilly.confetti.livery.TrackedNativeComponents] do: the native arm's,
 * and a launch that fell back ([fellBack]). Breaks are never counted.
 */
class TrackedNativeWearComponents(
    private val tracking: SduiTracking,
    private val arm: String,
    private val fellBack: Boolean = false,
) : WearComponents by NativeWearComponents {
    @Composable
    override fun SessionCard(
        conference: String,
        session: SessionDetails,
        currentTime: LocalDateTime?,
        isBookmarked: Boolean,
        onOpen: () -> Unit,
        onToggleBookmark: (() -> Unit)?,
        modifier: Modifier,
        transformation: SurfaceTransformation?,
        native: @Composable (SlotTracker) -> Unit,
    ) {
        val tracker = remember(conference) { tracking.tracker(conference, SessionContract, arm, fellBack) }
        // Once per session shown: a lazy list reuses a row for another session.
        LaunchedEffect(conference, session.id) { tracking.impression(conference, SessionContract, arm, fellBack) }
        native(tracker)
    }
}
