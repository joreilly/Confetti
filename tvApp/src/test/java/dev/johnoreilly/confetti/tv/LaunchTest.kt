package dev.johnoreilly.confetti.tv

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.di.GraphOwner
import dev.johnoreilly.confetti.tv.ui.NativeTvComponents
import dev.zacsweers.metro.createDynamicGraphFactory
import kotlin.test.assertFalse
import kotlin.test.assertSame
import org.robolectric.Robolectric
import dev.johnoreilly.confetti.testing.FakeServer

/** Opens the app with its own graph, but for the server. */
val LaunchTest by testSuite {
    robolectricTestSuite<LaunchTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            application = TvTestApp::class
        },
    )
}

internal class LaunchTestContent : RobolectricTestSuiteContent({
    testFixture { TvFixture() } asContextForEach {
        test("opensWithTheTvsOwnCards") {
            Robolectric.buildActivity(MainActivity::class.java).use { controller ->
                val activity = controller.setup().get()

                assertFalse(activity.isFinishing)
                // Livery is off until Remote Config turns it on.
                assertSame(NativeTvComponents, graph.tvComponents)
            }
        }
    }
})

private class TvFixture : AutoCloseable {
    private val server = FakeServer()
    private val app: TvTestApp = ApplicationProvider.getApplicationContext()
    val graph = createDynamicGraphFactory<TvGraph.Factory>(server).create(app).also { app.graph = it }

    override fun close() = server.close()
}

/** An application whose graph is what a test's fixture gives it. */
class TvTestApp : Application(), GraphOwner {
    override lateinit var graph: Any
}
