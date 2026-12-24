package dev.johnoreilly.confetti.decompose

import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.work.NotificationSender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

interface OnboardingComponent {
    val supportsNotifications: Boolean
    val notificationsEnabled: Flow<Boolean>
    val currentUser: Flow<User?>

    fun updateNotificationsEnabled(enabled: Boolean)
    fun onSignInClicked()
    fun completeOnboarding()
}

class OnboardingViewModel(
    private val onSignInRequested: () -> Unit,
    private val onFinished: () -> Unit,
) : ViewModel(), OnboardingComponent, KoinComponent {

    private val appSettings: AppSettings by inject()
    private val notificationSender: NotificationSender? by inject()
    private val authentication: Authentication by inject()

    override val supportsNotifications: Boolean
        get() = notificationSender != null

    override val notificationsEnabled: Flow<Boolean>
        get() = appSettings.notificationsEnabledFlow

    override val currentUser: Flow<User?>
        get() = authentication.currentUser

    override fun updateNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appSettings.setNotificationsEnabled(enabled)
            notificationSender?.updateSchedule(enabled)
        }
    }

    override fun onSignInClicked() {
        onSignInRequested()
    }

    override fun completeOnboarding() {
        viewModelScope.launch {
            appSettings.setOnboardingCompleted(true)
            onFinished()
        }
    }
}
