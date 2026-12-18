package dev.johnoreilly.confetti.wear.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.wear.compose.material3.SurfaceTransformation
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.livery.SlotTracker
import kotlinx.datetime.LocalDateTime
import org.koin.compose.koinInject

/**
 * What a conference can restyle on the watch: the session cards and section headers of its lists,
 * and the tops of its session and speaker pages. The Wear counterpart of shared's
 * `ConferenceComponents`, kept to what a watch draws.
 *
 * Each slot is handed Confetti's own composable as [native]: an implementation that has nothing
 * for a conference (the default, [NativeWearComponents]) just draws it. The screens don't change
 * with the implementation; WearSduiModule binds Livery's.
 *
 * The app's composables take it as a context parameter (`context(components: WearComponents)`)
 * from [WithWearComponents] at the app's root down, as the phone's take `ConferenceComponents`, so
 * no screen looks it up and one that draws a slot says so in its signature.
 */
interface WearComponents {
    /**
     * Gets [conference]'s designs ready to draw, so its screens' first frames are already those
     * designs rather than Confetti's own for a frame while they're chosen. Nothing to do natively.
     */
    suspend fun prepare(conference: String) {}

    /**
     * [prepare] didn't finish in the time the app waits for it before showing [conference]'s home:
     * draw it as if there were nothing to prepare (Confetti's own composables) until the app is next
     * started, rather than switching looks on screen as its designs finish loading. Nothing to do
     * natively.
     */
    fun notPreparedInTime(conference: String) {}

    /**
     * One session in a list (sessions, bookmarks, home). [native] is Confetti's own card, reporting
     * its taps through the [SlotTracker] it's given, as the phone's rows do: [SlotTracker.None] where
     * nothing is measured.
     *
     * [transformation] is the `TransformingLazyColumn` item's scroll transformation (scale, fade and
     * slide at the screen's edges), as Confetti's own card takes it; null outside such a list.
     */
    @Composable
    fun SessionCard(
        conference: String,
        session: SessionDetails,
        currentTime: LocalDateTime?,
        isBookmarked: Boolean,
        onOpen: () -> Unit,
        /** Adds or removes the bookmark; null where the list has none. */
        onToggleBookmark: (() -> Unit)?,
        modifier: Modifier,
        transformation: SurfaceTransformation? = null,
        native: @Composable (SlotTracker) -> Unit,
    )

    /**
     * A list's section header: a time, "Bookmarked sessions", "Conference days". [transformation]
     * as [SessionCard]'s.
     */
    @Composable
    fun SectionHeader(
        conference: String,
        text: String,
        modifier: Modifier,
        transformation: SurfaceTransformation? = null,
        native: @Composable () -> Unit,
    )

    /** The top of a session's page: its title and time. */
    @Composable
    fun SessionHeader(conference: String, session: SessionDetails, modifier: Modifier, native: @Composable () -> Unit)

    /** The top of a speaker's page: their photo, name and tagline. */
    @Composable
    fun SpeakerHeader(conference: String, speaker: SpeakerDetails, modifier: Modifier, native: @Composable () -> Unit)
}

/** Confetti's own composables, everywhere. */
object NativeWearComponents : WearComponents {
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
    ) = native(SlotTracker.None)

    @Composable
    override fun SectionHeader(
        conference: String,
        text: String,
        modifier: Modifier,
        transformation: SurfaceTransformation?,
        native: @Composable () -> Unit,
    ) = native()

    @Composable
    override fun SessionHeader(conference: String, session: SessionDetails, modifier: Modifier, native: @Composable () -> Unit) = native()

    @Composable
    override fun SpeakerHeader(conference: String, speaker: SpeakerDetails, modifier: Modifier, native: @Composable () -> Unit) = native()
}

/**
 * [content] with the watch's [WearComponents]: Koin's at the app's root, [NativeWearComponents] in
 * previews and tests.
 */
@Composable
fun WithWearComponents(
    components: WearComponents = koinInject(),
    content: @Composable context(WearComponents) () -> Unit,
) {
    content(components)
}

/**
 * True inside a slot that already lays out and transforms the list item (its modifier and its
 * [SurfaceTransformation]): Confetti's own composable, drawn there as the slot's fallback, then
 * takes neither again, or it would shrink, scale and fade twice.
 */
val LocalSlotAppliesItemTransformation = compositionLocalOf { false }
