package dev.johnoreilly.confetti.ui

import dev.johnoreilly.confetti.ui.components.WithConferenceComponents
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.ExperimentalComposeApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.PredictiveBackGestureIcon
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.PredictiveBackGestureOverlay
import com.arkivanov.essenty.backhandler.BackDispatcher
import dev.johnoreilly.confetti.decompose.DefaultAppComponent
import dev.johnoreilly.confetti.di.IosGraph
import dev.johnoreilly.confetti.ui.icons.MaterialSymbols

@OptIn(ExperimentalDecomposeApi::class, ExperimentalComposeApi::class)
fun MainViewController(
    graph: IosGraph,
    component: DefaultAppComponent,
    backDispatcher: BackDispatcher,
) = ComposeUIViewController {
    PredictiveBackGestureOverlay(
        backDispatcher = backDispatcher,
        backIcon = { progress, _ ->
            PredictiveBackGestureIcon(
                imageVector = MaterialSymbols.ArrowBackIosNew,
                progress = progress,
            )
        },
        modifier = Modifier.fillMaxSize(),
        endEdgeEnabled = false,
    ) {
        WithConferenceComponents(graph) { App(component) }
    }
}
