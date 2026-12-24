package dev.johnoreilly.confetti.decompose

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.bringToFront
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.childContext
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.HomeComponent.Child
import kotlinx.serialization.Serializable
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.utils.DateService
import dev.johnoreilly.confetti.utils.createCurrentLocalDateTimeFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

@Serializable
enum class HomeTab {
    Sessions,
    Speakers,
    Bookmarks,
    Account,
}

interface HomeComponent {

    val conference: String
    val user: User?
    val stack: Value<ChildStack<*, Child>>
    val upcomingBookmarksCount: Flow<Int>

    fun currentTab(): HomeTab = when (stack.value.active.instance) {
        is Child.Sessions -> HomeTab.Sessions
        is Child.Speakers -> HomeTab.Speakers
        is Child.Bookmarks -> HomeTab.Bookmarks
        is Child.Account -> HomeTab.Account
    }

    fun showTab(tab: HomeTab) = when (tab) {
        HomeTab.Sessions -> onSessionsTabClicked()
        HomeTab.Speakers -> onSpeakersTabClicked()
        HomeTab.Bookmarks -> onBookmarksTabClicked()
        HomeTab.Account -> onAccountTabClicked()
    }

    suspend fun isAgentEnabled(): Boolean
    fun onSessionsTabClicked()
    fun onSpeakersTabClicked()
    fun onBookmarksTabClicked()
    fun onAccountTabClicked()
    fun onSearchClicked()
    fun onSwitchConferenceClicked()
    fun onAgentClicked()
    fun onSignInClicked()
    fun onSignOutClicked()
    fun onShowSettingsClicked()
    fun onBackClicked()

    sealed class Child {
        class Sessions(val component: SessionsComponent) : Child()
        class Speakers(val component: SpeakersComponent) : Child()
        class Bookmarks(val component: BookmarksComponent) : Child()
        class Account(val component: AccountComponent) : Child()
    }
}

class DefaultHomeComponent(
    componentContext: ComponentContext,
    override val conference: String,
    override val user: User?,
    private val onSwitchConference: () -> Unit,
    private val onSessionSelected: (id: String) -> Unit,
    private val onSpeakerSelected: (id: String) -> Unit,
    private val onSignIn: () -> Unit,
    private val onSignOut: () -> Unit,
    private val onShowSettings: () -> Unit,
    private val onShowAgent: () -> Unit,
    private val onVenueSelected: () -> Unit,
    private val onShowSearch: () -> Unit,
    initialTab: HomeTab = HomeTab.Sessions,
) : HomeComponent, KoinComponent, ComponentContext by componentContext {

    private val dateService: DateService by inject()

    private val sessionsComponent =
        SessionsSimpleComponent(
            componentContext = childContext("HomeSessions"),
            conference = conference,
            user = user,
        )

    private val loadedSessions = sessionsComponent
        .uiState
        .filterIsInstance<SessionsUiState.Success>()

    private val bookmarks = loadedSessions
        .map { state -> state.bookmarks }

    private val sessions = loadedSessions
        .map { state ->
            state
                .sessionsByStartTimeList
                .flatMap { sessions -> sessions.values }
                .flatten()
        }
        .combine(bookmarks) { sessions, bookmarks ->
            sessions.filter { session -> session.id in bookmarks }
        }

    private val currentDateTimeFlow = dateService
        .createCurrentLocalDateTimeFlow()

    override val upcomingBookmarksCount: Flow<Int> = sessions
        .combine(currentDateTimeFlow) { sessions, now ->
            sessions.count { session -> session.endsAt >= now }
        }
        .flowOn(Dispatchers.Default)

    private val navigation = StackNavigation<Config>()

    override val stack: Value<ChildStack<*, Child>> =
        childStack(
            source = navigation,
            serializer = Config.serializer(),
            initialStack = {
                val targetConfig = when (initialTab) {
                    HomeTab.Sessions -> Config.Sessions
                    HomeTab.Speakers -> Config.Speakers
                    HomeTab.Bookmarks -> Config.Bookmarks
                    HomeTab.Account -> Config.Account
                }
                if (targetConfig == Config.Sessions) {
                    listOf(Config.Sessions)
                } else {
                    listOf(Config.Sessions, targetConfig)
                }
            },
            handleBackButton = true,
            childFactory = ::child,
        )

    private fun child(config: Config, componentContext: ComponentContext): Child =
        when (config) {
            Config.Sessions ->
                Child.Sessions(
                    DefaultSessionsComponent(
                        componentContext = componentContext,
                        conference = conference,
                        user = user,
                        onSessionSelected = onSessionSelected,
                        onSignIn = onSignIn,
                        persistTrackSelection = true,
                        onSpeakerSelected = onSpeakerSelected,
                    )
                )

            Config.Speakers ->
                Child.Speakers(
                    DefaultSpeakersComponent(
                        componentContext = componentContext,
                        conference = conference,
                        onSpeakerSelected = onSpeakerSelected,
                    )
                )

            Config.Bookmarks ->
                Child.Bookmarks(
                    DefaultBookmarksComponent(
                        componentContext = componentContext,
                        conference = conference,
                        user = user,
                        onSessionSelected = onSessionSelected,
                        onSignIn = onSignIn,
                        onSpeakerSelected = onSpeakerSelected,
                    )
                )

            Config.Account ->
                Child.Account(
                    DefaultAccountComponent(
                        componentContext = componentContext,
                        conference = conference,
                        user = user,
                        onVenueSelected = onVenueSelected,
                        onSwitchConference = onSwitchConference,
                        onShowSettings = onShowSettings,
                        onSignIn = onSignIn,
                        onSignOut = onSignOut,
                    )
                )
        }

    override suspend fun isAgentEnabled(): Boolean {
        val appSettings: AppSettings by inject()
        val forceEnable = appSettings.settings.getBoolean(AppSettings.FORCE_ENABLE_ASSISTANT, false)
        if (forceEnable) return true
        val assistant = getKoin().getOrNull<ConferenceAssistant>() ?: return false
        return assistant.availability() !is ConferenceAssistant.Availability.Unavailable
    }

    override fun onSessionsTabClicked() {
        navigation.bringToFront(Config.Sessions)
    }

    override fun onSpeakersTabClicked() {
        navigation.bringToFront(Config.Speakers)
    }

    override fun onBookmarksTabClicked() {
        navigation.bringToFront(Config.Bookmarks)
    }

    override fun onAccountTabClicked() {
        navigation.bringToFront(Config.Account)
    }

    override fun onSearchClicked() {
        onShowSearch()
    }

    override fun onSwitchConferenceClicked() {
        onSwitchConference()
    }

    override fun onAgentClicked() {
        onShowAgent()
    }

    override fun onSignInClicked() {
        onSignIn()
    }

    override fun onSignOutClicked() {
        onSignOut()
    }

    override fun onShowSettingsClicked() {
        onShowSettings()
    }

    override fun onBackClicked() {
        navigation.pop()
    }

    @Serializable
    private sealed class Config {
        @Serializable
        data object Sessions : Config()

        @Serializable
        data object Speakers : Config()

        @Serializable
        data object Bookmarks : Config()

        @Serializable
        data object Account : Config()
    }
}
