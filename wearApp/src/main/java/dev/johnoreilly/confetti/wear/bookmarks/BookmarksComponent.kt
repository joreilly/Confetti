package dev.johnoreilly.confetti.wear.bookmarks

import com.apollographql.cache.normalized.FetchPolicy
import com.arkivanov.decompose.ComponentContext
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetBookmarkedSessionsQuery
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.coroutineScope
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
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

interface BookmarksComponent {
    val uiState: StateFlow<QueryResult<BookmarksUiState>>

    fun onSessionClicked(session: String)
}

@AssistedInject
class DefaultBookmarksComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted conference: String,
    @Assisted user: User?,
    @Assisted private val onSessionSelected: (String) -> Unit,
    val repository: ConfettiRepository,
    private val surfaceUpdater: SurfaceUpdater,
) : BookmarksComponent, ComponentContext by componentContext {
    private val coroutineScope = coroutineScope()


    override val uiState: StateFlow<QueryResult<BookmarksUiState>> =
        repository.bookmarkedSessionsQuery(conference, user?.uid, user, FetchPolicy.NetworkFirst)
            .toUiState {
                it.toUiState()
            }.onEach {
                if (it is QueryResult.Success && it.cacheInfo?.isCacheHit != true) {
                    surfaceUpdater.updateAll()
                }
            }.stateIn(coroutineScope, SharingStarted.Lazily, QueryResult.Loading)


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

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            conference: String,
            user: User?,
            onSessionSelected: (String) -> Unit,
        ): DefaultBookmarksComponent
    }
}
