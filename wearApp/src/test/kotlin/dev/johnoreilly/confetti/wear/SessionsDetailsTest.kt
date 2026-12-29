@file:Suppress("UnstableApiUsage")

package dev.johnoreilly.confetti.wear

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.decompose.SessionDetailsUiState
import dev.johnoreilly.confetti.testing.koinFixture
import dev.johnoreilly.confetti.wear.preview.TestFixtures.conference
import dev.johnoreilly.confetti.wear.preview.TestFixtures.sessionDetails
import dev.johnoreilly.confetti.wear.screenshots.ScreenshotFixture
import dev.johnoreilly.confetti.wear.screenshots.WearDevice
import dev.johnoreilly.confetti.wear.screenshots.a11yTest
import dev.johnoreilly.confetti.wear.screenshots.screenshotTest
import dev.johnoreilly.confetti.wear.screenshots.wearScreenshots
import dev.johnoreilly.confetti.wear.sessiondetails.SessionDetailView

/**
 * Session details is a scrolling detail view — the layout behaviour is
 * adequately covered by a single large-round device. The list screens
 * upstream ([SessionsScreenTest]) exercise font-scale and small-round
 * variants for us.
 */
val SessionsDetailsTest by testSuite {
    robolectricTestSuite<SessionsDetailsTestContent>("GenericLargeRound", testConfig = wearScreenshots())
}

private val uiState = SessionDetailsUiState.Success(
    conference, sessionDetails
)

internal class SessionsDetailsTestContent : RobolectricTestSuiteContent({
    koinFixture { ScreenshotFixture("SessionsDetailsTest", WearDevice.GenericLargeRound, tolerance = 0.02f) } asContextForEach {
        screenshotTest("sessionDetailsScreen") {
            val columnState = TransformingLazyColumnState()

            compose.setContent {
                TestScaffold {
                    SessionDetailView(
                        columnState = columnState,
                        uiState = uiState,
                        navigateToSpeaker = {},
                    )
                }
            }
            compose.onNodeWithText("Thursday 14:00").assertIsDisplayed()
            takeScreenshot()

            columnState.requestScrollToItem(20, 0)
            takeScreenshot("_end")
        }

        screenshotTest("sessionDetailsScreenA11y", testConfig = a11yTest) {
            compose.setContent {
                TestScaffold {
                    SessionDetailView(
                        uiState = uiState,
                        navigateToSpeaker = {},
                    )
                }
            }
            compose.onNodeWithText("Thursday 14:00").assertIsDisplayed()
            takeScreenshot()

            scrollToBottom()
            takeScreenshot("_end")
        }
    }
})
