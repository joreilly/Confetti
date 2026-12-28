package dev.johnoreilly.confetti.wear.sessions

import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.SessionsSimpleComponent
import dev.johnoreilly.confetti.decompose.SessionsUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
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

class ConferenceSessionsViewModel(
    private val conference: String,
    date: LocalDate,
    private val user: User?,
    private val onSessionSelected: (String) -> Unit,
) : ViewModel(), ConferenceSessionsComponent, KoinComponent {

    private val simpleComponent =
        SessionsSimpleComponent(
            coroutineScope = viewModelScope,
            conference = conference,
            user = user,
            date = date
        )

    val repository: ConfettiRepository = get()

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
}
