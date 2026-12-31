package dev.johnoreilly.confetti.decompose

import com.apollographql.cache.normalized.FetchPolicy
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.value.Value
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

interface SpeakersComponent {
    val uiState: Value<SpeakersUiState>

    fun onSpeakerClicked(id: String)
}

@AssistedInject
class DefaultSpeakersComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted conference: String,
    @Assisted private val onSpeakerSelected: (id: String) -> Unit,
    repository: ConfettiRepository,
) : SpeakersComponent, ComponentContext by componentContext {
    private val simpleComponent =
        SpeakersSimpleComponent(
            componentContext = childContext(key = "Sessions"),
            repository = repository,
            conference = conference,
        )

    override val uiState: Value<SpeakersUiState> =
        simpleComponent.speakers.asValue(lifecycle = lifecycle)

    override fun onSpeakerClicked(id: String) {
        onSpeakerSelected(id)
    }

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            conference: String,
            onSpeakerSelected: (id: String) -> Unit,
        ): DefaultSpeakersComponent
    }
}

class SpeakersSimpleComponent(
    componentContext: ComponentContext,
    repository: ConfettiRepository,
    conference: String,
) : ComponentContext by componentContext {

    private val coroutineScope = coroutineScope()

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
