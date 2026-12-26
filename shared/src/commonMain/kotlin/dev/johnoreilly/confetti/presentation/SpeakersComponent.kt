package dev.johnoreilly.confetti.presentation

import dev.johnoreilly.confetti.di.AppUiScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.CoroutineScope
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers

interface SpeakersComponent {
    val uiState: StateFlow<SpeakersUiState>

    fun onSpeakerClicked(id: String)
}

@AssistedInject
class SpeakersViewModel(
    @Assisted conference: String,
    @Assisted private val onSpeakerSelected: (id: String) -> Unit,
    repository: ConfettiRepository,
) : ViewModel(), SpeakersComponent {

    private val simpleComponent =
        SpeakersSimpleComponent(
            coroutineScope = viewModelScope,
            repository = repository,
            conference = conference,
        )

    override val uiState: StateFlow<SpeakersUiState> =
        simpleComponent.speakers

    override fun onSpeakerClicked(id: String) {
        onSpeakerSelected(id)
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppUiScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            conference: String,
            onSpeakerSelected: (id: String) -> Unit,
        ): SpeakersViewModel
    }
}

class SpeakersSimpleComponent(
    private val coroutineScope: CoroutineScope,
    repository: ConfettiRepository,
    conference: String,
) {

    val speakers: StateFlow<SpeakersUiState> = flow {
        repository.conferenceData(conference, FetchPolicy.CacheFirst)
            .data?.speakers?.nodes?.map {
                it.speakerDetails
            }.let {
                it?.let {
                    emit(SpeakersUiState.Success(conference, it))
                }
            }
    }
        // Offload speaker mapping to Default dispatcher to keep UI responsive.
        .flowOn(Dispatchers.Default)
        .stateIn(coroutineScope, SharingStarted.WhileSubscribed(5000), SpeakersUiState.Loading)
}

sealed interface SpeakersUiState {
    object Loading : SpeakersUiState
    object Error : SpeakersUiState

    data class Success(
        val conference: String,
        val speakers: List<SpeakerDetails>,
    ) : SpeakersUiState
}
