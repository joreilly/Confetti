package dev.johnoreilly.confetti.decompose

import com.apollographql.cache.normalized.FetchPolicy
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.SpeakerDetailsUiState.Error
import dev.johnoreilly.confetti.decompose.SpeakerDetailsUiState.Loading
import dev.johnoreilly.confetti.decompose.SpeakerDetailsUiState.Success
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

interface SpeakerDetailsComponent {

    val uiState: Value<SpeakerDetailsUiState>
    val isLoggedIn: Boolean

    fun addBookmark(sessionId: String)
    fun removeBookmark(sessionId: String)
    fun onSessionClicked(id: String)
    fun onCloseClicked()
    fun onSignInClicked()
}

sealed class SpeakerDetailsUiState {
    data object Loading : SpeakerDetailsUiState()
    data object Error : SpeakerDetailsUiState()
    data class Success(
        val conference: String,
        val details: SpeakerDetails,
        val bookmarks: Set<String> = emptySet(),
    ) : SpeakerDetailsUiState()
}

@AssistedInject
class DefaultSpeakerDetailsComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted private val conference: String,
    @Assisted private val speakerId: String,
    @Assisted private val user: User?,
    @Assisted private val onSessionSelected: (id: String) -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    @Assisted private val onFinished: () -> Unit,
    private val repository: ConfettiRepository,
) : SpeakerDetailsComponent, ComponentContext by componentContext {
    private val coroutineScope = coroutineScope()

    override val isLoggedIn: Boolean = user != null

    override val uiState: Value<SpeakerDetailsUiState> = flow {
        val initialBookmarks = repository.bookmarks(conference, user?.uid, user, FetchPolicy.CacheFirst).first()
        val response = repository.speaker(conference = conference, id = speakerId, fetchPolicy = FetchPolicy.CacheFirst)
        val details = response.data?.speaker?.speakerDetails

        if (details != null) {
            val initialBookmarksSet = initialBookmarks.data?.bookmarks?.sessionIds.orEmpty().toSet()
            emitAll(
                repository.watchBookmarks(conference, user?.uid, user, initialBookmarks.data)
                    .map { it.data?.bookmarks?.sessionIds.orEmpty().toSet() }
                    .onStart { emit(initialBookmarksSet) }
                    .map { bookmarks ->
                        Success(conference, details, bookmarks)
                    }
            )
        } else {
            emit(Error)
        }
    }.asValue(initialValue = Loading, lifecycle = lifecycle)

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

    override fun onSessionClicked(id: String) {
        onSessionSelected(id)
    }

    override fun onCloseClicked() {
        onFinished()
    }

    override fun onSignInClicked() {
        onSignIn()
    }

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            conference: String,
            speakerId: String,
            user: User? = null,
            onSessionSelected: (id: String) -> Unit,
            onSignIn: () -> Unit = {},
            onFinished: () -> Unit = {},
        ): DefaultSpeakerDetailsComponent
    }
}
