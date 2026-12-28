package dev.johnoreilly.confetti.wear.home

import com.apollographql.cache.normalized.FetchPolicy
import com.arkivanov.decompose.ComponentContext
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetConferenceDataQuery
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.coroutineScope
import dev.johnoreilly.confetti.utils.ClientQuery.toUiState
import dev.johnoreilly.confetti.utils.QueryResult
import dev.johnoreilly.confetti.wear.bookmarks.BookmarksUiState
import dev.johnoreilly.confetti.wear.bookmarks.DefaultBookmarksComponent.Companion.toUiState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

interface HomeComponent {
    /** The conference whose home this is. */
    val conference: String

    val uiState: StateFlow<QueryResult<HomeUiState>>

    val bookmarksUiState: StateFlow<QueryResult<BookmarksUiState>>

    /** Bookmarks are saved to the signed-in account; without one there is nothing to save to. */
    val canBookmark: Boolean

    fun onSessionClicked(session: String)
    fun onDayClicked(it: LocalDate)
    fun onSettingsClicked()
    fun onBookmarksClick()
    fun addBookmark(sessionId: String)
    fun removeBookmark(sessionId: String)
}

@AssistedInject
class DefaultHomeComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted override val conference: String,
    @Assisted private val user: User?,
    @Assisted private val onSessionSelected: (String) -> Unit,
    @Assisted private val onDaySelected: (LocalDate) -> Unit,
    @Assisted private val onSettingsSelected: () -> Unit,
    @Assisted private val onBookmarksToggled: () -> Unit,
    val repository: ConfettiRepository,
) : HomeComponent, ComponentContext by componentContext {
    private val coroutineScope = coroutineScope()


    override val canBookmark: Boolean = user != null

    override val uiState: StateFlow<QueryResult<HomeUiState>> =
        repository.conferenceHomeData(conference = conference, fetchPolicy = FetchPolicy.CacheFirst).toUiState {
            it.toUiState()
        }
            .stateIn(coroutineScope, SharingStarted.WhileSubscribed(), QueryResult.Loading)

    override val bookmarksUiState: StateFlow<QueryResult<BookmarksUiState>> =
        repository.bookmarkedSessionsQuery(
            conference,
            user?.uid,
            user,
            FetchPolicy.CacheFirst
        ).toUiState {
            it.toUiState()
        }
            .stateIn(coroutineScope, SharingStarted.WhileSubscribed(), QueryResult.Loading)

    override fun onSessionClicked(session: String) {
        onSessionSelected(session)
    }

    override fun onDayClicked(it: LocalDate) {
        onDaySelected(it)
    }

    override fun onSettingsClicked() {
        onSettingsSelected()
    }

    override fun onBookmarksClick() {
        onBookmarksToggled()
    }

    override fun addBookmark(sessionId: String) {
        coroutineScope.launch {
            repository.addBookmark(conference, user?.uid, user, sessionId)
        }
    }

    override fun removeBookmark(sessionId: String) {
        coroutineScope.launch {
            repository.removeBookmark(conference, user?.uid, user, sessionId)
        }
    }

    companion object {
        fun GetConferenceDataQuery.Data.toUiState() = HomeUiState(
            config.id,
            config.name,
            config.days,
        )
    }

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            conference: String,
            user: User?,
            onSessionSelected: (String) -> Unit,
            onDaySelected: (LocalDate) -> Unit,
            onSettingsSelected: () -> Unit,
            onBookmarksToggled: () -> Unit,
        ): DefaultHomeComponent
    }
}
