package dev.johnoreilly.confetti.tv

import android.app.Application
import android.content.Context
import dev.johnoreilly.confetti.di.AndroidBindings
import dev.johnoreilly.confetti.di.ConfettiGraph
import dev.johnoreilly.confetti.di.DirectNetworkBindings
import dev.johnoreilly.confetti.di.graphOwner
import dev.johnoreilly.confetti.tv.livery.TvLiveryBindings
import dev.johnoreilly.confetti.tv.ui.TvComponents
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides

/**
 * The TV app's dependency graph. The shared bindings are enough beside its cards: the TV app only
 * reads conference data (no sign-in, bookmarks, notifications or Wear sync).
 */
@DependencyGraph(
    AppScope::class,
    bindingContainers = [AndroidBindings::class, DirectNetworkBindings::class, TvLiveryBindings::class],
)
interface TvGraph : ConfettiGraph {
    val tvComponents: TvComponents

    @DependencyGraph.Factory
    interface Factory {
        fun create(@Provides application: Application): TvGraph
    }

    /** The application of an app with this graph. */
    interface Owner {
        val graph: TvGraph
    }
}

val Context.tvGraph: TvGraph get() = graphOwner<TvGraph.Owner>().graph
