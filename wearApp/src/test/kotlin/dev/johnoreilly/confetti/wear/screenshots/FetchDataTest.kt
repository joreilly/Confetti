@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.johnoreilly.confetti.wear.screenshots

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.impl.utils.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.apollographql.cache.normalized.sql.ApolloInitializer
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.disable
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.ApolloClientCache
import dev.johnoreilly.confetti.GetConferencesQuery
import dev.johnoreilly.confetti.GetSessionsQuery
import dev.johnoreilly.confetti.di.commonModule
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SessionSpeakerDetails
import dev.johnoreilly.confetti.testing.AppKoin
import dev.johnoreilly.confetti.wear.di.appModule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import dev.johnoreilly.confetti.testing.koinFixture
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

/** For manual runs: it asks the real server, for the data in TestFixtures. */
val FetchDataTest by testSuite(testConfig = TestConfig.disable()) {
    robolectricTestSuite<FetchDataTestContent>(
        "SDK 30",
        testConfig = TestConfig.robolectric {
            sdk = 30
            application = Application::class
        },
    )
}

internal class FetchDataTestContent : RobolectricTestSuiteContent({
    koinFixture { FetchDataTestFixture() } asContextForEach {
        test("fetchConferences") {
            val conferences =
                apolloClientCache.getClient("all")
                    .query(GetConferencesQuery()).execute().dataAssertNoErrors.conferences

            conferences.forEach {
                print(it.inspect())
                println(",")
            }
        }

        test("fetchSession") {
            val sessions =
                apolloClientCache.getClient("kotlinconf2023")
                    .query(GetSessionsQuery())
                    .execute()
                    .dataAssertNoErrors.sessions.nodes.map { it.sessionDetails }

            val confetti = sessions.first {
                it.title.contains("Confetti")
            }

            println(confetti.inspect())
        }
    }
})

private class FetchDataTestFixture {
    val context: Context = ApplicationProvider.getApplicationContext()
    val apolloClientCache: ApolloClientCache by lazy { AppKoin.get() }

    fun GetConferencesQuery.Conference.inspect() = "Conference(\"${id}\", listOf(${
        days.joinToString(",") {
            "LocalDate.parse(\"$it\")"
        }
    }), \"${name}\")"

    fun String?.quoted(): String {
        return if (this != null) {
            "\"$this\""
        } else {
            "null"
        }
    }

    fun SessionDetails.Speaker.inspect(): String {
        return """
            SessionDetails.Speaker(
                __typename = "$__typename",
                sessionSpeakerDetails = SessionSpeakerDetails(
                    id = ${sessionSpeakerDetails.id.quoted()},
                    name = ${sessionSpeakerDetails.name.quoted()},
                    photoUrl = ${sessionSpeakerDetails.photoUrl.quoted()},
                    photoUrlThumbnail = ${sessionSpeakerDetails.photoUrlThumbnail.quoted()},
                    tagline = ${sessionSpeakerDetails.tagline.quoted()},
                    company = ${sessionSpeakerDetails.company.quoted()},
                    companyLogoUrl = ${sessionSpeakerDetails.companyLogoUrl.quoted()},
                    city = ${sessionSpeakerDetails.city.quoted()},
                    __typename = "${sessionSpeakerDetails.__typename}",
                )
            )
        """.trimIndent()
    }

    fun SessionDetails.inspect(): String {
        return """
        SessionDetails(
        id = "$id",
        title = ${title.quoted()},
        type = ${type.quoted()},
        startsAt = LocalDateTime.parse(\"$startsAt\"),
        endsAt = LocalDateTime.parse(\"$endsAt\"),
        sessionDescription = ""${""}"$sessionDescription""${""}",
        language = ${language.quoted()},
        speakers = listOf(
            ${speakers.joinToString(",\n") { it.inspect() }}
        ),
        room = SessionDetails.Room(name = "${room?.name}"),
        tags = listOf(${tags.joinToString(", ") { it }}),
        __typename = "$__typename"
    )
        """.trimIndent()
    }

    init {
        startKoin {
            androidContext(this@FetchDataTestFixture.context)
            modules(commonModule(), appModule)
        }
        val config = Configuration.Builder()
            .setMinimumLoggingLevel(Log.DEBUG)
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)

        ApolloInitializer().create(context)
    }
}
