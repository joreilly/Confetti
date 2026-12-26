package dev.johnoreilly.confetti.wear.home

import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetConferenceDataQuery
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.utils.ClientQuery.toUiState
import dev.johnoreilly.confetti.utils.QueryResult
import dev.johnoreilly.confetti.wear.bookmarks.BookmarksUiState
import dev.johnoreilly.confetti.wear.bookmarks.BookmarksViewModel.Companion.toUiState
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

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
class HomeViewModel(
    @Assisted override val conference: String,
    @Assisted private val user: User?,
    @Assisted private val onSessionSelected: (String) -> Unit,
    @Assisted private val onDaySelected: (LocalDate) -> Unit,
    @Assisted private val onSettingsSelected: () -> Unit,
    @Assisted private val onBookmarksToggled: () -> Unit,
    val repository: ConfettiRepository,
) : ViewModel(), HomeComponent {

    override val canBookmark: Boolean = user != null

    override val uiState: StateFlow<QueryResult<HomeUiState>> =
        repository.conferenceHomeData(conference = conference, fetchPolicy = FetchPolicy.CacheFirst).toUiState {
            it.toUiState()
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), QueryResult.Loading)

    override val bookmarksUiState: StateFlow<QueryResult<BookmarksUiState>> =
        repository.bookmarkedSessionsQuery(
            conference,
            user?.uid,
            user,
            FetchPolicy.CacheFirst
        ).toUiState {
            it.toUiState()
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), QueryResult.Loading)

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
        viewModelScope.launch {
            repository.addBookmark(conference, user?.uid, user, sessionId)
        }
    }

    override fun removeBookmark(sessionId: String) {
        viewModelScope.launch {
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
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            conference: String,
            user: User?,
            onSessionSelected: (String) -> Unit,
            onDaySelected: (LocalDate) -> Unit,
            onSettingsSelected: () -> Unit,
            onBookmarksToggled: () -> Unit,
        ): HomeViewModel
    }
}
