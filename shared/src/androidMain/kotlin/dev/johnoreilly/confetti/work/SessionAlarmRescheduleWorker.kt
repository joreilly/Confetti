package dev.johnoreilly.confetti.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

/**
 * CoroutineWorker called by boot receiver.
 * Query bookmarks and reschedule alarms in background.
 */
@AssistedInject
class SessionAlarmRescheduleWorker(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val notificationSender: SessionNotificationSender,
) : CoroutineWorker(appContext, workerParams) {


    override suspend fun doWork(): Result = try {
        notificationSender.updateSchedule()
        Result.success()
    } catch (e: Exception) {
        Result.failure()
    }

    @AssistedFactory
    interface Factory {
        fun create(appContext: Context, workerParams: WorkerParameters): SessionAlarmRescheduleWorker
    }

    companion object {
        fun enqueue(workManager: WorkManager) {
            val request = OneTimeWorkRequestBuilder<SessionAlarmRescheduleWorker>().build()
            workManager.enqueue(request)
        }
    }
}
