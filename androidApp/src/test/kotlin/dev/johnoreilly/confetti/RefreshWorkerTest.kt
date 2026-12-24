package dev.johnoreilly.confetti

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker.Result.success
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import dev.johnoreilly.confetti.work.RefreshWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The phone's daily refresh, made by the app's own WorkManager: it names no conference, so it reads the selected one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RefreshWorkerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun dailyRefreshReadsTheSelectedConference() {
        val worker = TestListenableWorkerBuilder.from(context, RefreshWorker.dailyRefresh())
            .setWorkerFactory(WorkManager.getInstance(context).configuration.workerFactory)
            .build() as RefreshWorker
        // None is selected yet, so there is nothing to fetch.
        assertEquals(success(), runBlocking { worker.doWork() })
    }
}
