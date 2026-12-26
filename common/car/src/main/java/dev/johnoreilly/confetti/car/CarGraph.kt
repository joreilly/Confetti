package dev.johnoreilly.confetti.car

import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.auth.Authentication
import dev.zacsweers.metrox.viewmodel.ViewModelGraph

/** What the car screens need from the graph of the app that shows them. */
interface CarGraph : ViewModelGraph {
    val authentication: Authentication
    val signInProcess: SignInProcess
}
