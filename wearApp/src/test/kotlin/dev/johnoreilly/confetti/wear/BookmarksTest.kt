@file:Suppress("UnstableApiUsage")

package dev.johnoreilly.confetti.wear

import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.utils.QueryResult
import dev.johnoreilly.confetti.testing.koinFixture
import dev.johnoreilly.confetti.wear.bookmarks.BookmarksScreen
import dev.johnoreilly.confetti.wear.bookmarks.BookmarksUiState
import dev.johnoreilly.confetti.wear.preview.TestFixtures
import dev.johnoreilly.confetti.wear.screenshots.ScreenshotFixture
import dev.johnoreilly.confetti.wear.screenshots.WearDevice
import dev.johnoreilly.confetti.wear.screenshots.screenshotTest
import dev.johnoreilly.confetti.wear.screenshots.wearDevices
import dev.johnoreilly.confetti.wear.screenshots.wearScreenshots
import kotlinx.datetime.toKotlinLocalDateTime
import java.time.LocalDateTime

/**
 * Hero coverage for the Bookmarks screen: the loaded-with-content state
 * parameterized across the curated device triad in [wearDevices].
 * Loading / error / empty variants live in [BookmarksStatesTest] on a single
 * device to avoid multiplying low-signal screenshots.
 */
val BookmarksTest by testSuite {
    wearDevices.forEach { device ->
        robolectricTestSuite<BookmarksTestContent>(device.name, arguments = arrayOf(device), testConfig = wearScreenshots())
    }
}

internal class BookmarksTestContent(device: WearDevice) : RobolectricTestSuiteContent({
    koinFixture { ScreenshotFixture("BookmarksTest", device, tolerance = 0.02f) } asContextForEach {
        screenshotTest("bookmarks") {
            compose.setContent {
                TestScaffold {
                    BookmarksScreen(
                        uiState = QueryResult.Success(
                        BookmarksUiState(
                            conference = TestFixtures.kotlinConf2023.id,
                            upcoming = listOf(TestFixtures.sessionDetails),
                            past = listOf(),
                            now = LocalDateTime.of(2022, 1, 1, 1, 1).toKotlinLocalDateTime()
                        )
                    ), sessionSelected = {}, addBookmark = {}, removeBookmark = {})
                }
            }
            takeScreenshot()
        }
    }
})
