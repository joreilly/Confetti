package dev.johnoreilly.confetti.tv

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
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
        Robolectric.buildActivity(MainActivity::class.java).use { it.setup() }
    }
})
