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
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import doist.x.normalize.Form
import doist.x.normalize.normalize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

interface SearchComponent {

    val conference: String
    val isLoggedIn: Boolean
    val search: Flow<String>
    val loading: Flow<Boolean>
    val sessions: Flow<List<SessionDetails>>
    val bookmarks: Flow<Set<String>>
    val speakers: Flow<List<SpeakerDetails>>

    fun onSearchChange(query: String)
    fun addBookmark(sessionId: String)
    fun removeBookmark(sessionId: String)
    fun onSessionClicked(id: String)
    fun onSpeakerClicked(id: String)
    fun onSignInClicked()
}

@AssistedInject
class SearchViewModel(
    @Assisted override val conference: String,
    @Assisted private val user: User?,
    @Assisted private val onSessionSelected: (id: String) -> Unit,
    @Assisted private val onSpeakerSelected: (id: String) -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    private val repository: ConfettiRepository,
    sessionsFactory: SessionsSimpleComponent.Factory,
) : ViewModel(), SearchComponent {

    private val _search = MutableStateFlow("")
    override val search: Flow<String> = _search.asStateFlow()

    private val sessionsComponent =
        sessionsFactory.create(
            coroutineScope = viewModelScope,
            conference = conference,
            user = user,
        )

    private val speakersComponent =
        SpeakersSimpleComponent(
            coroutineScope = viewModelScope,
            conference = conference,
            repository = repository,
        )

    override val isLoggedIn: Boolean = user != null

    override val loading: Flow<Boolean> = sessionsComponent
        .uiState
        .combine(speakersComponent.speakers) { sessions, speakers ->
            sessions is SessionsUiState.Loading || speakers is SpeakersUiState.Loading
        }

    private val successSessions = sessionsComponent
        .uiState
        .filterIsInstance<SessionsUiState.Success>()

    private val successSpeakers = speakersComponent
        .speakers
        .filterIsInstance<SpeakersUiState.Success>()

    override val sessions: Flow<List<SessionDetails>> = successSessions
        .map { state ->
            state
                .sessionsByStartTimeList
                .flatMap { sessions -> sessions.values }
                .flatten()
        }
        .combine(search) { sessions, search ->
            sessions.filter { filterSessions(it, search) }
        }
        .flowOn(Dispatchers.Default)

    override val bookmarks: Flow<Set<String>> = successSessions
        .map { state -> state.bookmarks }

    override val speakers: Flow<List<SpeakerDetails>> = successSpeakers
        .map { state -> state.speakers }
        .combine(search) { sessions, search ->
            sessions.filter { filterSpeakers(it, search) }
        }
        .flowOn(Dispatchers.Default)

    private fun filterSpeakers(details: SpeakerDetails, filter: String): Boolean {
        if (filter.isBlank()) return false

        val ignoreCase = true
        val ignoreDiacritics = !filter.containsDiacritics()

        return sequenceOf(
            details.name,
            details.bio.orEmpty(),
            details.city.orEmpty(),
            details.company.orEmpty(),
        ).any { it.adjustWith(ignoreDiacritics).contains(filter, ignoreCase) }
    }

    private val diacriticsRegex = "\\p{Mn}+".toRegex()

    fun String.containsDiacritics(): Boolean = normalizeNfd().contains(diacriticsRegex)

    fun String.adjustWith(ignoreDiacritics: Boolean): String {
        return if (ignoreDiacritics) {
            normalizeNfd().replace(diacriticsRegex, "")
        } else {
            this
        }
    }

    private fun String.normalizeNfd(): String = normalize(Form.NFD)

    private fun filterSessions(details: SessionDetails, filter: String): Boolean {
        if (filter.isBlank()) return false

        val ignoreCase = true
        val ignoreDiacritics = !filter.containsDiacritics()

        return sequence {
            yield(details.title)
            yield(details.sessionDescription.orEmpty())
            yield(details.room?.name.orEmpty())

            details.speakers.forEach {
                yield(it.sessionSpeakerDetails.name)
            }
        }.any {
            it.adjustWith(ignoreDiacritics).contains(filter, ignoreCase)
        }
    }

    override fun onSearchChange(query: String) {
        _search.update { query }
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
            onSpeakerSelected: (id: String) -> Unit,
            onSignIn: () -> Unit,
        ): SearchViewModel
    }
}
