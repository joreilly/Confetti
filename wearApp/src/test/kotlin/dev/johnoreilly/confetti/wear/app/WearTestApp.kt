package dev.johnoreilly.confetti.wear.app

import android.app.Application
import dev.johnoreilly.confetti.di.AndroidBindings
import dev.johnoreilly.confetti.di.GraphOwner
import dev.johnoreilly.confetti.wear.components.NativeWearComponents
import dev.johnoreilly.confetti.wear.components.WearComponents
import dev.johnoreilly.confetti.wear.di.WearBindings
import dev.johnoreilly.confetti.wear.di.WearGraph
import dev.johnoreilly.confetti.wear.di.WearNetworkBindings
import dev.johnoreilly.confetti.wear.di.WearViewModelBindings
import dev.johnoreilly.confetti.wear.sdui.WearLiveryBindings
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createGraphFactory

/** The app's graph without what `ConfettiApplication` starts, drawing Confetti's own components. */
class WearTestApp : Application(), GraphOwner {
    override val graph: WearGraph by lazy { createGraphFactory<WearTestGraph.Factory>().create(this) }
}

@DependencyGraph(
    AppScope::class,
    bindingContainers = [
        AndroidBindings::class, WearBindings::class, WearViewModelBindings::class,
        WearNetworkBindings::class, WearLiveryBindings::class,
        NativeWearComponentsBindings::class,
    ],
)
interface WearTestGraph : WearGraph {
    @DependencyGraph.Factory
    interface Factory {
        fun create(@Provides application: Application): WearTestGraph
    }
}

@BindingContainer
object NativeWearComponentsBindings {
    @Provides
    fun wearComponents(): WearComponents = NativeWearComponents
}

/** An application whose graph is only what a test gives it, for what looks its dependencies up there. */
class GraphTestApp : Application(), GraphOwner {
    override lateinit var graph: Any
}
