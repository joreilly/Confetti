@file:OptIn(ExperimentalSettingsApi::class, ExperimentalCoroutinesApi::class)

package dev.johnoreilly.confetti.decompose

import com.arkivanov.decompose.ComponentContext
import com.russhwolf.settings.ExperimentalSettingsApi
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.LiveryPreview
import dev.johnoreilly.confetti.agent.AssistantEngine
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Clock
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
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

data class DeveloperSettings(
    val token: String?,
    val forceEnableAssistant: Boolean,
    val slowLiveryLoading: Boolean = false,
    /** Livery on or off whatever Remote Config says; null follows Remote Config's `livery_enabled`. */
    val liveryEnabledOverride: Boolean? = null,
    /** A pull request's templates in place of the published ones, while active. */
    val liveryPreview: LiveryPreview? = null,
    /** Forces a seasonal Livery variant/theme on (e.g. "halloween"), or null for the calendar. */
    val liveryForcedSeason: String? = null,
    /** Seasonal variants/themes discovered from the loaded Livery catalogs. */
    val liverySeasonalVariants: List<String> = emptyList(),
    /** What answers the assistant's questions; null where the platform offers no choice. */
    val assistantEngine: AssistantEngine? = null,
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
    fun updateAssistantEngine(value: AssistantEngine)
    fun updateSlowLiveryLoading(value: Boolean)
    fun updateLiveryEnabledOverride(value: Boolean?)
    fun updateLiveryForcedSeason(season: String?)
    /** Fetches every conference's designs now; [liveryRefreshStatus] says what came of it. */
    fun refreshLiveryDesigns()
    /** What the last [refreshLiveryDesigns] did: null before one, "Refreshing…" while it runs. */
    val liveryRefreshStatus: StateFlow<String?>
    /** Draws [pullRequest]'s templates for [LiveryPreview.DURATION_MS]. */
    fun startLiveryPreview(pullRequest: Int)
    fun endLiveryPreview()
    fun updateDeveloperMode(enabled: Boolean)
    fun enableDeveloperMode()
    fun sendNotifications()
    val supportsNotifications: Boolean
}

@OptIn(ExperimentalSettingsApi::class)
@AssistedInject
class DefaultSettingsComponent(
    @Assisted componentContext: ComponentContext,
    private val appSettings: AppSettings,
    private val authentication: Authentication,
    private val notificationSender: NotificationSender,
    override val applicationInfo: ApplicationInfo,
    private val components: ConferenceComponents,
    conferenceAssistant: ConferenceAssistant?,
) : SettingsComponent, ComponentContext by componentContext {
    private val coroutineScope = coroutineScope()
    private val settings = appSettings.settings
    private val offersEngines = conferenceAssistant?.offersEngines == true
    private val _liverySeasonalVariants = MutableStateFlow<List<String>>(emptyList())

    override val developerSettings: StateFlow<DeveloperSettings?> = appSettings.developerModeFlow().flatMapLatest { devMode ->
        if (!devMode) {
            flowOf(null)
        } else {
            coroutineScope.launch {
                _liverySeasonalVariants.value = runCatching { components.availableSeasonalVariants() }.getOrDefault(emptyList())
            }
            combine(
                authentication.currentUser.map { user -> user?.token(false) },
                appSettings.forceEnableAssistantFlow,
                appSettings.liveryDevSettingsFlow,
                _liverySeasonalVariants,
                appSettings.assistantEngineFlow,
            ) { token, forceEnable, livery, variants, engine ->
                DeveloperSettings(
                    token = token,
                    forceEnableAssistant = forceEnable,
                    slowLiveryLoading = livery.slowLoading,
                    liveryEnabledOverride = livery.enabledOverride,
                    liveryPreview = livery.preview?.takeIf { it.isActive(Clock.System.now().toEpochMilliseconds()) },
                    liveryForcedSeason = livery.forcedSeason,
                    liverySeasonalVariants = variants,
                    assistantEngine = engine.takeIf { offersEngines },
                )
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
            notificationSender.updateSchedule(value)
        }
    }

    override fun updateForceEnableAssistant(value: Boolean) {
        coroutineScope.launch {
            appSettings.setForceEnableAssistant(value)
        }
    }

    override fun updateAssistantEngine(value: AssistantEngine) {
        coroutineScope.launch {
            appSettings.setAssistantEngine(value)
        }
    }

    override fun updateSlowLiveryLoading(value: Boolean) {
        coroutineScope.launch {
            appSettings.setSlowLiveryLoading(value)
        }
    }

    override fun updateLiveryEnabledOverride(value: Boolean?) {
        coroutineScope.launch {
            appSettings.setLiveryEnabledOverride(value)
        }
    }


    private val _liveryRefreshStatus = MutableStateFlow<String?>(null)
    override val liveryRefreshStatus: StateFlow<String?> = _liveryRefreshStatus.asStateFlow()

    override fun refreshLiveryDesigns() {
        coroutineScope.launch {
            _liveryRefreshStatus.value = "Refreshing…"
            _liveryRefreshStatus.value = runCatching { components.refreshDesigns() ?: "Livery isn't drawing: nothing to refresh" }
                .getOrElse { "Failed: ${it.message}" }
            _liverySeasonalVariants.value = runCatching { components.availableSeasonalVariants() }.getOrDefault(emptyList())
        }
    }

    override fun startLiveryPreview(pullRequest: Int) {
        coroutineScope.launch {
            appSettings.setLiveryPreview(LiveryPreview(pullRequest, Clock.System.now().toEpochMilliseconds() + LiveryPreview.DURATION_MS))
        }
    }

    override fun endLiveryPreview() {
        coroutineScope.launch {
            appSettings.setLiveryPreview(null)
        }
    }

    override fun updateLiveryForcedSeason(season: String?) {
        coroutineScope.launch {
            appSettings.setLiveryForcedSeason(season)
        }
    }

    override fun updateDeveloperMode(enabled: Boolean) {
        coroutineScope.launch {
            appSettings.setDeveloperMode(enabled)
            if (!enabled) {
                appSettings.setExperimentalFeaturesEnabled(false)
                appSettings.setForceEnableAssistant(false)
                appSettings.setAssistantEngine(AssistantEngine.Default)
                appSettings.clearLiveryDevSettings()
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
            notificationSender.sendNotification(NotificationSender.AllBookmarked)
        }
    }

    override val supportsNotifications: Boolean
        get() = true

    companion object {
        const val darkThemeConfigKey = "darkThemeConfigKey"
        const val colorStyleKey = "colorStyleKey"
    }

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
        ): DefaultSettingsComponent
    }
}
