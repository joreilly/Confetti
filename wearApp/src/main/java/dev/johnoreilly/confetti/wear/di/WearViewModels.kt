package dev.johnoreilly.confetti.wear.di

import dev.johnoreilly.confetti.presentation.ConferencesViewModel
import dev.johnoreilly.confetti.presentation.SessionDetailsViewModel
import dev.johnoreilly.confetti.presentation.SpeakerDetailsViewModel
import dev.johnoreilly.confetti.wear.bookmarks.BookmarksViewModel
import dev.johnoreilly.confetti.wear.home.HomeViewModel
import dev.johnoreilly.confetti.wear.navigation.WearAppViewModel
import dev.johnoreilly.confetti.wear.sessions.ConferenceSessionsViewModel
import dev.johnoreilly.confetti.wear.settings.SettingsViewModel
import dev.zacsweers.metro.Inject

/** Makes the watch interface's ViewModels, each from what its screen is opened with. */
@Inject
class WearViewModels(
    val app: WearAppViewModel.Factory,
    val conferences: ConferencesViewModel.Factory,
    val home: HomeViewModel.Factory,
    val conferenceSessions: ConferenceSessionsViewModel.Factory,
    val sessionDetails: SessionDetailsViewModel.Factory,
    val speakerDetails: SpeakerDetailsViewModel.Factory,
    val bookmarks: BookmarksViewModel.Factory,
    val settings: SettingsViewModel.Factory,
)
