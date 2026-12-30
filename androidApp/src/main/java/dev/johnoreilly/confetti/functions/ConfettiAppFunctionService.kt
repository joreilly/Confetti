package dev.johnoreilly.confetti.functions

import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionAppUnknownException
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionException
import androidx.appfunctions.AppFunctionPermissionRequiredException
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Operation
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.agent.rankByQuery
import dev.johnoreilly.confetti.agent.weighted
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetConferencesQuery
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.di.AndroidGraph
import dev.johnoreilly.confetti.di.graph
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.toJavaLocalDateTime
import java.time.LocalDateTime

/**
 * AppFunctions for the Confetti conference app. KSP generates the concrete
 * [ConfettiAppFunctionService] registered in the manifest.
 */
@RequiresApi(36)
@AppFunctionServiceEntryPoint(
    serviceName = "ConfettiAppFunctionService",
    appFunctionXmlFileName = "confetti_app_function_service",
)
abstract class BaseConfettiAppFunctionService : AppFunctionService() {
    private companion object {
        const val TAG = "ConfettiAppFunctions"
        // Small: the on-device agent's model has a short context, and the user wants a few picks.
        const val DEFAULT_RESULT_LIMIT = 5
        const val MAX_RESULT_LIMIT = 20
    }

    private val graph: AndroidGraph by lazy { graph<AndroidGraph>() }
    private val repository: ConfettiRepository get() = graph.repository
    private val appSettings: AppSettings get() = graph.appSettings
    private val authentication: Authentication get() = graph.authentication

