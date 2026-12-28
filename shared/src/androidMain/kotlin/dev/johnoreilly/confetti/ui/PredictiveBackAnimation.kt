package dev.johnoreilly.confetti.ui

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.PredictiveBackParams
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.StackAnimation
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.plus
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.scale
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.stackAnimation
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.materialPredictiveBackAnimatable
import com.arkivanov.essenty.backhandler.BackHandler

internal actual val pagesSlide: Boolean = false

@ExperimentalDecomposeApi
internal actual fun <C : Any, T : Any> predictiveBackAnimation(
    backHandler: BackHandler,
    onBack: () -> Unit,
    growsFromItem: (T) -> Boolean,
): StackAnimation<C, T> =
    stackAnimation(
        predictiveBackParams = { stack ->
            PredictiveBackParams(
                backHandler = backHandler,
                onBack = onBack,
                // Without one the gesture moves what the two pages share.
                animatable = { if (growsFromItem(stack.active.instance)) null else materialPredictiveBackAnimatable(it) },
            )
        },
        selector = { child, otherChild, _, _ ->
            if (growsFromItem(child.instance) || growsFromItem(otherChild.instance)) fade() else fade() + scale()
        },
    )
