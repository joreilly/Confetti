package dev.johnoreilly.confetti.work

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import dev.zacsweers.metro.Inject

/** Gives the app's workers their dependencies. WorkManager makes any other worker itself. */
@Inject
class ConfettiWorkerFactory(
    private val refresh: RefreshWorker.Factory,
    private val rescheduleAlarms: SessionAlarmRescheduleWorker.Factory,
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = when (workerClassName) {
        RefreshWorker::class.java.name -> refresh.create(appContext, workerParameters)
        SessionAlarmRescheduleWorker::class.java.name -> rescheduleAlarms.create(appContext, workerParameters)
        else -> null
    }
}
