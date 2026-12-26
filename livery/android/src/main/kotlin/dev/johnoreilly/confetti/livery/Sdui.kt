package dev.johnoreilly.confetti.livery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import dev.johnoreilly.confetti.analytics.AnalyticsEvent
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.presentation.SessionsUiState
import dev.johnoreilly.confetti.isBreak
import dev.johnoreilly.confetti.isService
import dev.johnoreilly.confetti.ui.components.ChatItemModel
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.NativeComponents
import dev.johnoreilly.confetti.ui.components.ScheduleCardModel
import dev.johnoreilly.confetti.ui.components.SessionCardModel
import dev.johnoreilly.confetti.ui.components.SessionHeaderModel
import dev.johnoreilly.confetti.ui.components.SpeakerCardModel
import dev.johnoreilly.confetti.ui.components.SpeakerHeaderModel
import dev.johnoreilly.confetti.ui.sessions.SessionItemView

/*
 * The sdui experiment around shared's ConferenceComponents: which arm each conference draws with,
 * and the experiment's analytics for what Confetti draws itself.
 */

/**
 * How a native composable reports what the user did, under the contract's action names: a tap on
 * Confetti's own session row is `open`, the same as a tap on a design's card, so both arms of the
 * [SduiExperiment] are counted alike. [None] when nothing is measured.
 */
fun interface SlotTracker {
    fun action(action: Action, args: Map<String, String>)

    fun action(action: Action) = action(action, emptyMap())

    companion object {
        val None = SlotTracker { _, _ -> }
    }
}

/**
 * Confetti's own composables ([NativeComponents]), with each session card reporting its impression
 * and taps as the same analytics events a Livery design does (`livery_impression`, `livery_action`
 * with `design_id=native` and `exp_sdui=<arm>`), without loading Livery. Breaks are never counted.
 */
open class TrackedNativeComponents(
    /** Null: nothing is reported (previews). */
    private val tracking: SduiTracking? = null,
    /** The arm this instance draws for: native itself, or livery's fallback where it has no design. */
    private val arm: String = SduiExperiment.NATIVE,
    /**
     * Whether it draws for a livery conference whose designs weren't ready when the splash screen
     * stopped waiting ([SduiComponents.notPreparedInTime]): its events carry [SduiTracking.FELL_BACK].
     */
    private val fellBack: Boolean = false,
) : NativeComponents() {
    @Composable
    override fun SessionCard(card: SessionCardModel) {
        val session = card.session
        if (tracking == null || session.isBreak() || session.isService()) return SessionCard(card, SlotTracker.None)
        val tracker = tracking.tracker(card.conference, SessionContract, arm, fellBack)
        // Once per session shown: a lazy list reuses a row for another session.
        LaunchedEffect(card.conference, session.id) { tracking.impression(card.conference, SessionContract, arm, fellBack) }
        SessionCard(card, tracker)
    }

    /** The row itself, reporting through [tracker]: also what Livery draws without a design. */
    @Composable
    fun SessionCard(card: SessionCardModel, tracker: SlotTracker) {
        SessionItemView(
            session = card.session,
            sessionSelected = { tracker.action(SessionContract.open); card.sessionSelected(it) },
            isBookmarked = card.isBookmarked,
            addBookmark = card.addBookmark,
            removeBookmark = card.removeBookmark,
            onNavigateToSignIn = card.onNavigateToSignIn,
            isLoggedIn = card.isLoggedIn,
            trackColor = card.trackColor,
            tags = card.tags,
            // Every tap, as a design's `bookmark` action is: signed out included (it then prompts).
            onBookmarkTap = { tracker.action(SessionContract.bookmark) },
        )
    }
}

/**
 * The user's arm of the [SduiExperiment] for a conference series: `native` or `livery`. Decided
 * before anything is drawn (on Android, Remote Config's `livery_enabled`, the same for every
 * series: see [FirebaseSduiArms]), so a native arm never builds Livery. Null draws
 * [SduiExperiment.LIVERY].
 */
fun interface SduiArms {
    fun arm(series: String): String?
}

/**
 * Per conference, the implementation its arm names. The Livery side is built on first use, so a
 * session where every conference is native never constructs a repository, reads a bundled
 * catalog or touches the network for templates.
 */
