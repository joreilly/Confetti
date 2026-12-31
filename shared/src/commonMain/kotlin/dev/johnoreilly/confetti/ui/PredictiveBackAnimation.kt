package dev.johnoreilly.confetti.ui

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.StackAnimation
import com.arkivanov.essenty.backhandler.BackHandler
import kotlinx.coroutines.CoroutineScope

/** Whether a page slides in as the platform's own do, rather than an item of a list growing into it. */
internal expect val pagesSlide: Boolean

/**
 * A page opens over the last with a fade, and grows or shrinks a little, unless it [growsFromItem]: then
 * what the two share moves, and the rest only fades. [pageBack] decides which way a back gesture goes.
 */
@ExperimentalDecomposeApi
internal expect fun <C : Any, T : Any> predictiveBackAnimation(
    backHandler: BackHandler,
    onBack: () -> Unit,
    growsFromItem: (T) -> Boolean,
    pageBack: PageBack,
    scope: CoroutineScope,
): StackAnimation<C, T>
