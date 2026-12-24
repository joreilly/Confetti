@file:OptIn(ExperimentalHorologistApi::class)

package dev.johnoreilly.confetti.wear.navigation

import android.content.Intent
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.savedstate.SavedState
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.datalayer.watch.WearDataLayerAppHelper
import com.google.android.horologist.networks.data.DataRequestRepository
import com.google.android.horologist.networks.data.DataUsageReport
import com.google.android.horologist.networks.data.Networks
import com.google.android.horologist.networks.status.NetworkRepository
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetConferencesQuery
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.wear.AppUiState
import dev.johnoreilly.confetti.wear.components.WearComponents
import dev.johnoreilly.confetti.wear.navigation.WearAppComponent.NetworkStatusAppState
import dev.johnoreilly.confetti.wear.settings.PhoneRequests
import dev.johnoreilly.confetti.wear.settings.PhoneSettingsSync
import dev.johnoreilly.confetti.wear.settings.WearPreferencesStore
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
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
import kotlinx.serialization.builtins.ListSerializer


interface WearAppComponent {
    val config: Config

    /** The back stack Navigation 3 displays, the screen shown last. */
    val stack: List<Config>

    val user: User?

    val appState: StateFlow<AppUiState?>
    val networkState: StateFlow<NetworkStatusAppState>

    val isWaitingOnThemeOrData: Boolean

    fun navigateUp()

    fun handleDeeplink(intent: Intent): Boolean

    fun onUserChanged(uid: String?)

    fun showConferences()

    fun showConference(conference: String)

    /** The user picked [conference] from the list. */
    fun onConferenceSelected(conference: GetConferencesQuery.Conference)

    fun navigateTo(config: Config)
    suspend fun waitForConference(): String

    data class NetworkStatusAppState(
        val networks: Networks,
        val dataUsage: DataUsageReport? = null,
    )
}

@AssistedInject
class WearAppViewModel(
    @Assisted savedStateHandle: SavedStateHandle,
    @Assisted intent: Intent,
    private val authentication: Authentication,
    private val repository: ConfettiRepository,
    val phoneSettingsSync: PhoneSettingsSync,
    val wearPreferencesStore: WearPreferencesStore,
    private val networkRepository: NetworkRepository,
    private val dataRequestRepository: DataRequestRepository,
    private val wearAppHelper: WearDataLayerAppHelper,
    private val phoneRequests: PhoneRequests,
    private val components: WearComponents,
) : ViewModel(), WearAppComponent {

    override val appState: StateFlow<AppUiState?> = combine(
        phoneSettingsSync.conferenceFlow,
        authentication.currentUser,
        wearPreferencesStore.preferences,
    ) { conferenceData, user, wearPreferences ->
        AppUiState(
            defaultConference = conferenceData.conference,
            user = user,
            wearPreferences = wearPreferences,
            seedColor = conferenceData.colorScheme
        )
    }.stateIn(
            viewModelScope, SharingStarted.Eagerly, null
        )

    override val networkState = combine(
        networkRepository.networkStatus,
        dataRequestRepository.currentPeriodUsage(),
    ) { networkStatus, currentPeriodUsage ->
        NetworkStatusAppState(networks = networkStatus, dataUsage = currentPeriodUsage)
    }.stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = NetworkStatusAppState(
                networks = networkRepository.networkStatus.value,
                dataUsage = null,
            ),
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

    override val user: User? get() = authentication.currentUser.value

    override var stack: List<Config> by mutableStateOf(
        savedStateHandle.get<SavedState>(KEY_STACK)?.let { decodeFromSavedState(stackSerializer, it) }
            ?: deeplinkStack(intent)
            ?: listOf(Config.Loading)
    )
        private set

    override val config: Config
        get() = stack.last()

    init {
        savedStateHandle.setSavedStateProvider(KEY_STACK) { encodeToSavedState(stackSerializer, stack) }

        viewModelScope.launch {
            authentication.currentUser.map { it?.uid }.distinctUntilChanged().collect(::onUserChanged)
        }
        viewModelScope.launch {
            phoneSettingsSync.phoneConferenceFlow.filterNotNull().collect(::followPhoneConference)
        }
    }

    /**
     * The phone's conference choice wins. When the phone picks one while the app is open (or
     * while it is still on the first-run conference list), switch to it rather than staying on
     * the previous conference until the next launch.
     */
    private fun followPhoneConference(conference: String) {
        // Still starting: the loading screen already waits for the conference.
        if (stack.last() is Config.Loading) return
        val shown = stack.filterIsInstance<Config.ConferenceAware>().firstOrNull()?.conference
        if (shown != conference) {
            showConference(conference)
        }
    }

    override fun onUserChanged(uid: String?) {
        stack = stack.map { config ->
            when (config) {
                is Config.UserAware -> config.onUserChanged(uid = uid)
                else -> config
            }
        }
    }

    override fun showConferences() {
        stack = listOf(Config.Conferences)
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
        opening = viewModelScope.launch {
            // The warm outlives the wait: what it readies after PREPARE_MS still spares later frames.
            val prepared = viewModelScope.async { runCatching { components.prepare(conference) } }
            // Not ready in time: one look until the app next starts (Confetti's own), rather than
            // the home's headers and cards changing as the designs arrive.
            if (withTimeoutOrNull(PREPARE_MS) { prepared.await() } == null) components.notPreparedInTime(conference)
            stack = listOf(Config.Home(uid = user?.uid, conference = conference))
        }
    }

    override fun onConferenceSelected(conference: GetConferencesQuery.Conference) {
        viewModelScope.launch {
            repository.setConference(conference = conference.id, conferenceThemeColor = conference.themeColor)
            // The phone owns the choice: ask it to switch too, so both devices agree.
            phoneRequests.setConference(conference.id, conference.themeColor)
        }
        showConference(conference = conference.id)
    }

    override fun navigateUp() {
        if (stack.size > 1) stack = stack.dropLast(1)
    }

    override fun navigateTo(config: Config) {
        // One that is already open further down moves to the front.
        stack = stack - config + config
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
        stack = deeplinkStack(intent) ?: return false
        return true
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

    private companion object {
        const val KEY_STACK = "stack"
        val stackSerializer = ListSerializer(Config.serializer())
    }

    @AssistedFactory
    interface Factory {
        fun create(
            savedStateHandle: SavedStateHandle,
            intent: Intent,
        ): WearAppViewModel
    }
}

/** The longest a conference's home waits for its components to be ready. */
private const val PREPARE_MS = 1_000L
