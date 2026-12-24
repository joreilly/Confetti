package dev.johnoreilly.confetti.presentation

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AppNavigationTest {
    private val kotlinConf = AppScreen.Conference(uid = null, conference = "kotlinconf", conferenceThemeColor = null)
    private val droidcon = kotlinConf.copy(conference = "droidcon")
    private val session = ConferencePage.Session("1")
    private val speaker = ConferencePage.Speaker("2")

    @Test
    fun startsLoadingWithNoAddress() {
        val navigation = AppNavigation()
        assertEquals(AppScreen.Loading, navigation.current)
        assertNull(navigation.route)
        navigation.back()
        assertEquals(AppScreen.Loading, navigation.current)
    }

    @Test
    fun switchingConferenceCanBeCancelled() {
        val navigation = AppNavigation()
        navigation.showConferences()
        assertEquals(listOf<AppScreen>(AppScreen.Conferences()), navigation.stack)

        navigation.showConference(kotlinConf)
        navigation.conference!!.open(session)
        navigation.showConferences()
        assertEquals(listOf(kotlinConf, AppScreen.Conferences(isSwitching = true)), navigation.stack)
        assertEquals(AppRoute.Conferences, navigation.route)

        navigation.back()
        assertEquals(AppRoute.Conference("kotlinconf", session), navigation.route)
    }

    @Test
    fun choosingAnotherConferenceStartsAtItsHome() {
        val navigation = AppNavigation()
        navigation.showConference(kotlinConf)
        navigation.conference!!.open(session)
        val before = navigation.conference

        navigation.showConferences()
        navigation.showConference(kotlinConf)
        assertSame(before, navigation.conference)

        navigation.showConference(droidcon)
        assertNotSame(before, navigation.conference)
        assertEquals(AppRoute.Conference("droidcon"), navigation.route)
        assertEquals(listOf<AppScreen>(droidcon), navigation.stack)
    }

    @Test
    fun anAddressOpensItsPageOverTheHomePage() {
        val navigation = AppNavigation()
        assertFalse(navigation.returnToConference("kotlinconf", session))

        navigation.showConference(kotlinConf, session)
        assertEquals(listOf(ConferencePage.Home(), session), navigation.conference!!.pages)

        assertTrue(navigation.returnToConference("kotlinconf", speaker))
        assertEquals(listOf(ConferencePage.Home(), session, speaker), navigation.conference!!.pages)
        assertTrue(navigation.returnToConference("kotlinconf", session))
        assertEquals(listOf(ConferencePage.Home(), session), navigation.conference!!.pages)
        assertTrue(navigation.returnToConference("kotlinconf", ConferencePage.Home(HomeTab.Speakers)))
        assertEquals(AppRoute.Conference("kotlinconf", ConferencePage.Home(HomeTab.Speakers)), navigation.route)
    }

    @Test
    fun aPageOpenedAgainMovesToTheFront() {
        val pages = ConferenceNavigation(session)
        pages.open(speaker)
        pages.open(session)
        assertEquals(listOf(ConferencePage.Home(), speaker, session), pages.pages)
        repeat(5) { pages.back() }
        assertEquals(listOf<ConferencePage>(ConferencePage.Home()), pages.pages)
    }

    @Test
    fun anotherChoiceFromAListReplacesWhatWasOpenBesideIt() {
        val home = ConferencePage.Home()
        val pages = ConferenceNavigation(home)
        assertNull(pages.openedFrom(home))

        pages.open(session, from = home)
        pages.open(speaker, from = session)
        assertEquals(listOf(home, session, speaker), pages.pages)
        assertEquals(session, pages.openedFrom(home))

        val other = ConferencePage.Session("3")
        pages.open(other, from = home)
        assertEquals(listOf(home, other), pages.pages)

        pages.open(ConferencePage.Search, from = home)
        pages.open(session, from = ConferencePage.Search)
        pages.open(speaker, from = ConferencePage.Search)
        assertEquals(listOf(home, ConferencePage.Search, speaker), pages.pages)
    }

    @Test
    fun backReturnsThroughTheTabsVisited() {
        val pages = ConferenceNavigation(ConferencePage.Home())
        pages.showTab(HomeTab.Speakers)
        pages.showTab(HomeTab.Bookmarks)
        pages.showTab(HomeTab.Speakers)
        assertEquals(listOf(HomeTab.Sessions, HomeTab.Bookmarks, HomeTab.Speakers), pages.tabs)
        pages.tabBack()
        assertEquals(HomeTab.Bookmarks, pages.tab)
        repeat(5) { pages.tabBack() }
        assertEquals(listOf(HomeTab.Sessions), pages.tabs)
    }

    @Test
    fun signingInKeepsTheTabButNotThePages() {
        val navigation = AppNavigation()
        navigation.showConference(kotlinConf, session)
        navigation.conference!!.showTab(HomeTab.Account)
        val before = navigation.conference

        navigation.onUserChanged(null)
        assertSame(before, navigation.conference)

        navigation.onUserChanged("user")
        assertEquals(listOf<AppScreen>(kotlinConf.copy(uid = "user")), navigation.stack)
        assertEquals(AppRoute.Conference("kotlinconf", ConferencePage.Home(HomeTab.Account)), navigation.route)
    }

    @Test
    fun isRestoredAsItWasSaved() {
        val navigation = AppNavigation()
        navigation.showConference(kotlinConf, session)
        navigation.conference!!.showTab(HomeTab.Bookmarks)
        navigation.showConferences()

        val saved = Json.encodeToString(navigation.save())
        val restored = AppNavigation(Json.decodeFromString<SavedNavigation>(saved))

        assertEquals(navigation.stack, restored.stack)
        assertEquals(navigation.conference!!.pages, restored.conference!!.pages)
        assertEquals(navigation.conference!!.tabs, restored.conference!!.tabs)
    }
}
