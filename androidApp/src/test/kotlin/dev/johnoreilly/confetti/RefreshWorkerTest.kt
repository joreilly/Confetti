package dev.johnoreilly.confetti

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker.Result.success
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import dev.johnoreilly.confetti.work.RefreshWorker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

/** The phone's daily refresh, made by the app's own WorkManager: it names no conference, so it reads the selected one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RefreshWorkerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun dailyRefreshReadsTheSelectedConference() {
        val worker = TestListenableWorkerBuilder.from(context, RefreshWorker.dailyRefresh())
            .setWorkerFactory(WorkManager.getInstance(context).configuration.workerFactory)
            .build() as RefreshWorker
        // As WorkManager does, off the main thread, which the app needs to read its settings.
        val result = worker.startWork()
        val deadline = System.nanoTime() + 30.seconds.inWholeNanoseconds
        while (!result.isDone && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue("the refresh didn't finish", result.isDone)
        // None is selected yet, so there is nothing to fetch.
        assertEquals(success(), result.get())
    }
}
