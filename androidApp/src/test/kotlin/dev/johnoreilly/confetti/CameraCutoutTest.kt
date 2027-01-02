package dev.johnoreilly.confetti

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.testing.ComposeFixture
import dev.johnoreilly.confetti.testing.composeTest
import dev.johnoreilly.confetti.ui.speakers.SpeakerDetailsView
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import kotlin.test.assertEquals

/** In landscape the camera cutout is at one side of the window: a page's text keeps clear of it. */
val CameraCutoutTest by testSuite {
    robolectricTestSuite<CameraCutoutTestContent>("SDK 35", testConfig = screenshots())
}

@OptIn(ExperimentalResourceApi::class)
internal class CameraCutoutTestContent : RobolectricTestSuiteContent({
    testFixture { ComposeFixture() } asContextForEach {
        for ((side, cutout) in mapOf("left" to Insets.of(48, 0, 0, 0), "right" to Insets.of(0, 0, 48, 0))) {
            composeTest("a speaker's page keeps clear of a cutout on the $side") {
                // Longer than a line, so it fills the page's width.
                val bio = "Ben is an Android Solution architect with an obsession with Kotlin. ".repeat(10)
                val speaker = SpeakerDetails(
                    id = "",
                    name = "Ben Zweber",
                    photoUrl = null,
                    photoUrlThumbnail = null,
                    tagline = "",
                    company = "Big Nerd Ranch",
                    companyLogoUrl = "",
                    city = "Some City",
                    bio = bio,
                    sessions = emptyList(),
                    socials = emptyList(),
                    __typename = "Speaker",
                )
                val insets = WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.displayCutout(), cutout)
                    .build()

                compose.setContent {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
                        CompositionLocalProvider(LocalInspectionMode provides true) {
                            PreviewContextConfigurationEffect()
                            ComponentsPreview {
                                SpeakerDetailsView(
                                    conference = "droidconLondon2014",
                                    speaker = speaker,
                                    navigateToSession = {},
                                    popBack = {},
                                    onSocialLinkClicked = {},
                                )
                            }
                        }
                    }
                }

                // The insets are in pixels: Robolectric's default screen has one to a dp.
                val page = compose.onAllNodes(isRoot()).onFirst().getUnclippedBoundsInRoot()
                val text = compose.onNodeWithText(bio).getUnclippedBoundsInRoot()
                assertEquals(16.dp + cutout.left.dp, text.left)
                assertEquals(page.width - 16.dp - cutout.right.dp, text.right)
            }
        }
    }
})
