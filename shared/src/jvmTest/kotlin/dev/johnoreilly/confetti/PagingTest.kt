package dev.johnoreilly.confetti

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.exception.ApolloHttpException
import com.apollographql.apollo.exception.ApolloNetworkException
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.apolloStore
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.di.ConfettiGraph
import dev.johnoreilly.confetti.di.JvmBindings
import dev.johnoreilly.confetti.work.updateCache
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createGraphFactory
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import java.io.File
import java.nio.file.Files
import java.util.UUID

/** The app's own cache and repository, answered by [FakeServer]. */
@DependencyGraph(AppScope::class, bindingContainers = [JvmBindings::class])
internal interface PagingTestGraph : ConfettiGraph {
    @Provides
    fun apolloClientBuilder(server: FakeServer): ApolloClient.Builder = ApolloClient.Builder().networkTransport(server)

    @DependencyGraph.Factory
    interface Factory {
        fun create(@Provides server: FakeServer): PagingTestGraph
    }
}

val PagingTest by testSuite {
    testFixture { PagingTestFixture() } closeWith { close() } asContextForEach {
        test("aConferenceHasEverySessionAndSpeaker") {
            runBlocking {
                server.has(sessions = 2500, speakers = 1216)

                assertComplete(load(FetchPolicy.NetworkOnly).data)
            }
        }

        test("theSessionsQueryHasEverySession") {
            runBlocking {
                server.has(sessions = 1079, speakers = 0)

                val sessions = repository.sessions(conference, null, null, FetchPolicy.NetworkOnly).data?.sessions
                assertEquals(server.sessions, sessions?.nodes?.map { it.sessionDetails.id })
                val flow = repository.sessionsQuery(conference, FetchPolicy.NetworkOnly).toFlow().last().data?.sessions
                assertEquals(server.sessions, flow?.nodes?.map { it.sessionDetails.id })
            }
        }

        test("theSpeakersQueryHasEverySpeaker") {
            runBlocking {
                server.has(sessions = 0, speakers = 1216)

                val speakers = clients.getClient(conference).query(GetSpeakersQuery()).execute().data?.speakers
                assertEquals(server.speakers, speakers?.nodes?.map { it.speakerDetails.id })
            }
        }

        test("aConferenceOfOnePageTakesOneRequest") {
            runBlocking {
                server.has(sessions = 1000, speakers = 1000)

                assertComplete(load(FetchPolicy.NetworkOnly).data)
                assertEquals(1, server.requests.size)
            }
        }

        test("anEmptyPageAfterAFullOneIsTheEnd") {
            runBlocking {
                server.has(sessions = 1000, speakers = 0)
                server.cursorAfterFullPage = true

                assertComplete(load(FetchPolicy.NetworkOnly).data)
                assertEquals(2, server.requests.size)
            }
        }

        test("aSessionThatMovedToTheNextPageMeanwhileIsListedOnce") {
            runBlocking {
                server.has(sessions = 1500, speakers = 0)
                server.overlap = 1

                assertComplete(load(FetchPolicy.NetworkOnly).data)
            }
        }

        test("aSavedConferenceIsCompleteOffline") {
            runBlocking {
                server.has(sessions = 1079, speakers = 1216)
                refreshInBackground()
                restartApp()
                server.failure = { offline }

                assertComplete(load(FetchPolicy.CacheOnly).data)
                assertComplete(load(FetchPolicy.CacheFirst).data)
                assertComplete(load(FetchPolicy.NetworkFirst).data)
            }
        }

        test("aFailureOnALaterPageFailsTheLoad") {
            runBlocking {
                server.has(sessions = 1079, speakers = 1216)
                server.failure = { request -> offline.takeIf { request.operation is GetSpeakersQuery } }

                val response = load(FetchPolicy.NetworkOnly)
                assertNull(response.data)
                assertNotNull(response.exception)
                assertNull(load(FetchPolicy.CacheOnly).data)
            }
        }

        test("anErrorOnALaterPageFailsTheLoad") {
            runBlocking {
                server.has(sessions = 1079, speakers = 0)
                server.hasErrors = { request -> request.operation is GetSessionsQuery }

                val response = load(FetchPolicy.NetworkOnly)
                assertNull(response.data)
                assertNotNull(response.exception)
            }
        }

        test("aRefreshThatFailsOnALaterPageKeepsTheSavedConference") {
            runBlocking {
                server.has(sessions = 1079, speakers = 1216)
                refreshInBackground()
                val savedSessions = server.sessions
                val savedSpeakers = server.speakers

                server.has(sessions = 1300, speakers = 1400, version = 2)
                server.failure = { request -> offline.takeIf { request.operation is GetSessionsQuery } }
                refreshInBackground()
                val shown = load(FetchPolicy.NetworkFirst).data
                restartApp()

                listOf(shown, load(FetchPolicy.CacheOnly).data).forEach { data ->
                    assertEquals(savedSessions, data?.sessions?.nodes?.map { it.sessionDetails.id })
                    assertEquals(savedSpeakers, data?.speakers?.nodes?.map { it.speakerDetails.id })
                }
            }
        }

        test("aRefreshReplacesEveryPage") {
            runBlocking {
                server.has(sessions = 1300, speakers = 1400)
                refreshInBackground()
                server.has(sessions = 1079, speakers = 900, version = 2)
                refreshInBackground()
                restartApp()

                assertComplete(load(FetchPolicy.CacheOnly).data)
            }
        }

        test("aRepeatedCursorFailsInsteadOfLoopingForever") {
            runBlocking {
                server.has(sessions = 1079, speakers = 0)
                server.repeatCursor = true

                assertNull(load(FetchPolicy.NetworkOnly).data)
                assertTrue(server.requests.size <= 3, "${server.requests.size} requests")
            }
        }

        test("cursorsThatNeverEndFailInsteadOfLoopingForever") {
            runBlocking {
                server.has(sessions = 1_000_000, speakers = 0)

                assertNull(load(FetchPolicy.NetworkOnly).data)
                assertTrue(server.requests.size <= 10, "${server.requests.size} requests")
            }
        }

        test("anExpiredTokenOnALaterPageIsRefreshed") {
            runBlocking {
                server.has(sessions = 1079, speakers = 0)
                val expired = ApolloHttpException(401, emptyList(), null, "Unauthorized")
                server.failure = { request ->
                    val isLaterPage = (request.operation as GetSessionsQuery).after.getOrNull() != null
                    expired.takeIf { isLaterPage && request.httpHeaders.orEmpty().none { it.value == "Bearer fresh" } }
                }
                val tokens = object : TokenProvider {
                    override suspend fun token(forceRefresh: Boolean) = if (forceRefresh) "fresh" else "old"
                }

                val data = repository.sessions(conference, null, tokens, FetchPolicy.NetworkOnly).data
                assertEquals(server.sessions, data?.sessions?.nodes?.map { it.sessionDetails.id })
            }
        }
    }
}

