package dev.johnoreilly.confetti.livery

import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.toTimeZone
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import dev.johnoreilly.confetti.ui.livery.toSessionCard
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.protocol.PlayerCapabilities
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** What the widget shows: the user's next session, or why there is none. */
sealed interface NextSession {
    data class Session(val conference: String, val session: SessionDetails, val now: LocalDateTime) : NextSession
    data class Nothing(val reason: String) : NextSession

    companion object {
        const val NO_CONFERENCE = "no conference"
        const val SIGNED_OUT = "signed out"
        const val NOTHING_AHEAD = "no upcoming bookmark"
    }
}

/** Where the widget's session comes from (the user's bookmarks; a test's fixture). */
fun interface NextSessionSource {
    suspend fun next(): NextSession
}

/**
 * The bookmarked session on now, else the next to start, from Apollo's cache: a widget
 * never waits on the network.
 */
class BookmarkedNextSession(
    private val repository: ConfettiRepository,
    private val selectedConference: suspend () -> String,
    private val authentication: Authentication,
) : NextSessionSource {
    override suspend fun next(): NextSession {
        val conference = selectedConference()
        if (conference.isBlank()) return NextSession.Nothing(NextSession.NO_CONFERENCE)
        val user = authentication.currentUser.value ?: return NextSession.Nothing(NextSession.SIGNED_OUT)
        val data = repository.bookmarkedSessionsQuery(conference, user.uid, user, FetchPolicy.CacheOnly).execute().data
            ?: return NextSession.Nothing(NextSession.NOTHING_AHEAD)
        val now = Clock.System.now().toLocalDateTime(data.config.timezone.toTimeZone())
        val session = data.bookmarkConnection?.nodes?.map { it.sessionDetails }
            ?.filter { it.endsAt > now }?.minByOrNull { it.startsAt }
            ?: return NextSession.Nothing(NextSession.NOTHING_AHEAD)
        return NextSession.Session(conference, session, now)
    }
}

/** Bind the same bookmarked session and series as the agenda, with a baked widget theme. */
suspend fun NextSession.Session.widgetPlan(
    styling: LiveryStyling,
    caps: PlayerCapabilities,
    widthDp: Int,
    heightDp: Int,
    form: String,
): PlanResult {
    val catalog = styling.catalog(conference) ?: return PlanResult.Fallback("no catalog for $conference")
    val query = TemplateQuery(
        SessionContract.ref, caps, widthDp = widthDp, heightDp = heightDp,
        tags = mapOf(ConferenceSeries.TAG to catalog.series), minor = SessionContract.minor,
        facts = ConferenceSeries.facts(conference, form),
    )
    return catalog.planner.forAppData(
        query, session.toSessionCard(now, isBookmarked = true).toJson(),
        extra = catalog.theme(dark = form == ConferenceSeries.WATCH)() ?: Bindings.EMPTY,
    )
}
