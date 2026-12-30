package dev.johnoreilly.confetti.di

import dev.johnoreilly.confetti.decompose.AccountViewModel
import dev.johnoreilly.confetti.decompose.AppViewModel
import dev.johnoreilly.confetti.decompose.BookmarksViewModel
import dev.johnoreilly.confetti.decompose.ConferenceAgentViewModel
import dev.johnoreilly.confetti.decompose.ConferencesViewModel
import dev.johnoreilly.confetti.decompose.ConferencesVenueViewModel
import dev.johnoreilly.confetti.decompose.HomeViewModel
import dev.johnoreilly.confetti.decompose.OnboardingViewModel
import dev.johnoreilly.confetti.decompose.SearchViewModel
import dev.johnoreilly.confetti.decompose.SessionDetailsViewModel
import dev.johnoreilly.confetti.decompose.SessionsViewModel
import dev.johnoreilly.confetti.decompose.SettingsViewModel
import dev.johnoreilly.confetti.decompose.SpeakerDetailsViewModel
import dev.johnoreilly.confetti.decompose.SpeakersViewModel
import dev.johnoreilly.confetti.decompose.VenueViewModel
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
