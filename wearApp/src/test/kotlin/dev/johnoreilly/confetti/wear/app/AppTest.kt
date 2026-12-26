package dev.johnoreilly.confetti.wear.app

import androidx.compose.ui.test.onNodeWithText
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.wear.navigation.Config
import dev.johnoreilly.confetti.wear.preview.TestFixtures
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals

val AppTest by testSuite {
    robolectricTestSuite<AppTestContent>("SDK 30", testConfig = wearApp())
}

internal class AppTestContent : RobolectricTestSuiteContent({
    testFixture { AppFixture() } asContextForEach {
        test("launchHomeWithNoConference", testConfig = TestConfig.testScope(isEnabled = true, timeout = 15.seconds)) {
            val activity = rule.activity

            val appComponent = activity.appComponent

            rule.waitUntil {
                appComponent.config !is Config.Loading
            }

            assertEquals(Config.Conferences, appComponent.config)

            rule.onNodeWithText("Conferences")
                .assertExists()
        }
    }

    testFixture { AppFixture(TestFixtures.kotlinConf2023.id) } asContextForEach {
        test("launchHomeWithConference") {
            val activity = rule.activity

            val appComponent = activity.appComponent

            rule.waitUntil {
                appComponent.config !is Config.Loading
            }

            assertEquals(Config.Home(null, TestFixtures.kotlinConf2023.id), appComponent.config)

            rule.onNodeWithText("Conference Days")
                .assertExists()
        }
    }
})
