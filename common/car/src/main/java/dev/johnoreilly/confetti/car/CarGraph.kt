package dev.johnoreilly.confetti.car

import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.di.ViewModels

/** What the car screens need from the graph of the app that shows them. */
interface CarGraph {
    val authentication: Authentication
    val signInProcess: SignInProcess
    val viewModels: ViewModels
}
