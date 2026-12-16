@file:OptIn(ExperimentalSettingsApi::class, ExperimentalCoroutinesApi::class)

package dev.johnoreilly.confetti.decompose

import com.arkivanov.decompose.ComponentContext
import com.russhwolf.settings.ExperimentalSettingsApi
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.appconfig.ApplicationInfo
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.work.NotificationSender
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

data class DeveloperSettings(
    val token: String?,
    val forceEnableAssistant: Boolean,
    val slowLiveryLoading: Boolean = false,
)

/**
 * Represents the settings which the user can edit within the app.
 */
data class UserEditableSettings(
    val darkThemeConfig: DarkThemeConfig,
    val colorStyle: ColorStyle,
    val useExperimentalFeatures: Boolean,
    val notificationsEnabled: Boolean,
)

enum class ThemeBrand {
    DEFAULT, ANDROID
}

enum class DarkThemeConfig {
    FOLLOW_SYSTEM, LIGHT, DARK
}

/** How strongly a conference's colours are applied to its theme. */
enum class ColorStyle {
    /** Muted, close to Material's default system colours. */
    SUBTLE,

    /** More of the conference colour in accents such as chips, tabs and buttons. */
    VIBRANT,

    /** The conference colour used as-is in containers. */
    EXACT;

    companion object {
        val Default = VIBRANT

        fun fromString(value: String?): ColorStyle =
            entries.firstOrNull { it.name == value } ?: Default
    }
}

interface SettingsComponent {

    val developerSettings: StateFlow<DeveloperSettings?>
    val userEditableSettings: StateFlow<UserEditableSettings?>
    val applicationInfo: ApplicationInfo

    fun updateDarkThemeConfig(darkThemeConfig: DarkThemeConfig)
    fun updateColorStyle(colorStyle: ColorStyle)
    fun updateUseExperimentalFeatures(value: Boolean)
    fun updateNotificationsEnabled(value: Boolean)
    fun updateForceEnableAssistant(value: Boolean)
    fun updateSlowLiveryLoading(value: Boolean)
    fun updateDeveloperMode(enabled: Boolean)
    fun enableDeveloperMode()
    fun sendNotifications()
    val supportsNotifications: Boolean
}

@OptIn(ExperimentalSettingsApi::class)
class DefaultSettingsComponent(
    componentContext: ComponentContext,
    private val appSettings: AppSettings,
    private val authentication: Authentication,
    private val notificationSender: NotificationSender?,
) : SettingsComponent, KoinComponent, ComponentContext by componentContext {

    private val coroutineScope = coroutineScope()
    private val settings = appSettings.settings
    override val applicationInfo: ApplicationInfo by inject()

    override val developerSettings: StateFlow<DeveloperSettings?> = appSettings.developerModeFlow().flatMapLatest { devMode ->
        if (!devMode) {
            flowOf(null)
        } else {
            combine(
                authentication.currentUser.map { user -> user?.token(false) },
                appSettings.forceEnableAssistantFlow,
                appSettings.slowLiveryLoadingFlow,
            ) { token, forceEnable, slowLivery ->
                DeveloperSettings(token = token, forceEnableAssistant = forceEnable, slowLiveryLoading = slowLivery)
            }
        }
    }.stateIn(
        scope = coroutineScope,
        started = SharingStarted.Eagerly,
        initialValue = null,
    )

    override val userEditableSettings: StateFlow<UserEditableSettings?> =
        combine(
            settings.getStringFlow(darkThemeConfigKey, DarkThemeConfig.FOLLOW_SYSTEM.toString()),
            settings.getStringFlow(colorStyleKey, ColorStyle.Default.name),
            appSettings.experimentalFeaturesEnabledFlow,
            appSettings.notificationsEnabledFlow,
        ) { darkThemeConfig, colorStyle, useExperimentalFeatures, useNotifications ->
            UserEditableSettings(
                useExperimentalFeatures = useExperimentalFeatures,
                darkThemeConfig = DarkThemeConfig.valueOf(darkThemeConfig),
                colorStyle = ColorStyle.fromString(colorStyle),
                notificationsEnabled = useNotifications
            )
        }.stateIn(
            scope = coroutineScope,
            started = SharingStarted.Eagerly,
            initialValue = null,
        )

    override fun updateDarkThemeConfig(darkThemeConfig: DarkThemeConfig) {
        coroutineScope.launch {
            settings.putString(darkThemeConfigKey, darkThemeConfig.toString())
        }
    }

    override fun updateColorStyle(colorStyle: ColorStyle) {
        coroutineScope.launch {
            settings.putString(colorStyleKey, colorStyle.name)
        }
    }

    override fun updateUseExperimentalFeatures(value: Boolean) {
        coroutineScope.launch {
            appSettings.setExperimentalFeaturesEnabled(value)
        }
    }

    override fun updateNotificationsEnabled(value: Boolean) {
        coroutineScope.launch {
            appSettings.setNotificationsEnabled(value)
            notificationSender?.updateSchedule(value)
        }
    }

    override fun updateForceEnableAssistant(value: Boolean) {
        coroutineScope.launch {
            appSettings.setForceEnableAssistant(value)
        }
    }

    override fun updateSlowLiveryLoading(value: Boolean) {
        coroutineScope.launch {
            appSettings.setSlowLiveryLoading(value)
        }
    }

    override fun updateDeveloperMode(enabled: Boolean) {
        coroutineScope.launch {
            appSettings.setDeveloperMode(enabled)
            if (!enabled) {
                appSettings.setExperimentalFeaturesEnabled(false)
                appSettings.setForceEnableAssistant(false)
                appSettings.setSlowLiveryLoading(false)
            }
        }
    }

    override fun enableDeveloperMode() {
        coroutineScope.launch {
            appSettings.setDeveloperMode(true)
        }
    }

    override fun sendNotifications() {
        coroutineScope.launch {
            notificationSender?.sendNotification(NotificationSender.AllBookmarked)
        }
    }

    override val supportsNotifications: Boolean
        get() = notificationSender != null

    companion object {
        const val darkThemeConfigKey = "darkThemeConfigKey"
        const val colorStyleKey = "colorStyleKey"
    }
}
