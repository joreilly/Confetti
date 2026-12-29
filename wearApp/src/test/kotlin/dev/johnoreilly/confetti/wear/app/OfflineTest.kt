package dev.johnoreilly.confetti.wear.app

import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.testing.koinFixture
import dev.johnoreilly.confetti.wear.navigation.Config
import kotlin.test.assertEquals
import org.robolectric.shadows.ShadowSettings

val OfflineTest by testSuite {
    robolectricTestSuite<OfflineTestContent>("SDK 30", testConfig = wearApp())
}

internal class OfflineTestContent : RobolectricTestSuiteContent({
    koinFixture { AppFixture() } asContextForEach {
        appTest("offlineTest") { appComponent ->
            ShadowSettings.setAirplaneMode(true)

            appComponent.navigateTo(Config.Home(null, "test"))

            assertEquals(Config.Home(null, "test"), appComponent.config)
        }
    }
})
