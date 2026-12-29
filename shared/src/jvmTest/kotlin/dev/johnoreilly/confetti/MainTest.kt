package dev.johnoreilly.confetti

import com.apollographql.cache.normalized.FetchPolicy
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.disable
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.di.commonModule
import dev.johnoreilly.confetti.testing.koinFixture
import org.koin.core.context.startKoin

val MainTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    koinFixture { startKoin { modules(commonModule()) }.koin } asContextForEach {
        test("conferenceDataCanBeCatched", testConfig = TestConfig.disable()) {
            val apolloClient = get<ApolloClientCache>().getClient("fosdem2023")

            // put in cache
            apolloClient.query(GetConferenceDataQuery()).execute()

            val response = apolloClient.query(GetConferenceDataQuery()).fetchPolicy(FetchPolicy.CacheOnly).execute()
            println(response.data)
        }
    }
}
