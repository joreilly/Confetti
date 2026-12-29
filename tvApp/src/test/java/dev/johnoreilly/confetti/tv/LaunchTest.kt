package dev.johnoreilly.confetti.tv

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.tv.ui.NativeTvComponents
import kotlin.test.assertFalse
import kotlin.test.assertSame
import org.robolectric.Robolectric
import dev.johnoreilly.confetti.tv.ui.TvComponents
import org.koin.android.ext.android.get
import dev.johnoreilly.confetti.testing.FakeServer
import dev.johnoreilly.confetti.testing.koinFixture
import org.koin.core.context.loadKoinModules

/** Opens the app with its real [TvApplication], so a dependency missing from Koin fails here. */
val LaunchTest by testSuite {
    robolectricTestSuite<LaunchTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            application = TvApplication::class
        },
    )
}

internal class LaunchTestContent : RobolectricTestSuiteContent({
    // TvApplication starts Koin itself: the server is replaced before the activity opens.
    koinFixture { FakeServer().also { loadKoinModules(it.module()) } } asContextForEach {
        test("opensWithTheTvsOwnCards") {
            Robolectric.buildActivity(MainActivity::class.java).use { controller ->
                val activity = controller.setup().get()

                assertFalse(activity.isFinishing)
                // Livery is off until Remote Config turns it on.
                assertSame(NativeTvComponents, activity.get<TvComponents>())
            }
        }
    }
})
