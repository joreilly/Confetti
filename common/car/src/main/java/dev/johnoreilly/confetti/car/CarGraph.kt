package dev.johnoreilly.confetti.car

import android.content.Context
import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.di.ViewModels
import dev.johnoreilly.confetti.di.graphOwner

/** What the car screens need from the graph of the app that shows them. */
interface CarGraph {
    val authentication: Authentication
    val signInProcess: SignInProcess
    val viewModels: ViewModels

    /** The application of an app with this graph. */
    interface Owner {
        val graph: CarGraph
    }
}

val Context.carGraph: CarGraph get() = graphOwner<CarGraph.Owner>().graph
