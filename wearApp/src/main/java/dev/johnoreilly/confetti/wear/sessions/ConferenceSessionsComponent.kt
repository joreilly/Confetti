package dev.johnoreilly.confetti.wear.sessions

import dev.zacsweers.metro.AppScope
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
import dev.johnoreilly.confetti.presentation.SessionsSimpleComponent
import dev.johnoreilly.confetti.presentation.SessionsUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Duration.Companion.seconds

interface ConferenceSessionsComponent {
    val uiState: StateFlow<SessionsUiState>

    fun onSessionClicked(session: String)

    /** Bookmarks are saved to the signed-in account; without one there is nothing to save to. */
    val canBookmark: Boolean get() = true

    fun addBookmark(sessionId: String)
    fun removeBookmark(sessionId: String)
    fun refresh() {}
}

@AssistedInject
class ConferenceSessionsViewModel(
    @Assisted private val conference: String,
    @Assisted date: LocalDate,
    @Assisted private val user: User?,
    @Assisted private val onSessionSelected: (String) -> Unit,
    val repository: ConfettiRepository,
    sessionsFactory: SessionsSimpleComponent.Factory,
) : ViewModel(), ConferenceSessionsComponent {

    private val simpleComponent =
        sessionsFactory.create(
            coroutineScope = viewModelScope,
            conference = conference,
            user = user,
            date = date
        )

    override val canBookmark: Boolean = user != null

    override val uiState: StateFlow<SessionsUiState> = simpleComponent.uiState

    override fun onSessionClicked(session: String) {
        onSessionSelected(session)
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

    override fun refresh() {
        simpleComponent.refresh(forceRefresh = true)
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            conference: String,
            date: LocalDate,
            user: User?,
            onSessionSelected: (String) -> Unit,
        ): ConferenceSessionsViewModel
    }
}
