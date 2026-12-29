@file:Suppress("UnstableApiUsage")

package dev.johnoreilly.confetti.wear

import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.decompose.ConferencesComponent
import dev.johnoreilly.confetti.testing.koinFixture
import dev.johnoreilly.confetti.wear.conferences.ConferencesView
import dev.johnoreilly.confetti.wear.preview.TestFixtures.conferences
import dev.johnoreilly.confetti.wear.screenshots.ScreenshotFixture
import dev.johnoreilly.confetti.wear.screenshots.WearDevice
import dev.johnoreilly.confetti.wear.screenshots.a11yTest
import dev.johnoreilly.confetti.wear.screenshots.screenshotTest
import dev.johnoreilly.confetti.wear.screenshots.wearDevices
import dev.johnoreilly.confetti.wear.screenshots.wearScreenshots

val ConferenceScreenTest by testSuite {
    wearDevices.forEach { device ->
        robolectricTestSuite<ConferenceScreenTestContent>(device.name, arguments = arrayOf(device), testConfig = wearScreenshots())
    }
}

internal class ConferenceScreenTestContent(device: WearDevice) : RobolectricTestSuiteContent({
    koinFixture { ScreenshotFixture("ConferenceScreenTest", device, tolerance = 0.03f) } asContextForEach {
        screenshotTest("conferencesScreen") {
            val columnState = TransformingLazyColumnState()

            compose.setContent {
                TestScaffold {
                    ConferencesView(
                        columnState = columnState,
                        uiState = ConferencesComponent.Success(
                            conferences.groupBy { it.days.first().year }
                        ),
                        navigateToConference = {},
                    )
                }
            }
            compose.onNodeWithText("KotlinConf 2023").assertIsDisplayed()
            takeScreenshot()

            columnState.requestScrollToItem(20, 0)
            takeScreenshot("_end")
        }

        screenshotTest("conferencesScreenA11y", testConfig = a11yTest) {
            compose.setContent {
                TestScaffold {
                    ConferencesView(
                        uiState = ConferencesComponent.Success(
                            conferences.groupBy { it.days.first().year }
                        ),
                        navigateToConference = {},
                    )
                }
            }

            compose.onNodeWithText("KotlinConf 2023")
                .assertIsDisplayed()
                // TODO https://github.com/google/horologist/issues/2039
    //                    .assertHasClickAction()
                .assertTouchHeightIsEqualTo(52.dp)

            takeScreenshot()

            scrollToBottom()
            takeScreenshot("_end")

            compose.onNodeWithText("Conferences")
                .assertIsDisplayed()
                .assertHasNoClickAction()
        }
    }
})
