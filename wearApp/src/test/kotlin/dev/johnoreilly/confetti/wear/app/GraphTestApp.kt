package dev.johnoreilly.confetti.wear.app

import android.app.Application
import androidx.work.Configuration
import dev.johnoreilly.confetti.wear.di.WearGraph

/** An application whose graph is what a test's fixture gives it. It starts none of what `ConfettiApplication` does. */
class GraphTestApp : Application(), WearGraph.Owner, Configuration.Provider {
    override lateinit var graph: WearGraph

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(graph.workerFactory).build()
}
