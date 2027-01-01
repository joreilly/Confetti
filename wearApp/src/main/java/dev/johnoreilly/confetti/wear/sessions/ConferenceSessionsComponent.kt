package dev.johnoreilly.confetti.wear.sessions

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.value.Value
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.SessionsSimpleComponent
import dev.johnoreilly.confetti.decompose.SessionsUiState
import dev.johnoreilly.confetti.decompose.asValue
import dev.johnoreilly.confetti.decompose.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Duration.Companion.seconds
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

interface ConferenceSessionsComponent {
    val uiState: Value<SessionsUiState>

    fun onSessionClicked(session: String)

    /** Bookmarks are saved to the signed-in account; without one there is nothing to save to. */
    val canBookmark: Boolean get() = true

    fun addBookmark(sessionId: String)
    fun removeBookmark(sessionId: String)
    fun refresh() {}
}

@AssistedInject
class DefaultConferenceSessionsComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted private val conference: String,
    @Assisted date: LocalDate,
    @Assisted private val user: User?,
    @Assisted private val onSessionSelected: (String) -> Unit,
    val repository: ConfettiRepository,
    sessionsFactory: SessionsSimpleComponent.Factory,
) : ConferenceSessionsComponent, ComponentContext by componentContext {
    private val coroutineScope = coroutineScope()

    private val simpleComponent =
        sessionsFactory.create(
            componentContext = childContext(key = "Sessions"),
            conference = conference,
            user = user,
            date = date
        )


    override val canBookmark: Boolean = user != null

    override val uiState: Value<SessionsUiState> = simpleComponent.uiState.asValue(lifecycle = lifecycle)

    override fun onSessionClicked(session: String) {
        onSessionSelected(session)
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

    override fun refresh() {
        simpleComponent.refresh(forceRefresh = true)
    }

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            conference: String,
            date: LocalDate,
            user: User?,
            onSessionSelected: (String) -> Unit,
        ): DefaultConferenceSessionsComponent
    }
}
