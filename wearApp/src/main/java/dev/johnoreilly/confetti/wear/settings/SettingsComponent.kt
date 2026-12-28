package dev.johnoreilly.confetti.wear.settings

import com.arkivanov.decompose.ComponentContext
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.decompose.coroutineScope
import dev.johnoreilly.confetti.wear.proto.WearPreferences
import dev.johnoreilly.confetti.work.WorkManagerConferenceRefresh
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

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
class DefaultSettingsComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted val onNavigateToConferences: () -> Unit,
    @Assisted private val onSignOut: () -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    private val appSettings: AppSettings,
    private val phoneSettingsSync: PhoneSettingsSync,
    private val workManagerConferenceRefresh: WorkManagerConferenceRefresh,
    private val wearPreferencesStore: WearPreferencesStore,
    private val authentication: Authentication,
    private val phoneRequests: PhoneRequests,
) : SettingsComponent, ComponentContext by componentContext {
    private val coroutineScope = coroutineScope()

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
            .stateIn(coroutineScope, SharingStarted.WhileSubscribed(5000), SettingsUiState.Loading)

    private fun conferenceIdFlow(): Flow<String> = phoneSettingsSync.conferenceFlow.map { it.conference }

    override fun refresh() {
        coroutineScope.launch {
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
        coroutineScope.launch { phoneRequests.signOut() }
        onSignOut()
    }

    override fun enableDeveloperMode() {
        coroutineScope.launch {
            appSettings.setDeveloperMode(true)
        }
    }

    override fun onSwitchConferenceSelected() {
        onNavigateToConferences()
    }

    override fun updatePreferences(wearPreferences: WearPreferences) {
        coroutineScope.launch {
            wearPreferencesStore.dataStore.updateData {
                wearPreferences
            }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            onNavigateToConferences: () -> Unit,
            onSignOut: () -> Unit,
            onSignIn: () -> Unit,
        ): DefaultSettingsComponent
    }
}
