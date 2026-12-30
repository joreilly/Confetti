package dev.johnoreilly.confetti.wear.app

import android.app.Application
import androidx.work.Configuration
import dev.johnoreilly.confetti.di.AndroidGraph
import dev.johnoreilly.confetti.di.GraphOwner

/** An application whose graph is what a test's fixture gives it. It starts none of what `ConfettiApplication` does. */
class GraphTestApp : Application(), GraphOwner, Configuration.Provider {
    override lateinit var graph: Any

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory((graph as AndroidGraph).workerFactory).build()
}
