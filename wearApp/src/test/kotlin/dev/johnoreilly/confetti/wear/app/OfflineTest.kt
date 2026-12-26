package dev.johnoreilly.confetti.wear.app

import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.wear.navigation.Config
import org.robolectric.shadows.ShadowSettings

val OfflineTest by testSuite {
    robolectricTestSuite<OfflineTestContent>("SDK 30", testConfig = wearApp())
}

internal class OfflineTestContent : RobolectricTestSuiteContent({
    testFixture { AppFixture() } asContextForEach {
        test("offlineTest") {
            val activity = rule.activity

            val appComponent = activity.appComponent

            ShadowSettings.setAirplaneMode(true)

            appComponent.navigateTo(Config.Home(null, "test"))

            kotlin.test.assertEquals(Config.Home(null, "test"), appComponent.config)
        }
    }
})
