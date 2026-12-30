package dev.johnoreilly.confetti.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.navigation3.rememberSwipeDismissableSceneStrategy
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.wear.di.WearViewModels
import dev.johnoreilly.confetti.wear.bookmarks.BookmarksRoute
import dev.johnoreilly.confetti.wear.conferences.ConferencesRoute
import dev.johnoreilly.confetti.wear.home.HomeRoute
import dev.johnoreilly.confetti.wear.navigation.Config
import dev.johnoreilly.confetti.wear.navigation.WearAppComponent
import dev.johnoreilly.confetti.wear.components.WearComponents
import dev.johnoreilly.confetti.wear.components.WithWearComponents
import dev.johnoreilly.confetti.wear.sessiondetails.SessionDetailsRoute
import dev.johnoreilly.confetti.wear.sessions.SessionsRoute
import dev.johnoreilly.confetti.wear.settings.SettingsRoute
import dev.johnoreilly.confetti.wear.speakerdetails.SpeakerDetailsRoute

@Composable
fun ConfettiApp(
    component: WearAppComponent,
    viewModels: WearViewModels,
    components: WearComponents,
    onSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {},
) {
    val appState by component.appState.collectAsStateWithLifecycle()
    // Curated conference theme overrides the backend-supplied seedColor +
    // default typography when the active conference id is one we recognise
    // (KotlinConf / AndroidMakers / Droidcon / DevFest). Everyone else keeps
    // whatever the backend sent plus the default Expressive typography.
    val conferenceTheme = conferenceThemeFor(appState?.defaultConference)

    ConfettiTheme(
        seedColor = conferenceTheme?.seedColor ?: appState?.seedColor,
        typography = conferenceTheme?.typography ?: ExpressiveTypography,
    ) {
        // The conference's restyled cards and headers, where Livery is on.
        WithWearComponents(components) {
            AppScaffold(timeText = { TimeText() }) {
                // Behind the splash screen, and outside NavDisplay so that the first screen is simply
                // there when it lifts, rather than sliding in.
                if (component.config is Config.Loading) {
                    LoadingScreen(component)
                } else {
                    NavDisplay(
                        backStack = component.stack,
                        onBack = component::navigateUp,
                        sceneStrategies = listOf(rememberSwipeDismissableSceneStrategy()),
                        entryDecorators = listOf(
                            rememberSaveableStateHolderNavEntryDecorator(),
                            rememberViewModelStoreNavEntryDecorator(),
                        ),
                        entryProvider = { key ->
                            NavEntry(key) { ConfettiScreen(it, component, viewModels, onSignIn, onSignOut) }
                        },
                    )
                }
            }
        }
    }
}

/** The screen of [config]; its ViewModel lasts as long as the screen is in the back stack. */
@Composable
context(components: WearComponents)
private fun ConfettiScreen(
    config: Config,
    app: WearAppComponent,
    viewModels: WearViewModels,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
) {
    val uid = app.user?.uid
    when (config) {
        // ConfettiApp shows it in place of the back stack.
        is Config.Loading -> Unit

        is Config.Conferences -> ConferencesRoute(
            viewModel { viewModels.conferences.create(onConferenceSelected = app::onConferenceSelected) }
        )

        is Config.ConferenceSessions -> SessionsRoute(
            viewModel {
                viewModels.conferenceSessions.create(
                    conference = config.conference,
                    date = config.date,
                    user = app.user,
                    onSessionSelected = { app.navigateTo(Config.SessionDetails(uid, config.conference, it)) },
                )
            }
        )

        is Config.SessionDetails -> SessionDetailsRoute(
            viewModel {
                viewModels.sessionDetails.create(
                    conference = config.conference,
                    sessionId = config.session,
                    onSpeakerSelected = { app.navigateTo(Config.SpeakerDetails(uid, config.conference, it)) },
                    user = app.user,
                )
            }
        )

        is Config.SpeakerDetails -> SpeakerDetailsRoute(
            viewModel {
                viewModels.speakerDetails.create(
                    conference = config.conference,
                    speakerId = config.speaker,
                    onSessionSelected = { app.navigateTo(Config.SessionDetails(uid, config.conference, it)) },
                )
            }
        )

        is Config.Settings -> SettingsRoute(
            viewModel {
                viewModels.settings.create(
                    // Opened over Settings: Back from the picker returns there
                    // instead of leaving the app with no way to cancel the switch.
                    onNavigateToConferences = { app.navigateTo(Config.Conferences) },
                    onSignOut = onSignOut,
                    onSignIn = onSignIn,
                )
            }
        )

        is Config.Home -> HomeRoute(
            viewModel {
                viewModels.home.create(
                    conference = config.conference,
                    user = app.user,
                    onSessionSelected = { app.navigateTo(Config.SessionDetails(uid, config.conference, it)) },
                    onDaySelected = { app.navigateTo(Config.ConferenceSessions(uid, config.conference, it)) },
                    onSettingsSelected = { app.navigateTo(Config.Settings) },
                    onBookmarksToggled = { app.navigateTo(Config.Bookmarks(uid, config.conference)) },
                )
            }
        )

        is Config.Bookmarks -> BookmarksRoute(
            viewModel {
                viewModels.bookmarks.create(
                    conference = config.conference,
                    user = app.user,
                    onSessionSelected = { app.navigateTo(Config.SessionDetails(uid, config.conference, it)) },
                )
            }
        )
    }
}

@Composable
fun LoadingScreen(component: WearAppComponent) {
    LaunchedEffect(Unit) {
        val conference = component.waitForConference()

        if (conference == AppSettings.CONFERENCE_NOT_SET) {
            component.showConferences()
        } else {
            component.showConference(conference = conference)
        }
    }
}
