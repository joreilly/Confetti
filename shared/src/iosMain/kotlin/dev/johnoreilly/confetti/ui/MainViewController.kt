package dev.johnoreilly.confetti.ui

import androidx.compose.ui.window.ComposeUIViewController
import dev.johnoreilly.confetti.decompose.AppViewModel
import dev.johnoreilly.confetti.ui.components.WithConferenceComponents

/** The app's one [AppViewModel], which the iOS app keeps for as long as it runs. */
fun createAppViewModel(): AppViewModel = AppViewModel()

fun MainViewController(
    viewModel: AppViewModel,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
) = ComposeUIViewController {
    WithConferenceComponents { App(viewModel, onSignIn = onSignIn, onSignOut = onSignOut) }
}
