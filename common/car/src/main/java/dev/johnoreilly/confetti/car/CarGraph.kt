package dev.johnoreilly.confetti.car

import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.decompose.DefaultBookmarksComponent
import dev.johnoreilly.confetti.decompose.DefaultConferencesComponent
import dev.johnoreilly.confetti.decompose.DefaultConferencesVenueComponent
import dev.johnoreilly.confetti.decompose.DefaultSearchComponent
import dev.johnoreilly.confetti.decompose.DefaultSessionDetailsComponent
import dev.johnoreilly.confetti.decompose.DefaultSessionsComponent
import dev.johnoreilly.confetti.decompose.DefaultSpeakerDetailsComponent
import dev.johnoreilly.confetti.decompose.DefaultSpeakersComponent

/** What the car screens need from the graph of the app that shows them. */
interface CarGraph {
    val authentication: Authentication
    val signInProcess: SignInProcess

    val speakersComponent: DefaultSpeakersComponent.Factory
    val speakerDetailsComponent: DefaultSpeakerDetailsComponent.Factory
    val conferencesVenueComponent: DefaultConferencesVenueComponent.Factory
    val searchComponent: DefaultSearchComponent.Factory
    val bookmarksComponent: DefaultBookmarksComponent.Factory
    val sessionsComponent: DefaultSessionsComponent.Factory
    val sessionDetailsComponent: DefaultSessionDetailsComponent.Factory
    val conferencesComponent: DefaultConferencesComponent.Factory
}
