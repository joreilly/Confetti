@file:Suppress("UnstableApiUsage")

package dev.johnoreilly.confetti.wear

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import dev.johnoreilly.confetti.presentation.SpeakerDetailsUiState
import dev.johnoreilly.confetti.wear.preview.TestFixtures
import dev.johnoreilly.confetti.wear.screenshots.BaseScreenshotTest
import dev.johnoreilly.confetti.wear.screenshots.WearDevice
import dev.johnoreilly.confetti.wear.speakerdetails.SpeakerDetailsView
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Speaker details is a scrolling detail view with avatar + bio. One device
 * is sufficient — multi-device coverage belongs on the list/hero screens.
 */
@RunWith(RobolectricTestRunner::class)
class SpeakerDetailsTest : BaseScreenshotTest() {
    init {
        tolerance = 0.02f
    }

    override val device: WearDevice = WearDevice.GenericLargeRound

    @Test
    fun speakerDetailsScreen() {
        val columnState = TransformingLazyColumnState()

        composeRule.setContent {
            TestScaffold {
                SpeakerDetailsView(
                    columnState = columnState,
                    uiState = SpeakerDetailsUiState.Success("myconf", TestFixtures.JohnOreillySpeakerDetails),
                )
            }
        }
        composeRule.onNodeWithText("John O'Reilly").assertIsDisplayed()
        takeScreenshot()

        columnState.requestScrollToItem(20, 0)
        takeScreenshot("_end")
    }

    @Test
    fun speakerDetailsScreenA11y() {
        enableA11yTest()

        composeRule.setContent {
            TestScaffold {
                SpeakerDetailsView(
                    uiState = SpeakerDetailsUiState.Success("myconf", TestFixtures.JohnOreillySpeakerDetails),
                )
            }
        }
        composeRule.onNodeWithText("John O'Reilly").assertIsDisplayed()
        takeScreenshot()

        scrollToBottom()
        takeScreenshot("_end")
    }
}