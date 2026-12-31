package dev.johnoreilly.confetti.ui

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.StackAnimation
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
): StackAnimation<C, T> = gestureBackAnimation(backHandler, onBack, growsFromItem, pageBack, scope)
