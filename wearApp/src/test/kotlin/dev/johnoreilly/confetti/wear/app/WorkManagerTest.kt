package dev.johnoreilly.confetti.wear.app

import androidx.work.ListenableWorker.Result.success
import androidx.work.testing.TestListenableWorkerBuilder
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.work.RefreshWorker
import kotlin.test.assertEquals

val WorkManagerTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    robolectricTestSuite<WorkManagerTestContent>("SDK 30", testConfig = wearApp())
}

internal class WorkManagerTestContent : RobolectricTestSuiteContent({
    testFixture { AppFixture() } asContextForEach {
        test("refreshJob") {
            val workRequest = RefreshWorker.oneOff("kotlinconf2023")

            val worker: RefreshWorker = TestListenableWorkerBuilder.from(app, workRequest)
                .setWorkerFactory(graph.workerFactory)
                .build() as RefreshWorker

            assertEquals(success(), worker.doWork())
            assertEquals(listOf("GetConferenceData"), server.requests.map { it.name() })
        }
    }
})
