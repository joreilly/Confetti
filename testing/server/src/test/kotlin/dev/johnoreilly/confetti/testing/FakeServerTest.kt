package dev.johnoreilly.confetti.testing

import com.apollographql.apollo.ApolloClient
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.GetConferenceDataQuery
import dev.johnoreilly.confetti.GetConferencesQuery
import dev.johnoreilly.confetti.GetVenueQuery
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createDynamicGraph
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlinx.datetime.LocalDate

val FakeServerTest by testSuite {
    testFixture { ServerFixture() } asContextForEach {
        test("theAppsClientsAskIt") {
            val conferences = client().query(GetConferencesQuery()).execute().data?.conferences
            assertEquals(server.conferences, conferences)
            assertEquals(listOf("GetConferences"), server.requests.map { it.name() })
            server.close()
        }

        test("eachConferenceHasItsOwnDetails") {
            server.conferences = listOf(
                FakeServer.defaultConference.copy(id = "first", name = "First", days = listOf(LocalDate(2032, 1, 31))),
                FakeServer.defaultConference.copy(id = "second", name = "Second", days = listOf(LocalDate(2032, 2, 1))),
            )
            val config = client("second").query(GetConferenceDataQuery()).execute().data?.config
            assertEquals("Second" to listOf(LocalDate(2032, 2, 1)), config?.name to config?.days)
        }

        test("aQueryItDoesNotAnswerFailsTheTest") {
            // The app may swallow the failure, so closing the server reports it as well.
            assertNotNull(client().query(GetVenueQuery()).execute().exception)
            val failure = assertFailsWith<IllegalStateException> { server.close() }
            assertContains(failure.message!!, "GetVenue")
        }
    }
}

private class ServerFixture {
    val server = FakeServer()
    private val graph = createDynamicGraph<ClientGraph>(server)

    fun client(conference: String = "test") = graph.clientBuilder.addHttpHeader("conference", conference).build()
}

/** As an app's graph is, with clients of the real server. */
@DependencyGraph
internal interface ClientGraph {
    val clientBuilder: ApolloClient.Builder

    @Provides
    fun apolloClientBuilder(): ApolloClient.Builder = error("the real server")
}
