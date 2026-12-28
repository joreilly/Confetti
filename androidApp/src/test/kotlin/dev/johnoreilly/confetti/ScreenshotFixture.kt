@file:OptIn(ExperimentalRoborazziApi::class)

package dev.johnoreilly.confetti

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.integration.robolectric.robolectric
import dev.johnoreilly.confetti.ui.ConfettiTheme
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect

/** How Robolectric runs the screenshot tests. */
fun screenshots() = TestConfig.robolectric {
    application = Application::class
    sdk = 35
}

/** What each screenshot test draws with. Its pictures are kept in `snapshot/[suiteName]`. */
class ScreenshotFixture(private val suiteName: String, private val tolerance: Float = 0.05f) : JUnit4RulesContext() {
    val composeRule: ComposeContentTestRule = rule(createComposeRule())

    @OptIn(ExperimentalResourceApi::class)
    suspend fun takeScreenshot(
        testName: String,
        darkTheme: Boolean,
        disableDynamicTheming: Boolean,
        checks: suspend (rule: ComposeContentTestRule) -> Unit,
        content: @Composable () -> Unit
    ) {
        composeRule.setContent {
            TestScaffold {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    // https://github.com/robolectric/robolectric/issues/9603
                    PreviewContextConfigurationEffect() // This sets the context required the compose resources
                    content()
                }
            }
        }

        composeRule.onRoot()
            .captureRoboImage(
                filePath = "snapshot/$suiteName/$testName.png", roborazziOptions = RoborazziOptions(
                    compareOptions = RoborazziOptions.CompareOptions(changeThreshold = tolerance)
                )
            )

        checks(composeRule)
    }

    @Composable
    fun TestScaffold(content: @Composable () -> Unit) {
        ConfettiTheme(
            darkTheme = true,
            androidTheme = true,
            disableDynamicTheming = true
        ) {
            Box(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
                content()
            }
        }
    }
}
