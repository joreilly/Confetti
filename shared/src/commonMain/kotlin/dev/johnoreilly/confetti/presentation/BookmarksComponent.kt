package dev.johnoreilly.confetti.presentation

import dev.johnoreilly.confetti.di.AppUiScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.utils.DateService
import dev.johnoreilly.confetti.utils.createCurrentLocalDateTimeFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime

interface BookmarksComponent {

    val conference: String
    val isLoggedIn: Boolean
    val loading: Flow<Boolean>
    val bookmarks: Flow<Set<String>>
    val pastSessions: Flow<Map<LocalDateTime, List<SessionDetails>>>
    val upcomingSessions: Flow<Map<LocalDateTime, List<SessionDetails>>>

    fun addBookmark(sessionId: String)
    fun removeBookmark(sessionId: String)
    fun onSessionClicked(id: String)
    fun onSpeakerClicked(id: String)
    fun onSignInClicked()
}

@AssistedInject
class BookmarksViewModel(
    @Assisted override val conference: String,
    @Assisted private val user: User?,
    @Assisted private val onSessionSelected: (id: String) -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    @Assisted private val onSpeakerSelected: (id: String) -> Unit,
    private val repository: ConfettiRepository,
    private val dateService: DateService,
    sessionsFactory: SessionsSimpleComponent.Factory,
) : ViewModel(), BookmarksComponent {

    private val sessionsComponent =
        sessionsFactory.create(
            coroutineScope = viewModelScope,
            conference = conference,
            user = user,
        )

    override val isLoggedIn: Boolean = user != null

    override val loading: Flow<Boolean> = sessionsComponent
        .uiState
        .map { state -> state is SessionsUiState.Loading }

    private val loadedSessions = sessionsComponent
        .uiState
        .filterIsInstance<SessionsUiState.Success>()

    override val bookmarks: Flow<Set<String>> = loadedSessions
        .map { state -> state.bookmarks }

    private val sessions = loadedSessions
        .map { state ->
            state
                .sessionsByStartTimeList
                .flatMap { sessions -> sessions.values }
                .flatten()
        }
        .combine(bookmarks) { sessions, bookmarks ->
            sessions.filter { session -> session.id in bookmarks }
        }

    private val currentDateTimeFlow = dateService
        .createCurrentLocalDateTimeFlow()

    override val pastSessions: Flow<Map<LocalDateTime, List<SessionDetails>>> = sessions
        .combine(currentDateTimeFlow) { sessions, now ->
            sessions.filter { session ->
                session.endsAt < now
            }.groupBy { it.startsAt }
        }

    override val upcomingSessions: Flow<Map<LocalDateTime, List<SessionDetails>>> = sessions
        .combine(currentDateTimeFlow) { sessions, now ->
            sessions.filter { session ->
                session.endsAt >= now
            }.groupBy { it.startsAt }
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

    override fun onSessionClicked(id: String) {
        onSessionSelected(id)
    }

    override fun onSpeakerClicked(id: String) {
        onSpeakerSelected(id)
    }

    override fun onSignInClicked() {
        onSignIn()
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppUiScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            conference: String,
            user: User?,
            onSessionSelected: (id: String) -> Unit,
            onSignIn: () -> Unit,
            onSpeakerSelected: (id: String) -> Unit = {},
        ): BookmarksViewModel
    }
}
