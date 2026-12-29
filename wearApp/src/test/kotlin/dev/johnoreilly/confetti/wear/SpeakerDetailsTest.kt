@file:Suppress("UnstableApiUsage")

package dev.johnoreilly.confetti.wear

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.decompose.SpeakerDetailsUiState
import dev.johnoreilly.confetti.testing.koinFixture
import dev.johnoreilly.confetti.wear.preview.TestFixtures
import dev.johnoreilly.confetti.wear.screenshots.ScreenshotFixture
import dev.johnoreilly.confetti.wear.screenshots.WearDevice
import dev.johnoreilly.confetti.wear.screenshots.a11yTest
import dev.johnoreilly.confetti.wear.screenshots.screenshotTest
import dev.johnoreilly.confetti.wear.screenshots.wearScreenshots
import dev.johnoreilly.confetti.wear.speakerdetails.SpeakerDetailsView

/**
 * Speaker details is a scrolling detail view with avatar + bio. One device
 * is sufficient — multi-device coverage belongs on the list/hero screens.
 */
val SpeakerDetailsTest by testSuite {
    robolectricTestSuite<SpeakerDetailsTestContent>("GenericLargeRound", testConfig = wearScreenshots())
}

internal class SpeakerDetailsTestContent : RobolectricTestSuiteContent({
    koinFixture { ScreenshotFixture("SpeakerDetailsTest", WearDevice.GenericLargeRound, tolerance = 0.02f) } asContextForEach {
        screenshotTest("speakerDetailsScreen") {
            val columnState = TransformingLazyColumnState()

            compose.setContent {
                TestScaffold {
                    SpeakerDetailsView(
                        columnState = columnState,
                        uiState = SpeakerDetailsUiState.Success("myconf", TestFixtures.JohnOreillySpeakerDetails),
                    )
                }
            }
            compose.onNodeWithText("John O'Reilly").assertIsDisplayed()
            takeScreenshot()

            columnState.requestScrollToItem(20, 0)
            takeScreenshot("_end")
        }

        screenshotTest("speakerDetailsScreenA11y", testConfig = a11yTest) {
            compose.setContent {
                TestScaffold {
                    SpeakerDetailsView(
                        uiState = SpeakerDetailsUiState.Success("myconf", TestFixtures.JohnOreillySpeakerDetails),
                    )
                }
            }
            compose.onNodeWithText("John O'Reilly").assertIsDisplayed()
            takeScreenshot()

            scrollToBottom()
            takeScreenshot("_end")
        }
    }
})
