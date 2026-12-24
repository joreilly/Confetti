package dev.johnoreilly.confetti.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.savedstate.SavedState
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetConferencesQuery
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.User
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** The app's navigation and what moves it: the saved conference, the user, links and addresses. */
@AssistedInject
class AppViewModel(
    @Assisted savedStateHandle: SavedStateHandle,
    @Assisted initialRoute: AppRoute?,
    private val authentication: Authentication,
    private val appSettings: AppSettings,
    private val repository: ConfettiRepository,
) : ViewModel() {

    /** What only the platform's own screen can do. */
    enum class AuthRequest { SignIn, SignOut }

    val navigation = AppNavigation(
        savedStateHandle.get<SavedState>(KEY_NAVIGATION)
            ?.let { decodeFromSavedState(SavedNavigation.serializer(), it) }
    )

    private val _authRequests = Channel<AuthRequest>(Channel.BUFFERED)
    val authRequests: Flow<AuthRequest> = _authRequests.receiveAsFlow()

    private var showRouteJob: Job? = null

    var user: User? = authentication.currentUser.value
        private set

    init {
        savedStateHandle.setSavedStateProvider(KEY_NAVIGATION) {
            encodeToSavedState(SavedNavigation.serializer(), navigation.save())
        }

        viewModelScope.launch {
            authentication.currentUser.collect { setUser(it) }
        }

        followConferenceSetting()

        // Restored: the user is back where they were, whatever first opened the app.
        if (navigation.current is AppScreen.Loading) {
            showRouteJob = viewModelScope.launch { showFirstScreen(initialRoute) }
        }
    }

    private suspend fun showFirstScreen(initialRoute: AppRoute?) {
        if (initialRoute is AppRoute.Conference) {
            openConference(initialRoute.conference, initialRoute.page)
        } else if (!appSettings.isOnboardingCompleted()) {
            navigation.showOnboarding()
        } else {
            val conference = repository.getConference()
            if (conference == AppSettings.CONFERENCE_NOT_SET || initialRoute is AppRoute.Conferences) {
                navigation.showConferences()
            } else {
                val conferenceThemeColor = repository.getConferenceThemeColor()
                showConference(conference, conferenceThemeColor)

                // Take the opportunity to update any listeners of the conference
                repository.updateConfenceListeners(conference, conferenceThemeColor)
            }
        }
    }

    /**
     * The conference can change without this UI choosing it: a paired watch asks the phone to switch,
     * or an App Function sets it. Follow it once the app is showing a conference or the conference
     * list; a choice made in this UI already shows that conference, so it's a no-op then.
     */
    private fun followConferenceSetting() {
        viewModelScope.launch {
            repository.getConferenceFlow().distinctUntilChanged().collect { conference ->
                if (conference == AppSettings.CONFERENCE_NOT_SET) return@collect
                val stack = navigation.stack
                if (stack.any { it is AppScreen.Loading || it is AppScreen.Onboarding }) return@collect
                if (stack.any { it is AppScreen.Conference && it.conference == conference }) return@collect
                showConference(conference, repository.getConferenceThemeColor())
            }
        }
    }

    /** The signed-in user changed; called by iOS, which has its own sign-in. */
    fun setUser(user: User?) {
        this.user = user
        navigation.onUserChanged(user?.uid)
    }

    fun signIn() {
        _authRequests.trySend(AuthRequest.SignIn)
    }

    fun signOut() {
        _authRequests.trySend(AuthRequest.SignOut)
        authentication.signOut()
    }

    fun onOnboardingFinished() {
        viewModelScope.launch {
            val conference = repository.getConference()
            if (conference == AppSettings.CONFERENCE_NOT_SET) {
                navigation.showConferences()
            } else {
                showConference(conference, repository.getConferenceThemeColor())
            }
        }
    }

    fun onConferenceSelected(conference: GetConferencesQuery.Conference) {
        viewModelScope.launch {
            repository.setConference(conference = conference.id, conferenceThemeColor = conference.themeColor)
        }
        showConference(conference.id, conference.themeColor)
    }

    /** Goes to [route]: back to it when it is under the current screen, or on to it. */
    fun showRoute(route: AppRoute) {
        showRouteJob?.cancel()
        when (route) {
            is AppRoute.Conferences -> navigation.showConferences()

            is AppRoute.Conference -> if (!navigation.returnToConference(route.conference, route.page)) {
                showRouteJob = viewModelScope.launch { openConference(route.conference, route.page) }
            }
        }
    }

    private suspend fun openConference(conference: String, page: ConferencePage) {
        val conferenceThemeColor = fetchConferenceThemeColor(conference)
        // Shown before it is saved, or followConferenceSetting would show its first page instead.
        showConference(conference, conferenceThemeColor, page)
        repository.setConference(conference = conference, conferenceThemeColor = conferenceThemeColor)
    }

    private suspend fun fetchConferenceThemeColor(conferenceId: String): String? {
        return try {
            repository.conferences(FetchPolicy.CacheFirst).data?.conferences
                ?.firstOrNull { it.id == conferenceId }
                ?.themeColor
                ?: repository.conferences(FetchPolicy.NetworkOnly).data?.conferences
                    ?.firstOrNull { it.id == conferenceId }
                    ?.themeColor
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun showConference(
        conference: String,
        conferenceThemeColor: String?,
        page: ConferencePage = ConferencePage.Home(),
    ) {
        navigation.showConference(AppScreen.Conference(user?.uid, conference, conferenceThemeColor), page)
    }

    private companion object {
        const val KEY_NAVIGATION = "navigation"
    }

    @AssistedFactory
    interface Factory {
        fun create(
            savedStateHandle: SavedStateHandle = SavedStateHandle(),
            initialRoute: AppRoute? = null,
        ): AppViewModel
    }
}
