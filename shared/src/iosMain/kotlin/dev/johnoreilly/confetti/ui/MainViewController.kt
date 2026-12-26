package dev.johnoreilly.confetti.ui

import androidx.compose.ui.window.ComposeUIViewController
import dev.johnoreilly.confetti.presentation.AppViewModel
import dev.johnoreilly.confetti.di.IosGraph
import dev.johnoreilly.confetti.ui.components.WithConferenceComponents

/** The app's one [AppViewModel], which the iOS app keeps for as long as it runs. */
fun createAppViewModel(graph: IosGraph): AppViewModel = graph.appViewModel.create()

fun MainViewController(
    graph: IosGraph,
    viewModel: AppViewModel,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
) = ComposeUIViewController {
    WithConferenceComponents(graph) { App(viewModel, graph.metroViewModelFactory, onSignIn = onSignIn, onSignOut = onSignOut) }
}
