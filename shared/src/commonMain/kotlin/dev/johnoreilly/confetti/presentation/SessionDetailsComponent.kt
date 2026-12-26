package dev.johnoreilly.confetti.presentation

import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetBookmarksQuery
import dev.johnoreilly.confetti.GetSessionQuery
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.di.AppUiScope
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

interface SessionDetailsComponent {

    val addErrorChannel: Channel<Int>
    val removeErrorChannel: Channel<Int>
    val uiState: StateFlow<SessionDetailsUiState>
    val isBookmarked: StateFlow<Boolean>
    val isLoggedIn: Boolean

    /** The conference's own name, for the card a session is shared as; null until it is known. */
    val conferenceName: StateFlow<String?>

    fun refresh()
    fun addBookmark()
    fun removeBookmark()
    fun onCloseClicked()
    fun onSignInClicked()
    fun onSpeakerClicked(id: String)
    fun onVenueClicked()
}

sealed class SessionDetailsUiState {
    object Loading : SessionDetailsUiState()
    object Error : SessionDetailsUiState()
    data class Success(val conference: String, val sessionDetails: SessionDetails) : SessionDetailsUiState()
}

@AssistedInject
class SessionDetailsViewModel(
    @Assisted private val conference: String,
    @Assisted private val sessionId: String,
    @Assisted private val user: User?,
    @Assisted private val onFinished: () -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    @Assisted private val onSpeakerSelected: (id: String) -> Unit,
    @Assisted private val onVenueSelected: () -> Unit,
    private val repository: ConfettiRepository,
) : ViewModel(), SessionDetailsComponent {

    override val isLoggedIn: Boolean = user != null

    private var addErrorCount = 1
    private var removeErrorCount = 1
    override val addErrorChannel = Channel<Int>()
    override val removeErrorChannel = Channel<Int>()

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override val uiState: StateFlow<SessionDetailsUiState> =
        flow {
            emit(FetchPolicy.CacheFirst)
            refreshTrigger.collect {
                emit(FetchPolicy.NetworkOnly)
            }
        }
        .flatMapLatest { fetchPolicy ->
            repository.sessionDetails(conference = conference, sessionId = sessionId, fetchPolicy = fetchPolicy)
        }
        .map { response ->
            val details = response.data?.session?.sessionDetails
            if (details != null) {
                SessionDetailsUiState.Success(conference, details)
            } else {
                SessionDetailsUiState.Error
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SessionDetailsUiState.Loading)

    override fun refresh() {
        refreshTrigger.tryEmit(Unit)
    }

    override val isBookmarked: StateFlow<Boolean> = flow {
        val response =
            repository.bookmarks(conference, user?.uid, user, FetchPolicy.CacheFirst).first()

        fun GetBookmarksQuery.Bookmarks?.hasSessionId(): Boolean {
            return this?.sessionIds.orEmpty().toSet().contains(sessionId)
        }
        emitAll(
            repository.watchBookmarks(conference, user?.uid, user, response.data)
                .onStart { emit(response.data?.bookmarks.hasSessionId()) }
                .map { it.data?.bookmarks.hasSessionId() }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    override val conferenceName: StateFlow<String?> = flow {
        emit(repository.conferenceData(conference, FetchPolicy.CacheFirst).data?.config?.name)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    override fun addBookmark() {
        viewModelScope.launch {
            val success = repository.addBookmark(conference, user?.uid, user, sessionId)
            if (!success) {
                addErrorChannel.send(addErrorCount++)
            }
        }
    }

    override fun removeBookmark() {
        viewModelScope.launch {
            val success = repository.removeBookmark(conference, user?.uid, user, sessionId)
            if (!success) {
                removeErrorChannel.send(removeErrorCount++)
            }
        }
    }

    override fun onCloseClicked() {
        onFinished()
    }

    override fun onSignInClicked() {
        onSignIn()
    }

    override fun onSpeakerClicked(id: String) {
        onSpeakerSelected(id)
    }

    override fun onVenueClicked() {
        onVenueSelected()
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppUiScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            conference: String,
            sessionId: String,
            user: User?,
            onFinished: () -> Unit = {},
            onSignIn: () -> Unit = {},
            onSpeakerSelected: (id: String) -> Unit,
            onVenueSelected: () -> Unit = {},
        ): SessionDetailsViewModel
    }
}
