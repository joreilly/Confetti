package dev.johnoreilly.confetti.car.utils

import androidx.car.app.Screen
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.johnoreilly.confetti.car.CarGraph
import dev.johnoreilly.confetti.di.graph
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** A ViewModel of this screen's own, from its factory [F], cleared when the screen is destroyed. */
inline fun <reified T : ViewModel, reified F : ManualViewModelAssistedFactory> Screen.screenViewModel(
    crossinline create: F.() -> T,
): T {
    val factory = carContext.graph<CarGraph>().metroViewModelFactory.createManuallyAssistedFactory(F::class)
    val store = ViewModelStore()
    lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) = store.clear()
    })
    return ViewModelProvider.create(store, viewModelFactory { initializer { factory().create() } })[T::class]
}

/** Draws the screen again for each value of [flow], after [onEach]. */
fun <T> Screen.invalidateOn(flow: Flow<T>, onEach: (T) -> Unit = {}) {
    lifecycleScope.launch {
        flow.collect {
            onEach(it)
            invalidate()
        }
    }
}
