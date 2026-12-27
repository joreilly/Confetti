package dev.johnoreilly.confetti.work

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker.Result
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.androidx.workmanager.factory.KoinWorkerFactory
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the daily refresh as WorkManager does, on the real ConfettiApplication's Koin modules. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DailyRefreshTest {
    @After
    fun stop() = stopKoin()

    /** It names no conference, so it looks up the selected one: none here, so nothing to fetch. */
    @Test
    fun succeedsWithNoConferenceSelected() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val worker = TestListenableWorkerBuilder.from(context, RefreshWorker.dailyRefresh())
            .setWorkerFactory(KoinWorkerFactory())
            .build() as RefreshWorker

        assertEquals(Result.success(), runBlocking { worker.doWork() })
    }
}
