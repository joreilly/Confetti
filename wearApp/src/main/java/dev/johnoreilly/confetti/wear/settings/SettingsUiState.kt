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
        /** The phone has chosen the conference, so the watch can't change it. */
        val conferenceSetOnPhone: Boolean = false,
        /** The watch is signed in through the phone, so signing out happens there. */
        val signedInOnPhone: Boolean = false,
    ) : SettingsUiState
}