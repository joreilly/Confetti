package dev.johnoreilly.confetti.presentation

import dev.johnoreilly.confetti.di.AppUiScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.presentation.SpeakerDetailsUiState.Error
import dev.johnoreilly.confetti.presentation.SpeakerDetailsUiState.Loading
import dev.johnoreilly.confetti.presentation.SpeakerDetailsUiState.Success
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

interface SpeakerDetailsComponent {

    val uiState: StateFlow<SpeakerDetailsUiState>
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
class SpeakerDetailsViewModel(
    @Assisted private val conference: String,
    @Assisted private val speakerId: String,
    @Assisted private val user: User?,
    @Assisted private val onSessionSelected: (id: String) -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    @Assisted private val onFinished: () -> Unit,
    private val repository: ConfettiRepository,
) : ViewModel(), SpeakerDetailsComponent {

    override val isLoggedIn: Boolean = user != null

    override val uiState: StateFlow<SpeakerDetailsUiState> = flow {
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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Loading)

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

    override fun onCloseClicked() {
        onFinished()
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
            speakerId: String,
            user: User? = null,
            onSessionSelected: (id: String) -> Unit,
            onSignIn: () -> Unit = {},
            onFinished: () -> Unit = {},
        ): SpeakerDetailsViewModel
    }
}


