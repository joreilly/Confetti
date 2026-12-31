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
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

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

@AssistedInject
class DefaultHomeComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted override val conference: String,
    @Assisted override val user: User?,
    @Assisted private val onSwitchConference: () -> Unit,
    @Assisted private val onSessionSelected: (id: String) -> Unit,
    @Assisted private val onSpeakerSelected: (id: String) -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    @Assisted private val onSignOut: () -> Unit,
    @Assisted private val onShowSettings: () -> Unit,
    @Assisted private val onShowAgent: () -> Unit,
    @Assisted private val onVenueSelected: () -> Unit,
    @Assisted private val onShowSearch: () -> Unit,
    @Assisted initialTab: HomeTab,
    private val dateService: DateService,
    private val appSettings: AppSettings,
    private val conferenceAssistant: ConferenceAssistant?,
    sessionsFactory: SessionsSimpleComponent.Factory,
    private val sessionsTabFactory: DefaultSessionsComponent.Factory,
    private val speakersFactory: DefaultSpeakersComponent.Factory,
    private val bookmarksFactory: DefaultBookmarksComponent.Factory,
    private val accountFactory: DefaultAccountComponent.Factory,
) : HomeComponent, ComponentContext by componentContext {
    private val sessionsComponent =
        sessionsFactory.create(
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
                    sessionsTabFactory.create(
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
                    speakersFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                        onSpeakerSelected = onSpeakerSelected,
                    )
                )

            Config.Bookmarks ->
                Child.Bookmarks(
                    bookmarksFactory.create(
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
                    accountFactory.create(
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
        val forceEnable = appSettings.settings.getBoolean(AppSettings.FORCE_ENABLE_ASSISTANT, false)
        if (forceEnable) return true
        val assistant = conferenceAssistant ?: return false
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

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            conference: String,
            user: User?,
            onSwitchConference: () -> Unit,
            onSessionSelected: (id: String) -> Unit,
            onSpeakerSelected: (id: String) -> Unit,
            onSignIn: () -> Unit,
            onSignOut: () -> Unit,
            onShowSettings: () -> Unit,
            onShowAgent: () -> Unit,
            onVenueSelected: () -> Unit,
            onShowSearch: () -> Unit,
            initialTab: HomeTab = HomeTab.Sessions,
        ): DefaultHomeComponent
    }
}
