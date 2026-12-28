package dev.johnoreilly.confetti

import com.apollographql.apollo.ApolloClient
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.essenty.statekeeper.SerializableContainer
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import dev.johnoreilly.confetti.decompose.ConferenceComponent
import dev.johnoreilly.confetti.decompose.ConferencePage
import dev.johnoreilly.confetti.decompose.DefaultConferenceComponent
import dev.johnoreilly.confetti.decompose.HomeComponent
import dev.johnoreilly.confetti.decompose.HomeTab
import dev.johnoreilly.confetti.di.commonModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/** Where a conference's lists and pages go, in one pane and in two. None of it needs a UI. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalDecomposeApi::class)
class ConferenceComponentTest {
    private val home = ConferencePage.Home()
    private val session = ConferencePage.Session("1")
    private val other = ConferencePage.Session("3")
    private val speaker = ConferencePage.Speaker("2")

    private val lifecycle = LifecycleRegistry()
    private val back = BackDispatcher()
    private var stateKeeper = StateKeeperDispatcher()

    @get:Rule
    val userHome = TemporaryFolder()
    private val realUserHome = System.getProperty("user.home")

    @Before
    fun setUp() {
        System.setProperty("user.home", userHome.root.path)
        // Never run: the components' loading is not what is tested.
        Dispatchers.setMain(StandardTestDispatcher())
        startKoin { modules(commonModule(), module { factory { ApolloClient.Builder().networkTransport(FakeServer()) } }) }
    }

    @After
    fun tearDown() {
        lifecycle.destroy()
        stopKoin()
        Dispatchers.resetMain()
        System.setProperty("user.home", realUserHome)
    }

    private fun conference(page: ConferencePage = home, saved: SerializableContainer? = null): ConferenceComponent {
        stateKeeper = StateKeeperDispatcher(saved)
        return DefaultConferenceComponent(
            componentContext = DefaultComponentContext(lifecycle, stateKeeper, backHandler = back),
            user = null,
            conference = "test",
            conferenceThemeColor = null,
            onSwitchConference = {},
            onSignOut = {},
            onSignIn = {},
            settingsComponent = null,
            initialPage = page,
        ).also { lifecycle.resume() }
    }

    private val ConferenceComponent.lists get() = panes.value.main.instance.stack.value.items.map { it.configuration }
    private val ConferenceComponent.details
        get() = panes.value.details?.instance?.stack?.value?.items?.map { it.configuration }.orEmpty()

    private val ConferenceComponent.homeList
        get() = (panes.value.main.instance.stack.value.items.first().instance as ConferenceComponent.Child.Home).component

    /** As tapping a session, or a speaker, in the home page's list does. */
    private fun ConferenceComponent.tap(page: ConferencePage) {
        val list = homeList.stack.value.active.instance as HomeComponent.Child.Sessions
        when (page) {
            is ConferencePage.Session -> list.component.onSessionClicked(page.id)
            is ConferencePage.Speaker -> list.component.onSpeakerClicked(page.id)
            else -> error("Not in the list: $page")
        }
    }

    private fun ConferenceComponent.openSpeakerFromSession(id: String) {
        val shown = panes.value.details!!.instance.stack.value.active.instance
        (shown as ConferenceComponent.Child.SessionDetails).component.onSpeakerClicked(id)
    }

    @Test
    fun anotherChoiceFromAListReplacesWhatWasOpenBesideIt() {
        val conference = conference()
        conference.setTwoPanes(true)
        assertEquals(emptyList<ConferencePage>(), conference.details)

        conference.tap(session)
        conference.openSpeakerFromSession(speaker.id)
        assertEquals(listOf(session, speaker), conference.details)

        conference.tap(other)
        assertEquals(listOf(other), conference.details)
        assertEquals(listOf(home), conference.lists)
    }

    @Test
    fun theListIsOnlyLiveBesideWhatWasOpenedFromIt() {
        val conference = conference()
        conference.tap(session)
        val list = conference.panes.value.main.instance.lifecycle
        assertEquals(Lifecycle.State.CREATED, list.state)

        conference.setTwoPanes(true)
        assertEquals(Lifecycle.State.RESUMED, list.state)
        assertEquals(Lifecycle.State.RESUMED, conference.panes.value.details!!.instance.lifecycle.state)
    }

    @Test
    fun backClosesTheDetailsBeforeChangingTheList() {
        for (twoPanes in listOf(false, true)) {
            val conference = conference(ConferencePage.Home(HomeTab.Speakers))
            conference.setTwoPanes(twoPanes)
            conference.homeList.showTab(HomeTab.Sessions)
            conference.homeList.showTab(HomeTab.Speakers)
            conference.showPage(session)
            conference.showPage(speaker)

            assertTrue(back.back())
            assertEquals(listOf(session), conference.details)
            assertTrue(back.back())
            assertEquals(emptyList<ConferencePage>(), conference.details)
            assertEquals(HomeTab.Speakers, conference.currentHomeTab())
            assertTrue(back.back())
            assertEquals(HomeTab.Sessions, conference.currentHomeTab())
        }
    }

    @Test
    fun aListOpensInPlaceOfTheDetails() {
        val conference = conference()
        conference.setTwoPanes(true)
        conference.tap(session)
        conference.homeList.onSearchClicked()
        assertEquals(listOf(home, ConferencePage.Search), conference.lists)
        assertEquals(emptyList<ConferencePage>(), conference.details)

        conference.onBackClicked()
        assertEquals(listOf(home), conference.lists)
        conference.onBackClicked()
        assertEquals(listOf(home), conference.lists)
        assertFalse(back.back())
    }

    @Test
    fun thePageShownIsObservedOnceForEachChange() {
        val conference = conference(session)
        val pages = mutableListOf<ConferencePage>()
        val observing = conference.observePage { pages += it }

        conference.setTwoPanes(true)
        conference.showPage(speaker)
        conference.showPage(session)
        conference.showPage(ConferencePage.Search)
        conference.showPage(session)
        conference.showPage(ConferencePage.Home(HomeTab.Speakers))
        observing.cancel()
        conference.showPage(speaker)

        assertEquals(
            listOf(session, speaker, session, ConferencePage.Search, session, ConferencePage.Home(HomeTab.Speakers)),
            pages,
        )
    }

    @Test
    fun isRestoredAsItWasSaved() {
        val conference = conference(ConferencePage.Search)
        conference.showPage(session)
        conference.showPage(speaker)

        val restored = conference(saved = stateKeeper.save())
        assertEquals(listOf(home, ConferencePage.Search), restored.lists)
        assertEquals(listOf(session, speaker), restored.details)
        repeat(2) { restored.onBackClicked() }
        assertNull(restored.panes.value.details)
    }
}
