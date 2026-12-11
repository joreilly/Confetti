package dev.johnoreilly.confetti.wear.widget

import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetConferenceDataQuery
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.toTimeZone
import dev.johnoreilly.confetti.wear.settings.PhoneSettingsSync
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * What the watch knows about the selected conference, read from Apollo's cache only: widgets and
 * complications draw from what's on the watch and never wait on the network. The refresh worker
 * keeps the cache warm.
 */
data class ConferenceSnapshot(
    val id: String,
    val name: String,
    val days: List<LocalDate>,
    val themeColor: String?,
    val timeZone: TimeZone,
    val now: LocalDateTime,
    val slots: TimeSlots,
    val venue: Venue?,
    val bookmarks: Set<String>,
) {
    val today: LocalDate get() = now.date
    val phase: ConferencePhase? get() = ConferencePhase.of(days, today)

    /** [time], a wall-clock time at the conference, as seconds since the epoch. */
    fun epochSecond(time: LocalDateTime): Long = time.toInstant(timeZone).epochSeconds

    /** The selected sessions, bookmarked first. */
    fun bookmarkedFirst(slot: TimeSlot) = slot.sessions.sortedByDescending { it.id in bookmarks }

    data class Venue(
        val name: String,
        val address: String?,
        val latitude: Double?,
        val longitude: Double?,
    ) {
        val hasLocation: Boolean get() = latitude != null && longitude != null
    }
}

/** Why there's no [ConferenceSnapshot]: the widget says so rather than drawing nothing. */
enum class NoSnapshot(val message: String) {
    NoConference("Choose a conference in Confetti"),
    NotCached("Open Confetti to load the schedule"),
}

/** Where widgets and complications get the conference (the watch's cache; a test's fixture). */
fun interface ConferenceSnapshotSource {
    /** The snapshot, or why there is none. */
    suspend fun load(): Result

    sealed interface Result {
        data class Ready(val snapshot: ConferenceSnapshot) : Result
        data class Missing(val reason: NoSnapshot) : Result
    }
}

class CachedConferenceSnapshotSource(
    private val repository: ConfettiRepository,
    private val settings: PhoneSettingsSync,
    private val authentication: Authentication,
    private val clock: Clock = Clock.System,
) : ConferenceSnapshotSource {

    override suspend fun load(): ConferenceSnapshotSource.Result {
        val conference = settings.conferenceFlow.first().conference
        if (conference.isBlank()) return ConferenceSnapshotSource.Result.Missing(NoSnapshot.NoConference)

        val data = runCatching { repository.conferenceData(conference, FetchPolicy.CacheOnly).data }.getOrNull()
            ?: return ConferenceSnapshotSource.Result.Missing(NoSnapshot.NotCached)

        val user = authentication.currentUser.value
        val bookmarks = if (user != null) {
            runCatching {
                repository.bookmarkedSessionsQuery(conference, user.uid, user, FetchPolicy.CacheOnly)
                    .execute().data?.bookmarkConnection?.nodes?.map { it.sessionDetails.id }
            }.getOrNull().orEmpty().toSet()
        } else {
            emptySet()
        }

        return ConferenceSnapshotSource.Result.Ready(data.toSnapshot(conference, bookmarks, clock))
    }
}

internal fun GetConferenceDataQuery.Data.toSnapshot(
    conference: String,
    bookmarks: Set<String>,
    clock: Clock = Clock.System,
): ConferenceSnapshot {
    val timeZone = config.timezone.toTimeZone()
    val now = clock.now().toLocalDateTime(timeZone)
    return ConferenceSnapshot(
        id = conference,
        name = config.name,
        days = config.days,
        themeColor = config.themeColor,
        timeZone = timeZone,
        now = now,
        slots = TimeSlots.of(sessions.nodes.map { it.sessionDetails }),
        venue = venues.firstOrNull()?.let {
            ConferenceSnapshot.Venue(it.name, it.address, it.latitude, it.longitude)
        },
        bookmarks = bookmarks,
    )
}
