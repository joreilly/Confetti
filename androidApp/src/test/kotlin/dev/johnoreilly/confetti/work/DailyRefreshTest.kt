package dev.johnoreilly.confetti.work

import androidx.work.ListenableWorker.Result
import androidx.work.testing.TestListenableWorkerBuilder
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.GraphTestApp
import dev.johnoreilly.confetti.PhoneFixture
import kotlinx.coroutines.runBlocking
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Runs the daily refresh as WorkManager does, on the app's own graph. */
val DailyRefreshTest by testSuite {
    robolectricTestSuite<DailyRefreshTestContent>("SDK 35", testConfig = TestConfig.robolectric {
        sdk = 35
        application = GraphTestApp::class
    })
}

internal class DailyRefreshTestContent : RobolectricTestSuiteContent({
    testFixture { PhoneFixture() } asContextForEach {
        // It names no conference, so it looks up the selected one: none here, so nothing to fetch.
        test("succeedsWithNoConferenceSelected") {
            val worker = TestListenableWorkerBuilder.from(app, RefreshWorker.dailyRefresh())
                .setWorkerFactory(graph.workerFactory)
                .build() as RefreshWorker

            assertEquals(Result.success(), runBlocking { worker.doWork() })
            assertTrue(server.requests.isEmpty())
        }
    }
})
