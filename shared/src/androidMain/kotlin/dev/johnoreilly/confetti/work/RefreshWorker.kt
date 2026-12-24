@file:OptIn(ExperimentalCoroutinesApi::class, ExperimentalCoilApi::class)

package dev.johnoreilly.confetti.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import dev.johnoreilly.confetti.ApolloClientCache
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.supervisorScope
import java.time.Duration

@AssistedInject
class RefreshWorker(
    @Assisted private val appContext: Context,
    @Assisted private val workerParams: WorkerParameters,
    private val apolloClientCache: ApolloClientCache,
    private val imageLoader: ImageLoader,
    private val conferenceSetting: ConferenceSetting,
    private val avatarType: AvatarType,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = try {
        val conference = workerParams.inputData.getString(ConferenceKey) ?:
            conferenceSetting.selectedConference().first()

        if (conference.isBlank()) {
            Result.success()
        } else {
            val fetchConferences = workerParams.inputData.getBoolean(FetchConferencesKey, false)
            val fetchImages = workerParams.inputData.getBoolean(FetchImagesKey, false)

            updateCache(
                fetchConferences = fetchConferences,
                fetchImages = fetchImages,
                conference = conference,
                apolloClientCache = apolloClientCache,
                avatarType = avatarType,
                cacheImages = ::cacheImages,
            )
            Result.success()
        }
    } catch (e: Exception) {
        Result.failure()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = ForegroundInfo(
        WorkNotificationId,
        createNotification(appContext, id)
    )

    private suspend fun cacheImages(images: Set<String>) {
        val dispatcher = Dispatchers.IO.limitedParallelism(5)
        val cache = imageLoader.diskCache!!

        var cached = 0
        var fetched = 0
        var failed = 0

        supervisorScope {
            images.forEach { url ->
                val openSnapshot = cache.openSnapshot(url).also {
                    it?.close()
                }
                if (openSnapshot == null) {
                    val request = ImageRequest.Builder(appContext)
                        .data(url)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .coroutineContext(dispatcher)
                        .build()
                    val result = imageLoader.execute(request)

                    when (result) {
                        is SuccessResult -> fetched++
                        is ErrorResult -> failed++
                    }
                } else {
                    cached++
                }
            }
        }

        println("cacheImages cached=$cached fetched=$fetched failed=$failed")
    }
    @AssistedFactory
    interface Factory {
        fun create(appContext: Context, workerParams: WorkerParameters): RefreshWorker
    }

    companion object {
        fun WorkRefresh(conference: String): String = "refresh-$conference"
        val WorkDaily: String = "daily"
        val WorkNotificationId = 101
        val WorkChannelId = "refresh"
        val ConferenceKey = "conference"
        val FetchConferencesKey = "fetchConferences"
        val FetchImagesKey = "fetchImages"

        fun oneOff(
            conference: String,
            fetchConferences: Boolean = false,
            fetchImages: Boolean = false
        ): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<RefreshWorker>()
                .setInputData(
                    workDataOf(
                        ConferenceKey to conference,
                        FetchConferencesKey to fetchConferences,
                        FetchImagesKey to fetchImages
                    )
                )
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()

        fun dailyRefresh(): PeriodicWorkRequest =
            PeriodicWorkRequestBuilder<RefreshWorker>(
                Duration.ofDays(1)
            )
                .setInputData(
                    workDataOf(
                        FetchConferencesKey to true,
                        FetchImagesKey to true
                    )
                )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiresCharging(true)
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresDeviceIdle(true)
                        .build()
                )
                .build()
    }
}

