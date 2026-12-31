package dev.johnoreilly.confetti.ui

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.StackAnimation
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.plus
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.scale
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.stackAnimation
import com.arkivanov.essenty.backhandler.BackHandler
import kotlinx.coroutines.CoroutineScope

internal actual val pagesSlide: Boolean = false

@ExperimentalDecomposeApi
internal actual fun <C : Any, T : Any> predictiveBackAnimation(
    backHandler: BackHandler,
    onBack: () -> Unit,
    growsFromItem: (T) -> Boolean,
    pageBack: PageBack,
    scope: CoroutineScope,
): StackAnimation<C, T> =
    stackAnimation(
        selector = { child, otherChild, _, _ ->
            if (growsFromItem(child.instance) || growsFromItem(otherChild.instance)) fade() else fade() + scale()
        },
    )
