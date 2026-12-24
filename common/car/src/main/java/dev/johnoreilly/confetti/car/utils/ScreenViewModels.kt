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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** A ViewModel of this screen's own, cleared when the screen is destroyed. */
inline fun <reified T : ViewModel> Screen.screenViewModel(crossinline create: () -> T): T {
    val store = ViewModelStore()
    lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) = store.clear()
    })
    return ViewModelProvider.create(store, viewModelFactory { initializer { create() } })[T::class]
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
