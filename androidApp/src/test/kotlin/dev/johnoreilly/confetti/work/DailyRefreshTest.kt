package dev.johnoreilly.confetti.work

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker.Result
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals

/** Runs the daily refresh as WorkManager does, on the real ConfettiApplication's graph. */
val DailyRefreshTest by testSuite {
    robolectricTestSuite<DailyRefreshTestContent>("SDK 35", testConfig = TestConfig.robolectric { sdk = 35 })
}

internal class DailyRefreshTestContent : RobolectricTestSuiteContent({
    // It names no conference, so it looks up the selected one: none here, so nothing to fetch.
    test("succeedsWithNoConferenceSelected") {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val worker = TestListenableWorkerBuilder.from(context, RefreshWorker.dailyRefresh())
            .setWorkerFactory(WorkManager.getInstance(context).configuration.workerFactory)
            .build() as RefreshWorker

        assertEquals(Result.success(), runBlocking { worker.doWork() })
    }
})
