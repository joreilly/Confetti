package dev.johnoreilly.confetti.wear.widget

import android.app.Application
import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import org.junit.Assert.assertTrue

val NextSessionFirstFrameTest by testSuite {
    robolectricTestSuite<NextSessionFirstFrameTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            application = Application::class
            qualifiers = "xhdpi"
        },
    )
}

internal class NextSessionFirstFrameTestContent : RobolectricTestSuiteContent({
    test("firstDrawContainsSessionTextAtEveryPreviewSize") {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (params in SessionSmallParams().values + SessionLargeParams().values) {
            val frame = renderSessionPreview(context, params)
            // Count rows containing light glyphs in the dark card, excluding the garlands.
            // At xhdpi a single 12 sp line occupies about 17 rows. A tall card must already
            // show multiple lines, not the compact branch selected by an initial zero size.
            val textRows = (frame.height / 5 until frame.height * 4 / 5).count { y ->
                (frame.width / 6 until frame.width * 5 / 6).any { x ->
                    val color = frame.getPixel(x, y)
                    Color.red(color) > 190 && Color.green(color) > 150 && Color.blue(color) > 190
                }
            }
            val compact = params.isSmall &&
                params.heightDp - 2 * params.verticalPaddingDp < 34
            val minRows = if (compact) 10 else 26
            assertTrue("Only $textRows text rows at ${params.widthDp} × ${params.heightDp} dp", textRows >= minRows)
        }
    }
})
