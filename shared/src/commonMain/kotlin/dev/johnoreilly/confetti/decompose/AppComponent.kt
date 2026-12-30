package dev.johnoreilly.confetti.decompose

import com.apollographql.cache.normalized.FetchPolicy
import com.arkivanov.decompose.Cancellation
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.navigate
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.push
import com.arkivanov.decompose.router.stack.replaceAll
import com.arkivanov.decompose.value.Value
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.AppComponent.Child
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

interface AppComponent {
    val stack: Value<ChildStack<*, Child>>

    fun setUser(user: User?)

    /**
     * Calls [observer] with the route shown, now and each time it changes. The screens before a
     * conference is chosen (loading, onboarding) have none.
     */
    fun observeRoute(observer: (AppRoute) -> Unit): Cancellation

    /** Goes to [route]: back to it when it is under the current screen, or on to it. */
    fun showRoute(route: AppRoute)

    sealed class Child {
        object Initializing : Child()
        class Onboarding(val component: OnboardingComponent) : Child()
        class Conferences(val component: ConferencesComponent) : Child()
        class Conference(val component: ConferenceComponent) : Child()
    }
}

@AssistedInject
class DefaultAppComponent(
    @Assisted componentContext: ComponentContext,
    @Assisted private val onSignOut: () -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    @Assisted initialConferenceId: String?,
    @Assisted initialSessionId: String?,
    @Assisted initialRoute: AppRoute?,
    private val authentication: Authentication,
    val appSettings: AppSettings,
    private val repository: ConfettiRepository,
    settingsFactory: DefaultSettingsComponent.Factory,
    private val onboardingFactory: DefaultOnboardingComponent.Factory,
    private val conferencesFactory: DefaultConferencesComponent.Factory,
    private val conferenceFactory: DefaultConferenceComponent.Factory,
) : AppComponent, ComponentContext by componentContext {
    private val coroutineScope = coroutineScope()
    private val navigation = StackNavigation<Config>()

    private var showRouteJob: Job? = null

    private var user: User? = authentication.currentUser.value

    private val defaultSettingsComponent = settingsFactory.create(componentContext)


    override val stack: Value<ChildStack<*, Child>> =
        childStack(
            source = navigation,
            serializer = Config.serializer(),
            initialConfiguration = Config.Loading,
            handleBackButton = true,
            childFactory = ::child,
        )

    init {
        coroutineScope.launch {
            authentication.currentUser
                .collect {
                    setUser(it)
                }
        }

        followConferenceSetting()

        coroutineScope.launch {
            if (initialConferenceId != null) {
                val page = initialSessionId?.let { ConferencePage.Session(it) } ?: ConferencePage.Home()
                selectAndNavigateToDeepLinkedConference(initialConferenceId, page)
            } else if (initialRoute is AppRoute.Conference) {
                selectAndNavigateToDeepLinkedConference(initialRoute.conference, initialRoute.page)
            } else if (stack.value.active.configuration is Config.Loading) {
                if (!appSettings.isOnboardingCompleted()) {
                    showOnboarding()
                } else {
                    val conference: String = repository.getConference()
                    if (conference == AppSettings.CONFERENCE_NOT_SET || initialRoute is AppRoute.Conferences) {
                        showConferences()
                    } else {
                        val conferenceThemeColor = repository.getConferenceThemeColor()
                        showConference(conference = conference, conferenceThemeColor = conferenceThemeColor)

                        // Take the opportunity to update any listeners of the conference
                        repository.updateConfenceListeners(conference, conferenceThemeColor)
                    }
                }
            }
        }
    }


    /**
     * The conference can change without this UI choosing it: a paired watch asks the phone to switch,
     * or an App Function sets it. Follow it once the app is showing a conference or the conference
     * list; a choice made in this UI already shows that conference, so it's a no-op then.
     */
    private fun followConferenceSetting() {
        coroutineScope.launch {
            repository.getConferenceFlow().distinctUntilChanged().collect { conference ->
                if (conference == AppSettings.CONFERENCE_NOT_SET) return@collect
                val configs = stack.value.items.map { it.configuration }
                if (configs.any { it is Config.Loading || it is Config.Onboarding }) return@collect
                if (configs.any { it is Config.Conference && it.conference == conference }) return@collect
                showConference(conference = conference, conferenceThemeColor = repository.getConferenceThemeColor())
            }
        }
    }

    override fun setUser(user: User?) {
        val previousUid = this.user?.uid
        this.user = user
        if (previousUid != user?.uid) {
            onUserChanged(user?.uid)
        }
    }

    private suspend fun selectAndNavigateToDeepLinkedConference(conferenceId: String, page: ConferencePage) {
        val conferenceThemeColor = fetchConferenceThemeColor(conferenceId)
        // Shown before it is saved, or followConferenceSetting would show its first page instead.
        showConference(conference = conferenceId, conferenceThemeColor = conferenceThemeColor, initialPage = page)
        repository.setConference(conference = conferenceId, conferenceThemeColor = conferenceThemeColor)
    }

    private suspend fun fetchConferenceThemeColor(conferenceId: String): String? {
        return try {
            repository.conferences(FetchPolicy.CacheFirst).data?.conferences
                ?.firstOrNull { it.id == conferenceId }
                ?.themeColor
                ?: repository.conferences(FetchPolicy.NetworkOnly).data?.conferences
                    ?.firstOrNull { it.id == conferenceId }
                    ?.themeColor
        } catch (e: Exception) {
            null
        }
    }

    private fun onUserChanged(uid: String?) {
        val currentTab =
            (stack.value.active.instance as? Child.Conference)?.component?.currentHomeTab()
                ?: HomeTab.Sessions
        navigation.navigate { oldStack ->
            oldStack.map { config ->
                when (config) {
                    is Config.Conference -> config.copy(uid = uid, initialPage = ConferencePage.Home(currentTab))
                    else -> config
                }
            }
        }
    }

    private fun child(config: Config, componentContext: ComponentContext): Child =
        when (config) {
            is Config.Loading -> Child.Initializing

            is Config.Onboarding ->
                Child.Onboarding(
                    onboardingFactory.create(
                        componentContext = componentContext,
                        onSignInRequested = onSignIn,
                        onFinished = {
                            coroutineScope.launch {
                                val conference: String = repository.getConference()
                                if (conference == AppSettings.CONFERENCE_NOT_SET) {
                                    showConferences()
                                } else {
                                    val conferenceThemeColor = repository.getConferenceThemeColor()
                                    showConference(conference = conference, conferenceThemeColor = conferenceThemeColor)
                                }
                            }
                        }
                    )
                )

            is Config.Conferences ->
                Child.Conferences(
                    conferencesFactory.create(
                        componentContext = componentContext,
                        onConferenceSelected = { conference ->
                            coroutineScope.launch {
                                repository.setConference(conference = conference.id, conferenceThemeColor = conference.themeColor)
                            }
                            showConference(conference = conference.id, conferenceThemeColor = conference.themeColor)
                        },
                        onBack = if (config.isSwitching) {
                            { navigation.pop() }
                        } else {
                            null
                        }
                    )
                )

            is Config.Conference ->
                Child.Conference(
                    conferenceFactory.create(
                        componentContext = componentContext,
                        user = user, 
                        conference = config.conference,
                        conferenceThemeColor = config.conferenceThemeColor,
                        onSwitchConference = ::switchConference,
                        onSignOut = {
                            onSignOut()
                            authentication.signOut()
                        },
                        onSignIn = onSignIn,
                        settingsComponent = defaultSettingsComponent,
                        initialPage = config.initialPage,
                    )
                )
        }

    private fun showOnboarding() {
        navigation.replaceAll(Config.Onboarding)
    }

    private fun showConferences() {
        navigation.replaceAll(Config.Conferences())
    }

    private fun switchConference() {
        navigation.push(Config.Conferences(isSwitching = true))
    }

    override fun observeRoute(observer: (AppRoute) -> Unit): Cancellation =
        stack.observeActive { active ->
            when (val child = active.instance) {
                is Child.Conference -> child.component.observePage { page ->
                    observer(AppRoute.Conference(child.component.conference, page))
                }
                is Child.Conferences -> {
                    observer(AppRoute.Conferences)
                    null
                }
                is Child.Initializing, is Child.Onboarding -> null
            }
        }

    override fun showRoute(route: AppRoute) {
        showRouteJob?.cancel()
        when (route) {
            is AppRoute.Conferences -> when (stack.value.active.instance) {
                is Child.Conferences -> Unit
                is Child.Conference -> switchConference()
                else -> showConferences()
            }

            is AppRoute.Conference -> {
                val index = stack.value.items.indexOfFirst {
                    (it.configuration as? Config.Conference)?.conference == route.conference
                }
                if (index >= 0) {
                    // The page first: while the conference list covers it, only the move back is a change.
                    (stack.value.items[index].instance as Child.Conference).component.showPage(route.page)
                    navigation.navigate { it.take(index + 1) }
                } else {
                    showRouteJob = coroutineScope.launch {
                        selectAndNavigateToDeepLinkedConference(route.conference, route.page)
                    }
                }
            }
        }
    }

    private fun showConference(
        conference: String,
        conferenceThemeColor: String?,
        initialPage: ConferencePage = ConferencePage.Home(),
    ) {
        navigation.replaceAll(
            Config.Conference(
                uid = user?.uid,
                conference = conference,
                conferenceThemeColor = conferenceThemeColor,
                initialPage = initialPage,
            )
        )
    }

    @Serializable
    private sealed class Config {
        @Serializable
        data object Loading : Config()

        @Serializable
        data object Onboarding : Config()

        @Serializable
        data class Conferences(val isSwitching: Boolean = false) : Config()

        @Serializable
        data class Conference(
            val uid: String?, // Unused, but needed to recreated the component when the user changes
            val conference: String,
            val conferenceThemeColor: String?,
            val initialPage: ConferencePage = ConferencePage.Home(),
        ) : Config()
    }

    @AssistedFactory
    interface Factory {
        fun create(
            componentContext: ComponentContext,
            onSignOut: () -> Unit,
            onSignIn: () -> Unit,
            initialConferenceId: String? = null,
            initialSessionId: String? = null,
            initialRoute: AppRoute? = null,
        ): DefaultAppComponent
    }
}
