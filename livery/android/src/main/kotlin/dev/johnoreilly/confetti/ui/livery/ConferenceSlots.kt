package dev.johnoreilly.confetti.ui.livery

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import dev.johnoreilly.confetti.agent.AnswerLayout
import dev.johnoreilly.confetti.agent.AssistantUi
import dev.johnoreilly.confetti.decompose.SessionsUiState
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.isBreak
import dev.johnoreilly.confetti.isCoffeeBreak
import dev.johnoreilly.confetti.isService
import dev.johnoreilly.confetti.isSocial
import dev.johnoreilly.confetti.livery.BreakCard
import dev.johnoreilly.confetti.livery.ChatItemContract
import dev.johnoreilly.confetti.livery.ConferenceCard
import dev.johnoreilly.confetti.livery.ConferenceContract
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.ScheduleCard
import dev.johnoreilly.confetti.livery.ScheduleCardContract
import dev.johnoreilly.confetti.livery.ScheduleSpeaker
import dev.johnoreilly.confetti.livery.SectionCard
import dev.johnoreilly.confetti.livery.SessionCard
import dev.johnoreilly.confetti.livery.SessionHeaderCard
import dev.johnoreilly.confetti.livery.SessionHeaderContract
import dev.johnoreilly.confetti.livery.SessionSpeaker
import dev.johnoreilly.confetti.livery.SpeakerHeaderCard
import dev.johnoreilly.confetti.livery.SpeakerHeaderContract
import dev.johnoreilly.confetti.livery.SpeakerLink
import dev.johnoreilly.confetti.livery.SessionContract
import dev.johnoreilly.confetti.livery.SpeakerCard
import dev.johnoreilly.confetti.livery.SpeakerContract
import dev.johnoreilly.confetti.livery.TitleCard
import dev.johnoreilly.confetti.ui.components.ChatItemModel
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.livery.TrackedNativeComponents
import dev.johnoreilly.confetti.avatarUrl
import dev.johnoreilly.confetti.ui.components.ScheduleCardModel
import dev.johnoreilly.confetti.ui.components.SessionCardModel
import dev.johnoreilly.confetti.ui.components.SessionHeaderModel
import dev.johnoreilly.confetti.ui.components.SpeakerCardModel
import dev.johnoreilly.confetti.ui.components.SpeakerHeaderModel
import dev.johnoreilly.confetti.ui.sessions.detailsTimeString
import dev.johnoreilly.confetti.ui.SignInDialog
import dev.johnoreilly.confetti.livery.SlotTracker
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.LocalDateTime
import sessionTimeFormat

/*
 * Confetti's data, copied onto the contracts' data classes (livery/contracts/ContractData.kt).
 * These mappings are the only place the app's model (Apollo's fragments) meets a design, and the
 * native composables are handed a SlotTracker so both arms of the sdui experiment report taps
 * under the same contract action names.
 */

/** The conference header, from the agenda's state. */
fun SessionsUiState.Success.toConferenceCard(ticketsUrl: String? = null): ConferenceCard? {
    val dates = confDates.sorted()
    val first = dates.firstOrNull() ?: return null
    val last = dates.last()
    val dateText = if (first == last) "${first.day} ${first.month.name.take(3)} ${first.year}"
        else "${first.day}–${last.day} ${last.month.name.take(3)} ${last.year}"
    return ConferenceCard(name = conferenceName, dates = dateText, live = now.date in dates, ticketsUrl = ticketsUrl)
}

/** [photos]: the speakers' too, for a card in the app. Widgets and watch cards draw no photos. */
fun SessionDetails.toSessionCard(now: LocalDateTime?, isBookmarked: Boolean, photos: Boolean = false) = SessionCard(
    title = title,
    speakers = speakers.joinToString { it.sessionSpeakerDetails.name },
    room = room?.name,
    time = "${startsAt.sessionTimeFormat()} – ${endsAt.sessionTimeFormat()}",
    tag = tags.firstOrNull(),
    live = now != null && now >= startsAt && now < endsAt,
    bookmarked = isBookmarked,
    speakerList = speakers.map { it.sessionSpeakerDetails }
        .map { SessionSpeaker(id = it.id, name = it.name, photoUrl = if (photos) it.avatarUrl() else null) },
)

