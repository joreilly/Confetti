package dev.johnoreilly.confetti.decompose

import com.arkivanov.decompose.ComponentContext
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.work.NotificationSender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

interface OnboardingComponent {
    val supportsNotifications: Boolean
    val notificationsEnabled: Flow<Boolean>
    val currentUser: Flow<User?>

    fun updateNotificationsEnabled(enabled: Boolean)
    fun onSignInClicked()
    fun completeOnboarding()
}

@AssistedInject
class DefaultOnboardingComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted private val onSignInRequested: () -> Unit,
    @Assisted private val onFinished: () -> Unit,
    private val appSettings: AppSettings,
    private val notificationSender: NotificationSender,
    private val authentication: Authentication,
) : OnboardingComponent, ComponentContext by componentContext {
    private val coroutineScope = coroutineScope()

    override val supportsNotifications: Boolean
        get() = true

    override val notificationsEnabled: Flow<Boolean>
        get() = appSettings.notificationsEnabledFlow

    override val currentUser: Flow<User?>
        get() = authentication.currentUser

    override fun updateNotificationsEnabled(enabled: Boolean) {
        coroutineScope.launch {
            appSettings.setNotificationsEnabled(enabled)
            notificationSender?.updateSchedule(enabled)
        }
    }

    override fun onSignInClicked() {
        onSignInRequested()
    }

    override fun completeOnboarding() {
        coroutineScope.launch {
            appSettings.setOnboardingCompleted(true)
            onFinished()
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            onSignInRequested: () -> Unit,
            onFinished: () -> Unit,
        ): DefaultOnboardingComponent
    }
}
