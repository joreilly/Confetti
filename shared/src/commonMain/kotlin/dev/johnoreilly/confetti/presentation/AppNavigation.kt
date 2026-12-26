package dev.johnoreilly.confetti.presentation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable

/** A screen of the app's back stack; a conference has a stack of its own, [ConferenceNavigation]. */
@Serializable
sealed interface AppScreen {
    /** Until it is known what to show first. */
    @Serializable
    data object Loading : AppScreen

    @Serializable
    data object Onboarding : AppScreen

    /** The conferences to choose from; [isSwitching] when opened from one, to go back to it. */
    @Serializable
    data class Conferences(val isSwitching: Boolean = false) : AppScreen

    /** [uid] is the user it is shown to: another user's is another screen, with nothing kept from this one. */
    @Serializable
    data class Conference(
        val uid: String?,
        val conference: String,
        val conferenceThemeColor: String?,
    ) : AppScreen
}

/**
 * Where the user is in the app: the back stacks Navigation 3 displays. Each is replaced as a whole,
 * so no one sees one half changed.
 */
@Stable
class AppNavigation(saved: SavedNavigation? = null) {

    var stack: List<AppScreen> by mutableStateOf(saved?.stack ?: listOf(AppScreen.Loading))
        private set

    /** The pages of the conference in [stack], which has one at most. */
    var conference: ConferenceNavigation? by mutableStateOf(saved?.conference?.let(::ConferenceNavigation))
        private set

    val current: AppScreen get() = stack.last()

    /** The screen shown, as an address; none before a conference is chosen (loading, onboarding). */
    val route: AppRoute?
        get() = when (val screen = current) {
            AppScreen.Loading, AppScreen.Onboarding -> null
            is AppScreen.Conferences -> AppRoute.Conferences
            is AppScreen.Conference -> conference?.let { AppRoute.Conference(screen.conference, it.page) }
        }

    fun back() {
        if (stack.size > 1) stack = stack.dropLast(1)
    }

    fun showOnboarding() = replaceAll(AppScreen.Onboarding)

    /** The conferences, over the one shown if there is one. */
    fun showConferences() {
        when (current) {
            is AppScreen.Conferences -> Unit
            is AppScreen.Conference -> stack += AppScreen.Conferences(isSwitching = true)
            AppScreen.Loading, AppScreen.Onboarding -> replaceAll(AppScreen.Conferences())
        }
    }

    fun showConference(screen: AppScreen.Conference, page: ConferencePage = ConferencePage.Home()) {
        val pages = conference
        if (screen !in stack || pages == null) {
            conference = ConferenceNavigation(page)
        } else if (page != ConferencePage.Home()) {
            pages.show(page)
        } // Else the one the list was opened from, chosen again: back to it as it was.
        stack = listOf(screen)
    }

    /** Goes to [page] of [conferenceId] if that is the conference in the stack; false if it isn't. */
    fun returnToConference(conferenceId: String, page: ConferencePage): Boolean {
        val index = stack.indexOfFirst { it is AppScreen.Conference && it.conference == conferenceId }
        val pages = conference
        if (index < 0 || pages == null) return false
        pages.show(page)
        stack = stack.take(index + 1)
        return true
    }

    /** Shows the conference to the user [uid], starting again from its home page, on the tab open now. */
    fun onUserChanged(uid: String?) {
        if (stack.none { it is AppScreen.Conference && it.uid != uid }) return
        conference = ConferenceNavigation(ConferencePage.Home(conference?.tab ?: HomeTab.Sessions))
        stack = stack.map { if (it is AppScreen.Conference) it.copy(uid = uid) else it }
    }

    private fun replaceAll(screen: AppScreen) {
        stack = listOf(screen)
        conference = null
    }

    fun save() = SavedNavigation(stack, conference?.save())
}

/** Where the user is in one conference: the pages over its home page, and the home page's tabs. */
@Stable
class ConferenceNavigation(saved: SavedConferenceNavigation) {

    constructor(page: ConferencePage) : this(
        SavedConferenceNavigation(
            pages = listOf(ConferencePage.Home(), page.takeIf { it !is ConferencePage.Home }).filterNotNull(),
            tabs = listOf(HomeTab.Sessions, (page as? ConferencePage.Home)?.tab ?: HomeTab.Sessions).distinct(),
        )
    )

    /** The home page first, whatever its tab: that is in [tabs]. */
    var pages: List<ConferencePage> by mutableStateOf(saved.pages)
        private set

    /** The home page's tabs in the order visited: back returns to the one before. */
    var tabs: List<HomeTab> by mutableStateOf(saved.tabs)
        private set

    val tab: HomeTab get() = tabs.last()

    /** The page shown, with its tab when it is the home page. */
    val page: ConferencePage
        get() = when (val page = pages.last()) {
            is ConferencePage.Home -> ConferencePage.Home(tab)
            else -> page
        }

    /**
     * Opens [page] over [from], the one shown unless that is a list beside what was last opened from
     * it: [page] then takes its place. If [page] was open further down, it moves to the front.
     */
    fun open(page: ConferencePage, from: ConferencePage = pages.last()) {
        val index = pages.indexOf(from)
        val under = if (index >= 0) pages.take(index + 1) else pages
        pages = under - page + page
    }

    /** What was opened from [list], if it is still open. */
    fun openedFrom(list: ConferencePage): ConferencePage? = pages.getOrNull(pages.indexOf(list) + 1)

    /** Goes to [page]: back to it when it is under the current one, or on to it. */
    fun show(page: ConferencePage) {
        if (page is ConferencePage.Home) {
            showTab(page.tab)
            pages = pages.take(1)
        } else {
            val index = pages.indexOf(page)
            pages = if (index >= 0) pages.take(index + 1) else pages + page
        }
    }

    fun back() {
        if (pages.size > 1) pages = pages.dropLast(1)
    }

    fun showTab(tab: HomeTab) {
        tabs = tabs - tab + tab
    }

    fun tabBack() {
        if (tabs.size > 1) tabs = tabs.dropLast(1)
    }

    fun save() = SavedConferenceNavigation(pages, tabs)
}

/** [AppNavigation] as it is kept while the system has the app's process stopped. */
@Serializable
class SavedNavigation(val stack: List<AppScreen>, val conference: SavedConferenceNavigation? = null)

@Serializable
class SavedConferenceNavigation(val pages: List<ConferencePage>, val tabs: List<HomeTab>)
