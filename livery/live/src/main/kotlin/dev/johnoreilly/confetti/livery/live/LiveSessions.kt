package dev.johnoreilly.confetti.livery.live

import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.watch
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.TokenProvider
import dev.johnoreilly.confetti.fragment.SessionDetails
import ee.schimke.livery.live.rows
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.JsonObject

/**
 * [LiveSessionsContract]'s dataset out of Apollo's normalized cache: whatever writes there (a query,
 * a refresh in the background, a bookmark's optimistic update and its answer) makes the next one.
 * Nothing here says what changed; `LiveData` finds that.
 */
class LiveSessions(
    private val repository: ConfettiRepository,
    private val conference: String,
    private val uid: String?,
    private val tokenProvider: TokenProvider?,
) {
    private val note = MutableStateFlow<String?>(null)

    @Volatile
    private var bookmarked: Set<String> = emptySet()

    val datasets: Flow<JsonObject> = combine(sessions(), bookmarks(), note, ::dataset).distinctUntilChanged()

    /** Adds or removes the bookmark of the session [id]: shown at once, and taken back if it is refused. */
    suspend fun toggleBookmark(id: String): Boolean {
        note.value = null
        val done = if (id in bookmarked) repository.removeBookmark(conference, uid, tokenProvider, id)
        else repository.addBookmark(conference, uid, tokenProvider, id)
        if (!done) note.value = "Your bookmark couldn't be saved"
        return done
    }

    private fun sessions(): Flow<List<SessionDetails>> =
        repository.sessionsQuery(conference, FetchPolicy.CacheFirst).watch()
            .mapNotNull { response -> response.data?.sessions?.nodes?.map { it.sessionDetails } }

    private fun bookmarks(): Flow<Set<String>> = flow {
        val initial = repository.bookmarks(conference, uid, tokenProvider, FetchPolicy.CacheFirst).first().data
        emit(initial)
        emitAll(repository.watchBookmarks(conference, uid, tokenProvider, initial).mapNotNull { it.data })
    }.map { it?.bookmarks?.sessionIds.orEmpty().toSet() }.onEach { bookmarked = it }

    private fun dataset(sessions: List<SessionDetails>, bookmarked: Set<String>, note: String?): JsonObject = with(LiveSessionsContract) {
        data(
            mapOf(
                title to "Sessions",
                this.note to note,
                this.sessions to this.sessions.rows(sessions.map { row(it, it.id in bookmarked) }),
            ),
        )
    }

    private fun row(session: SessionDetails, bookmarked: Boolean) = with(LiveSessionsContract.sessions) {
        SessionRow(
            id = session.id,
            title = field("title").fit(session.title),
            where = field("where").fit(listOfNotNull("${session.startsAt.time} – ${session.endsAt.time}", session.room?.name).joinToString(" · ")),
            speakers = field("speakers").fit(session.speakers.joinToString { it.sessionSpeakerDetails.name }),
            bookmarked = bookmarked,
        )
    }
}
