package dev.johnoreilly.confetti.work

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker.Result
import androidx.work.testing.TestListenableWorkerBuilder
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import kotlinx.coroutines.runBlocking
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.koin.androidx.workmanager.factory.KoinWorkerFactory
import dev.johnoreilly.confetti.testing.FakeServer
import dev.johnoreilly.confetti.testing.koinFixture
import org.koin.core.context.loadKoinModules

/** Runs the daily refresh as WorkManager does, on the real ConfettiApplication's Koin modules. */
val DailyRefreshTest by testSuite {
    robolectricTestSuite<DailyRefreshTestContent>("SDK 35", testConfig = TestConfig.robolectric { sdk = 35 })
}

internal class DailyRefreshTestContent : RobolectricTestSuiteContent({
    koinFixture { FakeServer().also { loadKoinModules(it.module()) } } asContextForEach {
        // It names no conference, so it looks up the selected one: none here, so nothing to fetch.
        test("succeedsWithNoConferenceSelected") {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val worker = TestListenableWorkerBuilder.from(context, RefreshWorker.dailyRefresh())
                .setWorkerFactory(KoinWorkerFactory())
                .build() as RefreshWorker

            assertEquals(Result.success(), runBlocking { worker.doWork() })
            assertTrue(requests.isEmpty())
        }
    }
})
