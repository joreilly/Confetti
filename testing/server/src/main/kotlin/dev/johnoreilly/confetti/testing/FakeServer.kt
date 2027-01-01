package dev.johnoreilly.confetti.testing

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.ApolloRequest
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Error
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.exception.ApolloException
import com.apollographql.apollo.exception.DefaultApolloException
import com.apollographql.apollo.network.NetworkTransport
import dev.johnoreilly.confetti.GetBookmarkedSessionsQuery
import dev.johnoreilly.confetti.GetBookmarksQuery
import dev.johnoreilly.confetti.GetConferenceDataQuery
import dev.johnoreilly.confetti.GetConferencesQuery
import dev.johnoreilly.confetti.GetPlacementCardQuery
import dev.johnoreilly.confetti.GetSessionQuery
import dev.johnoreilly.confetti.GetSessionsQuery
import dev.johnoreilly.confetti.GetSpeakerQuery
import dev.johnoreilly.confetti.GetSpeakersQuery
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Provides
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Stands in for Confetti's server, in memory: no request leaves the test. It is also the binding that points
 * an app's graph at it, so the fixture that makes the graph owns it, and each test has its own:
 *
 * ```
 * class AppFixture : AutoCloseable {
 *     val server = FakeServer()
 *     val graph = createDynamicGraphFactory<WearAppGraph.Factory>(server).create(application)
 *
 *     override fun close() = server.close()
 * }
 * ```
 *
 * [close] fails the test if the app asked for something this doesn't know how to answer.
 */
@BindingContainer
class FakeServer : NetworkTransport, AutoCloseable {
    /** What the app's list shows. A conference that isn't in it is served too, as [defaultConference]. */
    var conferences: List<GetConferencesQuery.Conference> = listOf(defaultConference)

    var sessions: List<String> = emptyList()
        private set
    var speakers: List<String> = emptyList()
        private set
    private var version = 1

    val requests = CopyOnWriteArrayList<Operation<*>>()

    private val unanswered = CopyOnWriteArrayList<String>()

    /** Points the app's Apollo clients here, in place of its own. */
    @Provides
    fun apolloClientBuilder(): ApolloClient.Builder = ApolloClient.Builder().networkTransport(this)

    var failure: (ApolloRequest<*>) -> ApolloException? = { null }

    var hasErrors: (ApolloRequest<*>) -> Boolean = { false }

    var cursorAfterFullPage = false

    var overlap = 0

    var repeatCursor = false

    fun has(sessions: Int, speakers: Int, version: Int = 1) {
        this.version = version
        this.sessions = List(sessions) { "session$it-v$version" }
        this.speakers = List(speakers) { "speaker$it-v$version" }
    }

    private class Page(val ids: List<String>, val endCursor: String?)

    private fun List<String>.page(first: Int, after: String?): Page {
        val start = after?.removePrefix("v$version-")?.toInt() ?: 0
        val end = minOf(start + first, size)
        val hasMore = end < size || (cursorAfterFullPage && end - start == first)
        return Page(
            ids = subList(if (after == null) start else start - overlap, end),
            endCursor = if (repeatCursor) after ?: "v$version-$end" else "v$version-$end".takeIf { hasMore },
        )
    }

    override fun <D : Operation.Data> execute(request: ApolloRequest<D>): Flow<ApolloResponse<D>> = flow {
        requests += request.operation
        val response = ApolloResponse.Builder(request.operation, request.requestUuid).isLast(true)
        val exception = failure(request)
        if (exception != null) {
            emit(response.exception(exception).build())
            return@flow
        }
        if (hasErrors(request)) response.errors(listOf(Error.Builder("Something went wrong").build()))
        val conferenceId = request.httpHeaders.orEmpty().find { it.name == "conference" }?.value
        val conference = conferences.find { it.id == conferenceId } ?: defaultConference
        val data = when (val operation: Operation<*> = request.operation) {
            is GetConferencesQuery -> GetConferencesQuery.Data(conferences)
            is GetConferenceDataQuery -> conferenceData(conference, operation.first.getOrNull() ?: 1000)
            is GetSessionsQuery -> sessionsData(conference, operation.first.getOrNull() ?: 1000, operation.after.getOrNull())
            is GetSpeakersQuery -> speakersData(operation.first.getOrNull() ?: 1000, operation.after.getOrNull())
            is GetSessionQuery -> GetSessionQuery.Data(
                session = GetSessionQuery.Session("Session", operation.id, session(operation.id)),
                config = GetSessionQuery.Config("Conference", conference.timezone, conference.id),
            )
            is GetSpeakerQuery -> GetSpeakerQuery.Data(GetSpeakerQuery.Speaker("Speaker", operation.id, speaker(operation.id)))
            // Nobody is signed in, so there are no bookmarks.
            is GetBookmarkedSessionsQuery -> GetBookmarkedSessionsQuery.Data(
                config = GetBookmarkedSessionsQuery.Config("Conference", conference.id, conference.timezone, conference.days, conference.name),
                bookmarkConnection = null,
            )
            // No extra cards on any screen.
            is GetPlacementCardQuery -> GetPlacementCardQuery.Data(null)
            is GetBookmarksQuery -> GetBookmarksQuery.Data(null)
            else -> {
                unanswered += operation.name()
                emit(response.exception(DefaultApolloException("FakeServer doesn't answer ${operation.name()}")).build())
                return@flow
            }
        }
        @Suppress("UNCHECKED_CAST")
        emit(response.data(data as D).build())
    }

