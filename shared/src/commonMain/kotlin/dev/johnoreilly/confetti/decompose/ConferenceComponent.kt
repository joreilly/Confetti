package dev.johnoreilly.confetti.decompose

import com.arkivanov.decompose.Cancellation
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.bringToFront
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.navigate
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.push
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackHandlerOwner
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.ConferenceComponent.Child
import kotlinx.serialization.Serializable
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

interface ConferenceComponent : BackHandlerOwner {

    val stack: Value<ChildStack<*, Child>>
    val conference: String
    val conferenceThemeColor: String?

    fun currentHomeTab(): HomeTab =
        (stack.value.active.instance as? Child.Home)?.component?.currentTab() ?: HomeTab.Sessions

    fun onBackClicked()
    fun onBackClicked(toIndex: Int)

    /** Calls [observer] with the page shown, now and each time it changes. */
    fun observePage(observer: (ConferencePage) -> Unit): Cancellation

    /** Goes to [page]: back to it when it is under the current one, or on to it. */
    fun showPage(page: ConferencePage)

    sealed class Child {
        class Home(val component: HomeComponent) : Child()
        class SessionDetails(val sessionId: String, val component: SessionDetailsComponent) : Child()
        class SpeakerDetails(val speakerId: String, val component: SpeakerDetailsComponent) : Child()
        class Settings(val component: SettingsComponent?) : Child()
        class Agent(val component: ConferenceAgentComponent) : Child()
        class Venue(val component: VenueComponent) : Child()
        class Search(val component: SearchComponent) : Child()
    }
}

