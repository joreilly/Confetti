package dev.johnoreilly.confetti

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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
 * Content colour must follow the scheme on both the seeded and dynamic paths,
 * including inside a Card like the one on the Choose Conference screen.
 */
class ConferenceMaterialThemeTest {

    private data class Captured(val bare: Color, val inCard: Color, val onBackground: Color)

    private fun capture(build: @Composable (capture: () -> Unit) -> Unit): Captured {
        var bare: Color? = null
        var inCard: Color? = null
        var onBackground: Color? = null
        val scene = ImageComposeScene(width = 200, height = 200, density = Density(1f)) {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                build {
                    bare = LocalContentColor.current
                    onBackground = MaterialTheme.colorScheme.onBackground
                    Card {
                        inCard = LocalContentColor.current
                        Text("Conference")
                    }
                    Box(Modifier.size(10.dp))
                }
            }
        }
        try {
            scene.render(0L)
        } finally {
            scene.close()
        }
        return Captured(
            bare = assertNotNull(bare),
            inCard = assertNotNull(inCard),
            onBackground = assertNotNull(onBackground),
        )
    }

    @Test
    fun seededDarkContentColourIsBrightBareAndInCard() {
        val (bare, inCard, onBackground) = capture { capture ->
            ConferenceMaterialTheme(
                seedColorString = null,
                darkThemeConfig = DarkThemeConfig.DARK,
            ) { capture() }
        }

        assertEquals(onBackground, bare)
        assertTrue(bare.luminance() > 0.5f, "dark bare luminance=${bare.luminance()}")
        assertTrue(inCard.luminance() > 0.4f, "dark in-card luminance=${inCard.luminance()}")
    }

    @Test
    fun seededLightContentColourIsDarkBareAndInCard() {
        val (bare, inCard, onBackground) = capture { capture ->
            ConferenceMaterialTheme(
                seedColorString = null,
                darkThemeConfig = DarkThemeConfig.LIGHT,
            ) { capture() }
        }

        assertEquals(onBackground, bare)
        assertTrue(bare.luminance() < 0.2f, "light bare luminance=${bare.luminance()}")
        assertTrue(inCard.luminance() < 0.5f, "light in-card luminance=${inCard.luminance()}")
    }

    @Test
    fun dynamicDarkContentColourFollowsOuterScheme() {
        val (bare, inCard, onBackground) = capture { capture ->
            MaterialTheme(colorScheme = darkColorScheme()) {
                ConferenceMaterialTheme(
                    seedColorString = null,
                    useDynamicColor = true,
                ) { capture() }
            }
        }

        assertEquals(onBackground, bare)
        assertTrue(bare != Color.Black, "dynamic path fell back to the default black")
        assertTrue(bare.luminance() > 0.5f, "dynamic dark bare luminance=${bare.luminance()}")
        assertTrue(inCard.luminance() > 0.4f, "dynamic dark in-card luminance=${inCard.luminance()}")
    }
}
