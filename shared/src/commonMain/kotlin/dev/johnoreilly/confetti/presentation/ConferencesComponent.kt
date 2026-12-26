package dev.johnoreilly.confetti.presentation

import dev.johnoreilly.confetti.di.AppUiScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetConferencesQuery
import dev.johnoreilly.confetti.presentation.ConferencesComponent.Error
import dev.johnoreilly.confetti.presentation.ConferencesComponent.Loading
import dev.johnoreilly.confetti.presentation.ConferencesComponent.Success
import dev.johnoreilly.confetti.presentation.ConferencesComponent.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

interface ConferencesComponent {

    val uiState: StateFlow<UiState>
    val onBack: (() -> Unit)?

    fun refresh()
    fun onConferenceClicked(conference: GetConferencesQuery.Conference)

    sealed interface UiState
    object Loading : UiState
    object Error : UiState
    class Success(
        val conferenceListByYear: Map<Int, List<GetConferencesQuery.Conference>>,
        val currentConference: String? = null
    ) : UiState {
        val relevantConferences: List<GetConferencesQuery.Conference> by lazy { conferenceListByYear.values.flatten() }
    }
}

@AssistedInject
class ConferencesViewModel(
    @Assisted override val onBack: (() -> Unit)?,
    @Assisted private val onConferenceSelected: (conference: GetConferencesQuery.Conference) -> Unit,
    val repository: ConfettiRepository,
) : ViewModel(), ConferencesComponent {

    private var job: Job? = null

    private val _uiState = MutableStateFlow<UiState>(Loading)
    override val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        refresh(true)
    }

    override fun refresh() = refresh(false)

    private var showingError = false

    private fun refresh(initial: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            // Retrying from the error screen: show progress rather than leaving the error up
            if (showingError) _uiState.value = Loading
            showingError = false

            val currentConference = repository.getConference().takeIf { it != AppSettings.CONFERENCE_NOT_SET }
            var hasConferences = false
            if (initial) {
                // CacheOnly, not CacheFirst: on a cache miss CacheFirst would go to the network
                // too, doubling up with the fetch below
                repository.conferences(FetchPolicy.CacheOnly).data?.conferences?.let {
                    hasConferences = true
                    _uiState.value = Success(groupConferencesByYear(it), currentConference)
                }
            }
            fetchConferencesFromNetwork()?.let {
                hasConferences = true
                _uiState.value = Success(groupConferencesByYear(it), currentConference)
            }

            if (!hasConferences) {
                showingError = true
                _uiState.value = Error
            }
        }
    }

    /**
     * A fresh install has nothing cached, so one failed request would leave the error screen up.
     * Retry a couple of times with a short back-off first: connections dropped during the TLS
     * handshake are usually transient.
     */
    private suspend fun fetchConferencesFromNetwork(): List<GetConferencesQuery.Conference>? {
        repeat(NETWORK_ATTEMPTS) { attempt ->
            val response = repository.conferences(FetchPolicy.NetworkOnly)
            response.data?.conferences?.let { return it }
            println("Fetching conferences failed (attempt ${attempt + 1} of $NETWORK_ATTEMPTS): ${response.exception ?: response.errors}")
            if (attempt < NETWORK_ATTEMPTS - 1) delay(RETRY_BASE_DELAY_MS * (attempt + 1))
        }
        return null
    }

    private fun groupConferencesByYear(conferences: List<GetConferencesQuery.Conference>): Map<Int, List<GetConferencesQuery.Conference>> {
        return conferences.groupBy { it.days[0].year }
    }

    override fun onConferenceClicked(conference: GetConferencesQuery.Conference) {
        onConferenceSelected(conference)
    }

    private companion object {
        const val NETWORK_ATTEMPTS = 3
        const val RETRY_BASE_DELAY_MS = 1_000L
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppUiScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            onBack: (() -> Unit)? = null,
            onConferenceSelected: (conference: GetConferencesQuery.Conference) -> Unit,
        ): ConferencesViewModel
    }
}
