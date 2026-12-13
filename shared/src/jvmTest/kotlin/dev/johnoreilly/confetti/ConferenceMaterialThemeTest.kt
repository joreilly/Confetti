package dev.johnoreilly.confetti

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.johnoreilly.confetti.decompose.DarkThemeConfig
import dev.johnoreilly.confetti.ui.ConferenceMaterialTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Regression test for issue #738: with the dark (Android) scheme, content outside a Surface
 * drew in LocalContentColor's default Color.Black on a dark background, so conference names
 * on the Choose Conference screen were unreadable. [ConferenceMaterialTheme] must anchor
 * LocalContentColor to the scheme's onBackground, bright in dark and dark in light.
 */
class ConferenceMaterialThemeTest {

    private fun capturedColors(darkThemeConfig: DarkThemeConfig): Pair<Color, Color> {
        var contentColor: Color? = null
        var onBackground: Color? = null
        val scene = ImageComposeScene(width = 200, height = 200, density = Density(1f)) {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                ConferenceMaterialTheme(
                    seedColorString = null,
                    darkThemeConfig = darkThemeConfig,
                ) {
                    contentColor = LocalContentColor.current
                    onBackground = MaterialTheme.colorScheme.onBackground
                    Box(Modifier.size(10.dp))
                }
            }
        }
        try {
            scene.render(0L)
        } finally {
            scene.close()
        }
        return assertNotNull(contentColor) to assertNotNull(onBackground)
    }

    @Test
    fun darkThemeContentColorIsBrightOnBackgroundColour() {
        val (contentColor, onBackground) = capturedColors(DarkThemeConfig.DARK)

        assertEquals(onBackground, contentColor)
        assertTrue(contentColor != Color.Black, "dark content colour fell back to black")
        assertTrue(
            contentColor.luminance() > 0.5f,
            "expected a bright content colour in the dark scheme, luminance=${contentColor.luminance()}",
        )
    }

    @Test
    fun lightThemeContentColorIsDarkOnBackgroundColour() {
        val (contentColor, onBackground) = capturedColors(DarkThemeConfig.LIGHT)

        assertEquals(onBackground, contentColor)
        assertTrue(
            contentColor.luminance() < 0.2f,
            "expected a dark content colour in the light scheme, luminance=${contentColor.luminance()}",
        )
    }
}
