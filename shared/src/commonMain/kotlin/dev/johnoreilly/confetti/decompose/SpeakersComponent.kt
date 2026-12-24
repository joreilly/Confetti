package dev.johnoreilly.confetti.decompose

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
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

interface SpeakersComponent {
    val uiState: StateFlow<SpeakersUiState>

    fun onSpeakerClicked(id: String)
}

class SpeakersViewModel(
    conference: String,
    private val onSpeakerSelected: (id: String) -> Unit,
) : ViewModel(), SpeakersComponent, KoinComponent {
    private val simpleComponent =
        SpeakersSimpleComponent(
            coroutineScope = viewModelScope,
            repository = get(),
            conference = conference,
        )

    override val uiState: StateFlow<SpeakersUiState> =
        simpleComponent.speakers

    override fun onSpeakerClicked(id: String) {
        onSpeakerSelected(id)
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
