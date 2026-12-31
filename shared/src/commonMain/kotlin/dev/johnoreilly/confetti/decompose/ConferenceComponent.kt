package dev.johnoreilly.confetti.decompose

import com.arkivanov.decompose.Cancellation
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.panels.ChildPanels
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.arkivanov.decompose.router.panels.Panels
import com.arkivanov.decompose.router.panels.PanelsNavigation
import com.arkivanov.decompose.router.panels.activateDetails
import com.arkivanov.decompose.router.panels.childPanels
import com.arkivanov.decompose.router.panels.dismissDetails
import com.arkivanov.decompose.router.panels.setMode
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.backhandler.BackHandlerOwner
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.ConferenceComponent.Child
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlinx.serialization.ExperimentalSerializationApi

/** A conference's lists, and the pages opened from them: Decompose's main and details panels. */
@OptIn(ExperimentalDecomposeApi::class)
typealias ConferencePanes = ChildPanels<ConferencePage, PaneComponent, ConferencePage, PaneComponent, Nothing, Nothing>

@OptIn(ExperimentalDecomposeApi::class)
interface ConferenceComponent : BackHandlerOwner {

    val panes: Value<ConferencePanes>
    val conference: String
    val conferenceThemeColor: String?

    fun currentHomeTab(): HomeTab =
        (panes.value.main.instance.stack.value.active.instance as? Child.Home)?.component?.currentTab()
            ?: HomeTab.Sessions

    /** Whether the window has room for a list and what was opened from it, side by side. */
    fun setTwoPanes(twoPanes: Boolean)

    fun onBackClicked()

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

@OptIn(ExperimentalDecomposeApi::class, ExperimentalSerializationApi::class)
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

    private val navigation = PanelsNavigation<ConferencePage, ConferencePage, Nothing>()
    private val initialTab = (initialPage as? ConferencePage.Home)?.tab ?: HomeTab.Sessions

    // Both panes' back is handled here, for the interface to put its back gesture over this one callback.
    private val backCallback = BackCallback(isEnabled = false, onBack = ::onBackClicked)

    override val panes: Value<ConferencePanes> =
        childPanels(
            source = navigation,
            serializers = ConferencePage.serializer() to ConferencePage.serializer(),
            initialPanels = {
                Panels(main = ConferencePage.Home(), details = initialPage.takeIf { it.isDetail })
            },
            handleBackButton = false,
            mainFactory = { home, context ->
                PaneComponent(
                    componentContext = context,
                    initialPages = listOfNotNull(home, initialPage.takeUnless { it.isDetail || it is ConferencePage.Home }),
                    childFactory = ::child,
                )
            },
            detailsFactory = { page, context ->
                PaneComponent(componentContext = context, initialPages = listOf(page), childFactory = ::child)
            },
        )

    private val lists: PaneComponent get() = panes.value.main.instance
    private val details: PaneComponent? get() = panes.value.details?.instance

    init {
        backHandler.register(backCallback)
        panes.subscribe { updateBackCallback() }
        lists.stack.subscribe { updateBackCallback() }
    }

    private fun updateBackCallback() {
        val panes = panes.value
        backCallback.isEnabled = panes.details != null || lists.stack.value.backStack.isNotEmpty()
        // Before the list, and its home page's tabs, when that is live beside the details.
        backCallback.priority = if (panes.details != null && panes.mode == ChildPanelsMode.DUAL) 1 else 0
    }

    private fun child(page: ConferencePage, componentContext: ComponentContext): Child =
        when (page) {
            is ConferencePage.Home ->
                Child.Home(
                    homeFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                        user = user,
                        onSwitchConference = onSwitchConference,
                        onSessionSelected = { openFromList(ConferencePage.Session(it)) },
                        onSpeakerSelected = { openFromList(ConferencePage.Speaker(it)) },
                        onSignIn = onSignIn,
                        onSignOut = onSignOut,
                        onShowSettings = { openFromList(ConferencePage.Settings) },
                        onShowAgent = { openFromList(ConferencePage.Assistant) },
                        onVenueSelected = { openFromList(ConferencePage.Venue) },
                        onShowSearch = { openFromList(ConferencePage.Search) },
                        initialTab = initialTab,
                    )
                )

            ConferencePage.Assistant ->
                Child.Agent(
                    agentFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                        user = user,
                        onSessionSelected = { openFromList(ConferencePage.Session(it)) },
                        onSpeakerSelected = { openFromList(ConferencePage.Speaker(it)) },
                    )
                )

            ConferencePage.Search ->
                Child.Search(
                    searchFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                        user = user,
                        onSessionSelected = { openFromList(ConferencePage.Session(it)) },
                        onSpeakerSelected = { openFromList(ConferencePage.Speaker(it)) },
                        onSignIn = onSignIn,
                    )
                )

            is ConferencePage.Session ->
                Child.SessionDetails(
                    page.id,
                    sessionDetailsFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                        sessionId = page.id,
                        user = user,
                        onFinished = ::onBackClicked,
                        onSignIn = onSignIn,
                        onSpeakerSelected = { details?.open(ConferencePage.Speaker(it)) },
                        onVenueSelected = { details?.open(ConferencePage.Venue) },
                    )
                )

            is ConferencePage.Speaker ->
                Child.SpeakerDetails(
                    page.id,
                    speakerDetailsFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                        speakerId = page.id,
                        user = user,
                        onSessionSelected = { details?.open(ConferencePage.Session(it)) },
                        onSignIn = onSignIn,
                        onFinished = ::onBackClicked,
                    )
                )

            ConferencePage.Settings -> Child.Settings(settingsComponent)

            ConferencePage.Venue ->
                Child.Venue(
                    venueFactory.create(
                        componentContext = componentContext,
                        conference = conference,
                    )
                )
        }

    /** Opens [page] from the list shown: beside or over it, in place of what was last opened from it. */
    private fun openFromList(page: ConferencePage) {
        val details = details
        when {
            !page.isDetail -> {
                // The list first: while details are shown, only closing them is seen as a change.
                lists.open(page)
                navigation.dismissDetails()
            }
            details != null -> details.replaceAll(page)
            else -> navigation.activateDetails(page)
        }
    }

    override fun setTwoPanes(twoPanes: Boolean) {
        navigation.setMode(if (twoPanes) ChildPanelsMode.DUAL else ChildPanelsMode.SINGLE)
    }

    override fun onBackClicked() {
        val details = details
        when {
            details == null -> lists.back()
            !details.back() -> navigation.dismissDetails()
        }
    }

    override fun observePage(observer: (ConferencePage) -> Unit): Cancellation {
        var shown: PaneComponent? = null
        var inner: Cancellation? = null
        val outer = panes.subscribe { panes ->
            val pane = panes.details?.instance ?: panes.main.instance
            if (pane !== shown) {
                shown = pane
                inner?.cancel()
                inner = pane.observePage(observer)
            }
        }
        return Cancellation {
            outer.cancel()
            inner?.cancel()
        }
    }

    override fun showPage(page: ConferencePage) {
        val details = details
        when {
            !page.isDetail -> {
                // The list first: while a page covers it, only the move back to it is seen as a change.
                lists.show(page)
                navigation.dismissDetails()
            }
            details != null -> details.show(page)
            else -> navigation.activateDetails(page)
        }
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
