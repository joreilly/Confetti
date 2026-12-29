@file:Suppress("UnstableApiUsage")

package dev.johnoreilly.confetti.wear

import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.utils.QueryResult
import dev.johnoreilly.confetti.testing.koinFixture
import dev.johnoreilly.confetti.wear.bookmarks.BookmarksScreen
import dev.johnoreilly.confetti.wear.bookmarks.BookmarksUiState
import dev.johnoreilly.confetti.wear.screenshots.ScreenshotFixture
import dev.johnoreilly.confetti.wear.screenshots.WearDevice
import dev.johnoreilly.confetti.wear.screenshots.screenshotTest
import dev.johnoreilly.confetti.wear.screenshots.wearScreenshots
import kotlinx.datetime.toKotlinLocalDateTime
import java.time.LocalDateTime

/**
 * Low-signal data-variant coverage for [BookmarksScreen]: loading, error,
 * and empty. Pinned to a single device — these states are primarily about
 * content presence, not layout scaling, so running them across the device
 * triad used by [BookmarksTest] would only duplicate pixels.
 */
val BookmarksStatesTest by testSuite {
    robolectricTestSuite<BookmarksStatesTestContent>("GenericLargeRound", testConfig = wearScreenshots())
}

internal class BookmarksStatesTestContent : RobolectricTestSuiteContent({
    koinFixture { ScreenshotFixture("BookmarksStatesTest", WearDevice.GenericLargeRound, tolerance = 0.02f) } asContextForEach {
        screenshotTest("bookmarksLoading") {
            compose.setContent {
                TestScaffold {
                    BookmarksScreen(
                        uiState = QueryResult.Loading,
                        sessionSelected = {},
                        addBookmark = {},
                        removeBookmark = {})
                }
            }
            takeScreenshot()
        }

        screenshotTest("bookmarksError") {
            compose.setContent {
                TestScaffold {
                    BookmarksScreen(
                        uiState = QueryResult.Error(Exception("Some Error")),
                        sessionSelected = {},
                        addBookmark = {},
                        removeBookmark = {})
                }
            }
            takeScreenshot()
        }

        screenshotTest("bookmarksEmpty") {
            compose.setContent {
                TestScaffold {
                    BookmarksScreen(
                        uiState = QueryResult.Success(
                            BookmarksUiState(
                                conference = "wearconf",
                                upcoming = emptyList(),
                                past = emptyList(),
                                now = LocalDateTime.of(2022, 1, 1, 1, 1).toKotlinLocalDateTime()
                            )
                        ), sessionSelected = {}, addBookmark = {}, removeBookmark = {})
                }
            }
            takeScreenshot()
        }
    }
})
