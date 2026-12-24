package dev.johnoreilly.confetti

import com.apollographql.cache.normalized.FetchPolicy
import dev.zacsweers.metro.createGraph
import kotlinx.coroutines.runBlocking
import org.junit.Ignore
import org.junit.Test

class MainTest {
    @Test
    @Ignore
    fun conferenceDataCanBeCatched() = runBlocking {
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
