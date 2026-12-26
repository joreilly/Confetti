package dev.johnoreilly.confetti.di

import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.MetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import kotlin.reflect.KClass

/**
 * The scope of the shared interface's (`App`) ViewModels. A graph that draws it has this as an
 * additional scope; the watch and TV apps, which draw their own, don't.
 */
abstract class AppUiScope private constructor()

/** Makes the ViewModels an app's graph has, each from what its screen is opened with. */
@Inject
@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
class ConfettiViewModelFactory(
    override val viewModelProviders: Map<KClass<out ViewModel>, () -> ViewModel>,
    override val assistedFactoryProviders: Map<KClass<out ViewModel>, () -> ViewModelAssistedFactory>,
    override val manualAssistedFactoryProviders:
        Map<KClass<out ManualViewModelAssistedFactory>, () -> ManualViewModelAssistedFactory>,
) : MetroViewModelFactory()
