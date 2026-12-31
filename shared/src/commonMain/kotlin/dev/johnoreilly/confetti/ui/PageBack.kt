package dev.johnoreilly.confetti.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.experimental.stack.ChildStack
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.PredictiveBackParams
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.StackAnimation
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.plus
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.scale
import com.arkivanov.decompose.extensions.compose.experimental.stack.animation.stackAnimation
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.materialPredictiveBackAnimatable
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.backhandler.BackEvent
import com.arkivanov.essenty.backhandler.BackHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A stack of pages which an item of one can grow into the next ([growsInto], [grownFromItem]). */
@OptIn(ExperimentalDecomposeApi::class, ExperimentalSharedTransitionApi::class)
@Composable
internal fun <C : Any, T : Any> GrowingPages(
    stack: Value<ChildStack<C, T>>,
    animation: (PageBack, CoroutineScope) -> StackAnimation<C, T>,
    content: @Composable (T) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val pageBack = remember { PageBack() }
    val current by stack.subscribeAsState()
    LaunchedEffect(current.active.instance) { pageBack.onPageChanged(current.active.instance) }
    SharedTransitionLayout {
        val shared = this
        ChildStack(stack = current, animation = animation(pageBack, scope)) { child ->
            val visibility = this
            val transition = remember(visibility, child.instance) {
                PageTransition(shared, visibility, onGrown = { pageBack.onGrown(child.instance, stack.value) })
            }
            CompositionLocalProvider(
                LocalPageTransition provides transition.takeIf { !pagesSlide && pageBack.shares(current) },
            ) {
                content(child.instance)
            }
        }
    }
}

/** What a back gesture does to the page on top: shrink it into the item it grew from, or move the page itself. */
@Stable
internal class PageBack {
    /** Each page an item grew into, and the page that item is on. */
    private val grownFrom = mutableMapOf<Any, Any>()

    /** The page a gesture last moved in Material's way, sharing nothing with the one below. */
    private var movedAlone: Any? by mutableStateOf(null)

    /** [page], on top of [stack], was seen growing from an item of the page below. */
    fun onGrown(page: Any, stack: ChildStack<*, *>) {
        if (stack.active.instance !== page) return // It is on its way out.
        val below = stack.backStack.lastOrNull()?.instance ?: return
        grownFrom.keys.retainAll { known -> stack.items.any { it.instance === known } }
        grownFrom[page] = below
    }

    /**
     * Whether a gesture that starts now shrinks the top page of [stack]. Not if it was opened some other
     * way (a link, a speaker's name), when there is nothing below for it to shrink into.
     */
    fun startGesture(stack: ChildStack<*, *>): Boolean {
        val page = stack.active.instance
        val below = stack.backStack.lastOrNull()?.instance
        val shrinks = below != null && grownFrom[page] === below
        movedAlone = page.takeUnless { shrinks }
        return shrinks
    }

    /** [page] is on top now, so coming back later to one whose gesture was cancelled shares again. */
    fun onPageChanged(page: Any) {
        if (movedAlone !== page) movedAlone = null
    }

    /**
     * Whether the pages of [stack] share what they have in common. Not while Material's gesture moves the
     * top one: the items of the page behind would wait, invisible, for a transition that doesn't run.
     */
    fun shares(stack: ChildStack<*, *>): Boolean = movedAlone !== stack.active.instance
}

/** Android's animation: a gesture moves the page as Material does, unless it shrinks into the item it grew from. */
@OptIn(ExperimentalDecomposeApi::class)
internal fun <C : Any, T : Any> gestureBackAnimation(
    backHandler: BackHandler,
    onBack: () -> Unit,
    growsFromItem: (T) -> Boolean,
    pageBack: PageBack,
    scope: CoroutineScope,
): StackAnimation<C, T> =
    stackAnimation(
        predictiveBackParams = { stack ->
            var shrinks = false
            PredictiveBackParams(
                backHandler = EasedBackHandler(backHandler, scope, eases = { shrinks }),
                onBack = onBack,
                // Without one the gesture moves what the two pages share.
                animatable = {
                    shrinks = pageBack.startGesture(stack)
                    if (shrinks) null else materialPredictiveBackAnimatable(it)
                },
            )
        },
        selector = { child, otherChild, _, _ ->
            if (growsFromItem(child.instance) || growsFromItem(otherChild.instance)) fade() else fade() + scale()
        },
    )

/** Plays a cancelled gesture back to its start where it [eases]: Decompose jumps there. */
private class EasedBackHandler(
    private val handler: BackHandler,
    private val scope: CoroutineScope,
    private val eases: () -> Boolean,
) : BackHandler {
    private val callbacks = mutableMapOf<BackCallback, EasedBackCallback>()

    override fun isRegistered(callback: BackCallback): Boolean = callback in callbacks

    override fun register(callback: BackCallback) {
        val eased = EasedBackCallback(callback, scope, eases)
        callbacks[callback] = eased
        handler.register(eased)
    }

    override fun unregister(callback: BackCallback) {
        val eased = callbacks.remove(callback) ?: return
        eased.stop()
        handler.unregister(eased)
    }
}

private class EasedBackCallback(
    private val callback: BackCallback,
    private val scope: CoroutineScope,
    private val eases: () -> Boolean,
) : BackCallback(callback.isEnabled, callback.priority) {
    private var last: BackEvent? = null
    private var easing: Job? = null

    fun stop() {
        easing?.cancel()
        easing = null
    }

    override fun onBackStarted(backEvent: BackEvent) {
        val wasEasing = easing != null
        stop()
        last = null
        // To the animation a gesture that starts while the last one eases back is the same one.
        if (!wasEasing) callback.onBackStarted(backEvent)
    }

    override fun onBackProgressed(backEvent: BackEvent) {
        last = backEvent
        callback.onBackProgressed(backEvent)
    }

    override fun onBackCancelled() {
        val from = last
        if (from == null || !eases()) return callback.onBackCancelled()
        easing = scope.launch {
            // At an even pace: the pages' transition, which the progress is a point in, has its own easing.
            val spec = tween<Float>((from.progress * RETURN_MS).roundToInt(), easing = LinearEasing)
            animate(initialValue = from.progress, targetValue = 0f, animationSpec = spec) { progress, _ ->
                callback.onBackProgressed(from.copy(progress = progress.coerceIn(0f, 1f)))
            }
            easing = null
            callback.onBackCancelled()
        }
    }

    override fun onBack() {
        stop()
        callback.onBack()
    }
}

/** How long a cancelled gesture that was at its end takes to play back. */
private const val RETURN_MS = 300