    /**
     * Bookmarks a session for the user. Requires the user to be signed in to Confetti.
     *
     * @param sessionId ID of the session to bookmark, as returned in [SessionResponse.id].
     * @param conferenceId ID of the conference the session is in, as returned in
     *   [ConferenceResponse.id]. Defaults to the conference selected in the app.
     * @return true if the bookmark was saved.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun addBookmark(sessionId: String, conferenceId: String? = null): Boolean =
        logged("addBookmark", "sessionId" to sessionId, "conferenceId" to conferenceId) {
            val conference = resolveConference(conferenceId)
            val user = requireSignedInUser()
            repository.addBookmark(conference.id, user.uid, user, sessionId)
        }

    /**
     * Removes the user's bookmark from a session. Requires the user to be signed in to Confetti.
     *
     * @param sessionId ID of the session to un-bookmark, as returned in [SessionResponse.id].
     * @param conferenceId ID of the conference the session is in, as returned in
     *   [ConferenceResponse.id]. Defaults to the conference selected in the app.
     * @return true if the bookmark was removed.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun removeBookmark(sessionId: String, conferenceId: String? = null): Boolean =
        logged("removeBookmark", "sessionId" to sessionId, "conferenceId" to conferenceId) {
            val conference = resolveConference(conferenceId)
            val user = requireSignedInUser()
            repository.removeBookmark(conference.id, user.uid, user, sessionId)
        }

    /**
     * Lists every session in a conference.
     *
     * @param conferenceId ID of the conference, as returned in [ConferenceResponse.id].
     *   Defaults to the conference selected in the app.
     * @return All sessions with their ID, title, description, times, room, speakers and tags.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun listSessions(conferenceId: String? = null): List<SessionResponse> =
        logged("listSessions", "conferenceId" to conferenceId) {
            val conference = resolveConference(conferenceId)
            val user = authentication.currentUser.value
            val data = repository.sessions(conference.id, user?.uid, user, conference.fetchPolicy)
                .requireData("sessions")
            val timeZone = data.config.timezone
            data.sessions.nodes.map { it.sessionDetails.toResponse(timeZone) }
        }

    /**
     * Lists the sessions the user has bookmarked in a conference. Requires the user to be
     * signed in to Confetti.
     *
     * @param conferenceId ID of the conference, as returned in [ConferenceResponse.id].
     *   Defaults to the conference selected in the app.
     * @return The bookmarked sessions, in the same form as [listSessions].
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun listBookmarks(conferenceId: String? = null): List<SessionResponse> =
        logged("listBookmarks", "conferenceId" to conferenceId) {
            val conference = resolveConference(conferenceId)
            val user = requireSignedInUser()
            // Network first: bookmarks may have just been changed by addBookmark/removeBookmark
            // or on another device, so a cached list could be stale.
            val data = repository.bookmarkedSessionsQuery(conference.id, user.uid, user, FetchPolicy.NetworkFirst)
                .execute()
                .requireData("bookmarks")
            val timeZone = data.config.timezone
            data.bookmarkConnection?.nodes?.map { it.sessionDetails.toResponse(timeZone) } ?: emptyList()
        }

    /**
     * Lists the speakers of a conference.
     *
     * @param conferenceId ID of the conference, as returned in [ConferenceResponse.id].
     *   Defaults to the conference selected in the app.
     * @return All speakers with their ID, name, company, bio, photo, links and the sessions they present.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun listSpeakers(conferenceId: String? = null): List<SpeakerProfileResponse> =
        logged("listSpeakers", "conferenceId" to conferenceId) {
            speakerDetails(resolveConference(conferenceId)).map { it.toProfileResponse() }
        }

    /**
     * Searches a conference's sessions by keywords, best matches first. Prefer this to
     * [listSessions] when looking for sessions on a topic, by a speaker or on a day.
     *
     * @param query Keywords to look for in session titles, tags, speaker names and descriptions,
     *   for example "Compose testing". Use an empty string to list sessions in time order.
     * @param conferenceId ID of the conference, as returned in [ConferenceResponse.id].
     *   Defaults to the conference selected in the app.
     * @param day Only sessions on this date, as an ISO-8601 date from [ConferenceResponse.days]
     *   (for example "2026-12-10"). Defaults to every day.
     * @param limit Maximum number of sessions to return, from 1 to 20. Defaults to 5.
     * @return The matching sessions, without their descriptions: use [getSession] for one's details.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun searchSessions(
        query: String,
        conferenceId: String? = null,
        day: String? = null,
        limit: Int? = null,
    ): List<SessionSummaryResponse> =
        logged("searchSessions", "conferenceId" to conferenceId, "day" to day, "limit" to limit?.toString()) {
            val sessions = sessionDetails(resolveConference(conferenceId))
                .filter { day.isNullOrBlank() || it.startsAt.date.toString() == day.trim() }
            sessions
                .rankByQuery(query) { session ->
                    listOf(
                        session.title weighted 3,
                        session.tags.joinToString(" ") weighted 3,
                        session.speakers.joinToString(" ") { it.sessionSpeakerDetails.name } weighted 3,
                        session.sessionDescription weighted 1,
                    )
                }
                .take(limit.toResultLimit())
                .map { it.toSummaryResponse() }
        }

    /**
     * Gets the full details of one session, including its description.
     *
     * @param sessionId ID of the session, as returned in [SessionSummaryResponse.id].
     * @param conferenceId ID of the conference the session is in, as returned in
     *   [ConferenceResponse.id]. Defaults to the conference selected in the app.
     * @return The session.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getSession(sessionId: String, conferenceId: String? = null): SessionResponse =
        logged("getSession", "sessionId" to sessionId, "conferenceId" to conferenceId) {
            val conference = resolveConference(conferenceId)
            val user = authentication.currentUser.value
            val data = repository.sessions(conference.id, user?.uid, user, conference.fetchPolicy)
                .requireData("sessions")
            val session = data.sessions.nodes.firstOrNull { it.sessionDetails.id == sessionId }
                ?: throw AppFunctionElementNotFoundException(
                    "No session with ID '$sessionId'. Use searchSessions to find session IDs."
                )
            session.sessionDetails.toResponse(data.config.timezone)
        }

    /**
     * Searches a conference's speakers by keywords, best matches first. Prefer this to
     * [listSpeakers] when looking for a speaker by name, company or topic.
     *
     * @param query Keywords to look for in speaker names, companies, taglines and bios, for
     *   example "Google" or "Kotlin".
     * @param conferenceId ID of the conference, as returned in [ConferenceResponse.id].
     *   Defaults to the conference selected in the app.
     * @param limit Maximum number of speakers to return, from 1 to 20. Defaults to 5.
     * @return The matching speakers, with the titles of their sessions but without their bios:
     *   use [getSpeaker] for one's details.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun searchSpeakers(
        query: String,
        conferenceId: String? = null,
        limit: Int? = null,
    ): List<SpeakerSummaryResponse> =
        logged("searchSpeakers", "conferenceId" to conferenceId, "limit" to limit?.toString()) {
            speakerDetails(resolveConference(conferenceId))
                .rankByQuery(query) { speaker ->
                    listOf(
                        speaker.name weighted 3,
                        speaker.company weighted 2,
                        speaker.tagline weighted 1,
                        speaker.bio weighted 1,
                    )
                }
                .take(limit.toResultLimit())
                .map { speaker ->
                    SpeakerSummaryResponse(
                        id = speaker.id,
                        name = speaker.name,
                        company = speaker.company,
                        tagline = speaker.tagline,
                        sessions = speaker.sessions.map { SessionTitleResponse(id = it.id, title = it.title) },
                    )
                }
        }

    /**
     * Gets the full profile of one speaker, including their bio and links.
     *
     * @param speakerId ID of the speaker, as returned in [SpeakerSummaryResponse.id].
     * @param conferenceId ID of the conference, as returned in [ConferenceResponse.id].
     *   Defaults to the conference selected in the app.
     * @return The speaker.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getSpeaker(speakerId: String, conferenceId: String? = null): SpeakerProfileResponse =
        logged("getSpeaker", "speakerId" to speakerId, "conferenceId" to conferenceId) {
            speakerDetails(resolveConference(conferenceId))
                .firstOrNull { it.id == speakerId }
                ?.toProfileResponse()
                ?: throw AppFunctionElementNotFoundException(
                    "No speaker with ID '$speakerId'. Use searchSpeakers to find speaker IDs."
                )
        }

    /**
     * Gets the venue of a conference.
     *
     * @param conferenceId ID of the conference, as returned in [ConferenceResponse.id].
     *   Defaults to the conference selected in the app.
     * @return The conference's venues (usually one), with address and coordinates where known.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getVenue(conferenceId: String? = null): List<VenueResponse> =
        logged("getVenue", "conferenceId" to conferenceId) {
            val conference = resolveConference(conferenceId)
            repository.conferenceVenue(conference.id, conference.fetchPolicy)
                .requireData("the venue")
                .venues.map {
                VenueResponse(
                    name = it.name,
                    address = it.address,
                    description = it.description.ifBlank { null },
                    latitude = it.latitude,
                    longitude = it.longitude,
                )
            }
        }

    /**
     * Gets the ID of the conference currently selected in the app.
     *
     * @return The conference ID.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getConference(): String = logged("getConference") {
        requireSelectedConference()
    }

    /**
     * Lists every conference available in Confetti.
     *
     * @return All conferences with their ID, name, days and time zone.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun listConferences(): List<ConferenceResponse> = logged("listConferences") {
        conferences().map { it.toResponse() }
    }

    /**
     * Runs an AppFunction's [block] on the IO dispatcher, logging the call, its outcome and how
     * long it took under the [TAG] tag, so invocations by an agent can be confirmed in a release
     * build with `adb logcat -s ConfettiAppFunctions`. Only IDs are logged, never user content.
     */
    private suspend fun <T> logged(
        function: String,
        vararg args: Pair<String, String?>,
        block: suspend () -> T,
    ): T {
        val call = "$function(${args.joinToString { (name, value) -> "$name=$value" }})"
        Log.i(TAG, "$call called")
        val start = SystemClock.elapsedRealtime()
        fun elapsed() = SystemClock.elapsedRealtime() - start
        return try {
            withContext(Dispatchers.IO) { block() }.also { result ->
                val summary = when (result) {
                    is Collection<*> -> "${result.size} items"
                    is String, is Boolean -> result.toString()
                    // A whole session or speaker: its type is enough, not its text.
                    else -> result?.let { it::class.simpleName }
                }
                Log.i(TAG, "$call returned $summary in ${elapsed()}ms")
            }
        } catch (e: CancellationException) {
            Log.i(TAG, "$call cancelled after ${elapsed()}ms")
            throw e
        } catch (e: AppFunctionException) {
            // An error this service raised for the agent (not found, not signed in, couldn't
            // load): the message says it all, and a minified stack trace adds only noise.
            Log.w(TAG, "$call failed after ${elapsed()}ms: ${e.errorMessage}")
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$call failed unexpectedly after ${elapsed()}ms", e)
            throw e
        }
    }

