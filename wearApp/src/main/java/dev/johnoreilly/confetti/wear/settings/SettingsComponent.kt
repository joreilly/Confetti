package dev.johnoreilly.confetti.wear.settings

import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.wear.proto.WearPreferences
import dev.johnoreilly.confetti.work.WorkManagerConferenceRefresh
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

interface SettingsComponent {
    val uiState: StateFlow<SettingsUiState>

    fun enableDeveloperMode()
    fun refresh()
    fun signIn()
    fun signOut()
    fun onSwitchConferenceSelected()
    fun updatePreferences(wearPreferences: WearPreferences)
}

@AssistedInject
class SettingsViewModel(
    @Assisted val onNavigateToConferences: () -> Unit,
    @Assisted private val onSignOut: () -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    private val appSettings: AppSettings,
    private val phoneSettingsSync: PhoneSettingsSync,
    private val workManagerConferenceRefresh: WorkManagerConferenceRefresh,
    private val wearPreferencesStore: WearPreferencesStore,
    private val authentication: Authentication,
    private val phoneRequests: PhoneRequests,
) : ViewModel(), SettingsComponent {

    override val uiState: StateFlow<SettingsUiState> =
        combine(
            authentication.currentUser,
            appSettings.developerModeFlow(),
            wearPreferencesStore.preferences,
            phoneSettingsSync.phoneConferenceFlow,
            phoneSettingsSync.phoneSignedInFlow,
        ) { authUser, developerMode, preferences, phoneConference, phoneSignedIn ->
            SettingsUiState.Success(
                developerMode = developerMode,
                authUser = authUser,
                wearPreferences = preferences,
                conferenceSetOnPhone = phoneConference != null,
                signedInOnPhone = authUser != null && phoneSignedIn,
            )
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState.Loading)

    private fun conferenceIdFlow(): Flow<String> = phoneSettingsSync.conferenceFlow.map { it.conference }

    override fun refresh() {
        viewModelScope.launch {
            val conference = conferenceIdFlow().first()

            if (conference.isNotEmpty()) {
                workManagerConferenceRefresh.refresh(conference, fetchImages = true)
            }
        }
    }

    override fun signIn() {
        onSignIn()
    }

    override fun signOut() {
        // Signing out on either device signs out both: the phone owns the sign-in.
        viewModelScope.launch { phoneRequests.signOut() }
        onSignOut()
    }

    override fun enableDeveloperMode() {
        viewModelScope.launch {
            appSettings.setDeveloperMode(true)
        }
    }

    override fun onSwitchConferenceSelected() {
        onNavigateToConferences()
    }

    override fun updatePreferences(wearPreferences: WearPreferences) {
        viewModelScope.launch {
            wearPreferencesStore.dataStore.updateData {
                wearPreferences
            }
        }
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            onNavigateToConferences: () -> Unit,
            onSignOut: () -> Unit,
            onSignIn: () -> Unit,
        ): SettingsViewModel
    }
}
