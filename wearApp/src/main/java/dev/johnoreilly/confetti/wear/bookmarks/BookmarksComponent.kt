package dev.johnoreilly.confetti.wear.bookmarks

import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetBookmarkedSessionsQuery
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.toTimeZone
import dev.johnoreilly.confetti.utils.ClientQuery.toUiState
import dev.johnoreilly.confetti.utils.QueryResult
import dev.johnoreilly.confetti.utils.nowAtTimeZone
import dev.johnoreilly.confetti.wear.widget.SurfaceUpdater
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.LocalDateTime
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

interface BookmarksComponent {
    val uiState: StateFlow<QueryResult<BookmarksUiState>>

    fun onSessionClicked(session: String)
}

class BookmarksViewModel(
    conference: String,
    user: User?,
    private val onSessionSelected: (String) -> Unit,
) : ViewModel(), BookmarksComponent, KoinComponent {

    val repository: ConfettiRepository by inject()
    private val surfaceUpdater: SurfaceUpdater by inject()

    override val uiState: StateFlow<QueryResult<BookmarksUiState>> =
        repository.bookmarkedSessionsQuery(conference, user?.uid, user, FetchPolicy.NetworkFirst)
            .toUiState {
                it.toUiState()
            }.onEach {
                if (it is QueryResult.Success && it.cacheInfo?.isCacheHit != true) {
                    surfaceUpdater.updateAll()
                }
            }.stateIn(viewModelScope, SharingStarted.Lazily, QueryResult.Loading)


    override fun onSessionClicked(session: String) {
        onSessionSelected(session)
    }

    companion object {
        fun GetBookmarkedSessionsQuery.Data.toUiState(): BookmarksUiState {
            val allSessions =
                this.bookmarkConnection?.nodes
                    ?.map { it.sessionDetails }
                    ?.sortedBy { it.startsAt }
                    .orEmpty()

            val timeZone = this.config.timezone.toTimeZone()

            val now = LocalDateTime.nowAtTimeZone(timeZone)

            val (upcoming, past) = allSessions.partition {
                it.endsAt > now
            }

            return BookmarksUiState(this.config.id, upcoming, past, now)
        }
    }
}
