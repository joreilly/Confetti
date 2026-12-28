@file:OptIn(ExperimentalRoborazziApi::class, DelicateCoilApi::class)

package dev.johnoreilly.confetti.wear.screenshots

import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.framework.core.Test
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.TestFixture
import de.infix.testBalloon.framework.core.disable
import de.infix.testBalloon.framework.shared.TestElementName
import de.infix.testBalloon.framework.shared.TestRegistering
import de.infix.testBalloon.integration.robolectric.robolectric
import dev.johnoreilly.confetti.wear.components.NativeWearComponents
import dev.johnoreilly.confetti.wear.components.WearComponents
import android.app.Application
import android.content.Context
import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.TimeText
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.test.FakeImageLoaderEngine
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.ThresholdValidator
import com.github.takahirom.roborazzi.captureRoboImage
import dev.johnoreilly.confetti.preview.JohnUrl
import dev.johnoreilly.confetti.wear.app.KoinTestApp
import dev.johnoreilly.confetti.wear.preview.TestFixtures.MartinUrl
import dev.johnoreilly.confetti.wear.ui.ConfettiTheme
import dev.johnoreilly.confetti.wear.ui.toColor
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment
import org.koin.core.context.stopKoin

/**
 * The curated triad the hero screens are drawn on. Covers a small round watch, a large round watch,
 * and a large-font configuration without running every layout through every known device.
 *
 * Data-variant tests (loading / error / empty) are drawn on [WearDevice.GenericLargeRound] alone.
 */
val wearDevices = listOf(
    WearDevice.GenericSmallRound,
    WearDevice.GenericLargeRound,
    WearDevice.GooglePixelWatchLargeFont,
)

/** How Robolectric runs the screenshot tests. [WearDevice] is what their suites are given. */
fun wearScreenshots() = TestConfig.robolectric {
    application = KoinTestApp::class
    sdk = 34
    qualifiers = RobolectricDeviceQualifiers.WearOSLargeRound
    portableClasses += WearDevice::class
}

/** The accessibility tests are off. TODO reenable in follow up PR */
val a11yTest = TestConfig.disable()

/** A test whose screenshots are named after it. */
@TestRegistering
fun TestFixture.Scope<suspend ScreenshotFixture.(Test.ExecutionScope) -> Unit>.screenshotTest(
    @TestElementName name: String,
    testConfig: TestConfig = TestConfig,
    action: suspend ScreenshotFixture.() -> Unit,
) = test(name, testConfig = testConfig) {
    testName = name
    action()
}

/** What each screenshot test draws with. Its pictures are kept in `snapshot/[suiteName]`. */
class ScreenshotFixture(
    private val suiteName: String,
    private val device: WearDevice? = null,
    var tolerance: Float = 0.01f,
) : JUnit4RulesContext() {
    /** Outside the others: [KoinTestApp] starts Koin again for the next test. */
    private val koin = rule(object : ExternalResource() {
        override fun after() = stopKoin()
    })

    val composeRule = rule(createComposeRule())

    lateinit var testName: String

    private val fakeImageLoader: FakeImageLoaderEngine = FakeImageLoaderEngine.Builder()
        .intercept({ it is String && it.startsWith(JohnUrl) }, loadTestBitmap("john.jpg".toPath()).asImage())
        .intercept({ it is String && it.startsWith(MartinUrl) }, loadTestBitmap("martin.jpg".toPath()).asImage())
        .build()

    /** Inside [composeRule], so an activity is there when the device changes. */
    private val deviceAndImages = rule(object : ExternalResource() {
        override fun before() {
            device?.let {
                RuntimeEnvironment.setQualifiers("+w${it.dp}dp-h${it.dp}dp")
                RuntimeEnvironment.setFontScale(it.fontScale)
            }
            SingletonImageLoader.setUnsafe(
                ImageLoader.Builder(applicationContext).components { add(fakeImageLoader) }.build()
            )
        }

        override fun after() = SingletonImageLoader.reset()
    })

    private val applicationContext: Context
        get() = ApplicationProvider.getApplicationContext<Application>()

    val resources: Resources
        get() = applicationContext.resources

    fun loadTestBitmap(path: Path): BitmapDrawable = FileSystem.RESOURCES.read(path) {
        val bitmap = requireNotNull(BitmapFactory.decodeStream(this.inputStream())) {
            "$path didn't decode: it's stored in Git LFS, so run `git lfs pull` if it's a pointer file."
        }
        BitmapDrawable(resources, bitmap)
    }

    fun takeScreenshot(suffix: String = "") {
        composeRule.onRoot().captureRoboImage(
            filePath = "snapshot/$suiteName/$testName${device?.let { "[${it.name}]" }.orEmpty()}$suffix.png",
            roborazziOptions = RoborazziOptions(
                recordOptions = RoborazziOptions.RecordOptions(
                    applyDeviceCrop = true
                ),
                compareOptions = RoborazziOptions.CompareOptions(
                    resultValidator = ThresholdValidator(tolerance)
                )
            )
        )
    }

    fun SemanticsNodeInteraction.scrollToBottom() {
        performTouchInput {
            repeat(10) {
                swipeUp(durationMillis = 10)
            }
        }
    }

    fun scrollToBottom() {
        composeRule.onNode(hasScrollAction()).scrollToBottom()
        composeRule.waitForIdle()
    }

    @Composable
    fun TestScaffold(
        components: WearComponents = NativeWearComponents,
        content: @Composable context(WearComponents) () -> Unit,
    ) {
        AppScaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            timeText = { TimeText(timeSource = FixedTimeSource) }
        ) {
            ConfettiTheme(seedColor = null.toColor()) {
                content(components)
            }
        }
    }
}

object FixedTimeSource : androidx.wear.compose.material3.TimeSource {
    @Composable
    override fun currentTime(): String = "10:10"
}