/** A session in the schedule grid, breaks included: the grid's column and row say its room and time. */
fun ScheduleCardModel.toScheduleCard() = ScheduleCard(
    title = session.title,
    speakers = session.speakers.map { it.sessionSpeakerDetails }.map { ScheduleSpeaker(it.id, it.name, it.avatarUrl()) },
    bookmarked = isBookmarked,
    trackArgb = trackColor?.toArgb(),
)

/**
 * A break in the agenda (coffee, registration, the party) as `confetti/break@1`: ☕ for a break,
 * 🎉 for a party or reception (by its title, as Confetti's own row decides), ⓘ for the rest.
 */
fun SessionDetails.toBreakCard(now: LocalDateTime?) = BreakCard(
    title = title,
    room = room?.name,
    time = "${startsAt.sessionTimeFormat()} – ${endsAt.sessionTimeFormat()}",
    coffee = isCoffeeBreak(),
    social = isSocial(),
    live = now != null && now >= startsAt && now < endsAt,
)

/** A speaker's page header: their full photo, and their links under the names Confetti gives them. */
fun SpeakerDetails.toSpeakerHeaderCard() = SpeakerHeaderCard(
    name = name,
    tagline = tagline,
    photoUrl = avatarUrl(),
    socials = socials.map { SpeakerLink(label = it.label(), url = it.url) },
)

/** A link's name as the speaker page shows it: Confetti's spelling of the ones it knows, else theirs. */
private fun SpeakerDetails.Social.label(): String = when (name.lowercase()) {
    "github" -> "GitHub"
    "linkedin" -> "LinkedIn"
    "twitter" -> "Twitter"
    "facebook" -> "Facebook"
    else -> name.ifBlank { "Web" }
}

fun SessionDetails.toSessionHeaderCard(roomLink: Boolean) = SessionHeaderCard(
    title = title,
    time = detailsTimeString(),
    room = room?.name,
    roomLink = roomLink,
)

/**
 * What a session design can be made for, most specific first: this talk (`session=<id>`), each of
 * its tags in order (`tag=<name>`: its track, which Confetti keeps as a tag, and its categories),
 * then its format (`type=keynote`). A card draws the first that the conference's catalog has a
 * design for, else the series' own session design.
 */
fun SessionDetails.designTags(): List<Map<String, String>> =
    listOf(mapOf("session" to id)) + tags.map { mapOf("tag" to it) } + listOf(mapOf("type" to type))

fun SpeakerDetails.toSpeakerCard() = SpeakerCard(
    name = name,
    tagline = listOfNotNull(tagline, company).filter { it.isNotBlank() }.joinToString(" · "),
    photoUrl = avatarUrl(),
    sessions = when (val n = sessions.size) {
        0 -> null
        1 -> "1 session"
        else -> "$n sessions"
    },
)

/**
 * The conference's Livery designs as [ConferenceComponents]: what `SduiComponents` draws for a
 * conference in the livery arm. Livery maps the agenda's header, the session and speaker cards,
 * the session and speaker pages' headers, section headers, the top bar's title and the promotions; everything else is [native]'s. A mapped slot with no template for this conference (or a conference with no
 * catalog) draws [native] too, reporting its taps as `design_id=native`.
 */
