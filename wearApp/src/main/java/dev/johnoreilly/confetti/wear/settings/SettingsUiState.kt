package dev.johnoreilly.confetti.wear.settings

import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.wear.proto.WearPreferences
import dev.johnoreilly.confetti.wear.proto.WearSettings

sealed interface SettingsUiState {
    object Loading : SettingsUiState

    data class Success(
        val developerMode: Boolean = false,
        val authUser: User? = null,
        val phoneSettings: WearSettings? = null,
        val wearPreferences: WearPreferences? = null,
        /** The phone has chosen the conference; changing it here changes the phone too. */
        val conferenceSetOnPhone: Boolean = false,
        /** Signed in through the phone; signing out here signs the phone out too. */
        val signedInOnPhone: Boolean = false,
    ) : SettingsUiState
}