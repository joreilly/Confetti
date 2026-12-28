package dev.johnoreilly.confetti.livery.live

import com.apollographql.apollo.api.ApolloRequest
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.exception.ApolloNetworkException
import com.apollographql.apollo.network.NetworkTransport
import dev.johnoreilly.confetti.AddBookmarkMutation
import dev.johnoreilly.confetti.GetBookmarksQuery
import dev.johnoreilly.confetti.GetSessionsQuery
import dev.johnoreilly.confetti.RemoveBookmarkMutation
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SessionSpeakerDetails
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.LocalDateTime

/** Confetti's backend for one person, [latency] ms away. */
class BookmarkServer(sessions: Int) : NetworkTransport {
    val bookmarks = LinkedHashSet<String>()
    var titles = List(sessions) { "Session $it" }

    @Volatile
    var latency = 0L

    /** The network is gone. */
    @Volatile
    var down = false

    override fun <D : Operation.Data> execute(request: ApolloRequest<D>): Flow<ApolloResponse<D>> = flow {
        delay(latency)
        val response = ApolloResponse.Builder(request.operation, request.requestUuid).isLast(true)
        if (down) {
            emit(response.exception(ApolloNetworkException("No network")).build())
            return@flow
        }
        val data = when (val operation: Operation<*> = request.operation) {
            is GetSessionsQuery -> GetSessionsQuery.Data(
                GetSessionsQuery.Sessions(
                    "SessionConnection",
                    titles.mapIndexed { i, title -> GetSessionsQuery.Node("Session", "s$i", session("s$i", title, i)) },
                    GetSessionsQuery.PageInfo("PageInfo", null),
                ),
                GetSessionsQuery.Config("Conference", "live-test", "Europe/London"),
            )
            is GetBookmarksQuery -> GetBookmarksQuery.Data(GetBookmarksQuery.Bookmarks("Bookmarks", bookmarks.toList(), ID))
            is AddBookmarkMutation -> {
                bookmarks += operation.sessionId
                AddBookmarkMutation.Data(AddBookmarkMutation.AddBookmark("Bookmarks", bookmarks.toList(), ID))
            }
            is RemoveBookmarkMutation -> {
                bookmarks -= operation.sessionId
                RemoveBookmarkMutation.Data(RemoveBookmarkMutation.RemoveBookmark("Bookmarks", bookmarks.toList(), ID))
            }
            else -> error("Unexpected ${operation.name()}")
        }
        @Suppress("UNCHECKED_CAST")
        emit(response.data(data as D).build())
    }

    override fun dispose() {}

    private fun session(id: String, title: String, index: Int) = SessionDetails(
        __typename = "Session", id = id, title = title, type = "talk",
        startsAt = LocalDateTime(2032, 1, 31, 9 + index % 8, 0), endsAt = LocalDateTime(2032, 1, 31, 9 + index % 8, 40),
        sessionDescription = null, language = null, speakers = listOf(speaker(index)), room = SessionDetails.Room("Room", "Room ${index % 3 + 1}", "r${index % 3}"), tags = emptyList(), recordingUrl = null,
    )

    private fun speaker(index: Int) = SessionDetails.Speaker(
        "Speaker", "p$index",
        SessionSpeakerDetails("Speaker", "p$index", "Speaker $index", photoUrl = null, photoUrlThumbnail = null, tagline = null, company = null, companyLogoUrl = null, city = null),
    )

    private companion object {
        const val ID = "bookmarks"
    }
}
