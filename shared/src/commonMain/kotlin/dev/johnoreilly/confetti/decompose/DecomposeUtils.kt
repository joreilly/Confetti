package dev.johnoreilly.confetti.decompose

import com.arkivanov.decompose.Cancellation
import com.arkivanov.decompose.Child
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.LifecycleOwner
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.essenty.lifecycle.subscribe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext

fun LifecycleOwner.coroutineScope(
    context: CoroutineContext = Dispatchers.Main.immediate,
): CoroutineScope {
    val scope = CoroutineScope(context + SupervisorJob())
    lifecycle.doOnDestroy(scope::cancel)

    return scope
}

fun <T : Any> StateFlow<T>.asValue(
    lifecycle: Lifecycle,
    context: CoroutineContext = Dispatchers.Main.immediate,
): Value<T> =
    asValue(
        initialValue = value,
        lifecycle = lifecycle,
        context = context,
    )

fun <T : Any> Flow<T>.asValue(
    initialValue: T,
    lifecycle: Lifecycle,
    context: CoroutineContext = Dispatchers.Main.immediate,
): Value<T> {
    val value = MutableValue(initialValue)
    var scope: CoroutineScope? = null

    lifecycle.subscribe(
        onStart = {
            scope = CoroutineScope(context).apply {
                launch {
                    collect { value.value = it }
                }
            }
        },
        onStop = {
            scope?.cancel()
            scope = null
        }
    )

    return value
}

/**
 * Calls [observe] with the active child, now and each time another becomes active, and cancels what
 * it returned for the one before.
 */
internal fun <C : Any, T : Any> Value<ChildStack<C, T>>.observeActive(
    observe: (Child.Created<C, T>) -> Cancellation?,
): Cancellation {
    var active: Child.Created<C, T>? = null
    var inner: Cancellation? = null
    val outer = subscribe { stack ->
        val previous = active
        if (previous == null || previous.instance !== stack.active.instance) {
            active = stack.active
            inner?.cancel()
            inner = observe(stack.active)
        }
    }
    return Cancellation {
        outer.cancel()
        inner?.cancel()
    }
}
