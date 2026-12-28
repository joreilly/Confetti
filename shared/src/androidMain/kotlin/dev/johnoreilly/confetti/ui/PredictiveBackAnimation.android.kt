package dev.johnoreilly.confetti.ui

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.PredictiveBackParams
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.StackAnimator
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.plus
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.scale
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.materialPredictiveBackAnimatable
import com.arkivanov.essenty.backhandler.BackHandler

@ExperimentalDecomposeApi
internal actual fun screenAnimator(isPredictiveBack: Boolean): StackAnimator = fade() + scale()

@ExperimentalDecomposeApi
internal actual fun screenPredictiveBack(backHandler: BackHandler, onBack: () -> Unit): PredictiveBackParams? =
    PredictiveBackParams(
        backHandler = backHandler,
        onBack = onBack,
        animatable = ::materialPredictiveBackAnimatable,
    )
