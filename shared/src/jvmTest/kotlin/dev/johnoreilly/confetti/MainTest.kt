package dev.johnoreilly.confetti

import com.apollographql.cache.normalized.FetchPolicy
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.disable
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.runBlocking
import dev.johnoreilly.confetti.di.commonModule
import org.koin.core.context.startKoin

val MainTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    test("conferenceDataCanBeCatched", testConfig = TestConfig.disable()) {
        val conference = "fosdem2023"

        val apolloClient = startKoin { modules(commonModule()) }.koin.get<ApolloClientCache>().getClient(conference)

        runBlocking {
            // put in cache
            apolloClient.query(GetConferenceDataQuery()).execute()

            val response = apolloClient.query(GetConferenceDataQuery()).fetchPolicy(FetchPolicy.CacheOnly).execute()
            println(response.data)
        }
    }
}
