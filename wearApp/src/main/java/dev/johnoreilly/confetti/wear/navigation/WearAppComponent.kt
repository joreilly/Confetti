@file:OptIn(ExperimentalHorologistApi::class)

package dev.johnoreilly.confetti.wear.navigation

import android.content.Intent
import android.util.Log
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.navigate
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.push
import com.arkivanov.decompose.router.stack.replaceAll
import com.arkivanov.decompose.value.Value
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.datalayer.watch.WearDataLayerAppHelper
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.coroutineScope
import dev.johnoreilly.confetti.wear.AppUiState
import dev.johnoreilly.confetti.wear.components.WearComponents
import dev.johnoreilly.confetti.wear.settings.PhoneRequests
import dev.johnoreilly.confetti.wear.settings.PhoneSettingsSync
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import dev.johnoreilly.confetti.decompose.DefaultConferencesComponent
import dev.johnoreilly.confetti.decompose.DefaultSessionDetailsComponent
import dev.johnoreilly.confetti.decompose.DefaultSpeakerDetailsComponent
import dev.johnoreilly.confetti.wear.bookmarks.DefaultBookmarksComponent
import dev.johnoreilly.confetti.wear.home.DefaultHomeComponent
import dev.johnoreilly.confetti.wear.sessions.DefaultConferenceSessionsComponent
import dev.johnoreilly.confetti.wear.settings.DefaultSettingsComponent
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject


interface WearAppComponent {
    val config: Config

    val stack: Value<ChildStack<Config, Child>>

    val appState: StateFlow<AppUiState?>

    val isWaitingOnThemeOrData: Boolean

    fun navigateUp()

    fun handleDeeplink(intent: Intent): Boolean

    fun onUserChanged(uid: String?)

    fun showConferences()

    fun showConference(conference: String)

    fun navigateTo(config: Config)
    suspend fun waitForConference(): String
}

