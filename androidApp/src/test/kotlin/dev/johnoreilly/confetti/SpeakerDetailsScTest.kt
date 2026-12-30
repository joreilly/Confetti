package dev.johnoreilly.confetti

import androidx.compose.ui.test.onNodeWithText
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.testing.composeTest
import dev.johnoreilly.confetti.ui.speakers.SpeakerDetailsView

val SpeakerDetailsScTest by testSuite {
    robolectricTestSuite<SpeakerDetailsScTestContent>("SDK 35", testConfig = screenshots())
}

internal class SpeakerDetailsScTestContent : RobolectricTestSuiteContent({
    testFixture { ScreenshotFixture("SpeakerDetailsScTest") } asContextForEach {
        composeTest("screenshotDetails") {
            val mockSpeaker = SpeakerDetails(
                id = "",
                name = "Ben Zweber",
                photoUrl = null,
                photoUrlThumbnail = null,
                tagline = "",
                company = "Big Nerd Ranch",
                companyLogoUrl = "",
                city = "Some City",
                bio = "Ben is an Android Solution architect who has an obsession with Kotin and Android",
                sessions = emptyList(),
                socials = emptyList(),
                __typename = "Speaker",
            )

            takeScreenshot(
                testName = "screenshotDetails",
                darkTheme = true,
                disableDynamicTheming = true,
                checks = {
                    onNodeWithText("Ben Zweber").assertExists()
                }
            ) {
                ComponentsPreview {
                    SpeakerDetailsView(
                        conference = "droidconLondon2014",
                        speaker = mockSpeaker,
                        navigateToSession = {},
                        popBack = {},
                        onSocialLinkClicked = {}
                    )
                }
            }
        }
    }
})
