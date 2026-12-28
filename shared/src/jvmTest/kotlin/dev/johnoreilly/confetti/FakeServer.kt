package dev.johnoreilly.confetti

import com.apollographql.apollo.api.ApolloRequest
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Error
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.exception.ApolloException
import com.apollographql.apollo.network.NetworkTransport
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import java.util.concurrent.CopyOnWriteArrayList

class FakeServer : NetworkTransport {
    var sessions: List<String> = emptyList()
        private set
    var speakers: List<String> = emptyList()
        private set
    private var version = 1

    val requests = CopyOnWriteArrayList<Operation<*>>()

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
        val data = when (val operation: Operation<*> = request.operation) {
            is GetConferenceDataQuery -> conferenceData(operation.first.getOrNull() ?: 1000)
            is GetSessionsQuery -> sessionsData(operation.first.getOrNull() ?: 1000, operation.after.getOrNull())
            is GetSpeakersQuery -> speakersData(operation.first.getOrNull() ?: 1000, operation.after.getOrNull())
            else -> error("Unexpected ${operation.name()}")
        }
        @Suppress("UNCHECKED_CAST")
        emit(response.data(data as D).build())
    }

    override fun dispose() {}

    private fun conferenceData(first: Int): GetConferenceDataQuery.Data {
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
                id = "paging-test",
                name = "Paging Test",
                timezone = "Europe/Brussels",
                days = listOf(LocalDate(2032, 1, 31)),
                themeColor = null,
                tracks = emptyList(),
            ),
            venues = emptyList(),
        )
    }

    private fun sessionsData(first: Int, after: String?): GetSessionsQuery.Data {
        val page = sessions.page(first, after)
        return GetSessionsQuery.Data(
            sessions = GetSessionsQuery.Sessions(
                __typename = "SessionConnection",
                nodes = page.ids.map { GetSessionsQuery.Node("Session", it, session(it)) },
                pageInfo = GetSessionsQuery.PageInfo("PageInfo", page.endCursor),
            ),
            config = GetSessionsQuery.Config(__typename = "Conference", id = "paging-test", timezone = "Europe/Brussels"),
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
}