    /**
     * A conference to read from, without changing the one selected in the app. The app only
     * refreshes the selected conference in the background, so other conferences are fetched
     * from the network first (falling back to their cache) rather than served from what may
     * be an old cached snapshot.
     */
    private class TargetConference(val id: String, val fetchPolicy: FetchPolicy)

    private suspend fun resolveConference(conferenceId: String?): TargetConference {
        val selected = appSettings.getConference()
        if (conferenceId.isNullOrBlank() || conferenceId == selected) {
            return TargetConference(requireSelectedConference(), FetchPolicy.CacheFirst)
        }
        if (conferences().none { it.id == conferenceId }) {
            throw AppFunctionElementNotFoundException(
                "No conference with ID '$conferenceId'. Use listConferences to find valid IDs."
            )
        }
        return TargetConference(conferenceId, FetchPolicy.NetworkFirst)
    }

    private suspend fun sessionDetails(conference: TargetConference): List<SessionDetails> {
        val user = authentication.currentUser.value
        return repository.sessions(conference.id, user?.uid, user, conference.fetchPolicy)
            .requireData("sessions")
            .sessions.nodes.map { it.sessionDetails }
    }

    private suspend fun speakerDetails(conference: TargetConference): List<SpeakerDetails> =
        repository.conferenceData(conference.id, conference.fetchPolicy)
            .requireData("speakers")
            .speakers.nodes.map { it.speakerDetails }

