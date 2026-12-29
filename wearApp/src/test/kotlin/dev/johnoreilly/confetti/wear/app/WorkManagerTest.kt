package dev.johnoreilly.confetti.wear.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker.Result.success
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.testing.koinFixture
import dev.johnoreilly.confetti.work.RefreshWorker
import kotlin.test.assertEquals
import org.koin.androidx.workmanager.factory.KoinWorkerFactory

val WorkManagerTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    robolectricTestSuite<WorkManagerTestContent>("SDK 30", testConfig = wearApp())
}

internal class WorkManagerTestContent : RobolectricTestSuiteContent({
    koinFixture { AppFixture() } asContextForEach {
        test("refreshJob") {
            val context = ApplicationProvider.getApplicationContext<Context>()

            // Workmanager uses singleton config
            // So override for tests
            val workConfiguration = Configuration.Builder()
                .setWorkerFactory(KoinWorkerFactory())
                .build()

            WorkManagerTestInitHelper.initializeTestWorkManager(context, workConfiguration)

            val workManager = WorkManager.getInstance(context)

            val workRequest = RefreshWorker.oneOff("kotlinconf2023")

            val worker: RefreshWorker = TestListenableWorkerBuilder.from(context, workRequest)
                .setWorkerFactory(workManager.configuration.workerFactory)
                .build() as RefreshWorker

            assertEquals(success(), worker.doWork())
            assertEquals(listOf("GetConferenceData"), server.requests.map { it.name() })
        }
    }
})
