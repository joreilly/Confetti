@file:Suppress("UnstableApiUsage")

package dev.johnoreilly.confetti.wear

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.decompose.SessionsUiState
import dev.johnoreilly.confetti.testing.koinFixture
import dev.johnoreilly.confetti.wear.preview.TestFixtures
import dev.johnoreilly.confetti.wear.screenshots.ScreenshotFixture
import dev.johnoreilly.confetti.wear.screenshots.WearDevice
import dev.johnoreilly.confetti.wear.screenshots.a11yTest
import dev.johnoreilly.confetti.wear.screenshots.screenshotTest
import dev.johnoreilly.confetti.wear.screenshots.wearDevices
import dev.johnoreilly.confetti.wear.screenshots.wearScreenshots
import dev.johnoreilly.confetti.wear.sessions.SessionsScreen
import kotlinx.datetime.toKotlinLocalDateTime
import java.time.LocalDateTime

val SessionsScreenTest by testSuite {
    wearDevices.forEach { device ->
        robolectricTestSuite<SessionsScreenTestContent>(device.name, arguments = arrayOf(device), testConfig = wearScreenshots())
    }
}

private val uiState = SessionsUiState.Success(
    LocalDateTime.of(2022, 1, 1, 1, 1).toKotlinLocalDateTime(),
    "wearconf", "wearconf",
    listOf(),
    emptySet(),
    null,
    null,
    listOf(),
    listOf(),
    listOf(
        mapOf(
            "Thursday 14:00" to listOf(
                TestFixtures.sessionDetails
            )
        )
    ),
    listOf(),
    listOf(),
    setOf(),
    false, "",
    null,
    false
)

internal class SessionsScreenTestContent(device: WearDevice) : RobolectricTestSuiteContent({
    koinFixture { ScreenshotFixture("SessionsScreenTest", device, tolerance = 0.03f) } asContextForEach {
        screenshotTest("sessionsScreen") {
            val columnState = TransformingLazyColumnState()

            compose.setContent {
                TestScaffold {
                    SessionsScreen(
                        columnState = columnState,
                        uiState = uiState,
                        sessionSelected = {},
                        addBookmark = {},
                        removeBookmark = {}
                    )
                }
            }
            takeScreenshot()

            columnState.requestScrollToItem(20, 0)
            takeScreenshot("_end")
        }

        screenshotTest("sessionsScreenA11y", testConfig = a11yTest) {
            compose.setContent {
                TestScaffold {
                    SessionsScreen(
                        uiState = uiState,
                        sessionSelected = {},
                        addBookmark = {},
                        removeBookmark = {}
                    )
                }
            }
            takeScreenshot()

            scrollToBottom()
            takeScreenshot("_end")
            compose.onNodeWithText("Thursday 14:00").assertIsDisplayed()
        }
    }
})
