package dev.johnoreilly.confetti.wear.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.onAllNodesWithText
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
        appTest("launchHomeWithNoConference") {
            compose.waitUntil {
                appComponent.config !is Config.Loading
            }

            assertEquals(Config.Conferences, appComponent.config)

            compose.onNodeWithText("Conferences")
                .assertExists()
            compose.waitForText("KotlinConf 2023")
        }
    }

    koinFixture { AppFixture(TestFixtures.kotlinConf2023.id) } asContextForEach {
        appTest("launchHomeWithConference") {
            compose.waitUntil {
                appComponent.config !is Config.Loading
            }

            assertEquals(Config.Home(null, TestFixtures.kotlinConf2023.id), appComponent.config)

            compose.onNodeWithText("Conference Days")
                .assertExists()
            // Its first day, 12 April 2023, which only the server knows.
            compose.waitForText("Wednesday")
        }
    }
})

/** The server's answer arrives in real time, so a little after the screen does. */
private fun ComposeUiTest.waitForText(text: String) =
    waitUntil("\"$text\" shows", timeoutMillis = 10_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
