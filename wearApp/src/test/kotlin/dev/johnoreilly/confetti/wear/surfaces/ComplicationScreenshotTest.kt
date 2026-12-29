@file:Suppress("UnstableApiUsage")

package dev.johnoreilly.confetti.wear.surfaces

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.testing.koinFixture
import dev.johnoreilly.confetti.wear.app.KoinTestApp
import dev.johnoreilly.confetti.wear.complication.ComplicationRendererPreview
import dev.johnoreilly.confetti.wear.complication.NextSessionComplicationData
import dev.johnoreilly.confetti.wear.complication.NextSessionTemplate
import dev.johnoreilly.confetti.wear.preview.TestFixtures
import dev.johnoreilly.confetti.wear.screenshots.ScreenshotFixture
import dev.johnoreilly.confetti.wear.screenshots.screenshotTest

val ComplicationScreenshotTest by testSuite {
    robolectricTestSuite<ComplicationScreenshotTestContent>(
        "SDK 30",
        testConfig = TestConfig.robolectric {
            application = KoinTestApp::class
            sdk = 30
            qualifiers = "w221dp-h221dp-small-notlong-notround-watch-xhdpi-keyshidden-nonav"
        },
    )
}

internal class ComplicationScreenshotTestContent : RobolectricTestSuiteContent({
    koinFixture { ScreenshotFixture("ComplicationScreenshotTest") } asContextForEach {
        screenshotTest("session") {
            compose.setContent {
                val data = remember {
                    NextSessionComplicationData(
                        sessionDetails = TestFixtures.sessionDetails,
                        conference = TestFixtures.kotlinConf2023Config,
                        launchIntent = null
                    )
                }

                ComplicationPreview(data)
            }

            takeScreenshot("")
        }
    }
})

@Composable
private fun ComplicationPreview(data: NextSessionComplicationData) {
    ComplicationRendererPreview(NextSessionTemplate.supportedTypes, { NextSessionTemplate.render(it, data) })
}