class LiveryComponents(
    private val styling: LiveryStyling,
    private val native: TrackedNativeComponents,
) : ConferenceComponents by native {
    /**
     * Native's theme in the conference's colours (its catalog's theme pack, see
     * [LiveryConferenceTheme]), while its catalog is watched for the designs it has.
     */
    @Composable
    override fun ConferenceTheme(conference: String, themeColor: String?, content: @Composable () -> Unit) {
        val catalog = styling.catalog(conference)
        catalog?.let { LaunchedEffect(it, conference) { it.watchDesigns(conference) } }
        LiveryConferenceTheme(catalog, native, conference, themeColor, content)
    }

    /**
     * Warms the conference's catalog ([LiveryStyling.SeriesCatalog.awaitWarm]): every design its
     * screens draw chosen and prepared, so their first frames are the conference's designs.
     */
    override suspend fun prepare(conference: String) {
        styling.catalog(conference)?.awaitWarm(conference)
    }

    /** Whether the server has served [conference]'s catalog ([LiveryStyling.SeriesCatalog.served]). */
    fun serves(conference: String): Boolean = styling.catalog(conference)?.served == true

    /** Every series' catalog refreshed now, one line each: `<series>: <what happened>`. */
    override suspend fun refreshDesigns(): String = coroutineScope {
        styling.catalogs.values
            .map { catalog -> async { "${catalog.series}: ${catalog.refreshNow()}" } }
            .awaitAll()
            .joinToString("\n")
    }

    override suspend fun availableSeasonalVariants(): List<String> = buildSet {
        for (catalog in styling.catalogs.values) {
            val manifest = catalog.repository.current() ?: continue
            for (experiment in manifest.experiments) {
                for (arm in experiment.arms) {
                    arm.theme?.takeIf(String::isNotBlank)?.let(::add)
                    arm.variants.values.filter(String::isNotBlank).forEach(::add)
                }
            }
        }
    }.sorted()

    /** Only once the conference's catalog has a header design: the agenda adds no empty item. */
    override fun hasConferenceHeader(conference: String) =
        styling.catalog(conference)?.hasDesign(ConferenceContract) == true

    /** The header. The designs draw their tickets button only when there is a ticketsUrl (none in Confetti's data yet). */
    @Composable
    override fun ConferenceHeader(state: SessionsUiState.Success) {
        val card = state.toConferenceCard() ?: return
        val uriHandler = LocalUriHandler.current
        ConferenceSlot(
            styling = styling,
            conference = state.conference,
            data = card,
            actions = mapOf(ConferenceContract.tickets to { args -> args["url"]?.let(uriHandler::openUri) }),
            // Native draws no header, so without a template there's nothing to see or count.
            fallback = null,
        )
    }

    @Composable
    override fun SessionCard(card: SessionCardModel) {
        // A break has a design of its own (confetti/break@1), with Confetti's row where the
        // conference's catalog has none.
        if (card.session.isBreak() || card.session.isService()) {
            return ConferenceSlot(
                styling = styling,
                conference = card.conference,
                data = card.session.toBreakCard(card.now),
                identity = card.session.id,
            ) { tracker -> native.SessionCard(card, tracker) }
        }
        // Signed out, the star asks first, as Confetti's own row does.
        var askToSignIn by remember { mutableStateOf(false) }
        // Its page's header, readied while the card shows and again as it's tapped, so a page opened
        // for the first time draws the header's design on its first frame (Livery 0.38's warm guard).
        val warmHeader = rememberSessionHeaderWarmer(styling, card.conference, card.session)
        ConferenceSlot(
            styling = styling,
            conference = card.conference,
            data = card.session.toSessionCard(card.now, card.isBookmarked, photos = true),
            identity = card.session.id,
            specific = card.session.designTags(),
            actions = mapOf(
                SessionContract.open to { _ -> warmHeader(); card.sessionSelected(card.session.id) },
                SessionContract.bookmark to { _ -> if (card.isLoggedIn) card.toggleBookmark() else askToSignIn = true },
                // A speaker's name: their page where the screen can open one, else the session's.
                SessionContract.openSpeaker to { args ->
                    val id = args["id"]
                    val open = card.speakerSelected
                    if (id != null && open != null) open(id) else card.sessionSelected(card.session.id)
                },
            ),
        ) { tracker -> native.SessionCard(card, tracker) }
        if (askToSignIn) {
            SignInDialog(onDismissRequest = { askToSignIn = false }, onSignInClicked = card.onNavigateToSignIn)
        }
    }

    /**
     * A session in the schedule grid, which wide windows show. The grid sets its size, and a design
     * has a template per height: a talk's, a short talk's and a lightning talk's.
     */
    @Composable
    override fun ScheduleCard(card: ScheduleCardModel, modifier: Modifier) = BoxWithConstraints(modifier) {
        val warmHeader = rememberSessionHeaderWarmer(styling, card.conference, card.session)
        ConferenceSlot(
            styling = styling,
            conference = card.conference,
            data = card.toScheduleCard(),
            modifier = Modifier.fillMaxSize(),
            identity = card.session.id,
            specific = card.session.designTags(),
            size = card.rememberSettledSize(DpSize(maxWidth, maxHeight)),
            actions = mapOf(
                ScheduleCardContract.open to { _ -> warmHeader(); card.sessionSelected(card.session.id) },
                ScheduleCardContract.openSpeaker to { args -> args["id"]?.let(card.speakerSelected) },
            ),
        ) { _ -> native.ScheduleCard(card, Modifier.fillMaxSize()) }
    }

    /**
     * The top bar's title, as the conference's title design draws it; Material's where it has none.
     * Held to the bar's own height: the designs fill their box, and the top app bar measures its
     * title against the whole screen and grows to fit it, so unbounded the title took the page.
     */
    @Composable
    override fun TopBarTitle(conference: String, title: String) = ConferenceSlot(
        styling = styling,
        conference = conference,
        data = TitleCard(title),
        modifier = Modifier.fillMaxWidth().height(TopAppBarDefaults.TopAppBarExpandedHeight),
        identity = title,
    ) { _ -> native.TopBarTitle(conference, title) }

    @Composable
    override fun SpeakerCard(card: SpeakerCardModel) = SpeakerCardSlot(
        styling = styling,
        conference = card.conference,
        speaker = card.speaker,
        onOpen = { card.speakerSelected(card.speaker.id) },
        fallback = { native.SpeakerCard(card) },
    )

    /**
     * A speaker design is laid out for an in-app slot's width (at least [SPEAKER_DESIGN_MIN_WIDTH],
     * the `minWidthDp` its templates are captured for): in Confetti's 150dp grid a phone's two
     * columns squeezed its row into half the screen and cut every name short. Snapshot state: the
     * grid re-lays out once the catalog is read.
     */
    override fun speakerGridMinCellWidth(conference: String) =
        if (styling.catalog(conference)?.hasDesign(SpeakerContract) == true) SPEAKER_DESIGN_MIN_WIDTH
        else native.speakerGridMinCellWidth(conference)

    /** A speaker page's header; Confetti's own where the conference's catalog has no design for one. */
    @Composable
    override fun SpeakerHeader(header: SpeakerHeaderModel) {
        val speaker = header.speaker
        ConferenceSlot(
            styling = styling,
            conference = header.conference,
            data = speaker.toSpeakerHeaderCard(),
            identity = speaker.id,
            specific = listOf(mapOf(ConferenceSeries.SPEAKER_TAG to speaker.id)),
            actions = mapOf(
                SpeakerHeaderContract.openPhoto to { _ -> header.onPhotoClick() },
                // Only one of this speaker's own links: a document can't send the app elsewhere.
                SpeakerHeaderContract.openSocial to { args ->
                    args["url"]?.takeIf { url -> speaker.socials.any { it.url == url } }?.let(header.onSocialLinkClicked)
                },
            ),
        ) { tracker ->
            native.SpeakerHeader(SpeakerHeaderModel(
                conference = header.conference,
                speaker = speaker,
                onPhotoClick = { tracker.action(SpeakerHeaderContract.openPhoto); header.onPhotoClick() },
                onSocialLinkClicked = { url ->
                    tracker.action(SpeakerHeaderContract.openSocial, mapOf("url" to url))
                    header.onSocialLinkClicked(url)
                },
            ))
        }
    }

    /** A session page's header; Confetti's own where the conference's catalog has no design for one. */
    @Composable
    override fun SessionHeader(header: SessionHeaderModel) {
        val session = header.session
        ConferenceSlot(
            styling = styling,
            conference = header.conference,
            data = session.toSessionHeaderCard(roomLink = header.onRoomClick != null),
            identity = session.id,
            // A keynote's or a track's header, where the catalog has one, as for its card.
            specific = session.designTags(),
            actions = mapOf(SessionHeaderContract.openRoom to { _ -> header.onRoomClick?.invoke() }),
        ) { tracker ->
            val onRoomClick = header.onRoomClick
            native.SessionHeader(SessionHeaderModel(
                conference = header.conference,
                session = session,
                onRoomClick = onRoomClick?.let { { tracker.action(SessionHeaderContract.openRoom); it() } },
            ))
        }
    }

    /** A section header, in the conference's section design; Confetti's own where it has none. */
    @Composable
    override fun SectionHeader(conference: String, text: String, icon: ImageVector) = ConferenceSlot(
        styling = styling,
        conference = conference,
        data = SectionCard(text),
        identity = text,
    ) { _ -> native.SectionHeader(conference, text, icon) }

    /** Not [native]'s, which would lay out its own cards rather than these designs. */
    @Composable
    override fun ChatItems(items: List<ChatItemModel>, layout: AnswerLayout) = super.ChatItems(items, layout)

    override fun assistantUi(conference: String): AssistantUi? =
        styling.catalog(conference)?.let { LiveryAssistantUi(styling, it, conference) }

    /** A session or speaker under an answer in the chat; Confetti's own card where the catalog has no design for one. */
    @Composable
    override fun ChatItem(item: ChatItemModel) = ConferenceSlot(
        styling = styling,
        conference = item.conference,
        data = item.toCard(),
        identity = item.id,
        actions = mapOf(
            ChatItemContract.open to { _ -> item.onOpen() },
            ChatItemContract.toggle to { _ -> item.onToggle() },
        ),
    ) { tracker ->
        native.ChatItem(ChatItemModel(
            conference = item.conference,
            id = item.id,
            title = item.title,
            time = item.time,
            detail = item.detail,
            isSpeaker = item.isSpeaker,
            photoUrl = item.photoUrl,
            summary = item.summary,
            isExpanded = item.isExpanded,
            onOpen = { tracker.action(ChatItemContract.open); item.onOpen() },
            onToggle = { tracker.action(ChatItemContract.toggle); item.onToggle() },
        ))
    }

    /** Only where the conference's catalog has a rule for [placement]: a screen adds no empty item. */
    override fun hasPromo(placement: String, conference: String) =
        styling.catalog(conference)?.hasPlacement(placement) == true

    @Composable
    override fun Promo(placement: String, conference: String, modifier: Modifier) =
        PromoSlot(styling, placement, conference, modifier)
}

/** A speaker, in the conference's speaker design, or [fallback]: the speakers grid's cards. */
@Composable
fun SpeakerCardSlot(
    styling: LiveryStyling,
    conference: String,
    speaker: SpeakerDetails,
    onOpen: () -> Unit = {},
    fallback: (@Composable (SlotTracker) -> Unit)? = null,
) {
    ConferenceSlot(
        styling = styling,
        conference = conference,
        data = speaker.toSpeakerCard(),
        identity = speaker.id,
        // A card made for this speaker, where the catalog has one (a design tagged speaker=<id>).
        specific = listOf(mapOf(ConferenceSeries.SPEAKER_TAG to speaker.id)),
        modifier = Modifier.fillMaxWidth(),
        actions = mapOf(SpeakerContract.open to { _ -> onOpen() }),
        fallback = fallback,
    )
}

/** The narrowest width an in-app design is captured for (`IN_APP`'s `minWidthDp` in the catalog). */
private val SPEAKER_DESIGN_MIN_WIDTH = 280.dp
