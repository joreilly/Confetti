@file:OptIn(ExperimentalHorologistApi::class, ExperimentalTime::class)

package dev.johnoreilly.confetti.wear.complication

import android.app.PendingIntent
import android.app.PendingIntent.FLAG_IMMUTABLE
import android.app.PendingIntent.FLAG_UPDATE_CURRENT
import android.content.Intent
import androidx.core.net.toUri
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.apollographql.cache.normalized.FetchPolicy
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.datalayer.watch.WearDataLayerAppHelper
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.di.graph
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.toTimeZone
import dev.johnoreilly.confetti.wear.di.WearGraph
import dev.johnoreilly.confetti.wear.settings.PhoneSettingsSync
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.toLocalDateTime
import java.time.Instant
import kotlin.time.ExperimentalTime
import kotlin.time.toKotlinInstant

class NextSessionComplicationService : SuspendingComplicationDataSourceService() {
    private val repository: ConfettiRepository by lazy { graph<WearGraph>().repository }

    private val phoneSettingsSync: PhoneSettingsSync by lazy { graph<WearGraph>().phoneSettingsSync }

    private val authentication: Authentication by lazy { graph<WearGraph>().authentication }

    private val wearAppHelper: WearDataLayerAppHelper by lazy { graph<WearGraph>().wearAppHelper }

    override fun onComplicationActivated(complicationInstanceId: Int, type: ComplicationType) {
        runBlocking {
            wearAppHelper.markComplicationAsActivated(this@NextSessionComplicationService.javaClass.name, complicationInstanceId, type)
        }
    }

    override fun onComplicationDeactivated(complicationInstanceId: Int) {
        runBlocking {
            wearAppHelper.markComplicationAsDeactivated(complicationInstanceId)
        }
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData =
        NextSessionTemplate.render(request.complicationType, data())

    override fun getPreviewData(type: ComplicationType): ComplicationData =
        NextSessionTemplate.render(type, NextSessionTemplate.previewData)

    private suspend fun data(): NextSessionComplicationData {
        val conference = phoneSettingsSync.conferenceFlow.first().conference
        val user = authentication.currentUser.value

        if (conference.isBlank()) {
            return NextSessionComplicationData(launchIntent = conferencesIntent())
        }

        if (user != null) {
            val responseData = repository.bookmarkedSessionsQuery(
                conference, user.uid, user, FetchPolicy.CacheOnly
            ).execute().data

            if (responseData != null) {
                val timeZone = responseData.config.timezone.toTimeZone()
                val now = Instant.now().toKotlinInstant().toLocalDateTime(timeZone)

                val bookmarks =
                    responseData.bookmarkConnection?.nodes?.map { it.sessionDetails }?.filter {
                        it.startsAt > now
                    }?.sortedBy { it.startsAt }.orEmpty()

                val sessionDetails = bookmarks.firstOrNull()
                return NextSessionComplicationData(
                    conference = responseData.config,
                    sessionDetails = sessionDetails,
                    launchIntent = if (sessionDetails != null) sessionIntent(
                        responseData.config.id,
                        sessionDetails
                    ) else conferenceIntent(conference)
                )
            }
        }

        return NextSessionComplicationData(launchIntent = conferenceIntent(conference))
    }

    private fun sessionIntent(conference: String, sessionDetails: SessionDetails): PendingIntent? {
        val sessionDetailIntent = Intent(
            Intent.ACTION_VIEW,
            "confetti://confetti/session/${conference}/${sessionDetails.id}".toUri()
        )

        return PendingIntent.getActivity(
            this,
            0,
            sessionDetailIntent,
            FLAG_IMMUTABLE or FLAG_UPDATE_CURRENT
        )
    }

    private fun conferencesIntent(): PendingIntent? {
        val appIntent = Intent(
            Intent.ACTION_VIEW,
            "confetti://confetti/conferences".toUri()
        )

        return PendingIntent.getActivity(
            this,
            0,
            appIntent,
            FLAG_IMMUTABLE or FLAG_UPDATE_CURRENT
        )
    }

    private fun conferenceIntent(conference: String): PendingIntent? {
        val appIntent = Intent(
            Intent.ACTION_VIEW,
            "confetti://confetti/home/${conference}".toUri()
        )

        return PendingIntent.getActivity(
            this,
            0,
            appIntent,
            FLAG_IMMUTABLE or FLAG_UPDATE_CURRENT
        )
    }
}