    override fun dispose() {}

    override fun close() {
        check(unanswered.isEmpty()) { "The app asked for what FakeServer doesn't answer: ${unanswered.distinct()}" }
    }

    private fun conferenceData(conference: GetConferencesQuery.Conference, first: Int): GetConferenceDataQuery.Data {
        val sessions = sessions.page(first, null)
        val speakers = speakers.page(first, null)
        return GetConferenceDataQuery.Data(
            sessions = GetConferenceDataQuery.Sessions(
                __typename = "SessionConnection",
                nodes = sessions.ids.map { GetConferenceDataQuery.Node("Session", it, session(it)) },
                pageInfo = GetConferenceDataQuery.PageInfo("PageInfo", sessions.endCursor),
            ),
            speakers = GetConferenceDataQuery.Speakers(
                __typename = "SpeakerConnection",
                nodes = speakers.ids.map { GetConferenceDataQuery.Node1("Speaker", it, speaker(it)) },
                pageInfo = GetConferenceDataQuery.PageInfo1("PageInfo", speakers.endCursor),
            ),
            rooms = emptyList(),
            config = GetConferenceDataQuery.Config(
                __typename = "Conference",
                id = conference.id,
                name = conference.name,
                timezone = conference.timezone,
                days = conference.days,
                themeColor = conference.themeColor,
                tracks = emptyList(),
            ),
            venues = emptyList(),
        )
    }

    private fun sessionsData(conference: GetConferencesQuery.Conference, first: Int, after: String?): GetSessionsQuery.Data {
        val page = sessions.page(first, after)
        return GetSessionsQuery.Data(
            sessions = GetSessionsQuery.Sessions(
                __typename = "SessionConnection",
                nodes = page.ids.map { GetSessionsQuery.Node("Session", it, session(it)) },
                pageInfo = GetSessionsQuery.PageInfo("PageInfo", page.endCursor),
            ),
            config = GetSessionsQuery.Config(__typename = "Conference", id = conference.id, timezone = conference.timezone),
        )
    }

    private fun speakersData(first: Int, after: String?): GetSpeakersQuery.Data {
        val page = speakers.page(first, after)
        return GetSpeakersQuery.Data(
            speakers = GetSpeakersQuery.Speakers(
                __typename = "SpeakerConnection",
                nodes = page.ids.map { GetSpeakersQuery.Node("Speaker", it, speaker(it)) },
                pageInfo = GetSpeakersQuery.PageInfo("PageInfo", page.endCursor),
            ),
        )
    }

    private fun session(id: String) = SessionDetails(
        __typename = "Session",
        id = id,
        title = "Title of $id",
        type = "talk",
        startsAt = LocalDateTime(2032, 1, 31, 10, 0),
        endsAt = LocalDateTime(2032, 1, 31, 10, 30),
        sessionDescription = null,
        language = null,
        speakers = emptyList(),
        room = null,
        tags = emptyList(),
        recordingUrl = null,
    )

    private fun speaker(id: String) = SpeakerDetails(
        __typename = "Speaker",
        id = id,
        name = "Name of $id",
        photoUrl = null,
        photoUrlThumbnail = null,
        tagline = null,
        company = null,
        companyLogoUrl = null,
        city = null,
        bio = null,
        sessions = emptyList(),
        socials = emptyList(),
    )

    companion object {
        val defaultConference = GetConferencesQuery.Conference(
            __typename = "Conference",
            id = "test",
            timezone = "Europe/Brussels",
            days = listOf(LocalDate(2032, 1, 31)),
            name = "Test Conference",
            themeColor = null,
        )
    }
}
