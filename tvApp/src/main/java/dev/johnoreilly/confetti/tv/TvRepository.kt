package dev.johnoreilly.confetti.tv

import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import kotlinx.datetime.LocalDate

data class TvConference(val id: String, val name: String, val days: List<LocalDate>)

data class TvConferenceData(
    val name: String,
    val timezone: String,
    val rooms: List<String>,
    val sessions: List<TvSession>,
)

/** Thin layer over [ConfettiRepository] mapping its GraphQL models to the TV's. */
class TvRepository(private val repository: ConfettiRepository) {

    suspend fun conferences(): List<TvConference> {
        val response = repository.conferences(FetchPolicy.NetworkFirst)
        val conferences = response.data?.conferences ?: throw response.failure()
        return conferences
            .map { TvConference(it.id, it.name, it.days) }
            .sortedByDescending { it.days.firstOrNull() }
    }

    /**
     * The conference's sessions and rooms. [fetchPolicy] defaults to network-first so a display
     * picks up schedule changes, falling back to the cache when the venue Wi-Fi drops.
     */
    suspend fun conferenceData(
        conferenceId: String,
        fetchPolicy: FetchPolicy = FetchPolicy.NetworkFirst,
    ): TvConferenceData {
        val response = repository.conferenceData(conferenceId, fetchPolicy)
        val data = response.data ?: throw response.failure()
        return TvConferenceData(
            name = data.config.name,
            timezone = data.config.timezone,
            rooms = data.rooms.map { it.roomDetails.name },
            sessions = data.sessions.nodes.map { node ->
                val session = node.sessionDetails
                TvSession(
                    id = session.id,
                    title = session.title,
                    startsAt = session.startsAt,
                    endsAt = session.endsAt,
                    room = session.room?.name,
                    speakers = session.speakers.map {
                        val speaker = it.sessionSpeakerDetails
                        TvSpeaker(speaker.name, speaker.photoUrlThumbnail ?: speaker.photoUrl)
                    },
                )
            },
        )
    }

    private fun com.apollographql.apollo.api.ApolloResponse<*>.failure() =
        exception ?: IllegalStateException(errors?.joinToString { it.message } ?: "No data")
}