    private fun Int?.toResultLimit(): Int = (this ?: DEFAULT_RESULT_LIMIT).coerceIn(1, MAX_RESULT_LIMIT)

    private suspend fun conferences(): List<GetConferencesQuery.Conference> =
        repository.conferences(FetchPolicy.CacheFirst).requireData("the conference list").conferences

    /**
     * The response's data, or an error the agent can relay when it couldn't be loaded (no
     * network, or the Confetti server failing). Returning an empty list instead would tell the
     * agent the conference has no sessions or speakers.
     */
    private fun <D : Operation.Data> ApolloResponse<D>.requireData(what: String): D =
        data ?: run {
            exception?.let { Log.w(TAG, "Loading $what failed", it) }
            throw AppFunctionAppUnknownException(
                "Couldn't load $what from the Confetti server. Check the connection and try again."
            )
        }

    private suspend fun requireSelectedConference(): String =
        appSettings.getConference().ifEmpty {
            throw AppFunctionElementNotFoundException(
                "No conference is selected in Confetti. Pass a conferenceId from listConferences."
            )
        }

    // Bookmarks are stored per signed-in user; like the app UI, refuse rather than report a
    // bookmark that was never saved.
    private fun requireSignedInUser(): User =
        authentication.currentUser.value ?: throw AppFunctionPermissionRequiredException(
            "Bookmarks need a Confetti account. Open Confetti and sign in first."
        )

    private fun SessionDetails.toResponse(timeZone: String?) = SessionResponse(
        id = id,
        title = title,
        description = sessionDescription,
        startsAt = startsAt.toJavaLocalDateTime(),
        endsAt = endsAt.toJavaLocalDateTime(),
        timeZone = timeZone,
        type = type,
        room = room?.name,
        speakers = speakers.map {
            SpeakerResponse(
                id = it.sessionSpeakerDetails.id,
                name = it.sessionSpeakerDetails.name,
                company = it.sessionSpeakerDetails.company,
                tagline = it.sessionSpeakerDetails.tagline,
            )
        },
        tags = tags,
        language = language,
        recordingUrl = recordingUrl,
    )

    private fun SessionDetails.toSummaryResponse() = SessionSummaryResponse(
        id = id,
        title = title,
        startsAt = startsAt.toJavaLocalDateTime(),
        endsAt = endsAt.toJavaLocalDateTime(),
        room = room?.name,
        speakers = speakers.map {
            SpeakerNameResponse(id = it.sessionSpeakerDetails.id, name = it.sessionSpeakerDetails.name)
        },
        tags = tags,
    )

    private fun SpeakerDetails.toProfileResponse() = SpeakerProfileResponse(
        id = id,
        name = name,
        company = company,
        tagline = tagline,
        city = city,
        bio = bio,
        photoUrl = photoUrl,
        sessionIds = sessions.map { it.id },
        links = socials.map { LinkResponse(name = it.name, url = it.url) },
    )

    private fun GetConferencesQuery.Conference.toResponse() = ConferenceResponse(
        id = id,
        name = name,
        days = days.map { it.toString() },
        timeZone = timezone,
    )
}