class SduiComponents(
    private val arms: SduiArms,
    private val native: ConferenceComponents,
    livery: () -> ConferenceComponents,
    /**
     * What a livery conference draws with once [notPreparedInTime]: Confetti's own components,
     * reporting under the livery arm with [SduiTracking.FELL_BACK], so the experiment still counts
     * the user in the arm they were assigned.
     */
    private val fellBack: ConferenceComponents = native,
) : ConferenceComponents {
    private val liveryLazy = lazy(livery)

    /** Whether the Livery side has been built (tests: the native arm must never build it). */
    val liveryStarted: Boolean get() = liveryLazy.isInitialized()

    /** The conference's arm, asked for by its series (or the base catalog's). */
    fun armFor(conference: String): String {
        val series = ConferenceSeries.of(conference) ?: ConferenceSeries.BASE
        return arms.arm(series) ?: SduiExperiment.LIVERY
    }

    /**
     * Conferences whose designs weren't ready when the splash screen stopped waiting: Confetti's
     * own components draw them until the next launch, when their designs are cached. Snapshot
     * state, so what has already composed behind the splash screen redraws before it lifts.
     */
    private val notPrepared = mutableStateSetOf<String>()

    private fun pick(conference: String): ConferenceComponents = when {
        armFor(conference) != SduiExperiment.LIVERY -> native
        conference in notPrepared -> fellBack
        else -> liveryLazy.value
    }

    /** Only the livery arm has anything to prepare; the native arm never builds Livery for it. */
    override suspend fun prepare(conference: String) = pick(conference).prepare(conference)

    override fun assistantUi(conference: String) = pick(conference).assistantUi(conference)

    override fun notPreparedInTime(conference: String) {
        notPrepared += conference
    }

    /** Livery's, built for it if Livery draws (the base catalog's arm); null while every conference is native. */
    override suspend fun refreshDesigns(): String? =
        if ((arms.arm(ConferenceSeries.BASE) ?: SduiExperiment.LIVERY) == SduiExperiment.LIVERY) liveryLazy.value.refreshDesigns()
        else null

    override suspend fun availableSeasonalVariants(): List<String> =
        if ((arms.arm(ConferenceSeries.BASE) ?: SduiExperiment.LIVERY) == SduiExperiment.LIVERY) liveryLazy.value.availableSeasonalVariants()
        else emptyList()

    @Composable
    override fun ConferenceTheme(conference: String, themeColor: String?, content: @Composable () -> Unit) =
        pick(conference).ConferenceTheme(conference, themeColor, content)

    override fun hasConferenceHeader(conference: String) = pick(conference).hasConferenceHeader(conference)

    @Composable
    override fun ConferenceHeader(state: SessionsUiState.Success) = pick(state.conference).ConferenceHeader(state)

    @Composable
    override fun SessionCard(card: SessionCardModel) = pick(card.conference).SessionCard(card)

    @Composable
    override fun ScheduleCard(card: ScheduleCardModel, modifier: Modifier) = pick(card.conference).ScheduleCard(card, modifier)

    @Composable
    override fun SpeakerCard(card: SpeakerCardModel) = pick(card.conference).SpeakerCard(card)

    override fun speakerGridMinCellWidth(conference: String) = pick(conference).speakerGridMinCellWidth(conference)

    @Composable
    override fun SectionHeader(conference: String, text: String, icon: ImageVector) =
        pick(conference).SectionHeader(conference, text, icon)

    override fun hasPromo(placement: String, conference: String) = pick(conference).hasPromo(placement, conference)

    @Composable
    override fun TopBarTitle(conference: String, title: String) = pick(conference).TopBarTitle(conference, title)

    @Composable
    override fun Promo(placement: String, conference: String, modifier: Modifier) =
        pick(conference).Promo(placement, conference, modifier)

    @Composable
    override fun SpeakerHeader(header: SpeakerHeaderModel) = pick(header.conference).SpeakerHeader(header)

    @Composable
    override fun SessionHeader(header: SessionHeaderModel) = pick(header.conference).SessionHeader(header)

    @Composable
    override fun ChatItem(item: ChatItemModel) = pick(item.conference).ChatItem(item)
}

/**
 * The [SduiExperiment]'s events for what Confetti draws itself, in the shape Livery's
 * `AnalyticsEventSink` gives its own (`livery_<type>`, `design_id`, `action`, `exp_<id>`), so a
 * dashboard compares the arms on one set of names. Through Confetti's [AnalyticsLogger]: Firebase
 * Analytics in release, logcat in debug.
 */
class SduiTracking(private val analytics: AnalyticsLogger) {
    fun impression(conference: String, contract: ConfettiContract, arm: String, fellBack: Boolean = false) =
        log("livery_impression", conference, contract, arm, fellBackParams(fellBack))

    fun tracker(conference: String, contract: ConfettiContract, arm: String, fellBack: Boolean = false) = SlotTracker { action, args ->
        require(contract.actions[action.name] === action) { "${action.name} is not an action of ${contract.ref}" }
        // Only an argument the contract declares reaches analytics, as with a template (PROTOCOL §7).
        log("livery_action", conference, contract, arm, mapOf("action" to action.name) +
            args.filterKeys { it == action.arg }.mapKeys { "arg_${it.key}" } + fellBackParams(fellBack))
    }

    private fun fellBackParams(fellBack: Boolean) = if (fellBack) mapOf(FELL_BACK to "true") else emptyMap()

    private fun log(name: String, conference: String, contract: ConfettiContract, arm: String, extra: Map<String, String>) {
        analytics.logEvent(SduiEvent(name, buildMap {
            put("design_id", SduiExperiment.NATIVE_DESIGN)
            put("contract", contract.ref)
            put("conference", conference)
            put("exp_${SduiExperiment.ID}", arm)
            putAll(extra)
        }))
    }

    companion object {
        /**
         * `true` on a livery-arm event Confetti's own components drew because the conference's
         * designs weren't ready when the splash screen stopped waiting; absent otherwise. Filter on
         * it to tell the arm's designs from its launches that fell back.
         */
        const val FELL_BACK = "fell_back"
    }
}

/** One analytics event of the [SduiExperiment]. */
data class SduiEvent(override val id: String, override val properties: Map<String, Any>) : AnalyticsEvent
