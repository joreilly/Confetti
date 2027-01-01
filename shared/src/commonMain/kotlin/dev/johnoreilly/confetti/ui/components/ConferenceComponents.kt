package dev.johnoreilly.confetti.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.johnoreilly.confetti.agent.AnswerLayout
import dev.johnoreilly.confetti.agent.AssistantUi
import dev.johnoreilly.confetti.decompose.SessionsUiState
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.di.AppGraph
import dev.johnoreilly.confetti.ui.ConferenceMaterialThemeFromSettings
import dev.johnoreilly.confetti.ui.LocalAppSettings
import dev.johnoreilly.confetti.ui.component.ConfettiHeader
import dev.johnoreilly.confetti.ui.sessions.SessionDetailsHeader
import dev.johnoreilly.confetti.ui.sessions.SessionGridCard
import dev.johnoreilly.confetti.ui.sessions.SessionItemView
import dev.johnoreilly.confetti.ui.speakers.SpeakerDetailsHeader
import dev.johnoreilly.confetti.ui.speakers.SpeakerGridItem
import kotlinx.datetime.LocalDateTime

/**
 * What a conference can restyle: its theme, the header above its agenda, the items and section
 * headers of its lists (agenda, bookmarks, search, speakers), the headers of its session and
 * speaker pages, and the promotions placed around the app. The app's composables take it as a context parameter
 * (`context(components: ConferenceComponents)`) from `App()` down, so no screen looks it up.
 *
 * The dependency graph binds the implementation (Confetti's own [NativeComponents] by default), and each platform's
 * root reaches the app through [WithConferenceComponents]. An implementation that restyles only
 * some of these can delegate the rest to [NativeComponents].
 */
interface ConferenceComponents {
    /**
     * Gets [conference]'s components ready to draw before its screens show: what a splash screen
     * or a list of conferences waits for, so a screen's first frame is complete. Nothing to do by
     * default; may suspend for as long as reading the device's storage takes.
     */
    suspend fun prepare(conference: String) {}

    /**
     * [prepare] didn't finish in the time the splash screen waits for it: draw [conference] as if
     * there were nothing to prepare (Confetti's own components) for the rest of this launch, rather
     * than switching looks on screen as its designs finish loading. Nothing to do by default.
     */
    fun notPreparedInTime(conference: String) {}

    /**
     * Developer option: fetches every conference's designs now, whenever they were last fetched,
     * and says what came of it, a line per catalog. Null where there is nothing to fetch.
     */
    suspend fun refreshDesigns(): String? = null

    /** Seasonal variants/themes declared in the loaded catalogs (e.g. `"halloween"`, `"winter"`). */
    suspend fun availableSeasonalVariants(): List<String> = emptyList()

    /** The conference's colours around everything shown for [conference]. */
    @Composable
    fun ConferenceTheme(conference: String, themeColor: String?, content: @Composable () -> Unit)

    /** Whether [conference] has a header above the agenda: the agenda only adds an item for one. */
    fun hasConferenceHeader(conference: String): Boolean

    /** Above the agenda, when [hasConferenceHeader]. */
    @Composable
    fun ConferenceHeader(state: SessionsUiState.Success)

    /** One item in a list of sessions: a talk, or a break, which an implementation may draw as Confetti does. */
    @Composable
    fun SessionCard(card: SessionCardModel)

    /**
     * One session in the schedule grid of wide windows (rooms across, times down). The grid places
     * it and [modifier] gives its size: as tall as the session is long.
     */
    @Composable
    fun ScheduleCard(card: ScheduleCardModel, modifier: Modifier)

    /** One speaker in the speakers grid. */
    @Composable
    fun SpeakerCard(card: SpeakerCardModel)

    /**
     * The narrowest column of the speakers grid that [conference]'s [SpeakerCard] fits: Confetti's
     * own card is a small centred tile, a design may be a full-width row that needs more.
     */
    fun speakerGridMinCellWidth(conference: String): Dp = 150.dp

    /** A list's section header: a time in the agenda and bookmarks, a result type in search. */
    @Composable
    fun SectionHeader(conference: String, text: String, icon: ImageVector)

    /**
     * What [conference] has for one of a screen's optional places now: [placement] is `home.feed`,
     * `session.footer` or `speaker.footer`, and [params] what the screen is about (`session` or
     * `speaker`, an id). Called where the screen is, not in a list's item: the item is added only
     * once there is something to show.
     */
    @Composable
    fun rememberPromo(placement: String, conference: String, params: Map<String, String>): Promo

