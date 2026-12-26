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
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.BuildKonfig
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.auth.User
import kotlinx.coroutines.launch

import kotlinx.datetime.LocalDate

interface AccountComponent {
    val conference: String
    val user: User?
    val uiState: StateFlow<AccountUiState>

    fun onVenueClicked()
    fun onSwitchConferenceClicked()
    fun onSettingsClicked()
    fun onSignInClicked()
    fun onSignOutClicked()
}

sealed interface AccountUiState {
    data object Loading : AccountUiState
    data class Success(
        val conferenceName: String,
        val conferenceDays: String,
        val user: User?,
        val hasVenue: Boolean = true,
    ) : AccountUiState
    data object Error : AccountUiState
}

@AssistedInject
class AccountViewModel(
    @Assisted override val conference: String,
    @Assisted override val user: User?,
    @Assisted private val onVenueSelected: () -> Unit,
    @Assisted private val onSwitchConference: () -> Unit,
    @Assisted private val onShowSettings: () -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    @Assisted private val onSignOut: () -> Unit,
    private val repository: ConfettiRepository,
) : ViewModel(), AccountComponent {

    private val _uiState = MutableStateFlow<AccountUiState>(AccountUiState.Loading)
    override val uiState: StateFlow<AccountUiState> = _uiState

    init {
        viewModelScope.launch {
            try {
                val response = repository.conferenceData(conference, FetchPolicy.CacheFirst)
                val config = response.data?.config
                val venues = response.data?.venues
                val daysStr = config?.days?.let { days ->
                    formatConferenceDates(days)
                }.orEmpty()

                _uiState.value = AccountUiState.Success(
                    conferenceName = config?.name ?: conference,
                    conferenceDays = daysStr,
                    user = user,
                    hasVenue = !venues.isNullOrEmpty(),
                )
            } catch (e: Exception) {
                _uiState.value = AccountUiState.Error
            }
        }
    }

    private fun formatConferenceDates(days: List<LocalDate>): String {
        if (days.isEmpty()) return ""
        val start = days.first()
        val end = days.last()
        val startMonth = start.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
        val endMonth = end.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
        return if (days.size == 1) {
            "$startMonth ${start.day}, ${start.year}"
        } else if (start.month == end.month && start.year == end.year) {
            "$startMonth ${start.day} - ${end.day}, ${start.year}"
        } else if (start.year == end.year) {
            "$startMonth ${start.day} - $endMonth ${end.day}, ${start.year}"
        } else {
            "$startMonth ${start.day}, ${start.year} - $endMonth ${end.day}, ${end.year}"
        }
    }

    override fun onVenueClicked() = onVenueSelected()
    override fun onSwitchConferenceClicked() = onSwitchConference()
    override fun onSettingsClicked() = onShowSettings()
    override fun onSignInClicked() = onSignIn()
    override fun onSignOutClicked() = onSignOut()

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppUiScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            conference: String,
            user: User?,
            onVenueSelected: () -> Unit,
            onSwitchConference: () -> Unit,
            onShowSettings: () -> Unit,
            onSignIn: () -> Unit,
            onSignOut: () -> Unit,
        ): AccountViewModel
    }
}
