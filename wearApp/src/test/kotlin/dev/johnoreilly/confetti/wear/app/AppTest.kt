package dev.johnoreilly.confetti.wear.app

import androidx.compose.ui.test.onNodeWithText
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.testing.koinFixture
import dev.johnoreilly.confetti.wear.navigation.Config
import dev.johnoreilly.confetti.wear.preview.TestFixtures
import kotlin.test.assertEquals

val AppTest by testSuite {
    robolectricTestSuite<AppTestContent>("SDK 30", testConfig = wearApp())
}

internal class AppTestContent : RobolectricTestSuiteContent({
    koinFixture { AppFixture() } asContextForEach {
        appTest("launchHomeWithNoConference") { appComponent ->
            waitUntil {
                appComponent.config !is Config.Loading
            }

            assertEquals(Config.Conferences, appComponent.config)

            onNodeWithText("Conferences")
                .assertExists()
        }
    }

    koinFixture { AppFixture(TestFixtures.kotlinConf2023.id) } asContextForEach {
        appTest("launchHomeWithConference") { appComponent ->
            waitUntil {
                appComponent.config !is Config.Loading
            }

            assertEquals(Config.Home(null, TestFixtures.kotlinConf2023.id), appComponent.config)

            onNodeWithText("Conference Days")
                .assertExists()
        }
    }
})
