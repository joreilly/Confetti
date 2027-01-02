@file:OptIn(ExperimentalDecomposeApi::class, ExperimentalCoroutinesApi::class)

package dev.johnoreilly.confetti

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.essenty.statekeeper.SerializableContainer
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.mainDispatcher
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.decompose.ConferenceComponent
import dev.johnoreilly.confetti.decompose.ConferencePage
import dev.johnoreilly.confetti.decompose.DefaultConferenceComponent
import dev.johnoreilly.confetti.decompose.HomeComponent
import dev.johnoreilly.confetti.decompose.HomeTab
import dev.johnoreilly.confetti.di.ConfettiGraph
import dev.johnoreilly.confetti.di.JvmBindings
import dev.johnoreilly.confetti.di.NoAssistantBindings
import dev.johnoreilly.confetti.testing.FakeServer
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Includes
import dev.zacsweers.metro.createGraphFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where a conference's lists and pages go, in one pane and in two. None of it needs a UI. */
val ConferenceComponentTest by testSuite(
    // Never run: the components' loading is not what is tested.
    testConfig = TestConfig.mainDispatcher(StandardTestDispatcher()),
) {
    testFixture { ConferenceFixture() } asContextForEach {
        test("another choice from a list replaces what was open beside it") {
            open()
            conference.setTwoPanes(true)
            assertEquals(emptyList(), details)

            tap(session)
            openSpeakerFromSession(speaker.id)
            assertEquals(listOf(session, speaker), details)

            tap(other)
            assertEquals(listOf(other), details)
            assertEquals(listOf(home), lists)
        }

        test("a list is only live beside what was opened from it") {
            open()
            tap(session)
            val list = conference.panes.value.main.instance.lifecycle
            assertEquals(Lifecycle.State.CREATED, list.state)

            conference.setTwoPanes(true)
            assertEquals(Lifecycle.State.RESUMED, list.state)
            assertEquals(Lifecycle.State.RESUMED, conference.panes.value.details!!.instance.lifecycle.state)
        }

        for (twoPanes in listOf(false, true)) {
            test("back closes what was opened before it changes the list, in ${if (twoPanes) "two panes" else "one pane"}") {
                open(ConferencePage.Home(HomeTab.Speakers))
                conference.setTwoPanes(twoPanes)
                homeList.showTab(HomeTab.Sessions)
                homeList.showTab(HomeTab.Speakers)
                conference.showPage(session)
                conference.showPage(speaker)

                assertTrue(back.back())
                assertEquals(listOf(session), details)
                assertTrue(back.back())
                assertEquals(emptyList(), details)
                assertEquals(HomeTab.Speakers, conference.currentHomeTab())
                assertTrue(back.back())
                assertEquals(HomeTab.Sessions, conference.currentHomeTab())
            }
        }

        for (pages in listOf(listOf(session), listOf(session, speaker))) {
            test("the interface can animate a swipe back in one pane, over ${pages.size} opened") {
                open()
                pages.forEach(conference::showPage)
                var swipes = 0
                conference.backHandler.register(BackCallback { swipes++ })

                assertTrue(back.back())
                assertEquals(1, swipes)
                assertEquals(pages, details)
            }
        }

        test("a list opens in place of what was open") {
            open()
            conference.setTwoPanes(true)
            tap(session)
            homeList.onSearchClicked()
            assertEquals(listOf(home, ConferencePage.Search), lists)
            assertEquals(emptyList(), details)

            assertTrue(back.back())
            assertEquals(listOf(home), lists)
            assertFalse(back.back())
        }

        test("the page shown is observed once for each change") {
            open(session)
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

        test("a conference is restored as it was saved") {
            open(ConferencePage.Search)
            conference.setTwoPanes(true)
            conference.showPage(session)
            conference.showPage(speaker)

            open(saved = stateKeeper.save())
            assertEquals(ChildPanelsMode.DUAL, conference.panes.value.mode)
            assertEquals(listOf(home, ConferencePage.Search), lists)
            assertEquals(listOf(session, speaker), details)
            repeat(2) { conference.onBackClicked() }
            assertNull(conference.panes.value.details)
        }
    }
}

private val home = ConferencePage.Home()
private val session = ConferencePage.Session("1")
private val other = ConferencePage.Session("3")
private val speaker = ConferencePage.Speaker("2")

@DependencyGraph(AppScope::class, bindingContainers = [JvmBindings::class, NoAssistantBindings::class])
internal interface ConferenceTestGraph : ConfettiGraph {
    val conferenceComponent: DefaultConferenceComponent.Factory

    @DependencyGraph.Factory
    interface Factory {
        fun create(@Includes server: FakeServer): ConferenceTestGraph
    }
}

private class ConferenceFixture : AutoCloseable {
    private val server = FakeServer()
    private val graph = createGraphFactory<ConferenceTestGraph.Factory>().create(server)
    private val lifecycle = LifecycleRegistry()

    val back = BackDispatcher()
    var stateKeeper = StateKeeperDispatcher()
        private set
    lateinit var conference: ConferenceComponent
        private set

    val lists get() = conference.panes.value.main.instance.stack.value.items.map { it.configuration }
    val details get() = conference.panes.value.details?.instance?.stack?.value?.items?.map { it.configuration }.orEmpty()
    val homeList
        get() = (conference.panes.value.main.instance.stack.value.items.first().instance as ConferenceComponent.Child.Home).component

    fun open(page: ConferencePage = home, saved: SerializableContainer? = null) {
        stateKeeper = StateKeeperDispatcher(saved)
        conference = graph.conferenceComponent.create(
            componentContext = DefaultComponentContext(lifecycle, stateKeeper, backHandler = back),
            user = null,
            conference = "test",
            conferenceThemeColor = null,
            onSwitchConference = {},
            onSignOut = {},
            onSignIn = {},
            settingsComponent = null,
            initialPage = page,
        )
        lifecycle.resume()
    }

    /** As tapping a session in the home page's list does. */
    fun tap(session: ConferencePage.Session) {
        val list = homeList.stack.value.active.instance as HomeComponent.Child.Sessions
        list.component.onSessionClicked(session.id)
    }

    fun openSpeakerFromSession(id: String) {
        val shown = conference.panes.value.details!!.instance.stack.value.active.instance
        (shown as ConferenceComponent.Child.SessionDetails).component.onSpeakerClicked(id)
    }

    override fun close() {
        lifecycle.destroy()
        graph.apolloClientCache.close()
        server.close()
    }
}