@AssistedInject
class DefaultWearAppComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted intent: Intent,
    @Assisted val onSignOut: () -> Unit,
    @Assisted val onSignIn: () -> Unit,
    private val authentication: Authentication,
    internal val repository: ConfettiRepository,
    val phoneSettingsSync: PhoneSettingsSync,
    private val wearAppHelper: WearDataLayerAppHelper,
    internal val phoneRequests: PhoneRequests,
    private val components: WearComponents,
    internal val conferencesFactory: DefaultConferencesComponent.Factory,
    internal val conferenceSessionsFactory: DefaultConferenceSessionsComponent.Factory,
    internal val sessionDetailsFactory: DefaultSessionDetailsComponent.Factory,
    internal val speakerDetailsFactory: DefaultSpeakerDetailsComponent.Factory,
    internal val settingsFactory: DefaultSettingsComponent.Factory,
    internal val homeFactory: DefaultHomeComponent.Factory,
    internal val bookmarksFactory: DefaultBookmarksComponent.Factory,
) : WearAppComponent, ComponentContext by componentContext {
    internal val coroutineScope = coroutineScope()
    internal val navigation = StackNavigation<Config>()

    override val appState: StateFlow<AppUiState?> = combine(
        phoneSettingsSync.conferenceFlow,
        authentication.currentUser,
    ) { conferenceData, user ->
        AppUiState(
            defaultConference = conferenceData.conference,
            user = user,
            seedColor = conferenceData.colorScheme
        )
    }.stateIn(
            coroutineScope, SharingStarted.Eagerly, null
        )

    override suspend fun waitForConference(): String {
        val conference = appState.filterNotNull().map { it.defaultConference }.firstOrNull()

        // Workaround to avoid failure on robolectric
        if (wearAppHelper.isAvailable()) {
            if (conference == null) {
                wearAppHelper.markSetupNoLongerComplete()
            } else {
                wearAppHelper.markSetupComplete()
            }
        } else {
            Log.w("WearAppComponent", "WearDataLayerAppHelper not available")
        }

        return conference ?: AppSettings.CONFERENCE_NOT_SET
    }

    override val isWaitingOnThemeOrData: Boolean
        get() = config is Config.Loading || appState.value == null

    internal val user: User? get() = authentication.currentUser.value

    override val config: Config
        get() = stack.value.active.configuration

    override val stack: Value<ChildStack<Config, Child>> = childStack(
        source = navigation,
        serializer = Config.serializer(),
        initialStack = { initialConfig(intent) },
        handleBackButton = true,
        childFactory = this::buildChild,
    )

    private fun initialConfig(intent: Intent) = (deeplinkStack(intent) ?: listOf(Config.Loading))

    init {
        coroutineScope.launch {
            authentication.currentUser.map { it?.uid }.distinctUntilChanged().collect(::onUserChanged)
        }
        coroutineScope.launch {
            phoneSettingsSync.phoneConferenceFlow.filterNotNull().collect(::followPhoneConference)
        }
    }

    /**
     * The phone's conference choice wins. When the phone picks one while the app is open (or
     * while it is still on the first-run conference list), switch to it rather than staying on
     * the previous conference until the next launch.
     */
    private fun followPhoneConference(conference: String) {
        val stack = stack.value.items.map { it.configuration }
        // Still starting: the loading screen already waits for the conference.
        if (stack.last() is Config.Loading) return
        val shown = stack.filterIsInstance<Config.ConferenceAware>().firstOrNull()?.conference
        if (shown != conference) {
            showConference(conference)
        }
    }

    override fun onUserChanged(uid: String?) {
        navigation.navigate { oldStack ->
            oldStack.map { config ->
                when (config) {
                    is Config.UserAware -> config.onUserChanged(uid = uid)
                    else -> config
                }
            }
        }
    }

    override fun showConferences() {
        navigation.replaceAll(Config.Conferences)
    }

    /** The pending [showConference], waiting for its conference's components. */
    private var opening: Job? = null

    /**
     * Opens [conference]'s home once its components are prepared (Livery's designs chosen and
     * readied, for at most [PREPARE_MS]), so the home's first frame is already in its designs: the
     * splash screen or the conference list stays up meanwhile, as the phone's splash does.
     */
    override fun showConference(conference: String) {
        // The latest choice wins: a tap and the phone's switch never both navigate.
        opening?.cancel()
        opening = coroutineScope.launch {
            // The warm outlives the wait: what it readies after PREPARE_MS still spares later frames.
            val prepared = coroutineScope.async { runCatching { components.prepare(conference) } }
            // Not ready in time: one look until the app next starts (Confetti's own), rather than
            // the home's headers and cards changing as the designs arrive.
            if (withTimeoutOrNull(PREPARE_MS) { prepared.await() } == null) components.notPreparedInTime(conference)
            navigation.replaceAll(Config.Home(uid = user?.uid, conference = conference))
        }
    }

    override fun navigateUp() {
        navigation.pop()
    }

    override fun navigateTo(config: Config) {
        navigation.push(config)
    }

    private fun buildConfig(user: String?, uri: String): Config? {
        val path = uri.substringAfter("confetti://confetti")

        return when {
            path == "/settings" -> Config.Settings
            path == "/conferences" -> Config.Conferences
            path.startsWith("/home/") -> Config.Home(user, path.substringAfter("home/"))
            path.startsWith("/sessions/") -> {
                val (conference, date) = path.substringAfter("sessions/").split("/", limit = 2)
                Config.ConferenceSessions(user, conference, LocalDate.parse(date))
            }

            path.startsWith("/session/") -> {
                val (conference, session) = path.substringAfter("session/").split("/", limit = 2)
                Config.SessionDetails(user, conference, session)
            }

            path.startsWith("/speaker/") -> {
                val (conference, speaker) = path.substringAfter("speaker/").split("/", limit = 2)
                Config.SpeakerDetails(user, conference, speaker)
            }

            path.startsWith("/bookmarks/") -> Config.Bookmarks(user, path.substringAfter("bookmarks/"))
            else -> null.also {
                Log.w("WearAppComponent", "Unhandled deeplink $uri")
            }
        }
    }

    private fun buildStack(target: Config): List<Config> {
        when (target) {
            is Config.ConferenceAware -> listOf()
            else -> listOf(target)
        }
        return listOf(target)
    }

    override fun handleDeeplink(intent: Intent): Boolean {
        val stack: List<Config>? = deeplinkStack(intent)

        if (stack != null) {
            navigation.replaceAll(*stack.toTypedArray())
        }

        return stack != null
    }

    private fun deeplinkStack(intent: Intent): List<Config>? {
        var stack: List<Config>? = null

        if (intent.action == Intent.ACTION_VIEW) {
            val uri = intent.dataString

            if (uri != null) {
                val target = buildConfig(authentication.currentUser.value?.uid, uri)

                if (target != null) {
                    stack = buildStack(target)
                }
            }
        }
        return stack
    }

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            intent: Intent,
            onSignOut: () -> Unit,
            onSignIn: () -> Unit,
        ): DefaultWearAppComponent
    }
}

/** The longest a conference's home waits for its components to be ready. */
private const val PREPARE_MS = 1_000L