    /**
     * The top bar's title on [conference]'s screens: its name on the agenda, a tab's name
     * elsewhere. Drawn in the bar's title slot, in its text style.
     */
    @Composable
    fun TopBarTitle(conference: String, title: String)

    /**
     * The top of a speaker's page: photo, name, tagline and links. Their bio and talks are the
     * screen's own, under it.
     */
    @Composable
    fun SpeakerHeader(header: SpeakerHeaderModel)

    /**
     * The top of a session's page: title, time, room and track. The description, speakers and
     * recording are the screen's own, under it.
     */
    @Composable
    fun SessionHeader(header: SessionHeaderModel)

    /** A session or speaker an answer in the assistant's chat is about: the conference's card, small, under it. */
    @Composable
    fun ChatItem(item: ChatItemModel)

    /**
     * All the [items] of one answer, in a column that spaces them, as their [layout] has them: with
     * its headings, in its order.
     */
    @Composable
    fun ChatItems(items: List<ChatItemModel>, layout: AnswerLayout) {
        val cards = items.associateBy { AnswerLayout.Card(it.id, it.isSpeaker) }
        layout.blocks.forEach { block ->
            when (block) {
                is AnswerLayout.Card -> key(block) { cards[block]?.let { ChatItem(it) } }
                is AnswerLayout.Heading -> Text(
                    block.text,
                    modifier = Modifier.padding(top = 4.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    /**
     * Whether a [ChatItem] is always on top of what the app draws (on the web, an element of the
     * page): the chat then ends above its input bar rather than scrolling under it.
     */
    val chatItemsOnTop: Boolean get() = false

    /**
     * What draws a UI the assistant's model writes itself, in [conference]'s look; null where the app
     * can't, and the model isn't offered it.
     */
    fun assistantUi(conference: String): AssistantUi? = null
}

/** What a speaker page's header needs, whoever draws it. */
class SpeakerHeaderModel(
    val conference: String,
    val speaker: SpeakerDetails,
    /** Shows the photo full screen. */
    val onPhotoClick: () -> Unit,
    val onSocialLinkClicked: (url: String) -> Unit,
)

/** What a session page's header needs, whoever draws it. */
class SessionHeaderModel(
    val conference: String,
    val session: SessionDetails,
    /** Opens the venue map at the session's room; null where the screen can't. */
    val onRoomClick: (() -> Unit)?,
)

/** What a chat item needs, whoever draws it: a session or a speaker, and whether its summary shows. */
class ChatItemModel(
    val conference: String,
    val id: String,
    /** The session's title or the speaker's name. */
    val title: String,
    /** The session's time; null for a speaker. */
    val time: String?,
    /** The session's room, or the speaker's job title and company. */
    val detail: String?,
    /** A speaker, drawn with their photo ([photoUrl], or a placeholder). */
    val isSpeaker: Boolean,
    val photoUrl: String?,
    /** The first paragraph of the description or bio; null leaves nothing to expand. */
    val summary: String?,
    val isExpanded: Boolean,
    val onOpen: () -> Unit,
    val onToggle: () -> Unit,
)

/** What a session card needs, whoever draws it: the talk, its state and the list's callbacks. */
class SessionCardModel(
    val conference: String,
    val session: SessionDetails,
    /** The conference's current time, where the list tracks it (the agenda); else null. */
    val now: LocalDateTime?,
    val isBookmarked: Boolean,
    val isLoggedIn: Boolean,
    val trackColor: Color?,
    val tags: List<String>,
    val sessionSelected: (String) -> Unit,
    val addBookmark: (String) -> Unit,
    val removeBookmark: (String) -> Unit,
    val onNavigateToSignIn: () -> Unit,
    /** Opens a speaker's page by id, where the screen can (a design's speaker names); null where it can't. */
    val speakerSelected: ((String) -> Unit)? = null,
) {
    /** The bookmark star: sign in first, then add or remove. */
    fun toggleBookmark() = when {
        !isLoggedIn -> onNavigateToSignIn()
        isBookmarked -> removeBookmark(session.id)
        else -> addBookmark(session.id)
    }
}

/** What a session in the schedule grid needs, whoever draws it. */
class ScheduleCardModel(
    val conference: String,
    val session: SessionDetails,
    val isBookmarked: Boolean,
    val isLoggedIn: Boolean,
    val trackColor: Color?,
    /** The session's length at the grid's scale, the gap around the card included. */
    val height: Dp,
    val sessionSelected: (String) -> Unit,
    val addBookmark: (String) -> Unit,
    val removeBookmark: (String) -> Unit,
    val onNavigateToSignIn: () -> Unit,
    /** Opens a speaker's page by id. */
    val speakerSelected: (String) -> Unit,
    /** Whether a pinch is changing the card's size right now ([rememberSettledSize]). */
    val resizing: Boolean = false,
) {
    /**
     * The size to choose a design's template for: [size], held at what it was while a pinch changes
     * it, so the cards choose again once at its end and not in every frame of it.
     */
    @Composable
    fun rememberSettledSize(size: DpSize): DpSize {
        val settled = remember(session.id) { Settled(size) }
        if (!resizing) settled.size = size
        return settled.size
    }

    private class Settled(var size: DpSize)
}

/** What a speaker card needs, whoever draws it. */
class SpeakerCardModel(
    val conference: String,
    val speaker: SpeakerDetails,
    val speakerSelected: (String) -> Unit,
)

/** Confetti's own composables, and no agenda header or promotions. */
open class NativeComponents : ConferenceComponents {
    @Composable
    override fun ConferenceTheme(conference: String, themeColor: String?, content: @Composable () -> Unit) =
        ConferenceMaterialThemeFromSettings(themeColor, content)

    override fun hasConferenceHeader(conference: String) = false

    @Composable
    override fun ConferenceHeader(state: SessionsUiState.Success) {}

    @Composable
    override fun SessionCard(card: SessionCardModel) {
        SessionItemView(
            session = card.session,
            sessionSelected = card.sessionSelected,
            isBookmarked = card.isBookmarked,
            addBookmark = card.addBookmark,
            removeBookmark = card.removeBookmark,
            onNavigateToSignIn = card.onNavigateToSignIn,
            isLoggedIn = card.isLoggedIn,
            trackColor = card.trackColor,
            tags = card.tags,
        )
    }

    @Composable
    override fun ScheduleCard(card: ScheduleCardModel, modifier: Modifier) = SessionGridCard(
        conference = card.conference,
        session = card.session,
        trackColor = card.trackColor,
        isBookmarked = card.isBookmarked,
        height = card.height,
        sessionSelected = card.sessionSelected,
        addBookmark = card.addBookmark,
        removeBookmark = card.removeBookmark,
        onNavigateToSignIn = card.onNavigateToSignIn,
        isLoggedIn = card.isLoggedIn,
        modifier = modifier,
    )

    @Composable
    override fun SpeakerCard(card: SpeakerCardModel) = SpeakerGridItem(card.speaker, card.speakerSelected)

    @Composable
    override fun SectionHeader(conference: String, text: String, icon: ImageVector) =
        ConfettiHeader(icon = icon, text = text)

    @Composable
    override fun rememberPromo(placement: String, conference: String, params: Map<String, String>): Promo = Promo.None

    @Composable
    override fun TopBarTitle(conference: String, title: String) =
        Text(maxLines = 2, textAlign = TextAlign.Center, text = title)

    @Composable
    override fun SpeakerHeader(header: SpeakerHeaderModel) =
        SpeakerDetailsHeader(header.speaker, header.onPhotoClick, header.onSocialLinkClicked)

    @Composable
    override fun SessionHeader(header: SessionHeaderModel) =
        SessionDetailsHeader(header.session, header.onRoomClick)

    @Composable
    override fun ChatItem(item: ChatItemModel) = ChatItemCard(item)
}

/**
 * Supplies [graph]'s [ConferenceComponents], and the settings its themes follow, to [content].
 * Each platform's root calls the app through this, so which implementation draws is the graph's
 * choice, not the root's.
 */
@Composable
fun WithConferenceComponents(
    graph: AppGraph,
    content: @Composable context(ConferenceComponents) () -> Unit,
) {
    CompositionLocalProvider(LocalAppSettings provides graph.appSettings) {
        content(graph.conferenceComponents)
    }
}

/** What an optional place of a screen shows ([ConferenceComponents.rememberPromo]). */
@Stable
interface Promo {
    /** Whether there is nothing to show, so a screen makes no room. Changes while the screen is open. */
    val isEmpty: Boolean

    @Composable
    fun Content(modifier: Modifier)

    /** Never anything. */
    object None : Promo {
        override val isEmpty get() = true

        @Composable
        override fun Content(modifier: Modifier) {}
    }
}
