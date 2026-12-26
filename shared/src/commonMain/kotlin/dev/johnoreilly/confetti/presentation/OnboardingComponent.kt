package dev.johnoreilly.confetti.presentation

import dev.johnoreilly.confetti.di.AppUiScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.work.NotificationSender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

interface OnboardingComponent {
    val supportsNotifications: Boolean
    val notificationsEnabled: Flow<Boolean>
    val currentUser: Flow<User?>

    fun updateNotificationsEnabled(enabled: Boolean)
    fun onSignInClicked()
    fun completeOnboarding()
}

@AssistedInject
class OnboardingViewModel(
    @Assisted private val onSignInRequested: () -> Unit,
    @Assisted private val onFinished: () -> Unit,
    private val appSettings: AppSettings,
    private val notificationSender: NotificationSender,
    private val authentication: Authentication,
) : ViewModel(), OnboardingComponent {

    override val supportsNotifications: Boolean = true

    override val notificationsEnabled: Flow<Boolean>
        get() = appSettings.notificationsEnabledFlow

    override val currentUser: Flow<User?>
        get() = authentication.currentUser

    override fun updateNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appSettings.setNotificationsEnabled(enabled)
            notificationSender.updateSchedule(enabled)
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

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppUiScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            onSignInRequested: () -> Unit,
            onFinished: () -> Unit,
        ): OnboardingViewModel
    }
}
