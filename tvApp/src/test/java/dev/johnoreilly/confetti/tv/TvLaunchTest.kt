package dev.johnoreilly.confetti.tv

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.di.graph
import dev.johnoreilly.confetti.tv.ui.NativeTvComponents
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.robolectric.Robolectric

/** The TV app starts: its activity finds everything it draws with in the app's graph. */
val TvLaunchTest by testSuite {
    robolectricTestSuite<TvLaunchTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            application = TvApplication::class
        },
    )
}

internal class TvLaunchTestContent : RobolectricTestSuiteContent({
    test("activityStarts") {
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            val activity = controller.setup().get()

            assertFalse(activity.isFinishing)
            // Livery is off until Remote Config turns it on.
            assertSame(NativeTvComponents, activity.graph<TvGraph>().tvComponents)
        }
    }
})
