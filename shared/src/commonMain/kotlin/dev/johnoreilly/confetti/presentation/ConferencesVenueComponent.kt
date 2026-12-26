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
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetConferencesQuery
import dev.johnoreilly.confetti.GetVenueQuery
import dev.johnoreilly.confetti.presentation.ConferencesVenueComponent.Error
import dev.johnoreilly.confetti.presentation.ConferencesVenueComponent.Loading
import dev.johnoreilly.confetti.presentation.ConferencesVenueComponent.Success
import dev.johnoreilly.confetti.presentation.ConferencesVenueComponent.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

interface ConferencesVenueComponent {

    val uiState: StateFlow<UiState>

    fun refresh()
    fun onConferenceClicked(id: String)

    sealed interface UiState
    object Loading : UiState
    object Error : UiState
    class Success(val data: Map<GetConferencesQuery.Conference, GetVenueQuery.Venue?>
    ) : UiState
}

@AssistedInject
class ConferencesVenueViewModel(
    @Assisted private val onConferenceSelected: (id: String) -> Unit,
    val repository: ConfettiRepository,
) : ViewModel(), ConferencesVenueComponent {

    private var job: Job? = null

    private val _uiState = MutableStateFlow<UiState>(Loading)
    override val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        refresh(true)
    }

    override fun refresh() = refresh(false)

    private fun refresh(initial: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            var hasConferences = false
            val venues = mutableMapOf<GetConferencesQuery.Conference, GetVenueQuery.Venue?>()

            if (initial) {
                repository.conferences(FetchPolicy.CacheFirst).data?.let { data ->
                    hasConferences = true

                    for (conference in data.conferences) {
                        repository.conferenceVenue(conference.id, FetchPolicy.CacheFirst).data?.let {
                            venues[conference] = it.venues.firstOrNull()

                            if (venues.size == data.conferences.size) {
                                _uiState.value = Success(venues)
                            }

                            repository
                        }
                    }
                }
            }
            repository.conferences(FetchPolicy.NetworkOnly).data?.let { data ->
                hasConferences = true

                for (conference in data.conferences) {
                    repository.conferenceVenue(conference.id, FetchPolicy.CacheFirst).data?.let {
                        venues[conference] = it.venues.firstOrNull()

                        if (venues.size == data.conferences.size) {
                            _uiState.value = Success(venues)
                        }

                        repository
                    }
                }
            }

            if (!hasConferences) {
                _uiState.value = Error
            }
        }
    }

    override fun onConferenceClicked(id: String) {
        onConferenceSelected(id)
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppUiScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            onConferenceSelected: (id: String) -> Unit,
        ): ConferencesVenueViewModel
    }
}
