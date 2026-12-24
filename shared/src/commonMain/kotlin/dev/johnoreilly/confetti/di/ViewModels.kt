package dev.johnoreilly.confetti.di

import dev.johnoreilly.confetti.presentation.AccountViewModel
import dev.johnoreilly.confetti.presentation.AppViewModel
import dev.johnoreilly.confetti.presentation.BookmarksViewModel
import dev.johnoreilly.confetti.presentation.ConferenceAgentViewModel
import dev.johnoreilly.confetti.presentation.ConferencesViewModel
import dev.johnoreilly.confetti.presentation.ConferencesVenueViewModel
import dev.johnoreilly.confetti.presentation.HomeViewModel
import dev.johnoreilly.confetti.presentation.OnboardingViewModel
import dev.johnoreilly.confetti.presentation.SearchViewModel
import dev.johnoreilly.confetti.presentation.SessionDetailsViewModel
import dev.johnoreilly.confetti.presentation.SessionsViewModel
import dev.johnoreilly.confetti.presentation.SettingsViewModel
import dev.johnoreilly.confetti.presentation.SpeakerDetailsViewModel
import dev.johnoreilly.confetti.presentation.SpeakersViewModel
import dev.johnoreilly.confetti.presentation.VenueViewModel
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.Provider

/** Makes the shared interface's ViewModels, each from what its screen is opened with. */
@Inject
class ViewModels(
    val app: AppViewModel.Factory,
    val settings: Provider<SettingsViewModel>,
    val onboarding: OnboardingViewModel.Factory,
    val conferences: ConferencesViewModel.Factory,
    val home: HomeViewModel.Factory,
    val sessions: SessionsViewModel.Factory,
    val sessionDetails: SessionDetailsViewModel.Factory,
    val speakers: SpeakersViewModel.Factory,
    val speakerDetails: SpeakerDetailsViewModel.Factory,
    val bookmarks: BookmarksViewModel.Factory,
    val account: AccountViewModel.Factory,
    val search: SearchViewModel.Factory,
    val conferenceAgent: ConferenceAgentViewModel.Factory,
    val conferencesVenue: ConferencesVenueViewModel.Factory,
    val venue: VenueViewModel.Factory,
)
