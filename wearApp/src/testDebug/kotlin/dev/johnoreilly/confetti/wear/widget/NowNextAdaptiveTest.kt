package dev.johnoreilly.confetti.wear.widget

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.core.WidgetInstanceId
import androidx.test.core.app.ApplicationProvider
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.wear.complication.Previews
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryNowNextLargeWidget
import dev.johnoreilly.confetti.wear.sdui.widget.LiveryNowNextSmallWidget
import dev.johnoreilly.confetti.wear.sdui.widget.speakerPhotoImages
import okhttp3.OkHttpClient
import kotlin.test.assertTrue

val NowNextAdaptiveTest by testSuite {
    robolectricTestSuite<NowNextAdaptiveTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            application = Application::class
            qualifiers = "xhdpi"
        },
    )
}

internal class NowNextAdaptiveTestContent : RobolectricTestSuiteContent({
    testSuite("firstFrameAdaptsToRoomAndFontScale") {
        for (scale in listOf(1f, 1.3f)) {
            test("font scale $scale") {
                val app = ApplicationProvider.getApplicationContext<Context>()
                val catalog = confettiLiveryStyling(
                    app, liveryHttpClient(OkHttpClient()), refresh = false, appImages = speakerPhotoImages(app, SpeakerPhotos.None),
                )
                val fixture = ConferenceSnapshotSource { ConferenceSnapshotSource.Result.Ready(Previews.snapshot) }
                val small = object : LiveryNowNextSmallWidget() {
                    override fun styling(context: Context) = catalog
                    override fun source(context: Context) = fixture
                }
                val large = object : LiveryNowNextLargeWidget() {
                    override fun styling(context: Context) = catalog
                    override fun source(context: Context) = fixture
                }
                val regular = WearWidgetParams(
                    WidgetInstanceId("test", 1), ContainerInfo.CONTAINER_TYPE_SMALL, 200f, 60f, 15f, 8f, 999f,
                )
                val context = app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = scale })
                for (params in sequenceOf(regular) + SessionSmallParams().values + SessionLargeParams().values) {
                    val frame = renderWidgetPreview(context, params, if (params.isSmall) small else large)
                    // The central half contains labels, away from the chevrons and the frame.
                    val rows = (0 until frame.height).filter { y ->
                        (frame.width / 4 until frame.width * 3 / 4).any { x ->
                            val pixel = frame.getPixel(x, y)
                            minOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel)) > 185
                        }
                    }
                    val case = "${params.widthDp} x ${params.heightDp} dp at $scale"
                    val inset = (params.verticalPaddingDp * context.resources.displayMetrics.density).toInt()
                    assertTrue(rows.size >= if (params.isSmall) 8 else 40, "$case missing text")
                    assertTrue(rows.first() >= inset && rows.last() < frame.height - inset, "$case clips text")
                    if (params === regular) {
                        // At 130% the time and title share a single line, freeing room for larger type.
                        assertTrue((rows.last() - rows.first() > frame.height / 3) == (scale == 1f), "$case unexpected line count")
                    }
                }
            }
        }
    }
})
