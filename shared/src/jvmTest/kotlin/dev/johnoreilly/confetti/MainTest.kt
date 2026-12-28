package dev.johnoreilly.confetti

import com.apollographql.cache.normalized.FetchPolicy
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.disable
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import dev.zacsweers.metro.createGraph
import kotlinx.coroutines.runBlocking

val MainTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    test("conferenceDataCanBeCatched", testConfig = TestConfig.disable()) {
        val conference = "fosdem2023"

        val apolloClient = createGraph<ConsoleGraph>().apolloClientCache.getClient(conference)

        runBlocking {
            // put in cache
            apolloClient.query(GetConferenceDataQuery()).execute()

            val response = apolloClient.query(GetConferenceDataQuery()).fetchPolicy(FetchPolicy.CacheOnly).execute()
            println(response.data)
        }
    }
}
