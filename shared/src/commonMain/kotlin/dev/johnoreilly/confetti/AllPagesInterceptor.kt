package dev.johnoreilly.confetti

import com.apollographql.apollo.annotations.ApolloExperimental
import com.apollographql.apollo.api.ApolloRequest
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.api.Query
import com.apollographql.apollo.exception.ApolloException
import com.apollographql.apollo.exception.ApolloGraphQLException
import com.apollographql.apollo.exception.DefaultApolloException
import com.apollographql.apollo.interceptor.ApolloInterceptor
import com.apollographql.apollo.interceptor.ApolloInterceptorChain
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Answers the queries that list sessions or speakers with every page of them.
 *
 * It sits below the cache, which so only ever saves whole lists. The queries spell out the default
 * order to change their cache key: older versions saved only the first page under the old one.
 */
internal object AllPagesInterceptor : ApolloInterceptor {
    override fun <D : Operation.Data> intercept(
        request: ApolloRequest<D>,
        chain: ApolloInterceptorChain,
    ): Flow<ApolloResponse<D>> = chain.proceed(request).map { response ->
        val laterPages = LaterPages(request, chain)
        try {
            val data = when (val firstPage: Operation.Data? = response.data) {
                is GetConferenceDataQuery.Data -> firstPage.with(laterPages)
                is GetSessionsQuery.Data -> firstPage.with(laterPages)
                is GetSpeakersQuery.Data -> firstPage.with(laterPages)
                else -> return@map response
            }
            @Suppress("UNCHECKED_CAST")
            response.newBuilder().data(data as D).build()
        } catch (e: ApolloException) {
            response.newBuilder().data(null).errors(null).exception(e).build()
        }
    }
}

private sealed interface PagedList<T, D : Query.Data> {
    fun query(after: String): Query<D>
    fun page(data: D): Page<T>

    data object Sessions : PagedList<GetSessionsQuery.Node, GetSessionsQuery.Data> {
        override fun query(after: String) = GetSessionsQuery(after = Optional.present(after))
        override fun page(data: GetSessionsQuery.Data) = Page(data.sessions.nodes, data.sessions.pageInfo.endCursor)
    }

    data object Speakers : PagedList<GetSpeakersQuery.Node, GetSpeakersQuery.Data> {
        override fun query(after: String) = GetSpeakersQuery(after = Optional.present(after))
        override fun page(data: GetSpeakersQuery.Data) = Page(data.speakers.nodes, data.speakers.pageInfo.endCursor)
    }
}

private class Page<T>(val items: List<T>, val endCursor: String?)

private suspend fun GetConferenceDataQuery.Data.with(laterPages: LaterPages) = coroutineScope {
    val moreSessions = async { laterPages.of(PagedList.Sessions, sessions.pageInfo.endCursor) }
    val moreSpeakers = async { laterPages.of(PagedList.Speakers, speakers.pageInfo.endCursor) }
    copy(
        sessions = sessions.copy(
            nodes = (sessions.nodes + moreSessions.await().map {
                GetConferenceDataQuery.Node(it.__typename, it.id, it.sessionDetails)
            }).distinctBy { it.id },
            pageInfo = sessions.pageInfo.copy(endCursor = null),
        ),
        speakers = speakers.copy(
            nodes = (speakers.nodes + moreSpeakers.await().map {
                GetConferenceDataQuery.Node1(it.__typename, it.id, it.speakerDetails)
            }).distinctBy { it.id },
            pageInfo = speakers.pageInfo.copy(endCursor = null),
        ),
    )
}

private suspend fun GetSessionsQuery.Data.with(laterPages: LaterPages) = copy(
    sessions = sessions.copy(
        nodes = (sessions.nodes + laterPages.of(PagedList.Sessions, sessions.pageInfo.endCursor)).distinctBy { it.id },
        pageInfo = sessions.pageInfo.copy(endCursor = null),
    ),
)

private suspend fun GetSpeakersQuery.Data.with(laterPages: LaterPages) = copy(
    speakers = speakers.copy(
        nodes = (speakers.nodes + laterPages.of(PagedList.Speakers, speakers.pageInfo.endCursor)).distinctBy { it.id },
        pageInfo = speakers.pageInfo.copy(endCursor = null),
    ),
)

private class LaterPages(private val request: ApolloRequest<*>, private val chain: ApolloInterceptorChain) {
    suspend fun <T, D : Query.Data> of(list: PagedList<T, D>, cursor: String?): List<T> {
        val items = mutableListOf<T>()
        val cursors = mutableSetOf<String>()
        var after = cursor
        while (after != null) {
            if (!cursors.add(after)) throw DefaultApolloException("The cursor $after leads back to itself")
            if (cursors.size == MAX_PAGES) throw DefaultApolloException("More than $MAX_PAGES pages")
            val page = list.page(fetch(list.query(after)))
            // The backend can send a cursor after the last page, when that page is full
            if (page.items.isEmpty()) break
            items += page.items
            after = page.endCursor
        }
        return items
    }

    @OptIn(ApolloExperimental::class)
    private suspend fun <D : Query.Data> fetch(query: Query<D>): D {
        val response = chain.proceed(request.newBuilder(query).build()).first()
        response.exception?.let { throw it }
        response.errors?.firstOrNull()?.let { throw ApolloGraphQLException(it) }
        return response.dataOrThrow()
    }

    private companion object {
        const val MAX_PAGES = 10
    }
}
