@file:Suppress("UnstableApiUsage")

package dev.johnoreilly.confetti.wear

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.auth.DefaultUser
import dev.johnoreilly.confetti.testing.koinFixture
import dev.johnoreilly.confetti.wear.preview.TestFixtures.JohnUrl
import dev.johnoreilly.confetti.wear.screenshots.ScreenshotFixture
import dev.johnoreilly.confetti.wear.screenshots.WearDevice
import dev.johnoreilly.confetti.wear.screenshots.a11yTest
import dev.johnoreilly.confetti.wear.screenshots.screenshotTest
import dev.johnoreilly.confetti.wear.screenshots.wearScreenshots
import dev.johnoreilly.confetti.wear.settings.SettingsListView
import dev.johnoreilly.confetti.wear.settings.SettingsUiState

/**
 * Settings is a secondary list — content is short and layout stable across
 * wear form factors. A single device is enough; the hero list screens carry
 * the multi-device coverage.
 */
val SettingsScreenTest by testSuite {
    robolectricTestSuite<SettingsScreenTestContent>("GenericLargeRound", testConfig = wearScreenshots())
}

internal class SettingsScreenTestContent : RobolectricTestSuiteContent({
    koinFixture { ScreenshotFixture("SettingsScreenTest", WearDevice.GenericLargeRound, tolerance = 0.05f) } asContextForEach {
        screenshotTest("loggedOutSettings") {
            val columnState = TransformingLazyColumnState()

            compose.setContent {
                TestScaffold {
                    SettingsListView(
                        columnState = columnState,
                        uiState = SettingsUiState.Success(),
                        conferenceCleared = { },
                        onSignIn = { },
                        onSignOut = { },
                        onRefreshClick = {},
                        onEnableDeveloperMode = {},
                        updatePreferences = {}
                    )
                }
            }
            takeScreenshot()

            columnState.requestScrollToItem(20, 0)
            takeScreenshot("_end")
        }

        screenshotTest("loggedInSettings") {
            val columnState = TransformingLazyColumnState()

            compose.setContent {
                TestScaffold {
                    SettingsListView(
                        columnState = columnState,
                        uiState = SettingsUiState.Success(
                            authUser = DefaultUser(
                                name = "John O'Reilly",
                                photoUrl = JohnUrl,
                                email = null,
                                user_ = null,
                                uid = "uid"
                            )
                        ),
                        conferenceCleared = { },
                        onSignIn = { },
                        onSignOut = { },
                        onRefreshClick = {},
                        onEnableDeveloperMode = {},
                        updatePreferences = {}
                    )
                }
            }
            takeScreenshot()

            columnState.requestScrollToItem(20, 0)
            takeScreenshot("_end")
        }

        screenshotTest("loggedInSettingsA11y", testConfig = a11yTest) {
            // allow more tolerance as A11y tests are mainly for illustrating the
            // current observable behaviour
            tolerance = 0.10f

            compose.setContent {
                TestScaffold {
                    SettingsListView(
                        uiState = SettingsUiState.Success(
                            authUser = DefaultUser(
                                name = "John O'Reilly",
                                photoUrl = JohnUrl,
                                email = null,
                                user_ = null,
                                uid = "uid"
                            )
                        ),
                        conferenceCleared = { },
                        onSignIn = { },
                        onSignOut = { },
                        onRefreshClick = {},
                        onEnableDeveloperMode = {},
                        updatePreferences = {}
                    )
                }
            }
            takeScreenshot()

            scrollToBottom()
            takeScreenshot("_end")
            compose.onNodeWithContentDescription("Logged in as John O'Reilly")
                .assertHasClickAction()
                .assertIsDisplayed()
        }
    }
})