private val offline = ApolloNetworkException("Offline")

private class PagingTestFixture {
    val server = FakeServer()
    private lateinit var graph: PagingTestGraph
    val clients get() = graph.apolloClientCache
    val repository get() = graph.repository

    // A process can only open a conference's database once
    var conference = "paging-${UUID.randomUUID()}"

    private val home = Files.createTempDirectory("paging").toFile()
    private val userHome = System.getProperty("user.home")

    init {
        System.setProperty("user.home", home.path)
        graph = createGraphFactory<PagingTestGraph.Factory>().create(server)
        openCaches()
    }

    fun close() {
        clients.close()
        System.setProperty("user.home", userHome)
        home.deleteRecursively()
    }

    // Otherwise a write that outlives the test may open them, after its home is gone
    private fun openCaches() = runBlocking {
        listOf(clients.getClient(conference), clients.getClient(conference, null)).forEach { client ->
            client.apolloStore.accessCache {}
        }
    }

    fun restartApp() {
        val saved = File(home, ".apollo").listFiles()!!.single { it.name.endsWith("${conference}none.db") }
        val restarted = "paging-${UUID.randomUUID()}"
        saved.copyTo(File(saved.parentFile, saved.name.replace(conference, restarted)))
        conference = restarted
        openCaches()
    }

    suspend fun refreshInBackground() =
        updateCache(fetchConferences = false, fetchImages = false, conference, clients)

    suspend fun load(fetchPolicy: FetchPolicy) = repository.conferenceData(conference, fetchPolicy)

    fun assertComplete(data: GetConferenceDataQuery.Data?) {
        assertEquals(server.sessions, data?.sessions?.nodes?.map { it.sessionDetails.id })
        assertEquals(server.speakers, data?.speakers?.nodes?.map { it.speakerDetails.id })
    }
}
