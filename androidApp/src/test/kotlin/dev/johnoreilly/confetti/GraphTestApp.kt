package dev.johnoreilly.confetti

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import dev.johnoreilly.confetti.di.AndroidGraph
import dev.johnoreilly.confetti.di.GraphOwner
import dev.johnoreilly.confetti.di.PhoneGraph
import dev.johnoreilly.confetti.testing.FakeServer
import dev.zacsweers.metro.createDynamicGraphFactory

/** An application whose graph is what a test's fixture gives it. It starts none of what `ConfettiApplication` does. */
class GraphTestApp : Application(), GraphOwner, Configuration.Provider {
    override lateinit var graph: Any

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory((graph as AndroidGraph).workerFactory).build()
}

/** The phone app's own graph, with [server] in place of Confetti's. */
class PhoneFixture : AutoCloseable {
    val server = FakeServer()
    val app: GraphTestApp = ApplicationProvider.getApplicationContext()
    val graph: PhoneGraph = createDynamicGraphFactory<PhoneGraph.Factory>(server).create(app).also { app.graph = it }

    override fun close() = server.close()
}
