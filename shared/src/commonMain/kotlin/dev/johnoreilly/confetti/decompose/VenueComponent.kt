package dev.johnoreilly.confetti.decompose

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

interface VenueComponent {

    val uiState: StateFlow<UiState>

    fun refresh()

    sealed interface UiState
    data object Loading : UiState
    data object Error : UiState
    class Success(val data: Venue) : UiState
}

class VenueViewModel(
    private val conference: String
) : ViewModel(), VenueComponent, KoinComponent {
    val repository: ConfettiRepository = get()

    private var job: Job? = null

    private val _uiState = MutableStateFlow<VenueComponent.UiState>(VenueComponent.Loading)
    override val uiState: StateFlow<VenueComponent.UiState> = _uiState.asStateFlow()

    init {
        refresh(true)
    }

    override fun refresh() = refresh(false)

    private fun refresh(initial: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            if (initial) {
                repository.conferenceVenue(conference, FetchPolicy.CacheFirst).data?.let {
                    it.venues.firstOrNull()?.let { venue ->
                        val data = Venue(
                            id = venue.id,
                            name = venue.name,
                            address = venue.address,
                            description = venue.description,
                            latitude = venue.latitude,
                            longitude = venue.longitude,
                            imageUrl = venue.imageUrl,
                            floorPlanUrl = venue.floorPlanUrl,
                            mapLink = buildMapLink(venue.name, venue.address)
                        )
                        _uiState.value = VenueComponent.Success(data)
                    }
                }
            }
        }
    }

    private fun buildMapLink(name: String, address: String?): String? {
        var query: String? = null
        if (address != null) {
            val addressQuery = address.replace(",", "%2C").replace(" ", "+")
            query = "$name%2C+$addressQuery"
        }
        if (query.isNullOrEmpty()) return null

        return "https://www.google.com/maps/search/?api=1&query=$query"
    }
}

data class Venue(
    val id: String,
    val name: String,
    val address: String?,
    val description: String,
    val latitude: Double?,
    val longitude: Double?,
    val imageUrl: String?,
    val floorPlanUrl: String?,
    val mapLink: String?,
)