@AssistedInject
class DefaultConferenceComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted private val user: User?,
    @Assisted override val conference: String,
    @Assisted override val conferenceThemeColor: String?,
    @Assisted private val onSwitchConference: () -> Unit,
    @Assisted private val onSignOut: () -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    @Assisted private val settingsComponent: SettingsComponent?,
    @Assisted initialPage: ConferencePage,
    private val homeFactory: DefaultHomeComponent.Factory,
    private val sessionDetailsFactory: DefaultSessionDetailsComponent.Factory,
    private val speakerDetailsFactory: DefaultSpeakerDetailsComponent.Factory,
    private val agentFactory: DefaultConferenceAgentComponent.Factory,
    private val venueFactory: DefaultVenueComponent.Factory,
    private val searchFactory: DefaultSearchComponent.Factory,
) : ConferenceComponent, ComponentContext by componentContext {
    private val navigation = StackNavigation<Config>()
    private val initialTab = (initialPage as? ConferencePage.Home)?.tab ?: HomeTab.Sessions

    override val stack: Value<ChildStack<*, Child>> =
        childStack(
            source = navigation,
            serializer = Config.serializer(),
            initialStack = {
                listOf(Config.Home, initialPage.toConfig()).distinct()
            },
            handleBackButton = true,
            childFactory = ::child,
        )

    private fun child(config: Config, componentContext: ComponentContext): Child =
        when (config) {
            is Config.Home ->
                Child.Home(
                    homeFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                        user = user,
                        onSwitchConference = onSwitchConference,
                        onSessionSelected = { navigation.push(Config.SessionDetails(sessionId = it)) },
                        onSpeakerSelected = { navigation.push(Config.SpeakerDetails(speakerId = it)) },
                        onSignIn = onSignIn,
                        onSignOut = onSignOut,
                        onShowSettings = { navigation.push(Config.Settings) },
                        onShowAgent = { navigation.push(Config.Agent) },
                        onVenueSelected = { navigation.push(Config.Venue) },
                        onShowSearch = { navigation.push(Config.Search) },
                        initialTab = initialTab,
                    )
                )

            is Config.SessionDetails ->
                Child.SessionDetails(
                    config.sessionId,
                    sessionDetailsFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                        sessionId = config.sessionId,
                        user = user,
                        onFinished = navigation::pop,
                        onSignIn = onSignIn,
                        onSpeakerSelected = { navigation.bringToFront(Config.SpeakerDetails(speakerId = it)) },
                        onVenueSelected = { navigation.bringToFront(Config.Venue) },
                    )
                )

            is Config.SpeakerDetails ->
                Child.SpeakerDetails(
                    config.speakerId,
                    speakerDetailsFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                        speakerId = config.speakerId,
                        user = user,
                        onSessionSelected = { navigation.bringToFront(Config.SessionDetails(sessionId = it)) },
                        onSignIn = onSignIn,
                        onFinished = navigation::pop,
                    )
                )

            is Config.Settings -> Child.Settings(settingsComponent)

            is Config.Agent ->
                Child.Agent(
                    agentFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                        user = user,
                        onSessionSelected = { navigation.push(Config.SessionDetails(sessionId = it)) },
                        onSpeakerSelected = { navigation.push(Config.SpeakerDetails(speakerId = it)) },
                    )
                )

            is Config.Venue ->
                Child.Venue(
                    venueFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                    )
                )

            is Config.Search ->
                Child.Search(
                    searchFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                        user = user,
                        onSessionSelected = { navigation.push(Config.SessionDetails(sessionId = it)) },
                        onSpeakerSelected = { navigation.push(Config.SpeakerDetails(speakerId = it)) },
                        onSignIn = onSignIn,
                    )
                )
        }

    override fun onBackClicked() {
        navigation.pop()
    }

    override fun onBackClicked(toIndex: Int) {
        navigation.navigate { it.take(toIndex + 1) }
    }

    override fun observePage(observer: (ConferencePage) -> Unit): Cancellation =
        stack.observeActive { active ->
            val config = active.configuration as Config
            when (val child = active.instance) {
                is Child.Home -> child.component.stack.subscribe {
                    observer(ConferencePage.Home(child.component.currentTab()))
                }
                else -> {
                    observer(config.toPage())
                    null
                }
            }
        }

    override fun showPage(page: ConferencePage) {
        if (page is ConferencePage.Home) {
            // The tab first: while a page covers it, only the move back to it is seen as a change.
            val home = stack.value.items.firstNotNullOfOrNull { (it.instance as? Child.Home)?.component }
            if (home != null && home.currentTab() != page.tab) home.showTab(page.tab)
        }
        val config = page.toConfig()
        navigation.navigate { stack ->
            val index = stack.indexOf(config)
            if (index >= 0) stack.take(index + 1) else stack + config
        }
    }

    private fun ConferencePage.toConfig(): Config = when (this) {
        is ConferencePage.Home -> Config.Home
        is ConferencePage.Session -> Config.SessionDetails(sessionId = id)
        is ConferencePage.Speaker -> Config.SpeakerDetails(speakerId = id)
        ConferencePage.Settings -> Config.Settings
        ConferencePage.Assistant -> Config.Agent
        ConferencePage.Venue -> Config.Venue
        ConferencePage.Search -> Config.Search
    }

    private fun Config.toPage(): ConferencePage = when (this) {
        Config.Home -> ConferencePage.Home()
        is Config.SessionDetails -> ConferencePage.Session(sessionId)
        is Config.SpeakerDetails -> ConferencePage.Speaker(speakerId)
        Config.Settings -> ConferencePage.Settings
        Config.Agent -> ConferencePage.Assistant
        Config.Venue -> ConferencePage.Venue
        Config.Search -> ConferencePage.Search
    }

    @Serializable
    private sealed class Config {
        @Serializable
        data object Home : Config()

        @Serializable
        data class SessionDetails(val sessionId: String) : Config()

        @Serializable
        data class SpeakerDetails(val speakerId: String) : Config()

        @Serializable
        data object Settings : Config()

        @Serializable
        data object Agent : Config()

        @Serializable
        data object Venue : Config()

        @Serializable
        data object Search : Config()
    }

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            user: User?,
            conference: String,
            conferenceThemeColor: String?,
            onSwitchConference: () -> Unit,
            onSignOut: () -> Unit,
            onSignIn: () -> Unit,
            settingsComponent: SettingsComponent?,
            initialPage: ConferencePage = ConferencePage.Home(),
        ): DefaultConferenceComponent
    }
}
