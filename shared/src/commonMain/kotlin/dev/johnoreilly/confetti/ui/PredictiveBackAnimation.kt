package dev.johnoreilly.confetti.ui

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.PredictiveBackParams
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.StackAnimation
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.StackAnimator
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.stackAnimation
import com.arkivanov.essenty.backhandler.BackHandler

/** How a screen comes and goes on this platform; [isPredictiveBack] while a back gesture drives it. */
@ExperimentalDecomposeApi
internal expect fun screenAnimator(isPredictiveBack: Boolean): StackAnimator

/** The platform's back gesture, null where it has none. */
@ExperimentalDecomposeApi
internal expect fun screenPredictiveBack(backHandler: BackHandler, onBack: () -> Unit): PredictiveBackParams?

@ExperimentalDecomposeApi
internal fun <C : Any, T : Any> screenAnimation(
    backHandler: BackHandler,
    onBack: () -> Unit,
    animator: (isPredictiveBack: Boolean) -> StackAnimator? = ::screenAnimator,
): StackAnimation<C, T> =
    stackAnimation(
        predictiveBackParams = { screenPredictiveBack(backHandler, onBack) },
        selector = { _, _, _, isPredictiveBack -> animator(isPredictiveBack) },
    )
