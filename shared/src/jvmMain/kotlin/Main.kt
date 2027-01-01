package dev.johnoreilly.confetti

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.FakeResolverContext
import com.apollographql.apollo.testing.MapTestNetworkTransport
import com.apollographql.cache.normalized.FetchPolicy
import com.benasher44.uuid.uuid4
import dev.johnoreilly.confetti.builder.Data
import dev.johnoreilly.confetti.builder.buildPageInfo
import dev.johnoreilly.confetti.builder.buildSessionConnection
import dev.johnoreilly.confetti.builder.resolver.DefaultFakeResolver
import dev.johnoreilly.confetti.di.ConfettiGraph
import dev.johnoreilly.confetti.di.JvmBindings
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDateTime


/** The console app's dependency graph: its sessions are made up, from the schema. */
@DependencyGraph(AppScope::class, bindingContainers = [JvmBindings::class])
internal interface ConsoleGraph : ConfettiGraph {
    @Provides
    fun apolloClientBuilder(): ApolloClient.Builder =
        ApolloClient.Builder()
            .networkTransport(MapTestNetworkTransport().apply {
                register(GetSessionsQuery(), ApolloResponse.Builder(
                    GetSessionsQuery(),
                    uuid4(),
                ).data(
                    GetSessionsQuery.Data(object: DefaultFakeResolver() {
                        override fun resolveLeaf(context: FakeResolverContext): Any {
                            return when(context.mergedField.type.rawType().name) {
                                // Apollo 5 data builders serialize leaf values through the
                                // response adapter, so return the scalar's wire form (String)
                                "LocalDateTime" -> return LocalDateTime(1970, 1, 1, 1, 1, 1).toString()
                                else -> super.resolveLeaf(context)
                            }
                        }
                    }) {
                        // A made up cursor would lead to another page
                        sessions = buildSessionConnection {
                            pageInfo = buildPageInfo { endCursor = null }
                        }
                    }
                ).build())
            })
}

@Suppress("UNUSED_PARAMETER")
suspend fun main(args: Array<String>) {
    val graph = createGraph<ConsoleGraph>()
    val repo = graph.repository
    val clientCache = graph.apolloClientCache

    try {
        withTimeout(60000L) {
            println("Sessions")
            val sessions = repo.sessionsQuery("droidconberlin2023", fetchPolicy = FetchPolicy.CacheFirst).toFlow().first {
                // First emission is a cache miss, ignore it
                it.exception == null
            }
            sessions.data!!.sessions.nodes.map { it.sessionDetails }.forEach { session ->
                println("${session.startsAt} ${session.title}")
            }
        }
    } finally {
        println("done")
        clientCache.close()
    }
}