/** A session (talk or workshop) in a conference. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SessionResponse(
    /** Unique ID of the session, used to add or remove a bookmark. */
    val id: String,
    /** Title of the session. */
    val title: String,
    /** Abstract describing the session content, if provided. */
    val description: String?,
    /** Start time, local to the conference: interpret it in [timeZone]. */
    val startsAt: LocalDateTime,
    /** End time, local to the conference: interpret it in [timeZone]. */
    val endsAt: LocalDateTime,
    /** IANA time zone of the conference (for example "Europe/London"), if known. */
    val timeZone: String?,
    /** Kind of session, for example "talk", "workshop" or "keynote". */
    val type: String,
    /** Name of the room the session is in, if known. */
    val room: String?,
    /** People presenting the session. */
    val speakers: List<SpeakerResponse>,
    /** Topic tags, for example "Kotlin" or "AI/ML". */
    val tags: List<String>,
    /** Language the session is given in, if specified. */
    val language: String?,
    /** Link to a recording of the session, once one is published. */
    val recordingUrl: String?,
)

/** A session found by a search, without its description. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SessionSummaryResponse(
    /** Unique ID of the session, passed to getSession or used to add or remove a bookmark. */
    val id: String,
    /** Title of the session. */
    val title: String,
    /** Start time, local to the conference. */
    val startsAt: LocalDateTime,
    /** End time, local to the conference. */
    val endsAt: LocalDateTime,
    /** Name of the room the session is in, if known. */
    val room: String?,
    /** The people presenting the session. */
    val speakers: List<SpeakerNameResponse>,
    /** Topic tags, for example "Kotlin" or "AI/ML". */
    val tags: List<String>,
)

/** A speaker found by a search, without their bio. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SpeakerSummaryResponse(
    /** Unique ID of the speaker, passed to getSpeaker. */
    val id: String,
    /** Full name of the speaker. */
    val name: String,
    /** Company or organisation the speaker works for, if known. */
    val company: String?,
    /** Short description of the speaker, if provided. */
    val tagline: String?,
    /** The sessions the speaker presents. */
    val sessions: List<SessionTitleResponse>,
)

/** A speaker's ID and name. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SpeakerNameResponse(
    /** Unique ID of the speaker, passed to getSpeaker. */
    val id: String,
    /** Full name of the speaker. */
    val name: String,
)

/** A session's ID and title. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SessionTitleResponse(
    /** Unique ID of the session, passed to getSession. */
    val id: String,
    /** Title of the session. */
    val title: String,
)

/** A person presenting a session. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SpeakerResponse(
    /** Unique ID of the speaker, matching [SpeakerProfileResponse.id]. */
    val id: String,
    /** Full name of the speaker. */
    val name: String,
    /** Company or organisation the speaker works for, if known. */
    val company: String?,
    /** Short description of the speaker, if provided. */
    val tagline: String?,
)

/** A conference venue. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class VenueResponse(
    /** Name of the venue. */
    val name: String,
    /** Street address of the venue, if known. */
    val address: String?,
    /** Description of the venue, if provided. */
    val description: String?,
    /** Latitude of the venue, if known. */
    val latitude: Double?,
    /** Longitude of the venue, if known. */
    val longitude: Double?,
)

/** A conference available in Confetti. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class ConferenceResponse(
    /** Unique ID of the conference, passed as conferenceId to the other functions. */
    val id: String,
    /** Name of the conference. */
    val name: String,
    /** Dates the conference runs on, as ISO-8601 dates (for example "2026-12-10"). */
    val days: List<String>,
    /** IANA time zone of the conference (for example "Europe/London"). */
    val timeZone: String,
)

/** A conference speaker. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SpeakerProfileResponse(
    /** Unique ID of the speaker. */
    val id: String,
    /** Full name of the speaker. */
    val name: String,
    /** Company or organisation the speaker works for, if known. */
    val company: String?,
    /** Short description of the speaker, if provided. */
    val tagline: String?,
    /** City the speaker is based in, if known. */
    val city: String?,
    /** Biography of the speaker, if provided. */
    val bio: String?,
    /** URL of the speaker's photo, if provided. */
    val photoUrl: String?,
    /** IDs of the sessions the speaker presents, matching [SessionResponse.id]. */
    val sessionIds: List<String>,
    /** The speaker's social and web links. */
    val links: List<LinkResponse>,
)

/** A named web link. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class LinkResponse(
    /** Name of the link, for example "Bluesky" or "GitHub". */
    val name: String,
    /** URL of the link. */
    val url: String,
)
